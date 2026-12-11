package com.nxc.zooz.container.rootfs

import android.content.Context
import android.net.Uri
import com.nxc.zooz.container.model.ArchiveInspectionReport
import com.nxc.zooz.core.arch.ArchiveInspector
import com.nxc.zooz.core.arch.ElfArchChecker
import com.nxc.zooz.core.fs.FileTreeCleaner
import com.nxc.zooz.core.fs.StorageSpaceChecker
import com.nxc.zooz.core.fs.ZoozPaths
import com.nxc.zooz.core.logging.ZoozLogger
import com.nxc.zooz.core.result.AppResult
import java.io.BufferedInputStream
import java.io.File
import java.io.FileOutputStream
import java.io.FilterInputStream
import java.io.InputStream
import java.nio.file.Files
import java.nio.file.Paths
import java.security.DigestInputStream
import java.security.MessageDigest
import java.util.zip.GZIPInputStream
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import org.apache.commons.compress.archivers.tar.TarArchiveEntry
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream
import org.apache.commons.compress.compressors.bzip2.BZip2CompressorInputStream
import org.apache.commons.compress.compressors.xz.XZCompressorInputStream

class RootfsImporter(
    private val context: Context,
    private val paths: ZoozPaths
) {

    private val executablePrefixes = listOf(
        "bin/",
        "sbin/",
        "usr/bin/",
        "usr/sbin/",
        "usr/local/bin/",
        "usr/local/sbin/"
    )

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

    private fun isBinaryDirPath(path: String): Boolean {
        return path.startsWith("bin/") ||
            path.startsWith("usr/bin/") ||
            path.startsWith("sbin/") ||
            path.startsWith("usr/sbin/")
    }

    fun inspectArchive(
        uri: Uri,
        deviceAbi: String,
        expectedSha256: String? = null
    ): Flow<AppResult<ArchiveInspectionReport>> = flow {
        val displayName = resolveDisplayName(uri)
        val sizeBytes = resolveFileSize(uri).coerceAtLeast(1L)
        val normalizedExpectedSha = expectedSha256?.trim()?.lowercase()?.takeIf { it.isNotEmpty() }

        emit(AppResult.Progress("Membuka arsip $displayName (${sizeBytes / (1024 * 1024)} MB)...", 0.02f))

        val inputStream = context.contentResolver.openInputStream(uri)
        if (inputStream == null) {
            emit(AppResult.Error("Tidak dapat membuka file arsip yang dipilih."))
            return@flow
        }

        val countingStream = CountingInputStream(inputStream)
        val digest = normalizedExpectedSha?.let { MessageDigest.getInstance("SHA-256") }

        val baseStream: InputStream = if (digest != null) {
            DigestInputStream(countingStream, digest)
        } else {
            countingStream
        }

        val buffered = BufferedInputStream(baseStream, 64 * 1024)
        val format = detectFormat(displayName)

        val decompressed: InputStream = when (format) {
            "tar.gz", "tgz" -> GZIPInputStream(buffered)
            "tar.xz", "txz" -> XZCompressorInputStream(buffered)
            "tar.bz2", "tbz2" -> BZip2CompressorInputStream(buffered)
            "tar" -> buffered
            else -> {
                emit(
                    AppResult.Success(
                        ArchiveInspectionReport(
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
                    )
                )
                return@flow
            }
        }

        var entryCount = 0
        var hasEtcDir = false
        var hasBinDir = false
        var detectedArch: String? = null
        var fallbackArch: String? = null
        val topLevelEntries = mutableSetOf<String>()
        val warnings = mutableListOf<String>()

        var lastEmitTime = 0L

        try {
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

                    val currentTime = System.currentTimeMillis()
                    if (entryCount % 150 == 0 || currentTime - lastEmitTime > 300) {
                        lastEmitTime = currentTime
                        val bytesRead = countingStream.bytesRead
                        val mbRead = bytesRead / (1024 * 1024)
                        val totalMb = sizeBytes / (1024 * 1024)
                        val ratio = (bytesRead.toFloat() / sizeBytes.toFloat()).coerceIn(0f, 1f)
                        val fraction = 0.05f + (ratio * 0.75f)
                        emit(
                            AppResult.Progress(
                                message = "Memeriksa: ${entry.name.take(45)} (${mbRead}/${totalMb} MB, $entryCount entri)",
                                fraction = fraction
                            )
                        )
                    }

                    entry = tarIn.nextTarEntry
                }
            }

            if (digest != null) {
                emit(AppResult.Progress("Menyelesaikan verifikasi checksum SHA-256...", 0.85f))
                val skipBuf = ByteArray(64 * 1024)
                var read = buffered.read(skipBuf)
                while (read != -1) {
                    read = buffered.read(skipBuf)
                }
            }

        } catch (ex: Exception) {
            emit(AppResult.Error("Gagal memeriksa arsip: ${ex.message}", ex))
            return@flow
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

        emit(AppResult.Progress("Pemeriksaan arsip selesai.", 1.0f))
        emit(
            AppResult.Success(
                ArchiveInspectionReport(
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
            )
        )
    }

    fun extractToStaging(
        uri: Uri,
        expectedSha256: String? = null
    ): Flow<AppResult<File>> = flow {
        emit(AppResult.Progress("Menyiapkan direktori staging rootfs...", 0.05f))

        if (!expectedSha256.isNullOrBlank()) {
            emit(AppResult.Progress("Memverifikasi checksum SHA-256...", 0.10f))
            val actualHash = computeSha256(uri)
            if (actualHash == null || !actualHash.equals(expectedSha256.trim(), ignoreCase = true)) {
                emit(AppResult.Error("Verifikasi SHA-256 gagal: hash tidak cocok."))
                return@flow
            }
        }

        val stagingDir = paths.stagingRootfsDir
        FileTreeCleaner.deleteRecursively(stagingDir)
        stagingDir.mkdirs()

        val displayName = resolveDisplayName(uri)
        val totalBytes = resolveFileSize(uri).coerceAtLeast(1L)
        val format = detectFormat(displayName)

        val targetBase = stagingDir.parentFile ?: stagingDir
        val minRequired = (totalBytes * 2).coerceAtLeast(500 * 1024 * 1024L)
        if (!StorageSpaceChecker.hasEnoughSpace(targetBase, minRequired)) {
            val availStr = StorageSpaceChecker.formatBytes(StorageSpaceChecker.getAvailableBytes(targetBase))
            val reqStr = StorageSpaceChecker.formatBytes(minRequired)
            val msg = "Ruang penyimpanan tidak mencukupi untuk ekstraksi rootfs: dibutuhkan $reqStr, tersedia $availStr"
            ZoozLogger.e("RootfsImporter", msg)
            emit(AppResult.Error(msg))
            return@flow
        }
        ZoozLogger.i("RootfsImporter", "Memulai ekstraksi rootfs $displayName (ukuran arsip: ${totalBytes / (1024 * 1024)} MB)")

        emit(AppResult.Progress("Mengekstrak arsip $displayName...", 0.15f))

        val countingStream = CountingInputStream(
            context.contentResolver.openInputStream(uri)
                ?: run {
                    emit(AppResult.Error("Gagal membuka stream file arsip."))
                    return@flow
                }
        )

        val decompressed: InputStream = try {
            val buffered = BufferedInputStream(countingStream, 64 * 1024)
            when (format) {
                "tar.gz", "tgz" -> GZIPInputStream(buffered)
                "tar.xz", "txz" -> XZCompressorInputStream(buffered)
                "tar.bz2", "tbz2" -> BZip2CompressorInputStream(buffered)
                "tar" -> buffered
                else -> {
                    countingStream.close()
                    emit(AppResult.Error("Format arsip tidak didukung: $format"))
                    return@flow
                }
            }
        } catch (ex: Exception) {
            countingStream.close()
            emit(AppResult.Error("Gagal membuka kompresi arsip: ${ex.message}", ex))
            return@flow
        }

        var entryCount = 0
        val pendingHardLinks = mutableListOf<Pair<File, File>>()
        try {
            TarArchiveInputStream(decompressed).use { tarIn ->
                var entry: TarArchiveEntry? = tarIn.nextTarEntry
                while (entry != null) {
                    val cleanName = entry.name
                        .removePrefix("./")
                        .removePrefix("/")
                        .trimEnd('/')

                    if (cleanName.isNotEmpty() && isSafeRelativePath(cleanName)) {
                        val targetFile = resolveInsideStaging(stagingDir, cleanName)
                        if (targetFile != null) {
                            when {
                                entry.isDirectory -> {
                                    targetFile.mkdirs()
                                }
                                entry.isSymbolicLink -> {
                                    targetFile.parentFile?.mkdirs()
                                    runCatching {
                                        targetFile.delete()
                                        Files.createSymbolicLink(
                                            targetFile.toPath(),
                                            Paths.get(entry.linkName)
                                        )
                                    }
                                }
                                entry.isLink -> {
                                    val cleanTarget = entry.linkName
                                        .removePrefix("./")
                                        .removePrefix("/")
                                    val linkTarget = if (isSafeRelativePath(cleanTarget)) {
                                        resolveInsideStaging(stagingDir, cleanTarget)
                                    } else {
                                        null
                                    }
                                    if (linkTarget != null) {
                                        pendingHardLinks.add(targetFile to linkTarget)
                                    }
                                }
                                else -> {
                                    targetFile.parentFile?.mkdirs()
                                    FileOutputStream(targetFile).use { out ->
                                        val buf = ByteArray(32 * 1024)
                                        var read = tarIn.read(buf)
                                        while (read != -1) {
                                            out.write(buf, 0, read)
                                            read = tarIn.read(buf)
                                        }
                                        out.flush()
                                    }
                                    targetFile.setReadable(true, false)
                                    val hasExecMode = (entry.mode and 0b001_111_111) != 0
                                    val isInExecDir = executablePrefixes.any { cleanName.startsWith(it) }
                                    val isLinkerOrSo = targetFile.name.startsWith("ld-") ||
                                        targetFile.name.contains(".so")
                                    if (hasExecMode || isInExecDir || isLinkerOrSo) {
                                        targetFile.setExecutable(true, false)
                                    }
                                }
                            }
                        }
                    }

                    entryCount++
                    if (entryCount % 150 == 0) {
                        val ratio = (countingStream.bytesRead.toFloat() / totalBytes.toFloat())
                            .coerceIn(0f, 1f)
                        val progress = 0.15f + (ratio * 0.60f)
                        emit(
                            AppResult.Progress(
                                message = "Mengekstrak berkas ($entryCount entri)...",
                                fraction = progress
                            )
                        )
                    }
                    entry = tarIn.nextTarEntry
                }
            }

            for ((destFile, targetFile) in pendingHardLinks) {
                if (!targetFile.exists()) continue
                destFile.parentFile?.mkdirs()
                if (destFile.exists() || java.nio.file.Files.isSymbolicLink(destFile.toPath())) {
                    destFile.delete()
                }

                val linked = runCatching {
                    java.nio.file.Files.createLink(destFile.toPath(), targetFile.toPath())
                    true
                }.getOrDefault(false)

                if (!linked) {
                    java.nio.file.Files.copy(
                        targetFile.toPath(),
                        destFile.toPath(),
                        java.nio.file.StandardCopyOption.REPLACE_EXISTING
                    )
                    if (targetFile.canExecute()) {
                        destFile.setExecutable(true, false)
                    }
                }
            }
        } catch (ex: Exception) {
            FileTreeCleaner.deleteRecursively(stagingDir)
            emit(AppResult.Error("Gagal mengekstrak arsip: ${ex.message}", ex))
            return@flow
        }

        unwrapSingleTopDirectoryIfNeeded(stagingDir)

        emit(AppResult.Progress("Ekstraksi selesai ($entryCount entri).", 0.75f))
        emit(AppResult.Success(stagingDir))
    }

    private fun isSafeRelativePath(path: String): Boolean {
        if (path.isBlank() || path.startsWith("/")) return false
        return path.split('/').none { it == ".." }
    }

    private fun resolveInsideStaging(stagingDir: File, relativePath: String): File? {
        val canonicalBase = stagingDir.canonicalFile
        val candidate = File(canonicalBase, relativePath).canonicalFile
        val basePrefix = canonicalBase.path.trimEnd(File.separatorChar) + File.separator
        return if (candidate.path == canonicalBase.path || candidate.path.startsWith(basePrefix)) {
            candidate
        } else {
            null
        }
    }

    private fun unwrapSingleTopDirectoryIfNeeded(stagingDir: File) {
        val hasDirectRootMarkers = File(stagingDir, "etc").exists() ||
            File(stagingDir, "bin").exists() ||
            File(stagingDir, "usr").exists()
        if (hasDirectRootMarkers) return

        val children = stagingDir.listFiles().orEmpty()
        if (children.size == 1 && children.first().isDirectory) {
            val wrapper = children.first()
            val nestedMarkers = File(wrapper, "etc").exists() ||
                File(wrapper, "bin").exists() ||
                File(wrapper, "usr").exists()
            if (nestedMarkers) {
                wrapper.listFiles().orEmpty().forEach { item ->
                    val dest = File(stagingDir, item.name)
                    if (dest.exists()) {
                        FileTreeCleaner.deleteRecursively(dest)
                    }
                    item.renameTo(dest)
                }
                FileTreeCleaner.deleteRecursively(wrapper)
            }
        }
    }

    private fun computeSha256(uri: Uri): String? {
        return runCatching {
            val digest = MessageDigest.getInstance("SHA-256")
            context.contentResolver.openInputStream(uri)?.use { input ->
                val buf = ByteArray(64 * 1024)
                var read = input.read(buf)
                while (read != -1) {
                    digest.update(buf, 0, read)
                    read = input.read(buf)
                }
            } ?: return null
            digest.digest().joinToString("") { "%02x".format(it) }
        }.getOrNull()
    }

    private fun resolveDisplayName(uri: Uri): String {
        val fromCursor = runCatching {
            context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                val idx = cursor.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
                if (idx >= 0 && cursor.moveToFirst()) cursor.getString(idx) else null
            }
        }.getOrNull()
        return fromCursor?.takeIf { it.isNotBlank() }
            ?: uri.lastPathSegment?.substringAfterLast('/')?.takeIf { it.isNotBlank() }
            ?: "rootfs.tar.gz"
    }

    private fun resolveFileSize(uri: Uri): Long {
        val fromCursor = runCatching {
            context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                val idx = cursor.getColumnIndex(android.provider.OpenableColumns.SIZE)
                if (idx >= 0 && cursor.moveToFirst() && !cursor.isNull(idx)) {
                    cursor.getLong(idx)
                } else {
                    -1L
                }
            }
        }.getOrNull() ?: -1L
        if (fromCursor > 0L) return fromCursor
        return runCatching {
            context.contentResolver.openAssetFileDescriptor(uri, "r")?.use { it.length } ?: 0L
        }.getOrDefault(0L).coerceAtLeast(0L)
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

    private class CountingInputStream(private val delegate: InputStream) : InputStream() {
        var bytesRead: Long = 0L
            private set

        override fun read(): Int {
            val b = delegate.read()
            if (b != -1) bytesRead++
            return b
        }

        override fun read(b: ByteArray, off: Int, len: Int): Int {
            val n = delegate.read(b, off, len)
            if (n > 0) bytesRead += n
            return n
        }

        override fun close() {
            delegate.close()
        }
    }
}
