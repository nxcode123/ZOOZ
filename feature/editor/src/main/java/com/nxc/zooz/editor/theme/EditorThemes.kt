package com.nxc.zooz.editor.theme

import android.content.Context
import androidx.core.content.edit

enum class EditorTheme(
    val id: String,
    val displayName: String,
    val bg: Long,
    val currentLine: Long,
    val gutterText: Long,
    val divider: Long,
    val textNormal: Long,
    val keyword: Long,
    val function: Long,
    val literal: Long,
    val comment: Long,
    val operator: Long,
    val selectionBg: Long,
    val accent: Long,
) {
    DRACULA(
        id = "dracula",
        displayName = "Dracula",
        bg = 0xFF282A36,
        currentLine = 0xFF343746,
        gutterText = 0xFF6272A4,
        divider = 0xFF44475A,
        textNormal = 0xFFF8F8F2,
        keyword = 0xFFFF79C6,
        function = 0xFF50FA7B,
        literal = 0xFFF1FA8C,
        comment = 0xFF6272A4,
        operator = 0xFF8BE9FD,
        selectionBg = 0xFF44475A,
        accent = 0xFFBD93F9,
    ),
    ONE_DARK_PRO(
        id = "one_dark",
        displayName = "One Dark Pro",
        bg = 0xFF282C34,
        currentLine = 0xFF2C313C,
        gutterText = 0xFF636D83,
        divider = 0xFF3E4451,
        textNormal = 0xFFABB2BF,
        keyword = 0xFFC678DD,
        function = 0xFF61AFEF,
        literal = 0xFF98C379,
        comment = 0xFF5C6370,
        operator = 0xFF56B6C2,
        selectionBg = 0xFF3E4451,
        accent = 0xFF61AFEF,
    ),
    GITHUB_DARK(
        id = "github_dark",
        displayName = "GitHub Dark",
        bg = 0xFF0D1117,
        currentLine = 0xFF161B22,
        gutterText = 0xFF6E7681,
        divider = 0xFF21262D,
        textNormal = 0xFFE6EDF3,
        keyword = 0xFFFF7B72,
        function = 0xFFD2A8FF,
        literal = 0xFFA5D6FF,
        comment = 0xFF8B949E,
        operator = 0xFF79C0FF,
        selectionBg = 0xFF264F78,
        accent = 0xFF58A6FF,
    ),
    TOKYO_NIGHT(
        id = "tokyo_night",
        displayName = "Tokyo Night",
        bg = 0xFF1A1B26,
        currentLine = 0xFF24283B,
        gutterText = 0xFF565F89,
        divider = 0xFF292E42,
        textNormal = 0xFFC0CAF5,
        keyword = 0xFFBB9AF7,
        function = 0xFF7AA2F7,
        literal = 0xFF9ECE6A,
        comment = 0xFF565F89,
        operator = 0xFF7DCFFF,
        selectionBg = 0xFF33467C,
        accent = 0xFF7AA2F7,
    ),
    CATPPUCCIN_MOCHA(
        id = "catppuccin_mocha",
        displayName = "Catppuccin Mocha",
        bg = 0xFF1E1E2E,
        currentLine = 0xFF2A2B3D,
        gutterText = 0xFF6C7086,
        divider = 0xFF313244,
        textNormal = 0xFFCDD6F4,
        keyword = 0xFFCBA6F7,
        function = 0xFF89B4FA,
        literal = 0xFFA6E3A1,
        comment = 0xFF6C7086,
        operator = 0xFF94E2D5,
        selectionBg = 0xFF45475A,
        accent = 0xFFCBA6F7,
    ),
    NORD(
        id = "nord",
        displayName = "Nord",
        bg = 0xFF2E3440,
        currentLine = 0xFF3B4252,
        gutterText = 0xFF616E88,
        divider = 0xFF434C5E,
        textNormal = 0xFFD8DEE9,
        keyword = 0xFF81A1C1,
        function = 0xFF88C0D0,
        literal = 0xFFA3BE8C,
        comment = 0xFF616E88,
        operator = 0xFF81A1C1,
        selectionBg = 0xFF434C5E,
        accent = 0xFF88C0D0,
    ),
    MONOKAI_PRO(
        id = "monokai_pro",
        displayName = "Monokai Pro",
        bg = 0xFF2D2A2E,
        currentLine = 0xFF383539,
        gutterText = 0xFF727072,
        divider = 0xFF403E41,
        textNormal = 0xFFFCFCFA,
        keyword = 0xFFFF6188,
        function = 0xFFA9DC76,
        literal = 0xFFFFD866,
        comment = 0xFF727072,
        operator = 0xFF78DCE8,
        selectionBg = 0xFF5B595C,
        accent = 0xFFFFD866,
    ),
    GRUVBOX_DARK(
        id = "gruvbox_dark",
        displayName = "Gruvbox Dark",
        bg = 0xFF282828,
        currentLine = 0xFF3C3836,
        gutterText = 0xFF7C6F64,
        divider = 0xFF504945,
        textNormal = 0xFFEBDBB2,
        keyword = 0xFFFB4934,
        function = 0xFFB8BB26,
        literal = 0xFFFABD2F,
        comment = 0xFF928374,
        operator = 0xFF8EC07C,
        selectionBg = 0xFF504945,
        accent = 0xFFFE8019,
    ),
    SOLARIZED_DARK(
        id = "solarized_dark",
        displayName = "Solarized Dark",
        bg = 0xFF002B36,
        currentLine = 0xFF073642,
        gutterText = 0xFF586E75,
        divider = 0xFF073642,
        textNormal = 0xFF93A1A1,
        keyword = 0xFF859900,
        function = 0xFF268BD2,
        literal = 0xFF2AA198,
        comment = 0xFF586E75,
        operator = 0xFFB58900,
        selectionBg = 0xFF073642,
        accent = 0xFF2AA198,
    ),
    AMOLED_BLACK(
        id = "amoled_black",
        displayName = "AMOLED Pitch Black",
        bg = 0xFF000000,
        currentLine = 0xFF121418,
        gutterText = 0xFF5A6270,
        divider = 0xFF1E222A,
        textNormal = 0xFFE6EDF3,
        keyword = 0xFF00E5CC,
        function = 0xFF61AFEF,
        literal = 0xFF98C379,
        comment = 0xFF5C6370,
        operator = 0xFFBB9AF7,
        selectionBg = 0xFF1F2937,
        accent = 0xFF00E5CC,
    );

    companion object {
        private const val PREF_NAME = "zooz_editor_prefs"
        private const val KEY_THEME = "selected_editor_theme"

        fun loadSaved(context: Context): EditorTheme {
            val id = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
                .getString(KEY_THEME, DRACULA.id)
            return entries.firstOrNull { it.id == id } ?: DRACULA
        }

        fun save(context: Context, theme: EditorTheme) {
            context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE).edit {
                putString(KEY_THEME, theme.id)
            }
        }
    }
}

