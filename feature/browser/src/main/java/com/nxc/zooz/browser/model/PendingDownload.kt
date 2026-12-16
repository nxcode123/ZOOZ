package com.nxc.zooz.browser.model

import java.util.UUID

data class PendingDownload(
    val id: String = UUID.randomUUID().toString(),
    val url: String,
    val userAgent: String? = null,
    val contentDisposition: String? = null,
    val mimeType: String? = null,
    val contentLength: Long = -1L,
    val fileName: String
)
