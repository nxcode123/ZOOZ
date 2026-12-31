package com.nxc.zooz.browser.engine

import android.content.Context
import android.view.ViewGroup
import android.webkit.WebSettings
import android.webkit.WebView
import com.nxc.zooz.browser.manager.BrowserUrlHelper

object ZoozWebViewFactory {

    fun create(
        context: Context,
        isDesktopMode: Boolean,
        mobileUa: String,
        desktopUa: String,
        currentUrl: String
    ): WebView {
        WebView.setWebContentsDebuggingEnabled(com.nxc.zooz.feature.browser.BuildConfig.DEBUG)

        return WebView(context).apply {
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
                allowFileAccessFromFileURLs = false
                allowUniversalAccessFromFileURLs = false
                setSupportMultipleWindows(true)
                javaScriptCanOpenWindowsAutomatically = false
                mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                mediaPlaybackRequiresUserGesture = false
                cacheMode = if (BrowserUrlHelper.isLocalUrl(currentUrl)) {
                    WebSettings.LOAD_NO_CACHE
                } else {
                    WebSettings.LOAD_DEFAULT
                }
                userAgentString = if (isDesktopMode) desktopUa else mobileUa
            }
        }
    }

    fun setupScrollListener(
        webView: WebView,
        onVisibilityChange: (Boolean) -> Unit
    ) {
        webView.setOnScrollChangeListener { _, _, scrollY, _, oldScrollY ->
            val delta = scrollY - oldScrollY
            if (scrollY <= 16) {
                onVisibilityChange(true)
            } else if (delta > 24) {
                onVisibilityChange(false)
            } else if (delta < -24) {
                onVisibilityChange(true)
            }
        }
    }

    fun getMobileUserAgent(context: Context): String = WebSettings.getDefaultUserAgent(context)

    fun getDesktopUserAgent(mobileUa: String): String {
        return mobileUa
            .replace(Regex("""\(Linux; Android[^)]*\)"""), "(X11; Linux x86_64)")
            .replace("Version/4.0 ", "")
            .replace(" Mobile", "")
    }
}
