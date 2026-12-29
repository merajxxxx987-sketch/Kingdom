package com.kingdom.browser.downloads

import java.text.Normalizer
import java.util.Locale
import kotlin.math.max

enum class MetadataProvider { ANILIST, JIKAN, KITSU, TVMAZE, TMDB }
enum class CandidateConfidence { HIGH, MEDIUM, LOW }

data class MediaMetadataCandidate(
    val provider: MetadataProvider,
    val providerId: String,
    val canonicalTitle: String,
    val aliases: List<String> = emptyList(),
    val year: Int? = null,
    val artworkUrl: String? = null,
    val mediaType: String? = null
)

data class RankedMetadataCandidate(
    val candidate: MediaMetadataCandidate,
    val score: Int,
    val confidence: CandidateConfidence
)

/**
 * Ranks provider search results but never auto-confirms a match.
 * A user must explicitly choose a candidate before its metadata is saved.
 */
object MetadataCandidateMatcher {
    fun rank(
        analysis: MediaFilenameAnalysis,
        candidates: List<MediaMetadataCandidate>
    ): List<RankedMetadataCandidate> = candidates.map { candidate ->
        val sourceTitle = normalize(analysis.probableTitle)
        val names = (listOf(candidate.canonicalTitle) + candidate.aliases)
            .map(::normalize).filter(String::isNotBlank)
        val titleScore = names.maxOfOrNull { similarity(sourceTitle, it) } ?: 0
        val yearScore = when {
            analysis.year == null || candidate.year == null -> 0
            analysis.year == candidate.year -> 12
            else -> -8
        }
        val score = (titleScore + yearScore).coerceIn(0, 100)
        val confidence = when {
            score >= 90 -> CandidateConfidence.HIGH
            score >= 70 -> CandidateConfidence.MEDIUM
            else -> CandidateConfidence.LOW
        }
        RankedMetadataCandidate(candidate, score, confidence)
    }.sortedWith(compareByDescending<RankedMetadataCandidate> { it.score }
        .thenBy { it.candidate.canonicalTitle.lowercase(Locale.ROOT) })

    private fun normalize(value: String): String = Normalizer.normalize(value, Normalizer.Form.NFKC)
        .lowercase(Locale.ROOT)
        .replace(Regex("[^\\p{L}\\p{N}]+"), " ")
        .trim()
        .replace(Regex("\\s+"), " ")

    private fun similarity(left: String, right: String): Int {
        if (left.isBlank() || right.isBlank()) return 0
        if (left == right) return 88
        val leftTokens = left.split(' ').toSet()
        val rightTokens = right.split(' ').toSet()
        val union = leftTokens union rightTokens
        val overlap = if (union.isEmpty()) 0.0 else (leftTokens intersect rightTokens).size.toDouble() / union.size
        val maxLength = max(left.length, right.length)
        val editSimilarity = if (maxLength == 0) 1.0 else
            1.0 - levenshtein(left, right).toDouble() / maxLength
        return ((overlap * 0.55 + editSimilarity * 0.45) * 88.0).toInt().coerceIn(0, 88)
    }

    private fun levenshtein(a: String, b: String): Int {
        var previous = IntArray(b.length + 1) { it }
        for (i in a.indices) {
            val current = IntArray(b.length + 1)
            current[0] = i + 1
            for (j in b.indices) {
                val cost = if (a[i] == b[j]) 0 else 1
                current[j + 1] = minOf(
                    current[j] + 1,
                    previous[j + 1] + 1,
                    previous[j] + cost
                )
            }
            previous = current
        }
        return previous[b.length]
    }
}
