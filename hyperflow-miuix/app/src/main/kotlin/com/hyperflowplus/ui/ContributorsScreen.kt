package com.hyperflowplus.ui

/**
 * 贡献者条目。
 *
 * 名单就是下面 [CONTRIBUTORS] 那个列表，加人只改这一处：
 * 填 name / handle / url / contribution 四段，许可与致谢页会自动多一行。
 */
data class Contributor(
    val name: String,
    /** 平台账号，例如 "酷安 @xxxx" */
    val handle: String,
    /** 主页地址，点了直接跳 */
    val url: String,
    /** 具体做了什么：提了哪条问题、推动了哪个改动 */
    val contribution: String,
)

/**
 * 贡献名单。
 *
 * 目前是空的 —— 不编人名。有名单时「许可与致谢」页下半部分会自动出现逐行列表，
 * 点开看这个人具体做了什么，也能直接去主页。
 */
val CONTRIBUTORS: List<Contributor> = emptyList()
