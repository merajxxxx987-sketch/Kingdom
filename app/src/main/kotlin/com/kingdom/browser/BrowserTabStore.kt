package com.kingdom.browser

import java.util.UUID

data class BrowserTab(
    val id: String = UUID.randomUUID().toString(),
    val url: String? = null,
    val title: String = "New tab",
    val isPrivate: Boolean = false
)

/**
 * UI-independent tab state. WebView instances will be owned by the browser
 * host layer; this store only owns stable tab metadata and selection.
 */
class BrowserTabStore(private val maxTabs: Int = 20) {
    private val mutableTabs = mutableListOf(BrowserTab())
    private var selectedId: String = mutableTabs.first().id

    val tabs: List<BrowserTab> get() = mutableTabs.toList()
    val selected: BrowserTab get() = mutableTabs.first { it.id == selectedId }

    fun create(isPrivate: Boolean = false): BrowserTab? {
        if (mutableTabs.size >= maxTabs) return null
        val tab = BrowserTab(isPrivate = isPrivate)
        mutableTabs.add(tab)
        selectedId = tab.id
        return tab
    }

    fun select(id: String): Boolean {
        if (mutableTabs.none { it.id == id }) return false
        selectedId = id
        return true
    }

    fun update(id: String, url: String?, title: String) {
        val index = mutableTabs.indexOfFirst { it.id == id }
        if (index >= 0) mutableTabs[index] = mutableTabs[index].copy(url = url, title = title.ifBlank { url ?: "New tab" })
    }

    fun close(id: String): BrowserTab? {
        if (mutableTabs.size == 1 && mutableTabs.first().id == id) {
            val replacement = BrowserTab()
            mutableTabs[0] = replacement
            selectedId = replacement.id
            return replacement
        }
        val index = mutableTabs.indexOfFirst { it.id == id }
        if (index < 0) return null
        val removed = mutableTabs.removeAt(index)
        if (selectedId == id) selectedId = mutableTabs[(index - 1).coerceAtLeast(0)].id
        return removed
    }
}
