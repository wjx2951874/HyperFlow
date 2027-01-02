package com.demu.activation

import android.content.Context
import org.json.JSONObject

/**
 * 页面文案的远程覆盖层。
 *
 * 规则、步骤、提示这类字写在包里，就等于「不发版改不动」——
 * 真出了规则变化，老版本还在照着旧话讲。所以这里留一套键值：
 * 后台 `/api/activation/config` 的 copy 字段改一条，App 下一次刷新就照着新的画。
 *
 * 内置默认照样留一份：后台没配到的键、断网、第一次装，都用它兜底，界面不会空。
 */
object ActivationCopy {

    private const val PREFS = "demu_activation"
    private const val KEY_CACHE = "activation_copy"

    /** 与后台的键名一一对应，别单方面改名。 */
    private val baseDefaults: Map<String, String> = mapOf(
        "rule1" to "① 激活绑定本人账号与本机设备，仅限本人使用，不得转借、代激活或转卖。",
        "rule2" to "② 不要使用他人账号验证。账号与设备均留有记录，查实即取消资格。",
        "rule3" to "③ 激活后请保持关注。后台会定期轮查粉丝名单，核对到已经不在名单里时，激活自动取消。",
        "next1" to "点下一步，这边先核对你有没有关注作者。",
        "next2" to "核对通过后会给一串验证码，把它发到作者任意一条{talkAt}下，或者直接私信作者。",
        "next3" to "发完回来点验证，这边核对到就激活了；验证码 10 分钟内有效。",
        "fail_title" to "未检测到你的留言",
        "fail_body" to "评论区翻了一遍，还没看见你发的那句。刚发的可能要多等几秒。",
        "claim_note" to "这次没有核对关注状态，通过这条消息确认身份即可。",
        // ---- 页面骨架：标题、分区名、按钮字样，后台都能改 ----
        "rules_title" to "激活规则",
        "rules_head" to "资格与账号、设备绑定",
        "rules" to """["① 激活绑定本人账号与本机设备，仅限本人使用，不得转借、代激活或转卖。","② 不要使用他人账号验证。账号与设备均留有记录，查实即取消资格。","③ 激活后请保持关注。后台会定期轮查粉丝名单，核对到已经不在名单里时，激活自动取消。"]""",
        "steps_title" to "激活步骤",
        "start_steps_title" to "激活步骤",
        "start_steps" to """["挑一个还开着的平台，三个都能用，选错了随时能换。","填你自己的账号点下一步：先核对关注状态，通过后给一串验证码。","把验证码发到作者任意一条内容下或私信作者，回来点验证就完事。"]""",
        "section_author" to "作者",
        "section_platform" to "{platform}这边",
        "next_title" to "接下来的操作",
        "claim_title" to "完成验证",
        "countdown_hint" to "请在倒计时内完成发送",
        "claim_pending" to "等待验证",
        "claim_checking" to "验证中",
        "btn_next" to "下一步",
        "next" to """["点下一步，这边先核对你有没有关注作者。","核对通过后会给一串验证码，把它发到作者任意一条{talkAt}下，或者直接私信作者。","发完回来点验证，这边核对到就激活了；验证码 10 分钟内有效。"]""",
        "btn_checking" to "正在核对…",
        "btn_verify" to "验证",
        "btn_verifying" to "正在验证…",
        "btn_restart" to "重新开始",
        "btn_home" to "去主页 ↗",
        "btn_unavailable" to "暂未开放",
        // ---- 流程参数（激活逻辑本身也能远程调） ----
        "require_fan" to "1",
        "switch_times" to "",
    )

    /** 默认文案 = 固定几条 + 各平台自己的三步（来自 PlatformSpec，不再抄一遍）。 */
    fun defaults(platforms: List<PlatformSpec> = DemuPlatforms.ALL): Map<String, String> {
        val m = baseDefaults.toMutableMap()
        platforms.forEach { spec ->
            spec.steps.forEachIndexed { i, line -> m["${spec.id}_step${i + 1}"] = line }
        }
        return m
    }

