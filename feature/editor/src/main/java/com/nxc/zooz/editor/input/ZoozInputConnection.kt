package com.nxc.zooz.editor.input

import android.view.KeyEvent
import android.view.inputmethod.BaseInputConnection
import com.nxc.zooz.editor.plugin.manager.EditorPluginManager
import com.nxc.zooz.editor.renderer.ZoozEditorCanvasView

class ZoozInputConnection(
    private val targetView: ZoozEditorCanvasView,
    var bufferId: Long
) : BaseInputConnection(targetView, true) {

    private var cursorUtf16: Int = 0

    val pluginManager: EditorPluginManager?
        get() = targetView.pluginManager

    fun setCursor(offset: Int) {
        cursorUtf16 = offset
    }

    override fun commitText(text: CharSequence?, newCursorPosition: Int): Boolean {
        if (text.isNullOrEmpty()) return false
        val str = text.toString()
        if (str.length == 1) {
            val handled = targetView.handleTypedChar(str[0])
            if (handled) return true
        }

        val hasSel = targetView.hasSelection
        val start = if (hasSel) targetView.selMinUtf16 else cursorUtf16
        val end = if (hasSel) targetView.selMaxUtf16 else cursorUtf16

        return targetView.applyTextEdit(start, end, str)
    }

    override fun deleteSurroundingText(beforeLength: Int, afterLength: Int): Boolean {
        val hasSel = targetView.hasSelection
        val start: Int
        val end: Int
        if (hasSel) {
            start = targetView.selMinUtf16
            end = targetView.selMaxUtf16
        } else {
            start = (cursorUtf16 - beforeLength).coerceAtLeast(0)
            end = cursorUtf16 + afterLength
        }
        if (start == end) return true

        return targetView.applyTextEdit(start, end, "")
    }

    override fun sendKeyEvent(event: KeyEvent?): Boolean {
        if (event != null && event.action == KeyEvent.ACTION_DOWN) {
            if (targetView.onKeyDown(event.keyCode, event)) {
                return true
            }
        }
        return super.sendKeyEvent(event)
    }

    override fun setSelection(start: Int, stop: Int): Boolean {
        cursorUtf16 = stop
        targetView.setSelectionFromInputConnection(start, stop)
        return true
    }
}
