package com.nxc.zooz.browser.manager

import android.content.Context
import android.content.SharedPreferences
import com.nxc.zooz.core.logging.ZoozLogger
import com.nxc.zooz.data.nativebridge.NativeAdblockBridge
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap

class BrowserAdblockManager(
    private val context: Context
) {
    private val prefs: SharedPreferences =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val bridge = NativeAdblockBridge()

    private val _isEnabled = MutableStateFlow(prefs.getBoolean(KEY_ADB_ENABLED, true))
    val isEnabled: StateFlow<Boolean> = _isEnabled.asStateFlow()

    private val _blockedCount = MutableStateFlow(0)
    val blockedCount: StateFlow<Int> = _blockedCount.asStateFlow()

    @Volatile
    private var isInitialized = false

    private val blockDecisionCache = ConcurrentHashMap<String, Boolean>()
    private val trustedDomainCache = ConcurrentHashMap.newKeySet<String>()

    fun initAsync(scope: CoroutineScope) {
        if (isInitialized) return
        scope.launch(Dispatchers.IO) {
            try {
                val rulesText = context.assets.open("adblock_rules.txt")
                    .bufferedReader()
                    .use { it.readText() }
                val success = bridge.initAdblock(rulesText)
                isInitialized = success
                ZoozLogger.i(TAG, "Adblock rules initialized: $success")
            } catch (e: Exception) {
                ZoozLogger.e(TAG, "Failed to load adblock_rules.txt", e)
            }
        }
    }

    fun setAdblockEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_ADB_ENABLED, enabled).apply()
        _isEnabled.value = enabled
        if (!enabled) {
            blockDecisionCache.clear()
        }
    }

    fun toggleAdblock() {
        setAdblockEnabled(!_isEnabled.value)
    }

    fun shouldBlock(url: String, sourceUrl: String, resourceType: String): Boolean {
        if (!_isEnabled.value || !isInitialized) return false

        val cacheKey = "$url|$sourceUrl|$resourceType"
        blockDecisionCache[cacheKey]?.let { cachedBlocked ->
            if (cachedBlocked) {
                _blockedCount.update { it + 1 }
            }
            return cachedBlocked
        }

        val uri = runCatching { android.net.Uri.parse(url) }.getOrNull()
        val host = uri?.host?.lowercase() ?: ""
        if (host.isEmpty() || host == "localhost" || host == "127.0.0.1" || host == "::1" ||
            host.endsWith(".local") || host.startsWith("192.168.") || host.startsWith("10.") ||
            trustedDomainCache.contains(host)) {
            blockDecisionCache[cacheKey] = false
            return false
        }

        val blocked = bridge.shouldBlockUrl(url, sourceUrl, resourceType)
        if (blockDecisionCache.size > 1000) {
            blockDecisionCache.clear()
        }
        blockDecisionCache[cacheKey] = blocked

        if (blocked) {
            _blockedCount.update { it + 1 }
        } else {
            if (host.isNotEmpty()) {
                trustedDomainCache.add(host)
            }
        }
        return blocked
    }

    fun resetBlockedCount() {
        _blockedCount.value = 0
        blockDecisionCache.clear()
    }

    companion object {
        private const val TAG = "BrowserAdblockManager"
        private const val PREFS_NAME = "zooz_adblock_prefs"
        private const val KEY_ADB_ENABLED = "is_adblock_enabled"
    }
}
