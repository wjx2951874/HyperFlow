package com.hyperflowplus.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * 贡献名单（远端配置）。
 *
 * 名单不烧进 APK —— 装在手机上的旧版本也能看到最新名单，改人、加版本、换头像
 * 都不用重新出包。数据挂在本项目已有的后台 `admin.handemu.com` 上，
 * 接口见 `server/contributors-worker.js`。
 *
 * 拉不到就退回上一次成功拉到的内容（存在 SharedPreferences 里），
 * 连一次都没成功过时页面显示空态 + 重试，不显示假数据。
 */

/** 一条贡献：在哪个版本、提了什么、什么时候提的、在哪个版本落地 */
data class Contribution(
    val version: String,
    val text: String,
    /** 提出/收录时间；不清楚就留空，不编日期 */
    val date: String = "",
    /** 这条在哪个版本落地或修好；空 = 还没落地 */
    val fixedVersion: String = "",
    val fixedDate: String = "",
    /** done 已落地 / partial 部分修复 / planned 还没做 */
    val state: String = "done",
)

/**
 * 反馈渠道：平台名 + 该平台 App 的包名（取本机真实图标用）+ 跳转地址 + 一句"怎么找我"。
 *
 * 不写死在页面里 —— 后台返回什么就渲染什么，以后加 B 站、抖音、小红书，
 * 只改后台一张表，手机上的旧版本立刻能看到这一行。
 */
data class FeedbackChannel(
    val label: String,
    val pkg: String,
    val url: String,
    val hint: String,
)

/**
 * 我提过的一条反馈。
 *
 * state 由后台维护（作者也可能从别的渠道代录一条），
 * 客户端只负责把它翻成人话，不自己推断进度。
 */
data class MyFeedback(
    val id: Long,
    val kind: String,
    val text: String,
    val state: String,
    val result: String,
    val version: String,
    val at: Long,
    val images: List<String>,
    /** 后台一次次点出来的进度：已收到 → 已查看 → 已立项 → 开发中 → 已完成，或 暂不采纳 */
    val progress: List<FeedbackStep> = emptyList(),
)

/** 进度里的一步：状态、当次备注、时间 */
data class FeedbackStep(
    val state: String,
    val note: String,
    val at: Long,
)

/** 一个平台账号：平台名、副标题（UID/@）、能直接打开的主页 */
data class Account(val platform: String, val sub: String, val url: String)

/** 一个人：头像、昵称、主页、他的若干条贡献 */
data class Contributor(
    val name: String,
    val handle: String,
    val avatar: String,
    val url: String,
    val contributions: List<Contribution>,
    /** 多平台身份：有哪个填哪个，详情页按有的显示 */
    val coolapk: String = "",
    val bilibili: String = "",
    val github: String = "",
) {
    /** 可跳转的平台账号（详情页、「打开主页」都按这个走） */
    val accounts: List<Account>
        get() = buildList {
            if (coolapk.isNotBlank()) add(Account("酷安", "u/$coolapk", "https://www.coolapk.com/u/$coolapk"))
            if (bilibili.isNotBlank()) add(Account("哔哩哔哩", "UID $bilibili", "https://space.bilibili.com/$bilibili"))
            if (github.isNotBlank()) add(Account("GitHub", "@$github", "https://github.com/$github"))
        }

    /** 列表里那行摘要用最近一条：v1.2.0-beta34 · 指出删除提示… */
    val latestSummary: String
        get() {
            val c = contributions.firstOrNull() ?: return handle
            return if (c.version.isBlank()) c.text else "${c.version} · ${c.text}"
        }
}

object ContributorsApi {
    /** 与激活校验同一个后台，省得再开一套域名 */
    private const val ENDPOINT = "https://admin.handemu.com/api/contributors"
    private const val PREF = "hf_contributors"
    private const val KEY_JSON = "cache_json"
    private const val KEY_CHANNELS = "cache_channels"
    private const val KEY_TIME = "cache_time"

