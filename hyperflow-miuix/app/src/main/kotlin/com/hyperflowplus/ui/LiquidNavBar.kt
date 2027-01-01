package com.hyperflowplus.ui

// 底部导航栏 —— 1.2.1：四种形态全部落在 miuix 官方组件上，工程内不再含第三方移植代码。
//   standard   默认：Miuix NavigationBar（贴底）
//   floating   悬浮：官方 GlassNavigationBar，backdrop 传 null → 纯材质不折射
//   miuixglass 柔光玻璃：官方 GlassNavigationBar + 真实 layerBackdrop 采样页面内容
//   liquid     液态玻璃：同上，但把官方 GlassStyle 的折射率调强（GlassRefract.ior）——
//              折射由 miuix 官方 shader 完成，边缘位移靠 ior 而非自制 AGSL
//
// 说明：liquid 这一态此前是 InstallerX 的 FloatingBottomBar（GPL-3.0）移植，
// 为满足闭源发布要求已整体移除——连同 animation/ 的三个 GPL 文件、util/DragGestureInspector
// 与 liquid/ 那套自制折射 shader。现在这一态的拖拽、指示器、惯性、选中态全部由
// 官方 GlassNavigationBar 负责，本项目只提供样式参数。

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import top.yukonga.miuix.kmp.basic.Badge
import top.yukonga.miuix.kmp.basic.NavigationBar
import top.yukonga.miuix.kmp.basic.NavigationBarItem
import top.yukonga.miuix.kmp.blur.Backdrop
import top.yukonga.miuix.kmp.blur.LayerBackdrop
import top.yukonga.miuix.kmp.glass.GlassNavigationBar
import top.yukonga.miuix.kmp.glass.GlassNavigationItem
import top.yukonga.miuix.kmp.material.GlassDefaults
import top.yukonga.miuix.kmp.material.GlassRefract
import top.yukonga.miuix.kmp.material.GlassStyle
import top.yukonga.miuix.kmp.theme.MiuixTheme

// ===== 普通模式：Miuix NavigationBar =====

@Composable
private fun PlainBar(
    selectedTabIndex: Int,
    onTabSelected: (Int) -> Unit,
    items: List<Pair<ImageVector, String>>,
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

// ===== 玻璃形态：miuix-glass 官方 GlassNavigationBar =====

@Composable
private fun GlassBar(
    selectedTabIndex: Int,
    onTabSelected: (Int) -> Unit,
    items: List<Pair<ImageVector, String>>,
    backdrop: LayerBackdrop?,
    badgeIndex: Int?,
    navBottom: Dp,
    style: GlassStyle?,
) {
    // 角标：官方 GlassNavigationItem 自带 badge 槽（内部 BadgedBox），
    // lambda 显式标 @Composable 函数类型，否则非 Composable 上下文推断不出来。
    val glassItems: List<GlassNavigationItem> = items.mapIndexed { i, entry ->
        val slot: (@Composable () -> Unit)? = if (badgeIndex == i) ({ Badge() }) else null
        GlassNavigationItem(
            icon = entry.first,
            label = entry.second,
            contentDescription = entry.second,
            badge = slot,
        )
    }
    val bd: Backdrop? = backdrop
    // 风格未指定时取官方默认（内部按明暗挑一套），指定了就按传入的走
    val dark = MiuixTheme.colorScheme.surface.luminance() < 0.5f
    val effectiveStyle = style ?: GlassDefaults.style(dark)
    Box(
        // 1.1.0 M12 指标：无导航条离底 28dp，有 inset 时 8dp+inset（组件侧关掉自带 inset 填充，避免叠加）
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
            // 1.2.0：照 KSU BottomBarMiuix 上游写法 —— 左右各 24dp 内缩 + 最大 400dp，
            // 官方内部那个 .fillMaxWidth() 是在传入 modifier 之后追加的，不会吃掉这里的 padding，
            // 所以胶囊不再贴边；平板/横屏也不会拉成一条长带。
            modifier = Modifier
                .padding(horizontal = 24.dp)
                .widthIn(max = 400.dp),
            defaultWindowInsetsPadding = false,
            style = effectiveStyle,
        )
    }
}

// ===== 主入口 =====

@Composable
fun LiquidNavBar(
    selectedTabIndex: Int,
    onTabSelected: (Int) -> Unit,
    items: List<Pair<ImageVector, String>>,
    floatEnabled: Boolean,
    glassEnabled: Boolean,
    backdrop: LayerBackdrop? = null,
    badgeIndex: Int? = null,
    miuixGlass: Boolean = false,
    iosLiquid: Boolean = false,
) {
    if (items.isEmpty()) return
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    when {
        !floatEnabled -> PlainBar(selectedTabIndex, onTabSelected, items)
        // 柔光玻璃：官方 GlassNavigationBar + 官方模糊材质 + 真实 backdrop
        miuixGlass -> GlassBar(
            selectedTabIndex, onTabSelected, items,
            backdrop = if (glassEnabled) backdrop else null,
            badgeIndex = badgeIndex,
            navBottom = navBottom,
            style = null,
        )
        // 液态玻璃：官方组件 + 强折射样式（ior 拉高 → 边缘透镜位移明显，色散由官方 shader 自带）
        iosLiquid -> {
            val dark = MiuixTheme.colorScheme.surface.luminance() < 0.5f
            GlassBar(
                selectedTabIndex, onTabSelected, items,
                backdrop = if (glassEnabled) backdrop else null,
                badgeIndex = badgeIndex,
                navBottom = navBottom,
                style = GlassDefaults.style(dark).copy(refract = GlassRefract(1.8f)),
            )
        }
        // 悬浮：官方组件，不传 backdrop → 只有材质模糊，不采样页面（不会出现折射错位）
        else -> GlassBar(
            selectedTabIndex, onTabSelected, items,
            backdrop = null,
            badgeIndex = badgeIndex,
            navBottom = navBottom,
            style = null,
        )
    }
}
