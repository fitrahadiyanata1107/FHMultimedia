package com.fh.multimedia.data.remote

import android.util.Base64
import android.util.Log
import com.fh.multimedia.data.model.ResolvedPlayableStream
import com.fh.multimedia.data.model.SubtitleTrackItem
import com.fh.multimedia.data.model.VideoEpisode
import com.fh.multimedia.data.model.VideoSeries
import com.fh.multimedia.data.model.VideoSeriesDetail
import com.fh.multimedia.data.model.VideoSourceType
import com.fh.multimedia.data.model.VideoStreamServer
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
import org.jsoup.nodes.Document
import java.net.URLEncoder
import java.util.Locale
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec

class ExtendedVideoSources(private val client: OkHttpClient) {

    val verifiedExtra = NewVerifiedVideoSources(client)

    companion object {
        private const val TAG = "AIComicVideoExt"
        private const val UA =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"

        const val ANIME_INDO_BASE = "https://anime-indo.lol"
        const val ANIMASU_BASE = "https://animasuid.com"
        const val LAYAR_ASIA_BASE = "https://server-1.layar.asia"
        const val DONGHUA_WORLD_BASE = "https://donghuaworld.com"
        const val DRAMABOX_BASE = "https://www.dramaboxdb.com"
        private const val ANILIST_URL = "https://graphql.anilist.co"
        private const val ANIMEX_BASE = "https://animex.one"
        private const val ANIMEX_API = "https://pp.animex.one/rest/api"
        private const val TMDB_BASE = "https://api.themoviedb.org/3"
        private const val TMDB_IMG = "https://image.tmdb.org/t/p/w500"
        private const val TMDB_BEARER =
            "eyJhbGciOiJIUzI1NiJ9.eyJhdWQiOiI0MTAzZmMzMDY1YzEyMmViNWRiNmJkY2ZmNzQ5ZmRlNyIsIm5iZiI6MTY2ODA2NDAzNC4yNDk5OTk4LCJzdWIiOiI2MzZjYTMyMjA0OTlmMjAwN2ZlYjA4MWEiLCJzY29wZXMiOlsiYXBpX3JlYWQiXSwidmVyc2lvbiI6MX0.tjvtYPTPfLOyMdOouQ14GGgOzmfnZRW4RgvOzfoq19w"
    }

    private fun isJunkHref(href: String): Boolean {
        val low = href.lowercase()
        return low.isBlank() ||
            low.contains("/feed") ||
            low.contains("/wp-json") ||
            low.contains("/wp-content") ||
            low.contains("/tag/") ||
            low.contains("/genre/") ||
            low.contains("/country/") ||
            low.contains("/page/") ||
            low.startsWith("javascript:") ||
            low.startsWith("about:")
    }

    private fun fixUrl(base: String, raw: String?): String {
        val u = raw?.trim().orEmpty()
        if (u.isBlank()) return ""
        if (u.startsWith("http://") || u.startsWith("https://")) return u
        if (u.startsWith("//")) return "https:$u"
        return if (u.startsWith("/")) "${base.trimEnd('/')}$u" else "${base.trimEnd('/')}/$u"
    }

