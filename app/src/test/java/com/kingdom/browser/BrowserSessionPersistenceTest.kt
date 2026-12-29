package com.kingdom.browser

import org.junit.Assert.*
import org.junit.Test

class BrowserSessionPersistenceTest {
    @Test fun roundTripsMultipleTabsAndSelection() {
        val first = BrowserTab(id = "one", url = "https://example.com/a?x=1", title = "Example | One")
        val second = BrowserTab(id = "two", url = "http://example.org", title = "Second")
        val encoded = BrowserSessionCodec.encode(BrowserSessionSnapshot(listOf(first, second), "two"))
        val restored = BrowserSessionCodec.decode(encoded)!!

        assertEquals(listOf(first, second), restored.tabs)
        assertEquals("two", restored.selectedTabId)
    }

    @Test fun roundTripsNewlinesUnicodeAndLongTitlesWithoutBreakingRecords() {
        val title = "বাংলা শিরোনাম\nSecond line | 🏰"
        val tabs = listOf(
            BrowserTab(id = "unicode", url = "https://example.com/path?q=a%7Cb", title = title),
            BrowserTab(id = "plain", url = null, title = "Blank")
        )
        val restored = BrowserSessionCodec.decode(
            BrowserSessionCodec.encode(BrowserSessionSnapshot(tabs, "unicode"))
        )!!

        assertEquals(tabs, restored.tabs)
        assertEquals("unicode", restored.selectedTabId)
    }

    @Test fun rejectsUnsafeAndMalformedUrlsButKeepsBlankTab() {
        val snapshot = BrowserSessionSnapshot(
            listOf(
                BrowserTab(id = "bad", url = "javascript:alert(1)", title = "Unsafe"),
                BrowserTab(id = "blank", url = null, title = "New tab")
            ),
            "bad"
        )
        val restored = BrowserSessionCodec.decode(BrowserSessionCodec.encode(snapshot))!!

        assertEquals(2, restored.tabs.size)
        assertNull(restored.tabs.first { it.id == "bad" }.url)
        assertEquals("blank", restored.selectedTabId)
    }

    @Test fun ignoresUnknownVersionAndCorruptPayload() {
        assertNull(BrowserSessionCodec.decode("OTHER_VERSION\nabc"))
        assertNull(BrowserSessionCodec.decode("KINGDOM_SESSION_1\n%%%"))
    }

    @Test fun rejectsOversizedSessionPayloadBeforeParsing() {
        assertNull(BrowserSessionCodec.decode("x".repeat(64 * 1024 + 1)))
    }

    @Test fun sessionCodecOnlyReceivesRegularBrowserTabs() {
        val regular = BrowserTab(id = "regular", url = "https://example.com", title = "Regular")
        val encoded = BrowserSessionCodec.encode(BrowserSessionSnapshot(listOf(regular), "regular"))
        val restored = BrowserSessionCodec.decode(encoded)!!

        assertEquals(listOf(regular), restored.tabs)
        assertEquals("regular", restored.selectedTabId)
    }

    @Test fun storeRestoresSelectedTabAndEnforcesLimit() {
        val tabs = listOf(
            BrowserTab(id = "a", url = "https://a.example", title = "A"),
            BrowserTab(id = "b", url = "https://b.example", title = "B")
        )
        val store = BrowserTabStore(maxTabs = 2, initialTabs = tabs, initialSelectedId = "b")
        assertEquals("b", store.selected.id)
        assertNull(store.create())
    }
    @Test fun rejectsInvalidPortsAndCredentialUrlsDuringRestore() {
        val tabs = listOf(
            BrowserTab(id = "port", url = "https://example.com:70000/", title = "Bad port"),
            BrowserTab(id = "empty-port", url = "https://example.com:/", title = "Empty port"),
            BrowserTab(id = "credentials", url = "https://user:pass@example.com/", title = "Credentials"),
            BrowserTab(id = "valid", url = "https://example.com/safe", title = "Valid")
        )
        val restored = BrowserSessionCodec.decode(
            BrowserSessionCodec.encode(BrowserSessionSnapshot(tabs, "port"))
        )!!

        assertNull(restored.tabs.first { it.id == "port" }.url)
        assertNull(restored.tabs.first { it.id == "empty-port" }.url)
        assertNull(restored.tabs.first { it.id == "credentials" }.url)
        assertEquals("https://example.com/safe", restored.tabs.first { it.id == "valid" }.url)
        assertEquals("valid", restored.selectedTabId)
    }

    @Test fun duplicateUnsafeRecordCannotBorrowSafetyFromLaterDuplicateId() {
        val duplicateUnsafe = BrowserTab(id = "duplicate", url = "javascript:alert(1)", title = "Unsafe first")
        val duplicateSafe = BrowserTab(id = "duplicate", url = "https://example.com/safe", title = "Safe duplicate")
        val blank = BrowserTab(id = "blank-fallback", url = null, title = "Blank")
        val restored = BrowserSessionCodec.decode(
            BrowserSessionCodec.encode(
                BrowserSessionSnapshot(listOf(duplicateUnsafe, duplicateSafe, blank), "duplicate")
            )
        )!!

        assertEquals(2, restored.tabs.size)
        assertNull(restored.tabs.first { it.id == "duplicate" }.url)
        assertEquals("blank-fallback", restored.selectedTabId)
    }

}
