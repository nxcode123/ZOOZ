package com.nxc.zooz.core.arch

import java.io.FilterInputStream
import java.io.InputStream

class SimpleTarEntry(
    val name: String,
    val size: Long,
    val isDirectory: Boolean,
    val isSymbolicLink: Boolean,
    val isLink: Boolean,
    val linkName: String,
    val typeflag: Char
) {
    val isRegularFile: Boolean
        get() = typeflag == '0' || typeflag == '\u0000'
}

class SimpleTarInputStream(inputStream: InputStream) : FilterInputStream(inputStream) {
    private var currentEntry: SimpleTarEntry? = null
    private var remainingEntryBytes: Long = 0L
    private var bytesReadForCurrentEntry: Long = 0L
    private var gnuLongName: String? = null

    override fun read(): Int {
        val b = super.read()
        if (b != -1 && currentEntry != null && remainingEntryBytes > 0) {
            bytesReadForCurrentEntry++
        }
        return b
    }

    override fun read(b: ByteArray, off: Int, len: Int): Int {
        val n = super.read(b, off, len)
        if (n > 0 && currentEntry != null && remainingEntryBytes > 0) {
            bytesReadForCurrentEntry += n.toLong()
        }
        return n
    }

    fun getNextEntry(): SimpleTarEntry? {
        skipCurrentEntryRemainder()

        val header = ByteArray(512)
        while (true) {
            val read = readFully(header)
            if (read < 512 || isHeaderEmpty(header)) {
                currentEntry = null
                return null
            }

            val typeflag = header[156].toInt().toChar()
            var rawName = parseString(header, 0, 100)
            val prefix = parseString(header, 345, 155)
            if (prefix.isNotEmpty()) {
                rawName = "$prefix/$rawName"
            }

            val size = parseOctal(header, 124, 12)
            val linkName = parseString(header, 157, 100)

            if (typeflag == 'L') {
                val nameBytes = ByteArray(size.toInt())
                readFully(nameBytes)
                val pad = (512 - (size % 512)).toInt() % 512
                if (pad > 0) readFully(ByteArray(pad))
                gnuLongName = String(nameBytes, Charsets.UTF_8).trimEnd('\u0000', '\n', '\r')
                continue
            }

            val entryName = gnuLongName ?: rawName
            gnuLongName = null

            val isDir = typeflag == '5' || entryName.endsWith("/")
            val isSymlink = typeflag == '2'
            val isHardlink = typeflag == '1'

            val entry = SimpleTarEntry(
                name = entryName,
                size = size,
                isDirectory = isDir,
                isSymbolicLink = isSymlink,
                isLink = isHardlink,
                linkName = linkName,
                typeflag = typeflag
            )

            currentEntry = entry
            remainingEntryBytes = if (isDir || isSymlink || isHardlink) 0L else size
            bytesReadForCurrentEntry = 0L
            return entry
        }
    }

    private fun skipCurrentEntryRemainder() {
        if (currentEntry != null) {
            val unread = (remainingEntryBytes - bytesReadForCurrentEntry).coerceAtLeast(0L)
            val pad = (512 - (remainingEntryBytes % 512)).toInt() % 512
            val toSkip = unread + pad
            if (toSkip > 0L) {
                skipFully(toSkip)
            }
            remainingEntryBytes = 0L
            bytesReadForCurrentEntry = 0L
            currentEntry = null
        }
    }

    private fun readFully(b: ByteArray): Int {
        var n = 0
        while (n < b.size) {
            val count = read(b, n, b.size - n)
            if (count < 0) break
            n += count
        }
        return n
    }

    private fun skipFully(n: Long) {
        var skipped = 0L
        val buf = ByteArray(8192)
        while (skipped < n) {
            val toRead = minOf(buf.size.toLong(), n - skipped).toInt()
            val r = read(buf, 0, toRead)
            if (r < 0) break
            skipped += r
        }
    }

    private fun isHeaderEmpty(header: ByteArray): Boolean {
        return header.all { it == 0.toByte() }
    }

    private fun parseString(buf: ByteArray, offset: Int, length: Int): String {
        var end = offset
        while (end < offset + length && end < buf.size && buf[end] != 0.toByte()) {
            end++
        }
        return String(buf, offset, end - offset, Charsets.UTF_8).trim()
    }

    private fun parseOctal(buf: ByteArray, offset: Int, length: Int): Long {
        val str = parseString(buf, offset, length)
        if (str.isEmpty()) return 0L
        return runCatching { str.trim().split(" ", "\u0000")[0].toLong(8) }.getOrDefault(0L)
    }
}
