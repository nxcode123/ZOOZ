package com.nxc.zooz.editor.plugin.api

data class ExtensionCommand(
    val id: String,
    val title: String,
    val category: String? = null
)

data class ExtensionContributions(
    val snippets: Map<String, String> = emptyMap(),
    val commands: List<ExtensionCommand> = emptyList(),
    val formatterCommand: String? = null
)

data class ExtensionManifest(
    val id: String,
    val name: String,
    val version: String,
    val description: String,
    val activationEvents: List<String>, // e.g. ["*"], ["onLanguage:json"]
    val contributes: ExtensionContributions = ExtensionContributions(),
    val isBuiltin: Boolean = false
)
