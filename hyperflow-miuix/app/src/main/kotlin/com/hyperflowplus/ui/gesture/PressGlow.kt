package com.hyperflowplus.ui.gesture

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.core.spring
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * 按压光斑：手指按住胶囊时，在落点处亮起一团跟随手指的光，松开淡出。
 *
 * 用径向渐变叠加绘制（[Brush.radialGradient] + [BlendMode.Plus] 加色混合），
 * 中心最亮、边缘自然衰减到透明；整块再压一层极淡的白做整体提亮。
 * 位置由弹簧平滑追手指，[weight] 负责光斑随按压进度的明暗与半径变化。
 */
class PressGlow(
    private val scope: CoroutineScope,
    private val anchor: (size: Size, finger: Offset) -> Offset = { _, finger -> finger },
) {
    private val glowAmount = Animatable(0f, 0.001f)
    private val finger = Animatable(
        Offset.Zero,
        Offset.VectorConverter,
        Offset.VisibilityThreshold,
    )

    private var origin = Offset.Zero

    /** 光斑相对按下点的位移，供外部做少量偏移校正。 */
    val offset: Offset get() = finger.value - origin

    val modifier: Modifier = Modifier.drawWithContent {
        val weight = glowAmount.value
        if (weight > 0f) {
            drawRect(Color.White.copy(alpha = 0.06f * weight), blendMode = BlendMode.Plus)

            val center = anchor(size, finger.value)
            val reach = size.minDimension * 1.2f
            drawCircle(
                brush = Brush.radialGradient(
                    0.0f to Color.White.copy(alpha = 0.14f * weight),
                    0.45f to Color.White.copy(alpha = 0.07f * weight),
                    1.0f to Color.Transparent,
                    center = center,
                    radius = reach,
                ),
                radius = reach,
                center = center,
                blendMode = BlendMode.Plus,
            )
        }
        drawContent()
    }

    val gestureModifier: Modifier = Modifier.pointerInput(scope) {
        navDragGestures(
            onDown = { down ->
                origin = down.position
                scope.launch {
                    launch { glowAmount.animateTo(1f, spring(0.5f, 300f, 0.001f)) }
                    launch { finger.snapTo(origin) }
                }
            },
            onMove = { change, _ ->
                scope.launch { finger.snapTo(change.position) }
            },
            onUp = {
                scope.launch {
                    launch {
                        glowAmount.animateTo(
                            0f,
                            spring(0.5f, 300f, 0.001f),
                        )
                    }
                    launch {
                        finger.animateTo(
                            origin,
                            spring(0.5f, 300f, Offset.VisibilityThreshold),
                        )
                    }
                }
            },
            onCancel = {
                scope.launch {
                    launch { glowAmount.animateTo(0f, spring(0.5f, 300f, 0.001f)) }
                    launch {
                        finger.animateTo(
                            origin,
                            spring(0.5f, 300f, Offset.VisibilityThreshold),
                        )
                    }
                }
            },
        )
    }
}
