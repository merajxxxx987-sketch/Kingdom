package com.kingdom.browser

import android.content.Context
import org.json.JSONArray

/**
 * Read-only compatibility catalog imported from the supplied legacy browser APK.
 * Remote icon URLs are retained as metadata but are not fetched automatically.
 */
data class LegacyBrowserShortcut(
    val title: String,
    val url: String,
    val iconUrl: String?
)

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
}
