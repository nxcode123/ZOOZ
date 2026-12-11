package com.nxc.zooz.container.model

data class BackupSnapshot(
    val id: String,
    val displayName: String,
    val filePath: String,
    val sizeBytes: Long,
    val createdAtEpochMs: Long,
    val distroHint: String? = null
)
