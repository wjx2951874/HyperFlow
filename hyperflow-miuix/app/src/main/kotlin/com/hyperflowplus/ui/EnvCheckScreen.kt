package com.hyperflowplus.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hyperflowplus.ModuleFrameworkState
import com.hyperflowplus.RootExec
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.glass.GlassIconButton
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.Info
import top.yukonga.miuix.kmp.icon.extended.Ok
import top.yukonga.miuix.kmp.icon.extended.Refresh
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

private fun accentOf(level: Int) = when (level) {
    3 -> OkGreen
    1 -> WarnYellow
    else -> BadRed
}

private fun levelText(level: Int) = when (level) {
    3 -> "正常"
    1 -> "待处理"
    else -> "不可用"
}

/**
 * 环境检测页。
 *
 * beta25 整页重做。上一版虽然照了 KSU 的骨架，但用户仍然说"太单一 / 按钮难看"，原因很具体：
 *  1) 顶上只有一行 `BasicComponent`，没有"一眼看完全局"的信息量；
 *  2) `重新检测` 和 `勾选推荐作用域` 两个按钮并排挂在列表末尾 —— 又宽又丑，
 *     而且 KSU 从来不把"刷新"这种操作摆在正文里；
 *  3) 每一行只有 标题+说明，没问题也看不出"正常"两个字，扫一眼不知道几项过了。
 *
 * 这版的做法：
 *  - 顶栏右上角挂一个 40dp 玻璃圆按钮做刷新，正文里不再出现"重新检测"；
 *  - 顶部一张状态大卡：圆形状态图标 + 结论 + 通过比例 + 进度条，
 *    一眼能看出"5 项里过了 4 项还差 1 项"；
 *  - 检查行右侧直接标出「正常 / 待处理 / 不可用」，只有真有问题才给"去解决"；
 *  - 末尾只留一个主按钮（勾选推荐作用域）。
 *
 * 玻璃只出现在顶栏与返回键上：自绘的 `glassPanel` 链在部分机器上会崩，
 * 官方 `GlassCard` 又不带 backdrop，所以卡片不硬上玻璃色。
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
    // beta31：点了刷新必须"看得见反应" —— 检测中按钮变淡不可点，结束后记下时间戳显示在顶卡上
    var checking by remember { mutableStateOf(false) }
    var lastChecked by remember { mutableStateOf("") }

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
                checking = false
                lastChecked = java.text.SimpleDateFormat("HH:mm:ss", java.util.Locale.US)
                    .format(java.util.Date())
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
            if (lspdAlive == true) "守护进程在运行" else "未运行，模块无法注入",
            if (lspdAlive == true) 3 else 0
        ),
        CheckRow(
            "模块连接",
            if (fw.active) "已连接 ${fw.frameworkName} ${fw.frameworkVersion}".trim() else "模块未启用，或已被框架禁用",
            if (fw.active) 3 else 0
        ),
        CheckRow(
            "小米互联服务",
            if (milinkInstalled) "已安装" else "未安装，通知与短信流转不可用",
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
                        !trustInstalled -> "设备未安装信任服务，该功能不会生效"
                        fw.scoped("com.xiaomi.trustservice") -> "已勾选 · 连接时自动填密码"
                        else -> "未勾选 com.xiaomi.trustservice 作用域"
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
                        !mirrorInstalled -> "设备未安装分身服务，该功能不会生效"
                        fw.scoped("com.xiaomi.mirror") -> "已勾选 · 双开通知可流转"
                        else -> "未勾选 com.xiaomi.mirror 作用域"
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
                    else "未勾选 com.android.incallui 作用域，来电仅在锁屏时流转",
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
        1 -> "下面标黄的那几项处理一下就好"
        else -> "下面标红的那几项先修，不然模块跑不起来"
    }

    // 到底缺哪些作用域（底部清单用）。只算这台机器上真的装了/开了的服务，
    // 免得让人去勾一个根本不存在的包。
    val missingPkgs = buildList {
        if (fw.active) {
            if (!fw.scoped(ModuleFrameworkState.FRAMEWORK)) add("android")
            if (!fw.scoped("com.milink.service")) add("com.milink.service")
            if (silentOn && trustInstalled && !fw.scoped("com.xiaomi.trustservice")) add("com.xiaomi.trustservice")
            if (cloneOn && mirrorInstalled && !fw.scoped("com.xiaomi.mirror")) add("com.xiaomi.mirror")
            if (incallInstalled && !fw.scoped("com.android.incallui")) add("com.android.incallui")
        }
    }

    KsuPage(
        title = "环境检测",
        onBack = onBack,
        modifier = modifier,
        subtitle = "HyperFlow 接管小米互联的前提条件",
        actions = {
            // 刷新收进顶栏：KSU 从不把"重新检测"这种操作摆在正文里。
            // 点下去必须看得见：图标变淡 = 正在跑，跑完记时间戳显示在顶卡上。
            GlassIconButton(
                onClick = {
                    if (!checking) {
                        checking = true
                        detected = !detected
                        android.widget.Toast.makeText(
                            ctx, "正在重新检测…", android.widget.Toast.LENGTH_SHORT
                        ).show()
                    }
                },
                size = 40.dp
            ) {
                Icon(
                    imageVector = MiuixIcons.Light.Refresh,
                    contentDescription = "重新检测",
                    modifier = Modifier.size(20.dp),
                    tint = MiuixTheme.colorScheme.onBackground.copy(alpha = if (checking) 0.3f else 1f)
                )
            }
        }
    ) {
        item(key = "hero") {
            HeroCard(
                level = headLevel,
                passed = passed,
                total = total,
                title = headTitle,
                desc = headDesc,
                checking = checking,
                lastChecked = lastChecked,
                modifier = Modifier.padding(horizontal = 12.dp),
            )
        }

        item(key = "baseTitle") { SmallTitle(text = "基础环境") }
        item(key = "base") {
            Card(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp)
            ) {
                Column {
                    baseRows.forEach { CheckItem(it) }
                }
            }
        }

        item(key = "scopeTitle") { SmallTitle(text = "作用域") }
        item(key = "scope") {
            Card(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp)
            ) {
                Column {
                    if (!fw.active) {
                        BasicComponent(
                            title = "模块还没连上框架",
                            summary = "无法读取作用域，请先处理上方「模块连接」项。"
                        )
                    } else {
                        scopeRows.forEach { CheckItem(it) }
                    }
                }
            }
        }

        item(key = "hint") {
            Text(
                "作用域状态取自 LSPosed 框架上报的配置，勾选后需重启设备方可生效。",
                fontSize = 13.sp,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                modifier = Modifier
                    .padding(horizontal = 20.dp)
                    .padding(top = 10.dp)
            )
        }

        // 原来这里是「勾选推荐作用域」按钮，点了往 LSPosed 的 modules_config.db 里插 scope。
        // 实测没用：INSERT 依赖 modules 表里已有 com.hyperflowplus 这条记录，
        // 框架没识别到模块时一行都插不进去；就算插进去也要重启才生效，
        // 用户看不到任何变化。改成把缺的包名列出来，复制去 LSPosed 手动勾。
        if (fw.active && missingPkgs.isNotEmpty()) {
            item(key = "fixTitle") { SmallTitle(text = "缺的作用域") }
            item(key = "fixList") {
                Card(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp)
                ) {
                    Column {
                        BasicComponent(
                            title = "在 LSPosed 中勾选",
                            summary = "路径：模块 → HyperFlow → 作用域，勾选下列包后重启设备"
                        )
                        missingPkgs.forEach { pkg ->
                            BasicComponent(
                                title = pkg,
                                endActions = {
                                    TextButton(
                                        text = "复制",
                                        onClick = {
                                            runCatching {
                                                val cm = ctx.getSystemService(
                                                    android.content.ClipboardManager::class.java
                                                )
                                                cm.setPrimaryClip(
                                                    android.content.ClipData.newPlainText("scope", pkg)
                                                )
                                                android.widget.Toast.makeText(
                                                    ctx, "已复制 $pkg", android.widget.Toast.LENGTH_SHORT
                                                ).show()
                                            }
                                        }
                                    )
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * 顶部状态卡：圆形状态图标 + 结论 + 通过比例 + 进度条。
 * 目的就是让"太单一"消失 —— 打开页面第一屏就能知道整体情况，不用往下翻。
 */
