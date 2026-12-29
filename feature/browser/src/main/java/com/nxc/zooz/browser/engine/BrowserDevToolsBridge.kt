package com.nxc.zooz.browser.engine

import android.webkit.WebView
import org.json.JSONObject
import org.json.JSONTokener

object BrowserDevToolsBridge {

    fun evalJs(webView: WebView?, script: String, callback: (String) -> Unit) {
        if (webView == null) {
            callback("{\"error\": \"WebView is null\"}")
            return
        }
        val url = webView.url ?: ""
        if (url == "about:blank" || url.isEmpty()) {
            callback("{\"error\": \"Page is empty or about:blank\"}")
            return
        }
        webView.evaluateJavascript(script) { result ->
            val unquoted = runCatching {
                if (result != null && result.startsWith("\"") && result.endsWith("\"")) {
                    val jsonParser = JSONTokener(result)
                    val parsed = jsonParser.nextValue()
                    parsed?.toString() ?: result
                } else {
                    result ?: "null"
                }
            }.getOrNull() ?: (result ?: "null")
            callback(unquoted)
        }
    }

    val domSnapshotScript = """
        (function() {
            try {
                var html = document.documentElement ? document.documentElement.outerHTML : "";
                if (html.length > 50000) {
                    html = html.substring(0, 50000) + "\n... [Truncated at 50,000 chars]";
                }
                var res = {
                    title: document.title || "",
                    url: window.location.href || "",
                    dimensions: window.innerWidth + " x " + window.innerHeight,
                    elementCount: document.querySelectorAll('*').length,
                    scriptCount: document.scripts.length,
                    imgCount: document.images.length,
                    linkCount: document.links.length,
                    html: html
                };
                return JSON.stringify(res);
            } catch (e) {
                return JSON.stringify({ error: e.toString() });
            }
        })();
    """.trimIndent()

    val networkEntriesScript = """
        (function() {
            try {
                var entries = performance.getEntriesByType('resource');
                var list = [];
                for (var i = 0; i < entries.length; i++) {
                    var entry = entries[i];
                    list.push({
                        name: entry.name || "",
                        initiatorType: entry.initiatorType || "other",
                        duration: Math.round(entry.duration || 0),
                        transferSize: entry.transferSize || 0
                    });
                }
                return JSON.stringify(list);
            } catch (e) {
                return JSON.stringify([]);
            }
        })();
    """.trimIndent()

    val storageDataScript = """
        (function() {
            try {
                var local = {};
                for (var i = 0; i < localStorage.length; i++) {
                    var k = localStorage.key(i);
                    local[k] = localStorage.getItem(k);
                }
                var session = {};
                for (var j = 0; j < sessionStorage.length; j++) {
                    var k2 = sessionStorage.key(j);
                    session[k2] = sessionStorage.getItem(k2);
                }
                var res = {
                    localStorage: local,
                    sessionStorage: session,
                    cookies: document.cookie || ""
                };
                return JSON.stringify(res);
            } catch (e) {
                return JSON.stringify({ error: e.toString() });
            }
        })();
    """.trimIndent()

    fun removeStorageItemScript(type: String, key: String): String {
        val safeKey = JSONObject.quote(key)
        return if (type == "localStorage") {
            "localStorage.removeItem($safeKey); true;"
        } else {
            "sessionStorage.removeItem($safeKey); true;"
        }
    }

    fun setStorageItemScript(type: String, key: String, value: String): String {
        val safeKey = JSONObject.quote(key)
        val safeVal = JSONObject.quote(value)
        return if (type == "localStorage") {
            "localStorage.setItem($safeKey, $safeVal); true;"
        } else {
            "sessionStorage.setItem($safeKey, $safeVal); true;"
        }
    }

    fun clearStorageScript(type: String): String {
        return if (type == "localStorage") {
            "localStorage.clear(); true;"
        } else if (type == "sessionStorage") {
            "sessionStorage.clear(); true;"
        } else {
            """
            (function() {
                var cookies = document.cookie.split(";");
                for (var i = 0; i < cookies.length; i++) {
                    var cookie = cookies[i];
                    var eqPos = cookie.indexOf("=");
                    var name = eqPos > -1 ? cookie.substr(0, eqPos) : cookie;
                    document.cookie = name + "=;expires=Thu, 01 Jan 1970 00:00:00 GMT;path=/";
                }
                return true;
            })();
            """.trimIndent()
        }
    }
}
