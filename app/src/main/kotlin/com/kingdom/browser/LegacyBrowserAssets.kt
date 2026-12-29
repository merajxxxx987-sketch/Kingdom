package com.kingdom.browser

import android.content.Context
import org.json.JSONArray

/**
 * Read-only compatibility catalogs imported from the supplied legacy browser APK.
 * Remote shortcut icon URLs are retained as metadata but are never fetched automatically.
 */
data class LegacyBrowserShortcut(
    val title: String,
    val url: String,
    val iconUrl: String?
)

data class LegacySearchEngine(
    val id: String,
    val name: String,
    val homeUrl: String,
    val suggestionUrlTemplate: String,
    val searchUrlTemplate: String
) {
    fun searchUrl(query: String): String =
        searchUrlTemplate.replace("%s", java.net.URLEncoder.encode(query.trim(), "UTF-8"))
}

object LegacyBrowserAssets {
    fun loadShortcuts(context: Context): List<LegacyBrowserShortcut> = runCatching {
        val raw = context.assets.open("legacy/db/shortcuts.json")
            .bufferedReader(Charsets.UTF_8).use { it.readText() }
        val array = JSONArray(raw)
        buildList {
            for (index in 0 until array.length()) {
                val item = array.optJSONObject(index) ?: continue
                val title = item.optString("title").trim()
                val url = item.optString("url").trim()
                val icon = item.optString("icon").trim().takeIf { it.startsWith("https://") }
                if (title.isNotBlank() && url.startsWith("https://")) {
                    add(LegacyBrowserShortcut(title, url, icon))
                }
            }
        }
    }.getOrDefault(emptyList())

    fun loadSearchEngines(context: Context): List<LegacySearchEngine> = runCatching {
        val raw = context.assets.open("legacy/search/list.json")
            .bufferedReader(Charsets.UTF_8).use { it.readText() }
        val array = JSONArray(raw)
        buildList {
            for (index in 0 until array.length()) {
                val item = array.optJSONObject(index) ?: continue
                val name = item.optString("name").trim()
                val home = item.optString("url").trim()
                val search = item.optString("search").trim()
                if (name.isBlank() || !home.startsWith("https://") || !search.startsWith("https://")) continue
                val id = name.lowercase().replace(Regex("[^a-z0-9]+"), "")
                add(LegacySearchEngine(id, name, home, item.optString("suggestion").trim(), search))
            }
        }
    }.getOrDefault(emptyList())
}
