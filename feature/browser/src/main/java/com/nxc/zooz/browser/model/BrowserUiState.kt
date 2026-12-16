package com.nxc.zooz.browser.model

import android.webkit.ConsoleMessage
import com.nxc.zooz.container.model.ProotContainer

data class ConsoleLogEntry(
    val level: ConsoleMessage.MessageLevel,
    val text: String
)

data class BrowserUiState(
    val tabs: List<BrowserTab> = listOf(BrowserTab(id = "tab_1", title = "Tab Baru", url = "http://localhost:3000")),
    val activeTabId: String = "tab_1",
    val urlInput: String = "http://localhost:3000",
    val isEditing: Boolean = false,
    val errorText: String? = null,
    val showConsole: Boolean = false,
    val showTabsSheet: Boolean = false,
    val showBookmarksHistorySheet: Boolean = false,
    val showDownloadsSheet: Boolean = false,
    val isBookmarked: Boolean = false,
    val showFindBar: Boolean = false,
    val findQuery: String = "",
    val activeMatchOrdinal: Int = 0,
    val numberOfMatches: Int = 0,
    val logs: List<ConsoleLogEntry> = emptyList(),
    val showDevPortBar: Boolean = true,
    val containers: List<ProotContainer> = emptyList(),
    val pendingDownload: PendingDownload? = null
) {
    val activeTab: BrowserTab
        get() = tabs.find { it.id == activeTabId } ?: tabs.firstOrNull() ?: BrowserTab()
}
