package com.nxc.zooz.core.testing.fakes

import android.net.Uri
import com.nxc.zooz.container.model.ArchiveInspectionReport
import com.nxc.zooz.container.model.BackupSnapshot
import com.nxc.zooz.container.model.ContainerStorageInfo
import com.nxc.zooz.container.model.ProotConfig
import com.nxc.zooz.container.model.ProotContainer
import com.nxc.zooz.container.model.RootfsState
import com.nxc.zooz.container.model.SystemAuditReport
import com.nxc.zooz.container.model.UserAccountConfig
import com.nxc.zooz.container.repository.RootfsRepository
import com.nxc.zooz.core.result.AppResult
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flow
import java.io.File
import java.util.UUID

class FakeRootfsRepository(
    initialState: RootfsState = RootfsState.NotInstalled,
    initialContainers: List<ProotContainer> = emptyList()
) : RootfsRepository {

    private val _rootfsState = MutableStateFlow(initialState)
    private val _containers = MutableStateFlow(initialContainers)
    private val _backups = mutableListOf<BackupSnapshot>()

    override fun observeContainers(): Flow<List<ProotContainer>> = _containers.asStateFlow()

    override suspend fun getContainer(containerId: String): ProotContainer? {
        touchContainer(containerId)
        return _containers.value.firstOrNull { it.id == containerId }
    }

    override suspend fun touchContainer(containerId: String) {
        val list = _containers.value
        val index = list.indexOfFirst { it.id == containerId }
        if (index != -1) {
            val updated = list[index].copy(lastUsedAt = System.currentTimeMillis())
            val newList = list.toMutableList()
            newList[index] = updated
            _containers.value = newList
        }
    }

    override fun generateContainerId(distroName: String): String {
        return "${distroName.lowercase()}-${UUID.randomUUID().toString().take(8)}"
    }

    override fun getRootfsDir(containerId: String): File {
        return File("/tmp/zooz_test/containers/$containerId/rootfs")
    }

    override suspend fun registerContainer(container: ProotContainer) {
        val current = _containers.value.filterNot { it.id == container.id }
        _containers.value = current + container
    }

    override suspend fun deleteContainer(containerId: String) {
        _containers.value = _containers.value.filterNot { it.id == containerId }
    }

    override suspend fun isRootfsReady(containerId: String): Boolean {
        return _rootfsState.value is RootfsState.Ready
    }

    override suspend fun getContainerStorageInfo(containerId: String): ContainerStorageInfo {
        return ContainerStorageInfo(
            totalBytes = 1024 * 1024 * 500,
            reclaimableCacheBytes = 1024 * 1024 * 50,
            formattedTotal = "500 MB",
            formattedCache = "50 MB"
        )
    }

    override suspend fun cleanContainerCache(containerId: String): Long = 1024 * 1024 * 50

    override fun observeRootfsState(): Flow<RootfsState> = _rootfsState.asStateFlow()

    override suspend fun refreshRootfsState() {
        // no-op for fake
    }

    override suspend fun runSystemAudit(): AppResult<SystemAuditReport> {
        return AppResult.Success(
            SystemAuditReport(
                deviceAbi = "arm64-v8a",
                supportedAbis = listOf("arm64-v8a"),
                androidSdkInt = 35,
                internalFreeBytes = 5 * 1024 * 1024 * 1024L,
                internalTotalBytes = 64 * 1024 * 1024 * 1024L,
                hasProotBinary = true,
                hasProotLoaderBinary = true,
                hasBusyboxBinary = true,
                nativeLibsDir = "/tmp/zooz_test/lib",
                hasNotificationPermission = true,
                hasStoragePermission = true,
                rootfsInstalled = true,
                notes = emptyList()
            )
        )
    }

    override fun inspectArchive(archiveUri: Uri, expectedSha256: String?): Flow<AppResult<ArchiveInspectionReport>> = flow {
        emit(
            AppResult.Success(
                ArchiveInspectionReport(
                    fileName = "ubuntu-rootfs.tar.xz",
                    archiveFormat = "tar.xz",
                    sizeBytes = 100 * 1024 * 1024,
                    detectedArch = "arm64",
                    deviceAbi = "arm64-v8a",
                    archCompatible = true,
                    hasTopLevelWrapper = false,
                    topLevelEntryName = null,
                    hasEtcDir = true,
                    hasBinDir = true,
                    entryCount = 1000,
                    sha256Matched = true,
                    warnings = emptyList(),
                    isValid = true
                )
            )
        )
    }

    override fun installRootfs(
        archiveUri: Uri,
        prootConfig: ProotConfig,
        userConfig: UserAccountConfig,
        expectedSha256: String?,
        containerId: String?,
        containerName: String?,
        distroLabel: String?
    ): Flow<AppResult<RootfsState.Ready>> = flow {
        val ready = RootfsState.Ready(
            distroName = containerName ?: "Ubuntu",
            arch = "arm64",
            rootfsPath = "/tmp/zooz_test/rootfs",
            sizeBytes = 500 * 1024 * 1024
        )
        _rootfsState.value = ready
        emit(AppResult.Success(ready))
    }

    override suspend fun verifyBoot(forceDisableSeccomp: Boolean): AppResult<String> {
        return AppResult.Success("Boot test passed successfully.")
    }

    override suspend fun listBackups(containerId: String?): AppResult<List<BackupSnapshot>> {
        return AppResult.Success(_backups.toList())
    }

    override fun createBackup(containerId: String?, label: String?): Flow<AppResult<BackupSnapshot>> = flow {
        val snapshot = BackupSnapshot(
            id = UUID.randomUUID().toString(),
            displayName = label ?: "Snapshot",
            filePath = "/tmp/zooz_test/backup.tar.gz",
            sizeBytes = 100 * 1024 * 1024,
            createdAtEpochMs = System.currentTimeMillis()
        )
        _backups.add(snapshot)
        emit(AppResult.Success(snapshot))
    }

    override fun restoreBackup(containerId: String?, snapshot: BackupSnapshot): Flow<AppResult<RootfsState.Ready>> = flow {
        val ready = RootfsState.Ready(
            distroName = "Restored Ubuntu",
            arch = "arm64",
            rootfsPath = "/tmp/zooz_test/rootfs",
            sizeBytes = 500 * 1024 * 1024
        )
        _rootfsState.value = ready
        emit(AppResult.Success(ready))
    }

    override suspend fun deleteBackup(snapshot: BackupSnapshot): AppResult<Unit> {
        _backups.removeAll { it.id == snapshot.id }
        return AppResult.Success(Unit)
    }

    override suspend fun resetRootfs(): AppResult<Unit> {
        _rootfsState.value = RootfsState.NotInstalled
        return AppResult.Success(Unit)
    }
}
