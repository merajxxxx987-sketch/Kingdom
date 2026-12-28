package com.kingdom.browser.downloads

import java.text.Normalizer
import java.util.Locale

enum class DownloadKind { ORDINARY, EPISODE }

data class EpisodeNumber(val season: Int?, val episode: Int) : Comparable<EpisodeNumber> {
    override fun compareTo(other: EpisodeNumber): Int {
        val seasonCompare = (season ?: 0).compareTo(other.season ?: 0)
        return if (seasonCompare != 0) seasonCompare else episode.compareTo(other.episode)
    }
}

data class DownloadEntry(
    val id: Long,
    val originalName: String,
    val displayName: String,
    val seriesName: String? = null,
    val episode: EpisodeNumber? = null,
    val kind: DownloadKind = DownloadKind.ORDINARY,
    val mimeType: String? = null,
    val sourceUrl: String? = null,
    val relativeFolder: String = "Kingdom/Files",
    val completed: Boolean = false,
    val locked: Boolean = false
)

object EpisodeFilenameParser {
    private val patterns = listOf(
        Regex("(?i)(?:^|[ ._\\-])S(\\d{1,2})[ ._\\-]*E(\\d{1,3})(?:\\b|[ ._\\-])"),
        Regex("(?i)(?:^|[ ._\\-])(\\d{1,2})x(\\d{1,3})(?:\\b|[ ._\\-])"),
        Regex("(?i)(?:^|[ ._\\-])Episode[ ._\\-]*(\\d{1,3})(?:\\b|[ ._\\-])"),
        Regex("(?i)(?:^|[ ._\\-])Ep[ ._\\-]*(\\d{1,3})(?:\\b|[ ._\\-])")
    )

    fun parse(fileName: String): EpisodeNumber? {
        for ((index, pattern) in patterns.withIndex()) {
            val match = pattern.find(fileName) ?: continue
            return if (index < 2) EpisodeNumber(match.groupValues[1].toIntOrNull(), match.groupValues[2].toIntOrNull() ?: return null)
            else EpisodeNumber(null, match.groupValues[1].toIntOrNull() ?: return null)
        }
        return null
    }
}

data class DownloadPlan(val fileName: String, val relativeFolder: String, val episode: EpisodeNumber?, val seriesName: String?)

object DownloadOrganizer {
    fun plan(originalFileName: String, manualSeriesName: String? = null): DownloadPlan {
        val safeName = originalFileName.substringAfterLast('/').substringBefore('?').ifBlank { "download" }
        val episode = EpisodeFilenameParser.parse(safeName)
        if (episode == null) return DownloadPlan(safeName, ordinaryFolder(), null, null)
        val detected = manualSeriesName?.takeIf { it.isNotBlank() } ?: safeName
            .replace(Regex("(?i)[ ._\\\\-]*S\\\\d{1,2}[ ._\\\\-]*E\\\\d{1,3}.*$"), "")
            .replace(Regex("(?i)[ ._\\\\-]*\\\\d{1,2}x\\\\d{1,3}.*$"), "")
            .replace(Regex("(?i)[ ._\\\\-]*(?:Episode|Ep)[ ._\\\\-]*\\\\d{1,3}.*$"), "")
            .replace(Regex("[._-]+"), " ").trim()
            .ifBlank { "Unsorted Series" }
        return DownloadPlan(safeName, seriesFolder(detected, episode.season), episode, detected)
    }

    fun safeFolderName(raw: String): String {
        val normalized = Normalizer.normalize(raw, Normalizer.Form.NFKC)
            .replace(Regex("[\\p{Cntrl}/\\\\:*?\"<>|]"), "_")
            .replace(Regex("\\s+"), " ")
            .trim()
            .trim('.')
            .take(64)
        return normalized.ifBlank { "Untitled" }
    }

    fun ordinaryFolder(): String = "Kingdom/Files"

    fun seriesFolder(seriesName: String, season: Int?): String {
        val series = safeFolderName(seriesName)
        return if (season == null) "Kingdom/Anime & Series/$series"
        else "Kingdom/Anime & Series/$series/Season ${season.toString().padStart(2, '0')}"
    }

    /** Episodes are sorted by season/episode, not by download timestamp or completion order. */
    fun sort(entries: List<DownloadEntry>): List<DownloadEntry> =
        entries.sortedWith(compareBy<DownloadEntry>(
            { it.seriesName?.lowercase(Locale.ROOT) ?: "" },
            { it.episode?.season ?: 0 },
            { it.episode?.episode ?: Int.MAX_VALUE },
            { it.kind.ordinal },
            { it.displayName.lowercase(Locale.ROOT) }
        ))
}
