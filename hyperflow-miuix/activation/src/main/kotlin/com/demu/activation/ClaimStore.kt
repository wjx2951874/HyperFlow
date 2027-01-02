package com.demu.activation

import android.content.Context
import org.json.JSONObject

/**
 * 待验证状态落盘。
 *
 * 为什么要存：用户点了「下一步」拿到一次验证机会，之后可能切后台、退出去再进来。
 * 如果只在内存里存，重进就重开一轮，等于给了无限次机会，也把人搞糊涂。
 * 所以这里把平台、码、到期时刻一起写进 SharedPreferences，冷启动能原样接上。
 *
 * 只有三种情况会清掉：
 *   ① 到期；② 用户自己点「换个平台」；③ 验证通过。
 * 单次验证失败**不清**，用户可以一直试到到期。
 */
object ClaimStore {

    private const val PREFS = "demu_activation"
    private const val KEY_PENDING = "claim_pending"
    private const val KEY_PLATFORM = "claim_platform"
    private const val KEY_SWITCH_USED = "claim_switch_used"
    private const val KEY_INSTALL_ID = "claim_install_id"

    data class Pending(
        /** coolapk / bilibili / douyin */
        val platform: String,
        /** 服务端发的码 */
        val code: String,
        /** 到期时刻（毫秒，服务端给的绝对时间） */
        val expiresAt: Long,
        /** 总时长（秒），用来算进度 */
        val ttlSeconds: Int,
        /** 这次绑定的内容 id（作品/动态）；空表示任意一条 */
        val oid: String,
        /** 用户填的账号，回到这一页时要显示 */
        val account: String,
    ) {
        fun remainingMs(now: Long = System.currentTimeMillis()): Long {
            val left = expiresAt - now
            return if (left < 0L) 0L else left
        }

        fun isExpired(now: Long = System.currentTimeMillis()): Boolean = remainingMs(now) <= 0L
    }

    fun save(context: Context, pending: Pending) {
        val json = JSONObject()
            .put("platform", pending.platform)
            .put("code", pending.code)
            .put("expiresAt", pending.expiresAt)
            .put("ttl", pending.ttlSeconds)
            .put("oid", pending.oid)
            .put("account", pending.account)
        prefs(context).edit()
            .putString(KEY_PENDING, json.toString())
            .putString(KEY_PLATFORM, pending.platform)
            .apply()
    }

    /** 读出来时如果已经过期，顺手清掉并返回 null，避免界面拿到一张死券 */
    fun load(context: Context): Pending? {
        val raw = prefs(context).getString(KEY_PENDING, null) ?: return null
        val json = runCatching { JSONObject(raw) }.getOrNull() ?: run {
            clear(context)
            return null
        }
        val pending = runCatching {
            Pending(
                platform = json.getString("platform"),
                code = json.getString("code"),
                expiresAt = json.getLong("expiresAt"),
                ttlSeconds = json.optInt("ttl", 600),
                oid = json.optString("oid"),
                account = json.optString("account"),
            )
        }.getOrNull() ?: run {
            clear(context)
            return null
        }
        if (pending.isExpired()) {
            clear(context)
            return null
        }
        return pending
    }

    fun clear(context: Context) {
        prefs(context).edit().remove(KEY_PENDING).apply()
    }

    /** 记住用户上次选的平台，下次进来默认选中它（不代表跳过选择） */
    fun savePlatform(context: Context, platform: String) {
        prefs(context).edit().putString(KEY_PLATFORM, platform).apply()
    }

    fun lastPlatform(context: Context): String? =
        prefs(context).getString(KEY_PLATFORM, null)?.takeIf { it.isNotBlank() }

    // ---- 换号次数 ----
    // 一次激活流程里最多换几次号。换号会把这一轮的验证作废、重新发一张，
    // 所以得有个上限，不能让人一直换着试。回到第一步（这一轮结束）时清零。

    const val SWITCH_LIMIT = 2

    fun switchLeft(context: Context): Int =
        (SWITCH_LIMIT - prefs(context).getInt(KEY_SWITCH_USED, 0)).coerceAtLeast(0)

    /** 用掉一次换号，返回还剩几次 */
    fun consumeSwitch(context: Context): Int {
        val p = prefs(context)
        val next = (p.getInt(KEY_SWITCH_USED, 0) + 1).coerceAtMost(SWITCH_LIMIT)
        p.edit().putInt(KEY_SWITCH_USED, next).apply()
        return (SWITCH_LIMIT - next).coerceAtLeast(0)
    }

    fun resetSwitches(context: Context) {
        prefs(context).edit().remove(KEY_SWITCH_USED).apply()
    }

    /**
     * 这台设备的安装指纹。
     *
     * 同一个账号只让一台设备占着验证，靠"设备名"判断是不够的——同型号手机
     * 报上来的名字一模一样（学校里一堆 Xiaomi 15），会互相顶掉。所以再挂一段
     * 装机时生成的随机串，服务端只当它是不可拆的字符串。
     */
    fun installId(context: Context): String {
        val p = prefs(context)
        val cur = p.getString(KEY_INSTALL_ID, null)
        if (!cur.isNullOrBlank()) return cur
        // 优先用安卓 ID：Android 8 起它是按「应用签名 + 用户 + 设备」派生的，
        // 同型号的机器也不会撞，清数据重装还基本不变，比自造随机串稳。
        val androidId = runCatching {
            android.provider.Settings.Secure.getString(
                context.applicationContext.contentResolver,
                android.provider.Settings.Secure.ANDROID_ID,
            )
        }.getOrNull()?.trim()?.lowercase()
        // 9774d56d682e549c 是早年一批机型的固定值，拿到它等于没有
        val usable = !androidId.isNullOrBlank() && androidId != "9774d56d682e549c"
        val id = if (usable) {
            "a$androidId"
        } else {
            java.util.UUID.randomUUID().toString().replace("-", "").take(12)
        }
        p.edit().putString(KEY_INSTALL_ID, id).apply()
        return id
    }

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}
