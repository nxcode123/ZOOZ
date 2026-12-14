package com.nxc.zooz.editor.plugin.manager

import android.content.Context
import android.util.Log
import com.nxc.zooz.editor.plugin.api.*
import com.nxc.zooz.editor.plugin.builtin.*
import com.nxc.zooz.editor.plugin.hooks.EditorHookEvent

class EditorPluginManager {
    private val TAG = "EditorPluginManager"
    private val plugins = mutableMapOf<String, EditorPlugin>()
    private val activePlugins = mutableSetOf<String>()
    private var prefs: android.content.SharedPreferences? = null
    private var externalLoaded = false

    var documentManagerProvider: (() -> com.nxc.zooz.editor.manager.EditorDocumentManager?)? = null
    var statusMessageConsumer: ((String) -> Unit)? = { msg -> Log.d(TAG, "Status: $msg") }

    init {
        registerPlugin(AutoPairExtension())
        registerPlugin(TrimWhitespaceExtension())
        registerPlugin(JsonFormatterExtension())
        evaluateActivation("*")
    }

    fun ensureContext(context: Context) {
        if (prefs == null) {
            prefs = context.applicationContext.getSharedPreferences("zooz_extensions_prefs", Context.MODE_PRIVATE)
            for (plugin in plugins.values.toList()) {
                if (!isEnabled(plugin.id) && activePlugins.contains(plugin.id)) {
                    deactivatePlugin(plugin)
                }
            }
        }
        val currentLang = documentManagerProvider?.invoke()?.getActiveLanguageId()
        if (currentLang != null) {
            evaluateActivation("onLanguage:$currentLang")
        } else {
            evaluateActivation("*")
        }
        if (!externalLoaded) {
            externalLoaded = true
            try {
                val external = ExternalExtensionLoader.loadExternalExtensions(context.applicationContext)
                for (ext in external) {
                    if (!plugins.containsKey(ext.id)) {
                        registerPlugin(ext)
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error loading external extensions: ${e.message}", e)
            }
        }
    }

    fun rescanExternalExtensions(context: Context) {
        ensureContext(context)
        try {
            val external = ExternalExtensionLoader.loadExternalExtensions(context.applicationContext)
            for (ext in external) {
                if (!plugins.containsKey(ext.id)) {
                    registerPlugin(ext)
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error rescanning external extensions: ${e.message}", e)
        }
    }

    fun registerPlugin(plugin: EditorPlugin) {
        plugins[plugin.id] = plugin
        if (isEnabled(plugin.id)) {
            if (plugin.manifest.activationEvents.contains("*")) {
                activatePlugin(plugin)
            }
        }
    }

    fun unregisterPlugin(pluginId: String) {
        val plugin = plugins.remove(pluginId)
        if (plugin != null && activePlugins.contains(pluginId)) {
            deactivatePlugin(plugin)
        }
    }

    fun isEnabled(pluginId: String): Boolean {
        return prefs?.getBoolean("ext_enabled_$pluginId", true) ?: true
    }

    fun setEnabled(pluginId: String, enabled: Boolean) {
        prefs?.edit()?.putBoolean("ext_enabled_$pluginId", enabled)?.apply()
        val plugin = plugins[pluginId] ?: return
        if (enabled) {
            val currentLang = documentManagerProvider?.invoke()?.getActiveLanguageId()
            val matches = plugin.manifest.activationEvents.any { event ->
                event == "*" || (currentLang != null && event == "onLanguage:$currentLang")
            }
            if (matches) {
                activatePlugin(plugin)
            }
        } else {
            if (activePlugins.contains(pluginId)) {
                deactivatePlugin(plugin)
            }
        }
    }

    fun evaluateActivation(activationEvent: String) {
        for (plugin in plugins.values) {
            if (!isEnabled(plugin.id)) continue
            if (activePlugins.contains(plugin.id)) continue

            val matches = plugin.manifest.activationEvents.any { event ->
                event == "*" || event == activationEvent
            }
            if (matches) {
                activatePlugin(plugin)
            }
        }
    }

    fun notifyLanguageOpened(languageId: String) {
        evaluateActivation("onLanguage:$languageId")
    }

    private fun activatePlugin(plugin: EditorPlugin) {
        if (activePlugins.contains(plugin.id)) return
        try {
            val ctx = createExtensionContext(plugin)
            plugin.onActivate(ctx)
            activePlugins.add(plugin.id)
            Log.d(TAG, "Activated extension: ${plugin.id}")
        } catch (e: Throwable) {
            Log.e(TAG, "Error activating extension ${plugin.id}: ${e.message}", e)
        }
    }

    private fun deactivatePlugin(plugin: EditorPlugin) {
        if (!activePlugins.contains(plugin.id)) return
        try {
            plugin.onDeactivate()
            activePlugins.remove(plugin.id)
            Log.d(TAG, "Deactivated extension: ${plugin.id}")
        } catch (e: Throwable) {
            Log.e(TAG, "Error deactivating extension ${plugin.id}: ${e.message}", e)
        }
    }

    fun dispatchEvent(event: EditorHookEvent) {
        if (event is EditorHookEvent.DocumentOpened) {
            notifyLanguageOpened(event.languageId)
        }
        for (pluginId in activePlugins.toList()) {
            val plugin = plugins[pluginId] ?: continue
            try {
                val ctx = createExtensionContext(plugin)
                plugin.onHook(event, ctx)
            } catch (e: Throwable) {
                Log.e(TAG, "Error in extension ${plugin.id} handling hook $event: ${e.message}", e)
            }
        }
    }

    fun executeCommand(commandId: String): Boolean {
        for (pluginId in activePlugins.toList()) {
            val plugin = plugins[pluginId] ?: continue
            try {
                val ctx = createExtensionContext(plugin)
                val handled = plugin.onCommand(commandId, ctx)
                if (handled) return true
            } catch (e: Throwable) {
                Log.e(TAG, "Error executing command $commandId in extension ${plugin.id}: ${e.message}", e)
            }
        }
        for (plugin in plugins.values) {
            if (!isEnabled(plugin.id)) continue
            val hasCmd = plugin.manifest.contributes.commands.any { it.id == commandId }
            if (hasCmd) {
                activatePlugin(plugin)
                try {
                    val ctx = createExtensionContext(plugin)
                    val handled = plugin.onCommand(commandId, ctx)
                    if (handled) return true
                } catch (e: Throwable) {
                    Log.e(TAG, "Error executing command $commandId in extension ${plugin.id}: ${e.message}", e)
                }
            }
        }
        return false
    }

    fun getRegisteredExtensions(): List<Triple<ExtensionManifest, Boolean, Boolean>> {
        return plugins.values.map { plugin ->
            Triple(plugin.manifest, isEnabled(plugin.id), activePlugins.contains(plugin.id))
        }
    }

    fun getActiveSnippets(prefix: String): Map<String, String> {
        val results = mutableMapOf<String, String>()
        for (pluginId in activePlugins) {
            val plugin = plugins[pluginId] ?: continue
            val snippets = plugin.manifest.contributes.snippets
            for ((trigger, snippetCode) in snippets) {
                if (trigger.startsWith(prefix, ignoreCase = true)) {
                    results[trigger] = snippetCode
                }
            }
        }
        return results
    }

    private fun createExtensionContext(plugin: EditorPlugin): ExtensionContext {
        return EditorExtensionContext(
            extensionId = plugin.id,
            manifest = plugin.manifest,
            documentManagerProvider = { documentManagerProvider?.invoke() },
            statusMessageConsumer = { msg -> statusMessageConsumer?.invoke(msg) }
        )
    }
}

class EditorExtensionContext(
    override val extensionId: String,
    override val manifest: ExtensionManifest,
    private val documentManagerProvider: () -> com.nxc.zooz.editor.manager.EditorDocumentManager?,
    private val statusMessageConsumer: (String) -> Unit
) : ExtensionContext {
    private val activeBufferId: Long
        get() = documentManagerProvider()?.activeBufferId?.value ?: -1L

    override fun getText(): String {
        val id = activeBufferId
        if (id < 0) return ""
        val lineCount = com.nxc.zooz.editor.bridge.RustEditorBridge.getLineCount(id)
        if (lineCount <= 0) return ""
        val lines = com.nxc.zooz.editor.bridge.RustEditorBridge.getLines(id, 0, lineCount)
        return lines.joinToString("\n")
    }

    override fun replaceRange(startUtf16: Int, endUtf16: Int, newText: String): Boolean {
        val docManager = documentManagerProvider() ?: return false
        val id = activeBufferId
        if (id < 0) return false
        return docManager.applyEdit(id, startUtf16, endUtf16, newText)
    }

    override fun formatDocument(formattedText: String): Boolean {
        val docManager = documentManagerProvider() ?: return false
        val id = activeBufferId
        if (id < 0) return false
        val currentText = getText()
        if (currentText == formattedText) return true
        return docManager.applyEdit(id, 0, currentText.length, formattedText)
    }

    override fun showStatusMessage(message: String) {
        statusMessageConsumer(message)
    }

    override fun runContainerCommand(command: String, input: String): String? {
        return try {
            val process = ProcessBuilder(command.split("\\s+".toRegex()))
                .redirectErrorStream(true)
                .start()
            process.outputStream.use { it.write(input.toByteArray()) }
            process.inputStream.bufferedReader().use { it.readText() }
        } catch (e: Exception) {
            null
        }
    }
}
