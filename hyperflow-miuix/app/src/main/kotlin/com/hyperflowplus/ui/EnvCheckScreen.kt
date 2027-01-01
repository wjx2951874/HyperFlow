package com.hyperflowplus.ui

import android.content.Context
import android.os.Handler
import android.os.Looper
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.hyperflowplus.ModuleFrameworkState
import com.hyperflowplus.RootExec
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.glass.GlassIconButton
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.Refresh
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 环境检测（beta42 整页重做）。
 *
 * 用户提的三个问题直接决定了这一版：
 *  1. "重新检测没什么用，只是更新个时间" —— 原来点刷新只重跑了一次 shell，而作用域读的是
 *     `ModuleFrameworkState.snapshot`，那份快照只在模块绑定框架时更新一次，所以页面怎么点
 *     都不会变，必须杀掉后台重进才有"最新"。现在刷新会**真的去磁盘读 LSPosed 的配置**
 *     （scope 文本文件 + modules_config.db 两代格式都读），再和内存快照比对。
 *     顺便就能诊断出最关键的情况：配置已经改了，但框架还没重新读。
 *  2. "没办法按功能分类" —— 不再按"基础环境 / 作用域"这种实现视角分组，改成按功能：
 *     一个功能一行，写清它需要谁、正常能干什么、缺了会失去什么。
 *  3. "跨屏协同服务关了识别不出来" —— 加一次 `pm list packages -d`，
 *     服务被系统停用时勾了作用域也不生效，这种行单独标红。
 *
 * 顶部状态不再用对号图标（用户不喜欢），改成"可用项数 / 总数 + 进度条"。
 */

private val OK_GREEN = Color(0xFF34C759)
private val WARN_ORANGE = Color(0xFFFF9F0A)
private val ERR_RED = Color(0xFFFF453A)

