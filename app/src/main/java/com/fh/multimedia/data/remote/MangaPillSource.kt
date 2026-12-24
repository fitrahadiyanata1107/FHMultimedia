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
 * English comic library source inspired by Kototoro / Kotatsu ecosystem (MangaPill).
 */
class MangaPillSource(
    private val okHttpClient: OkHttpClient
) {
    companion object {
        const val PREFIX_COMIC = "mangapill::"
        const val PREFIX_CHAPTER = "mangapill_ch::"
        private const val BASE_URL = "https://mangapill.com"

        fun isMangaPillComicId(id: String): Boolean = id.startsWith(PREFIX_COMIC)
        fun isMangaPillChapterId(id: String): Boolean = id.startsWith(PREFIX_CHAPTER)
    }

    private val detailCache = ConcurrentHashMap<String, Pair<Comic, List<Chapter>>>()

    suspend fun fetchLatest(): Result<List<Comic>> = withContext(Dispatchers.IO) {
        runCatching {
            val doc = fetchDoc("$BASE_URL/chapters")
            parseSearchCards(doc)
        }
    }

    suspend fun search(query: String): Result<List<Comic>> = withContext(Dispatchers.IO) {
        runCatching {
            val clean = query.trim()
            if (clean.isEmpty()) return@runCatching fetchLatest().getOrElse { emptyList() }
            val encoded = URLEncoder.encode(clean, "UTF-8")
            val doc = fetchDoc("$BASE_URL/search?q=$encoded")
            parseSearchCards(doc)
        }
    }

    suspend fun fetchDetailAndChapters(comicId: String): Result<Pair<Comic, List<Chapter>>> =
        withContext(Dispatchers.IO) {
            runCatching {
                detailCache[comicId]?.let { return@runCatching it }
                val path = comicId.removePrefix(PREFIX_COMIC).trim('/')
                val url = if (path.startsWith("http")) path else "$BASE_URL/$path"
                val doc = fetchDoc(url)

                val title = doc.selectFirst("h1")?.text()?.trim().orEmpty()
                    .ifBlank { path.substringAfterLast('/').replace('-', ' ').replaceFirstChar { it.uppercase() } }
                val cover = doc.selectFirst("img.lazy, img[data-src], img[src]")
                    ?.let { img -> img.attr("data-src").ifBlank { img.attr("src") } }
                    .orEmpty()
                val desc = doc.selectFirst("p.text-sm.text--secondary, meta[name=description]")
                    ?.let { if (it.tagName() == "meta") it.attr("content") else it.text() }
                    ?.trim()
                    .orEmpty()
                    .ifBlank { "English comic series from MangaPill." }

                val genres = doc.select("a[href*='genre=']")
                    .map { it.text().trim() }
                    .filter { it.isNotBlank() }
                    .distinct()

                val statusText = doc.select("div.grid div").firstOrNull { it.text().contains("Status", ignoreCase = true) }
                    ?.text().orEmpty()
                val status = when {
                    statusText.contains("publishing", ignoreCase = true) -> "ongoing"
                    statusText.contains("finished", ignoreCase = true) -> "completed"
                    else -> "ongoing"
                }

                val chapters = doc.select("#chapters a[href*='/chapters/'], a[href*='/chapters/']")
                    .mapNotNull { anchor ->
                        val href = anchor.attr("href").trim().removePrefix(BASE_URL).trim('/')
                        if (!href.startsWith("chapters/")) return@mapNotNull null
                        val chTitle = anchor.text().trim().ifBlank { anchor.attr("title").trim() }
                        val chNum = extractChapterNumber(chTitle, href)
                        Chapter(
                            id = "$PREFIX_CHAPTER$href",
                            mangaId = comicId,
                            chapter = chNum,
                            title = chTitle.ifBlank { "Chapter $chNum" },
                            pageCount = 0,
                            translatedLanguage = "en",
                            scanlationGroup = "MangaPill"
                        )
                    }
                    .distinctBy { it.id }

                val comic = Comic(
                    id = comicId,
                    source = ComicSourceType.MANGAPILL,
                    title = title,
                    description = desc,
                    contentRating = "safe",
                    status = status,
                    tags = if (genres.isNotEmpty()) listOf(TagGroup("Genre", genres)) else emptyList(),
                    flatTags = genres,
                    coverImageUrl = cover,
                    coverLargeUrl = cover,
                    availableTranslatedLanguages = listOf("en"),
                    latestUploadedChapter = chapters.firstOrNull()?.chapter
                )
                val pair = comic to chapters
                detailCache[comicId] = pair
                pair
            }
        }

    suspend fun fetchChapterPages(chapterId: String): Result<ChapterPages> =
        withContext(Dispatchers.IO) {
            runCatching {
                val path = chapterId.removePrefix(PREFIX_CHAPTER).trim('/')
                val doc = fetchDoc("$BASE_URL/$path")
                val urls = doc.select("chapter-page img, img.js-page, section img")
                    .mapNotNull { img ->
                        val src = img.attr("data-src").ifBlank { img.attr("src") }.trim()
                        if (src.startsWith("http")) src else null
                    }
                    .distinct()
                ChapterPages(
                    chapterId = chapterId,
                    dataUrls = urls,
                    dataSaverUrls = urls
                )
            }
        }

    private fun parseSearchCards(doc: Document): List<Comic> {
        // Supports both /search cards (a[href*="/manga/"]) and /chapters latest cards
        val mangaLinks = doc.select("a[href*='/manga/']")
        val seen = LinkedHashMap<String, Comic>()
        for (anchor in mangaLinks) {
            val href = anchor.attr("href").trim().removePrefix(BASE_URL).trim('/')
            if (!href.startsWith("manga/")) continue
            val comicId = "$PREFIX_COMIC$href"
            val parent = anchor.parent() ?: anchor
            val grandParent = parent.parent() ?: parent

            val imgEl = anchor.selectFirst("img") ?: parent.selectFirst("img") ?: grandParent.selectFirst("img")
            val cover = imgEl?.let { it.attr("data-src").ifBlank { it.attr("src") } }.orEmpty()
            val textCandidate = anchor.selectFirst("div.font-black, div.leading-tight, div.text-lg")?.text()?.trim()
                ?: anchor.text().trim().takeIf { it.isNotBlank() && !it.startsWith("Chapter ", ignoreCase = true) }
                ?: imgEl?.attr("alt")?.trim()
                ?: ""
            if (textCandidate.isBlank()) continue

            seen.putIfAbsent(
                comicId,
                Comic(
                    id = comicId,
                    source = ComicSourceType.MANGAPILL,
                    title = textCandidate,
                    description = "English comic library (MangaPill / Kototoro)",
                    contentRating = "safe",
                    status = "ongoing",
                    coverImageUrl = cover,
                    coverLargeUrl = cover,
                    availableTranslatedLanguages = listOf("en")
                )
            )
        }
        return seen.values.toList()
    }

    private fun fetchDoc(url: String): Document {
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/126.0.0.0 Mobile Safari/537.36")
            .header("Referer", "$BASE_URL/")
            .build()
        okHttpClient.newCall(request).execute().use { resp ->
            if (!resp.isSuccessful) error("MangaPill HTTP ${resp.code}")
            val html = resp.body?.string() ?: error("Empty response from MangaPill")
            return Jsoup.parse(html, BASE_URL)
        }
    }

    private fun extractChapterNumber(title: String, path: String): String {
        Regex("(?i)chapter\\s*([0-9]+(?:\\.[0-9]+)?)").find(title)?.groupValues?.getOrNull(1)?.let { return it }
        Regex("([0-9]+(?:\\.[0-9]+)?)$").find(path)?.groupValues?.getOrNull(1)?.let { return it }
        return "1"
    }
}