@Composable
private fun HeroCard(
    level: Int,
    passed: Int,
    total: Int,
    title: String,
    desc: String,
    checking: Boolean,
    lastChecked: String,
    modifier: Modifier = Modifier,
) {
    val accent = accentOf(level)
    Card(modifier.fillMaxWidth()) {
        Column(Modifier.padding(20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(accent.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (level == 3) MiuixIcons.Ok else MiuixIcons.Info,
                        contentDescription = null,
                        modifier = Modifier.size(24.dp),
                        tint = accent
                    )
                }
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        title,
                        fontSize = 19.sp,
                        fontWeight = FontWeight.Bold,
                        color = MiuixTheme.colorScheme.onBackground
                    )
                    Spacer(Modifier.height(3.dp))
                    Text(
                        desc,
                        fontSize = 13.sp,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                    )
                }
                Spacer(Modifier.width(12.dp))
                Text(
                    "$passed/$total",
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                    color = accent
                )
            }

            Spacer(Modifier.height(16.dp))

            // 通过比例条：底槽 + 已通过的部分
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(accent.copy(alpha = 0.16f))
            ) {
                if (passed > 0 && total > 0) {
                    Box(
                        Modifier
                            .fillMaxHeight()
                            .fillMaxWidth(passed.toFloat() / total.toFloat())
                            .background(accent)
                    )
                }
            }

            Spacer(Modifier.height(10.dp))

            Row(verticalAlignment = Alignment.CenterVertically) {
                StatusDot(3)
                Spacer(Modifier.width(6.dp))
                Text(
                    "正常 $passed 项",
                    fontSize = 12.sp,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                )
                Spacer(Modifier.width(16.dp))
                if (total - passed > 0) {
                    StatusDot(1)
                    Spacer(Modifier.width(6.dp))
                    Text(
                        "待处理 ${total - passed} 项",
                        fontSize = 12.sp,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                    )
                }
                Spacer(Modifier.weight(1f))
                // 点了刷新之后这里会变，证明它真的在跑
                Text(
                    if (checking) "正在检测…" else if (lastChecked.isNotEmpty()) "上次 $lastChecked" else "",
                    fontSize = 12.sp,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary.copy(alpha = 0.7f)
                )
            }
        }
    }
}

/** 状态圆点：正常绿 / 待处理黄 / 不可用红 */
@Composable
private fun StatusDot(level: Int) {
    Box(
        Modifier
            .size(8.dp)
            .clip(CircleShape)
            .background(accentOf(level))
    )
}

/**
 * 一行清单：官方 `BasicComponent`。
 * 右侧常态显示状态文字，只有真能修的时候才换成操作按钮 —— 
 * 之前所有行都只挂圆点，用户扫一眼看不出到底过了几项。
 */
@Composable
private fun CheckItem(row: CheckRow) {
    val accent = accentOf(row.level)
    val fixLabel = row.fixLabel
    val fix = row.fix
    BasicComponent(
        title = row.title,
        summary = row.detail,
        startAction = { StatusDot(row.level) },
        endActions = {
            if (fixLabel != null && fix != null) {
                TextButton(text = fixLabel, onClick = fix)
            } else {
                Text(
                    levelText(row.level),
                    fontSize = 13.sp,
                    color = accent
                )
            }
        }
    )
}
