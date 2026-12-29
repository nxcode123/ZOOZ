package com.nxc.zooz.editor.plugin.vsix

import android.content.Context
import android.util.Log
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.InputStream

data class AutoClosingPair(
    val open: String,
    val close: String
)

data class LanguageConfigItem(
    val languageId: String,
    val lineComment: String?,
    val autoClosingPairs: List<AutoClosingPair>
)

object VsixLanguageConfigImporter {
    private const val TAG = "VsixLanguageConfigImporter"

    fun importLanguageConfigs(context: Context, inputStream: InputStream): Int {
        val entries = VsixPackageReader.readZipEntries(inputStream)
        return importLanguageConfigsFromEntries(context, entries)
    }

    fun importLanguageConfigsFromEntries(context: Context, entries: Map<String, ByteArray>): Int {
        val pkgJsonBytes = entries["extension/package.json"] ?: entries["package.json"] ?: return 0
        val pkgJsonStr = VsixPackageReader.cleanJsonc(String(pkgJsonBytes, Charsets.UTF_8))
        val pkgObj = JSONObject(pkgJsonStr)

        val contributesObj = pkgObj.optJSONObject("contributes") ?: return 0
        val langsArr = contributesObj.optJSONArray("languages") ?: return 0

        val configDir = File(context.filesDir, "zooz_editor_langconfigs")
        if (!configDir.exists()) configDir.mkdirs()

        var count = 0

        for (i in 0 until langsArr.length()) {
            val langObj = langsArr.getJSONObject(i)
            val langId = langObj.optString("id", "")
            val configurationPath = langObj.optString("configuration", "")
            if (langId.isBlank() || configurationPath.isBlank()) continue

            val cleanPath = configurationPath.removePrefix("./")
            val configBytes = entries["extension/$cleanPath"] ?: entries[cleanPath] ?: continue

            try {
                val jsonStr = VsixPackageReader.cleanJsonc(String(configBytes, Charsets.UTF_8))
                val cObj = JSONObject(jsonStr)

                val commentsObj = cObj.optJSONObject("comments")
                val lineComment = if (commentsObj?.has("lineComment") == true) commentsObj.optString("lineComment") else null

                val pairsArr = cObj.optJSONArray("autoClosingPairs")
                val pairs = mutableListOf<AutoClosingPair>()
                if (pairsArr != null) {
                    for (j in 0 until pairsArr.length()) {
                        val pairItem = pairsArr.opt(j)
                        if (pairItem is JSONObject) {
                            val open = pairItem.optString("open", "")
                            val close = pairItem.optString("close", "")
                            if (open.isNotBlank() && close.isNotBlank()) {
                                pairs.add(AutoClosingPair(open, close))
                            }
                        } else if (pairItem is JSONArray && pairItem.length() >= 2) {
                            val open = pairItem.getString(0)
                            val close = pairItem.getString(1)
                            if (open.isNotBlank() && close.isNotBlank()) {
                                pairs.add(AutoClosingPair(open, close))
                            }
                        }
                    }
                }

                val item = LanguageConfigItem(langId, lineComment, pairs)
                val outFile = File(configDir, "$langId.json")
                outFile.writeText(JSONObject().apply {
                    put("languageId", item.languageId)
                    if (item.lineComment != null) put("lineComment", item.lineComment)
                    val jsonPairs = JSONArray()
                    for (p in item.autoClosingPairs) {
                        jsonPairs.put(JSONArray().put(p.open).put(p.close))
                    }
                    put("autoClosingPairs", jsonPairs)
                }.toString())
                count++
            } catch (e: Exception) {
                Log.e(TAG, "Failed to parse language config $configurationPath: ${e.message}", e)
            }
        }

        return count
    }

    fun loadLanguageConfig(context: Context, languageId: String): LanguageConfigItem? {
        val configDir = File(context.filesDir, "zooz_editor_langconfigs")
        val file = File(configDir, "$languageId.json")
        if (!file.exists()) return null
        try {
            val json = JSONObject(file.readText())
            val langId = json.optString("languageId", languageId)
            val lineComment = json.optString("lineComment", null).takeIf { !it.isNullOrBlank() }
            val pairsArr = json.optJSONArray("autoClosingPairs")
            val pairs = mutableListOf<AutoClosingPair>()
            if (pairsArr != null) {
                for (i in 0 until pairsArr.length()) {
                    val pArr = pairsArr.optJSONArray(i)
                    if (pArr != null && pArr.length() >= 2) {
                        pairs.add(AutoClosingPair(pArr.getString(0), pArr.getString(1)))
                    }
                }
            }
            return LanguageConfigItem(langId, lineComment, pairs)
        } catch (_: Exception) {
            return null
        }
    }

    fun importSingleLanguageConfig(context: Context, cObj: JSONObject, fallbackName: String): String {
        val langId = cObj.optString("id", cObj.optString("languageId", fallbackName))
        val commentsObj = cObj.optJSONObject("comments")
        val lineComment = if (commentsObj?.has("lineComment") == true) commentsObj.optString("lineComment") else null

        val pairsArr = cObj.optJSONArray("autoClosingPairs")
        val pairs = mutableListOf<AutoClosingPair>()
        if (pairsArr != null) {
            for (j in 0 until pairsArr.length()) {
                val pairItem = pairsArr.opt(j)
                if (pairItem is JSONObject) {
                    val open = pairItem.optString("open", "")
                    val close = pairItem.optString("close", "")
                    if (open.isNotBlank() && close.isNotBlank()) {
                        pairs.add(AutoClosingPair(open, close))
                    }
                } else if (pairItem is JSONArray && pairItem.length() >= 2) {
                    val open = pairItem.getString(0)
                    val close = pairItem.getString(1)
                    if (open.isNotBlank() && close.isNotBlank()) {
                        pairs.add(AutoClosingPair(open, close))
                    }
                }
            }
        }

        val item = LanguageConfigItem(langId, lineComment, pairs)
        val configDir = File(context.filesDir, "zooz_editor_langconfigs")
        if (!configDir.exists()) configDir.mkdirs()
        val outFile = File(configDir, "$langId.json")
        outFile.writeText(JSONObject().apply {
            put("languageId", item.languageId)
            if (item.lineComment != null) put("lineComment", item.lineComment)
            val jsonPairs = JSONArray()
            for (p in item.autoClosingPairs) {
                jsonPairs.put(JSONArray().put(p.open).put(p.close))
            }
            put("autoClosingPairs", jsonPairs)
        }.toString())
        return langId
    }
}
