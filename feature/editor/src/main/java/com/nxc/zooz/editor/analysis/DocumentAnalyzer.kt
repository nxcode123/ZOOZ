package com.nxc.zooz.editor.analysis

import com.nxc.zooz.editor.bridge.RustEditorBridge
import com.nxc.zooz.editor.model.BracketMatch
import com.nxc.zooz.editor.model.SearchMatch

class DocumentAnalyzer(val bufferId: Long) {
    fun search(query: String, caseSensitive: Boolean): List<SearchMatch> =
        RustEditorBridge.search(bufferId, query, caseSensitive)

    fun suggestWords(prefix: String, limit: Int = 10): List<String> =
        RustEditorBridge.suggestWords(bufferId, prefix, limit)

    fun matchBracket(utf16Offset: Int): BracketMatch =
        RustEditorBridge.matchBracket(bufferId, utf16Offset)
}
