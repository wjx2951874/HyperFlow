package com.hyperflowplus.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.add
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hyperflowplus.ModuleFrameworkState
import com.hyperflowplus.RootExec
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.glass.GlassCard
import top.yukonga.miuix.kmp.glass.GlassIconButton
import top.yukonga.miuix.kmp.glass.GlassTopAppBar
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.ChevronBackward
import top.yukonga.miuix.kmp.theme.MiuixTheme

private val OkGreen = Color(0xFF34C759)
private val WarnYellow = Color(0xFFFF9F0A)
private val BadRed = Color(0xFFFF3B30)

/** 清单行：level 3=正常 / 1=待处理 / 0=不可用 */
private data class CheckRow(
    val title: String,
    val detail: String,
    val level: Int,
    val fixLabel: String? = null,
    val fix: (() -> Unit)? = null,
)

/**
 * 环境检测清单页。
 *
 * beta23：**整页按 KernelSU 的 AboutMiuix 结构重写**，不再自己造排版。
 * 之前几版的问题都是"学和 KSU 不一样"：
 *  - 用 `verticalScroll` + `expandable = true` 想让顶栏自己折叠 —— KSU 根本不这么干；
 *  - 自己画分组标签、彩色圆点、两行文本 —— KSU 用的是官方 `SmallTitle` / `BasicComponent`；
 *  - 自己搞玻璃底栏 —— KSU 是把操作按钮放在列表最后。
 *
 * KSU 的真实写法（AboutMiuix.kt）：
 *  1) 内容用 `LazyColumn` + `contentPadding = innerPadding`；
 *  2) 大标题是**列表第一个 item**，自己用 `onSizeChanged` 记高度，
 *     `scrollProgress = offset / headerHeight` 驱动淡出缩放；
 *  3) 顶栏 `expandable = false`，靠 `titleAlpha` 从 0 渐显紧凑标题、
 *     `backgroundAlpha = if (progress == 1f) 1f else 0f` 只有滚到底才出色带，
 *     `isContentScrolled = listState.canScrollBackward` 报告按钮浮动状态；
 *  4) 卡片用 `GlassCard`，行用 `BasicComponent(title, summary, startAction, endActions)`，
 *     分组用 `SmallTitle`，操作按钮放列表末尾。
 *
 * 作用域状态一律取 libxposed service 快照（框架直给），不用脚本读的覆盖。
 */
