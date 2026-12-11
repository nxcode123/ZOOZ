package com.nxc.zooz.container.model

sealed interface RootfsState {
    data object NotInstalled : RootfsState

    data class Installing(
        val stage: String,
        val detail: String,
        val fraction: Float? = null
    ) : RootfsState

    data class Ready(
        val rootfsPath: String,
        val sizeBytes: Long,
        val arch: String? = null,
        val distroName: String? = null
    ) : RootfsState

    data class Corrupted(
        val reason: String
    ) : RootfsState
}
