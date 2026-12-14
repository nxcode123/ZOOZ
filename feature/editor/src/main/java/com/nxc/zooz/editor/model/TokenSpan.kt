package com.nxc.zooz.editor.model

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
