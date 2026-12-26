package com.nxc.zooz.data.nativebridge

import androidx.annotation.Keep
import java.io.File

@Keep
fun interface NativeProgressCallback {
    fun onProgress(bytesProcessed: Long, total: Long)
}

@Keep
@Suppress("unused")
class NativeFsBridge {
    init {
        NativeBridgeLoader.ensureLoaded()
    }

    val isNativeReady: Boolean get() = NativeBridgeLoader.isNativeReady

    external fun nativeDeleteTree(path: String): Boolean
    external fun nativeCalculateDirSize(path: String): Long
    external fun nativeComputeSha256(path: String): String?
    external fun nativeExtractRootfs(
        archivePath: String,
        destDir: String,
        expectedTotalBytes: Long,
        callback: NativeProgressCallback?
    ): String?

    external fun nativeCreateBackup(
        sourceDir: String,
        outputArchivePath: String,
        callback: NativeProgressCallback?
    ): Boolean

    external fun nativeAuditRootfs(rootfsDir: String): String?

    fun deleteTree(path: String): Boolean {
        if (!isNativeReady) return false
        return try {
            nativeDeleteTree(path)
        } catch (_: Throwable) {
            false
        }
    }

    fun calculateDirSize(path: String): Long {
        if (!isNativeReady) return -1L
        return try {
            nativeCalculateDirSize(path)
        } catch (_: Throwable) {
            -1L
        }
    }

    fun computeSha256(path: String): String? {
        if (!isNativeReady) return null
        return try {
            nativeComputeSha256(path)
        } catch (_: Throwable) {
            null
        }
    }

    fun extractRootfs(
        archivePath: String,
        destDir: String,
        expectedTotalBytes: Long = 0L,
        callback: NativeProgressCallback? = null
    ): String? {
        if (!isNativeReady) return "Native library not ready"
        return try {
            val actualExpected = if (expectedTotalBytes > 0L) {
                expectedTotalBytes
            } else {
                runCatching { File(archivePath).length() }.getOrDefault(0L).coerceAtLeast(0L)
            }
            nativeExtractRootfs(archivePath, destDir, actualExpected, callback)
        } catch (ex: Throwable) {
            "Exception in extractRootfs: ${ex.message}"
        }
    }

    fun createBackup(
        sourceDir: String,
        outputArchivePath: String,
        callback: NativeProgressCallback? = null
    ): Boolean {
        if (!isNativeReady) return false
        return try {
            nativeCreateBackup(sourceDir, outputArchivePath, callback)
        } catch (_: Throwable) {
            false
        }
    }

    fun auditRootfs(rootfsDir: String): String? {
        if (!isNativeReady) return null
        return try {
            nativeAuditRootfs(rootfsDir)
        } catch (_: Throwable) {
            null
        }
    }

    companion object {
        private val instance = NativeFsBridge()

        fun deleteTree(path: String): Boolean = instance.deleteTree(path)
        fun calculateDirSize(path: String): Long = instance.calculateDirSize(path)
        fun computeSha256(path: String): String? = instance.computeSha256(path)
        fun extractRootfs(
            archivePath: String,
            destDir: String,
            expectedTotalBytes: Long = 0L,
            callback: NativeProgressCallback? = null
        ): String? = instance.extractRootfs(archivePath, destDir, expectedTotalBytes, callback)

        fun createBackup(
            sourceDir: String,
            outputArchivePath: String,
            callback: NativeProgressCallback? = null
        ): Boolean = instance.createBackup(sourceDir, outputArchivePath, callback)

        fun auditRootfs(rootfsDir: String): String? = instance.auditRootfs(rootfsDir)
    }
}
