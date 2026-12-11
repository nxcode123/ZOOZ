package com.nxc.zooz.editor.data.settings

import android.content.Context
import android.graphics.Typeface
import android.net.Uri
import androidx.core.content.edit
import com.nxc.zooz.editor.domain.model.AutoSaveMode
import com.nxc.zooz.editor.domain.model.EditorFontPreset
import com.nxc.zooz.editor.domain.model.EditorSettings
import com.nxc.zooz.editor.ui.theme.EditorTheme
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

class EditorSettingsStore private constructor(context: Context) {

    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
    private val _settingsState = MutableStateFlow(loadSettings())
    val settingsState: StateFlow<EditorSettings> = _settingsState.asStateFlow()

    fun getSettings(): EditorSettings = _settingsState.value

    fun updateSettings(newSettings: EditorSettings) {
        saveSettings(newSettings)
    }

    fun update(transform: (EditorSettings) -> EditorSettings) {
        val current = _settingsState.value
        val updated = transform(current)
        saveSettings(updated)
    }

    fun resetToDefault() {
        saveSettings(EditorSettings())
    }

    fun importCustomFont(context: Context, uri: Uri): Boolean {
        return try {
            val fontsDir = File(context.filesDir, "editor_fonts").apply { mkdirs() }
            val targetFile = File(fontsDir, "custom_font.ttf")
            context.contentResolver.openInputStream(uri)?.use { input ->
                targetFile.outputStream().use { output ->
                    input.copyTo(output)
                }
            } ?: return false

            val updated = _settingsState.value.copy(
                fontPreset = EditorFontPreset.CUSTOM,
                customFontPath = targetFile.absolutePath
            )
            saveSettings(updated)
            true
        } catch (e: Exception) {
            e.printStackTrace()
            false
        }
    }

    private fun loadSettings(): EditorSettings {
        val presetName = prefs.getString(KEY_FONT_PRESET, EditorFontPreset.JETBRAINS_MONO.name)
        val preset = runCatching { EditorFontPreset.valueOf(presetName ?: "") }.getOrDefault(EditorFontPreset.JETBRAINS_MONO)
        val customFontPath = prefs.getString(KEY_CUSTOM_FONT_PATH, null)
        val fontSizeSp = prefs.getFloat(KEY_FONT_SIZE_SP, 13.5f)
        val lineSpacingMultiplier = prefs.getFloat(KEY_LINE_SPACING, 1.25f)
        val themeId = prefs.getString(KEY_THEME_ID, EditorTheme.DRACULA.id) ?: EditorTheme.DRACULA.id
        val tabSize = prefs.getInt(KEY_TAB_SIZE, 4)
        val useSpacesForTab = prefs.getBoolean(KEY_USE_SPACES_FOR_TAB, true)
        val wordWrap = prefs.getBoolean(KEY_WORD_WRAP, true)
        val showLineNumbers = prefs.getBoolean(KEY_SHOW_LINE_NUMBERS, true)
        val highlightCurrentLine = prefs.getBoolean(KEY_HIGHLIGHT_CURRENT_LINE, true)
        val autoCloseBrackets = prefs.getBoolean(KEY_AUTO_CLOSE_BRACKETS, true)
        val showSymbolBar = prefs.getBoolean(KEY_SHOW_SYMBOL_BAR, true)

        val renderWhitespace = prefs.getBoolean(KEY_RENDER_WHITESPACE, false)
        val fontLigatures = prefs.getBoolean(KEY_FONT_LIGATURES, true)
        val pinchToZoom = prefs.getBoolean(KEY_PINCH_TO_ZOOM, true)
        val stickyScroll = prefs.getBoolean(KEY_STICKY_SCROLL, false)
        val printMarginColumn = prefs.getInt(KEY_PRINT_MARGIN_COLUMN, 0)

        val customSymbolsJson = prefs.getString(KEY_CUSTOM_SYMBOLS, null)
        val customSymbols = parseCustomSymbols(customSymbolsJson)

        val disableKeyboardSuggestions = prefs.getBoolean(KEY_DISABLE_KEYBOARD_SUGGESTIONS, true)
        val cursorBlinkEnabled = prefs.getBoolean(KEY_CURSOR_BLINK_ENABLED, true)
        val showHiddenFiles = prefs.getBoolean(KEY_SHOW_HIDDEN_FILES, true)

        val autoSaveMode = if (prefs.contains(KEY_AUTO_SAVE_MODE)) {
            val modeStr = prefs.getString(KEY_AUTO_SAVE_MODE, AutoSaveMode.OFF.name)
            runCatching { AutoSaveMode.valueOf(modeStr ?: "") }.getOrDefault(AutoSaveMode.OFF)
        } else if (prefs.contains(KEY_AUTO_SAVE)) {
            val legacyAutoSave = prefs.getBoolean(KEY_AUTO_SAVE, false)
            if (legacyAutoSave) AutoSaveMode.ON_TAB_OR_PAUSE else AutoSaveMode.OFF
        } else {
            AutoSaveMode.OFF
        }

        val keepScreenOn = prefs.getBoolean(KEY_KEEP_SCREEN_ON, false)

        val customRunCommandsJson = prefs.getString(KEY_CUSTOM_RUN_COMMANDS, null)
        val customRunCommands = parseCustomRunCommands(customRunCommandsJson)

        return EditorSettings(
            fontPreset = preset,
            customFontPath = customFontPath,
            fontSizeSp = fontSizeSp,
            lineSpacingMultiplier = lineSpacingMultiplier,
            themeId = themeId,
            tabSize = tabSize,
            useSpacesForTab = useSpacesForTab,
            wordWrap = wordWrap,
            showLineNumbers = showLineNumbers,
            highlightCurrentLine = highlightCurrentLine,
            autoCloseBrackets = autoCloseBrackets,
            showSymbolBar = showSymbolBar,
            renderWhitespace = renderWhitespace,
            fontLigatures = fontLigatures,
            pinchToZoom = pinchToZoom,
            stickyScroll = stickyScroll,
            printMarginColumn = printMarginColumn,
            customSymbols = customSymbols,
            disableKeyboardSuggestions = disableKeyboardSuggestions,
            cursorBlinkEnabled = cursorBlinkEnabled,
            showHiddenFiles = showHiddenFiles,
            autoSaveMode = autoSaveMode,
            keepScreenOn = keepScreenOn,
            customRunCommands = customRunCommands
        )
    }

