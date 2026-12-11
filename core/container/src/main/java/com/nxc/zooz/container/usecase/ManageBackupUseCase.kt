package com.nxc.zooz.container.usecase

import com.nxc.zooz.container.model.BackupSnapshot
import com.nxc.zooz.container.model.RootfsState
import com.nxc.zooz.container.repository.RootfsRepository
import com.nxc.zooz.core.result.AppResult
import kotlinx.coroutines.flow.Flow

class ManageBackupUseCase(
    private val repository: RootfsRepository
) {
    suspend fun listBackups(containerId: String? = null): AppResult<List<BackupSnapshot>> {
        return repository.listBackups(containerId)
    }

    fun createBackup(containerId: String? = null, label: String? = null): Flow<AppResult<BackupSnapshot>> {
        return repository.createBackup(
            containerId = containerId,
            label = label?.trim()?.takeIf { it.isNotEmpty() }
        )
    }

    fun restoreBackup(containerId: String? = null, snapshot: BackupSnapshot): Flow<AppResult<RootfsState.Ready>> {
        return repository.restoreBackup(containerId = containerId, snapshot = snapshot)
    }

    suspend fun deleteBackup(snapshot: BackupSnapshot): AppResult<Unit> {
        return repository.deleteBackup(snapshot = snapshot)
    }

    suspend fun resetRootfs(): AppResult<Unit> {
        return repository.resetRootfs()
    }
}
