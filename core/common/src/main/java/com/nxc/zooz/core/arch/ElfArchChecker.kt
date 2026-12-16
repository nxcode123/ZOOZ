package com.nxc.zooz.core.arch

import com.nxc.zooz.data.nativebridge.NativeInspectorBridge
import java.io.File
import java.io.InputStream

object ElfArchChecker {

    private val ELF_MAGIC = byteArrayOf(0x7F, 'E'.code.toByte(), 'L'.code.toByte(), 'F'.code.toByte())

    private const val EM_ARM = 40
    private const val EM_AARCH64 = 183
    private const val EM_X86_64 = 62
    private const val EM_386 = 3

    fun detectFromStream(input: InputStream): String? {
        val header = ByteArray(20)
        var readTotal = 0
        while (readTotal < header.size) {
            val n = input.read(header, readTotal, header.size - readTotal)
            if (n <= 0) break
            readTotal += n
        }
        if (readTotal < 20) return null
        return parseHeader(header)
    }

    fun detectFromFile(file: File): String? {
        if (!file.exists() || !file.isFile) return null
        val nativeArch = NativeInspectorBridge.inspectElf(file.absolutePath)
        if (!nativeArch.isNullOrBlank()) {
            return nativeArch
        }
        return runCatching {
            file.inputStream().use { detectFromStream(it) }
        }.getOrNull()
    }

    private fun parseHeader(header: ByteArray): String? {
        for (i in ELF_MAGIC.indices) {
            if (header[i] != ELF_MAGIC[i]) return null
        }

        val eiData = header[5].toInt() and 0xFF
        val isLittleEndian = when (eiData) {
            1 -> true
            2 -> false
            else -> return null
        }

        val machine = if (isLittleEndian) {
            (header[18].toInt() and 0xFF) or ((header[19].toInt() and 0xFF) shl 8)
        } else {
            ((header[18].toInt() and 0xFF) shl 8) or (header[19].toInt() and 0xFF)
        }

        return when (machine) {
            EM_AARCH64 -> "arm64-v8a"
            EM_ARM -> "armeabi-v7a"
            EM_X86_64 -> "x86_64"
            EM_386 -> "x86"
            else -> null
        }
    }

    fun matchesDeviceAbi(detectedArch: String?, deviceAbi: String?): Boolean {
        if (detectedArch.isNullOrBlank() || deviceAbi.isNullOrBlank()) return false
        return detectedArch.equals(deviceAbi, ignoreCase = true)
    }
}
