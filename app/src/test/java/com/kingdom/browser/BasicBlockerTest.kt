package com.kingdom.browser

import org.junit.Assert.*
import org.junit.Test

class BasicBlockerTest {
    @Test fun blocksKnownAdDomainAndSubdomain() {
        val blocker = BasicBlocker()
        assertTrue(blocker.shouldBlock("https://pagead2.googlesyndication.com/pagead/js"))
        assertTrue(blocker.shouldBlock("https://doubleclick.net/ad"))
    }
    @Test fun doesNotBlockLookalikeDomain() {
        assertFalse(BasicBlocker().shouldBlock("https://notdoubleclick.net/ad"))
    }
    @Test fun canDisableBlocking() {
        val blocker = BasicBlocker()
        blocker.enabled = false
        assertFalse(blocker.shouldBlock("https://doubleclick.net/ad"))
    }
    @Test fun siteAllowlistBypassesMatchingDomainAndSubdomains() {
        val blocker = BasicBlocker()
        blocker.allowSite("example.com")
        assertFalse(blocker.shouldBlock("https://ads.example.com/slot"))
        assertTrue(blocker.shouldBlock("https://doubleclick.net/ad"))
    }
}
