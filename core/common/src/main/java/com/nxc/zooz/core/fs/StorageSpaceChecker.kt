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
        if (bytes < 1024) return "$bytes B"
        val exp = (Math.log(bytes.toDouble()) / Math.log(1024.0)).toInt()
        val pre = "KMGTPE"[exp - 1]
        val value = bytes / Math.pow(1024.0, exp.toDouble())
        return String.format(Locale.US, "%.2f %cB", value, pre)
    }
}
