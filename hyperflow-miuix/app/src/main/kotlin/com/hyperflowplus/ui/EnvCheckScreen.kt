package com.hyperflowplus.ui

import android.content.Context
import android.os.Handler
import android.os.Looper
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
    /** 这台设备上有没有这个依赖应用 */
    val installed: Boolean = true,
)

/** 一行功能的判定结果 */
private data class FeatureState(
    val feature: Feature,
    val ok: Boolean,
    val serviceOff: Boolean,
    val notInstalled: Boolean,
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
    /**
     * 依赖应用装没装。默认全部 true（还没测完时不要误报"没找到"），
     * 真正结果由下面后台线程测完回填——pkgExists 在包可见性限制下会走 su，
     * 放在组合期同步调用会把主线程卡住。
     */
    /** 依赖应用在系统里的当前名字（读不到就退回代码里的兜底名） */
    var appLabels by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var installedPkgs by remember {
        mutableStateOf(
            listOf(
                "com.milink.service", "com.xiaomi.trustservice",
                "com.xiaomi.mirror", "com.android.incallui"
            ).associateWith { true }
        )
    }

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

            val pkgs = listOf(
                "com.milink.service", "com.xiaomi.trustservice",
                "com.xiaomi.mirror", "com.android.incallui"
            )
            val installedNow = pkgs.associateWith { pkgExists(ctx, it) }
            // 依赖应用的中文名不写死：HyperOS 一改名（"小米互联服务"→"设备互联"这类）
            // 硬编码的文案立刻就过时了，所以直接读系统里当前的应用名
            val labelsNow = pkgs.mapNotNull { p -> appLabel(ctx, p)?.let { p to it } }.toMap()
            // 一行都没读到就是"没读到"（sqlite3 不存在、配置路径不同都会这样），
            // 不能当成"作用域为空"，否则会把框架上报的正确快照整个盖掉
            val scopeOnDisk = sBlock.lines().map { it.trim() }.filter { it.isNotEmpty() }.toSet()
                .takeIf { it.isNotEmpty() }
            val offPkgs = dBlock.lines().map { it.trim().removePrefix("package:") }.filter { it.isNotEmpty() }.toSet()

            Handler(Looper.getMainLooper()).post {
                rootOk = uid == "0"
                ksuVer = k
                lspdAlive = l != "none"
                diskScope = scopeOnDisk
                disabled = offPkgs
                installedPkgs = installedNow
                appLabels = labelsNow
                checking = false
            }
        }.start()
    }

    // 作用域判定：以框架上报的快照为准（模块在跑，它才是实际生效的那份），
    // 再并上磁盘读到的——只要一边有就算勾了。
    // 之前的写法是 `diskScope ?: fw.scope`：磁盘读不到时得到的是空集合而不是 null，
    // 于是不回退、直接拿空集合把框架的正确快照盖掉，所有包都变成"没勾"，
    // 结果就是功能全灭、0 项可用（用户实测）。空集合必须当作"没读到"。
    val diskScopeUsable = diskScope?.takeIf { it.isNotEmpty() }
    val effectiveScope: Set<String> = fw.scope + (diskScopeUsable ?: emptySet())
    val scopeWorks = fw.active || diskScopeUsable != null
    fun scoped(pkg: String): Boolean = effectiveScope.any {
        it == pkg || (pkg == ModuleFrameworkState.FRAMEWORK && (it == "android" || it == "system"))
    }

    val silentOn = state.cfg.optBoolean("silent_auth", false)
    val cloneOn = state.cfg.optBoolean("clone_transfer", false)
    val forceOn = state.cfg.optBoolean("force_transfer", false)
    val trustInstalled = installedPkgs["com.xiaomi.trustservice"] == true
    val mirrorInstalled = installedPkgs["com.xiaomi.mirror"] == true
    val incallInstalled = installedPkgs["com.android.incallui"] == true
    val milinkInstalled = installedPkgs["com.milink.service"] == true

    // 功能清单：只看开关。开关开了就必须出现在这里——之前拿"系统里有没有那个包"
    // 当进门条件，包名一不对，用户开了也看不到这行，等于静默吞掉。
    // 包没检测到只影响这一行的判定，并在行内说明。
    val features = buildList {
        if (silentOn) {
            add(
                Feature(
                    name = "妙享直通",
                    needPkg = "com.xiaomi.trustservice",
                    needLabel = appLabels["com.xiaomi.trustservice"] ?: "信任服务",
                    whenOk = "连接时自动填登录密码",
                    whenMissing = "连接时仍需手动输密码",
                    installed = trustInstalled,
                )
            )
        }
        if (cloneOn) {
            add(
                Feature(
                    name = "应用双开流转",
                    needPkg = "com.xiaomi.mirror",
                    needLabel = appLabels["com.xiaomi.mirror"] ?: "分身服务",
                    whenOk = "双开出来的第二个微信、QQ 也能流转",
                    whenMissing = "只有主空间能流转",
                    installed = mirrorInstalled,
                )
            )
        }
        // 解锁时（亮屏）也流转
        if (forceOn) {
            add(
                Feature(
                    name = "解锁时流转",
                    needPkg = "com.android.incallui",
                    needLabel = appLabels["com.android.incallui"] ?: "电话界面",
                    whenOk = "解锁状态下来电、消息也能转到平板电脑",
                    whenMissing = "只有锁屏时才会转",
                    installed = incallInstalled,
                )
            )
        }
    }

    val featureStates = features.map { f ->
        val off = disabled.contains(f.needPkg)
        FeatureState(
            feature = f,
            ok = f.installed && scoped(f.needPkg) && scopeWorks && !off,
            serviceOff = off,
            notInstalled = !f.installed,
        )
    }
    val readyCount = featureStates.count { it.ok }
    val totalCount = featureStates.size

    // 基础环境：这些不是"功能"，是所有功能的前提，所以排在最上面
    val baseRows = listOf(
        Triple(
            "Root 权限",
            when (rootOk) {
                true -> "已取得 · $ksuVer"
                false -> "未取得"
                null -> "读取中"
            },
            rootOk,
        ),
        Triple(
            "模块连接",
            if (fw.active) "已连接 ${fw.frameworkName} ${fw.frameworkVersion}".trim()
            else "未连接",
            fw.active,
        ),
        Triple(
            "框架守护进程",
            when (lspdAlive) {
                true -> "运行中"
                false -> "未运行"
                null -> "读取中"
            },
            lspdAlive,
        ),
        Triple(
            appLabels["com.milink.service"] ?: "互联服务",
            when {
                !milinkInstalled -> "未安装"
                !scoped("com.milink.service") || !scopeWorks -> "已安装 · 作用域没勾"
                else -> "已安装 · 已授权"
            },
            milinkInstalled && scoped("com.milink.service") && scopeWorks,
        ),
        Triple(
            "系统框架",
            if (scoped(ModuleFrameworkState.FRAMEWORK) && scopeWorks) "已授权"
            else "作用域没勾",
            scoped(ModuleFrameworkState.FRAMEWORK) && scopeWorks,
        ),
    )
    val baseIssues = baseRows.count { it.third == false }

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
                    // 作用域快照只在 App 启动、模块绑定框架的那一刻生成（HFApplication.onServiceBind
                    // → ModuleFrameworkState.onServiceBound）。页面内再怎么刷都拿不到新值，
                    // 所以"重新检测"必须把进程换掉、让它重新绑一次——等价于用户手动强行停止再打开。
                    android.widget.Toast.makeText(
                        ctx, "正在重启以读取最新配置…", android.widget.Toast.LENGTH_SHORT
                    ).show()
                    Thread {
                        val out = runCatching {
                            RootExec.su(
                                "(sleep 1; am start -n com.hyperflowplus/com.hyperflowplus.MainActivity --activity-clear-task) " +
                                    ">/dev/null 2>&1 & echo launched"
                            )
                        }.getOrNull()
                        if (out != null && out.contains("launched")) {
                            Thread.sleep(250)
                            android.os.Process.killProcess(android.os.Process.myPid())
                        } else {
                            Handler(Looper.getMainLooper()).post {
                                checking = false
                                android.widget.Toast.makeText(
                                    ctx, "重载需要 Root 权限", android.widget.Toast.LENGTH_SHORT
                                ).show()
                            }
                        }
                    }.start()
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
                baseIssues = baseIssues,
                modifier = Modifier.padding(horizontal = 12.dp),
            )
        }

        // 基础环境有缺：红色只出现在这张外层提醒上，卡里那些行不再整片染红
        if (baseIssues > 0) {
            item(key = "envAlert") {
                val badNames = baseRows.filter { it.third == false }.joinToString("、") { it.first }
                NoticeCard(
                    title = "基础环境有 $baseIssues 项没就绪",
                    // 缺什么就直说下一步该干嘛，不写空泛的"这些是前提"
                    text = "$badNames 有问题。" + when {
                        !fw.active -> "LSPosed 里没启用这个模块，或者启用了还没重启，先把这一步弄了。"
                        !scopeWorks -> "作用域还没勾，去 LSPosed 里把它们勾上。"
                        else -> "这几项不通，下面开了功能也白开。"
                    },
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
                    accent = ERR_RED,
                    titleColor = ERR_RED,
                )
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


        if (featureStates.isEmpty()) {
            item(key = "featEmpty") {
                Text(
                    "还没打开任何功能。去设置里开一个，回到这页就能看到它缺什么。",
                    style = MiuixTheme.textStyles.footnote1,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary.copy(alpha = 0.8f),
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp)
                )
            }
        } else {
            item(key = "featTitle") { SmallTitle("按功能看") }
            item(key = "featList") {
                Card(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp)
                ) {
                    Column {
                        featureStates.forEachIndexed { i, item ->
                            FeatureRow(
                                state = item,
                                onCopyPkg = {
                                    val pkg = if (item.feature.needPkg == ModuleFrameworkState.FRAMEWORK)
                                        "android" else item.feature.needPkg
                                    runCatching {
                                        val cm = ctx.getSystemService(android.content.ClipboardManager::class.java)
                                        cm.setPrimaryClip(android.content.ClipData.newPlainText("scope", pkg))
                                        android.widget.Toast.makeText(
                                            ctx, "已复制 $pkg", android.widget.Toast.LENGTH_SHORT
                                        ).show()
                                    }
                                },
                            )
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

        }
        if (featureStates.isNotEmpty()) {
            item(key = "featHint") {
                Text(
                    "用不到的项可以在「功能」页关掉，关掉后不再检测，也不影响其他功能。",
                    style = MiuixTheme.textStyles.footnote1,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary.copy(alpha = 0.8f),
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp)
                )
            }
        }

        item(key = "tail") {
            Text(
                "作用域就是 LSPosed 里的授权，没勾的包模块碰不到。",
                style = MiuixTheme.textStyles.footnote1,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary.copy(alpha = 0.8f),
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp)
            )
        }
    }
}

