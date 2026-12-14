package com.nxc.zooz.data.nativebridge

import androidx.annotation.Keep

@Keep
@Suppress("unused")
class NativeEditorBridge {
    init {
        NativeBridgeLoader.ensureLoaded()
    }

    val isNativeReady: Boolean get() = NativeBridgeLoader.isNativeReady

    data class EditResult(
        val success: Boolean,
        val newCursorOffset: Int
    )

    data class TokenSpan(
        val line: Int,
        val startCol: Int,
        val endCol: Int,
        val tokenType: Int
    )

    data class SearchMatch(
        val line: Int,
        val startCol: Int,
        val endCol: Int
    )

    data class BracketMatch(
        val found: Boolean,
        val startLine: Int,
        val startCol: Int,
        val endLine: Int,
        val endCol: Int
    )

    external fun nativeCreateEmptyBuffer(): Long
    external fun nativeOpenFile(path: String): Long
    external fun nativeSaveFile(bufferId: Long, path: String): Boolean
    external fun nativeCloseBuffer(bufferId: Long)
    external fun nativeGetLineCount(bufferId: Long): Int
    external fun nativeGetLines(bufferId: Long, startLine: Int, count: Int): Array<String>
    external fun nativeApplyEdit(bufferId: Long, startUtf16: Int, endUtf16: Int, newText: String): Boolean
    external fun nativeUndo(bufferId: Long): IntArray?
    external fun nativeRedo(bufferId: Long): IntArray?
    external fun nativeTokenizeLines(bufferId: Long, langId: String, startLine: Int, count: Int): IntArray?
    external fun nativeSearch(bufferId: Long, query: String, caseSensitive: Boolean): IntArray?
    external fun nativeSuggestWords(bufferId: Long, prefix: String, limit: Int): Array<String>?
    external fun nativeMatchBracket(bufferId: Long, utf16Offset: Int): IntArray?

    fun createEmptyBuffer(): Long = nativeCreateEmptyBuffer()

    fun openFile(path: String): Long = nativeOpenFile(path)

    fun saveFile(bufferId: Long, path: String): Boolean = nativeSaveFile(bufferId, path)

    fun closeBuffer(bufferId: Long) = nativeCloseBuffer(bufferId)

    fun getLineCount(bufferId: Long): Int = nativeGetLineCount(bufferId)

    fun getLines(bufferId: Long, startLine: Int, count: Int): List<String> {
        val arr = nativeGetLines(bufferId, startLine, count)
        return arr?.toList() ?: emptyList()
    }

    fun applyEdit(bufferId: Long, startUtf16: Int, endUtf16: Int, newText: String): Boolean {
        return nativeApplyEdit(bufferId, startUtf16, endUtf16, newText)
    }

    fun undo(bufferId: Long): EditResult {
        val res = nativeUndo(bufferId)
        if (res == null || res.size < 2 || res[0] == 0) {
            return EditResult(false, 0)
        }
        return EditResult(true, res[1])
    }

    fun redo(bufferId: Long): EditResult {
        val res = nativeRedo(bufferId)
        if (res == null || res.size < 2 || res[0] == 0) {
            return EditResult(false, 0)
        }
        return EditResult(true, res[1])
    }

    fun tokenizeLines(bufferId: Long, langId: String, startLine: Int, count: Int): List<TokenSpan> {
        val raw = nativeTokenizeLines(bufferId, langId, startLine, count) ?: return emptyList()
        val list = mutableListOf<TokenSpan>()
        var i = 0
        while (i + 3 < raw.size) {
            list.add(TokenSpan(raw[i], raw[i+1], raw[i+2], raw[i+3]))
            i += 4
        }
        return list
    }

    fun search(bufferId: Long, query: String, caseSensitive: Boolean): List<SearchMatch> {
        val raw = nativeSearch(bufferId, query, caseSensitive) ?: return emptyList()
        val list = mutableListOf<SearchMatch>()
        var i = 0
        while (i + 2 < raw.size) {
            list.add(SearchMatch(raw[i], raw[i+1], raw[i+2]))
            i += 3
        }
        return list
    }

    fun suggestWords(bufferId: Long, prefix: String, limit: Int): List<String> {
        val arr = nativeSuggestWords(bufferId, prefix, limit)
        return arr?.toList() ?: emptyList()
    }

    fun matchBracket(bufferId: Long, utf16Offset: Int): BracketMatch {
        val raw = nativeMatchBracket(bufferId, utf16Offset)
        if (raw == null || raw.isEmpty() || raw[0] == 0 || raw.size < 5) {
            return BracketMatch(false, 0, 0, 0, 0)
        }
        return BracketMatch(true, raw[1], raw[2], raw[3], raw[4])
    }
}
