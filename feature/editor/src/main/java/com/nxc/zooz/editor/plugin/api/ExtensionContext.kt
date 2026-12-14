package com.nxc.zooz.editor.plugin.api

interface ExtensionContext {
    val extensionId: String
    val manifest: ExtensionManifest
    fun getText(): String
    fun replaceRange(startUtf16: Int, endUtf16: Int, newText: String): Boolean
    fun formatDocument(formattedText: String): Boolean
    fun showStatusMessage(message: String)
    fun runContainerCommand(command: String, input: String): String?
}
