package com.hyperflowplus.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import top.yukonga.miuix.kmp.blur.Backdrop
import top.yukonga.miuix.kmp.glass.glassDialogSurface
import top.yukonga.miuix.kmp.overlay.OverlayDialog

/**
 * 全局页面玻璃 backdrop（MainActivity 在内容树里 provide）。
 *
 * 弹窗通过官方 [glassDialogSurface] 采样它，得到"背景压暗 + 模糊"的真实玻璃材质；
 * 为 null 时官方自动回退纯色卡片。
 */
val LocalGlassBackdrop = staticCompositionLocalOf<Backdrop?> { null }

/**
 * HyperFlow 通用弹窗容器。
 *
 * 1.2.0 重写：此前是自绘的「Popup 独立窗口 + 纯色圆角卡片 + 写死 18sp 标题」，
 * 表现为遮罩发灰、卡片是一块不透明白、字号也不跟系统主题。现改为官方组件：
 *   - [OverlayDialog]：遮罩用主题 `windowDimming`，标题/正文走 `DialogDefaults`
 *     （即 Miuix 主题字号），默认 `renderInRootScaffold = true` 画在根 Scaffold
 *     overlay 层，KernelSU 环境不闪退、也能盖住悬浮底栏；
 *   - [glassDialogSurface]：官方对话框玻璃表面，采样页面 backdrop 做模糊，
 *     并随弹窗缩放保持与屏幕对齐（弹窗内容不折射）。
 *
 * 对外签名保持不变，调用方无需改动。原 `inApp` / `centered` / `bottomInset` 参数
 * 只服务于过去的自绘实现，官方组件自己处理层级与定位，现保留仅为兼容既有调用点。
 */
@Composable
fun HyperDialog(
    show: Boolean,
    title: String? = null,
    summary: String? = null,
    // 标题行右侧动作位（如环境检测弹窗右上角小"重新检测"按钮）
    titleAction: (@Composable () -> Unit)? = null,
    onDismiss: () -> Unit,
    bottomInset: Dp = smartInset,
    centered: Boolean = false,
    inApp: Boolean = false,
    content: @Composable ColumnScope.() -> Unit = {}
) {
    val backdrop = LocalGlassBackdrop.current
    if (titleAction != null) {
        // 1.2.0-beta5：官方 OverlayDialog 没有「标题右侧动作」槽位，之前把 titleAction
        // 塞在 content 首行右对齐，结果它单独占一行、落在标题下方（用户截图里"重新检测"
        // 位置突兀）。这里标题不再交给官方渲染，改成一行内左中右布局：标题居中、
        // 动作贴右，两者同一行。文字仍用官方 Text + 主题样式，不是自绘卡片。
        OverlayDialog(
            show = show,
            title = null,
            summary = summary,
            onDismissRequest = onDismiss,
            surface = glassDialogSurface(backdrop = backdrop),
        ) {
            Box(Modifier.fillMaxWidth()) {
                if (title != null) {
                    Text(
                        text = title,
                        style = MiuixTheme.textStyles.headline1,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.align(Alignment.Center)
                    )
                }
                Box(Modifier.align(Alignment.CenterEnd)) { titleAction() }
            }
            Spacer(Modifier.height(10.dp))
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                content = content
            )
        }
    } else {
        OverlayDialog(
            show = show,
            title = title,
            summary = summary,
            onDismissRequest = onDismiss,
            surface = glassDialogSurface(backdrop = backdrop),
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                content = content
            )
        }
    }
}

/** 智能底部间距：悬浮/液态玻璃开启时弹窗自动上移更多（MainActivity 每次重组时设置）。
 *  官方 OverlayDialog 自己处理定位，本值现仅作 HyperDialog 的默认参数占位。 */
var smartInset: Dp = 40.dp
