package com.kingdom.browser.downloads

import android.net.Uri
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.nio.charset.StandardCharsets

enum class MediaSearchKind { ANIME, TV_SERIES }

data class MetadataSearchResult(
    val candidates: List<MediaMetadataCandidate>,
    val providersTried: List<MetadataProvider>,
    val warnings: List<String> = emptyList()
)

/**
 * Network adapters for public metadata catalogues.
 *
 * This class sends only a normalized filename-derived title query; it never uploads
 * the downloaded file. Results are suggestions and must be confirmed by the user.
 */
class MediaMetadataRepository(
    private val connectTimeoutMs: Int = 8_000,
    private val readTimeoutMs: Int = 10_000
) {
    suspend fun search(
        query: String,
        kind: MediaSearchKind,
        includeFallbacks: Boolean = true
    ): MetadataSearchResult = withContext(Dispatchers.IO) {
        val safeQuery = query.trim().take(100)
        require(safeQuery.length >= 2) { "Search title must contain at least 2 characters" }
        val tried = mutableListOf<MetadataProvider>()
        val warnings = mutableListOf<String>()
        val candidates = mutableListOf<MediaMetadataCandidate>()

        val providers = when (kind) {
            MediaSearchKind.ANIME -> if (includeFallbacks)
                listOf(MetadataProvider.ANILIST, MetadataProvider.JIKAN, MetadataProvider.KITSU)
            else listOf(MetadataProvider.ANILIST)
            MediaSearchKind.TV_SERIES -> listOf(MetadataProvider.TVMAZE)
        }

        for (provider in providers) {
            tried += provider
            try {
                val found = when (provider) {
                    MetadataProvider.ANILIST -> searchAniList(safeQuery)
                    MetadataProvider.JIKAN -> searchJikan(safeQuery)
                    MetadataProvider.KITSU -> searchKitsu(safeQuery)
                    MetadataProvider.TVMAZE -> searchTvMaze(safeQuery)
                    MetadataProvider.TMDB -> emptyList()
                }
                candidates += found
                // AniList is primary; use fallbacks only when it yields no usable result.
                if (candidates.isNotEmpty() && kind == MediaSearchKind.ANIME) break
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                warnings += "${provider.name}: ${e.message ?: "request failed"}"
            }
        }
        MetadataSearchResult(candidates.distinctBy { "${it.provider}:${it.providerId}" }, tried, warnings)
    }

    private fun searchAniList(query: String): List<MediaMetadataCandidate> {
        val gql = """query (__DOLLAR__search: String) {
          Page(perPage: 10) {
            media(search: __DOLLAR__search, type: ANIME) {
              id format type
              title { romaji english native }
              synonyms
              startDate { year }
              coverImage { large }
            }
          }
        }""".replace("__DOLLAR__", '$'.toString())
        val body = JSONObject().put("query", gql)
            .put("variables", JSONObject().put("search", query)).toString()
        val root = JSONObject(request("https://graphql.anilist.co", "POST", body))
        val media = root.optJSONObject("data")?.optJSONObject("Page")?.optJSONArray("media") ?: JSONArray()
        return (0 until media.length()).mapNotNull { i ->
            val item = media.optJSONObject(i) ?: return@mapNotNull null
            val title = item.optJSONObject("title") ?: JSONObject()
            val aliases = listOf("english", "native", "romaji").mapNotNull { title.optString(it).takeIf(String::isNotBlank) } +
                jsonStrings(item.optJSONArray("synonyms"))
            val canonical = title.optString("english").takeIf(String::isNotBlank)
                ?: title.optString("romaji").takeIf(String::isNotBlank) ?: return@mapNotNull null
            MediaMetadataCandidate(
                MetadataProvider.ANILIST, item.optInt("id").takeIf { it > 0 }?.toString() ?: return@mapNotNull null, canonical,
                aliases.distinct(), item.optJSONObject("startDate")?.optInt("year")?.takeIf { it > 0 },
                item.optJSONObject("coverImage")?.optString("large")?.takeIf(String::isNotBlank),
                item.optString("format").takeIf(String::isNotBlank)
            )
        }
    }

    private fun searchJikan(query: String): List<MediaMetadataCandidate> {
        val url = "https://api.jikan.moe/v4/anime?q=${Uri.encode(query)}&limit=10"
        val data = JSONObject(request(url)).optJSONArray("data") ?: JSONArray()
        return (0 until data.length()).mapNotNull { i ->
            val item = data.optJSONObject(i) ?: return@mapNotNull null
            val canonical = item.optString("title").takeIf(String::isNotBlank) ?: return@mapNotNull null
            val images = item.optJSONObject("images")?.optJSONObject("jpg")
            val year = item.optJSONObject("aired")?.optJSONObject("from")?.optInt("year")
                ?.takeIf { it > 0 } ?: item.optInt("year").takeIf { it > 0 }
            MediaMetadataCandidate(
                MetadataProvider.JIKAN, item.optInt("mal_id").takeIf { it > 0 }?.toString() ?: return@mapNotNull null, canonical,
                listOf(item.optString("title_english"), item.optString("title_japanese")) +
                    jsonStrings(item.optJSONArray("title_synonyms")),
                year, images?.optString("large_image_url")?.takeIf(String::isNotBlank),
                item.optString("type").takeIf(String::isNotBlank)
            )
        }
    }

    private fun searchKitsu(query: String): List<MediaMetadataCandidate> {
        val url = "https://kitsu.io/api/edge/anime?filter[text]=${Uri.encode(query)}&page[limit]=10"
        val data = JSONObject(request(url)).optJSONArray("data") ?: JSONArray()
        return (0 until data.length()).mapNotNull { i ->
            val item = data.optJSONObject(i) ?: return@mapNotNull null
            val attrs = item.optJSONObject("attributes") ?: JSONObject()
            val titles = attrs.optJSONObject("titles") ?: JSONObject()
            val canonical = attrs.optString("canonicalTitle").takeIf(String::isNotBlank)
                ?: titles.optString("en").takeIf(String::isNotBlank)
                ?: titles.optString("en_jp").takeIf(String::isNotBlank) ?: return@mapNotNull null
            val poster = attrs.optJSONObject("posterImage")
            MediaMetadataCandidate(
                MetadataProvider.KITSU, item.optString("id").takeIf(String::isNotBlank) ?: return@mapNotNull null, canonical,
                titles.keys().asSequence().mapNotNull { titles.optString(it).takeIf(String::isNotBlank) }.toList(),
                attrs.optString("startDate").take(4).toIntOrNull(),
                poster?.optString("large")?.takeIf(String::isNotBlank),
                attrs.optString("subtype").takeIf(String::isNotBlank)
            )
        }
    }

    private fun searchTvMaze(query: String): List<MediaMetadataCandidate> {
        val url = "https://api.tvmaze.com/search/shows?q=${Uri.encode(query)}"
        val data = JSONArray(request(url))
        return (0 until minOf(data.length(), 10)).mapNotNull { i ->
            val show = data.optJSONObject(i)?.optJSONObject("show") ?: return@mapNotNull null
            val canonical = show.optString("name").takeIf(String::isNotBlank) ?: return@mapNotNull null
            val image = show.optJSONObject("image")
            MediaMetadataCandidate(
                MetadataProvider.TVMAZE, show.optInt("id").takeIf { it > 0 }?.toString() ?: return@mapNotNull null, canonical,
                jsonStrings(show.optJSONArray("aliases")),
                show.optString("premiered").take(4).toIntOrNull(),
                image?.optString("original")?.takeIf(String::isNotBlank)
                    ?: image?.optString("medium")?.takeIf(String::isNotBlank),
                jsonStrings(show.optJSONArray("genres")).joinToString().ifBlank { null }
            )
        }
    }

    private fun request(url: String, method: String = "GET", body: String? = null): String {
        val connection = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = connectTimeoutMs
            readTimeout = readTimeoutMs
            setRequestProperty("Accept", "application/json")
            setRequestProperty("User-Agent", "KingdomBrowser/0.1 (Android media organizer)")
            if (body != null) {
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=utf-8")
            }
        }
        try {
            if (body != null) connection.outputStream.use {
                it.write(body.toByteArray(StandardCharsets.UTF_8))
            }
            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val text = stream?.use { input ->
                BufferedReader(InputStreamReader(input, StandardCharsets.UTF_8)).use { it.readText() }
            }.orEmpty()
            if (code !in 200..299) throw IllegalStateException("HTTP $code")
            return text
        } finally {
            connection.disconnect()
        }
    }

    private fun jsonStrings(array: JSONArray?): List<String> =
        if (array == null) emptyList() else (0 until array.length())
            .mapNotNull { array.optString(it).takeIf(String::isNotBlank) }
}
}search: String) {
          Page(perPage: 10) {
            media(search: $search, type: ANIME) {
              id format type
              title { romaji english native }
              synonyms
              startDate { year }
              coverImage { large }
            }
          }
        }"""
        val body = JSONObject().put("query", gql)
            .put("variables", JSONObject().put("search", query)).toString()
        val root = JSONObject(request("https://graphql.anilist.co", "POST", body))
        val media = root.optJSONObject("data")?.optJSONObject("Page")?.optJSONArray("media") ?: JSONArray()
        return (0 until media.length()).mapNotNull { i ->
            val item = media.optJSONObject(i) ?: return@mapNotNull null
            val title = item.optJSONObject("title") ?: JSONObject()
            val aliases = listOf("english", "native", "romaji").mapNotNull { title.optString(it).takeIf(String::isNotBlank) } +
                jsonStrings(item.optJSONArray("synonyms"))
            val canonical = title.optString("english").takeIf(String::isNotBlank)
                ?: title.optString("romaji").takeIf(String::isNotBlank) ?: return@mapNotNull null
            MediaMetadataCandidate(
                MetadataProvider.ANILIST, item.optInt("id").takeIf { it > 0 }?.toString() ?: return@mapNotNull null, canonical,
                aliases.distinct(), item.optJSONObject("startDate")?.optInt("year")?.takeIf { it > 0 },
                item.optJSONObject("coverImage")?.optString("large")?.takeIf(String::isNotBlank),
                item.optString("format").takeIf(String::isNotBlank)
            )
        }
    }

    private fun searchJikan(query: String): List<MediaMetadataCandidate> {
        val url = "https://api.jikan.moe/v4/anime?q=${Uri.encode(query)}&limit=10"
        val data = JSONObject(request(url)).optJSONArray("data") ?: JSONArray()
        return (0 until data.length()).mapNotNull { i ->
            val item = data.optJSONObject(i) ?: return@mapNotNull null
            val canonical = item.optString("title").takeIf(String::isNotBlank) ?: return@mapNotNull null
            val images = item.optJSONObject("images")?.optJSONObject("jpg")
            val year = item.optJSONObject("aired")?.optJSONObject("from")?.optInt("year")
                ?.takeIf { it > 0 } ?: item.optInt("year").takeIf { it > 0 }
            MediaMetadataCandidate(
                MetadataProvider.JIKAN, item.optInt("mal_id").takeIf { it > 0 }?.toString() ?: return@mapNotNull null, canonical,
                listOf(item.optString("title_english"), item.optString("title_japanese")) +
                    jsonStrings(item.optJSONArray("title_synonyms")),
                year, images?.optString("large_image_url")?.takeIf(String::isNotBlank),
                item.optString("type").takeIf(String::isNotBlank)
            )
        }
    }

    private fun searchKitsu(query: String): List<MediaMetadataCandidate> {
        val url = "https://kitsu.io/api/edge/anime?filter[text]=${Uri.encode(query)}&page[limit]=10"
        val data = JSONObject(request(url)).optJSONArray("data") ?: JSONArray()
        return (0 until data.length()).mapNotNull { i ->
            val item = data.optJSONObject(i) ?: return@mapNotNull null
            val attrs = item.optJSONObject("attributes") ?: JSONObject()
            val titles = attrs.optJSONObject("titles") ?: JSONObject()
            val canonical = attrs.optString("canonicalTitle").takeIf(String::isNotBlank)
                ?: titles.optString("en").takeIf(String::isNotBlank)
                ?: titles.optString("en_jp").takeIf(String::isNotBlank) ?: return@mapNotNull null
            val poster = attrs.optJSONObject("posterImage")
            MediaMetadataCandidate(
                MetadataProvider.KITSU, item.optString("id").takeIf(String::isNotBlank) ?: return@mapNotNull null, canonical,
                titles.keys().asSequence().mapNotNull { titles.optString(it).takeIf(String::isNotBlank) }.toList(),
                attrs.optString("startDate").take(4).toIntOrNull(),
                poster?.optString("large")?.takeIf(String::isNotBlank),
                attrs.optString("subtype").takeIf(String::isNotBlank)
            )
        }
    }

    private fun searchTvMaze(query: String): List<MediaMetadataCandidate> {
        val url = "https://api.tvmaze.com/search/shows?q=${Uri.encode(query)}"
        val data = JSONArray(request(url))
        return (0 until minOf(data.length(), 10)).mapNotNull { i ->
            val show = data.optJSONObject(i)?.optJSONObject("show") ?: return@mapNotNull null
            val canonical = show.optString("name").takeIf(String::isNotBlank) ?: return@mapNotNull null
            val image = show.optJSONObject("image")
            MediaMetadataCandidate(
                MetadataProvider.TVMAZE, show.optInt("id").takeIf { it > 0 }?.toString() ?: return@mapNotNull null, canonical,
                jsonStrings(show.optJSONArray("aliases")),
                show.optString("premiered").take(4).toIntOrNull(),
                image?.optString("original")?.takeIf(String::isNotBlank)
                    ?: image?.optString("medium")?.takeIf(String::isNotBlank),
                jsonStrings(show.optJSONArray("genres")).joinToString().ifBlank { null }
            )
        }
    }

    private fun request(url: String, method: String = "GET", body: String? = null): String {
        val connection = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = connectTimeoutMs
            readTimeout = readTimeoutMs
            setRequestProperty("Accept", "application/json")
            setRequestProperty("User-Agent", "KingdomBrowser/0.1 (Android media organizer)")
            if (body != null) {
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=utf-8")
            }
        }
        try {
            if (body != null) connection.outputStream.use {
                it.write(body.toByteArray(StandardCharsets.UTF_8))
            }
            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val text = stream?.use { input ->
                BufferedReader(InputStreamReader(input, StandardCharsets.UTF_8)).use { it.readText() }
            }.orEmpty()
            if (code !in 200..299) throw IllegalStateException("HTTP $code")
            return text
        } finally {
            connection.disconnect()
        }
    }

    private fun jsonStrings(array: JSONArray?): List<String> =
        if (array == null) emptyList() else (0 until array.length())
            .mapNotNull { array.optString(it).takeIf(String::isNotBlank) }
}
}search, type: ANIME) {
              id format type
              title { romaji english native }
              synonyms
              startDate { year }
              coverImage { large }
            }
          }
        }"""
        val body = JSONObject().put("query", gql)
            .put("variables", JSONObject().put("search", query)).toString()
        val root = JSONObject(request("https://graphql.anilist.co", "POST", body))
        val media = root.optJSONObject("data")?.optJSONObject("Page")?.optJSONArray("media") ?: JSONArray()
        return (0 until media.length()).mapNotNull { i ->
            val item = media.optJSONObject(i) ?: return@mapNotNull null
            val title = item.optJSONObject("title") ?: JSONObject()
            val aliases = listOf("english", "native", "romaji").mapNotNull { title.optString(it).takeIf(String::isNotBlank) } +
                jsonStrings(item.optJSONArray("synonyms"))
            val canonical = title.optString("english").takeIf(String::isNotBlank)
                ?: title.optString("romaji").takeIf(String::isNotBlank) ?: return@mapNotNull null
            MediaMetadataCandidate(
                MetadataProvider.ANILIST, item.optInt("id").takeIf { it > 0 }?.toString() ?: return@mapNotNull null, canonical,
                aliases.distinct(), item.optJSONObject("startDate")?.optInt("year")?.takeIf { it > 0 },
                item.optJSONObject("coverImage")?.optString("large")?.takeIf(String::isNotBlank),
                item.optString("format").takeIf(String::isNotBlank)
            )
        }
    }

    private fun searchJikan(query: String): List<MediaMetadataCandidate> {
        val url = "https://api.jikan.moe/v4/anime?q=${Uri.encode(query)}&limit=10"
        val data = JSONObject(request(url)).optJSONArray("data") ?: JSONArray()
        return (0 until data.length()).mapNotNull { i ->
            val item = data.optJSONObject(i) ?: return@mapNotNull null
            val canonical = item.optString("title").takeIf(String::isNotBlank) ?: return@mapNotNull null
            val images = item.optJSONObject("images")?.optJSONObject("jpg")
            val year = item.optJSONObject("aired")?.optJSONObject("from")?.optInt("year")
                ?.takeIf { it > 0 } ?: item.optInt("year").takeIf { it > 0 }
            MediaMetadataCandidate(
                MetadataProvider.JIKAN, item.optInt("mal_id").takeIf { it > 0 }?.toString() ?: return@mapNotNull null, canonical,
                listOf(item.optString("title_english"), item.optString("title_japanese")) +
                    jsonStrings(item.optJSONArray("title_synonyms")),
                year, images?.optString("large_image_url")?.takeIf(String::isNotBlank),
                item.optString("type").takeIf(String::isNotBlank)
            )
        }
    }

    private fun searchKitsu(query: String): List<MediaMetadataCandidate> {
        val url = "https://kitsu.io/api/edge/anime?filter[text]=${Uri.encode(query)}&page[limit]=10"
        val data = JSONObject(request(url)).optJSONArray("data") ?: JSONArray()
        return (0 until data.length()).mapNotNull { i ->
            val item = data.optJSONObject(i) ?: return@mapNotNull null
            val attrs = item.optJSONObject("attributes") ?: JSONObject()
            val titles = attrs.optJSONObject("titles") ?: JSONObject()
            val canonical = attrs.optString("canonicalTitle").takeIf(String::isNotBlank)
                ?: titles.optString("en").takeIf(String::isNotBlank)
                ?: titles.optString("en_jp").takeIf(String::isNotBlank) ?: return@mapNotNull null
            val poster = attrs.optJSONObject("posterImage")
            MediaMetadataCandidate(
                MetadataProvider.KITSU, item.optString("id").takeIf(String::isNotBlank) ?: return@mapNotNull null, canonical,
                titles.keys().asSequence().mapNotNull { titles.optString(it).takeIf(String::isNotBlank) }.toList(),
                attrs.optString("startDate").take(4).toIntOrNull(),
                poster?.optString("large")?.takeIf(String::isNotBlank),
                attrs.optString("subtype").takeIf(String::isNotBlank)
            )
        }
    }

    private fun searchTvMaze(query: String): List<MediaMetadataCandidate> {
        val url = "https://api.tvmaze.com/search/shows?q=${Uri.encode(query)}"
        val data = JSONArray(request(url))
        return (0 until minOf(data.length(), 10)).mapNotNull { i ->
            val show = data.optJSONObject(i)?.optJSONObject("show") ?: return@mapNotNull null
            val canonical = show.optString("name").takeIf(String::isNotBlank) ?: return@mapNotNull null
            val image = show.optJSONObject("image")
            MediaMetadataCandidate(
                MetadataProvider.TVMAZE, show.optInt("id").takeIf { it > 0 }?.toString() ?: return@mapNotNull null, canonical,
                jsonStrings(show.optJSONArray("aliases")),
                show.optString("premiered").take(4).toIntOrNull(),
                image?.optString("original")?.takeIf(String::isNotBlank)
                    ?: image?.optString("medium")?.takeIf(String::isNotBlank),
                jsonStrings(show.optJSONArray("genres")).joinToString().ifBlank { null }
            )
        }
    }

    private fun request(url: String, method: String = "GET", body: String? = null): String {
        val connection = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = connectTimeoutMs
            readTimeout = readTimeoutMs
            setRequestProperty("Accept", "application/json")
            setRequestProperty("User-Agent", "KingdomBrowser/0.1 (Android media organizer)")
            if (body != null) {
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=utf-8")
            }
        }
        try {
            if (body != null) connection.outputStream.use {
                it.write(body.toByteArray(StandardCharsets.UTF_8))
            }
            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val text = stream?.use { input ->
                BufferedReader(InputStreamReader(input, StandardCharsets.UTF_8)).use { it.readText() }
            }.orEmpty()
            if (code !in 200..299) throw IllegalStateException("HTTP $code")
            return text
        } finally {
            connection.disconnect()
        }
    }

    private fun jsonStrings(array: JSONArray?): List<String> =
        if (array == null) emptyList() else (0 until array.length())
            .mapNotNull { array.optString(it).takeIf(String::isNotBlank) }
}
}search: String) {
          Page(perPage: 10) {
            media(search: $search, type: ANIME) {
              id format type
              title { romaji english native }
              synonyms
              startDate { year }
              coverImage { large }
            }
          }
        }"""
        val body = JSONObject().put("query", gql)
            .put("variables", JSONObject().put("search", query)).toString()
        val root = JSONObject(request("https://graphql.anilist.co", "POST", body))
        val media = root.optJSONObject("data")?.optJSONObject("Page")?.optJSONArray("media") ?: JSONArray()
        return (0 until media.length()).mapNotNull { i ->
            val item = media.optJSONObject(i) ?: return@mapNotNull null
            val title = item.optJSONObject("title") ?: JSONObject()
            val aliases = listOf("english", "native", "romaji").mapNotNull { title.optString(it).takeIf(String::isNotBlank) } +
                jsonStrings(item.optJSONArray("synonyms"))
            val canonical = title.optString("english").takeIf(String::isNotBlank)
                ?: title.optString("romaji").takeIf(String::isNotBlank) ?: return@mapNotNull null
            MediaMetadataCandidate(
                MetadataProvider.ANILIST, item.optInt("id").takeIf { it > 0 }?.toString() ?: return@mapNotNull null, canonical,
                aliases.distinct(), item.optJSONObject("startDate")?.optInt("year")?.takeIf { it > 0 },
                item.optJSONObject("coverImage")?.optString("large")?.takeIf(String::isNotBlank),
                item.optString("format").takeIf(String::isNotBlank)
            )
        }
    }

    private fun searchJikan(query: String): List<MediaMetadataCandidate> {
        val url = "https://api.jikan.moe/v4/anime?q=${Uri.encode(query)}&limit=10"
        val data = JSONObject(request(url)).optJSONArray("data") ?: JSONArray()
        return (0 until data.length()).mapNotNull { i ->
            val item = data.optJSONObject(i) ?: return@mapNotNull null
            val canonical = item.optString("title").takeIf(String::isNotBlank) ?: return@mapNotNull null
            val images = item.optJSONObject("images")?.optJSONObject("jpg")
            val year = item.optJSONObject("aired")?.optJSONObject("from")?.optInt("year")
                ?.takeIf { it > 0 } ?: item.optInt("year").takeIf { it > 0 }
            MediaMetadataCandidate(
                MetadataProvider.JIKAN, item.optInt("mal_id").takeIf { it > 0 }?.toString() ?: return@mapNotNull null, canonical,
                listOf(item.optString("title_english"), item.optString("title_japanese")) +
                    jsonStrings(item.optJSONArray("title_synonyms")),
                year, images?.optString("large_image_url")?.takeIf(String::isNotBlank),
                item.optString("type").takeIf(String::isNotBlank)
            )
        }
    }

    private fun searchKitsu(query: String): List<MediaMetadataCandidate> {
        val url = "https://kitsu.io/api/edge/anime?filter[text]=${Uri.encode(query)}&page[limit]=10"
        val data = JSONObject(request(url)).optJSONArray("data") ?: JSONArray()
        return (0 until data.length()).mapNotNull { i ->
            val item = data.optJSONObject(i) ?: return@mapNotNull null
            val attrs = item.optJSONObject("attributes") ?: JSONObject()
            val titles = attrs.optJSONObject("titles") ?: JSONObject()
            val canonical = attrs.optString("canonicalTitle").takeIf(String::isNotBlank)
                ?: titles.optString("en").takeIf(String::isNotBlank)
                ?: titles.optString("en_jp").takeIf(String::isNotBlank) ?: return@mapNotNull null
            val poster = attrs.optJSONObject("posterImage")
            MediaMetadataCandidate(
                MetadataProvider.KITSU, item.optString("id").takeIf(String::isNotBlank) ?: return@mapNotNull null, canonical,
                titles.keys().asSequence().mapNotNull { titles.optString(it).takeIf(String::isNotBlank) }.toList(),
                attrs.optString("startDate").take(4).toIntOrNull(),
                poster?.optString("large")?.takeIf(String::isNotBlank),
                attrs.optString("subtype").takeIf(String::isNotBlank)
            )
        }
    }

    private fun searchTvMaze(query: String): List<MediaMetadataCandidate> {
        val url = "https://api.tvmaze.com/search/shows?q=${Uri.encode(query)}"
        val data = JSONArray(request(url))
        return (0 until minOf(data.length(), 10)).mapNotNull { i ->
            val show = data.optJSONObject(i)?.optJSONObject("show") ?: return@mapNotNull null
            val canonical = show.optString("name").takeIf(String::isNotBlank) ?: return@mapNotNull null
            val image = show.optJSONObject("image")
            MediaMetadataCandidate(
                MetadataProvider.TVMAZE, show.optInt("id").takeIf { it > 0 }?.toString() ?: return@mapNotNull null, canonical,
                jsonStrings(show.optJSONArray("aliases")),
                show.optString("premiered").take(4).toIntOrNull(),
                image?.optString("original")?.takeIf(String::isNotBlank)
                    ?: image?.optString("medium")?.takeIf(String::isNotBlank),
                jsonStrings(show.optJSONArray("genres")).joinToString().ifBlank { null }
            )
        }
    }

    private fun request(url: String, method: String = "GET", body: String? = null): String {
        val connection = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = connectTimeoutMs
            readTimeout = readTimeoutMs
            setRequestProperty("Accept", "application/json")
            setRequestProperty("User-Agent", "KingdomBrowser/0.1 (Android media organizer)")
            if (body != null) {
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=utf-8")
            }
        }
        try {
            if (body != null) connection.outputStream.use {
                it.write(body.toByteArray(StandardCharsets.UTF_8))
            }
            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val text = stream?.use { input ->
                BufferedReader(InputStreamReader(input, StandardCharsets.UTF_8)).use { it.readText() }
            }.orEmpty()
            if (code !in 200..299) throw IllegalStateException("HTTP $code")
            return text
        } finally {
            connection.disconnect()
        }
    }

    private fun jsonStrings(array: JSONArray?): List<String> =
        if (array == null) emptyList() else (0 until array.length())
            .mapNotNull { array.optString(it).takeIf(String::isNotBlank) }
}
