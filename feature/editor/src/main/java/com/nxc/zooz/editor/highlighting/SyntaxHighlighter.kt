package com.nxc.zooz.editor.highlighting

import com.nxc.zooz.editor.model.TokenSpan
import com.nxc.zooz.editor.theme.EditorThemeTokens

class SyntaxHighlighter(val themeTokens: EditorThemeTokens) {
    fun highlight(lineText: String, tokens: List<TokenSpan>) =
        SpanMapper.mapTokensToAnnotatedString(lineText, tokens, themeTokens)
}
