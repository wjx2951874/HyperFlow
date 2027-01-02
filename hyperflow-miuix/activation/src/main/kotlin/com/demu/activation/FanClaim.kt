package com.demu.activation

import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

/**
 * 粉丝激活客户端（对接 bypass.handemu.com 粉丝闸门）。
 *
 * 两步验证：
 *   ① [verify]  查这个号是不是作者的粉丝
 *   ② [start]   是粉丝才发一个待验证标记（10 分钟有效）
 *   ③ [check]   让用户去作者视频下面**随便留一句话**，回来点验证；
 *               服务端认「这个 uid 在发码之后、10 分钟之内发的新评论」，
 *               跟评论内容无关，所以用户不用抄任何东西。
 *
 * 三态原则沿用：只有明确 false 才提示"不是粉丝"，通道异常一律 UNKNOWN 要求重试。
 */
object FanClaim {

    const val DEFAULT_BASE = "https://bypass.handemu.com"

    /**
     * 闸门要求每个请求带这把钥匙（服务端 GATE_KEY）。
     * 它只挡住「随手拼个 URL 来刷」的人，真正拦住冒用的还是留言验证那一步，
     * 所以放在客户端里没有额外风险。
     */
    const val GATE_KEY = "demu1795854387gate"

    /** 抖音：要用户去评论的那条作品（作者自己的作品） */
    const val DOUYIN_AWEME_ID = "7629988705315097777"

    enum class State { FAN, NOT_FAN, UNKNOWN }

    data class VerifyResult(
        val state: State,
        val uid: String? = null,
        val nickname: String? = null,
        val relation: String? = null,
        val message: String? = null,
        /** 这个平台到底有没有真查过粉丝关系；false 时 state 一定是 UNKNOWN */
        val checked: Boolean = true,
        /** 服务端明确说这条通道没开/读不到：界面直接写「暂未开放」，别让人反复重试 */
        val unavailable: Boolean = false,
    )

    data class Started(val code: String, val expiresAt: Long, val ttlSeconds: Int, val hint: String)

    /** 发码结果：失败时带上服务端给的状态和原因（限流、平台关了、没配验证内容） */
    data class StartResult(
        val started: Started? = null,
        val message: String? = null,
        val status: String? = null,
        /** status == busy 时是哪台设备占着这个号 */
        val busyDevice: String? = null,
        /** 那台设备还剩多少秒 */
        val busyLeft: Int = 0,
    )

    data class CheckResult(
        val verified: Boolean,
        val status: String? = null,
        val nickname: String? = null,
        val matched: String? = null,
        val message: String? = null,
        /** 通过时服务端同时签发的设备凭证，存下来下次启动用它证明身份 */
        val license: String? = null,
        /** 这一轮在评论区一共扫了多少条，只在没命中时给，用来区分"没扫到"和"扫了但不是你" */
        val scanned: Int? = null,
    )

    /**
     * 从用户输入里抽出可查询的标识。
     *
     * 三个平台的主页链接长得完全不一样，所以按平台各拆各的：
     *   酷安        https://www.coolapk.com/u/4112338         → 4112338
     *   哔哩哔哩    https://space.bilibili.com/3546562049345912 → 3546562049345912
     *   抖音        https://www.douyin.com/user/MS4wLjAB...    → MS4wLjAB...
     *
     * 抽不出来就原样当昵称/号去查，服务端会自己决定能不能认。
     */
    fun extract(input: String, platform: String = "douyin"): String {
        val v = input.trim()
        return when (platform) {
            "coolapk" -> {
                Regex("""/u/(\d+)""").find(v)?.groupValues?.get(1)
                    // 只有整串就是数字才算 UID。以前这里是「串里出现 5 位以上数字就抠出来」，
                    // 结果昵称 sun2951874 被抠成 2951874 去查，必然查不到（用户截图里"没有查到2951874"）
                    ?: Regex("""^(\d{5,})$""").find(v)?.groupValues?.get(1)
                    ?: v
            }

            "bilibili" -> {
                Regex("""space\.bilibili\.com/(\d+)""").find(v)?.groupValues?.get(1)
                    ?: Regex("""bilibili\.com/(\d+)""").find(v)?.groupValues?.get(1)
                    ?: Regex("""^(\d{5,})$""").find(v)?.groupValues?.get(1)
                    ?: v
            }

            else -> {
                Regex("""sec_uid=([A-Za-z0-9_-]+)""").find(v)?.groupValues?.get(1)
                    ?: Regex("""/user/([A-Za-z0-9_-]{20,})""").find(v)?.groupValues?.get(1)
                    ?: Regex("""douyin\.com/([A-Za-z0-9_.-]+)""").find(v)?.groupValues?.get(1)
                    ?: v
            }
        }
    }

