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
    val id: Long, val originalName: String, val displayName: String,
    val seriesName: String? = null, val episode: EpisodeNumber? = null,
    val kind: DownloadKind = DownloadKind.ORDINARY, val mimeType: String? = null,
    val sourceUrl: String? = null, val relativeFolder: String = "Kingdom/Files",
    val completed: Boolean = false, val locked: Boolean = false
)

object EpisodeFilenameParser {
    private val patterns = listOf(
        Regex("(?i)(?:^|[ ._-])S([0-9]{1,2})[ ._-]*E([0-9]{1,3})(?:\\b|[ ._-])"),
        Regex("(?i)(?:^|[ ._-])([0-9]{1,2})x([0-9]{1,3})(?:\\b|[ ._-])"),
        Regex("(?i)(?:^|[ ._-])Episode[ ._-]*([0-9]{1,3})(?:\\b|[ ._-])"),
        Regex("(?i)(?:^|[ ._-])Ep[ ._-]*([0-9]{1,3})(?:\\b|[ ._-])")
    )
    fun parse(fileName: String): EpisodeNumber? {
        for ((index, pattern) in patterns.withIndex()) {
            val match = pattern.find(fileName) ?: continue
            return if (index < 2) {
                val season = match.groupValues[1].toIntOrNull() ?: return null
                val episode = match.groupValues[2].toIntOrNull() ?: return null
                if (season <= 0 || episode <= 0) return null
                EpisodeNumber(season, episode)
            } else {
                val episode = match.groupValues[1].toIntOrNull() ?: return null
                if (episode <= 0) return null
                EpisodeNumber(null, episode)
            }
        }
        return null
    }
}

data class DownloadPlan(val fileName: String, val relativeFolder: String, val episode: EpisodeNumber?, val seriesName: String?)

object DownloadOrganizer {
    fun plan(originalFileName: String, manualSeriesName: String? = null): DownloadPlan {
        val name = safeFileName(originalFileName)
        val episode = EpisodeFilenameParser.parse(name)
        if (episode == null) return DownloadPlan(name, ordinaryFolder(), null, null)
        val detected = manualSeriesName?.takeIf { it.isNotBlank() } ?: name
            .replace(Regex("(?i)[ ._-]*S[0-9]{1,2}[ ._-]*E[0-9]{1,3}.*$"), "")
            .replace(Regex("(?i)[ ._-]*[0-9]{1,2}x[0-9]{1,3}.*$"), "")
            .replace(Regex("(?i)[ ._-]*(?:Episode|Ep)[ ._-]*[0-9]{1,3}.*$"), "")
            .replace(Regex("[._-]+"), " ").trim().ifBlank { "Unsorted Series" }
        return DownloadPlan(name, seriesFolder(detected, episode.season), episode, detected)
    }

    fun safeFileName(raw: String): String = raw
        .substringAfterLast('/')
        .substringAfterLast('\\')
        .substringBefore('?')
        .replace(Regex("[\\p{Cntrl}/\\\\]"), "_")
        .trim()
        .trim('.')
        .take(180)
        .ifBlank { "download" }

    fun safeFolderName(raw: String): String = Normalizer.normalize(raw, Normalizer.Form.NFKC)
        .replace(Regex("[\\p{Cntrl}/\\\\:*?\"<>|]"), "_")
        .replace(Regex("\\s+"), " ").trim().trim('.').take(64).ifBlank { "Untitled" }

    fun ordinaryFolder(): String = "Kingdom/Files"
    fun seriesFolder(seriesName: String, season: Int?): String {
        val series = safeFolderName(seriesName)
        return if (season == null) "Kingdom/Anime & Series/" + series
        else "Kingdom/Anime & Series/" + series + "/Season " + season.toString().padStart(2, '0')
    }

    /** Episodes are sorted by season/episode, never by download completion time. */
    fun sort(entries: List<DownloadEntry>): List<DownloadEntry> =
        entries.sortedWith(compareBy<DownloadEntry>(
            { it.seriesName?.lowercase(Locale.ROOT) ?: "" },
            { it.episode?.season ?: 0 }, { it.episode?.episode ?: Int.MAX_VALUE },
            { it.kind.ordinal }, { it.displayName.lowercase(Locale.ROOT) }
        ))
}
