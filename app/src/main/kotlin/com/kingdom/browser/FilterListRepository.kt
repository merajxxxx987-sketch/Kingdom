package com.kingdom.browser

import android.content.Context
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

data class FilterUpdateResult(
    val downloadedLists: Int,
    val acceptedRules: Int,
    val totalBytes: Long
)

/**
 * Downloads public filter subscriptions over HTTPS into app-private storage.
 * Lists are bounded in size and cached for offline startup. Unsupported rules
 * are safely ignored by BasicBlocker rather than interpreted approximately.
 */
class FilterListRepository(context: Context) {
    private val directory = File(context.filesDir, "filter_lists").apply { mkdirs() }
    private val sources = listOf(
        "easylist" to "https://easylist.to/easylist/easylist.txt",
        "easyprivacy" to "https://easylist.to/easylist/easyprivacy.txt"
    )

    fun cachedRules(): List<String> = sources.flatMap { (name, _) ->
        val file = File(directory, "$name.txt")
        if (file.isFile) runCatching { file.readLines(Charsets.UTF_8) }.getOrDefault(emptyList()) else emptyList()
    }

    fun update(): FilterUpdateResult {
        // Fetch every subscription before touching the currently active cache. A
        // network failure in the second list must not leave a mixed-age cache.
        val payloads = sources.map { (name, url) -> name to download(url) }
        val staged = linkedMapOf<File, File>()
        val backups = linkedMapOf<File, File>()
        val committed = linkedSetOf<File>()
        val backupsThatMustBeKept = mutableSetOf<File>()
        try {
            payloads.forEach { (name, bytes) ->
                val target = File(directory, "$name.txt")
                val temp = File.createTempFile("$name-", ".stage", directory)
                temp.writeBytes(bytes)
                staged[target] = temp
            }

            // Keep rollback copies until every staged list has been installed.
            staged.forEach { (target, temp) ->
                if (target.exists()) {
                    val backup = File.createTempFile(target.nameWithoutExtension + "-", ".backup", directory)
                    if (!backup.delete() || !target.renameTo(backup)) {
                        backup.delete()
                        throw IllegalStateException("Could not preserve existing filter cache")
                    }
                    backups[target] = backup
                }
                if (!temp.renameTo(target)) {
                    throw IllegalStateException("Could not install updated filter cache")
                }
                committed.add(target)
            }
        } catch (failure: Throwable) {
            committed.forEach { it.delete() }
            var rollbackFailure: Throwable? = null
            backups.forEach { (target, backup) ->
                if (backup.exists()) {
                    val restored = backup.renameTo(target) || runCatching {
                        backup.copyTo(target, overwrite = true)
                        target.isFile && target.length() == backup.length()
                    }.getOrDefault(false)
                    if (!restored) {
                        // Never delete the only surviving copy of the previous cache.
                        backupsThatMustBeKept += backup
                        rollbackFailure = IllegalStateException(
                            "Filter cache rollback failed; previous data was preserved as ${backup.name}",
                            failure
                        )
                    }
                }
            }
            if (rollbackFailure != null) throw rollbackFailure!!
            throw failure
        } finally {
            staged.values.forEach { it.delete() }
            // Successful updates can discard backups. Failed restores keep their
            // backup file on disk for recovery instead of silently deleting it.
            backups.values.filterNot { it in backupsThatMustBeKept }.forEach { it.delete() }
        }

        val rules = cachedRules()
        return FilterUpdateResult(payloads.size, rules.size, payloads.sumOf { it.second.size.toLong() })
    }

    private fun download(address: String): ByteArray {
        var current = URL(address)
        repeat(4) { attempt ->
            require(current.protocol.equals("https", true)) { "Filter list must use HTTPS" }
            val connection = (current.openConnection() as HttpURLConnection).apply {
                connectTimeout = 12_000
                readTimeout = 15_000
                instanceFollowRedirects = false
                setRequestProperty("User-Agent", "KingdomBrowser/0.1 (filter subscriptions)")
                setRequestProperty("Accept", "text/plain")
            }
            try {
                val status = connection.responseCode
                if (status in 300..399) {
                    val location = connection.getHeaderField("Location")
                        ?: throw IllegalStateException("Filter redirect has no destination")
                    require(attempt < 3) { "Too many filter redirects" }
                    current = URL(current, location)
                    require(current.protocol.equals("https", true)) { "Insecure filter redirect rejected" }
                    return@repeat
                }
                require(status in 200..299) { "Filter download HTTP $status" }
                val declared = connection.contentLengthLong
                require(declared <= MAX_LIST_BYTES) { "Filter list is too large" }
                return connection.inputStream.use { input ->
                    val output = java.io.ByteArrayOutputStream()
                    val buffer = ByteArray(8192)
                    var total = 0
                    while (true) {
                        val count = input.read(buffer)
                        if (count < 0) break
                        total += count
                        require(total <= MAX_LIST_BYTES) { "Filter list exceeded size limit" }
                        output.write(buffer, 0, count)
                    }
                    output.toByteArray()
                }
            } finally {
                connection.disconnect()
            }
        }
        throw IllegalStateException("Filter download did not complete")
    }

    companion object {
        private const val MAX_LIST_BYTES = 5 * 1024 * 1024
    }
}
