package com.nxc.zooz.data.nativebridge

import androidx.annotation.Keep
import org.json.JSONObject

data class SessionStartConfig(
    val sessionId: String,
    val executable: String,
    val argv: List<String>,
    val envp: Map<String, String>,
    val workingDir: String,
    val initialCols: Int = 80,
    val initialRows: Int = 24
)

data class SessionSpawnResult(
    val pid: Int,
    val isSuccess: Boolean,
    val errorMessage: String? = null
)

data class TerminalSize(
    val cols: Int,
    val rows: Int
)

@Keep
data class CellState(
    val c: Char = ' ',
    val fg: Long = 0xFFCCCCCCL,
    val bg: Long = 0x00000000L,
    val bold: Boolean = false,
    val underline: Boolean = false,
    val inverse: Boolean = false,
    val dim: Boolean = false
)

@Keep
data class RowState(
    val cells: List<CellState> = emptyList()
)

@Keep
data class TerminalViewportState(
    val cols: Int = 80,
    val rows: Int = 24,
    val cursorX: Int = 0,
    val cursorY: Int = 0,
    val isCursorVisible: Boolean = true,
    val lines: List<RowState> = emptyList(),
    val scrollbackLinesCount: Int = 0
) {
    companion object {
        fun fromJson(jsonStr: String): TerminalViewportState {
            val root = JSONObject(jsonStr)
            val cols = root.optInt("cols", 80)
            val rows = root.optInt("rows", 24)
            val cursorX = root.optInt("cursor_x", 0)
            val cursorY = root.optInt("cursor_y", 0)
            val cursorVisible = root.optBoolean("cursor_visible", true)
            val scrollbackLinesCount = root.optInt("scrollback_lines_count", 0)

            val linesArray = root.optJSONArray("lines")
            val lines = mutableListOf<RowState>()

            if (linesArray != null) {
                for (i in 0 until linesArray.length()) {
                    val rowObj = linesArray.optJSONObject(i) ?: continue
                    val cellsArray = rowObj.optJSONArray("cells")
                    val cells = mutableListOf<CellState>()
                    if (cellsArray != null) {
                        for (j in 0 until cellsArray.length()) {
                            val cellObj = cellsArray.optJSONObject(j) ?: continue
                            val cStr = cellObj.optString("c", " ")
                            val charVal = if (cStr.isNotEmpty()) cStr[0] else ' '
                            val fg = cellObj.optLong("fg", 0xFFCCCCCCL)
                            val bg = cellObj.optLong("bg", 0x00000000L)
                            val bold = cellObj.optBoolean("bold", false)
                            val underline = cellObj.optBoolean("underline", false)
                            val inverse = cellObj.optBoolean("inverse", false)
                            val dim = cellObj.optBoolean("dim", false)

                            cells.add(
                                CellState(
                                    c = charVal,
                                    fg = fg,
                                    bg = bg,
                                    bold = bold,
                                    underline = underline,
                                    inverse = inverse,
                                    dim = dim
                                )
                            )
                        }
                    }
                    lines.add(RowState(cells))
                }
            }

            return TerminalViewportState(
                cols = cols,
                rows = rows,
                cursorX = cursorX,
                cursorY = cursorY,
                isCursorVisible = cursorVisible,
                lines = lines,
                scrollbackLinesCount = scrollbackLinesCount
            )
        }
    }
}

sealed interface NativeSessionEvent {
    data class ViewportUpdated(
        val sessionId: String,
        val viewportState: TerminalViewportState
    ) : NativeSessionEvent

    data class SessionClosed(
        val sessionId: String,
        val exitCode: Int
    ) : NativeSessionEvent

    data class DiagnosticLog(
        val level: String,
        val tag: String,
        val message: String
    ) : NativeSessionEvent
}
