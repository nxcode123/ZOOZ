package com.nxc.zooz.core.system

import android.os.Debug
import java.io.File
import java.util.Locale

object MemoryMonitor {

    fun getTotalUsedRamLabel(childPids: Collection<Int> = emptyList()): String {
        val memInfo = Debug.MemoryInfo()
        Debug.getMemoryInfo(memInfo)
        var totalKb = memInfo.totalPss.coerceAtLeast(0).toLong()

        for (pid in childPids) {
            if (pid > 0) {
                totalKb += readVmRssKb(pid)
            }
        }

        val totalMb = totalKb / 1024.0
        return if (totalMb >= 1024.0) {
            String.format(Locale.US, "%.1f GB", totalMb / 1024.0)
        } else {
            "${totalMb.toInt()} MB"
        }
    }

    private fun readVmRssKb(pid: Int): Long = runCatching {
        val statusFile = File("/proc/$pid/status")
        if (!statusFile.canRead()) return 0L
        statusFile.useLines { lines ->
            lines.firstOrNull { it.startsWith("VmRSS:") }
                ?.removePrefix("VmRSS:")
                ?.trim()
                ?.split(Regex("\\s+"))
                ?.firstOrNull()
                ?.toLongOrNull() ?: 0L
        }
    }.getOrDefault(0L)
}