/** 一项功能：它需要谁、正常时怎样、缺了会怎样 */
private data class Feature(
    val name: String,
    /** 需要的作用域标识（ModuleFrameworkState.FRAMEWORK 表示系统框架） */
    val needPkg: String,
    /** 这个作用域在界面上怎么称呼 */
    val needLabel: String,
    /** 作用齐全时能干什么 */
    val whenOk: String,
    /** 缺作用域时会失去什么 */
    val whenMissing: String,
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
    // 框架上报的快照；读 .value 会订阅后续变化
    val fw = ModuleFrameworkState.snapshot.value

    var rootOk by remember { mutableStateOf<Boolean?>(null) }
    var ksuVer by remember { mutableStateOf("none") }
    var lspdAlive by remember { mutableStateOf<Boolean?>(null) }
    /** 磁盘上真实的作用域配置 */
    var diskScope by remember { mutableStateOf<Set<String>?>(null) }
    /** 被系统停用的包 */
    var disabled by remember { mutableStateOf<Set<String>>(emptySet()) }
    var checking by remember { mutableStateOf(false) }
    var detected by remember { mutableStateOf(0) }

    LaunchedEffect(detected) {
        Thread {
            val out = runCatching {
                RootExec.su(
                    "id -u 2>/dev/null; echo ==K; " +
                        "ksud -V 2>/dev/null || magisk -V 2>/dev/null || apd -V 2>/dev/null || echo none; echo ==L; " +
                        "pidof lspd 2>/dev/null || pidof lspd_64 2>/dev/null || echo none; echo ==S; " +
                        // 磁盘上的作用域：老版写 scope 文本文件，新版写 modules_config.db
                        "for d in /data/adb/lspd/config /data/adb/modules/lsposed/config " +
                        "/data/adb/modules/zygisk_lsposed/config; do " +
                        "[ -f \"\$d/scope/com.hyperflowplus\" ] && cat \"\$d/scope/com.hyperflowplus\"; done 2>/dev/null; " +
                        "for db in /data/adb/lspd/config/modules_config.db " +
                        "/data/adb/modules/lsposed/config/modules_config.db " +
                        "/data/adb/modules/zygisk_lsposed/config/modules_config.db; do " +
                        "[ -f \"\$db\" ] && sqlite3 \"\$db\" \"SELECT s.app_pkg_name FROM scope s " +
                        "JOIN modules m ON s.mid=m.mid WHERE m.module_pkg_name='com.hyperflowplus';\" 2>/dev/null; done; " +
                        "echo ==D; " +
                        // 被停用的包：跨屏协同/互联服务关掉时落在这一份里
                        "pm list packages -d 2>/dev/null | grep -E 'milink|trustservice|xiaomi.mirror|incallui' || true"
                )
            }.getOrNull() ?: ""

            val uid = out.substringBefore("==K").trim()
            val k = out.substringAfter("==K").substringBefore("==L").trim().ifBlank { "none" }
            val l = out.substringAfter("==L").substringBefore("==S").trim().ifBlank { "none" }
            val sBlock = out.substringAfter("==S").substringBefore("==D")
            val dBlock = out.substringAfter("==D")

            val scopeOnDisk = sBlock.lines().map { it.trim() }.filter { it.isNotEmpty() }.toSet()
            val offPkgs = dBlock.lines().map { it.trim().removePrefix("package:") }.filter { it.isNotEmpty() }.toSet()

            Handler(Looper.getMainLooper()).post {
                rootOk = uid == "0"
                ksuVer = k
                lspdAlive = l != "none"
                diskScope = scopeOnDisk
                disabled = offPkgs
                checking = false
            }
        }.start()
    }

    // 判定用哪份作用域：磁盘读到就以磁盘为准（那才是刚勾的），读不到退回框架快照
    val effectiveScope = diskScope ?: fw.scope
    val scopeWorks = fw.active || diskScope != null
    fun scoped(pkg: String): Boolean = effectiveScope.any {
        it == pkg || (pkg == ModuleFrameworkState.FRAMEWORK && (it == "android" || it == "system"))
    }
    // 磁盘和快照对不上 = 改了配置，框架还没读到
    val scopeStale = diskScope != null && fw.active && diskScope != fw.scope

    val silentOn = state.cfg.optBoolean("silent_auth", false)
    val cloneOn = state.cfg.optBoolean("clone_transfer", false)
    val trustInstalled = remember { pkgExists(ctx, "com.xiaomi.trustservice") }
    val mirrorInstalled = remember { pkgExists(ctx, "com.xiaomi.mirror") }
    val incallInstalled = remember { pkgExists(ctx, "com.android.incallui") }
    val milinkInstalled = remember { pkgExists(ctx, "com.milink.service") }

    // 功能清单：只列这台机器上真能开的功能，服务都没装的不占位置
    val features = buildList {
        add(
            Feature(
                name = "通知 / 短信流转",
                needPkg = "com.milink.service",
                needLabel = "小米互联服务",
                whenOk = "通知和短信可以在平板、电脑上收发",
                whenMissing = "完全流转不了",
            )
        )
        add(
            Feature(
                name = "锁屏凭证捕获",
                needPkg = ModuleFrameworkState.FRAMEWORK,
                needLabel = "系统框架",
                whenOk = "锁屏下也能拿到互联凭证，妙享直通不中断",
                whenMissing = "锁屏后妙享直通失效",
            )
        )
        if (silentOn && trustInstalled) {
            add(
                Feature(
                    name = "妙享直通",
                    needPkg = "com.xiaomi.trustservice",
                    needLabel = "小米信任服务",
                    whenOk = "连接时自动填登录密码",
                    whenMissing = "连接时仍需手动输密码",
                )
            )
        }
        if (cloneOn && mirrorInstalled) {
            add(
                Feature(
                    name = "双开流转",
                    needPkg = "com.xiaomi.mirror",
                    needLabel = "小米分身",
                    whenOk = "双开出来的第二个微信、QQ 也能流转",
                    whenMissing = "只有主空间能流转",
                )
            )
        }
        if (incallInstalled) {
            add(
                Feature(
                    name = "来电流转",
                    needPkg = "com.android.incallui",
                    needLabel = "电话界面",
                    whenOk = "亮屏来电也能转到平板、电脑",
                    whenMissing = "只有锁屏来电才会转",
                )
            )
        }
    }

    val featureStates = features.map { f ->
        Triple(f, scoped(f.needPkg) && scopeWorks, disabled.contains(f.needPkg))
    }
    val readyCount = featureStates.count { it.second && !it.third }
    val totalCount = featureStates.size

    val baseRows = listOf(
        "Root 权限" to when (rootOk) {
            true -> "已取得 · $ksuVer"
            false -> "未取得，作用域读不到也改不了"
            null -> "读取中"
        },
        "模块连接" to if (fw.active) "已连接 ${fw.frameworkName} ${fw.frameworkVersion}".trim()
        else "未连接，模块没被框架加载",
        "框架守护进程" to when (lspdAlive) {
            true -> "在运行"
            false -> "未运行，模块不会被注入"
            null -> "读取中"
        },
        "小米互联服务" to if (milinkInstalled) "已安装" else "未安装，流转相关都用不了",
    )

    KsuPage(
        title = "环境检测",
        onBack = onBack,
        modifier = modifier,
        largeTitle = "环境检测",
        subtitle = "一项功能一行，缺什么写在后面",
        actions = {
            GlassIconButton(
                onClick = {
                    if (!checking) {
                        checking = true
                        detected++
                        android.widget.Toast.makeText(
                            ctx, "重新读取配置…", android.widget.Toast.LENGTH_SHORT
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
        },
    ) {
        item(key = "hero") {
            SummaryCard(
                ready = readyCount,
                total = totalCount,
                stale = scopeStale,
                modifier = Modifier.padding(horizontal = 12.dp),
            )
        }

        // 配置改了但框架没读到 —— 这正是"必须杀后台重进"的根因
        if (scopeStale) {
            item(key = "stale") {
                NoticeCard(
                    title = "配置已改，框架还没读到",
                    text = "磁盘上的作用域和框架上报的不一致。重启手机，或在 LSPosed 里重载模块之后才会生效。",
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
                    actionText = "立即生效（会短暂闪屏）",
                    onAction = {
                        // 老版本"重新检测"会闪一下，就是这一步：软重启 zygote，让框架重新读作用域配置。
                        // 不用整机重启，但屏幕会黑一下、所有 App 重新拉起，所以按钮文案要先说清。
                        Thread {
                            runCatching { RootExec.su("setprop ctl.restart zygote") }
                            Handler(Looper.getMainLooper()).post {
                                android.widget.Toast.makeText(
                                    ctx,
                                    "已重载框架，稍等一下重新打开 HyperFlow",
                                    android.widget.Toast.LENGTH_LONG
                                ).show()
                            }
                        }.start()
                    },
                )
            }
        }

        item(key = "featTitle") { SmallTitle("按功能看") }
        item(key = "featList") {
            Card(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp)
            ) {
                Column {
                    featureStates.forEachIndexed { i, item ->
                        FeatureRow(feature = item.first, ok = item.second, serviceOff = item.third)
                        if (i != featureStates.lastIndex) {
                            Box(
                                Modifier
                                    .fillMaxWidth()
                                    .padding(start = 16.dp)
                                    .height(0.5.dp)
                                    .background(MiuixTheme.colorScheme.onBackground.copy(alpha = 0.08f))
                            )
                        }
                    }
                }
            }
        }

        item(key = "baseTitle") { SmallTitle("基础环境") }
        item(key = "baseList") {
            Card(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp)
            ) {
                Column {
                    baseRows.forEach { row ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                row.first,
                                style = MiuixTheme.textStyles.body1,
                                color = MiuixTheme.colorScheme.onBackground
                            )
                            Spacer(Modifier.weight(1f))
                            Text(
                                row.second,
                                style = MiuixTheme.textStyles.body2,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }

        // 缺的作用域：直接给包名，能复制去 LSPosed 勾
        val missing = featureStates
            .filter { !it.second && !it.third }
            .map { it.first }
            .distinctBy { it.needPkg }
        if (missing.isNotEmpty()) {
            item(key = "fixTitle") { SmallTitle("去 LSPosed 勾这些") }
            item(key = "fixList") {
                Card(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp)
                ) {
                    Column {
                        missing.forEach { f ->
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .padding(start = 16.dp, end = 8.dp, top = 4.dp, bottom = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        if (f.needPkg == ModuleFrameworkState.FRAMEWORK) "android" else f.needPkg,
                                        style = MiuixTheme.textStyles.body1,
                                        color = MiuixTheme.colorScheme.onBackground
                                    )
                                    Text(
                                        f.needLabel,
                                        style = MiuixTheme.textStyles.footnote1,
                                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                                    )
                                }
                                TextButton(
                                    text = "复制",
                                    onClick = {
                                        runCatching {
                                            val pkg =
                                                if (f.needPkg == ModuleFrameworkState.FRAMEWORK) "android" else f.needPkg
                                            val cm = ctx.getSystemService(android.content.ClipboardManager::class.java)
                                            cm.setPrimaryClip(android.content.ClipData.newPlainText("scope", pkg))
                                            android.widget.Toast.makeText(
                                                ctx, "已复制 $pkg", android.widget.Toast.LENGTH_SHORT
                                            ).show()
                                        }
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }

        item(key = "tail") {
            Text(
                "作用域是 LSPosed 的授权清单：没勾的包模块碰不到，对应功能就不生效。",
                style = MiuixTheme.textStyles.footnote1,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary.copy(alpha = 0.8f),
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp)
            )
        }
    }
}

/** 顶部结论卡：数字 + 进度条，不用对号图标 */
@Composable
private fun SummaryCard(ready: Int, total: Int, stale: Boolean, modifier: Modifier = Modifier) {
    Card(modifier.fillMaxWidth()) {
        Column(Modifier.padding(18.dp)) {
            Row(verticalAlignment = Alignment.Bottom) {
                Text(
                    "$ready",
                    style = MiuixTheme.textStyles.headline1,
                    color = MiuixTheme.colorScheme.onBackground
                )
                Text(
                    " / $total 项可用",
                    style = MiuixTheme.textStyles.body2,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    modifier = Modifier.padding(bottom = 5.dp)
                )
            }
            Spacer(Modifier.height(10.dp))
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(MiuixTheme.colorScheme.onBackground.copy(alpha = 0.10f))
            ) {
                Box(
                    Modifier
                        .fillMaxWidth(if (total == 0) 0f else ready.toFloat() / total)
                        .height(4.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(if (ready == total) OK_GREEN else WARN_ORANGE)
                )
            }
            Spacer(Modifier.height(10.dp))
            Text(
                when {
                    total == 0 -> "没有可检测的功能"
                    ready == total && stale -> "配置都有了，但还没生效"
                    ready == total -> "全部功能都可用"
                    ready == 0 -> "现在一个功能都用不了"
                    else -> "还有 ${total - ready} 项缺东西"
                },
                style = MiuixTheme.textStyles.body2,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary
            )
        }
    }
}

/** 提示卡：配置未生效这类必须让人看见的事 */
@Composable
private fun NoticeCard(
    title: String,
    text: String,
    modifier: Modifier = Modifier,
    actionText: String? = null,
    onAction: (() -> Unit)? = null,
) {
    Card(modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(WARN_ORANGE)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    title,
                    style = MiuixTheme.textStyles.body1,
                    color = MiuixTheme.colorScheme.onBackground
                )
            }
            Spacer(Modifier.height(6.dp))
            Text(
                text,
                style = MiuixTheme.textStyles.body2,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary
            )
            if (actionText != null && onAction != null) {
                Spacer(Modifier.height(12.dp))
                Button(
                    onClick = onAction,
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColorsPrimary()
                ) {
                    Text(actionText)
                }
            }
        }
    }
}

/**
 * 一项功能：状态点 + 名称 + 右边"可用 / 缺作用域 / 服务被停用"，
 * 下面一行说清它依赖谁、现在会失去什么。
 */
@Composable
private fun FeatureRow(feature: Feature, ok: Boolean, serviceOff: Boolean) {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(
                        when {
                            serviceOff -> ERR_RED
                            ok -> OK_GREEN
                            else -> WARN_ORANGE
                        }
                    )
            )
            Spacer(Modifier.width(10.dp))
            Text(
                feature.name,
                style = MiuixTheme.textStyles.body1,
                color = MiuixTheme.colorScheme.onBackground,
                modifier = Modifier.weight(1f)
            )
            Text(
                when {
                    serviceOff -> "服务被停用"
                    ok -> "可用"
                    else -> "缺作用域"
                },
                style = MiuixTheme.textStyles.body2,
                color = when {
                    serviceOff -> ERR_RED
                    ok -> OK_GREEN
                    else -> WARN_ORANGE
                }
            )
        }
        Spacer(Modifier.height(4.dp))
        Text(
            buildString {
                append("需要「").append(feature.needLabel).append("」")
                when {
                    serviceOff -> append("。它在系统设置里被停用了，勾作用域也不会生效")
                    ok -> append("：").append(feature.whenOk)
                    else -> append("，现在").append(feature.whenMissing)
                }
            },
            style = MiuixTheme.textStyles.footnote1,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary
        )
    }
}

/** 装了没装 */
private fun pkgExists(ctx: Context, pkg: String): Boolean = try {
    ctx.packageManager.getApplicationInfo(pkg, 0)
    true
} catch (e: Exception) {
    false
}
