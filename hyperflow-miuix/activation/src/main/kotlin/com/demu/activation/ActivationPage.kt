package com.demu.activation

import org.json.JSONArray

/**
 * 页面区块描述。
 *
 * 光能改字还不够：规则可能要插一段说明、作者要挪到步骤上面、按钮想换字样，
 * 这些都该是数据说了算。所以每页由一串 block 组成，后台给什么就画什么；
 * 后台没给（或者给了但解析不出来）就退回内置默认，界面不会空。
 *
 * 一份 block 的写法：
 * [{"type":"rules","title":"激活规则","head":"资格与账号","items":["① …","② …"]},
 *  {"type":"steps"},                       // 用选中的平台自己的三步
 *  {"type":"text","text":"补一句说明","tone":"muted"},
 *  {"type":"notice","text":"最近名单更新慢","tone":"warn"},
 *  {"type":"spacer","height":16},
 *  {"type":"button","action":"next","text":"继续"}]
 */
data class Block(
    val type: String,
    val title: String = "",
    /** rules 卡里那行小标题 */
    val head: String = "",
    val text: String = "",
    val items: List<String> = emptyList(),
    /** normal / muted / warn / error */
    val tone: String = "",
    val height: Int = 0,
    /** next / check / restart / follow / home 之类 */
    val action: String = "",
)

object ActivationPage {

    /** 三页的内置默认：和现在的版式一模一样，远程没配时走它。 */
    val DEFAULT_PLATFORM: List<Block> = listOf(
        Block("intro"),
        Block("platforms"),
        Block("rules"),
        Block("steps"),
        Block("spacer", height = 24),
        Block("button", action = "next"),
    )

    val DEFAULT_ACCOUNT: List<Block> = listOf(
        Block("backbar"),
        Block("field"),
        Block("follow"),
        Block("fansStatus"),
        Block("nextSteps"),
        Block("spacer", height = 24),
        Block("button", action = "next"),
    )

    val DEFAULT_CLAIM: List<Block> = listOf(
        Block("status"),
        Block("claimTitle"),
        // 验证码卡：服务端发的那串码必须让用户看见，不然"带验证码发出去"无从谈起
        Block("code"),
        Block("claimSteps"),
        Block("countdown"),
        Block("button", action = "check"),
        Block("button", action = "restart"),
    )

    /** 键名：page_platform / page_account / page_claim */
    fun key(page: String): String = "page_$page"

    fun blocks(copy: Map<String, String>, page: String, fallback: List<Block>): List<Block> {
        val raw = copy[key(page)]?.takeIf { it.isNotBlank() } ?: return fallback
        val arr = runCatching { JSONArray(raw) }.getOrNull() ?: return fallback
        val out = (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            val type = o.optString("type").trim()
            if (type.isEmpty()) return@mapNotNull null
            val items = o.optJSONArray("items")
            Block(
                type = type,
                title = o.optString("title"),
                head = o.optString("head"),
                text = o.optString("text"),
                items = if (items != null) (0 until items.length()).map { items.optString(it) } else emptyList(),
                tone = o.optString("tone"),
                height = o.optInt("height", 0),
                action = o.optString("action"),
            )
        }
        // 配了但是一条都解析不出来，就当没配，别画一张空页
        return out.ifEmpty { fallback }
    }
}
