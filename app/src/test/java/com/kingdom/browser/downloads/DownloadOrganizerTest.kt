package com.kingdom.browser.downloads

import org.junit.Assert.*
import org.junit.Test

class DownloadOrganizerTest {
    @Test fun parsesSeasonEpisodePattern() {
        assertEquals(EpisodeNumber(1, 12), EpisodeFilenameParser.parse("My.Show.S01E12.1080p.mkv"))
    }
    @Test fun parsesXPattern() {
        assertEquals(EpisodeNumber(2, 3), EpisodeFilenameParser.parse("Anime 2x03.mp4"))
    }
    @Test fun parsesEpisodePattern() {
        assertEquals(EpisodeNumber(null, 9), EpisodeFilenameParser.parse("Series Episode 09.mkv"))
    }
    @Test fun rejectsZeroSeasonAndEpisodeMarkers() {
        assertNull(EpisodeFilenameParser.parse("Show.S00E02.mkv"))
        assertNull(EpisodeFilenameParser.parse("Show.S01E000.mkv"))
        assertNull(EpisodeFilenameParser.parse("Show.Episode 000.mkv"))
        assertNull(EpisodeFilenameParser.parse("Show 0x03.mkv"))
    }
    @Test fun sortsByEpisodeNumberNotDownloadOrder() {
        val late = DownloadEntry(1, "e03.mkv", "Episode 03", "Show", EpisodeNumber(1,3), DownloadKind.EPISODE)
        val early = DownloadEntry(2, "e01.mkv", "Episode 01", "Show", EpisodeNumber(1,1), DownloadKind.EPISODE)
        assertEquals(listOf(early, late), DownloadOrganizer.sort(listOf(late, early)))
    }
    @Test fun classifiesOrdinaryFileSeparately() {
        val plan = DownloadOrganizer.plan("cover-art.jpg")
        assertNull(plan.episode)
        assertEquals("Kingdom/Files", plan.relativeFolder)
    }
    @Test fun classifiesEpisodeIntoSeriesAndSeasonFolder() {
        val plan = DownloadOrganizer.plan("Demon.Slayer.S02E07.1080p.mkv")
        assertEquals(EpisodeNumber(2, 7), plan.episode)
        assertEquals("Demon Slayer", plan.seriesName)
        assertEquals("Kingdom/Anime & Series/Demon Slayer/Season 02", plan.relativeFolder)
    }
    @Test fun allowsManualSeriesNameOverride() {
        val plan = DownloadOrganizer.plan("unknown_S01E03.mkv", "My Anime")
        assertEquals("My Anime", plan.seriesName)
    }
    @Test fun ordinaryDownloadsHaveSeparateFolder() {
        assertEquals("Kingdom/Files", DownloadOrganizer.ordinaryFolder())
    }
    @Test fun sanitizesUnsafeFolderNames() {
        assertFalse(DownloadOrganizer.safeFolderName("../Anime:Test").contains("/"))
        assertFalse(DownloadOrganizer.safeFolderName("../Anime:Test").contains(":"))
    }
    @Test fun sanitizesPathSeparatorsAndControlCharactersFromFileNames() {
        val plan = DownloadOrganizer.plan("../../private\\episode.mkv")
        assertFalse(plan.fileName.contains("/"))
        assertFalse(plan.fileName.contains("\\"))
        assertFalse(plan.fileName.contains(".."))
        val controlSafe = DownloadOrganizer.safeFileName("episode\u0001.mkv")
        assertFalse(controlSafe.any { it.isISOControl() })
    }

}
