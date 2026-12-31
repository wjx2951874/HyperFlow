package com.hyperflowplus.demu

import android.content.Context
import android.os.Build
import com.hyperflowplus.BuildConfig
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.text.Normalizer
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.UUID
import kotlin.concurrent.thread

/**
 * Demu 激活 + 轻量使用统计。
 *
 * 后端是自建的多产品统一后台（admin.handemu.com），不再与「Demu 提权」共用：
 *  - 关注校验：GET  /api/verify?name=|uid=&fresh=&dev=&aid=
 *  - 使用事件：POST /api/collect
 * /verify 读的是后台自己的粉丝名单，录屏等其他产品也走同一个后台。
 *
 * 只有 [snapshot] 里列出的字段会离开设备，且仅在用户读完协议并同意之后。
 * 这是 1.2.0 用户协议的对应实现，改字段必须同步改协议文本。
 */
object DemuActivation {

    /** 服务主机：关注校验与使用统计都在这台机器上。 */
    const val SITE = "https://admin.handemu.com"

    /** 请用户关注的作者主页（酷安）。 */
    const val AUTHOR_COOLAPK = "https://www.coolapk.com/u/4112338"

    private const val PREFS = "hyperflow_demu"
    private const val KEY_NAME = "coolapk_name"
    private const val KEY_UID = "coolapk_uid"
    private const val KEY_AT = "activated_at"
    private const val KEY_AGREED = "agreement_version"
    private const val KEY_AGREED_AT = "agreement_at"
    private const val KEY_PENDING = "activation_pending"
    private const val KEY_LAST_REPORT = "last_report_at"

    /** 协议版本；改协议正文时同步 +1，用户会被重新要求同意。 */
    const val AGREEMENT_VERSION = "1.2"
    const val AGREEMENT_DATE = "2027-01-01"

    /** 作者本人的调试账号：跳过关注校验，便于离线验证构建。 */
    const val TEST_ACCOUNT = "sun2951874"

    /** 每个进程一个 id，方便把一条支持工单对到一次会话。 */
    val sessionId: String by lazy { UUID.randomUUID().toString().take(8) }

    // ---------------------------------------------------------------- 协议

    fun agreedVersion(context: Context): String? =
        prefs(context).getString(KEY_AGREED, null)

    fun hasAgreed(context: Context, version: String = AGREEMENT_VERSION): Boolean =
        agreedVersion(context) == version

    fun recordAgreement(context: Context, version: String = AGREEMENT_VERSION) {
        prefs(context).edit()
            .putString(KEY_AGREED, version)
            .putString(KEY_AGREED_AT, now())
            .apply()
        event(context, "agreement_accept", mapOf("version" to version))
    }

    // ---------------------------------------------------------------- 激活

    fun coolapkName(context: Context): String? =
        prefs(context).getString(KEY_NAME, null)?.takeIf { it.isNotBlank() }

    fun coolapkUid(context: Context): String? =
        prefs(context).getString(KEY_UID, null)?.takeIf { it.isNotBlank() }

    fun activatedAt(context: Context): String? =
        prefs(context).getString(KEY_AT, null)

    /** 酷安昵称唯一，因此昵称即激活身份。 */
    fun isActivated(context: Context): Boolean = !coolapkName(context).isNullOrBlank()

    fun activate(context: Context, name: String, uid: String? = null) {
        val nickname = name.trim()
        if (nickname.isEmpty()) return
        prefs(context).edit()
            .putString(KEY_NAME, nickname)
            .apply {
                val digits = uid?.trim()?.takeIf { it.isNotEmpty() && it.all { c -> c.isDigit() } }
                if (digits != null) putString(KEY_UID, digits) else remove(KEY_UID)
            }
            .putString(KEY_AT, now())
            .apply()
        clearPending(context)
        event(context, "activate")
    }

    /** 校验时网络不通：先放行，下次联网再复核（不能因为没信号把人挡死）。 */
    fun markPending(context: Context, name: String) {
        prefs(context).edit().putString(KEY_PENDING, name).apply()
    }

    fun pendingName(context: Context): String? =
        prefs(context).getString(KEY_PENDING, null)?.takeIf { it.isNotBlank() }

    fun clearPending(context: Context) {
        prefs(context).edit().remove(KEY_PENDING).apply()
    }

