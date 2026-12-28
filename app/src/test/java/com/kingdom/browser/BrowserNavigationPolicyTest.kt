package com.kingdom.browser

import org.junit.Assert.assertEquals
import org.junit.Test

class BrowserNavigationPolicyTest {
    @Test fun keepsOnlyValidHttpAndHttpsPagesInsideWebView() {
        assertEquals(NavigationDecision.INTERNAL_WEB, BrowserNavigationPolicy.classify("https://example.com/path"))
        assertEquals(NavigationDecision.INTERNAL_WEB, BrowserNavigationPolicy.classify("http://example.org"))
        assertEquals(NavigationDecision.INTERNAL_WEB, BrowserNavigationPolicy.classify("https://example.com:443/path"))
        assertEquals(NavigationDecision.INTERNAL_WEB, BrowserNavigationPolicy.classify("https://[2001:db8::1]/path"))
        assertEquals(NavigationDecision.BLOCK, BrowserNavigationPolicy.classify("https:///missing-host"))
        assertEquals(NavigationDecision.BLOCK, BrowserNavigationPolicy.classify("https://user:pass@example.com"))
    }

    @Test fun rejectsInvalidPortsAndAmbiguousAuthorities() {
        assertEquals(NavigationDecision.BLOCK, BrowserNavigationPolicy.classify("https://example.com:99999/"))
        assertEquals(NavigationDecision.BLOCK, BrowserNavigationPolicy.classify("https://example.com:/"))
        assertEquals(NavigationDecision.BLOCK, BrowserNavigationPolicy.classify("https://example.com:0/"))
        assertEquals(NavigationDecision.BLOCK, BrowserNavigationPolicy.classify("https://-bad.example/"))
        assertEquals(NavigationDecision.BLOCK, BrowserNavigationPolicy.classify("https://bad..example/"))
        assertEquals(NavigationDecision.BLOCK, BrowserNavigationPolicy.classify("https://[2001:db8::1%25eth0]/"))
    }

    @Test fun allowsOnlyExplicitContactSchemesForExternalHandlers() {
        assertEquals(NavigationDecision.EXTERNAL_HANDLER, BrowserNavigationPolicy.classify("tel:+880123456789"))
        assertEquals(NavigationDecision.EXTERNAL_HANDLER, BrowserNavigationPolicy.classify("mailto:help@example.com"))
        assertEquals(NavigationDecision.EXTERNAL_HANDLER, BrowserNavigationPolicy.classify("sms:+880123456789"))
        assertEquals(NavigationDecision.BLOCK, BrowserNavigationPolicy.classify("intent://example"))
        assertEquals(NavigationDecision.BLOCK, BrowserNavigationPolicy.classify("javascript:alert(1)"))
        assertEquals(NavigationDecision.BLOCK, BrowserNavigationPolicy.classify("file:///sdcard/test"))
        assertEquals(NavigationDecision.BLOCK, BrowserNavigationPolicy.classify("data:text/html,hello"))
    }

    @Test fun downloadsAcceptOnlyCredentialFreeHttpAndHttpsUrls() {
        assertEquals(true, BrowserNavigationPolicy.isSafeDownloadUrl("https://cdn.example/file.mp4"))
        assertEquals(true, BrowserNavigationPolicy.isSafeDownloadUrl("http://cdn.example/file.mp4"))
        assertEquals(false, BrowserNavigationPolicy.isSafeDownloadUrl("ftp://cdn.example/file.mp4"))
        assertEquals(false, BrowserNavigationPolicy.isSafeDownloadUrl("https://user:pass@cdn.example/file.mp4"))
        assertEquals(false, BrowserNavigationPolicy.isSafeDownloadUrl("https://cdn.example:70000/file.mp4"))
        assertEquals(false, BrowserNavigationPolicy.isSafeDownloadUrl("javascript:alert(1)"))
    }

    @Test fun rejectsEmptyWhitespaceOversizedAndMalformedTargets() {
        assertEquals(NavigationDecision.BLOCK, BrowserNavigationPolicy.classify(""))
        assertEquals(NavigationDecision.BLOCK, BrowserNavigationPolicy.classify("not a url"))
        assertEquals(NavigationDecision.BLOCK, BrowserNavigationPolicy.classify("https://example.com/has space"))
        assertEquals(NavigationDecision.BLOCK, BrowserNavigationPolicy.classify("tel:"))
        assertEquals(NavigationDecision.BLOCK, BrowserNavigationPolicy.classify("mailto:help@example.com%0d%0aBcc:evil@example.com"))
        assertEquals(NavigationDecision.BLOCK, BrowserNavigationPolicy.classify("x".repeat(4097)))
    }
}
