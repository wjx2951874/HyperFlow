package com.hyperflowplus.ui

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.sp
import top.yukonga.miuix.kmp.basic.HorizontalDivider
import android.content.Intent
import android.widget.Toast
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowRight
import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.layout.fillMaxSize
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
import top.yukonga.miuix.kmp.basic.DropdownItem
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.More
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.glass.GlassDropdownPreference
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch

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
        name = "Backdrop",
        author = "Kyant0",
        license = "Apache-2.0",
        url = "https://github.com/Kyant0/AndroidLiquidGlass",
        desc = "底栏「液态玻璃」的折射、色散与内阴影着色器，胶囊的玻璃质感由它绘制。",
        licenseText = APACHE2,
    ),
    Lib(
        name = "LSPosed",
        author = "LSPosed",
        license = "运行环境",
        url = "https://github.com/LSPosed/LSPosed",
        desc = "模块注入与作用域的提供者，只是运行平台，项目不含其代码。",
        licenseText = "",
    ),
    Lib(
        name = "libxposed API",
        author = "libxposed",
        license = "Apache-2.0",
        url = "https://github.com/libxposed/api",
        desc = "模块与框架通信用的接口，模块是否被启用靠它判断。",
        licenseText = APACHE2,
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
        // 条目多的排前面。不看"是否已落地"：部分修复是这边还没修干净，
        // 不是他出力少，拿这个把他往后压等于把我们的欠账算到他头上。
        // 同条数时保持接口给的 sort 顺序（稳定排序，不二次打乱）。
        people = (got ?: emptyList()).sortedByDescending { it.contributions.size }
        peopleLoaded = true
    }

    /* 详情不再用弹窗。
     *
     * 这张页面挂在 KsuPage 上，而 KsuPage 把 Scaffold 的 popupHost 传成 { }，
     * 关掉了弹窗宿主 —— HyperDialog 一律渲染不出来，表现就是"点开源仓库没反应"、
     * "点贡献者打不开"。这里改成页内二级页：点进去整页换成详情，顶栏带返回，
     * 能放的东西也比弹窗多（仓库直链、多条贡献、多平台账号）。 */
    /* 不能在 @Composable 里用早期 return 切页面。
     * 早退会跳过后面的 remember，slot 顺序一变，详情页的列表状态与手势就错位 ——
     * 表现就是"点进去滑不动、顶栏也不跟着变"。这里写成互斥分支，结构稳定。
     * 另外两页都补了 BackHandler：它们是页内二级页，系统返回要回致谢页，
     * 不拦的话会一路弹到设置页。 */
    val person = selectedPerson
    val lib = selected
    if (person != null) {
        BackHandler { selectedPerson = null }
        ContributorDetailPage(person, onBack = { selectedPerson = null })
    } else if (lib != null) {
        BackHandler { selected = null }
        LibDetailPage(lib, onBack = { selected = null })
    } else KsuPage(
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

    }

}

