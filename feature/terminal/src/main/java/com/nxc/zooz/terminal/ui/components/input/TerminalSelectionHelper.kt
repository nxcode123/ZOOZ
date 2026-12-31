package com.nxc.zooz.terminal.ui.components.input

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.nxc.zooz.core.theme.TerminalCursorColor
import com.nxc.zooz.data.nativebridge.TerminalViewportState
import kotlin.math.max

data class TerminalPos(val row: Int, val col: Int) : Comparable<TerminalPos> {
    override fun compareTo(other: TerminalPos): Int {
        if (row != other.row) return row.compareTo(other.row)
        return col.compareTo(other.col)
    }
}

object TerminalSelectionHelper {
    fun isCellSelected(row: Int, col: Int, start: TerminalPos?, end: TerminalPos?): Boolean {
        if (start == null || end == null) return false
        val from = if (start <= end) start else end
        val to = if (start <= end) end else start

        if (row < from.row || row > to.row) return false
        if (from.row == to.row) {
            return col in from.col..to.col
        }
        if (row == from.row) return col >= from.col
        if (row == to.row) return col <= to.col
        return true
    }

    fun extractTextFromSelection(
        vp: TerminalViewportState?,
        start: TerminalPos?,
        end: TerminalPos?
    ): String {
        if (vp == null || start == null || end == null) return ""
        val lines = vp.lines
        if (lines.isEmpty()) return ""

        val from = if (start <= end) start else end
        val to = if (start <= end) end else start

        val clampedFromRow = from.row.coerceIn(0, lines.lastIndex)
        val clampedToRow = to.row.coerceIn(0, lines.lastIndex)

        val sb = StringBuilder()
        for (r in clampedFromRow..clampedToRow) {
            val cells = lines[r].cells
            if (cells.isEmpty()) continue
            val maxCol = max(0, cells.size - 1)
            val colStart = if (r == clampedFromRow) from.col.coerceIn(0, maxCol) else 0
            val colEnd = if (r == clampedToRow) to.col.coerceIn(0, maxCol) else maxCol

            if (colStart <= colEnd && colStart < cells.size) {
                val endIdx = (colEnd + 1).coerceAtMost(cells.size)
                val lineChars = cells.subList(colStart, endIdx)
                    .map { if (it.c == '\u0000') ' ' else it.c }
                    .joinToString("")

                sb.append(lineChars.trimEnd())
                if (r < clampedToRow) {
                    sb.append("\n")
                }
            }
        }
        return sb.toString()
    }
}

@Composable
fun TerminalSelectionToolbar(
    visible: Boolean,
    onCopy: () -> Unit,
    onPaste: () -> Unit,
    onSelectAll: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    AnimatedVisibility(
        visible = visible,
        enter = slideInVertically(initialOffsetY = { -it }) + fadeIn(),
        exit = slideOutVertically(targetOffsetY = { -it }) + fadeOut(),
        modifier = modifier.zIndex(10f)
    ) {
        Card(
            colors = CardDefaults.cardColors(containerColor = Color(0xFF161C26)),
            shape = RoundedCornerShape(24.dp),
            elevation = CardDefaults.cardElevation(defaultElevation = 8.dp),
            modifier = Modifier.padding(top = 12.dp)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(onClick = onCopy) {
                    Icon(
                        imageVector = Icons.Default.ContentCopy,
                        contentDescription = null,
                        tint = TerminalCursorColor,
                        modifier = Modifier.size(16.dp).padding(end = 4.dp)
                    )
                    Text("Salin", color = Color.White, fontSize = 13.sp)
                }

                TextButton(onClick = onPaste) {
                    Icon(
                        imageVector = Icons.Default.ContentPaste,
                        contentDescription = null,
                        tint = TerminalCursorColor,
                        modifier = Modifier.size(16.dp).padding(end = 4.dp)
                    )
                    Text("Tempel", color = Color.White, fontSize = 13.sp)
                }

                TextButton(onClick = onSelectAll) {
                    Icon(
                        imageVector = Icons.Default.SelectAll,
                        contentDescription = null,
                        tint = TerminalCursorColor,
                        modifier = Modifier.size(16.dp).padding(end = 4.dp)
                    )
                    Text("Semua", color = Color.White, fontSize = 13.sp)
                }

                IconButton(
                    onClick = onClose,
                    modifier = Modifier.size(40.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Batal",
                        tint = Color.White.copy(alpha = 0.85f),
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }
}
