package com.kingdom.browser

import java.net.URI

object UrlValidator {
    fun normalize(input: String): String? {
        val value = input.trim()
        if (value.isEmpty() || value.any { it.isWhitespace() }) return null
        val candidate = if (value.startsWith("https://", true) || value.startsWith("http://", true)) value else "https://$value"
        val uri = runCatching { URI(candidate).normalize() }.getOrNull() ?: return null
        val scheme = uri.scheme?.lowercase()
        val host = uri.host
        if (scheme !in setOf("http", "https") || host.isNullOrBlank()) return null
        if (uri.rawUserInfo != null || host.startsWith(".") || host.endsWith(".")) return null
        if (!host.contains('.') && host != "localhost") return null
        val normalized = uri.toASCIIString()
        return normalized.takeIf { BrowserNavigationPolicy.classify(it) == NavigationDecision.INTERNAL_WEB }
    }
}
