package com.nxc.zooz.browser.engine

import android.graphics.Bitmap
import android.net.Uri
import android.os.Message
import android.view.View
import android.webkit.ConsoleMessage
import android.webkit.PermissionRequest
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient

class ZoozWebChromeClient(
    private val onProgressChangedCallback: (newProgress: Int) -> Unit,
    private val onShowCustomViewCallback: (view: View?, callback: WebChromeClient.CustomViewCallback?) -> Unit,
    private val onHideCustomViewCallback: () -> Unit,
    private val onConsoleLog: (ConsoleMessage) -> Unit,
    private val onShowFileChooser: (
        webView: WebView?,
        filePathCallback: ValueCallback<Array<Uri>>?,
        fileChooserParams: WebChromeClient.FileChooserParams?
    ) -> Boolean,
    private val onNewWindowRequested: ((url: String) -> Unit)? = null
) : WebChromeClient() {

    override fun onProgressChanged(view: WebView?, newProgress: Int) {
        onProgressChangedCallback(newProgress)
    }

    override fun onShowCustomView(view: View?, callback: CustomViewCallback?) {
        onShowCustomViewCallback(view, callback)
    }

    override fun onHideCustomView() {
        onHideCustomViewCallback()
    }

    override fun onConsoleMessage(consoleMessage: ConsoleMessage?): Boolean {
        val msg = consoleMessage ?: return false
        onConsoleLog(msg)
        return true
    }

    override fun onPermissionRequest(request: PermissionRequest?) {
        if (request == null) return
        val resources = request.resources
        if (resources.contains(PermissionRequest.RESOURCE_PROTECTED_MEDIA_ID)) {
            request.grant(resources)
        } else {
            try {
                super.onPermissionRequest(request)
            } catch (_: Throwable) {}
        }
    }

    override fun onShowFileChooser(
        webView: WebView?,
        filePathCallback: ValueCallback<Array<Uri>>?,
        fileChooserParams: FileChooserParams?
    ): Boolean {
        return onShowFileChooser(webView, filePathCallback, fileChooserParams)
    }

    override fun onCreateWindow(
        view: WebView?,
        isDialog: Boolean,
        isUserGesture: Boolean,
        resultMsg: Message?
    ): Boolean {
        if (resultMsg == null) return false
        val context = view?.context ?: return false

        val hitTestExtra = view.hitTestResult.extra
        if (!hitTestExtra.isNullOrBlank() && hitTestExtra != "about:blank") {
            onNewWindowRequested?.invoke(hitTestExtra)
            return true
        }

        val tempWebView = WebView(context).apply {
            webViewClient = object : WebViewClient() {
                private var handled = false

                private fun processUrl(targetUrl: String?, v: WebView?) {
                    if (handled) return
                    if (!targetUrl.isNullOrBlank() && targetUrl != "about:blank") {
                        handled = true
                        onNewWindowRequested?.invoke(targetUrl)
                        v?.destroy()
                    }
                }

                override fun shouldOverrideUrlLoading(
                    v: WebView?,
                    request: WebResourceRequest?
                ): Boolean {
                    processUrl(request?.url?.toString(), v)
                    return true
                }

                override fun onPageStarted(v: WebView?, url: String?, favicon: Bitmap?) {
                    processUrl(url, v)
                }
            }
        }

        val transport = resultMsg.obj as? WebView.WebViewTransport ?: return false
        transport.webView = tempWebView
        resultMsg.sendToTarget()
        return true
    }
}
