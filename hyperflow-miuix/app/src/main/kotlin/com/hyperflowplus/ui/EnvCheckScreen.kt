package com.hyperflowplus.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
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
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop
import top.yukonga.miuix.kmp.glass.GlassIconButton
import top.yukonga.miuix.kmp.glass.GlassTopAppBar
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.ChevronBackward
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 环境检测清单页（1.2.0-beta19 新增）。
 *
 * 背景：首页原来把 Root / LSPosed / 作用域压成三条红黄绿灯，勾选了什么、还缺哪一项、
 * 缺了该关哪个功能，全靠点弹窗猜。这里改成一张清单：
 *  - 基础环境（root / KernelSU / LSPosed daemon / 模块是否连上框架）
 *  - 作用域逐项列（系统框架、小米互联、信任服务、分身、电话），每项直接写"缺了会怎样、怎么办"
 *  - 本机根本没有对应服务的，给出「关掉那个功能」的按钮，而不是让他去勾一个不存在的项
 *
 * 作用域状态以 libxposed service 快照为准（框架从 modules_config.db 直给），
 * 不再用脚本读文件覆盖 —— 之前正是覆盖导致「勾了还黄」。
 */
private val EnvGreen = Color(0xFF34C759)
private val EnvYellow = Color(0xFFFF9F0A)
private val EnvRed = Color(0xFFFF3B30)

