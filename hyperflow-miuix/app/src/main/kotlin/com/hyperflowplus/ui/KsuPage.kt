package com.hyperflowplus.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.add
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop
import top.yukonga.miuix.kmp.glass.GlassIconButton
import top.yukonga.miuix.kmp.glass.GlassTopAppBar
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.ChevronBackward
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 二级页骨架 —— 完全照 KernelSU 的 `AboutMiuix` 结构，全 App 统一。
 *
 * 为什么要抽这一层：之前每个页面各写各的顶栏参数，结果一会 `expandable = true`、
 * 一会漏 `isContentScrolled`、一会自己 `verticalScroll`，于是"大标题上滑变小"
 * 有的页面有、有的没有，"不滚动也有玻璃"也修不干净。KSU 的做法只有一个：
 *
 *  1) 内容用 `LazyColumn`，`contentPadding` 取 Scaffold 的 innerPadding；
 *  2) 大标题不是顶栏自带的，而是**列表第一个 item**：
 *     `onSizeChanged` 记它的高度，`scrollProgress = offset / headerHeight` 得到滚动进度；
 *  3) 顶栏 `expandable = false`（紧凑标题始终存在），用 `titleAlpha` 从 0 渐显 ——
 *     大标题淡出、紧凑标题淡入，这才是"上滑变大变小"的真实观感；
 *  4) `backgroundAlpha` 只在 `scrollProgress == 1f` 时给 1 —— 没滚到底就绝对没有色带；
 *  5) `isContentScrolled = listState.canScrollBackward` 让顶栏按钮知道页面已滚动。
 *
 * @param title 紧凑标题（顶栏上那个，滚动后渐显）
 * @param largeTitle 大标题（列表顶部那个，滚动后淡出）
 * @param subtitle 大标题下面的一句说明
 * @param actions 顶栏右侧操作
 * @param content 页面内容（`LazyListScope`，直接 `item { ... }`）
 */
@Composable
fun KsuPage(
    title: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    largeTitle: String = title,
    subtitle: String? = null,
    actions: @Composable RowScope.() -> Unit = {},
    content: LazyListScope.() -> Unit,
) {
    val topAppBarScrollBehavior = MiuixScrollBehavior()
    val lazyListState = rememberLazyListState()
    var headerHeightPx by remember { mutableStateOf(0) }
    val scrollProgress by remember {
        derivedStateOf {
            if (headerHeightPx <= 0) {
                0f
            } else {
                val index = lazyListState.firstVisibleItemIndex
                val offset = lazyListState.firstVisibleItemScrollOffset
                if (index > 0) 1f else (offset.toFloat() / headerHeightPx).coerceIn(0f, 1f)
            }
        }
    }
    // 自己录一层 backdrop 供顶栏采样：不依赖 MainActivity 的 provider，
    // 走 Nav 路由的页和内嵌在引导页里的同一个组件都能用。
    val backdrop = rememberLayerBackdrop()
    val layoutDirection = LocalLayoutDirection.current

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MiuixTheme.colorScheme.surface,
        contentWindowInsets = WindowInsets.systemBars
            .add(WindowInsets.displayCutout)
            .only(WindowInsetsSides.Horizontal),
        topBar = {
            GlassTopAppBar(
                title = title,
                backdrop = backdrop,
                progressiveBlur = true,
                expandable = false,
                scrollBehavior = topAppBarScrollBehavior,
                titleAlpha = { ((scrollProgress - 0.35f) / 0.65f).coerceIn(0f, 1f) },
                backgroundAlpha = { if (scrollProgress == 1f) 1f else 0f },
                isContentScrolled = lazyListState.canScrollBackward,
                navigationIcon = {
                    GlassIconButton(onClick = onBack) {
                        Icon(
                            imageVector = MiuixIcons.ChevronBackward,
                            contentDescription = "返回",
                            modifier = Modifier.size(28.dp),
                            tint = MiuixTheme.colorScheme.onBackground
                        )
                    }
                },
                actions = actions
            )
        }
    ) { inner ->
        LazyColumn(
            state = lazyListState,
            modifier = Modifier
                .fillMaxSize()
                .layerBackdrop(backdrop)
                .nestedScroll(topAppBarScrollBehavior.nestedScrollConnection),
            contentPadding = PaddingValues(
                top = inner.calculateTopPadding(),
                bottom = inner.calculateBottomPadding() + 24.dp,
                start = inner.calculateStartPadding(layoutDirection),
                end = inner.calculateEndPadding(layoutDirection)
            ),
            overscrollEffect = null,
        ) {
            item(key = "hfHeader") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .onSizeChanged { headerHeightPx = it.height }
                        .padding(horizontal = 20.dp)
                ) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        largeTitle,
                        fontSize = 34.sp,
                        fontWeight = FontWeight.Bold,
                        color = MiuixTheme.colorScheme.onBackground
                    )
                    if (subtitle != null) {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            subtitle,
                            fontSize = 14.sp,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                        )
                    }
                    Spacer(Modifier.height(16.dp))
                }
            }
            content()
        }
    }
}
