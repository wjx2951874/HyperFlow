package com.hyperflowplus.ui

// 液态玻璃底栏（自研）—— 1.2.0-beta81
//
// 为什么自己画：官方 GlassNavigationBar 的 GlassStyle 再怎么调，边缘折射都只是
// 官方 shader 里的固定档位，真机上"液态"那一档看不出区别（用户反馈三档全变成
// 同一块柔光板）。这一版不再依赖官方导航栏组件，而是：
//   1) 用 miuix-blur 的 drawBackdrop 采样页面内容（BackdropEffectScope）；
//   2) 自己写一个 AGSL 折射着色器：按圆角矩形 SDF 的距离场做径向位移，
//      三通道分离产生色散，靠外一圈加高光 —— 这就是"液滴"的来源；
//   3) 指示器、图标、角标全部本项目自绘。
//
// 着色器与坐标约定：drawBackdrop 的层会比内容外扩 padding（折射要从外面吸像素），
// 所以层坐标要减去 padding 才是胶囊内坐标；blur 会让层降采样（downscaleFactor），
// 因此所有像素量都要先除以下采样系数，否则几何会跑到层外采到透明黑。

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.Spring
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import top.yukonga.miuix.kmp.basic.Badge
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.blur.Backdrop
import top.yukonga.miuix.kmp.blur.BackdropEffectScope
import top.yukonga.miuix.kmp.blur.blur
import top.yukonga.miuix.kmp.blur.drawBackdrop
import top.yukonga.miuix.kmp.blur.isRuntimeShaderSupported
import top.yukonga.miuix.kmp.blur.runtimeShaderEffect
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 圆角矩形的"透镜"折射着色器。
 *
 * 思路：以胶囊 SDF 的距离场当厚度函数，越靠边折射越强（像水滴边缘把背景吸进来），
 * 位移方向取 SDF 梯度（即指向外侧的法线，取反后向内吸），RGB 三通道用不同倍率的
 * 位移量，形成边缘色散。中段完全不动，所以文字底下的内容不会糊成一团。
 */
private const val LIQUID_LENS_SHADER = """
uniform shader content;

uniform float2 size;      // 层尺寸（已包含 padding，已除以 downscale）
uniform float2 inset;     // padding（已除以 downscale）
uniform float radius;     // 胶囊圆角半径
uniform float band;       // 折射影响带宽
uniform float power;      // 边缘最大位移
uniform float disperse;   // 色散强度
uniform float satur;      // 饱和度
uniform float lift;       // 亮度补偿

float sdRound(float2 p, float2 hs, float r) {
    float2 q = abs(p) - hs + float2(r);
    return length(max(q, float2(0.0))) + min(max(q.x, q.y), 0.0) - r;
}

float2 gradRound(float2 p, float2 hs, float r) {
    float e = 0.75;
    float dx = sdRound(p + float2(e, 0.0), hs, r) - sdRound(p - float2(e, 0.0), hs, r);
    float dy = sdRound(p + float2(0.0, e), hs, r) - sdRound(p - float2(0.0, e), hs, r);
    return float2(dx, dy) / (2.0 * e);
}

half4 main(float2 coord) {
    float2 hs = (size - inset * 2.0) * 0.5;
    float2 p = coord - size * 0.5;          // 层坐标以内容中心为原点
    float sd = sdRound(p, hs, radius);

    // 影响带之外：只做饱和与亮度，不位移
    if (-sd >= band) {
        half4 c = content.eval(coord);
        half l = dot(c.rgb, half3(0.2126, 0.7152, 0.0722));
        c.rgb = mix(half3(l), c.rgb, satur) + lift;
        return c;
    }

    // 0 = 正好在边界，1 = 影响带内沿
    float t = clamp(-sd / band, 0.0, 1.0);
    float bend = 1.0 - sqrt(max(0.0, 1.0 - t * t));   // 边界附近最陡

    float2 n = gradRound(p, hs, radius);
    float nl = length(n);
    if (nl < 0.0001) { n = float2(0.0, 1.0); } else { n = n / nl; }

    float2 shift = -n * bend * power;      // 向内吸
    float2 base = coord + shift;

    // 三通道沿位移方向错开，边缘出现色散
    float2 spread = n * disperse * power;
    half4 col = half4(
        content.eval(base + spread).r,
        content.eval(base).g,
        content.eval(base - spread).b,
        1.0
    );

    half l = dot(col.rgb, half3(0.2126, 0.7152, 0.0722));
    col.rgb = mix(half3(l), col.rgb, satur);

    // 边沿高光：越靠边界越亮，且上缘比下缘亮（光从上方来）
    float rim = smoothstep(0.35, 1.0, bend) * clamp(0.45 - n.y * 0.55, 0.0, 1.0);
    col.rgb += rim * 0.26;
    col.rgb += lift;
    return col;
}
"""

