package com.nxc.zooz.browser.model

enum class DownloadStatus {
    PENDING,
    DOWNLOADING,
    COMPLETED,
    FAILED
}

data class BrowserDownloadItem(
    val id: String,
    val fileName: String,
    val destination: String,
    val bytesDownloaded: Long = 0L,
    val totalBytes: Long = -1L,
    val status: DownloadStatus = DownloadStatus.PENDING,
    val errorMessage: String? = null,
    val filePath: String? = null,
    val timestamp: Long = System.currentTimeMillis()
)
