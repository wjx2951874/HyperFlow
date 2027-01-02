package com.hyperflowplus.ui.gesture

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.MutatorMutex
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.unit.IntSize
import kotlin.math.abs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.android.awaitFrame
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * 底栏胶囊的拖拽状态：一条连续的位置值 + 一组按压/形变派生量。
 *
 * 位置值 useValue 是连续的 Float 索引（0.35 表示停在第 0、1 个 tab 之间），
 * 拖动时按增量跟随，松手由弹簧吸附到整数格；按压进度 pressProgress 单独
 * 走一条弹簧，用来驱动胶囊放大、涟漪亮度、折射强度这些"按下才出现"的层次；
 * velocity 记录横向速度，指示器靠它做拖动方向的拉伸。
 *
 * 三条动画各自独立，靠 [MutatorMutex] 串行化"点按跳转"与"手动拖动"，
 * 避免两套动画同时改同一个值。
 */
class NavDragState(
    private val scope: CoroutineScope,
    startValue: Float,
    private val range: ClosedRange<Float>,
    private val idleScale: Float,
    private val pressedScale: Float,
    private val hitTest: (Offset) -> Boolean = { true },
    private val onStart: NavDragState.(Offset) -> Unit = {},
    private val onStop: NavDragState.() -> Unit = {},
    private val onCancel: NavDragState.() -> Unit = onStop,
    private val onMove: NavDragState.(IntSize, Offset) -> Unit = { _, _ -> },
) {
    private val gate = MutatorMutex()

    private val useValue = Animatable(startValue, 0.001f)
    private val speed = Animatable(0f, 5f)
    private val pressAmount = Animatable(0f, 0.001f)
    private val scaleH = Animatable(idleScale, 0.001f)
    private val scaleV = Animatable(idleScale, 0.001f)

    private val useValueSpec = spring(1f, 1000f, 0.001f)
    private val speedSpec = spring(0.5f, 300f, 0.01f)
    private val pressSpec = spring(1f, 1000f, 0.001f)
    private val scaleHSpec = spring(0.6f, 250f, 0.001f)
    private val scaleVSpec = spring(0.7f, 250f, 0.001f)

    private val samples = VelocityTracker()

    val value: Float get() = useValue.value
    val settledTarget: Float get() = useValue.targetValue
    val pressProgress: Float get() = pressAmount.value
    val scaleX: Float get() = scaleH.value
    val scaleY: Float get() = scaleV.value
    val velocity: Float get() = speed.value

    val modifier: Modifier = Modifier.pointerInput(this) {
        navDragGestures(
            onDown = { down ->
                onStart(down.position)
                hold()
            },
            onMove = { change, delta ->
                val now = change.position
                val before = change.previousPosition
                if (hitTest(now) && hitTest(before)) onMove(size, delta)
            },
            onUp = {
                onStop()
                letGo()
            },
            onCancel = {
                onCancel()
                letGo()
            },
        )
    }

    /** 按下：进度与放大同时压下去。 */
    fun hold() {
        samples.resetTracking()
        scope.launch {
            launch { pressAmount.animateTo(1f, pressSpec) }
            launch { scaleH.animateTo(pressedScale, scaleHSpec) }
            launch { scaleV.animateTo(pressedScale, scaleVSpec) }
        }
    }

    /** 松手：先等位置动画收尾，再让按压层回落，避免看得出来两层不同步。 */
    fun letGo() {
        scope.launch {
            awaitFrame()
            val gap = (range.endInclusive - range.start) * 0.025f
            if (useValue.value != useValue.targetValue) {
                snapshotFlow { useValue.value }
                    .filter { abs(it - useValue.targetValue) < gap }
                    .first()
            }
            launch { pressAmount.animateTo(0f, pressSpec) }
            launch { scaleH.animateTo(idleScale, scaleHSpec) }
            launch { scaleV.animateTo(idleScale, scaleVSpec) }
        }
    }

    /** 拖动跟随：直接改目标值，不打断正在跑的弹簧。 */
    fun follow(value: Float) {
        val clamped = value.coerceIn(range)
        scope.launch {
            launch {
                useValue.animateTo(clamped, useValueSpec) { trackSpeed(this.value) }
            }
        }
    }

    /** 点按或外部选中变化：走一次完整的按下—落位—松手。 */
    fun glideTo(value: Float) {
        scope.launch {
            gate.mutate {
                hold()
                launch { useValue.animateTo(value.coerceIn(range), useValueSpec) }
                if (speed.value != 0f) launch { speed.animateTo(0f, speedSpec) }
                letGo()
            }
        }
    }

    private fun trackSpeed(animatedValue: Float) {
        samples.addPosition(System.currentTimeMillis(), Offset(animatedValue, 0f))
        val span = range.endInclusive - range.start
        val v = if (span == 0f) 0f else samples.calculateVelocity().x / span
        scope.launch { speed.animateTo(v, speedSpec) }
    }
}
