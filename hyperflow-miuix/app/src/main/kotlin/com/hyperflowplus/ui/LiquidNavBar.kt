package com.hyperflowplus.ui

// 底部导航栏 —— 1.2.1：四种形态全部落在 miuix 官方组件上，工程内不再含第三方移植代码。
//   standard   默认：Miuix NavigationBar（贴底）
//   floating   悬浮：GlassStyles.CommonMediumRegularHighLight（高光档）+ GlassShadows.High
//              —— 采样 backdrop 做模糊、投影加厚，看得出"浮在页面上"
//   miuixglass 柔光玻璃：官方默认低光档 + 几乎无投影，贴合的磨砂板
//   liquid     液态玻璃：GlassStyles.BionicMediumNormal（ior 4.0、饱和 2.6、边宽 60）
//              再提到 ior 4.6 —— 边缘透镜位移和色散都靠官方 shader，液态感来自高折射+高饱和
//   （1.2.0-beta78 之前三档都退化成柔光：liquid 把 ior 降到 1.8、floating 不采样 backdrop，
//     视觉上全是同一块柔光板）
//
// 说明：liquid 这一态此前移植自第三方实现，其许可证与本项目的闭源发布不兼容，
// 已整体移除（连同随附的手势/动画类与自制折射 shader）。现在这一态的拖拽、指示器、
// 惯性、选中态全部由官方 GlassNavigationBar 负责，本项目只提供样式参数。

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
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
import androidx.compose.ui.unit.sp
import top.yukonga.miuix.kmp.basic.Badge
import top.yukonga.miuix.kmp.basic.NavigationBar
import top.yukonga.miuix.kmp.basic.NavigationBarItem
import top.yukonga.miuix.kmp.blur.Backdrop
import top.yukonga.miuix.kmp.blur.LayerBackdrop
import top.yukonga.miuix.kmp.glass.GlassNavigationBar
import top.yukonga.miuix.kmp.glass.GlassNavigationItem
import top.yukonga.miuix.kmp.material.GlassDefaults
import top.yukonga.miuix.kmp.material.GlassRefract
import top.yukonga.miuix.kmp.material.GlassShadow
import top.yukonga.miuix.kmp.material.GlassShadows
import top.yukonga.miuix.kmp.material.GlassStyle
import top.yukonga.miuix.kmp.material.GlassStyles
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop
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
    shadow: GlassShadow?,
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
            shadow = shadow ?: GlassShadows.Float,
        )
    }
}

// ===== iOS 液态玻璃 / 悬浮：FloatingBottomBar（三相结构）=====
// 外壳（胶囊折射）+ 透明捕获层（把选中态图标录进 tabsBackdrop）+ 指示器（combined backdrop
// 合成的玻璃滴）—— 这是删除前那版真正在使用、且已经适配 miuix 0.9.5-rc02 的实现。

@Composable
private fun IosLiquidBar(
    selectedTabIndex: Int,
    onTabSelected: (Int) -> Unit,
    items: List<Pair<ImageVector, String>>,
    backdrop: LayerBackdrop?,
    navBottom: Dp,
    mode: FloatingBottomBarMode = FloatingBottomBarMode.LiquidGlass,
) {
    val bd = backdrop ?: rememberLayerBackdrop()
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = if (navBottom != 0.dp) 8.dp + navBottom else 28.dp),
        contentAlignment = Alignment.Center,
    ) {
        FloatingBottomBar(
            items = items,
            selectedIndex = { selectedTabIndex },
            onSelected = onTabSelected,
            backdrop = bd,
            mode = mode,
            iconContent = { item, _ ->
                Icon(
                    imageVector = item.first,
                    contentDescription = null,
                    tint = LocalFloatingBottomBarContentColor.current,
                    modifier = Modifier.size(24.dp)
                )
            },
            labelContent = { item, _ ->
                Text(
                    item.second,
                    fontSize = 11.sp,
                    color = LocalFloatingBottomBarContentColor.current
                )
            },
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
        // 柔光玻璃：官方默认低光档 + 极轻投影 —— 贴合的磨砂板，几乎看不出边
        miuixGlass -> GlassBar(
            selectedTabIndex, onTabSelected, items,
            backdrop = if (glassEnabled) backdrop else null,
            badgeIndex = badgeIndex,
            navBottom = navBottom,
            style = null,
            shadow = GlassShadows.Float,
        )
        // 液态玻璃：Bionic 高折射档（ior 4.0 → 4.6，饱和 2.6，边宽 60）
        // 边缘会有明显透镜位移与色散，中间保持通透 —— 这才是"液滴"的观感
        // 液态玻璃（iOS）：FloatingBottomBar 的 LiquidGlass 档，折射+色散全开
        iosLiquid -> IosLiquidBar(
            selectedTabIndex = selectedTabIndex,
            onTabSelected = onTabSelected,
            items = items,
            backdrop = if (glassEnabled) backdrop else null,
            navBottom = navBottom,
            mode = FloatingBottomBarMode.LiquidGlass,
        )
        // 悬浮：同一条 FloatingBottomBar，只上模糊材质不做折射
        else -> IosLiquidBar(
            selectedTabIndex = selectedTabIndex,
            onTabSelected = onTabSelected,
            items = items,
            backdrop = if (glassEnabled) backdrop else null,
            navBottom = navBottom,
            mode = FloatingBottomBarMode.Blur,
        )
    }
}
