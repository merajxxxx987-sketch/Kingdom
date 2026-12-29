package com.kingdom.browser

import java.net.URI
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

/**
 * Lightweight Adblock Plus-style network filter.
 * Supports domain anchors, wildcards, separator tokens, exceptions,
 * common resource types, third-party options and hosts-file entries.
 * It is not a complete EasyList engine: unsupported options/cosmetic rules
 * are ignored safely instead of being guessed.
 */
class BasicBlocker {
    private data class Rule(
        val source: String,
        val exception: Boolean,
        val regex: Regex,
        val hostSuffix: String?,
        val thirdParty: Boolean?,
        val resourceTypes: Set<String>,
        val excludedResourceTypes: Set<String>
    )

    private data class RuleIndex(
        val all: List<Rule>,
        val byHostSuffix: Map<String, List<Rule>>,
        val generic: List<Rule>
    )

    private val blocked = AtomicInteger(0)
    @Volatile private var index = RuleIndex(emptyList(), emptyMap(), emptyList())
    private val allowedSites = ConcurrentHashMap.newKeySet<String>()
    @Volatile var enabled: Boolean = true

    init {
        addRules(DEFAULT_RULES)
    }

    @Synchronized
    fun addRules(lines: Iterable<String>): Int {
        val updated = index.all.toMutableList()
        val known = updated.mapTo(HashSet()) { it.source }
        var added = 0
        for (line in lines) {
            if (updated.size >= MAX_RULES) break
            val parsed = parseRule(line) ?: continue
            if (known.add(parsed.source)) {
                updated.add(parsed)
                added++
            }
        }
        if (added > 0) index = buildIndex(updated)
        return added
    }

    fun addRule(line: String): Boolean = addRules(listOf(line)) > 0

    @Synchronized
    fun replaceCustomRules(lines: Iterable<String>) {
        val defaults = index.all.filter { it.source in DEFAULT_RULES }
        index = buildIndex(defaults)
        addRules(lines)
    }

    @Synchronized
    fun removeRule(line: String): Boolean {
        val normalized = line.trim()
        val snapshot = index
        if (snapshot.all.none { it.source == normalized }) return false
        index = buildIndex(snapshot.all.filterNot { it.source == normalized })
        return true
    }

    fun customRules(): List<String> = index.all.map { it.source }.filterNot { it in DEFAULT_RULES }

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

    fun shouldBlock(url: String): Boolean = shouldBlock(url, null, false, "")

    fun shouldBlock(
        url: String,
        firstPartyUrl: String?,
        isMainFrame: Boolean,
        acceptHeader: String
    ): Boolean {
        if (!enabled || isMainFrame) return false
        val uri = runCatching { URI(url) }.getOrNull() ?: return false
        val host = normalizeHost(uri.host ?: return false) ?: return false
        val firstHost = firstPartyUrl?.let { value ->
            runCatching { URI(value).host }.getOrNull()?.let(::normalizeHost)
        }
        if (isSiteAllowed(firstHost ?: host)) return false
        val thirdParty = firstHost == null || !isSameSite(host, firstHost)
        val resource = resourceType(acceptHeader, uri.path.orEmpty())
        val snapshot = index

        // Most subscription rules are domain-anchored. Only test rules indexed
        // for this host and its parent domains instead of scanning all 30k rules
        // for every image, script, font and media request.
        var blockedMatch = false
        for (rule in snapshot.generic) {
            if (matches(rule, url, thirdParty, resource)) {
                if (rule.exception) return false
                blockedMatch = true
            }
        }
        var suffixStart = 0
        while (suffixStart < host.length) {
            val candidates = snapshot.byHostSuffix[host.substring(suffixStart)]
            if (candidates != null) {
                for (rule in candidates) {
                    if (matches(rule, url, thirdParty, resource)) {
                        if (rule.exception) return false
                        blockedMatch = true
                    }
                }
            }
            val dot = host.indexOf('.', suffixStart)
            if (dot < 0) break
            suffixStart = dot + 1
        }
        if (blockedMatch) blocked.incrementAndGet()
        return blockedMatch
    }

    private fun matches(rule: Rule, url: String, thirdParty: Boolean, resource: String): Boolean {
        if (!rule.regex.containsMatchIn(url)) return false
        if (rule.thirdParty != null && rule.thirdParty != thirdParty) return false
        if (rule.resourceTypes.isNotEmpty() && resource !in rule.resourceTypes) return false
        return resource !in rule.excludedResourceTypes
    }

    private fun buildIndex(rules: List<Rule>): RuleIndex {
        val indexed = HashMap<String, MutableList<Rule>>()
        val generic = ArrayList<Rule>()
        for (rule in rules) {
            val suffix = rule.hostSuffix
            if (suffix == null) generic.add(rule)
            else indexed.getOrPut(suffix) { ArrayList() }.add(rule)
        }
        return RuleIndex(rules.toList(), indexed.mapValues { it.value.toList() }, generic.toList())
    }

    fun blockedCount(): Int = blocked.get()

