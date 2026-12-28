package com.kingdom.browser.downloads

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DownloadProgressTest {
    @Test fun unknownOrInvalidTotalHasNoPercentage() {
        assertNull(DownloadProgress.percent(10L, 0L))
        assertNull(DownloadProgress.percent(10L, -1L))
    }

    @Test fun clampsNegativeAndCompletedValues() {
        assertEquals(0, DownloadProgress.percent(-10L, 100L))
        assertEquals(100, DownloadProgress.percent(120L, 100L))
    }

    @Test fun calculatesProgressWithoutMultiplicationOverflow() {
        assertEquals(49, DownloadProgress.percent(Long.MAX_VALUE / 2L, Long.MAX_VALUE))
        assertEquals(99, DownloadProgress.percent(Long.MAX_VALUE - 1L, Long.MAX_VALUE))
    }
}