    /**
     * 短链和分享文案先展开再解析。
     *
     * 平台分享出来常常是 b23.tv/xxxx、v.douyin.com/xxxx 这种短链，
     * 或者是「复制打开抖音… https://v.douyin.com/xxx」一整段话。
     * 直接正则只能拿到短链里的随机串，拿去查必然查不到，所以先跟一次重定向。
     */
    suspend fun extractDeep(input: String, platform: String = "douyin"): String {
        val direct = extract(input, platform)
        if (direct != input.trim()) return direct

        val url = Regex("""https?://[^\s，。、）)】\u3000]+""").find(input)?.value ?: return direct
        val short = url.contains("b23.tv") || url.contains("v.douyin.com") ||
            url.contains("t.cn") || url.contains("douyin.com/share")
        if (!short) return direct

        val real = withContext(Dispatchers.IO) { followRedirect(url) } ?: return direct
        val again = extract(real, platform)
        return if (again != real) again else direct
    }

    /** 最多跟 4 跳重定向拿最终地址，失败返回 null。 */
    private fun followRedirect(start: String): String? = runCatching {
        var cur = start
        repeat(4) {
            val c = URL(cur).openConnection() as HttpURLConnection
            c.instanceFollowRedirects = false
            c.connectTimeout = 6000
            c.readTimeout = 6000
            c.requestMethod = "GET"
            c.setRequestProperty(
                "User-Agent",
                "Mozilla/5.0 (Linux; Android 14; PKC110) AppleWebKit/537.36 Chrome/120.0 Mobile Safari/537.36",
            )
            val code = c.responseCode
            val loc = c.getHeaderField("Location")
            runCatching { c.inputStream?.close() }
            c.disconnect()
            if (code in 300..399 && !loc.isNullOrBlank()) cur = loc else return cur
        }
        cur
    }.getOrNull()

    suspend fun verify(
        input: String,
        platform: String = "douyin",
        baseUrl: String = DEFAULT_BASE,
        path: String = "/api/verify",
    ): VerifyResult = withContext(Dispatchers.IO) {
        val id = extractDeep(input, platform)
        if (id.isEmpty()) return@withContext VerifyResult(State.UNKNOWN, message = "先把账号或者主页链接填一下")

        val url = baseUrl.trimEnd('/') + path + "?platform=" + URLEncoder.encode(platform, "UTF-8") +
            "&uid=" + URLEncoder.encode(id, "UTF-8")
        val body = runCatching { get(url) }.getOrElse {
            return@withContext VerifyResult(State.UNKNOWN, message = "连不上核对服务" + GateEndpoints.errorLine()?.let { "（$it）" }.orEmpty() + "，检查网络后重试")
        }
        if (body == null) return@withContext VerifyResult(State.UNKNOWN, message = "核对服务暂时不可用，稍后再试")

        val json = runCatching { JSONObject(body) }.getOrNull()
            ?: return@withContext VerifyResult(State.UNKNOWN, message = "服务返回异常，稍后再试")
        if (json.optString("status") == "unavailable" || !json.optBoolean("ok", false)) {
            return@withContext VerifyResult(
                State.UNKNOWN,
                message = json.optString("message").ifBlank { "核对通道暂时不可用，稍后再试" },
                unavailable = true,
            )
        }
        // checked=false：这个平台压根没有能查粉丝关系的通道。
        // 这时不能当成"不是粉丝"，也不能假装查过——照实往回带，界面会说明然后靠留言验证。
        val checked = json.optBoolean("checked", true)
        VerifyResult(
            state = if (!checked) State.UNKNOWN else if (json.optBoolean("is_fan", false)) State.FAN else State.NOT_FAN,
            // 服务端可能把昵称换成了真 UID，后续发码、核对都用它，别拿昵称去比对评论作者
            uid = json.optString("uid").takeIf { it.isNotBlank() && it != "null" },
            nickname = json.optString("nickname").takeIf { it.isNotBlank() && it != "null" },
            relation = json.optString("relation").takeIf { it.isNotBlank() && it != "null" },
            message = json.optString("message").takeIf { it.isNotBlank() && it != "null" },
            checked = checked,
        )
    }

