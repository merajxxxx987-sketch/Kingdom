package com.kingdom.browser

import java.io.File

/**
 * Installs a complete staged filter-cache generation or restores the previous
 * generation. Kept Android-free so rollback behavior can be fault-injection tested.
 */
internal object FilterCacheTransaction {
    fun install(
        staged: Map<File, File>,
        move: (File, File) -> Boolean = { source, target -> source.renameTo(target) },
        copy: (File, File) -> Boolean = { source, target ->
            runCatching {
                source.copyTo(target, overwrite = true)
                target.isFile && target.length() == source.length()
            }.getOrDefault(false)
        }
    ) {
        val backups = linkedMapOf<File, File>()
        val committed = linkedSetOf<File>()
        try {
            staged.forEach { (target, temp) ->
                if (target.exists()) {
                    val backup = File.createTempFile(target.nameWithoutExtension + "-", ".backup", target.parentFile)
                    if (!backup.delete() || !move(target, backup)) {
                        backup.delete()
                        throw IllegalStateException("Could not preserve existing filter cache")
                    }
                    backups[target] = backup
                }
                if (!move(temp, target)) {
                    throw IllegalStateException("Could not install updated filter cache")
                }
                committed.add(target)
            }
        } catch (failure: Throwable) {
            committed.forEach { it.delete() }
            val backupsToKeep = mutableListOf<File>()
            backups.forEach { (target, backup) ->
                if (backup.exists()) {
                    val restored = move(backup, target) || copy(backup, target)
                    if (!restored) backupsToKeep += backup
                }
            }
            if (backupsToKeep.isNotEmpty()) {
                throw IllegalStateException(
                    "Filter cache rollback failed; previous data was preserved as " +
                        backupsToKeep.joinToString { it.name },
                    failure
                )
            }
            throw failure
        }
        // Only discard rollback copies after every target has been installed.
        backups.values.forEach { it.delete() }
    }
}


internal fun validateFilterPayload(bytes: ByteArray) {
    require(bytes.isNotEmpty()) { "Filter subscription is empty" }
    val text = bytes.toString(Charsets.UTF_8)
    require('\u0000' !in text) { "Filter subscription contains binary data" }
    val trimmed = text.trimStart()
    require(
        !trimmed.startsWith("<!doctype html", ignoreCase = true) &&
            !trimmed.startsWith("<html", ignoreCase = true)
    ) { "Filter server returned an HTML page instead of a subscription" }
    val hasUsableRule = text.lineSequence().any { raw ->
        val line = raw.trim()
        line.startsWith("||") || line.startsWith("@@||") || line.startsWith("|") ||
            line.startsWith("0.0.0.0 ") || line.startsWith("127.0.0.1 ")
    }
    require(hasUsableRule) { "Filter subscription contains no recognizable network rules" }
}
