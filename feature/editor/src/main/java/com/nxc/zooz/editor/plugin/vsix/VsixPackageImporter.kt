package com.nxc.zooz.editor.plugin.vsix

import android.content.Context
import org.json.JSONObject
import java.io.InputStream

data class VsixImportResult(
    val themesCount: Int,
    val snippetsCount: Int,
    val langConfigsCount: Int,
    val grammarsCount: Int,
    val importedThemeNames: List<String>
) {
    fun summaryMessage(): String {
        val parts = mutableListOf<String>()
        if (themesCount > 0) parts.add("$themesCount tema")
        if (snippetsCount > 0) parts.add("$snippetsCount snippet")
        if (langConfigsCount > 0) parts.add("$langConfigsCount config bahasa")
        if (grammarsCount > 0) parts.add("$grammarsCount grammar")
        if (parts.isEmpty()) {
            return "File .vsix ini tidak memuat tema warna atau snippet (ekstensi berbasis JS/Node belum didukung)."
        }
        return "Berhasil impor: ${parts.joinToString(", ")}"
    }
}

sealed class SingleJsonImportResult {
    data class Theme(val name: String) : SingleJsonImportResult()
    data class LanguageConfig(val langId: String) : SingleJsonImportResult()
    data class Grammar(val scopeName: String) : SingleJsonImportResult()
    data class Snippet(val count: Int) : SingleJsonImportResult()
    object Unrecognized : SingleJsonImportResult()
}

fun detectSingleJsonType(jsonStr: String): String {
    val cleaned = VsixPackageReader.stripJsonc(jsonStr)
    val jsonObj = try {
        JSONObject(cleaned)
    } catch (_: Exception) {
        return "unrecognized"
    }

    if (jsonObj.has("colors") || jsonObj.has("tokenColors")) {
        return "theme"
    }
    if (jsonObj.has("comments") || jsonObj.has("autoClosingPairs")) {
        return "language_config"
    }
    if (jsonObj.has("scopeName") && (jsonObj.has("patterns") || jsonObj.has("repository"))) {
        return "grammar"
    }

    var validSnippetCount = 0
    val keys = jsonObj.keys()
    while (keys.hasNext()) {
        val k = keys.next()
        val v = jsonObj.optJSONObject(k)
        if (v != null && v.has("prefix") && v.has("body")) {
            val prefix = v.opt("prefix")
            val body = v.opt("body")
            if (prefix != null && body != null) {
                validSnippetCount++
            }
        }
    }
    if (validSnippetCount > 0) {
        return "snippet"
    }

    return "unrecognized"
}

fun importSingleJson(context: Context, jsonStr: String, fallbackName: String): SingleJsonImportResult {
    val cleaned = VsixPackageReader.stripJsonc(jsonStr)
    val jsonObj = try {
        JSONObject(cleaned)
    } catch (_: Exception) {
        return SingleJsonImportResult.Unrecognized
    }

    when (detectSingleJsonType(jsonStr)) {
        "theme" -> {
            val name = VsixThemeImporter.importSingleTheme(context, jsonObj, fallbackName)
            return SingleJsonImportResult.Theme(name)
        }
        "language_config" -> {
            val langId = VsixLanguageConfigImporter.importSingleLanguageConfig(context, jsonObj, fallbackName)
            return SingleJsonImportResult.LanguageConfig(langId)
        }
        "grammar" -> {
            val scopeName = VsixGrammarImporter.importSingleGrammar(context, jsonObj, fallbackName)
            return SingleJsonImportResult.Grammar(scopeName)
        }
        "snippet" -> {
            val count = VsixSnippetImporter.importSingleSnippets(context, jsonObj, fallbackName)
            return SingleJsonImportResult.Snippet(count)
        }
        else -> {
            return SingleJsonImportResult.Unrecognized
        }
    }
}

object VsixPackageImporter {
    fun importVsix(context: Context, inputStream: InputStream): VsixImportResult {
        val entries = VsixPackageReader.readZipEntries(inputStream)

        var importedThemeNames = emptyList<String>()
        var snippetsCount = 0
        var langConfigsCount = 0
        var grammarsCount = 0

        try {
            importedThemeNames = VsixThemeImporter.importThemeFromEntries(context, entries)
        } catch (e: Exception) {
            val pkgJsonBytes = entries["extension/package.json"] ?: entries["package.json"]
            if (pkgJsonBytes == null) {
                throw e
            }
            val msg = e.message ?: ""
            if (!msg.contains("tidak memuat tema warna")) {
                throw e
            }
        }

        try {
            snippetsCount = VsixSnippetImporter.importSnippetsFromEntries(context, entries)
        } catch (_: Exception) {}

        try {
            langConfigsCount = VsixLanguageConfigImporter.importLanguageConfigsFromEntries(context, entries)
        } catch (_: Exception) {}

        try {
            grammarsCount = VsixGrammarImporter.importGrammarsFromEntries(context, entries)
        } catch (_: Exception) {}

        val themesCount = importedThemeNames.size
        if (themesCount == 0 && snippetsCount == 0 && langConfigsCount == 0 && grammarsCount == 0) {
            throw IllegalArgumentException("File .vsix ini tidak memuat tema warna (ekstensi berbasis JS/Node belum didukung).")
        }

        return VsixImportResult(themesCount, snippetsCount, langConfigsCount, grammarsCount, importedThemeNames)
    }
}
