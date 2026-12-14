package com.nxc.zooz.data.nativebridge

import kotlin.math.max

object AnsiViewportParser {

    private const val DEFAULT_FG = 0xFFABB2BFL
    private const val DEFAULT_BG = 0x00000000L

    private val standardColors = longArrayOf(
        0xFF1E222AL, // 0 Black
        0xFFE06C75L, // 1 Red
        0xFF98C379L, // 2 Green
        0xFFE5C07BL, // 3 Yellow
        0xFF61AFEFL, // 4 Blue
        0xFFC678DDL, // 5 Magenta
        0xFF56B6C2L, // 6 Cyan
        0xFFABB2BFL, // 7 White
    )

    private val brightColors = longArrayOf(
        0xFF5C6370L, // 8 Bright Black
        0xFFFF6E6EL, // 9 Bright Red
        0xFF25C467L, // 10 Bright Green
        0xFFF0C674L, // 11 Bright Yellow
        0xFF4C9CFFL, // 12 Bright Blue
        0xFFE589FFL, // 13 Bright Magenta
        0xFF4CD4E2L, // 14 Bright Cyan
        0xFFFFFFFFL, // 15 Bright White
    )

    fun parseToViewport(
        rawText: String,
        cols: Int = 80,
        rows: Int = 24,
    ): TerminalViewportState {
        val safeCols = max(10, cols)
        val safeRows = max(4, rows)

        if (rawText.isEmpty()) {
            val emptyRows = List(safeRows) { RowState(emptyList()) }

            return TerminalViewportState(
                cols = safeCols,
                rows = safeRows,
                cursorX = 0,
                cursorY = 0,
                isCursorVisible = false,
                lines = emptyRows,
                scrollbackLinesCount = 0
            )
        }

        val scrollback = mutableListOf<List<CellState>>()
        val mainGrid = Array(safeRows) { Array(safeCols) { CellState() } }
        var altGrid: Array<Array<CellState>>? = null
        var isAltScreen = false

        fun currentGrid(): Array<Array<CellState>> = if (isAltScreen && (altGrid != null)) altGrid!! else mainGrid

        var cursorX = 0
        var cursorY = 0
        var isCursorVisible = true

        var currentFg = DEFAULT_FG
        var currentBg = DEFAULT_BG
        var isBold = false
        var isUnderline = false
        var isInverse = false
        var isDim = false

        fun makeCell(ch: Char): CellState {
            return CellState(
                c = ch,
                fg = currentFg,
                bg = currentBg,
                bold = isBold,
                underline = isUnderline,
                inverse = isInverse,
                dim = isDim
            )
        }

        fun scrollUp() {
            val grid = currentGrid()
            if (!isAltScreen) {
                scrollback.add(grid[0].toList())
                if (scrollback.size > 2000) {
                    scrollback.removeAt(0)
                }
            }
            for (r in 0 until safeRows - 1) {
                grid[r] = grid[r + 1]
            }
            grid[safeRows - 1] = Array(safeCols) { CellState() }
        }

        fun putChar(ch: Char) {
            if (cursorX >= safeCols) {
                cursorX = 0
                cursorY++
                if (cursorY >= safeRows) {
                    scrollUp()
                    cursorY = safeRows - 1
                }
            }
            val grid = currentGrid()
            if (cursorY in 0 until safeRows && cursorX in 0 until safeCols) {
                grid[cursorY][cursorX] = makeCell(ch)
                cursorX++
            }
        }

        var i = 0
        val n = rawText.length

        while (i < n) {
            val ch = rawText[i]

            if (ch == '\u001b') {
                if (i + 1 < n && rawText[i + 1] == '[') {
                    var j = i + 2
                    val isPrivate = (j < n && rawText[j] == '?').also { if (it) j++ }
                    val paramStart = j
                    while (j < n && (rawText[j] in '0'..'9' || rawText[j] == ';')) {
                        j++
                    }
                    if (j < n) {
                        val cmd = rawText[j]
                        val paramStr = rawText.substring(paramStart, j)
                        val params = if (paramStr.isEmpty()) emptyList() else paramStr.split(';').mapNotNull { it.toIntOrNull() }

                        if (isPrivate) {
                            when (cmd) {
                                'h' -> {
                                    if (25 in params) isCursorVisible = true
                                    if (47 in params || 1049 in params) {
                                        if (altGrid == null) {
                                            altGrid = Array(safeRows) { Array(safeCols) { CellState() } }
                                        }
                                        isAltScreen = true
                                    }
                                }
                                'l' -> {
                                    if (25 in params) isCursorVisible = false
                                    if (47 in params || 1049 in params) {
                                        isAltScreen = false
                                    }
                                }
                            }
                        } else {
                            when (cmd) {
                                'm' -> {
                                    val sgrList = params.ifEmpty { listOf(0) }
                                    var pIdx = 0
                                    while (pIdx < sgrList.size) {
                                        when (val code = sgrList[pIdx]) {
                                            0 -> {
                                                currentFg = DEFAULT_FG
                                                currentBg = DEFAULT_BG
                                                isBold = false
                                                isUnderline = false
                                                isInverse = false
                                                isDim = false
                                            }
                                            1 -> isBold = true
                                            2 -> isDim = true
                                            4 -> isUnderline = true
                                            7 -> isInverse = true
                                            22 -> { isBold = false; isDim = false }
                                            24 -> isUnderline = false
                                            27 -> isInverse = false
                                            in 30..37 -> currentFg = standardColors[code - 30]
                                            39 -> currentFg = DEFAULT_FG
                                            in 40..47 -> currentBg = standardColors[code - 40]
                                            49 -> currentBg = DEFAULT_BG
                                            in 90..97 -> currentFg = brightColors[code - 90]
                                            in 100..107 -> currentBg = brightColors[code - 100]
                                            38 -> {
                                                if (pIdx + 1 < sgrList.size && sgrList[pIdx + 1] == 5 && pIdx + 2 < sgrList.size) {
                                                    currentFg = colorFrom256(sgrList[pIdx + 2])
                                                    pIdx += 2
                                                } else if (pIdx + 1 < sgrList.size && sgrList[pIdx + 1] == 2 && pIdx + 4 < sgrList.size) {
                                                    currentFg = argb(sgrList[pIdx + 2], sgrList[pIdx + 3], sgrList[pIdx + 4])
                                                    pIdx += 4
                                                }
                                            }
                                            48 -> {
                                                if (pIdx + 1 < sgrList.size && sgrList[pIdx + 1] == 5 && pIdx + 2 < sgrList.size) {
                                                    currentBg = colorFrom256(sgrList[pIdx + 2])
                                                    pIdx += 2
                                                } else if (pIdx + 1 < sgrList.size && sgrList[pIdx + 1] == 2 && pIdx + 4 < sgrList.size) {
                                                    currentBg = argb(sgrList[pIdx + 2], sgrList[pIdx + 3], sgrList[pIdx + 4])
                                                    pIdx += 4
                                                }
                                            }
                                        }
                                        pIdx++
                                    }
                                }
                                'H', 'f' -> {
                                    val r = (params.getOrNull(0) ?: 1) - 1
                                    val c = (params.getOrNull(1) ?: 1) - 1
                                    cursorY = r.coerceIn(0, safeRows - 1)
                                    cursorX = c.coerceIn(0, safeCols - 1)
                                }
                                'A' -> {
                                    val nVal = (params.getOrNull(0) ?: 1).coerceAtLeast(1)
                                    cursorY = (cursorY - nVal).coerceAtLeast(0)
                                }
                                'B' -> {
                                    val nVal = (params.getOrNull(0) ?: 1).coerceAtLeast(1)
                                    cursorY = (cursorY + nVal).coerceAtMost(safeRows - 1)
                                }
                                'C' -> {
                                    val nVal = (params.getOrNull(0) ?: 1).coerceAtLeast(1)
                                    cursorX = (cursorX + nVal).coerceAtMost(safeCols - 1)
                                }
                                'D' -> {
                                    val nVal = (params.getOrNull(0) ?: 1).coerceAtLeast(1)
                                    cursorX = (cursorX - nVal).coerceAtMost(0)
                                }
                                'G' -> {
                                    val c = (params.getOrNull(0) ?: 1) - 1
                                    cursorX = c.coerceIn(0, safeCols - 1)
                                }
                                'J' -> {
                                    val mode = params.getOrNull(0) ?: 0
                                    val grid = currentGrid()
                                    when (mode) {
                                        0 -> {
                                            for (x in cursorX until safeCols) grid[cursorY][x] = CellState()
                                            for (y in cursorY + 1 until safeRows) grid[y] = Array(safeCols) { CellState() }
                                        }
                                        1 -> {
                                            for (y in 0 until cursorY) grid[y] = Array(safeCols) { CellState() }
                                            for (x in 0..cursorX) grid[cursorY][x] = CellState()
                                        }
                                        2, 3 -> {
                                            for (y in 0 until safeRows) grid[y] = Array(safeCols) { CellState() }
                                            if (mode == 3) scrollback.clear()
                                        }
                                    }
                                }
                                'K' -> {
                                    val mode = params.getOrNull(0) ?: 0
                                    val grid = currentGrid()
                                    if (cursorY in 0 until safeRows) {
                                        when (mode) {
                                            0 -> for (x in cursorX until safeCols) grid[cursorY][x] = CellState()
                                            1 -> for (x in 0..cursorX.coerceAtMost(safeCols - 1)) grid[cursorY][x] = CellState()
                                            2 -> grid[cursorY] = Array(safeCols) { CellState() }
                                        }
                                    }
                                }
                            }
                        }
                        i = j + 1
                        continue
                    }
                } else if (i + 1 < n && rawText[i + 1] == ']') {
                    var j = i + 2
                    while (j < n) {
                        if (rawText[j] == '\u0007') { j++; break }
                        if (rawText[j] == '\u001b' && j + 1 < n && rawText[j + 1] == '\\') { j += 2; break }
                        j++
                    }
                    i = j
                    continue
                } else {
                    i += 2
                    continue
                }
            }

            when (ch) {
                '\r' -> {
                    cursorX = 0
                }
                '\n' -> {
                    cursorY++
                    if (cursorY >= safeRows) {
                        scrollUp()
                        cursorY = safeRows - 1
                    }
                    cursorX = 0
                }
                '\b' -> {
                    if (cursorX > 0) cursorX--
                }
                '\t' -> {
                    val nextTab = (cursorX + 8) and 7.inv()
                    cursorX = nextTab.coerceAtMost(safeCols - 1)
                }
                else -> {
                    if (ch >= ' ' || ch == '\u0000') {
                        putChar(ch)
                    }
                }
            }
            i++
        }

        val activeGrid = currentGrid()
        val maxHistory = 500
        val historyToTake = scrollback.takeLast(maxHistory)
        val lines = mutableListOf<RowState>()
        for (row in historyToTake) {
            lines.add(RowState(cells = row))
        }
        val scrollbackCount = lines.size
        for (rowArray in activeGrid) {
            lines.add(RowState(cells = rowArray.toList()))
        }

        return TerminalViewportState(
            cols = safeCols,
            rows = safeRows,
            cursorX = cursorX.coerceIn(0, safeCols - 1),
            cursorY = cursorY.coerceIn(0, safeCols - 1),
            isCursorVisible = isCursorVisible,
            lines = lines,
            scrollbackLinesCount = scrollbackCount
        )
    }

    private fun colorFrom256(index: Int): Long {
        return when (index) {
            in 0..7 -> standardColors[index]
            in 8..15 -> brightColors[index - 8]
            in 16..231 -> {
                val i = index - 16
                val r = (i / 36) * 51
                val g = ((i % 36) / 6) * 51
                val b = (i % 6) * 51
                argb(r, g, b)
            }
            in 232..255 -> {
                val gray = (index - 232) * 10 + 8
                argb(gray, gray, gray)
            }
            else -> DEFAULT_FG
        }
    }

    private fun argb(r: Int, g: Int, b: Int): Long {
        val a = 0xFF
        return ((a and 0xFF).toLong() shl 24) or
                ((r and 0xFF).toLong() shl 16) or
                ((g and 0xFF).toLong() shl 8) or
                ((b and 0xFF).toLong())
    }
}