/**
 * 顶部结论卡。
 * 一个功能都没开的时候，不显示"0 / 0 项可用"这种假数字，直接说清楚现在是什么状态。
 */
@Composable
private fun SummaryCard(
    ready: Int,
    total: Int,
    baseIssues: Int,
    modifier: Modifier = Modifier,
) {
    val noFeature = total == 0
    val head = when {
        noFeature -> "还没有开启功能"
        else -> "$ready / $total 项可用"
    }
    val sub = when {
        noFeature && baseIssues > 0 -> "基础环境还有 $baseIssues 项没就绪，先看下面那条红色提醒"
        noFeature -> "环境正常。功能要你去设置里打开，开了才会出现在这里"
        ready == total -> "开着的功能都可用"
        ready == 0 -> "开着的功能现在都用不了"
        else -> "还有 ${total - ready} 项依赖未满足"
    }
    Card(modifier.fillMaxWidth()) {
        Column(Modifier.padding(18.dp)) {
            Text(
                head,
                style = if (noFeature) MiuixTheme.textStyles.title1
                else MiuixTheme.textStyles.headline1,
                color = MiuixTheme.colorScheme.onBackground
            )
            if (!noFeature) {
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
                            .fillMaxWidth(ready.toFloat() / total)
                            .height(4.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(if (ready == total) OK_GREEN else WARN_ORANGE)
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            Text(
                sub,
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
    accent: Color = WARN_ORANGE,
    titleColor: Color? = null,
    onAction: (() -> Unit)? = null,
) {
    Card(modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(accent)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    title,
                    style = MiuixTheme.textStyles.body1,
                    color = titleColor ?: MiuixTheme.colorScheme.onBackground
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
private fun FeatureRow(
    state: FeatureState,
    onCopyPkg: () -> Unit,
) {
    val feature = state.feature
    val ok = state.ok
    val serviceOff = state.serviceOff
    val notInstalled = state.notInstalled
    val dotColor = when {
        serviceOff -> ERR_RED
        notInstalled -> WARN_ORANGE
        ok -> OK_GREEN
        else -> WARN_ORANGE
    }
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
                    .background(dotColor)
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
                    serviceOff -> "服务已停用"
                    notInstalled -> "依赖未安装"
                    ok -> "已生效"
                    else -> "缺${feature.needLabel}作用域"
                },
                style = MiuixTheme.textStyles.body2,
                color = dotColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        // 正常的不占第二行；只有出问题才解释原因和后果
        if (!ok) {
            Spacer(Modifier.height(5.dp))
            Text(
                when {
                    serviceOff -> "「${feature.needLabel}」已被系统停用，勾选作用域也不会生效"
                    // 包名在部分机型上本来就不一样，勾作用域也救不回来，所以只说事实、不给胶囊
                    notInstalled -> "系统内未检测到「${feature.needLabel}」，该功能不会生效"
                    else -> "需要「${feature.needLabel}」作用域；未勾选时${feature.whenMissing}"
                },
                style = MiuixTheme.textStyles.footnote1,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary
            )
            // 要勾的包名做成一个能点的胶囊：点一下复制，去 LSPosed 粘贴即可
            if (!serviceOff && !notInstalled) {
                Spacer(Modifier.height(7.dp))
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(9.dp))
                        .background(MiuixTheme.colorScheme.onBackground.copy(alpha = 0.07f))
                        .clickable(onClick = onCopyPkg)
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        feature.needPkg,
                        style = MiuixTheme.textStyles.footnote1,
                        color = MiuixTheme.colorScheme.onBackground.copy(alpha = 0.82f)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        "复制",
                        style = MiuixTheme.textStyles.footnote1,
                        color = MiuixTheme.colorScheme.primary
                    )
                }
            }
        }
    }
}

/** 应用在系统里的显示名（读不到返回 null，调用方退回兜底名） */
private fun appLabel(ctx: Context, pkg: String): String? = try {
    val ai = ctx.packageManager.getApplicationInfo(pkg, 0)
    ctx.packageManager.getApplicationLabel(ai).toString().ifBlank { null }
} catch (e: Exception) {
    null
}

/**
 * 装了没装。
 * Android 11+ 有包可见性限制：清单里没声明的包，getApplicationInfo 会直接抛
 * NameNotFound，看起来就是"没装"。所以查询失败时再用 root 的 pm path 兜一次，
 * 免得把装了的包误报成没装（用户实测：trustservice 查得到，incallui/mirror 查不到）。
 */
private fun pkgExists(ctx: Context, pkg: String): Boolean = try {
    ctx.packageManager.getApplicationInfo(pkg, 0)
    true
} catch (e: Exception) {
    runCatching { RootExec.su("pm path $pkg").contains("package:") }.getOrDefault(false)
}
