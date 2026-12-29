package com.nxc.zooz.editor.plugin.vsix

import org.junit.Assert.*
import org.junit.Test

class VsixGrammarImporterTest {

    @Test
    fun testGrammarRuleModelProperties() {
        val rule = GrammarRuleModel(
            languageId = "customlang",
            scopeName = "source.custom",
            keywords = listOf("if", "else", "return"),
            lineCommentPrefix = "//",
            packageId = "test.pkg"
        )

        assertEquals("customlang", rule.languageId)
        assertEquals("source.custom", rule.scopeName)
        assertEquals(3, rule.keywords.size)
        assertEquals("//", rule.lineCommentPrefix)
        assertEquals("test.pkg", rule.packageId)
    }

    @Test
    fun testXmlPlistGrammarSkippingConcept() {
        val path1 = "syntaxes/grammar.tmLanguage"
        val path2 = "syntaxes/grammar.tmLanguage.json"

        val skip1 = path1.endsWith(".tmLanguage", ignoreCase = true) && !path1.endsWith(".json", ignoreCase = true)
        val skip2 = path2.endsWith(".tmLanguage", ignoreCase = true) && !path2.endsWith(".json", ignoreCase = true)

        assertTrue(skip1) // should skip XML plist
        assertFalse(skip2) // should NOT skip JSON grammar
    }
}
