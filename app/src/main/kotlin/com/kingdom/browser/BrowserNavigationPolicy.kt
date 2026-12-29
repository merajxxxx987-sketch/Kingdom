package com.kingdom.browser

import java.net.IDN
import java.net.URI
import java.util.Locale

enum class NavigationDecision {
    INTERNAL_WEB,
    EXTERNAL_HANDLER,
    BLOCK
}

/**
 * Only ordinary HTTP(S) pages stay inside WebView. A tiny explicit allow-list
 * is used for user-clicked contact links; arbitrary app/file/data schemes are denied.
 */
object BrowserNavigationPolicy {
    fun isSafeDownloadUrl(rawUrl: String): Boolean =
        classify(rawUrl) == NavigationDecision.INTERNAL_WEB

    fun classify(rawUrl: String): NavigationDecision {
        if (rawUrl.isBlank() || rawUrl.length > 4096 || rawUrl.any { it.isWhitespace() || it.isISOControl() }) {
            return NavigationDecision.BLOCK
        }
        val uri = runCatching { URI(rawUrl) }.getOrNull()
            ?: return NavigationDecision.BLOCK
        if (uri.rawUserInfo != null) return NavigationDecision.BLOCK

        return when (uri.scheme?.lowercase(Locale.ROOT)) {
            "http", "https" -> if (hasValidWebAuthority(uri)) {
                NavigationDecision.INTERNAL_WEB
            } else {
                NavigationDecision.BLOCK
            }
            "tel", "mailto", "sms" -> {
                val target = uri.rawSchemeSpecificPart.orEmpty()
                val encodedLineBreak = Regex("(?i)%0[ad]").containsMatchIn(target)
                if (target.isNotBlank() && !target.contains('\n') && !target.contains('\r') && !encodedLineBreak) {
                    NavigationDecision.EXTERNAL_HANDLER
                } else {
                    NavigationDecision.BLOCK
                }
            }
            else -> NavigationDecision.BLOCK
        }
    }

    private fun hasValidWebAuthority(uri: URI): Boolean {
        val host = uri.host?.takeIf { it.isNotBlank() } ?: return false
        val authority = uri.rawAuthority ?: return false
        if (uri.port == 0 || uri.port !in -1..65535 || authority.endsWith(":")) return false

        // URI validates bracketed IPv6 syntax. Do not accept scoped literals here.
        if (host.startsWith("[") && host.endsWith("]")) {
            return host.length > 2 && ':' in host && '%' !in host
        }

        // Validate DNS names without performing a network lookup.
        val asciiHost = runCatching {
            IDN.toASCII(host, IDN.USE_STD3_ASCII_RULES)
        }.getOrNull() ?: return false
        if (asciiHost.isBlank() || asciiHost.length > 253) return false
        val normalized = asciiHost.removeSuffix(".")
        if (normalized.isBlank()) return false
        return normalized.split('.').all { label ->
            label.isNotBlank() && label.length <= 63 &&
                label.first() != '-' && label.last() != '-'
        }
    }
}
