package com.nxc.zooz.data.nativebridge

import java.nio.ByteBuffer

class NativeVncBridge {

    init {
        NativeBridgeLoader.ensureLoaded()
    }

    val isNativeReady: Boolean get() = NativeBridgeLoader.isNativeReady

    fun connect(host: String, port: Int = 5900, password: String? = null): Long {
        if (!NativeBridgeLoader.ensureLoaded()) return -1L
        return nativeConnect(host, port, password)
    }

    fun disconnect(clientId: Long) {
        if (clientId <= 0) return
        NativeBridgeLoader.ensureLoaded()
        nativeDisconnect(clientId)
    }

    fun getResolution(clientId: Long): Pair<Int, Int>? {
        if (clientId <= 0) return null
        NativeBridgeLoader.ensureLoaded()
        val packed = nativeGetResolution(clientId)
        if (packed <= 0L) return null
        val width = (packed ushr 32).toInt()
        val height = (packed and 0xFFFFFFFFL).toInt()
        return Pair(width, height)
    }

    fun copyFramebufferIfDirty(clientId: Long, targetBuffer: ByteBuffer): Boolean {
        if (clientId <= 0) return false
        NativeBridgeLoader.ensureLoaded()
        return nativeCopyFramebufferIfDirty(clientId, targetBuffer)
    }

    fun copyFramebufferIfDirtyWithRect(clientId: Long, targetBuffer: ByteBuffer, outRect: IntArray): Boolean {
        if (clientId <= 0 || outRect.size < 4) return false
        NativeBridgeLoader.ensureLoaded()
        return nativeCopyFramebufferIfDirtyWithRect(clientId, targetBuffer, outRect)
    }

    fun sendPointerEvent(clientId: Long, x: Int, y: Int, buttonMask: Int) {
        if (clientId <= 0) return
        NativeBridgeLoader.ensureLoaded()
        nativeSendPointerEvent(clientId, x, y, buttonMask)
    }

    fun sendKeyEvent(clientId: Long, keysym: Int, down: Boolean) {
        if (clientId <= 0) return
        NativeBridgeLoader.ensureLoaded()
        nativeSendKeyEvent(clientId, keysym, down)
    }

    fun getLastError(clientId: Long): String? {
        if (clientId <= 0) return null
        NativeBridgeLoader.ensureLoaded()
        return nativeGetLastError(clientId)
    }

    external fun nativeConnect(host: String, port: Int, password: String?): Long

    external fun nativeDisconnect(clientId: Long)

    external fun nativeGetResolution(clientId: Long): Long

    external fun nativeCopyFramebufferIfDirty(clientId: Long, targetBuffer: ByteBuffer): Boolean

    external fun nativeCopyFramebufferIfDirtyWithRect(clientId: Long, targetBuffer: ByteBuffer, outRect: IntArray): Boolean

    external fun nativeSendPointerEvent(clientId: Long, x: Int, y: Int, buttonMask: Int)

    external fun nativeSendKeyEvent(clientId: Long, keysym: Int, down: Boolean)

    external fun nativeGetLastError(clientId: Long): String?
}
