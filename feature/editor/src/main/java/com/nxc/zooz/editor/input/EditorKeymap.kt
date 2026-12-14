package com.nxc.zooz.editor.input

import android.view.KeyEvent

object EditorKeymap {
    data class Shortcut(
        val keyCode: Int,
        val ctrl: Boolean = false,
        val shift: Boolean = false,
        val alt: Boolean = false,
        val action: EditorInputAction
    )

    private val defaultShortcuts = listOf(
        Shortcut(KeyEvent.KEYCODE_S, ctrl = true, action = EditorInputAction.SAVE),
        Shortcut(KeyEvent.KEYCODE_Z, ctrl = true, action = EditorInputAction.UNDO),
        Shortcut(KeyEvent.KEYCODE_Z, ctrl = true, shift = true, action = EditorInputAction.REDO),
        Shortcut(KeyEvent.KEYCODE_Y, ctrl = true, action = EditorInputAction.REDO),
        Shortcut(KeyEvent.KEYCODE_F, ctrl = true, action = EditorInputAction.FIND),
        Shortcut(KeyEvent.KEYCODE_TAB, action = EditorInputAction.TAB),
        Shortcut(KeyEvent.KEYCODE_ENTER, action = EditorInputAction.NEW_LINE),
        Shortcut(KeyEvent.KEYCODE_DEL, action = EditorInputAction.BACKSPACE),
        Shortcut(KeyEvent.KEYCODE_DPAD_UP, action = EditorInputAction.ARROW_UP),
        Shortcut(KeyEvent.KEYCODE_DPAD_DOWN, action = EditorInputAction.ARROW_DOWN),
        Shortcut(KeyEvent.KEYCODE_DPAD_LEFT, action = EditorInputAction.ARROW_LEFT),
        Shortcut(KeyEvent.KEYCODE_DPAD_RIGHT, action = EditorInputAction.ARROW_RIGHT)
    )

    fun matchAction(event: KeyEvent): EditorInputAction? {
        val keyCode = event.keyCode
        val isCtrl = event.isCtrlPressed
        val isShift = event.isShiftPressed
        val isAlt = event.isAltPressed

        for (shortcut in defaultShortcuts) {
            if (shortcut.keyCode == keyCode &&
                shortcut.ctrl == isCtrl &&
                shortcut.shift == isShift &&
                shortcut.alt == isAlt
            ) {
                return shortcut.action
            }
        }
        return null
    }
}