    /**
     * 内置基线名单：GitHub 上 v1.1.0 更新日志里逐个点名的酷安用户。
     *
     * 远端接口（admin.handemu.com/api/contributors）还没部署，先拿这批垫上，
     * 免得致谢页一直空着。远端一旦拉到就以远端为准（远端可以改版本、补条目、配头像）。
     * 条目文案照 update 日志原话收敛，不替他们加戏。
     */
    private val BASELINE: List<Contributor> = listOf(
        Contributor(
            name = "Lxithral",
            handle = "酷安 UID 29830069",
            avatar = "",
            url = "https://www.coolapk.com/u/29830069",
            contributions = listOf(
                Contribution(
                    version = "v1.1.0",
                    text = "提议并协助重做了主题设置与整体界面",
                    fixedVersion = "v1.1.0",
                    state = "done",
                )
            ),
            coolapk = "29830069",
        ),
        Contributor(
            name = "巛秀儿",
            handle = "酷安 UID 1307807",
            avatar = "",
            url = "https://www.coolapk.com/u/1307807",
            contributions = listOf(
                Contribution(
                    version = "v1.0.1",
                    text = "其「互联不互通」模块在正式版阶段作为项目参考（v1.0.1 酷安发布动态已点名致谢）",
                    fixedVersion = "",
                    state = "done",
                ),
                Contribution(
                    version = "v1.1.0",
                    text = "提议并协助做了解锁时的来电流转：支持 VoIP 的设备可直接接听，不支持的自动降级成卡片通知",
                    fixedVersion = "v1.1.0",
                    state = "done",
                )
            ),
            coolapk = "1307807",
        ),
        Contributor(
            name = "柴宝柴宝",
            handle = "酷安 UID 2829150",
            avatar = "",
            url = "https://www.coolapk.com/u/2829150",
            contributions = listOf(
                Contribution(
                    version = "v1.0.1",
                    text = "其「双开通知桥」模块在正式版阶段作为项目参考（v1.0.1 酷安发布动态已点名致谢）",
                    fixedVersion = "",
                    state = "done",
                ),
                Contribution(
                    version = "v1.1.0",
                    text = "反馈双开通知流转会连带拉起主应用：用其他设备拉分身通知时会同时拉起两个微信、主微信压在上层",
                    fixedVersion = "v1.1.0",
                    state = "partial",
                )
            ),
            coolapk = "2829150",
        ),
        Contributor(
            name = "鱼浴于雨",
            handle = "酷安 UID 669124",
            avatar = "",
            url = "https://www.coolapk.com/u/669124",
            contributions = listOf(
                Contribution(
                    version = "v1.1.0",
                    text = "提议支持识别更多 Root 管理器的授权状态（KernelSU / Magisk / APatch）",
                    fixedVersion = "v1.1.0",
                    state = "done",
                )
            ),
            coolapk = "669124",
        ),
    )

