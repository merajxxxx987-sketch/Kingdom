package com.kingdom.browser

import org.junit.Assert.*
import org.junit.Test

class BrowserSessionCodecTest {
    @Test fun roundTripsSelectedTabAndUnicodeMetadata() {
        val first = BrowserTab(id = "first", url = "https://example.com/watch", title = "Episode 1")
        val second = BrowserTab(id = "দ্বিতীয়|tab", url = "https://example.org/বাংলা?q=a%7Cb", title = "বাংলা | Episode")
        val snapshot = BrowserSessionSnapshot(listOf(first, second), second.id)

        val restored = BrowserSessionCodec.decode(BrowserSessionCodec.encode(snapshot))

        assertNotNull(restored)
        assertEquals(snapshot, restored)
    }

    @Test fun restoresOnlyHttpAndHttpsUrls() {
        val tabs = listOf(
            BrowserTab(id = "safe", url = "https://example.com", title = "Safe"),
            BrowserTab(id = "javascript", url = "javascript:alert(1)", title = "Unsafe"),
            BrowserTab(id = "file", url = "file:///sdcard/private.txt", title = "File"),
            BrowserTab(id = "credentials", url = "https://user:pass@example.com", title = "Credentials")
        )

        val restored = BrowserSessionCodec.decode(
            BrowserSessionCodec.encode(BrowserSessionSnapshot(tabs, "safe"))
        )!!

        assertEquals("https://example.com", restored.tabs.first { it.id == "safe" }.url)
        assertNull(restored.tabs.first { it.id == "javascript" }.url)
        assertNull(restored.tabs.first { it.id == "file" }.url)
        assertNull(restored.tabs.first { it.id == "credentials" }.url)
        assertEquals("safe", restored.selectedTabId)
    }

    @Test fun unsafeSelectedTabFallsBackToFirstRestorableTab() {
        val safe = BrowserTab(id = "safe", url = "https://example.com", title = "Safe")
        val unsafe = BrowserTab(id = "unsafe", url = "javascript:alert(1)", title = "Unsafe")

        val restored = BrowserSessionCodec.decode(
            BrowserSessionCodec.encode(BrowserSessionSnapshot(listOf(unsafe, safe), "unsafe"))
        )!!

        assertEquals("safe", restored.selectedTabId)
        assertNull(restored.tabs.first { it.id == "unsafe" }.url)
    }

    @Test fun duplicateUnsafeRecordCannotMakeSelectedDuplicateRestorable() {
        val unsafe = BrowserTab(id = "same", url = "javascript:alert(1)", title = "Unsafe")
        val safeDuplicate = BrowserTab(id = "same", url = "https://example.com", title = "Safe duplicate")
        val other = BrowserTab(id = "other", url = "https://other.example", title = "Other")

        val restored = BrowserSessionCodec.decode(
            BrowserSessionCodec.encode(BrowserSessionSnapshot(listOf(unsafe, safeDuplicate, other), "same"))
        )!!

        assertEquals("same", restored.tabs.first().id)
        assertNull(restored.tabs.first().url)
        assertEquals("other", restored.selectedTabId)
    }

    @Test fun limitsRestoredTabsToEightAndKeepsSelectionWhenWithinLimit() {
        val tabs = (1..10).map { index ->
            BrowserTab(id = "tab-$index", url = "https://example.com/$index", title = "Tab $index")
        }

        val restored = BrowserSessionCodec.decode(
            BrowserSessionCodec.encode(BrowserSessionSnapshot(tabs, "tab-8"))
        )!!

        assertEquals(8, restored.tabs.size)
        assertEquals("tab-8", restored.selectedTabId)
        assertFalse(restored.tabs.any { it.id == "tab-9" || it.id == "tab-10" })
    }

    @Test fun invalidOrOversizedSessionIsRejected() {
        assertNull(BrowserSessionCodec.decode(null))
        assertNull(BrowserSessionCodec.decode(""))
        assertNull(BrowserSessionCodec.decode("NOT_A_KINGDOM_SESSION"))
        assertNull(BrowserSessionCodec.decode("x".repeat(64 * 1024 + 1)))
    }

    @Test fun malformedRecordDoesNotRestoreAsAValidTab() {
        val malformed = "KINGDOM_SESSION_1\n\nnot-base64|also-not-base64|bad"
        assertNull(BrowserSessionCodec.decode(malformed))
    }

    @Test fun missingOrUnknownSelectionFallsBackToFirstSafeTab() {
        val first = BrowserTab(id = "first", url = "https://first.example", title = "First")
        val second = BrowserTab(id = "second", url = "https://second.example", title = "Second")

        val restored = BrowserSessionCodec.decode(
            BrowserSessionCodec.encode(BrowserSessionSnapshot(listOf(first, second), "missing"))
        )!!

        assertEquals("first", restored.selectedTabId)
    }
}
