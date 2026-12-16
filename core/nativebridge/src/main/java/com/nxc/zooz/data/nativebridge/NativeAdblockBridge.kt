package com.nxc.zooz.data.nativebridge

import androidx.annotation.Keep

@Keep
@Suppress("unused")
class NativeAdblockBridge {
    init {
        NativeBridgeLoader.ensureLoaded()
    }

    val isNativeReady: Boolean get() = NativeBridgeLoader.isNativeReady

    external fun nativeInitAdblock(rules: String): Boolean
    external fun nativeShouldBlockUrl(url: String, sourceUrl: String, resourceType: String): Boolean

    fun initAdblock(rules: String): Boolean {
        if (!isNativeReady) return false
        return nativeInitAdblock(rules)
    }

    fun shouldBlockUrl(url: String, sourceUrl: String, resourceType: String): Boolean {
        if (!isNativeReady) return false
        return nativeShouldBlockUrl(url, sourceUrl, resourceType)
    }
}
