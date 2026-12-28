package com.kingdom.browser.backup

import org.json.JSONArray
import org.json.JSONObject
import java.net.URI

/** Versioned, bounded export of non-secret browser preferences. */
data class BrowserBackup(
    val savedSites: List<String>,
    val lightTheme: Boolean,
    val blockerEnabled: Boolean,
    val customRules: List<String>,
    val allowedSites: List<String>
)

object BrowserBackupCodec {
    const val CURRENT_VERSION = 1
    const val MAX_BYTES = 1_048_576
    private const val MAX_SITES = 256
    private const val MAX_RULES = 5_000
    private const val MAX_ALLOWED_SITES = 256
    private const val MAX_URL_LENGTH = 4_096
    private const val MAX_RULE_LENGTH = 2_048
    private const val MAX_HOST_LENGTH = 253

    fun encode(backup: BrowserBackup): String {
        validate(backup)
        return JSONObject()
            .put("format", "kingdom-browser-backup")
            .put("version", CURRENT_VERSION)
            .put("savedSites", JSONArray(backup.savedSites))
            .put("lightTheme", backup.lightTheme)
            .put("blockerEnabled", backup.blockerEnabled)
            .put("customRules", JSONArray(backup.customRules))
            .put("allowedSites", JSONArray(backup.allowedSites))
            .toString()
            .also { require(it.toByteArray(Charsets.UTF_8).size <= MAX_BYTES) { "Backup is too large" } }
    }

    fun decode(json: String): BrowserBackup {
        require(json.toByteArray(Charsets.UTF_8).size <= MAX_BYTES) { "Backup is too large" }
        val root = try {
            JSONObject(json)
        } catch (error: Exception) {
            throw IllegalArgumentException("Backup file is not valid JSON", error)
        }
        require(root.optString("format") == "kingdom-browser-backup") { "Not a Kingdom backup" }
        val version = root.opt("version")
        require(version is Number && version.toDouble() == CURRENT_VERSION.toDouble()) {
            "Unsupported backup version"
        }
        val backup = try {
            BrowserBackup(
                savedSites = root.getJSONArray("savedSites").toStringList(MAX_SITES),
                lightTheme = root.getBoolean("lightTheme"),
                blockerEnabled = root.getBoolean("blockerEnabled"),
                customRules = root.getJSONArray("customRules").toStringList(MAX_RULES),
                allowedSites = root.getJSONArray("allowedSites").toStringList(MAX_ALLOWED_SITES)
            )
        } catch (error: IllegalArgumentException) {
            throw error
        } catch (error: Exception) {
            throw IllegalArgumentException("Backup file is missing valid required fields", error)
        }
        validate(backup)
        return backup
    }

    private fun JSONArray.toStringList(max: Int): List<String> {
        require(length() <= max) { "Too many entries" }
        return List(length()) { index ->
            require(get(index) is String) { "Invalid entry" }
            getString(index)
        }
    }

    private fun validate(backup: BrowserBackup) {
        require(backup.savedSites.size <= MAX_SITES) { "Too many bookmarks" }
        require(backup.customRules.size <= MAX_RULES) { "Too many filter rules" }
        require(backup.allowedSites.size <= MAX_ALLOWED_SITES) { "Too many allowed sites" }
        require(backup.savedSites.all(::isSafeWebUrl)) { "Backup contains an invalid bookmark URL" }
        require(backup.customRules.all {
            it.isNotBlank() && it.length <= MAX_RULE_LENGTH && !it.contains('\u0000')
        }) { "Backup contains an invalid filter rule" }
        require(backup.allowedSites.all(::isSafeHost)) { "Backup contains an invalid allowed-site host" }
    }

    private fun isSafeWebUrl(value: String): Boolean = runCatching {
        if (value.isBlank() || value.length > MAX_URL_LENGTH ||
            value.any { it.isWhitespace() || it.isISOControl() }
        ) return false
        val uri = URI(value)
        val scheme = uri.scheme?.lowercase()
        scheme in setOf("http", "https") &&
            uri.rawUserInfo == null &&
            !uri.host.isNullOrBlank() &&
            uri.port in -1..65535 &&
            uri.port != 0
    }.getOrDefault(false)

    private fun isSafeHost(value: String): Boolean = runCatching {
        if (value.isBlank() || value.length > MAX_HOST_LENGTH || value != value.trim() ||
            value.endsWith(".")
        ) return false
        val host = value.lowercase()
        host.isNotBlank() && !host.contains('/') && !host.contains(':') &&
            !host.contains('@') && !host.any { it.isWhitespace() || it.isISOControl() } &&
            URI("https://$host").host.equals(host, ignoreCase = true)
    }.getOrDefault(false)
}
