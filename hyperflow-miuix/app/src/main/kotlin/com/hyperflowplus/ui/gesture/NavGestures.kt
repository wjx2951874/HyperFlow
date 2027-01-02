package com.hyperflowplus.ui.gesture

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.positionChange

/**
 * 底栏胶囊的拖拽识别：按下 → 横向跟随 → 抬起 / 取消。
 *
 * 按下取 Initial pass 的原始 down，避免被外层滚动、翻页手势先消费掉；
 * 位移只累加 positionChange 增量，松手时不给终点位置；
 * 多指按下时把跟踪目标切换到仍然按住的那一根，全部抬起才算本次手势结束。
 */
suspend fun PointerInputScope.navDragGestures(
    onDown: (PointerInputChange) -> Unit = {},
    onMove: (PointerInputChange, Offset) -> Unit,
    onUp: (PointerInputChange) -> Unit = {},
    onCancel: () -> Unit = {},
) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        onDown(down)

        var tracking: Long = down.id.value
        while (true) {
            val event = awaitPointerEvent()
            val change = event.changes.firstOrNull { it.id.value == tracking }
            if (change == null) {
                onCancel()
                return@awaitEachGesture
            }
            if (change.changedToUpIgnoreConsumed()) {
                val other = event.changes.firstOrNull { it.pressed }
                if (other == null) {
                    onUp(change)
                    return@awaitEachGesture
                }
                tracking = other.id.value
                continue
            }
            val delta = change.positionChange()
            if (delta != Offset.Zero) onMove(change, delta)
        }
    }
}
