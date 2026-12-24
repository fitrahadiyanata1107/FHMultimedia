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
import org.jsoup.Jsoup
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap

/**
 * Indonesian comic sources (BacaKomik & KomikIndo) inspired by komikstream & onlasdan.
 * Uses Sankavollerei JSON API with resilient komikindo.ch HTML fallback.
 */
class SankaComicSources(
    private val okHttpClient: OkHttpClient
) {
    companion object {
        const val PREFIX_BACAKOMIK = "bacakomik::"
        const val PREFIX_BACAKOMIK_CH = "bacakomik_ch::"
        const val PREFIX_KOMIKINDO = "komikindo::"
        const val PREFIX_KOMIKINDO_CH = "komikindo_ch::"

        private const val BACAKOMIK_API = "https://www.sankavollerei.web.id/comic/bacakomik"
        private const val KOMIKINDO_API = "https://www.sankavollerei.web.id/comic/komikindo"
        private const val KOMIKINDO_WEB = "https://komikindo.ch"

        fun isBacaKomikComicId(id: String): Boolean = id.startsWith(PREFIX_BACAKOMIK)
        fun isBacaKomikChapterId(id: String): Boolean = id.startsWith(PREFIX_BACAKOMIK_CH)
        fun isKomikIndoComicId(id: String): Boolean = id.startsWith(PREFIX_KOMIKINDO)
        fun isKomikIndoChapterId(id: String): Boolean = id.startsWith(PREFIX_KOMIKINDO_CH)
    }

    private val detailCache = ConcurrentHashMap<String, Pair<Comic, List<Chapter>>>()

    // ==================== BacaKomik ====================

    suspend fun fetchBacaKomikLatest(): Result<List<Comic>> = withContext(Dispatchers.IO) {
        runCatching {
            val json = getJson("$BACAKOMIK_API/latest")
            parseBacaKomikList(json.optJSONArray("komikList"))
        }
    }

    suspend fun fetchBacaKomikPopular(): Result<List<Comic>> = withContext(Dispatchers.IO) {
        runCatching {
            val json = getJson("$BACAKOMIK_API/populer")
            parseBacaKomikList(json.optJSONArray("komikList"))
        }
    }

    suspend fun searchBacaKomik(query: String): Result<List<Comic>> = withContext(Dispatchers.IO) {
        runCatching {
            val clean = query.trim()
            if (clean.isEmpty()) return@runCatching fetchBacaKomikLatest().getOrElse { emptyList() }
            val encoded = URLEncoder.encode(clean, "UTF-8").replace("+", "%20")
            val json = getJson("$BACAKOMIK_API/search/$encoded")
            parseBacaKomikList(json.optJSONArray("komikList"))
        }
    }

    suspend fun fetchBacaKomikDetail(comicId: String): Result<Pair<Comic, List<Chapter>>> =
        withContext(Dispatchers.IO) {
            runCatching {
                detailCache[comicId]?.let { return@runCatching it }
                val slug = comicId.removePrefix(PREFIX_BACAKOMIK).trim('/')
                val json = getJson("$BACAKOMIK_API/detail/$slug")
                val detail = json.optJSONObject("detail") ?: json.optJSONObject("data") ?: json

                val title = detail.optString("title").trim()
                    .ifBlank { slug.replace('-', ' ').replaceFirstChar { it.uppercase() } }
                val cover = normalizeImageUrl(detail.optString("cover").ifBlank { detail.optString("image") })
                val altTitle = detail.optString("otherTitle").trim()
                val synopsis = detail.optString("synopsis").trim()
                    .ifBlank { "Komik bahasa Indonesia dari BacaKomik." }
                val typeRaw = detail.optString("type").trim()
                val author = detail.optString("author").trim()
                val statusRaw = detail.optString("status").trim()
                val genres = parseGenres(detail.opt("genres"))
                val origLang = inferOriginalLanguage(typeRaw)

                val chArray = detail.optJSONArray("chapters") ?: json.optJSONArray("chapters") ?: JSONArray()
                val chapters = buildList {
                    for (i in 0 until chArray.length()) {
                        val ch = chArray.optJSONObject(i) ?: continue
                        val chSlug = ch.optString("slug").trim('/').ifBlank { continue }
                        val chTitle = ch.optString("title").trim()
                            .ifBlank { "Chapter ${extractChapterNumber("", chSlug)}" }
                        val chNum = extractChapterNumber(chTitle, chSlug)
                        val date = ch.optString("date").trim().ifBlank { ch.optString("releaseTime").trim() }
                        add(
                            Chapter(
                                id = "$PREFIX_BACAKOMIK_CH$chSlug",
                                mangaId = comicId,
                                chapter = chNum,
                                title = chTitle,
                                pageCount = 0,
                                translatedLanguage = "id",
                                publishAt = date,
                                scanlationGroup = "BacaKomik"
                            )
                        )
                    }
                }.distinctBy { it.id }

                val comic = Comic(
                    id = comicId,
                    source = ComicSourceType.BACAKOMIK,
                    title = title,
                    altTitle = altTitle,
                    description = synopsis,
                    contentRating = "safe",
                    status = normalizeStatus(statusRaw),
                    tags = if (genres.isNotEmpty()) listOf(TagGroup("Genre", genres)) else emptyList(),
                    flatTags = genres,
                    coverImageUrl = cover,
                    coverLargeUrl = cover,
                    authors = if (author.isNotBlank()) listOf(author) else emptyList(),
                    availableTranslatedLanguages = listOf("id"),
                    latestUploadedChapter = chapters.firstOrNull()?.chapter,
                    originalLanguage = origLang
                )

                val result = comic to chapters
                detailCache[comicId] = result
                result
            }
        }

    suspend fun fetchBacaKomikChapterPages(chapterId: String): Result<ChapterPages> =
        withContext(Dispatchers.IO) {
            runCatching {
                val slug = chapterId.removePrefix(PREFIX_BACAKOMIK_CH).trim('/')
                val json = getJson("$BACAKOMIK_API/chapter/$slug")
                val imagesArr = json.optJSONArray("images")
                    ?: json.optJSONObject("data")?.optJSONArray("images")
                    ?: JSONArray()
                val urls = extractImageUrls(imagesArr)
                ChapterPages(
                    chapterId = chapterId,
                    dataUrls = urls,
                    dataSaverUrls = urls
                )
            }
        }

    // ==================== KomikIndo ====================

    suspend fun fetchKomikIndoLatest(): Result<List<Comic>> = withContext(Dispatchers.IO) {
        runCatching {
            val json = getJson("$KOMIKINDO_API/latest")
            parseKomikIndoList(json.optJSONArray("komikList"))
        }
    }

    suspend fun searchKomikIndo(query: String): Result<List<Comic>> = withContext(Dispatchers.IO) {
        runCatching {
            val clean = query.trim()
            if (clean.isEmpty()) return@runCatching fetchKomikIndoLatest().getOrElse { emptyList() }
            val encoded = URLEncoder.encode(clean, "UTF-8").replace("+", "%20")
            val jsonResult = runCatching {
                val json = getJson("$KOMIKINDO_API/search/$encoded")
                parseKomikIndoList(json.optJSONArray("komikList"))
            }.getOrNull()
            if (!jsonResult.isNullOrEmpty()) return@runCatching jsonResult

            // HTML fallback inspired by onlasdan KomikindoParser
            searchKomikIndoHtml(clean)
        }
    }

    suspend fun fetchKomikIndoDetail(comicId: String): Result<Pair<Comic, List<Chapter>>> =
        withContext(Dispatchers.IO) {
            runCatching {
                detailCache[comicId]?.let { return@runCatching it }
                val slug = comicId.removePrefix(PREFIX_KOMIKINDO).trim('/')
                val json = getJson("$KOMIKINDO_API/detail/$slug")
                val data = json.optJSONObject("data") ?: json.optJSONObject("detail") ?: json
                val info = data.optJSONObject("detail") ?: data

                val title = data.optString("title").trim()
                    .ifBlank { slug.replace('-', ' ').replaceFirstChar { it.uppercase() } }
                val cover = normalizeImageUrl(data.optString("image").ifBlank { data.optString("cover") })
                val altTitle = info.optString("alternativeTitle").trim()
                val synopsis = data.optString("description").trim()
                    .ifBlank { data.optString("synopsis").trim() }
                    .ifBlank { "Komik bahasa Indonesia dari KomikIndo." }
                val typeRaw = info.optString("type").trim()
                val author = info.optString("author").trim()
                val statusRaw = info.optString("status").trim()
                val genres = parseGenres(data.opt("genres"))
                val origLang = inferOriginalLanguage(typeRaw)

                val chArray = data.optJSONArray("chapters") ?: json.optJSONArray("chapters") ?: JSONArray()
                val chapters = buildList {
                    for (i in 0 until chArray.length()) {
                        val ch = chArray.optJSONObject(i) ?: continue
                        val chSlug = ch.optString("slug").trim('/').ifBlank { continue }
                        val chTitle = ch.optString("title").trim()
                            .ifBlank { "Chapter ${extractChapterNumber("", chSlug)}" }
                        val chNum = extractChapterNumber(chTitle, chSlug)
                        val date = ch.optString("releaseTime").trim().ifBlank { ch.optString("date").trim() }
                        add(
                            Chapter(
                                id = "$PREFIX_KOMIKINDO_CH$chSlug",
                                mangaId = comicId,
                                chapter = chNum,
                                title = chTitle,
                                pageCount = 0,
                                translatedLanguage = "id",
                                publishAt = date,
                                scanlationGroup = "KomikIndo"
                            )
                        )
                    }
                }.distinctBy { it.id }

                val comic = Comic(
                    id = comicId,
                    source = ComicSourceType.KOMIKINDO,
                    title = title,
                    altTitle = altTitle,
                    description = synopsis,
                    contentRating = "safe",
                    status = normalizeStatus(statusRaw),
                    tags = if (genres.isNotEmpty()) listOf(TagGroup("Genre", genres)) else emptyList(),
                    flatTags = genres,
                    coverImageUrl = cover,
                    coverLargeUrl = cover,
                    authors = if (author.isNotBlank()) listOf(author) else emptyList(),
                    availableTranslatedLanguages = listOf("id"),
                    latestUploadedChapter = chapters.firstOrNull()?.chapter,
                    originalLanguage = origLang
                )

                val result = comic to chapters
                detailCache[comicId] = result
                result
            }
        }

    suspend fun fetchKomikIndoChapterPages(chapterId: String): Result<ChapterPages> =
        withContext(Dispatchers.IO) {
            runCatching {
                val slug = chapterId.removePrefix(PREFIX_KOMIKINDO_CH).trim('/')
                val json = getJson("$KOMIKINDO_API/chapter/$slug")
                val imagesArr = json.optJSONObject("data")?.optJSONArray("images")
                    ?: json.optJSONArray("images")
                    ?: JSONArray()
                val urls = extractImageUrls(imagesArr)
                ChapterPages(
                    chapterId = chapterId,
                    dataUrls = urls,
                    dataSaverUrls = urls
                )
            }
        }

    // ==================== Parsing Helpers ====================

    private fun parseBacaKomikList(array: JSONArray?): List<Comic> {
        if (array == null) return emptyList()
        return buildList {
            for (i in 0 until array.length()) {
                val item = array.optJSONObject(i) ?: continue
                val slug = item.optString("slug").trim('/').ifBlank { continue }
                val title = item.optString("title").trim().ifBlank { continue }
                val cover = normalizeImageUrl(item.optString("cover").ifBlank { item.optString("image") })
                val typeRaw = item.optString("type").trim()
                val latestCh = item.optString("chapter").trim().ifBlank { null }
                val ratingStr = item.optString("rating").trim()
                val date = item.optString("date").trim()
                val tags = buildList {
                    if (typeRaw.isNotBlank()) add(typeRaw)
                    if (ratingStr.isNotBlank()) add("Rating $ratingStr")
                }
                add(
                    Comic(
                        id = "$PREFIX_BACAKOMIK$slug",
                        source = ComicSourceType.BACAKOMIK,
                        title = title,
                        description = if (latestCh != null) "$latestCh • BacaKomik (Bahasa Indonesia)" else "Komik Bahasa Indonesia (BacaKomik)",
                        contentRating = "safe",
                        status = "ongoing",
                        flatTags = tags,
                        coverImageUrl = cover,
                        coverLargeUrl = cover,
                        availableTranslatedLanguages = listOf("id"),
                        latestUploadedChapter = latestCh?.let { extractChapterNumber(it, slug) },
                        originalLanguage = inferOriginalLanguage(typeRaw),
                        updatedAt = date,
                        averageRating = ratingStr.toDoubleOrNull()
                    )
                )
            }
        }.distinctBy { it.id }
    }

    private fun parseKomikIndoList(array: JSONArray?): List<Comic> {
        if (array == null) return emptyList()
        return buildList {
            for (i in 0 until array.length()) {
                val item = array.optJSONObject(i) ?: continue
                val slug = item.optString("slug").trim('/').ifBlank { continue }
                val title = item.optString("title").trim().ifBlank { continue }
                val cover = normalizeImageUrl(item.optString("image").ifBlank { item.optString("cover") })
                val typeRaw = item.optString("type").trim()
                val ratingStr = item.optString("rating").trim()
                val firstCh = item.optJSONArray("chapters")?.optJSONObject(0)
                val latestTitle = firstCh?.optString("title")?.trim().orEmpty()
                val updated = firstCh?.optString("date")?.trim().orEmpty()
                val tags = buildList {
                    if (typeRaw.isNotBlank()) add(typeRaw)
                    if (ratingStr.isNotBlank()) add("Rating $ratingStr")
                }
                add(
                    Comic(
                        id = "$PREFIX_KOMIKINDO$slug",
                        source = ComicSourceType.KOMIKINDO,
                        title = title,
                        description = if (latestTitle.isNotBlank()) "$latestTitle • KomikIndo (Bahasa Indonesia)" else "Komik Bahasa Indonesia (KomikIndo)",
                        contentRating = "safe",
                        status = "ongoing",
                        flatTags = tags,
                        coverImageUrl = cover,
                        coverLargeUrl = cover,
                        availableTranslatedLanguages = listOf("id"),
                        latestUploadedChapter = latestTitle.takeIf { it.isNotBlank() }?.let { extractChapterNumber(it, slug) },
                        originalLanguage = inferOriginalLanguage(typeRaw),
                        updatedAt = updated,
                        averageRating = ratingStr.toDoubleOrNull()
                    )
                )
            }
        }.distinctBy { it.id }
    }

    private fun searchKomikIndoHtml(query: String): List<Comic> {
        val encoded = URLEncoder.encode(query, "UTF-8")
        val doc = fetchDoc("$KOMIKINDO_WEB/?s=$encoded")
        return doc.select(".film-list .animepost, .listupd .animepost").mapNotNull { el ->
            val link = el.selectFirst("a[href*='/komik/']") ?: el.selectFirst("a") ?: return@mapNotNull null
            val href = link.attr("href").trim()
            val slug = href.substringAfter("/komik/").substringBefore("?").trim('/').ifBlank { return@mapNotNull null }
            val title = el.selectFirst(".tt h4, .tt, h4")?.text()?.trim()
                ?: link.attr("title").trim()
            if (title.isBlank()) return@mapNotNull null
            val img = el.selectFirst("img")?.let {
                normalizeImageUrl(it.attr("data-src").ifBlank { it.attr("src") })
            }.orEmpty()
            val typeRaw = el.selectFirst(".typeflag")?.text()?.trim().orEmpty()
            Comic(
                id = "$PREFIX_KOMIKINDO$slug",
                source = ComicSourceType.KOMIKINDO,
                title = title,
                description = "Komik Bahasa Indonesia (KomikIndo)",
                contentRating = "safe",
                status = "ongoing",
                flatTags = listOfNotNull(typeRaw.ifBlank { null }),
                coverImageUrl = img,
                coverLargeUrl = img,
                availableTranslatedLanguages = listOf("id"),
                originalLanguage = inferOriginalLanguage(typeRaw)
            )
        }.distinctBy { it.id }
    }

    private fun extractImageUrls(array: JSONArray): List<String> {
        val urls = mutableListOf<String>()
        for (i in 0 until array.length()) {
            when (val item = array.opt(i)) {
                is String -> normalizeImageUrl(item).takeIf { it.isNotBlank() }?.let(urls::add)
                is JSONObject -> {
                    val u = item.optString("url").ifBlank { item.optString("src") }
                    normalizeImageUrl(u).takeIf { it.isNotBlank() }?.let(urls::add)
                }
            }
        }
        return urls.distinct()
    }

    private fun parseGenres(raw: Any?): List<String> {
        val arr = raw as? JSONArray ?: return emptyList()
        return buildList {
            for (i in 0 until arr.length()) {
                when (val item = arr.opt(i)) {
                    is String -> item.trim().takeIf { it.isNotBlank() }?.let(::add)
                    is JSONObject -> item.optString("name").trim().takeIf { it.isNotBlank() }?.let(::add)
                }
            }
        }.distinct()
    }

    private fun getJson(url: String): JSONObject {
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/126.0.0.0 Mobile Safari/537.36")
            .header("Accept", "application/json,text/plain,*/*")
            .build()
        okHttpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) error("HTTP ${response.code} on $url")
            val body = response.body?.string() ?: error("Empty JSON from $url")
            return JSONObject(body)
        }
    }

    private fun fetchDoc(url: String): org.jsoup.nodes.Document {
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/126.0.0.0 Mobile Safari/537.36")
            .header("Referer", "$KOMIKINDO_WEB/")
            .build()
        okHttpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) error("HTTP ${response.code} on $url")
            val html = response.body?.string() ?: error("Empty HTML from $url")
            return Jsoup.parse(html, KOMIKINDO_WEB)
        }
    }

    private fun normalizeImageUrl(raw: String): String {
        val clean = raw.trim()
        return when {
            clean.isBlank() -> ""
            clean.startsWith("//") -> "https:$clean"
            else -> clean
        }
    }

    private fun extractChapterNumber(title: String, slug: String): String {
        Regex("(?i)(?:chapter|ch\\.?)\\s*([0-9]+(?:[._-][0-9]+)?)").find(title)?.groupValues?.getOrNull(1)?.let {
            return it.replace('_', '.').replace('-', '.')
        }
        Regex("([0-9]+(?:-[0-9]+)?)$").find(slug)?.groupValues?.getOrNull(1)?.let {
            return it.replace('-', '.')
        }
        return title.ifBlank { "1" }
    }

    private fun inferOriginalLanguage(type: String): String = when (type.lowercase()) {
        "manhwa" -> "ko"
        "manhua" -> "zh"
        else -> "ja"
    }

    private fun normalizeStatus(raw: String): String = when {
        raw.contains("tamat", ignoreCase = true) || raw.contains("completed", ignoreCase = true) -> "completed"
        raw.contains("hiatus", ignoreCase = true) -> "hiatus"
        else -> "ongoing"
    }
}
