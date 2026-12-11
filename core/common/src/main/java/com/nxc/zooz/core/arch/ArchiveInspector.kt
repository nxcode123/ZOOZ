package com.nxc.zooz.core.arch

import com.nxc.zooz.container.model.ArchiveInspectionReport
import java.io.BufferedInputStream
import java.io.InputStream
import java.security.DigestInputStream
import java.security.MessageDigest
import java.util.zip.GZIPInputStream
import org.apache.commons.compress.archivers.tar.TarArchiveEntry
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream
import org.apache.commons.compress.compressors.bzip2.BZip2CompressorInputStream
import org.apache.commons.compress.compressors.xz.XZCompressorInputStream

object ArchiveInspector {

    private val rootfsTopDirs = setOf(
        "bin", "boot", "dev", "etc", "home", "lib", "lib32", "lib64",
        "mnt", "opt", "proc", "root", "run", "sbin", "srv", "sys", "tmp", "usr", "var"
    )

    private val preferredElfPaths = listOf(
        "bin/sh",
        "usr/bin/env",
        "bin/bash",
        "bin/dash",
        "usr/bin/bash",
        "usr/bin/dash",
        "bin/busybox",
        "usr/bin/busybox"
    )

    fun inspectStream(
        rawStream: InputStream,
        displayName: String,
        sizeBytes: Long,
        deviceAbi: String,
        expectedSha256: String? = null
    ): ArchiveInspectionReport {
        val normalizedExpectedSha = expectedSha256?.trim()?.lowercase()?.takeIf { it.isNotEmpty() }
        val digest = normalizedExpectedSha?.let { MessageDigest.getInstance("SHA-256") }

        val baseStream: InputStream = if (digest != null) {
            DigestInputStream(rawStream, digest)
        } else {
            rawStream
        }

        val buffered = BufferedInputStream(baseStream, 64 * 1024)
        val format = detectFormat(displayName)

        val decompressed: InputStream = when (format) {
            "tar.gz", "tgz" -> GZIPInputStream(buffered)
            "tar.xz", "txz" -> XZCompressorInputStream(buffered)
            "tar.bz2", "tbz2" -> BZip2CompressorInputStream(buffered)
            "tar" -> buffered
            else -> {
                return ArchiveInspectionReport(
                    fileName = displayName,
                    archiveFormat = format,
                    sizeBytes = sizeBytes,
                    detectedArch = null,
                    deviceAbi = deviceAbi,
                    archCompatible = false,
                    hasTopLevelWrapper = false,
                    topLevelEntryName = null,
                    hasEtcDir = false,
                    hasBinDir = false,
                    entryCount = 0,
                    sha256Matched = normalizedExpectedSha?.let { false },
                    warnings = listOf("Format arsip tidak didukung: $format"),
                    isValid = false
                )
            }
        }

        var entryCount = 0
        var hasEtcDir = false
        var hasBinDir = false
        var detectedArch: String? = null
        var fallbackArch: String? = null
        val topLevelEntries = mutableSetOf<String>()
        val warnings = mutableListOf<String>()

        TarArchiveInputStream(decompressed).use { tarIn ->
            var entry: TarArchiveEntry? = tarIn.nextTarEntry
            while (entry != null) {
                entryCount++
                val normalized = entry.name
                    .removePrefix("./")
                    .removePrefix("/")
                    .trimEnd('/')

                if (normalized.isNotEmpty()) {
                    val topSegment = normalized.substringBefore("/")
                    topLevelEntries.add(topSegment)

                    val candidatePaths = buildList {
                        add(normalized)
                        if (topSegment !in rootfsTopDirs && normalized.contains("/")) {
                            add(normalized.substringAfter("/"))
                        }
                    }.distinct()

                    for (path in candidatePaths) {
                        if (path == "etc" || path.startsWith("etc/")) {
                            hasEtcDir = true
                        }
                        if (
                            path == "bin" || path.startsWith("bin/") ||
                            path == "usr/bin" || path.startsWith("usr/bin/")
                        ) {
                            hasBinDir = true
                        }

                        if (!entry.isDirectory && !entry.isSymbolicLink && !entry.isLink && entry.size >= 20L) {
                            val arch = ElfArchChecker.detectFromStream(tarIn)
                            if (arch != null) {
                                if (path in preferredElfPaths && detectedArch == null) {
                                    detectedArch = arch
                                } else if (fallbackArch == null && isBinaryDirPath(path)) {
                                    fallbackArch = arch
                                }
                            }
                        }
                    }
                }
                entry = tarIn.nextTarEntry
            }
        }

        // Menguras sisa stream agar digest SHA-256 terhitung untuk seluruh file
        if (digest != null) {
            val skipBuf = ByteArray(64 * 1024)
            while (buffered.read(skipBuf) != -1) {
                // Membaca sampai EOF untuk melengkapi SHA-256
            }
        }

        val resolvedArch = detectedArch ?: fallbackArch

        val hasWrapper = topLevelEntries.size == 1 && topLevelEntries.first() !in rootfsTopDirs
        val singleTop = if (topLevelEntries.size == 1) topLevelEntries.first() else null

        if (!hasEtcDir) {
            warnings.add("Direktori /etc tidak ditemukan di dalam arsip.")
        }
        if (!hasBinDir) {
            warnings.add("Direktori /bin atau /usr/bin tidak ditemukan di dalam arsip.")
        }
        if (resolvedArch == null) {
            warnings.add("Arsitektur ELF binary inti tidak dapat dideteksi.")
        } else if (detectedArch == null) {
            warnings.add("Arsitektur ELF terdeteksi dari binary cadangan ($resolvedArch).")
        }

        val archCompatible = ElfArchChecker.matchesDeviceAbi(resolvedArch, deviceAbi)
        if (resolvedArch != null && !archCompatible) {
            warnings.add("Arsitektur rootfs ($resolvedArch) tidak cocok dengan ABI perangkat ($deviceAbi).")
        }

        val sha256Matched: Boolean? = if (normalizedExpectedSha != null && digest != null) {
            val actualHex = digest.digest().joinToString("") { "%02x".format(it) }
            val matched = actualHex == normalizedExpectedSha
            if (!matched) {
                warnings.add("Checksum SHA-256 tidak cocok dengan nilai yang diharapkan.")
            }
            matched
        } else {
            null
        }

        val isValid = entryCount > 0 &&
            (hasEtcDir || hasBinDir) &&
            (resolvedArch == null || archCompatible) &&
            (sha256Matched != false)

        return ArchiveInspectionReport(
            fileName = displayName,
            archiveFormat = format,
            sizeBytes = sizeBytes,
            detectedArch = resolvedArch,
            deviceAbi = deviceAbi,
            archCompatible = archCompatible,
            hasTopLevelWrapper = hasWrapper,
            topLevelEntryName = singleTop,
            hasEtcDir = hasEtcDir,
            hasBinDir = hasBinDir,
            entryCount = entryCount,
            sha256Matched = sha256Matched,
            warnings = warnings,
            isValid = isValid
        )
    }

    private fun isBinaryDirPath(path: String): Boolean {
        return path.startsWith("bin/") ||
            path.startsWith("usr/bin/") ||
            path.startsWith("sbin/") ||
            path.startsWith("usr/sbin/")
    }

    private fun detectFormat(fileName: String): String {
        val lower = fileName.lowercase()
        return when {
            lower.endsWith(".tar.gz") -> "tar.gz"
            lower.endsWith(".tgz") -> "tgz"
            lower.endsWith(".tar.xz") -> "tar.xz"
            lower.endsWith(".txz") -> "txz"
            lower.endsWith(".tar.bz2") -> "tar.bz2"
            lower.endsWith(".tbz2") -> "tbz2"
            lower.endsWith(".tar") -> "tar"
            else -> lower.substringAfterLast('.', "unknown")
        }
    }
}
