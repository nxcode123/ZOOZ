package com.nxc.zooz.container.model

data class ContainerStorageInfo(
    val totalBytes: Long = 0L,
    val reclaimableCacheBytes: Long = 0L,
    val formattedTotal: String = "0 MB",
    val formattedCache: String = ""
)