@Composable
fun EnvCheckScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    onOpenAuthSetup: () -> Unit = {},
) {
    BackHandler { onBack() }

    val ctx = LocalContext.current
    val state = com.hyperflowplus.HFState
    val fw = ModuleFrameworkState.snapshot.value

    var rootOk by remember { mutableStateOf<Boolean?>(null) }
    var ksuVer by remember { mutableStateOf("none") }
    var lspdAlive by remember { mutableStateOf<Boolean?>(null) }
    var detected by remember { mutableStateOf(false) }

    LaunchedEffect(detected) {
        Thread {
            val out = runCatching {
                RootExec.su(
                    "id -u 2>/dev/null; echo ==K; " +
                        "ksud -V 2>/dev/null || magisk -V 2>/dev/null || apd -V 2>/dev/null || echo none; echo ==L; " +
                        "pidof lspd 2>/dev/null || pidof lspd_64 2>/dev/null || echo none"
                )
            }.getOrNull() ?: ""
            val uid = out.substringBefore("==K").trim()
            val k = out.substringAfter("==K").substringBefore("==L").trim().ifBlank { "none" }
            val l = out.substringAfter("==L").trim().ifBlank { "none" }
            android.os.Handler(android.os.Looper.getMainLooper()).post {
                rootOk = uid == "0"
                ksuVer = k
                lspdAlive = l != "none"
            }
        }.start()
    }

    fun pkgExists(p: String) = runCatching { ctx.packageManager.getPackageInfo(p, 0) }.isSuccess

    val milinkInstalled = remember { pkgExists("com.milink.service") }
    val trustInstalled = remember { pkgExists("com.xiaomi.trustservice") }
    val mirrorInstalled = remember { pkgExists("com.xiaomi.mirror") }
    val incallInstalled = remember { pkgExists("com.android.incallui") }

    val silentOn = state.cfg.optBoolean("silent_auth", false)
    val cloneOn = state.cfg.optBoolean("clone_transfer", false)

    val baseRows = listOf(
        CheckRow(
            "Root 权限",
            if (rootOk == true) "已授予" else "未授予：需要 root / KernelSU / Magisk / APatch 之一",
            if (rootOk == true) 3 else 0
        ),
        CheckRow(
            "Root 管理器",
            if (ksuVer == "none") "未检测到 KernelSU / Magisk / APatch" else ksuVer,
            if (ksuVer == "none") 1 else 3
        ),
        CheckRow(
            "LSPosed 框架",
            if (lspdAlive == true) "守护进程在运行" else "未运行，模块不会被注入",
            if (lspdAlive == true) 3 else 0
        ),
        CheckRow(
            "模块连接",
            if (fw.active) "已连接 ${fw.frameworkName} ${fw.frameworkVersion}".trim() else "模块未启用，或被框架禁用",
            if (fw.active) 3 else 0
        ),
        CheckRow(
            "小米互联服务",
            if (milinkInstalled) "已安装" else "未安装，通知与短信流转都不可用",
            if (milinkInstalled) 3 else 0
        ),
    )

    val scopeRows = buildList {
        add(
            CheckRow(
                "系统框架",
                if (fw.scoped(ModuleFrameworkState.FRAMEWORK)) "已勾选 · 锁屏凭证捕获可用"
                else "未勾选 · 锁屏时读不到凭证，妙享直通会失效",
                if (fw.scoped(ModuleFrameworkState.FRAMEWORK)) 3 else 1
            )
        )
        add(
            CheckRow(
                "小米互联服务",
                if (fw.scoped("com.milink.service")) "已勾选 · 通知 / 短信流转正常"
                else "未勾选 · 流转完全不可用",
                if (fw.scoped("com.milink.service")) 3 else 1
            )
        )
        if (silentOn) {
            val ok = trustInstalled && fw.scoped("com.xiaomi.trustservice")
            add(
                CheckRow(
                    "妙享直通 · 信任服务",
                    when {
                        !trustInstalled -> "这台手机没有信任服务，开着也用不了"
                        fw.scoped("com.xiaomi.trustservice") -> "已勾选 · 连接时自动填密码"
                        else -> "缺 com.xiaomi.trustservice 作用域"
                    },
                    if (ok) 3 else 1,
                    fixLabel = if (!trustInstalled) "关掉功能" else null,
                    fix = if (!trustInstalled) ({ state.set("silent_auth", false); state.clearAuth() }) else null
                )
            )
        }
        if (cloneOn) {
            val ok = mirrorInstalled && fw.scoped("com.xiaomi.mirror")
            add(
                CheckRow(
                    "双开流转 · 分身",
                    when {
                        !mirrorInstalled -> "这台手机没有分身服务，开着也用不了"
                        fw.scoped("com.xiaomi.mirror") -> "已勾选 · 双开通知可流转"
                        else -> "缺 com.xiaomi.mirror 作用域"
                    },
                    if (ok) 3 else 1,
                    fixLabel = if (!mirrorInstalled) "关掉功能" else null,
                    fix = if (!mirrorInstalled) ({ state.set("clone_transfer", false) }) else null
                )
            )
        }
        if (incallInstalled) {
            add(
                CheckRow(
                    "来电流转 · 电话",
                    if (fw.scoped("com.android.incallui")) "已勾选 · 亮屏来电也能流转"
                    else "缺 com.android.incallui 作用域，只能锁屏流转",
                    if (fw.scoped("com.android.incallui")) 3 else 1
                )
            )
        }
    }

    val allRows = baseRows + scopeRows
    val total = allRows.size
    val passed = allRows.count { it.level == 3 }
    val blocked = allRows.any { it.level == 0 }
    val headLevel = if (blocked) 0 else if (passed == total) 3 else 1
    val headTitle = when (headLevel) {
        3 -> "一切就绪"
        1 -> "还差几项"
        else -> "环境有问题"
    }
    val headDesc = when (headLevel) {
        3 -> "模块已接管小米互联，功能全部可用"
        1 -> "$passed/$total 项通过，标黄的那几项还要处理"
        else -> "$passed/$total 项通过，红色那几项先修"
    }

    // ---- KSU AboutMiuix 同款滚动进度 ----
    val topAppBarScrollBehavior = MiuixScrollBehavior()
    val lazyListState = rememberLazyListState()
    var headerHeightPx by remember { mutableStateOf(0) }
    val scrollProgress by remember {
        derivedStateOf {
            if (headerHeightPx <= 0) {
                0f
            } else {
                val index = lazyListState.firstVisibleItemIndex
                val offset = lazyListState.firstVisibleItemScrollOffset
                if (index > 0) 1f else (offset.toFloat() / headerHeightPx).coerceIn(0f, 1f)
            }
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MiuixTheme.colorScheme.surface,
        contentWindowInsets = WindowInsets.systemBars
            .add(WindowInsets.displayCutout)
            .only(WindowInsetsSides.Horizontal),
        topBar = {
            GlassTopAppBar(
                title = "环境检测",
                backdrop = LocalGlassBackdrop.current,
                progressiveBlur = true,
                expandable = false,
                scrollBehavior = topAppBarScrollBehavior,
                // 紧凑标题随滚动渐显（KSU 口径：0.35 之后才开始出现）
                titleAlpha = { ((scrollProgress - 0.35f) / 0.65f).coerceIn(0f, 1f) },
                // 只有完全滚上去才出色带 —— 不滚动时顶栏是干净的
                backgroundAlpha = { if (scrollProgress == 1f) 1f else 0f },
                isContentScrolled = lazyListState.canScrollBackward,
                navigationIcon = {
                    GlassIconButton(onClick = onBack) {
                        Icon(
                            imageVector = MiuixIcons.ChevronBackward,
                            contentDescription = "返回",
                            modifier = Modifier.size(28.dp),
                            tint = MiuixTheme.colorScheme.onBackground
                        )
                    }
                }
            )
        }
    ) { inner ->
        LazyColumn(
            state = lazyListState,
            modifier = Modifier
                .fillMaxSize()
                .nestedScroll(topAppBarScrollBehavior.nestedScrollConnection),
            contentPadding = PaddingValues(
                top = inner.calculateTopPadding(),
                bottom = inner.calculateBottomPadding() + 24.dp
            ),
            overscrollEffect = null,
        ) {
            // 大标题：列表第一个 item，自己上报高度给 scrollProgress
            item(key = "header") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .onSizeChanged { headerHeightPx = it.height }
                        .padding(horizontal = 20.dp)
                ) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "环境检测",
                        fontSize = 34.sp,
                        fontWeight = FontWeight.Bold,
                        color = MiuixTheme.colorScheme.onBackground
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "HyperFlow 要靠这些才能接管小米互联，缺哪项先修哪项",
                        fontSize = 14.sp,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                    )
                    Spacer(Modifier.height(16.dp))
                }
            }

            item(key = "summary") {
                GlassCard(modifier = Modifier.padding(horizontal = 12.dp)) {
                    BasicComponent(
                        title = headTitle,
                        summary = headDesc,
                        startAction = { StatusDot(headLevel) }
                    )
                }
            }

            item(key = "baseTitle") { SmallTitle(text = "基础环境") }
            item(key = "base") {
                GlassCard(modifier = Modifier.padding(horizontal = 12.dp)) {
                    baseRows.forEach { CheckItem(it) }
                }
            }

            item(key = "scopeTitle") { SmallTitle(text = "作用域") }
            item(key = "scope") {
                GlassCard(modifier = Modifier.padding(horizontal = 12.dp)) {
                    if (!fw.active) {
                        BasicComponent(
                            title = "模块还没连上框架",
                            summary = "作用域读不到。先解决上面「模块连接」那一项。"
                        )
                    } else {
                        scopeRows.forEach { CheckItem(it) }
                    }
                }
            }

            item(key = "hint") {
                Text(
                    "作用域读的是 LSPosed 框架上报的配置。勾选后需要重启手机才会生效。",
                    fontSize = 13.sp,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    modifier = Modifier.padding(horizontal = 20.dp).padding(top = 12.dp)
                )
            }

            // 操作按钮放列表末尾（KSU 的 ScriptRunMiuix 就是这种排法，不做悬浮玻璃条）
            item(key = "actions") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp)
                        .padding(top = 16.dp, bottom = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    TextButton(
                        text = "重新检测",
                        onClick = { detected = !detected },
                        modifier = Modifier.weight(1f)
                    )
                    Button(
                        onClick = {
                            Thread { runCatching { RootExec.su(fixLspScript()) } }.start()
                            android.widget.Toast.makeText(
                                ctx, "已写入 LSPosed 配置，重启手机后生效", android.widget.Toast.LENGTH_LONG
                            ).show()
                        },
                        modifier = Modifier.weight(1.4f)
                    ) {
                        Text("勾选推荐作用域")
                    }
                }
            }
        }
    }
}

/** 状态圆点：正常绿 / 待处理黄 / 不可用红 */
@Composable
private fun StatusDot(level: Int) {
    val c = when (level) {
        3 -> OkGreen
        1 -> WarnYellow
        else -> BadRed
    }
    Box(
        Modifier
            .size(8.dp)
            .clip(CircleShape)
            .background(c)
    )
}

/** 一行清单：官方 BasicComponent（标题 + 说明 + 左侧圆点 + 右侧可修操作） */
@Composable
private fun CheckItem(row: CheckRow) {
    val fixLabel = row.fixLabel
    val fix = row.fix
    if (fixLabel != null && fix != null) {
        BasicComponent(
            title = row.title,
            summary = row.detail,
            startAction = { StatusDot(row.level) },
            endActions = {
                TextButton(text = fixLabel, onClick = fix)
            }
        )
    } else {
        BasicComponent(
            title = row.title,
            summary = row.detail,
            startAction = { StatusDot(row.level) }
        )
    }
}
