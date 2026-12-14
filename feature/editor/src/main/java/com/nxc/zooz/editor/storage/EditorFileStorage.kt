package com.nxc.zooz.editor.storage

import com.nxc.zooz.editor.bridge.RustEditorBridge
import java.io.File

object EditorFileStorage {
    fun openFile(path: String): Long = RustEditorBridge.openFile(path)

    fun saveFile(bufferId: Long, path: String): Boolean = RustEditorBridge.saveFile(bufferId, path)

    fun closeBuffer(bufferId: Long) = RustEditorBridge.closeBuffer(bufferId)

    fun isBinaryFile(file: File): Boolean {
        if (!file.exists() || !file.isFile) return false
        return try {
            val bytes = file.inputStream().use { stream ->
                val buf = ByteArray(8192)
                val read = stream.read(buf)
                if (read > 0) buf.copyOf(read) else ByteArray(0)
            }
            bytes.contains(0.toByte())
        } catch (e: Exception) {
            false
        }
    }
}
