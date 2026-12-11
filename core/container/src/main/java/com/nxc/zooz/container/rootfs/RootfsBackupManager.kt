package com.nxc.zooz.container.rootfs

import com.nxc.zooz.container.model.BackupSnapshot
import com.nxc.zooz.container.model.RootfsState
import com.nxc.zooz.core.fs.FileTreeCleaner
import com.nxc.zooz.core.fs.ZoozPaths
import com.nxc.zooz.core.result.AppResult
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.nio.file.Files
import java.nio.file.Paths
import java.nio.file.StandardCopyOption
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import org.apache.commons.compress.archivers.tar.TarArchiveEntry
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream
import org.apache.commons.compress.archivers.tar.TarArchiveOutputStream
import org.apache.commons.compress.archivers.tar.TarConstants

class RootfsBackupManager(
    private val paths: ZoozPaths
) {

    private fun containerBackupDir(containerId: String?): File {
        val folderName = containerId?.takeIf { it.isNotBlank() } ?: "default"
        return File(paths.backupsDir, folderName).apply { mkdirs() }
    }

    fun listSnapshots(containerId: String? = null): AppResult<List<BackupSnapshot>> {
        val dir = containerBackupDir(containerId)
        return runCatching {
            val files = dir.listFiles()
                .orEmpty()
                .filter { it.isFile && it.name.endsWith(".tar.gz") }
                .sortedByDescending { it.lastModified() }

            files.map { file ->
                val id = file.name.removeSuffix(".tar.gz")
                BackupSnapshot(
                    id = id,
                    displayName = id.replace('_', ' '),
                    filePath = file.absolutePath,
                    sizeBytes = file.length(),
                    createdAtEpochMs = file.lastModified(),
                    distroHint = containerId ?: "ZOOZ Rootfs Snapshot"
                )
            }
        }.fold(
            onSuccess = { AppResult.Success(it) },
            onFailure = { ex ->
                AppResult.Error("Gagal membaca daftar backup: ${ex.message}", ex)
            }
        )
    }

    fun createBackup(
        containerId: String? = null,
        targetRootfsDir: File = paths.rootfsDir,
        label: String? = null
    ): Flow<AppResult<BackupSnapshot>> = flow {
        if (!targetRootfsDir.exists() || targetRootfsDir.listFiles().isNullOrEmpty()) {
            emit(AppResult.Error("Tidak ada rootfs aktif untuk di-backup."))
            return@flow
        }

        emit(AppResult.Progress("Menyiapkan snapshot rootfs...", 0.05f))

        val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val safeLabel = label
            ?.replace(Regex("[^a-zA-Z0-9_-]"), "_")
            ?.trim('_')
            ?.takeIf { it.isNotEmpty() }
        val snapshotId = if (safeLabel != null) "zooz_${safeLabel}_$timestamp" else "zooz_backup_$timestamp"
        val outFile = File(containerBackupDir(containerId), "$snapshotId.tar.gz")

        val allEntries = mutableListOf<File>()
        collectEntries(targetRootfsDir, allEntries)
        val total = allEntries.size.coerceAtLeast(1)

        var processed = 0
        try {
            FileOutputStream(outFile).use { fos ->
                BufferedOutputStream(fos, 64 * 1024).use { bos ->
                    GZIPOutputStream(bos).use { gzos ->
                        TarArchiveOutputStream(gzos).use { tarOut ->
                            tarOut.setLongFileMode(TarArchiveOutputStream.LONGFILE_POSIX)
                            val rootPath = targetRootfsDir.toPath()

                            for (file in allEntries) {
                                val relName = rootPath.relativize(file.toPath())
                                    .toString()
                                    .replace('\\', '/')
                                if (relName.isEmpty()) continue

                                val isSymlink = Files.isSymbolicLink(file.toPath())
                                if (isSymlink) {
                                    val entry = TarArchiveEntry(relName, TarConstants.LF_SYMLINK)
                                    entry.linkName = Files.readSymbolicLink(file.toPath()).toString()
                                    tarOut.putArchiveEntry(entry)
                                    tarOut.closeArchiveEntry()
                                } else {
                                    val entry = TarArchiveEntry(file, relName)
                                    if (file.isFile && file.canExecute()) {
                                        entry.mode = 493 // 0755 octal
                                    }
                                    tarOut.putArchiveEntry(entry)
                                    if (file.isFile) {
                                        FileInputStream(file).use { fis ->
                                            fis.copyTo(tarOut, bufferSize = 32 * 1024)
                                        }
                                    }
                                    tarOut.closeArchiveEntry()
                                }

                                processed++
                                if (processed % 200 == 0) {
                                    val fraction = (processed.toFloat() / total.toFloat()).coerceIn(0.05f, 0.95f)
                                    emit(AppResult.Progress("Mengarsipkan rootfs ($processed/$total)...", fraction))
                                }
                            }
                            tarOut.finish()
                        }
                    }
                }
            }
        } catch (ex: Exception) {
            outFile.delete()
            emit(AppResult.Error("Gagal membuat backup rootfs: ${ex.message}", ex))
            return@flow
        }

        emit(AppResult.Progress("Backup selesai.", 1.0f))
        emit(
            AppResult.Success(
                BackupSnapshot(
                    id = snapshotId,
                    displayName = snapshotId.replace('_', ' '),
                    filePath = outFile.absolutePath,
                    sizeBytes = outFile.length(),
                    createdAtEpochMs = outFile.lastModified(),
                    distroHint = containerId ?: "ZOOZ Rootfs Snapshot"
                )
            )
        )
    }

    fun restoreBackup(
        snapshot: BackupSnapshot,
        targetRootfsDir: File = paths.rootfsDir
    ): Flow<AppResult<RootfsState.Ready>> = flow {
        val archiveFile = File(snapshot.filePath)
        if (!archiveFile.exists() || !archiveFile.isFile) {
            emit(AppResult.Error("File backup tidak ditemukan: ${snapshot.filePath}"))
            return@flow
        }

        emit(AppResult.Progress("Mengekstrak backup ke staging...", 0.1f))
        val stagingDir = paths.stagingRootfsDir
        FileTreeCleaner.deleteRecursively(stagingDir)
        stagingDir.mkdirs()

        try {
            FileInputStream(archiveFile).use { fis ->
                BufferedInputStream(fis, 64 * 1024).use { bis ->
                    GZIPInputStream(bis).use { gzis ->
                        TarArchiveInputStream(gzis).use { tarIn ->
                            var entry: TarArchiveEntry? = tarIn.nextTarEntry
                            while (entry != null) {
                                val cleanName = entry.name
                                    .removePrefix("./")
                                    .removePrefix("/")
                                    .trimEnd('/')
                                if (cleanName.isNotEmpty() && !cleanName.contains("..")) {
                                    val target = File(stagingDir, cleanName)
                                    when {
                                        entry.isDirectory -> {
                                            target.mkdirs()
                                        }
                                        entry.isSymbolicLink -> {
                                            target.parentFile?.mkdirs()
                                            Files.deleteIfExists(target.toPath())
                                            Files.createSymbolicLink(
                                                target.toPath(),
                                                Paths.get(entry.linkName)
                                            )
                                        }
                                        else -> {
                                            target.parentFile?.mkdirs()
                                            FileOutputStream(target).use { out ->
                                                tarIn.copyTo(out, bufferSize = 32 * 1024)
                                            }
                                            if ((entry.mode and 0b001_000_000) != 0) {
                                                target.setExecutable(true, false)
                                            }
                                        }
                                    }
                                }
                                entry = tarIn.nextTarEntry
                            }
                        }
                    }
                }
            }
        } catch (ex: Exception) {
            FileTreeCleaner.deleteRecursively(stagingDir)
            emit(AppResult.Error("Gagal mengekstrak backup: ${ex.message}", ex))
            return@flow
        }

        emit(AppResult.Progress("Menukar direktori rootfs secara atomik...", 0.85f))
        swapStagingToTarget(stagingDir, targetRootfsDir)

        val sizeBytes = FileTreeCleaner.calculateDirectorySizeBytes(targetRootfsDir)
        val distro = OsReleaseParser.parse(targetRootfsDir)
        emit(
            AppResult.Success(
                RootfsState.Ready(
                    rootfsPath = targetRootfsDir.absolutePath,
                    sizeBytes = sizeBytes,
                    arch = android.os.Build.SUPPORTED_ABIS.firstOrNull(),
                    distroName = distro
                )
            )
        )
    }

    fun deleteSnapshot(snapshot: BackupSnapshot): AppResult<Unit> {
        val file = File(snapshot.filePath)
        if (!file.exists()) return AppResult.Success(Unit)
        return if (file.delete()) AppResult.Success(Unit)
        else AppResult.Error("Gagal menghapus file backup: ${snapshot.filePath}")
    }

    private fun collectEntries(dir: File, out: MutableList<File>) {
        val children = dir.listFiles().orEmpty()
        for (child in children) {
            out.add(child)
            if (child.isDirectory && !Files.isSymbolicLink(child.toPath())) {
                collectEntries(child, out)
            }
        }
    }

    private fun swapStagingToTarget(stagingDir: File, targetRootfsDir: File) {
        targetRootfsDir.parentFile?.mkdirs()
        val oldDir = File(targetRootfsDir.parentFile, "${targetRootfsDir.name}_old")
        FileTreeCleaner.deleteRecursively(oldDir)

        if (targetRootfsDir.exists()) {
            Files.move(
                targetRootfsDir.toPath(),
                oldDir.toPath(),
                StandardCopyOption.REPLACE_EXISTING
            )
        }
        Files.move(
            stagingDir.toPath(),
            targetRootfsDir.toPath(),
            StandardCopyOption.REPLACE_EXISTING
        )
        FileTreeCleaner.deleteRecursively(oldDir)
    }
}
