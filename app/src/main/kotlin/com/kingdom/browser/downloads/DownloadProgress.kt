package com.kingdom.browser.downloads

/** Overflow-safe DownloadManager progress conversion. Unknown totals return null. */
object DownloadProgress {
    fun percent(downloadedBytes: Long, totalBytes: Long): Int? {
        if (totalBytes <= 0L) return null
        if (downloadedBytes <= 0L) return 0
        if (downloadedBytes >= totalBytes) return 100
        return ((downloadedBytes.toDouble() / totalBytes.toDouble()) * 100.0)
            .toInt()
            .coerceIn(0, 100)
    }
}
