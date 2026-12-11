package com.nxc.zooz.container.model

data class SystemAuditReport(
    val deviceAbi: String,
    val supportedAbis: List<String>,
    val androidSdkInt: Int,
    val internalFreeBytes: Long,
    val internalTotalBytes: Long,
    val hasProotBinary: Boolean,
    val hasProotLoaderBinary: Boolean,
    val hasBusyboxBinary: Boolean,
    val nativeLibsDir: String,
    val hasNotificationPermission: Boolean,
    val hasStoragePermission: Boolean,
    val rootfsInstalled: Boolean,
    val notes: List<String> = emptyList()
) {
    val hasMinimumStorage: Boolean
        get() = internalFreeBytes >= 512L * 1024L * 1024L

    val isReadyForInstall: Boolean
        get() = hasProotBinary && hasProotLoaderBinary && hasMinimumStorage
}
