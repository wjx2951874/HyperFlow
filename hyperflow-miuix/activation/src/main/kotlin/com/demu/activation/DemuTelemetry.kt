package com.demu.activation

import android.content.Context
import android.os.Build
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
 * 落点：demu-r2-sync 的 /collect → D1 的 `demu-logs` 库 events 表（按 kind 存事件名，
 * payload 里保留整份 JSON）。这条通道是现在 Perl 系 App 一直在用的那条，比较稳。
 */
object DemuTelemetry {

    /** 统一入口。注意不是 admin.handemu.com，那个后台虽然也返回 ok，但数据没落到能查的库里 */
    const val ENDPOINT = "https://elevate.handemu.com/api/collect"

    const val PRODUCT = "demu-activation"

    /** 出问题可以临时关掉上报，不影响功能 */
    @Volatile
    var enabled: Boolean = true

    private val executor = Executors.newSingleThreadExecutor(ThreadFactory { r ->
        Thread(r, "demu-telemetry").apply { isDaemon = true }
    })

    /** 一次进程一个会话号，用来把同一轮的数据串起来 */
    private val sessionId: String by lazy { UUID.randomUUID().toString().replace("-", "").take(8) }

    /** 当前这轮激活的码，方便后端按轮次聚合 */
    @Volatile
    private var claimId: String? = null

    fun session(): String = sessionId

    fun claim(id: String?) {
        claimId = id
    }

    fun report(context: Context, event: String, extra: Map<String, String> = emptyMap()) {
        if (!enabled) return
        val body = runCatching { build(context, event, extra) }.getOrNull() ?: return
        runCatching { executor.execute { runCatching { post(body, 4000) } } }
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
        runCatching { post(body, timeoutMs) }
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

    private fun post(body: String, timeoutMs: Int) {
        val conn = URL(ENDPOINT).openConnection() as HttpURLConnection
        try {
            conn.requestMethod = "POST"
            conn.connectTimeout = timeoutMs
            conn.readTimeout = timeoutMs
            conn.doOutput = true
            conn.setRequestProperty("content-type", "application/json; charset=utf-8")
            conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            conn.responseCode
        } finally {
            runCatching { conn.disconnect() }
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

        val json = JSONObject()
        json.put("product", PRODUCT)
        json.put("event", event.take(40))
        json.put("device", "${Build.BRAND.orEmpty()} ${Build.MODEL.orEmpty()}".trim())
        json.put("androidId", DemuLicense.deviceId(context))
        json.put("versionName", info.first)
        json.put("versionCode", info.second)
        json.put("session", sessionId)
        json.put("market", Build.BRAND.orEmpty())
        json.put("model", Build.MODEL.orEmpty())
        json.put("android", Build.VERSION.RELEASE.orEmpty())
        json.put("system", "Android ${Build.VERSION.RELEASE.orEmpty()}")
        claimId?.let { json.put("claim", it) }
        extra.forEach { (k, v) -> if (v.isNotEmpty()) json.put(k.take(20), v.take(300)) }
        return json.toString().take(3900)
    }
}
