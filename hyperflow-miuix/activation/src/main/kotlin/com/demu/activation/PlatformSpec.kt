package com.demu.activation

import androidx.annotation.DrawableRes
import androidx.compose.ui.graphics.Color

/**
 * 一个平台的全部差异都收在这条数据里：图标、品牌色、输入框叫法、三步说明、跳转地址。
 * 界面只认这个结构，加平台就是加一条 List 项，不用碰界面代码。
 *
 * 跳转给了两个：appUri 是 App 内的深链（点了直接开到主页），webUri 是网页兜底——
 * 没装那个 App 的时候深链打不开，得能退回浏览器，不能让用户自己再去搜。
 */
data class PlatformSpec(
    /** 传给服务端的平台标识：coolapk / bilibili / douyin */
    val id: String,
    /** 卡片上的名字 */
    val name: String,
    /** 名字下面那句闲话 */
    val blurb: String,
    @DrawableRes val logo: Int,
    /** 选中时的描边与强调色 */
    val brand: Color,
    /** 这平台上的"内容"叫什么：酷安是动态、哔哩哔哩是视频、抖音是作品 */
    val talkAt: String,
    /** 第二页大标题 */
    val fieldTitle: String,
    /** 输入框占位 */
    val fieldLabel: String,
    /** 输入框下面那行小字 */
    val fieldHelp: String,
    /** 第一页的三步说明 */
    val steps: List<String>,
    /** 作者在这边的身份，进规则卡用 */
    val authorTag: String,
    /** App 内深链：直接开到作者主页 */
    val appUri: String,
    /** 网页兜底地址 */
    val webUri: String,
    /**
     * 这个平台能不能读到粉丝列表。
     * 三个平台都读得到：抖音走手机端通道，哔哩哔哩走电视端授权的 access_key，
     * 酷安走 App 凭证直抓粉丝列表（每小时在后台刷新一次名单）。
     * 读得到就写「定期核对粉丝状态」，读不到才退回到只按留言核对。
     */
    val fansCheckable: Boolean = false,
)

object DemuPlatforms {

    val COOLAPK = PlatformSpec(
        id = "coolapk",
        name = "酷安",
        blurb = "机圈老地方",
        logo = R.drawable.logo_coolapk,
        brand = Color(0xFF11A94A),
        talkAt = "动态",
        fieldTitle = "你的酷安账号",
        fieldLabel = "酷安昵称 / UID / 主页链接",
        fieldHelp = "可直接粘贴主页链接，系统会自动提取 UID；修改昵称不影响 UID",
        steps = listOf(
            "关注作者账号：翰德姆（酷安 UID 4112338）",
            "在任意动态下留言，或直接私信作者",
            "返回本页点击下一步，10 分钟内有效",
        ),
        authorTag = "翰德姆 · 酷安 UID 4112338",
        appUri = "coolmarket://u/4112338",
        webUri = "https://www.coolapk.com/u/4112338",
        fansCheckable = true,
    )

    val BILIBILI = PlatformSpec(
        id = "bilibili",
        name = "哔哩哔哩",
        blurb = "弹幕那边",
        logo = R.drawable.logo_bilibili,
        brand = Color(0xFFFB7299),
        talkAt = "视频或动态",
        fieldTitle = "你的哔哩哔哩账号",
        fieldLabel = "哔哩哔哩昵称 / UID / 个人空间链接",
        fieldHelp = "填昵称、UID 或直接粘贴个人空间链接都可以，系统会自动对应到账号",
        steps = listOf(
            "关注作者账号：翰德姆（哔哩哔哩 UID 3546562049345912）",
            "在作者的任意一条视频或动态下留言，或直接私信作者",
            "返回本页点击下一步，10 分钟内有效",
        ),
        authorTag = "翰德姆 · 哔哩哔哩 UID 3546562049345912",
        appUri = "bilibili://space/3546562049345912",
        webUri = "https://space.bilibili.com/3546562049345912",
        fansCheckable = true,
    )

    val DOUYIN = PlatformSpec(
        id = "douyin",
        name = "抖音",
        blurb = "刷到过我",
        logo = R.drawable.logo_douyin,
        // 抖音官方是玫红 + 青蓝两色。玫红跟哔哩哔哩的粉撞，黑色又太沉，
        // 取青蓝的深一档，浅色底上看得到、也不跟酷安绿打架。
        brand = Color(0xFF00BCD4),
        talkAt = "作品",
        fieldTitle = "你的抖音账号",
        fieldLabel = "抖音号 / 主页链接",
        fieldHelp = "抖音号位于昵称下方，也可直接粘贴主页链接",
        steps = listOf(
            "关注作者账号：翰德姆（抖音号 sport7374）",
            "在任意作品下留言，或直接私信作者",
            "返回本页点击下一步，10 分钟内有效",
        ),
        authorTag = "翰德姆 · 抖音号 sport7374",
        fansCheckable = true,
        appUri = "snssdk1128://user/profile/2876799871883224",
        webUri = "https://www.douyin.com/user/2876799871883224",
    )

    /** 默认顺序：酷安最前，然后哔哩哔哩，抖音最后 */
    val ALL: List<PlatformSpec> = listOf(COOLAPK, BILIBILI, DOUYIN)

    fun byId(id: String?): PlatformSpec? = ALL.firstOrNull { it.id == id }
}
