package com.nxc.zooz.editor.plugin.api

import com.nxc.zooz.editor.plugin.hooks.EditorHookEvent

interface EditorPlugin {
    val manifest: ExtensionManifest
    val id: String get() = manifest.id
    val name: String get() = manifest.name

    fun onActivate(context: ExtensionContext) {}
    fun onDeactivate() {}
    fun onHook(event: EditorHookEvent, context: ExtensionContext) {}
    fun onCommand(commandId: String, context: ExtensionContext): Boolean { return false }
}
