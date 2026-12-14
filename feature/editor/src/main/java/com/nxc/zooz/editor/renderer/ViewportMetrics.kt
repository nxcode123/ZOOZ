package com.nxc.zooz.editor.renderer

data class ViewportMetrics(
    val firstVisibleLine: Int = 0,
    val lastVisibleLine: Int = 0,
    val lineHeightPx: Float = 40f,
    val gutterWidthPx: Float = 60f,
    val wordWrap: Boolean = true
)
