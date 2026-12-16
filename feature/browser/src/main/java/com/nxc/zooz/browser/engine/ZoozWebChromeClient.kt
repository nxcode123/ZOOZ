package com.nxc.zooz.browser.engine

import android.net.Uri
import android.view.View
import android.webkit.ConsoleMessage
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebView

class ZoozWebChromeClient(
    private val onProgressChanged: (newProgress: Int) -> Unit,
    private val onShowCustomView: (view: View?, callback: WebChromeClient.CustomViewCallback?) -> Unit,
    private val onHideCustomView: () -> Unit,
    private val onConsoleLog: (ConsoleMessage) -> Unit,
    private val onShowFileChooser: (
        webView: WebView?,
        filePathCallback: ValueCallback<Array<Uri>>?,
        fileChooserParams: WebChromeClient.FileChooserParams?
    ) -> Boolean
) : WebChromeClient() {

    override fun onProgressChanged(view: WebView?, newProgress: Int) {
        onProgressChanged(newProgress)
    }

    override fun onShowCustomView(view: View?, callback: CustomViewCallback?) {
        onShowCustomView(view, callback)
    }

    override fun onHideCustomView() {
        onHideCustomView()
    }

    override fun onConsoleMessage(consoleMessage: ConsoleMessage?): Boolean {
        val msg = consoleMessage ?: return false
        onConsoleLog(msg)
        return true
    }

    override fun onShowFileChooser(
        webView: WebView?,
        filePathCallback: ValueCallback<Array<Uri>>?,
        fileChooserParams: FileChooserParams?
    ): Boolean {
        return onShowFileChooser(webView, filePathCallback, fileChooserParams)
    }
}
