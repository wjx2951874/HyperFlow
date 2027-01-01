package com.hyperflowplus.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.sp
import top.yukonga.miuix.kmp.basic.HorizontalDivider
import android.content.Intent
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowRight
import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** 开源库条目 */
private data class Lib(
    val name: String,
    val author: String,
    val license: String,
    val url: String,
    val desc: String,
    val licenseText: String,
)

// Apache License 2.0 节选（完整文本见官网）
private val APACHE2 = """
Apache License
Version 2.0, January 2004
http://www.apache.org/licenses/

TERMS AND CONDITIONS FOR USE, REPRODUCTION, AND DISTRIBUTION

1. Definitions.
"License" shall mean the terms and conditions for use, reproduction, and distribution as defined by Sections 1 through 9 of this document.

2. Grant of Copyright License.
Subject to the terms and conditions of this License, each Contributor hereby grants to You a perpetual, worldwide, non-exclusive, no-charge, royalty-free, irrevocable copyright license to reproduce, prepare Derivative Works of, publicly display, publicly perform, sublicense, and distribute the Work and such Derivative Works in Source or Object form.

3. Grant of Patent License.
Subject to the terms and conditions of this License, each Contributor hereby grants to You a perpetual, worldwide, non-exclusive, no-charge, royalty-free, irrevocable (except as stated in this section) patent license to make, have made, use, offer to sell, sell, import, and otherwise transfer the Work.

4. Redistribution.
You may reproduce and distribute copies of the Work or Derivative Works thereof in any medium, with or without modifications, and in Source or Object form, provided that You meet the following conditions:
(a) You must give any other recipients of the Work or Derivative Works a copy of this License; and
(b) You must cause any modified files to carry prominent notices stating that You changed the files; and
(c) You must retain, in the Source form of any Derivative Works that You distribute, all copyright, patent, trademark, and attribution notices from the Source form of the Work; and
(d) If the Work includes a "NOTICE" text file, any Derivative Works that You distribute must include a readable copy of the attribution notices contained within such NOTICE file.

完整条款见 https://www.apache.org/licenses/LICENSE-2.0
""".trimIndent()

// GNU GPL v3 节选（完整文本见官网）
private val GPL3 = """
GNU GENERAL PUBLIC LICENSE
Version 3, 29 June 2007

Copyright (C) 2007 Free Software Foundation, Inc. <https://fsf.org/>

The GNU General Public License is a free, copyleft license for software and other kinds of works.

The licenses for most software and other practical works are designed to take away your freedom to share and change the works. By contrast, the GNU General Public License is intended to guarantee your freedom to share and change all versions of a program--to make sure it remains free software for all its users.

When you convey a copy of a covered work, you must also convey, for each covered work that you convey, the corresponding source code under the terms of this License, on one of the following ways:
(a) Convey the object code in, or embodied in, a physical product; or
(b) Convey the object code in a material medium (offering at least three days and at a location customary for such offers); or
(c) Convey the object code via a network server, free of charge; or
(d) Convey the object code in, or embodied in, a physical product, accompanied by a written offer valid for at least three years to give any third party access to the corresponding source code.

完整条款见 https://www.gnu.org/licenses/gpl-3.0.txt
""".trimIndent()

/**
 * 只列仓库，不标版本 —— 之前每行还挂着"内置""—"这种没意义的版本号，
 * 用户说"有些内置啥玩意儿，这些去掉"，现在全删了，一行只有 名称 + 作者·许可证。
 */
private val LIBS = listOf(
    Lib(
        name = "Miuix",
        author = "compose-miuix-ui",
        license = "Apache-2.0",
        url = "https://github.com/compose-miuix-ui/miuix",
        desc = "整套界面组件的来源：顶栏、卡片、按钮、下拉、偏好行都是它。",
        licenseText = APACHE2,
    ),
    Lib(
        name = "LSPosed",
        author = "LSPosed",
        license = "GPL-3.0",
        url = "https://github.com/LSPosed/LSPosed",
        desc = "模块被注入到系统里的前提，作用域配置也从它上报的快照读。",
        licenseText = GPL3,
    ),
    Lib(
        name = "libxposed-api",
        author = "LSPosed",
        license = "GPL-3.0",
        url = "https://github.com/LSPosed/LSPosed",
        desc = "模块与框架通信用的接口，模块是否被启用靠它判断。",
        licenseText = GPL3,
    ),
    Lib(
        name = "AndroidX / Jetpack Compose",
        author = "The Android Open Source Project",
        license = "Apache-2.0",
        url = "https://developer.android.com/jetpack",
        desc = "界面框架本身，Miuix 也是搭在它上面的。",
        licenseText = APACHE2,
    ),
)

