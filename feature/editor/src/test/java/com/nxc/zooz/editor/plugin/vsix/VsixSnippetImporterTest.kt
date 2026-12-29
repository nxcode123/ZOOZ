package com.nxc.zooz.editor.plugin.vsix

import org.junit.Assert.*
import org.junit.Test

class VsixSnippetImporterTest {

    @Test
    fun testSnippetExpansion() {
        val body = "fun \${1:name}(\${2:args}) {\n    \$0\n}"
        val result = VsixSnippetImporter.expandSnippet(body)
        assertEquals("fun name(args) {\n    \n}", result.expandedText)
    }
}
