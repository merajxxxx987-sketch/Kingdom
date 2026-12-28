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
}
