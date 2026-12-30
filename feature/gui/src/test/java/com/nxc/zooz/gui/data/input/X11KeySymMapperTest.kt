package com.nxc.zooz.gui.data.input

import android.view.KeyEvent
import com.nxc.zooz.gui.domain.model.GuiKeySpec
import org.junit.Assert.assertEquals
import org.junit.Test

class X11KeySymMapperTest {

    @Test
    fun testMapKeySpec() {
        assertEquals(0xFF1B, X11KeySymMapper.mapKeySpec(GuiKeySpec.ESC))
        assertEquals(0xFF09, X11KeySymMapper.mapKeySpec(GuiKeySpec.TAB))
        assertEquals(0xFFE3, X11KeySymMapper.mapKeySpec(GuiKeySpec.CTRL))
        assertEquals(0xFFE9, X11KeySymMapper.mapKeySpec(GuiKeySpec.ALT))
        assertEquals(0xFFEB, X11KeySymMapper.mapKeySpec(GuiKeySpec.SUPER))
        assertEquals(0xFFE1, X11KeySymMapper.mapKeySpec(GuiKeySpec.SHIFT))
        assertEquals(0xFF52, X11KeySymMapper.mapKeySpec(GuiKeySpec.UP))
        assertEquals(0xFF54, X11KeySymMapper.mapKeySpec(GuiKeySpec.DOWN))
        assertEquals(0xFF51, X11KeySymMapper.mapKeySpec(GuiKeySpec.LEFT))
        assertEquals(0xFF53, X11KeySymMapper.mapKeySpec(GuiKeySpec.RIGHT))
        assertEquals(0xFF08, X11KeySymMapper.mapKeySpec(GuiKeySpec.BACKSPACE))
        assertEquals(0xFF0D, X11KeySymMapper.mapKeySpec(GuiKeySpec.ENTER))
        assertEquals(0xFFBE, X11KeySymMapper.mapKeySpec(GuiKeySpec.F1))
        assertEquals(0xFFC9, X11KeySymMapper.mapKeySpec(GuiKeySpec.F12))
    }

    @Test
    fun testMapChar() {
        assertEquals(0xFF0D, X11KeySymMapper.mapChar('\n'))
        assertEquals(0xFF0D, X11KeySymMapper.mapChar('\r'))
        assertEquals(0xFF08, X11KeySymMapper.mapChar(8.toChar()))
        assertEquals(0xFF09, X11KeySymMapper.mapChar('\t'))
        assertEquals(0xFF1B, X11KeySymMapper.mapChar(27.toChar()))
        assertEquals(0xFFFF, X11KeySymMapper.mapChar(127.toChar()))
        assertEquals('a'.code, X11KeySymMapper.mapChar('a'))
        assertEquals('Z'.code, X11KeySymMapper.mapChar('Z'))
    }

    @Test
    fun testMapKeyCodeNavigationAndFunction() {
        assertEquals(0xFF0D, X11KeySymMapper.mapKeyCode(KeyEvent.KEYCODE_ENTER))
        assertEquals(0xFF0D, X11KeySymMapper.mapKeyCode(KeyEvent.KEYCODE_NUMPAD_ENTER))
        assertEquals(0xFF50, X11KeySymMapper.mapKeyCode(KeyEvent.KEYCODE_MOVE_HOME))
        assertEquals(0xFF57, X11KeySymMapper.mapKeyCode(KeyEvent.KEYCODE_MOVE_END))
        assertEquals(0xFF55, X11KeySymMapper.mapKeyCode(KeyEvent.KEYCODE_PAGE_UP))
        assertEquals(0xFF56, X11KeySymMapper.mapKeyCode(KeyEvent.KEYCODE_PAGE_DOWN))
        assertEquals(0xFF63, X11KeySymMapper.mapKeyCode(KeyEvent.KEYCODE_INSERT))
        assertEquals(0xFFEB, X11KeySymMapper.mapKeyCode(KeyEvent.KEYCODE_META_LEFT))
        assertEquals(0xFFEB, X11KeySymMapper.mapKeyCode(KeyEvent.KEYCODE_META_RIGHT))
        assertEquals(0xFFBE, X11KeySymMapper.mapKeyCode(KeyEvent.KEYCODE_F1))
        assertEquals(0xFFC9, X11KeySymMapper.mapKeyCode(KeyEvent.KEYCODE_F12))
    }
}
