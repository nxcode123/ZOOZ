package com.nxc.zooz.home.ui

data class ProotContainerUi(
    val id: String = "default",
    val name: String,
    val distroLabel: String,
    val architecture: String,
    val rootfsPath: String,
    val rootfsReady: Boolean,
    val isSessionRunning: Boolean,
    val isDesktopRunning: Boolean = false,
    val storageSizeLabel: String = "Menghitung...",
    val reclaimableCacheBytes: Long = 0L,
    val reclaimableCacheLabel: String = ""
)

data class HomeUiState(
    val containers: List<ProotContainerUi> = emptyList(),
    val isLoading: Boolean = true
)
