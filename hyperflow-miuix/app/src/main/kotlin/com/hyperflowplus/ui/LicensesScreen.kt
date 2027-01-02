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
    var proposing by remember { mutableStateOf(false) }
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
    if (proposing) {
        BackHandler { proposing = false }
        ProposePage(onBack = { proposing = false })
    } else if (person != null) {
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

        // 让看名单的人也有路可走：直接写、直接提交，不用自己组织一段话去私信。
        item(key = "propose") {
            Card(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp)
            ) {
                ArrowPreference(
                    title = "我也想提个建议",
                    summary = "功能想法、用着别扭的地方，都能提",
                    onClick = { proposing = true }
                )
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
private fun ProposePage(onBack: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var kind by remember { mutableStateOf("新功能") }
    /* 日志档位：0 不带 / 1 简要 / 2 详细。默认简要 —— 定位问题够用，
       又不至于把一堆操作记录无脑传上去。 */
    var logLevel by remember { mutableStateOf(1) }
    var text by remember { mutableStateOf("") }
    var sending by remember { mutableStateOf(false) }
    var done by remember { mutableStateOf(false) }
    var err by remember { mutableStateOf("") }
    var picked by remember { mutableStateOf(listOf<Uri>()) }
    // 渠道在进页时读一次缓存（和名单同一次请求写入），不再单独打网络
    val channels = remember { ContributorsApi.channels(ctx) }

    // 系统相册选择器：不用申请存储权限（minSdk 33 走 PhotoPicker 本身就不要权限）
    val picker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickMultipleVisualMedia(4)
    ) { uris ->
        if (uris.isNotEmpty()) {
            picked = (picked + uris).distinct().take(4)
            err = ""
        }
    }

    fun submit() {
        if (sending) return
        val body = text.trim()
        if (body.length < 4) {
            err = "多写两句吧，太短了看不出你想要什么"
            return
        }
        err = ""
        sending = true
        val act = com.hyperflowplus.demu.DemuActivation
        val ver = runCatching {
            ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName
        }.getOrNull().orEmpty()
        val log = buildSubmitLog(ctx, logLevel)
        val shots = picked.toList()
        scope.launch {
            val e = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                // 图先单张传（拿 id），再和正文一起提交：一张几 MB 塞进同一个请求容易超时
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
            if (e == null) done = true else err = e
        }
    }

    KsuPage(
        title = "提个建议",
        onBack = onBack,
        largeTitle = if (done) "记下了" else "提个建议",
        subtitle = if (done) "谢谢，这条会有人看" else "不用填账号，发过来就行"
    ) {
        if (done) {
            item(key = "done") {
                Card(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp)
                ) {
                    Column(Modifier.padding(16.dp)) {
                        Text(
                            "收到了",
                            style = MiuixTheme.textStyles.title4,
                            color = MiuixTheme.colorScheme.onBackground
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            "已经连账号和设备的上下文一起存进后台，不用再补一句我用的是某某手机。" +
                                "\n\n后来这条被采纳、并且真做进某个版本，就会把你的名字和版本" +
                                "记进上面那份名单。",
                            style = MiuixTheme.textStyles.body2,
                            lineHeight = 20.sp,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                        )
                        Spacer(Modifier.height(16.dp))
                        Button(
                            onClick = onBack,
                            colors = ButtonDefaults.buttonColorsPrimary(),
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("回致谢页") }
                    }
                }
            }
        } else {
            // 类型 + 日志档位：照设置页「界面外观」那种设置行 + 玻璃下拉。
            // 原来那两颗自画胶囊只在两个选项时勉强好看，日志再加一档就排不下了。
            item(key = "kind") {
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
                        GlassDropdownPreference(
                            title = "附带日志",
                            summary = when (logLevel) {
                                0 -> "只发上面写的内容，不带任何运行信息"
                                1 -> "再带上系统版本、运行时长、激活时间"
                                else -> "简要之外再加最近 20 条操作记录（激活、校验、取消等）"
                            },
                            items = listOf("不带", "简要", "详细"),
                            selectedIndex = logLevel,
                            backdrop = LocalPageBackdrop.current,
                            onSelectedIndexChange = { i -> logLevel = i; err = "" }
                        )
                    }
                }
            }
            item(key = "form") {
                Card(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp)
                ) {
                    Column(Modifier.padding(16.dp)) {
                        TextField(
                            value = text,
                            onValueChange = { text = it; err = "" },
                            modifier = Modifier.fillMaxWidth(),
                            label = if (kind == "新功能") "想要个什么功能，怎么用着更顺" else "在哪儿出的问题，点了什么、看到什么",
                            singleLine = false
                        )
                        if (err.isNotBlank()) {
                            Spacer(Modifier.height(10.dp))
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
                                        // 点缩略图 = 删掉这张（不多挂一个删除键，小图上塞不下）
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
                                "· 日志按上面选的档位：不带 / 简要（运行多久、激活时间）/ " +
                                "详细（再加最近 20 条操作记录）\n" +
                                "· 你自己挑的那几张图\n\n" +
                                "只带这些，方便直接定位问题，不收集其它内容。\n" +
                                "不想在这儿写，也可以从上面的渠道直接找我。",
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
        AppIcon(pkg = ch.pkg, size = 24.dp)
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
fun ContactsScreen(onBack: () -> Unit) {
    val ctx = LocalContext.current
    val channels = remember { ContributorsApi.channels(ctx) }
    KsuPage(
        title = "联系作者",
        onBack = onBack,
        largeTitle = "联系作者",
        subtitle = "问题、想法、要删数据，都从这儿找我"
    ) {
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
        item(key = "tip") {
            Text(
                "列表会跟着开的新平台变，这里看到的永远是最新的。\n" +
                    "反馈被采纳并做进版本后，会把你的名字记进「致谢与许可」。",
                style = MiuixTheme.textStyles.footnote1,
                lineHeight = 17.sp,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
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
