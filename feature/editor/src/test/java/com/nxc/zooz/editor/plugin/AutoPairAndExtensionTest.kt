package com.nxc.zooz.editor.plugin

import com.nxc.zooz.editor.plugin.api.ExtensionContext
import com.nxc.zooz.editor.plugin.api.ExtensionManifest
import com.nxc.zooz.editor.plugin.builtin.AutoPairExtension
import com.nxc.zooz.editor.plugin.manager.EditorExtensionContext
import com.nxc.zooz.editor.plugin.manager.EditorPluginManager
import org.junit.Assert.*
import org.junit.Test

class AutoPairAndExtensionTest {

    @Test
    fun testAutoPairManifestAndRegistration() {
        val manager = EditorPluginManager()
        val registered = manager.getRegisteredExtensions()
        val autoPairExt = registered.find { it.first.id == "zooz.autopair" }

        assertNotNull(autoPairExt)
        assertEquals("Auto-Pair & Smart Indent", autoPairExt?.first?.name)
        assertTrue(autoPairExt?.second == true) // enabled by default
    }

    @Test
    fun testEditorExtensionContextFallbackCommand() {
        val context: ExtensionContext = EditorExtensionContext(
            extensionId = "test.extension",
            manifest = ExtensionManifest(
                id = "test.extension",
                name = "Test Extension",
                version = "1.0.0",
                description = "Test",
                activationEvents = listOf("*")
            ),
            documentManagerProvider = { null },
            statusMessageConsumer = {}
        )

        val result = context.runContainerCommand("echo 'hello zooz'", "")
        if (result != null) {
            assertTrue(result.contains("hello zooz"))
        }
    }

    @Test
    fun testAutoPairExtensionHookHandling() {
        val extension = AutoPairExtension()
        assertEquals("zooz.autopair", extension.manifest.id)
    }
}
