package com.nxc.zooz.editor.input

import android.view.KeyEvent

object HardwareKeyHandler {
    fun handleKeyEvent(
        event: KeyEvent,
        bufferId: Long,
        onSave: () -> Unit,
        onUndo: () -> Unit,
        onRedo: () -> Unit,
        onFind: () -> Unit,
        onRefresh: () -> Unit
    ): Boolean {
        if (event.action == KeyEvent.ACTION_DOWN) {
            val action = EditorKeymap.matchAction(event)
            when (action) {
                EditorInputAction.SAVE -> {
                    onSave()
                    return true
                }
                EditorInputAction.UNDO -> {
                    onUndo()
                    onRefresh()
                    return true
                }
                EditorInputAction.REDO -> {
                    onRedo()
                    onRefresh()
                    return true
                }
                EditorInputAction.FIND -> {
                    onFind()
                    return true
                }
                else -> {
                    val isCtrl = event.isCtrlPressed
                    val isShift = event.isShiftPressed
                    if (isCtrl) {
                        when (event.keyCode) {
                            KeyEvent.KEYCODE_S -> {
                                onSave()
                                return true
                            }
                            KeyEvent.KEYCODE_Z -> {
                                if (isShift) onRedo() else onUndo()
                                onRefresh()
                                return true
                            }
                            KeyEvent.KEYCODE_Y -> {
                                onRedo()
                                onRefresh()
                                return true
                            }
                            KeyEvent.KEYCODE_F -> {
                                onFind()
                                return true
                            }
                        }
                    }
                }
            }
        }
        return false
    }
}
