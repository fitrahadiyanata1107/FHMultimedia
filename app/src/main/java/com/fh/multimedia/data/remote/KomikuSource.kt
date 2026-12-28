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
 * Indonesian comic library source inspired by febryardiansyah/manga-api (Komiku).
 */
class KomikuSource(
    private val okHttpClient: OkHttpClient
) {
    companion object {
        const val PREFIX_COMIC = "komiku::"
        const val PREFIX_CHAPTER = "komiku_ch::"
        private const val API_BASE = "https://api.komiku.org"
        private const val WEB_BASE = "https://komiku.org"

        fun isKomikuComicId(id: String): Boolean = id.startsWith(PREFIX_COMIC)
        fun isKomikuChapterId(id: String): Boolean = id.startsWith(PREFIX_CHAPTER)
        fun toComicSlug(id: String): String = id.removePrefix(PREFIX_COMIC).trim('/')
        fun toChapterSlug(id: String): String = id.removePrefix(PREFIX_CHAPTER).trim('/')
    }

    private val detailCache = ConcurrentHashMap<String, Pair<Comic, List<Chapter>>>()

    suspend fun fetchLatest(page: Int = 1): Result<List<Comic>> = fetchListUrl(
        if (page <= 1) "$API_BASE/manga/" else "$API_BASE/manga/page/$page/"
    )

    suspend fun fetchPopular(page: Int = 1): Result<List<Comic>> = fetchListUrl(
        if (page <= 1) "$API_BASE/other/rekomendasi/" else "$API_BASE/other/rekomendasi/page/$page/"
    )

    suspend fun fetchHot(page: Int = 1): Result<List<Comic>> = fetchListUrl(
        if (page <= 1) "$API_BASE/other/hot/" else "$API_BASE/other/hot/page/$page/"
    )

    suspend fun fetchByType(type: String, page: Int = 1): Result<List<Comic>> = fetchListUrl(
        if (page <= 1) "$API_BASE/manga/?orderby=&category_name=$type"
        else "$API_BASE/manga/page/$page/?orderby&category_name=$type"
    )

    suspend fun fetchByGenre(genreSlug: String, page: Int = 1): Result<List<Comic>> = fetchListUrl(
        if (page <= 1) "$API_BASE/genre/$genreSlug/?orderby=modified"
        else "$API_BASE/manga/page/$page/?orderby=modified&genre=$genreSlug"
    )

    suspend fun search(query: String): Result<List<Comic>> = withContext(Dispatchers.IO) {
        val clean = query.trim()
        if (clean.isEmpty()) return@withContext fetchLatest(1)
        val encoded = URLEncoder.encode(clean, "UTF-8")
        fetchListUrl("$API_BASE/?post_type=manga&s=$encoded")
    }

    suspend fun fetchDetailAndChapters(comicId: String): Result<Pair<Comic, List<Chapter>>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val slug = toComicSlug(comicId)
                detailCache[slug]?.let { return@runCatching it }

                val doc = fetchDoc("$WEB_BASE/manga/$slug/")
                val title = doc.selectFirst("#Judul > h1")?.text()?.trim()
                    ?.ifBlank { null }
                    ?: doc.selectFirst("table.inftable tr:nth-child(1) td:nth-child(2)")?.text()?.trim()
                    ?: slug.replace('-', ' ').replaceFirstChar { it.uppercase() }

                val infoRows = doc.select("table.inftable tr")
                var altTitle = ""
                var typeLabel = "Manga"
                var author = ""
                var status = "Ongoing"
                for (row in infoRows) {
                    val label = row.selectFirst("td:nth-child(1)")?.text()?.lowercase().orEmpty()
                    val value = row.selectFirst("td:nth-child(2)")?.text()?.trim().orEmpty()
                    when {
                        "alternatif" in label -> altTitle = value
                        "tipe" in label -> typeLabel = value
                        "author" in label || "pengarang" in label -> author = value
                        "status" in label -> status = value
                    }
                }

                val genres = doc.select("ul.genre li a, .genre li a")
                    .map { it.text().trim() }
                    .filter { it.isNotBlank() }
                    .distinct()

                val coverUrl = doc.selectFirst(".ims > img")
                    ?.let { img -> img.attr("data-src").ifBlank { img.attr("src") } }
                    .orEmpty()

                val synopsis = doc.selectFirst("#Sinopsis p.desc, #Sinopsis p, p.desc")
                    ?.text()?.trim()
                    ?.ifBlank { null }
                    ?: doc.selectFirst("meta[name=description]")?.attr("content")?.trim()
                    ?: "Komik bahasa Indonesia dari Komiku."

                val origLang = when (typeLabel.lowercase()) {
                    "manhwa" -> "ko"
                    "manhua" -> "zh"
                    else -> "ja"
                }

                val parsedRows = doc.select("#Daftar_Chapter tbody tr, #daftarChapter tr, table.daftar_chapter tr, .daftarChapter tr")
                    .mapNotNull { row ->
                        val linkEl = row.selectFirst("td.judulseries a, a[href]") ?: return@mapNotNull null
                        val href = linkEl.attr("href").trim()
                        if (href.isBlank() || href == "#") return@mapNotNull null
                        val chSlug = extractChapterSlug(href)
                        val chTitle = linkEl.text().trim().ifBlank { "Chapter $chSlug" }
                        val chNum = extractChapterNumber(chTitle, chSlug)
                        val date = row.selectFirst("td.tanggalseries, .date")?.text()?.trim().orEmpty()
                        Chapter(
                            id = "$PREFIX_CHAPTER$chSlug",
                            mangaId = comicId,
                            chapter = chNum,
                            title = chTitle,
                            pageCount = 0,
                            translatedLanguage = "id",
                            publishAt = date,
                            scanlationGroup = "Komiku"
                        )
                    }
                    .distinctBy { it.id }

                val chapters = if (parsedRows.isNotEmpty()) {
                    parsedRows
                } else {
                    doc.select("a[href*='-chapter-'], a[href*='/chapter/'], a[href*='/ch/'], td.judulseries a[href]")
                        .mapNotNull { linkEl ->
                            val href = linkEl.attr("href").trim()
                            if (href.isBlank() || href == "#") return@mapNotNull null
                            val chSlug = extractChapterSlug(href)
                            if (chSlug.isBlank()) return@mapNotNull null
                            val chTitle = linkEl.text().replace(Regex("\\s+"), " ").trim().ifBlank { "Chapter $chSlug" }
                            val chNum = extractChapterNumber(chTitle, chSlug)
                            Chapter(
                                id = "$PREFIX_CHAPTER$chSlug",
                                mangaId = comicId,
                                chapter = chNum,
                                title = chTitle,
                                pageCount = 0,
                                translatedLanguage = "id",
                                publishAt = "",
                                scanlationGroup = "Komiku"
                            )
                        }
                        .distinctBy { it.id }
                }

                val comic = Comic(
                    id = comicId,
                    source = ComicSourceType.KOMIKU,
                    title = title,
                    altTitle = altTitle,
                    description = synopsis,
                    contentRating = "safe",
                    status = normalizeStatus(status),
                    tags = if (genres.isNotEmpty()) listOf(TagGroup("Genre", genres)) else emptyList(),
                    flatTags = genres,
                    coverImageUrl = coverUrl,
                    coverLargeUrl = coverUrl,
                    authors = if (author.isNotBlank()) listOf(author) else emptyList(),
                    availableTranslatedLanguages = listOf("id"),
                    latestUploadedChapter = chapters.firstOrNull()?.chapter,
                    originalLanguage = origLang
                )

                val result = comic to chapters
                detailCache[slug] = result
                result
            }
        }

    suspend fun fetchChapterPages(chapterId: String): Result<ChapterPages> =
        withContext(Dispatchers.IO) {
            runCatching {
                val slug = toChapterSlug(chapterId)
                val doc = fetchDoc("$WEB_BASE/$slug/")
                val primaryImgs = doc.select("#Baca_Komik img, .baca-komik img, #readerarea img, .main-reading-area img, .chapter-content img, .reading-content img")
                val candidateImgs = if (primaryImgs.isNotEmpty()) primaryImgs else doc.select("img")
                val urls = candidateImgs
                    .mapNotNull { img ->
                        val src = listOf("data-src", "data-lazy-src", "data-original", "src")
                            .map { img.attr(it).trim() }
                            .firstOrNull { it.isNotBlank() && !it.startsWith("data:image") }
                            .orEmpty()
                        if (src.isBlank() ||
                            src.contains("opening.webp", ignoreCase = true) ||
                            src.contains("logo", ignoreCase = true) ||
                            src.contains("avatar", ignoreCase = true) ||
                            src.contains("icon", ignoreCase = true)
                        ) {
                            null
                        } else if (src.startsWith("//")) {
                            "https:$src"
                        } else if (src.startsWith("http")) {
                            src
                        } else {
                            null
                        }
                    }
                    .distinct()

                ChapterPages(
                    chapterId = chapterId,
                    dataUrls = urls,
                    dataSaverUrls = urls
                )
            }
        }

    private suspend fun fetchListUrl(url: String): Result<List<Comic>> = withContext(Dispatchers.IO) {
        runCatching {
            val doc = fetchDoc(url)
            parseBgeCards(doc)
        }
    }

    private fun parseBgeCards(doc: Document): List<Comic> {
        return doc.select("div.bge").mapNotNull { el ->
            val linkEl = el.selectFirst(".kan > a, .bgei > a, a[href*=/manga/]") ?: return@mapNotNull null
            val href = linkEl.attr("href").trim()
            val slug = extractMangaSlug(href)
            if (slug.isBlank()) return@mapNotNull null

            val title = el.selectFirst(".kan h3")?.text()?.trim()
                ?.ifBlank { null }
                ?: el.selectFirst("img")?.attr("alt")?.trim()
                ?: slug

            val thumb = el.selectFirst(".bgei img")
                ?.let { img -> img.attr("data-src").ifBlank { img.attr("src") } }
                ?.trim()
                .orEmpty()

            val typeRaw = el.selectFirst(".tpe1_inf b")?.text()?.trim().orEmpty()
            val typeFull = el.selectFirst(".tpe1_inf")?.text()?.trim().orEmpty()
            val genreHint = typeFull.removePrefix(typeRaw).trim()

            val desc = el.selectFirst(".kan p")?.text()?.trim().orEmpty()
            val updated = el.selectFirst(".kan .judul2")?.text()?.trim().orEmpty()
            val latestCh = el.select(".kan .new1 a").lastOrNull()?.text()?.trim()

            val origLang = when (typeRaw.lowercase()) {
                "manhwa" -> "ko"
                "manhua" -> "zh"
                else -> "ja"
            }

            val tags = buildList {
                if (typeRaw.isNotBlank()) add(typeRaw)
                if (genreHint.isNotBlank()) add(genreHint)
            }

            Comic(
                id = "$PREFIX_COMIC$slug",
                source = ComicSourceType.KOMIKU,
                title = title,
                description = desc.ifBlank { updated.ifBlank { "Komik bahasa Indonesia (Komiku)" } },
                contentRating = "safe",
                status = "ongoing",
                flatTags = tags,
                coverImageUrl = thumb,
                coverLargeUrl = thumb,
                availableTranslatedLanguages = listOf("id"),
                latestUploadedChapter = latestCh,
                originalLanguage = origLang,
                updatedAt = updated
            )
        }.distinctBy { it.id }
    }

    private fun fetchDoc(url: String): Document {
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/126.0.0.0 Mobile Safari/537.36")
            .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
            .header("Referer", "$WEB_BASE/")
            .build()

        okHttpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                error("Komiku HTTP ${response.code}")
            }
            val html = response.body?.string() ?: error("Empty response from Komiku")
            return Jsoup.parse(html, WEB_BASE)
        }
    }

    private fun extractMangaSlug(href: String): String {
        val clean = href.substringBefore("?").trim('/')
        val idx = clean.indexOf("/manga/")
        return if (idx >= 0) {
            clean.substring(idx + "/manga/".length).trim('/')
        } else if (clean.startsWith("manga/")) {
            clean.removePrefix("manga/").trim('/')
        } else {
            clean.substringAfterLast('/')
        }
    }

    private fun extractChapterSlug(href: String): String {
        return href.substringBefore("?")
            .removePrefix(WEB_BASE)
            .removePrefix("/ch/")
            .trim('/')
    }

    private fun extractChapterNumber(title: String, slug: String): String {
        val regex = Regex("(?i)(?:chapter|ch\\.?)\\s*([0-9]+(?:[._-][0-9]+)?)")
        regex.find(title)?.groupValues?.getOrNull(1)?.let {
            return it.replace('_', '.').replace('-', '.')
        }
        Regex("([0-9]+(?:-[0-9]+)?)$").find(slug)?.groupValues?.getOrNull(1)?.let {
            return it.replace('-', '.')
        }
        return title.ifBlank { "1" }
    }

    private fun normalizeStatus(raw: String): String {
        return when {
            raw.contains("tamat", ignoreCase = true) || raw.contains("completed", ignoreCase = true) -> "completed"
            raw.contains("hiatus", ignoreCase = true) -> "hiatus"
            else -> "ongoing"
        }
    }
}
