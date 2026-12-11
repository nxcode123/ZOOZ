package com.nxc.zooz.editor.domain.model

import com.nxc.zooz.editor.ui.theme.EditorTheme

enum class EditorFontPreset(val label: String, val assetPath: String?) {
    JETBRAINS_MONO("JetBrains Mono", "fonts/JetBrainsMono-Regular.ttf"),
    FIRA_CODE("Fira Code", "fonts/FiraCode-Regular.ttf"),
    SYSTEM_MONO("Monospace", null),
    CUSTOM("Custom", null)
}

enum class AutoSaveMode(val label: String) {
    OFF("Off"),
    ON_TAB_OR_PAUSE("Pindah Tab & Pause"),
    DELAYED_2S("Otomatis 2 Detik")
}

data class EditorSettings(
    val fontPreset: EditorFontPreset = EditorFontPreset.JETBRAINS_MONO,
    val customFontPath: String? = null,
    val fontSizeSp: Float = 13.5f,
    val lineSpacingMultiplier: Float = 1.25f,
    val themeId: String = EditorTheme.DRACULA.id,
    val tabSize: Int = 4,
    val useSpacesForTab: Boolean = true,
    val wordWrap: Boolean = true,
    val showLineNumbers: Boolean = true,
    val highlightCurrentLine: Boolean = true,
    val autoCloseBrackets: Boolean = true,
    val showSymbolBar: Boolean = true,
    val renderWhitespace: Boolean = false,
    val fontLigatures: Boolean = true,
    val pinchToZoom: Boolean = true,
    val stickyScroll: Boolean = false,
    val printMarginColumn: Int = 0,
    val customSymbols: List<String> = DEFAULT_CUSTOM_SYMBOLS,
    val disableKeyboardSuggestions: Boolean = true,
    val cursorBlinkEnabled: Boolean = true,
    val showHiddenFiles: Boolean = true,
    val autoSaveMode: AutoSaveMode = AutoSaveMode.OFF,
    val keepScreenOn: Boolean = false,
    val customRunCommands: Map<String, String> = DEFAULT_RUN_COMMANDS
) {
    val autoSave: Boolean get() = autoSaveMode != AutoSaveMode.OFF

    companion object {
        val DEFAULT_CUSTOM_SYMBOLS = listOf("TAB", "{", "}", "(", ")", "[", "]", "\"", "'", "$", "=", ";", "/", "-", "<", ">")
        val DEFAULT_RUN_COMMANDS = mapOf(
            "sh" to "bash {file}",
            "py" to "python3 {file}",
            "js" to "node {file}",
            "ts" to "npx tsx {file}"
        )
    }
}
