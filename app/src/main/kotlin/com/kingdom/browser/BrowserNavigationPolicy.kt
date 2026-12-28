package com.kingdom.browser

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
        if (rawUrl.isBlank() || rawUrl.length > 4096) return NavigationDecision.BLOCK
        val uri = runCatching { URI(rawUrl) }.getOrNull()
            ?: return NavigationDecision.BLOCK
        if (uri.rawUserInfo != null) return NavigationDecision.BLOCK

        return when (uri.scheme?.lowercase(Locale.ROOT)) {
            "http", "https" -> if (!uri.host.isNullOrBlank()) {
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
}
