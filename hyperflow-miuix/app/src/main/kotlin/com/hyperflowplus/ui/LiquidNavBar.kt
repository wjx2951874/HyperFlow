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
import androidx.compose.foundation.layout.widthIn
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
            // 1.2.0：照 KSU BottomBarMiuix 上游写法 —— 左右各 24dp 内缩 + 最大 400dp，
            // 官方内部那个 .fillMaxWidth() 是在传入 modifier 之后追加的，不会吃掉这里的 padding，
            // 所以胶囊不再贴边；平板/横屏也不会拉成一条长带。
            modifier = Modifier
                .padding(horizontal = 24.dp)
                .widthIn(max = 400.dp),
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
    // 1.2.0：悬浮 = Blur（有模糊无折射，KSU 悬浮同款）；液态玻璃 = LiquidGlass（折射色散全开）
    mode: FloatingBottomBarMode = FloatingBottomBarMode.LiquidGlass,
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
        !floatEnabled -> PlainBar(selectedTabIndex, onTabSelected, items, badgeIndex)
        // 柔光玻璃：官方 GlassNavigationBar + 官方模糊材质（KSU 非悬浮形态）
        miuixGlass -> MiuixGlassBar(
            selectedTabIndex, onTabSelected, items,
            backdrop = if (glassEnabled) backdrop else null,
            badgeIndex = badgeIndex,
            navBottom = navBottom,
        )
        // 液态玻璃（iOS）：InstallerX/KSU FloatingBottomBar，折射+色散全开
        iosLiquid -> IosLiquidBar(
            selectedTabIndex, onTabSelected, items,
            backdrop = if (glassEnabled) backdrop else null,
            navBottom = navBottom,
            mode = FloatingBottomBarMode.LiquidGlass,
        )
        // 悬浮：同一条 FloatingBottomBar，但只上模糊材质、不做折射 ——
        // 这才是「悬浮」原本的观感（KSU 打开悬浮也是它），官方无 backdrop 的材质胶囊看着像系统自带的。
        else -> IosLiquidBar(
            selectedTabIndex, onTabSelected, items,
            backdrop = if (glassEnabled) backdrop else null,
            navBottom = navBottom,
            mode = FloatingBottomBarMode.Blur,
        )
    }
}
