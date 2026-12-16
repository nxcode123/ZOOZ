package com.nxc.zooz.browser.model

sealed interface DownloadDestination {
    data object HpStorage : DownloadDestination
    data class ProotContainerTarget(
        val containerId: String,
        val containerName: String,
        val rootfsPath: String
    ) : DownloadDestination
}
