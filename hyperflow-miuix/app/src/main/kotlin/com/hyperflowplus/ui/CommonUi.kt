package com.hyperflowplus.ui

import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectTapGestures
import top.yukonga.miuix.kmp.glass.glassPopupAnchorContent
import top.yukonga.miuix.kmp.glass.GlassTopAppBarDefaults
import top.yukonga.miuix.kmp.glass.GlassTransformPopup
import androidx.compose.foundation.layout.heightIn
import top.yukonga.miuix.kmp.material.GlassShadows
import top.yukonga.miuix.kmp.material.GlassShape
import top.yukonga.miuix.kmp.glass.glassPanel
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.geometry.Offset
import androidx.compose.foundation.layout.width
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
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
import top.yukonga.miuix.kmp.icon.extended.ChevronBackward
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
    /* 1.2.0-beta15：照 KernelSU 的 GlassMenuButton 重写（原来是 OverlayDialog 居中抽屉）。
     * 要点：
     *  1) 面板用官方 [GlassTransformPopup]，它会把按钮本身"覆盖"成面板的一部分，
     *     再从按钮位置展开 —— 就是 KSU 右上角电源键那个观感；
     *  2) 面板渲染在 [HfGlassMenuHost] 提供的整页层里（不是按钮的局部 Box），
     *     所以不会被裁成一个小点；
     *  3) 采样 LocalGlassBackdrop → 真实模糊玻璃，而不是一块实色。 */
    val anchor = rememberGlassPopupAnchor()
    val menu = rememberHfGlassMenuState()
    val effectiveBackdrop = backdrop ?: LocalGlassBackdrop.current

    HfGlassMenuLayer(menu) {
        GlassTransformPopup(
            show = menu.isOpen,
            onDismissRequest = menu::dismiss,
            anchor = anchor,
            backdrop = effectiveBackdrop,
            anchorContent = {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    modifier = Modifier.size(22.dp),
                    tint = tint
                )
            },
        ) {
            entries.forEach { entry ->
                if (!entry.enabled) {
                    Text(
                        text = entry.text,
                        style = MiuixTheme.textStyles.footnote1,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary.copy(alpha = 0.7f),
                        modifier = Modifier.padding(start = 14.dp, top = 10.dp, bottom = 4.dp)
                    )
                } else {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 44.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable {
                                menu.dismiss()
                                entry.onClick?.invoke()
                            }
                            .padding(horizontal = 14.dp),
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

    GlassIconButton(
        onClick = { if (menu.isOpen) menu.dismiss() else menu.open() },
        modifier = Modifier.glassPopupAnchor(
            anchor = anchor,
            cornerRadius = GlassTopAppBarDefaults.ButtonSize / 2,
            floating = true
        ),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            modifier = Modifier
                .size(22.dp)
                .glassPopupAnchorContent(anchor),
            tint = tint
        )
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
 * 贴着小气泡 / 列表行冒出的小操作菜单（小米短信那种）。
 *
 * 为什么不用 Popup、也不用 HyperDialog：
 *  - Popup 在长按场景实测崩（详情页），OverlayDialog 放在 LazyColumn 的 item 里拿不到宿主，
 *    表现就是"长按没反应"。这里改成**页面内自绘覆盖层**：一个 fillMaxSize 的 Box，
 *    用 offset 把卡片摆到触发位置，点击空白关闭，不涉及任何窗口宿主。
 *  - 尺寸固定成窄卡片（196dp / 行高 44dp），不是整屏大卡 —— 用户明确说"长按的话它是那种大的，
 *    不是我想要的那种"。
 *
 * @param anchor 触发元素在窗口中的矩形（气泡用 boundsInWindow，行用 boundsInWindow）
 * 调用处要把它放在页面根的 Box 里（LazyColumn 之后），才会盖在列表上。
 */
@Composable
fun HfBubbleMenu(
    show: Boolean,
    anchor: Rect?,
    onDismiss: () -> Unit,
    entries: List<DropdownItem>,
) {
    if (!show || anchor == null || anchor == Rect.Zero) return

    val density = LocalDensity.current
    val cfg = LocalConfiguration.current
    val menuW = 196.dp
    val rowH = 44.dp
    val padV = 6.dp
    val gapPx = with(density) { 8.dp.toPx() }
    val edgePx = with(density) { 10.dp.toPx() }
    val menuWpx = with(density) { menuW.toPx() }
    val menuHpx = with(density) { (rowH * entries.size + padV * 2).toPx() }
    val screenWpx = with(density) { cfg.screenWidthDp.dp.toPx() }
    val screenHpx = with(density) { cfg.screenHeightDp.dp.toPx() }

    var base by remember { mutableStateOf(Offset.Zero) }

    Box(
        Modifier
            .fillMaxSize()
            .onGloballyPositioned { base = it.positionInWindow() }
    ) {
        // 点空白关闭，不加遮罩（系统短信长按也没有变暗整个页面）
        Box(
            Modifier
                .fillMaxSize()
                .pointerInput(Unit) { detectTapGestures { onDismiss() } }
        )
        val xPx = anchor.left
            .coerceIn(edgePx, (screenWpx - menuWpx - edgePx).coerceAtLeast(edgePx))
        val yDown = anchor.bottom + gapPx
        val yUp = anchor.top - menuHpx - gapPx
        val yPx = if (yDown + menuHpx <= screenHpx - edgePx) yDown else yUp.coerceAtLeast(edgePx)

        Column(
            modifier = Modifier
                .offset { IntOffset((xPx - base.x).toInt(), (yPx - base.y).toInt()) }
                .width(menuW)
                // beta22：不用 glassPanel —— 这条自绘玻璃在真机上闪退（环境检测页、两处长按一起崩）。
                // 退回浅色浮层 + 细描边，观感对齐系统短信长按菜单，稳定优先。
                .clip(RoundedCornerShape(20.dp))
                .background(MiuixTheme.colorScheme.surface.copy(alpha = 0.97f))
                .border(
                    width = 0.5.dp,
                    color = MiuixTheme.colorScheme.onSurface.copy(alpha = 0.08f),
                    shape = RoundedCornerShape(20.dp)
                )
                .padding(vertical = padV)
        ) {
            entries.forEach { entry ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(rowH)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(enabled = entry.enabled) {
                            onDismiss()
                            entry.onClick?.invoke()
                        }
                        .padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = entry.text,
                        style = MiuixTheme.textStyles.body1,
                        color = when {
                            !entry.enabled -> MiuixTheme.colorScheme.onSurfaceVariantSummary
                            entry.selected -> MiuixTheme.colorScheme.primary
                            else -> MiuixTheme.colorScheme.onSurface
                        },
                        maxLines = 1
                    )
                }
            }
        }
    }
}

/**
 * 紧贴气泡弹出的操作菜单（1.2.0-beta9）—— 对齐 MIUI 原生短信"长按气泡在消息旁边弹出"。
 *
 * 之前用 [HyperDialog]（OverlayDialog）承载，虽然稳，但它是整块底部/居中抽屉，
 * 和原生"浮在这条消息旁边"不是一回事。这里改用 Compose [Popup]：
 *  - 坐标取自气泡自身的 `boundsInRoot()`，不做任何行锚点绑定，
 *    LazyColumn 回收行也不会持到失效锚点（这是之前长按闪退的根因）；
 *  - 气泡下方空间不够时自动翻到气泡上方，水平方向夹在屏内；
 *  - 卡片是主题 surface + 圆角 + 阴影，点外部任意处关闭。
 *
 * @param anchorRect 长按那一刻气泡在根容器里的矩形（px）
 */
@Composable
fun HfAnchoredMenu(
    show: Boolean,
    anchorRect: Rect?,
    onDismissRequest: () -> Unit,
    entries: List<DropdownItem>,
) {
    if (!show || anchorRect == null || anchorRect == Rect.Zero) return
    val density = LocalDensity.current
    val cfg = LocalConfiguration.current
    val screenW = cfg.screenWidthDp.dp
    val screenH = cfg.screenHeightDp.dp

    val menuW = 188.dp
    val rowH = 46.dp
    val padV = 6.dp
    val menuH = rowH * entries.size + padV * 2
    val gap = 8.dp

    val topPx = anchorRect.bottom + with(density) { gap.toPx() }
    val bottomPx = anchorRect.top - with(density) { (menuH + gap).toPx() }
    val menuHpx = with(density) { menuH.toPx() }
    val screenHpx = with(density) { screenH.toPx() }

    // 下方放得下就贴气泡下沿，否则翻到气泡上方
    val y = if (topPx + menuHpx <= screenHpx) topPx else bottomPx
    // 水平贴着气泡左边缘，再夹进屏幕安全区
    val marginPx = with(density) { 8.dp.toPx() }
    val menuWpx = with(density) { menuW.toPx() }
    val screenWpx = with(density) { screenW.toPx() }
    val x = anchorRect.left.coerceIn(marginPx, (screenWpx - menuWpx - marginPx).coerceAtLeast(marginPx))

    /* Popup 的 offset 是相对「调用处父布局」而不是屏幕。这里用一层覆盖当前父容器的
     * Box 记录自身在窗口中的原点，再把窗口坐标换算成相对位移，避免状态栏/顶栏高度带来的偏移。 */
    var origin by remember { mutableStateOf(Offset.Zero) }
    Box(Modifier.onGloballyPositioned { origin = it.positionInWindow() }) {
    Popup(
        offset = IntOffset((x - origin.x).toInt(), (y - origin.y).toInt()),
        onDismissRequest = onDismissRequest,
        properties = PopupProperties(focusable = true)
    ) {
        /* 1.2.0-beta14：卡片改官方 glassPanel 采样页面 backdrop ——
         * 之前是 surface 实色填充，深色主题下就是一块纯黑，既没有模糊也和背景分不开。
         * backdrop 为 null（未提供）时自动走 fallback：裁圆角 + 半透明 surface。 */
        val shape = RoundedCornerShape(20.dp)
        Column(
            modifier = Modifier
                .width(menuW)
                .glassPanel(
                    backdrop = LocalGlassBackdrop.current,
                    shape = GlassShape(20.dp),
                    shadow = GlassShadows.Regular,
                    fallback = Modifier
                        .clip(shape)
                        .background(MiuixTheme.colorScheme.surface.copy(alpha = 0.92f))
                )
                .padding(vertical = padV)
        ) {
            entries.forEach { entry ->
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(rowH)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable {
                            onDismissRequest()
                            entry.onClick?.invoke()
                        }
                        .padding(horizontal = 16.dp),
                    contentAlignment = Alignment.CenterStart
                ) {
                    Text(
                        text = entry.text,
                        style = MiuixTheme.textStyles.body1,
                        color = MiuixTheme.colorScheme.onSurface
                    )
                }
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
    /* 不要显式传 backdrop：GlassTopAppBar 会用 LocalGlassHeaderContext 下发材质与 backdrop，
     * GlassIconButton 默认 inheritTopBarMaterial = true 就能拿到真实模糊。
     * 之前传 LocalGlassBackdrop.current 反而覆盖掉继承值——而顶栏不在内容区的
     * LocalGlassBackdrop provider 作用域内，取到的永远是 null → 圆底是实心的、没有模糊。 */
    GlassIconButton(
        onClick = onClick,
        modifier = modifier,
        surfaceAlpha = 0.85f,
    ) {
        /* KSU 二级页同款图标：ChevronBackward 尖角箭头 28dp，套在 40dp 圆形玻璃底里 */
        Icon(
            imageVector = MiuixIcons.ChevronBackward,
            contentDescription = "返回",
            modifier = Modifier.size(28.dp)
        )
    }
}
