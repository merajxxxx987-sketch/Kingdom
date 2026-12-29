package com.kingdom.browser

enum class ConnectionSecurity {
    SECURE,
    INSECURE,
    CERTIFICATE_ERROR,
    UNKNOWN
}

/** Connection badge state. HTTPS is only shown as secure when no certificate error was reported. */
object BrowserConnectionSecurity {
    fun classify(url: String?, certificateError: Boolean = false): ConnectionSecurity {
        if (certificateError) return ConnectionSecurity.CERTIFICATE_ERROR
        if (url.isNullOrBlank() || BrowserNavigationPolicy.classify(url) != NavigationDecision.INTERNAL_WEB) {
            return ConnectionSecurity.UNKNOWN
        }
        return when (runCatching { java.net.URI(url).scheme?.lowercase(java.util.Locale.ROOT) }.getOrNull()) {
            "https" -> ConnectionSecurity.SECURE
            "http" -> ConnectionSecurity.INSECURE
            else -> ConnectionSecurity.UNKNOWN
        }
    }
}
