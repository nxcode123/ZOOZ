package com.nxc.zooz.editor.plugin.vsix

import org.junit.Assert.*
import org.junit.Test

class SingleJsonImporterTest {

    @Test
    fun testDetectThemeJson() {
        val json = """
            {
                "name": "Test Theme",
                "colors": {
                    "editor.background": "#1e1e2e"
                }
            }
        """.trimIndent()
        assertEquals("theme", detectSingleJsonType(json))
    }

    @Test
    fun testDetectTokenColorsThemeJson() {
        val json = """
            {
                "tokenColors": [
                    {
                        "scope": "keyword",
                        "settings": { "foreground": "#ff0000" }
                    }
                ]
            }
        """.trimIndent()
        assertEquals("theme", detectSingleJsonType(json))
    }

    @Test
    fun testDetectLanguageConfigJson() {
        val json = """
            {
                "comments": {
                    "lineComment": "//"
                },
                "autoClosingPairs": [
                    ["{", "}"]
                ]
            }
        """.trimIndent()
        assertEquals("language_config", detectSingleJsonType(json))
    }

    @Test
    fun testDetectGrammarJson() {
        val json = """
            {
                "scopeName": "source.test",
                "patterns": [
                    { "match": "\\b(if|else)\\b" }
                ]
            }
        """.trimIndent()
        assertEquals("grammar", detectSingleJsonType(json))
    }

    @Test
    fun testDetectSnippetJson() {
        val json = """
            {
                "Log Statement": {
                    "prefix": "log",
                    "body": "console.log('$1');",
                    "description": "Log to console"
                }
            }
        """.trimIndent()
        assertEquals("snippet", detectSingleJsonType(json))
    }

    @Test
    fun testDetectUnrecognizedJson() {
        val json = """
            {
                "foo": "bar",
                "version": "1.0"
            }
        """.trimIndent()
        assertEquals("unrecognized", detectSingleJsonType(json))
    }
}
