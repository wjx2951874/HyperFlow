package com.hyperflowplus.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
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
import com.hyperflowplus.demu.DemuActivation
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
 * 激活详情页：这台机器绑的是哪个酷安账号、什么时候激活的、最近一次关注校验是什么结论，
 * 下面按时间倒序列出全部记录（包括中途失败、后来又通过的那几次）。
 *
 * 为什么单开一页而不是在设置里塞几行了事：这里的核心是"过程"，
 * 一次失败、一次重试、一次通过都是独立事实，挤在设置页一行摘要里就只剩最后一次结果，
 * 用户没法判断"到底是没网还是真取关了"。
 *
 * 数据全部来自本机（DemuActivation 的 prefs），不联网、不上报。
 */
@Composable
fun ActivationStatusScreen(onBack: () -> Unit) {
    val ctx = LocalContext.current

    /* 每次进页面重读一次：从引导页激活完返回、或者在外面取消激活，回来看到的必须是最新状态 */
    var refresh by remember { mutableStateOf(0) }
    val activated = remember(refresh) { DemuActivation.isActivated(ctx) }
    val name = remember(refresh) { DemuActivation.coolapkName(ctx) }
    val uid = remember(refresh) { DemuActivation.coolapkUid(ctx) }
    val at = remember(refresh) { DemuActivation.activatedAt(ctx) }
    val pending = remember(refresh) { DemuActivation.pendingName(ctx) }
    val last = remember(refresh) { DemuActivation.lastCheck(ctx) }
    val events = remember(refresh) { DemuActivation.events(ctx).asReversed() }
    var showDeactivate by remember { mutableStateOf(false) }

    KsuPage(
        title = "激活状态",
        onBack = onBack,
        largeTitle = "激活状态",
        subtitle = "绑的是谁，什么时候验过，都在这"
    ) {
        item(key = "who") {
            Card(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp)
            ) {
                Column(Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = if (activated) (name ?: "已激活") else "未激活",
                            style = MiuixTheme.textStyles.title4,
                            color = MiuixTheme.colorScheme.onSurface
                        )
                        Spacer(Modifier.size(10.dp))
                        Box(
                            Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(
                                    if (activated) MiuixTheme.colorScheme.primary.copy(alpha = 0.12f)
                                    else MiuixTheme.colorScheme.onSurface.copy(alpha = 0.08f)
                                )
                                .padding(horizontal = 8.dp, vertical = 3.dp)
                        ) {
                            Text(
                                text = if (activated) "已绑定" else "无绑定",
                                fontSize = 10.5.sp,
                                color = if (activated) MiuixTheme.colorScheme.primary
                                else MiuixTheme.colorScheme.onSurfaceVariantSummary
                            )
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    if (activated) {
                        InfoLine("酷安 UID", uid ?: "未记录（当时只填了昵称）")
                        InfoLine("激活时间", fmtTime(at))
                    } else {
                        Text(
                            text = "这台机器还没有绑定账号，App 会停在引导页要求激活。",
                            style = MiuixTheme.textStyles.body2,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                        )
                    }
                }
            }
        }

        item(key = "check") {
            SmallTitle("最近一次关注校验")
            Card(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp)
            ) {
                Column(Modifier.padding(16.dp)) {
                    val l = last
                    if (l == null) {
                        Text(
                            text = "还没校验过。激活时、以及每次启动都会自动验一次。",
                            style = MiuixTheme.textStyles.body2,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                        )
                    } else {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = when (l.state) {
                                    DemuActivation.FollowState.FOLLOWING -> "通过"
                                    DemuActivation.FollowState.NOT_FOLLOWING -> "未通过"
                                    DemuActivation.FollowState.UNKNOWN -> "没得出结论"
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
                    if (pending != null) {
                        Spacer(Modifier.height(10.dp))
                        Text(
                            text = "本机现在是「离线放行」状态：上次校验没拿到结论，先放行使用，" +
                                    "下次联网会再验一次。",
                            style = MiuixTheme.textStyles.footnote1,
                            color = CWarn
                        )
                    }
                }
            }
        }

        item(key = "logTitle") { SmallTitle("操作记录") }
        if (events.isEmpty()) {
            item(key = "logEmpty") {
                Card(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp)
                ) {
                    Text(
                        text = "还没有记录。激活、校验、取消激活这些动作都会记在这里。",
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
                        text = "取消后本机会退回引导页，要重新激活才能用。",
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
                        Text("去激活")
                    }
                }
            }
        }
    }

    if (showDeactivate) {
        HyperDialog(
            show = showDeactivate,
            title = "取消激活",
            onDismiss = { showDeactivate = false }
        ) {
            Text(
                "取消后本机激活标记会被清除，App 会退回引导页、需要重新激活才能使用，" +
                        "同时停止向服务器上报任何设备信息。\n" +
                        "本机这条「取消激活」的操作会留在上面的记录里；服务端已上传的历史记录不会随之删除，" +
                        "需要删除请酷安私信 @翰德姆。",
                color = MiuixTheme.colorScheme.onBackground.copy(alpha = 0.7f),
                modifier = Modifier.padding(bottom = 20.dp)
            )
            Button(
                onClick = {
                    DemuActivation.deactivate(ctx)
                    showDeactivate = false
                    refresh++
                    onBack()
                    MainHolder.onReopenOnboarding()
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("确认取消激活")
            }
        }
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

/** 一条记录：左边按性质着色的小圆点 + 标题/说明 + 右边时间 */
@Composable
private fun EventRow(e: DemuActivation.ActivationEvent) {
    val dot = when (e.kind) {
        "activate", "check_ok" -> MiuixTheme.colorScheme.primary
        "check_fail" -> MiuixTheme.colorScheme.error
        "check_unknown" -> CWarn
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