    private fun saveSettings(s: EditorSettings) {
        prefs.edit {
            putString(KEY_FONT_PRESET, s.fontPreset.name)
            putString(KEY_CUSTOM_FONT_PATH, s.customFontPath)
            putFloat(KEY_FONT_SIZE_SP, s.fontSizeSp)
            putFloat(KEY_LINE_SPACING, s.lineSpacingMultiplier)
            putString(KEY_THEME_ID, s.themeId)
            putInt(KEY_TAB_SIZE, s.tabSize)
            putBoolean(KEY_USE_SPACES_FOR_TAB, s.useSpacesForTab)
            putBoolean(KEY_WORD_WRAP, s.wordWrap)
            putBoolean(KEY_SHOW_LINE_NUMBERS, s.showLineNumbers)
            putBoolean(KEY_HIGHLIGHT_CURRENT_LINE, s.highlightCurrentLine)
            putBoolean(KEY_AUTO_CLOSE_BRACKETS, s.autoCloseBrackets)
            putBoolean(KEY_SHOW_SYMBOL_BAR, s.showSymbolBar)

            putBoolean(KEY_RENDER_WHITESPACE, s.renderWhitespace)
            putBoolean(KEY_FONT_LIGATURES, s.fontLigatures)
            putBoolean(KEY_PINCH_TO_ZOOM, s.pinchToZoom)
            putBoolean(KEY_STICKY_SCROLL, s.stickyScroll)
            putInt(KEY_PRINT_MARGIN_COLUMN, s.printMarginColumn)
            putString(KEY_CUSTOM_SYMBOLS, encodeCustomSymbols(s.customSymbols))

            putBoolean(KEY_DISABLE_KEYBOARD_SUGGESTIONS, s.disableKeyboardSuggestions)
            putBoolean(KEY_CURSOR_BLINK_ENABLED, s.cursorBlinkEnabled)
            putBoolean(KEY_SHOW_HIDDEN_FILES, s.showHiddenFiles)

            putString(KEY_AUTO_SAVE_MODE, s.autoSaveMode.name)
            putBoolean(KEY_AUTO_SAVE, s.autoSaveMode != AutoSaveMode.OFF)

            putBoolean(KEY_KEEP_SCREEN_ON, s.keepScreenOn)
            putString(KEY_CUSTOM_RUN_COMMANDS, encodeCustomRunCommands(s.customRunCommands))
        }
        _settingsState.value = s
    }