/** 把液体透镜挂到当前 [BackdropEffectScope] 上（尺寸按降采样换算） */
private fun BackdropEffectScope.hfLens(
    radiusPx: Float,
    bandPx: Float,
    powerPx: Float,
    disperse: Float,
    saturation: Float,
    lift: Float,
) {
    if (!isRuntimeShaderSupported()) return
    if (powerPx <= 0f) return
    if (padding < powerPx) padding = powerPx
    val sf = downscaleFactor.coerceAtLeast(1f)
    runtimeShaderEffect(
        key = "hf_liquid_lens",
        shaderString = LIQUID_LENS_SHADER,
        uniformShaderName = "content",
    ) {
        setFloatUniform("size", size.width / sf, size.height / sf)
        setFloatUniform("inset", padding / sf, padding / sf)
        setFloatUniform("radius", radiusPx / sf)
        setFloatUniform("band", bandPx / sf)
        setFloatUniform("power", powerPx / sf)
        setFloatUniform("disperse", disperse)
        setFloatUniform("satur", saturation)
        setFloatUniform("lift", lift)
    }
}

/**
 * 液态玻璃底栏。自绘胶囊 + 自研折射，[backdrop] 为 null 时退回不透明的胶囊底。
 */
@Composable
fun LiquidGlassBar(
    selectedTabIndex: Int,
    onTabSelected: (Int) -> Unit,
    items: List<Pair<ImageVector, String>>,
    backdrop: Backdrop?,
    navBottom: Dp,
    badgeIndex: Int? = null,
) {
    if (items.isEmpty()) return
    val dark = MiuixTheme.colorScheme.surface.luminance() < 0.5f
    val onBar = MiuixTheme.colorScheme.onBackground
    val selectedColor = MiuixTheme.colorScheme.primary
    val unselectedColor = onBar.copy(alpha = if (dark) 0.70f else 0.58f)
    val barHeight = 62.dp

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
                .height(barHeight)
        ) {
            val itemWidth = maxWidth / items.size
            val shape = RoundedCornerShape(percent = 50)
            val density = LocalDensity.current
            val heightPx = with(density) { barHeight.toPx() }
            val radiusPx = heightPx / 2f
            val bandPx = with(density) { 22.dp.toPx() }
            val powerPx = with(density) { 13.dp.toPx() }
            val tint = if (dark) Color.White.copy(alpha = 0.055f) else Color.White.copy(alpha = 0.10f)

            val glassModifier = if (backdrop != null) {
                Modifier.drawBackdrop(
                    backdrop = backdrop,
                    shape = { shape },
                    effects = {
                        blur(with(density) { 16.dp.toPx() })
                        hfLens(
                            radiusPx = radiusPx,
                            bandPx = bandPx,
                            powerPx = powerPx,
                            disperse = 0.055f,
                            saturation = 1.30f,
                            lift = if (dark) 0.015f else 0.025f,
                        )
                    },
                    onDrawSurface = { drawRect(tint) },
                    onDrawFront = {
                        // 顶部亮、底部弱的环形描边，给胶囊一个"玻璃壳"的边界
                        val pad = powerPx
                        drawRoundRect(
                            brush = Brush.linearGradient(
                                colors = listOf(
                                    Color.White.copy(alpha = if (dark) 0.42f else 0.62f),
                                    Color.White.copy(alpha = 0.06f),
                                    Color.White.copy(alpha = if (dark) 0.22f else 0.30f),
                                ),
                                start = Offset(size.width * 0.12f, pad),
                                end = Offset(size.width * 0.88f, size.height - pad),
                            ),
                            topLeft = Offset(pad, pad),
                            size = Size(size.width - pad * 2f, size.height - pad * 2f),
                            cornerRadius = CornerRadius((size.height - pad * 2f) / 2f),
                            style = Stroke(width = 1.dp.toPx()),
                        )
                    },
                )
            } else {
                Modifier
                    .clip(shape)
                    .background(MiuixTheme.colorScheme.surface.copy(alpha = 0.94f))
            }

            Box(Modifier.fillMaxSize().then(glassModifier)) {
                // 选中指示器：一颗独立的小玻璃，跟着选中项滑过去
                val indicatorWidth = itemWidth * 0.58f
                val targetX = itemWidth * selectedTabIndex + (itemWidth - indicatorWidth) / 2f
                val indicatorX by animateDpAsState(
                    targetValue = targetX,
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioNoBouncy,
                        stiffness = Spring.StiffnessMediumLow,
                    ),
                    label = "liquidIndicator",
                )
                Box(
                    Modifier
                        .align(Alignment.CenterStart)
                        .offset(x = indicatorX)
                        .width(indicatorWidth)
                        .height(44.dp)
                        .clip(RoundedCornerShape(percent = 50))
                        .background(
                            if (dark) Color.White.copy(alpha = 0.13f) else Color.White.copy(alpha = 0.62f)
                        )
                )

                Row(Modifier.fillMaxSize()) {
                    items.forEachIndexed { i, entry ->
                        LiquidNavItem(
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
private fun RowScope.LiquidNavItem(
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
