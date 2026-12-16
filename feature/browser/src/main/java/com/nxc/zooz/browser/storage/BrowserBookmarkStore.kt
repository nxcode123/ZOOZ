package com.nxc.zooz.browser.storage

import android.content.Context
import com.nxc.zooz.browser.model.BookmarkItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

class BrowserBookmarkStore(context: Context) {
    private val prefs = context.getSharedPreferences("zooz_browser_bookmarks", Context.MODE_PRIVATE)

    suspend fun getBookmarks(): List<BookmarkItem> = withContext(Dispatchers.IO) {
        val jsonString = prefs.getString("bookmarks", null) ?: return@withContext emptyList()
        runCatching {
            val array = JSONArray(jsonString)
            val list = mutableListOf<BookmarkItem>()
            for (i in 0 until array.length()) {
                val obj = array.getJSONObject(i)
                list.add(
                    BookmarkItem(
                        id = obj.optString("id", System.currentTimeMillis().toString()),
                        title = obj.optString("title", ""),
                        url = obj.optString("url", ""),
                        createdAt = obj.optLong("createdAt", System.currentTimeMillis())
                    )
                )
            }
            list
        }.getOrDefault(emptyList())
    }

    suspend fun addBookmark(title: String, url: String): BookmarkItem = withContext(Dispatchers.IO) {
        val current = getBookmarks().toMutableList()
        val existingIndex = current.indexOfFirst { it.url == url }
        val item = BookmarkItem(
            id = if (existingIndex >= 0) current[existingIndex].id else "bm_${System.currentTimeMillis()}",
            title = if (title.isBlank()) url else title,
            url = url,
            createdAt = System.currentTimeMillis()
        )
        if (existingIndex >= 0) {
            current[existingIndex] = item
        } else {
            current.add(0, item)
        }
        saveBookmarks(current)
        item
    }

    suspend fun removeBookmark(idOrUrl: String) = withContext(Dispatchers.IO) {
        val current = getBookmarks().filterNot { it.id == idOrUrl || it.url == idOrUrl }
        saveBookmarks(current)
    }

    suspend fun isBookmarked(url: String): Boolean = withContext(Dispatchers.IO) {
        getBookmarks().any { it.url == url }
    }

    private fun saveBookmarks(list: List<BookmarkItem>) {
        val array = JSONArray()
        list.forEach { item ->
            val obj = JSONObject().apply {
                put("id", item.id)
                put("title", item.title)
                put("url", item.url)
                put("createdAt", item.createdAt)
            }
            array.put(obj)
        }
        prefs.edit().putString("bookmarks", array.toString()).apply()
    }
}
