package com.nxc.zooz.editor.model

data class CursorSelection(
    val anchorUtf16: Int = 0,
    val headUtf16: Int = 0,
    val line: Int = 0,
    val column: Int = 0
) {
    val isSelection: Boolean get() = anchorUtf16 != headUtf16
    val startUtf16: Int get() = minOf(anchorUtf16, headUtf16)
    val endUtf16: Int get() = maxOf(anchorUtf16, headUtf16)
}
