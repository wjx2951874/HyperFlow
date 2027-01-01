package com.hyperflowplus.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.zIndex

/**
 * 顶部图标菜单的"全屏菜单层"宿主（照 KernelSU 的 GlassMenuHost 复刻）。
 *
 * 为什么要这一层：官方 [top.yukonga.miuix.kmp.glass.GlassTransformPopup] 是 `BoxScope` 扩展，
 * 面板按**宿主 Box 的坐标系**绘制。如果直接把菜单挂在顶栏那个按钮的局部 Box 里，
 * 宿主只有按钮那么大，面板就被裁成一个小点（这正是之前"点开只剩一个点"的根因）。
 *
 * KSU 的解法是把每个菜单层注册到一个**整页大小的 Box** 上渲染，
 * 于是面板可以盖住按钮本身、从按钮位置展开，且不受顶栏/按钮尺寸约束。
 */
internal class HfGlassMenuState(private val onOpen: (HfGlassMenuState) -> Unit) {
    var isOpen by mutableStateOf(false)
        private set

    fun open() {
        onOpen(this)
        isOpen = true
    }

    fun dismiss() {
        isOpen = false
    }
}

internal class HfGlassMenuEntry(
    val menu: HfGlassMenuState,
    val content: @Composable BoxScope.() -> Unit,
)

internal class HfGlassMenuHostState {
    val entries = mutableStateListOf<HfGlassMenuEntry>()
    var latest by mutableStateOf<HfGlassMenuEntry?>(null)

    fun open(menu: HfGlassMenuState) {
        // 最近打开的菜单置顶，避免被其它已注册但未打开的层盖住
        val entry = entries.firstOrNull { it.menu === menu }
        if (entry != null) latest = entry
    }

    fun remove(entry: HfGlassMenuEntry) {
        entries.remove(entry)
        if (latest === entry) latest = null
    }
}

internal val LocalHfGlassMenus = compositionLocalOf<HfGlassMenuHostState?> { null }

/**
 * 包在页面最外层（MainActivity 的 Scaffold 之外）：提供一个整页大小的 Box，
 * 所有 [HfGlassMenuLayer] 注册的菜单都渲染在这层里。
 */
@Composable
fun HfGlassMenuHost(content: @Composable () -> Unit) {
    val host = remember { HfGlassMenuHostState() }
    Box(Modifier.fillMaxSize()) {
        androidx.compose.runtime.CompositionLocalProvider(
            LocalHfGlassMenus provides host,
            content = content
        )
        host.entries.forEach { entry ->
            key(entry) {
                Box(
                    modifier = Modifier
                        .zIndex(if (host.latest === entry || entry.menu.isOpen) 1f else 0f)
                        .focusProperties { if (!entry.menu.isOpen) canFocus = false },
                    content = entry.content
                )
            }
        }
    }
}

/** 把一个菜单层注册到 [HfGlassMenuHost]；没有宿主时退化为普通 Box（功能不丢，只是受宿主尺寸限制）。 */
@Composable
internal fun HfGlassMenuLayer(
    menu: HfGlassMenuState,
    content: @Composable BoxScope.() -> Unit
) {
    val host = LocalHfGlassMenus.current
    if (host == null) {
        Box(content = content)
        return
    }
    val currentContent by rememberUpdatedState(content)
    val entry = remember(menu) { HfGlassMenuEntry(menu) { currentContent() } }
    DisposableEffect(host, entry) {
        host.entries.add(entry)
        onDispose { host.remove(entry) }
    }
}

@Composable
internal fun rememberHfGlassMenuState(): HfGlassMenuState {
    val host = LocalHfGlassMenus.current
    return remember(host) { HfGlassMenuState { host?.open(it) } }
}
