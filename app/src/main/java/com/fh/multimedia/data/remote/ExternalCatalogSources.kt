package com.fh.multimedia.data.remote

import com.fh.multimedia.data.model.Comic
import com.fh.multimedia.data.model.ComicSourceType
import com.fh.multimedia.data.model.TagGroup
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap

/**
 * Additional manga/comic catalog libraries featured in apideposu.com:
 * AniList GraphQL, Jikan (MyAnimeList REST v4), and Kitsu JSON:API.
 */
class ExternalCatalogSources(
    private val okHttpClient: OkHttpClient
) {
    companion object {
        const val PREFIX_ANILIST = "anilist::"
        const val PREFIX_JIKAN = "jikan::"
        const val PREFIX_KITSU = "kitsu::"

        fun isExternalCatalogId(id: String): Boolean =
            id.startsWith(PREFIX_ANILIST) || id.startsWith(PREFIX_JIKAN) || id.startsWith(PREFIX_KITSU)
    }

    private val cache = ConcurrentHashMap<String, Comic>()

    fun getCached(id: String): Comic? = cache[id]

    // ==================== AniList GraphQL ====================

    suspend fun fetchAniListTrending(page: Int = 1, perPage: Int = 20): Result<List<Comic>> =
        queryAniList(
            """
            query {
              Page(page: $page, perPage: $perPage) {
                media(type: MANGA, format_not_in: [NOVEL], sort: TRENDING_DESC, isAdult: false) {
                  id
                  format
                  title { romaji english native }
                  description(asHtml: false)
                  averageScore
                  popularity
                  status
                  countryOfOrigin
                  startDate { year }
                  coverImage { large extraLarge }
                  genres
                }
              }
            }
            """.trimIndent()
        )

    suspend fun searchAniList(query: String, page: Int = 1, perPage: Int = 20): Result<List<Comic>> {
        val escaped = JSONObject.quote(query.trim())
        val searchClause = if (query.isBlank()) "sort: POPULARITY_DESC" else "search: $escaped, sort: SEARCH_MATCH"
        return queryAniList(
            """
            query {
              Page(page: $page, perPage: $perPage) {
                media(type: MANGA, format_not_in: [NOVEL], $searchClause, isAdult: false) {
                  id
                  format
                  title { romaji english native }
                  description(asHtml: false)
                  averageScore
                  popularity
                  status
                  countryOfOrigin
                  startDate { year }
                  coverImage { large extraLarge }
                  genres
                }
              }
            }
            """.trimIndent()
        )
    }

    private suspend fun queryAniList(graphQlQuery: String): Result<List<Comic>> = withContext(Dispatchers.IO) {
        runCatching {
            val payload = JSONObject().put("query", graphQlQuery).toString()
            val req = Request.Builder()
                .url("https://graphql.anilist.co")
                .post(payload.toRequestBody("application/json; charset=utf-8".toMediaType()))
                .header("Accept", "application/json")
                .build()

            okHttpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) error("AniList HTTP ${resp.code}")
                val body = resp.body?.string() ?: error("Empty AniList response")
                val mediaArr = JSONObject(body)
                    .optJSONObject("data")
                    ?.optJSONObject("Page")
                    ?.optJSONArray("media")
                    ?: JSONArray()

                val list = mutableListOf<Comic>()
                for (i in 0 until mediaArr.length()) {
                    val m = mediaArr.optJSONObject(i) ?: continue
                    val id = "${PREFIX_ANILIST}${m.optInt("id")}"
                    val titleObj = m.optJSONObject("title")
                    val eng = titleObj?.optString("english").orEmpty().takeIf { it != "null" }.orEmpty()
                    val romaji = titleObj?.optString("romaji").orEmpty().takeIf { it != "null" }.orEmpty()
                    val title = eng.ifBlank { romaji }.ifBlank { "Untitled" }
                    val rawDesc = m.optString("description", "")
                        .replace(Regex("<[^>]+>"), "")
                        .trim()
                        .ifBlank { "No description available." }
                    val coverObj = m.optJSONObject("coverImage")
                    val coverLarge = coverObj?.optString("extraLarge").orEmpty()
                        .ifBlank { coverObj?.optString("large").orEmpty() }
                    val coverMed = coverObj?.optString("large").orEmpty().ifBlank { coverLarge }
                    val genresArr = m.optJSONArray("genres") ?: JSONArray()
                    val genres = (0 until genresArr.length()).mapNotNull { idx ->
                        genresArr.optString(idx).takeIf { it.isNotBlank() }
                    }
                    val score = if (m.isNull("averageScore")) null else m.optDouble("averageScore") / 10.0
                    val origin = m.optString("countryOfOrigin", "JP").lowercase()
                    val origLang = when (origin) {
                        "kr" -> "ko"
                        "cn", "tw" -> "zh"
                        else -> "ja"
                    }
                    val comic = Comic(
                        id = id,
                        source = ComicSourceType.ANILIST,
                        title = title,
                        altTitle = romaji,
                        description = rawDesc,
                        contentRating = "safe",
                        status = normalizeStatus(m.optString("status")),
                        year = m.optJSONObject("startDate")?.optInt("year")?.takeIf { it > 0 },
                        tags = if (genres.isNotEmpty()) listOf(TagGroup("Genre", genres)) else emptyList(),
                        flatTags = genres,
                        coverImageUrl = coverMed,
                        coverLargeUrl = coverLarge,
                        originalLanguage = origLang,
                        averageRating = score,
                        bayesianRating = score,
                        follows = m.optInt("popularity", 0)
                    )
                    cache[comic.id] = comic
                    list += comic
                }
                list
            }
        }
    }

    // ==================== Jikan (MyAnimeList REST API) ====================

    suspend fun fetchJikanTop(page: Int = 1, limit: Int = 20): Result<List<Comic>> =
        fetchJikanUrl("https://api.jikan.moe/v4/top/manga?page=$page&limit=$limit&sfw=true")

    suspend fun searchJikan(query: String, page: Int = 1, limit: Int = 20): Result<List<Comic>> {
        val url = if (query.isBlank()) {
            "https://api.jikan.moe/v4/top/manga?page=$page&limit=$limit&sfw=true"
        } else {
            val q = URLEncoder.encode(query.trim(), "UTF-8")
            "https://api.jikan.moe/v4/manga?q=$q&page=$page&limit=$limit&sfw=true&order_by=members&sort=desc"
        }
        return fetchJikanUrl(url)
    }

    private suspend fun fetchJikanUrl(url: String): Result<List<Comic>> = withContext(Dispatchers.IO) {
        runCatching {
            val req = Request.Builder()
                .url(url)
                .header("Accept", "application/json")
                .build()

            okHttpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) error("Jikan HTTP ${resp.code}")
                val body = resp.body?.string() ?: error("Empty Jikan response")
                val dataArr = JSONObject(body).optJSONArray("data") ?: JSONArray()
                val list = mutableListOf<Comic>()
                for (i in 0 until dataArr.length()) {
                    val m = dataArr.optJSONObject(i) ?: continue
                    val id = "${PREFIX_JIKAN}${m.optInt("mal_id")}"
                    val title = m.optString("title_english").takeIf { it.isNotBlank() && it != "null" }
                        ?: m.optString("title", "Untitled")
                    val altTitle = m.optString("title", "")
                    val synopsis = m.optString("synopsis", "").takeIf { it.isNotBlank() && it != "null" }
                        ?: "No description available."
                    val jpg = m.optJSONObject("images")?.optJSONObject("jpg")
                    val thumb = jpg?.optString("image_url").orEmpty()
                    val large = jpg?.optString("large_image_url").orEmpty().ifBlank { thumb }
                    val genresArr = m.optJSONArray("genres") ?: JSONArray()
                    val genres = (0 until genresArr.length()).mapNotNull { idx ->
                        genresArr.optJSONObject(idx)?.optString("name")?.takeIf { it.isNotBlank() }
                    }
                    val authorsArr = m.optJSONArray("authors") ?: JSONArray()
                    val authors = (0 until authorsArr.length()).mapNotNull { idx ->
                        authorsArr.optJSONObject(idx)?.optString("name")?.takeIf { it.isNotBlank() }
                    }
                    val score = if (m.isNull("score")) null else m.optDouble("score")
                    val type = m.optString("type", "Manga").lowercase()
                    if (type.contains("novel")) continue
                    val origLang = when {
                        "manhwa" in type -> "ko"
                        "manhua" in type -> "zh"
                        else -> "ja"
                    }
                    val comic = Comic(
                        id = id,
                        source = ComicSourceType.JIKAN,
                        title = title,
                        altTitle = altTitle,
                        description = synopsis,
                        contentRating = "safe",
                        status = normalizeStatus(m.optString("status")),
                        tags = if (genres.isNotEmpty()) listOf(TagGroup("Genre", genres)) else emptyList(),
                        flatTags = genres,
                        coverImageUrl = thumb,
                        coverLargeUrl = large,
                        authors = authors,
                        originalLanguage = origLang,
                        averageRating = score,
                        bayesianRating = score,
                        follows = m.optInt("members", 0)
                    )
                    cache[comic.id] = comic
                    list += comic
                }
                list
            }
        }
    }

    // ==================== Kitsu API ====================

    suspend fun fetchKitsuTrending(offset: Int = 0, limit: Int = 20): Result<List<Comic>> =
        fetchKitsuUrl("https://kitsu.io/api/edge/manga?page[limit]=$limit&page[offset]=$offset&sort=-userCount")

    suspend fun searchKitsu(query: String, offset: Int = 0, limit: Int = 20): Result<List<Comic>> {
        val url = if (query.isBlank()) {
            "https://kitsu.io/api/edge/manga?page[limit]=$limit&page[offset]=$offset&sort=-userCount"
        } else {
            val q = URLEncoder.encode(query.trim(), "UTF-8")
            "https://kitsu.io/api/edge/manga?filter[text]=$q&page[limit]=$limit&page[offset]=$offset"
        }
        return fetchKitsuUrl(url)
    }

    private suspend fun fetchKitsuUrl(url: String): Result<List<Comic>> = withContext(Dispatchers.IO) {
        runCatching {
            val req = Request.Builder()
                .url(url)
                .header("Accept", "application/vnd.api+json")
                .build()

            okHttpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) error("Kitsu HTTP ${resp.code}")
                val body = resp.body?.string() ?: error("Empty Kitsu response")
                val dataArr = JSONObject(body).optJSONArray("data") ?: JSONArray()
                val list = mutableListOf<Comic>()
                for (i in 0 until dataArr.length()) {
                    val m = dataArr.optJSONObject(i) ?: continue
                    val id = "${PREFIX_KITSU}${m.optString("id")}"
                    val attrs = m.optJSONObject("attributes") ?: continue
                    val titles = attrs.optJSONObject("titles")
                    val title = attrs.optString("canonicalTitle")
                        .takeIf { it.isNotBlank() && it != "null" }
                        ?: titles?.optString("en").orEmpty()
                        .ifBlank { "Untitled" }
                    val alt = titles?.optString("en_jp").orEmpty()
                    val synopsis = attrs.optString("synopsis", "").takeIf { it.isNotBlank() && it != "null" }
                        ?: "No description available."
                    val poster = attrs.optJSONObject("posterImage")
                    val thumb = poster?.optString("small").orEmpty()
                        .ifBlank { poster?.optString("medium").orEmpty() }
                    val large = poster?.optString("large").orEmpty().ifBlank { thumb }
                    val ratingStr = attrs.optString("averageRating", "")
                    val score = ratingStr.toDoubleOrNull()?.div(10.0)
                    val subtype = attrs.optString("subtype", "manga").lowercase()
                    if (subtype.contains("novel")) continue
                    val origLang = when (subtype) {
                        "manhwa" -> "ko"
                        "manhua" -> "zh"
                        else -> "ja"
                    }
                    val comic = Comic(
                        id = id,
                        source = ComicSourceType.KITSU,
                        title = title,
                        altTitle = alt,
                        description = synopsis,
                        contentRating = "safe",
                        status = normalizeStatus(attrs.optString("status")),
                        flatTags = listOf(subtype.replaceFirstChar { it.uppercase() }),
                        coverImageUrl = thumb,
                        coverLargeUrl = large,
                        originalLanguage = origLang,
                        averageRating = score,
                        bayesianRating = score,
                        follows = attrs.optInt("userCount", 0)
                    )
                    cache[comic.id] = comic
                    list += comic
                }
                list
            }
        }
    }

    private fun normalizeStatus(raw: String): String {
        return when {
            raw.contains("finished", ignoreCase = true) || raw.contains("complete", ignoreCase = true) -> "completed"
            raw.contains("hiatus", ignoreCase = true) -> "hiatus"
            raw.contains("cancel", ignoreCase = true) -> "cancelled"
            else -> "ongoing"
        }
    }
}
