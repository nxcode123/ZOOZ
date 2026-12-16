package com.nxc.zooz.data.nativebridge

import androidx.annotation.Keep

@Keep
@Suppress("unused")
class NativeInspectorBridge {
    init {
        NativeBridgeLoader.ensureLoaded()
    }

    val isNativeReady: Boolean get() = NativeBridgeLoader.isNativeReady

    external fun nativeInspectElf(path: String): String?
    external fun nativeInspectArchiveHeader(path: String): String?
    external fun nativeInspectArchive(
        path: String,
        expectedTotalBytes: Long,
        callback: NativeProgressCallback?
    ): String?

    fun inspectElf(path: String): String? {
        if (!isNativeReady) return null
        return try {
            nativeInspectElf(path)
        } catch (_: Throwable) {
            null
        }
    }

    fun inspectArchiveHeader(path: String): String? {
        if (!isNativeReady) return null
        return try {
            nativeInspectArchiveHeader(path)
        } catch (_: Throwable) {
            null
        }
    }

    fun inspectArchive(
        path: String,
        expectedTotalBytes: Long = 0L,
        callback: NativeProgressCallback? = null
    ): String? {
        if (!isNativeReady) return null
        return try {
            nativeInspectArchive(path, expectedTotalBytes, callback)
        } catch (_: Throwable) {
            null
        }
    }

    companion object {
        private val instance = NativeInspectorBridge()

        fun inspectElf(path: String): String? = instance.inspectElf(path)
        fun inspectArchiveHeader(path: String): String? = instance.inspectArchiveHeader(path)
        fun inspectArchive(
            path: String,
            expectedTotalBytes: Long = 0L,
            callback: NativeProgressCallback? = null
        ): String? = instance.inspectArchive(path, expectedTotalBytes, callback)
    }
}