    private fun parseCustomSymbols(jsonStr: String?): List<String> {
        if (jsonStr.isNullOrBlank()) return EditorSettings.DEFAULT_CUSTOM_SYMBOLS
        return try {
            val array = JSONArray(jsonStr)
            val list = mutableListOf<String>()
            for (i in 0 until array.length()) {
                list.add(array.getString(i))
            }
            if (list.isEmpty()) EditorSettings.DEFAULT_CUSTOM_SYMBOLS else list
        } catch (_: Exception) {
            EditorSettings.DEFAULT_CUSTOM_SYMBOLS
        }
    }

    private fun encodeCustomSymbols(symbols: List<String>): String {
        val array = JSONArray()
        symbols.forEach { array.put(it) }
        return array.toString()
    }

    private fun parseCustomRunCommands(jsonStr: String?): Map<String, String> {
        if (jsonStr.isNullOrBlank()) return EditorSettings.DEFAULT_RUN_COMMANDS
        return try {
            val obj = JSONObject(jsonStr)
            val map = mutableMapOf<String, String>()
            val keys = obj.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                map[key] = obj.getString(key)
            }
            if (map.isEmpty()) EditorSettings.DEFAULT_RUN_COMMANDS else map
        } catch (_: Exception) {
            EditorSettings.DEFAULT_RUN_COMMANDS
        }
    }

    private fun encodeCustomRunCommands(map: Map<String, String>): String {
        val obj = JSONObject()
        map.forEach { (k, v) -> obj.put(k, v) }
        return obj.toString()
    }

    companion object {
        private const val PREF_NAME = "zooz_editor_prefs"
        private const val KEY_FONT_PRESET = "font_preset"
        private const val KEY_CUSTOM_FONT_PATH = "custom_font_path"
        private const val KEY_FONT_SIZE_SP = "font_size_sp"
        private const val KEY_LINE_SPACING = "line_spacing_multiplier"
        private const val KEY_THEME_ID = "selected_editor_theme"
        private const val KEY_TAB_SIZE = "tab_size"
        private const val KEY_USE_SPACES_FOR_TAB = "use_spaces_for_tab"
        private const val KEY_WORD_WRAP = "word_wrap"
        private const val KEY_SHOW_LINE_NUMBERS = "show_line_numbers"
        private const val KEY_HIGHLIGHT_CURRENT_LINE = "highlight_current_line"
        private const val KEY_AUTO_CLOSE_BRACKETS = "auto_close_brackets"
        private const val KEY_SHOW_SYMBOL_BAR = "show_symbol_bar"
        private const val KEY_AUTO_SAVE = "auto_save"
        private const val KEY_AUTO_SAVE_MODE = "auto_save_mode"
        private const val KEY_RENDER_WHITESPACE = "render_whitespace"
        private const val KEY_FONT_LIGATURES = "font_ligatures"
        private const val KEY_PINCH_TO_ZOOM = "pinch_to_zoom"
        private const val KEY_STICKY_SCROLL = "sticky_scroll"
        private const val KEY_PRINT_MARGIN_COLUMN = "print_margin_column"
        private const val KEY_CUSTOM_SYMBOLS = "custom_symbols"
        private const val KEY_DISABLE_KEYBOARD_SUGGESTIONS = "disable_keyboard_suggestions"
        private const val KEY_CURSOR_BLINK_ENABLED = "cursor_blink_enabled"
        private const val KEY_SHOW_HIDDEN_FILES = "show_hidden_files"
        private const val KEY_KEEP_SCREEN_ON = "keep_screen_on"
        private const val KEY_CUSTOM_RUN_COMMANDS = "custom_run_commands"

        @Volatile
        private var instance: EditorSettingsStore? = null

        fun getInstance(context: Context): EditorSettingsStore {
            return instance ?: synchronized(this) {
                instance ?: EditorSettingsStore(context.applicationContext).also { instance = it }
            }
        }

        fun loadTypeface(context: Context, settings: EditorSettings): Typeface {
            return try {
                when (settings.fontPreset) {
                    EditorFontPreset.CUSTOM -> {
                        val path = settings.customFontPath
                        if (!path.isNullOrBlank() && File(path).exists()) {
                            Typeface.createFromFile(File(path))
                        } else {
                            Typeface.MONOSPACE
                        }
                    }
                    EditorFontPreset.JETBRAINS_MONO, EditorFontPreset.FIRA_CODE -> {
                        val assetPath = settings.fontPreset.assetPath
                        if (assetPath != null) {
                            Typeface.createFromAsset(context.assets, assetPath)
                        } else {
                            Typeface.MONOSPACE
                        }
                    }
                    EditorFontPreset.SYSTEM_MONO -> Typeface.MONOSPACE
                }
            } catch (_: Exception) {
                Typeface.MONOSPACE
            }
        }
    }
}
