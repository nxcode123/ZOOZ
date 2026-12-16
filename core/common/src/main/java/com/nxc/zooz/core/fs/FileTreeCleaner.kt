package com.nxc.zooz.core.fs

import com.nxc.zooz.data.nativebridge.NativeFsBridge
import java.io.File
import java.nio.file.Files
import java.nio.file.LinkOption

object FileTreeCleaner {

    fun deleteRecursively(target: File): Boolean {
        val nativeDeleted = NativeFsBridge.deleteTree(target.absolutePath)
        if (nativeDeleted) {
            return true
        }
        if (!target.exists() && !Files.isSymbolicLink(target.toPath())) {
            return true
        }
        if (Files.isSymbolicLink(target.toPath())) {
            return runCatching {
                Files.deleteIfExists(target.toPath())
            }.getOrDefault(false)
        }
        if (target.isDirectory) {
            val children = target.listFiles().orEmpty()
            for (child in children) {
                if (!deleteRecursively(child)) {
                    return false
                }
            }
        }
        return runCatching {
            target.setWritable(true, false)
            Files.deleteIfExists(target.toPath())
        }.getOrElse {
            target.delete()
        }
    }

    fun cleanDirectoryContents(dir: File): Boolean {
        if (!dir.exists()) {
            return dir.mkdirs()
        }
        if (!dir.isDirectory) {
            return false
        }
        val children = dir.listFiles().orEmpty()
        var allDeleted = true
        for (child in children) {
            if (!deleteRecursively(child)) {
                allDeleted = false
            }
        }
        return allDeleted
    }

    fun calculateDirectorySizeBytes(file: File): Long {
        val nativeSize = NativeFsBridge.calculateDirSize(file.absolutePath)
        if (nativeSize >= 0L) {
            return nativeSize
        }
        if (!file.exists()) return 0L
        if (Files.isSymbolicLink(file.toPath())) return 0L
        if (file.isFile) return file.length()
        val children = file.listFiles().orEmpty()
        var total = 0L
        for (child in children) {
            total += calculateDirectorySizeBytes(child)
        }
        return total
    }

    fun resolveRealPathOrNull(file: File): String? {
        return runCatching {
            file.toPath().toRealPath(LinkOption.NOFOLLOW_LINKS).toString()
        }.getOrNull()
    }
}
