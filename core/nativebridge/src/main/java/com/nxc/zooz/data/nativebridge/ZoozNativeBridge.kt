package com.nxc.zooz.data.nativebridge

import androidx.annotation.Keep

@Keep
object ZoozNativeBridge {
    init {
        NativeBridgeLoader.loadNativeLibrary()
    }

    val isNativeReady: Boolean get() = NativeBridgeLoader.isNativeReady

    external fun nativeInit(callback: Any): Int
    external fun startSession(
        sessionId: String,
        executable: String,
        argv: Array<String>,
        envpKeys: Array<String>,
        envpVals: Array<String>,
        workingDir: String,
        cols: Int,
        rows: Int
    ): Int

    external fun writeInput(sessionId: String, data: ByteArray): Int
    external fun resizeTerminal(sessionId: String, cols: Int, rows: Int, xpixel: Int, ypixel: Int): Int
    external fun closeSession(sessionId: String): Int

    external fun buildProotLaunchConfig(configJson: String): String?
    external fun parseAnsiToViewport(rawText: String, cols: Int, rows: Int): String?
}
