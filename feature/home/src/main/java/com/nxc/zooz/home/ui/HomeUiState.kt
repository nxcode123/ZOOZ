package com.nxc.zooz.home.ui

import com.nxc.zooz.core.update.AppUpdateInfo

data class ProotContainerUi(
    val id: String = "default",
    val name: String,
    val distroLabel: String,
    val systemAndShellLabel: String,
    val architecture: String,
    val rootfsPath: String,
    val rootfsReady: Boolean,
    val isSessionRunning: Boolean,
    val isDesktopRunning: Boolean = false,
    val terminalCount: Int = 0,
    val isGuiActive: Boolean = false,
    val storageSizeBytes: Long = 0L,
    val storageSizeLabel: String = "Menghitung...",
    val reclaimableCacheBytes: Long = 0L,
    val reclaimableCacheLabel: String = "",
    val desktopLabel: String = "CLI Only",
    val lastUsedLabel: String = "Belum pernah"
)

data class HomeUiState(
    val containers: List<ProotContainerUi> = emptyList(),
    val isLoading: Boolean = true,
    val availableUpdate: AppUpdateInfo? = null,
    val showUpdateDialog: Boolean = false,
    val currentVersion: String = ""
)
