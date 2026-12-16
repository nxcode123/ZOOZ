package com.nxc.zooz.core.arch

import com.nxc.zooz.container.model.ArchiveInspectionReport
import com.nxc.zooz.data.nativebridge.NativeInspectorBridge
import com.nxc.zooz.data.nativebridge.NativeProgressCallback
import java.io.BufferedInputStream
import java.io.File
import java.io.InputStream
import java.security.DigestInputStream
import java.security.MessageDigest
import java.util.zip.GZIPInputStream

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

    fun inspectPath(
        archivePath: String,
        displayName: String,
        sizeBytes: Long,
        deviceAbi: String,
        expectedSha256: String? = null,
        onProgress: ((processed: Long, total: Long) -> Unit)? = null
    ): ArchiveInspectionReport {
        val normalizedExpectedSha = expectedSha256?.trim()?.lowercase()?.takeIf { it.isNotEmpty() }
        val jsonStr = NativeInspectorBridge.inspectArchive(archivePath, sizeBytes) { processed, total ->
            onProgress?.invoke(processed, total)
        }
        if (!jsonStr.isNullOrBlank()) {
            try {
                val root = org.json.JSONObject(jsonStr)
                val format = root.optString("format", detectFormat(displayName))
                val entryCount = root.optInt("entry_count", 0)
                val hasEtcDir = root.optBoolean("has_etc_dir", false)
                val hasBinDir = root.optBoolean("has_bin_dir", false)
                val detectedArch = root.optString("detected_arch", "").takeIf { it.isNotBlank() && it != "null" }
                val topEntriesArray = root.optJSONArray("top_level_entries")
                val topLevelEntries = mutableSetOf<String>()
                if (topEntriesArray != null) {
                    for (i in 0 until topEntriesArray.length()) {
                        topLevelEntries.add(topEntriesArray.getString(i))
                    }
                }

                val hasWrapper = topLevelEntries.size == 1 && topLevelEntries.first() !in rootfsTopDirs
                val singleTop = if (topLevelEntries.size == 1) topLevelEntries.first() else null

                val warnings = mutableListOf<String>()
                if (!hasEtcDir) {
                    warnings.add("Direktori /etc tidak ditemukan di dalam arsip.")
                }
                if (!hasBinDir) {
                    warnings.add("Direktori /bin atau /usr/bin tidak ditemukan di dalam arsip.")
                }
                if (detectedArch == null) {
                    warnings.add("Arsitektur ELF binary inti tidak dapat dideteksi.")
                }

                val archCompatible = ElfArchChecker.matchesDeviceAbi(detectedArch, deviceAbi)
                if (detectedArch != null && !archCompatible) {
                    warnings.add("Arsitektur rootfs ($detectedArch) tidak cocok dengan ABI perangkat ($deviceAbi).")
                }

                val sha256Matched: Boolean? = if (normalizedExpectedSha != null) {
                    val actualHash = com.nxc.zooz.data.nativebridge.NativeFsBridge.computeSha256(archivePath)
                    val matched = actualHash?.lowercase() == normalizedExpectedSha
                    if (!matched) {
                        warnings.add("Checksum SHA-256 tidak cocok dengan nilai yang diharapkan.")
                    }
                    matched
                } else {
                    null
                }

                val isValid = entryCount > 0 &&
                    (hasEtcDir || hasBinDir) &&
                    (detectedArch == null || archCompatible) &&
                    (sha256Matched != false)

                return ArchiveInspectionReport(
                    fileName = displayName,
                    archiveFormat = format,
                    sizeBytes = sizeBytes,
                    detectedArch = detectedArch,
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
            } catch (_: Exception) {
                // Fall back to stream inspection if JSON parsing fails
            }
        }

        return File(archivePath).inputStream().use { input ->
            inspectStream(input, displayName, sizeBytes, deviceAbi, expectedSha256)
        }
    }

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
                    warnings = listOf("Format arsip tidak didukung atau memerlukan backend native: $format"),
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

        SimpleTarInputStream(decompressed).use { tarIn ->
            var entry: SimpleTarEntry? = tarIn.getNextEntry()
            while (entry != null) {
                entryCount++
                var normalized = entry.name
                while (normalized.startsWith("./") || normalized.startsWith("/")) {
                    normalized = normalized.removePrefix("./").removePrefix("/")
                }
                normalized = normalized.trimEnd('/')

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

                        if (entry.isRegularFile && entry.size >= 20L && isBinaryOrLibDir(path)) {
                            val arch = ElfArchChecker.detectFromStream(tarIn)
                            if (arch != null) {
                                val isPreferred = path in preferredElfPaths || normalized in preferredElfPaths
                                if (isPreferred && detectedArch == null) {
                                    detectedArch = arch
                                } else if (fallbackArch == null) {
                                    fallbackArch = arch
                                }
                            }
                        }
                    }
                }
                entry = tarIn.getNextEntry()
            }
        }

        if (digest != null) {
            val skipBuf = ByteArray(64 * 1024)
            while (buffered.read(skipBuf) != -1) {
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

    private fun isBinaryOrLibDir(path: String): Boolean {
        return path.startsWith("bin/") ||
            path.startsWith("usr/bin/") ||
            path.startsWith("sbin/") ||
            path.startsWith("usr/sbin/") ||
            path.startsWith("lib/") ||
            path.startsWith("usr/lib/")
    }

    private fun detectFormat(fileName: String): String {
        val nativeFormat = NativeInspectorBridge.inspectArchiveHeader(fileName)
        if (!nativeFormat.isNullOrBlank() && nativeFormat != "unknown") {
            return nativeFormat
        }
        val lower = fileName.lowercase()
        return when {
            lower.endsWith(".tar.gz") -> "tar.gz"
            lower.endsWith(".tgz") -> "tgz"
            lower.endsWith(".tar.xz") -> "tar.xz"
            lower.endsWith(".txz") -> "txz"
            lower.endsWith(".tar.bz2") -> "tar.bz2"
            lower.endsWith(".tbz2") -> "tbz2"
            lower.endsWith(".tar") -> "tar"
            lower.endsWith(".zst") -> "tar.zst"
            else -> lower.substringAfterLast('.', "unknown")
        }
    }
}
