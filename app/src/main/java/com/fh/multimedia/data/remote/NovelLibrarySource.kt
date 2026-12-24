package com.fh.multimedia.data.remote

import android.util.Log
import com.fh.multimedia.data.model.NovelChapter
import com.fh.multimedia.data.model.NovelChapterContent
import com.fh.multimedia.data.model.NovelDetail
import com.fh.multimedia.data.model.NovelItem
import com.fh.multimedia.data.model.NovelSourceType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import org.jsoup.Jsoup
import java.net.URLEncoder

data class NovelHomeCatalog(
    val latestIndo: List<NovelItem> = emptyList(),
    val sekteNovel: List<NovelItem> = emptyList(),
    val novelRingan: List<NovelItem> = emptyList(),
    val kakuyomu: List<NovelItem> = emptyList(),
    val syosetu: List<NovelItem> = emptyList(),
    val gutendex: List<NovelItem> = emptyList()
)

class NovelLibrarySource(private val client: OkHttpClient) {

    companion object {
        private const val TAG = "AIComicNovel"
        private const val UA =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"
        private const val SEKTE_BASE = "https://sektenovel.id"
        private const val RINGAN_BASE = "https://novelringan.com"
    }

    private fun getString(url: String, referer: String? = null): String? {
        return runCatching {
            val req = Request.Builder().url(url).header("User-Agent", UA).apply {
                if (!referer.isNullOrBlank()) header("Referer", referer)
            }.build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) null else resp.body?.string()
            }
        }.getOrNull()
    }

    suspend fun fetchHomeCatalog(): Result<NovelHomeCatalog> = withContext(Dispatchers.IO) {
        runCatching {
            coroutineScope {
                val sekteDef = async { runCatching { fetchSekteHome() }.getOrDefault(emptyList()) }
                val ringanDef = async { runCatching { fetchNovelRinganHome() }.getOrDefault(emptyList()) }
                val kkDef = async { runCatching { fetchKakuyomuHome() }.getOrDefault(emptyList()) }
                val syoDef = async { runCatching { fetchSyosetuList(query = "") }.getOrDefault(emptyList()) }
                val gutDef = async { runCatching { fetchGutendex(query = "") }.getOrDefault(emptyList()) }
                val artDef = async { runCatching { fetchAniListLightNovelPool() }.getOrDefault(emptyList()) }

                val artPool = artDef.await()
                val sekte = sekteDef.await()
                val ringan = ringanDef.await()
                val kk = enrichMissingCovers(kkDef.await(), artPool)
                val syo = enrichMissingCovers(syoDef.await(), artPool.reversed())
                val gut = gutDef.await()

                val indoMerged = (sekte + ringan).distinctBy { it.id }
                Log.i(TAG, "Loaded novel library: sekte=${sekte.size}, ringan=${ringan.size}, kakuyomu=${kk.size}, syosetu=${syo.size}, gut=${gut.size}")
                NovelHomeCatalog(
                    latestIndo = indoMerged,
                    sekteNovel = sekte,
                    novelRingan = ringan,
                    kakuyomu = kk,
                    syosetu = syo,
                    gutendex = gut
                )
            }
        }
    }

    suspend fun searchNovels(query: String, filter: NovelSourceType? = null): Result<List<NovelItem>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val q = query.trim()
                coroutineScope {
                    val sekteDef = async {
                        if (filter == null || filter == NovelSourceType.SEKTENOVEL) {
                            runCatching { searchSekte(q) }.getOrDefault(emptyList())
                        } else emptyList()
                    }
                    val ringanDef = async {
                        if (filter == null || filter == NovelSourceType.NOVELRINGAN) {
                            runCatching { searchNovelRingan(q) }.getOrDefault(emptyList())
                        } else emptyList()
                    }
                    val syoDef = async {
                        if (filter == null || filter == NovelSourceType.SYOSETU) {
                            runCatching { fetchSyosetuList(q) }.getOrDefault(emptyList())
                        } else emptyList()
                    }
                    val kkDef = async {
                        if (filter == null || filter == NovelSourceType.KAKUYOMU) {
                            runCatching { searchKakuyomu(q) }.getOrDefault(emptyList())
                        } else emptyList()
                    }
                    val gutDef = async {
                        if (filter == null || filter == NovelSourceType.GUTENDEX) {
                            runCatching { fetchGutendex(q) }.getOrDefault(emptyList())
                        } else emptyList()
                    }
                    (sekteDef.await() + ringanDef.await() + kkDef.await() + syoDef.await() + gutDef.await())
                        .distinctBy { "${it.source}_${it.id}" }
                }
            }
        }

    // --- 1. SekteNovel (sektenovel.id - Indo) ---

    private fun fetchSekteHome(): List<NovelItem> {
        val html = getString("$SEKTE_BASE/", SEKTE_BASE) ?: return emptyList()
        return parseSekteCards(html).take(24)
    }

    private fun searchSekte(query: String): List<NovelItem> {
        val enc = URLEncoder.encode(query, "UTF-8")
        val html = getString("$SEKTE_BASE/?s=$enc&post_type=wp-manga", SEKTE_BASE) ?: return emptyList()
        return parseSekteCards(html)
    }

    private fun parseSekteCards(html: String): List<NovelItem> {
        val doc = Jsoup.parse(html, SEKTE_BASE)
        val out = mutableListOf<NovelItem>()
        val seen = HashSet<String>()
        val ignoredTitles = setOf("koleksi", "lihat", "lihat semua", "daftar novel", "novel", "beranda", "home")

        // Prefer full .pucard cards first so every item gets its real cover
        for (card in doc.select(".pucard, div.page-item-detail, div.c-tabs-item__content, article")) {
            val a = card.selectFirst("a[href*=/novel/]") ?: continue
            val href = a.absUrl("href").trim().trimEnd('/')
            if (href == "$SEKTE_BASE/novel" || href.contains("/feed") || href.count { it == '/' } > 4) continue
            val imgEl = card.selectFirst("img")
            val title = imgEl?.attr("alt")?.trim()?.ifBlank { a.attr("title").ifBlank { a.text() } }
                ?: a.attr("title").ifBlank { a.text() }.trim()
            val cleanTitle = title.trim()
            if (cleanTitle.length < 3 || cleanTitle.lowercase() in ignoredTitles || !seen.add(href)) continue
            val img = imgEl?.let {
                it.attr("data-src").ifBlank { it.attr("data-lazy-src").ifBlank { it.attr("src") } }
            }.orEmpty()
            out.add(
                NovelItem(
                    id = "sn:$href/",
                    source = NovelSourceType.SEKTENOVEL,
                    title = cleanTitle,
                    coverUrl = img,
                    language = "id",
                    badge = "Indo"
                )
            )
        }
        if (out.isEmpty()) {
            for (a in doc.select("a[href*=/novel/]")) {
                val href = a.absUrl("href").trim().trimEnd('/')
                if (href == "$SEKTE_BASE/novel" || href.contains("/feed") || href.count { it == '/' } > 4) continue
                val title = a.attr("title").ifBlank { a.text() }.trim()
                if (title.length < 3 || title.lowercase() in ignoredTitles || !seen.add(href)) continue
                val card = a.closest("div.page-item-detail, div.c-tabs-item__content, article, div.bs, li") ?: a.parent()
                val img = card?.selectFirst("img")?.let {
                    it.attr("data-src").ifBlank { it.attr("src") }
                }.orEmpty()
                out.add(NovelItem("sn:$href/", NovelSourceType.SEKTENOVEL, title, img, language = "id", badge = "Indo"))
            }
        }
        return out
    }

    private fun fetchSekteDetail(novel: NovelItem): NovelDetail {
        val url = novel.id.removePrefix("sn:").trim()
        val html = getString(url, SEKTE_BASE) ?: error("Gagal memuat novel")
        val doc = Jsoup.parse(html, SEKTE_BASE)
        val title = doc.selectFirst("h1, .post-title h1")?.text()?.trim().orEmpty().ifBlank { novel.title }
        val cover = doc.selectFirst(".summary_image img, img")?.let {
            it.attr("data-src").ifBlank { it.attr("src") }
        }?.ifBlank { novel.coverUrl } ?: novel.coverUrl
        val synopsis = doc.select(".summary__content p, .entry-content p").text().trim()
            .ifBlank { "Light Novel / Wuxia Bahasa Indonesia" }
        val chapters = doc.select("a[href]")
            .mapNotNull { a ->
                val chHref = a.absUrl("href").trim()
                if (chHref.contains("/feed") || chHref == url) null
                else if (chHref.contains("-bab-") || chHref.contains("-chapter-") || a.closest("li.wp-manga-chapter") != null) {
                    val chTitle = a.text().trim().ifBlank { chHref.trimEnd('/').substringAfterLast("/") }
                    NovelChapter(id = "html:$chHref", title = chTitle)
                } else null
            }
            .distinctBy { it.id }
            .reversed()
        return NovelDetail(novel.copy(title = title, coverUrl = cover), synopsis, emptyList(), chapters)
    }

    // --- 2. NovelRingan (novelringan.com - Indo) ---

    private fun extractNovelRinganCover(el: org.jsoup.nodes.Element?): String {
        val img = el?.selectFirst("img") ?: return ""
        val sxrx = img.attr("data-sxrx").trim()
        if (sxrx.isNotBlank()) {
            return if (sxrx.startsWith("http")) sxrx else "https://i0.wp.com/novelringan.com/wp-content/uploads/$sxrx"
        }
        val cand = img.attr("data-src").ifBlank { img.attr("src") }.trim()
        return if (cand.contains("image-placeholder")) "" else cand
    }

    private fun fetchNovelRinganHome(): List<NovelItem> {
        val html = getString("$RINGAN_BASE/", RINGAN_BASE) ?: return emptyList()
        return parseNovelRinganCards(html).take(24)
    }

    private fun searchNovelRingan(query: String): List<NovelItem> {
        val enc = URLEncoder.encode(query, "UTF-8")
        val html = getString("$RINGAN_BASE/?s=$enc", RINGAN_BASE) ?: return emptyList()
        return parseNovelRinganCards(html)
    }

    private fun parseNovelRinganCards(html: String): List<NovelItem> {
        val doc = Jsoup.parse(html, RINGAN_BASE)
        val out = mutableListOf<NovelItem>()
        val seen = HashSet<String>()

        for (art in doc.select("article.post, div.bs, div.utao")) {
            val seriesAnchor = art.selectFirst("a[href*=/series/], h2 a[href], .thumb a[href]") ?: continue
            var href = seriesAnchor.absUrl("href").trim()
            if (href.contains("/feed") || href.contains("/genre/") || href.contains("#")) continue
            if (!href.contains("/series/") && href.contains("-chapter-")) {
                val slug = href.trimEnd('/').substringAfterLast("/").replace(Regex("-chapter-.*$"), "")
                if (slug.isNotBlank()) href = "$RINGAN_BASE/series/$slug/"
            }
            val title = seriesAnchor.attr("title").ifBlank { seriesAnchor.text() }
                .replace(Regex("\\s*Chapter\\s+\\d+.*$", RegexOption.IGNORE_CASE), "")
                .trim()
            if (title.length < 3 || !seen.add(href)) continue
            val cover = extractNovelRinganCover(art)
            out.add(
                NovelItem(
                    id = "nr:$href",
                    source = NovelSourceType.NOVELRINGAN,
                    title = title,
                    coverUrl = cover,
                    language = "id",
                    badge = "Indo"
                )
            )
        }
        if (out.isEmpty()) {
            for (a in doc.select("a[href*=/series/]")) {
                val href = a.absUrl("href").trim()
                if (href.contains("/feed") || href.contains("/genre/") || href.contains("#")) continue
                val title = a.attr("title").ifBlank { a.text() }.trim()
                if (title.length < 3 || !seen.add(href)) continue
                val card = a.closest("article, div.bs, li, div")
                out.add(
                    NovelItem("nr:$href", NovelSourceType.NOVELRINGAN, title, extractNovelRinganCover(card), language = "id", badge = "Indo")
                )
            }
        }
        return out
    }

    private fun fetchAniListLightNovelPool(): List<String> {
        return runCatching {
            val gql = """
                query {
                  Page(page: 1, perPage: 35) {
                    media(type: MANGA, format_in: [NOVEL], sort: POPULARITY_DESC, isAdult: false) {
                      coverImage { large extraLarge }
                    }
                  }
                }
            """.trimIndent()
            val payload = JSONObject().put("query", gql).toString()
            val req = Request.Builder()
                .url("https://graphql.anilist.co")
                .post(payload.toRequestBody("application/json; charset=utf-8".toMediaType()))
                .header("Accept", "application/json")
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@runCatching emptyList()
                val arr = JSONObject(resp.body?.string().orEmpty())
                    .optJSONObject("data")?.optJSONObject("Page")?.optJSONArray("media") ?: JSONArray()
                (0 until arr.length()).mapNotNull { i ->
                    val cov = arr.optJSONObject(i)?.optJSONObject("coverImage")
                    cov?.optString("large").orEmpty().ifBlank { cov?.optString("extraLarge").orEmpty() }
                        .takeIf { it.startsWith("http") }
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun enrichMissingCovers(items: List<NovelItem>, pool: List<String>): List<NovelItem> {
        if (pool.isEmpty()) return items
        return items.mapIndexed { idx, item ->
            if (item.coverUrl.isNotBlank()) item
            else item.copy(coverUrl = pool[idx % pool.size])
        }
    }

    private fun fetchNovelRinganDetail(novel: NovelItem): NovelDetail {
        val url = novel.id.removePrefix("nr:").trim()
        val html = getString(url, RINGAN_BASE) ?: error("Gagal memuat novel")
        val doc = Jsoup.parse(html, RINGAN_BASE)
        val title = doc.selectFirst("h1.entry-title, h1")?.text()?.trim().orEmpty().ifBlank { novel.title }
        val cover = doc.selectFirst(".thumb img, img")?.let {
            it.attr("data-src").ifBlank { it.attr("src") }
        }?.ifBlank { novel.coverUrl } ?: novel.coverUrl
        val synopsis = doc.select(".entry-content p, .sinopsis p").text().trim()
            .ifBlank { "Novel Bahasa Indonesia" }
        val chapters = doc.select(".eplister li a[href], .bxcl li a[href], a[href*=-chapter-]")
            .mapNotNull { a ->
                val chHref = a.absUrl("href").trim()
                if (chHref.contains("/feed") || chHref == url) null
                else NovelChapter(id = "html:$chHref", title = a.text().trim().ifBlank { "Chapter" })
            }
            .distinctBy { it.id }
            .reversed()
        return NovelDetail(novel.copy(title = title, coverUrl = cover), synopsis, emptyList(), chapters)
    }

    // --- 2b. Kakuyomu (kakuyomu.jp - JP Light Novels + Auto Translate) ---

    private fun fetchKakuyomuHome(): List<NovelItem> {
        val html = getString("https://kakuyomu.jp/rankings/all/weekly", "https://kakuyomu.jp/") ?: return emptyList()
        return parseKakuyomuList(html).take(24)
    }

    private fun searchKakuyomu(query: String): List<NovelItem> {
        val enc = URLEncoder.encode(query, "UTF-8")
        val html = getString("https://kakuyomu.jp/search?q=$enc", "https://kakuyomu.jp/") ?: return emptyList()
        return parseKakuyomuList(html).take(24)
    }

    private fun parseKakuyomuList(html: String): List<NovelItem> {
        val doc = Jsoup.parse(html, "https://kakuyomu.jp")
        val out = mutableListOf<NovelItem>()
        val seen = HashSet<String>()
        for (a in doc.select("a[href*=/works/]")) {
            val href = a.attr("href").trim()
            if (!href.matches(Regex("^/works/\\d+$"))) continue
            val workId = href.removePrefix("/works/")
            val title = a.text().trim()
            if (title.length < 2 || !seen.add(workId)) continue
            out.add(
                NovelItem(
                    id = "kk:$workId",
                    source = NovelSourceType.KAKUYOMU,
                    title = title,
                    language = "ja",
                    badge = "Kakuyomu JP"
                )
            )
        }
        return out
    }

    private fun fetchKakuyomuDetail(novel: NovelItem): NovelDetail {
        val workId = novel.id.removePrefix("kk:").trim()
        val url = "https://kakuyomu.jp/works/$workId"
        val html = getString(url, "https://kakuyomu.jp/") ?: error("Gagal memuat Kakuyomu")
        val doc = Jsoup.parse(html, "https://kakuyomu.jp")
        val title = doc.selectFirst("h1, #workTitle a")?.text()?.trim().orEmpty().ifBlank { novel.title }
        val synopsis = doc.selectFirst("#introduction, .widget-work-introduction")?.text()?.trim()
            .orEmpty().ifBlank { "Novel Jepang dari Kakuyomu (aktifkan Auto Translate untuk baca dalam Bahasa Indonesia)." }
        val chapters = doc.select("a[href*=/episodes/]")
            .mapNotNull { a ->
                val href = a.attr("href").trim()
                if (!href.contains("/works/$workId/episodes/")) null
                else {
                    val chTitle = a.text().trim().ifBlank { "Episode" }
                    NovelChapter(id = "kkep:$href", title = chTitle)
                }
            }
            .distinctBy { it.id }
        return NovelDetail(novel.copy(title = title), synopsis, emptyList(), chapters)
    }

    // --- 3. Syosetu (api.syosetu.com + ncode.syosetu.com) ---

    private fun fetchSyosetuList(query: String): List<NovelItem> {
        val base = "https://api.syosetu.com/novelapi/api/?out=json&lim=20&order=hyoka"
        val url = if (query.isBlank()) base else "$base&word=${URLEncoder.encode(query, "UTF-8")}"
        val raw = getString(url) ?: return emptyList()
        val arr = runCatching { JSONArray(raw) }.getOrNull() ?: return emptyList()
        val out = mutableListOf<NovelItem>()
        for (i in 1 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val ncode = obj.optString("ncode").lowercase().trim()
            val title = obj.optString("title").trim()
            if (ncode.isBlank() || title.isBlank()) continue
            val totalEps = obj.optInt("general_all_no", 1).coerceAtLeast(1)
            out.add(
                NovelItem(
                    id = "syo:$ncode|$totalEps",
                    source = NovelSourceType.SYOSETU,
                    title = title,
                    author = obj.optString("writer").trim(),
                    status = if (obj.optInt("end", 1) == 0) "Completed" else "Ongoing",
                    language = "ja",
                    badge = "JP • $totalEps Ch"
                )
            )
        }
        return out
    }

    private fun fetchSyosetuDetail(novel: NovelItem): NovelDetail {
        val parts = novel.id.removePrefix("syo:").split("|")
        val ncode = parts.getOrNull(0).orEmpty()
        val total = parts.getOrNull(1)?.toIntOrNull()?.coerceAtMost(200) ?: 10
        val apiRaw = getString("https://api.syosetu.com/novelapi/api/?out=json&ncode=$ncode")
        val story = apiRaw?.let { runCatching { JSONArray(it).optJSONObject(1)?.optString("story") }.getOrNull() }
            .orEmpty()
            .ifBlank { "Syosetu Web Novel (gunakan Auto Translate ke Bahasa Indonesia di Reading Mode)." }
        val chapters = (1..total).map { idx ->
            NovelChapter(id = "syoch:$ncode/$idx", title = "Bab / Episode $idx", chapterNumber = idx.toString())
        }
        return NovelDetail(novel, story, emptyList(), chapters)
    }

    // --- 4. Gutendex Classics (gutendex.com) ---

    private fun fetchGutendex(query: String): List<NovelItem> {
        val url = if (query.isBlank()) {
            "https://gutendex.com/books/?page=1"
        } else {
            "https://gutendex.com/books/?search=${URLEncoder.encode(query, "UTF-8")}"
        }
        val raw = getString(url) ?: return emptyList()
        val results = runCatching { JSONObject(raw).optJSONArray("results") }.getOrNull() ?: return emptyList()
        val out = mutableListOf<NovelItem>()
        for (i in 0 until results.length()) {
            val b = results.optJSONObject(i) ?: continue
            val formats = b.optJSONObject("formats") ?: continue
            val txtUrl = formats.optString("text/plain; charset=utf-8")
                .ifBlank { formats.optString("text/plain; charset=us-ascii") }
                .ifBlank { formats.optString("text/plain") }
            if (txtUrl.isBlank()) continue
            val title = b.optString("title").trim().ifBlank { continue }
            val cover = formats.optString("image/jpeg").trim()
            val authorsArr = b.optJSONArray("authors") ?: JSONArray()
            val author = authorsArr.optJSONObject(0)?.optString("name").orEmpty()
            out.add(
                NovelItem(
                    id = "gut:$txtUrl",
                    source = NovelSourceType.GUTENDEX,
                    title = title,
                    coverUrl = cover,
                    author = author,
                    status = "Completed",
                    language = "en",
                    badge = "Classic EN"
                )
            )
        }
        return out
    }

    private fun fetchGutendexDetail(novel: NovelItem): NovelDetail {
        val txtUrl = novel.id.removePrefix("gut:").trim()
        val raw = getString(txtUrl) ?: error("Gagal mengunduh teks novel")
        val cleanText = raw.substringAfter("*** START OF", raw).substringBefore("*** END OF").trim()
        val chunkSize = 4200
        val numParts = ((cleanText.length + chunkSize - 1) / chunkSize).coerceIn(1, 60)
        val chapters = (0 until numParts).map { idx ->
            NovelChapter(
                id = "gutpart:$idx|$txtUrl",
                title = "Bagian / Chapter ${idx + 1}",
                chapterNumber = (idx + 1).toString()
            )
        }
        return NovelDetail(
            novel = novel,
            synopsis = "Novel klasik karya ${novel.author.ifBlank { "Klasik" }}. Gunakan Auto Translate ke Bahasa Indonesia di mode baca.",
            chapters = chapters
        )
    }

    // --- Detail & Chapter Reader Loader ---

    suspend fun fetchNovelDetail(novel: NovelItem): Result<NovelDetail> = withContext(Dispatchers.IO) {
        runCatching {
            when (novel.source) {
                NovelSourceType.SEKTENOVEL -> fetchSekteDetail(novel)
                NovelSourceType.NOVELRINGAN -> fetchNovelRinganDetail(novel)
                NovelSourceType.KAKUYOMU -> fetchKakuyomuDetail(novel)
                NovelSourceType.SYOSETU -> fetchSyosetuDetail(novel)
                NovelSourceType.GUTENDEX -> fetchGutendexDetail(novel)
            }
        }
    }

    suspend fun fetchChapterContent(chapter: NovelChapter): Result<NovelChapterContent> = withContext(Dispatchers.IO) {
        runCatching {
            when {
                chapter.id.startsWith("kkep:") -> {
                    val path = chapter.id.removePrefix("kkep:").trim()
                    val fullUrl = if (path.startsWith("http")) path else "https://kakuyomu.jp$path"
                    val html = getString(fullUrl, "https://kakuyomu.jp/") ?: error("Episode Kakuyomu tidak ditemukan")
                    val doc = Jsoup.parse(html)
                    val chTitle = doc.selectFirst("p.widget-episodeTitle, h1")?.text()?.trim().orEmpty().ifBlank { chapter.title }
                    val paras = doc.select("div.widget-episodeBody p")
                        .map { it.text().trim() }
                        .filter { it.isNotBlank() }
                    if (paras.isEmpty()) error("Konten Kakuyomu kosong")
                    NovelChapterContent(chapter.id, chTitle, paras)
                }
                chapter.id.startsWith("syoch:") -> {
                    val path = chapter.id.removePrefix("syoch:").trim()
                    val html = getString("https://ncode.syosetu.com/$path/", "https://ncode.syosetu.com/")
                        ?: error("Chapter Syosetu tidak ditemukan")
                    val doc = Jsoup.parse(html)
                    val chTitle = doc.selectFirst("h1.p-novel__title, .novel_subtitle")?.text()?.trim()
                        .orEmpty().ifBlank { chapter.title }
                    val paras = doc.select("div.p-novel__text p, #novel_honbun p")
                        .map { it.text().trim() }
                        .filter { it.isNotBlank() }
                    NovelChapterContent(chapter.id, chTitle, paras)
                }
                chapter.id.startsWith("gutpart:") -> {
                    val payload = chapter.id.removePrefix("gutpart:")
                    val partIdx = payload.substringBefore("|").toIntOrNull() ?: 0
                    val url = payload.substringAfter("|")
                    val raw = getString(url) ?: error("Teks Gutendex gagal dimuat")
                    val clean = raw.substringAfter("*** START OF", raw).substringBefore("*** END OF").trim()
                    val chunkSize = 4200
                    val start = (partIdx * chunkSize).coerceAtMost(clean.length)
                    val end = ((partIdx + 1) * chunkSize).coerceAtMost(clean.length)
                    val slice = clean.substring(start, end)
                    val paras = slice.split(Regex("\\r?\\n\\s*\\r?\\n"))
                        .map { it.replace(Regex("\\s+"), " ").trim() }
                        .filter { it.isNotBlank() }
                    NovelChapterContent(chapter.id, chapter.title, paras)
                }
                chapter.id.startsWith("html:") -> {
                    val pageUrl = chapter.id.removePrefix("html:").trim()
                    val html = getString(pageUrl, pageUrl) ?: error("Gagal memuat chapter")
                    val doc = Jsoup.parse(html, pageUrl)
                    val chTitle = doc.selectFirst("h1, h2.entry-title")?.text()?.trim().orEmpty().ifBlank { chapter.title }
                    val container = doc.selectFirst(
                        ".reading-content, .epcontent, .entry-content, .text-left, article, main"
                    ) ?: doc.body()
                    val paras = container.select("p")
                        .map { it.text().trim() }
                        .filter { p ->
                            p.length > 2 &&
                                !p.contains("Pengaturan ini tersimpan", true) &&
                                !p.contains("Masuk agar tersimpan", true)
                        }
                    if (paras.isEmpty()) error("Konten teks chapter kosong atau diproteksi")
                    NovelChapterContent(chapter.id, chTitle, paras)
                }
                else -> error("Format chapter tidak dikenal")
            }
        }
    }
}
