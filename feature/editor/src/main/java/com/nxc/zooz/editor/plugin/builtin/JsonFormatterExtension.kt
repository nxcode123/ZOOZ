package com.nxc.zooz.editor.plugin.builtin

import com.nxc.zooz.editor.plugin.api.*
import com.nxc.zooz.editor.plugin.hooks.EditorHookEvent
import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONTokener

class JsonFormatterExtension : EditorPlugin {
    override val manifest = ExtensionManifest(
        id = "zooz.json-formatter",
        name = "JSON Formatter",
        version = "1.0.0",
        description = "Pretty-prints JSON with 2 spaces and validates syntax",
        activationEvents = listOf("onLanguage:json"),
        contributes = ExtensionContributions(
            commands = listOf(
                ExtensionCommand(
                    id = "zooz.json-formatter.format",
                    title = "Format JSON",
                    category = "JSON"
                )
            ),
            formatterCommand = "jq ."
        ),
        isBuiltin = true
    )

    override fun onCommand(commandId: String, context: ExtensionContext): Boolean {
        if (commandId == "zooz.json-formatter.format") {
            val text = context.getText()
            if (text.isBlank()) {
                context.showStatusMessage("JSON kosong")
                return true
            }

            var formatted: String? = null
            val formatterCmd = manifest.contributes.formatterCommand
            if (!formatterCmd.isNullOrBlank()) {
                val result = context.runContainerCommand(formatterCmd, text)
                if (!result.isNullOrBlank() && !result.contains("error", ignoreCase = true)) {
                    formatted = result.trim()
                }
            }

            if (formatted == null) {
                try {
                    val tokener = JSONTokener(text)
                    val nextChar = tokener.nextClean()
                    tokener.back()
                    formatted = when (nextChar) {
                        '{' -> JSONObject(text).toString(2)
                        '[' -> JSONArray(text).toString(2)
                        else -> {
                            context.showStatusMessage("Format JSON tidak valid: bukan objek atau array")
                            return false
                        }
                    }
                } catch (e: Exception) {
                    context.showStatusMessage("Syntax Error JSON: ${e.localizedMessage}")
                    return false
                }
            }

            if (formatted != null) {
                context.formatDocument(formatted)
                context.showStatusMessage("JSON berhasil diformat (2 spasi)")
            }
            return true
        }
        return false
    }
}
