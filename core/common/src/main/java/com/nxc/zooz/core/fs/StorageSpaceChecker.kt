package com.nxc.zooz.core.fs

import android.os.StatFs
import java.io.File
import java.util.Locale

object StorageSpaceChecker {

    fun getAvailableBytes(dir: File): Long {
        return try {
            val targetDir = if (dir.exists()) dir else (dir.parentFile ?: dir)
            val stat = StatFs(targetDir.absolutePath)
            stat.availableBytes
        } catch (e: Exception) {
            0L
        }
    }

    fun getTotalBytes(dir: File): Long {
        return try {
            val targetDir = if (dir.exists()) dir else (dir.parentFile ?: dir)
            val stat = StatFs(targetDir.absolutePath)
            stat.totalBytes
        } catch (e: Exception) {
            0L
        }
    }

    fun hasEnoughSpace(dir: File, requiredBytes: Long): Boolean {
        val available = getAvailableBytes(dir)
        return available >= requiredBytes
    }

    fun formatBytes(bytes: Long): String {
        if (bytes <= 0) return "0 B"
        if (bytes < 1024) return "$bytes B"
        val exp = (Math.log(bytes.toDouble()) / Math.log(1024.0)).toInt().coerceAtLeast(1)
        val index = (exp - 1).coerceIn(0, 5)
        val pre = "KMGTPE"[index]
        val value = bytes / Math.pow(1024.0, (index + 1).toDouble())
        return String.format(Locale.US, "%.2f %cB", value, pre)
    }
}
