package com.nxc.zooz.container.model

data class ArchiveInspectionReport(
    val fileName: String,
    val archiveFormat: String,
    val sizeBytes: Long,
    val detectedArch: String?,
    val deviceAbi: String,
    val archCompatible: Boolean,
    val hasTopLevelWrapper: Boolean,
    val topLevelEntryName: String?,
    val hasEtcDir: Boolean,
    val hasBinDir: Boolean,
    val entryCount: Int,
    val sha256Matched: Boolean? = null,
    val warnings: List<String> = emptyList(),
    val isValid: Boolean = false
)
