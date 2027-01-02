package com.demu.activation

import android.content.Context
import android.provider.Settings
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

/**
 * 激活凭证：服务端签发，客户端只负责转交和保存。
 *
 * 为什么不在本地存个布尔值就算了：改包的人反编译把判断删掉就直接进来了，服务端毫不知情。
 * 凭证必须由服务端签名，内容还绑定这台设备，删掉本地判断也伪造不出一张能用的。
 *
 * 断网策略：连续不上服务器时按本地上次成功时间宽限 [OFFLINE_GRACE_SECONDS]，不把人踢出去；
 * 但服务端明确说失效/过期/不是这台设备时立刻清掉，退回激活页。
 */
object DemuLicense {

    private const val PREFS = "demu_activation"
    private const val KEY_TOKEN = "license_token"
    private const val KEY_LAST_OK = "license_last_ok"
    private const val OFFLINE_GRACE_SECONDS = 7L * 86400L

    sealed class Result {
        data class Ok(val nickname: String?, val fan: Boolean?) : Result()
        /** 连不上服务端，但本地记录还在宽限期内，先放行 */
        object Offline : Result()
        data class Invalid(val status: String, val message: String) : Result()
    }

    /** 设备指纹：设备固有信息 + 包名取摘要，只上传摘要 */
    fun deviceId(context: Context): String {
        val androidId = runCatching {
            Settings.Secure.getString(context.contentResolver, Settings.Secure.ANDROID_ID)
        }.getOrNull().orEmpty()
        val raw = androidId + "|" + context.packageName
        val md = MessageDigest.getInstance("SHA-256").digest(raw.toByteArray())
        return md.take(8).joinToString("") { "%02x".format(it.toInt() and 0xff) }
    }

    fun token(context: Context): String? =
        prefs(context).getString(KEY_TOKEN, null)?.takeIf { it.isNotBlank() }

    /** 本地是否留有凭证。仅用于决定进不进激活页，真正的判断在 [verify] */
    fun isActivated(context: Context): Boolean = token(context) != null

    fun store(context: Context, token: String) {
        prefs(context).edit()
            .putString(KEY_TOKEN, token)
            .putLong(KEY_LAST_OK, System.currentTimeMillis() / 1000)
            .apply()
    }

    fun clear(context: Context) {
        prefs(context).edit().remove(KEY_TOKEN).remove(KEY_LAST_OK).apply()
    }

    suspend fun verify(
        context: Context,
        gateway: String = "https://bypass.handemu.com",
        fresh: Boolean = true,
    ): Result = withContext(Dispatchers.IO) {
        val token = token(context)
            ?: return@withContext Result.Invalid("no_token", "这台设备还没有激活凭证")

        val payload = JSONObject()
            .put("token", token)
            .put("device", deviceId(context))
        if (fresh) payload.put("fresh", "1")

        val body = runCatching { post("$gateway/api/license/verify", payload.toString()) }.getOrNull()
        val json = body?.let { runCatching { JSONObject(it) }.getOrNull() }

        if (json == null) {
            val now = System.currentTimeMillis() / 1000
            val last = prefs(context).getLong(KEY_LAST_OK, 0)
            return@withContext if (last > 0 && now - last < OFFLINE_GRACE_SECONDS) {
                Result.Offline
            } else {
                Result.Invalid("offline", "连不上核对服务，连上网络后再打开")
            }
        }

        if (json.optBoolean("valid", false)) {
            prefs(context).edit()
                .putLong(KEY_LAST_OK, System.currentTimeMillis() / 1000)
                .apply()
            val fan = if (json.has("fan") && !json.isNull("fan")) json.optBoolean("fan") else null
            return@withContext Result.Ok(
                json.optString("nickname").takeIf { it.isNotBlank() && it != "null" },
                fan,
            )
        }

        val status = json.optString("status").ifBlank { "invalid" }
        val message = when (status) {
            "expired" -> "凭证到期了，需要重新激活一次"
            "device_mismatch" -> "凭证不是这台手机的，要在这台手机上重新激活"
            "bad_signature" -> "凭证校验没通过，需要重新激活"
            "bad_format" -> "凭证格式不对，需要重新激活"
            // 服务端轮查发现他不在粉丝列表里了，激活作废
            "unsubscribed" -> "已经不在粉丝列表里了，激活已取消，需要重新激活一次"
            else -> "凭证无效，需要重新激活"
        }
        Result.Invalid(status, message)
    }

    private fun post(url: String, body: String): String? {
        var conn: HttpURLConnection? = null
        try {
            conn = (URL(url).openConnection() as HttpURLConnection).apply {
                connectTimeout = 10_000
                readTimeout = 20_000
                requestMethod = "POST"
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=utf-8")
                setRequestProperty("User-Agent", "DemuActivation")
                outputStream.use { it.write(body.toByteArray()) }
            }
            if (conn.responseCode == 200) {
                return conn.inputStream.bufferedReader().use { it.readText() }
            }
            return conn.errorStream?.bufferedReader()?.use { it.readText() }
        } catch (_: Throwable) {
            return null
        } finally {
            runCatching { conn?.disconnect() }
        }
    }

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}
