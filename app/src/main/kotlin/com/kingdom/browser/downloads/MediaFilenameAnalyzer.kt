package com.kingdom.browser.downloads

import java.util.Locale

enum class MatchConfidence { HIGH, MEDIUM, LOW }

data class MediaFilenameAnalysis(
    val originalFileName: String,
    val probableTitle: String,
    val episode: EpisodeNumber?,
    val year: Int?,
    val releaseGroup: String?,
    val confidence: MatchConfidence
)

/**
 * Extracts search hints only. It never claims a provider match or renames a file.
 * Ambiguous filenames intentionally receive LOW confidence and need user review.
 */
object MediaFilenameAnalyzer {
    private val episodeMarkers = listOf(
        Regex("(?i)(?:^|[ ._\\-])S([0-9]{1,2})[ ._\\-]*E([0-9]{1,3})(?:\\b|[ ._\\-])"),
        Regex("(?i)(?:^|[ ._\\-])([0-9]{1,2})x([0-9]{1,3})(?:\\b|[ ._\\-])"),
        Regex("(?i)(?:^|[ ._\\-])(?:Episode|Ep)[ ._\\-]*([0-9]{1,3})(?:\\b|[ ._\\-])")
    )
    private val technicalTags = Regex(
        "(?i)\\b(2160p|1440p|1080p|720p|480p|4k|8k|webrip|web-dl|bluray|bdrip|hdtv|hdrip|x264|x265|h\\.264|h\\.265|hevc|av1|aac|dts|proper|repack|extended|uncensored|multi-audio|dual-audio|eng|jpn|hin|bangla)\\b"
    )
    private val yearPattern = Regex("(?:19|20)[0-9]{2}")
    private val groupPattern = Regex("\\[([^\\]]{2,40})]\\s*$")

    fun analyze(fileName: String): MediaFilenameAnalysis {
        val name = fileName.substringAfterLast('/').substringBefore('?').trim()
        val withoutExtension = name.replace(Regex("(?i)\\.(mkv|mp4|avi|mov|webm|m4v|3gp)$"), "")
        val episodeMatch = episodeMarkers.firstNotNullOfOrNull { it.find(withoutExtension) }
        val episode = EpisodeFilenameParser.parse(withoutExtension)
        val year = yearPattern.find(withoutExtension)?.value?.toIntOrNull()
        val group = groupPattern.find(withoutExtension)?.groupValues?.getOrNull(1)
        var title = withoutExtension
        episodeMatch?.let { title = title.substring(0, it.range.first) }
        year?.let { y -> title = title.replace(y.toString(), " ") }
        title = title.replace(groupPattern, " ")
            .replace(technicalTags, " ")
            .replace(Regex("(?i)\\b(complete|season|specials?)\\b"), " ")
            .replace(Regex("[._\\-]+"), " ")
            .replace(Regex("\\[[^]]*]"), " ")
            .replace(Regex("\\([^)]*\\)"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
            .trim('-', '_', '.', ' ')
        val confidence = when {
            episode?.season != null -> MatchConfidence.HIGH
            episode != null -> MatchConfidence.MEDIUM
            else -> MatchConfidence.LOW
        }
        return MediaFilenameAnalysis(
            originalFileName = name,
            probableTitle = title.ifBlank { "Unknown title" },
            episode = episode,
            year = year,
            releaseGroup = group,
            confidence = confidence
        )
    }
}
