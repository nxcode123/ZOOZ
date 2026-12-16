package com.nxc.zooz.browser.ui.screens

import android.net.Uri
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebSettings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.zIndex
import androidx.lifecycle.viewmodel.compose.viewModel
import com.nxc.zooz.browser.engine.BrowserDownloadHandler
import com.nxc.zooz.browser.engine.ZoozBlobDownloadBridge
import com.nxc.zooz.browser.engine.ZoozWebChromeClient
import com.nxc.zooz.browser.engine.ZoozWebViewClient
import com.nxc.zooz.browser.engine.ZoozWebViewFactory
import com.nxc.zooz.browser.manager.BrowserAdblockManager
import com.nxc.zooz.browser.manager.BrowserTabManager
import com.nxc.zooz.browser.manager.BrowserUrlHelper
import com.nxc.zooz.browser.storage.BrowserBookmarkStore
import com.nxc.zooz.browser.storage.BrowserHistoryStore
import com.nxc.zooz.browser.ui.components.BrowserBottomBar
import com.nxc.zooz.browser.ui.components.BrowserFindBar
import com.nxc.zooz.browser.ui.components.BrowserTopBar
import com.nxc.zooz.browser.ui.dialogs.BrowserDownloadConfirmationDialog
import com.nxc.zooz.browser.ui.sheets.BrowserBookmarksHistorySheet
import com.nxc.zooz.browser.ui.sheets.BrowserConsoleSheet
import com.nxc.zooz.browser.ui.sheets.BrowserDownloadsSheet
import com.nxc.zooz.browser.ui.sheets.BrowserTabsSheet

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BrowserScreen(
    onBack: () -> Unit,
    initialUrl: String = "http://localhost:3000",
    modifier: Modifier = Modifier,
    viewModel: BrowserViewModel = viewModel()
) {
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current

    val bookmarkStore = remember(context) { BrowserBookmarkStore(context) }
    val historyStore = remember(context) { BrowserHistoryStore(context) }
    val adblockManager = remember(context) { BrowserAdblockManager(context) }

    LaunchedEffect(adblockManager) {
        adblockManager.initAsync(this)
    }

    val isAdblockEnabled by adblockManager.isEnabled.collectAsState()
    val blockedCount by adblockManager.blockedCount.collectAsState()

    val tabManager = remember(context) { BrowserTabManager(context) }

    DisposableEffect(tabManager) {
        onDispose {
            tabManager.releaseAll()
        }
    }

    LaunchedEffect(initialUrl) {
        viewModel.initUrl(initialUrl)
    }

    val uiState by viewModel.uiState.collectAsState()
    val activeTab = uiState.activeTab
    val activeWebView = tabManager.getWebView(activeTab.id)

    var isBottomBarVisible by remember { mutableStateOf(true) }

    LaunchedEffect(activeTab.id) {
        isBottomBarVisible = true
    }

    LaunchedEffect(activeTab.url) {
        isBottomBarVisible = true
        viewModel.checkBookmarkStatus(bookmarkStore, activeTab.url)
    }

    LaunchedEffect(uiState.errorText) {
        if (uiState.errorText != null) {
            isBottomBarVisible = true
        }
    }

    var customView by remember { mutableStateOf<View?>(null) }
    var customViewCallback by remember { mutableStateOf<WebChromeClient.CustomViewCallback?>(null) }

    val exitFullscreen = remember {
        {
            val cb = customViewCallback
            val v = customView
            customView = null
            customViewCallback = null
            v?.let { view ->
                (view.parent as? ViewGroup)?.removeView(view)
            }
            cb?.onCustomViewHidden()
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            exitFullscreen()
        }
    }

    val mobileUa = remember(context) { ZoozWebViewFactory.getMobileUserAgent(context) }
    val desktopUa = remember(mobileUa) { ZoozWebViewFactory.getDesktopUserAgent(mobileUa) }

    var fileCallback by remember { mutableStateOf<ValueCallback<Array<Uri>>?>(null) }
    val filePicker = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        fileCallback?.onReceiveValue(
            WebChromeClient.FileChooserParams.parseResult(result.resultCode, result.data)
        )
        fileCallback = null
    }

    fun load(raw: String) {
        isBottomBarVisible = true
        focusManager.clearFocus()
        val target = BrowserUrlHelper.normalizeUrl(raw)
        if (target.isEmpty()) return
        viewModel.loadUrl(target)
        activeWebView?.let { view ->
            view.settings.cacheMode = if (BrowserUrlHelper.isLocalUrl(target)) {
                WebSettings.LOAD_NO_CACHE
            } else {
                WebSettings.LOAD_DEFAULT
            }
            view.loadUrl(target)
        }
    }

    LaunchedEffect(uiState.findQuery) {
        if (uiState.showFindBar) {
            if (uiState.findQuery.isEmpty()) {
                activeWebView?.clearMatches()
                viewModel.updateFindResult(0, 0)
            } else {
                activeWebView?.findAllAsync(uiState.findQuery)
            }
        }
    }

    BackHandler {
        when {
            customView != null -> {
                exitFullscreen()
            }
            uiState.showFindBar -> {
                activeWebView?.clearMatches()
                viewModel.setShowFindBar(false)
            }
            activeTab.canGoBack -> {
                activeWebView?.goBack()
            }
            else -> {
                onBack()
            }
        }
    }

    Column(modifier = modifier.fillMaxSize()) {
        BrowserTopBar(
            urlInput = uiState.urlInput,
            onUrlInputChange = { viewModel.onUrlInputChanged(it) },
            onLoadUrl = { load(it) },
            isLoading = activeTab.isLoading,
            progress = activeTab.progress,
            isDesktopMode = activeTab.isDesktopMode,
            onToggleDesktopMode = {
                val nextMode = !activeTab.isDesktopMode
                viewModel.toggleDesktopMode()
                activeWebView?.settings?.userAgentString = if (nextMode) desktopUa else mobileUa
                activeWebView?.reload()
            },
            isBookmarked = uiState.isBookmarked,
            onToggleBookmark = { viewModel.toggleBookmark(bookmarkStore) },
            logsCount = uiState.logs.size,
            isAdblockEnabled = isAdblockEnabled,
            blockedCount = blockedCount,
            onToggleAdblock = { adblockManager.toggleAdblock() },
            onOpenConsole = { viewModel.setShowConsole(true) },
            onOpenFindInPage = { viewModel.setShowFindBar(true) },
            onOpenDownloadsSheet = { viewModel.setShowDownloadsSheet(true) },
            onClearBrowsingData = {
                viewModel.clearBrowsingData(activeWebView, historyStore, context)
            },
            onOpenExternal = {
                BrowserUrlHelper.openExternal(context, Uri.parse(activeTab.url))
            },
            onBack = onBack,
            currentUrl = activeTab.url,
            isLocalUrl = { BrowserUrlHelper.isLocalUrl(it) },
            onEditingChanged = { viewModel.setEditing(it) },
            showDevPortBar = uiState.showDevPortBar,
            onToggleDevPortBar = { viewModel.toggleDevPortBar() }
        )

        if (uiState.showFindBar) {
            BrowserFindBar(
                query = uiState.findQuery,
                onQueryChange = { viewModel.setFindQuery(it) },
                activeMatchOrdinal = uiState.activeMatchOrdinal,
                numberOfMatches = uiState.numberOfMatches,
                onFindNext = { activeWebView?.findNext(true) },
                onFindPrevious = { activeWebView?.findNext(false) },
                onClose = {
                    activeWebView?.clearMatches()
                    viewModel.setShowFindBar(false)
                }
            )
        }

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .imePadding()
        ) {
            key(activeTab.id) {
                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { ctx ->
                        tabManager.getOrCreateWebView(
                            tabId = activeTab.id,
                            isIncognito = activeTab.isIncognito,
                            isDesktopMode = activeTab.isDesktopMode,
                            mobileUa = mobileUa,
                            desktopUa = desktopUa,
                            currentUrl = activeTab.url
                        ).apply {
                            ZoozWebViewFactory.setupScrollListener(this) { visible ->
                                isBottomBarVisible = visible
                            }

                            addJavascriptInterface(ZoozBlobDownloadBridge(ctx), "ZoozBlobBridge")

                            setFindListener { activeMatchOrdinal, numberOfMatches, isDoneCounting ->
                                if (isDoneCounting) {
                                    viewModel.updateFindResult(activeMatchOrdinal, numberOfMatches)
                                }
                            }

                            webViewClient = ZoozWebViewClient(
                                context = ctx,
                                adblockManager = adblockManager,
                                onPageStarted = { url ->
                                    isBottomBarVisible = true
                                    viewModel.onPageStarted(url)
                                },
                                onPageFinished = { url ->
                                    viewModel.onPageFinished(url, title, historyStore, bookmarkStore)
                                    if (activeTab.isDesktopMode) {
                                        evaluateJavascript(
                                            "document.querySelector('meta[name=viewport]')?.setAttribute('content','width=1280')",
                                            null
                                        )
                                    }
                                },
                                onNavigationUpdated = { canGoBack, canGoForward, url ->
                                    viewModel.syncNavigation(canGoBack, canGoForward, url)
                                },
                                onMainFrameError = { errorMsg ->
                                    isBottomBarVisible = true
                                    viewModel.setErrorText(errorMsg)
                                },
                                onSslError = { errorMsg ->
                                    isBottomBarVisible = true
                                    viewModel.setErrorText(errorMsg)
                                }
                            )

                            webChromeClient = ZoozWebChromeClient(
                                onProgressChanged = { progress ->
                                    viewModel.setProgress(progress)
                                },
                                onShowCustomView = { view, callback ->
                                    if (customView != null) {
                                        callback?.onCustomViewHidden()
                                        return@ZoozWebChromeClient
                                    }
                                    customView = view
                                    customViewCallback = callback
                                    view?.setBackgroundColor(android.graphics.Color.BLACK)
                                    rootView?.let { rView ->
                                        (rView as? ViewGroup)?.addView(
                                            view,
                                            ViewGroup.LayoutParams(
                                                ViewGroup.LayoutParams.MATCH_PARENT,
                                                ViewGroup.LayoutParams.MATCH_PARENT
                                            )
                                        )
                                    }
                                },
                                onHideCustomView = {
                                    exitFullscreen()
                                },
                                onConsoleLog = { msg ->
                                    viewModel.addLog(msg.messageLevel(), "[${msg.messageLevel()}] ${msg.message()} (${msg.sourceId()}:${msg.lineNumber()})")
                                },
                                onShowFileChooser = { _, filePathCallback, fileChooserParams ->
                                    val intent = fileChooserParams?.createIntent() ?: return@ZoozWebChromeClient false
                                    fileCallback?.onReceiveValue(null)
                                    fileCallback = filePathCallback
                                    runCatching { filePicker.launch(intent) }
                                        .onFailure { fileCallback = null }
                                        .isSuccess
                                }
                            )

                            setDownloadListener(
                                BrowserDownloadHandler(
                                    context = ctx,
                                    onPendingDownload = { pending ->
                                        viewModel.setPendingDownload(pending)
                                    },
                                    webViewProvider = { activeWebView }
                                )
                            )

                            activeTab.webViewSavedState?.let { bundle ->
                                restoreState(bundle)
                            } ?: run {
                                if (url.isNullOrEmpty() || url == "about:blank") {
                                    loadUrl(activeTab.url)
                                }
                            }
                        }
                    },
                    onRelease = { view ->
                        val bundle = Bundle()
                        view.saveState(bundle)
                        viewModel.saveActiveTabWebViewState(bundle)
                    }
                )
            }

            uiState.errorText?.let { message ->
                Surface(
                    modifier = Modifier
                        .fillMaxSize()
                ) {
                    Column(
                        modifier = Modifier.padding(32.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text("Halaman tidak bisa dibuka", style = MaterialTheme.typography.titleMedium)
                        Text(message, style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace)
                        Text(
                            "Untuk localhost, pastikan server di terminal sudah berjalan dan port-nya sesuai.",
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Button(onClick = {
                            isBottomBarVisible = true
                            viewModel.setErrorText(null)
                            activeWebView?.let {
                                if (it.url.isNullOrEmpty()) it.loadUrl(activeTab.url) else it.reload()
                            }
                        }) {
                            Text("Coba lagi")
                        }
                    }
                }
            }

            androidx.compose.animation.AnimatedVisibility(
                visible = isBottomBarVisible,
                enter = slideInVertically(animationSpec = tween(220, easing = FastOutSlowInEasing)) { it } + fadeIn(tween(180)),
                exit = slideOutVertically(animationSpec = tween(220, easing = FastOutSlowInEasing)) { it } + fadeOut(tween(180)),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .zIndex(1f)
            ) {
                BrowserBottomBar(
                    canGoBack = activeTab.canGoBack,
                    canGoForward = activeTab.canGoForward,
                    isLoading = activeTab.isLoading,
                    tabsCount = uiState.tabs.size,
                    onGoBack = { activeWebView?.goBack() },
                    onGoForward = { activeWebView?.goForward() },
                    onReload = { activeWebView?.reload() },
                    onStopLoading = { activeWebView?.stopLoading() },
                    onOpenTabsSheet = { viewModel.setShowTabsSheet(true) },
                    onOpenBookmarksHistorySheet = { viewModel.setShowBookmarksHistorySheet(true) }
                )
            }
        }
    }

    if (uiState.showConsole) {
        BrowserConsoleSheet(
            logs = uiState.logs,
            onDismiss = { viewModel.setShowConsole(false) },
            onClearLogs = { viewModel.clearLogs() }
        )
    }

    if (uiState.showTabsSheet) {
        BrowserTabsSheet(
            tabs = uiState.tabs,
            activeTabId = uiState.activeTabId,
            onSelectTab = { viewModel.switchTab(it) },
            onCloseTab = { tabId ->
                viewModel.closeTab(tabId) { idToClose ->
                    tabManager.closeTab(idToClose)
                }
            },
            onNewTab = { viewModel.addNewTab() },
            onNewIncognitoTab = { viewModel.addNewTab(isIncognito = true) },
            onDismiss = { viewModel.setShowTabsSheet(false) }
        )
    }

    if (uiState.showBookmarksHistorySheet) {
        BrowserBookmarksHistorySheet(
            bookmarkStore = bookmarkStore,
            historyStore = historyStore,
            onOpenUrl = { url ->
                load(url)
            },
            onDismiss = { viewModel.setShowBookmarksHistorySheet(false) }
        )
    }

    uiState.pendingDownload?.let { pending ->
        BrowserDownloadConfirmationDialog(
            pendingDownload = pending,
            containers = uiState.containers,
            onConfirm = { destination ->
                viewModel.confirmDownload(
                    pending = pending,
                    destination = destination,
                    context = context,
                    webView = activeWebView
                )
            },
            onDismiss = {
                viewModel.setPendingDownload(null)
            }
        )
    }

    if (uiState.showDownloadsSheet) {
        BrowserDownloadsSheet(
            onDismiss = { viewModel.setShowDownloadsSheet(false) }
        )
    }
}