    /** 默认 ⊕ 上次从后台拿到的覆盖值。读盘失败就当没配过。 */
    fun cached(context: Context, platforms: List<PlatformSpec> = DemuPlatforms.ALL): Map<String, String> {
        val out = defaults(platforms).toMutableMap()
        val raw = runCatching {
            context.applicationContext
                .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .getString(KEY_CACHE, null)
        }.getOrNull() ?: return out
        val json = runCatching { JSONObject(raw) }.getOrNull() ?: return out
        json.keys().forEach { k ->
            val v = json.optString(k)
            // 空串在后台的意思就是「删掉这条、回到默认」，所以不能拿它覆盖
            if (v.isNotBlank()) out[k] = v
        }
        return out
    }

    fun save(context: Context, remote: Map<String, String>) {
        val json = JSONObject()
        remote.forEach { (k, v) -> if (v.isNotBlank()) json.put(k, v) }
        runCatching {
            context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_CACHE, json.toString())
                .apply()
        }
    }

    /** 把 {platform}、{talkAt} 这类占位换掉；没有平台上下文就原样返回。 */
    private fun fill(raw: String, platform: PlatformSpec?): String {
        if ('{' !in raw) return raw
        val spec = platform ?: return raw
        return raw
            .replace("{platform}", spec.name)
            .replace("{talkAt}", spec.talkAt)
            .replace("{authorTag}", spec.authorTag)
            .replace("{id}", spec.id)
    }

    /** 取一条文案，顺手把 {platform} 这类占位换掉。 */
    fun text(
        copy: Map<String, String>,
        key: String,
        platforms: List<PlatformSpec> = DemuPlatforms.ALL,
        platform: PlatformSpec? = null,
    ): String {
        val raw = copy[key] ?: defaults(platforms)[key] ?: ""
        return fill(raw, platform)
    }

    /** 取一组文案：值写成 JSON 数组就按数组来，条数也能变（规则从三条改成四条不用发版）。 */
    fun list(
        copy: Map<String, String>,
        key: String,
        platforms: List<PlatformSpec> = DemuPlatforms.ALL,
        platform: PlatformSpec? = null,
    ): List<String> {
        val raw = copy[key] ?: defaults(platforms)[key] ?: return emptyList()
        // 数组里的条目同样要换占位：「去{platform}{talkAt}下发」这句之前就在这漏掉了
        val arr = runCatching { org.json.JSONArray(raw) }.getOrNull()
        if (arr != null) {
            return (0 until arr.length()).mapNotNull { i ->
                fill(arr.optString(i), platform).takeIf { it.isNotBlank() }
            }
        }
        // 不是数组就当成用换行分隔，后台随手贴几行也能用
        return raw.split("\n").map { fill(it.trim(), platform) }.filter { it.isNotEmpty() }
    }

    fun flag(
        copy: Map<String, String>,
        key: String,
        fallback: Boolean,
        platforms: List<PlatformSpec> = DemuPlatforms.ALL,
    ): Boolean {
        val raw = (copy[key] ?: defaults(platforms)[key])?.trim()?.lowercase()
        return when (raw) {
            "1", "true", "yes", "on" -> true
            "0", "false", "no", "off" -> false
            else -> fallback
        }
    }

    fun number(
        copy: Map<String, String>,
        key: String,
        fallback: Int,
        platforms: List<PlatformSpec> = DemuPlatforms.ALL,
    ): Int = (copy[key] ?: defaults(platforms)[key])?.trim()?.toIntOrNull() ?: fallback

    /** 某个平台的三步说明（后台可整条改）。 */
    fun steps(
        copy: Map<String, String>,
        platform: PlatformSpec,
        platforms: List<PlatformSpec> = DemuPlatforms.ALL,
    ): List<String> = platform.steps.indices.map { i ->
        text(copy, "${platform.id}_step${i + 1}", platforms, platform)
    }
}
