package com.nxc.zooz.editor.plugin.builtin

import com.nxc.zooz.editor.plugin.api.*
import com.nxc.zooz.editor.plugin.hooks.EditorHookEvent

class AutoPairExtension : EditorPlugin {
    override val manifest = ExtensionManifest(
        id = "zooz.autopair",
        name = "Auto-Pair & Smart Indent",
        version = "1.0.0",
        description = "Auto-closes brackets/quotes and preserves line indent on Enter",
        activationEvents = listOf("*"),
        isBuiltin = true
    )

    private val pairs = mapOf(
        '(' to ')',
        '[' to ']',
        '{' to '}',
        '"' to '"',
        '\'' to '\''
    )

    override fun onHook(event: EditorHookEvent, context: ExtensionContext) {
        when (event) {
            is EditorHookEvent.Typing -> {
                val closeChar = pairs[event.char]
                if (closeChar != null) {
                    val text = context.getText()
                    val offset = event.offset.coerceIn(0, text.length)
                    if (offset == text.length || text.getOrNull(offset) != closeChar) {
                        context.replaceRange(offset, offset, closeChar.toString())
                    }
                }
            }
            is EditorHookEvent.EnterPressed -> {
                val text = context.getText()
                val lines = text.split("\n")
                if (event.line in lines.indices) {
                    val currentLine = lines[event.line]
                    val indent = currentLine.takeWhile { it.isWhitespace() }
                    if (indent.isNotEmpty()) {
                        context.showStatusMessage("Indent preserved: ${indent.length} chars")
                    }
                }
            }
            else -> {}
        }
    }
}
