package com.nxc.zooz.container.rootfs

import android.content.Context
import android.net.Uri
import android.os.ParcelFileDescriptor
import com.nxc.zooz.container.model.ArchiveInspectionReport
import com.nxc.zooz.core.arch.ArchiveInspector
import com.nxc.zooz.core.fs.FileTreeCleaner
import com.nxc.zooz.core.fs.StorageSpaceChecker
import com.nxc.zooz.core.fs.ZoozPaths
import com.nxc.zooz.core.logging.ZoozLogger
import com.nxc.zooz.core.result.AppResult
import com.nxc.zooz.data.nativebridge.NativeFsBridge
import java.io.BufferedInputStream
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.nio.file.Files
import java.nio.file.Paths
import java.security.MessageDigest
import java.util.Locale
import java.util.zip.GZIPInputStream
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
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

    fun inspectArchive(
        uri: Uri,
        deviceAbi: String,
        expectedSha256: String? = null
    ): Flow<AppResult<ArchiveInspectionReport>> = callbackFlow {
        val displayName = resolveDisplayName(uri)
        val sizeBytes = resolveFileSize(uri).coerceAtLeast(1L)
        val normalizedExpectedSha = expectedSha256?.trim()?.lowercase()?.takeIf { it.isNotEmpty() }

        trySend(AppResult.Progress("Membuka arsip $displayName (${String.format(Locale.US, "%.1f", sizeBytes / (1024.0 * 1024.0))} MB)...", 0.05f))

        var pfd: ParcelFileDescriptor? = null
        val archivePath: String = if (uri.scheme == "file") {
            uri.path ?: ""
        } else {
            pfd = try {
                context.contentResolver.openFileDescriptor(uri, "r")
            } catch (ex: Exception) {
                ZoozLogger.e("RootfsImporter", "Gagal membuka ParcelFileDescriptor untuk inspeksi: ${ex.message}", ex)
                null
            }
            if (pfd != null) {
                "/proc/self/fd/${pfd.fd}"
            } else {
                ""
            }
        }

        if (archivePath.isBlank()) {
            pfd?.close()
            trySend(AppResult.Error("Gagal mendapatkan path file arsip dari URI."))
            close()
            return@callbackFlow
        }

        trySend(AppResult.Progress("Memeriksa struktur arsip dan ELF binary...", 0.20f))

        try {
            val report = pfd?.use { descriptor ->
                val actualSize = descriptor.statSize.coerceAtLeast(0L).takeIf { it > 0L } ?: sizeBytes
                ArchiveInspector.inspectPath(
                    archivePath = archivePath,
                    displayName = displayName,
                    sizeBytes = actualSize,
                    deviceAbi = deviceAbi,
                    expectedSha256 = normalizedExpectedSha,
                    onProgress = { processed, total ->
                        val mbRead = processed / (1024.0 * 1024.0)
                        val fraction = if (total > 0L) {
                            0.20f + (0.75f * (processed.toFloat() / total.toFloat())).coerceIn(0f, 0.75f)
                        } else {
                            0.50f
                        }
                        val msg = String.format(Locale.US, "Memeriksa arsip... (%.1f MB dibaca)", mbRead)
                        trySend(AppResult.Progress(msg, fraction))
                    }
                )
            } ?: ArchiveInspector.inspectPath(
                archivePath = archivePath,
                displayName = displayName,
                sizeBytes = sizeBytes,
                deviceAbi = deviceAbi,
                expectedSha256 = normalizedExpectedSha,
                onProgress = { processed, total ->
                    val mbRead = processed / (1024.0 * 1024.0)
                    val fraction = if (total > 0L) {
                        0.20f + (0.75f * (processed.toFloat() / total.toFloat())).coerceIn(0f, 0.75f)
                    } else {
                        0.50f
                    }
                    val msg = String.format(Locale.US, "Memeriksa arsip... (%.1f MB dibaca)", mbRead)
                    trySend(AppResult.Progress(msg, fraction))
                }
            )
            trySend(AppResult.Progress("Pemeriksaan arsip selesai.", 1.0f))
            trySend(AppResult.Success(report))
            close()
        } catch (ex: Exception) {
            trySend(AppResult.Error("Gagal memeriksa arsip: ${ex.message}", ex))
            close()
        }
        awaitClose { pfd?.close() }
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
        val filePath = if (uri.scheme == "file") uri.path else uri.path?.let { File(it).absolutePath }
        if (!filePath.isNullOrBlank()) {
            val nativeHash = NativeFsBridge.computeSha256(filePath)
            if (!nativeHash.isNullOrBlank()) {
                return nativeHash
            }
        }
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
