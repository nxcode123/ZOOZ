package com.nxc.zooz.container.rootfs

import java.io.File

object OsReleaseParser {

    fun parse(rootfsDir: File): String? {
        if (!rootfsDir.exists() || !rootfsDir.isDirectory) return null

        val candidateFiles = listOf(
            File(rootfsDir, "etc/os-release"),
            File(rootfsDir, "usr/lib/os-release")
        )

        val osReleaseFile = candidateFiles.firstOrNull { it.exists() && it.isFile } ?: return null

        val properties = mutableMapOf<String, String>()
        try {
            osReleaseFile.forEachLine { line ->
                val trimmed = line.trim()
                if (trimmed.isNotEmpty() && !trimmed.startsWith("#") && trimmed.contains("=")) {
                    val parts = trimmed.split("=", limit = 2)
                    val key = parts[0].trim()
                    val value = parts[1].trim().removeSurrounding("\"").removeSurrounding("'")
                    properties[key] = value
                }
            }
        } catch (_: Exception) {
            return null
        }

        val id = properties["ID"]?.lowercase().orEmpty()
        val name = properties["NAME"].orEmpty()
        val versionId = properties["VERSION_ID"].orEmpty()
        val prettyName = properties["PRETTY_NAME"].orEmpty()

        return when {
            id.contains("ubuntu") || name.lowercase().contains("ubuntu") -> {
                val ver = if (versionId.isNotEmpty()) versionId.substringBefore(".") else "24"
                "Ubuntu/$ver"
            }
            id.contains("debian") || name.lowercase().contains("debian") -> {
                val ver = if (versionId.isNotEmpty()) versionId.substringBefore(".") else "12"
                "Debian/$ver"
            }
            id.contains("alpine") || name.lowercase().contains("alpine") -> {
                val ver = if (versionId.isNotEmpty()) versionId else "3.19"
                "Alpine/$ver"
            }
            name.isNotEmpty() && versionId.isNotEmpty() -> {
                "$name/$versionId"
            }
            prettyName.isNotEmpty() -> {
                prettyName
            }
            name.isNotEmpty() -> {
                name
            }
            else -> null
        }
    }
}
