package com.nxc.zooz.container.model

data class ProotContainer(
    val id: String,
    val name: String,
    val distroLabel: String,
    val architecture: String,
    val rootfsPath: String,
    val createdAt: Long = System.currentTimeMillis()
)
