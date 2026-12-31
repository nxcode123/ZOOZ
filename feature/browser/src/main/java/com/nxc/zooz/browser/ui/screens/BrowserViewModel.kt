package com.nxc.zooz.browser.ui.screens

import android.app.Application
import android.content.Context
import android.os.Bundle
import android.webkit.ConsoleMessage
import android.webkit.CookieManager
import android.webkit.WebStorage
import android.webkit.WebView
import android.widget.Toast
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.nxc.zooz.browser.engine.BrowserDownloadHandler
import com.nxc.zooz.browser.manager.BrowserUrlHelper
import com.nxc.zooz.browser.model.BrowserDownloadItem
import com.nxc.zooz.browser.model.BrowserTab
import com.nxc.zooz.browser.model.BrowserUiState
import com.nxc.zooz.browser.model.ConsoleLogEntry
import com.nxc.zooz.browser.model.DownloadDestination
import com.nxc.zooz.browser.model.DownloadStatus
import com.nxc.zooz.browser.model.PendingDownload
import com.nxc.zooz.browser.storage.BrowserBookmarkStore
import com.nxc.zooz.browser.storage.BrowserDownloadStore
import com.nxc.zooz.browser.storage.BrowserHistoryStore
import com.nxc.zooz.container.repository.RootfsRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File

private const val MAX_LOGS = 500

