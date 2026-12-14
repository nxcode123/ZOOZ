package com.nxc.zooz.data.nativebridge

import com.nxc.zooz.core.logging.ZoozLogger

object NativeBridgeLoader {
    private const val TAG = "NativeBridgeLoader"

    @Volatile
    var isNativeReady: Boolean = false
        private set

    @Volatile
    var nativeLoadError: Throwable? = null
        private set

    init {
        loadNativeLibrary()
    }

    @Synchronized
    fun ensureLoaded(): Boolean {
        if (isNativeReady) return true
        val loaded = loadNativeLibrary()
        if (!loaded && nativeLoadError != null) {
            throw nativeLoadError!!
        }
        return loaded
    }

    @Synchronized
    fun loadNativeLibrary(): Boolean {
        if (isNativeReady) return true
        return try {
            System.loadLibrary("zooz_backend")
            isNativeReady = true
            nativeLoadError = null
            ZoozLogger.i(TAG, "Native library 'zooz_backend' loaded successfully.")
            true
        } catch (e: UnsatisfiedLinkError) {
            isNativeReady = false
            nativeLoadError = e
            ZoozLogger.e(TAG, "UnsatisfiedLinkError loading 'zooz_backend': ${e.message}", e)
            false
        } catch (e: Exception) {
            isNativeReady = false
            nativeLoadError = e
            ZoozLogger.e(TAG, "Error loading 'zooz_backend': ${e.message}", e)
            false
        }
    }
}
