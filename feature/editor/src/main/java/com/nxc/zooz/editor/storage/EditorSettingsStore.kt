package com.nxc.zooz.editor.storage

import android.content.Context
import android.graphics.Typeface
import android.net.Uri
import androidx.core.content.edit
import com.nxc.zooz.editor.model.AutoSaveMode
import com.nxc.zooz.editor.model.EditorFontPreset
import com.nxc.zooz.editor.model.EditorSettings
import com.nxc.zooz.editor.theme.EditorTheme
import java.io.File
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import org.json.JSONObject

class EditorSettingsStore private constructor(context: Context) {
    private val prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)

    private val _settingsState = MutableStateFlow(loadSettings())
    val settingsState: StateFlow<EditorSettings> = _settingsState.asStateFlow()

    fun getSettings(): EditorSettings = _settingsState.value

    fun updateSettings(newSettings: EditorSettings) {
        _settingsState.value = newSettings
        saveSettings(newSettings)
    }

    fun update(transform: (EditorSettings) -> EditorSettings) {
        _settingsState.update { current ->
            val updated = transform(current)
            saveSettings(updated)
            updated
        }
    }

    fun resetToDefault() {
        updateSettings(EditorSettings())
    }

    fun getLastActiveContainerId(): String? {
        return prefs.getString(KEY_LAST_ACTIVE_CONTAINER_ID, null)
    }

    fun setLastActiveContainerId(containerId: String) {
        prefs.edit { putString(KEY_LAST_ACTIVE_CONTAINER_ID, containerId) }
    }

    fun importCustomFont(context: Context, uri: Uri): Boolean {
        return try {
            val inputStream = context.contentResolver.openInputStream(uri) ?: return false
            val fontDir = File(context.filesDir, "fonts")
            if (!fontDir.exists()) fontDir.mkdirs()
            val destFile = File(fontDir, "custom_font.ttf")
            inputStream.use { input ->
                destFile.outputStream().use { output ->
                    input.copyTo(output)
                }
            }
            update { it.copy(fontPreset = EditorFontPreset.CUSTOM, customFontPath = destFile.absolutePath) }
            true
        } catch (e: Exception) {
            false
        }
    }

    private fun loadSettings(): EditorSettings {
        val fontPresetName = prefs.getString(KEY_FONT_PRESET, EditorFontPreset.JETBRAINS_MONO.name)
        val fontPreset = try {
            EditorFontPreset.valueOf(fontPresetName ?: EditorFontPreset.JETBRAINS_MONO.name)
        } catch (e: Exception) {
            EditorFontPreset.JETBRAINS_MONO
        }

        val customFontPath = prefs.getString(KEY_CUSTOM_FONT_PATH, null)
        val fontSizeSp = prefs.getFloat(KEY_FONT_SIZE, 13.5f)
        val lineSpacingMultiplier = prefs.getFloat(KEY_LINE_SPACING, 1.25f)
        val themeId = prefs.getString(KEY_THEME_ID, EditorTheme.DRACULA.id) ?: EditorTheme.DRACULA.id
        val tabSize = prefs.getInt(KEY_TAB_SIZE, 4)
        val useSpacesForTab = prefs.getBoolean(KEY_USE_SPACES, true)
        val wordWrap = prefs.getBoolean(KEY_WORD_WRAP, true)
        val showLineNumbers = prefs.getBoolean(KEY_SHOW_LINE_NUMBERS, true)
        val highlightCurrentLine = prefs.getBoolean(KEY_HIGHLIGHT_CURRENT_LINE, true)
        val autoCloseBrackets = prefs.getBoolean(KEY_AUTO_CLOSE_BRACKETS, true)
        val renderWhitespace = prefs.getBoolean(KEY_RENDER_WHITESPACE, false)
        val fontLigatures = prefs.getBoolean(KEY_FONT_LIGATURES, true)
        val pinchToZoom = prefs.getBoolean(KEY_PINCH_TO_ZOOM, true)
        val stickyScroll = prefs.getBoolean(KEY_STICKY_SCROLL, false)
        val printMarginColumn = prefs.getInt(KEY_PRINT_MARGIN, 0)
        val disableKeyboardSuggestions = prefs.getBoolean(KEY_DISABLE_KEYBOARD_SUGGESTIONS, true)
        val cursorBlinkEnabled = prefs.getBoolean(KEY_CURSOR_BLINK, true)
        val showHiddenFiles = prefs.getBoolean(KEY_SHOW_HIDDEN_FILES, true)
        val autoSaveModeName = prefs.getString(KEY_AUTO_SAVE_MODE, AutoSaveMode.OFF.name)
        val autoSaveMode = try {
            AutoSaveMode.valueOf(autoSaveModeName ?: AutoSaveMode.OFF.name)
        } catch (e: Exception) {
            AutoSaveMode.OFF
        }
        val keepScreenOn = prefs.getBoolean(KEY_KEEP_SCREEN_ON, false)

        val customRunCommands = loadCustomRunCommands()

        return EditorSettings(
            fontPreset = fontPreset,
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
            renderWhitespace = renderWhitespace,
            fontLigatures = fontLigatures,
            pinchToZoom = pinchToZoom,
            stickyScroll = stickyScroll,
            printMarginColumn = printMarginColumn,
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
            putFloat(KEY_FONT_SIZE, s.fontSizeSp)
            putFloat(KEY_LINE_SPACING, s.lineSpacingMultiplier)
            putString(KEY_THEME_ID, s.themeId)
            putInt(KEY_TAB_SIZE, s.tabSize)
            putBoolean(KEY_USE_SPACES, s.useSpacesForTab)
            putBoolean(KEY_WORD_WRAP, s.wordWrap)
            putBoolean(KEY_SHOW_LINE_NUMBERS, s.showLineNumbers)
            putBoolean(KEY_HIGHLIGHT_CURRENT_LINE, s.highlightCurrentLine)
            putBoolean(KEY_AUTO_CLOSE_BRACKETS, s.autoCloseBrackets)
            putBoolean(KEY_RENDER_WHITESPACE, s.renderWhitespace)
            putBoolean(KEY_FONT_LIGATURES, s.fontLigatures)
            putBoolean(KEY_PINCH_TO_ZOOM, s.pinchToZoom)
            putBoolean(KEY_STICKY_SCROLL, s.stickyScroll)
            putInt(KEY_PRINT_MARGIN, s.printMarginColumn)
            putBoolean(KEY_DISABLE_KEYBOARD_SUGGESTIONS, s.disableKeyboardSuggestions)
            putBoolean(KEY_CURSOR_BLINK, s.cursorBlinkEnabled)
            putBoolean(KEY_SHOW_HIDDEN_FILES, s.showHiddenFiles)
            putString(KEY_AUTO_SAVE_MODE, s.autoSaveMode.name)
            putBoolean(KEY_KEEP_SCREEN_ON, s.keepScreenOn)
            saveCustomRunCommands(s.customRunCommands)
        }
    }



    private fun loadCustomRunCommands(): Map<String, String> {
        val jsonStr = prefs.getString(KEY_RUN_COMMANDS_JSON, null)
        if (jsonStr.isNullOrBlank()) return EditorSettings.DEFAULT_RUN_COMMANDS
        return try {
            val jsonObj = JSONObject(jsonStr)
            val map = mutableMapOf<String, String>()
            val keys = jsonObj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                map[k] = jsonObj.getString(k)
            }
            if (map.isEmpty()) EditorSettings.DEFAULT_RUN_COMMANDS else map
        } catch (e: Exception) {
            EditorSettings.DEFAULT_RUN_COMMANDS
        }
    }

    private fun saveCustomRunCommands(commands: Map<String, String>) {
        val jsonObj = JSONObject(commands as Map<*, *>)
        prefs.edit().putString(KEY_RUN_COMMANDS_JSON, jsonObj.toString()).apply()
    }

    companion object {
        private const val PREF_NAME = "zooz_editor_settings_prefs"
        private const val KEY_FONT_PRESET = "font_preset"
        private const val KEY_CUSTOM_FONT_PATH = "custom_font_path"
        private const val KEY_FONT_SIZE = "font_size"
        private const val KEY_LINE_SPACING = "line_spacing"
        private const val KEY_THEME_ID = "theme_id"
        private const val KEY_TAB_SIZE = "tab_size"
        private const val KEY_USE_SPACES = "use_spaces"
        private const val KEY_WORD_WRAP = "word_wrap"
        private const val KEY_SHOW_LINE_NUMBERS = "show_line_numbers"
        private const val KEY_HIGHLIGHT_CURRENT_LINE = "highlight_current_line"
        private const val KEY_AUTO_CLOSE_BRACKETS = "auto_close_brackets"
        private const val KEY_RENDER_WHITESPACE = "render_whitespace"
        private const val KEY_FONT_LIGATURES = "font_ligatures"
        private const val KEY_PINCH_TO_ZOOM = "pinch_to_zoom"
        private const val KEY_STICKY_SCROLL = "sticky_scroll"
        private const val KEY_PRINT_MARGIN = "print_margin"
        private const val KEY_DISABLE_KEYBOARD_SUGGESTIONS = "disable_keyboard_suggestions"
        private const val KEY_CURSOR_BLINK = "cursor_blink"
        private const val KEY_SHOW_HIDDEN_FILES = "show_hidden_files"
        private const val KEY_AUTO_SAVE_MODE = "auto_save_mode"
        private const val KEY_KEEP_SCREEN_ON = "keep_screen_on"
        private const val KEY_RUN_COMMANDS_JSON = "run_commands_json"
        private const val KEY_LAST_ACTIVE_CONTAINER_ID = "last_active_container_id"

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
                    EditorFontPreset.JETBRAINS_MONO, EditorFontPreset.FIRA_CODE -> {
                        val path = settings.fontPreset.assetPath
                        if (path != null) {
                            Typeface.createFromAsset(context.assets, path)
                        } else {
                            Typeface.MONOSPACE
                        }
                    }
                    EditorFontPreset.CUSTOM -> {
                        if (!settings.customFontPath.isNullOrBlank()) {
                            Typeface.createFromFile(File(settings.customFontPath))
                        } else {
                            Typeface.MONOSPACE
                        }
                    }
                    EditorFontPreset.SYSTEM_MONO -> Typeface.MONOSPACE
                }
            } catch (e: Exception) {
                Typeface.MONOSPACE
            }
        }
    }
}
