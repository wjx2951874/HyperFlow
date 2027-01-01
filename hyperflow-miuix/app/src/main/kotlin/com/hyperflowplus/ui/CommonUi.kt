package com.hyperflowplus.ui

import top.yukonga.miuix.kmp.icon.extended.Ok
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import top.yukonga.miuix.kmp.basic.DropdownEntry
import top.yukonga.miuix.kmp.basic.DropdownItem
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.glass.GlassIconButton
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
    /* 1.2.0-beta7：顶部入口原来是 GlassIconDropdownMenu（锚定下拉）。
     * 但它是 BoxScope 扩展，弹层按宿主 Box 的坐标系绘制，而本组件的 Box 只有按钮那么大
     * → 面板被裁成按钮尺寸，点开只剩一个小点、条目全看不见。
     * 改为和长按菜单同一套 HyperDialog（官方 OverlayDialog + glassDialogSurface）承载，
     * 条目渲染在页面级浮层里，稳定可见。 */
    var show by remember { mutableStateOf(false) }
    IconButton(onClick = { show = true }) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = tint
        )
    }
    if (!show) return
    HyperDialog(
        show = true,
        title = contentDescription,
        summary = null,
        onDismiss = { show = false },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 2.dp)
        ) {
            entries.forEach { entry ->
                if (!entry.enabled) {
                    /* 分组标题（"排序"/"显示"）：不是操作项，单独一套排版——
                     * 小字、次要色、上方留白，避免和可点条目混在一起看着像"点不动的一项" */
                    Text(
                        text = entry.text,
                        style = MiuixTheme.textStyles.footnote1,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary.copy(alpha = 0.7f),
                        modifier = Modifier.padding(start = 14.dp, top = 12.dp, bottom = 4.dp)
                    )
                } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable {
                            show = false
                            entry.onClick?.invoke()
                        }
                        .padding(horizontal = 14.dp, vertical = 13.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = entry.text,
                        style = MiuixTheme.textStyles.body1,
                        color = if (entry.selected) MiuixTheme.colorScheme.primary
                                else MiuixTheme.colorScheme.onSurface
                    )
                    Spacer(Modifier.weight(1f))
                    if (entry.selected) {
                        Icon(
                            imageVector = MiuixIcons.Ok,
                            contentDescription = null,
                            tint = MiuixTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
                }
            }
        }
    }
}
/**
 * 长按整行弹出的操作菜单。
 *
 * 原先走 `GlassIconDropdownMenu` + 每行一个 popup 锚点，真机上长按直接闪退：
 * 锚点绑定的是列表行的布局坐标，LazyColumn 复用/滚动时锚点会被反复创建销毁，
 * 弹层仍持有旧锚点 → 崩。现在改用已验证稳定的官方 [OverlayDialog]（经 HyperDialog
 * 封装，glassDialogSurface 玻璃表面）承载条目，不依赖任何锚点。
 *
 * 签名与调用方保持不变（entries 仍是 DropdownItem 列表）。
 */
@Composable
fun HfGlassRowMenu(
    show: Boolean,
    onDismissRequest: () -> Unit,
    entries: List<DropdownItem>,
    backdrop: Backdrop? = LocalGlassBackdrop.current,
) {
    if (!show) return
    HyperDialog(
        show = true,
        title = null,
        summary = null,
        onDismiss = onDismissRequest,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 2.dp)
        ) {
            entries.forEach { entry ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(enabled = entry.enabled) {
                            onDismissRequest()
                            entry.onClick?.invoke()
                        }
                        .padding(horizontal = 12.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = entry.text,
                        style = MiuixTheme.textStyles.body1,
                        color = when {
                            !entry.enabled -> MiuixTheme.colorScheme.onSurfaceVariantSummary
                            entry.selected -> MiuixTheme.colorScheme.primary
                            else -> MiuixTheme.colorScheme.onSurface
                        }
                    )
                }
            }
        }
    }
}

/**
 * 全局统一返回键（1.2.0-beta8）：官方 [GlassIconButton]，圆形玻璃底 + MiuixIcons.Back。
 *
 * 过去这里是普通 IconButton，只有一根裸箭头——官方文档写明顶栏
 * `navigationIcon` 槽要用 GlassIconButton 才有玻璃底。所有二级页共用本函数，
 * 改这一处就全站生效：
 *  - 在 GlassTopAppBar 里调用时，从 LocalGlassHeaderContext 自动继承材质/尺寸/圆形轮廓；
 *  - 在普通 TopAppBar 或页面内直接调用时，从 LocalGlassBackdrop 取 backdrop，
 *    有真实背景则做模糊玻璃，没有则回退官方的不透明圆底，不会出现"空白方块"。
 */
@Composable
fun MiuixBackButton(onClick: () -> Unit, modifier: Modifier = Modifier) {
    GlassIconButton(
        onClick = onClick,
        modifier = modifier,
        backdrop = LocalGlassBackdrop.current,
    ) {
        Icon(
            imageVector = MiuixIcons.Back,
            contentDescription = "返回",
            modifier = Modifier.size(24.dp)
        )
    }
}
