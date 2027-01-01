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

/** 一条贡献：在哪个版本、提了什么 */
data class Contribution(
    val version: String,
    val text: String,
)

/** 一个人：头像、昵称、主页、他的若干条贡献 */
data class Contributor(
    val name: String,
    val handle: String,
    val avatar: String,
    val url: String,
    val contributions: List<Contribution>,
) {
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
            contributions = listOf(Contribution("v1.1.0", "提议并协助重做了主题设置与整体界面")),
        ),
        Contributor(
            name = "巛秀儿",
            handle = "酷安 UID 1307807",
            avatar = "",
            url = "https://www.coolapk.com/u/1307807",
            contributions = listOf(Contribution("v1.1.0", "提议并协助做了解锁时的来电流转")),
        ),
        Contributor(
            name = "柴宝柴宝",
            handle = "酷安 UID 2829150",
            avatar = "",
            url = "https://www.coolapk.com/u/2829150",
            contributions = listOf(Contribution("v1.1.0", "反馈双开通知流转会连带拉起主应用的问题")),
        ),
        Contributor(
            name = "鱼浴于雨",
            handle = "酷安 UID 669124",
            avatar = "",
            url = "https://www.coolapk.com/u/669124",
            contributions = listOf(Contribution("v1.1.0", "提议支持识别更多 Root 管理器的授权状态")),
        ),
    )

    /** 解析 + 缓存。返回 null 表示这次没拿到（会自动读缓存） */
    fun refresh(ctx: Context): List<Contributor>? {
        val fetched = runCatching { fetch() }.getOrNull()
        if (fetched != null) {
            ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE).edit()
                .putString(KEY_JSON, fetched)
                .putLong(KEY_TIME, System.currentTimeMillis())
                .apply()
        }
        val json = fetched
            ?: ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE).getString(KEY_JSON, null)
        // 远端与缓存都没有时返回内置基线，不让页面停在空态
        return json?.let { runCatching { parse(it) }.getOrNull() } ?: BASELINE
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
                cs.add(Contribution(c.optString("version").trim(), text))
            }
            out.add(
                Contributor(
                    name = name,
                    handle = o.optString("handle").trim(),
                    avatar = o.optString("avatar").trim(),
                    url = o.optString("url").trim(),
                    contributions = cs,
                )
            )
        }
        return out
    }

    /** 头像：小图直接下，失败返回 null（页面画首字，不留空洞） */
    fun loadAvatar(url: String): Bitmap? {
        if (url.isBlank()) return null
        var conn: HttpURLConnection? = null
        return runCatching {
            conn = (URL(url).openConnection() as HttpURLConnection).apply {
                connectTimeout = 5000
                readTimeout = 6000
            }
            if (conn!!.responseCode !in 200..299) return null
            conn!!.inputStream.use { BitmapFactory.decodeStream(it) }
        }.getOrNull().also { conn?.disconnect() }
    }
}
