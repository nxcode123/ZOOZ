package com.nxc.zooz.core.fs

import android.content.Context
import android.os.Environment
import java.io.File

class ZoozPaths(context: Context) {

    private val appContext: Context = context.applicationContext

    val baseDir: File
        get() = File(appContext.filesDir, "zooz").apply { mkdirs() }

    val binDir: File
        get() = File(baseDir, "bin").apply { mkdirs() }

    val rootfsDir: File
        get() = File(baseDir, "rootfs")

    val stagingRootfsDir: File
        get() = File(baseDir, "rootfs_staging")

    val oldRootfsDir: File
        get() = File(baseDir, "rootfs_old")

    val backupsDir: File
        get() = File(baseDir, "backups")

    val tmpDir: File
        get() = File(baseDir, "tmp").apply {
            mkdirs()
            runCatching {
                setReadable(true, true)
                setWritable(true, true)
                setExecutable(true, true)
            }
        }

    val shmDir: File
        get() = File(baseDir, "shm").apply {
            mkdirs()
            runCatching {
                setReadable(true, false)
                setWritable(true, false)
                setExecutable(true, false)
            }
        }

    val nativeLibsDir: File
        get() = File(appContext.applicationInfo.nativeLibraryDir)

    val prootBinary: File
        get() = ensureExecutable(File(nativeLibsDir, "libproot.so"))

    val prootLoaderBinary: File
        get() {
            val fileNew = File(nativeLibsDir, "libload-libproot.so")
            val fileOld = File(nativeLibsDir, "load-libproot.so")
            return when {
                fileNew.exists() -> ensureExecutable(fileNew)
                fileOld.exists() -> ensureExecutable(fileOld)
                else -> ensureExecutable(fileNew)
            }
        }

    val busyboxBinary: File
        get() = ensureExecutable(File(nativeLibsDir, "libbusybox.so"))

    private fun ensureExecutable(file: File): File {
        if (file.exists() && !file.canExecute()) {
            runCatching {
                file.setReadable(true, false)
                file.setExecutable(true, false)
            }
        }
        return file
    }

    val sharedStorageDir: File
        get() = Environment.getExternalStorageDirectory()

    fun ensureBaseDirectories() {
        baseDir.mkdirs()
        binDir.mkdirs()
        backupsDir.mkdirs()
        tmpDir.mkdirs()
        shmDir.mkdirs()
    }

    fun prepareExecutableLoader(): File? {
        val src = prootLoaderBinary
        return if (src.exists() && src.canExecute()) src else null
    }

    fun hasActiveRootfs(): Boolean {
        val dir = rootfsDir
        if (!dir.exists() || !dir.isDirectory) return false
        val hasBin = File(dir, "bin").exists() || File(dir, "usr/bin").exists()
        val hasEtc = File(dir, "etc").exists()
        val hasUsr = File(dir, "usr").exists()
        val hasRoot = File(dir, "root").exists()
        return hasBin && hasEtc && hasUsr && hasRoot
    }

    fun backupArchiveFile(snapshotId: String): File {
        backupsDir.mkdirs()
        return File(backupsDir, "$snapshotId.tar.gz")
    }
}
