package com.nxc.zooz.editor.theme

import androidx.compose.ui.graphics.Color

data class EditorThemeTokens(
    val keyword: Color = Color(0xFFCF8E6D),
    val string: Color = Color(0xFF6AAB73),
    val comment: Color = Color(0xFF7A7E85),
    val number: Color = Color(0xFF2AACB8),
    val type: Color = Color(0xFF5598C9),
    val function: Color = Color(0xFFBC7A00),
    val operator: Color = Color(0xFF8A8A8A),
    val plain: Color = Color(0xFFA9B7C6),
    val gutterText: Color = Color(0xFF606366),
    val gutterBackground: Color = Color(0xFF313335),
    val selectionBackground: Color = Color(0xFF214283),
    val activeLineBackground: Color = Color(0xFF323232),
    val fontFamily: String = "FiraCode",
    val fontSizeSp: Float = 14f
)
