package com.nxc.zooz.editor.highlighting

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import com.nxc.zooz.editor.model.TokenSpan
import com.nxc.zooz.editor.theme.EditorThemeTokens

object SpanMapper {
    fun mapTokensToAnnotatedString(
        lineText: String,
        tokens: List<TokenSpan>,
        tokensTheme: EditorThemeTokens
    ): AnnotatedString {
        val builder = AnnotatedString.Builder(lineText)
        for (token in tokens) {
            if (token.startCol >= lineText.length) continue
            val end = minOf(token.endCol, lineText.length)
            if (token.startCol >= end) continue

            val color = when (token.tokenType) {
                1 -> tokensTheme.keyword
                2 -> tokensTheme.string
                3 -> tokensTheme.comment
                4 -> tokensTheme.number
                5 -> tokensTheme.type
                6 -> tokensTheme.function
                7 -> tokensTheme.operator
                else -> tokensTheme.plain
            }
            builder.addStyle(SpanStyle(color = color), token.startCol, end)
        }
        return builder.toAnnotatedString()
    }
}
