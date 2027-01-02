package com.hyperflowplus.ui

// 液态玻璃底栏 —— 1.2.0-beta82
//
// 玻璃效果全部由 Kyant0/AndroidLiquidGlass 的 Backdrop 库绘制（Apache-2.0）：
//   vibrancy() 提纯背景、blur() 模糊、lens() 做圆角矩形折射（带色散），
//   指示器再叠 innerShadow() 做出"液滴浮在胶囊上"的层次。
// 本文件只负责底栏本身的排版、选中态动画与点击区域，不含任何自写着色器。

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.shadow.InnerShadow
import top.yukonga.miuix.kmp.basic.Badge
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 液态玻璃底栏：胶囊本体做折射，选中项是一颗独立的玻璃滴。
 *
 * @param backdrop 由 MainActivity 录制的页面层（[com.kyant.backdrop.backdrops.LayerBackdrop]）；
 *   null 时退回不透明胶囊，不影响可用性。
 */
@Composable
fun LiquidBottomBar(
    selectedTabIndex: Int,
    onTabSelected: (Int) -> Unit,
    items: List<Pair<ImageVector, String>>,
    backdrop: Backdrop?,
    navBottom: Dp,
    badgeIndex: Int? = null,
    // true = 液态玻璃（强折射 + 色散 + 玻璃滴指示器）
    // false = 悬浮（模糊为主、轻微透镜，指示器为薄玻璃片）
    liquid: Boolean = true,
) {
    if (items.isEmpty()) return
    val dark = MiuixTheme.colorScheme.surface.luminance() < 0.5f
    val onBar = MiuixTheme.colorScheme.onBackground
    val selectedColor = MiuixTheme.colorScheme.primary
    val unselectedColor = onBar.copy(alpha = if (dark) 0.70f else 0.58f)
    val capsule = RoundedCornerShape(percent = 50)
    val density = LocalDensity.current

    val blurPx = with(density) { (if (liquid) 8.dp else 16.dp).toPx() }
    val lensHeight = with(density) { (if (liquid) 24.dp else 9.dp).toPx() }
    val lensAmount = with(density) { (if (liquid) 24.dp else 7.dp).toPx() }
    val dotLensHeight = with(density) { 10.dp.toPx() }
    val dotLensAmount = with(density) { 12.dp.toPx() }
    // 容器色垫底（对应历史上那套的 containerColor 0.4）：让玻璃在纯白页面上也有厚度，
    // 又不像纯白 tint 那样把采样画面压平
    val surfaceTint = MiuixTheme.colorScheme.surfaceContainer.copy(alpha = if (dark) 0.34f else 0.42f)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = if (navBottom != 0.dp) 8.dp + navBottom else 26.dp),
        contentAlignment = Alignment.Center,
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .padding(horizontal = 24.dp)
                .widthIn(max = 400.dp)
                .fillMaxWidth()
                .height(64.dp)
        ) {
            val tabWidth = maxWidth / items.size
            val shellModifier = if (backdrop != null) {
                Modifier.drawBackdrop(
                    backdrop = backdrop,
                    shape = { capsule },
                    effects = {
                        vibrancy()
                        blur(blurPx)
                        lens(
                            refractionHeight = lensHeight,
                            refractionAmount = lensAmount,
                            depthEffect = liquid,
                            chromaticAberration = liquid,
                        )
                    },
                    // 库自带的高光（bloom 描边）显式开启：白底上全靠它把玻璃的边勾出来
                    highlight = { Highlight.Default },
                    onDrawSurface = { drawRect(surfaceTint) },
                )
            } else {
                Modifier
                    .clip(capsule)
                    .background(MiuixTheme.colorScheme.surface.copy(alpha = 0.94f))
            }

            Box(Modifier.fillMaxSize().then(shellModifier)) {
                // 选中指示器：跟着选中项滑动的玻璃滴
                val dotWidth = tabWidth * 0.58f
                val targetX = tabWidth * selectedTabIndex + (tabWidth - dotWidth) / 2f
                val dotX by animateDpAsState(
                    targetValue = targetX,
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioNoBouncy,
                        stiffness = Spring.StiffnessMediumLow,
                    ),
                    label = "liquidDot",
                )
                val dotShape = RoundedCornerShape(percent = 50)
                val dotSurface = if (dark) Color.White.copy(alpha = 0.12f) else Color.White.copy(alpha = 0.42f)
                val dotModifier = if (backdrop != null) {
                    Modifier.drawBackdrop(
                        backdrop = backdrop,
                        shape = { dotShape },
                        effects = {
                            if (liquid) {
                                lens(
                                    refractionHeight = dotLensHeight,
                                    refractionAmount = dotLensAmount,
                                    chromaticAberration = true,
                                )
                            } else {
                                blur(with(density) { 6.dp.toPx() })
                            }
                        },
                        highlight = { Highlight.Default },
                        innerShadow = {
                            InnerShadow(
                                radius = 8.dp,
                                alpha = if (dark) 0.32f else 0.18f,
                            )
                        },
                        onDrawSurface = { drawRect(dotSurface) },
                    )
                } else {
                    Modifier
                        .clip(dotShape)
                        .background(dotSurface)
                }
                Box(
                    Modifier
                        .align(Alignment.CenterStart)
                        .offset(x = dotX)
                        .width(dotWidth)
                        .height(46.dp)
                        .then(dotModifier)
                )

                Row(Modifier.fillMaxSize()) {
                    items.forEachIndexed { i, entry ->
                        LiquidTab(
                            icon = entry.first,
                            label = entry.second,
                            selected = i == selectedTabIndex,
                            selectedColor = selectedColor,
                            unselectedColor = unselectedColor,
                            showBadge = badgeIndex == i,
                            onClick = { onTabSelected(i) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RowScope.LiquidTab(
    icon: ImageVector,
    label: String,
    selected: Boolean,
    selectedColor: Color,
    unselectedColor: Color,
    showBadge: Boolean,
    onClick: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val color = if (selected) selectedColor else unselectedColor
    Column(
        modifier = Modifier
            .weight(1f)
            .fillMaxHeight()
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClick,
            ),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box {
            Icon(
                icon,
                contentDescription = label,
                tint = color,
                modifier = Modifier.size(21.dp),
            )
            if (showBadge) {
                Box(Modifier.align(Alignment.TopEnd).offset(x = 6.dp, y = (-4).dp)) {
                    Badge()
                }
            }
        }
        Spacer(Modifier.height(3.dp))
        Text(
            label,
            style = MiuixTheme.textStyles.footnote1,
            color = color,
            maxLines = 1,
        )
    }
}
