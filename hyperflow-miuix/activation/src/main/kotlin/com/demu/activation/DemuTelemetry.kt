package com.demu.activation

import android.content.Context
import android.os.Build
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.UUID
import java.util.concurrent.Executors
import java.util.concurrent.ThreadFactory

/**
 * 激活页的运行状态上报。
 *
 * 为什么要有：真机上闪退时，用户只能看到「闪退了」，没人有耐心一遍遍复现。
 * 把每一步都打一条事件发上去，服务端事件表就能拼出它崩之前走到了哪一步，
 * 崩溃本身再单独发一条带堆栈的，定位就不用靠猜。
 *
 * 两条落点：
 * 1. demu-r2-sync 的 /collect → D1 的 `demu-logs` 库 events 表（Perl 系 App 一直在用，比较稳）；
 * 2. bypass 的 /api/claim/trace → 上海闸门自己的 claim_trace 表（append-only，改删都被触发器拒绝）。
 *    这条和校验走同一个通道，事件顺序与校验动作对得上，是核对时真正看的那些。
 *
 * 发不出去不丢：落盘排队，下一次上报时批量补发，退出重进也还在。
 */
object DemuTelemetry {

    /** 统一入口。注意不是 admin.handemu.com，那个后台虽然也返回 ok，但数据没落到能查的库里 */
    const val ENDPOINT = "https://elevate.handemu.com/api/collect"

    /** 校验流程专用的审计通道，和 /api/claim/start 走同一条路 */
    const val TRACE_ENDPOINT = "https://bypass.handemu.com/api/claim/trace"

    private const val GATE_KEY = "demu1795854387gate"

    const val PRODUCT = "demu-activation"

    /** 出问题可以临时关掉上报，不影响功能 */
    @Volatile
    var enabled: Boolean = true

    private const val QUEUE_KEY = "demu_telemetry_queue"
    private const val QUEUE_MAX = 240

    private val executor = Executors.newSingleThreadExecutor(ThreadFactory { r ->
        Thread(r, "demu-telemetry").apply { isDaemon = true }
    })

    /** 一次进程一个会话号，用来把同一轮的数据串起来 */
    private val sessionId: String by lazy { UUID.randomUUID().toString().replace("-", "") }

    /** 当前这轮激活的码，方便后端按轮次聚合 */
    @Volatile
    private var claimId: String? = null

    /**
     * 当前界面状态的整份快照。页面每次状态变化都更新一次，
     * 之后每条事件自动带上它 —— 每个调用点不用各自拼一遍，也不会漏字段。
     */
    private val snapshot = LinkedHashMap<String, String>()

    /** 事件序号：本地单调递增，服务端按 (session, seq) 就能看出有没有漏 */
    private var seq: Int = 0

    fun session(): String = sessionId

    fun claim(id: String?) {
        claimId = id
        if (!id.isNullOrBlank()) {
            synchronized(snapshot) { snapshot["code"] = id }
        }
    }

    /** 整份替换当前状态快照（不是叠加：离开那一页就把旧字段清掉） */
    fun state(fields: Map<String, String>) {
        synchronized(snapshot) {
            snapshot.clear()
            fields.forEach { (k, v) -> if (v.isNotEmpty()) snapshot[k] = v.take(200) }
        }
    }

    /** 只更新几个字段，其余保留 */
    fun statePut(vararg pairs: Pair<String, String>) {
        synchronized(snapshot) {
            pairs.forEach { (k, v) -> if (v.isNotEmpty()) snapshot[k] = v.take(200) }
        }
    }

    fun report(context: Context, event: String, extra: Map<String, String> = emptyMap()) {
        if (!enabled) return
        val body = runCatching { build(context, event, extra) }.getOrNull() ?: return
        runCatching { executor.execute { runCatching { sendOrQueue(context, body) } } }
    }

    /** 崩溃现场用：同步发一条，最多等 timeoutMs。发不出去就算了，绝不能再添乱 */
    fun reportBlocking(
        context: Context,
        event: String,
        extra: Map<String, String> = emptyMap(),
        timeoutMs: Int = 1500,
    ) {
        if (!enabled) return
        val body = runCatching { build(context, event, extra) }.getOrNull() ?: return
        runCatching { sendOrQueue(context, body, blockingTimeout = timeoutMs) }
    }

    /** 把异常链铺开发一条，最多 4 层、每层 18 帧 */
    fun reportCrash(context: Context, throwable: Throwable?, tag: String = "crash") {
        if (!enabled) return
        val text = runCatching {
            buildString {
                var t: Throwable? = throwable
                var depth = 0
                while (t != null && depth < 4) {
                    if (depth > 0) append("\ncaused by: ")
                    append(t.toString())
                    t.stackTrace.take(18).forEach { append("\n  at ").append(it) }
                    t = t.cause
                    depth++
                }
            }
        }.getOrElse { throwable?.toString().orEmpty() }
        reportBlocking(context, tag, mapOf("stack" to text.take(2400)), 1800)
    }

    // ---- 发送 / 排队 / 补发 ----

