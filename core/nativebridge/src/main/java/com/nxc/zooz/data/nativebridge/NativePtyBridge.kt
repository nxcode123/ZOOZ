package com.nxc.zooz.data.nativebridge

class NativePtyBridge {
    init {
        NativeBridgeLoader.loadNativeLibrary()
    }

    val isNativeReady: Boolean get() = NativeBridgeLoader.isNativeReady

    data class SpawnResult(
        val pid: Int,
        val masterFd: Int,
        val errorErrno: Int
    ) {
        val isSuccess: Boolean get() = errorErrno == 0
    }

    data class WaitResult(
        val hasExited: Boolean,
        val exitCode: Int,
        val statusCode: Int
    )

    external fun spawn(
        executable: String,
        argv: Array<String>,
        envp: Array<String>?,
        workingDir: String?,
        cols: Int,
        rows: Int
    ): SpawnResult

    external fun read(masterFd: Int, buffer: ByteArray, offset: Int, length: Int): Int

    external fun write(masterFd: Int, buffer: ByteArray, offset: Int, length: Int): Int

    external fun resize(masterFd: Int, cols: Int, rows: Int, xpixel: Int, ypixel: Int): Int

    external fun waitForChild(pid: Int, nonBlocking: Boolean): WaitResult

    external fun closeFd(fd: Int)

    external fun kill(pid: Int, signal: Int): Int

    companion object {
        const val SIGTERM = 15
        const val SIGKILL = 9
    }
}
