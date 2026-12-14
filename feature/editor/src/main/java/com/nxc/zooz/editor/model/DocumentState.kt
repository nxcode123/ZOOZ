package com.nxc.zooz.editor.model

data class DocumentState(
    val bufferId: Long,
    val path: String,
    val lineCount: Int = 0,
    val dirty: Boolean = false,
    val languageId: String = "text",
    val title: String = "",
    val cursorOffset: Int = 0,
    val revision: Long = 0L
)
