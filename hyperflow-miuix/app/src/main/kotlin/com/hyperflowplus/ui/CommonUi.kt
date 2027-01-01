package com.hyperflowplus.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import top.yukonga.miuix.kmp.basic.DropdownEntry
import top.yukonga.miuix.kmp.basic.DropdownItem
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.blur.Backdrop
import top.yukonga.miuix.kmp.glass.GlassIconDropdownMenu
import top.yukonga.miuix.kmp.glass.glassPopupAnchor
import top.yukonga.miuix.kmp.glass.rememberGlassPopupAnchor
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.Back
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** 分组标题（设置/消息/首页分组用）；onTitleClick 非空时支持无反馈连点机关入口 */
@Composable
fun GroupTitle(text: String, onTitleClick: (() -> Unit)? = null) {
    Text(
        text,
        style = MiuixTheme.textStyles.body2,
        color = MiuixTheme.colorScheme.onBackground.copy(alpha = 0.5f),
        modifier = Modifier
            .padding(start = 16.dp, top = 16.dp, bottom = 8.dp)
            .then(
                if (onTitleClick != null) Modifier.clickable(
                    // 机关入口：无涟漪无高亮，避免暴露可点击性
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onTitleClick
                ) else Modifier
            )
    )
}
/**
 * 官方玻璃版图标下拉菜单（1.2.0）。
 *
 * 之前各处用的是 `OverlayIconDropdownMenu` —— 官方 Overlay 版，但弹层是**实心卡片、没有模糊**，
 * 和 KSU 新版那种玻璃菜单不是一回事。玻璃版在 miuix-glass 里：
 * `BoxScope.GlassIconDropdownMenu` + `rememberGlassPopupAnchor` + `glassPopupAnchor`，
 * 锚点控件和菜单必须处在同一个 BoxScope，用法和旧组件完全不同，所以这里封一层，
 * 调用方只需要给图标 + 条目，展开状态和锚点都在内部管理。
 *
 * @param backdrop 采样源，默认取 `LocalGlassBackdrop`（MainActivity 在内容区 provide 的页面录制），
 *   为空时官方回退纯色。
 */
@Composable
fun HfGlassMenu(
    icon: ImageVector,
    contentDescription: String,
    entries: List<DropdownItem>,
    tint: Color = MiuixTheme.colorScheme.onBackground,
    backdrop: Backdrop? = LocalGlassBackdrop.current,
) {
    var show by remember { mutableStateOf(false) }
    val anchor = rememberGlassPopupAnchor()
    Box {
        Box(Modifier.glassPopupAnchor(anchor, cornerRadius = 20.dp)) {
            IconButton(onClick = { show = true }) {
                Icon(
                    imageVector = icon,
                    contentDescription = contentDescription,
                    tint = tint
                )
            }
        }
        GlassIconDropdownMenu(
            show = show,
            onDismissRequest = { show = false },
            anchor = anchor,
            anchorContent = {
                Icon(
                    imageVector = icon,
                    contentDescription = contentDescription,
                    tint = tint
                )
            },
            entries = listOf(DropdownEntry(items = entries)),
            backdrop = backdrop,
        )
    }
}
/**
 * 长按整行弹出的玻璃菜单：锚点贴在该行顶部、无图标按钮。
 * 用法：外层 Box 里与内容行并列放置即可（菜单会从行的位置展开）。
 */
@Composable
fun HfGlassRowMenu(
    show: Boolean,
    onDismissRequest: () -> Unit,
    entries: List<DropdownItem>,
    backdrop: Backdrop? = LocalGlassBackdrop.current,
) {
    val anchor = rememberGlassPopupAnchor()
    Box {
        // 锚点：占满行宽、高 1dp，菜单即从这一行的上沿展开（官方按窗口余量决定朝上还是朝下）
        Box(
            Modifier
                .fillMaxWidth()
                .height(1.dp)
                .glassPopupAnchor(anchor, cornerRadius = 14.dp)
        )
        GlassIconDropdownMenu(
            show = show,
            onDismissRequest = onDismissRequest,
            anchor = anchor,
            anchorContent = { },
            entries = listOf(DropdownEntry(items = entries)),
            backdrop = backdrop,
        )
    }
}

/** 统一 MIUI 返回箭头（V0.6.15）：MiuixIcons.Back，32dp 左上标准尺寸，所有二级页共用 */
@Composable
fun MiuixBackButton(onClick: () -> Unit, modifier: Modifier = Modifier) {
    IconButton(onClick = onClick, modifier = modifier) {
        Icon(
            imageVector = MiuixIcons.Back,
            contentDescription = "返回",
            modifier = Modifier.size(32.dp)
        )
    }
}
