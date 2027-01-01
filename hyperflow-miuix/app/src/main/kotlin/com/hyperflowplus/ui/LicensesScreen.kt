package com.hyperflowplus.ui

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
        name = "KernelSU",
        author = "tiann",
        license = "GPL-3.0",
        url = "https://github.com/tiann/KernelSU",
        desc = "界面结构照着它的 AboutMiuix 写：大标题进度、顶栏渐显、二级清单页。",
        licenseText = GPL3,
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
    var refreshedAt by remember { mutableStateOf(0L) }
    var retry by remember { mutableStateOf(0) }

    LaunchedEffect(retry) {
        val got = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            ContributorsApi.refresh(ctx)
        }
        people = got ?: emptyList()
        refreshedAt = ContributorsApi.cacheTime(ctx)
        peopleLoaded = true
    }

    KsuPage(
        title = "许可与致谢",
        onBack = onBack,
        modifier = modifier,
        largeTitle = "许可与致谢",
        subtitle = "用到的开源项目，和帮着挑毛病的人",
    ) {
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

        // 下半部分：贡献名单（和许可同一页 —— 都是"这个 App 站谁肩膀上"，不拆两个入口）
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
            item(key = "cFoot") {
                Text(
                    if (refreshedAt > 0)
                        "名单从服务器实时读取 · 上次更新 " +
                            java.text.SimpleDateFormat("MM-dd HH:mm", java.util.Locale.US)
                                .format(java.util.Date(refreshedAt))
                    else "名单从服务器实时读取",
                    style = MiuixTheme.textStyles.footnote1,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary.copy(alpha = 0.8f),
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp)
                )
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
    }

    // 详情弹窗：这是干什么的 + 许可证 + 访问主页
    selected?.let { lib ->
        HyperDialog(
            show = true,
            title = lib.name,
            summary = "${lib.author} · ${lib.license}",
            onDismiss = { selected = null }
        ) {
            Text(
                lib.desc,
                style = MiuixTheme.textStyles.body1,
                color = MiuixTheme.colorScheme.onBackground.copy(alpha = 0.85f)
            )
            Spacer(Modifier.height(14.dp))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 220.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                Text(
                    lib.licenseText,
                    style = MiuixTheme.textStyles.footnote1,
                    color = MiuixTheme.colorScheme.onBackground.copy(alpha = 0.6f)
                )
            }
            Spacer(Modifier.height(16.dp))
            Row(Modifier.fillMaxWidth()) {
                Button(
                    onClick = { selected = null },
                    colors = ButtonDefaults.buttonColors(),
                    modifier = Modifier.weight(1f)
                ) {
                    Text("关闭")
                }
                Spacer(Modifier.width(20.dp))
                Button(
                    onClick = {
                        runCatching {
                            ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(lib.url)))
                        }
                        selected = null
                    },
                    colors = ButtonDefaults.buttonColorsPrimary(),
                    modifier = Modifier.weight(1f)
                ) {
                    Text("访问主页")
                }
            }
        }
    }

    // 贡献者详情：做了什么 + 打开主页
    selectedPerson?.let { c ->
        HyperDialog(
            show = true,
            title = c.name,
            summary = c.handle,
            onDismiss = { selectedPerson = null }
        ) {
            if (c.contributions.isEmpty()) {
                Text(
                    "还没记下具体条目。",
                    style = MiuixTheme.textStyles.body1,
                    color = MiuixTheme.colorScheme.onBackground.copy(alpha = 0.85f)
                )
            } else {
                // 一个人可能横跨好几个版本，逐条列：版本在上、做了什么在下
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 300.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    c.contributions.forEach { ct ->
                        Column(
                            Modifier
                                .fillMaxWidth()
                                .padding(vertical = 7.dp)
                        ) {
                            if (ct.version.isNotBlank()) {
                                Text(
                                    ct.version,
                                    style = MiuixTheme.textStyles.footnote1,
                                    color = MiuixTheme.colorScheme.primary
                                )
                            }
                            Text(
                                ct.text,
                                style = MiuixTheme.textStyles.body1,
                                color = MiuixTheme.colorScheme.onBackground.copy(alpha = 0.85f)
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
            Button(
                onClick = {
                    runCatching {
                        ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(c.url)))
                    }
                    selectedPerson = null
                },
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColorsPrimary()
            ) {
                Text("打开主页")
            }
        }
    }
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
        RemoteAvatar(url = c.avatar, fallback = c.name, size = 40.dp)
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
                ContributorsApi.loadAvatar(url)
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