    /**
     * 要一张待验证标记。查哪条内容由服务端按平台配置决定（后台可改），
     * 客户端只报「我是哪个平台的哪个号」。
     */
    suspend fun start(
        uid: String,
        platform: String,
        device: String = "",
        takeover: Boolean = false,
        baseUrl: String = DEFAULT_BASE,
        path: String = "/api/claim/start",
    ): StartResult = withContext(Dispatchers.IO) {
        val payload = JSONObject()
            .put("platform", platform)
            .put("uid", uid)
        // 带上设备名：同一个号只让一台设备占着，另一台来要能说清是哪台在用
        if (device.isNotBlank()) payload.put("device", device)
        if (takeover) payload.put("takeover", true)
        val body = runCatching { post(baseUrl.trimEnd('/') + path, payload.toString()) }.getOrNull()
            ?: return@withContext StartResult(message = "连不上核对服务，检查网络后重试")
        val json = runCatching { JSONObject(body) }.getOrNull()
            ?: return@withContext StartResult(message = "服务返回异常，稍后再试")
        if (!json.optBoolean("ok", false)) {
            val serverMsg = json.optString("message").takeIf { it.isNotBlank() && it != "null" }
            return@withContext StartResult(
                message = serverMsg ?: "没能生成验证，稍后再试",
                status = json.optString("status").takeIf { it.isNotBlank() && it != "null" },
                busyDevice = json.optString("device").takeIf { it.isNotBlank() && it != "null" },
                busyLeft = json.optInt("left", 0),
            )
        }
        StartResult(
            started = Started(
                code = json.optString("code"),
                expiresAt = json.optLong("expires") * 1000L,
                ttlSeconds = json.optInt("ttl", 600),
                hint = json.optString("hint"),
            ),
        )
    }

    suspend fun check(
        code: String,
        device: String,
        platform: String = "douyin",
        baseUrl: String = DEFAULT_BASE,
        path: String = "/api/claim/check",
    ): CheckResult = withContext(Dispatchers.IO) {
        val payload = JSONObject().put("platform", platform).put("code", code)
        // 带上设备指纹，服务端会把凭证锁死在这台机器上
        if (device.isNotBlank()) payload.put("device", device)
        val body = runCatching { post(baseUrl.trimEnd('/') + path, payload.toString()) }.getOrNull()
            ?: return@withContext CheckResult(
                false, "unavailable",
                // 把最后一个入口的底层原因带上：超时、DNS、证书不对，一眼分得清
                message = "连不上核对服务" + GateEndpoints.errorLine()?.let { "（$it）" }.orEmpty() + "，稍后再试",
            )
        val json = runCatching { JSONObject(body) }.getOrNull()
            ?: return@withContext CheckResult(false, "unavailable", message = "服务返回异常，稍后再试")

        if (json.optBoolean("ok", false) && json.optBoolean("verified", false)) {
            return@withContext CheckResult(
                verified = true,
                nickname = json.optString("nickname").takeIf { it.isNotBlank() && it != "null" },
                matched = json.optString("matched").takeIf { it.isNotBlank() && it != "null" },
                license = json.optString("license").takeIf { it.isNotBlank() && it != "null" },
            )
        }
        // 闸门有些分支回的是 {"ok":false,"error":"unknown_code"}（键叫 error 不是 status），
        // 只认 status 会把"码已失效"错报成"暂时核对不了"，所以两个键都看。
        val status = json.optString("status").ifBlank { json.optString("error") }.ifBlank { "unknown" }
        val msg = when (status) {
            "code_not_found" -> "还没在评论区找到你的新留言。发完等几秒再点一次，记住要在 10 分钟内。"
            "already_used" -> "这次验证已经用掉了，重新点一次「激活」拿新的验证机会。"
            "expired" -> "超过 10 分钟了，重新点一次「激活」再走一遍。"
            "uid_mismatch" -> "评论区找到了，但留言的不是你填的这个账号。"
            "unknown_code" -> "这次验证已经失效了（可能在另一台设备上重新开始了），回去重新点一次激活。"
            "unavailable" -> json.optString("message").ifBlank { "读评论区暂时失败，稍后再试。" }
            "rate_limited" -> json.optString("message").ifBlank { "点太多次了，等几分钟再试。" }
            else -> json.optString("message").ifBlank { "暂时核对不了，稍后再试。" }
        }
        CheckResult(false, status, message = msg, scanned = json.optInt("scanned", -1).takeIf { it >= 0 })
    }

