package com.hyperflowplus.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import top.yukonga.miuix.kmp.blur.Backdrop
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop
import top.yukonga.miuix.kmp.glass.GlassTopAppBar
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.scrollEndHaptic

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
/**
 * 本页内容区正在录制的 backdrop。
 *
 * 顶栏 actions 里的玻璃菜单（HfGlassMenu）/玻璃按钮要采样它，才能是"真模糊"；
 * 不传就退成实色面板。KsuPage 在自己内部 provide，页面里不用手动接。
 */
val LocalPageBackdrop = staticCompositionLocalOf<Backdrop?> { null }

@Composable
fun KsuPage(
    title: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    largeTitle: String = title,
    /** 大标题左侧的标识（例如平台 App 图标），给了就跟着标题排一行 */
    largeTitleLeading: (@Composable () -> Unit)? = null,
    subtitle: String? = null,
    /** 副标题的自定义内容（例如「图标 + 平台名」这种来源标识），给了就替掉纯文字副标题 */
    subtitleContent: (@Composable () -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
    /**
     * 底部常驻操作区。参数是这一页自己的 backdrop —— 拿它去 drawBackdrop，
     * 采样到的才是页面内容，模糊是真的；自己另建一层采样不到任何东西，只会是一片白。
     */
    bottomBar: (@Composable (Backdrop) -> Unit)? = null,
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
    //
    // 必须带 backgroundColor = surface（照 KSU 的 rememberBlurBackdrop）：
    // 不传时底色是 Unspecified，玻璃采样到的是"透明"，于是顶栏看着就是一片白、
    // 完全没有模糊 —— 这就是"很多二级页上边没有模糊效果"的真正原因。
    val backdrop = rememberLayerBackdrop(backgroundColor = MiuixTheme.colorScheme.surface)
    val layoutDirection = LocalLayoutDirection.current

    CompositionLocalProvider(LocalPageBackdrop provides backdrop) {
    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MiuixTheme.colorScheme.surface,
        /* 不再显式传 popupHost = { }：GlassTransformPopup（右上角三个点那种玻璃菜单）
           / OverlayDialog 都要靠 Scaffold 默认的 popup 宿主才能拿到坐标与层级，
           宿主被顶掉时菜单面板会跑到左上角、还被裁成一小块。 */
        contentWindowInsets = WindowInsets.systemBars
            .add(WindowInsets.displayCutout)
            .only(WindowInsetsSides.Horizontal),
        bottomBar = {
            bottomBar?.let { bar ->
                // 底条的窗口 inset 自己补：Scaffold 的 contentWindowInsets 只取了横向，
                // 不给的话按钮会压到手势条上。
                Box(Modifier.navigationBarsPadding()) { bar(backdrop) }
            }
        },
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
                    // 返回键统一走 MiuixBackButton —— 全站一个实现，
                    // 40dp 圆玻璃 + 22dp Light 细箭头（KSU 那个观感）。
                    MiuixBackButton(onClick = onBack)
                },
                actions = actions
            )
        }
    ) { inner ->
        // 照 KSU AboutMiuix 第 144 行：backdrop 挂在包住内容的 Box 上，
        // 而不是挂在 LazyColumn 自己的 modifier 里。挂在 LazyColumn 上时录制范围
        // 被 contentPadding 上内缩，顶栏下面那一条采不到内容，玻璃自然是一片白。
        Box(modifier = Modifier.layerBackdrop(backdrop)) {
            LazyColumn(
                state = lazyListState,
                modifier = Modifier
                    .fillMaxSize()
                    .scrollEndHaptic()
                    .nestedScroll(topAppBarScrollBehavior.nestedScrollConnection),
                contentPadding = PaddingValues(
                    top = inner.calculateTopPadding(),
                    // 有底条时多留一截，最后一条不会被玻璃条挡住
                    bottom = inner.calculateBottomPadding() + if (bottomBar == null) 24.dp else 104.dp,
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
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (largeTitleLeading != null) {
                                largeTitleLeading()
                                Spacer(Modifier.width(10.dp))
                            }
                            Text(
                                largeTitle,
                                fontSize = 34.sp,
                                fontWeight = FontWeight.Bold,
                                color = MiuixTheme.colorScheme.onBackground
                            )
                        }
                        if (subtitleContent != null) {
                            Spacer(Modifier.height(8.dp))
                            subtitleContent()
                        } else if (subtitle != null) {
                            Spacer(Modifier.height(6.dp))
                            Text(
                                subtitle,
                                fontSize = 14.sp,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                            )
                        }
                        Spacer(Modifier.height(18.dp))
                    }
                }
                content()
            }
        }
    }
    }
}
