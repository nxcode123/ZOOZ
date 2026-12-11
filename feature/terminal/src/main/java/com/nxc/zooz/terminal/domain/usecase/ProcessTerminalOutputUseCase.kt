package com.nxc.zooz.terminal.domain.usecase

import com.nxc.zooz.data.nativebridge.TerminalViewportState

class ProcessTerminalOutputUseCase {

    fun formatViewportToText(viewportState: TerminalViewportState?): String? {
        if (viewportState == null || viewportState.lines.isEmpty()) return null
        val sb = StringBuilder()
        for (line in viewportState.lines) {
            val lineText = line.cells.map { it.c }.joinToString("").trimEnd()
            if (lineText.isNotEmpty()) {
                sb.append(lineText).append("\n")
            }
        }
        val text = sb.toString()
        return if (text.isBlank()) null else text
    }

    fun formatViewportToExportLogs(viewportState: TerminalViewportState?): String? {
        if (viewportState == null || viewportState.lines.isEmpty()) return null
        val sb = StringBuilder()
        for (line in viewportState.lines) {
            val lineText = line.cells.map { it.c }.joinToString("").trimEnd()
            sb.append(lineText).append("\n")
        }
        return sb.toString()
    }

    fun countSearchMatches(viewportState: TerminalViewportState?, query: String): Int {
        if (query.isBlank() || viewportState == null) return 0
        var matches = 0
        for (line in viewportState.lines) {
            val lineText = line.cells.map { it.c }.joinToString("")
            if (lineText.contains(query, ignoreCase = true)) {
                matches++
            }
        }
        return matches
    }

    fun formatDiagnosticPrefix(level: String, tag: String, message: String): String {
        val prefix = when (level.uppercase()) {
            "ERROR" -> "[ERROR]"
            "WARN" -> "[WARN]"
            else -> "[INFO]"
        }
        return "$prefix [$tag] $message"
    }
}
