package com.nxc.zooz.terminal.ui.components

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.Density
import com.nxc.zooz.data.nativebridge.TerminalViewportState
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.max

fun Modifier.terminalGestures(
    density: Density,
    viewportStateProducer: () -> TerminalViewportState?,
    cellWidthProducer: () -> Float,
    cellHeightProducer: () -> Float,
    scrollOffsetProducer: () -> Int,
    isSelectingProducer: () -> Boolean,
    onStartSelection: (TerminalPos) -> Unit,
    onClearSelection: () -> Unit,
    onUpdateSelectionEnd: (TerminalPos) -> Unit,
    onDetectUrl: (row: Int, col: Int) -> String?,
    onOpenUrl: (String) -> Unit,
    onRequestFocusAndKeyboard: () -> Unit,
    onZoomFont: (deltaSp: Float) -> Unit,
    onScrollLines: (deltaLines: Int) -> Unit,
    haptic: HapticFeedback
): Modifier = this.pointerInput(Unit) {
    coroutineScope {
        val scope = this
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            val downPosition = down.position
            var isDragged = false
            var dragAccumulatorY = 0f
            var longPressTriggered = false

            val touchSlop = 8f * density.density

            fun currentViewport() = viewportStateProducer()
            fun currentCellWidth() = cellWidthProducer()
            fun currentCellHeight() = cellHeightProducer()
            fun currentIsSelecting() = isSelectingProducer()
            fun currentScrollOffset() = scrollOffsetProducer()

            val vp = currentViewport()
            val cols = vp?.cols ?: 80
            val rows = vp?.rows ?: 24
            val totalLines = vp?.lines?.size ?: 0
            val bottomStart = (totalLines - rows).coerceAtLeast(0)
            val maxScroll = max(vp?.scrollbackLinesCount ?: 0, bottomStart)
            val currentScroll = currentScrollOffset().coerceIn(0, maxScroll)
            val startLineIndex = (bottomStart - currentScroll).coerceAtLeast(0)

            fun posFromOffset(offset: androidx.compose.ui.geometry.Offset): TerminalPos {
                val cellW = currentCellWidth()
                val cellH = currentCellHeight()
                val visualCol = (offset.x / cellW).toInt().coerceIn(0, max(0, cols - 1))
                val visualRow = (offset.y / cellH).toInt().coerceIn(0, max(0, rows - 1))
                return TerminalPos(startLineIndex + visualRow, visualCol)
            }

            val initialIsSelecting = currentIsSelecting()

            val longPressJob = if (!initialIsSelecting) {
                scope.launch {
                    delay(400L)
                    longPressTriggered = true
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    val cell = posFromOffset(downPosition)
                    onStartSelection(cell)
                }
            } else {
                null
            }

            try {
                while (true) {
                    val event = awaitPointerEvent()
                    val pressedPointers = event.changes.filter { !it.isConsumed && it.pressed }
                    if (pressedPointers.isEmpty()) {
                        longPressJob?.cancel()
                        if (!isDragged && !longPressTriggered) {
                            val pos = posFromOffset(downPosition)
                            if (initialIsSelecting) {
                                onUpdateSelectionEnd(pos)
                            } else {
                                val tappedUrl = onDetectUrl(pos.row - startLineIndex, pos.col)
                                if (tappedUrl != null) {
                                    onOpenUrl(tappedUrl)
                                } else {
                                    onRequestFocusAndKeyboard()
                                }
                            }
                        }
                        break
                    }

                    if (pressedPointers.size >= 2) {
                        longPressJob?.cancel()
                        val p1 = pressedPointers[0]
                        val p2 = pressedPointers[1]
                        val prevDist = (p1.previousPosition - p2.previousPosition).getDistance()
                        val currDist = (p1.position - p2.position).getDistance()
                        if (prevDist > 10f && currDist > 10f) {
                            val zoomFactor = currDist / prevDist
                            if (zoomFactor > 1.05f) {
                                onZoomFont(1f)
                                p1.consume()
                                p2.consume()
                            } else if (zoomFactor < 0.95f) {
                                onZoomFont(-1f)
                                p1.consume()
                                p2.consume()
                            }
                        }
                        isDragged = true
                    } else {
                        val change = pressedPointers.first()
                        val moveDelta = change.position - downPosition
                        val distance = moveDelta.getDistance()

                        val selectingNow = currentIsSelecting()
                        if (selectingNow) {
                            if (distance > touchSlop) {
                                isDragged = true
                            }
                            val cell = posFromOffset(change.position)
                            onUpdateSelectionEnd(cell)
                            change.consume()
                        } else {
                            if (!isDragged && distance > touchSlop) {
                                longPressJob?.cancel()
                                isDragged = true
                                dragAccumulatorY = 0f
                            }

                            if (isDragged) {
                                change.consume()
                                if (longPressTriggered) {
                                    val cell = posFromOffset(change.position)
                                    onUpdateSelectionEnd(cell)
                                } else {
                                    val dragAmountY = change.position.y - change.previousPosition.y
                                    dragAccumulatorY += dragAmountY
                                    val scrollThreshold = max(10f, currentCellHeight() * 0.35f)
                                    val steps = (dragAccumulatorY / scrollThreshold).toInt()
                                    if (steps != 0) {
                                        dragAccumulatorY -= steps * scrollThreshold
                                        onScrollLines(steps)
                                    }
                                }
                            }
                        }
                    }
                }
            } finally {
                longPressJob?.cancel()
            }
        }
    }
}
