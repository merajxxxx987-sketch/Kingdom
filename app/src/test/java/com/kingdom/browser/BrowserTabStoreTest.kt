package com.kingdom.browser

import org.junit.Assert.*
import org.junit.Test

class BrowserTabStoreTest {
    @Test fun createsAndSelectsTabs() {
        val store = BrowserTabStore()
        val second = store.create()!!
        assertEquals(second.id, store.selected.id)
        assertEquals(2, store.tabs.size)
    }

    @Test fun enforcesMaximumTabCount() {
        val store = BrowserTabStore(maxTabs = 2)
        assertNotNull(store.create())
        assertNull(store.create())
    }

    @Test fun closingSelectedTabSelectsAnother() {
        val store = BrowserTabStore()
        val first = store.selected
        val second = store.create()!!
        store.close(second.id)
        assertEquals(first.id, store.selected.id)
    }

    @Test fun closingLastTabCreatesReplacement() {
        val store = BrowserTabStore()
        val old = store.selected
        val replacement = store.close(old.id)!!
        assertNotEquals(old.id, replacement.id)
        assertEquals(1, store.tabs.size)
    }

    @Test fun snapshotPreservesRegularTabsAndSelectedTab() {
        val store = BrowserTabStore()
        val first = store.selected
        val second = store.create()!!
        val snapshot = store.snapshot()
        assertEquals(listOf(first, second), snapshot.tabs)
        assertEquals(second.id, snapshot.selectedTabId)
    }

    @Test fun restoreDeduplicatesTabs() {
        val regular = BrowserTab(id = "regular")
        val duplicate = BrowserTab(id = "regular", title = "Duplicate")
        val store = BrowserTabStore(initialTabs = listOf(regular, duplicate))
        assertEquals(listOf(regular), store.tabs)
    }

    @Test fun rejectsZeroTabCapacity() {
        assertThrows(IllegalArgumentException::class.java) { BrowserTabStore(maxTabs = 0) }
    }

    @Test fun updatePersistsOnlySafeBoundedPageMetadata() {
        val store = BrowserTabStore()
        val id = store.selected.id
        store.update(id, "javascript:alert(1)", "Unsafe page")
        assertNull(store.selected.url)
        assertEquals("Unsafe page", store.selected.title)

        val longTitle = "x".repeat(BrowserSessionCodec.MAX_TITLE_LENGTH + 100)
        store.update(id, "https://example.com", longTitle)
        assertEquals("https://example.com", store.selected.url)
        assertEquals(BrowserSessionCodec.MAX_TITLE_LENGTH, store.selected.title.length)

        store.update(id, "https://example.com/" + "x".repeat(BrowserSessionCodec.MAX_URL_LENGTH), "Long URL")
        assertNull(store.selected.url)
    }
}
