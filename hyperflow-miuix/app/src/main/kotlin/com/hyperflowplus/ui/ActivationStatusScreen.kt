package com.hyperflowplus.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Image
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hyperflowplus.demu.DemuActivation
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.DropdownItem
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.symbol.rememberSymbolPainter
import top.yukonga.miuix.kmp.icon.symbol.More

private val CWarn = Color(0xFFFF9500)

/**
 * 激活状态页：这台机器绑着谁、什么时候绑的、验过几次、成没成，以及全部操作记录。
 *
 * 记录不是"最后一条结论"，而是连着的过程：一次失败、一次手动复验、一次后来通过，
 * 都是独立事实。所以每条都带当时的现场（账号、触发方式、服务端原话），
 * 取消激活之后再回来看，也还能认出"当时是谁、因为什么掉的"。
 *
 * 数据全部来自本机 prefs，不联网、不上报。
 */
@Composable
fun ActivationStatusScreen(onBack: () -> Unit) {
    val ctx = LocalContext.current
    val uriHandler = LocalUriHandler.current

    /* 每次进页面、每次动作后都重读：从引导页激活完返回、在外面取消激活，看到的都得是最新的 */
    var refresh by remember { mutableStateOf(0) }
    /* 一套浮层两种用途：取消激活 / 撤回同意。文案与后果不同，流程和倒计时共用，
       免得写两遍遮罩卡片、也免得两处行为不一致（KsuPage 关掉了 popupHost，
       弹窗类组件在这页根本渲染不出来，只能用页内浮层）。 */
    var sheetMode by remember { mutableStateOf<String?>(null) }
    /* 弹窗要等菜单面板先关掉再开，见下面 onClick 的说明 */
    val scope = rememberCoroutineScope()
    var logExpanded by remember { mutableStateOf(false) }

    val activated = remember(refresh) { DemuActivation.isActivated(ctx) }
    val name = remember(refresh) { DemuActivation.coolapkName(ctx) }
    val uid = remember(refresh) { DemuActivation.coolapkUid(ctx) }
    val at = remember(refresh) { DemuActivation.activatedAt(ctx) }
    val pending = remember(refresh) { DemuActivation.pendingName(ctx) }
    val last = remember(refresh) { DemuActivation.lastCheck(ctx) }
    val everActivated = remember(refresh) { DemuActivation.everActivated(ctx) }
    val events = remember(refresh) { DemuActivation.events(ctx).asReversed() }
    val agreed = remember(refresh) { DemuActivation.hasAgreed(ctx) }
    val mustRedo = remember(refresh) { DemuActivation.mustReactivate(ctx) }

    /* 全量统计（含取消激活之后的失败校验：那也是事实，不能因为当前未激活就不算） */
    val stats = remember(refresh) {
        val checks = events.filter { it.kind.startsWith("check_") }
        val ok = checks.count { it.kind == "check_ok" }
        val fail = checks.count { it.kind == "check_fail" }
        val unknown = checks.count { it.kind == "check_unknown" }
        val firstAt = events.filter { it.kind == "activate" }.lastOrNull()?.at
        val binds = events
            .filter { it.kind == "activate" || it.kind == "deactivate" }
            .mapNotNull { e ->
                val n = e.extra["name"].orEmpty()
                val u = e.extra["uid"].orEmpty()
                if (n.isBlank() && u.isBlank()) null else n to u
            }
            .distinct()
        CheckStats(checks.size, ok, fail, unknown, firstAt, binds)
    }

    /* 菜单要一层整页宿主，否则 GlassTransformPopup 退化成局部 Box，
       面板位置按窗口坐标算就跑到左上角、还被裁成一小块（beta122 的真机现象）。 */
    HfGlassMenuHost {
    Box(Modifier.fillMaxSize()) {
    KsuPage(
        title = "激活状态",
        onBack = onBack,
        largeTitle = "激活状态",
        subtitle = "绑的是谁，什么时候验过，都在这",
        actions = {
            /* 退出类动作都收进右上角三个点（消息页同一套玻璃面板）：
               平时不占版面，点了才展开；两个动作的后果都在各自的确认浮层里写清楚。 */
            HfGlassMenu(
                icon = rememberSymbolPainter(MiuixIcons.Symbol.More, defaultSize = 22.dp),
                contentDescription = "更多",
                backdrop = LocalPageBackdrop.current,
                entries = buildList {
                    add(
                        DropdownItem(
                            text = if (activated) "取消激活" else "重新激活",
                            onClick = {
                                if (activated) {
                                    /* 菜单面板是独立 Popup 窗口。在同一帧里"销毁 Popup + 创建系统 Dialog"，
                                       Android 会把窗口令牌判失效，弹窗就静默失败 —— 真机表现就是点了没反应。
                                       延一帧再置状态，让面板先真正关掉再开弹窗。 */
                                    scope.launch { delay(120); sheetMode = "deactivate" }
                                } else MainHolder.onReopenOnboarding()
                            }
                        )
                    )
                    // 撤回只对同意过的人有意义：没同意过就没这条可撤的，不给灰项（beta128 用户指出）
                    if (agreed) add(
                        DropdownItem(text = "撤回同意", onClick = {
                            scope.launch { delay(120); sheetMode = "withdraw" }
                        })
                    )
                }
            )
        }
    ) {
        /* ---------- 绑定账号 ---------- */
        item(key = "who") {
            Card(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp)
            ) {
                Column(Modifier.padding(16.dp)) {
                    val shownName = name?.takeIf { it.isNotBlank() }
                        ?: if (everActivated) "已取消绑定" else "未激活"
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        /* 有 UID 就按酷安头像规则取真图；只有昵称时退回首字，但下面会说明为什么没有图 */
                        AccountAvatar(
                            url = uid?.let { ContributorsApi.coolapkAvatar(it) }.orEmpty(),
                            fallback = shownName,
                            size = 54.dp,
                        )
                        Spacer(Modifier.size(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = shownName,
                                style = MiuixTheme.textStyles.title3,
                                color = MiuixTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(Modifier.height(6.dp))
                            Pill(
                                text = when {
                                    activated -> "已激活"
                                    mustRedo -> "待重新激活"
                                    everActivated -> "已取消激活"
                                    else -> "未激活"
                                },
                                positive = activated,
                            )
                        }
                    }
                    Spacer(Modifier.height(16.dp))
                    if (activated) {
                        InfoLine("激活方式", "平台验证 · 关注作者后校验通过")
                        InfoLine("绑定账号", name?.let { "@$it" } ?: "未记录")
                        InfoLine("账号 UID", uid ?: "未记录")
                        InfoLine("激活时间", fmtTime(at))
                        if (stats.firstAt != null && stats.firstAt != at) {
                            InfoLine("本机首次激活", fmtTime(stats.firstAt))
                        }
                        if (uid.isNullOrBlank()) {
                            Text(
                                text = "这一步是按主页链接或昵称验证的，没拿到数字 UID；" +
                                        "服务端下次复核如果给了 UID 会自己补上，头像也跟着出来。",
                                style = MiuixTheme.textStyles.footnote1,
                                lineHeight = 18.sp,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                modifier = Modifier.padding(top = 10.dp)
                            )
                        } else {
                            Text(
                                text = "打开作者主页",
                                style = MiuixTheme.textStyles.footnote1,
                                color = MiuixTheme.colorScheme.primary,
                                modifier = Modifier
                                    .padding(top = 10.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable {
                                        runCatching {
                                            uriHandler.openUri("https://www.coolapk.com/u/$uid")
                                        }
                                    }
                                    .padding(vertical = 4.dp)
                            )
                        }
                    } else if (everActivated) {
                        Text(
                            text = "这台机器激活过，但当前没有绑定账号（取消激活或校验失效）。" +
                                    "记录还都在下面，重新激活会接着往下记。",
                            style = MiuixTheme.textStyles.body2,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            modifier = Modifier.padding(top = 4.dp)
                        )
                    } else {
                        Text(
                            text = "这台机器从来没有激活过，App 会停在引导页要求激活，没有跳过的口子。",
                            style = MiuixTheme.textStyles.body2,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            modifier = Modifier.padding(top = 4.dp)
                        )
                    }
                }
            }
        }

        /* ---------- 授权与数据：撤销按钮管的就是这块 ---------- */
        item(key = "auth") {
            SmallTitle("授权与数据")
            Card(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp)
            ) {
                Column(Modifier.padding(16.dp)) {
                    InfoLine(
                        "用户协议",
                        // 日期跟着实际生效的那份走（后台改过就是新日期）
                        com.hyperflowplus.demu.AgreementRemote.current(ctx).date + " 发布" +
                            (if (agreed) " · 已同意" else " · 未同意")
                    )
                    InfoLine("同意时间", if (agreed) fmtTime(DemuActivation.agreedAt(ctx)) else "未记录")
                    InfoLine(
                        "数据上报",
                        if (activated) "已激活 · 每日一次心跳" else "未激活 · 不上报"
                    )
                    Text(
                        text = "撤回同意会把协议同意记录和绑定账号一起清掉，退回引导页、从头读一遍协议；" +
                                "本机的操作记录会留着，服务端已上传的历史要删请私信作者。",
                        style = MiuixTheme.textStyles.footnote1,
                        lineHeight = 18.sp,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        modifier = Modifier.padding(top = 10.dp)
                    )
                }
            }
        }

        /* ---------- 这台设备：排查问题时才需要看，平时扫一眼 ---------- */
        item(key = "device") {
            SmallTitle("这台设备")
            Card(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp)
            ) {
                Column(Modifier.padding(16.dp)) {
                    InfoLine("机型", DemuActivation.deviceLabel())
                    InfoLine(
                        "系统",
                        com.hyperflowplus.demu.HfSystemInfo.osVersion(ctx)
                            ?: ("Android " + android.os.Build.VERSION.RELEASE)
                    )
                    InfoLine("模块版本", com.hyperflowplus.BuildConfig.VERSION_NAME)
                    InfoLine(
                        "设备标识",
                        DemuActivation.androidId(ctx).takeLast(6).ifBlank { "读不到" } + "（尾号）"
                    )
                }
            }
        }

        /* ---------- 关注校验：静默自动，不给手动入口 ---------- */
        item(key = "checkSummary") {
            SmallTitle("关注校验 · 自动")
            Card(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp)
            ) {
                Column(Modifier.padding(16.dp)) {
                    val l = last
                    if (l == null) {
                        Text(
                            text = "还没跑过。激活的时候会验一次，之后每次启动、后台复核都会自己再验，不用你管。",
                            style = MiuixTheme.textStyles.body2,
                            lineHeight = 20.sp,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                        )
                    } else {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = when (l.state) {
                                    DemuActivation.FollowState.FOLLOWING -> "通过"
                                    DemuActivation.FollowState.NOT_FOLLOWING -> "未通过"
                                    DemuActivation.FollowState.UNKNOWN -> "没结论"
                                },
                                style = MiuixTheme.textStyles.body1,
                                fontWeight = FontWeight.SemiBold,
                                color = when (l.state) {
                                    DemuActivation.FollowState.FOLLOWING -> MiuixTheme.colorScheme.primary
                                    DemuActivation.FollowState.NOT_FOLLOWING -> MiuixTheme.colorScheme.error
                                    DemuActivation.FollowState.UNKNOWN -> CWarn
                                }
                            )
                            Spacer(Modifier.size(10.dp))
                            Text(
                                text = fmtTime(l.at),
                                style = MiuixTheme.textStyles.footnote1,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                            )
                        }
                        if (l.note.isNotBlank()) {
                            Text(
                                text = l.note,
                                style = MiuixTheme.textStyles.footnote1,
                                lineHeight = 17.sp,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                modifier = Modifier.padding(top = 6.dp)
                            )
                        }
                    }

                    /* 累计：失败过几次、后来又通过过几次，一眼看得出来 */
                    if (stats.total > 0) {
                        Spacer(Modifier.height(14.dp))
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            StatCell("共校验", stats.total.toString())
                            StatCell("通过", stats.ok.toString(), MiuixTheme.colorScheme.primary)
                            StatCell("未通过", stats.fail.toString(), MiuixTheme.colorScheme.error)
                            StatCell("没结论", stats.unknown.toString(), CWarn)
                        }
                    }

                    if (pending != null) {
                        Spacer(Modifier.height(10.dp))
                        Text(
                            text = "现在是「离线放行」：上次没拿到结论，先让你用，下次联网会再验一次。",
                            style = MiuixTheme.textStyles.footnote1,
                            color = CWarn
                        )
                    }
                }
            }
        }

        /* ---------- 历史绑定账号 ---------- */
        if (stats.binds.size > 1) {
            item(key = "bindings") {
                SmallTitle("本机绑定过的账号")
                Card(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp)
                ) {
                    Column(Modifier.padding(vertical = 6.dp)) {
                        stats.binds.forEach { (n, u) ->
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                AccountAvatar(
                                    url = if (u.isBlank()) "" else ContributorsApi.coolapkAvatar(u),
                                    fallback = n.ifBlank { "?" },
                                    size = 30.dp,
                                )
                                Spacer(Modifier.size(10.dp))
                                Text(
                                    text = n.ifBlank { "未记录昵称" },
                                    style = MiuixTheme.textStyles.body1,
                                    color = MiuixTheme.colorScheme.onSurface,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = if (u.isBlank()) "UID 未记录" else "UID $u",
                                    style = MiuixTheme.textStyles.footnote1,
                                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                                )
                            }
                        }
                    }
                }
            }
        }

        /* ---------- 操作记录 ---------- */
        item(key = "logTitle") { SmallTitle("操作记录（${events.size} 条）") }
        if (events.isEmpty()) {
            item(key = "logEmpty") {
                Card(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp)
                ) {
                    Text(
                        text = "还没有记录。激活、每次校验、取消激活、跳过、重新引导都会记在这里。",
                        style = MiuixTheme.textStyles.body2,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }
        } else {
            item(key = "log") {
                Card(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp)
                ) {
                    Column(Modifier.padding(vertical = 6.dp)) {
                        // 120 条平铺是这页最吵的一块：先给最近 3 条，要看全再展开
                        (if (logExpanded) events else events.take(3)).forEach { e -> EventRow(e) }
                        if (events.size > 3) {
                            Text(
                                text = if (logExpanded) "收起"
                                else "展开全部 ${events.size} 条",
                                style = MiuixTheme.textStyles.footnote1,
                                color = MiuixTheme.colorScheme.primary,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { logExpanded = !logExpanded }
                                    .padding(horizontal = 16.dp, vertical = 10.dp)
                            )
                        }
                    }
                }
            }
        }

    }

    /* 取消激活 / 撤销同意的二次确认：统一走 ConfirmDialog（HyperDialog 系统覆盖层），
       和功能页关开关那些弹窗同一套外壳。之前手写的遮罩卡片不是 MIUI X 的样子（beta128 用户指出）。
       危险动作用 confirmDanger 的红按钮，倒计时交给 countdownSec。 */
    val sheetTitle = if (sheetMode == "withdraw") "撤销同意？" else "取消激活？"
    val sheetBody = if (sheetMode == "withdraw")
        "撤销后协议同意记录和绑定账号一起清空，App 退回引导页；要重新读一遍协议、" +
                "再重新激活才能继续用。\n\n" +
                "本机操作记录会留着（撤销这件事本身也留痕）；" +
                "服务端已上传的历史要删，请在「作者与反馈」里提一条。"
    else
        "取消后本机激活标记会被清空，App 退回引导页，要重新激活才能用；" +
                "同时停止向服务器上报任何设备信息。\n\n" +
                "这条操作会留在下面的记录里，包括当时的账号和时间；" +
                "服务端已上传的历史要删，请在「作者与反馈」里提一条。"
    val sheetConfirm = if (sheetMode == "withdraw") "确认撤销" else "确认取消"

    ConfirmDialog(
        show = sheetMode != null,
        title = sheetTitle,
        content = sheetBody,
        cancelText = "算了",
        confirmText = sheetConfirm,
        confirmDanger = true,
        countdownSec = 5,
        onConfirm = {
            val mode = sheetMode
            sheetMode = null
            if (mode == "withdraw") DemuActivation.withdraw(ctx)
            else DemuActivation.deactivate(ctx)
            refresh++
            onBack()
            MainHolder.onReopenOnboarding()
        },
        onDismiss = { sheetMode = null }
    )
    }
    }
}