    data class Profile(val nickname: String?, val avatar: String?)

    /**
     * 尽力问一下这个号是谁，只为在界面上让他自己认一眼「是不是我」。
     * 拿不到返回 null，界面上退回显示他填的号本身——这一步不参与任何判定。
     */
    suspend fun who(
        platform: String,
        uid: String,
        baseUrl: String = DEFAULT_BASE,
        path: String = "/api/who",
    ): Profile? = withContext(Dispatchers.IO) {
        if (uid.isBlank()) return@withContext null
        val url = baseUrl.trimEnd('/') + path + "?platform=" + URLEncoder.encode(platform, "UTF-8") +
            "&uid=" + URLEncoder.encode(uid, "UTF-8")
        val body = runCatching { get(url) }.getOrNull() ?: return@withContext null
        val json = runCatching { JSONObject(body) }.getOrNull() ?: return@withContext null
        if (!json.optBoolean("ok", false)) return@withContext null
        Profile(
            nickname = json.optString("nickname").takeIf { it.isNotBlank() && it != "null" },
            avatar = json.optString("avatar").takeIf { it.isNotBlank() && it != "null" },
        )
    }

    private fun get(url: String): String? = request(url, null)

    private fun post(url: String, body: String): String? = request(url, body)

    /**
     * 换入口重试：同一个 path，先走记住的那个，再挨个试候选。
     * 只有"连接都没建起来"才算这条入口不行；能拿到响应（哪怕是 4xx）就算它通，记住它。
     */
    private fun request(url: String, body: String?): String? {
        val path = GateEndpoints.pathOf(url)
        for (base in GateEndpoints.order()) {
            val full = base.trimEnd('/') + path
            val got = attempt(full, body)
            if (got != null) {
                GateEndpoints.remember(base)
                return got
            }
        }
        return null
    }

    /** 打一个具体地址；连接层面失败返回 null，并把原因留下来 */
    private fun attempt(url: String, body: String?): String? {
        var conn: HttpURLConnection? = null
        try {
            conn = (URL(url).openConnection() as HttpURLConnection).apply {
                // 网关（香港 caddy）到抓取节点走 Tailscale 直连，抖动时它自己最长要 12 秒
                // 才判超时再回中继。客户端如果 10 秒就断，用户看到的是"核对服务不可用"，
                // 其实服务下一秒就回来了。所以客户端要等得比网关久。
                // 连上香港 caddy 通常 200ms 内，6 秒建不起来就是真断了；候选入口最多试三条，
                // 单条都等 20 秒的话三条加起来就半分钟，用户看到的就是"没反应"。
                // 读超时留 22 秒：闸门自己在算最多 5 秒，加上香港—上海那一跳，22 秒够用且不至于卡死。
                connectTimeout = 6_000
                readTimeout = 22_000
                requestMethod = if (body == null) "GET" else "POST"
                setRequestProperty("User-Agent", "DemuLightAlbum-fanclaim")
                setRequestProperty("x-gate-key", GATE_KEY)
                if (body != null) {
                    doOutput = true
                    setRequestProperty("Content-Type", "application/json; charset=utf-8")
                    outputStream.use { it.write(body.toByteArray()) }
                }
            }
            val code = conn.responseCode
            if (code == 200) {
                return conn.inputStream.bufferedReader().use { it.readText() }
            }
            // 401/500 也把响应体交给上层判断，避免丢掉 status:unavailable 这类语义
            val err = conn.errorStream?.bufferedReader()?.use { it.readText() }
            // 网关 5xx 回来的是 HTML 或空响应（502 页面被拦、504 超时），上层按 JSON 解析会失败，
            // 只能笼统说"服务返回异常"。这里补一条带状态码的说明，出问题一眼能看出是网关还是没网。
            if (err.isNullOrBlank() || !err.trimStart().startsWith("{")) {
                return "{\"ok\":false,\"status\":\"gateway\",\"message\":\"核对服务正忙（HTTP " + code +
                    "），过一会儿再试\"}"
            }
            return err
        } catch (t: Throwable) {
            GateEndpoints.noteError(t.javaClass.simpleName + ": " + (t.message ?: "连接失败"))
            return null
        } finally {
            runCatching { conn?.disconnect() }
        }
    }
}
