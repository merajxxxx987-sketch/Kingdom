package com.kingdom.browser

import java.net.URI
import java.util.concurrent.atomic.AtomicInteger

/**
 * Early MVP domain blocker. This is deliberately not advertised as a full
 * EasyList-compatible engine. Rules are exact domains plus subdomains.
 */
class BasicBlocker {
    private val blocked = AtomicInteger(0)
    private val domains = setOf(
        "doubleclick.net",
        "googlesyndication.com",
        "googleadservices.com",
        "adservice.google.com",
        "adnxs.com",
        "taboola.com",
        "outbrain.com"
    )
    @Volatile var enabled: Boolean = true
    private val allowedSites = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()

    fun allowSite(host: String) {
        normalizeHost(host)?.let { allowedSites.add(it) }
    }

    fun disallowSite(host: String) {
        normalizeHost(host)?.let { allowedSites.remove(it) }
    }

    fun isSiteAllowed(host: String): Boolean =
        normalizeHost(host)?.let { candidate ->
            allowedSites.any { candidate == it || candidate.endsWith(".$it") }
        } ?: false

    fun shouldBlock(url: String): Boolean {
        if (!enabled) return false
        val host = runCatching { URI(url).host?.lowercase() }.getOrNull() ?: return false
        if (isSiteAllowed(host)) return false
        val match = domains.any { host == it || host.endsWith(".$it") }
        if (match) blocked.incrementAndGet()
        return match
    }

    fun blockedCount(): Int = blocked.get()

    private fun normalizeHost(host: String): String? =
        host.trim().lowercase().takeIf { it.isNotBlank() && !it.contains("/") && !it.contains(":") }
}