private data class CheckStats(
    val total: Int,
    val ok: Int,
    val fail: Int,
    val unknown: Int,
    val firstAt: String?,
    val binds: List<Pair<String, String>>,
)

/** 账号头像：有酷安头像地址就下真图，取不到或没有 UID 时画名字首字 */
@Composable
private fun AccountAvatar(url: String, fallback: String, size: Dp) {
    var bmp by remember(url) { mutableStateOf<android.graphics.Bitmap?>(null) }
    LaunchedEffect(url) {
        if (url.isNotBlank()) {
            bmp = withContext(Dispatchers.IO) { ContributorsApi.loadAvatarCached(url) }
        }
    }
    Box(
        Modifier
            .size(size)
            .clip(CircleShape)
            .background(MiuixTheme.colorScheme.onSurface.copy(alpha = 0.10f)),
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
                style = if (size > 40.dp) MiuixTheme.textStyles.title1 else MiuixTheme.textStyles.footnote1,
                color = MiuixTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
private fun Pill(text: String, positive: Boolean) {
    Box(
        Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(
                if (positive) MiuixTheme.colorScheme.primary.copy(alpha = 0.12f)
                else MiuixTheme.colorScheme.onSurface.copy(alpha = 0.08f)
            )
            .padding(horizontal = 8.dp, vertical = 3.dp)
    ) {
        Text(
            text = text,
            fontSize = 10.5.sp,
            color = if (positive) MiuixTheme.colorScheme.primary
            else MiuixTheme.colorScheme.onSurfaceVariantSummary
        )
    }
}

/** 四格统计：数字大、标签小 */
@Composable
private fun RowScope.StatCell(label: String, value: String, color: Color? = null) {
    Column(Modifier.weight(1f)) {
        Text(
            text = value,
            fontSize = 17.sp,
            fontWeight = FontWeight.SemiBold,
            color = color ?: MiuixTheme.colorScheme.onSurface
        )
        Text(
            text = label,
            fontSize = 11.sp,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            modifier = Modifier.padding(top = 1.dp)
        )
    }
}

@Composable
private fun InfoLine(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MiuixTheme.textStyles.body2,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary
        )
        Text(
            text = value,
            style = MiuixTheme.textStyles.body2,
            color = MiuixTheme.colorScheme.onSurface
        )
    }
}

