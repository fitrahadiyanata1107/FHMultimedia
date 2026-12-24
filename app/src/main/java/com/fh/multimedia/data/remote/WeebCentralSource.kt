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
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap

/**
 * English comic library source (WeebCentral) inspired by Mihon/Komikku/Yomihon extensions.
 * Uses clean public HTMX/HTML endpoints without Cloudflare challenges.
 */
class WeebCentralSource(
    private val okHttpClient: OkHttpClient
) {
    companion object {
        const val PREFIX_COMIC = "weebcentral::"
        const val PREFIX_CHAPTER = "weebcentral_ch::"
        private const val BASE_URL = "https://weebcentral.com"

        fun isWeebCentralComicId(id: String): Boolean = id.startsWith(PREFIX_COMIC)
        fun isWeebCentralChapterId(id: String): Boolean = id.startsWith(PREFIX_CHAPTER)
    }

    // Maps comicId -> Pair(seriesId, slug) and caches full detail+chapters
    private val detailCache = ConcurrentHashMap<String, Pair<Comic, List<Chapter>>>()

    suspend fun fetchLatest(): Result<List<Comic>> = withContext(Dispatchers.IO) {
        runCatching {
            val doc = fetchDoc("$BASE_URL/latest-updates/1")
            parseSeriesCards(doc, isLatestPage = true)
        }
    }

    suspend fun search(query: String): Result<List<Comic>> = withContext(Dispatchers.IO) {
        runCatching {
            val clean = query.trim()
            if (clean.isEmpty()) return@runCatching fetchLatest().getOrElse { emptyList() }
            val encoded = URLEncoder.encode(clean, "UTF-8")
            val doc = fetchDoc("$BASE_URL/search/data?text=$encoded&display_mode=Full+Display")
            parseSeriesCards(doc, isLatestPage = false)
        }
    }

    suspend fun fetchDetailAndChapters(comicId: String): Result<Pair<Comic, List<Chapter>>> =
        withContext(Dispatchers.IO) {
            runCatching {
                detailCache[comicId]?.let { return@runCatching it }
                val rawKey = comicId.removePrefix(PREFIX_COMIC)
                val seriesId = rawKey.substringBefore("::").trim()
                val slug = rawKey.substringAfter("::", "series").trim()

                val doc = fetchDoc("$BASE_URL/series/$seriesId/$slug")
                val title = doc.selectFirst("section h1, h1")?.text()?.trim()
                    ?.ifBlank { null }
                    ?: slug.replace('-', ' ').replaceFirstChar { it.uppercase() }

                val cover = doc.selectFirst("meta[property=og:image]")?.attr("content")?.trim()
                    ?.ifBlank { null }
                    ?: doc.selectFirst("section img[src]")?.attr("abs:src")
                    ?: ""

                val synopsis = doc.selectFirst("section ul li p.whitespace-pre-line, meta[property=og:description]")
                    ?.let { if (it.tagName() == "meta") it.attr("content") else it.text() }
                    ?.trim()
                    ?.ifBlank { null }
                    ?: "English comic series from WeebCentral."

                var status = "ongoing"
                var origLang = "ja"
                val genres = mutableListOf<String>()
                val authors = mutableListOf<String>()

                for (li in doc.select("section ul > li")) {
                    val text = li.text()
                    val label = li.selectFirst("strong")?.text()?.lowercase().orEmpty()
                    when {
                        "author" in label -> li.select("a").map { it.text().trim() }.filter { it.isNotBlank() }.forEach(authors::add)
                        "tag" in label || "genre" in label -> li.select("a").map { it.text().trim() }.filter { it.isNotBlank() }.forEach(genres::add)
                        "status" in label -> status = when {
                            text.contains("Complete", ignoreCase = true) -> "completed"
                            text.contains("Hiatus", ignoreCase = true) -> "hiatus"
                            else -> "ongoing"
                        }
                        "type" in label -> origLang = when {
                            text.contains("Manhwa", ignoreCase = true) -> "ko"
                            text.contains("Manhua", ignoreCase = true) -> "zh"
                            else -> "ja"
                        }
                    }
                }

                // Fetch full chapter list endpoint
                val chDoc = fetchDoc("$BASE_URL/series/$seriesId/full-chapter-list")
                val chapters = chDoc.select("a[href*='/chapters/']").mapNotNull { anchor ->
                    val href = anchor.attr("href").trim()
                    val chId = href.substringAfter("/chapters/").substringBefore("?").trim('/').ifBlank { return@mapNotNull null }
                    val spans = anchor.select("span")
                    val chName = spans.firstOrNull { it.hasClass("grow") }
                        ?.selectFirst("span")
                        ?.text()
                        ?.trim()
                        ?.ifBlank { null }
                        ?: anchor.text().substringBefore("Today").substringBefore("Yesterday").trim()
                    val chNum = extractChapterNumber(chName)
                    val date = anchor.selectFirst("time")?.attr("datetime")?.take(10).orEmpty()

                    Chapter(
                        id = "$PREFIX_CHAPTER$chId",
                        mangaId = comicId,
                        chapter = chNum,
                        title = chName.ifBlank { "Chapter $chNum" },
                        pageCount = 0,
                        translatedLanguage = "en",
                        publishAt = date,
                        scanlationGroup = "WeebCentral"
                    )
                }.distinctBy { it.id }

                val comic = Comic(
                    id = comicId,
                    source = ComicSourceType.WEEBCENTRAL,
                    title = title,
                    description = synopsis,
                    contentRating = "safe",
                    status = status,
                    tags = if (genres.isNotEmpty()) listOf(TagGroup("Genre", genres.distinct())) else emptyList(),
                    flatTags = genres.distinct(),
                    coverImageUrl = cover,
                    coverLargeUrl = cover,
                    authors = authors.distinct(),
                    availableTranslatedLanguages = listOf("en"),
                    latestUploadedChapter = chapters.firstOrNull()?.chapter,
                    originalLanguage = origLang
                )

                val result = comic to chapters
                detailCache[comicId] = result
                result
            }
        }

    suspend fun fetchChapterPages(chapterId: String): Result<ChapterPages> =
        withContext(Dispatchers.IO) {
            runCatching {
                val chId = chapterId.removePrefix(PREFIX_CHAPTER).trim('/')
                val doc = fetchDoc("$BASE_URL/chapters/$chId/images?is_prev=False&current_page=1&reading_style=long_strip")
                val urls = doc.select("section img[src], img[src]")
                    .mapNotNull { img ->
                        val src = img.attr("abs:src").ifBlank { img.attr("src") }.trim()
                        if (src.startsWith("http") && !src.contains("/static/", ignoreCase = true)) src else null
                    }
                    .distinct()
                ChapterPages(
                    chapterId = chapterId,
                    dataUrls = urls,
                    dataSaverUrls = urls
                )
            }
        }

    private fun parseSeriesCards(doc: Document, isLatestPage: Boolean): List<Comic> {
        val articles = doc.select("article")
        return articles.mapNotNull { article ->
            val seriesLink = article.selectFirst("a[href*='/series/']") ?: return@mapNotNull null
            val href = seriesLink.attr("href").trim()
            val afterSeries = href.substringAfter("/series/", "").substringBefore("?").trim('/')
            val parts = afterSeries.split("/")
            val seriesId = parts.getOrNull(0)?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val slug = parts.getOrNull(1)?.takeIf { it.isNotBlank() } ?: "series"

            val imgEl = article.selectFirst("img")
            val cover = imgEl?.let {
                it.attr("abs:src").ifBlank { it.attr("src") }
            }?.ifBlank {
                article.selectFirst("source[srcset]")?.attr("srcset")?.substringBefore(" ")
            }.orEmpty().let { if (it.startsWith("/")) "$BASE_URL$it" else it }

            val title = article.selectFirst("div.text-ellipsis, a.link-hover, div.font-semibold")?.text()?.trim()
                ?.ifBlank { null }
                ?: imgEl?.attr("alt")?.removeSuffix(" cover")?.trim()
                ?: slug.replace('-', ' ')
            if (title.isBlank()) return@mapNotNull null

            val latestChapterText = if (isLatestPage) {
                article.selectFirst("span:contains(Chapter), div:contains(Chapter)")?.text()?.trim()
            } else {
                article.select("div.opacity-70 span, div.text-xs span").lastOrNull()?.text()?.trim()
            }

            Comic(
                id = "$PREFIX_COMIC$seriesId::$slug",
                source = ComicSourceType.WEEBCENTRAL,
                title = title,
                description = "English comic library (WeebCentral)",
                contentRating = "safe",
                status = "ongoing",
                coverImageUrl = cover,
                coverLargeUrl = cover,
                availableTranslatedLanguages = listOf("en"),
                latestUploadedChapter = latestChapterText?.let(::extractChapterNumber)
            )
        }.distinctBy { it.id }
    }

    private fun fetchDoc(url: String): Document {
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/126.0.0.0 Mobile Safari/537.36")
            .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
            .header("Referer", "$BASE_URL/")
            .build()
        okHttpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) error("WeebCentral HTTP ${response.code}")
            val html = response.body?.string() ?: error("Empty response from WeebCentral")
            return Jsoup.parse(html, BASE_URL)
        }
    }

    private fun extractChapterNumber(text: String): String {
        Regex("([0-9]+(?:\\.[0-9]+)?)").find(text)?.groupValues?.getOrNull(1)?.let { return it }
        return text.trim().ifBlank { "1" }
    }
}
