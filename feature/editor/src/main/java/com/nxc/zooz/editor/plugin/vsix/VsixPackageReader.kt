package com.nxc.zooz.editor.plugin.vsix

import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.util.zip.ZipInputStream

object VsixPackageReader {
    private const val MAX_FILE_SIZE = 2 * 1024 * 1024 // 2 MB

    fun readZipEntries(inputStream: InputStream): Map<String, ByteArray> {
        val entries = mutableMapOf<String, ByteArray>()
        ZipInputStream(inputStream).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                val name = entry.name
                // Zip-Slip validation: reject entries with ".." or absolute paths
                if (name.contains("..") || name.startsWith("/") || name.startsWith("\\")) {
                    throw SecurityException("Zip-Slip vulnerability detected in entry: $name")
                }
                if (!entry.isDirectory) {
                    val baos = ByteArrayOutputStream()
                    val buffer = ByteArray(8192)
                    var totalRead = 0
                    var count = zis.read(buffer)
                    while (count != -1) {
                        totalRead += count
                        if (totalRead > MAX_FILE_SIZE) {
                            throw IllegalArgumentException("File size exceeds 2MB limit: $name")
                        }
                        baos.write(buffer, 0, count)
                        count = zis.read(buffer)
                    }
                    entries[name] = baos.toByteArray()
                }
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }
        return entries
    }

    fun stripJsonc(input: String): String {
        val src = if (input.startsWith("\uFEFF")) input.substring(1) else input
        val sb = StringBuilder(src.length)
        var i = 0
        val n = src.length
        var inString = false

        while (i < n) {
            val c = src[i]
            if (inString) {
                if (c == '\\') {
                    sb.append(c)
                    i++
                    if (i < n) {
                        sb.append(src[i])
                        i++
                    }
                } else if (c == '"') {
                    inString = false
                    sb.append(c)
                    i++
                } else {
                    sb.append(c)
                    i++
                }
            } else {
                if (c == '"') {
                    inString = true
                    sb.append(c)
                    i++
                } else if ((c == '/') && (i + 1 < n) && (src[i + 1] == '/')) {
                    i += 2
                    while (i < n && src[i] != '\n') {
                        i++
                    }
                } else if ((c == '/') && (i + 1 < n) && (src[i + 1] == '*')) {
                    i += 2
                    while (i + 1 < n && !(src[i] == '*' && src[i + 1] == '/')) {
                        i++
                    }
                    if (i + 1 < n) {
                        i += 2
                    } else {
                        i = n
                    }
                } else if (c == ',') {
                    if (isTrailingComma(src, i + 1)) {
                        i++
                    } else {
                        sb.append(c)
                        i++
                    }
                } else {
                    sb.append(c)
                    i++
                }
            }
        }
        return sb.toString()
    }

    fun cleanJsonc(input: String): String = stripJsonc(input)

    private fun isTrailingComma(src: String, startIndex: Int): Boolean {
        var k = startIndex
        val n = src.length
        while (k < n) {
            val c = src[k]
            if (c.isWhitespace()) {
                k++
            } else if ((c == '/') && (k + 1 < n) && (src[k + 1] == '/')) {
                k += 2
                while (k < n && src[k] != '\n') {
                    k++
                }
            } else if ((c == '/') && (k + 1 < n) && (src[k + 1] == '*')) {
                k += 2
                while (k + 1 < n && !(src[k] == '*' && src[k + 1] == '/')) {
                    k++
                }
                if (k + 1 < n) {
                    k += 2
                } else {
                    k = n
                }
            } else {
                break
            }
        }
        return k < n && (src[k] == '}' || src[k] == ']')
    }
}
