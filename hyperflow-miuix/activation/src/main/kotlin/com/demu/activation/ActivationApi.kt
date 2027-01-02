package com.demu.activation

import android.content.Context
import org.json.JSONObject

/**
 * 接口参数也能远程改。
 *
 * 换域名、搬服务器、接口加前缀，这些以前都要发版；老版本装着的用户就只能干瞪眼。
 * 这里把基址和各条接口路径都做成可覆盖的：后台改一次，所有版本下一次刷新就跟着走。
 */
object ActivationApi {

    private const val PREFS = "demu_activation"
    private const val KEY_CACHE = "activation_api"

    data class Endpoints(
        /** 网关基址，形如 https://bypass.handemu.com */
        val base: String = FanClaim.DEFAULT_BASE,
        val verify: String = "/api/verify",
        val start: String = "/api/claim/start",
        val check: String = "/api/claim/check",
        val who: String = "/api/who",
        val config: String = "/api/activation/config",
    ) {
        fun verifyUrl(platform: String, uid: String): String =
            base.trimEnd('/') + verify + "?platform=" + enc(platform) + "&uid=" + enc(uid)

        private fun enc(s: String): String = java.net.URLEncoder.encode(s, "UTF-8")
    }

    val defaults = Endpoints()

    fun cached(context: Context): Endpoints {
        val raw = runCatching {
            context.applicationContext
                .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .getString(KEY_CACHE, null)
        }.getOrNull() ?: return defaults
        val json = runCatching { JSONObject(raw) }.getOrNull() ?: return defaults
        return parse(json) ?: defaults
    }

    fun save(context: Context, remote: JSONObject) {
        runCatching {
            context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_CACHE, remote.toString())
                .apply()
        }
    }

    /** 只认字符串且非空的字段，别让一个 null 把整条路线打歪。 */
    fun parse(json: JSONObject): Endpoints? {
        if (json.length() == 0) return null
        fun pick(k: String, fallback: String): String =
            json.optString(k).takeIf { it.isNotBlank() } ?: fallback
        return Endpoints(
            base = pick("base", defaults.base),
            verify = pick("verify", defaults.verify),
            start = pick("start", defaults.start),
            check = pick("check", defaults.check),
            who = pick("who", defaults.who),
            config = pick("config", defaults.config),
        )
    }
}
