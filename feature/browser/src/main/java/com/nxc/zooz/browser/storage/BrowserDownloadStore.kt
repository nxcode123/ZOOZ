package com.nxc.zooz.browser.storage

import com.nxc.zooz.browser.model.BrowserDownloadItem
import com.nxc.zooz.browser.model.DownloadStatus
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

object BrowserDownloadStore {
    private val _downloads = MutableStateFlow<List<BrowserDownloadItem>>(emptyList())
    val downloads: StateFlow<List<BrowserDownloadItem>> = _downloads.asStateFlow()

    fun addDownload(item: BrowserDownloadItem) {
        _downloads.update { list ->
            listOf(item) + list.filterNot { it.id == item.id }
        }
    }

    fun updateProgress(id: String, bytesDownloaded: Long, totalBytes: Long) {
        _downloads.update { list ->
            list.map { item ->
                if (item.id == id) {
                    item.copy(
                        bytesDownloaded = bytesDownloaded,
                        totalBytes = if (totalBytes > 0) totalBytes else item.totalBytes,
                        status = DownloadStatus.DOWNLOADING
                    )
                } else item
            }
        }
    }

    fun markCompleted(id: String, filePath: String?) {
        _downloads.update { list ->
            list.map { item ->
                if (item.id == id) {
                    item.copy(
                        status = DownloadStatus.COMPLETED,
                        filePath = filePath,
                        bytesDownloaded = if (item.totalBytes > 0) item.totalBytes else item.bytesDownloaded
                    )
                } else item
            }
        }
    }

    fun markFailed(id: String, errorMessage: String) {
        _downloads.update { list ->
            list.map { item ->
                if (item.id == id) {
                    item.copy(
                        status = DownloadStatus.FAILED,
                        errorMessage = errorMessage
                    )
                } else item
            }
        }
    }

    fun removeDownload(id: String) {
        _downloads.update { list ->
            list.filterNot { it.id == id }
        }
    }

    fun clearCompleted() {
        _downloads.update { list ->
            list.filterNot { it.status == DownloadStatus.COMPLETED }
        }
    }

    fun clearAll() {
        _downloads.value = emptyList()
    }
}
