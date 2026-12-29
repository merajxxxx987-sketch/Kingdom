package com.kingdom.browser.downloads

import java.math.BigInteger

/** Overflow-safe DownloadManager progress conversion. Unknown totals return null. */
object DownloadProgress {
    private val HUNDRED = BigInteger.valueOf(100L)

    fun percent(downloadedBytes: Long, totalBytes: Long): Int? {
        if (totalBytes <= 0L) return null
        if (downloadedBytes <= 0L) return 0
        if (downloadedBytes >= totalBytes) return 100
        // Double loses the final-byte difference for values near Long.MAX_VALUE.
        // BigInteger keeps the integer percentage exact without overflowing.
        return BigInteger.valueOf(downloadedBytes)
            .multiply(HUNDRED)
            .divide(BigInteger.valueOf(totalBytes))
            .toInt()
            .coerceIn(0, 100)
    }
}
