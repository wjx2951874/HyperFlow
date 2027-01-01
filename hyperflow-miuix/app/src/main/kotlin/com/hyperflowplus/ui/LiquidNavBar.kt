package com.hyperflowplus.ui

// 底部导航栏 —— 1.2.0：两套玻璃并存，用户自选。
//   standard   默认：Miuix NavigationBar（贴底）
//   floating   悬浮：miuix-glass 官方 GlassNavigationBar，backdrop 传 null → 纯材质不折射
//   liquid     iOS 液态玻璃：InstallerX 移植的 FloatingBottomBar（Lens/Vibrancy/CombinedBackdrop
//              自写折射那一套），柔和液态透镜观感
//   miuixglass 柔光玻璃：官方 miuix-glass GlassNavigationBar + 真实 layerBackdrop 采样页面内容
// 两套实现都保留（FloatingBottomBar + liquid/ + animation/ 与官方组件各管一态），互不影响。

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import top.yukonga.miuix.kmp.basic.Badge
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.NavigationBar
import top.yukonga.miuix.kmp.basic.NavigationBarItem
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.blur.Backdrop
import top.yukonga.miuix.kmp.blur.LayerBackdrop
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop
import top.yukonga.miuix.kmp.glass.GlassNavigationBar
import top.yukonga.miuix.kmp.glass.GlassNavigationItem
import top.yukonga.miuix.kmp.theme.MiuixTheme

// ===== 背景捕获宿主（主底栏的 backdrop 由 MainActivity 在内容区挂载）=====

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

// ===== 柔光玻璃：miuix-glass 官方 GlassNavigationBar =====

/** 柔光玻璃胶囊的水平内缩：官方组件是满宽胶囊，靠这个让它居中收窄 */
private val MiuixGlassHorizontalInset = 20.dp

@Composable
private fun MiuixGlassBar(
    selectedTabIndex: Int,
    onTabSelected: (Int) -> Unit,
    items: List<Pair<ImageVector, String>>,
    backdrop: LayerBackdrop?,
    badgeIndex: Int?,
    navBottom: Dp,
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
            // 官方组件内部自己就 .fillMaxWidth()（满宽胶囊，左右仅 8dp），直接给会贴边；
            // 外层补水平内缩，胶囊收窄到居中且不顶边。
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = MiuixGlassHorizontalInset),
            defaultWindowInsetsPadding = false,
        )
    }
}

// ===== iOS 风格液态玻璃：InstallerX 移植的 FloatingBottomBar =====

@Composable
private fun IosLiquidBar(
    selectedTabIndex: Int,
    onTabSelected: (Int) -> Unit,
    items: List<Pair<ImageVector, String>>,
    backdrop: LayerBackdrop?,
    navBottom: Dp,
) {
    // backdrop 由 MainActivity 在 Scaffold 内容区挂 layerBackdrop 捕获页面内容
    // （InstallerX 同款结构：胶囊在内容层之外绘制，采样不卷入自身，不递归不闪退）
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
            mode = FloatingBottomBarMode.LiquidGlass,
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
) {
    if (items.isEmpty()) return
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    when {
        !floatEnabled -> PlainBar(selectedTabIndex, onTabSelected, items, badgeIndex)
        miuixGlass -> MiuixGlassBar(
            selectedTabIndex, onTabSelected, items,
            // 官方玻璃只有拿到真实 backdrop 才折射；没有就退化为纯材质
            backdrop = if (glassEnabled) backdrop else null,
            badgeIndex = badgeIndex,
            navBottom = navBottom,
        )
        else -> IosLiquidBar(
            selectedTabIndex, onTabSelected, items,
            backdrop = if (glassEnabled) backdrop else null,
            navBottom = navBottom,
        )
    }
}