    private fun parseRule(raw: String): Rule? {
        var line = raw.trim()
        if (line.isEmpty() || line.startsWith("!") || line.startsWith("[") ||
            line.startsWith("@@") && line.length < 4 || line.contains("##") ||
            line.contains("#@#") || line.contains("#?#") || line.contains("#$#") || line.startsWith("##+js")) return null

        // Hosts-file format: 0.0.0.0 ads.example or 127.0.0.1 ads.example
        val hostEntry = line.split(Regex("\\s+")).let { parts ->
            if (parts.size >= 2 && (parts[0] == "0.0.0.0" || parts[0] == "127.0.0.1")) parts[1] else null
        }
        if (hostEntry != null) line = "||$hostEntry^"

        val exception = line.startsWith("@@")
        if (exception) line = line.removePrefix("@@")
        val optionParts = line.split('$', limit = 2)
        val pattern = optionParts[0].trim()
        if (pattern.isBlank() || pattern.length > 2000 || pattern.startsWith("/") || pattern.contains("##")) return null

        var thirdParty: Boolean? = null
        val types = linkedSetOf<String>()
        val excludedTypes = linkedSetOf<String>()
        if (optionParts.size == 2) {
            val options = optionParts[1].split(',')
            for (rawOption in options) {
                val option = rawOption.trim().lowercase()
                when (option) {
                    "third-party" -> thirdParty = true
                    "~third-party" -> thirdParty = false
                    "script", "image", "stylesheet", "subdocument", "xmlhttprequest",
                    "font", "media", "other" -> types.add(option)
                    "~script", "~image", "~stylesheet", "~subdocument", "~xmlhttprequest",
                    "~font", "~media", "~other" -> excludedTypes.add(option.removePrefix("~"))
                    "document", "popup", "important", "match-case" -> return null
                    else -> return null
                }
            }
        }

        val regex = compilePattern(pattern) ?: return null
        val hostSuffix = extractHostSuffix(pattern)
        return Rule(raw.trim(), exception, regex, hostSuffix, thirdParty, types, excludedTypes)
    }

    private fun extractHostSuffix(pattern: String): String? {
        if (!pattern.startsWith("||")) return null
        val host = pattern.substring(2).takeWhile { it !in "^/*|$" }.lowercase().trimEnd('.')
        if (host.isBlank() || host.any { !(it.isLetterOrDigit() || it == '.' || it == '-') }) return null
        if (host.startsWith(".") || host.endsWith(".") || ".." in host) return null
        return host
    }

    private fun compilePattern(pattern: String): Regex? = runCatching {
        val out = StringBuilder()
        var index = 0
        if (pattern.startsWith("||")) {
            out.append("^(?:https?:)?//(?:[^/]*\\.)?")
            index = 2
        } else if (pattern.startsWith("|")) {
            out.append("^")
            index = 1
        }
        while (index < pattern.length) {
            when (val char = pattern[index]) {
                '*' -> out.append(".*")
                '^' -> out.append("(?:[^A-Za-z0-9_.%-]|$)")
                '|' -> out.append("$")
                else -> {
                    if (char in ".?+()[]{}\\\\") out.append('\\')
                    out.append(char)
                }
            }
            index++
        }
        Regex(out.toString(), RegexOption.IGNORE_CASE)
    }.getOrNull()

    private fun normalizeHost(host: String): String? =
        host.trim().lowercase().trimEnd('.').takeIf {
            it.isNotBlank() && it.length <= 253 && !it.contains('/') && !it.contains(':')
        }

    private fun isSameSite(host: String, firstParty: String): Boolean {
        val a = normalizeHost(host) ?: return false
        val b = normalizeHost(firstParty) ?: return false
        return a == b || a.endsWith(".$b") || b.endsWith(".$a")
    }

    private fun resourceType(accept: String, path: String): String {
        val value = accept.lowercase()
        val lowerPath = path.lowercase()
        return when {
            "image/" in value || lowerPath.endsWithAny(".png", ".jpg", ".jpeg", ".gif", ".webp", ".svg", ".ico") -> "image"
            "text/css" in value -> "stylesheet"
            "javascript" in value || "ecmascript" in value -> "script"
            "font/" in value || "application/font" in value || lowerPath.endsWithAny(".woff", ".woff2", ".ttf", ".otf") -> "font"
            "audio/" in value || "video/" in value || lowerPath.endsWithAny(".mp4", ".webm", ".mp3", ".m4a") -> "media"
            "text/html" in value -> "subdocument"
            "application/json" in value || "xmlhttprequest" in value -> "xmlhttprequest"
            else -> "other"
        }
    }

    private fun String.endsWithAny(vararg suffixes: String): Boolean = suffixes.any { endsWith(it) }

    companion object {
        private const val MAX_RULES = 30_000
        private val DEFAULT_RULES = listOf(
            "||doubleclick.net^",
            "||googlesyndication.com^",
            "||googleadservices.com^",
            "||adservice.google.com^",
            "||adnxs.com^",
            "||taboola.com^",
            "||outbrain.com^"
        )
    }
}
