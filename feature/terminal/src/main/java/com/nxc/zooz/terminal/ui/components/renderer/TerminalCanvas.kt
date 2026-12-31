package com.nxc.zooz.terminal.ui.components.renderer

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import com.nxc.zooz.core.theme.TerminalCursorColor
import com.nxc.zooz.data.nativebridge.CellState
import com.nxc.zooz.data.nativebridge.TerminalViewportState
import com.nxc.zooz.terminal.ui.components.input.TerminalPos
import com.nxc.zooz.terminal.ui.components.input.TerminalSelectionHelper

private val MONO_NORMAL: Typeface = Typeface.MONOSPACE
private val MONO_BOLD: Typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)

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
    val textBuffer = remember { CharArray(512) }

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

        val canvas = drawContext.canvas.nativeCanvas
        val defaultBgArgb = Color(0xFF07090D).toArgb()

        for (r in 0 until displayRows) {
            val lineIndex = startLineIndex + r
            if (lineIndex >= totalLines) break
            val rowCells = lines[lineIndex].cells
            val yTop = r * cellHeightPx
            val yBaseline = yTop + baselineOffset

            // 1. Batch Background Runs
            var c = 0
            while (c < displayCols) {
                val cell = if (c < rowCells.size) rowCells[c] else CellState()
                val selected = TerminalSelectionHelper.isCellSelected(lineIndex, c, selectionStart, selectionEnd)
                val bgArgb = if (selected) Color(0xFF00E5FF).copy(alpha = 0.35f).toArgb() else if (cell.inverse) cell.fg.toInt() else cell.bg.toInt()

                if (bgArgb != 0 && bgArgb != Color.Transparent.toArgb() && bgArgb != defaultBgArgb) {
                    var runEnd = c
                    while (runEnd + 1 < displayCols) {
                        val nextCell = if ((runEnd + 1) < rowCells.size) rowCells[runEnd + 1] else CellState()
                        val nextSelected = TerminalSelectionHelper.isCellSelected(lineIndex, runEnd + 1, selectionStart, selectionEnd)
                        val nextBgArgb = if (nextSelected) Color(0xFF00E5FF).copy(alpha = 0.35f).toArgb() else if (nextCell.inverse) nextCell.fg.toInt() else nextCell.bg.toInt()
                        if (nextBgArgb == bgArgb) {
                            runEnd++
                        } else {
                            break
                        }
                    }
                    bgPaint.color = bgArgb
                    canvas.drawRect(
                        c * cellWidthPx,
                        yTop,
                        (runEnd + 1) * cellWidthPx,
                        yTop + cellHeightPx,
                        bgPaint
                    )
                    c = runEnd + 1
                } else {
                    c++
                }
            }

            // 2. Text Rendering with Run-Length Allocation-Free Canvas Drawing
            c = 0
            while (c < displayCols) {
                val cell = if (c < rowCells.size) rowCells[c] else CellState()
                val ch = cell.c
                if (ch == ' ' || ch == '\u0000') {
                    c++
                    continue
                }

                val isWide = isWideChar(ch)
                val selected = TerminalSelectionHelper.isCellSelected(lineIndex, c, selectionStart, selectionEnd)
                val rawFg = if (selected) Color(0xFFFFFFFF).toArgb() else if (cell.inverse) cell.bg.toInt() else cell.fg.toInt()
                val fgArgb = if (rawFg == 0) Color(0xFFABB2BF).toArgb() else rawFg
                val bold = cell.bold
                val underline = cell.underline

                if (isWide) {
                    textPaint.color = fgArgb
                    textPaint.typeface = if (bold) MONO_BOLD else MONO_NORMAL
                    textPaint.isUnderlineText = underline

                    textBuffer[0] = ch
                    canvas.drawText(
                        textBuffer,
                        0,
                        1,
                        c * cellWidthPx,
                        yBaseline,
                        textPaint
                    )
                    c += 2
                } else {
                    val runStart = c
                    var bufLen = 0
                    textBuffer[bufLen++] = ch
                    var runEnd = c

                    while (runEnd + 1 < displayCols && bufLen < textBuffer.size) {
                        val nextCell = if ((runEnd + 1) < rowCells.size) rowCells[runEnd + 1] else CellState()
                        val nextCh = nextCell.c
                        if (nextCh == ' ' || nextCh == '\u0000' || isWideChar(nextCh)) break

                        val nextSelected = TerminalSelectionHelper.isCellSelected(lineIndex, runEnd + 1, selectionStart, selectionEnd)
                        val nextRawFg = if (nextSelected) Color(0xFFFFFFFF).toArgb() else if (nextCell.inverse) nextCell.bg.toInt() else nextCell.fg.toInt()
                        val nextFgArgb = if (nextRawFg == 0) Color(0xFFABB2BF).toArgb() else nextRawFg
                        val nextBold = nextCell.bold
                        val nextUnderline = nextCell.underline

                        if (nextFgArgb == fgArgb && nextBold == bold && nextUnderline == underline) {
                            runEnd++
                            textBuffer[bufLen++] = nextCh
                        } else {
                            break
                        }
                    }

                    textPaint.color = fgArgb
                    textPaint.typeface = if (bold) MONO_BOLD else MONO_NORMAL
                    textPaint.isUnderlineText = underline

                    canvas.drawText(
                        textBuffer,
                        0,
                        bufLen,
                        runStart * cellWidthPx,
                        yBaseline,
                        textPaint
                    )

                    c = runEnd + 1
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

private fun isWideChar(c: Char): Boolean {
    val code = c.code
    return (code in 0x1100..0x11FF) ||
           (code in 0x2E80..0xA4CF && code != 0x303F) ||
           (code in 0xAC00..0xD7A3) ||
           (code in 0xF900..0xFAFF) ||
           (code in 0xFF01..0xFF60) ||
           (code in 0xFFE0..0xFFE6) ||
           (code in 0x20000..0x2FA1F) ||
           (code in 0x1F300..0x1FAFF)
}
