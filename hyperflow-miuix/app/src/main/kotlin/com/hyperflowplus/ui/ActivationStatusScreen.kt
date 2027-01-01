package com.hyperflowplus.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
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
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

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
    val scope = rememberCoroutineScope()
    val uriHandler = LocalUriHandler.current

    /* 每次进页面、每次动作后都重读：从引导页激活完返回、在外面取消激活，看到的都得是最新的 */
    var refresh by remember { mutableStateOf(0) }
    var checking by remember { mutableStateOf(false) }
    var checkMsg by remember { mutableStateOf("") }
    var showDeactivate by remember { mutableStateOf(false) }
    var confirmLeft by remember { mutableStateOf(0) }

    val activated = remember(refresh) { DemuActivation.isActivated(ctx) }
    val name = remember(refresh) { DemuActivation.coolapkName(ctx) }
    val uid = remember(refresh) { DemuActivation.coolapkUid(ctx) }
    val at = remember(refresh) { DemuActivation.activatedAt(ctx) }
    val pending = remember(refresh) { DemuActivation.pendingName(ctx) }
    val last = remember(refresh) { DemuActivation.lastCheck(ctx) }
    val everActivated = remember(refresh) { DemuActivation.everActivated(ctx) }
    val events = remember(refresh) { DemuActivation.events(ctx).asReversed() }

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

    /* 弹出即开始 5 秒倒计时：红色确认键在倒数结束前不可点 */
    LaunchedEffect(showDeactivate) {
        if (showDeactivate) {
            confirmLeft = 5
            while (confirmLeft > 0) {
                delay(1000)
                confirmLeft--
            }
        }
    }

    fun runCheck() {
        if (checking) return
        checking = true
        checkMsg = ""
        scope.launch {
            val who = DemuActivation.coolapkUid(ctx) ?: DemuActivation.coolapkName(ctx)
            val r = if (who == null) {
                DemuActivation.VerifyResult(DemuActivation.FollowState.UNKNOWN, null, null, "本机没有绑定的账号")
            } else {
                withContext(Dispatchers.IO) {
                    DemuActivation.verify(ctx, who, fresh = true, source = "手动校验", forceLog = true)
                }
            }
            checking = false
            checkMsg = when (r.state) {
                DemuActivation.FollowState.FOLLOWING -> "校验通过：这个账号仍关注作者"
                DemuActivation.FollowState.NOT_FOLLOWING -> "校验未通过：粉丝名单里查不到这个账号"
                DemuActivation.FollowState.UNKNOWN ->
                    r.message?.takeIf { it.isNotBlank() } ?: "没得出结论，可能是网络或服务端没给数据"
            }
            refresh++
        }
    }

    Box(Modifier.fillMaxSize()) {
    KsuPage(
        title = "激活状态",
        onBack = onBack,
        largeTitle = "激活状态",
        subtitle = "绑的是谁，什么时候验过，都在这"
    ) {
        /* ---------- 绑定账号 ---------- */
        item(key = "who") {
            Card(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp)
            ) {
                Column(Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = when {
                                activated -> name ?: "已激活"
                                everActivated -> "已取消绑定"
                                else -> "未激活"
                            },
                            style = MiuixTheme.textStyles.title4,
                            color = MiuixTheme.colorScheme.onSurface
                        )
                        Spacer(Modifier.size(10.dp))
                        Pill(
                            text = when {
                                activated -> "已绑定"
                                everActivated -> "有历史记录"
                                else -> "无绑定"
                            },
                            positive = activated,
                        )
                    }

                    if (activated) {
                        InfoLine("酷安 UID", uid ?: "未记录（当时只填了昵称）")
                        InfoLine("激活时间", fmtTime(at))
                        if (stats.firstAt != null && stats.firstAt != at) {
                            InfoLine("本机首次激活", fmtTime(stats.firstAt))
                        }
                        if (!uid.isNullOrBlank()) {
                            Text(
                                text = "查看酷安主页",
                                style = MiuixTheme.textStyles.footnote1,
                                color = MiuixTheme.colorScheme.primary,
                                modifier = Modifier
                                    .padding(top = 8.dp)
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
                            modifier = Modifier.padding(top = 8.dp)
                        )
                    } else {
                        Text(
                            text = "这台机器从来没有激活过，App 会停在引导页要求激活，没有跳过的口子。",
                            style = MiuixTheme.textStyles.body2,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            modifier = Modifier.padding(top = 8.dp)
                        )
                    }
                }
            }
        }

        /* ---------- 校验概览 ---------- */
        item(key = "checkSummary") {
            SmallTitle("关注校验")
            Card(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp)
            ) {
                Column(Modifier.padding(16.dp)) {
                    val l = last
                    if (l == null) {
                        Text(
                            text = "还没校验过。激活时、以及每次启动都会自动验一次，也可以点下面的「立即校验」。",
                            style = MiuixTheme.textStyles.body2,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                        )
                    } else {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = when (l.state) {
                                    DemuActivation.FollowState.FOLLOWING -> "最近通过"
                                    DemuActivation.FollowState.NOT_FOLLOWING -> "最近未通过"
                                    DemuActivation.FollowState.UNKNOWN -> "最近没结论"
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
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                modifier = Modifier.padding(top = 6.dp)
                            )
                        }
                    }

                    /* 累计：失败过几次、后来又通过过几次，一眼看得出来 */
                    if (stats.total > 0) {
                        Spacer(Modifier.height(12.dp))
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
                            text = "本机现在是「离线放行」：上次校验没拿到结论，先放行使用，下次联网会再验一次。",
                            style = MiuixTheme.textStyles.footnote1,
                            color = CWarn
                        )
                    }

                    if (checkMsg.isNotBlank()) {
                        Spacer(Modifier.height(10.dp))
                        Text(
                            text = checkMsg,
                            style = MiuixTheme.textStyles.footnote1,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                        )
                    }

                    Spacer(Modifier.height(12.dp))
                    Button(
                        onClick = { runCheck() },
                        enabled = !checking && (activated || everActivated),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(44.dp),
                        colors = ButtonDefaults.buttonColors()
                    ) {
                        Text(if (checking) "正在校验" else "立即校验一次")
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
                        events.forEach { e -> EventRow(e) }
                    }
                }
            }
        }

        /* ---------- 动作 ---------- */
        item(key = "actions") {
            Column(Modifier.padding(horizontal = 12.dp, vertical = 16.dp)) {
                if (activated) {
                    Button(
                        onClick = { showDeactivate = true },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(46.dp),
                        colors = ButtonDefaults.buttonColors(
                            color = MiuixTheme.colorScheme.error.copy(alpha = 0.12f),
                            contentColor = MiuixTheme.colorScheme.error
                        )
                    ) {
                        Text("取消激活")
                    }
                    Text(
                        text = "取消后本机会退回引导页，需要重新激活才能用；记录不会删。",
                        style = MiuixTheme.textStyles.footnote1,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        modifier = Modifier.padding(start = 4.dp, top = 8.dp)
                    )
                } else {
                    Button(
                        onClick = { MainHolder.onReopenOnboarding() },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(46.dp),
                        colors = ButtonDefaults.buttonColorsPrimary()
                    ) {
                        Text(if (everActivated) "重新激活" else "去激活")
                    }
                }
            }
        }
    }

    /* 取消激活的二次确认。
     *
     * 之前用 HyperDialog / ConfirmDialog，两个最后都落在 miuix 的 OverlayDialog 上，
     * 要靠 Scaffold 的 popupHost 才能渲染；KsuPage 显式把 popupHost 传成 { } 关掉了宿主，
     * 于是"点取消激活没有任何反应"。这里不再走任何弹窗宿主，直接用页面内的浮层：
     * 遮罩 + 底部卡片，渲染在当前页面里，一定能弹出来。
     * 确认键是实心红，5 秒倒计时挡误触。 */
    AnimatedVisibility(
        visible = showDeactivate,
        enter = fadeIn() + slideInVertically(initialOffsetY = { it / 3 }),
        exit = fadeOut() + slideOutVertically(targetOffsetY = { it / 3 }),
    ) {
        Box(Modifier.fillMaxSize()) {
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.45f)))
            Card(
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 16.dp)
            ) {
                Column(Modifier.padding(18.dp)) {
                    Text(
                        text = "取消激活",
                        style = MiuixTheme.textStyles.title4,
                        color = MiuixTheme.colorScheme.onSurface
                    )
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = "取消后本机激活标记会被清空，App 退回引导页，要重新激活才能用；" +
                                "同时停止向服务器上报任何设备信息。\n" +
                                "这条操作会留在下面的记录里，包括当时的账号和时间；" +
                                "服务端已上传的历史要删，请酷安私信 @翰德姆。",
                        style = MiuixTheme.textStyles.body2,
                        lineHeight = 20.sp,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                    )
                    if (confirmLeft > 0) {
                        Text(
                            text = "$confirmLeft 秒后才能确认，先看清上面的后果",
                            style = MiuixTheme.textStyles.footnote1,
                            color = MiuixTheme.colorScheme.error,
                            modifier = Modifier.padding(top = 10.dp)
                        )
                    }
                    Spacer(Modifier.height(16.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = { showDeactivate = false },
                            colors = ButtonDefaults.buttonColors(),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("算了")
                        }
                        Button(
                            onClick = {
                                showDeactivate = false
                                DemuActivation.deactivate(ctx)
                                refresh++
                                onBack()
                                MainHolder.onReopenOnboarding()
                            },
                            enabled = confirmLeft == 0,
                            colors = ButtonDefaults.buttonColors(
                                color = MiuixTheme.colorScheme.error,
                                disabledColor = MiuixTheme.colorScheme.error.copy(alpha = 0.25f),
                                contentColor = Color.White,
                                disabledContentColor = Color.White.copy(alpha = 0.6f)
                            ),
                            modifier = Modifier.weight(1.25f)
                        ) {
                            Text("确认取消", fontSize = 14.sp)
                        }
                    }
                }
            }
        }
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