    /** 解析 + 缓存。返回 null 表示这次没拿到（会自动读缓存） */
    /**
     * 同步拿一份能立刻渲染的名单：本地缓存 → 内置基线。**不发网络**。
     *
     * 之前进页面是等 refresh() 的这一次请求回来才画列表，链路一抖（连接慢、代理 503）
     * 整页就干等着，最长要等 6s 连接 + 8s 读取。现在先拿快照上屏，网络回来再静默替换。
     */
    fun snapshot(ctx: Context): List<Contributor> =
        ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE)
            .getString(KEY_JSON, null)
            ?.let { runCatching { parse(it) }.getOrNull() }
            ?: BASELINE

    fun refresh(ctx: Context): List<Contributor>? {
        val fetched = runCatching { fetch() }.getOrNull()
        if (fetched != null) {
            val ed = ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE).edit()
                .putString(KEY_JSON, fetched)
                .putLong(KEY_TIME, System.currentTimeMillis())
            // 渠道跟名单同一次请求回来，单独存一份，省一次网络往返
            runCatching { JSONObject(fetched).optJSONArray("channels")?.toString() }
                .getOrNull()?.let { ed.putString(KEY_CHANNELS, it) }
            ed.apply()
        }
        val json = fetched
            ?: ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE).getString(KEY_JSON, null)
        // 远端与缓存都没有时返回内置基线，不让页面停在空态
        return json?.let { runCatching { parse(it) }.getOrNull() } ?: BASELINE
    }

    /**
     * 在线提交建议。成功返回 null，失败返回一句能直接显示的话。
     * 后台：POST /api/contributors/submit（进待审表，采纳后人工并进名单）。
     */
    fun submit(body: JSONObject): String? {
        var conn: HttpURLConnection? = null
        return try {
            val http = (URL(ENDPOINT + "/submit").openConnection() as HttpURLConnection).apply {
                connectTimeout = 6000
                readTimeout = 10000
                requestMethod = "POST"
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=utf-8")
                setRequestProperty("Accept", "application/json")
            }
            conn = http
            http.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            val code = http.responseCode
            val raw = (if (code in 200..299) http.inputStream else http.errorStream)
                ?.bufferedReader()?.use { it.readText() }.orEmpty()
            val ok = runCatching { JSONObject(raw).optBoolean("ok") }.getOrDefault(false)
            if (code in 200..299 && ok) null
            else runCatching { JSONObject(raw).optString("error") }.getOrDefault("")
                .ifBlank { "提交失败（HTTP $code）" }
        } catch (e: Exception) {
            "网络不通，稍后再试"
        } finally {
            conn?.disconnect()
        }
    }

    /**
     * 我提过的反馈（按酷安账号 + 设备标识查）。
     *
     * 用账号而不是本地记录：卸载重装、重新激活之后，同一个账号照样能翻到
     * 之前提过的东西，作者从别处代录的那条也在里面。
     */
    fun mine(ctx: Context): List<MyFeedback> {
        val act = com.hyperflowplus.demu.DemuActivation
        val uid = act.coolapkUid(ctx).orEmpty()
        val dev = act.androidId(ctx)
        if (uid.isBlank() && dev.isBlank()) return emptyList()
        var conn: HttpURLConnection? = null
        return try {
            val q = "?uid=" + java.net.URLEncoder.encode(uid, "UTF-8") +
                "&device=" + java.net.URLEncoder.encode(dev, "UTF-8")
            val http = (URL(ENDPOINT + "/mine" + q).openConnection() as HttpURLConnection).apply {
                connectTimeout = 6000
                readTimeout = 10000
                requestMethod = "GET"
                setRequestProperty("Accept", "application/json")
            }
            conn = http
            val code = http.responseCode
            val raw = (if (code in 200..299) http.inputStream else http.errorStream)
                ?.bufferedReader()?.use { it.readText() }.orEmpty()
            val root = runCatching { JSONObject(raw) }.getOrNull() ?: return emptyList()
            val arr = root.optJSONArray("items") ?: return emptyList()
            val out = ArrayList<MyFeedback>(arr.length())
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val imgs = ArrayList<String>()
                o.optJSONArray("images")?.let { a ->
                    for (j in 0 until a.length()) imgs.add(a.optString(j))
                }
                val steps = ArrayList<FeedbackStep>()
                o.optJSONArray("progress")?.let { a ->
                    for (j in 0 until a.length()) {
                        val st = a.optJSONObject(j) ?: continue
                        steps.add(
                            FeedbackStep(
                                state = st.optString("state").ifBlank { "new" },
                                note = st.optString("note"),
                                at = st.optLong("at")
                            )
                        )
                    }
                }
                out.add(
                    MyFeedback(
                        id = o.optLong("id"),
                        kind = o.optString("kind"),
                        text = o.optString("text"),
                        state = o.optString("state").ifBlank { "new" },
                        result = o.optString("result"),
                        version = o.optString("version"),
                        at = o.optLong("at"),
                        images = imgs,
                        progress = steps
                    )
                )
            }
            out
        } catch (e: Exception) {
            emptyList()
        } finally {
            conn?.disconnect()
        }
    }

    /**
     * 反馈附图：单张上传，成功返回后台的图片 id（提交时只带 id 列表）。
     * 失败返回 null —— 调用方据此提示"图片没传上去"，而不是静默丢掉。
     * 图片落在后台的 SQLite 里，备份 hub.db 就一起带走了。
     */
    fun uploadImage(bytes: ByteArray, mime: String = "image/jpeg"): String? {
        var conn: HttpURLConnection? = null
        return try {
            val payload = JSONObject()
                .put("mime", mime)
                .put(
                    "data",
                    android.util.Base64.encodeToString(bytes, android.util.Base64.NO_WRAP)
                )
            val http = (URL(ENDPOINT + "/upload").openConnection() as HttpURLConnection).apply {
                connectTimeout = 8000
                readTimeout = 20000
                requestMethod = "POST"
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=utf-8")
                setRequestProperty("Accept", "application/json")
            }
            conn = http
            http.outputStream.use { it.write(payload.toString().toByteArray(Charsets.UTF_8)) }
            val code = http.responseCode
            val raw = (if (code in 200..299) http.inputStream else http.errorStream)
                ?.bufferedReader()?.use { it.readText() }.orEmpty()
            val o = runCatching { JSONObject(raw) }.getOrNull()
            if (code in 200..299 && o != null && o.optBoolean("ok")) {
                o.optString("id").ifBlank { null }
            } else null
        } catch (e: Exception) {
            null
        } finally {
            conn?.disconnect()
        }
    }

    /**
     * 反馈渠道。远端给了就用远端的；一次都没拉到时退回一条酷安，
     * 页面不至于连"还能去哪找我"都空着。
     */
    fun channels(ctx: Context): List<FeedbackChannel> {
        val raw = ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE)
            .getString(KEY_CHANNELS, null)
        val out = ArrayList<FeedbackChannel>()
        if (raw != null) {
            runCatching {
                val arr = JSONArray(raw)
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val label = o.optString("label").trim()
                    if (label.isEmpty()) continue
                    out.add(
                        FeedbackChannel(
                            label = label,
                            pkg = o.optString("pkg").trim(),
                            url = o.optString("url").trim(),
                            hint = o.optString("hint").trim(),
                        )
                    )
                }
            }
        }
        if (out.isEmpty()) {
            out.add(
                FeedbackChannel(
                    label = "酷安",
                    pkg = "com.coolapk.market",
                    url = "https://www.coolapk.com/u/4112338",
                    hint = "私信，或在我动态下评论",
                )
            )
        }
        return out
    }

    /** 上次成功拉取的时间，0 = 从没成功过 */
    fun cacheTime(ctx: Context): Long =
        ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE).getLong(KEY_TIME, 0L)

    private fun fetch(): String {
        var conn: HttpURLConnection? = null
        try {
            conn = (URL(ENDPOINT).openConnection() as HttpURLConnection).apply {
                connectTimeout = 6000
                readTimeout = 8000
                requestMethod = "GET"
                setRequestProperty("Accept", "application/json")
            }
            if (conn.responseCode !in 200..299) error("http ${conn.responseCode}")
            return conn.inputStream.bufferedReader().use { it.readText() }
        } finally {
            conn?.disconnect()
        }
    }

    private fun parse(raw: String): List<Contributor> {
        val root = JSONObject(raw)
        val arr: JSONArray = root.optJSONArray("people") ?: JSONArray()
        val out = ArrayList<Contributor>(arr.length())
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val name = o.optString("name").trim()
            if (name.isEmpty()) continue
            val cs = ArrayList<Contribution>()
            val ca = o.optJSONArray("contributions") ?: JSONArray()
            for (j in 0 until ca.length()) {
                val c = ca.optJSONObject(j) ?: continue
                val text = c.optString("text").trim()
                if (text.isEmpty()) continue
                cs.add(
                    Contribution(
                        version = c.optString("version").trim(),
                        text = text,
                        date = c.optString("date").trim(),
                        fixedVersion = c.optString("fixedVersion").trim(),
                        fixedDate = c.optString("fixedDate").trim(),
                        state = c.optString("state").trim().ifEmpty { "done" },
                    )
                )
            }
            val url = o.optString("url").trim()
            out.add(
                Contributor(
                    name = name,
                    handle = o.optString("handle").trim(),
                    avatar = o.optString("avatar").trim(),
                    url = url,
                    contributions = cs,
                    // 远端没写 coolapk 字段时从主页链接里捡 uid，省得两边都填
                    coolapk = o.optString("coolapk").trim().ifEmpty {
                        Regex("coolapk\\.com/u/(\\d+)").find(url)?.groupValues?.getOrNull(1) ?: ""
                    },
                    bilibili = o.optString("bilibili").trim(),
                    github = o.optString("github").trim(),
                )
            )
        }
        return out
    }

    /**
     * 头像地址：有直链就用直链，否则按平台拼。
     *
     * 酷安的头像是在网页注释里露出来的固定规则：
     *   https://avatar.coolapk.com/data/029/83/00/69_avatar_big.jpg   （uid = 29830069）
     * 也就是 uid 左补零到 8 位、每两位一段，首段前面再补一个 0。
     * 这台服务器被酷安 CDN 拦了（返回 567），但手机网络访问这个域名是通的，
     * 所以放在客户端算、客户端下，拿不到再退回名字首字。
     */
    /**
     * 头像候选地址，按优先级排。
     *
     * 酷安同一用户有好几种尺寸文件（`_avatar_big` / `_avatar_512` / `_avatar`），
     * 有的账号只存在其中一两个 —— 名单里第一个人 `_avatar_big` 取不到就是这样，
     * 别的三个人恰好都有。所以不赌单一地址，按顺序试到拿到为止。
     */
    fun avatarCandidates(c: Contributor): List<String> = buildList {
        if (c.avatar.isNotBlank()) add(c.avatar)
        if (c.github.isNotBlank()) add("https://github.com/${c.github.trim()}.png?size=140")
        if (c.coolapk.isNotBlank()) {
            val base = coolapkAvatarBase(c.coolapk)
            if (base.isNotEmpty()) {
                add("${base}_avatar_big.jpg")
                add("${base}_avatar_512.jpg")
                add("${base}_avatar.jpg")
            }
        }
    }

    fun avatarUrlOf(c: Contributor): String {
        if (c.avatar.isNotBlank()) return c.avatar
        if (c.github.isNotBlank()) return "https://github.com/${c.github.trim()}.png?size=140"
        if (c.coolapk.isNotBlank()) return coolapkAvatar(c.coolapk)
        return ""
    }

    /** 酷安 UID → 头像地址（默认大图） */
    fun coolapkAvatar(uid: String): String {
        val base = coolapkAvatarBase(uid)
        return if (base.isEmpty()) "" else "${base}_avatar_big.jpg"
    }

    /** 酷安 UID → 头像路径前缀，不含尺寸后缀 */
    fun coolapkAvatarBase(uid: String): String {
        val digits = uid.trim().filter { it.isDigit() }
        if (digits.isEmpty()) return ""
        val p = digits.padStart(8, '0')
        if (p.length != 8) return ""
        val path = "0${p.substring(0, 2)}/${p.substring(2, 4)}/${p.substring(4, 6)}/${p.substring(6, 8)}"
        return "https://avatar.coolapk.com/data/$path"
    }

    /** 进程内头像缓存：滚出屏再滚回来不重复下载 */
    private val avatarMem = HashMap<String, Bitmap?>()

    /** 下载失败过的地址，5 分钟内不再试：酷安被墙/567 时每个地址要卡 3s，四个人就是十几秒 */
    private val avatarFail = HashMap<String, Long>()

    fun loadAvatarCached(url: String): Bitmap? {
        if (url.isBlank()) return null
        avatarFail[url]?.let { if (System.currentTimeMillis() - it < 5 * 60_000L) return null }
        // 只缓存成功结果。以前连失败（null）也写进缓存，于是列表页那次网络一抖，
        // 这个人在本进程里就永远没头像了 —— 详情页进去一片空白就是这么来的。
        avatarMem[url]?.let { return it }
        val b = loadAvatar(url)
        if (b == null) {
            avatarFail[url] = System.currentTimeMillis()
            return null
        }
        avatarMem[url] = b
        return b
    }

    /** 头像：小图直接下，失败返回 null（页面画首字，不留空洞） */
    fun loadAvatar(url: String): Bitmap? {
        if (url.isBlank()) return null
        var conn: HttpURLConnection? = null
        return runCatching {
            conn = (URL(url).openConnection() as HttpURLConnection).apply {
                connectTimeout = 3000
                readTimeout = 3500
                // 酷安/CDN 会看 Referer，带上主页更像"从酷安打开的"
                setRequestProperty("Referer", "https://www.coolapk.com/")
                setRequestProperty(
                    "User-Agent",
                    "Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36 Chrome/120 Mobile Safari/537.36"
                )
            }
            if (conn!!.responseCode !in 200..299) return null
            conn!!.inputStream.use { BitmapFactory.decodeStream(it) }
        }.getOrNull().also { conn?.disconnect() }
    }
}
