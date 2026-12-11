package com.nxc.zooz.editor.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EditorSettingsTest {

    @Test
    fun defaultEditorSettingsValues() {
        val settings = EditorSettings()
        assertEquals(EditorFontPreset.JETBRAINS_MONO, settings.fontPreset)
        assertNull(settings.customFontPath)
        assertEquals(13.5f, settings.fontSizeSp, 0.001f)
        assertEquals(1.25f, settings.lineSpacingMultiplier, 0.001f)
        assertEquals("dracula", settings.themeId)
        assertEquals(4, settings.tabSize)
        assertTrue(settings.useSpacesForTab)
        assertTrue(settings.showLineNumbers)
        assertTrue(settings.highlightCurrentLine)
        assertTrue(settings.autoCloseBrackets)
        assertTrue(settings.showSymbolBar)
    }

    @Test
    fun editorFontPresetLabels() {
        assertEquals("JetBrains Mono", EditorFontPreset.JETBRAINS_MONO.label)
        assertEquals("Fira Code", EditorFontPreset.FIRA_CODE.label)
        assertEquals("Monospace", EditorFontPreset.SYSTEM_MONO.label)
        assertEquals("Custom", EditorFontPreset.CUSTOM.label)
        assertEquals("fonts/JetBrainsMono-Regular.ttf", EditorFontPreset.JETBRAINS_MONO.assetPath)
        assertEquals("fonts/FiraCode-Regular.ttf", EditorFontPreset.FIRA_CODE.assetPath)
    }
}