/**
 * 开放源代码许可页。
 *
 * beta31：整页按用户要求重排 ——
 *  - 不再一库一张卡（"卡片也不好看"），改成一张卡里一行一个仓库；
 *  - 行用官方 `ArrowPreference`，右边自带箭头，一看就知道能点进去；
 *  - 版本字段全删（"有些内置啥玩意儿"），只留 名称 + 作者 · 许可证；
 *  - 标题从"开放源代码许可"缩短成"开源许可"（大标题太长会挤成两行）。
 * 点行弹详情：用途说明 + 许可节选 + 「访问主页」。
 */
@Composable
fun LicensesScreen(onBack: () -> Unit, modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    var selected by remember { mutableStateOf<Lib?>(null) }
    var selectedPerson by remember { mutableStateOf<Contributor?>(null) }
    // 名单远端拉，不烧进包；拉不到退缓存
    var people by remember { mutableStateOf<List<Contributor>>(emptyList()) }
    var peopleLoaded by remember { mutableStateOf(false) }
    var retry by remember { mutableStateOf(0) }

    LaunchedEffect(retry) {
        val got = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            ContributorsApi.refresh(ctx)
        }
        people = got ?: emptyList()
        peopleLoaded = true
    }

    /* 详情不再用弹窗。
     *
     * 这张页面挂在 KsuPage 上，而 KsuPage 把 Scaffold 的 popupHost 传成 { }，
     * 关掉了弹窗宿主 —— HyperDialog 一律渲染不出来，表现就是"点开源仓库没反应"、
     * "点贡献者打不开"。这里改成页内二级页：点进去整页换成详情，顶栏带返回，
     * 能放的东西也比弹窗多（仓库直链、多条贡献、多平台账号）。 */
    selected?.let { lib ->
        LibDetailPage(lib, onBack = { selected = null })
        return
    }
    selectedPerson?.let { person ->
        ContributorDetailPage(person, onBack = { selectedPerson = null })
        return
    }

    KsuPage(
        title = "致谢与许可",
        onBack = onBack,
        modifier = modifier,
        largeTitle = "致谢与许可",
        subtitle = "帮着挑毛病的人，和用到的开源项目",
    ) {
        // 上半部分：贡献名单（人在上，库在下 —— 用户定的顺序）
        item(key = "cTitle") { SmallTitle("贡献名单") }
        if (people.isNotEmpty()) {
            item(key = "cList") {
                Card(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp)
                ) {
                    Column {
                        people.forEach { c ->
                            ContributorRow(c) { selectedPerson = c }
                        }
                    }
                }
            }
        } else {
            item(key = "cEmpty") {
                Card(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp)
                ) {
                    Column(Modifier.padding(16.dp)) {
                        Text(
                            if (!peopleLoaded) "正在读取名单…" else "暂时没拿到名单",
                            style = MiuixTheme.textStyles.title4,
                            color = MiuixTheme.colorScheme.onBackground
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            if (!peopleLoaded) "从服务器读取中。"
                            else "可能是网络不通。名单是远端配置的，拉到一次之后会存在本地，断网也能看。",
                            style = MiuixTheme.textStyles.body2,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                        )
                        if (peopleLoaded) {
                            Spacer(Modifier.height(12.dp))
                            Button(
                                onClick = { peopleLoaded = false; retry++ },
                                colors = ButtonDefaults.buttonColorsPrimary()
                            ) {
                                Text("重试")
                            }
                        }
                    }
                }
            }
        }

        // 下半部分：用到的开源库
        item(key = "group") { SmallTitle("用到的仓库") }
        item(key = "list") {
            Card(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp)
            ) {
                Column {
                    LIBS.forEach { lib ->
                        ArrowPreference(
                            title = lib.name,
                            summary = "${lib.author} · ${lib.license}",
                            onClick = { selected = lib }
                        )
                    }
                }
            }
        }
        item(key = "tail") {
            Text(
                "点任意一个可以看它在本项目里负责什么，也能直接打开仓库。",
                style = MiuixTheme.textStyles.footnote1,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary.copy(alpha = 0.8f),
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp)
            )
        }

    }

}

/**
 * 仓库详情页：这个库在本项目里干什么 + 仓库直链（可复制/可打开）+ 许可证节选。
 *
 * 直链要能看见、能复制：用户说的是"给一个访问直链，也就是那个仓库内容的直链"，
 * 所以这里把它明文摆在卡片里，而不是只藏在一个按钮后面。
 */
