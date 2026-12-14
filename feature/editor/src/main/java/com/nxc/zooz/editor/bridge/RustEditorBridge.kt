package com.nxc.zooz.editor.bridge

import com.nxc.zooz.core.logging.ZoozLogger
import com.nxc.zooz.data.nativebridge.NativeEditorBridge
import com.nxc.zooz.editor.model.BracketMatch as ModelBracketMatch
import com.nxc.zooz.editor.model.SearchMatch as ModelSearchMatch
import com.nxc.zooz.editor.model.TokenSpan as ModelTokenSpan

object RustEditorBridge {
    private const val TAG = "RustEditorBridge"
    private val bridge = NativeEditorBridge()

    fun createEmptyBuffer(): Long {
        return try {
            bridge.createEmptyBuffer()
        } catch (t: Throwable) {
            ZoozLogger.e(TAG, "createEmptyBuffer failed: ${t.message}", t)
            throw t
        }
    }

    fun openFile(path: String): Long {
        if (path.isBlank()) {
            throw IllegalArgumentException("Path file tidak boleh kosong")
        }
        return try {
            bridge.openFile(path)
        } catch (t: Throwable) {
            ZoozLogger.e(TAG, "openFile failed for $path: ${t.message}", t)
            throw t
        }
    }

    fun saveFile(bufferId: Long, path: String): Boolean {
        if (bufferId < 0 || path.isBlank()) return false
        return try {
            bridge.saveFile(bufferId, path)
        } catch (t: Throwable) {
            ZoozLogger.e(TAG, "saveFile failed: ${t.message}", t)
            throw t
        }
    }

    fun closeBuffer(bufferId: Long) {
        if (bufferId < 0) return
        try {
            bridge.closeBuffer(bufferId)
        } catch (t: Throwable) {
            ZoozLogger.e(TAG, "closeBuffer failed: ${t.message}", t)
        }
    }

    fun getLineCount(bufferId: Long): Int {
        if (bufferId < 0) return 0
        return try {
            bridge.getLineCount(bufferId).coerceAtLeast(0)
        } catch (t: Throwable) {
            ZoozLogger.e(TAG, "getLineCount failed: ${t.message}", t)
            throw t
        }
    }

    fun getLines(bufferId: Long, startLine: Int, count: Int): List<String> {
        val safeStart = startLine.coerceAtLeast(0)
        val safeCount = count.coerceAtLeast(0)
        if (bufferId < 0 || safeCount <= 0) return emptyList()
        return try {
            bridge.getLines(bufferId, safeStart, safeCount)
        } catch (t: Throwable) {
            ZoozLogger.e(TAG, "getLines failed: ${t.message}", t)
            throw t
        }
    }

    fun applyEdit(bufferId: Long, startUtf16: Int, endUtf16: Int, newText: String): Boolean {
        if (bufferId < 0) return false
        return try {
            bridge.applyEdit(bufferId, startUtf16, endUtf16, newText)
        } catch (t: Throwable) {
            ZoozLogger.e(TAG, "applyEdit failed: ${t.message}", t)
            throw t
        }
    }

    fun undo(bufferId: Long): com.nxc.zooz.editor.model.EditorEditResult {
        if (bufferId < 0) return com.nxc.zooz.editor.model.EditorEditResult(false, 0)
        return try {
            val res = bridge.undo(bufferId)
            com.nxc.zooz.editor.model.EditorEditResult(res.success, res.newCursorOffset)
        } catch (t: Throwable) {
            ZoozLogger.e(TAG, "undo failed: ${t.message}", t)
            com.nxc.zooz.editor.model.EditorEditResult(false, 0)
        }
    }

    fun redo(bufferId: Long): com.nxc.zooz.editor.model.EditorEditResult {
        if (bufferId < 0) return com.nxc.zooz.editor.model.EditorEditResult(false, 0)
        return try {
            val res = bridge.redo(bufferId)
            com.nxc.zooz.editor.model.EditorEditResult(res.success, res.newCursorOffset)
        } catch (t: Throwable) {
            ZoozLogger.e(TAG, "redo failed: ${t.message}", t)
            com.nxc.zooz.editor.model.EditorEditResult(false, 0)
        }
    }

    fun tokenizeLines(bufferId: Long, langId: String, startLine: Int, count: Int): List<ModelTokenSpan> {
        val safeStart = startLine.coerceAtLeast(0)
        val safeCount = count.coerceAtLeast(0)
        if (bufferId < 0 || safeCount <= 0) return emptyList()
        return try {
            bridge.tokenizeLines(bufferId, langId, safeStart, safeCount).map { span ->
                ModelTokenSpan(span.line, span.startCol, span.endCol, span.tokenType)
            }
        } catch (t: Throwable) {
            ZoozLogger.e(TAG, "tokenizeLines failed: ${t.message}", t)
            throw t
        }
    }

    fun search(bufferId: Long, query: String, caseSensitive: Boolean): List<ModelSearchMatch> {
        if (bufferId < 0 || query.isEmpty()) return emptyList()
        return try {
            bridge.search(bufferId, query, caseSensitive).map { match ->
                ModelSearchMatch(match.line, match.startCol, match.endCol)
            }
        } catch (t: Throwable) {
            ZoozLogger.e(TAG, "search failed: ${t.message}", t)
            emptyList()
        }
    }

    fun suggestWords(bufferId: Long, prefix: String, limit: Int): List<String> {
        if (bufferId < 0) return emptyList()
        return try {
            bridge.suggestWords(bufferId, prefix, limit)
        } catch (t: Throwable) {
            ZoozLogger.e(TAG, "suggestWords failed: ${t.message}", t)
            emptyList()
        }
    }

    fun matchBracket(bufferId: Long, utf16Offset: Int): ModelBracketMatch {
        if (bufferId < 0) return ModelBracketMatch(false, 0, 0, 0, 0)
        return try {
            val bm = bridge.matchBracket(bufferId, utf16Offset)
            ModelBracketMatch(bm.found, bm.startLine, bm.startCol, bm.endLine, bm.endCol)
        } catch (t: Throwable) {
            ZoozLogger.e(TAG, "matchBracket failed: ${t.message}", t)
            ModelBracketMatch(false, 0, 0, 0, 0)
        }
    }
}
