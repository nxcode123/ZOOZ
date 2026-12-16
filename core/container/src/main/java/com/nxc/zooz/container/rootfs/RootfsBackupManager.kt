package com.nxc.zooz.container.rootfs

import com.nxc.zooz.container.model.BackupSnapshot
import com.nxc.zooz.container.model.RootfsState
import com.nxc.zooz.core.fs.FileTreeCleaner
import com.nxc.zooz.core.fs.ZoozPaths
import com.nxc.zooz.core.logging.ZoozLogger
import com.nxc.zooz.core.result.AppResult
import com.nxc.zooz.data.nativebridge.NativeFsBridge
import com.nxc.zooz.data.nativebridge.NativeProgressCallback
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow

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
    ): Flow<AppResult<BackupSnapshot>> = callbackFlow {
        if (!targetRootfsDir.exists() || targetRootfsDir.listFiles().isNullOrEmpty()) {
            trySend(AppResult.Error("Tidak ada rootfs aktif untuk di-backup."))
            close()
            return@callbackFlow
        }

        trySend(AppResult.Progress("Menyiapkan snapshot rootfs...", 0.05f))

        val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val safeLabel = label
            ?.replace(Regex("[^a-zA-Z0-9_-]"), "_")
            ?.trim('_')
            ?.takeIf { it.isNotEmpty() }
        val snapshotId = if (safeLabel != null) "zooz_${safeLabel}_$timestamp" else "zooz_backup_$timestamp"
        val outFile = File(containerBackupDir(containerId), "$snapshotId.tar.gz")

        val progressCallback = NativeProgressCallback { processed, total ->
            val fraction = if (total > 0) (processed.toFloat() / total.toFloat()).coerceIn(0.05f, 0.95f) else 0.05f
            trySend(AppResult.Progress("Mengarsipkan rootfs ($processed/$total)...", fraction))
        }

        val success = try {
            NativeFsBridge.createBackup(
                sourceDir = targetRootfsDir.absolutePath,
                outputArchivePath = outFile.absolutePath,
                callback = progressCallback
            )
        } catch (ex: Exception) {
            ZoozLogger.e("RootfsBackupManager", "Error saat membuat backup native: ${ex.message}", ex)
            false
        }

        if (success && outFile.exists() && outFile.length() > 0) {
            trySend(AppResult.Progress("Backup selesai.", 1.0f))
            trySend(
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
        } else {
            outFile.delete()
            trySend(AppResult.Error("Gagal membuat backup rootfs dengan backend Rust."))
        }

        close()
        awaitClose { }
    }

    fun restoreBackup(
        snapshot: BackupSnapshot,
        targetRootfsDir: File = paths.rootfsDir
    ): Flow<AppResult<RootfsState.Ready>> = callbackFlow {
        val archiveFile = File(snapshot.filePath)
        if (!archiveFile.exists() || !archiveFile.isFile) {
            trySend(AppResult.Error("File backup tidak ditemukan: ${snapshot.filePath}"))
            close()
            return@callbackFlow
        }

        trySend(AppResult.Progress("Mengekstrak backup ke staging dengan backend Rust...", 0.1f))
        val stagingDir = paths.stagingRootfsDir
        FileTreeCleaner.deleteRecursively(stagingDir)
        stagingDir.mkdirs()

        val progressCallback = NativeProgressCallback { processed, total ->
            val fraction = if (total > 0) (processed.toFloat() / total.toFloat()).coerceIn(0.1f, 0.85f) else 0.1f
            trySend(AppResult.Progress("Mengekstrak backup rootfs...", fraction))
        }

        val errorMsg = try {
            NativeFsBridge.extractRootfs(
                archivePath = archiveFile.absolutePath,
                destDir = stagingDir.absolutePath,
                callback = progressCallback
            )
        } catch (ex: Exception) {
            val msg = "Error saat ekstrak restore backup native: ${ex.message}"
            ZoozLogger.e("RootfsBackupManager", msg, ex)
            msg
        }

        if (errorMsg != null) {
            FileTreeCleaner.deleteRecursively(stagingDir)
            ZoozLogger.e("RootfsBackupManager", "extractRootfs gagal: $errorMsg")
            trySend(AppResult.Error(errorMsg))
            close()
            return@callbackFlow
        }

        trySend(AppResult.Progress("Menukar direktori rootfs secara atomik...", 0.85f))
        swapStagingToTarget(stagingDir, targetRootfsDir)

        val sizeBytes = FileTreeCleaner.calculateDirectorySizeBytes(targetRootfsDir)
        val distro = OsReleaseParser.parse(targetRootfsDir)
        trySend(
            AppResult.Success(
                RootfsState.Ready(
                    rootfsPath = targetRootfsDir.absolutePath,
                    sizeBytes = sizeBytes,
                    arch = android.os.Build.SUPPORTED_ABIS.firstOrNull(),
                    distroName = distro
                )
            )
        )
        close()
        awaitClose { }
    }

    fun deleteSnapshot(snapshot: BackupSnapshot): AppResult<Unit> {
        val file = File(snapshot.filePath)
        if (!file.exists()) return AppResult.Success(Unit)
        return if (file.delete()) AppResult.Success(Unit)
        else AppResult.Error("Gagal menghapus file backup: ${snapshot.filePath}")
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
