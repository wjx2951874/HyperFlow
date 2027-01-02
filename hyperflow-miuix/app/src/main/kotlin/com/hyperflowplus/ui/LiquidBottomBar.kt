package com.hyperflowplus.ui

// 液态玻璃底栏 —— 1.2.0-beta86
//
// 走 miuix 自己的 backdrop 链路（和历史那版能出效果的是同一条）：
//   miuix 的 drawBackdrop + 项目内 liquid/ 的 vibrancy() / lens()
//   liquid/ 那几个文件源自 Kyant0/AndroidLiquidGlass（Apache-2.0），
//   是适配到 miuix BackdropEffectScope 的版本，不依赖已删除的旧高光 API。
// 高光与描边在本文件自己画，不再依赖第三方库。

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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.drawscope.Stroke
import com.hyperflowplus.ui.liquid.lens
import com.hyperflowplus.ui.liquid.vibrancy
import top.yukonga.miuix.kmp.blur.Backdrop
import top.yukonga.miuix.kmp.blur.blur
import top.yukonga.miuix.kmp.blur.drawBackdrop
import top.yukonga.miuix.kmp.basic.Badge
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 液态玻璃底栏：胶囊本体做折射，选中项是一颗独立的玻璃滴。
 *
 * @param backdrop 由 MainActivity 录制的页面层（miuix LayerBackdrop）；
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

    // 严格取历史那版（c5846c5 之前）的数值：
    // 液态 = vibrancy + blur 4dp + lens 24/24（无色散）+ 容器色 0.40 + 高光 0.75 + 投影 10dp
    // 悬浮 = 只做 blur 25dp（不加透镜）+ 容器色 0.65
    val blurPx = with(density) { (if (liquid) 4.dp else 25.dp).toPx() }
    val lensHeight = with(density) { (if (liquid) 24.dp else 0.dp).toPx() }
    val lensAmount = with(density) { (if (liquid) 24.dp else 0.dp).toPx() }
    // 诊断版：液态档【不垫容器色】（0f），只留折射/模糊/高光。
    // 若玻璃管线在跑，胶囊里上下文会被明显模糊+边缘放大；若看不到任何变化，
    // 说明采样为空（backdrop 没录到内容），那就不是参数问题了。
    val surfaceAlpha = if (liquid) 0f else 0.65f
    val dotLensHeight = with(density) { 10.dp.toPx() }
    val dotLensAmount = with(density) { 14.dp.toPx() }
    val containerColor = MiuixTheme.colorScheme.surfaceContainer
    val dotSurface = if (dark) Color.White.copy(alpha = 0.10f) else Color.Black.copy(alpha = 0.10f)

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
                        blur(blurPx, blurPx)
                        if (liquid) {
                            lens(
                                refractionHeight = lensHeight,
                                refractionAmount = lensAmount,
                            )
                        }
                    },
                    onDrawSurface = {
                        drawRect(containerColor.copy(alpha = surfaceAlpha))
                    },
                    // 自己画边缘高光：上新下暗各一道，白底上就靠它把玻璃的边勾出来
                    onDrawFront = {
                        // 亮边：上沿一道实白 + 下沿一道暗边，白底上就靠这一圈把玻璃"勾"出来
                        val r = size.height / 2f
                        drawRoundRect(
                            brush = Brush.verticalGradient(
                                0f to Color.White.copy(alpha = 0.75f),
                                0.5f to Color.White.copy(alpha = 0.12f),
                                1f to Color.Black.copy(alpha = if (dark) 0.30f else 0.12f),
                            ),
                            cornerRadius = CornerRadius(r, r),
                            style = Stroke(width = 1.5.dp.toPx()),
                        )
                    },
                )
            } else {
                Modifier
                    .clip(capsule)
                    .background(MiuixTheme.colorScheme.surface.copy(alpha = 0.94f))
            }

            Box(
                Modifier
                    .fillMaxSize()
                    // 投影是白底上"这条是浮起来的玻璃"的唯一依据（历史那版也是 10dp 投影）
                    .dropShadow(
                        shape = capsule,
                        shadow = Shadow(
                            radius = 10.dp,
                            color = Color.Black,
                            alpha = if (dark) 0.40f else 0.20f,
                        ),
                    )
                    .then(shellModifier)
            ) {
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
                val dotModifier = if (backdrop != null) {
                    Modifier.drawBackdrop(
                        backdrop = backdrop,
                        shape = { dotShape },
                        effects = {
                            if (liquid) {
                                lens(
                                    refractionHeight = dotLensHeight,
                                    refractionAmount = dotLensAmount,
                                    chromaticAberration = 0.5f,
                                )
                            } else {
                                blur(with(density) { 6.dp.toPx() }, with(density) { 6.dp.toPx() })
                            }
                        },
                        onDrawSurface = { drawRect(dotSurface) },
                        onDrawFront = {
                            val r = size.height / 2f
                            drawRoundRect(
                                brush = Brush.verticalGradient(
                                    0f to Color.White.copy(alpha = 0.22f),
                                    1f to Color.Black.copy(alpha = 0.10f),
                                ),
                                cornerRadius = CornerRadius(r, r),
                                style = Stroke(width = 1.dp.toPx()),
                            )
                        },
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
