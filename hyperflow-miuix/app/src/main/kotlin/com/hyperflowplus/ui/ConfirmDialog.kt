package com.hyperflowplus.ui

import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Checkbox
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 通用确认弹窗（HyperOS 弹窗样式，基于 [HyperDialog] 系统 Dialog 实现——稳定不闪退）。
 * - 左侧白色按钮（cancelText），右侧蓝色按钮（confirmText，倒计时内不可点）
 * - countdownSec > 0：确定按钮倒计时（期间点击 Toast 提示还剩 X 秒）
 * - checkboxText 非空：内容下方显示 Miuix Checkbox 勾选框（默认不勾），点确认时经 onCheckedConfirm 回调勾选状态
 * - singleConfirmText 非空：只显示一个右侧蓝色按钮（如"继续"），无左侧白按钮
 * - onCancel：点左侧按钮时执行（默认只关闭弹窗）
 * - onConfirm：点右侧按钮时执行
 */
@Composable
fun ConfirmDialog(
    show: Boolean,
    title: String,
    content: String,
    cancelText: String = "取消",
    confirmText: String = "确定",
    countdownSec: Int = 0,
    checkboxText: String? = null,
    /**
     * 勾选后的正文。给了它，正文就会跟着勾选状态变 —— 关闭类弹窗里"保留/不再保留"
     * 这种话不能靠用户自己从复选框上反推，得直接写清楚。
     */
    contentChecked: String? = null,
    singleConfirmText: String? = null,
    // v0.5.13：删除类确认按钮用 MIUI 危险红（error 色），其余保持 HyperOS 蓝
    confirmDanger: Boolean = false,
    // 确认弹窗底部间距：beta46 起默认 16dp（beta42 曾为 0 贴底，用户实测太贴底，微抬 16dp；
    // Popup 独立窗口仍盖住悬浮导航栏，抬 16dp 不会露出悬浮栏）
    bottomInset: Dp = 16.dp,
    // 可空：用于区分「调用方真的给了动作」与「只是想要一个关闭按钮」。
    // 单按钮（singleConfirmText）漏传 onConfirm 时，旧实现点了毫无反应。
    onConfirm: (() -> Unit)? = null,
    onDismiss: () -> Unit,
    onCancel: () -> Unit = onDismiss,
    onCheckedConfirm: ((Boolean) -> Unit)? = null,
    /** 左按钮也需要知道勾没勾时用它（例如"继续"要不要连带清空） */
    onCancelChecked: ((Boolean) -> Unit)? = null
) {
    var count by remember(show, countdownSec) { mutableIntStateOf(countdownSec) }
    var checked by remember(show) { mutableStateOf(false) }
    LaunchedEffect(show, countdownSec) {
        if (show && countdownSec > 0) {
            count = countdownSec
            while (count > 0) {
                delay(1000)
                count--
            }
        }
    }
    val ctx = LocalContext.current
    val fire: () -> Unit = {
        if (count > 0) {
            Toast.makeText(ctx, "还剩 $count 秒，请先阅读风险说明", Toast.LENGTH_SHORT).show()
        } else {
            when {
                onCheckedConfirm != null -> onCheckedConfirm(checked)
                onConfirm != null -> onConfirm.invoke()
                else -> onDismiss()
            }
        }
    }
    // 1.2.0：对齐小米系统弹窗的真实规则 ——
    //   普通确认（开启/继续等功能操作）= 实心 primary，系统也是如此；
    //   危险确认（删除类）= 淡红底 + 红字，对应系统「全设备删除」那种；
    //   取消 = 浅灰实底。
    // 之前把普通确认也做成淡色半透明底，反而比系统更"虚"，已纠正。
    val confirmColors = if (confirmDanger) {
        ButtonDefaults.buttonColors(
            color = MiuixTheme.colorScheme.error.copy(alpha = 0.15f),
            contentColor = MiuixTheme.colorScheme.error
        )
    } else {
        ButtonDefaults.buttonColorsPrimary()
    }
    val cancelColors = ButtonDefaults.buttonColors()
    val shownContent = if (checked && contentChecked != null) contentChecked else content
    HyperDialog(
        title = title,
        summary = shownContent,
        show = show,
        bottomInset = bottomInset,
        onDismiss = { onDismiss() }
    ) {
        // 勾选框（可选项，Miuix Checkbox 同引导页）：点击整行切换
        val label = checkboxText
        if (label != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .clickable { checked = !checked }
                    .padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Checkbox(
                    state = if (checked) ToggleableState.On else ToggleableState.Off,
                    onClick = { checked = !checked }
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    label,
                    style = MiuixTheme.textStyles.body2,
                    color = MiuixTheme.colorScheme.onBackground.copy(alpha = 0.85f)
                )
            }
            Spacer(Modifier.height(12.dp))
        }
        if (singleConfirmText != null) {
            // 单按钮模式：整行一个按钮、文字居中。
            // beta47：原来是 112dp 缩在右下角（用户："往中间一倒就行，不要这样"），
            // 只有一个按钮时右下角那种窄块看着像没排完，横跨整行更像系统弹窗的收尾。
            Button(
                onClick = { fire() },
                colors = confirmColors,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(singleConfirmText)
            }
        } else {
            Row(Modifier.fillMaxWidth()) {
                Button(
                    onClick = { if (onCancelChecked != null) onCancelChecked(checked) else onCancel() },
                    colors = cancelColors,
                    modifier = Modifier.weight(1f)
                ) {
                    Text(cancelText)
                }
                Spacer(Modifier.width(20.dp))
                Button(
                    onClick = { fire() },
                    colors = confirmColors,
                    modifier = Modifier.weight(1f)
                ) {
                    Text(confirmText)
                }
            }
        }
    }
}

/**
 * 「这条删不掉」的说明框（beta33，用户实测反馈）。
 *
 * 之前选中的消息全是小米实时读到的时，仍然走普通删除确认：标题写「删除」、
 * 正文「确定要删除选中的 0 条吗？其中 1 条是小米实时读到的，删不掉。」，
 * 下面还摆着「取消 / 删除」两个按钮 —— 本来就一条都删不了，等于让人确认一个
 * 不存在的操作。按要求改成：直接说明删不掉、只留一个「知道了」。
 */
@Composable
fun CannotDeleteDialog(
    show: Boolean,
    onDismiss: () -> Unit
) {
    ConfirmDialog(
        show = show,
        title = "无法删除",
        content = "这些是手机那边实时过来的通知和短信，这边只是把它们显示出来，" +
            "没有留下能删的副本；删了下一轮同步还会再读回来，所以这里不给删。\n\n" +
            "要清掉的话，得去手机上的通知或短信应用里处理。",
        singleConfirmText = "知道了",
        // 单按钮的语义就是「知道了」＝关闭；onConfirm 默认是空实现，
        // 不接上 onDismiss 的话点了会毫无反应（beta95 实测）。
        onConfirm = onDismiss,
        onDismiss = onDismiss
    )
}
