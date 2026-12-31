package com.nxc.zooz.browser.manager

import android.content.Context
import android.os.Bundle
import android.view.ViewGroup
import android.webkit.WebSettings
import android.webkit.WebView
import com.nxc.zooz.browser.engine.ZoozWebViewFactory

class BrowserTabManager(private val context: Context) {
    private val webViewMap = mutableMapOf<String, WebView>()
    private val lastAccessMap = mutableMapOf<String, Long>()
    private val mediaPlayingMap = mutableMapOf<String, Boolean>()

    fun setTabMediaPlaying(tabId: String, isPlaying: Boolean) {
        mediaPlayingMap[tabId] = isPlaying
    }

    fun isTabMediaPlaying(tabId: String): Boolean {
        return mediaPlayingMap[tabId] == true
    }

    fun getOrCreateWebView(
        tabId: String,
        isIncognito: Boolean,
        isDesktopMode: Boolean,
        mobileUa: String,
        desktopUa: String,
        currentUrl: String,
        onSaveTabState: (tabId: String, bundle: Bundle) -> Unit = { _, _ -> }
    ): WebView {
        lastAccessMap[tabId] = System.currentTimeMillis()

        val existing = webViewMap[tabId]
        if (existing != null) {
            trimPool(activeTabId = tabId, onSaveTabState = onSaveTabState)
            return existing
        }

        trimPool(activeTabId = tabId, onSaveTabState = onSaveTabState)

        val appContext = context.applicationContext
        val newWebView = ZoozWebViewFactory.create(
            context = appContext,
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

        webViewMap[tabId] = newWebView
        return newWebView
    }

    private fun trimPool(
        activeTabId: String,
        onSaveTabState: (tabId: String, bundle: Bundle) -> Unit
    ) {
        while (webViewMap.size >= MAX_LIVE_WEBVIEWS) {
            val lruCandidate = webViewMap.keys
                .filter { it != activeTabId && !isTabMediaPlaying(it) }
                .minByOrNull { lastAccessMap[it] ?: 0L }

            if (lruCandidate == null) break

            destroyAndEvictTab(lruCandidate, onSaveTabState)
        }
    }

    private fun destroyAndEvictTab(
        tabId: String,
        onSaveTabState: (tabId: String, bundle: Bundle) -> Unit
    ) {
        val view = webViewMap.remove(tabId) ?: return
        lastAccessMap.remove(tabId)
        mediaPlayingMap.remove(tabId)
        runCatching {
            val bundle = Bundle()
            view.saveState(bundle)
            onSaveTabState(tabId, bundle)

            (view.parent as? ViewGroup)?.removeView(view)
            view.stopLoading()
            view.clearHistory()
            view.clearCache(true)
            view.loadUrl("about:blank")
            view.onPause()
            view.removeAllViews()
            view.destroy()
        }
    }

    fun getWebView(tabId: String): WebView? = webViewMap[tabId]

    fun closeTab(tabId: String) {
        lastAccessMap.remove(tabId)
        mediaPlayingMap.remove(tabId)
        webViewMap.remove(tabId)?.let { view ->
            runCatching {
                (view.parent as? ViewGroup)?.removeView(view)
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
        lastAccessMap.clear()
        mediaPlayingMap.clear()
        webViewMap.forEach { (_, view) ->
            runCatching {
                (view.parent as? ViewGroup)?.removeView(view)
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

    companion object {
        const val MAX_LIVE_WEBVIEWS = 3

        fun injectBackgroundMediaScript(webView: WebView?) {
            webView?.evaluateJavascript(
                """
                (function() {
                    try {
                        if (window.__zooz_bg_media_injected) return;
                        window.__zooz_bg_media_injected = true;
                        
                        Object.defineProperty(document, 'hidden', {
                            get: function() { return false; },
                            configurable: true
                        });
                        Object.defineProperty(document, 'visibilityState', {
                            get: function() { return 'visible'; },
                            configurable: true
                        });
                        
                        ['visibilitychange', 'webkitvisibilitychange', 'mozvisibilitychange', 'msvisibilitychange'].forEach(function(eventName) {
                            document.addEventListener(eventName, function(event) {
                                event.stopImmediatePropagation();
                            }, true);
                            window.addEventListener(eventName, function(event) {
                                event.stopImmediatePropagation();
                            }, true);
                        });
                    } catch (e) {}
                })();
                """.trimIndent(),
                null
            )
        }

        fun checkMediaPlaying(webView: WebView?, onResult: (Boolean) -> Unit) {
            if (webView == null) {
                onResult(false)
                return
            }
            webView.evaluateJavascript(
                """
                (function() {
                    try {
                        return Array.from(document.querySelectorAll('video, audio')).some(function(el) {
                            return !el.paused && !el.ended && el.readyState > 2;
                        });
                    } catch (e) {
                        return false;
                    }
                })();
                """.trimIndent()
            ) { result ->
                val isPlaying = result?.trim() == "true"
                onResult(isPlaying)
            }
        }
    }
}
