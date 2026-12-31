package com.nxc.zooz.browser.engine

import android.content.Context
import android.graphics.Bitmap
import android.net.http.SslError
import android.webkit.SslErrorHandler
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import com.nxc.zooz.browser.manager.BrowserAdblockManager
import com.nxc.zooz.browser.manager.BrowserUrlHelper
import java.io.ByteArrayInputStream

class ZoozWebViewClient(
    private val context: Context,
    private val adblockManager: BrowserAdblockManager,
    private val onPageStarted: (url: String?) -> Unit,
    private val onPageFinished: (url: String?) -> Unit,
    private val onNavigationUpdated: (canGoBack: Boolean, canGoForward: Boolean, url: String?) -> Unit,
    private val onMainFrameError: (errorMsg: String) -> Unit,
    private val onSslError: (errorMsg: String) -> Unit
) : WebViewClient() {

    @Volatile
    private var currentSourceUrl: String = ""

    override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
        currentSourceUrl = url.orEmpty()
        url?.let {
            view?.settings?.cacheMode = if (BrowserUrlHelper.isLocalUrl(it)) {
                WebSettings.LOAD_NO_CACHE
            } else {
                WebSettings.LOAD_DEFAULT
            }
        }
        com.nxc.zooz.browser.manager.BrowserTabManager.injectBackgroundMediaScript(view)
        onPageStarted(url)
        onNavigationUpdated(view?.canGoBack() == true, view?.canGoForward() == true, url)
    }

    override fun onPageFinished(view: WebView?, url: String?) {
        com.nxc.zooz.browser.manager.BrowserTabManager.injectBackgroundMediaScript(view)
        onPageFinished(url)
        onNavigationUpdated(view?.canGoBack() == true, view?.canGoForward() == true, url)
    }

    override fun doUpdateVisitedHistory(view: WebView?, url: String?, isReload: Boolean) {
        currentSourceUrl = url.orEmpty()
        onNavigationUpdated(view?.canGoBack() == true, view?.canGoForward() == true, url)
    }

    override fun shouldInterceptRequest(
        view: WebView?,
        request: WebResourceRequest?
    ): WebResourceResponse? {
        if (request == null) return super.shouldInterceptRequest(view, request as WebResourceRequest?)

        if (!adblockManager.isEnabled.value) {
            return super.shouldInterceptRequest(view, request)
        }

        if (request.isForMainFrame) {
            return super.shouldInterceptRequest(view, request)
        }

        val urlStr = request.url?.toString() ?: return super.shouldInterceptRequest(view, request)
        val host = request.url?.host?.lowercase() ?: ""

        if (isLocalHostOrLan(host)) {
            return super.shouldInterceptRequest(view, request)
        }

        val sourceUrl = request.requestHeaders?.get("Referer") ?: currentSourceUrl
        val resourceType = mapResourceType(request)

        try {
            if (adblockManager.shouldBlock(urlStr, sourceUrl, resourceType)) {
                return WebResourceResponse(
                    "text/plain",
                    "utf-8",
                    ByteArrayInputStream(ByteArray(0))
                )
            }
        } catch (_: Throwable) {
            // Ignore
        }

        return super.shouldInterceptRequest(view, request)
    }

    private fun isLocalHostOrLan(host: String): Boolean {
        if (host.isEmpty() || host == "localhost" || host == "127.0.0.1" || host == "::1" || host.endsWith(".local")) {
            return true
        }
        if (host.startsWith("192.168.") || host.startsWith("10.")) {
            return true
        }
        if (host.startsWith("172.")) {
            val parts = host.split(".")
            if (parts.size >= 2) {
                val secondOctet = parts[1].toIntOrNull()
                if (secondOctet != null && secondOctet in 16..31) {
                    return true
                }
            }
        }
        return false
    }

    private fun mapResourceType(request: WebResourceRequest): String {
        val acceptHeader = request.requestHeaders?.entries
            ?.firstOrNull { it.key.equals("Accept", ignoreCase = true) }
            ?.value?.lowercase() ?: ""

        val path = request.url?.path?.lowercase() ?: ""

        return when {
            acceptHeader.contains("text/css") || path.endsWith(".css") -> "stylesheet"
            acceptHeader.contains("javascript") || acceptHeader.contains("ecmascript") || path.endsWith(".js") -> "script"
            acceptHeader.contains("image/") || path.endsWith(".png") || path.endsWith(".jpg") ||
                    path.endsWith(".jpeg") || path.endsWith(".gif") || path.endsWith(".webp") || path.endsWith(".svg") || path.endsWith(".ico") -> "image"
            acceptHeader.contains("application/json") || acceptHeader.contains("text/json") ||
                    acceptHeader.contains("application/xml") || request.requestHeaders?.keys?.any { it.equals("X-Requested-With", ignoreCase = true) } == true -> "xmlhttprequest"
            else -> "other"
        }
    }

    override fun onReceivedError(
        view: WebView?,
        request: WebResourceRequest?,
        error: WebResourceError?
    ) {
        if (request?.isForMainFrame == true) {
            onMainFrameError(error?.description?.toString() ?: "Kesalahan tidak diketahui")
        }
    }

    override fun onReceivedHttpError(
        view: WebView?,
        request: WebResourceRequest?,
        errorResponse: WebResourceResponse?
    ) {
        // Jangan tutupi halaman dengan layar error untuk respons 404/500, agar halaman error dari dev server tetap terlihat.
    }

    override fun onReceivedSslError(
        view: WebView?,
        handler: SslErrorHandler?,
        error: SslError?
    ) {
        handler?.cancel()
        val targetUrl = currentSourceUrl.ifEmpty { view?.url.orEmpty() }
        if (error?.url?.trimEnd('/') == targetUrl.trimEnd('/')) {
            onSslError("Sertifikat SSL halaman ini tidak valid")
        }
    }

    override fun shouldOverrideUrlLoading(
        view: WebView?,
        request: WebResourceRequest?
    ): Boolean {
        val uri = request?.url ?: return false
        val scheme = uri.scheme?.lowercase() ?: ""
        if (scheme in listOf("http", "https", "about", "data", "blob")) {
            return false
        }
        if (request.hasGesture() || scheme == "intent") {
            BrowserUrlHelper.openExternal(context, uri)
        }
        return true
    }
}
