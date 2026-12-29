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

    @Test fun parsesHostsFileAndWildcardRules() {
        val blocker = BasicBlocker()
        assertTrue(blocker.addRule("0.0.0.0 tracker.sample.test"))
        assertTrue(blocker.shouldBlock("https://tracker.sample.test/pixel"))
        assertTrue(blocker.addRule("||cdn.sample.test/banner*"))
        assertTrue(blocker.shouldBlock("https://cdn.sample.test/banner-728x90.js"))
    }

    @Test fun exceptionRuleOverridesBlockRule() {
        val blocker = BasicBlocker()
        blocker.addRules(listOf("||ads.sample.test^", "@@||ads.sample.test/allowed^"))
        assertFalse(blocker.shouldBlock("https://ads.sample.test/allowed"))
        assertTrue(blocker.shouldBlock("https://ads.sample.test/slot"))
    }

    @Test fun thirdPartyAndResourceTypeOptionsAreApplied() {
        val blocker = BasicBlocker()
        blocker.addRule("||tracker.sample.test^\$third-party,script")
        assertTrue(blocker.shouldBlock("https://tracker.sample.test/t.js", "https://news.example.org/", false, "application/javascript"))
        assertFalse(blocker.shouldBlock("https://tracker.sample.test/t.js", "https://tracker.sample.test/", false, "application/javascript"))
        assertFalse(blocker.shouldBlock("https://tracker.sample.test/pixel", "https://news.example.org/", false, "image/png"))
    }

    @Test fun neverBlocksMainFrameAndSupportsSameSiteException() {
        val blocker = BasicBlocker()
        blocker.addRule("||cdn.sample.test^\$third-party")
        assertFalse(blocker.shouldBlock("https://cdn.sample.test/script.js", "https://example.org", true, "application/javascript"))
        assertFalse(blocker.shouldBlock("https://cdn.sample.test/script.js", "https://sub.cdn.sample.test", false, "application/javascript"))
    }

    @Test fun replacingSubscriptionRulesKeepsDefaultsAndDropsOldCustomRules() {
        val blocker = BasicBlocker()
        blocker.addRule("||old.sample.test^")
        blocker.replaceCustomRules(listOf("||new.sample.test^"))
        assertTrue(blocker.shouldBlock("https://doubleclick.net/ad"))
        assertFalse(blocker.shouldBlock("https://old.sample.test/ad"))
        assertTrue(blocker.shouldBlock("https://new.sample.test/ad"))
    }

    @Test fun unsupportedCosmeticAndOptionsAreIgnored() {
        val blocker = BasicBlocker()
        assertFalse(blocker.addRule("example.com##.ad-banner"))
        assertFalse(blocker.addRule("example.com#@#.ad-banner"))
        assertFalse(blocker.addRule("||example.com^\$domain=example.org"))
    }

    @Test fun supportsNegatedResourceTypeOptions() {
        val blocker = BasicBlocker()
        assertTrue(blocker.addRule("||tracker.sample.test^\$~image"))
        assertTrue(blocker.shouldBlock(
            "https://tracker.sample.test/pixel", "https://news.example.org/", false, "application/javascript"
        ))
        assertFalse(blocker.shouldBlock(
            "https://tracker.sample.test/pixel.png", "https://news.example.org/", false, "image/png"
        ))
        assertTrue(blocker.addRule("||tracker.sample.test/only-image^\$image,~third-party"))
        assertTrue(blocker.shouldBlock(
            "https://tracker.sample.test/only-image", "https://tracker.sample.test/", false, "image/png"
        ))
        assertFalse(blocker.shouldBlock(
            "https://tracker.sample.test/only-image", "https://news.example.org/", false, "image/png"
        ))
    }

    @Test fun hostIndexedRulesStillMatchSubdomainsAndPathSuffixes() {
        val blocker = BasicBlocker()
        blocker.addRules(listOf(
            "||ads.indexed.test^",
            "||cdn.indexed.test/player/ad*",
            "||indexed.test^\$third-party,script"
        ))
        assertTrue(blocker.shouldBlock("https://a.b.ads.indexed.test/banner"))
        assertTrue(blocker.shouldBlock("https://cdn.indexed.test/player/ad-slot.js"))
        assertTrue(blocker.shouldBlock(
            "https://indexed.test/tracker.js", "https://publisher.example/", false, "application/javascript"
        ))
        assertFalse(blocker.shouldBlock("https://notindexed.test/tracker.js"))
    }

    @Test fun genericWildcardRulesRemainActiveAlongsideIndexedRules() {
        val blocker = BasicBlocker()
        assertTrue(blocker.addRule("*/sponsored-widget/*"))
        assertTrue(blocker.shouldBlock("https://content.example.org/sponsored-widget/1"))
        assertFalse(blocker.shouldBlock("https://content.example.org/article/1"))
    }

    @Test fun removeRuleRebuildsIndexWithoutAffectingOtherRules() {
        val blocker = BasicBlocker()
        blocker.addRules(listOf("||remove-me.test^", "||keep-me.test^"))
        assertTrue(blocker.removeRule("||remove-me.test^"))
        assertFalse(blocker.shouldBlock("https://remove-me.test/ad"))
        assertTrue(blocker.shouldBlock("https://keep-me.test/ad"))
    }
}
