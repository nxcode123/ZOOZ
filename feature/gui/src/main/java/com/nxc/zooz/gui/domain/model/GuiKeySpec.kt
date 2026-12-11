package com.nxc.zooz.gui.domain.model

enum class GuiKeySpec(val label: String, val keyCode: Int, val modifierMask: Int = 0) {
    ESC("Esc", 27),
    TAB("Tab", 9),
    CTRL("Ctrl", 0, 1),
    ALT("Alt", 0, 2),
    SUPER("Win", 0, 4),
    SHIFT("Shift", 0, 8),
    UP("↑", 38),
    DOWN("↓", 40),
    LEFT("←", 37),
    RIGHT("→", 39),
    BACKSPACE("Del", 8),
    ENTER("Enter", 13),
    F1("F1", 112),
    F2("F2", 113),
    F3("F3", 114),
    F4("F4", 115),
    F5("F5", 116),
    F6("F6", 117),
    F7("F7", 118),
    F8("F8", 119),
    F9("F9", 120),
    F10("F10", 121),
    F11("F11", 122),
    F12("F12", 123)
}