    private suspend fun getHtml(url: String, referer: String? = null): String? =
        withContext(Dispatchers.IO) {
            runCatching {
                val req = Request.Builder().url(url).header("User-Agent", UA).apply {
                    if (!referer.isNullOrBlank()) header("Referer", referer)
                }.build()
                client.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) {
                        Log.w(TAG, "HTTP ${resp.code} for $url")
                        null
                    } else {
                        resp.body?.string()
                    }
                }
            }.onFailure {
                Log.w(TAG, "Fetch error $url: ${it.message}")
            }.getOrNull()
        }

    // -------------------------------------------------------------------------
    // 1. AnimeIndo (anime-indo.lol)
    // -------------------------------------------------------------------------

    suspend fun fetchAnimeIndoHome(): List<VideoSeries> {
        val html = getHtml("$ANIME_INDO_BASE/", ANIME_INDO_BASE) ?: return emptyList()
        val doc = Jsoup.parse(html, ANIME_INDO_BASE)
        val out = mutableListOf<VideoSeries>()
        val seen = HashSet<String>()
        for (a in doc.select("div.menu a[href]")) {
            val href = a.attr("href").trim()
            if (isJunkHref(href)) continue
            val inner = a.selectFirst("div.list-anime") ?: continue
            val title = inner.selectFirst("p")?.text()?.trim()?.ifBlank { a.text().trim() } ?: continue
            val img = inner.selectFirst("img")?.let {
                it.attr("data-original").ifBlank { it.attr("src") }
            } ?: ""
            val ep = inner.selectFirst("span.eps")?.text()?.trim().orEmpty()
            val cleanSlug = href.trimEnd('/').substringAfterLast("/")
                .replace(Regex("-episode-\\d+.*$"), "")
                .trim()
            if (cleanSlug.isBlank() || !seen.add(cleanSlug)) continue
            out.add(
                VideoSeries(
                    id = "ai:$cleanSlug",
                    source = VideoSourceType.ANIMEINDO,
                    title = title,
                    posterUrl = fixUrl(ANIME_INDO_BASE, img),
                    status = "Ongoing",
                    episodeBadge = ep.ifBlank { "Sub ID" }
                )
            )
        }
        Log.i(TAG, "AnimeIndo home: ${out.size} items")
        return out.take(30)
    }

    suspend fun searchAnimeIndo(query: String): List<VideoSeries> {
        val enc = URLEncoder.encode(query.trim(), "UTF-8")
        val html = getHtml("$ANIME_INDO_BASE/search.php?q=$enc", ANIME_INDO_BASE) ?: return emptyList()
        val doc = Jsoup.parse(html, ANIME_INDO_BASE)
        val out = mutableListOf<VideoSeries>()
        val seen = HashSet<String>()
        for (row in doc.select("table.otable tr, div.menu a[href]")) {
            val link = row.selectFirst("td.videsc a[href]") ?: if (row.tagName() == "a") row else continue
            val href = link.attr("href").trim()
            if (isJunkHref(href)) continue
            val title = link.text().trim().ifBlank { row.selectFirst("p")?.text()?.trim().orEmpty() }
            if (title.isBlank()) continue
            val img = row.selectFirst("td.vithumb img, img")?.let {
                it.attr("data-original").ifBlank { it.attr("src") }
            } ?: ""
            val slug = href.trimEnd('/').substringAfterLast("/")
                .replace(Regex("-episode-\\d+.*$"), "")
            if (slug.isBlank() || !seen.add(slug)) continue
            out.add(
                VideoSeries(
                    id = "ai:$slug",
                    source = VideoSourceType.ANIMEINDO,
                    title = title,
                    posterUrl = fixUrl(ANIME_INDO_BASE, img),
                    status = "Sub ID",
                    episodeBadge = "AnimeIndo"
                )
            )
        }
        return out
    }

    suspend fun fetchAnimeIndoDetail(seriesId: String): VideoSeriesDetail? {
        val slug = seriesId.removePrefix("ai:").trim()
        val url = "$ANIME_INDO_BASE/anime/$slug/"
        val html = getHtml(url, ANIME_INDO_BASE) ?: return null
        val doc = Jsoup.parse(html, ANIME_INDO_BASE)
        val title = doc.selectFirst("h1.title, h2.title, h1")?.text()?.trim().orEmpty().ifBlank { slug }
        val poster = doc.selectFirst("div.detail img")?.let {
            fixUrl(ANIME_INDO_BASE, it.attr("data-original").ifBlank { it.attr("src") })
        }.orEmpty()
        val synopsis = doc.select("div.detail p").text().trim()
        val genres = doc.select("div.detail li a").map { it.text().trim() }.filter { it.isNotBlank() }
        val eps = doc.select("div.ep a[href]").mapNotNull { a ->
            val epHref = fixUrl(ANIME_INDO_BASE, a.attr("href"))
            if (isJunkHref(epHref)) null
            else VideoEpisode(
                id = "epurl:$epHref",
                title = "Episode ${a.text().trim()}",
                episodeNumber = a.text().trim()
            )
        }.reversed()
        if (eps.isEmpty()) return null
        return VideoSeriesDetail(
            series = VideoSeries(seriesId, VideoSourceType.ANIMEINDO, title, poster),
            synopsis = synopsis,
            genres = genres,
            episodes = eps
        )
    }

    // -------------------------------------------------------------------------
    // 2. Animasu (animasuid.com)
    // -------------------------------------------------------------------------

    suspend fun fetchAnimasuHome(): List<VideoSeries> {
        val html = getHtml("$ANIMASU_BASE/", ANIMASU_BASE) ?: return emptyList()
        return parseAnimasuCards(Jsoup.parse(html, ANIMASU_BASE)).take(30)
    }

    suspend fun searchAnimasu(query: String): List<VideoSeries> {
        val enc = URLEncoder.encode(query.trim(), "UTF-8")
        val html = getHtml("$ANIMASU_BASE/?s=$enc", ANIMASU_BASE) ?: return emptyList()
        return parseAnimasuCards(Jsoup.parse(html, ANIMASU_BASE))
    }

    private fun parseAnimasuCards(doc: Document): List<VideoSeries> {
        val out = mutableListOf<VideoSeries>()
        val seen = HashSet<String>()
        for (item in doc.select("div.item, div.film-poster, article.bs, article")) {
            val a = item.selectFirst(".bsx a[href], a[href]") ?: continue
            val href = fixUrl(ANIMASU_BASE, a.attr("href"))
            if (isJunkHref(href)) continue
            val title = a.attr("title").ifBlank {
                item.selectFirst("h3, h2, .tt, .title, .film-name")?.text().orEmpty()
            }.trim()
            if (title.isBlank() || !seen.add(href)) continue
            val img = item.selectFirst("img")?.let {
                it.attr("data-src").ifBlank { it.attr("src") }
            } ?: ""
            val badge = item.selectFirst(".epx, .status, .typez")?.text()?.trim().orEmpty()
            val isCompleted = badge.contains("Tamat", true) ||
                badge.contains("Complete", true) ||
                badge.contains("Movie", true)
            out.add(
                VideoSeries(
                    id = "am:$href",
                    source = VideoSourceType.ANIMASU,
                    title = title,
                    posterUrl = fixUrl(ANIMASU_BASE, img),
                    status = if (isCompleted) "Completed" else "Ongoing",
                    episodeBadge = badge.ifBlank { "Movie/OVA" }
                )
            )
        }
        return out
    }

    suspend fun fetchAnimasuDetail(seriesId: String): VideoSeriesDetail? {
        val url = seriesId.removePrefix("am:").trim()
        val html = getHtml(url, ANIMASU_BASE) ?: return null
        val doc = Jsoup.parse(html, ANIMASU_BASE)
        val title = doc.selectFirst("h1")?.text()?.trim().orEmpty().ifBlank { "Anime Video" }
        val poster = doc.selectFirst("img[src*=uploads], .thumb img, img")?.let {
            fixUrl(ANIMASU_BASE, it.attr("data-src").ifBlank { it.attr("src") })
        }.orEmpty()
        val synopsis = doc.select(".sinopsis p, .entry-content p").text().trim()
        val eps = doc.select(".eplister li a[href], div.eps a[href]").mapNotNull { a ->
            val u = fixUrl(ANIMASU_BASE, a.attr("href"))
            if (isJunkHref(u)) null
            else VideoEpisode("epurl:$u", a.text().trim().ifBlank { "Watch" })
        }.ifEmpty {
            listOf(VideoEpisode("epurl:$url", "Full Video / Movie", "1"))
        }
        return VideoSeriesDetail(
            series = VideoSeries(seriesId, VideoSourceType.ANIMASU, title, poster, status = "Completed"),
            synopsis = synopsis,
            genres = doc.select("a[rel=tag], .genxed a").map { it.text().trim() },
            episodes = eps
        )
    }

    // -------------------------------------------------------------------------
    // 3. LayarAsia (server-1.layar.asia) - Drama Korea, Drachin, Asian Drama
    // -------------------------------------------------------------------------

    suspend fun fetchLayarAsiaHome(): List<VideoSeries> {
        val urls = listOf(
            "$LAYAR_ASIA_BASE/series/?genre%5B%5D=drama-korea&order=update",
            "$LAYAR_ASIA_BASE/series/?country%5B%5D=china&order=update",
            "$LAYAR_ASIA_BASE/series/"
        )
        val merged = mutableListOf<VideoSeries>()
        val seen = HashSet<String>()
        for (u in urls) {
            val html = getHtml(u, LAYAR_ASIA_BASE) ?: continue
            val doc = Jsoup.parse(html, LAYAR_ASIA_BASE)
            for (item in parseLayarAsiaCards(doc)) {
                if (seen.add(item.id)) merged.add(item)
            }
            if (merged.size >= 36) break
        }
        Log.i(TAG, "LayarAsia home: ${merged.size} items")
        return merged.take(36)
    }

    suspend fun searchLayarAsia(query: String): List<VideoSeries> {
        val enc = URLEncoder.encode(query.trim(), "UTF-8")
        val html = getHtml("$LAYAR_ASIA_BASE/?s=$enc", LAYAR_ASIA_BASE) ?: return emptyList()
        return parseLayarAsiaCards(Jsoup.parse(html, LAYAR_ASIA_BASE))
    }

    private fun parseLayarAsiaCards(doc: Document): List<VideoSeries> {
        val out = mutableListOf<VideoSeries>()
        val seen = HashSet<String>()
        for (art in doc.select("article.bs, .listupd article")) {
            val a = art.selectFirst(".bsx a[href], a[href]") ?: continue
            val rawHref = fixUrl(LAYAR_ASIA_BASE, a.attr("href"))
            if (isJunkHref(rawHref)) continue
            val title = a.attr("title").ifBlank {
                art.selectFirst(".tt, .title, h2, h3")?.ownText().orEmpty()
            }.trim()
            if (title.isBlank() || !seen.add(rawHref)) continue
            val img = art.selectFirst("img")?.let {
                it.attr("data-src").ifBlank { it.attr("src") }
            } ?: ""
            val badge = art.selectFirst(".epx, .typez")?.text()?.trim().orEmpty()
            val isCompleted = badge.contains("Complete", true) ||
                badge.contains("Tamat", true) ||
                badge.contains("Movie", true)
            out.add(
                VideoSeries(
                    id = "la:$rawHref",
                    source = VideoSourceType.LAYARASIA,
                    title = title,
                    posterUrl = fixUrl(LAYAR_ASIA_BASE, img),
                    status = if (isCompleted) "Completed" else "Ongoing",
                    episodeBadge = badge.ifBlank { "Drama" }
                )
            )
        }
        return out
    }

    suspend fun fetchLayarAsiaDetail(seriesId: String): VideoSeriesDetail? {
        var pageUrl = seriesId.removePrefix("la:").trim()
        if (isJunkHref(pageUrl)) return null
        val html = getHtml(pageUrl, LAYAR_ASIA_BASE) ?: return null
        var doc = Jsoup.parse(html, LAYAR_ASIA_BASE)

        if (!pageUrl.contains("/series/")) {
            val parentSeries = doc.selectFirst(".breadcrumb a[href*=/series/], .nvs a[href*=/series/], a.all-ep[href*=/series/]")
                ?.attr("href")?.let { fixUrl(LAYAR_ASIA_BASE, it) }
            if (!parentSeries.isNullOrBlank() && !isJunkHref(parentSeries)) {
                val pHtml = getHtml(parentSeries, LAYAR_ASIA_BASE)
                if (pHtml != null) {
                    pageUrl = parentSeries
                    doc = Jsoup.parse(pHtml, LAYAR_ASIA_BASE)
                }
            }
        }

        val title = doc.selectFirst("h1.entry-title, h1")?.text()?.trim().orEmpty().ifBlank { "Asian Drama" }
        val poster = doc.selectFirst(".thumb img, .ime img, img")?.let {
            fixUrl(LAYAR_ASIA_BASE, it.attr("data-src").ifBlank { it.attr("src") })
        }.orEmpty()
        val synopsis = doc.select(".entry-content p, .sinopsis p").text().trim()
        val genres = doc.select(".genxed a, .spe a[rel=tag]").map { it.text().trim() }
        val statusText = doc.select(".spe span").text()
        val isCompleted = statusText.contains("Completed", true) || statusText.contains("Tamat", true)

        val eps = doc.select(".eplister li a[href], .episodelst li a[href]").mapNotNull { a ->
            val u = fixUrl(LAYAR_ASIA_BASE, a.attr("href"))
            if (isJunkHref(u)) null
            else {
                val epNum = a.selectFirst(".epl-num")?.text()?.trim().orEmpty()
                val epTitle = a.selectFirst(".epl-title")?.text()?.trim()
                    ?: a.text().trim().ifBlank { "Episode $epNum" }
                val date = a.selectFirst(".epl-date")?.text()?.trim().orEmpty()
                VideoEpisode("epurl:$u", epTitle, epNum, date)
            }
        }.ifEmpty {
            listOf(VideoEpisode("epurl:$pageUrl", "Full Episode / Movie", "1"))
        }

        return VideoSeriesDetail(
            series = VideoSeries(seriesId, VideoSourceType.LAYARASIA, title, poster, if (isCompleted) "Completed" else "Ongoing"),
            synopsis = synopsis,
            genres = genres,
            episodes = eps
        )
    }

    // -------------------------------------------------------------------------
    // 4. DonghuaWorld (donghuaworld.com)
    // -------------------------------------------------------------------------

    suspend fun fetchDonghuaWorldHome(): List<VideoSeries> {
        val html = getHtml("$DONGHUA_WORLD_BASE/", DONGHUA_WORLD_BASE) ?: return emptyList()
        return parseWpAnimeStreamCards(Jsoup.parse(html, DONGHUA_WORLD_BASE), DONGHUA_WORLD_BASE, VideoSourceType.DONGHUAWORLD, "dw:")
            .take(30)
    }

    suspend fun searchDonghuaWorld(query: String): List<VideoSeries> {
        val enc = URLEncoder.encode(query.trim(), "UTF-8")
        val html = getHtml("$DONGHUA_WORLD_BASE/?s=$enc", DONGHUA_WORLD_BASE) ?: return emptyList()
        return parseWpAnimeStreamCards(Jsoup.parse(html, DONGHUA_WORLD_BASE), DONGHUA_WORLD_BASE, VideoSourceType.DONGHUAWORLD, "dw:")
    }

    private fun parseWpAnimeStreamCards(
        doc: Document,
        base: String,
        srcType: VideoSourceType,
        prefix: String
    ): List<VideoSeries> {
        val out = mutableListOf<VideoSeries>()
        val seen = HashSet<String>()
        for (card in doc.select("div.bs div.bsx, article.bs div.bsx")) {
            val a = card.selectFirst("a[href]") ?: continue
            val rawHref = fixUrl(base, a.attr("href"))
            if (isJunkHref(rawHref)) continue
            val cleanHref = rawHref.replace(Regex("-episode-\\d+[^/]*/?$"), "/")
            val title = a.attr("title").ifBlank { card.selectFirst(".tt, h2")?.text().orEmpty() }
                .replace(Regex("\\s+Episode\\s+\\d+.*$", RegexOption.IGNORE_CASE), "")
                .trim()
            if (title.isBlank() || !seen.add(cleanHref)) continue
            val img = card.selectFirst("img")?.let {
                it.attr("data-src").ifBlank { it.attr("src") }
            } ?: ""
            val badge = card.selectFirst(".epx, .sb")?.text()?.trim().orEmpty()
            val isCompleted = badge.contains("Complete", true) || badge.contains("Tamat", true)
            out.add(
                VideoSeries(
                    id = "$prefix$cleanHref",
                    source = srcType,
                    title = title,
                    posterUrl = fixUrl(base, img),
                    status = if (isCompleted) "Completed" else "Ongoing",
                    episodeBadge = badge.ifBlank { "Multi-Sub" }
                )
            )
        }
        return out
    }

    suspend fun fetchDonghuaWorldDetail(seriesId: String): VideoSeriesDetail? {
        var pageUrl = seriesId.removePrefix("dw:").trim()
        if (isJunkHref(pageUrl)) return null
        val html = getHtml(pageUrl, DONGHUA_WORLD_BASE) ?: return null
        var doc = Jsoup.parse(html, DONGHUA_WORLD_BASE)

        if (pageUrl.contains("-episode-")) {
            val parent = doc.selectFirst(".breadcrumb a[href*=/anime/], .nvs.nvsc a[href], .allc a[href]")?.attr("href")
            if (!parent.isNullOrBlank() && !isJunkHref(parent)) {
                val pUrl = fixUrl(DONGHUA_WORLD_BASE, parent)
                getHtml(pUrl, DONGHUA_WORLD_BASE)?.let {
                    pageUrl = pUrl
                    doc = Jsoup.parse(it, DONGHUA_WORLD_BASE)
                }
            }
        }

        val title = doc.selectFirst("h1.entry-title, h1")?.text()?.trim().orEmpty().ifBlank { "Donghua" }
        val poster = doc.selectFirst(".thumb img, img")?.let {
            fixUrl(DONGHUA_WORLD_BASE, it.attr("data-src").ifBlank { it.attr("src") })
        }.orEmpty()
        val synopsis = doc.select(".entry-content p, .sinopsis p").text().trim()
        val eps = doc.select(".eplister li a[href]").mapNotNull { a ->
            val u = fixUrl(DONGHUA_WORLD_BASE, a.attr("href"))
            if (isJunkHref(u)) null
            else {
                val num = a.selectFirst(".epl-num")?.text()?.trim().orEmpty()
                val t = a.selectFirst(".epl-title")?.text()?.trim().orEmpty().ifBlank { "Episode $num" }
                VideoEpisode("epurl:$u", t, num)
            }
        }.ifEmpty {
            listOf(VideoEpisode("epurl:$pageUrl", "Watch Episode", "1"))
        }
        val statusText = doc.select(".spe span").text()
        val isCompleted = statusText.contains("Completed", true)
        return VideoSeriesDetail(
            series = VideoSeries(seriesId, VideoSourceType.DONGHUAWORLD, title, poster, if (isCompleted) "Completed" else "Ongoing"),
            synopsis = synopsis,
            genres = doc.select(".genxed a").map { it.text().trim() },
            episodes = eps
        )
    }

    // -------------------------------------------------------------------------
    // 5. DramaBox Short Drama (dramaboxdb.com/in - Free Unlocked MP4s)
    // -------------------------------------------------------------------------

    private fun extractNextDataJson(html: String?): JSONObject? {
        if (html.isNullOrBlank()) return null
        val m = Regex("""<script\s+id="__NEXT_DATA__"\s+type="application/json">(.*?)</script>""", RegexOption.DOT_MATCHES_ALL)
            .find(html) ?: return null
        return runCatching { JSONObject(m.groupValues[1]) }.getOrNull()
    }

    private fun normalizeDramaBoxCover(url: String): String =
        url.trim().replace(Regex("(\\.dramaboxdb\\.com/[^?#]*?)@[^/?#]+", RegexOption.IGNORE_CASE), "$1")

    suspend fun fetchDramaBoxHome(): List<VideoSeries> {
        val homeHtml = getHtml("$DRAMABOX_BASE/in", DRAMABOX_BASE)
        val genreHtml = getHtml("$DRAMABOX_BASE/in/genres", DRAMABOX_BASE)
        val out = mutableListOf<VideoSeries>()
        val seen = HashSet<String>()

        fun parseBookObj(b: JSONObject?) {
            if (b == null) return
            val bookId = b.optString("bookId").ifBlank { b.optString("id") }.trim()
            val title = b.optString("bookName").ifBlank { b.optString("name") }.trim()
            if (bookId.isBlank() || title.isBlank() || !seen.add(bookId)) return
            val cover = normalizeDramaBoxCover(b.optString("cover").ifBlank { b.optString("coverWap") })
            val epCount = b.optInt("chapterCount", 0).takeIf { it > 0 } ?: b.optInt("totalEpisodes", 0)
            val badge = if (epCount > 0) "Short $epCount Ep" else "DramaBox ID"
            out.add(
                VideoSeries(
                    id = "db:$bookId",
                    source = VideoSourceType.DRAMABOX,
                    title = title,
                    posterUrl = cover,
                    status = if (b.optInt("isEnd", 0) == 1) "Completed" else "Ongoing",
                    episodeBadge = badge
                )
            )
        }

        extractNextDataJson(homeHtml)?.optJSONObject("props")?.optJSONObject("pageProps")?.let { pp ->
            val big = pp.optJSONArray("bigList") ?: JSONArray()
            for (i in 0 until big.length()) parseBookObj(big.optJSONObject(i))
            val small = pp.optJSONArray("smallData") ?: JSONArray()
            for (i in 0 until small.length()) {
                val grp = small.optJSONObject(i) ?: continue
                val items = grp.optJSONArray("items") ?: grp.optJSONArray("bookList") ?: JSONArray()
                for (j in 0 until items.length()) parseBookObj(items.optJSONObject(j))
            }
        }

        extractNextDataJson(genreHtml)?.optJSONObject("props")?.optJSONObject("pageProps")?.let { pp ->
            val list = pp.optJSONArray("bookList") ?: JSONArray()
            for (i in 0 until list.length()) parseBookObj(list.optJSONObject(i))
        }

        Log.i(TAG, "DramaBox home: ${out.size} items")
        return out
    }

    suspend fun searchDramaBox(query: String): List<VideoSeries> {
        val enc = URLEncoder.encode(query.trim(), "UTF-8")
        val html = getHtml("$DRAMABOX_BASE/in/search?searchValue=$enc", DRAMABOX_BASE)
        val pp = extractNextDataJson(html)?.optJSONObject("props")?.optJSONObject("pageProps") ?: return emptyList()
        val list = pp.optJSONArray("bookList") ?: return emptyList()
        val out = mutableListOf<VideoSeries>()
        for (i in 0 until list.length()) {
            val b = list.optJSONObject(i) ?: continue
            val bookId = b.optString("bookId").ifBlank { b.optString("id") }.trim()
            val title = b.optString("bookName").ifBlank { b.optString("title") }.trim()
            if (bookId.isBlank() || title.isBlank()) continue
            val cover = normalizeDramaBoxCover(b.optString("cover").ifBlank { b.optString("coverWap") })
            out.add(
                VideoSeries(
                    id = "db:$bookId",
                    source = VideoSourceType.DRAMABOX,
                    title = title,
                    posterUrl = cover,
                    status = if (b.optInt("isEnd", 0) == 1) "Completed" else "Ongoing",
                    episodeBadge = "DramaBox"
                )
            )
        }
        return out
    }

    suspend fun fetchDramaBoxDetail(seriesId: String): VideoSeriesDetail? {
        val bookId = seriesId.removePrefix("db:").trim()
        val html = getHtml("$DRAMABOX_BASE/in/ep/$bookId", DRAMABOX_BASE) ?: return null
        val pp = extractNextDataJson(html)?.optJSONObject("props")?.optJSONObject("pageProps") ?: return null
        val bookInfo = pp.optJSONObject("bookInfo")
        val title = bookInfo?.optString("bookName").orEmpty().ifBlank { "Drama Pendek" }
        val poster = normalizeDramaBoxCover(bookInfo?.optString("cover").orEmpty())
        val synopsis = bookInfo?.optString("introduction").orEmpty().ifBlank { "Drama pendek Asia Sub Indo" }
        val tagsArr = bookInfo?.optJSONArray("typeTwoNames") ?: bookInfo?.optJSONArray("tags") ?: JSONArray()
        val genres = (0 until tagsArr.length()).mapNotNull { idx -> tagsArr.optString(idx).takeIf { it.isNotBlank() } }

        val chArr = pp.optJSONArray("chapterList") ?: JSONArray()
        val playableEps = mutableListOf<VideoEpisode>()
        for (i in 0 until chArr.length()) {
            val ch = chArr.optJSONObject(i) ?: continue
            val unlock = ch.optBoolean("unlock", false)
            val streamUrl = ch.optString("mp4").ifBlank { ch.optString("m3u8Url") }.trim()
            // Strict rule: ONLY include episodes that actually have an unlocked playable stream!
            if (!unlock || streamUrl.isBlank()) continue
            val idx = ch.optInt("index", i) + 1
            val epTitle = "Episode $idx"
            playableEps.add(
                VideoEpisode(
                    id = "dbplay:$streamUrl",
                    title = epTitle,
                    episodeNumber = idx.toString()
                )
            )
        }
        if (playableEps.isEmpty()) return null
        return VideoSeriesDetail(
            series = VideoSeries(seriesId, VideoSourceType.DRAMABOX, title, poster, episodeBadge = "${playableEps.size} Ep Playable"),
            synopsis = synopsis,
            genres = genres,
            episodes = playableEps
        )
    }

    // -------------------------------------------------------------------------
    // 6. Movies & Series HD (Filmanesia / Cinextma / Meowly / KiduyuTv TMDB + Embeds)
    // -------------------------------------------------------------------------

    private suspend fun getTmdbJson(pathAndQuery: String): JSONObject? =
        withContext(Dispatchers.IO) {
            runCatching {
                val req = Request.Builder()
                    .url("$TMDB_BASE$pathAndQuery")
                    .header("Authorization", "Bearer $TMDB_BEARER")
                    .header("Accept", "application/json")
                    .header("User-Agent", UA)
                    .build()
                client.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) null
                    else resp.body?.string()?.let { JSONObject(it) }
                }
            }.getOrNull()
        }

    private fun parseTmdbList(arr: JSONArray?, fallbackMediaType: String? = null): List<VideoSeries> {
        if (arr == null) return emptyList()
        val out = mutableListOf<VideoSeries>()
        val seen = HashSet<String>()
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val mediaType = obj.optString("media_type").ifBlank { fallbackMediaType ?: "movie" }.lowercase()
            if (mediaType != "movie" && mediaType != "tv") continue
            val tmdbId = obj.optLong("id", 0L)
            if (tmdbId <= 0L) continue
            val title = obj.optString("title").ifBlank { obj.optString("name") }.trim()
            val posterPath = obj.optString("poster_path").trim()
            if (title.isBlank() || posterPath.isBlank() || posterPath == "null") continue
            val uniqueId = "tmdb:$mediaType:$tmdbId"
            if (!seen.add(uniqueId)) continue
            val vote = obj.optDouble("vote_average", 0.0)
            val date = obj.optString("release_date").ifBlank { obj.optString("first_air_date") }.take(4)
            val badge = buildString {
                append(if (mediaType == "tv") "Series" else "Movie")
                if (date.isNotBlank()) append(" • $date")
            }
            out.add(
                VideoSeries(
                    id = uniqueId,
                    source = VideoSourceType.MOVIES_HD,
                    title = title,
                    posterUrl = "$TMDB_IMG$posterPath",
                    status = if (mediaType == "movie") "Completed" else "Ongoing",
                    episodeBadge = badge,
                    score = if (vote > 0.0) String.format(Locale.US, "%.1f", vote) else ""
                )
            )
        }
        return out
    }

    suspend fun fetchMoviesHdHome(): List<VideoSeries> {
        val t1 = getTmdbJson("/trending/all/week?language=id-ID")?.optJSONArray("results")
        val t2 = getTmdbJson("/movie/popular?language=id-ID&page=1")?.optJSONArray("results")
        val t3 = getTmdbJson("/tv/popular?language=id-ID&page=1")?.optJSONArray("results")
        val merged = (parseTmdbList(t1) + parseTmdbList(t2, "movie") + parseTmdbList(t3, "tv"))
            .distinctBy { it.id }
            .take(36)
        Log.i(TAG, "MoviesHD home: ${merged.size} items")
        return merged
    }

    /**
     * Multi-category Movie & TV catalog from NetPrime + NoFlix + App-Release:
     * Trending, Indonesia Regional, Now Playing, Top Rated, Action, Sci-Fi, Horror, Comedy/Family, Upcoming.
     */
    suspend fun fetchMoviesHdCategories(): Map<String, List<VideoSeries>> =
        withContext(Dispatchers.IO) {
            coroutineScope {
                val trendingDef = async {
                    parseTmdbList(getTmdbJson("/trending/all/day?language=id-ID")?.optJSONArray("results"))
                }
                val indoDef = async {
                    val m = parseTmdbList(getTmdbJson("/discover/movie?language=id-ID&sort_by=popularity.desc&with_origin_country=ID&vote_count.gte=5")?.optJSONArray("results"), "movie")
                    val t = parseTmdbList(getTmdbJson("/discover/tv?language=id-ID&sort_by=popularity.desc&with_origin_country=ID&vote_count.gte=3")?.optJSONArray("results"), "tv")
                    (m + t).distinctBy { it.id }
                }
                val nowPlayingDef = async {
                    parseTmdbList(getTmdbJson("/movie/now_playing?language=id-ID&page=1")?.optJSONArray("results"), "movie")
                }
                val topRatedDef = async {
                    val m = parseTmdbList(getTmdbJson("/movie/top_rated?language=id-ID&page=1")?.optJSONArray("results"), "movie")
                    val t = parseTmdbList(getTmdbJson("/tv/top_rated?language=id-ID&page=1")?.optJSONArray("results"), "tv")
                    (m + t).distinctBy { it.id }
                }
                val actionDef = async {
                    parseTmdbList(getTmdbJson("/discover/movie?language=id-ID&sort_by=popularity.desc&with_genres=28,12")?.optJSONArray("results"), "movie")
                }
                val scifiDef = async {
                    parseTmdbList(getTmdbJson("/discover/movie?language=id-ID&sort_by=popularity.desc&with_genres=878,14")?.optJSONArray("results"), "movie")
                }
                val horrorDef = async {
                    parseTmdbList(getTmdbJson("/discover/movie?language=id-ID&sort_by=popularity.desc&with_genres=27,53")?.optJSONArray("results"), "movie")
                }
                val comedyDef = async {
                    parseTmdbList(getTmdbJson("/discover/movie?language=id-ID&sort_by=popularity.desc&with_genres=35,16,10751")?.optJSONArray("results"), "movie")
                }
                val upcomingDef = async {
                    parseTmdbList(getTmdbJson("/movie/upcoming?language=id-ID&page=1")?.optJSONArray("results"), "movie")
                }

                linkedMapOf(
                    "trending" to trendingDef.await().take(24),
                    "indonesia" to indoDef.await().take(24),
                    "now_playing" to nowPlayingDef.await().take(24),
                    "top_rated" to topRatedDef.await().take(24),
                    "action" to actionDef.await().take(24),
                    "scifi" to scifiDef.await().take(24),
                    "horror" to horrorDef.await().take(24),
                    "comedy" to comedyDef.await().take(24),
                    "upcoming" to upcomingDef.await().take(24)
                )
            }
        }

    suspend fun searchMoviesHd(query: String): List<VideoSeries> {
        val enc = URLEncoder.encode(query.trim(), "UTF-8")
        val res = getTmdbJson("/search/multi?query=$enc&language=id-ID&include_adult=false")?.optJSONArray("results")
        return parseTmdbList(res)
    }

    suspend fun fetchMoviesHdDetail(seriesId: String): VideoSeriesDetail? {
        val parts = seriesId.removePrefix("tmdb:").split(":")
        val mediaType = parts.getOrNull(0)?.ifBlank { "movie" } ?: "movie"
        val tmdbId = parts.getOrNull(1)?.trim().orEmpty()
        if (tmdbId.isBlank()) return null

        val info = getTmdbJson("/$mediaType/$tmdbId?language=id-ID") ?: return null
        val title = info.optString("title").ifBlank { info.optString("name") }.trim().ifBlank { "Movie $tmdbId" }
        val posterPath = info.optString("poster_path").trim()
        val poster = if (posterPath.isNotBlank() && posterPath != "null") "$TMDB_IMG$posterPath" else ""
        val synopsis = info.optString("overview").trim().ifBlank { "Tonton Movie & Series HD Subtitle Indonesia." }
        val genresArr = info.optJSONArray("genres") ?: JSONArray()
        val genres = (0 until genresArr.length()).mapNotNull { i ->
            genresArr.optJSONObject(i)?.optString("name")?.takeIf { it.isNotBlank() }
        }
        val trailerKey = runCatching {
            val vids = getTmdbJson("/$mediaType/$tmdbId/videos?language=en-US")?.optJSONArray("results") ?: JSONArray()
            var foundKey = ""
            for (i in 0 until vids.length()) {
                val v = vids.optJSONObject(i) ?: continue
                if (v.optString("site").equals("YouTube", true) &&
                    v.optString("type").equals("Trailer", true)
                ) {
                    foundKey = v.optString("key")
                    if (foundKey.isNotBlank()) break
                }
            }
            if (foundKey.isBlank()) {
                for (i in 0 until vids.length()) {
                    val v = vids.optJSONObject(i) ?: continue
                    if (v.optString("site").equals("YouTube", true)) {
                        foundKey = v.optString("key")
                        if (foundKey.isNotBlank()) break
                    }
                }
            }
            foundKey
        }.getOrDefault("")

        val episodes = if (mediaType == "tv") {
            val s1 = getTmdbJson("/tv/$tmdbId/season/1?language=id-ID")?.optJSONArray("episodes") ?: JSONArray()
            val list = mutableListOf<VideoEpisode>()
            for (i in 0 until s1.length()) {
                val epObj = s1.optJSONObject(i) ?: continue
                val epNum = epObj.optInt("episode_number", i + 1)
                val epName = epObj.optString("name").trim().ifBlank { "Episode $epNum" }
                list.add(
                    VideoEpisode(
                        id = "tmdbplay:tv:$tmdbId:1:$epNum",
                        title = "S1E$epNum • $epName",
                        episodeNumber = epNum.toString(),
                        date = epObj.optString("air_date")
                    )
                )
            }
            list.ifEmpty {
                listOf(VideoEpisode("tmdbplay:tv:$tmdbId:1:1", "Season 1 • Episode 1", "1"))
            }
        } else {
            listOf(VideoEpisode("tmdbplay:movie:$tmdbId:0:0", "Full Movie HD", "1", info.optString("release_date")))
        }

        return VideoSeriesDetail(
            series = VideoSeries(
                id = seriesId,
                source = VideoSourceType.MOVIES_HD,
                title = title,
                posterUrl = poster,
                status = if (mediaType == "movie") "Completed" else "Ongoing"
            ),
            synopsis = synopsis,
            genres = genres,
            episodes = episodes,
            trailerYoutubeKey = trailerKey
        )
    }

    // -------------------------------------------------------------------------
    // 7. Aniways (hazavi/aniways: AniList + AnimeX + FlixCloud Multi-Category)
    // -------------------------------------------------------------------------

    private suspend fun postAniListGraphQl(query: String, variables: JSONObject = JSONObject()): JSONObject? =
        withContext(Dispatchers.IO) {
            runCatching {
                val payload = JSONObject().put("query", query).put("variables", variables).toString()
                val req = Request.Builder()
                    .url(ANILIST_URL)
                    .post(payload.toRequestBody("application/json; charset=utf-8".toMediaType()))
                    .header("User-Agent", UA)
                    .build()
                client.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) null
                    else resp.body?.string()?.let { JSONObject(it) }?.optJSONObject("data")
                }
            }.getOrNull()
        }

    private fun parseAniListAnimeArray(arr: JSONArray?, badgeOverride: String? = null): List<VideoSeries> {
        if (arr == null) return emptyList()
        val out = mutableListOf<VideoSeries>()
        val seen = HashSet<String>()
        for (i in 0 until arr.length()) {
            val item = arr.optJSONObject(i) ?: continue
            val m = item.optJSONObject("media") ?: item
            val id = m.optInt("id", 0)
            if (id <= 0) continue
            val uid = "aw:$id"
            if (!seen.add(uid)) continue
            val titleObj = m.optJSONObject("title")
            val title = titleObj?.optString("english")?.takeIf { it != "null" && it.isNotBlank() }
                ?: titleObj?.optString("romaji")?.takeIf { it != "null" && it.isNotBlank() }
                ?: continue
            val poster = m.optJSONObject("coverImage")?.let {
                it.optString("extraLarge").takeIf { s -> s != "null" && s.isNotBlank() }
                    ?: it.optString("large")
            }.orEmpty()
            if (poster.isBlank() || poster == "null") continue
            val eps = m.optInt("episodes", 0)
            val score = m.optInt("averageScore", 0)
            val statusRaw = m.optString("status")
            val status = if (statusRaw == "FINISHED") "Completed" else "Ongoing"
            val epLabel = badgeOverride ?: when {
                eps > 0 -> "$eps Ep"
                item.has("episode") -> "Ep ${item.optInt("episode")}"
                else -> "Aniways"
            }
            out.add(
                VideoSeries(
                    id = uid,
                    source = VideoSourceType.ANIWAYS,
                    title = title,
                    posterUrl = poster,
                    status = status,
                    episodeBadge = epLabel,
                    score = if (score > 0) String.format(Locale.US, "%.1f", score / 10.0) else ""
                )
            )
        }
        return out
    }

    suspend fun fetchAniwaysCategories(): Map<String, List<VideoSeries>> =
        withContext(Dispatchers.IO) {
            coroutineScope {
                val fields = """
                    id
                    title { romaji english }
                    coverImage { large extraLarge }
                    episodes
                    averageScore
                    status
                """.trimIndent()

                val nowSec = System.currentTimeMillis() / 1000L
                val airingQ = """
                    query (${'$'}s: Int!, ${'$'}e: Int!) {
                      Page(page: 1, perPage: 25) {
                        airingSchedules(airingAt_greater: ${'$'}s, airingAt_lesser: ${'$'}e, sort: TIME) {
                          episode
                          media { $fields isAdult }
                        }
                      }
                    }
                """.trimIndent()
                val listQ = """
                    query (${'$'}sort: [MediaSort], ${'$'}status: MediaStatus) {
                      Page(page: 1, perPage: 25) {
                        media(type: ANIME, isAdult: false, sort: ${'$'}sort, status: ${'$'}status) {
                          $fields
                        }
                      }
                    }
                """.trimIndent()

                val airingDef = async {
                    val vars = JSONObject().put("s", nowSec - 12 * 3600).put("e", nowSec + 36 * 3600)
                    val arr = postAniListGraphQl(airingQ, vars)?.optJSONObject("Page")?.optJSONArray("airingSchedules")
                    parseAniListAnimeArray(arr)
                }
                val trendingDef = async {
                    val vars = JSONObject().put("sort", JSONArray().put("TRENDING_DESC"))
                    val arr = postAniListGraphQl(listQ, vars)?.optJSONObject("Page")?.optJSONArray("media")
                    parseAniListAnimeArray(arr)
                }
                val topDef = async {
                    val vars = JSONObject().put("sort", JSONArray().put("SCORE_DESC"))
                    val arr = postAniListGraphQl(listQ, vars)?.optJSONObject("Page")?.optJSONArray("media")
                    parseAniListAnimeArray(arr)
                }
                val releasingDef = async {
                    val vars = JSONObject().put("sort", JSONArray().put("POPULARITY_DESC")).put("status", "RELEASING")
                    val arr = postAniListGraphQl(listQ, vars)?.optJSONObject("Page")?.optJSONArray("media")
                    parseAniListAnimeArray(arr)
                }

                linkedMapOf(
                    "airingToday" to airingDef.await(),
                    "trending" to trendingDef.await(),
                    "topRanked" to topDef.await(),
                    "seasonal" to releasingDef.await()
                )
            }
        }

    suspend fun searchAniways(query: String): List<VideoSeries> {
        val q = """
            query (${'$'}search: String) {
              Page(page: 1, perPage: 25) {
                media(type: ANIME, isAdult: false, search: ${'$'}search, sort: SEARCH_MATCH) {
                  id title { romaji english } coverImage { large extraLarge } episodes averageScore status
                }
              }
            }
        """.trimIndent()
        val arr = postAniListGraphQl(q, JSONObject().put("search", query.trim()))
            ?.optJSONObject("Page")?.optJSONArray("media")
        return parseAniListAnimeArray(arr)
    }

    private fun animexSlugify(title: String): String {
        val clean = java.text.Normalizer.normalize(title, java.text.Normalizer.Form.NFKD)
            .replace(Regex("\\p{InCombiningDiacriticalMarks}+"), "")
        return clean.lowercase().replace(Regex("[^a-z0-9]+"), "-").trim('-').ifBlank { "anime" }
    }

    suspend fun fetchAniwaysDetail(seriesId: String): VideoSeriesDetail? {
        val anilistId = seriesId.removePrefix("aw:").trim().toIntOrNull() ?: return null
        val q = """
            query (${'$'}id: Int!) {
              Media(id: ${'$'}id, type: ANIME) {
                id
                title { romaji english }
                coverImage { large extraLarge }
                description(asHtml: false)
                episodes
                averageScore
                status
                genres
                studios(isMain: true) { nodes { name } }
                trailer { id site }
                nextAiringEpisode { episode }
              }
            }
        """.trimIndent()
        val m = postAniListGraphQl(q, JSONObject().put("id", anilistId))?.optJSONObject("Media") ?: return null
        val titleObj = m.optJSONObject("title")
        val eng = titleObj?.optString("english")?.takeIf { it != "null" && it.isNotBlank() }.orEmpty()
        val rom = titleObj?.optString("romaji")?.takeIf { it != "null" && it.isNotBlank() }.orEmpty()
        val title = eng.ifBlank { rom }.ifBlank { "Anime $anilistId" }
        val poster = m.optJSONObject("coverImage")?.let {
            it.optString("extraLarge").takeIf { s -> s != "null" && s.isNotBlank() } ?: it.optString("large")
        }.orEmpty()
        val syn = m.optString("description").replace(Regex("<[^>]+>"), "").trim().ifBlank { "Anime dari Aniways / AniList." }
        val genresArr = m.optJSONArray("genres") ?: JSONArray()
        val genres = (0 until genresArr.length()).mapNotNull { idx -> genresArr.optString(idx).takeIf { it.isNotBlank() } }
        val studio = m.optJSONObject("studios")?.optJSONArray("nodes")?.optJSONObject(0)?.optString("name").orEmpty()
        val trailerObj = m.optJSONObject("trailer")
        val trailerKey = if (trailerObj?.optString("site").equals("youtube", true)) {
            trailerObj?.optString("id").orEmpty()
        } else ""

        val nextEp = m.optJSONObject("nextAiringEpisode")?.optInt("episode", 0) ?: 0
        val totalEp = (m.optInt("episodes", 0).takeIf { it > 0 } ?: (nextEp - 1).coerceAtLeast(1)).coerceAtMost(200)
        val slugTitle = animexSlugify(eng.ifBlank { rom })

        val episodes = (totalEp downTo 1).map { epNum ->
            VideoEpisode(
                id = "awep:$anilistId:$epNum:$slugTitle",
                title = "Episode $epNum",
                episodeNumber = epNum.toString()
            )
        }
        return VideoSeriesDetail(
            series = VideoSeries(
                id = seriesId,
                source = VideoSourceType.ANIWAYS,
                title = title,
                posterUrl = poster,
                status = if (m.optString("status") == "FINISHED") "Completed" else "Ongoing",
                episodeBadge = "$totalEp Ep"
            ),
            synopsis = syn,
            studio = studio,
            genres = genres,
            episodes = episodes,
            trailerYoutubeKey = trailerKey
        )
    }

    // -------------------------------------------------------------------------
    // Episode Servers & Direct Video/Subtitle Stream Extractors
    // -------------------------------------------------------------------------

    suspend fun fetchEpisodeServers(episodeId: String, source: VideoSourceType): List<VideoStreamServer> {
        if (episodeId.startsWith("tmdbplay:")) {
            val p = episodeId.removePrefix("tmdbplay:").split(":")
            val type = p.getOrNull(0) ?: "movie"
            val id = p.getOrNull(1) ?: return emptyList()
            val season = p.getOrNull(2)?.toIntOrNull() ?: 1
            val epNum = p.getOrNull(3)?.toIntOrNull() ?: 1
            return if (type == "tv") {
                listOf(
                    VideoStreamServer("VidLink Sub ID", "HD", "https://vidlink.pro/tv/$id/$season/$epNum?primaryColor=6D28D9&autoplay=true&ds_lang=id", null, VideoSourceType.MOVIES_HD),
                    VideoStreamServer("VidSrc.cc (Mirror)", "HD", "https://vidsrc.cc/v2/embed/tv/$id/$season/$epNum", null, VideoSourceType.MOVIES_HD),
                    VideoStreamServer("Videasy HD", "HD", "https://player.videasy.net/tv/$id/$season/$epNum", null, VideoSourceType.MOVIES_HD),
                    VideoStreamServer("Vidrock HD (NetPrime)", "HD", "https://vidrock.net/tv/$id/$season/$epNum", null, VideoSourceType.MOVIES_HD),
                    VideoStreamServer("VidSrc.sh (NetPrime)", "HD", "https://vidsrc.sh/embed/tv/$id/$season/$epNum", null, VideoSourceType.MOVIES_HD),
                    VideoStreamServer("MultiEmbed (NetPrime)", "HD", "https://multiembed.mov/?video_id=$id&tmdb=1&s=$season&e=$epNum", null, VideoSourceType.MOVIES_HD),
                    VideoStreamServer("VidZee Player", "HD", "https://player.vidzee.wtf/embed/tv/$id/$season/$epNum", null, VideoSourceType.MOVIES_HD),
                    VideoStreamServer("Embed.su Server", "HD", "https://embed.su/embed/tv/$id/$season/$epNum", null, VideoSourceType.MOVIES_HD),
                    VideoStreamServer("Vidy Mirror", "HD", "https://www.vidy.st/tv/$id/$season/$epNum?nextEpisode=true", null, VideoSourceType.MOVIES_HD),
                    VideoStreamServer("VidNest HD (WeFlix)", "HD", "https://vidnest.fun/tv/$id/$season/$epNum", null, VideoSourceType.MOVIES_HD),
                    VideoStreamServer("VidSrc-Embed.ru", "HD", "https://vidsrc-embed.ru/embed/tv/$id/$season/$epNum", null, VideoSourceType.MOVIES_HD),
                    VideoStreamServer("VixSrc HD (FilmSnaps)", "HD", "https://vixsrc.to/tv/$id/$season/$epNum", null, VideoSourceType.MOVIES_HD)
                )
            } else {
                listOf(
                    VideoStreamServer("VidLink Sub ID", "HD", "https://vidlink.pro/movie/$id?primaryColor=6D28D9&autoplay=true&ds_lang=id", null, VideoSourceType.MOVIES_HD),
                    VideoStreamServer("VidSrc.cc (Mirror)", "HD", "https://vidsrc.cc/v2/embed/movie/$id", null, VideoSourceType.MOVIES_HD),
                    VideoStreamServer("Videasy HD", "HD", "https://player.videasy.net/movie/$id", null, VideoSourceType.MOVIES_HD),
                    VideoStreamServer("Vidrock HD (NetPrime)", "HD", "https://vidrock.net/movie/$id", null, VideoSourceType.MOVIES_HD),
                    VideoStreamServer("VidSrc.sh (NetPrime)", "HD", "https://vidsrc.sh/embed/movie/$id", null, VideoSourceType.MOVIES_HD),
                    VideoStreamServer("MultiEmbed (NetPrime)", "HD", "https://multiembed.mov/?video_id=$id&tmdb=1", null, VideoSourceType.MOVIES_HD),
                    VideoStreamServer("VidZee Player", "HD", "https://player.vidzee.wtf/embed/movie/$id", null, VideoSourceType.MOVIES_HD),
                    VideoStreamServer("Embed.su Server", "HD", "https://embed.su/embed/movie/$id", null, VideoSourceType.MOVIES_HD),
                    VideoStreamServer("Vidy Mirror", "HD", "https://www.vidy.st/movie/$id", null, VideoSourceType.MOVIES_HD),
                    VideoStreamServer("VidNest HD (WeFlix)", "HD", "https://vidnest.fun/movie/$id", null, VideoSourceType.MOVIES_HD),
                    VideoStreamServer("VidSrc-Embed.ru", "HD", "https://vidsrc-embed.ru/embed/movie/$id", null, VideoSourceType.MOVIES_HD),
                    VideoStreamServer("VixSrc HD (FilmSnaps)", "HD", "https://vixsrc.to/movie/$id", null, VideoSourceType.MOVIES_HD)
                )
            }
        }
        if (episodeId.startsWith("awep:")) {
            val p = episodeId.removePrefix("awep:").split(":")
            val anilistId = p.getOrNull(0) ?: return emptyList()
            val epNum = p.getOrNull(1) ?: "1"
            val slug = p.getOrNull(2) ?: "anime"
            val watchUrl = "$ANIMEX_BASE/watch/$slug-$anilistId-episode-$epNum"
            val html = getHtml(watchUrl, ANIMEX_BASE)
            val servers = mutableListOf<VideoStreamServer>()
            if (!html.isNullOrBlank()) {
                Regex("""player_url\s*:\s*["']([^"']+)["']""").findAll(html).forEachIndexed { idx, m ->
                    val rawEmbed = m.groupValues[1].replace("\\u0026", "&").replace("\\/", "/").trim()
                    if (rawEmbed.startsWith("http")) {
                        val label = if (rawEmbed.contains("flixcloud")) "FlixCloud Sub/Dub #${idx + 1}" else "AnimeX Embed #${idx + 1}"
                        servers.add(VideoStreamServer(label, "HD", rawEmbed, null, VideoSourceType.ANIWAYS))
                    }
                }
            }
            if (servers.isEmpty()) {
                servers.add(VideoStreamServer("AnimeX Web Player", "HD", watchUrl, null, VideoSourceType.ANIWAYS))
            }
            return servers
        }
        if (episodeId.startsWith("dbplay:")) {
            val mp4 = episodeId.removePrefix("dbplay:").trim()
            if (mp4.isBlank()) return emptyList()
            return listOf(VideoStreamServer(name = "DramaBox Direct HD", quality = "720p", url = mp4, source = VideoSourceType.DRAMABOX))
        }
        if (episodeId.startsWith("wdplay:")) {
            return verifiedExtra.fetchWebDracinServers(episodeId)
        }
        if (episodeId.startsWith("rsplay:")) {
            return verifiedExtra.fetchReelShortServers(episodeId)
        }

        val pageUrl = episodeId.removePrefix("epurl:").trim()
        val base = when (source) {
            VideoSourceType.ANIMEINDO -> ANIME_INDO_BASE
            VideoSourceType.ANIMASU -> ANIMASU_BASE
            VideoSourceType.LAYARASIA -> LAYAR_ASIA_BASE
            VideoSourceType.DONGHUAWORLD -> DONGHUA_WORLD_BASE
            VideoSourceType.ANICHIN_CO -> NewVerifiedVideoSources.ANICHIN_CO_BASE
            VideoSourceType.ANIMEXIN -> NewVerifiedVideoSources.ANIMEXIN_BASE
            else -> return emptyList()
        }
        val html = getHtml(pageUrl, base) ?: return emptyList()
        val doc = Jsoup.parse(html, base)
        val out = mutableListOf<VideoStreamServer>()
        val seen = HashSet<String>()

        fun addServer(name: String, rawUrl: String) {
            val fixed = fixUrl(base, rawUrl.trim())
            if (fixed.isBlank() || fixed.startsWith("about:") || fixed.startsWith("javascript:")) return
            if (seen.add(fixed)) {
                out.add(VideoStreamServer(name = name, quality = "Auto", url = fixed, source = source))
            }
        }

        // Prioritize AbyssPlayer / Byse / UPNShare mirrors when available so native ExoPlayer kicks in cleanly!
        val prioritized = mutableListOf<Pair<String, String>>()
        val standard = mutableListOf<Pair<String, String>>()

        doc.select("select.mirror option, select.mobius option, select[name='mirror'] option").forEach { opt ->
            val v = opt.attr("value").trim()
            val lbl = opt.text().trim().ifBlank { "Mirror" }
            extractSrcFromMirrorValue(v)?.let { src ->
                val pair = lbl to src
                if (src.contains("abyss", true) ||
                    src.contains("byse", true) ||
                    src.contains("upns", true) ||
                    src.contains("morencius", true) ||
                    src.contains("ok.ru", true) ||
                    lbl.contains("ok", true)
                ) {
                    prioritized.add(pair)
                } else {
                    standard.add(pair)
                }
            }
        }
        doc.select("iframe#tontonin").forEach { ifr ->
            val src = listOf("data-litespeed-src", "data-lazy-src", "data-src", "src")
                .firstNotNullOfOrNull { a -> ifr.attr(a).trim().takeIf { it.isNotBlank() && !it.equals("about:blank", true) } }
            if (!src.isNullOrBlank()) standard.add("Main Player" to src)
        }
        doc.select("a.server[data-video]").forEach { a ->
            standard.add((a.text().trim().ifBlank { "Mirror" }) to a.attr("data-video"))
        }
        doc.select("#embed_holder iframe, #pembed iframe, .player-embed iframe, .video-content iframe, iframe")
            .forEachIndexed { idx, ifr ->
                val src = listOf("data-litespeed-src", "data-lazy-src", "data-src", "src")
                    .firstNotNullOfOrNull { a -> ifr.attr(a).trim().takeIf { it.isNotBlank() && !it.equals("about:blank", true) } }
                    .orEmpty()
                if (src.isNotBlank() && !src.contains("googletagmanager") && !src.contains("facebook") && !src.contains("disqus")) {
                    standard.add("Player ${idx + 1}" to src)
                }
            }

        prioritized.forEach { addServer(it.first, it.second) }
        standard.forEach { addServer(it.first, it.second) }

        val finalServers = if (source == VideoSourceType.ANICHIN_CO) {
            val unwrappedList = out.map { srv ->
                val unwrapped = verifiedExtra.unwrapInternalWrapperIfNeeded(srv.url)
                if (unwrapped != srv.url) srv.copy(url = unwrapped) else srv
            }.distinctBy { it.url }
            // Drop un-unwrapped Anichin web wrapper pages whenever at least one clean embed player URL succeeded,
            // and prioritize ad-free OK.ru streams first.
            val cleanEmbeds = unwrappedList.filterNot { it.url.contains("anichin.com.co/", true) && it.url.contains("/v/", true) }
            val chosen = if (cleanEmbeds.isNotEmpty()) cleanEmbeds else unwrappedList
            chosen.sortedBy { if (it.url.contains("ok.ru", true)) 0 else 1 }
        } else {
            out
        }

        Log.i(TAG, "Servers for $pageUrl ($source): ${finalServers.size}")
        return finalServers
    }

    private fun extractSrcFromMirrorValue(valStr: String): String? {
        if (valStr.isBlank()) return null
        val srcRegex = Regex("""src\s*=\s*['"]([^'"]+)['"]""", RegexOption.IGNORE_CASE)
        srcRegex.find(valStr)?.groupValues?.getOrNull(1)?.let { return it.trim() }
        if (valStr.startsWith("http") || valStr.startsWith("//")) return valStr
        return runCatching {
            val decoded = String(Base64.decode(valStr, Base64.DEFAULT), Charsets.UTF_8)
            srcRegex.find(decoded)?.groupValues?.getOrNull(1)?.trim()
                ?: if (decoded.startsWith("http") || decoded.startsWith("//")) decoded.trim() else null
        }.getOrNull()
    }

    suspend fun resolvePlayableStream(server: VideoStreamServer): ResolvedPlayableStream {
        val rawUrl = server.url.trim()
        val origin = Regex("""^(https?://[^/]+)""").find(rawUrl)?.groupValues?.getOrNull(1)?.plus("/") ?: rawUrl
        val referer = when (server.source) {
            VideoSourceType.ANIMEINDO -> "$ANIME_INDO_BASE/"
            VideoSourceType.ANIMASU -> "$ANIMASU_BASE/"
            VideoSourceType.LAYARASIA -> "$LAYAR_ASIA_BASE/"
            VideoSourceType.DONGHUAWORLD -> "$DONGHUA_WORLD_BASE/"
            VideoSourceType.DRAMABOX -> "$DRAMABOX_BASE/"
            VideoSourceType.WEBDRACIN -> "${NewVerifiedVideoSources.WEBDRACIN_BASE}/"
            VideoSourceType.REELSHORT -> "${NewVerifiedVideoSources.REELSHORT_BASE}/"
            VideoSourceType.ANICHIN_CO -> "${NewVerifiedVideoSources.ANICHIN_CO_BASE}/"
            VideoSourceType.ANIMEXIN -> "${NewVerifiedVideoSources.ANIMEXIN_BASE}/"
            VideoSourceType.ANIWAYS -> "$ANIMEX_BASE/"
            else -> rawUrl
        }

        // Direct media link (DramaBox MP4, WebDracin MP4/API-stream, ReelShort HLS, direct HLS/MP4)
        if (server.source == VideoSourceType.WEBDRACIN ||
            server.source == VideoSourceType.REELSHORT ||
            rawUrl.contains("/video/stream", true) ||
            rawUrl.contains(".m3u8", true) ||
            rawUrl.contains(".mp4", true) ||
            rawUrl.contains(".mkv", true)
        ) {
            val inlineSubs = if (server.source == VideoSourceType.WEBDRACIN) {
                verifiedExtra.parseWebDracinSubtitles(server.serverId)
            } else {
                emptyList()
            }
            val customHeaders = if (server.source == VideoSourceType.REELSHORT) {
                mapOf("Referer" to referer, "Origin" to NewVerifiedVideoSources.REELSHORT_BASE)
            } else {
                mapOf("Referer" to referer)
            }
            return ResolvedPlayableStream(
                playUrl = rawUrl,
                isDirectMedia = true,
                embedUrl = rawUrl,
                subtitles = inlineSubs,
                customHeaders = customHeaders
            )
        }

        val subs = mutableListOf<SubtitleTrackItem>()

        // 1. AbyssPlayer / HydraX -> Direct MP4 + CDN Subtitles!
        if (rawUrl.contains("abyssplayer", true) || rawUrl.contains("hydrax", true) || rawUrl.contains("abyss.to", true)) {
            extractAbyss(rawUrl, referer, subs)?.let { directUrl ->
                return ResolvedPlayableStream(
                    playUrl = directUrl,
                    isDirectMedia = true,
                    embedUrl = rawUrl,
                    subtitles = subs,
                    customHeaders = mapOf("Referer" to "https://abyssplayer.com/")
                )
            }
        }

        // 2. Byse / Bysesukior AES-GCM JSON extractor (LayarAsia)
        if (rawUrl.contains("byse", true)) {
            extractByse(rawUrl, subs)?.let { m3u8 ->
                return ResolvedPlayableStream(
                    playUrl = m3u8,
                    isDirectMedia = true,
                    embedUrl = rawUrl,
                    subtitles = subs,
                    customHeaders = mapOf("Referer" to origin)
                )
            }
        }

        // 3. Upns / Strp2p / P2pstream AES-128-CBC hex extractor (LayarAsia)
        if (rawUrl.contains("upns", true) || rawUrl.contains("strp2p", true) || rawUrl.contains("p2pstream", true)) {
            extractUpns(rawUrl, subs)?.let { m3u8 ->
                return ResolvedPlayableStream(
                    playUrl = m3u8,
                    isDirectMedia = true,
                    embedUrl = rawUrl,
                    subtitles = subs,
                    customHeaders = mapOf("Referer" to origin)
                )
            }
        }

        // 4. Inspect embed HTML (Morencius/VidHide packed JS, btube3, xtwap, JWPlayer)
        val html = getHtml(rawUrl, referer)
        if (!html.isNullOrBlank()) {
            val unpacked = unpackAllDeanEdwards(html)
            val combined = "$html\n$unpacked"
            val doc = Jsoup.parse(html, rawUrl)

            doc.select("track[src]").forEach { tr ->
                val sUrl = fixUrl(rawUrl, tr.attr("src"))
                val lbl = tr.attr("label").ifBlank { tr.attr("srclang").ifBlank { "Subtitle" } }
                val lang = tr.attr("srclang").ifBlank { "id" }
                if (sUrl.isNotBlank()) subs.add(SubtitleTrackItem(lbl, lang, sUrl))
            }

            Regex("""["'](https?://[^"']+\.(?:vtt|srt)(?:\?[^"']*)?)["']""", RegexOption.IGNORE_CASE)
                .findAll(combined)
                .forEachIndexed { i, m ->
                    val sUrl = m.groupValues[1].replace("\\/", "/")
                    if (subs.none { it.url == sUrl }) {
                        subs.add(SubtitleTrackItem("Sub Track ${i + 1}", "auto", sUrl))
                    }
                }

            doc.select("video source[src], source[src], video[src]").forEach { el ->
                val media = fixUrl(rawUrl, el.attr("src"))
                if (media.contains(".mp4", true) || media.contains(".m3u8", true) || media.contains("btube", true)) {
                    return ResolvedPlayableStream(media, true, rawUrl, subs, mapOf("Referer" to origin))
                }
            }

            val foundOk = if (rawUrl.contains("ok.ru", ignoreCase = true)) {
                verifiedExtra.extractOkRuStreamFromHtml(html)
            } else {
                null
            }
            if (!foundOk.isNullOrBlank()) {
                return ResolvedPlayableStream(foundOk, true, rawUrl, subs, mapOf("Referer" to origin))
            }

            // Look for unpacked/packed hls2 / hls3 / file / source URLs
            val streamRegex = Regex(
                """["']?(?:hls2|hls3|hls4|file|src|url|source)["']?\s*[:=]\s*["'](https?:[^"']+\.(?:m3u8|mp4)(?:[^"']*)?)["']""",
                RegexOption.IGNORE_CASE
            )
            streamRegex.find(combined)?.groupValues?.getOrNull(1)?.let { found ->
                val clean = found.replace("\\/", "/")
                return ResolvedPlayableStream(clean, true, rawUrl, subs, mapOf("Referer" to origin))
            }
        }

        return ResolvedPlayableStream(
            playUrl = rawUrl,
            isDirectMedia = false,
            embedUrl = rawUrl,
            subtitles = subs,
            customHeaders = mapOf("Referer" to referer)
        )
    }

    private suspend fun extractAbyss(embedUrl: String, referer: String, subs: MutableList<SubtitleTrackItem>): String? {
        return withContext(Dispatchers.IO) {
            runCatching {
                val html = getHtml(embedUrl, referer) ?: return@withContext null
                val enc = Regex("""const\s+datas\s*=\s*"([^"]*)"""").find(html)?.groupValues?.getOrNull(1)
                    ?: return@withContext null

                // Subtitles from embedded base64 config
                runCatching {
                    val rawBytes = Base64.decode(enc, Base64.DEFAULT)
                    val cfgJson = JSONObject(String(rawBytes, Charsets.ISO_8859_1))
                    val md5Id = cfgJson.optString("md5_id")
                    val subArr = cfgJson.optJSONObject("config")?.optJSONArray("subtitles")
                    if (md5Id.isNotBlank() && subArr != null) {
                        for (i in 0 until subArr.length()) {
                            val s = subArr.optJSONObject(i) ?: continue
                            val slug = s.optString("slug")
                            if (slug.isBlank()) continue
                            val ext = s.optString("type", "srt").ifBlank { "srt" }
                            val lang = s.optString("lang", "id").ifBlank { "id" }
                            subs.add(SubtitleTrackItem(lang, lang, "https://cdn.iamcdn.net/subtitle/$md5Id/$slug.$ext"))
                        }
                    }
                }

                val payload = JSONObject().put("text", enc).toString()
                val req = Request.Builder()
                    .url("https://enc-dec.app/api/dec-abyss")
                    .post(payload.toRequestBody("application/json; charset=utf-8".toMediaType()))
                    .header("User-Agent", UA)
                    .header("Origin", "https://playhydrax.com")
                    .header("Referer", "https://playhydrax.com/")
                    .build()
                client.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@withContext null
                    val body = resp.body?.string() ?: return@withContext null
                    val sources = JSONObject(body).optJSONObject("result")?.optJSONArray("sources") ?: return@withContext null
                    var bestUrl: String? = null
                    for (i in 0 until sources.length()) {
                        val obj = sources.optJSONObject(i) ?: continue
                        if (!obj.optBoolean("status", true)) continue
                        val u = obj.optString("url").trim()
                        if (u.startsWith("http")) {
                            bestUrl = u
                            if (obj.optString("type").contains("720")) break
                        }
                    }
                    bestUrl
                }
            }.getOrNull()
        }
    }

    private fun unpackAllDeanEdwards(html: String): String {
        val sb = StringBuilder()
        val regex = Regex(
            """eval\(function\(p,a,c,k,e,d\)\{.*?\}\('(.*?)',(\d+),(\d+),'(.*?)'\.split\('\|'\)\)""",
            RegexOption.DOT_MATCHES_ALL
        )
        for (m in regex.findAll(html)) {
            val payload = m.groupValues[1]
            val radix = m.groupValues[2].toIntOrNull() ?: continue
            val count = m.groupValues[3].toIntOrNull() ?: continue
            val symtab = m.groupValues[4].split('|')
            if (symtab.isEmpty()) continue
            val decoded = unpackPayload(payload, radix, count, symtab)
            sb.append(decoded).append('\n')
        }
        return sb.toString()
    }

    private fun unpackPayload(p: String, a: Int, c: Int, symtab: List<String>): String {
        val alphabet = "0123456789abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ"
        fun encodeBase(n: Int): String {
            var num = n
            if (num < a) return if (num < alphabet.length) alphabet[num].toString() else ""
            val res = StringBuilder()
            while (num > 0) {
                val rem = num % a
                if (rem < alphabet.length) res.append(alphabet[rem])
                num /= a
            }
            return res.reverse().toString()
        }
        val dict = HashMap<String, String>(c)
        for (i in 0 until minOf(c, symtab.size)) {
            val word = symtab[i]
            if (word.isNotEmpty()) dict[encodeBase(i)] = word
        }
        return Regex("""\b[0-9a-zA-Z]+\b""").replace(p) { match ->
            dict[match.value] ?: match.value
        }
    }

    private suspend fun extractByse(embedUrl: String, subs: MutableList<SubtitleTrackItem>): String? {
        return runCatching {
            val domain = Regex("""https?://([^/]+)""").find(embedUrl)?.groupValues?.getOrNull(1) ?: return null
            val code = Regex("""/e/([a-zA-Z0-9_-]+)""").find(embedUrl)?.groupValues?.getOrNull(1) ?: return null
            val jsonStr = getHtml("https://$domain/api/videos/$code/", embedUrl) ?: return null
            val playback = JSONObject(jsonStr).optJSONObject("playback") ?: return null
            val ivStr = playback.optString("iv").ifBlank { return null }
            val payloadStr = playback.optString("payload").ifBlank { return null }
            val version = playback.optString("version").toIntOrNull() ?: 1
            val keyParts = playback.optJSONArray("key_parts") ?: return null
            if (keyParts.length() < 30 || version < 1 || 31 - version > keyParts.length()) return null
            val keyBytes = base64UrlDecode(keyParts.getString(version - 1)) +
                base64UrlDecode(keyParts.getString(30 - version))
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(
                Cipher.DECRYPT_MODE,
                SecretKeySpec(keyBytes, "AES"),
                GCMParameterSpec(128, base64UrlDecode(ivStr))
            )
            val decrypted = JSONObject(String(cipher.doFinal(base64UrlDecode(payloadStr)), Charsets.UTF_8))
            val subArr = decrypted.optJSONArray("subtitles")
            if (subArr != null) {
                for (i in 0 until subArr.length()) {
                    val s = subArr.optJSONObject(i) ?: continue
                    val u = s.optString("url").ifBlank { s.optString("file") }
                    if (u.isNotBlank()) subs.add(SubtitleTrackItem(s.optString("label", "Sub"), s.optString("lang", "auto"), u))
                }
            }
            val sources = decrypted.optJSONArray("sources") ?: return null
            sources.optJSONObject(0)?.optString("url")?.ifBlank { null }
        }.getOrNull()
    }

    private suspend fun extractUpns(embedUrl: String, subs: MutableList<SubtitleTrackItem>): String? {
        return runCatching {
            val hashId = if (embedUrl.contains("#")) {
                embedUrl.substringAfter("#").substringBefore("&").trim()
            } else {
                embedUrl.substringAfterLast("/").substringBefore("?").trim()
            }
            if (hashId.isBlank()) return null
            val domain = Regex("""https?://([^/]+)""").find(embedUrl)?.groupValues?.getOrNull(1) ?: return null
            val hex = getHtml("https://$domain/api/v1/video?id=$hashId", "https://$domain/")?.trim() ?: return null
            if (hex.length < 32 || hex.length % 32 != 0) return null
            val cipher = Cipher.getInstance("AES/CBC/PKCS5Padding")
            cipher.init(
                Cipher.DECRYPT_MODE,
                SecretKeySpec("kiemtienmua911ca".toByteArray(), "AES"),
                IvParameterSpec("1234567890oiuytr".toByteArray())
            )
            val bytes = ByteArray(hex.length / 2) { i -> hex.substring(i * 2, i * 2 + 2).toInt(16).toByte() }
            val json = JSONObject(String(cipher.doFinal(bytes), Charsets.UTF_8))
            val subObj = json.optJSONObject("subtitle")
            subObj?.keys()?.forEach { langKey ->
                val path = subObj.optString(langKey)
                if (path.isNotBlank()) {
                    subs.add(SubtitleTrackItem(langKey, langKey, fixUrl("https://$domain/", path)))
                }
            }
            json.optString("cfNative").ifBlank { json.optString("source").ifBlank { null } }
        }.getOrNull()
    }

    /**
     * Automatically searches open subtitle databases (Wyzie Subs & OpenSubtitles v3) when a video
     * has no built-in CC/subtitle track, so AI Auto-Translate can generate synchronized Indonesian CC.
     */
    suspend fun autoDiscoverSubtitles(series: VideoSeries, episode: VideoEpisode): List<SubtitleTrackItem> =
        withContext(Dispatchers.IO) {
            val discovered = mutableListOf<SubtitleTrackItem>()
            var mediaType = "tv"
            var tmdbId = ""
            var season = 1
            var epNum = Regex("""\d+""").find(episode.episodeNumber.ifBlank { episode.title })?.value?.toIntOrNull() ?: 1

            if (episode.id.startsWith("tmdbplay:")) {
                val parts = episode.id.removePrefix("tmdbplay:").split(":")
                mediaType = parts.getOrNull(0) ?: "movie"
                tmdbId = parts.getOrNull(1).orEmpty()
                season = parts.getOrNull(2)?.toIntOrNull() ?: 1
                epNum = parts.getOrNull(3)?.toIntOrNull() ?: 1
            } else {
                val cleanTitle = series.title
                    .replace(Regex("""\(?(?:sub\s*indo|subtitle\s*indonesia|season\s*\d+|s\d+|complete|tamat)\)?""", RegexOption.IGNORE_CASE), "")
                    .replace(Regex("""[-–:].*episode.*$""", RegexOption.IGNORE_CASE), "")
                    .trim()
                if (cleanTitle.isNotBlank()) {
                    runCatching {
                        val enc = URLEncoder.encode(cleanTitle, "UTF-8")
                        val req = Request.Builder()
                            .url("$TMDB_BASE/search/multi?query=$enc&language=en-US&page=1")
                            .header("Authorization", "Bearer $TMDB_BEARER")
                            .header("Accept", "application/json")
                            .build()
                        client.newCall(req).execute().use { resp ->
                            if (resp.isSuccessful) {
                                val arr = JSONObject(resp.body?.string().orEmpty()).optJSONArray("results")
                                if (arr != null) {
                                    for (i in 0 until arr.length()) {
                                        val item = arr.optJSONObject(i) ?: continue
                                        val mt = item.optString("media_type")
                                        if (mt == "tv" || mt == "movie") {
                                            mediaType = mt
                                            tmdbId = item.optInt("id").toString()
                                            break
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (tmdbId.isNotBlank()) {
                // 1. Wyzie Subs public API (direct SRT/VTT by TMDB ID)
                runCatching {
                    val wyzieUrl = if (mediaType == "tv") {
                        "https://sub.wyzie.ru/search?id=$tmdbId&season=$season&episode=$epNum"
                    } else {
                        "https://sub.wyzie.ru/search?id=$tmdbId"
                    }
                    val req = Request.Builder().url(wyzieUrl).header("User-Agent", UA).build()
                    client.newCall(req).execute().use { resp ->
                        if (resp.isSuccessful) {
                            val arr = JSONArray(resp.body?.string().orEmpty())
                            for (i in 0 until arr.length()) {
                                val o = arr.optJSONObject(i) ?: continue
                                val subUrl = o.optString("url").trim()
                                val lang = o.optString("language").ifBlank { "en" }.lowercase()
                                val disp = o.optString("display").ifBlank { lang.uppercase() }
                                if (subUrl.isNotBlank() && discovered.none { it.url == subUrl }) {
                                    discovered.add(SubtitleTrackItem("Wyzie • $disp", lang, subUrl))
                                }
                            }
                        }
                    }
                }

                // 2. OpenSubtitles v3 via TMDB IMDb ID
                if (discovered.isEmpty()) {
                    runCatching {
                        val extReq = Request.Builder()
                            .url("$TMDB_BASE/$mediaType/$tmdbId/external_ids")
                            .header("Authorization", "Bearer $TMDB_BEARER")
                            .build()
                        val imdbId = client.newCall(extReq).execute().use { r ->
                            if (!r.isSuccessful) "" else JSONObject(r.body?.string().orEmpty()).optString("imdb_id")
                        }
                        if (imdbId.startsWith("tt")) {
                            val osUrl = if (mediaType == "movie") {
                                "https://opensubtitles-v3.strem.io/subtitles/movie/$imdbId.json"
                            } else {
                                "https://opensubtitles-v3.strem.io/subtitles/series/$imdbId:$season:$epNum.json"
                            }
                            val osReq = Request.Builder().url(osUrl).header("User-Agent", UA).build()
                            client.newCall(osReq).execute().use { resp ->
                                if (resp.isSuccessful) {
                                    val arr = JSONObject(resp.body?.string().orEmpty()).optJSONArray("subtitles")
                                    if (arr != null) {
                                        for (i in 0 until arr.length()) {
                                            val o = arr.optJSONObject(i) ?: continue
                                            val subUrl = o.optString("url").trim()
                                            val lang = o.optString("lang").ifBlank { "en" }.lowercase()
                                            val shortLang = when (lang) {
                                                "ind", "id" -> "id"
                                                "eng", "en" -> "en"
                                                "msa", "ms" -> "ms"
                                                else -> lang.take(2)
                                            }
                                            if (subUrl.isNotBlank() && discovered.none { it.url == subUrl }) {
                                                discovered.add(SubtitleTrackItem("OpenSub (${shortLang.uppercase()})", shortLang, subUrl))
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            discovered.sortedBy { tr ->
                when (tr.lang.take(2).lowercase()) {
                    "id" -> 0
                    "ms" -> 1
                    "en" -> 2
                    else -> 3
                }
            }.take(10)
        }

    private fun base64UrlDecode(str: String): ByteArray {
        var s = str.trim().replace('-', '+').replace('_', '/')
        val pad = s.length % 4
        if (pad > 0) s += "=".repeat(4 - pad)
        return Base64.decode(s, Base64.DEFAULT)
    }
}