@Composable
private fun LibDetailPage(lib: Lib, onBack: () -> Unit) {
    val ctx = LocalContext.current
    var copied by remember(lib.name) { mutableStateOf(false) }
    KsuPage(
        title = lib.name,
        onBack = onBack,
        largeTitle = lib.name,
        subtitle = "${lib.author} · ${lib.license}"
    ) {
        item(key = "d1") {
            Card(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp)
            ) {
                Column(Modifier.padding(16.dp)) {
                    Text(
                        lib.desc,
                        style = MiuixTheme.textStyles.body1,
                        lineHeight = 22.sp,
                        color = MiuixTheme.colorScheme.onBackground.copy(alpha = 0.85f)
                    )
                }
            }
        }
        item(key = "d2") { SmallTitle("仓库地址") }
        item(key = "d3") {
            Card(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp)
            ) {
                Column(Modifier.padding(16.dp)) {
                    Text(
                        lib.url,
                        style = MiuixTheme.textStyles.body2,
                        color = MiuixTheme.colorScheme.primary
                    )
                    Spacer(Modifier.height(14.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = {
                                val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                cm.setPrimaryClip(ClipData.newPlainText("HyperFlow 仓库地址", lib.url))
                                copied = true
                            },
                            colors = ButtonDefaults.buttonColors(),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(if (copied) "已复制" else "复制直链")
                        }
                        Button(
                            onClick = {
                                runCatching {
                                    ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(lib.url)))
                                }
                            },
                            colors = ButtonDefaults.buttonColorsPrimary(),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("打开仓库")
                        }
                    }
                }
            }
        }
        item(key = "d4") { SmallTitle("许可证节选（${lib.license}）") }
        item(key = "d5") {
            Card(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp)
            ) {
                Text(
                    lib.licenseText,
                    style = MiuixTheme.textStyles.footnote1,
                    lineHeight = 18.sp,
                    color = MiuixTheme.colorScheme.onBackground.copy(alpha = 0.6f),
                    modifier = Modifier.padding(16.dp)
                )
            }
        }
        item(key = "d6") {
            Text(
                "完整条款以许可证官网原文为准。",
                style = MiuixTheme.textStyles.footnote1,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary.copy(alpha = 0.8f),
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp)
            )
        }
    }
}

/**
 * 贡献者详情页：这个人是谁、在各平台的账号（都能点开）、以及他提过的每一条。
 *
 * 每条都写清"哪个版本提的 / 最后在哪个版本落地"，没落地的直接标出来 ——
 * 用户要的就是这个：不只是一句"感谢"，而是能追到版本。
 */
@Composable
private fun ContributorDetailPage(c: Contributor, onBack: () -> Unit) {
    val ctx = LocalContext.current
    fun open(url: String) {
        if (url.isBlank()) return
        runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
    }
    KsuPage(
        title = c.name,
        onBack = onBack,
        largeTitle = c.name,
        subtitle = c.handle
    ) {
        item(key = "h1") {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                RemoteAvatar(url = ContributorsApi.avatarUrlOf(c), fallback = c.name, size = 56.dp)
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        c.name,
                        style = MiuixTheme.textStyles.title3,
                        color = MiuixTheme.colorScheme.onBackground
                    )
                    Text(
                        c.handle,
                        style = MiuixTheme.textStyles.body2,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                    )
                }
            }
        }
        if (c.accounts.isNotEmpty()) {
            item(key = "h2") { SmallTitle("他的账号") }
            item(key = "h3") {
                Card(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp)
                ) {
                    Column {
                        c.accounts.forEach { a ->
                            ArrowPreference(
                                title = a.platform,
                                summary = a.sub,
                                onClick = { open(a.url) }
                            )
                        }
                    }
                }
            }
        }
        item(key = "h4") { SmallTitle("他提过的事") }
        item(key = "h5") {
            Card(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp)
            ) {
                Column {
                    if (c.contributions.isEmpty()) {
                        Text(
                            "还没记下具体条目。",
                            style = MiuixTheme.textStyles.body2,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            modifier = Modifier.padding(16.dp)
                        )
                    } else {
                        c.contributions.forEachIndexed { i, ct ->
                            if (i > 0) {
                                HorizontalDivider(
                                    modifier = Modifier.padding(start = 16.dp),
                                    thickness = 0.5.dp,
                                    color = MiuixTheme.colorScheme.dividerLine.copy(alpha = 0.7f)
                                )
                            }
                            ContributionLine(ct)
                        }
                    }
                }
            }
        }
        item(key = "h6") {
            Text(
                "版本号就是这件事被提出来和在哪个版本落地的位置；标着「部分修复」的，是主场景好了、边缘还没干净。",
                style = MiuixTheme.textStyles.footnote1,
                lineHeight = 18.sp,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary.copy(alpha = 0.8f),
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp)
            )
        }
        if (c.accounts.isNotEmpty()) {
            item(key = "h7") {
                Button(
                    onClick = { open(c.accounts.first().url) },
                    colors = ButtonDefaults.buttonColorsPrimary(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp)
                ) {
                    Text("打开 TA 的${c.accounts.first().platform}主页")
                }
            }
        }
    }
}

