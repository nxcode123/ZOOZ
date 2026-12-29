package com.nxc.zooz.editor.plugin.vsix

import android.content.Context
import android.util.Log
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.InputStream

data class SnippetItem(
    val prefix: List<String>,
    val body: String,
    val description: String,
    val language: String
)

data class SnippetExpansionResult(
    val expandedText: String,
    val cursorOffsetFromStart: Int
)

object VsixSnippetImporter {
    private const val TAG = "VsixSnippetImporter"

    fun importSnippets(context: Context, inputStream: InputStream): Int {
        val entries = VsixPackageReader.readZipEntries(inputStream)
        return importSnippetsFromEntries(context, entries)
    }

    fun importSnippetsFromEntries(context: Context, entries: Map<String, ByteArray>): Int {
        val pkgJsonBytes = entries["extension/package.json"] ?: entries["package.json"] ?: return 0
        val pkgJsonStr = VsixPackageReader.cleanJsonc(String(pkgJsonBytes, Charsets.UTF_8))
        val pkgObj = JSONObject(pkgJsonStr)
        val publisher = pkgObj.optString("publisher", "unknown")
        val name = pkgObj.optString("name", "extension")
        val packageId = "$publisher.$name"

        val contributesObj = pkgObj.optJSONObject("contributes") ?: return 0
        val snippetsArr = contributesObj.optJSONArray("snippets") ?: return 0

        val snippetsDir = File(context.filesDir, "zooz_editor_snippets")
        if (!snippetsDir.exists()) snippetsDir.mkdirs()

        var totalImported = 0
        val allSnippets = mutableListOf<SnippetItem>()

        for (i in 0 until snippetsArr.length()) {
            val sObj = snippetsArr.getJSONObject(i)
            val language = sObj.optString("language", "text")
            val path = sObj.optString("path", "")
            if (path.isBlank()) continue

            val cleanPath = path.removePrefix("./")
            val snippetBytes = entries["extension/$cleanPath"] ?: entries[cleanPath] ?: continue

            try {
                val snippetJsonStr = VsixPackageReader.cleanJsonc(String(snippetBytes, Charsets.UTF_8))
                val snippetMap = JSONObject(snippetJsonStr)
                val keys = snippetMap.keys()
                while (keys.hasNext()) {
                    val key = keys.next()
                    val snippetObj = snippetMap.optJSONObject(key) ?: continue

                    val prefixVal = snippetObj.opt("prefix")
                    val prefixes = mutableListOf<String>()
                    when (prefixVal) {
                        is String -> prefixes.add(prefixVal)
                        is JSONArray -> {
                            for (j in 0 until prefixVal.length()) {
                                prefixes.add(prefixVal.getString(j))
                            }
                        }
                    }

                    val bodyVal = snippetObj.opt("body")
                    val bodyStr = when (bodyVal) {
                        is String -> bodyVal
                        is JSONArray -> {
                            val lines = mutableListOf<String>()
                            for (j in 0 until bodyVal.length()) {
                                lines.add(bodyVal.getString(j))
                            }
                            lines.joinToString("\n")
                        }
                        else -> ""
                    }

                    val description = snippetObj.optString("description", key)
                    if (prefixes.isNotEmpty() && bodyStr.isNotEmpty()) {
                        allSnippets.add(SnippetItem(prefixes, bodyStr, description, language))
                        totalImported++
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "Failed to parse snippet file $path: ${e.message}", e)
            }
        }

        if (allSnippets.isNotEmpty()) {
            val outFile = File(snippetsDir, "$packageId.json")
            val jsonArray = JSONArray()
            for (snip in allSnippets) {
                jsonArray.put(JSONObject().apply {
                    put("language", snip.language)
                    put("prefix", JSONArray(snip.prefix))
                    put("body", snip.body)
                    put("description", snip.description)
                })
            }
            outFile.writeText(jsonArray.toString())
        }

        return totalImported
    }

    fun loadAllSnippets(context: Context): List<SnippetItem> {
        val list = mutableListOf<SnippetItem>()
        val snippetsDir = File(context.filesDir, "zooz_editor_snippets")
        if (snippetsDir.exists() && snippetsDir.isDirectory) {
            snippetsDir.listFiles { file -> file.extension == "json" }?.forEach { file ->
                try {
                    val jsonArray = JSONArray(file.readText())
                    for (i in 0 until jsonArray.length()) {
                        val obj = jsonArray.getJSONObject(i)
                        val language = obj.optString("language", "text")
                        val prefArr = obj.optJSONArray("prefix")
                        val prefixes = mutableListOf<String>()
                        if (prefArr != null) {
                            for (j in 0 until prefArr.length()) {
                                prefixes.add(prefArr.getString(j))
                            }
                        }
                        val body = obj.optString("body", "")
                        val description = obj.optString("description", "")
                        if (prefixes.isNotEmpty() && body.isNotEmpty()) {
                            list.add(SnippetItem(prefixes, body, description, language))
                        }
                    }
                } catch (e: Exception) {
                    Log.e(TAG, "Failed to load snippets file ${file.name}: ${e.message}", e)
                }
            }
        }
        return list
    }

    fun deleteSnippetsByPackage(context: Context, packageId: String) {
        val snippetsDir = File(context.filesDir, "zooz_editor_snippets")
        val file = File(snippetsDir, "$packageId.json")
        if (file.exists()) file.delete()
    }

    fun importSingleSnippets(context: Context, snippetMap: JSONObject, fallbackName: String): Int {
        val snippetsDir = File(context.filesDir, "zooz_editor_snippets")
        if (!snippetsDir.exists()) snippetsDir.mkdirs()

        val allSnippets = mutableListOf<SnippetItem>()
        val keys = snippetMap.keys()
        while (keys.hasNext()) {
            val key = keys.next()
            val snippetObj = snippetMap.optJSONObject(key) ?: continue

            val prefixVal = snippetObj.opt("prefix")
            val prefixes = mutableListOf<String>()
            when (prefixVal) {
                is String -> prefixes.add(prefixVal)
                is JSONArray -> {
                    for (j in 0 until prefixVal.length()) {
                        prefixes.add(prefixVal.getString(j))
                    }
                }
            }

            val bodyVal = snippetObj.opt("body")
            val bodyStr = when (bodyVal) {
                is String -> bodyVal
                is JSONArray -> {
                    val lines = mutableListOf<String>()
                    for (j in 0 until bodyVal.length()) {
                        lines.add(bodyVal.getString(j))
                    }
                    lines.joinToString("\n")
                }
                else -> ""
            }

            val description = snippetObj.optString("description", key)
            val language = snippetObj.optString("scope", fallbackName)
            if (prefixes.isNotEmpty() && bodyStr.isNotEmpty()) {
                allSnippets.add(SnippetItem(prefixes, bodyStr, description, language))
            }
        }

        if (allSnippets.isNotEmpty()) {
            val outFile = File(snippetsDir, "$fallbackName.json")
            val jsonArray = JSONArray()
            for (snip in allSnippets) {
                jsonArray.put(JSONObject().apply {
                    put("language", snip.language)
                    put("prefix", JSONArray(snip.prefix))
                    put("body", snip.body)
                    put("description", snip.description)
                })
            }
            outFile.writeText(jsonArray.toString())
        }

        return allSnippets.size
    }

    fun expandSnippet(body: String): SnippetExpansionResult {
        var text = body
        var cursorOffset = text.indexOf("\$0")
        if (cursorOffset >= 0) {
            text = text.replace("\$0", "")
        } else {
            cursorOffset = text.length
        }
        text = text.replace(Regex("\\$\\{(\\d+):(.*?\\b|.*?)\\}")) { match ->
            match.groupValues[2]
        }
        text = text.replace(Regex("\\$\\d+"), "")
        return SnippetExpansionResult(text, cursorOffset)
    }
}
