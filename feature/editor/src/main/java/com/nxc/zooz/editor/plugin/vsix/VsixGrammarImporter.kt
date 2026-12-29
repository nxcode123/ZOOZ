package com.nxc.zooz.editor.plugin.vsix

import android.content.Context
import android.util.Log
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.InputStream

data class GrammarRuleModel(
    val languageId: String,
    val scopeName: String,
    val keywords: List<String>,
    val lineCommentPrefix: String?,
    val packageId: String
) {
    fun toJson(): JSONObject {
        return JSONObject().apply {
            put("languageId", languageId)
            put("scopeName", scopeName)
            put("keywords", JSONArray(keywords))
            if (lineCommentPrefix != null) put("lineCommentPrefix", lineCommentPrefix)
            put("packageId", packageId)
        }
    }

    companion object {
        fun fromJson(json: JSONObject): GrammarRuleModel {
            val kwArr = json.optJSONArray("keywords")
            val kws = mutableListOf<String>()
            if (kwArr != null) {
                for (i in 0 until kwArr.length()) {
                    kws.add(kwArr.getString(i))
                }
            }
            return GrammarRuleModel(
                languageId = json.optString("languageId", "text"),
                scopeName = json.optString("scopeName", ""),
                keywords = kws,
                lineCommentPrefix = if (json.has("lineCommentPrefix")) json.optString("lineCommentPrefix") else null,
                packageId = json.optString("packageId", "")
            )
        }
    }
}

object VsixGrammarImporter {
    private const val TAG = "VsixGrammarImporter"

    fun importGrammars(context: Context, inputStream: InputStream): Int {
        val entries = VsixPackageReader.readZipEntries(inputStream)
        return importGrammarsFromEntries(context, entries)
    }

    fun importGrammarsFromEntries(context: Context, entries: Map<String, ByteArray>): Int {
        val pkgJsonBytes = entries["extension/package.json"] ?: entries["package.json"] ?: return 0
        val pkgJsonStr = VsixPackageReader.cleanJsonc(String(pkgJsonBytes, Charsets.UTF_8))
        val pkgObj = JSONObject(pkgJsonStr)
        val publisher = pkgObj.optString("publisher", "unknown")
        val name = pkgObj.optString("name", "extension")
        val packageId = "$publisher.$name"

        val contributesObj = pkgObj.optJSONObject("contributes") ?: return 0
        val grammarsArr = contributesObj.optJSONArray("grammars") ?: return 0

        val grammarDir = File(context.filesDir, "zooz_editor_grammars")
        if (!grammarDir.exists()) grammarDir.mkdirs()

        var count = 0

        for (i in 0 until grammarsArr.length()) {
            val gObj = grammarsArr.getJSONObject(i)
            val langId = gObj.optString("language", "text")
            val scopeName = gObj.optString("scopeName", "")
            val path = gObj.optString("path", "")

            if (path.isBlank()) continue
            // Gracefully skip XML plist format (*.tmLanguage) without error
            if (path.endsWith(".tmLanguage", ignoreCase = true) && !path.endsWith(".json", ignoreCase = true)) {
                Log.d(TAG, "Skipping XML plist grammar (not JSON/JSONC): $path")
                continue
            }

            val cleanPath = path.removePrefix("./")
            val grammarBytes = entries["extension/$cleanPath"] ?: entries[cleanPath] ?: continue

            try {
                val jsonStr = VsixPackageReader.cleanJsonc(String(grammarBytes, Charsets.UTF_8))
                val gJson = JSONObject(jsonStr)

                val keywords = mutableSetOf<String>()
                var lineCommentPrefix: String? = null

                extractRulesFromJson(gJson, keywords) { foundComment ->
                    if (lineCommentPrefix == null) lineCommentPrefix = foundComment
                }

                if (keywords.isEmpty()) {
                    keywords.addAll(listOf("if", "else", "return", "function", "const", "let", "var", "class", "import", "export"))
                }

                val ruleModel = GrammarRuleModel(
                    languageId = langId,
                    scopeName = scopeName,
                    keywords = keywords.toList(),
                    lineCommentPrefix = lineCommentPrefix ?: "//",
                    packageId = packageId
                )

                val outFile = File(grammarDir, "$langId.json")
                outFile.writeText(ruleModel.toJson().toString())
                count++
            } catch (e: Exception) {
                Log.e(TAG, "Failed to parse grammar file $path: ${e.message}", e)
            }
        }

        return count
    }

