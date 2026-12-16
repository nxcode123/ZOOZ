package com.nxc.zooz.browser.storage

import android.content.Context
import com.nxc.zooz.browser.model.HistoryEntry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

class BrowserHistoryStore(context: Context) {
    private val prefs = context.getSharedPreferences("zooz_browser_history", Context.MODE_PRIVATE)

    suspend fun getHistory(): List<HistoryEntry> = withContext(Dispatchers.IO) {
        val jsonString = prefs.getString("history", null) ?: return@withContext emptyList()
        runCatching {
            val array = JSONArray(jsonString)
            val list = mutableListOf<HistoryEntry>()
            for (i in 0 until array.length()) {
                val obj = array.getJSONObject(i)
                list.add(
                    HistoryEntry(
                        id = obj.optString("id", System.currentTimeMillis().toString()),
                        title = obj.optString("title", ""),
                        url = obj.optString("url", ""),
                        visitedAt = obj.optLong("visitedAt", System.currentTimeMillis())
                    )
                )
            }
            list
        }.getOrDefault(emptyList())
    }

    suspend fun addHistory(title: String, url: String) = withContext(Dispatchers.IO) {
        if (!url.startsWith("http://") && !url.startsWith("https://")) return@withContext

        val current = getHistory().toMutableList()
        if (current.isNotEmpty() && current.first().url == url) {
            return@withContext
        }

        val entry = HistoryEntry(
            id = "hist_${System.currentTimeMillis()}",
            title = if (title.isBlank()) url else title,
            url = url,
            visitedAt = System.currentTimeMillis()
        )
        current.add(0, entry)
        val trimmed = if (current.size > 300) current.take(300) else current
        saveHistory(trimmed)
    }

    suspend fun removeHistoryEntry(id: String) = withContext(Dispatchers.IO) {
        val current = getHistory().filterNot { it.id == id }
        saveHistory(current)
    }

    suspend fun clearHistory() = withContext(Dispatchers.IO) {
        prefs.edit().remove("history").apply()
    }

    private fun saveHistory(list: List<HistoryEntry>) {
        val array = JSONArray()
        list.forEach { item ->
            val obj = JSONObject().apply {
                put("id", item.id)
                put("title", item.title)
                put("url", item.url)
                put("visitedAt", item.visitedAt)
            }
            array.put(obj)
        }
        prefs.edit().putString("history", array.toString()).apply()
    }
}
