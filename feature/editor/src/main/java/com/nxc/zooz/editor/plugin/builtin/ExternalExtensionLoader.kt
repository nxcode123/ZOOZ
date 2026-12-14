package com.nxc.zooz.editor.plugin.builtin

import android.content.Context
import android.os.Environment
import android.util.Log
import com.nxc.zooz.editor.plugin.api.*
import org.json.JSONObject
import java.io.File

class ExternalExtension(
    override val manifest: ExtensionManifest,
    private val extensionDir: File
) : EditorPlugin {

    override fun onCommand(commandId: String, context: ExtensionContext): Boolean {
        val cmd = manifest.contributes.commands.find { it.id == commandId } ?: return false
        val formatter = manifest.contributes.formatterCommand
        val text = context.getText()
        if (!formatter.isNullOrBlank() && text.isNotBlank()) {
            val output = context.runContainerCommand(formatter, text)
            if (!output.isNullOrBlank()) {
                context.formatDocument(output)
                context.showStatusMessage("External formatter '${manifest.name}' executed")
                return true
            }
        }
        context.showStatusMessage("Executed command: ${cmd.title}")
        return true
    }
}

object ExternalExtensionLoader {
    private const val TAG = "ExternalExtensionLoader"

    fun loadExternalExtensions(context: Context): List<EditorPlugin> {
        val plugins = mutableListOf<EditorPlugin>()
        val extDirs = mutableListOf<File>()

        val internalExtDir = File(context.filesDir, "extensions")
        if (internalExtDir.exists() && internalExtDir.isDirectory) {
            internalExtDir.listFiles()?.forEach { if (it.isDirectory) extDirs.add(it) }
        }

        val externalExtDir = File(Environment.getExternalStorageDirectory(), "ZOOZ/extensions")
        if (externalExtDir.exists() && externalExtDir.isDirectory) {
            externalExtDir.listFiles()?.forEach { if (it.isDirectory) extDirs.add(it) }
        }

        for (dir in extDirs) {
            val manifestFile = File(dir, "manifest.json")
            if (manifestFile.exists() && manifestFile.isFile) {
                try {
                    val jsonStr = manifestFile.readText()
                    val obj = JSONObject(jsonStr)
                    val id = obj.optString("id", dir.name)
                    val name = obj.optString("name", id)
                    val version = obj.optString("version", "1.0.0")
                    val description = obj.optString("description", "")

                    val actEventsArr = obj.optJSONArray("activationEvents")
                    val activationEvents = mutableListOf<String>()
                    if (actEventsArr != null) {
                        for (i in 0 until actEventsArr.length()) {
                            activationEvents.add(actEventsArr.getString(i))
                        }
                    } else {
                        activationEvents.add("*")
                    }

                    val contributesObj = obj.optJSONObject("contributes")
                    val snippets = mutableMapOf<String, String>()
                    val commands = mutableListOf<ExtensionCommand>()
                    var formatterCommand: String? = null

                    if (contributesObj != null) {
                        val snippetsObj = contributesObj.optJSONObject("snippets")
                        if (snippetsObj != null) {
                            val keys = snippetsObj.keys()
                            while (keys.hasNext()) {
                                val k = keys.next()
                                snippets[k] = snippetsObj.getString(k)
                            }
                        }

                        val cmdsArr = contributesObj.optJSONArray("commands")
                        if (cmdsArr != null) {
                            for (i in 0 until cmdsArr.length()) {
                                val cObj = cmdsArr.getJSONObject(i)
                                val category = if (cObj.has("category")) cObj.optString("category") else null
                                commands.add(
                                    ExtensionCommand(
                                        id = cObj.optString("id", "$id.command.$i"),
                                        title = cObj.optString("title", "Command $i"),
                                        category = category
                                    )
                                )
                            }
                        }

                        formatterCommand = contributesObj.optString("formatterCommand", null).takeIf { !it.isNullOrBlank() }
                    }

                    val manifest = ExtensionManifest(
                        id = id,
                        name = name,
                        version = version,
                        description = description,
                        activationEvents = activationEvents,
                        contributes = ExtensionContributions(
                            snippets = snippets,
                            commands = commands,
                            formatterCommand = formatterCommand
                        ),
                        isBuiltin = false
                    )

                    plugins.add(ExternalExtension(manifest, dir))
                    Log.d(TAG, "Loaded external extension: $id from ${dir.absolutePath}")
                } catch (e: Exception) {
                    Log.e(TAG, "Failed to load extension from ${dir.absolutePath}: ${e.message}", e)
                }
            }
        }

        return plugins
    }
}
