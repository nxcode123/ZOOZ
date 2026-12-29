package com.nxc.zooz.editor.plugin.vsix

import org.junit.Assert.*
import org.junit.Test

class VsixLanguageConfigImporterTest {

    @Test
    fun testAutoClosingPairData() {
        val pair = AutoClosingPair("{", "}")
        assertEquals("{", pair.open)
        assertEquals("}", pair.close)
    }
}
