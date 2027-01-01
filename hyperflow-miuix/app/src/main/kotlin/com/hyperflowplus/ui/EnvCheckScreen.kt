package com.hyperflowplus.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.hyperflowplus.ModuleFrameworkState
import com.hyperflowplus.RootExec
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop
import top.yukonga.miuix.kmp.glass.GlassIconButton
import top.yukonga.miuix.kmp.glass.GlassTopAppBar
import top.yukonga.miuix.kmp.glass.glassPanel
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.ChevronBackward
import top.yukonga.miuix.kmp.icon.extended.Ok
import top.yukonga.miuix.kmp.material.GlassShape
import top.yukonga.miuix.kmp.material.GlassShadows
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
 * 环境检测清单页（beta21 重做）。
 *
 * 上一版是一列白底文字 + 两个裸文字按钮，用户评价"太难看了"。
 * 这一版按 Miuix 的层次来：
 *  - 顶部一张结论卡：彩色圆图标 + 一句话结论 + 通过项计数，进页先看结论；
 *  - 中间按「基础环境 / 作用域」分组，官方 Card 承载，行内左侧彩色圆点，
 *    只有"能一键修"的行才在右侧出现按钮；
 *  - 底部一条玻璃操作栏：采样页面内容做的真玻璃（layerBackdrop + glassPanel），
 *    主按钮走官方 Button，不再用两个裸文字按钮。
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

    val topBarScrollBehavior = MiuixScrollBehavior()
    val pageBackdrop = rememberLayerBackdrop(backgroundColor = MiuixTheme.colorScheme.surface)
    val pageScroll = rememberScrollState()
    val isScrolled = pageScroll.canScrollBackward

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
    val headColor = when (headLevel) {
        3 -> OkGreen
        1 -> WarnYellow
        else -> BadRed
    }
    val headTitle = when (headLevel) {
        3 -> "一切就绪"
        1 -> "还差几项"
        else -> "环境有问题"
    }
    val headDesc = when (headLevel) {
        3 -> "模块已接管小米互联，功能全部可用"
        1 -> "$passed/$total 项通过，下面标黄的还要处理"
        else -> "$passed/$total 项通过，先修红色的"
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MiuixTheme.colorScheme.surface,
        contentWindowInsets = WindowInsets.systemBars.only(WindowInsetsSides.Horizontal),
        topBar = {
            GlassTopAppBar(
                title = "环境检测",
                backdrop = pageBackdrop,
                progressiveBlur = true,
                expandable = true,
                scrollBehavior = topBarScrollBehavior,
                backgroundAlpha = { if (isScrolled) 1f else 0f },
                navigationIcon = {
                    GlassIconButton(onClick = onBack) {
                        Icon(
                            imageVector = MiuixIcons.ChevronBackward,
                            contentDescription = "返回",
                            modifier = Modifier.size(28.dp)
                        )
                    }
                }
            )
        }
    ) { inner ->
        Box(Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .layerBackdrop(pageBackdrop)
                    .nestedScroll(topBarScrollBehavior.nestedScrollConnection)
                    .verticalScroll(pageScroll)
                    .padding(inner)
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 108.dp)
            ) {
                Spacer(Modifier.height(8.dp))

                // 顶部结论卡
                Card(Modifier.fillMaxWidth()) {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(headColor.copy(alpha = 0.16f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = MiuixIcons.Ok,
                                contentDescription = null,
                                tint = headColor,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text(headTitle, style = MiuixTheme.textStyles.title4, color = MiuixTheme.colorScheme.onSurface)
                            Spacer(Modifier.height(3.dp))
                            Text(
                                headDesc,
                                style = MiuixTheme.textStyles.footnote1,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                            )
                        }
                    }
                }

                Spacer(Modifier.height(18.dp))
                GroupLabel("基础环境")
                Spacer(Modifier.height(6.dp))
                Card(Modifier.fillMaxWidth()) {
                    Column {
                        baseRows.forEach { RowItem(it) }
                    }
                }

                Spacer(Modifier.height(18.dp))
                GroupLabel("作用域")
                Spacer(Modifier.height(6.dp))
                Card(Modifier.fillMaxWidth()) {
                    Column {
                        if (!fw.active) {
                            Text(
                                "模块还没连上框架，作用域读不到。先解决上面「模块连接」那一项。",
                                style = MiuixTheme.textStyles.footnote1,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)
                            )
                        } else {
                            scopeRows.forEach { RowItem(it) }
                        }
                    }
                }

                Spacer(Modifier.height(16.dp))
                Text(
                    "作用域读的是 LSPosed 框架上报的配置。勾选后需要重启手机才会生效。",
                    style = MiuixTheme.textStyles.footnote1,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    modifier = Modifier.padding(horizontal = 2.dp)
                )
            }

            // 底部玻璃操作栏：采样页面内容，不是实色块
            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 20.dp)
                    .clip(RoundedCornerShape(26.dp))
                    .glassPanel(
                        backdrop = pageBackdrop,
                        shape = GlassShape(26.dp),
                        shadow = GlassShadows.Regular
                    )
                    .padding(horizontal = 10.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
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

@Composable
private fun GroupLabel(text: String) {
    Text(
        text,
        style = MiuixTheme.textStyles.footnote1,
        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
        modifier = Modifier.padding(start = 14.dp)
    )
}

@Composable
private fun RowItem(row: CheckRow) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        val c = when (row.level) {
            3 -> OkGreen
            1 -> WarnYellow
            else -> BadRed
        }
        Box(
            Modifier
                .size(9.dp)
                .clip(CircleShape)
                .background(c)
        )
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(row.title, style = MiuixTheme.textStyles.body1, color = MiuixTheme.colorScheme.onSurface)
            Spacer(Modifier.height(2.dp))
            Text(
                row.detail,
                style = MiuixTheme.textStyles.footnote1,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary
            )
        }
        if (row.fixLabel != null && row.fix != null) {
            Spacer(Modifier.width(10.dp))
            TextButton(text = row.fixLabel, onClick = row.fix)
        }
    }
}
