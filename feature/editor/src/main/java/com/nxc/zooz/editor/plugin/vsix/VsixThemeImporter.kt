package com.nxc.zooz.editor.plugin.vsix

import android.content.Context
import android.util.Log
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.InputStream

data class CustomThemeModel(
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
    val isCustom: Boolean = true,
    val packageId: String = ""
) {
    fun toJson(): JSONObject {
        return JSONObject().apply {
            put("id", id)
            put("displayName", displayName)
            put("bg", bg)
            put("currentLine", currentLine)
            put("gutterText", gutterText)
            put("divider", divider)
            put("textNormal", textNormal)
            put("keyword", keyword)
            put("function", function)
            put("literal", literal)
            put("comment", comment)
            put("operator", operator)
            put("selectionBg", selectionBg)
            put("accent", accent)
            put("packageId", packageId)
        }
    }

    companion object {
        fun fromJson(json: JSONObject): CustomThemeModel {
            return CustomThemeModel(
                id = json.optString("id", "custom_theme"),
                displayName = json.optString("displayName", "Custom Theme"),
                bg = json.optLong("bg", 0xFF1E1E2EL),
                currentLine = json.optLong("currentLine", 0xFF2A2B3DL),
                gutterText = json.optLong("gutterText", 0xFF6C7086L),
                divider = json.optLong("divider", 0xFF313244L),
                textNormal = json.optLong("textNormal", 0xFFCDD6F4L),
                keyword = json.optLong("keyword", 0xFFCBA6F7L),
                function = json.optLong("function", 0xFF89B4FAL),
                literal = json.optLong("literal", 0xFFA6E3A1L),
                comment = json.optLong("comment", 0xFF6C7086L),
                operator = json.optLong("operator", 0xFF94E2D5L),
                selectionBg = json.optLong("selectionBg", 0xFF45475AL),
                accent = json.optLong("accent", 0xFFCBA6F7L),
                isCustom = true,
                packageId = json.optString("packageId", "")
            )
        }
    }
}

object VsixThemeImporter {
    private const val TAG = "VsixThemeImporter"

    fun parseColor(colorStr: String?, defaultColor: Long): Long {
        if (colorStr.isNullOrBlank()) return defaultColor
        return try {
            var clean = colorStr.trim()
            if (clean.startsWith("#")) {
                clean = clean.substring(1)
            }
            if (clean.length == 6) {
                "FF$clean".toLong(16)
            } else if (clean.length == 8) {
                clean.toLong(16)
            } else {
                defaultColor
            }
        } catch (_: Exception) {
            defaultColor
        }
    }

    fun importTheme(context: Context, inputStream: InputStream): List<String> {
        val entries = VsixPackageReader.readZipEntries(inputStream)
        return importThemeFromEntries(context, entries)
    }

