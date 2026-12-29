package com.kingdom.browser

import org.junit.Assert.assertEquals
import org.junit.Test

class BrowserConnectionSecurityTest {
    @Test fun identifiesValidHttpsAndHttpPages() {
        assertEquals(ConnectionSecurity.SECURE, BrowserConnectionSecurity.classify("https://example.com"))
        assertEquals(ConnectionSecurity.INSECURE, BrowserConnectionSecurity.classify("http://example.com"))
    }

    @Test fun certificateFailureOverridesHttpsBadge() {
        assertEquals(
            ConnectionSecurity.CERTIFICATE_ERROR,
            BrowserConnectionSecurity.classify("https://example.com", certificateError = true)
        )
    }

    @Test fun unknownAndInvalidUrlsNeverShowSecureBadge() {
        assertEquals(ConnectionSecurity.UNKNOWN, BrowserConnectionSecurity.classify(null))
        assertEquals(ConnectionSecurity.UNKNOWN, BrowserConnectionSecurity.classify("about:blank"))
        assertEquals(ConnectionSecurity.UNKNOWN, BrowserConnectionSecurity.classify("https:///missing-host"))
        assertEquals(ConnectionSecurity.UNKNOWN, BrowserConnectionSecurity.classify("javascript:alert(1)"))
    }
}
