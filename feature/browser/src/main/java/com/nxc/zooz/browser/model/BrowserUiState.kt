package com.nxc.zooz.browser.model

import android.webkit.ConsoleMessage
import com.nxc.zooz.container.model.ProotContainer

data class ConsoleLogEntry(
    val level: ConsoleMessage.MessageLevel,
    val text: String
)

data class BrowserUiState(
    val tabs: List<BrowserTab> = listOf(BrowserTab(id = "tab_1", title = "Tab Baru", url = "https://www.google.com")),
    val activeTabId: String = "tab_1",
    val urlInput: String = "https://www.google.com",
    val isEditing: Boolean = false,
    val errorText: String? = null,
    val showConsole: Boolean = false,
    val showTabsSheet: Boolean = false,
    val showBookmarksHistorySheet: Boolean = false,
    val showDownloadsSheet: Boolean = false,
    val showMenuSheet: Boolean = false,
    val isBookmarked: Boolean = false,
    val showFindBar: Boolean = false,
    val findQuery: String = "",
    val activeMatchOrdinal: Int = 0,
    val numberOfMatches: Int = 0,
    val logs: List<ConsoleLogEntry> = emptyList(),
    val showDevPortBar: Boolean = true,
    val isBrowserFullscreen: Boolean = false,
    val isPlayInBackground: Boolean = true,
    val containers: List<ProotContainer> = emptyList(),
    val pendingDownload: PendingDownload? = null,
    val pendingNewWindowUrl: String? = null,
    val contextMenuData: com.nxc.zooz.browser.ui.dialogs.ContextMenuData? = null
) {
    val activeTab: BrowserTab
        get() = tabs.find { it.id == activeTabId } ?: tabs.firstOrNull() ?: BrowserTab()
}
