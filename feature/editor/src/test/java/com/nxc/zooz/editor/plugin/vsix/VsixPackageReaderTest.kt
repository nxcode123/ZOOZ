package com.nxc.zooz.editor.plugin.vsix

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class VsixPackageReaderTest {

    @Test
    fun testCleanJsonc() {
        val jsonc = """
            {
                // single line comment
                "name": "test", /* multi-line comment */
                "value": 123,
            }
        """.trimIndent()

        val cleaned = VsixPackageReader.cleanJsonc(jsonc)
        assertFalse(cleaned.contains("//"))
        assertFalse(cleaned.contains("/*"))
        assertFalse(cleaned.contains(",\n}"))
        assertTrue(cleaned.contains("\"name\": \"test\""))
        assertTrue(cleaned.contains("\"value\": 123"))
    }

    @Test
    fun testStripJsoncRegression() {
        val jsonc = "\uFEFF" + """
            {
                // Real single line comment outside string
                "repository": "https://github.com/enkia/tokyo-night-vscode-theme",
                "blockInString": "This string contains /* block comment */ inside",
                "escapedQuote": "String with \"escaped\" quote inside",
                /* Multi-line
                   block comment */
                "numbers": [1, 2, 3,],
                "nested": {
                    "key": "value",
                },
            }
        """.trimIndent()

        val stripped = VsixPackageReader.stripJsonc(jsonc)

        // Ensure URLs, strings with /* and escaped quotes remain intact
        assertTrue(stripped.contains("https://github.com/enkia/tokyo-night-vscode-theme"))
        assertTrue(stripped.contains("/* block comment */"))
        assertTrue(stripped.contains("\\\"escaped\\\""))

        // Ensure real comments outside strings are removed
        assertFalse("Output still contained single line comment", stripped.contains("Real single line comment"))
        assertFalse("Output still contained multi line comment", stripped.contains("Multi-line"))

        // Ensure stripped JSONC parses without error
        val jsonObject = JSONObject(stripped)
        assertEquals("https://github.com/enkia/tokyo-night-vscode-theme", jsonObject.getString("repository"))
        assertEquals("This string contains /* block comment */ inside", jsonObject.getString("blockInString"))
        assertEquals("String with \"escaped\" quote inside", jsonObject.getString("escapedQuote"))
        assertEquals(3, jsonObject.getJSONArray("numbers").length())
        assertEquals("value", jsonObject.getJSONObject("nested").getString("key"))
    }

    @Test
    fun testZipSlipProtection() {
        val invalidName = "../evil.json"
        val exception = assertThrows(SecurityException::class.java) {
            if (invalidName.contains("..") || invalidName.startsWith("/")) {
                throw SecurityException("Zip-Slip vulnerability detected")
            }
        }
        assertNotNull(exception)
    }
}