class BrowserViewModel(
    application: Application,
    private val rootfsRepository: RootfsRepository? = null,
    val browserTabManager: com.nxc.zooz.browser.manager.BrowserTabManager = com.nxc.zooz.browser.manager.BrowserTabManager(application.applicationContext)
) : AndroidViewModel(application) {

    private val prefs = application.getSharedPreferences("zooz_browser_prefs", Context.MODE_PRIVATE)

    private val _uiState = MutableStateFlow(
        BrowserUiState(
            showDevPortBar = prefs.getBoolean("show_dev_port_bar", true),
            isPlayInBackground = prefs.getBoolean("is_play_in_background", true)
        )
    )
    val uiState: StateFlow<BrowserUiState> = _uiState.asStateFlow()

    init {
        rootfsRepository?.let { repo ->
            viewModelScope.launch {
                repo.observeContainers().collect { containerList ->
                    _uiState.update { it.copy(containers = containerList) }
                }
            }
        }
    }

    fun setPendingDownload(pending: PendingDownload?) {
        _uiState.update { it.copy(pendingDownload = pending) }
    }

    fun setShowDownloadsSheet(show: Boolean) {
        _uiState.update { it.copy(showDownloadsSheet = show) }
    }

    fun confirmDownload(
        pending: PendingDownload,
        destination: DownloadDestination,
        context: Context,
        webView: WebView?
    ) {
        setPendingDownload(null)
        when (destination) {
            is DownloadDestination.HpStorage -> {
                val item = BrowserDownloadItem(
                    id = pending.id,
                    fileName = pending.fileName,
                    destination = "Penyimpanan HP (Downloads)",
                    totalBytes = pending.contentLength,
                    status = DownloadStatus.DOWNLOADING
                )
                BrowserDownloadStore.addDownload(item)

                if (pending.url.startsWith("data:")) {
                    BrowserDownloadHandler.saveDataUri(context, pending.url, pending.mimeType, pending.fileName, pending.id)
                } else if (pending.url.startsWith("blob:")) {
                    BrowserDownloadHandler.triggerBlobFetch(webView, pending.url, pending.mimeType, pending.fileName, pending.id, null)
                } else {
                    BrowserDownloadHandler.downloadViaManager(context, pending)
                }
            }
            is DownloadDestination.ProotContainerTarget -> {
                val rootfsDir = rootfsRepository?.getRootfsDir(destination.containerId)
                    ?: File(destination.rootfsPath)
                val targetDir = File(rootfsDir, "root/Downloads")
                val destLabel = "${destination.containerName} -> ~/Downloads"

                val item = BrowserDownloadItem(
                    id = pending.id,
                    fileName = pending.fileName,
                    destination = destLabel,
                    totalBytes = pending.contentLength,
                    status = DownloadStatus.DOWNLOADING
                )
                BrowserDownloadStore.addDownload(item)

                if (pending.url.startsWith("blob:")) {
                    BrowserDownloadHandler.triggerBlobFetch(
                        webView = webView,
                        blobUrl = pending.url,
                        mimeType = pending.mimeType,
                        filename = pending.fileName,
                        downloadId = pending.id,
                        targetDirPath = targetDir.absolutePath
                    )
                } else {
                    viewModelScope.launch {
                        BrowserDownloadHandler.downloadToContainer(
                            context = context,
                            url = pending.url,
                            fileName = pending.fileName,
                            userAgent = pending.userAgent,
                            targetDir = targetDir,
                            downloadId = pending.id
                        )
                    }
                }
            }
        }
        setShowDownloadsSheet(true)
    }

    fun setPendingNewWindowUrl(url: String?) {
        _uiState.update { it.copy(pendingNewWindowUrl = url) }
    }

    fun setContextMenuData(data: com.nxc.zooz.browser.ui.dialogs.ContextMenuData?) {
        _uiState.update { it.copy(contextMenuData = data) }
    }

    fun openNewWindowInCurrentTab(url: String) {
        setPendingNewWindowUrl(null)
        loadUrl(url)
    }

    fun openNewWindowInNewTab(url: String) {
        setPendingNewWindowUrl(null)
        val activeIncognito = _uiState.value.activeTab.isIncognito
        addNewTab(url = url, isIncognito = activeIncognito)
    }

    fun toggleDevPortBar() {
        val newValue = !_uiState.value.showDevPortBar
        prefs.edit().putBoolean("show_dev_port_bar", newValue).apply()
        _uiState.update { it.copy(showDevPortBar = newValue) }
    }

    fun initUrl(initialUrl: String) {
        val currentTab = _uiState.value.activeTab
        if (currentTab.url == "https://www.google.com" && initialUrl != "https://www.google.com") {
            val normalized = BrowserUrlHelper.normalizeUrl(initialUrl)
            updateActiveTab { it.copy(url = normalized) }
            _uiState.update { it.copy(urlInput = normalized) }
        }
    }

    fun addNewTab(url: String = "https://www.google.com", isIncognito: Boolean = false) {
        val newTabId = "tab_${System.currentTimeMillis()}"
        val normalized = BrowserUrlHelper.normalizeUrl(url)
        val newTab = BrowserTab(
            id = newTabId,
            title = if (isIncognito) "Tab Samaran" else "Tab Baru",
            url = normalized,
            isIncognito = isIncognito
        )
        _uiState.update { state ->
            state.copy(
                tabs = state.tabs + newTab,
                activeTabId = newTabId,
                urlInput = normalized,
                errorText = null
            )
        }
    }

    fun switchTab(tabId: String) {
        val targetTab = _uiState.value.tabs.find { it.id == tabId } ?: return
        _uiState.update { state ->
            state.copy(
                activeTabId = tabId,
                urlInput = targetTab.url,
                errorText = null,
                showTabsSheet = false
            )
        }
    }

    fun closeTab(tabId: String, onClosed: (String) -> Unit = {}) {
        onClosed(tabId)
        _uiState.update { state ->
            val updatedTabs = state.tabs.filterNot { it.id == tabId }
            if (updatedTabs.isEmpty()) {
                val newId = "tab_${System.currentTimeMillis()}"
                val defaultTab = BrowserTab(id = newId, title = "Tab Baru", url = "https://www.google.com")
                state.copy(
                    tabs = listOf(defaultTab),
                    activeTabId = newId,
                    urlInput = defaultTab.url,
                    errorText = null
                )
            } else {
                val nextActiveId = if (state.activeTabId == tabId) {
                    updatedTabs.last().id
                } else {
                    state.activeTabId
                }
                val activeTab = updatedTabs.find { it.id == nextActiveId } ?: updatedTabs.last()
                state.copy(
                    tabs = updatedTabs,
                    activeTabId = activeTab.id,
                    urlInput = activeTab.url,
                    errorText = null
                )
            }
        }
    }

    fun onUrlInputChanged(input: String) {
        _uiState.update { it.copy(urlInput = input) }
    }

    fun setEditing(isEditing: Boolean) {
        _uiState.update { it.copy(isEditing = isEditing) }
    }

    fun loadUrl(rawUrl: String) {
        val target = BrowserUrlHelper.normalizeUrl(rawUrl)
        if (target.isEmpty()) return
        updateActiveTab { it.copy(url = target) }
        _uiState.update {
            it.copy(
                urlInput = target,
                errorText = null
            )
        }
    }

    fun onPageStarted(url: String?) {
        val newUrl = url ?: _uiState.value.activeTab.url
        updateActiveTab {
            it.copy(
                url = newUrl,
                isLoading = true
            )
        }
        _uiState.update { state ->
            state.copy(
                errorText = null,
                urlInput = if (!state.isEditing) newUrl else state.urlInput
            )
        }
    }

    fun onPageFinished(
        url: String?,
        title: String?,
        historyStore: BrowserHistoryStore? = null,
        bookmarkStore: BrowserBookmarkStore? = null
    ) {
        val active = _uiState.value.activeTab
        val newUrl = url ?: active.url
        val newTitle = title?.takeIf { it.isNotBlank() } ?: active.title
        updateActiveTab {
            it.copy(
                url = newUrl,
                title = newTitle,
                isLoading = false
            )
        }
        _uiState.update { state ->
            state.copy(
                urlInput = if (!state.isEditing) newUrl else state.urlInput
            )
        }

        if (!active.isIncognito && historyStore != null && newUrl.isNotBlank()) {
            viewModelScope.launch {
                historyStore.addHistory(newTitle, newUrl)
            }
        }

        if (bookmarkStore != null && newUrl.isNotBlank()) {
            checkBookmarkStatus(bookmarkStore, newUrl)
        }
    }

    fun syncNavigation(canGoBack: Boolean, canGoForward: Boolean, url: String? = null) {
        val active = _uiState.value.activeTab
        val newUrl = url ?: active.url
        updateActiveTab {
            it.copy(
                url = newUrl,
                canGoBack = canGoBack,
                canGoForward = canGoForward
            )
        }
        _uiState.update { state ->
            state.copy(
                urlInput = if (!state.isEditing) newUrl else state.urlInput
            )
        }
    }

    fun setProgress(progress: Int) {
        updateActiveTab { it.copy(progress = progress) }
    }

    fun setErrorText(errorText: String?) {
        _uiState.update { it.copy(errorText = errorText) }
    }

    fun toggleDesktopMode() {
        updateActiveTab { it.copy(isDesktopMode = !it.isDesktopMode) }
    }

    fun setShowConsole(show: Boolean) {
        _uiState.update { it.copy(showConsole = show) }
    }

    fun setShowTabsSheet(show: Boolean) {
        _uiState.update { it.copy(showTabsSheet = show) }
    }

    fun setShowBookmarksHistorySheet(show: Boolean) {
        _uiState.update { it.copy(showBookmarksHistorySheet = show) }
    }

    fun setShowMenuSheet(show: Boolean) {
        _uiState.update { it.copy(showMenuSheet = show) }
    }

    fun setShowFindBar(show: Boolean) {
        _uiState.update { state ->
            state.copy(
                showFindBar = show,
                findQuery = if (!show) "" else state.findQuery,
                activeMatchOrdinal = if (!show) 0 else state.activeMatchOrdinal,
                numberOfMatches = if (!show) 0 else state.numberOfMatches
            )
        }
    }

    fun setFindQuery(query: String) {
        _uiState.update { it.copy(findQuery = query) }
    }

    fun updateFindResult(activeMatchOrdinal: Int, numberOfMatches: Int) {
        _uiState.update {
            it.copy(
                activeMatchOrdinal = activeMatchOrdinal,
                numberOfMatches = numberOfMatches
            )
        }
    }

    fun checkBookmarkStatus(bookmarkStore: BrowserBookmarkStore, url: String = _uiState.value.activeTab.url) {
        viewModelScope.launch {
            val bookmarked = bookmarkStore.isBookmarked(url)
            _uiState.update { it.copy(isBookmarked = bookmarked) }
        }
    }

    fun toggleBookmark(bookmarkStore: BrowserBookmarkStore) {
        val active = _uiState.value.activeTab
        val url = active.url
        if (url.isBlank() || url == "about:blank") return
        viewModelScope.launch {
            if (_uiState.value.isBookmarked) {
                bookmarkStore.removeBookmark(url)
                _uiState.update { it.copy(isBookmarked = false) }
            } else {
                bookmarkStore.addBookmark(active.title.ifBlank { url }, url)
                _uiState.update { it.copy(isBookmarked = true) }
            }
        }
    }

    fun clearBrowsingData(
        webView: WebView?,
        historyStore: BrowserHistoryStore? = null,
        context: Context
    ) {
        runCatching {
            webView?.clearCache(true)
            WebStorage.getInstance().deleteAllData()
            CookieManager.getInstance().removeAllCookies(null)
            CookieManager.getInstance().flush()
        }
        historyStore?.let { store ->
            viewModelScope.launch {
                store.clearHistory()
            }
        }
        Toast.makeText(context, "Data browsing, cache, dan cookie telah dibersihkan", Toast.LENGTH_SHORT).show()
    }

    fun addLog(level: ConsoleMessage.MessageLevel, text: String) {
        _uiState.update { state ->
            val newLogs = state.logs.toMutableList()
            if (newLogs.size >= MAX_LOGS) {
                newLogs.removeAt(0)
            }
            newLogs.add(ConsoleLogEntry(level, text))
            state.copy(logs = newLogs)
        }
    }

    fun clearLogs() {
        _uiState.update { it.copy(logs = emptyList()) }
    }

    fun toggleBrowserFullscreen() {
        _uiState.update { it.copy(isBrowserFullscreen = !it.isBrowserFullscreen) }
    }

    fun setBrowserFullscreen(enabled: Boolean) {
        _uiState.update { it.copy(isBrowserFullscreen = enabled) }
    }

    fun saveActiveTabWebViewState(bundle: Bundle?) {
        updateActiveTab { it.copy(webViewSavedState = bundle) }
    }

    fun saveTabWebViewState(tabId: String, bundle: Bundle?) {
        _uiState.update { state ->
            val updatedTabs = state.tabs.map { tab ->
                if (tab.id == tabId) tab.copy(webViewSavedState = bundle) else tab
            }
            state.copy(tabs = updatedTabs)
        }
    }

    private fun updateActiveTab(transform: (BrowserTab) -> BrowserTab) {
        _uiState.update { state ->
            val activeId = state.activeTabId
            val updatedTabs = state.tabs.map { tab ->
                if (tab.id == activeId) transform(tab) else tab
            }
            state.copy(tabs = updatedTabs)
        }
    }

    fun togglePlayInBackground() {
        val newValue = !_uiState.value.isPlayInBackground
        prefs.edit().putBoolean("is_play_in_background", newValue).apply()
        _uiState.update { it.copy(isPlayInBackground = newValue) }
        if (!newValue) {
            com.nxc.zooz.browser.engine.BrowserMediaService.stopService(getApplication())
        }
    }

    companion object {
        fun factory(
            application: Application,
            rootfsRepository: RootfsRepository,
            browserTabManager: com.nxc.zooz.browser.manager.BrowserTabManager
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return BrowserViewModel(
                    application = application,
                    rootfsRepository = rootfsRepository,
                    browserTabManager = browserTabManager
                ) as T
            }
        }
    }
}