    /** 取消激活（设置页提供，便于换号或排查）。 */
    fun deactivate(context: Context) {
        prefs(context).edit()
            .remove(KEY_NAME)
            .remove(KEY_UID)
            .remove(KEY_AT)
            .remove(KEY_PENDING)
            .apply()
    }

    // ---------------------------------------------------------------- 关注校验

    enum class FollowState { FOLLOWING, NOT_FOLLOWING, UNKNOWN }

    data class VerifyResult(
        val state: FollowState,
        val uid: String?,
        val name: String?,
        val message: String? = null,
    )

    /**
     * 查询某个酷安账号是否关注了作者。
     *
     * @param fresh true 触发服务端抓取最新粉丝列表；false 只读快照（启动时静默复核用）。
     */
    fun verify(context: Context, identifier: String, fresh: Boolean = true): VerifyResult {
        val raw = identifier.trim()
        if (raw.isEmpty()) return VerifyResult(FollowState.UNKNOWN, null, null)

        /* 作者调试账号：跳过粉丝校验，同时也能通过启动时的复核。 */
        if (raw.equals(TEST_ACCOUNT, ignoreCase = true)) {
            return VerifyResult(FollowState.FOLLOWING, null, raw)
        }

        var connection: HttpURLConnection? = null
        return try {
            // 纯数字且够长按 UID 查（昵称会改、会有空格和表情，UID 稳定）
            val param = if (raw.all { it.isDigit() } && raw.length >= 5) {
                "uid=$raw"
            } else {
                "name=${URLEncoder.encode(raw, "UTF-8")}"
            }
            val dev = URLEncoder.encode(deviceLabel(), "UTF-8")
            val aid = URLEncoder.encode(androidId(context), "UTF-8")
            val url = URL("$SITE/api/verify?$param&fresh=${if (fresh) 1 else 0}&dev=$dev&aid=$aid")
            connection = (url.openConnection() as HttpURLConnection).apply {
                connectTimeout = 8000
                readTimeout = 20000
                requestMethod = "GET"
                setRequestProperty("User-Agent", "HyperFlow-activation/" + BuildConfig.VERSION_NAME)
            }
            val code = connection.responseCode
            if (code == 429) {
                val body = connection.errorStream?.bufferedReader()?.use { it.readText() } ?: ""
                val msg = runCatching { JSONObject(body).optString("message") }.getOrNull()
                return VerifyResult(
                    FollowState.UNKNOWN, null, null,
                    msg?.takeIf { it.isNotBlank() } ?: "校验次数已用完，请稍后再试。",
                )
            }
            if (code != 200) return VerifyResult(FollowState.UNKNOWN, null, null)
            val body = connection.inputStream.bufferedReader().use { it.readText() }
            val json = JSONObject(body)
            val serverNote = json.optString("message").takeIf { it.isNotBlank() }
            if (!json.optBoolean("known", false)) {
                // 服务端还没抓过粉丝列表：不能据此拒绝用户
                return VerifyResult(FollowState.UNKNOWN, null, null, serverNote)
            }
            val match = json.optJSONObject("match")
            val uid = match?.optString("uid")?.takeIf { it.isNotBlank() }
            val name = match?.optString("name")?.takeIf { it.isNotBlank() }
            val state = if (json.optBoolean("found", false)) FollowState.FOLLOWING else FollowState.NOT_FOLLOWING
            VerifyResult(state, uid, name, serverNote)
        } catch (_: Exception) {
            VerifyResult(FollowState.UNKNOWN, null, null)
        } finally {
            connection?.disconnect()
        }
    }

    /**
     * 启动时静默复核：先读快照，只有快照说"已取关"才强制抓一次最新的。
     * 避免把 6 小时前的快照当成取关，也避免每次启动都触发抓取。
     */
    fun recheck(context: Context): VerifyResult {
        val stored = coolapkUid(context) ?: coolapkName(context) ?: return VerifyResult(FollowState.UNKNOWN, null, null)
        val quick = verify(context, stored, fresh = false)
        return if (quick.state == FollowState.NOT_FOLLOWING) verify(context, stored, fresh = true) else quick
    }

    // ---------------------------------------------------------------- 使用统计

    /** 即发即忘的使用事件，绝不用来阻塞界面。 */
    fun event(context: Context, name: String, extra: Map<String, String> = emptyMap()) {
        val body = snapshot(context)
        body.put("event", name)
        if (extra.isNotEmpty()) {
            val json = JSONObject()
            extra.forEach { (k, v) -> json.put(k, v) }
            body.put("extra", json)
        }
        post(context, body.toString())
    }

