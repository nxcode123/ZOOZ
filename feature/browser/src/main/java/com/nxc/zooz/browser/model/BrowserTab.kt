package com.nxc.zooz.browser.model

import android.os.Bundle

data class BrowserTab(
    val id: String = "tab_1",
    val title: String = "Tab Baru",
    val url: String = "https://www.google.com",
    val isLoading: Boolean = false,
    val progress: Int = 0,
    val canGoBack: Boolean = false,
    val canGoForward: Boolean = false,
    val isDesktopMode: Boolean = false,
    val isIncognito: Boolean = false,
    val webViewSavedState: Bundle? = null
)
