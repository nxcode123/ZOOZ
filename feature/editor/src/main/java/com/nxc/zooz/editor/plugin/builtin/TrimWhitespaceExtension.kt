package com.nxc.zooz.editor.plugin.builtin

import com.nxc.zooz.editor.plugin.api.*
import com.nxc.zooz.editor.plugin.hooks.EditorHookEvent

class TrimWhitespaceExtension : EditorPlugin {
    override val manifest = ExtensionManifest(
        id = "zooz.trim-whitespace",
        name = "Trim Trailing Whitespace",
        version = "1.0.0",
        description = "Cleans trailing whitespace on line ends before save",
        activationEvents = listOf("*"),
        isBuiltin = true
    )

    override fun onHook(event: EditorHookEvent, context: ExtensionContext) {
        if (event is EditorHookEvent.BeforeSave) {
            val text = context.getText()
            if (text.isEmpty()) return
            val trimmed = text.lines().joinToString("\n") { it.trimEnd() }
            if (trimmed != text) {
                context.formatDocument(trimmed)
                context.showStatusMessage("Trailing whitespace trimmed")
            }
        }
    }
}