    private fun extractRulesFromJson(obj: JSONObject, keywords: MutableSet<String>, onCommentFound: (String) -> Unit) {
        val name = obj.optString("name", "")
        val match = obj.optString("match", "")

        if (name.contains("keyword", ignoreCase = true) || name.contains("storage", ignoreCase = true)) {
            extractWordsFromRegex(match, keywords)
        }
        if (name.contains("comment.line", ignoreCase = true)) {
            if (match.contains("//")) onCommentFound("//")
            else if (match.contains("#")) onCommentFound("#")
            else if (match.contains(";")) onCommentFound(";")
        }

        val patterns = obj.optJSONArray("patterns")
        if (patterns != null) {
            for (i in 0 until patterns.length()) {
                val p = patterns.optJSONObject(i)
                if (p != null) {
                    extractRulesFromJson(p, keywords, onCommentFound)
                }
            }
        }

        val repository = obj.optJSONObject("repository")
        if (repository != null) {
            val keys = repository.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                val rObj = repository.optJSONObject(k)
                if (rObj != null) {
                    extractRulesFromJson(rObj, keywords, onCommentFound)
                }
            }
        }
    }

    private fun extractWordsFromRegex(matchStr: String, keywords: MutableSet<String>) {
        if (matchStr.isBlank()) return
        val inner = if (matchStr.contains("(") && matchStr.contains(")")) {
            matchStr.substringAfter("(").substringBeforeLast(")")
        } else {
            matchStr
        }
        val parts = inner.split("|")
        for (part in parts) {
            val clean = part.trim().replace("\\\\", "").replace("\\", "").replace("(", "").replace(")", "")
            if (clean.isNotBlank() && clean.length > 1 && clean.all { it.isLetterOrDigit() || it == '_' }) {
                keywords.add(clean)
            }
        }
    }

    fun loadGrammar(context: Context, languageId: String): GrammarRuleModel? {
        val grammarDir = File(context.filesDir, "zooz_editor_grammars")
        val file = File(grammarDir, "$languageId.json")
        if (!file.exists()) return null
        return try {
            val json = JSONObject(file.readText())
            GrammarRuleModel.fromJson(json)
        } catch (_: Exception) {
            null
        }
    }

    fun deleteGrammarsByPackage(context: Context, packageId: String) {
        val grammarDir = File(context.filesDir, "zooz_editor_grammars")
        if (grammarDir.exists() && grammarDir.isDirectory) {
            grammarDir.listFiles { file -> file.extension == "json" }?.forEach { file ->
                try {
                    val json = JSONObject(file.readText())
                    if (json.optString("packageId") == packageId) {
                        file.delete()
                    }
                } catch (_: Exception) {}
            }
        }
    }

    fun importSingleGrammar(context: Context, gJson: JSONObject, fallbackName: String): String {
        val langId = gJson.optString("language", gJson.optString("id", fallbackName))
        val scopeName = gJson.optString("scopeName", "source.$fallbackName")

        val keywords = mutableSetOf<String>()
        var lineCommentPrefix: String? = null

        extractRulesFromJson(gJson, keywords) { foundComment ->
            if (lineCommentPrefix == null) lineCommentPrefix = foundComment
        }

        if (keywords.isEmpty()) {
            keywords.addAll(listOf("if", "else", "return", "function", "const", "let", "var", "class", "import", "export"))
        }

        val ruleModel = GrammarRuleModel(
            languageId = langId,
            scopeName = scopeName,
            keywords = keywords.toList(),
            lineCommentPrefix = lineCommentPrefix ?: "//",
            packageId = "single-json"
        )

        val grammarDir = File(context.filesDir, "zooz_editor_grammars")
        if (!grammarDir.exists()) grammarDir.mkdirs()
        val outFile = File(grammarDir, "$langId.json")
        outFile.writeText(ruleModel.toJson().toString())
        return scopeName
    }
}
