package com.kingdom.browser

import java.util.UUID

data class BrowserTab(
    val id: String = UUID.randomUUID().toString(),
    val url: String? = null,
    val title: String = "New tab",
)

data class BrowserSessionSnapshot(
    val tabs: List<BrowserTab>,
    val selectedTabId: String?
)

/**
 * UI-independent tab state. WebView instances are owned by the browser host.
 * Incognito runs in a separate Activity process and never enters this store.
 */
class BrowserTabStore(
    private val maxTabs: Int = 20,
    initialTabs: List<BrowserTab> = emptyList(),
    initialSelectedId: String? = null
) {
    private val mutableTabs = mutableListOf<BrowserTab>().apply {
        require(maxTabs >= 1) { "A browser must allow at least one tab" }
        addAll(initialTabs.distinctBy { it.id }.take(maxTabs))
        if (isEmpty()) add(BrowserTab())
    }
    private var selectedId: String = mutableTabs.firstOrNull { it.id == initialSelectedId }?.id
        ?: mutableTabs.first().id

    val tabs: List<BrowserTab> get() = mutableTabs.toList()
    val selected: BrowserTab get() = mutableTabs.first { it.id == selectedId }

    fun snapshot(): BrowserSessionSnapshot {
        val persistentTabs = mutableTabs.toList()
        val persistentSelection = selectedId.takeIf { id -> persistentTabs.any { it.id == id } }
            ?: persistentTabs.firstOrNull()?.id
        return BrowserSessionSnapshot(persistentTabs, persistentSelection)
    }

    fun create(): BrowserTab? {
        if (mutableTabs.size >= maxTabs) return null
        val tab = BrowserTab()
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
        if (index >= 0) {
            // Keep untrusted page metadata bounded before it reaches session
            // preferences. Only ordinary HTTP(S) URLs are persisted.
            val safeUrl = url?.takeIf {
                it.length <= BrowserSessionCodec.MAX_URL_LENGTH &&
                    BrowserNavigationPolicy.classify(it) == NavigationDecision.INTERNAL_WEB
            }
            val safeTitle = title.take(BrowserSessionCodec.MAX_TITLE_LENGTH)
                .ifBlank { safeUrl ?: "New tab" }
            mutableTabs[index] = mutableTabs[index].copy(url = safeUrl, title = safeTitle)
        }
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

/**
 * Drops only the page that was in-flight when the process stopped.
 * A different selected tab must keep its saved URL intact.
 */
object BrowserSessionRecovery {
    fun recover(snapshot: BrowserSessionSnapshot?, interruptedTabId: String?): BrowserSessionSnapshot? {
        if (snapshot == null || interruptedTabId.isNullOrBlank()) return snapshot
        if (snapshot.tabs.none { it.id == interruptedTabId }) return snapshot
        return snapshot.copy(
            tabs = snapshot.tabs.map { tab ->
                if (tab.id == interruptedTabId) tab.copy(url = null, title = "New tab") else tab
            }
        )
    }
}

/**
 * Compact versioned session format. Values are URL-safe Base64 so delimiters
 * and unusual website titles cannot corrupt the record. Only HTTP(S) URLs
 * are restored; WebView history/cookies are deliberately not serialized.
 */
object BrowserSessionCodec {
    private const val VERSION = "KINGDOM_SESSION_1"
    const val MAX_URL_LENGTH = 4096
    const val MAX_TITLE_LENGTH = 300
    private const val MAX_SESSION_CHARS = 64 * 1024

    fun encode(snapshot: BrowserSessionSnapshot): String {
        val tabs = snapshot.tabs
        val selected = snapshot.selectedTabId?.takeIf { id -> tabs.any { it.id == id } }
            ?: tabs.firstOrNull()?.id
        return buildString {
            append(VERSION).append('\n')
            append(encodeValue(selected.orEmpty())).append('\n')
            tabs.forEach { tab ->
                append(encodeValue(tab.id)).append('|')
                append(encodeValue(tab.url.orEmpty())).append('|')
                append(encodeValue(tab.title)).append('\n')
            }
        }
    }

    fun decode(raw: String?): BrowserSessionSnapshot? {
        if (raw.isNullOrBlank() || raw.length > MAX_SESSION_CHARS) return null
        return runCatching {
            val lines = raw.lineSequence().toList()
            require(lines.firstOrNull() == VERSION)
            val selected = decodeValue(lines.getOrNull(1).orEmpty()).ifBlank { null }
            val parsedTabs = lines.drop(2).mapNotNull { line ->
                if (line.isBlank()) return@mapNotNull null
                val fields = line.split('|')
                if (fields.size != 3) return@mapNotNull null
                val id = decodeValue(fields[0]).takeIf { it.isNotBlank() } ?: return@mapNotNull null
                val rawUrl = decodeValue(fields[1])
                val safeUrl = rawUrl.isNotBlank() && isSafeWebUrl(rawUrl)
                val url = rawUrl.takeIf { safeUrl }
                val title = decodeValue(fields[2]).ifBlank { url ?: "New tab" }.take(MAX_TITLE_LENGTH)
                BrowserTab(id = id, url = url, title = title) to (rawUrl.isBlank() || safeUrl)
            }.distinctBy { it.first.id }.take(8)
            val tabs = parsedTabs.map { it.first }
            val restorableIds = parsedTabs.filter { it.second }.mapTo(mutableSetOf()) { it.first.id }
            if (tabs.isEmpty()) null else BrowserSessionSnapshot(
                tabs = tabs,
                // Deduplicate before recording restorable IDs so a later duplicate
                // cannot make an earlier unsafe record appear safe.
                selectedTabId = selected?.takeIf { id -> tabs.any { it.id == id } && id in restorableIds }
                    ?: tabs.firstOrNull { it.id in restorableIds }?.id
                    ?: tabs.first().id
            )
        }.getOrNull()
    }

    private fun isSafeWebUrl(value: String): Boolean =
        BrowserNavigationPolicy.classify(value) == NavigationDecision.INTERNAL_WEB

    private fun encodeValue(value: String): String =
        java.util.Base64.getUrlEncoder().withoutPadding().encodeToString(value.toByteArray(Charsets.UTF_8))

    private fun decodeValue(value: String): String =
        String(java.util.Base64.getUrlDecoder().decode(value), Charsets.UTF_8)
}
