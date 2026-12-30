package com.nxc.zooz.gui.data.input

import android.view.KeyEvent
import com.nxc.zooz.gui.domain.model.GuiKeySpec

object X11KeySymMapper {

    fun mapKeySpec(keySpec: GuiKeySpec): Int {
        return when (keySpec) {
            GuiKeySpec.ESC -> 0xFF1B
            GuiKeySpec.TAB -> 0xFF09
            GuiKeySpec.CTRL -> 0xFFE3
            GuiKeySpec.ALT -> 0xFFE9
            GuiKeySpec.SUPER -> 0xFFEB
            GuiKeySpec.SHIFT -> 0xFFE1
            GuiKeySpec.UP -> 0xFF52
            GuiKeySpec.DOWN -> 0xFF54
            GuiKeySpec.LEFT -> 0xFF51
            GuiKeySpec.RIGHT -> 0xFF53
            GuiKeySpec.BACKSPACE -> 0xFF08
            GuiKeySpec.ENTER -> 0xFF0D
            GuiKeySpec.F1 -> 0xFFBE
            GuiKeySpec.F2 -> 0xFFBF
            GuiKeySpec.F3 -> 0xFFC0
            GuiKeySpec.F4 -> 0xFFC1
            GuiKeySpec.F5 -> 0xFFC2
            GuiKeySpec.F6 -> 0xFFC3
            GuiKeySpec.F7 -> 0xFFC4
            GuiKeySpec.F8 -> 0xFFC5
            GuiKeySpec.F9 -> 0xFFC6
            GuiKeySpec.F10 -> 0xFFC7
            GuiKeySpec.F11 -> 0xFFC8
            GuiKeySpec.F12 -> 0xFFC9
        }
    }

    fun mapChar(char: Char): Int {
        val code = char.code
        return when {
            code == 10 || code == 13 -> 0xFF0D // Return
            code == 8 -> 0xFF08 // BackSpace
            code == 9 -> 0xFF09 // Tab
            code == 27 -> 0xFF1B // Escape
            code == 127 -> 0xFFFF // Delete
            code in 0x0020..0x007E -> code
            code in 0x00A0..0x00FF -> code
            else -> 0x01000000 or code
        }
    }

    fun mapKeyCode(keyCode: Int): Int {
        return when (keyCode) {
            KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER -> 0xFF0D
            KeyEvent.KEYCODE_DEL -> 0xFF08
            KeyEvent.KEYCODE_TAB -> 0xFF09
            KeyEvent.KEYCODE_ESCAPE -> 0xFF1B
            KeyEvent.KEYCODE_DPAD_UP -> 0xFF52
            KeyEvent.KEYCODE_DPAD_DOWN -> 0xFF54
            KeyEvent.KEYCODE_DPAD_LEFT -> 0xFF51
            KeyEvent.KEYCODE_DPAD_RIGHT -> 0xFF53
            KeyEvent.KEYCODE_MOVE_HOME -> 0xFF50
            KeyEvent.KEYCODE_MOVE_END -> 0xFF57
            KeyEvent.KEYCODE_PAGE_UP -> 0xFF55
            KeyEvent.KEYCODE_PAGE_DOWN -> 0xFF56
            KeyEvent.KEYCODE_INSERT -> 0xFF63
            KeyEvent.KEYCODE_CTRL_LEFT, KeyEvent.KEYCODE_CTRL_RIGHT -> 0xFFE3
            KeyEvent.KEYCODE_ALT_LEFT, KeyEvent.KEYCODE_ALT_RIGHT -> 0xFFE9
            KeyEvent.KEYCODE_SHIFT_LEFT, KeyEvent.KEYCODE_SHIFT_RIGHT -> 0xFFE1
            KeyEvent.KEYCODE_META_LEFT, KeyEvent.KEYCODE_META_RIGHT -> 0xFFEB
            KeyEvent.KEYCODE_F1 -> 0xFFBE
            KeyEvent.KEYCODE_F2 -> 0xFFBF
            KeyEvent.KEYCODE_F3 -> 0xFFC0
            KeyEvent.KEYCODE_F4 -> 0xFFC1
            KeyEvent.KEYCODE_F5 -> 0xFFC2
            KeyEvent.KEYCODE_F6 -> 0xFFC3
            KeyEvent.KEYCODE_F7 -> 0xFFC4
            KeyEvent.KEYCODE_F8 -> 0xFFC5
            KeyEvent.KEYCODE_F9 -> 0xFFC6
            KeyEvent.KEYCODE_F10 -> 0xFFC7
            KeyEvent.KEYCODE_F11 -> 0xFFC8
            KeyEvent.KEYCODE_F12 -> 0xFFC9
            KeyEvent.KEYCODE_FORWARD_DEL -> 0xFFFF
            KeyEvent.KEYCODE_SPACE -> 0x0020
            else -> 0x0000
        }
    }
}
