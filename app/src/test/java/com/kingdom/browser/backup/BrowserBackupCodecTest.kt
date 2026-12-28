package com.kingdom.browser.backup

import org.junit.Assert.*
import org.junit.Test

class BrowserBackupCodecTest {
    private val sample = BrowserBackup(
        savedSites = listOf("https://example.com/", "http://news.example.org"),
        lightTheme = true,
        blockerEnabled = false,
        customRules = listOf("||ads.example.com^", "@@||trusted.example.com^"),
        allowedSites = listOf("trusted.example.com")
    )

    @Test fun roundTripsAllSupportedFields() {
        assertEquals(sample, BrowserBackupCodec.decode(BrowserBackupCodec.encode(sample)))
    }

    @Test fun rejectsWrongFormatAndUnsupportedVersion() {
        val valid = BrowserBackupCodec.encode(sample)
        assertThrows(IllegalArgumentException::class.java) {
            BrowserBackupCodec.decode(valid.replace("kingdom-browser-backup", "other"))
        }
        assertThrows(IllegalArgumentException::class.java) {
            BrowserBackupCodec.decode(valid.replace("\"version\":1", "\"version\":99"))
        }
    }

    @Test fun rejectsCredentialAndNonWebBookmarks() {
        val invalid = sample.copy(savedSites = listOf("https://user:pass@example.com"))
        assertThrows(IllegalArgumentException::class.java) { BrowserBackupCodec.encode(invalid) }
        assertThrows(IllegalArgumentException::class.java) {
            BrowserBackupCodec.encode(sample.copy(savedSites = listOf("javascript:alert(1)")))
        }
    }

    @Test fun rejectsMalformedAllowedHostsAndOversizedCollections() {
        assertThrows(IllegalArgumentException::class.java) {
            BrowserBackupCodec.encode(sample.copy(allowedSites = listOf("https://evil.example/path")))
        }
        assertThrows(IllegalArgumentException::class.java) {
            BrowserBackupCodec.encode(sample.copy(savedSites = List(257) { "https://example.com/$it" }))
        }
    }

    @Test fun rejectsOversizedInput() {
        assertThrows(IllegalArgumentException::class.java) {
            BrowserBackupCodec.decode(" ".repeat(BrowserBackupCodec.MAX_BYTES + 1))
        }
    }
}
