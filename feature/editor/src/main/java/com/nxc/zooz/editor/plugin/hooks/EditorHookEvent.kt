package com.nxc.zooz.editor.plugin.hooks

sealed interface EditorHookEvent {
    data class DocumentOpened(val bufferId: Long, val path: String, val languageId: String = "text") : EditorHookEvent
    data class TextEdited(val bufferId: Long, val startUtf16: Int, val endUtf16: Int) : EditorHookEvent
    data class DocumentSaved(val bufferId: Long, val path: String) : EditorHookEvent
    data class CursorMoved(val bufferId: Long, val offset: Int) : EditorHookEvent
    data class BeforeSave(val bufferId: Long, val path: String) : EditorHookEvent
    data class Typing(val bufferId: Long, val char: Char, val offset: Int) : EditorHookEvent
    data class EnterPressed(val bufferId: Long, val line: Int) : EditorHookEvent
}