    fun importThemeFromEntries(context: Context, entries: Map<String, ByteArray>): List<String> {
        val pkgJsonBytes = entries["extension/package.json"] ?: entries["package.json"]
            ?: throw IllegalArgumentException("File .vsix tidak valid: package.json tidak ditemukan.")

        val pkgJsonStr = VsixPackageReader.cleanJsonc(String(pkgJsonBytes, Charsets.UTF_8))
        val pkgObj = JSONObject(pkgJsonStr)
        val publisher = pkgObj.optString("publisher", "unknown")
        val name = pkgObj.optString("name", "extension")
        val packageId = "$publisher.$name"

        val contributesObj = pkgObj.optJSONObject("contributes")
        val themesArr = contributesObj?.optJSONArray("themes")

        if (themesArr == null || themesArr.length() == 0) {
            throw IllegalArgumentException("File .vsix ini tidak memuat tema warna (ekstensi berbasis JS/Node belum didukung).")
        }

        val importedNames = mutableListOf<String>()
        val themesDir = File(context.filesDir, "zooz_editor_themes")
        if (!themesDir.exists()) themesDir.mkdirs()

        for (i in 0 until themesArr.length()) {
            val themeObj = themesArr.getJSONObject(i)
            val label = themeObj.optString("label", "Custom Theme $i")
            val uiTheme = themeObj.optString("uiTheme", "vs-dark")
            val path = themeObj.optString("path", "")

            val isLight = uiTheme.contains("light", ignoreCase = true) || uiTheme == "vs"

            val defaultBg = if (isLight) 0xFFFFFFFFL else 0xFF1E1E2EL
            val defaultCurrentLine = if (isLight) 0xFFF0F0F0L else 0xFF2A2B3DL
            val defaultGutter = if (isLight) 0xFF8C8C8CL else 0xFF6C7086L
            val defaultDivider = if (isLight) 0xFFE0E0E0L else 0xFF313244L
            val defaultText = if (isLight) 0xFF000000L else 0xFFCDD6F4L
            val defaultKeyword = if (isLight) 0xFF0033B3L else 0xFFCBA6F7L
            val defaultFunction = if (isLight) 0xFF7A5CCAL else 0xFF89B4FAL
            val defaultLiteral = if (isLight) 0xFF067D17L else 0xFFA6E3A1L
            val defaultComment = if (isLight) 0xFF8C8C8CL else 0xFF6C7086L
            val defaultOperator = if (isLight) 0xFF383838L else 0xFF94E2D5L
            val defaultSelection = if (isLight) 0xFFB3D7FFL else 0xFF45475AL
            val defaultAccent = defaultKeyword

            var bg = defaultBg
            var currentLine = defaultCurrentLine
            var gutterText = defaultGutter
            var divider = defaultDivider
            var textNormal = defaultText
            var keyword = defaultKeyword
            var function = defaultFunction
            var literal = defaultLiteral
            var comment = defaultComment
            var operator = defaultOperator
            var selectionBg = defaultSelection
            val accent = defaultAccent

            if (path.isNotBlank()) {
                val cleanPath = path.removePrefix("./")
                val themeBytes = entries["extension/$cleanPath"] ?: entries[cleanPath]
                if (themeBytes != null) {
                    try {
                        val themeJsonStr = VsixPackageReader.cleanJsonc(String(themeBytes, Charsets.UTF_8))
                        val tObj = JSONObject(themeJsonStr)
                        val colorsObj = tObj.optJSONObject("colors")
                        if (colorsObj != null) {
                            bg = parseColor(colorsObj.optString("editor.background"), defaultBg)
                            currentLine = parseColor(colorsObj.optString("editor.lineHighlightBackground"), defaultCurrentLine)
                            gutterText = parseColor(colorsObj.optString("editorLineNumber.foreground"), defaultGutter)
                            divider = parseColor(colorsObj.optString("editorRuler.foreground"), defaultDivider)
                            textNormal = parseColor(colorsObj.optString("editor.foreground"), defaultText)
                            keyword = parseColor(colorsObj.optString("editorCursor.foreground"), defaultKeyword)
                            selectionBg = parseColor(colorsObj.optString("editor.selectionBackground"), defaultSelection)
                        }

                        val tokenColorsArr = tObj.optJSONArray("tokenColors")
                        if (tokenColorsArr != null) {
                            for (j in 0 until tokenColorsArr.length()) {
                                val tc = tokenColorsArr.optJSONObject(j) ?: continue
                                val settings = tc.optJSONObject("settings") ?: continue
                                val fg = parseColor(settings.optString("foreground"), -1L)
                                if (fg == -1L) continue

                                val scope = tc.opt("scope")
                                val scopes = when (scope) {
                                    is String -> listOf(scope)
                                    is JSONArray -> (0 until scope.length()).map { scope.getString(it) }
                                    else -> emptyList()
                                }

                                for (s in scopes) {
                                    val lower = s.lowercase()
                                    if (lower.contains("comment")) comment = fg
                                    else if (lower.contains("string")) literal = fg
                                    else if (lower.contains("keyword") || lower.contains("storage")) keyword = fg
                                    else if (lower.contains("constant") || lower.contains("number")) literal = fg
                                    else if (lower.contains("entity.name.function") || lower.contains("support.function")) function = fg
                                    else if (lower.contains("entity.name.type") || lower.contains("support.type")) function = fg
                                    else if (lower.contains("operator") || lower.contains("punctuation")) operator = fg
                                }
                            }
                        }
                    } catch (e: Exception) {
                        Log.e(TAG, "Failed to parse theme file $path: ${e.message}", e)
                    }
                }
            }

            val themeId = "custom_${packageId}_${label.lowercase().replace(Regex("[^a-z0-9]"), "_")}"
            val customTheme = CustomThemeModel(
                id = themeId,
                displayName = label,
                bg = bg,
                currentLine = currentLine,
                gutterText = gutterText,
                divider = divider,
                textNormal = textNormal,
                keyword = keyword,
                function = function,
                literal = literal,
                comment = comment,
                operator = operator,
                selectionBg = selectionBg,
                accent = accent,
                isCustom = true,
                packageId = packageId
            )

            val outFile = File(themesDir, "$themeId.json")
            outFile.writeText(customTheme.toJson().toString())
            importedNames.add(label)
        }

        return importedNames
    }

