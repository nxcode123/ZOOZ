package com.nxc.zooz.browser.ui

import android.app.DownloadManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.net.http.SslError
import android.os.Bundle
import android.os.Environment
import android.view.View
import android.view.ViewGroup
import android.webkit.*
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.zIndex

private const val MAX_LOGS = 500
private val DEV_PORTS = listOf(3000, 5173, 8000, 8080, 8888)

private data class LogEntry(val level: ConsoleMessage.MessageLevel, val text: String)

/**
 * BrowserStateManager tidak boleh menyimpan referensi WebView, Activity, atau Context Activity,
 * agar tidak terjadi memory leak.
 */
private object BrowserStateManager {
    var currentUrl: String = "http://localhost:3000"
    var isDesktopMode: Boolean = false
    var webViewHistoryState: Bundle? = null
    val logs: SnapshotStateList<LogEntry> = mutableStateListOf()
}

private val LOCAL_HOST = Regex(
    """localhost|.+\.local|(127|10)(\.\d{1,3}){3}|192\.168(\.\d{1,3}){2}|172\.(1[6-9]|2\d|3[01])(\.\d{1,3}){2}"""
)

private fun isLocalUrl(url: String): Boolean {
    val uri = Uri.parse(url)
    val host = uri.host ?: return false
    return LOCAL_HOST.matches(host)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BrowserScreen(
    onBack: () -> Unit,
    initialUrl: String = "http://localhost:3000",
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current

    if (BrowserStateManager.currentUrl == "http://localhost:3000" && initialUrl != "http://localhost:3000") {
        BrowserStateManager.currentUrl = normalizeUrl(initialUrl)
    }

    var currentUrl by remember { mutableStateOf(BrowserStateManager.currentUrl) }
    var urlInput by remember { mutableStateOf(currentUrl) }
    var isDesktopMode by remember { mutableStateOf(BrowserStateManager.isDesktopMode) }
    var isEditing by remember { mutableStateOf(false) }
    var isLoading by remember { mutableStateOf(false) }
    var progress by remember { mutableIntStateOf(0) }
    var canGoBack by remember { mutableStateOf(false) }
    var canGoForward by remember { mutableStateOf(false) }
    var errorText by remember { mutableStateOf<String?>(null) }
    var menuExpanded by remember { mutableStateOf(false) }
    var showConsole by remember { mutableStateOf(false) }
    var webView by remember { mutableStateOf<WebView?>(null) }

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

    val mobileUa = remember { WebSettings.getDefaultUserAgent(context) }
    val desktopUa = remember(mobileUa) {
        mobileUa
            .replace(Regex("""\(Linux; Android[^)]*\)"""), "(X11; Linux x86_64)")
            .replace("Version/4.0 ", "")
            .replace(" Mobile", "")
    }

    var fileCallback by remember { mutableStateOf<ValueCallback<Array<Uri>>?>(null) }
    val filePicker = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        fileCallback?.onReceiveValue(
            WebChromeClient.FileChooserParams.parseResult(result.resultCode, result.data)
        )
        fileCallback = null
    }

    fun syncNavigation(view: WebView?, url: String?) {
        url?.let {
            currentUrl = it
            BrowserStateManager.currentUrl = it
            if (!isEditing) urlInput = it
        }
        canGoBack = view?.canGoBack() == true
        canGoForward = view?.canGoForward() == true
    }

    fun load(raw: String) {
        val target = normalizeUrl(raw)
        if (target.isEmpty()) return
        focusManager.clearFocus()
        errorText = null
        currentUrl = target
        BrowserStateManager.currentUrl = target
        urlInput = target
        webView?.let {
            it.settings.cacheMode = if (isLocalUrl(target)) WebSettings.LOAD_NO_CACHE else WebSettings.LOAD_DEFAULT
            it.loadUrl(target)
        }
    }

    BackHandler {
        when {
            customView != null -> {
                exitFullscreen()
            }
            canGoBack -> {
                webView?.goBack()
            }
            else -> {
                onBack()
            }
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            Surface(color = MaterialTheme.colorScheme.surfaceContainer) {
                Column(Modifier.fillMaxWidth().statusBarsPadding()) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = onBack) {
                            Icon(Icons.Rounded.Close, "Tutup browser")
                        }
                        Surface(
                            modifier = Modifier.weight(1f).heightIn(min = 44.dp),
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.surfaceContainerHighest
                        ) {
                            BasicTextField(
                                value = urlInput,
                                onValueChange = { urlInput = it },
                                singleLine = true,
                                textStyle = MaterialTheme.typography.bodyMedium.copy(
                                    color = MaterialTheme.colorScheme.onSurface
                                ),
                                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                keyboardOptions = KeyboardOptions(
                                    keyboardType = KeyboardType.Uri,
                                    imeAction = ImeAction.Go
                                ),
                                keyboardActions = KeyboardActions(onGo = { load(urlInput) }),
                                modifier = Modifier
                                    .onFocusChanged { isEditing = it.isFocused }
                                    .fillMaxWidth(),
                                decorationBox = { field ->
                                    Box(
                                        Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                                        contentAlignment = Alignment.CenterStart
                                    ) {
                                        if (urlInput.isEmpty()) {
                                            Text(
                                                "Alamat, port, atau pencarian",
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        field()
                                    }
                                }
                            )
                        }
                        IconButton(onClick = {
                            if (isLoading) webView?.stopLoading() else webView?.reload()
                        }) {
                            Icon(
                                if (isLoading) Icons.Rounded.Close else Icons.Rounded.Refresh,
                                if (isLoading) "Hentikan" else "Muat ulang"
                            )
                        }
                        Box {
                            IconButton(onClick = { menuExpanded = true }) {
                                Icon(Icons.Rounded.MoreVert, "Menu browser")
                            }
                            DropdownMenu(
                                expanded = menuExpanded,
                                onDismissRequest = { menuExpanded = false }
                            ) {
                                DropdownMenuItem(
                                    text = { Text(if (isDesktopMode) "Mode mobile" else "Mode desktop") },
                                    leadingIcon = {
                                        Icon(
                                            if (isDesktopMode) Icons.Rounded.PhoneAndroid else Icons.Rounded.DesktopMac,
                                            null
                                        )
                                    },
                                    onClick = {
                                        menuExpanded = false
                                        isDesktopMode = !isDesktopMode
                                        BrowserStateManager.isDesktopMode = isDesktopMode
                                        webView?.settings?.apply {
                                            userAgentString = if (isDesktopMode) desktopUa else mobileUa
                                        }
                                        webView?.reload()
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("Konsol JS (${BrowserStateManager.logs.size})") },
                                    leadingIcon = { Icon(Icons.Rounded.Terminal, null) },
                                    onClick = {
                                        menuExpanded = false
                                        showConsole = true
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("Buka di browser eksternal") },
                                    leadingIcon = { Icon(Icons.Rounded.OpenInBrowser, null) },
                                    onClick = {
                                        menuExpanded = false
                                        openExternal(context, Uri.parse(currentUrl))
                                    }
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = { webView?.goBack() }, enabled = canGoBack) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Mundur")
                        }
                        IconButton(onClick = { webView?.goForward() }, enabled = canGoForward) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowForward, "Maju")
                        }
                        Row(
                            modifier = Modifier.weight(1f).horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            DEV_PORTS.forEach { port ->
                                val uri = Uri.parse(currentUrl)
                                FilterChip(
                                    selected = uri.port == port && isLocalUrl(currentUrl),
                                    onClick = { load("http://localhost:$port") },
                                    label = { Text(":$port") }
                                )
                            }
                        }
                    }

                    Box(Modifier.fillMaxWidth().height(2.dp)) {
                        if (isLoading) {
                            LinearProgressIndicator(
                                progress = { progress / 100f },
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                    }
                }
            }
        }
    ) { padding ->
        Box(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .consumeWindowInsets(padding)
                .imePadding()
        ) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { ctx ->
                    WebView(ctx).apply {
                        layoutParams = ViewGroup.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT
                        )
                        settings.apply {
                            javaScriptEnabled = true
                            domStorageEnabled = true
                            useWideViewPort = true
                            loadWithOverviewMode = true
                            builtInZoomControls = true
                            displayZoomControls = false
                            allowFileAccess = false
                            mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                            cacheMode = if (isLocalUrl(BrowserStateManager.currentUrl)) {
                                WebSettings.LOAD_NO_CACHE
                            } else {
                                WebSettings.LOAD_DEFAULT
                            }
                            userAgentString = if (isDesktopMode) desktopUa else mobileUa
                        }

                        webViewClient = object : WebViewClient() {
                            override fun onPageStarted(view: WebView?, url: String?, favicon: android.graphics.Bitmap?) {
                                isLoading = true
                                errorText = null
                                url?.let {
                                    view?.settings?.cacheMode = if (isLocalUrl(it)) WebSettings.LOAD_NO_CACHE else WebSettings.LOAD_DEFAULT
                                }
                                syncNavigation(view, url)
                            }

                            override fun onPageFinished(view: WebView?, url: String?) {
                                isLoading = false
                                syncNavigation(view, url)
                                if (isDesktopMode) {
                                    view?.evaluateJavascript(
                                        "document.querySelector('meta[name=viewport]')?.setAttribute('content','width=1280')",
                                        null
                                    )
                                }
                            }

                            override fun doUpdateVisitedHistory(view: WebView?, url: String?, isReload: Boolean) {
                                syncNavigation(view, url)
                            }

                            override fun onReceivedError(view: WebView?, request: WebResourceRequest?, error: WebResourceError?) {
                                if (request?.isForMainFrame == true) {
                                    errorText = error?.description?.toString() ?: "Kesalahan tidak diketahui"
                                }
                            }

                            override fun onReceivedHttpError(view: WebView?, request: WebResourceRequest?, errorResponse: WebResourceResponse?) {
                                // Jangan tutupi halaman dengan layar error untuk respons 404/500, agar halaman error dari dev server tetap terlihat.
                            }

                            override fun onReceivedSslError(view: WebView?, handler: SslErrorHandler?, error: SslError?) {
                                handler?.cancel()
                                if (error?.url?.trimEnd('/') == currentUrl.trimEnd('/')) {
                                    errorText = "Sertifikat SSL halaman ini tidak valid"
                                }
                            }

                            override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                                val uri = request?.url ?: return false
                                val scheme = uri.scheme?.lowercase() ?: ""
                                if (scheme in listOf("http", "https", "about", "data", "blob")) {
                                    return false
                                }
                                if (request.hasGesture()) {
                                    openExternal(context, uri)
                                }
                                return true
                            }
                        }

                        webChromeClient = object : WebChromeClient() {
                            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                progress = newProgress
                            }

                            override fun onShowCustomView(view: View?, callback: CustomViewCallback?) {
                                if (customView != null) {
                                    callback?.onCustomViewHidden()
                                    return
                                }
                                customView = view
                                customViewCallback = callback
                                view?.setBackgroundColor(android.graphics.Color.BLACK)
                                webView?.rootView?.let { rootView ->
                                    (rootView as? ViewGroup)?.addView(
                                        view,
                                        ViewGroup.LayoutParams(
                                            ViewGroup.LayoutParams.MATCH_PARENT,
                                            ViewGroup.LayoutParams.MATCH_PARENT
                                        )
                                    )
                                }
                            }

                            override fun onHideCustomView() {
                                exitFullscreen()
                            }

                            override fun onConsoleMessage(consoleMessage: ConsoleMessage?): Boolean {
                                val msg = consoleMessage ?: return false
                                val logs = BrowserStateManager.logs
                                if (logs.size >= MAX_LOGS) logs.removeAt(0)
                                logs.add(
                                    LogEntry(
                                        msg.messageLevel(),
                                        "[${msg.messageLevel()}] ${msg.message()} (${msg.sourceId()}:${msg.lineNumber()})"
                                    )
                                )
                                return true
                            }

                            override fun onShowFileChooser(
                                webView: WebView?,
                                filePathCallback: ValueCallback<Array<Uri>>?,
                                fileChooserParams: FileChooserParams?
                            ): Boolean {
                                val intent = fileChooserParams?.createIntent() ?: return false
                                fileCallback?.onReceiveValue(null)
                                fileCallback = filePathCallback
                                return runCatching { filePicker.launch(intent) }
                                    .onFailure { fileCallback = null }
                                    .isSuccess
                            }
                        }

                        setDownloadListener { url, _, contentDisposition, mimetype, _ ->
                            runCatching {
                                val request = DownloadManager.Request(Uri.parse(url)).apply {
                                    setMimeType(mimetype)
                                    val filename = URLUtil.guessFileName(url, contentDisposition, mimetype)
                                    setTitle(filename)
                                    setDescription("Mengunduh $filename")
                                    setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                                    if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
                                        setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, filename)
                                    } else {
                                        setDestinationInExternalFilesDir(context, Environment.DIRECTORY_DOWNLOADS, filename)
                                    }
                                }
                                val dm = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
                                dm.enqueue(request)
                                Toast.makeText(context, "Mengunduh file...", Toast.LENGTH_SHORT).show()
                            }.onFailure {
                                Toast.makeText(context, "Gagal mengunduh file", Toast.LENGTH_SHORT).show()
                            }
                        }

                        webView = this
                        BrowserStateManager.webViewHistoryState?.let { bundle ->
                            restoreState(bundle)
                        } ?: loadUrl(BrowserStateManager.currentUrl)
                    }
                },
                onRelease = { view ->
                    val bundle = Bundle()
                    view.saveState(bundle)
                    BrowserStateManager.webViewHistoryState = bundle
                    webView = null
                    view.stopLoading()
                    view.destroy()
                }
            )

            errorText?.let { message ->
                Surface(Modifier.fillMaxSize().zIndex(5f)) {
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
                            errorText = null
                            webView?.let {
                                if (it.url.isNullOrEmpty()) it.loadUrl(currentUrl) else it.reload()
                            }
                        }) { Text("Coba lagi") }
                    }
                }
            }
        }
    }

    if (showConsole) {
        val logs = BrowserStateManager.logs
        val listState = rememberLazyListState()
        LaunchedEffect(logs.size) {
            if (logs.isNotEmpty()) listState.scrollToItem(logs.lastIndex)
        }
        ModalBottomSheet(onDismissRequest = { showConsole = false }) {
            Column(Modifier.fillMaxWidth().fillMaxHeight(0.6f).padding(horizontal = 16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "Konsol JS (${logs.size})",
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = { logs.clear() }, enabled = logs.isNotEmpty()) {
                        Text("Bersihkan")
                    }
                    TextButton(
                        enabled = logs.isNotEmpty(),
                        onClick = {
                            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            clipboard.setPrimaryClip(
                                ClipData.newPlainText("Log konsol", logs.joinToString("\n") { it.text })
                            )
                            Toast.makeText(context, "Log disalin", Toast.LENGTH_SHORT).show()
                        }
                    ) { Text("Salin") }
                }
                HorizontalDivider()
                if (logs.isEmpty()) {
                    Text("Belum ada log dari halaman ini.", Modifier.padding(top = 16.dp))
                }
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    contentPadding = PaddingValues(vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    items(logs) { log ->
                        Text(
                            log.text,
                            style = MaterialTheme.typography.bodySmall,
                            fontFamily = FontFamily.Monospace,
                            color = when (log.level) {
                                ConsoleMessage.MessageLevel.ERROR -> MaterialTheme.colorScheme.error
                                ConsoleMessage.MessageLevel.WARNING -> MaterialTheme.colorScheme.tertiary
                                else -> MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                    }
                }
            }
        }
    }
}

private fun openExternal(context: Context, uri: Uri) {
    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, uri)) }
        .onFailure { Toast.makeText(context, "Gagal membuka URL", Toast.LENGTH_SHORT).show() }
}

/** "3000" / ":3000" -> localhost, host lokal -> http, domain -> https, teks biasa -> pencarian, 0.0.0.0 -> 127.0.0.1. */
private fun normalizeUrl(raw: String): String {
    val text = raw.trim().replace(Regex("""^(https?://)?0\.0\.0\.0""")) {
        it.groupValues[1] + "127.0.0.1"
    }
    val cleanText = text.removePrefix(":")
    if (cleanText.length in 2..5 && cleanText.all { it.isDigit() }) {
        return "http://localhost:$cleanText"
    }
    val host = text.substringBefore('/').substringBefore('?').substringBefore(':')
    return when {
        text.isEmpty() -> ""
        text.contains("://") || text.startsWith("about:") -> text
        ' ' !in text && LOCAL_HOST.matches(host) -> "http://$text"
        ' ' !in text && '.' in host -> "https://$text"
        else -> "https://www.google.com/search?q=${Uri.encode(text)}"
    }
}