data class EditorThemeModel(
    val id: String,
    val displayName: String,
    val bg: Long,
    val currentLine: Long,
    val gutterText: Long,
    val divider: Long,
    val textNormal: Long,
    val keyword: Long,
    val function: Long,
    val literal: Long,
    val comment: Long,
    val operator: Long,
    val selectionBg: Long,
    val accent: Long,
    val isCustom: Boolean = false,
    val packageId: String = ""
) {
    companion object {
        fun fromEnum(theme: EditorTheme) = EditorThemeModel(
            id = theme.id,
            displayName = theme.displayName,
            bg = theme.bg,
            currentLine = theme.currentLine,
            gutterText = theme.gutterText,
            divider = theme.divider,
            textNormal = theme.textNormal,
            keyword = theme.keyword,
            function = theme.function,
            literal = theme.literal,
            comment = theme.comment,
            operator = theme.operator,
            selectionBg = theme.selectionBg,
            accent = theme.accent,
            isCustom = false
        )

        fun loadAll(context: Context): List<EditorThemeModel> {
            val list = EditorTheme.entries.map { fromEnum(it) }.toMutableList()
            val customThemes = com.nxc.zooz.editor.plugin.vsix.VsixThemeImporter.loadCustomThemes(context)
            for (c in customThemes) {
                list.add(
                    EditorThemeModel(
                        id = c.id,
                        displayName = c.displayName,
                        bg = c.bg,
                        currentLine = c.currentLine,
                        gutterText = c.gutterText,
                        divider = c.divider,
                        textNormal = c.textNormal,
                        keyword = c.keyword,
                        function = c.function,
                        literal = c.literal,
                        comment = c.comment,
                        operator = c.operator,
                        selectionBg = c.selectionBg,
                        accent = c.accent,
                        isCustom = true,
                        packageId = c.packageId
                    )
                )
            }
            return list
        }

        fun find(context: Context, id: String): EditorThemeModel {
            return loadAll(context).firstOrNull { it.id == id } ?: fromEnum(EditorTheme.DRACULA)
        }
    }
}
