package com.nxc.zooz.container.repository

import android.net.Uri
import com.nxc.zooz.container.model.ArchiveInspectionReport
import com.nxc.zooz.container.model.BackupSnapshot
import com.nxc.zooz.container.model.ProotConfig
import com.nxc.zooz.container.model.ProotContainer
import com.nxc.zooz.container.model.RootfsState
import com.nxc.zooz.container.model.SystemAuditReport
import com.nxc.zooz.container.model.UserAccountConfig
import com.nxc.zooz.core.result.AppResult
import kotlinx.coroutines.flow.Flow
import java.io.File

interface RootfsRepository {
    fun observeContainers(): Flow<List<ProotContainer>>
    suspend fun getContainer(containerId: String): ProotContainer?
    suspend fun touchContainer(containerId: String)
    fun generateContainerId(distroName: String): String
    fun getRootfsDir(containerId: String): File
    suspend fun registerContainer(container: ProotContainer)
    suspend fun deleteContainer(containerId: String)
    suspend fun isRootfsReady(containerId: String): Boolean

    suspend fun getContainerStorageInfo(containerId: String): com.nxc.zooz.container.model.ContainerStorageInfo
    suspend fun cleanContainerCache(containerId: String): Long

    fun observeRootfsState(): Flow<RootfsState>

    suspend fun refreshRootfsState()

    suspend fun runSystemAudit(): AppResult<SystemAuditReport>

    fun inspectArchive(
        archiveUri: Uri,
        expectedSha256: String? = null
    ): Flow<AppResult<ArchiveInspectionReport>>

    fun installRootfs(
        archiveUri: Uri,
        prootConfig: ProotConfig,
        userConfig: UserAccountConfig,
        expectedSha256: String? = null,
        containerId: String? = null,
        containerName: String? = null,
        distroLabel: String? = null
    ): Flow<AppResult<RootfsState.Ready>>

    suspend fun verifyBoot(
        forceDisableSeccomp: Boolean = false
    ): AppResult<String>

    suspend fun listBackups(containerId: String? = null): AppResult<List<BackupSnapshot>>

    fun createBackup(containerId: String? = null, label: String? = null): Flow<AppResult<BackupSnapshot>>

    fun restoreBackup(containerId: String? = null, snapshot: BackupSnapshot): Flow<AppResult<RootfsState.Ready>>

    suspend fun deleteBackup(snapshot: BackupSnapshot): AppResult<Unit>

    suspend fun resetRootfs(): AppResult<Unit>
}