/** 清单行：level 3=正常 / 1=缺（可修） / 0=不可用 */
private data class EnvRow(
    val title: String,
    val detail: String,
    val level: Int,
    val actionLabel: String? = null,
    val action: (() -> Unit)? = null,
)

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
    val glassBackdrop = rememberLayerBackdrop(backgroundColor = MiuixTheme.colorScheme.surface)
    val pageScroll = rememberScrollState()
    val isScrolled = pageScroll.canScrollBackward

    // 轻量环境检查：只查 root / KSU 版本 / lspd 存活，跑一次即可（作用域不吃这套，走框架快照）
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
        EnvRow(
            "Root 权限", if (rootOk == true) "已授予" else "未授予（root / KernelSU / Magisk / APatch 任一）",
            if (rootOk == true) 3 else 0
        ),
        EnvRow(
            "Root 管理器", if (ksuVer == "none") "未检测到 KernelSU / Magisk / APatch" else ksuVer,
            if (ksuVer == "none") 1 else 3
        ),
        EnvRow(
            "LSPosed 框架", if (lspdAlive == true) "守护进程在运行" else "未运行（模块不会被注入）",
            if (lspdAlive == true) 3 else 0
        ),
        EnvRow(
            "模块连接框架",
            if (fw.active) "已连接 ${fw.frameworkName} ${fw.frameworkVersion}".trim() else "模块未启用或被框架禁用",
            if (fw.active) 3 else 0
        ),
        EnvRow(
            "小米互联服务", if (milinkInstalled) "已安装" else "未安装，通知流转不可用",
            if (milinkInstalled) 3 else 0
        ),
    )

    val scopeRows = buildList {
        // 基础：这两项决定模块能不能干活
        add(
            EnvRow(
                "系统框架作用域", if (fw.scoped(ModuleFrameworkState.FRAMEWORK))
                    "已勾选（android / system）" else "未勾选 → 锁屏凭证捕获不可用",
                if (fw.scoped(ModuleFrameworkState.FRAMEWORK)) 3 else 1
            )
        )
        add(
            EnvRow(
                "小米互联服务作用域", if (fw.scoped("com.milink.service"))
                    "已勾选 → 通知 / 短信流转正常" else "未勾选 → 流转完全不可用",
                if (fw.scoped("com.milink.service")) 3 else 1
            )
        )
        // 功能级：只在功能开启时才要求，缺了只影响该功能
        if (silentOn) {
            val ok = trustInstalled && fw.scoped("com.xiaomi.trustservice")
            add(
                EnvRow(
                    "妙享直通 · 信任服务",
                    when {
                        !trustInstalled -> "这台手机没有信任服务 → 关掉妙享直通即可，其它功能不受影响"
                        fw.scoped("com.xiaomi.trustservice") -> "已勾选 → 连接时自动填密码"
                        else -> "缺 com.xiaomi.trustservice 作用域 → 自动填密码不可用"
                    },
                    if (ok) 3 else 1,
                    actionLabel = if (!trustInstalled) "关掉妙享直通" else null,
                    action = if (!trustInstalled) ({ state.set("silent_auth", false); state.clearAuth() }) else null
                )
            )
        }
        if (cloneOn) {
            val ok = mirrorInstalled && fw.scoped("com.xiaomi.mirror")
            add(
                EnvRow(
                    "应用双开流转 · 分身",
                    when {
                        !mirrorInstalled -> "这台手机没有分身服务 → 关掉双开流转即可"
                        fw.scoped("com.xiaomi.mirror") -> "已勾选 → 双开通知可流转"
                        else -> "缺 com.xiaomi.mirror 作用域 → 分身通知不会流转"
                    },
                    if (ok) 3 else 1,
                    actionLabel = if (!mirrorInstalled) "关掉双开流转" else null,
                    action = if (!mirrorInstalled) ({ state.set("clone_transfer", false) }) else null
                )
            )
        }
        if (incallInstalled) {
            add(
                EnvRow(
                    "来电流转 · 电话",
                    if (fw.scoped("com.android.incallui")) "已勾选 → 亮屏也能流转来电"
                    else "缺 com.android.incallui 作用域 → 来电只能在锁屏时流转",
                    if (fw.scoped("com.android.incallui")) 3 else 1
                )
            )
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MiuixTheme.colorScheme.surface,
        contentWindowInsets = WindowInsets.systemBars.only(WindowInsetsSides.Horizontal),
        topBar = {
            GlassTopAppBar(
                title = "环境检测",
                backdrop = glassBackdrop,
                progressiveBlur = true,
                expandable = false,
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
        Column(
            modifier = Modifier
                .fillMaxSize()
                .nestedScroll(topBarScrollBehavior.nestedScrollConnection)
                .verticalScroll(pageScroll)
                .padding(inner)
                .padding(horizontal = 16.dp)
                .padding(top = 4.dp)
        ) {
            EnvGroup("基础环境") {
                baseRows.forEach { EnvItem(it) }
            }

            Spacer(Modifier.height(18.dp))
            EnvGroup("作用域（以 LSPosed 框架上报为准）") {
                if (!fw.active) {
                    Text(
                        "模块还没连上框架，作用域读不到。先确认上面「模块连接框架」是正常。",
                        style = MiuixTheme.textStyles.body2,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                    )
                } else {
                    scopeRows.forEach { EnvItem(it) }
                }
            }

            Spacer(Modifier.height(14.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                TextButton(
                    text = "重新检测",
                    onClick = { detected = !detected }
                )
                TextButton(
                    text = "一键勾选推荐作用域",
                    onClick = {
                        Thread { runCatching { RootExec.su(fixLspScript()) } }.start()
                        android.widget.Toast.makeText(
                            ctx, "已写入 LSPosed 配置，重启手机后生效", android.widget.Toast.LENGTH_LONG
                        ).show()
                    }
                )
            }

            Spacer(Modifier.height(10.dp))
            Text(
                "勾选后需要重启手机（或点「重新检测」）才会生效。" +
                    "作用域读的是 LSPosed 框架自己上报的配置，不是本应用猜的。",
                style = MiuixTheme.textStyles.footnote1,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                modifier = Modifier.padding(horizontal = 2.dp)
            )
            Spacer(Modifier.height(28.dp))
        }
    }
}

@Composable
private fun EnvGroup(title: String, content: @Composable () -> Unit) {
    Text(
        title,
        style = MiuixTheme.textStyles.footnote1,
        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
        modifier = Modifier.padding(start = 14.dp, bottom = 6.dp)
    )
    Card(Modifier.fillMaxWidth()) {
        Column { content() }
    }
}

@Composable
private fun EnvItem(row: EnvRow) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                row.title,
                style = MiuixTheme.textStyles.body1,
                color = MiuixTheme.colorScheme.onSurface
            )
            Spacer(Modifier.height(2.dp))
            Text(
                row.detail,
                style = MiuixTheme.textStyles.footnote1,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary
            )
        }
        Spacer(Modifier.width(10.dp))
        if (row.actionLabel != null && row.action != null) {
            TextButton(text = row.actionLabel, onClick = row.action)
        } else {
            val c = when (row.level) {
                3 -> EnvGreen
                1 -> EnvYellow
                else -> EnvRed
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                androidx.compose.foundation.layout.Box(
                    Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .then(Modifier.background(c))
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = when (row.level) {
                        3 -> "正常"
                        1 -> "待处理"
                        else -> "不可用"
                    },
                    style = MiuixTheme.textStyles.footnote1,
                    color = c
                )
            }
        }
    }
}
