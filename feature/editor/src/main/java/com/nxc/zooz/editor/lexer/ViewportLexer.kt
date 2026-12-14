package com.nxc.zooz.editor.lexer

import com.nxc.zooz.editor.bridge.RustEditorBridge
import com.nxc.zooz.editor.model.TokenSpan

class ViewportLexer {
    private val cache = mutableMapOf<Int, List<TokenSpan>>()

    fun invalidate() {
        cache.clear()
    }

    fun tokenizeLines(bufferId: Long, langId: String, startLine: Int, count: Int): List<TokenSpan> {
        return RustEditorBridge.tokenizeLines(bufferId, langId, startLine, count)
    }
}
