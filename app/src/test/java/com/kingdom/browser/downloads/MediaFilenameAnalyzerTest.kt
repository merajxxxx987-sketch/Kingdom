package com.kingdom.browser.downloads

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

class MediaFilenameAnalyzerTest {
    @Test fun extractsSeasonEpisodeAndCleansReleaseTags() {
        val result = MediaFilenameAnalyzer.analyze("Frieren.S01E04.1080p.WEB-DL.x265.mkv")
        assertEquals("Frieren", result.probableTitle)
        assertEquals(EpisodeNumber(1, 4), result.episode)
        assertEquals(MatchConfidence.HIGH, result.confidence)
    }

    @Test fun extractsEpisodeOnlyWithMediumConfidence() {
        val result = MediaFilenameAnalyzer.analyze("Blue Lock - Episode 07 [1080p].mp4")
        assertEquals(EpisodeNumber(null, 7), result.episode)
        assertEquals(MatchConfidence.MEDIUM, result.confidence)
        assertEquals("Blue Lock", result.probableTitle)
    }

    @Test fun keepsAmbiguousFilenameLowConfidence() {
        val result = MediaFilenameAnalyzer.analyze("My Favorite Show 2024 1080p.mkv")
        assertEquals(MatchConfidence.LOW, result.confidence)
        assertEquals(2024, result.year)
    }

    @Test fun handlesReleaseGroupAndWindowsPath() {
        val result = MediaFilenameAnalyzer.analyze("D:/Videos/Anime/Haikyuu.S02E03.[GroupName].mkv")
        assertEquals("Haikyuu", result.probableTitle)
        assertNotNull(result.releaseGroup)
    }
}
