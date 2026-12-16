package com.nxc.zooz.browser.manager

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast

object BrowserUrlHelper {

    val LOCAL_HOST = Regex(
        """localhost|.+\.local|(127|10)(\.\d{1,3}){3}|192\.168(\.\d{1,3}){2}|172\.(1[6-9]|2\d|3[01])(\.\d{1,3}){2}"""
    )

    fun isLocalUrl(url: String): Boolean {
        val uri = runCatching { Uri.parse(url) }.getOrNull() ?: return false
        val host = uri.host ?: return false
        return LOCAL_HOST.matches(host)
    }

    /** "3000" / ":3000" -> localhost, host lokal -> http, domain -> https, teks biasa -> pencarian, 0.0.0.0 -> 127.0.0.1. */
    fun normalizeUrl(raw: String): String {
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

    fun openExternal(context: Context, uri: Uri) {
        val uriString = uri.toString()
        val intent = if (uriString.startsWith("intent://")) {
            runCatching {
                Intent.parseUri(uriString, Intent.URI_INTENT_SCHEME)
            }.getOrNull()
        } else {
            Intent(Intent.ACTION_VIEW, uri)
        }

        if (intent == null) {
            Toast.makeText(context, "Gagal membaca URL", Toast.LENGTH_SHORT).show()
            return
        }

        runCatching {
            context.startActivity(intent)
        }.onFailure {
            val fallbackUrl = intent.getStringExtra("browser_fallback_url")
            if (!fallbackUrl.isNullOrEmpty()) {
                runCatching {
                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(fallbackUrl)))
                }.onFailure {
                    Toast.makeText(context, "Aplikasi tidak ditemukan", Toast.LENGTH_SHORT).show()
                }
            } else {
                Toast.makeText(context, "Aplikasi tidak ditemukan", Toast.LENGTH_SHORT).show()
            }
        }
    }
}
