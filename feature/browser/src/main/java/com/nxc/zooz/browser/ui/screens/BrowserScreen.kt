package com.nxc.zooz.browser.ui.screens

import android.content.pm.ActivityInfo
import android.net.Uri
import com.nxc.zooz.core.common.findActivity
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.FrameLayout
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebSettings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.rounded.FullscreenExit
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.zIndex
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import com.nxc.zooz.browser.engine.BrowserDownloadHandler
import com.nxc.zooz.browser.engine.BrowserMediaService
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
import com.nxc.zooz.browser.ui.dialogs.BrowserContextMenuDialog
import com.nxc.zooz.browser.ui.dialogs.BrowserDownloadConfirmationDialog
import com.nxc.zooz.browser.ui.dialogs.BrowserNewWindowDialog
import com.nxc.zooz.browser.ui.dialogs.ContextMenuData
import android.webkit.WebView
import com.nxc.zooz.browser.ui.sheets.BrowserBookmarksHistorySheet
import com.nxc.zooz.browser.ui.sheets.BrowserDevToolsSheet
import com.nxc.zooz.browser.ui.sheets.BrowserMenuSheet
import com.nxc.zooz.browser.ui.sheets.BrowserDownloadsSheet
import com.nxc.zooz.browser.ui.sheets.BrowserTabsSheet
import com.nxc.zooz.core.theme.ZoozBrandFont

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

    val tabManager = viewModel.browserTabManager
    val uiState by viewModel.uiState.collectAsState()
    val activeTab = uiState.activeTab
    val latestActiveTab by rememberUpdatedState(activeTab)
    val activeWebView = tabManager.getWebView(activeTab.id)

    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, uiState.isPlayInBackground, activeTab.id) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_STOP) {
                if (uiState.isPlayInBackground) {
                    BrowserTabManager.checkMediaPlaying(activeWebView) { isPlaying ->
                        tabManager.setTabMediaPlaying(activeTab.id, isPlaying)
                        if (isPlaying) {
                            BrowserMediaService.startService(context, activeTab.title, activeTab.url)
                        }
                    }
                }
            } else if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
                BrowserMediaService.stopService(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    LaunchedEffect(initialUrl) {
        viewModel.initUrl(initialUrl)
    }

    DisposableEffect(activeTab.isIncognito) {
        val window = context.findActivity()?.window
        if (activeTab.isIncognito) {
            window?.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        } else {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
        onDispose {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
    }

    var isChromeVisible by remember { mutableStateOf(true) }

    LaunchedEffect(activeTab.id) {
        isChromeVisible = true
    }

    LaunchedEffect(activeTab.url) {
        isChromeVisible = true
        viewModel.checkBookmarkStatus(bookmarkStore, activeTab.url)
    }

    LaunchedEffect(
        uiState.errorText,
        uiState.isEditing,
        uiState.showFindBar,
        uiState.showConsole,
        uiState.showTabsSheet,
        uiState.showBookmarksHistorySheet,
        uiState.showDownloadsSheet,
        uiState.showMenuSheet
    ) {
        if (
            uiState.errorText != null ||
            uiState.isEditing ||
            uiState.showFindBar ||
            uiState.showConsole ||
            uiState.showTabsSheet ||
            uiState.showBookmarksHistorySheet ||
            uiState.showDownloadsSheet ||
            uiState.showMenuSheet
        ) {
            isChromeVisible = true
        }
    }

    var customView by remember { mutableStateOf<View?>(null) }
    var customViewCallback by remember { mutableStateOf<WebChromeClient.CustomViewCallback?>(null) }
    var fullscreenContainer by remember { mutableStateOf<FrameLayout?>(null) }
    var originalOrientation by remember { mutableStateOf<Int?>(null) }

    val exitFullscreen = remember(context) {
        {
            val cb = customViewCallback
            val v = customView
            val container = fullscreenContainer
            customView = null
            customViewCallback = null
            fullscreenContainer = null

            if (container != null) {
                container.removeView(v)
                (container.parent as? ViewGroup)?.removeView(container)
            } else if (v != null) {
                (v.parent as? ViewGroup)?.removeView(v)
            }

            if (v != null) {
                cb?.onCustomViewHidden()
            }

            val activity = context.findActivity()
            originalOrientation?.let { orig ->
                activity?.requestedOrientation = orig
                originalOrientation = null
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            exitFullscreen()
            val activity = context.findActivity()
            val window = activity?.window
            if (window != null) {
                val insetsController = WindowInsetsControllerCompat(window, window.decorView)
                insetsController.show(WindowInsetsCompat.Type.systemBars())
                window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            }
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
    }

    LaunchedEffect(uiState.isBrowserFullscreen, customView) {
        val activity = context.findActivity()
        val window = activity?.window ?: return@LaunchedEffect
        val decorView = window.decorView
        val insetsController = WindowInsetsControllerCompat(window, decorView)
        if (uiState.isBrowserFullscreen || customView != null) {
            insetsController.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            insetsController.hide(WindowInsetsCompat.Type.systemBars())
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
            insetsController.show(WindowInsetsCompat.Type.systemBars())
            window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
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
        isChromeVisible = true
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
            uiState.isBrowserFullscreen -> {
                viewModel.setBrowserFullscreen(false)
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

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFF0F141C))
            .then(
                if (!uiState.isBrowserFullscreen) {
                    Modifier.statusBarsPadding()
                } else {
                    Modifier
                }
            )
    ) {
        AnimatedVisibility(
            visible = !uiState.isBrowserFullscreen && isChromeVisible,
            enter = slideInVertically(animationSpec = tween(200)) { -it } + fadeIn(tween(180)),
            exit = slideOutVertically(animationSpec = tween(200)) { -it } + fadeOut(tween(150))
        ) {
            BrowserTopBar(
                urlInput = uiState.urlInput,
                onUrlInputChange = { viewModel.onUrlInputChanged(it) },
                onLoadUrl = { load(it) },
                isLoading = activeTab.isLoading,
                progress = activeTab.progress,
                onReload = { activeWebView?.reload() },
                onStopLoading = { activeWebView?.stopLoading() },
                isBookmarked = uiState.isBookmarked,
                onToggleBookmark = { viewModel.toggleBookmark(bookmarkStore) },
                currentUrl = activeTab.url,
                isLocalUrl = { BrowserUrlHelper.isLocalUrl(it) },
                onEditingChanged = { viewModel.setEditing(it) },
                showDevPortBar = uiState.showDevPortBar
            )
        }

        if (uiState.showFindBar && !uiState.isBrowserFullscreen) {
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
                .then(
                    if (!isChromeVisible || uiState.isBrowserFullscreen) {
                        Modifier.navigationBarsPadding()
                    } else {
                        Modifier
                    }
                )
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
                            currentUrl = activeTab.url,
                            onSaveTabState = { tabId, bundle ->
                                viewModel.saveTabWebViewState(tabId, bundle)
                            }
                        ).apply {
                            ZoozWebViewFactory.setupScrollListener(this) { visible ->
                                isChromeVisible = visible
                            }

                            setOnLongClickListener { v ->
                                val wv = v as? WebView ?: return@setOnLongClickListener false
                                val hr = wv.hitTestResult
                                when (hr.type) {
                                    WebView.HitTestResult.SRC_ANCHOR_TYPE -> {
                                        val url = hr.extra
                                        if (!url.isNullOrBlank()) {
                                            viewModel.setContextMenuData(ContextMenuData(linkUrl = url))
                                            true
                                        } else false
                                    }
                                    WebView.HitTestResult.IMAGE_TYPE -> {
                                        val url = hr.extra
                                        if (!url.isNullOrBlank()) {
                                            viewModel.setContextMenuData(ContextMenuData(imageUrl = url))
                                            true
                                        } else false
                                    }
                                    WebView.HitTestResult.SRC_IMAGE_ANCHOR_TYPE -> {
                                        val handler = android.os.Handler(android.os.Looper.getMainLooper())
                                        val message = handler.obtainMessage()
                                        wv.requestFocusNodeHref(message)
                                        val linkUrl = message.data?.getString("url")?.takeIf { it.isNotBlank() } ?: hr.extra
                                        val imageUrl = message.data?.getString("src")?.takeIf { it.isNotBlank() } ?: hr.extra
                                        if (!linkUrl.isNullOrBlank() || !imageUrl.isNullOrBlank()) {
                                            viewModel.setContextMenuData(ContextMenuData(linkUrl = linkUrl, imageUrl = imageUrl))
                                            true
                                        } else false
                                    }
                                    else -> false
                                }
                            }

                            addJavascriptInterface(ZoozBlobDownloadBridge(ctx.applicationContext), "ZoozBlobBridge")

                            setFindListener { activeMatchOrdinal, numberOfMatches, isDoneCounting ->
                                if (isDoneCounting) {
                                    viewModel.updateFindResult(activeMatchOrdinal, numberOfMatches)
                                }
                            }

                            webViewClient = ZoozWebViewClient(
                                context = ctx,
                                adblockManager = adblockManager,
                                onPageStarted = { url ->
                                    isChromeVisible = true
                                    viewModel.onPageStarted(url)
                                },
                                onPageFinished = { url ->
                                    viewModel.onPageFinished(url, title, historyStore, bookmarkStore)
                                    if (latestActiveTab.isDesktopMode) {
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
                                    isChromeVisible = true
                                    viewModel.setErrorText(errorMsg)
                                },
                                onSslError = { errorMsg ->
                                    isChromeVisible = true
                                    viewModel.setErrorText(errorMsg)
                                }
                            )

                            webChromeClient = ZoozWebChromeClient(
                                onProgressChangedCallback = { progress ->
                                    viewModel.setProgress(progress)
                                },
                                onShowCustomViewCallback = { view, callback ->
                                    if (view == null || customView != null) {
                                        callback?.onCustomViewHidden()
                                        return@ZoozWebChromeClient
                                    }
                                    val act = ctx.findActivity() ?: context.findActivity()
                                    val win = act?.window
                                    val decorView = win?.decorView as? ViewGroup
                                    if (act == null || win == null || decorView == null) {
                                        callback?.onCustomViewHidden()
                                        return@ZoozWebChromeClient
                                    }

                                    if (originalOrientation == null) {
                                        originalOrientation = act.requestedOrientation
                                    }

                                    (view.parent as? ViewGroup)?.removeView(view)

                                    val container = FrameLayout(act).apply {
                                        setBackgroundColor(android.graphics.Color.BLACK)
                                        isClickable = true
                                        isFocusable = true
                                        isFocusableInTouchMode = true
                                        addView(
                                            view,
                                            ViewGroup.LayoutParams(
                                                ViewGroup.LayoutParams.MATCH_PARENT,
                                                ViewGroup.LayoutParams.MATCH_PARENT
                                            )
                                        )
                                    }

                                    decorView.addView(
                                        container,
                                        ViewGroup.LayoutParams(
                                            ViewGroup.LayoutParams.MATCH_PARENT,
                                            ViewGroup.LayoutParams.MATCH_PARENT
                                        )
                                    )

                                    container.bringToFront()
                                    container.requestFocus()

                                    customView = view
                                    fullscreenContainer = container
                                    customViewCallback = callback

                                    decorView.postDelayed({
                                        if (customView != null && originalOrientation != null) {
                                            act.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                                        }
                                    }, 150L)
                                },
                                onHideCustomViewCallback = {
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
                                },
                                onNewWindowRequested = { url ->
                                    viewModel.setPendingNewWindowUrl(url)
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
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color(0xFF0F141C).copy(alpha = 0.85f)),
                    contentAlignment = Alignment.Center
                ) {
                    Card(
                        modifier = Modifier
                            .fillMaxWidth(0.85f)
                            .wrapContentHeight(),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = Color(0xFF141A24)),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f))
                    ) {
                        Column(
                            modifier = Modifier.padding(20.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(Color(0xFF07131A))
                                    .border(BorderStroke(1.dp, Color(0xFF22D3EE).copy(alpha = 0.3f)), RoundedCornerShape(12.dp)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.CloudOff,
                                    contentDescription = null,
                                    tint = Color(0xFF22D3EE),
                                    modifier = Modifier.size(24.dp)
                                )
                            }

                            Text(
                                text = "Halaman Tidak Dapat Diakses",
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontFamily = ZoozBrandFont,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFFE6EDF3)
                                ),
                                textAlign = TextAlign.Center
                            )

                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = Color(0xFF1E293B),
                                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.06f))
                            ) {
                                Text(
                                    text = message,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 11.sp,
                                        color = Color(0xFF22D3EE)
                                    ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            Text(
                                text = "Untuk localhost, pastikan server di terminal sudah berjalan dan port-nya sesuai dengan parameter yang dituju.",
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    color = Color(0xFF8B98A9)
                                ),
                                textAlign = TextAlign.Center
                            )

                            Spacer(modifier = Modifier.height(4.dp))

                            Button(
                                onClick = {
                                    isChromeVisible = true
                                    viewModel.setErrorText(null)
                                    activeWebView?.let {
                                        if (it.url.isNullOrEmpty()) it.loadUrl(activeTab.url) else it.reload()
                                    }
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(44.dp),
                                shape = RoundedCornerShape(10.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = Color.Transparent
                                ),
                                contentPadding = PaddingValues(0.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(
                                            Brush.horizontalGradient(
                                                listOf(Color(0xFF22D3EE), Color(0xFF00C2FF))
                                            ),
                                            shape = RoundedCornerShape(10.dp)
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = "Coba lagi",
                                        style = MaterialTheme.typography.bodyMedium.copy(
                                            fontFamily = ZoozBrandFont,
                                            fontWeight = FontWeight.Bold,
                                            color = Color(0xFF07131A)
                                        )
                                    )
                                }
                            }
                        }
                    }
                }
            }

            androidx.compose.animation.AnimatedVisibility(
                visible = !uiState.isBrowserFullscreen && isChromeVisible,
                enter = slideInVertically(animationSpec = tween(200)) { it } + fadeIn(tween(180)),
                exit = slideOutVertically(animationSpec = tween(200)) { it } + fadeOut(tween(150)),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .zIndex(1f)
            ) {
                BrowserBottomBar(
                    canGoBack = activeTab.canGoBack,
                    canGoForward = activeTab.canGoForward,
                    tabsCount = uiState.tabs.size,
                    onGoBack = { activeWebView?.goBack() },
                    onGoForward = { activeWebView?.goForward() },
                    onGoHome = { load("https://www.google.com") },
                    onOpenTabsSheet = { viewModel.setShowTabsSheet(true) },
                    onOpenMenuSheet = { viewModel.setShowMenuSheet(true) }
                )
            }

            if (uiState.isBrowserFullscreen && customView == null) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .statusBarsPadding()
                        .padding(top = 10.dp, end = 10.dp)
                        .zIndex(10f),
                    contentAlignment = Alignment.TopEnd
                ) {
                    IconButton(
                        onClick = { viewModel.setBrowserFullscreen(false) },
                        modifier = Modifier
                            .size(32.dp)
                            .background(
                                color = Color(0xFF141A24).copy(alpha = 0.72f),
                                shape = RoundedCornerShape(16.dp)
                            )
                            .border(
                                width = 1.dp,
                                color = Color.White.copy(alpha = 0.12f),
                                shape = RoundedCornerShape(16.dp)
                            )
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.FullscreenExit,
                            contentDescription = "Keluar Layar Penuh",
                            tint = Color(0xFFE6EDF3),
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }
    }

    if (uiState.showConsole) {
        BrowserDevToolsSheet(
            activeWebView = activeWebView,
            logs = uiState.logs,
            onDismiss = { viewModel.setShowConsole(false) },
            onClearLogs = { viewModel.clearLogs() },
            onAddLog = { level, text -> viewModel.addLog(level, text) }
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

    if (uiState.showMenuSheet) {
        BrowserMenuSheet(
            onOpenBookmarksHistorySheet = { viewModel.setShowBookmarksHistorySheet(true) },
            onOpenDownloadsSheet = { viewModel.setShowDownloadsSheet(true) },
            onOpenFindInPage = { viewModel.setShowFindBar(true) },
            onOpenConsole = { viewModel.setShowConsole(true) },
            isBrowserFullscreen = uiState.isBrowserFullscreen,
            onToggleBrowserFullscreen = { viewModel.toggleBrowserFullscreen() },
            isAdblockEnabled = isAdblockEnabled,
            blockedCount = blockedCount,
            onToggleAdblock = { adblockManager.toggleAdblock() },
            isDesktopMode = activeTab.isDesktopMode,
            onToggleDesktopMode = {
                val nextMode = !activeTab.isDesktopMode
                viewModel.toggleDesktopMode()
                activeWebView?.settings?.userAgentString = if (nextMode) desktopUa else mobileUa
                activeWebView?.reload()
            },
            showDevPortBar = uiState.showDevPortBar,
            onToggleDevPortBar = { viewModel.toggleDevPortBar() },
            isPlayInBackground = uiState.isPlayInBackground,
            onTogglePlayInBackground = { viewModel.togglePlayInBackground() },
            onOpenExternal = {
                BrowserUrlHelper.openExternal(context, Uri.parse(activeTab.url))
            },
            onBack = onBack,
            onClearBrowsingData = {
                viewModel.clearBrowsingData(activeWebView, historyStore, context)
            },
            onDismiss = { viewModel.setShowMenuSheet(false) }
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

    uiState.pendingNewWindowUrl?.let { url ->
        BrowserNewWindowDialog(
            url = url,
            onReject = { viewModel.setPendingNewWindowUrl(null) },
            onOpenInCurrentTab = { viewModel.openNewWindowInCurrentTab(url) },
            onOpenInNewTab = { viewModel.openNewWindowInNewTab(url) }
        )
    }

    uiState.contextMenuData?.let { data ->
        BrowserContextMenuDialog(
            data = data,
            onOpenInNewTab = { url ->
                val activeIncognito = activeTab.isIncognito
                viewModel.addNewTab(url = url, isIncognito = activeIncognito)
            },
            onStartDownload = { pending ->
                viewModel.setPendingDownload(pending)
            },
            onDismiss = { viewModel.setContextMenuData(null) }
        )
    }
}