    private fun sendOrQueue(context: Context, body: String, blockingTimeout: Int = 2500) {
        // 先把上次没发出去的补上，再发这一条
        flushQueue(context)
        val ok = postTrace(body, blockingTimeout) || postCollect(body, blockingTimeout)
        if (!ok) enqueue(context, body)
    }

    /** 审计通道：成功返回 true */
    private fun postTrace(body: String, timeoutMs: Int): Boolean = runCatching {
        val conn = URL(TRACE_ENDPOINT).openConnection() as HttpURLConnection
        try {
            conn.requestMethod = "POST"
            conn.connectTimeout = timeoutMs
            conn.readTimeout = timeoutMs
            conn.doOutput = true
            conn.setRequestProperty("content-type", "application/json; charset=utf-8")
            conn.setRequestProperty("x-gate-key", GATE_KEY)
            conn.outputStream.use { out -> out.write(body.toByteArray(Charsets.UTF_8)) }
            conn.responseCode in 200..299
        } finally {
            runCatching { conn.disconnect() }
        }
    }.getOrDefault(false)

    /** 老通道：成功返回 true */
    private fun postCollect(body: String, timeoutMs: Int): Boolean = runCatching {
        val conn = URL(ENDPOINT).openConnection() as HttpURLConnection
        try {
            conn.requestMethod = "POST"
            conn.connectTimeout = timeoutMs
            conn.readTimeout = timeoutMs
            conn.doOutput = true
            conn.setRequestProperty("content-type", "application/json; charset=utf-8")
            conn.outputStream.use { out -> out.write(body.toByteArray(Charsets.UTF_8)) }
            conn.responseCode in 200..299
        } finally {
            runCatching { conn.disconnect() }
        }
    }.getOrDefault(false)

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences("demu_telemetry", Context.MODE_PRIVATE)

    private fun enqueue(context: Context, body: String) {
        runCatching {
            val p = prefs(context)
            val arr = runCatching { JSONArray(p.getString(QUEUE_KEY, "[]") ?: "[]") }
                .getOrElse { JSONArray() }
            arr.put(body)
            val trimmed = if (arr.length() > QUEUE_MAX) {
                JSONArray().also { out ->
                    for (i in arr.length() - QUEUE_MAX until arr.length()) out.put(arr.get(i))
                }
            } else arr
            p.edit().putString(QUEUE_KEY, trimmed.toString()).apply()
        }
    }

    /** 补发队列里的旧事件（一次最多 20 条，拼成 {"items":[...]}） */
    private fun flushQueue(context: Context) {
        runCatching {
            val p = prefs(context)
            val raw = p.getString(QUEUE_KEY, "[]") ?: "[]"
            val arr = runCatching { JSONArray(raw) }.getOrElse { JSONArray() }
            if (arr.length() == 0) return
            val take = minOf(arr.length(), 20)
            val items = JSONArray()
            for (i in 0 until take) {
                val s = arr.optString(i, "")
                if (s.isNotEmpty()) items.put(JSONObject(s))
            }
            if (items.length() == 0) {
                p.edit().remove(QUEUE_KEY).apply()
                return
            }
            val payload = JSONObject().put("items", items).toString()
            if (!postTrace(payload, 3000)) return  // 还是不通就先留着，下次再说
            val rest = JSONArray()
            for (i in take until arr.length()) rest.put(arr.get(i))
            if (rest.length() == 0) p.edit().remove(QUEUE_KEY).apply()
            else p.edit().putString(QUEUE_KEY, rest.toString()).apply()
        }
    }

    private fun build(context: Context, event: String, extra: Map<String, String>): String {
        val pkg = context.packageName
        val info = runCatching {
            val pi = context.packageManager.getPackageInfo(pkg, 0)
            @Suppress("DEPRECATION")
            val code = if (Build.VERSION.SDK_INT >= 28) pi.longVersionCode.toInt() else pi.versionCode
            pi.versionName.orEmpty() to code
        }.getOrDefault("" to 0)

        val n = synchronized(this) { seq += 1; seq }
        val json = JSONObject()
        json.put("product", PRODUCT)
        json.put("event", event.take(40))
        json.put("seq", n)
        json.put("ts", System.currentTimeMillis() / 1000)
        json.put("device", "${Build.BRAND.orEmpty()} ${Build.MODEL.orEmpty()}".trim())
        json.put("androidId", DemuLicense.deviceId(context))
        json.put("versionName", info.first)
        json.put("versionCode", info.second)
        json.put("session", sessionId)
        json.put("market", Build.BRAND.orEmpty())
        json.put("model", Build.MODEL.orEmpty())
        json.put("android", Build.VERSION.RELEASE.orEmpty())
        json.put("system", "Android ${Build.VERSION.RELEASE.orEmpty()}")
        json.put("pkg", pkg)
        claimId?.let { json.put("claim", it) }
        // 整份状态快照先铺一遍，本条 extra 再覆盖：单条事件永远带着当前全部上下文
        synchronized(snapshot) { snapshot.forEach { (k, v) -> json.put(k.take(20), v.take(300)) } }
        extra.forEach { (k, v) -> if (v.isNotEmpty()) json.put(k.take(20), v.take(300)) }
        return json.toString().take(3900)
    }
}
