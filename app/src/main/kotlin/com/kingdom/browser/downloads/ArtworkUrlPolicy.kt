package com.kingdom.browser.downloads

import java.net.InetAddress
import java.net.URI

/** Rejects non-HTTPS and local/private artwork destinations, including redirects. */
internal object ArtworkUrlPolicy {
    fun normalize(value: String?): String? {
        if (value.isNullOrBlank() || value.length > 2_048) return null
        return runCatching {
            val uri = URI(value).normalize()
            val host = uri.host?.removePrefix("[")?.removeSuffix("]")?.lowercase() ?: return null
            if (uri.scheme?.lowercase() != "https" || uri.userInfo != null ||
                uri.port !in -1..65535 || host.isBlank() || isLocalName(host) || isNonPublicIp(host)
            ) return null
            uri.toASCIIString()
        }.getOrNull()
    }

    private fun isLocalName(host: String): Boolean =
        host == "localhost" || host.endsWith(".localhost") ||
            host.endsWith(".local") || host.endsWith(".internal")

    private fun isNonPublicIp(host: String): Boolean {
        val looksLikeIp = ':' in host || host.matches(Regex("[0-9.]+"))
        if (!looksLikeIp) return false
        val address = runCatching { InetAddress.getByName(host) }.getOrNull() ?: return true
        if (address.isAnyLocalAddress || address.isLoopbackAddress ||
            address.isLinkLocalAddress || address.isSiteLocalAddress || address.isMulticastAddress
        ) return true
        val bytes = address.address
        if (bytes.size == 4) {
            val a = bytes[0].toInt() and 255
            val b = bytes[1].toInt() and 255
            return a == 0 || a == 10 || a == 127 || a >= 224 ||
                (a == 100 && b in 64..127) ||
                (a == 169 && b == 254) ||
                (a == 172 && b in 16..31) ||
                (a == 192 && b == 168) ||
                (a == 192 && b == 0) ||
                (a == 192 && b == 2) ||
                (a == 198 && b in 18..19) ||
                (a == 198 && b == 51) ||
                (a == 203 && b == 0)
        }
        if (bytes.size == 16) {
            val first = bytes[0].toInt() and 255
            val second = bytes[1].toInt() and 255
            return (first and 0xfe) == 0xfc || (first == 0x20 && second == 0x01 &&
                (bytes[2].toInt() and 255) == 0x0d && (bytes[3].toInt() and 255) == 0xb8)
        }
        return true
    }
}
