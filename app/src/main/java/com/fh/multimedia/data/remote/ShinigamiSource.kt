package com.fh.multimedia.data.remote

import com.fh.multimedia.data.model.Chapter
import com.fh.multimedia.data.model.ChapterPages
import com.fh.multimedia.data.model.Comic
import com.fh.multimedia.data.model.ComicSourceType
import com.fh.multimedia.data.model.TagGroup
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap

/**
 * Indonesian comic source powered by the live Shinigami JSON API (`https://api.shinigami.io`).
 * Supports latest/project listing, search, full detail, chapter listing, and high-res CDN pages.
 */
class ShinigamiSource(
    private val okHttpClient: OkHttpClient
) {
    companion object {
        const val PREFIX = "shinigami::"
        const val PREFIX_CH = "shinigami_ch::"

        private const val API_BASE = "https://api.shinigami.io/v1"
        private const val ORIGIN = "https://08.shinigami.asia"
        private const val REFERER = "https://08.shinigami.asia/"
        private const val UA =
            "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/126.0.0.0 Mobile Safari/537.36"

        fun isShinigamiComicId(id: String): Boolean = id.startsWith(PREFIX)
        fun isShinigamiChapterId(id: String): Boolean = id.startsWith(PREFIX_CH)
    }

    private val detailCache = ConcurrentHashMap<String, Pair<Comic, List<Chapter>>>()

    suspend fun fetchLatest(page: Int = 1, pageSize: Int = 24): Result<List<Comic>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val url = "$API_BASE/manga/list?type=project&page=$page&page_size=$pageSize" +
                    "&sort=latest&sort_order=desc"
                parseMangaList(getJson(url).optJSONArray("data"))
            }
        }

    suspend fun fetchPopular(page: Int = 1, pageSize: Int = 24): Result<List<Comic>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val url = "$API_BASE/manga/list?page=$page&page_size=$pageSize" +
                    "&sort=popularity&sort_order=desc"
                parseMangaList(getJson(url).optJSONArray("data"))
            }
        }

    suspend fun search(query: String, page: Int = 1, pageSize: Int = 24): Result<List<Comic>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val clean = query.trim()
                if (clean.isEmpty()) return@runCatching fetchLatest(page, pageSize).getOrElse { emptyList() }
                val enc = URLEncoder.encode(clean, "UTF-8")
                val url = "$API_BASE/manga/list?q=$enc&page=$page&page_size=$pageSize"
                parseMangaList(getJson(url).optJSONArray("data"))
            }
        }

    suspend fun fetchDetailAndChapters(comicId: String): Result<Pair<Comic, List<Chapter>>> =
        withContext(Dispatchers.IO) {
            runCatching {
                detailCache[comicId]?.let { return@runCatching it }
                val mangaId = comicId.removePrefix(PREFIX).trim()
                val detailJson = getJson("$API_BASE/manga/detail/$mangaId").optJSONObject("data")
                    ?: error("Detail komik Shinigami tidak ditemukan")
                val comic = mapComicObject(detailJson)

                val chJson = getJson(
                    "$API_BASE/chapter/$mangaId/list?page=1&page_size=200&sort_by=chapter_number&sort_order=desc"
                )
                val chArr = chJson.optJSONArray("data") ?: JSONArray()
                val chapters = (0 until chArr.length()).mapNotNull { i ->
                    val ch = chArr.optJSONObject(i) ?: return@mapNotNull null
                    val cid = ch.optString("chapter_id").trim().ifBlank { return@mapNotNull null }
                    val numRaw = ch.opt("chapter_number")?.toString()?.trim().orEmpty()
                        .removeSuffix(".0")
                    val chTitle = ch.optString("chapter_title").trim()
                        .ifBlank { if (numRaw.isNotBlank()) "Chapter $numRaw" else "Chapter" }
                    val release = ch.optString("release_date").trim()
                    Chapter(
                        id = "$PREFIX_CH$cid",
                        mangaId = comicId,
                        chapter = numRaw.ifBlank { (chArr.length() - i).toString() },
                        title = chTitle,
                        translatedLanguage = "id",
                        publishAt = release,
                        readableAt = release
                    )
                }

                Pair(comic, chapters).also { detailCache[comicId] = it }
            }
        }

    suspend fun fetchChapterPages(chapterId: String): Result<ChapterPages> =
        withContext(Dispatchers.IO) {
            runCatching {
                val cid = chapterId.removePrefix(PREFIX_CH).trim()
                val data = getJson("$API_BASE/chapter/detail/$cid").optJSONObject("data")
                    ?: error("Halaman chapter Shinigami tidak ditemukan")
                val baseUrl = data.optString("base_url").trimEnd('/')
                val baseUrlLow = data.optString("base_url_low").trimEnd('/').ifBlank { baseUrl }
                val chapterObj = data.optJSONObject("chapter") ?: JSONObject()
                val path = chapterObj.optString("path").trim()
                val files = chapterObj.optJSONArray("data") ?: JSONArray()
                val lowFiles = chapterObj.optJSONArray("data_saver") ?: files

                val fullUrls = (0 until files.length()).mapNotNull { idx ->
                    val file = files.optString(idx).trim()
                    if (file.isBlank()) null else "$baseUrl$path$file"
                }
                val saverUrls = (0 until lowFiles.length()).mapNotNull { idx ->
                    val file = lowFiles.optString(idx).trim()
                    if (file.isBlank()) null else "$baseUrlLow$path$file"
                }
                ChapterPages(
                    chapterId = chapterId,
                    dataUrls = fullUrls,
                    dataSaverUrls = saverUrls.ifEmpty { fullUrls }
                )
            }
        }

    private fun parseMangaList(arr: JSONArray?): List<Comic> {
        if (arr == null) return emptyList()
        return (0 until arr.length()).mapNotNull { idx ->
            val obj = arr.optJSONObject(idx) ?: return@mapNotNull null
            runCatching { mapComicObject(obj) }.getOrNull()
        }
    }

    private fun mapComicObject(obj: JSONObject): Comic {
        val rawId = obj.optString("manga_id").ifBlank { obj.optString("id") }.trim()
        val comicId = "$PREFIX$rawId"
        val title = obj.optString("title").trim().ifBlank { "Tanpa Judul" }
        val altTitle = obj.optString("alternative_title").trim()
        val description = obj.optString("description").trim()
            .ifBlank { "Komik bahasa Indonesia dari Shinigami." }
        val coverPortrait = obj.optString("cover_portrait_url").trim()
        val coverMain = obj.optString("cover_image_url").trim()
        val cover = coverPortrait.ifBlank { coverMain }
        val statusCode = obj.optInt("status", 1)
        val status = when (statusCode) {
            1 -> "ongoing"
            2 -> "completed"
            3 -> "hiatus"
            else -> "ongoing"
        }
        val year = obj.optString("release_year").toIntOrNull()
        val rating = obj.optDouble("user_rate", Double.NaN).takeIf { !it.isNaN() && it > 0.0 }
        val latestCh = obj.opt("latest_chapter_number")?.toString()?.trim()
            ?.removeSuffix(".0")
            ?.takeIf { it.isNotBlank() && it != "null" }
        val country = obj.optString("country_id").lowercase()
        val origLang = when {
            country.contains("kr") -> "ko"
            country.contains("cn") || country.contains("zh") -> "zh"
            else -> "ja"
        }
        val taxonomy = obj.optJSONObject("taxonomy")
        val genreList = buildList {
            val gArr = taxonomy?.optJSONArray("Genre")
            if (gArr != null) {
                (0 until gArr.length()).forEach { i ->
                    val name = gArr.optJSONObject(i)?.optString("name")?.trim().orEmpty()
                    if (name.isNotBlank()) add(name)
                }
            }
        }
        val authorList = buildList {
            val aArr = taxonomy?.optJSONArray("Author")
            if (aArr != null) {
                (0 until aArr.length()).forEach { i ->
                    val name = aArr.optJSONObject(i)?.optString("name")?.trim().orEmpty()
                    if (name.isNotBlank()) add(name)
                }
            }
        }

        return Comic(
            id = comicId,
            source = ComicSourceType.SHINIGAMI,
            title = title,
            altTitle = altTitle,
            description = description,
            contentRating = "safe",
            status = status,
            year = year,
            updatedAt = obj.optString("updated_at").trim(),
            tags = if (genreList.isNotEmpty()) listOf(TagGroup("Genre", genreList)) else emptyList(),
            flatTags = genreList,
            coverImageUrl = cover,
            coverLargeUrl = coverPortrait.ifBlank { coverMain },
            authors = authorList,
            availableTranslatedLanguages = listOf("id"),
            latestUploadedChapter = latestCh,
            originalLanguage = origLang,
            averageRating = rating,
            follows = obj.optInt("bookmark_count", 0)
        )
    }

    private fun getJson(url: String): JSONObject {
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", UA)
            .header("Accept", "application/json")
            .header("Origin", ORIGIN)
            .header("Referer", REFERER)
            .build()
        okHttpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) {
                error("HTTP ${resp.code} dari Shinigami API")
            }
            val body = resp.body?.string().orEmpty()
            return JSONObject(body)
        }
    }
}
