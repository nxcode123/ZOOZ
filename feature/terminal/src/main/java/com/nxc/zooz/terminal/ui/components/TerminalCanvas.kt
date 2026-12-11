package com.nxc.zooz.terminal.ui.components

import android.graphics.Paint
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import com.nxc.zooz.core.theme.TerminalCursorColor
import com.nxc.zooz.data.nativebridge.CellState
import com.nxc.zooz.data.nativebridge.TerminalViewportState

@Composable
fun TerminalCanvas(
    viewportState: TerminalViewportState?,
    scrollOffsetLines: Int,
    selectionStart: TerminalPos?,
    selectionEnd: TerminalPos?,
    cellWidthPx: Float,
    cellHeightPx: Float,
    baselineOffset: Float,
    textPaint: Paint,
    bgPaint: Paint,
    cursorAlpha: Float,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier.fillMaxSize()) {
        val viewport = viewportState ?: return@Canvas
        val displayRows = viewport.rows
        val displayCols = viewport.cols
        val lines = viewport.lines
        val totalLines = lines.size
        val bottomStart = (totalLines - displayRows).coerceAtLeast(0)
        val maxScroll = kotlin.math.max(viewport.scrollbackLinesCount, bottomStart)
        val currentScroll = scrollOffsetLines.coerceIn(0, maxScroll)
        val startLineIndex = (bottomStart - currentScroll).coerceAtLeast(0)

        for (r in 0 until displayRows) {
            val lineIndex = startLineIndex + r
            if (lineIndex >= totalLines) break
            val rowCells = lines[lineIndex].cells
            val yTop = r * cellHeightPx
            val yBaseline = yTop + baselineOffset

            for (c in 0 until displayCols) {
                val cell = if (c < rowCells.size) rowCells[c] else CellState()
                val xLeft = c * cellWidthPx

                val selected = TerminalSelectionHelper.isCellSelected(lineIndex, c, selectionStart, selectionEnd)
                val fgArgb = if (selected) Color(0xFFFFFFFF).toArgb() else if (cell.inverse) cell.bg.toInt() else cell.fg.toInt()
                val bgArgb = if (selected) Color(0xFF00E5FF).copy(alpha = 0.35f).toArgb() else if (cell.inverse) cell.fg.toInt() else cell.bg.toInt()

                if (bgArgb != 0 && bgArgb != Color.Transparent.toArgb()) {
                    bgPaint.color = bgArgb
                    drawContext.canvas.nativeCanvas.drawRect(
                        xLeft, yTop, xLeft + cellWidthPx, yTop + cellHeightPx, bgPaint
                    )
                }

                if (cell.c != ' ' && cell.c != '\u0000') {
                    textPaint.color = if (fgArgb == 0) Color(0xFFABB2BF).toArgb() else fgArgb
                    textPaint.isFakeBoldText = cell.bold
                    textPaint.isUnderlineText = cell.underline

                    drawContext.canvas.nativeCanvas.drawText(
                        cell.c.toString(),
                        xLeft,
                        yBaseline,
                        textPaint
                    )
                }
            }
        }

        if (viewport.isCursorVisible && currentScroll == 0 && selectionStart == null) {
            val cRow = viewport.cursorY
            val cCol = viewport.cursorX
            if (cRow in 0 until displayRows && cCol in 0 until displayCols) {
                val curX = cCol * cellWidthPx
                val curY = cRow * cellHeightPx
                drawRect(
                    color = TerminalCursorColor.copy(alpha = cursorAlpha * 0.85f),
                    topLeft = Offset(curX, curY),
                    size = Size(cellWidthPx, cellHeightPx)
                )
            }
        }
    }
}
