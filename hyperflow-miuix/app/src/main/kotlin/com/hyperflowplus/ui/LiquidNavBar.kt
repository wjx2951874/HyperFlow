package com.hyperflowplus.ui

// 底部导航栏 —— V0.4.43 重构：
//   - 悬浮模式：直接使用 InstallerX Revived 原版 FloatingBottomBar（液态玻璃/模糊/普通三态），
//     不再用自绘三层简化版（曾导致悬浮空白/点击消失/闪退）。
//   - 普通模式：Miuix NavigationBar。
//   - 液态玻璃 = 悬浮胶囊上的玻璃效果（InstallerX 形态：只有悬浮的那部分遮住内容，
//     可跨导航栏互进），不再有"全宽液态"（曾下半屏全遮挡）。
// liquid/ 下的 Lens/Vibrancy/CombinedBackdrop/InnerShadow 与 InstallerX 原版逐行一致。

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import top.yukonga.miuix.kmp.basic.NavigationBar
import top.yukonga.miuix.kmp.basic.NavigationBarItem
import top.yukonga.miuix.kmp.blur.Backdrop
import top.yukonga.miuix.kmp.blur.LayerBackdrop
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop
import top.yukonga.miuix.kmp.glass.GlassNavigationBar
import top.yukonga.miuix.kmp.glass.GlassNavigationItem
import top.yukonga.miuix.kmp.theme.MiuixTheme

// ===== 背景捕获宿主：液态玻璃需要先捕获整页内容作 backdrop =====

val LocalLiquidBackdrop = compositionLocalOf<Backdrop?> { null }

@Composable
fun BarBlurHost(enabled: Boolean, content: @Composable () -> Unit) {
    val surface = MiuixTheme.colorScheme.surface
    // 玻璃根因修复：backdrop 捕获整页内容，供悬浮胶囊折射（InstallerX/KernelSU 同源做法）；
    // blur 走 RenderEffect Android 12+ 即可用，lens 内部自行判断 shader 支持并降级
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

// ===== 主入口：悬浮胶囊（InstallerX 同款）/ 普通导航栏 =====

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
    val density = LocalDensity.current

    if (floatEnabled) {
        // 悬浮胶囊：改用官方 miuix-glass 的 GlassNavigationBar（0.9.5 起提供，KernelSU 管理器同源），
        // 取代原先移植 InstallerX 的自写液态折射底栏（那一套已移除）。
        // backdrop 由页面捕获整页内容供玻璃采样；传 null 时组件自动不采样，退化为纯材质。
        Box(
            // 悬浮胶囊离底 28dp（有导航条 inset 时 8dp+inset）
            modifier = Modifier.fillMaxWidth().padding(bottom = if (navBottom != 0.dp) 8.dp + navBottom else 28.dp),
            contentAlignment = Alignment.Center,
        ) {
            GlassNavigationBar(
                items = items.map { (icon, label) ->
                    GlassNavigationItem(icon = icon, label = label)
                },
                selectedIndex = selectedTabIndex,
                onSelect = onTabSelected,
                backdrop = backdrop,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    } else {
        PlainBar(selectedTabIndex, onTabSelected, items, badgeIndex)
    }
}