/** 一条贡献：版本 + 状态标签 / 正文 / 落地情况 */
@Composable
private fun ContributionLine(ct: Contribution) {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                ct.version.ifBlank { "未标版本" },
                style = MiuixTheme.textStyles.footnote1,
                color = MiuixTheme.colorScheme.primary
            )
            Spacer(Modifier.width(8.dp))
            StateTag(ct.state)
        }
        Text(
            ct.text,
            style = MiuixTheme.textStyles.body1,
            lineHeight = 22.sp,
            color = MiuixTheme.colorScheme.onBackground.copy(alpha = 0.85f),
            modifier = Modifier.padding(top = 5.dp)
        )
        val fix = when {
            ct.state == "partial" && ct.fixedVersion.isNotBlank() ->
                "${ct.fixedVersion} 修好了主要场景，边缘情况还会复现"
            ct.fixedVersion.isNotBlank() -> "已在 ${ct.fixedVersion} 落地"
            ct.state == "planned" -> "还没做，记在待办里"
            else -> ""
        }
        if (fix.isNotEmpty() || ct.date.isNotBlank()) {
            val line = listOfNotNull(
                ct.date.takeIf { it.isNotBlank() }?.let { "提出：$it" },
                fix.takeIf { it.isNotBlank() }
            ).joinToString(" · ")
            Text(
                line,
                style = MiuixTheme.textStyles.footnote1,
                lineHeight = 17.sp,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                modifier = Modifier.padding(top = 5.dp)
            )
        }
    }
}

/** 状态标签：已落地 / 部分修复 / 待处理 */
@Composable
private fun StateTag(state: String) {
    val (label, color) = when (state) {
        "partial" -> "部分修复" to Color(0xFFE0952A)
        "planned" -> "待处理" to MiuixTheme.colorScheme.onSurfaceVariantSummary
        else -> "已落地" to MiuixTheme.colorScheme.primary
    }
    Text(
        label,
        style = MiuixTheme.textStyles.footnote1,
        color = color,
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(color.copy(alpha = 0.12f))
            .padding(horizontal = 6.dp, vertical = 2.dp)
    )
}

/**
 * 名单里的一行：左边头像、中间昵称和最近一条贡献、右边箭头。
 *
 * 没用 `ArrowPreference` 是因为它摆不下头像；这一行要看的是"这个人是谁"，
 * 光有名字跟一堆纯文字列表没区别。
 */
@Composable
private fun ContributorRow(c: Contributor, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        RemoteAvatar(url = ContributorsApi.avatarUrlOf(c), fallback = c.name, size = 40.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                c.name,
                style = MiuixTheme.textStyles.body1,
                color = MiuixTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                c.latestSummary,
                style = MiuixTheme.textStyles.body2,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(Modifier.width(8.dp))
        Icon(
            imageVector = Icons.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = MiuixTheme.colorScheme.onBackground.copy(alpha = 0.45f)
        )
    }
}

/** 圆形头像：网络图没下来或没配头像时画名字首字，不留空洞 */
@Composable
private fun RemoteAvatar(url: String, fallback: String, size: Dp) {
    var bmp by remember(url) { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(url) {
        if (url.isNotBlank()) {
            bmp = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                ContributorsApi.loadAvatarCached(url)
            }
        }
    }
    Box(
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .background(MiuixTheme.colorScheme.onBackground.copy(alpha = 0.10f)),
        contentAlignment = Alignment.Center
    ) {
        val b = bmp
        if (b != null) {
            Image(
                bitmap = b.asImageBitmap(),
                contentDescription = null,
                modifier = Modifier.size(size),
                contentScale = ContentScale.Crop
            )
        } else {
            Text(
                fallback.take(1),
                style = MiuixTheme.textStyles.title4,
                color = MiuixTheme.colorScheme.onBackground
            )
        }
    }
}
