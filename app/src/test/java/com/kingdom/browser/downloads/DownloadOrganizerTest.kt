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
    @Test fun sortsByEpisodeNumberNotDownloadOrder() {
        val late = DownloadEntry(1, "e03.mkv", "Episode 03", "Show", EpisodeNumber(1,3), DownloadKind.EPISODE)
        val early = DownloadEntry(2, "e01.mkv", "Episode 01", "Show", EpisodeNumber(1,1), DownloadKind.EPISODE)
        assertEquals(listOf(early, late), DownloadOrganizer.sort(listOf(late, early)))
    }
    @Test fun ordinaryDownloadsHaveSeparateFolder() {
        assertEquals("Kingdom/Files", DownloadOrganizer.ordinaryFolder())
    }
    @Test fun sanitizesUnsafeFolderNames() {
        assertFalse(DownloadOrganizer.safeFolderName("../Anime:Test").contains("/"))
        assertFalse(DownloadOrganizer.safeFolderName("../Anime:Test").contains(":"))
    }
}
