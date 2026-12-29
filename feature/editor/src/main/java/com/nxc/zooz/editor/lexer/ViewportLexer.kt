package com.nxc.zooz.editor.lexer

import android.content.Context
import com.nxc.zooz.editor.bridge.RustEditorBridge
import com.nxc.zooz.editor.model.TokenSpan
import com.nxc.zooz.editor.plugin.vsix.GrammarRuleModel
import com.nxc.zooz.editor.plugin.vsix.VsixGrammarImporter

class ViewportLexer(private val context: Context? = null) {
    private val cache = mutableMapOf<Int, List<TokenSpan>>()

    fun invalidate() {
        cache.clear()
    }

    fun tokenizeLines(bufferId: Long, langId: String, startLine: Int, count: Int): List<TokenSpan> {
        val nativeSpans = RustEditorBridge.tokenizeLines(bufferId, langId, startLine, count)
        if (nativeSpans.isNotEmpty() || context == null) {
            return nativeSpans
        }

        val grammar = VsixGrammarImporter.loadGrammar(context, langId) ?: return nativeSpans

        val lines = RustEditorBridge.getLines(bufferId, startLine, count)
        val spans = mutableListOf<TokenSpan>()
        for ((idx, lineText) in lines.withIndex()) {
            val lineNum = startLine + idx
            spans.addAll(tokenizeLineWithGrammar(lineNum, lineText, grammar))
        }
        return spans
    }

    private fun tokenizeLineWithGrammar(line: Int, lineText: String, grammar: GrammarRuleModel): List<TokenSpan> {
        val spans = mutableListOf<TokenSpan>()
        val commentPrefix = grammar.lineCommentPrefix
        if (commentPrefix != null && lineText.trimStart().startsWith(commentPrefix)) {
            val startCol = lineText.indexOf(commentPrefix)
            if (startCol >= 0) {
                spans.add(TokenSpan(line, startCol, lineText.length, 3)) // 3 = comment
                return spans
            }
        }

        val length = lineText.length
        var i = 0
        while (i < length) {
            val ch = lineText[i]
            if (ch == '"' || ch == '\'' || ch == '`') {
                val quote = ch
                val startCol = i
                i++
                while (i < length && lineText[i] != quote) {
                    i++
                }
                if (i < length) i++
                spans.add(TokenSpan(line, startCol, i, 2)) // 2 = string
                continue
            }

            if (ch.isDigit()) {
                val startCol = i
                while (i < length && (lineText[i].isDigit() || lineText[i] == '.')) {
                    i++
                }
                spans.add(TokenSpan(line, startCol, i, 4)) // 4 = number
                continue
            }

            if (ch.isLetterOrDigit() || ch == '_') {
                val startCol = i
                while (i < length && (lineText[i].isLetterOrDigit() || lineText[i] == '_')) {
                    i++
                }
                val word = lineText.substring(startCol, i)
                if (grammar.keywords.contains(word)) {
                    spans.add(TokenSpan(line, startCol, i, 1)) // 1 = keyword
                }
                continue
            }

            i++
        }
        return spans
    }
}
