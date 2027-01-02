package com.hyperflowplus

import android.app.Notification
import android.content.Context
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** 通知读取权限是否已授予（设置 → 通知使用权）。 */
fun isNotifAccessGranted(ctx: Context): Boolean {
    val flat = runCatching {
        Settings.Secure.getString(ctx.contentResolver, "enabled_notification_listeners")
    }.getOrNull() ?: return false
    return flat.split(':').any { it.startsWith(ctx.packageName) }
}

/**
 * 把微信 / QQ 的通知也收进消息页。
 *
 * 短信那条链路走的是 mms flow provider，只包含短信；应用通知根本不在里面，
 * 所以这里单独接一条通道：
 *
 *   onNotificationPosted → 白名单过滤 → 拼成与 flow 行完全相同的 k=v 行
 *   → 追加进 hf_flow_history.txt（标 hf_source=local）
 *
 * 追加而不是另建文件，是因为 persistHistory 用的 mergeFlow(old, kept) 只覆盖
 * provider 派生出来的行，历史里其它行原样保留 —— 这样显示、排序、去重、删除
 * 全部复用现有逻辑，不用再维护第二套存储和删除匹配。
 *
 * 行里的 content_title 统一加【微信】/【QQ】前缀，和短信的【阿里云】风格一致，
 * parseFlow 分组时会自动去掉这个前缀去重，同一联系人的多条通知并进同一个会话。
 */
class HFNotifListener : NotificationListenerService() {

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        val s = sbn ?: return
        val app = ALLOWED[s.packageName] ?: return

        // 常驻 / 分组摘要 / 无文本的通知不当作一条消息
        if (s.isOngoing) return
        val flags = s.notification?.flags ?: 0
        if (flags and Notification.FLAG_ONGOING_EVENT != 0) return
        if (flags and Notification.FLAG_GROUP_SUMMARY != 0) return

        val extras = s.notification?.extras ?: return
        val talker = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim().orEmpty()
        val body = (
            extras.getCharSequence(Notification.EXTRA_BIG_TEXT)
                ?: extras.getCharSequence(Notification.EXTRA_TEXT)
            )?.toString()?.trim().orEmpty()
        if (body.isEmpty()) return

        // 与「App 内消息」开关保持一致：关着就整条链路都不收，不开出第二个开关
        val prefs = getSharedPreferences("hf_prefs", Context.MODE_PRIVATE)
        if (!prefs.getBoolean("archive_app", false)) return

        val stamp = SimpleDateFormat("yyyyMMdd'T'HHmmss", Locale.US).format(Date(s.postTime))
        val cleanBody = body.replace(Regex("[\\r\\n]+"), " ").replace(",", "，")
        val cleanTitle = talker.replace(",", "，")
        val line = buildString {
            append("content_title=【").append(app).append("】").append(cleanTitle)
            append(", content_description=").append(cleanBody)
            append(", content_time=").append(stamp)
            append(", content_device_name=").append(app)
            append(", hf_source=local")
            append(", notification_ref=").append(s.key)
        }
        write(s.key, line)
    }

    /** 同一条通知被更新（新消息进来、进度变化）时用新行替换旧行，避免一条会话刷出一堆重复条目。 */
    private fun write(ref: String, line: String) {
        synchronized(FILE_LOCK) {
            runCatching {
                val f = File(filesDir, HISTORY_NAME)
                val old = if (f.exists()) f.readText() else ""
                val kept = old.lines()
                    .filterNot { it.isBlank() }
                    .filterNot { it.contains("notification_ref=$ref") }
                f.writeText((kept + line).joinToString("\n"))
            }
        }
    }

    companion object {
        /** 只收这两个应用：流的量最大，也是用户实际要跨设备看的东西。 */
        private val ALLOWED = mapOf(
            "com.tencent.mm" to "微信",
            "com.tencent.mobileqq" to "QQ",
        )
        private const val HISTORY_NAME = "hf_flow_history.txt"
        private val FILE_LOCK = Any()
    }
}