/**
 * 一条记录：左边按性质着色的圆点 + 标题 + 当时的现场（账号/触发方式/机型…）+ 右边时间。
 * 现场字段逐行铺开，不再压成一句 note。
 */
@Composable
private fun EventRow(e: DemuActivation.ActivationEvent) {
    val dot = when (e.kind) {
        "activate" -> MiuixTheme.colorScheme.primary
        "check_ok" -> MiuixTheme.colorScheme.primary
        "check_fail" -> MiuixTheme.colorScheme.error
        "check_unknown" -> CWarn
        "deactivate" -> MiuixTheme.colorScheme.error.copy(alpha = 0.55f)
        "skip_activation" -> CWarn
        else -> MiuixTheme.colorScheme.onSurface.copy(alpha = 0.25f)
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 9.dp),
        verticalAlignment = Alignment.Top
    ) {
        Box(
            Modifier
                .padding(top = 6.dp)
                .size(8.dp)
                .clip(CircleShape)
                .background(dot)
        )
        Spacer(Modifier.size(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = e.title,
                style = MiuixTheme.textStyles.body1,
                color = MiuixTheme.colorScheme.onSurface
            )
            if (e.note.isNotBlank()) {
                Text(
                    text = e.note,
                    style = MiuixTheme.textStyles.footnote1,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    modifier = Modifier.padding(top = 3.dp)
                )
            }
            /* 现场：只显示有内容的字段 */
            e.extra.forEach { (k, v) ->
                val text = when (k) {
                    "at" -> "当时的激活时间 " + fmtTime(v)
                    "name" -> "账号 $v"
                    "uid" -> "UID $v"
                    "source" -> "触发方式 $v"
                    "model" -> "机型 $v"
                    "os" -> "系统 $v"
                    "agreement" -> "协议版本 v$v"
                    "repeat" -> v
                    else -> "$k $v"
                }
                Text(
                    text = text,
                    style = MiuixTheme.textStyles.footnote1,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    modifier = Modifier.padding(top = 2.dp)
                )
            }
        }
        Spacer(Modifier.size(10.dp))
        Text(
            text = fmtTime(e.at),
            style = MiuixTheme.textStyles.footnote1,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary
        )
    }
}

/** 存的是 2027-01-01T23:39:00+0800，显示成 2027-01-01 23:39 */
private fun fmtTime(iso: String?): String {
    if (iso.isNullOrBlank()) return "未记录"
    return runCatching {
        val input = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ssZ", Locale.US)
        val d: Date = input.parse(iso) ?: return iso
        SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.CHINA).format(d)
    }.getOrDefault(iso)
}