    fun importSingleTheme(context: Context, tObj: JSONObject, fallbackName: String): String {
        val label = tObj.optString("name", tObj.optString("label", fallbackName))
        val uiTheme = tObj.optString("uiTheme", "vs-dark")
        val isLight = uiTheme.contains("light", ignoreCase = true) || uiTheme == "vs"

        val defaultBg = if (isLight) 0xFFFFFFFFL else 0xFF1E1E2EL
        val defaultCurrentLine = if (isLight) 0xFFF0F0F0L else 0xFF2A2B3DL
        val defaultGutter = if (isLight) 0xFF8C8C8CL else 0xFF6C7086L
        val defaultDivider = if (isLight) 0xFFE0E0E0L else 0xFF313244L
        val defaultText = if (isLight) 0xFF000000L else 0xFFCDD6F4L
        val defaultKeyword = if (isLight) 0xFF0033B3L else 0xFFCBA6F7L
        val defaultFunction = if (isLight) 0xFF7A5CCAL else 0xFF89B4FAL
        val defaultLiteral = if (isLight) 0xFF067D17L else 0xFFA6E3A1L
        val defaultComment = if (isLight) 0xFF8C8C8CL else 0xFF6C7086L
        val defaultOperator = if (isLight) 0xFF383838L else 0xFF94E2D5L
        val defaultSelection = if (isLight) 0xFFB3D7FFL else 0xFF45475AL
        val defaultAccent = defaultKeyword

        var bg = defaultBg
        var currentLine = defaultCurrentLine
        var gutterText = defaultGutter
        var divider = defaultDivider
        var textNormal = defaultText
        var keyword = defaultKeyword
        var function = defaultFunction
        var literal = defaultLiteral
        var comment = defaultComment
        var operator = defaultOperator
        var selectionBg = defaultSelection
        val accent = defaultAccent

        val colorsObj = tObj.optJSONObject("colors")
        if (colorsObj != null) {
            bg = parseColor(colorsObj.optString("editor.background"), defaultBg)
            currentLine = parseColor(colorsObj.optString("editor.lineHighlightBackground"), defaultCurrentLine)
            gutterText = parseColor(colorsObj.optString("editorLineNumber.foreground"), defaultGutter)
            divider = parseColor(colorsObj.optString("editorRuler.foreground"), defaultDivider)
            textNormal = parseColor(colorsObj.optString("editor.foreground"), defaultText)
            keyword = parseColor(colorsObj.optString("editorCursor.foreground"), defaultKeyword)
            selectionBg = parseColor(colorsObj.optString("editor.selectionBackground"), defaultSelection)
        }

        val tokenColorsArr = tObj.optJSONArray("tokenColors")
        if (tokenColorsArr != null) {
            for (j in 0 until tokenColorsArr.length()) {
                val tc = tokenColorsArr.optJSONObject(j) ?: continue
                val settings = tc.optJSONObject("settings") ?: continue
                val fg = parseColor(settings.optString("foreground"), -1L)
                if (fg == -1L) continue

                val scope = tc.opt("scope")
                val scopes = when (scope) {
                    is String -> listOf(scope)
                    is JSONArray -> (0 until scope.length()).map { scope.getString(it) }
                    else -> emptyList()
                }

                for (s in scopes) {
                    val lower = s.lowercase()
                    if (lower.contains("comment")) comment = fg
                    else if (lower.contains("string")) literal = fg
                    else if (lower.contains("keyword") || lower.contains("storage")) keyword = fg
                    else if (lower.contains("constant") || lower.contains("number")) literal = fg
                    else if (lower.contains("entity.name.function") || lower.contains("support.function")) function = fg
                    else if (lower.contains("entity.name.type") || lower.contains("support.type")) function = fg
                    else if (lower.contains("operator") || lower.contains("punctuation")) operator = fg
                }
            }
        }

        val themeId = "custom_json_${fallbackName.lowercase().replace(Regex("[^a-z0-9]"), "_")}"
        val customTheme = CustomThemeModel(
            id = themeId,
            displayName = label,
            bg = bg,
            currentLine = currentLine,
            gutterText = gutterText,
            divider = divider,
            textNormal = textNormal,
            keyword = keyword,
            function = function,
            literal = literal,
            comment = comment,
            operator = operator,
            selectionBg = selectionBg,
            accent = accent,
            isCustom = true,
            packageId = "single-json"
        )

        val themesDir = File(context.filesDir, "zooz_editor_themes")
        if (!themesDir.exists()) themesDir.mkdirs()
        val outFile = File(themesDir, "$themeId.json")
        outFile.writeText(customTheme.toJson().toString())
        return label
    }

    fun loadCustomThemes(context: Context): List<CustomThemeModel> {
        val list = mutableListOf<CustomThemeModel>()
        val themesDir = File(context.filesDir, "zooz_editor_themes")
        if (themesDir.exists() && themesDir.isDirectory) {
            themesDir.listFiles { file -> file.extension == "json" }?.forEach { file ->
                try {
                    val json = JSONObject(file.readText())
                    list.add(CustomThemeModel.fromJson(json))
                } catch (e: Exception) {
                    Log.e(TAG, "Failed to load custom theme ${file.name}: ${e.message}", e)
                }
            }
        }
        return list
    }

    fun deleteCustomTheme(context: Context, themeId: String): Boolean {
        val themesDir = File(context.filesDir, "zooz_editor_themes")
        val file = File(themesDir, "$themeId.json")
        if (file.exists()) {
            return file.delete()
        }
        return false
    }

    fun deleteThemesByPackage(context: Context, packageId: String) {
        val themesDir = File(context.filesDir, "zooz_editor_themes")
        if (themesDir.exists() && themesDir.isDirectory) {
            themesDir.listFiles { file -> file.extension == "json" }?.forEach { file ->
                try {
                    val json = JSONObject(file.readText())
                    if (json.optString("packageId") == packageId) {
                        file.delete()
                    }
                } catch (_: Exception) {}
            }
        }
    }
}
