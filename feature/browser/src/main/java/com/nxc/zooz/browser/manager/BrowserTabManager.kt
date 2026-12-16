package com.nxc.zooz.browser.manager

import android.content.Context
import android.webkit.WebSettings
import android.webkit.WebView
import com.nxc.zooz.browser.engine.ZoozWebViewFactory

class BrowserTabManager(private val context: Context) {
    private val webViewMap = mutableMapOf<String, WebView>()

    fun getOrCreateWebView(
        tabId: String,
        isIncognito: Boolean,
        isDesktopMode: Boolean,
        mobileUa: String,
        desktopUa: String,
        currentUrl: String
    ): WebView {
        return webViewMap.getOrPut(tabId) {
            ZoozWebViewFactory.create(
                context = context,
                isDesktopMode = isDesktopMode,
                mobileUa = mobileUa,
                desktopUa = desktopUa,
                currentUrl = currentUrl
            ).apply {
                if (isIncognito) {
                    settings.apply {
                        saveFormData = false
                        savePassword = false
                        cacheMode = WebSettings.LOAD_NO_CACHE
                    }
                    clearCache(true)
                    clearHistory()
                    clearFormData()
                }
            }
        }
    }

    fun getWebView(tabId: String): WebView? = webViewMap[tabId]

    fun closeTab(tabId: String) {
        webViewMap.remove(tabId)?.let { view ->
            runCatching {
                view.stopLoading()
                view.clearHistory()
                view.clearCache(true)
                view.loadUrl("about:blank")
                view.onPause()
                view.removeAllViews()
                view.destroy()
            }
        }
    }

    fun releaseAll() {
        webViewMap.forEach { (_, view) ->
            runCatching {
                view.stopLoading()
                view.clearHistory()
                view.clearCache(true)
                view.loadUrl("about:blank")
                view.onPause()
                view.removeAllViews()
                view.destroy()
            }
        }
        webViewMap.clear()
    }
}
