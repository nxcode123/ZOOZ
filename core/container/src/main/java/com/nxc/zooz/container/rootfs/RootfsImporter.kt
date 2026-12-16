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
import com.nxc.zooz.data.nativebridge.NativeProgressCallback
import java.io.File
import java.io.InputStream
import java.security.MessageDigest
import java.util.Locale
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow

class RootfsImporter(
    private val context: Context,
    private val paths: ZoozPaths
) {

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
    ): Flow<AppResult<File>> = callbackFlow {
        trySend(AppResult.Progress("Menyiapkan direktori staging rootfs...", 0.05f))

        if (!expectedSha256.isNullOrBlank()) {
            trySend(AppResult.Progress("Memverifikasi checksum SHA-256...", 0.10f))
            val actualHash = computeSha256(uri)
            if (actualHash == null || !actualHash.equals(expectedSha256.trim(), ignoreCase = true)) {
                trySend(AppResult.Error("Verifikasi SHA-256 gagal: hash tidak cocok."))
                close()
                return@callbackFlow
            }
        }

        val stagingDir = paths.stagingRootfsDir
        FileTreeCleaner.deleteRecursively(stagingDir)
        stagingDir.mkdirs()

        val displayName = resolveDisplayName(uri)
        val totalBytes = resolveFileSize(uri).coerceAtLeast(1L)

        val targetBase = stagingDir.parentFile ?: stagingDir
        val minRequired = (totalBytes * 2).coerceAtLeast(500 * 1024 * 1024L)
        if (!StorageSpaceChecker.hasEnoughSpace(targetBase, minRequired)) {
            val availStr = StorageSpaceChecker.formatBytes(StorageSpaceChecker.getAvailableBytes(targetBase))
            val reqStr = StorageSpaceChecker.formatBytes(minRequired)
            val msg = "Ruang penyimpanan tidak mencukupi untuk ekstraksi rootfs: dibutuhkan $reqStr, tersedia $availStr"
            ZoozLogger.e("RootfsImporter", msg)
            trySend(AppResult.Error(msg))
            close()
            return@callbackFlow
        }
        ZoozLogger.i("RootfsImporter", "Memulai ekstraksi rootfs (Rust engine) $displayName (ukuran arsip: ${totalBytes / (1024 * 1024)} MB)")

        trySend(AppResult.Progress("Mengekstrak arsip $displayName dengan backend Rust...", 0.15f))

        var pfd: ParcelFileDescriptor? = null
        val archivePath: String = if (uri.scheme == "file") {
            uri.path ?: ""
        } else {
            pfd = try {
                context.contentResolver.openFileDescriptor(uri, "r")
            } catch (ex: Exception) {
                ZoozLogger.e("RootfsImporter", "Gagal membuka ParcelFileDescriptor: ${ex.message}", ex)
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

        var firstProgressCall = true
        val progressCallback = NativeProgressCallback { bytesProcessed, total ->
            if (firstProgressCall) {
                firstProgressCall = false
                ZoozLogger.i("RootfsImporter", "progressCallback pertama kali dipanggil: bytesProcessed=$bytesProcessed, total=$total")
            }
            val ratio = if (total > 0) (bytesProcessed.toFloat() / total.toFloat()).coerceIn(0f, 1f) else 0f
            val progress = 0.15f + (ratio * 0.60f)
            val mbRead = bytesProcessed / (1024 * 1024)
            val mbTotal = total / (1024 * 1024)
            trySend(
                AppResult.Progress(
                    message = "Mengekstrak rootfs: ${mbRead}/${mbTotal} MB (${(ratio * 100).toInt()}%)",
                    fraction = progress
                )
            )
        }

        val errorMsg = if (pfd != null) {
            pfd.use { descriptor ->
                val expectedSize = descriptor.statSize.coerceAtLeast(0L).takeIf { it > 0L } ?: totalBytes
                try {
                    NativeFsBridge.extractRootfs(
                        archivePath = archivePath,
                        destDir = stagingDir.absolutePath,
                        expectedTotalBytes = expectedSize,
                        callback = progressCallback
                    )
                } catch (ex: Exception) {
                    val msg = "Exception saat memanggil NativeFsBridge.extractRootfs: ${ex.message}"
                    ZoozLogger.e("RootfsImporter", msg, ex)
                    msg
                }
            }
        } else {
            try {
                NativeFsBridge.extractRootfs(
                    archivePath = archivePath,
                    destDir = stagingDir.absolutePath,
                    expectedTotalBytes = totalBytes,
                    callback = progressCallback
                )
            } catch (ex: Exception) {
                val msg = "Exception saat memanggil NativeFsBridge.extractRootfs: ${ex.message}"
                ZoozLogger.e("RootfsImporter", msg, ex)
                msg
            }
        }

        ZoozLogger.i("RootfsImporter", "extractRootfs selesai: errorMsg=$errorMsg")

        if (errorMsg != null) {
            FileTreeCleaner.deleteRecursively(stagingDir)
            ZoozLogger.e("RootfsImporter", "extractRootfs gagal: $errorMsg")
            trySend(AppResult.Error(errorMsg))
            close()
            return@callbackFlow
        }

        unwrapSingleTopDirectoryIfNeeded(stagingDir)

        trySend(AppResult.Progress("Ekstraksi selesai.", 0.75f))
        trySend(AppResult.Success(stagingDir))
        close()

        awaitClose { }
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
