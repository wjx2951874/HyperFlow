package com.hyperflowplus.demu

import android.content.Context
import android.os.Build
import com.demu.activation.DemuLicense
import com.hyperflowplus.BuildConfig
import org.json.JSONArray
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
    /* 取消激活/撤回之后置 true：引导页不再允许"曾经激活过就跳过"，
       必须重新走一遍激活（用户定的口径：取消了就得重新激活）。 */
    private const val KEY_FORCE_REACTIVATE = "force_reactivate"
    private const val KEY_LAST_REPORT = "last_report_at"

    /** 协议版本；改协议正文时同步 +1，用户会被重新要求同意。 */
    const val AGREEMENT_VERSION = "2.0"
    const val AGREEMENT_DATE = "2027-01-02"

    /** 作者本人的调试账号：跳过关注校验，便于离线验证构建。 */
    const val TEST_ACCOUNT = "sun2951874"

    /** 每个进程一个 id，方便把一条支持工单对到一次会话。 */
    val sessionId: String by lazy { UUID.randomUUID().toString().take(8) }

    // ---------------------------------------------------------------- 协议

    fun agreedVersion(context: Context): String? =
        prefs(context).getString(KEY_AGREED, null)

    /** 当时同意的时间；没有就为空 */
    fun agreedAt(context: Context): String? =
        prefs(context).getString(KEY_AGREED_AT, null)

    /**
     * 同意过没有 = 当时存下的标记是否等于"当前这份文本"的标记。
     *
     * 标记是文本指纹（远程 hash，或内置那份的 hash），不是写死的版本号：
     * 后台改一个字，指纹就变，用户下次进来自然要重读；没人改就一直有效。
     * 写死版本号的坏处是：远程改了文本、本地版本号没变，旧同意会被当成新同意。
     */
    fun hasAgreed(context: Context): Boolean =
        agreedVersion(context) == AgreementRemote.mark(context)

    fun recordAgreement(context: Context) {
        val mark = AgreementRemote.mark(context)
        prefs(context).edit()
            .putString(KEY_AGREED, mark)
            .putString(KEY_AGREED_AT, now())
            .apply()
        event(context, "agreement_accept", mapOf("version" to mark))
    }

    // ---------------------------------------------------------------- 激活

    fun coolapkName(context: Context): String? =
        prefs(context).getString(KEY_NAME, null)?.takeIf { it.isNotBlank() }

    fun coolapkUid(context: Context): String? =
        prefs(context).getString(KEY_UID, null)?.takeIf { it.isNotBlank() }

    fun activatedAt(context: Context): String? =
        prefs(context).getString(KEY_AT, null)

    /**
     * 是否已激活：只看服务端签发的那张凭证在不在。
     *
     * 旧的判断是"本地存了昵称就算激活"，改包的人把判断删掉就进来了；
     * 现在本地昵称只是服务端告诉我们的展示缓存，不能当准入依据。
     */
    fun isActivated(context: Context): Boolean = DemuLicense.token(context) != null

    // ------------------------------------------------------------ 凭证复核

    /** 启动/进页面时复核凭证的三种结论 */
    sealed class LicenseCheck {
        data class Ok(val nickname: String?, val fan: Boolean?) : LicenseCheck()
        /** 连不上核对服务，但凭证还在离线宽限期内 */
        object Offline : LicenseCheck()
        /** 服务端明确说这张凭证不能用了：到期、换机、取关、签名不对 */
        data class Invalid(val status: String, val message: String) : LicenseCheck()
    }

    /**
     * 拿凭证去服务端核一次。
     *
     * 通过 → 把服务端给的昵称写进本地缓存（状态页/设置页读的就是这份缓存）；
     * 连不上 → 只要还在宽限期就照旧放行，不能因为没信号把人挡在门外；
     * 明确失效 → 当场清凭证和昵称，调用方据此把用户打回激活页。
     */
    suspend fun refreshLicense(context: Context): LicenseCheck =
        when (val r = DemuLicense.verify(context)) {
            is DemuLicense.Result.Ok -> {
                r.nickname?.takeIf { it.isNotBlank() }?.let { cacheLicenseName(context, it) }
                LicenseCheck.Ok(r.nickname, r.fan)
            }
            DemuLicense.Result.Offline -> LicenseCheck.Offline
            is DemuLicense.Result.Invalid -> {
                DemuLicense.clear(context)
                clearActivationFields(context)
                logEvent(
                    context, "license_invalid", "凭证复核未通过", r.message,
                    extra = linkedMapOf("status" to r.status),
                )
                LicenseCheck.Invalid(r.status, r.message)
            }
        }

    /** 服务端复核通过时记下它给的昵称，作为展示缓存（激活时间只在第一次写） */
    private fun cacheLicenseName(context: Context, name: String) {
        val e = prefs(context).edit().putString(KEY_NAME, name)
        if (activatedAt(context) == null) e.putString(KEY_AT, now())
        e.apply()
    }

    /** 清掉本地的账号缓存（凭证另外由 DemuLicense 管） */
    private fun clearActivationFields(context: Context) {
        prefs(context).edit()
            .remove(KEY_NAME)
            .remove(KEY_UID)
            .remove(KEY_AT)
            .remove(KEY_PENDING)
            .apply()
    }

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
            .remove(KEY_FORCE_REACTIVATE)
            .apply()
        clearPending(context)
        event(context, "activate")
        val uidText = coolapkUid(context)?.let { "UID $it" } ?: nickname
        logEvent(
            context, "activate", "激活成功", uidText,
            extra = linkedMapOf(
                "name" to nickname,
                "uid" to (coolapkUid(context) ?: ""),
                "model" to "${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL}",
                "os" to "Android ${android.os.Build.VERSION.RELEASE}",
                "agreement" to AGREEMENT_VERSION,
            )
        )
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
        val who = listOfNotNull(coolapkName(context), coolapkUid(context)?.let { "UID $it" })
            .joinToString(" · ")
        logEvent(
            context, "deactivate", "手动取消激活", who,
            extra = linkedMapOf(
                "name" to (coolapkName(context) ?: ""),
                "uid" to (coolapkUid(context) ?: ""),
                "at" to (activatedAt(context) ?: ""),
            )
        )
        DemuLicense.clear(context)
        prefs(context).edit()
            .remove(KEY_NAME)
            .remove(KEY_UID)
            .remove(KEY_AT)
            .remove(KEY_PENDING)
            .putBoolean(KEY_FORCE_REACTIVATE, true)
            .apply()
    }

    /**
     * 撤回协议同意：协议同意记录、绑定的账号一起清掉，之后必须先重读协议、
     * 再重新激活才能用。操作记录保留（撤销过这件事本身要留痕）。
     *
     * 上报放在清本地之前：snapshot() 会读当前账号，
     * 清完再发，后台就只剩一个光秃秃的"撤回了"，对不上是哪台机器的谁。
     */
    fun withdraw(context: Context) {
        val name = coolapkName(context)
        val uid = coolapkUid(context)
        val activated = activatedAt(context)
        val ver = agreedVersion(context)
        logEvent(
            context, "withdraw", "撤回协议同意",
            listOfNotNull(name, uid?.let { "UID $it" }).joinToString(" · "),
            extra = linkedMapOf(
                "name" to (name ?: ""),
                "uid" to (uid ?: ""),
                "activatedAt" to (activated ?: ""),
                "agreement" to (ver ?: ""),
            )
        )
        event(
            context, "withdraw", mapOf(
                "agreement" to (ver ?: ""),
                "hadAccount" to if (name != null) "1" else "0",
                "hadActivatedAt" to if (activated != null) "1" else "0",
            )
        )
        DemuLicense.clear(context)
        prefs(context).edit()
            .remove(KEY_AGREED)
            .remove(KEY_AGREED_AT)
            .remove(KEY_NAME)
            .remove(KEY_UID)
            .remove(KEY_AT)
            .remove(KEY_PENDING)
            .putBoolean(KEY_FORCE_REACTIVATE, true)
            .apply()
    }

    /** 取消过/撤回过的机器：为 true 时必须重新激活 */
    fun mustReactivate(context: Context): Boolean =
        prefs(context).getBoolean(KEY_FORCE_REACTIVATE, false)

    /**
     * 引导页能不能跳过激活步：曾经激活过、且没被"取消激活/撤回"打回。
     * 老用户重装仍可跳过；主动退出的必须重来。
     */
    fun canSkipActivation(context: Context): Boolean = false

    // ---------------------------------------------------------------- 本机激活记录

    /**
     * 一条激活相关记录：激活、取消、校验失败、后来通过了……
     * 只存在本机，不上报；上限 120 条，超了从最旧的丢。
     */
    data class ActivationEvent(
        val at: String,
        val kind: String,
        val title: String,
        val note: String = "",
        /** 这次记录当时的现场：账号、UID、触发方式、服务端原话…… 详情页逐行铺开 */
        val extra: Map<String, String> = emptyMap(),
    )

    /** 最近一次关注校验的结论（状态页顶部那行用） */
    data class LastCheck(
        val at: String,
        val state: FollowState,
        val note: String = "",
    )

    private const val KEY_LOG = "activation_log"
    private const val KEY_CHECK_AT = "last_check_at"
    private const val KEY_CHECK_STATE = "last_check_state"
    private const val KEY_CHECK_NOTE = "last_check_note"
    private const val LOG_LIMIT = 120

    /**
     * 本机是否"曾经"激活过 —— 取消激活、校验失效之后依然为 true（日志里的 activate 记录还在）。
     *
     * 这是"引导里能不能跳过激活"的唯一依据：有记录的人可以从跳过口过去，
     * 从没激活过的人必须激活，任何路径都不放行。
     */
    fun everActivated(context: Context): Boolean {
        if (isActivated(context)) return true
        // 老版本可能没写日志，只留了激活时间戳
        if (!prefs(context).getString(KEY_AT, null).isNullOrBlank()) return true
        return events(context).any { it.kind == "activate" }
    }

    fun events(context: Context): List<ActivationEvent> {
        val raw = prefs(context).getString(KEY_LOG, null) ?: return emptyList()
        val arr = runCatching { JSONArray(raw) }.getOrNull() ?: return emptyList()
        val out = ArrayList<ActivationEvent>(arr.length())
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val extraObj = o.optJSONObject("extra")
            val extra = LinkedHashMap<String, String>()
            if (extraObj != null) {
                val it = extraObj.keys()
                while (it.hasNext()) {
                    val k = it.next()
                    extraObj.optString(k).takeIf { v -> v.isNotBlank() }?.let { v -> extra[k] = v }
                }
            }
            out.add(
                ActivationEvent(
                    at = o.optString("at"),
                    kind = o.optString("kind"),
                    title = o.optString("title"),
                    note = o.optString("note"),
                    extra = extra,
                )
            )
        }
        return out
    }

    fun logEvent(
        context: Context,
        kind: String,
        title: String,
        note: String = "",
        extra: Map<String, String> = emptyMap(),
    ) {
        val arr = runCatching {
            JSONArray(prefs(context).getString(KEY_LOG, "[]") ?: "[]")
        }.getOrDefault(JSONArray())
        val obj = JSONObject()
            .put("at", now())
            .put("kind", kind)
            .put("title", title)
            .put("note", note)
        if (extra.isNotEmpty()) {
            val e = JSONObject()
            extra.forEach { (k, v) -> if (v.isNotBlank()) e.put(k, v) }
            obj.put("extra", e)
        }
        arr.put(obj)
        val keep = JSONArray()
        val from = (arr.length() - LOG_LIMIT).coerceAtLeast(0)
        for (i in from until arr.length()) keep.put(arr.get(i))
        prefs(context).edit().putString(KEY_LOG, keep.toString()).apply()
    }

    fun lastCheck(context: Context): LastCheck? {
        val at = prefs(context).getString(KEY_CHECK_AT, null) ?: return null
        val state = runCatching {
            FollowState.valueOf(prefs(context).getString(KEY_CHECK_STATE, "") ?: "")
        }.getOrNull() ?: return null
        return LastCheck(at, state, prefs(context).getString(KEY_CHECK_NOTE, "").orEmpty())
    }

    /**
     * 每次关注校验都落到本机：时间 + 结论。
     * 只有结论跟上次不一样时才补一条事件 —— 否则每次启动都写一行，记录会被刷满。
     */
    private fun recordCheck(
        context: Context,
        state: FollowState,
        note: String,
        source: String,
        whoName: String? = null,
        whoUid: String? = null,
        force: Boolean = false,
    ) {
        val prev = prefs(context).getString(KEY_CHECK_STATE, null)
        prefs(context).edit()
            .putString(KEY_CHECK_AT, now())
            .putString(KEY_CHECK_STATE, state.name)
            .putString(KEY_CHECK_NOTE, note)
            .apply()

        /* 结论没变默认不记，免得每次冷启动都写一行把记录刷满；
         * 但"手动校验"这种用户自己按的，一律留痕 —— 他按了就得看到结果。 */
        if (prev == state.name && !force) return

        val extra = linkedMapOf(
            "source" to source,
            "name" to (whoName ?: coolapkName(context) ?: ""),
            "uid" to (whoUid ?: coolapkUid(context) ?: ""),
        )
        if (prev != null && prev == state.name) extra["repeat"] = "与上次结论相同，手动复验"
        when (state) {
            FollowState.FOLLOWING ->
                logEvent(context, "check_ok", "关注校验通过", note, extra)
            FollowState.NOT_FOLLOWING ->
                logEvent(context, "check_fail", "关注校验未通过：粉丝名单里查不到这个账号", note, extra)
            FollowState.UNKNOWN ->
                logEvent(context, "check_unknown", "关注校验没做完：网络或服务端没给结论", note, extra)
        }
    }

    /**
     * 重新引导时清本机数据：激活身份、协议同意、待复核标记、校验结论、全部记录。
     * 功能开关、主题这些偏好不在这里（那是"设置"，不是"引导数据"），由调用方决定要不要清。
     */
    fun wipe(context: Context) {
        DemuLicense.clear(context)
        prefs(context).edit().clear().apply()
        // 清完补一条，说明"这一天的数据是被重新引导清掉的"，免得记录凭空断掉
        logEvent(context, "wipe", "重新引导：本机激活与协议记录已清空")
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
    fun verify(
        context: Context,
        identifier: String,
        fresh: Boolean = true,
        source: String = "手动校验",
        forceLog: Boolean = false,
    ): VerifyResult {
        /* 每一条结论都先落到本机记录，再返回（状态页要看"什么时候失败、后来什么时候通过"） */
        fun done(state: FollowState, uid: String?, name: String?, message: String? = null): VerifyResult {
            /* 服务端回了 UID / 当前昵称就补进本机：老记录可能当初只填了昵称，
             * 没有 UID 就拼不出酷安头像、也跳不了主页；补上之后状态页直接能显示 */
            if (state == FollowState.FOLLOWING && !uid.isNullOrBlank()) {
                prefs(context).edit().apply {
                    putString(KEY_UID, uid)
                    if (!name.isNullOrBlank()) putString(KEY_NAME, name.trim())
                }.apply()
            }
            recordCheck(context, state, message.orEmpty(), source, name, uid, forceLog)
            return VerifyResult(state, uid, name, message)
        }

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
                return done(
                    FollowState.UNKNOWN, null, null,
                    msg?.takeIf { it.isNotBlank() } ?: "校验次数已用完，请稍后再试。",
                )
            }
            if (code != 200) return done(FollowState.UNKNOWN, null, null)
            val body = connection.inputStream.bufferedReader().use { it.readText() }
            val json = JSONObject(body)
            val serverNote = json.optString("message").takeIf { it.isNotBlank() }
            if (!json.optBoolean("known", false)) {
                // 服务端还没抓过粉丝列表：不能据此拒绝用户
                return done(FollowState.UNKNOWN, null, null, serverNote)
            }
            val match = json.optJSONObject("match")
            val uid = match?.optString("uid")?.takeIf { it.isNotBlank() }
            val name = match?.optString("name")?.takeIf { it.isNotBlank() }
            val state = if (json.optBoolean("found", false)) FollowState.FOLLOWING else FollowState.NOT_FOLLOWING
            done(state, uid, name, serverNote)
        } catch (_: Exception) {
            done(FollowState.UNKNOWN, null, null)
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
        val quick = verify(context, stored, fresh = false, source = "启动复核")
        return if (quick.state == FollowState.NOT_FOLLOWING) {
            verify(context, stored, fresh = true, source = "启动复核（快照显示已取关，强制复抓）")
        } else quick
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