    /**
     * 每日一次的心跳上报：让后台能看出活跃设备与版本分布。
     * 用户协议里已披露，且只在激活后发送。
     */
    fun reportDaily(context: Context) {
        if (!isActivated(context)) return
        val p = prefs(context)
        val last = p.getString(KEY_LAST_REPORT, null)
        val today = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        if (last == today) return
        p.edit().putString(KEY_LAST_REPORT, today).apply()
        event(context, "daily")
    }

    private fun snapshot(context: Context): JSONObject = JSONObject().apply {
        put("ts", now())
        put("session", sessionId)
        put("app", "hyperflow")
        put("device", deviceLabel())
        put("brand", Build.BRAND)
        put("model", Build.MODEL)
        put("manufacturer", Build.MANUFACTURER)
        put("android", "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
        put("sdk", Build.VERSION.SDK_INT)
        put("release", Build.VERSION.RELEASE ?: "")
        put("fingerprint", Build.FINGERPRINT)
        put("abi", Build.SUPPORTED_ABIS.firstOrNull() ?: "")
        put("locale", Locale.getDefault().toString())
        put("timezone", TimeZone.getDefault().id)
        put("versionName", BuildConfig.VERSION_NAME)
        put("versionCode", BuildConfig.VERSION_CODE)
        put("androidId", androidId(context))
        put("uptimeMin", android.os.SystemClock.elapsedRealtime() / 60000)
        /* 澎湃 OS 版本串（模块主页已经会读，直接复用结论便于后台定位机型问题） */
        HfSystemInfo.osVersion(context)?.takeIf { it.isNotBlank() }?.let { put("osVersion", it) }
        coolapkUid(context)?.let { put("coolapkUid", it) }
        coolapkName(context)?.let { put("coolapkName", it) }
        activatedAt(context)?.let { put("activatedAt", it) }
    }

    /** 同一台设备稳定的匿名 id，用来区分两台同型号手机。 */
    fun androidId(context: Context): String = runCatching {
        android.provider.Settings.Secure.getString(
            context.contentResolver,
            android.provider.Settings.Secure.ANDROID_ID,
        ) ?: ""
    }.getOrDefault("")

    fun deviceLabel(): String = "${Build.MANUFACTURER} ${Build.MODEL}"

    private fun now(): String =
        SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ssZ", Locale.US).format(Date())

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private fun post(context: Context, payload: String) {
        thread(name = "hf-telemetry") {
            try {
                val connection = URL("$SITE/api/collect").openConnection() as HttpURLConnection
                connection.connectTimeout = 6000
                connection.readTimeout = 6000
                connection.requestMethod = "POST"
                connection.doOutput = true
                connection.setRequestProperty("Content-Type", "application/json; charset=utf-8")
                connection.setRequestProperty("User-Agent", "HyperFlow/" + BuildConfig.VERSION_NAME)
                connection.outputStream.use { it.write(payload.toByteArray()) }
                connection.responseCode
                connection.disconnect()
            } catch (_: Exception) {
                // 上报是尽力而为，失败绝不打扰用户
            }
        }
    }
}

/**
 * 主页展示用的系统信息读取（不依赖 root）。
 * 仅给统计快照用，界面侧仍以 HFState 里已算好的值为准。
 */
internal object HfSystemInfo {
    fun osVersion(context: Context): String? = runCatching {
        val clazz = Class.forName("android.os.SystemProperties")
        val get = clazz.getMethod("get", String::class.java)
        val keys = listOf(
            "ro.mi.os.version.name",
            "ro.mi.os.version.incremental",
            "ro.miui.ui.version.name",
            "ro.build.version.incremental",
        )
        keys.mapNotNull { k -> (get.invoke(null, k) as? String)?.takeIf { it.isNotBlank() } }
            .joinToString(" ").takeIf { it.isNotBlank() }
    }.getOrNull()
}

/** 归一化昵称，仅用于本地展示/比对（全角转半角、去多余空白），不打网络。 */
internal fun normalizeNickname(raw: String): String = runCatching {
    Normalizer.normalize(raw, Normalizer.Form.NFKC).trim().replace(Regex("\\s+"), " ")
}.getOrDefault(raw.trim())
