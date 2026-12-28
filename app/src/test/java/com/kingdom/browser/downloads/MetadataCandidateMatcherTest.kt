package com.kingdom.browser.downloads

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MetadataCandidateMatcherTest {
    private val analysis = MediaFilenameAnalyzer.analyze("Frieren.S01E04.1080p.WEB-DL.mkv")

    @Test fun exactTitleCandidateRanksFirst() {
        val candidates = listOf(
            MediaMetadataCandidate(MetadataProvider.ANILIST, "1", "Frieren: Beyond Journey's End", listOf("Frieren"), 2023),
            MediaMetadataCandidate(MetadataProvider.JIKAN, "2", "Other Show", emptyList(), 2023)
        )
        val ranked = MetadataCandidateMatcher.rank(analysis, candidates)
        assertEquals("1", ranked.first().candidate.providerId)
    }

    @Test fun yearMismatchReducesCandidateScore() {
        val exactYear = MediaMetadataCandidate(MetadataProvider.ANILIST, "1", "Frieren", year=2023)
        val wrongYear = MediaMetadataCandidate(MetadataProvider.JIKAN, "2", "Frieren", year=2012)
        val ranked = MetadataCandidateMatcher.rank(analysis.copy(year=2023), listOf(wrongYear, exactYear))
        assertTrue(ranked.first().score > ranked.last().score)
    }

    @Test fun matcherNeverClaimsAutomaticConfirmation() {
        val candidate = MediaMetadataCandidate(MetadataProvider.ANILIST, "1", "Frieren", year=2023)
        val ranked = MetadataCandidateMatcher.rank(analysis.copy(year=2023), listOf(candidate))
        assertEquals(candidate, ranked.single().candidate)
        assertTrue(ranked.single().score <= 100)
    }

    @Test fun emptyCandidateListIsSafe() {
        assertTrue(MetadataCandidateMatcher.rank(analysis, emptyList()).isEmpty())
    }
}
