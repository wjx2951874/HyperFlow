package com.hyperflowplus.ui

// 底部导航栏 —— 1.2.0 改为官方玻璃组件：
//   - 悬浮模式：直接用 miuix-glass 的 GlassNavigationBar（官方实现），不再用 InstallerX 移植的
//     FloatingBottomBar 及其 liquid/（Lens/Vibrancy/CombinedBackdrop/InnerShadow）、
//     animation/（DampedDragAnimation/InteractiveHighlight）一整套自写折射代码，两套并存易冲突。
//   - 标准模式：Miuix NavigationBar（贴底，仅留安全边距）。
//   - 玻璃/悬浮两态都由官方组件承载，区别只在于 backdrop：
//       液态玻璃 → 传 MainActivity 在内容区录制的 layerBackdrop，真实采样页面内容做折射；
//       纯悬浮   → 传 null，官方退化为不采样的纯材质（等同"悬浮但不折射"）。
// backdrop 由 MainActivity 在 Scaffold 内容区挂 rememberLayerBackdrop 捕获（先铺 surface
// 底色再 drawContent），胶囊在内容层之外绘制，采样不会卷入自身，不递归、不闪退。

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import top.yukonga.miuix.kmp.basic.Badge
import top.yukonga.miuix.kmp.basic.NavigationBar
import top.yukonga.miuix.kmp.basic.NavigationBarItem
import top.yukonga.miuix.kmp.blur.Backdrop
import top.yukonga.miuix.kmp.blur.LayerBackdrop
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop
import top.yukonga.miuix.kmp.glass.GlassNavigationBar
import top.yukonga.miuix.kmp.glass.GlassNavigationItem
import top.yukonga.miuix.kmp.theme.MiuixTheme

// ===== 背景捕获宿主（保留给需要整页捕获的页面用；主底栏的 backdrop 由 MainActivity 挂载）=====

val LocalLiquidBackdrop = compositionLocalOf<Backdrop?> { null }

@Composable
fun BarBlurHost(enabled: Boolean, content: @Composable () -> Unit) {
    val surface = MiuixTheme.colorScheme.surface
    val backdrop = if (enabled) {
        rememberLayerBackdrop {
            drawRect(surface)
            drawContent()
        }
    } else {
        null
    }
    CompositionLocalProvider(LocalLiquidBackdrop provides backdrop) { content() }
}

// ===== 普通模式：Miuix NavigationBar =====

@Composable
private fun PlainBar(
    selectedTabIndex: Int,
    onTabSelected: (Int) -> Unit,
    items: List<Pair<ImageVector, String>>,
    badgeIndex: Int?,
) {
    NavigationBar {
        items.forEachIndexed { i, (icon, label) ->
            NavigationBarItem(
                selected = selectedTabIndex == i,
                onClick = { onTabSelected(i) },
                icon = icon,
                label = label,
                badge = null
            )
        }
    }
}

// ===== 主入口：官方玻璃导航栏 / 普通导航栏 =====

@Composable
fun LiquidNavBar(
    selectedTabIndex: Int,
    onTabSelected: (Int) -> Unit,
    items: List<Pair<ImageVector, String>>,
    floatEnabled: Boolean,
    glassEnabled: Boolean,
    backdrop: LayerBackdrop? = null,
    badgeIndex: Int? = null,
) {
    if (items.isEmpty()) return
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    if (floatEnabled) {
        // 角标：官方 GlassNavigationItem 自带 badge 槽（内部用 BadgedBox 承载），
        // 这里给未读 tab 挂一枚纯圆点。lambda 显式标注成 @Composable 函数类型，
        // 否则在 mapIndexed 这种非 Composable 上下文里推断不出可组合 lambda。
        val glassItems: List<GlassNavigationItem> = items.mapIndexed { i, entry ->
            val slot: (@Composable () -> Unit)? = if (badgeIndex == i) ({ Badge() }) else null
            GlassNavigationItem(
                icon = entry.first,
                label = entry.second,
                contentDescription = entry.second,
                badge = slot,
            )
        }
        // 液态玻璃才采样折射；纯悬浮传 null → 官方退化为不采样的纯材质
        val bd: Backdrop? = if (glassEnabled) backdrop else null
        Box(
            // 1.1.0 M12 指标沿用：无导航条时离底 28dp，有 inset 时 8dp+inset。
            // 组件侧关掉自带的 windowInsets 填充（defaultWindowInsetsPadding = false），
            // 避免和这里的外边距叠加造成双倍留白。
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = if (navBottom != 0.dp) 8.dp + navBottom else 28.dp),
            contentAlignment = Alignment.Center,
        ) {
            GlassNavigationBar(
                items = glassItems,
                selectedIndex = selectedTabIndex,
                onSelect = onTabSelected,
                backdrop = bd,
                modifier = Modifier.fillMaxWidth(),
                defaultWindowInsetsPadding = false,
            )
        }
    } else {
        PlainBar(selectedTabIndex, onTabSelected, items, badgeIndex)
    }
}