/**
 * 仓库详情页：这个库在本项目里干什么 + 仓库直链（可复制/可打开）+ 许可证节选。
 *
 * 直链要能看见、能复制：用户说的是"给一个访问直链，也就是那个仓库内容的直链"，
 * 所以这里把它明文摆在卡片里，而不是只藏在一个按钮后面。
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun LibDetailPage(lib: Lib, onBack: () -> Unit) {
    val ctx = LocalContext.current
    var licExpanded by remember(lib.name) { mutableStateOf(false) }
    fun open(url: String) {
        if (url.isBlank()) return
        runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
    }
    KsuPage(
        // 紧凑标题写页面性质，大标题才是库名；副标题把作者和许可一排放着
        title = "仓库详情",
        onBack = onBack,
        largeTitle = lib.name,
        subtitle = "${lib.author} · ${lib.license}"
    ) {
        // 说明 + 作者/许可证：从副标题和尾部提示挪进正文，页面不再到处是小字注释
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
                        color = MiuixTheme.colorScheme.onBackground.copy(alpha = 0.88f)
                    )
                    Spacer(Modifier.height(14.dp))
                    InfoPair("作者", lib.author)
                    Spacer(Modifier.height(8.dp))
                    InfoPair("许可证", lib.license)
                }
            }
        }
        item(key = "d2") { SmallTitle("仓库") }
        item(key = "d3") {
            Card(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp)
            ) {
                Column {
                    // 直链就是链接本身：点它打开，长按复制。
                    // 不再在底部另挂"复制直链 / 打开仓库"两个按钮 —— 页面上已经摆着
                    // 链接了，再放按钮等于同一件事说两遍。
                    Text(
                        lib.url,
                        style = MiuixTheme.textStyles.body2,
                        color = MiuixTheme.colorScheme.primary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .fillMaxWidth()
                            .combinedClickable(
                                onClick = { open(lib.url) },
                                onLongClick = {
                                    val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                    cm.setPrimaryClip(ClipData.newPlainText("HyperFlow 仓库地址", lib.url))
                                    Toast.makeText(ctx, "仓库地址已复制", Toast.LENGTH_SHORT).show()
                                }
                            )
                            .padding(horizontal = 16.dp, vertical = 14.dp)
                    )
                }
            }
        }
        if (lib.licenseText.isNotBlank()) {
            val longText = lib.licenseText.length > 320 || lib.licenseText.count { it == '\n' } > 8
            item(key = "d4") { SmallTitle("许可证") }
            item(key = "d5") {
                Card(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp)
                ) {
                    Column(Modifier.padding(16.dp)) {
                        Text(
                            lib.licenseText,
                            style = MiuixTheme.textStyles.body2,
                            lineHeight = 21.sp,
                            color = MiuixTheme.colorScheme.onBackground.copy(alpha = 0.78f),
                            maxLines = if (licExpanded || !longText) Int.MAX_VALUE else 8,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (longText) {
                            Text(
                                if (licExpanded) "收起" else "展开全文",
                                style = MiuixTheme.textStyles.body2,
                                color = MiuixTheme.colorScheme.primary,
                                modifier = Modifier
                                    .padding(top = 10.dp)
                                    .clickable { licExpanded = !licExpanded }
                            )
                        }
                    }
                }
            }
        }
    }
}

/** 详情页里的「标签 —— 值」一行，值用正常字号，不再是灰小字 */
@Composable
private fun InfoPair(label: String, value: String) {
    Row(Modifier.fillMaxWidth()) {
        Text(
            label,
            style = MiuixTheme.textStyles.body2,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary
        )
        Spacer(Modifier.width(16.dp))
        Text(
            value,
            style = MiuixTheme.textStyles.body2,
            color = MiuixTheme.colorScheme.onBackground
        )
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
    // 大标题直接放人名 —— 进来第一眼是"这是谁"，滑下去顶栏才收成"贡献详情"。
    // 原来两处都写"贡献详情"，整页看不出和哪个人有关，标题也没层次。
    // 大标题写页面性质（滚动后收成同名的紧凑标题，顶栏模糊跟着这一页的 backdrop 走），
    // 平台归属放顶栏右侧——小图标 + 平台名，图标取本机真实图标，没装就不占位。
    // 卡里主行是"头像 + 昵称 + 灰色 UID"，跳转靠这一行本身可点，不另挂按钮。
    val links = c.accounts
    val primary = links.firstOrNull()
    // 来源标识摆在大标题下面、头像上面：图标 + 平台名，一眼就是"这人从哪来"。
    // 顶栏右侧不放东西了 —— 那里跟返回键挤在一行，看着像工具按钮。
    val sourceLine: (@Composable () -> Unit)? = if (primary != null) {
        {
            Row(verticalAlignment = Alignment.CenterVertically) {
                AppIcon(pkg = platformPackage(primary.platform), size = 20.dp)
                Spacer(Modifier.width(8.dp))
                Text(
                    primary.platform,
                    style = MiuixTheme.textStyles.footnote1,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                )
            }
        }
    } else null
    KsuPage(
        title = "贡献详情",
        onBack = onBack,
        largeTitle = "贡献详情",
        subtitle = null,
        subtitleContent = sourceLine
    ) {
        item(key = "who") {
            Card(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp)
            ) {
                if (links.isEmpty()) {
                    Text(
                        c.handle,
                        style = MiuixTheme.textStyles.body2,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        modifier = Modifier.padding(16.dp)
                    )
                } else {
                    Column {
                        links.forEachIndexed { i, a ->
                            if (i > 0) {
                                HorizontalDivider(
                                    modifier = Modifier.padding(start = 16.dp),
                                    thickness = 0.5.dp,
                                    color = MiuixTheme.colorScheme.dividerLine.copy(alpha = 0.7f)
                                )
                            }
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .clickable { open(a.url) }
                                    .padding(horizontal = 16.dp, vertical = 14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                // 头像跟着主行（昵称那一行），其余平台行不带
                                if (i == 0) {
                                    RemoteAvatar(
                                        urls = ContributorsApi.avatarCandidates(c),
                                        size = 48.dp
                                    )
                                }
                                Column(Modifier.weight(1f)) {
                                    // 主行写昵称（平台归属已经在顶栏右侧），
                                    // 其余平台行才写平台名，免得两行都叫"酷安"分不清。
                                    Text(
                                        if (i == 0) c.name else a.platform,
                                        style = MiuixTheme.textStyles.body1,
                                        color = MiuixTheme.colorScheme.onBackground,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        a.displaySub(),
                                        style = MiuixTheme.textStyles.footnote1,
                                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Icon(
                                    imageVector = Icons.Filled.KeyboardArrowRight,
                                    contentDescription = null,
                                    tint = MiuixTheme.colorScheme.onBackground.copy(alpha = 0.35f),
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
        item(key = "sec") { SmallTitle("提议") }
        item(key = "list") {
            Card(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp)
            ) {
                Column {
                    if (c.contributions.isEmpty()) {
                        Text(
                            "还没有记录具体条目。",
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
    }
}

/** 一条贡献：版本 + 状态标签 / 正文 / 落地情况 */
@Composable
private fun ContributionLine(ct: Contribution) {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 14.dp)
    ) {
        Text(
            ct.text,
            style = MiuixTheme.textStyles.body1,
            lineHeight = 22.sp,
            color = MiuixTheme.colorScheme.onBackground.copy(alpha = 0.9f)
        )
        val parts = buildList {
            // 只有真拿到日期才敢写"提出"；没有日期就写"收录"，不拿版本号冒充时间。
            // 老文案的问题：内置名单里 date 全是空，于是每行都显示
            // "v1.1.0 提出 · v1.1.0 已修复" —— 同一版本既提出又修复，自相矛盾。
            val sameVer = ct.fixedVersion.isNotBlank() && ct.fixedVersion == ct.version
            if (ct.date.isNotBlank()) add("${ct.date} 提出")
            else if (ct.version.isNotBlank()) {
                add(if (sameVer && ct.state == "done") "${ct.version} 收录并落地" else "${ct.version} 收录")
            }
            when {
                ct.fixedDate.isNotBlank() -> add("${ct.fixedDate} 修复")
                // 同版本已在上一句合并过，这里不再重复
                sameVer -> Unit
                ct.fixedVersion.isNotBlank() && ct.state == "partial" ->
                    add("${ct.fixedVersion} 修了主场景")
                ct.fixedVersion.isNotBlank() -> add("${ct.fixedVersion} 落地")
            }
        }
        // 标签一律显示：已落地 / 部分修复 / 待处理，挂在版本信息那一行右端
        val showTag = true
        if (parts.isNotEmpty() || showTag) {
            Row(
                Modifier.padding(top = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    parts.joinToString(" · "),
                    style = MiuixTheme.textStyles.footnote1,
                    lineHeight = 17.sp,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    modifier = Modifier.weight(1f)
                )
                if (showTag) {
                    Spacer(Modifier.width(8.dp))
                    StateTag(ct.state)
                }
            }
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
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        RemoteAvatar(urls = ContributorsApi.avatarCandidates(c), size = 36.dp)
        Column(Modifier.weight(1f)) {
            Text(
                c.name,
                style = MiuixTheme.textStyles.body1,
                color = MiuixTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            // 副行回到"平台账号"这种短标识 —— 之前塞的是最近一条贡献的原文，
            // 长起来单行省略、半截句子，和下面仓库那种整齐的两行对不上。
            Text(
                c.handle.ifBlank { c.latestSummary },
                style = MiuixTheme.textStyles.footnote1,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Icon(
            imageVector = Icons.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = MiuixTheme.colorScheme.onBackground.copy(alpha = 0.45f),
            modifier = Modifier.size(20.dp)
        )
    }
}

/**
 * 圆形头像：**只有真拿到图才占位**。
 *
 * 之前没图时画一个灰圆 + 名字首字，看着像一排空槽 —— 酷安头像域名经常 567 拦掉，
 * 于是四个人并排四个灰圈，整页最难看的就是这块。现在拿不到就整行退回纯文字，
 * 布局自己收起来，不靠占位符撑场面。
 */
@Composable
private fun RemoteAvatar(urls: List<String>, size: Dp) {
    val key = urls.firstOrNull { it.isNotBlank() } ?: ""
    var bmp by remember(key) { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(key) {
        if (key.isNotBlank()) {
            bmp = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                // 依次试候选地址：某个尺寸的文件不存在就换下一个，别整块留空
                urls.firstNotNullOfOrNull { u ->
                    u.takeIf { it.isNotBlank() }?.let { ContributorsApi.loadAvatarCached(it) }
                }
            }
        }
    }
    val b = bmp ?: return
    Image(
        bitmap = b.asImageBitmap(),
        contentDescription = null,
        modifier = Modifier
            .size(size)
            .clip(CircleShape),
        contentScale = ContentScale.Crop
    )
}

/** 平台账号的显示写法：酷安存的是 `u/29830069`，页面上要的是「UID 29830069」 */
private fun Account.displaySub(): String =
    if (sub.startsWith("u/")) "UID " + sub.removePrefix("u/") else sub

/** 平台名 → 应用包名（取本机真实图标用；没装就取不到，不显示） */
private fun platformPackage(platform: String): String? = when {
    platform.contains("酷安") -> "com.coolapk.market"
    platform.contains("哔哩") || platform.contains("B站") -> "tv.danmaku.bili"
    platform.contains("抖音") -> "com.ss.android.ugc.aweme"
    else -> null
}

/**
 * 平台 App 图标。
 *
 * 用本机真实图标而不是塞一张 figma 画出来的：用户在名单页看到的就是他手机里
 * 那个图标，换上自己的主题包也跟得上。没装该 App 就整块不渲染，不留灰方块。
 */
@Composable
private fun AppIcon(pkg: String?, size: Dp) {
    val ctx = LocalContext.current
    // remember/LaunchedEffect 必须无条件执行：放在 pkg 判空之后会让槽位数量随参数变化
    var bmp by remember(pkg) { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(pkg) {
        if (pkg == null) return@LaunchedEffect
        bmp = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            runCatching {
                val drawable = ctx.packageManager.getApplicationIcon(pkg)
                val px = 128
                val out = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888)
                val canvas = android.graphics.Canvas(out)
                drawable.setBounds(0, 0, px, px)
                drawable.draw(canvas)
                out
            }.getOrNull()
        }
    }
    val b = bmp ?: return
    Image(
        bitmap = b.asImageBitmap(),
        contentDescription = null,
        // 不再裁圆角：平台图标本来就带自己的形状（方的圆的各有各的），
        // 再套一层圆角反而看着像我们自己画的小圆片。
        modifier = Modifier.size(size),
        contentScale = ContentScale.Fit
    )
}

/**
 * 「我也想提个建议」——页内提交页。
 *
 * 不让人填身份：这 App 是激活制，服务端本来就有这台设备对应的酷安账号，
 * 再让他手打一遍 UID 纯属多余。提交时自动带上账号、设备、系统、版本和一小段
 * 运行状态，够定位问题就行；页面上把"会带什么"写清楚，不偷偷传。
 */
@Composable
fun ProposePage(onBack: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val act = com.hyperflowplus.demu.DemuActivation
    var kind by remember { mutableStateOf("新功能") }
    var text by remember { mutableStateOf("") }
    var sending by remember { mutableStateOf(false) }
    var err by remember { mutableStateOf("") }
    var picked by remember { mutableStateOf(listOf<Uri>()) }
    var sentOk by remember { mutableStateOf(false) }
    /* 页内两态：填新的 / 看我提过的。
       不另开路由 —— 这条路只有这一个分叉，多一个 Route 要在三处文件登记，
       而"看完记录接着再提一条"本来就是在同一个页面里来回。 */
    var view by remember { mutableStateOf("form") }
    /* 点开某一条反馈看进度。null = 不在详情里，退回列表/表单 */
    var detail by remember { mutableStateOf<MyFeedback?>(null) }
    var mine by remember { mutableStateOf<List<MyFeedback>>(emptyList()) }
    var mineLoading by remember { mutableStateOf(false) }
    var mineLoaded by remember { mutableStateOf(false) }
    val channels = remember { ContributorsApi.channels(ctx) }

    val picker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickMultipleVisualMedia(4)
    ) { uris ->
        if (uris.isNotEmpty()) {
            picked = (picked + uris).distinct().take(4)
            err = ""
        }
    }

    fun loadMine() {
        if (mineLoading) return
        mineLoading = true
        scope.launch {
            mine = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                ContributorsApi.mine(ctx)
            }
            mineLoading = false
            mineLoaded = true
        }
    }

    fun submit() {
        if (sending) return
        val body = text.trim()
        if (body.length < 4) {
            err = "最少 4 个字，说清楚想要什么或者哪儿不对"
            return
        }
        err = ""
        sending = true
        val ver = runCatching {
            ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName
        }.getOrNull().orEmpty()
        // 日志不让人选档位了：默认按"详细"整份带上，定位问题少一次来回
        val log = buildSubmitLog(ctx, 2)
        val shots = picked.toList()
        scope.launch {
            val e = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                val ids = ArrayList<String>()
                for (u in shots) {
                    val bytes = compressForUpload(ctx, u)
                        ?: return@withContext "有一张图读不出来，换一张试试"
                    val id = ContributorsApi.uploadImage(bytes)
                        ?: return@withContext "图片没传上去，网络再试试"
                    ids.add(id)
                }
                ContributorsApi.submit(
                    org.json.JSONObject()
                        .put("kind", kind)
                        .put("text", body)
                        .put("uid", act.coolapkUid(ctx).orEmpty())
                        .put("coolapkName", act.coolapkName(ctx).orEmpty())
                        .put("deviceId", act.androidId(ctx))
                        .put("version", ver)
                        .put("device", act.deviceLabel())
                        .put("log", log)
                        .put("images", org.json.JSONArray(ids))
                )
            }
            sending = false
            if (e == null) {
                // 提交成功就地清干净，弹窗关掉就能接着提下一条
                text = ""
                picked = emptyList()
                sentOk = true
                view = "form"
            } else {
                err = e
            }
        }
    }

    // MIUI X 原生弹窗收口：不再为"提交成功"单开一页
    ConfirmDialog(
        show = sentOk,
        title = "收到了",
        content = "已经连同账号、设备和运行日志一起存进后台，不用再补一句我用的是什么手机。\n\n" +
                "以后还想提，或者想看这条的进度，点右上角三个点 →「我的反馈」。",
        singleConfirmText = "知道啦",
        onConfirm = { sentOk = false },
        onDismiss = { sentOk = false }
    )

    /* 玻璃菜单要有整页宿主：这个页是独立路由 entry，不在 MainActivity 那层 HfGlassMenuHost 里，
       缺了它 GlassTransformPopup 就退化成按钮旁的局部 Box —— 面板只盖住左边、右边露着（beta130 用户指出）。
       协议页、激活页同样这么包。 */
    HfGlassMenuHost {
    Box(Modifier.fillMaxSize()) {
    val cur = detail
    KsuPage(
        title = when {
            cur != null -> "反馈 #${cur.id}"
            view == "mine" -> "我的反馈"
            else -> "提个建议"
        },
        onBack = when {
            cur != null -> ({ detail = null })
            view == "mine" -> ({ view = "form" })
            else -> onBack
        },
        largeTitle = when {
            cur != null -> "进度"
            view == "mine" -> "我的反馈"
            else -> "提个建议"
        },
        subtitle = when {
            cur != null -> "每一步都是后台点出来的，不是估的"
            view == "mine" -> "提过的都在这，进度跟着后台走"
            else -> null
        },
        actions = {
            HfGlassMenu(
                icon = MiuixIcons.More,
                contentDescription = "更多",
                backdrop = LocalPageBackdrop.current,
                entries = listOfNotNull(
                    if (cur != null) DropdownItem(text = "返回列表", onClick = { detail = null }) else null,
                    if (view == "mine" || cur != null) {
                        DropdownItem(
                            text = "再提一条",
                            onClick = {
                                detail = null
                                view = "form"
                                err = ""
                            }
                        )
                    } else {
                        DropdownItem(
                            text = "我的反馈",
                            onClick = {
                                view = "mine"
                                loadMine()
                            }
                        )
                    }
                )
            )
        }
    ) {
        if (cur != null) {
            item(key = "d_head") { FeedbackDetailHead(cur) }
            item(key = "d_progress") { FeedbackTimeline(cur) }
            if (cur.result.isNotBlank()) {
                item(key = "d_result") {
                    Card(
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 4.dp)
                    ) {
                        Column(Modifier.padding(16.dp)) {
                            Text(
                                "作者回复",
                                style = MiuixTheme.textStyles.body2,
                                color = MiuixTheme.colorScheme.onBackground
                            )
                            Spacer(Modifier.height(6.dp))
                            Text(
                                cur.result,
                                style = MiuixTheme.textStyles.body2,
                                lineHeight = 20.sp,
                                color = MiuixTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }
        } else if (view == "mine") {
            if (mineLoading) {
                item(key = "mine_loading") {
                    Card(
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp)
                    ) {
                        Text(
                            "正在翻记录…",
                            style = MiuixTheme.textStyles.body2,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                }
            } else if (mine.isEmpty()) {
                item(key = "mine_empty") {
                    Card(
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp)
                    ) {
                        Column(Modifier.padding(16.dp)) {
                            Text(
                                "这里还是空的",
                                style = MiuixTheme.textStyles.title4,
                                color = MiuixTheme.colorScheme.onBackground
                            )
                            Spacer(Modifier.height(8.dp))
                            Text(
                                "激活之后提的反馈都会记在这里；卸载重装、重新激活也翻得回来。" +
                                    "作者从别处（评论、私信）收进来的一条也会出现在这儿。",
                                style = MiuixTheme.textStyles.body2,
                                lineHeight = 20.sp,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                            )
                        }
                    }
                }
            } else {
                mine.forEach { f ->
                    item(key = "mine_${f.id}") { FeedbackCard(f) { detail = f } }
                }
            }
            item(key = "mine_again") {
                Button(
                    onClick = { view = "form" },
                    colors = ButtonDefaults.buttonColorsPrimary(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp)
                ) { Text("再提一条") }
            }
        } else {
            item(key = "form") {
                Card(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp)
                ) {
                    Column {
                        GlassDropdownPreference(
                            title = "类型",
                            summary = if (kind == "新功能") "想要个什么功能，说说怎么用更顺"
                            else "在哪儿出的问题，点了什么、看到什么",
                            items = listOf("新功能", "问题反馈"),
                            selectedIndex = if (kind == "新功能") 0 else 1,
                            backdrop = LocalPageBackdrop.current,
                            onSelectedIndexChange = { i ->
                                kind = if (i == 0) "新功能" else "问题反馈"
                                err = ""
                            }
                        )
                        HorizontalDivider(
                            modifier = Modifier.padding(start = 16.dp),
                            thickness = 0.5.dp,
                            color = MiuixTheme.colorScheme.dividerLine.copy(alpha = 0.7f)
                        )
                        Column(Modifier.padding(16.dp)) {
                            TextField(
                                value = text,
                                onValueChange = { text = it; err = "" },
                                modifier = Modifier.fillMaxWidth(),
                                label = if (kind == "新功能") "想要个什么功能，怎么用着更顺"
                                else "在哪儿出的问题，点了什么、看到什么",
                                singleLine = false
                            )
                            Spacer(Modifier.height(8.dp))
                            Text(
                                "最少 4 个字。",
                                style = MiuixTheme.textStyles.footnote1,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                            )
                            if (err.isNotBlank()) {
                                Spacer(Modifier.height(8.dp))
                                Text(
                                    err,
                                    style = MiuixTheme.textStyles.footnote1,
                                    color = MiuixTheme.colorScheme.error
                                )
                            }
                            Spacer(Modifier.height(16.dp))
                            Button(
                                onClick = { submit() },
                                colors = ButtonDefaults.buttonColorsPrimary(),
                                modifier = Modifier.fillMaxWidth()
                            ) { Text(if (sending) "提交中…" else "提交") }
                        }
                    }
                }
            }

            // 附图：截图贴不过来的时候，能拍一张比手打一段更省事
            item(key = "images") {
                Card(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp)
                ) {
                    Column(Modifier.padding(16.dp)) {
                        Text(
                            "附图（最多 4 张，可不加）",
                            style = MiuixTheme.textStyles.body2,
                            color = MiuixTheme.colorScheme.onBackground
                        )
                        if (picked.isNotEmpty()) {
                            Spacer(Modifier.height(10.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                picked.forEach { u ->
                                    Box {
                                        Thumb(u, 64.dp)
                                        // 点缩略图 = 删掉这张（小图上塞不下删除键）
                                        Box(
                                            Modifier
                                                .matchParentSize()
                                                .clip(RoundedCornerShape(10.dp))
                                                .clickable { picked = picked - u }
                                        )
                                    }
                                }
                            }
                            Spacer(Modifier.height(6.dp))
                            Text(
                                "点图片就能删掉",
                                style = MiuixTheme.textStyles.footnote1,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                            )
                        }
                        Spacer(Modifier.height(12.dp))
                        Button(
                            onClick = {
                                if (picked.size >= 4) {
                                    err = "最多 4 张，先点掉一张再加"
                                } else {
                                    runCatching {
                                        picker.launch(
                                            PickVisualMediaRequest(
                                                ActivityResultContracts.PickVisualMedia.ImageOnly
                                            )
                                        )
                                    }
                                }
                            },
                            colors = ButtonDefaults.buttonColors(),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(if (picked.isEmpty()) "添加图片" else "再加一张（${picked.size}/4）")
                        }
                    }
                }
            }

            // 渠道是后台配的：加平台不用改这一页，旧版本也能看到新渠道
            if (channels.isNotEmpty()) {
                item(key = "chTitle") {
                    Text(
                        "也可以来这些地方找我",
                        style = MiuixTheme.textStyles.footnote1,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        modifier = Modifier.padding(horizontal = 22.dp, vertical = 8.dp)
                    )
                }
                item(key = "channels") {
                    Card(
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp)
                    ) {
                        Column {
                            channels.forEachIndexed { i, ch ->
                                if (i > 0) {
                                    HorizontalDivider(
                                        modifier = Modifier.padding(start = 52.dp),
                                        thickness = 0.5.dp,
                                        color = MiuixTheme.colorScheme.dividerLine.copy(alpha = 0.7f)
                                    )
                                }
                                ChannelRow(ch) {
                                    runCatching {
                                        ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(ch.url)))
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 写给用户看的"会带什么"：不让人猜后台传了哪些数据
            item(key = "hint") {
                Card(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp)
                ) {
                    Column(Modifier.padding(16.dp)) {
                        Text(
                            "提交时会自动带上",
                            style = MiuixTheme.textStyles.body2,
                            color = MiuixTheme.colorScheme.onBackground
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            "· 你的酷安账号（就是激活时那个，不用再填）\n" +
                                "· 设备型号、澎湃 OS 版本、模块版本\n" +
                                "· 运行日志（激活、关注校验这些记录都在里面）\n" +
                                "· 你自己挑的那几张图\n\n" +
                                "只带这些，方便直接定位问题，不收集其它内容。",
                            style = MiuixTheme.textStyles.footnote1,
                            lineHeight = 18.sp,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                        )
                    }
                }
            }
        }
    }
    }
    }
}

/** 状态词统一：后台那套 state 翻成人话，列表和详情用同一份 */
private fun feedbackStateText(state: String): String = when (state) {
    "new" -> "已收到"
    "reading" -> "已查看"
    "accepted" -> "已立项"
    "doing" -> "开发中"
    "done" -> "已完成"
    "rejected" -> "暂不采纳"
    else -> state
}

/** 一条我提过的反馈：状态、时间、正文、作者回复、附图数。整卡可点，点开看进度 */
@Composable
private fun FeedbackCard(f: MyFeedback, onClick: (() -> Unit)? = null) {
    val stateText = feedbackStateText(f.state)
    val stateColor = when (f.state) {
        "done", "accepted", "doing" -> MiuixTheme.colorScheme.primary
        "rejected" -> MiuixTheme.colorScheme.onSurfaceVariantSummary
        else -> MiuixTheme.colorScheme.primary.copy(alpha = 0.75f)
    }
    Card(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 4.dp)
            .then(if (onClick != null) Modifier.clickable { onClick?.invoke() } else Modifier)
    ) {
        Column(Modifier.padding(16.dp)) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    f.kind.ifBlank { "反馈" },
                    style = MiuixTheme.textStyles.body2,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                )
                Text(
                    stateText,
                    style = MiuixTheme.textStyles.footnote1,
                    color = stateColor
                )
            }
            Spacer(Modifier.height(6.dp))
            Text(
                f.text,
                style = MiuixTheme.textStyles.body2,
                lineHeight = 20.sp,
                color = MiuixTheme.colorScheme.onBackground
            )
            if (f.result.isNotBlank()) {
                Spacer(Modifier.height(10.dp))
                Text(
                    "作者回复：" + f.result,
                    style = MiuixTheme.textStyles.footnote1,
                    lineHeight = 18.sp,
                    color = MiuixTheme.colorScheme.primary
                )
            }
            Spacer(Modifier.height(8.dp))
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    buildString {
                        append(fmtFeedbackTime(f.at))
                        if (f.version.isNotBlank()) append(" · 提交于 ").append(f.version)
                        if (f.images.isNotEmpty()) append(" · 附图 ").append(f.images.size).append(" 张")
                    },
                    style = MiuixTheme.textStyles.footnote1,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary.copy(alpha = 0.8f)
                )
                // 整卡可点，右侧只留一句"能点开"的暗示，不再单独挂按钮
                if (onClick != null) {
                    Text(
                        "看进度 ›",
                        style = MiuixTheme.textStyles.footnote1,
                        color = MiuixTheme.colorScheme.primary
                    )
                }
            }
        }
    }
}

/** 详情头部：类型 + 当前状态 + 正文 + 提交信息 */
@Composable
private fun FeedbackDetailHead(f: MyFeedback) {
    Card(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 4.dp)
    ) {
        Column(Modifier.padding(16.dp)) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    f.kind.ifBlank { "反馈" },
                    style = MiuixTheme.textStyles.body2,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                )
                Text(
                    feedbackStateText(f.state),
                    style = MiuixTheme.textStyles.footnote1,
                    color = MiuixTheme.colorScheme.primary
                )
            }
            Spacer(Modifier.height(8.dp))
            Text(
                f.text,
                style = MiuixTheme.textStyles.body2,
                lineHeight = 21.sp,
                color = MiuixTheme.colorScheme.onBackground
            )
            Spacer(Modifier.height(10.dp))
            Text(
                buildString {
                    append(fmtFeedbackTime(f.at))
                    if (f.version.isNotBlank()) append(" · 提交于 ").append(f.version)
                    if (f.images.isNotEmpty()) append(" · 附图 ").append(f.images.size).append(" 张")
                },
                style = MiuixTheme.textStyles.footnote1,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary.copy(alpha = 0.8f)
            )
        }
    }
}

/**
 * 进度时间线：已收到 → 已查看 → 已立项 → 开发中 → 已完成；
 * 「暂不采纳」是终止分支，走到它后面就不再画没到的步骤。
 * 每一步的时间与备注都来自后台那条进度记录，客户端不猜。
 */
@Composable
private fun FeedbackTimeline(f: MyFeedback) {
    val order = listOf(
        "new" to "已收到",
        "reading" to "已查看",
        "accepted" to "已立项",
        "doing" to "开发中",
        "done" to "已完成",
    )
    val hit = f.progress.groupBy { it.state }.mapValues { it.value.last() }.toMutableMap()
    // 老反馈可能只剩"当前状态"一条：没有"已收到"就按提交时间补上，时间线才从第一步起
    if (!hit.containsKey("new") && f.at > 0L) {
        hit["new"] = com.hyperflowplus.ui.FeedbackStep("new", "", f.at)
    }
    val rejected = f.progress.lastOrNull { it.state == "rejected" }
    // 被否掉的：只留真正走到的步骤，后面没到的不再排灰色占位
    val rows = order.filter { (st, _) -> rejected == null || hit.containsKey(st) }
    Card(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 4.dp)
    ) {
        Column(Modifier.padding(16.dp)) {
            Text(
                "进度",
                style = MiuixTheme.textStyles.body1,
                color = MiuixTheme.colorScheme.onBackground
            )
            Spacer(Modifier.height(12.dp))
            rows.forEachIndexed { i, (st, label) ->
                val step = hit[st]
                val on = step != null
                Row(Modifier.fillMaxWidth()) {
                    Column(
                        Modifier.width(18.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Spacer(Modifier.height(5.dp))
                        Box(
                            Modifier
                                .size(9.dp)
                                .clip(CircleShape)
                                .background(
                                    if (on) MiuixTheme.colorScheme.primary
                                    else MiuixTheme.colorScheme.onSurface.copy(alpha = 0.18f)
                                )
                        )
                        if (i < rows.lastIndex || rejected != null) {
                            Box(
                                Modifier
                                    .width(2.dp)
                                    .height(24.dp)
                                    .background(
                                        if (on) MiuixTheme.colorScheme.primary.copy(alpha = 0.3f)
                                        else MiuixTheme.colorScheme.onSurface.copy(alpha = 0.1f)
                                    )
                            )
                        }
                    }
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f).padding(bottom = 10.dp)) {
                        Text(
                            label,
                            style = MiuixTheme.textStyles.body2,
                            color = if (on) MiuixTheme.colorScheme.onBackground
                            else MiuixTheme.colorScheme.onSurfaceVariantSummary.copy(alpha = 0.6f)
                        )
                        if (step != null && step.at > 0L) {
                            Text(
                                fmtFeedbackTime(step.at),
                                style = MiuixTheme.textStyles.footnote1,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                            )
                        }
                        if (step != null && step.note.isNotBlank()) {
                            Text(
                                step.note,
                                style = MiuixTheme.textStyles.footnote1,
                                lineHeight = 17.sp,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                            )
                        }
                    }
                }
            }
            if (rejected != null) {
                Row(Modifier.fillMaxWidth()) {
                    Column(
                        Modifier.width(18.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Spacer(Modifier.height(5.dp))
                        Box(
                            Modifier
                                .size(9.dp)
                                .clip(CircleShape)
                                .background(MiuixTheme.colorScheme.error)
                        )
                    }
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            "暂不采纳",
                            style = MiuixTheme.textStyles.body2,
                            color = MiuixTheme.colorScheme.error
                        )
                        if (rejected.at > 0L) {
                            Text(
                                fmtFeedbackTime(rejected.at),
                                style = MiuixTheme.textStyles.footnote1,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                            )
                        }
                        if (rejected.note.isNotBlank()) {
                            Text(
                                rejected.note,
                                style = MiuixTheme.textStyles.footnote1,
                                lineHeight = 17.sp,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                            )
                        }
                    }
                }
            }
        }
    }
}

/** 秒级时间戳 → "01-02 17:20"，不引日期库 */
private fun fmtFeedbackTime(sec: Long): String {
    if (sec <= 0L) return "时间未知"
    return runCatching {
        java.text.SimpleDateFormat("MM-dd HH:mm", java.util.Locale.CHINA)
            .format(java.util.Date(sec * 1000))
    }.getOrDefault("时间未知")
}

/**
 * 渠道图标：装了对应 App 就用真实图标（酷安），
 * 没装或者本来就不是 App（GitHub / 邮箱）就退成一句字母圆底 ——
 * 以前这里直接留空，只剩文字缩在右边，看着像漏了一张图。
 */
@Composable
private fun ChannelIcon(ch: FeedbackChannel, size: Dp) {
    val ctx = LocalContext.current
    var bmp by remember(ch.pkg) { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(ch.pkg) {
        if (ch.pkg.isBlank()) return@LaunchedEffect
        bmp = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            runCatching {
                val drawable = ctx.packageManager.getApplicationIcon(ch.pkg)
                val px = 128
                val out = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888)
                val canvas = android.graphics.Canvas(out)
                drawable.setBounds(0, 0, px, px)
                drawable.draw(canvas)
                out
            }.getOrNull()
        }
    }
    val b = bmp
    if (b != null) {
        Image(
            bitmap = b.asImageBitmap(),
            contentDescription = null,
            modifier = Modifier.size(size),
            contentScale = ContentScale.Fit
        )
        return
    }
    val letter = when {
        ch.label.contains("github", true) -> "GH"
        ch.label.contains("邮") || ch.url.startsWith("mailto:", true) -> "@"
        ch.label.isBlank() -> "?"
        else -> ch.label.take(1)
    }
    Box(
        Modifier
            .size(size)
            .clip(CircleShape)
            .background(MiuixTheme.colorScheme.onBackground.copy(alpha = 0.08f)),
        contentAlignment = Alignment.Center
    ) {
        Text(
            letter,
            style = MiuixTheme.textStyles.footnote1,
            color = MiuixTheme.colorScheme.onBackground.copy(alpha = 0.8f)
        )
    }
}

/** 一条渠道：平台图标 + 平台名 + 一句怎么找我，整行可点 */
@Composable
private fun ChannelRow(ch: FeedbackChannel, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(enabled = ch.url.isNotBlank(), onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        ChannelIcon(ch, 24.dp)
        Column(Modifier.weight(1f)) {
            Text(
                ch.label,
                style = MiuixTheme.textStyles.body1,
                color = MiuixTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (ch.hint.isNotBlank()) {
                Text(
                    ch.hint,
                    style = MiuixTheme.textStyles.footnote1,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        if (ch.url.isNotBlank()) {
            Icon(
                imageVector = Icons.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = MiuixTheme.colorScheme.onBackground.copy(alpha = 0.45f),
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

/**
 * 联系作者：后台配了哪些平台就列哪些（现在只有酷安）。
 *
 * 原来「关于」里那行一点就直飞酷安，开了第二个平台之后这行就会变成
 * "到底该点哪个"的偏心入口；这里统一成一个列表，加平台只改后台。
 */
@Composable
fun ContactsScreen(onBack: () -> Unit, onOpenPropose: () -> Unit = {}) {
    val ctx = LocalContext.current
    val channels = remember { ContributorsApi.channels(ctx) }
    val act = com.hyperflowplus.demu.DemuActivation
    // 我自己的酷安账号：激活时绑的那个，不用再填
    val myUid = remember { act.coolapkUid(ctx).orEmpty() }
    val myName = remember { act.coolapkName(ctx).orEmpty() }
    // 作者头像：酷安头像按 UID 拼，几个尺寸都试一遍；全挂就用 GitHub 头像兜底
    val authorAvatars = remember {
        val base = ContributorsApi.coolapkAvatarBase("4112338")
        listOf(
            "${base}_avatar_big.jpg",
            "${base}_avatar_512.jpg",
            "${base}_avatar.jpg",
            "https://github.com/wjx2951874.png?size=200"
        )
    }
    // 我的头像同理，只试酷安那几个尺寸
    val myAvatars = remember(myUid) {
        if (myUid.isBlank()) emptyList()
        else {
            val base = ContributorsApi.coolapkAvatarBase(myUid)
            listOf("${base}_avatar_big.jpg", "${base}_avatar_512.jpg", "${base}_avatar.jpg")
        }
    }
    KsuPage(
        title = "作者与反馈",
        onBack = onBack,
        largeTitle = "作者与反馈",
        subtitle = "想反馈就照着提，想找我挑一个渠道"
    ) {
        /* 第一层：作者本人。只有一个渠道时（现在就是酷安），
           联系方式并进这张卡，不再在页面底下另摆一行"酷安"。 */
        item(key = "author") {
            Card(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp)
            ) {
                Column {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Box(
                            Modifier
                                .size(64.dp)
                                .clip(CircleShape)
                        ) {
                            RemoteAvatar(authorAvatars, 64.dp)
                        }
                        Column(Modifier.weight(1f)) {
                            Text(
                                "翰德姆",
                                fontSize = 22.sp,
                                fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold,
                                color = MiuixTheme.colorScheme.onBackground
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                "HyperFlow 作者",
                                style = MiuixTheme.textStyles.footnote1,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                            )
                        }
                    }
                    if (channels.size == 1) {
                        val ch = channels.first()
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clickable {
                                    runCatching {
                                        ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(ch.url)))
                                    }
                                }
                                .padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 16.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            ChannelIcon(ch, 22.dp)
                            Spacer(Modifier.width(10.dp))
                            Text(
                                ch.label + " · " + ch.hint,
                                style = MiuixTheme.textStyles.footnote1,
                                color = MiuixTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }
        }
        /* 第二层：我自己。绑的是哪个酷安号，一眼能对上，
           省得反馈里还得自己再报一遍账号 */
        item(key = "me") {
            Card(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp)
            ) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                    ) {
                        if (myAvatars.isNotEmpty()) {
                            RemoteAvatar(myAvatars, 44.dp)
                        } else {
                            Box(
                                Modifier
                                    .fillMaxSize()
                                    .background(MiuixTheme.colorScheme.primary.copy(alpha = 0.12f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    myName.take(1).ifBlank { "?" },
                                    style = MiuixTheme.textStyles.body1,
                                    color = MiuixTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                    Column(Modifier.weight(1f)) {
                        Text(
                            if (myName.isBlank()) "还没有绑定酷安账号" else myName,
                            style = MiuixTheme.textStyles.body1,
                            color = MiuixTheme.colorScheme.onBackground
                        )
                        Spacer(Modifier.height(3.dp))
                        Text(
                            if (myUid.isBlank()) "激活后这里会显示你绑的账号"
                            else "酷安 UID " + myUid,
                            style = MiuixTheme.textStyles.footnote1,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                        )
                    }
                }
            }
        }
        /* 第三层：提建议。标题按正文字号、行间留白加大，
           之前跟作者昵称一个字号，比副标题还抢眼 */
        item(key = "propose") {
            Card(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp)
            ) {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .clickable { onOpenPropose() }
                        .padding(horizontal = 16.dp, vertical = 16.dp)
                ) {
                    Text(
                        "提个建议",
                        style = MiuixTheme.textStyles.body1,
                        color = MiuixTheme.colorScheme.onBackground
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "功能想法、用着别扭的地方；采纳后会记进致谢名单。提过的进度在提交页右上角三个点里看。",
                        style = MiuixTheme.textStyles.footnote1,
                        lineHeight = 18.sp,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                    )
                }
            }
        }
        /* 后台配了不止一个渠道时，才在底下单独列一遍 */
        if (channels.size > 1) {
            item(key = "chTitle") {
                Text(
                    "也可以来这些地方找我",
                    style = MiuixTheme.textStyles.footnote1,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    modifier = Modifier.padding(horizontal = 22.dp, vertical = 8.dp)
                )
            }
            item(key = "list") {
                Card(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp)
                ) {
                    Column {
                        channels.forEachIndexed { i, ch ->
                            if (i > 0) {
                                HorizontalDivider(
                                    modifier = Modifier.padding(start = 52.dp),
                                    thickness = 0.5.dp,
                                    color = MiuixTheme.colorScheme.dividerLine.copy(alpha = 0.7f)
                                )
                            }
                            ChannelRow(ch) {
                                runCatching {
                                    ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(ch.url)))
                                }
                            }
                        }
                    }
                }
            }
        }
        item(key = "note") {
            Text(
                "反馈被采纳并做进版本后，会把你的名字记进「致谢与许可」。",
                style = MiuixTheme.textStyles.footnote1,
                lineHeight = 18.sp,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary.copy(alpha = 0.8f),
                modifier = Modifier.padding(horizontal = 22.dp, vertical = 10.dp)
            )
        }
    }
}

/** 附图缩略图：解一张小图铺在卡片里，点一下就知道删哪张 */
@Composable
private fun Thumb(uri: Uri, size: Dp) {
    val ctx = LocalContext.current
    var bmp by remember(uri) { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(uri) {
        bmp = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            runCatching {
                ctx.contentResolver.openInputStream(uri)?.use {
                    android.graphics.BitmapFactory.decodeStream(it)
                }
            }.getOrNull()
        }
    }
    val b = bmp
    if (b != null) {
        Image(
            bitmap = b.asImageBitmap(),
            contentDescription = null,
            modifier = Modifier
                .size(size)
                .clip(RoundedCornerShape(10.dp)),
            contentScale = ContentScale.Crop
        )
    } else {
        Box(
            Modifier
                .size(size)
                .clip(RoundedCornerShape(10.dp))
                .background(MiuixTheme.colorScheme.onBackground.copy(alpha = 0.06f))
        )
    }
}

/**
 * 提交前把图压一下：长边 1440、JPEG 70。
 *
 * 相册里的原图动辄几 MB，base64 再涨三成，几个 MB 的请求在弱网下基本必超时；
 * 反馈附图只要能看清界面就够，不需要原图。
 */
private fun compressForUpload(ctx: Context, uri: Uri): ByteArray? = runCatching {
    val bounds = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
    ctx.contentResolver.openInputStream(uri)?.use {
        android.graphics.BitmapFactory.decodeStream(it, null, bounds)
    }
    var sample = 1
    while (bounds.outWidth / sample > 2880 || bounds.outHeight / sample > 2880) sample *= 2
    val src = ctx.contentResolver.openInputStream(uri)?.use {
        android.graphics.BitmapFactory.decodeStream(
            it, null,
            android.graphics.BitmapFactory.Options().apply { inSampleSize = sample }
        )
    } ?: return@runCatching null
    val scale = minOf(1f, 1440f / maxOf(src.width, src.height))
    val dst = if (scale < 1f) {
        android.graphics.Bitmap.createScaledBitmap(
            src,
            (src.width * scale).toInt().coerceAtLeast(1),
            (src.height * scale).toInt().coerceAtLeast(1),
            true
        )
    } else src
    val out = java.io.ByteArrayOutputStream()
    dst.compress(android.graphics.Bitmap.CompressFormat.JPEG, 70, out)
    if (dst !== src) dst.recycle()
    src.recycle()
    out.toByteArray()
}.getOrNull()

/**
 * 按用户选的档位拼日志。
 * 0 = 空；1 = 设备与运行状态；2 = 再加最近 20 条操作记录（激活、校验、取消、撤回等）。
 */
private fun buildSubmitLog(ctx: Context, level: Int): org.json.JSONObject {
    val o = org.json.JSONObject()
    if (level <= 0) return o
    val act = com.hyperflowplus.demu.DemuActivation
    runCatching {
        o.put("os", com.hyperflowplus.demu.HfSystemInfo.osVersion(ctx).orEmpty())
        o.put("uptimeMin", android.os.SystemClock.elapsedRealtime() / 60000)
        o.put("activatedAt", act.activatedAt(ctx).orEmpty())
        o.put("androidIdTail", act.androidId(ctx).takeLast(6))
    }
    if (level >= 2) {
        runCatching {
            val ev = act.events(ctx)
            val arr = org.json.JSONArray()
            ev.takeLast(20).forEach { e ->
                arr.put(
                    org.json.JSONObject()
                        .put("at", e.at)
                        .put("kind", e.kind)
                        .put("title", e.title)
                        .put("note", e.note)
                )
            }
            o.put("eventCount", ev.size)
            o.put("events", arr)
        }
    }
    return o
}
