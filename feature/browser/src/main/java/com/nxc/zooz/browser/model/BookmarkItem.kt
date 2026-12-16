package com.nxc.zooz.browser.model

data class BookmarkItem(
    val id: String,
    val title: String,
    val url: String,
    val createdAt: Long = System.currentTimeMillis()
)
