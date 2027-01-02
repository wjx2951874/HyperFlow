package com.demu.activation

import android.content.Context
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * 平台开关：哪些平台的激活入口现在开着。
 *
 * 为什么要有：有时候只想放一两个平台，其余的先关掉。关掉之后客户端不该还
 * 把人往那条路上引，更不该继续摆出作者在那个平台的账号和主页。
 *
 * 取用顺序：内存里拿到的最新 > 上次存下来的 > 全开。
 * 断网时沿用上次的，免得一没网就把入口全锁死；从来没拉到过就按全开，
 * 因为这时候更可能是「服务端没配」而不是「故意关了」。
 */
object ActivationSwitch {

    private const val PREFS = "demu_activation"
    private const val KEY_CACHE = "activation_switch"
    private const val KEY_AT = "activation_switch_at"

    /** 没拉到时用这个：全开 */
    fun allOpen(platforms: List<PlatformSpec> = DemuPlatforms.ALL): Map<String, Boolean> =
        platforms.associate { it.id to true }

    fun cached(context: Context, platforms: List<PlatformSpec> = DemuPlatforms.ALL): Map<String, Boolean> {
        val base = allOpen(platforms)
        val raw = runCatching {
            context.applicationContext
                .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .getString(KEY_CACHE, null)
        }.getOrNull() ?: return base
        val json = runCatching { JSONObject(raw) }.getOrNull() ?: return base
        return base.mapValues { (id, fallback) -> json.optBoolean(id, fallback) }
    }

    fun save(context: Context, map: Map<String, Boolean>) {
        val json = JSONObject()
        map.forEach { (k, v) -> json.put(k, v) }
        runCatching {
            context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_CACHE, json.toString())
                .putLong(KEY_AT, System.currentTimeMillis())
                .apply()
        }
    }

    /**
     * 去服务端问一次。拿不到就返回 null——调用方保持原样，不要当成「全关」。
     * [baseUrl] 是网关地址，形如 https://bypass.handemu.com。
     */
    /** 一次拉回来的东西：开关 + 后台改过的页面文案。 */
    data class Remote(
        val platforms: Map<String, Boolean>,
        val copy: Map<String, String>,
        /** 接口参数（基址、各条路径），可为空 */
        val api: org.json.JSONObject? = null,
    )

    fun fetch(
        baseUrl: String,
        platforms: List<PlatformSpec> = DemuPlatforms.ALL,
        path: String = "/api/activation/config",
    ): Remote? {
        val url = baseUrl.trimEnd('/') + path
        val conn = runCatching { URL(url).openConnection() as HttpURLConnection }.getOrNull() ?: return null
        return try {
            conn.requestMethod = "GET"
            conn.connectTimeout = 8000
            conn.readTimeout = 8000
            conn.setRequestProperty("User-Agent", "DemuActivation-switch")
            if (conn.responseCode != 200) return null
            val text = conn.inputStream.bufferedReader().use { it.readText() }
            val json = runCatching { JSONObject(text) }.getOrNull() ?: return null
            if (!json.optBoolean("ok", false)) return null
            val inMap = json.optJSONObject("platforms") ?: return null
            val switches = platforms.associate { spec -> spec.id to inMap.optBoolean(spec.id, true) }
            val copyObj = json.optJSONObject("copy")
            val copy = mutableMapOf<String, String>()
            copyObj?.keys()?.forEach { k ->
                val v = copyObj.optString(k)
                if (v.isNotBlank()) copy[k] = v
            }
            Remote(switches, copy, json.optJSONObject("api"))
        } catch (_: Throwable) {
            null
        } finally {
            runCatching { conn.disconnect() }
        }
    }
}
