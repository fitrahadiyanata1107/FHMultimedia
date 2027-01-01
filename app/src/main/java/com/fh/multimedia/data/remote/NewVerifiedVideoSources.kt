package com.fh.multimedia.data.remote

import android.util.Log
import com.fh.multimedia.data.model.SubtitleTrackItem
import com.fh.multimedia.data.model.VideoEpisode
import com.fh.multimedia.data.model.VideoSeries
import com.fh.multimedia.data.model.VideoSeriesDetail
import com.fh.multimedia.data.model.VideoSourceType
import com.fh.multimedia.data.model.VideoStreamServer
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlin.time.Duration.Companion.milliseconds
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import org.jsoup.Jsoup
import java.net.URI
import java.net.URLDecoder
import java.net.URLEncoder
import java.util.Locale
import java.util.concurrent.atomic.AtomicReference

/**
 * Live-verified video catalog & stream extractors for:
 * - WebDracin (`https://webdracin.com`): Multi-platform short/Asian drama aggregator returning direct MP4/HLS streams + subtitles
 * - ReelShort (`https://www.reelshort.com/id`): Next.js `_next/data` JSON API returning direct HLS `.m3u8` streams
 * - Anichin Donghua (`https://anichin.com.co`): Themesia Donghua portal with full series/episode/mirror listings
 */
class NewVerifiedVideoSources(
    private val client: OkHttpClient
) {
    companion object {
        private const val TAG = "FHVerifiedVideo"
        private const val UA =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"

        const val WEBDRACIN_BASE = "https://webdracin.com"
        const val REELSHORT_BASE = "https://www.reelshort.com"
        const val ANICHIN_CO_BASE = "https://anichin.com.co"
        const val ANIMEXIN_BASE = "https://animexin.dev"

        private const val BUILD_ID_TTL_MS = 20L * 60L * 1000L
    }

    private data class CachedBuildId(val buildId: String, val fetchedAtMs: Long)
    private val cachedBuildId = AtomicReference<CachedBuildId?>(null)

    private suspend fun fetchText(url: String, referer: String, acceptJson: Boolean = false): String? =
        withContext(Dispatchers.IO) {
            runCatching {
                val reqBuilder = Request.Builder()
                    .url(url)
                    .header("User-Agent", UA)
                    .header("Referer", referer)
                    .header("Accept-Language", "id-ID,id;q=0.9,en-US;q=0.8,en;q=0.7")
                if (acceptJson) {
                    reqBuilder.header("Accept", "application/json, text/plain, */*")
                } else {
                    reqBuilder.header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
                }
                client.newCall(reqBuilder.build()).execute().use { resp ->
                    if (!resp.isSuccessful) return@withContext null
                    resp.body?.string()
                }
            }.getOrNull()
        }

    private fun resolveAbsUrl(base: String, raw: String): String {
        val clean = raw.trim().replace("&amp;", "&")
        return when {
            clean.isBlank() -> ""
            clean.startsWith("http://") || clean.startsWith("https://") -> clean
            clean.startsWith("//") -> "https:$clean"
            clean.startsWith("/") -> "${base.trimEnd('/')}$clean"
            else -> "${base.trimEnd('/')}/$clean"
        }
    }

    // -------------------------------------------------------------------------
    // 1. WebDracin (https://webdracin.com) — Melolo, DramaBox, FreeReels, etc.
    // -------------------------------------------------------------------------

    /**
     * Loads home + multi-platform short drama catalog feeds from WebDracin concurrently.
     */
    suspend fun fetchWebDracinHome(): List<VideoSeries> = coroutineScope {
        val paths = listOf("/", "/dramaboxgratis", "/melologratis", "/reelshortgratis", "/freereelsgratis")
        val pages = paths.map { p -> async { fetchText("$WEBDRACIN_BASE$p", WEBDRACIN_BASE) } }
        val merged = mutableListOf<VideoSeries>()
        val seen = HashSet<String>()
        for (def in pages) {
            val html = def.await() ?: continue
            for (item in parseWebDracinCards(html)) {
                if (seen.add(item.id)) merged.add(item)
            }
        }
        Log.i(TAG, "WebDracin home loaded ${merged.size} unique dramas")
        merged.take(45)
    }

    /**
     * Searches dramas across WebDracin (`https://webdracin.com/search?q=`).
     */
    suspend fun searchWebDracin(query: String): List<VideoSeries> {
        val enc = URLEncoder.encode(query.trim(), "UTF-8")
        val html = fetchText("$WEBDRACIN_BASE/search?q=$enc", WEBDRACIN_BASE) ?: return emptyList()
        return parseWebDracinCards(html).take(40)
    }

    internal fun parseWebDracinCards(html: String): List<VideoSeries> {
        val doc = Jsoup.parse(html, WEBDRACIN_BASE)
        val out = mutableListOf<VideoSeries>()
        val seenSlugs = HashSet<String>()
        for (a in doc.select("a[href^=/drama/]")) {
            val href = a.attr("href").trim()
            val slug = href.removePrefix("/drama/").substringBefore("?").substringBefore("#").trim('/')
            if (slug.isBlank() || !seenSlugs.add(slug)) continue

            val titleEl = a.selectFirst("[class*=line-clamp-2], [class*=font-semibold], h2, h3, p")
            val title = titleEl?.text()?.trim().orEmpty()
                .ifBlank { a.attr("title").trim() }
                .ifBlank { a.text().trim() }
            if (title.isBlank()) continue

            val rawImg = a.selectFirst("img")?.let {
                it.attr("data-src").ifBlank { it.attr("src") }
            }.orEmpty()
            val cover = unwrapWebDracinCover(rawImg)

            val fullText = a.text()
            val epMatch = Regex("""EP\D*(\d+)""", RegexOption.IGNORE_CASE).find(fullText)?.groupValues?.getOrNull(1)
            val platformText = a.selectFirst("[class*=truncate]")?.text()?.trim().orEmpty()
            val badge = buildString {
                if (platformText.isNotBlank()) append(platformText)
                if (!epMatch.isNullOrBlank()) {
                    if (isNotEmpty()) append(" • ")
                    append("${epMatch} Ep")
                }
            }.ifBlank { "WebDracin ID" }

            out.add(
                VideoSeries(
                    id = "wd:$slug",
                    source = VideoSourceType.WEBDRACIN,
                    title = title,
                    posterUrl = cover,
                    status = "Ongoing",
                    episodeBadge = badge
                )
            )
        }
        return out
    }

    internal fun unwrapWebDracinCover(rawUrl: String): String {
        val abs = resolveAbsUrl(WEBDRACIN_BASE, rawUrl)
        if (abs.isBlank()) return ""
        return runCatching {
            val uri = URI(abs)
            if (uri.path == "/api/cover") {
                val query = uri.rawQuery.orEmpty()
                val param = query.split('&')
                    .firstOrNull { it.startsWith("url=") }
                    ?.removePrefix("url=")
                    ?.let { URLDecoder.decode(it, "UTF-8") }
                    ?.trim()
                if (!param.isNullOrBlank() && param.startsWith("http")) param else abs
            } else {
                abs
            }
        }.getOrDefault(abs)
    }

    /**
     * Fetches detail & complete episode list from WebDracin watch RSC payload (with JSON-LD fallback).
     */
    suspend fun fetchWebDracinDetail(seriesId: String): VideoSeriesDetail? {
        val slug = seriesId.removePrefix("wd:").trim()
        if (slug.isBlank()) return null

        val watchHtml = fetchText("$WEBDRACIN_BASE/watch/$slug", WEBDRACIN_BASE)
            ?: fetchText("$WEBDRACIN_BASE/watch/$slug?ep=1", WEBDRACIN_BASE)
        if (!watchHtml.isNullOrBlank()) {
            parseWebDracinWatchRsc(seriesId, slug, watchHtml)?.let { return it }
        }
        val watchFallback = fetchText("$WEBDRACIN_BASE/watch/$slug?ep=1", WEBDRACIN_BASE)
        if (!watchFallback.isNullOrBlank()) {
            parseWebDracinWatchRsc(seriesId, slug, watchFallback)?.let { return it }
        }

        val dramaHtml = fetchText("$WEBDRACIN_BASE/drama/$slug", WEBDRACIN_BASE) ?: return null
        val doc = Jsoup.parse(dramaHtml, WEBDRACIN_BASE)
        val title = doc.selectFirst("h1")?.text()?.trim().orEmpty().ifBlank { "WebDracin Drama" }
        val poster = doc.selectFirst("meta[property=og:image]")?.attr("content")?.let { unwrapWebDracinCover(it) }.orEmpty()
        val synopsis = doc.selectFirst("meta[name=description]")?.attr("content").orEmpty()
        return VideoSeriesDetail(
            series = VideoSeries(seriesId, VideoSourceType.WEBDRACIN, title, poster),
            synopsis = synopsis,
            episodes = emptyList()
        )
    }

    internal fun parseWebDracinWatchRsc(seriesId: String, slug: String, watchHtml: String): VideoSeriesDetail? {
        val rscText = decodeNextFlightChunks(watchHtml)
        val dramaJsonStr = extractBalancedJsonObject(rscText, "\"drama\":{") ?: return null
        val cleaned = dramaJsonStr.replace("\"\$undefined\"", "null")
        val raw = runCatching { JsonParser.parseString(cleaned).asJsonObject }.getOrNull() ?: return null

        val dramaId = raw.str("id").trim().ifBlank { return null }
        val title = raw.str("title").trim().ifBlank { slug.replace('-', ' ') }
        val synopsis = raw.str("synopsis").trim()
        val platform = raw.str("platformLabel").ifBlank { raw.str("platform") }.trim()
        val cover = unwrapWebDracinCover(raw.str("cover"))
        val epsArr = raw.optArr("episodes") ?: JsonArray()

        val episodes = buildList {
            for (i in 0 until epsArr.size()) {
                val epObj = epsArr.get(i)?.takeIf { it.isJsonObject }?.asJsonObject ?: continue
                val eid = epObj.str("id").trim().ifBlank { continue }
                val num = epObj.optInt("number", i + 1)
                add(
                    VideoEpisode(
                        id = "wdplay:$dramaId|$num|$eid",
                        title = "Episode $num",
                        episodeNumber = num.toString()
                    )
                )
            }
        }
        if (episodes.isEmpty()) return null

        val badge = listOfNotNull(
            platform.takeIf { it.isNotBlank() },
            "${episodes.size} Ep"
        ).joinToString(" • ")

        return VideoSeriesDetail(
            series = VideoSeries(seriesId, VideoSourceType.WEBDRACIN, title, cover, episodeBadge = badge),
            synopsis = synopsis,
            studio = platform.ifBlank { "WebDracin" },
            episodes = episodes
        )
    }

    private fun JsonObject.str(key: String): String =
        get(key)?.takeIf { !it.isJsonNull && it.isJsonPrimitive }?.asString.orEmpty()

    private fun JsonObject.optInt(key: String, default: Int): Int =
        get(key)?.takeIf { !it.isJsonNull && it.isJsonPrimitive }
            ?.let { runCatching { it.asInt }.getOrNull() } ?: default

    private fun JsonObject.optArr(key: String): JsonArray? =
        get(key)?.takeIf { it.isJsonArray }?.asJsonArray

    private fun decodeNextFlightChunks(html: String): String {
        val regex = Regex("""self\.__next_f\.push\(\[1,"(.*?)"\]\)""", RegexOption.DOT_MATCHES_ALL)
        val sb = StringBuilder()
        for (m in regex.findAll(html)) {
            val rawChunk = m.groupValues[1]
            val decoded = runCatching {
                JsonParser.parseString("\"$rawChunk\"").asString
            }.getOrElse { rawChunk }
            sb.append(decoded).append('\n')
        }
        return sb.toString()
    }

    private fun extractBalancedJsonObject(source: String, marker: String): String? {
        val idx = source.indexOf(marker)
        if (idx < 0) return null
        val startBrace = source.indexOf('{', idx + marker.indexOf('{'))
        if (startBrace < 0) return null
        var depth = 0
        var inString = false
        var escaped = false
        for (k in startBrace until source.length) {
            val c = source[k]
            if (inString) {
                if (c == '\\' && !escaped) {
                    escaped = true
                } else if (c == '"' && !escaped) {
                    inString = false
                } else {
                    escaped = false
                }
                continue
            }
            when (c) {
                '"' -> inString = true
                '{' -> depth++
                '}' -> {
                    depth--
                    if (depth == 0) return source.substring(startBrace, k + 1)
                }
            }
        }
        return null
    }

    /**
     * Resolves WebDracin episode stream via `/api/episode?id=...&ep=...&eid=...`.
     * Encodes subtitle JSON into `serverId` so [ExtendedVideoSources.resolvePlayableStream] keeps both MP4 & CC tracks.
     */
    suspend fun fetchWebDracinServers(episodeId: String): List<VideoStreamServer> {
        val payload = episodeId.removePrefix("wdplay:")
        val parts = payload.split("|")
        if (parts.size < 3) return emptyList()
        val dramaId = URLEncoder.encode(parts[0], "UTF-8")
        val epNum = parts[1]
        val eid = URLEncoder.encode(parts[2], "UTF-8")
        val ts = System.currentTimeMillis()
        val apiUrl = "$WEBDRACIN_BASE/api/episode?id=$dramaId&ep=$epNum&eid=$eid&lang=id&r=$ts"

        // Retry with short backoff to absorb transient WebDracin rate limits / 5xx hiccups
        // when auto-advancing across multiple episodes in a row.
        var lastBody: String? = null
        for (attempt in 0 until 3) {
            val requestUrl = if (attempt == 0) apiUrl else "$WEBDRACIN_BASE/api/episode?id=$dramaId&ep=$epNum&eid=$eid&r=${System.currentTimeMillis()}"
            val body = fetchText(requestUrl, "$WEBDRACIN_BASE/", acceptJson = true)
            if (!body.isNullOrBlank()) {
                val json = runCatching { JSONObject(body) }.getOrNull()
                val videoUrl = json?.optString("videoUrl")?.trim().orEmpty()
                if (videoUrl.isNotBlank()) {
                    val subsJson = json?.optJSONArray("subtitles")?.takeIf { it.length() > 0 }?.toString()
                    val quality = if (videoUrl.contains("1080")) "1080p" else if (videoUrl.contains("720")) "720p" else "HD"
                    return listOf(
                        VideoStreamServer(
                            name = "WebDracin Direct ($quality)",
                            quality = quality,
                            url = videoUrl,
                            serverId = subsJson,
                            source = VideoSourceType.WEBDRACIN
                        )
                    )
                }
                lastBody = body
            }
            if (attempt < 2) {
                delay(((attempt + 1) * 450L).milliseconds)
            }
        }
        Log.w(TAG, "WebDracin /api/episode failed after 3 attempts for $apiUrl (lastLen=${lastBody?.length ?: 0})")
        return emptyList()
    }

    fun parseWebDracinSubtitles(serverIdJson: String?): List<SubtitleTrackItem> {
        if (serverIdJson.isNullOrBlank()) return emptyList()
        val arr = runCatching { JsonParser.parseString(serverIdJson).asJsonArray }.getOrNull() ?: return emptyList()
        return buildList {
            for (i in 0 until arr.size()) {
                val obj = arr.get(i)?.takeIf { it.isJsonObject }?.asJsonObject ?: continue
                val url = obj.str("url").ifBlank { obj.str("src") }.trim()
                if (url.isBlank()) continue
                val lang = obj.str("lang").ifBlank { obj.str("language").ifBlank { "id" } }
                val label = obj.str("label").ifBlank { lang.uppercase(Locale.ROOT) }
                add(SubtitleTrackItem(label = label, lang = lang, url = url))
            }
        }
    }

    // -------------------------------------------------------------------------
    // 2. ReelShort (https://www.reelshort.com/id) — Dynamic Next.js buildId + HLS
    // -------------------------------------------------------------------------

    private suspend fun resolveReelShortBuildId(forceRefresh: Boolean = false): String? {
        val now = System.currentTimeMillis()
        val current = cachedBuildId.get()
        if (!forceRefresh && current != null && (now - current.fetchedAtMs) < BUILD_ID_TTL_MS) {
            return current.buildId
        }
        val html = fetchText("$REELSHORT_BASE/id", "$REELSHORT_BASE/") ?: return current?.buildId
        val nextJson = extractScriptNextData(html) ?: return current?.buildId
        val bid = nextJson.optString("buildId").trim().ifBlank { return current?.buildId }
        cachedBuildId.set(CachedBuildId(bid, now))
        return bid
    }

    private fun extractScriptNextData(html: String): JSONObject? {
        val m = Regex("""<script\s+id="__NEXT_DATA__"[^>]*>(.*?)</script>""", RegexOption.DOT_MATCHES_ALL)
            .find(html) ?: return null
        return runCatching { JSONObject(m.groupValues[1]) }.getOrNull()
    }

    internal fun formatReelShortSlugTitle(title: String): String {
        val slug = title.lowercase(Locale.ROOT)
            .replace(Regex("""[^a-z0-9]+"""), " ")
            .trim()
            .replace(Regex("""\s+"""), "-")
        return slug.ifBlank { "drama" }
    }

    /**
     * Fetches ReelShort Indonesian catalog directly from homepage `__NEXT_DATA__` while warming `buildId`.
     */
    suspend fun fetchReelShortHome(): List<VideoSeries> {
        val html = fetchText("$REELSHORT_BASE/id", "$REELSHORT_BASE/") ?: return emptyList()
        val root = extractScriptNextData(html) ?: return emptyList()
        root.optString("buildId").trim().takeIf { it.isNotBlank() }?.let { bid ->
            cachedBuildId.set(CachedBuildId(bid, System.currentTimeMillis()))
        }
        val pageProps = root.optJSONObject("props")?.optJSONObject("pageProps") ?: return emptyList()
        val out = mutableListOf<VideoSeries>()
        val seen = HashSet<String>()
        collectReelShortBooksRecursive(pageProps, out, seen)
        Log.i(TAG, "ReelShort home parsed ${out.size} items")
        return out.take(40)
    }

    private fun collectReelShortBooksRecursive(
        node: Any?,
        out: MutableList<VideoSeries>,
        seen: MutableSet<String>
    ) {
        when (node) {
            is JSONObject -> {
                val bookId = node.optString("book_id").ifBlank { node.optString("_id") }.trim()
                val title = node.optString("book_title").trim()
                val cover = node.optString("book_pic").trim()
                if (bookId.length >= 8 && title.isNotBlank() && cover.startsWith("http") && seen.add(bookId)) {
                    val slug = formatReelShortSlugTitle(title)
                    val epCount = node.optInt("chapter_count", 0)
                    val badge = if (epCount > 0) "ReelShort $epCount Ep" else "ReelShort ID"
                    out.add(
                        VideoSeries(
                            id = "rs:$bookId|$slug",
                            source = VideoSourceType.REELSHORT,
                            title = title,
                            posterUrl = cover,
                            status = "Ongoing",
                            episodeBadge = badge
                        )
                    )
                }
                val keys = node.keys()
                while (keys.hasNext()) {
                    collectReelShortBooksRecursive(node.opt(keys.next()), out, seen)
                }
            }
            is JSONArray -> {
                for (i in 0 until node.length()) {
                    collectReelShortBooksRecursive(node.opt(i), out, seen)
                }
            }
        }
    }

    /**
     * Searches ReelShort via Next.js data API, retrying once with refreshed `buildId` if invalidated.
     */
    suspend fun searchReelShort(query: String): List<VideoSeries> {
        val kw = URLEncoder.encode(query.trim(), "UTF-8")
        val jsonStr = fetchReelShortNextJson("/id/search.json?keywords=$kw") ?: return emptyList()
        val books = runCatching {
            JSONObject(jsonStr).optJSONObject("pageProps")?.optJSONArray("books")
        }.getOrNull() ?: return emptyList()

        return buildList {
            for (i in 0 until books.length()) {
                val b = books.optJSONObject(i) ?: continue
                val id = b.optString("_id").ifBlank { b.optString("book_id") }.trim()
                val title = b.optString("book_title").trim()
                if (id.isBlank() || title.isBlank()) continue
                val slug = formatReelShortSlugTitle(title)
                val cover = b.optString("book_pic").trim()
                val epCount = b.optInt("chapter_count", 0)
                add(
                    VideoSeries(
                        id = "rs:$id|$slug",
                        source = VideoSourceType.REELSHORT,
                        title = title,
                        posterUrl = cover,
                        status = "Ongoing",
                        episodeBadge = if (epCount > 0) "ReelShort $epCount Ep" else "ReelShort ID"
                    )
                )
            }
        }
    }

    private suspend fun fetchReelShortNextJson(relativeNextPath: String): String? {
        val bid = resolveReelShortBuildId() ?: return null
        val first = fetchText("$REELSHORT_BASE/_next/data/$bid$relativeNextPath", "$REELSHORT_BASE/", acceptJson = true)
        if (!first.isNullOrBlank()) return first

        val refreshed = resolveReelShortBuildId(forceRefresh = true) ?: return null
        if (refreshed == bid) return null
        return fetchText("$REELSHORT_BASE/_next/data/$refreshed$relativeNextPath", "$REELSHORT_BASE/", acceptJson = true)
    }

    /**
     * Loads ReelShort drama detail & `online_base` episodes list.
     */
    suspend fun fetchReelShortDetail(seriesId: String): VideoSeriesDetail? {
        val parts = seriesId.removePrefix("rs:").split("|")
        val bookId = parts.getOrNull(0)?.trim().orEmpty()
        if (bookId.isBlank()) return null
        val slugTitle = parts.getOrNull(1)?.trim().orEmpty().ifBlank { "drama" }
        val movieSlug = "$slugTitle-$bookId"

        val jsonStr = fetchReelShortNextJson("/id/movie/$movieSlug.json?slug=$movieSlug") ?: return null
        val root = runCatching { JSONObject(jsonStr) }.getOrNull() ?: return null
        val data = root.optJSONObject("pageProps")?.optJSONObject("data") ?: return null

        val title = data.optString("book_title").trim().ifBlank { slugTitle.replace('-', ' ') }
        val poster = data.optString("book_pic").trim()
        val synopsis = data.optString("special_desc").ifBlank { data.optString("book_desc") }.trim()
        val tagArr = data.optJSONArray("tag") ?: JSONArray()
        val genres = (0 until tagArr.length()).mapNotNull { tagArr.optString(it).takeIf { g -> g.isNotBlank() } }

        val onlineBase = data.optJSONArray("online_base") ?: JSONArray()
        val episodes = buildList {
            for (i in 0 until onlineBase.length()) {
                val ep = onlineBase.optJSONObject(i) ?: continue
                val serial = ep.optInt("serial_number", i + 1)
                val chapterId = ep.optString("chapter_id").trim().ifBlank { continue }
                add(
                    VideoEpisode(
                        id = "rsplay:$serial|$slugTitle|$bookId|$chapterId",
                        title = "Episode $serial",
                        episodeNumber = serial.toString()
                    )
                )
            }
        }
        if (episodes.isEmpty()) return null

        return VideoSeriesDetail(
            series = VideoSeries(
                id = seriesId,
                source = VideoSourceType.REELSHORT,
                title = title,
                posterUrl = poster,
                episodeBadge = "ReelShort ${episodes.size} Ep"
            ),
            synopsis = synopsis,
            studio = "ReelShort",
            genres = genres,
            episodes = episodes
        )
    }

    /**
     * Resolves an unlocked ReelShort episode `.m3u8` / `.mp4` stream URL.
     */
    suspend fun fetchReelShortServers(episodeId: String): List<VideoStreamServer> {
        val parts = episodeId.removePrefix("rsplay:").split("|")
        if (parts.size < 4) return emptyList()
        val epNum = parts[0]
        val slugTitle = parts[1]
        val bookId = parts[2]
        val chapterId = parts[3]
        val epSlug = "episode-$epNum-$slugTitle-$bookId-$chapterId"

        val jsonStr = fetchReelShortNextJson("/id/episodes/$epSlug.json?play_time=1&slug=$epSlug") ?: return emptyList()
        val data = runCatching {
            JSONObject(jsonStr).optJSONObject("pageProps")?.optJSONObject("data")
        }.getOrNull() ?: return emptyList()

        val videoUrl = data.optString("video_url").trim()
        if (videoUrl.isBlank()) return emptyList()

        return listOf(
            VideoStreamServer(
                name = "ReelShort HLS (Auto)",
                quality = "HD",
                url = videoUrl,
                source = VideoSourceType.REELSHORT
            )
        )
    }

    // -------------------------------------------------------------------------
    // 3. Anichin Donghua (https://anichin.com.co) — Live verified Themesia Donghua
    // -------------------------------------------------------------------------

    suspend fun fetchAnichinCoHome(): List<VideoSeries> {
        val html = fetchText("$ANICHIN_CO_BASE/", ANICHIN_CO_BASE) ?: return emptyList()
        return parseAnichinCoCards(html).take(32)
    }

    suspend fun searchAnichinCo(query: String): List<VideoSeries> {
        val enc = URLEncoder.encode(query.trim(), "UTF-8")
        val html = fetchText("$ANICHIN_CO_BASE/?s=$enc", ANICHIN_CO_BASE) ?: return emptyList()
        return parseAnichinCoCards(html).take(30)
    }

    internal fun parseAnichinCoCards(html: String): List<VideoSeries> {
        val doc = Jsoup.parse(html, ANICHIN_CO_BASE)
        val out = mutableListOf<VideoSeries>()
        val seen = HashSet<String>()
        for (card in doc.select("div.bs div.bsx, article.bs div.bsx")) {
            val a = card.selectFirst("a[href]") ?: continue
            val rawHref = resolveAbsUrl(ANICHIN_CO_BASE, a.attr("href"))
            if (rawHref.isBlank() || rawHref.contains("/genre/") || rawHref.contains("/tag/")) continue
            val cleanHref = rawHref.replace(Regex("-episode-\\d+[^/]*/?$"), "/")
            val title = a.attr("title").ifBlank { card.selectFirst(".tt, h2")?.text().orEmpty() }
                .replace(Regex("""\s+Episode\s+\d+.*$""", RegexOption.IGNORE_CASE), "")
                .trim()
            if (title.isBlank() || !seen.add(cleanHref)) continue

            val img = card.selectFirst("img")?.let {
                it.attr("data-src").ifBlank { it.attr("src") }
            }.orEmpty()
            val badge = card.selectFirst(".epx, .sb")?.text()?.trim().orEmpty()
            val isCompleted = badge.contains("Complete", true) || badge.contains("Tamat", true)
            out.add(
                VideoSeries(
                    id = "ac:$cleanHref",
                    source = VideoSourceType.ANICHIN_CO,
                    title = title,
                    posterUrl = resolveAbsUrl(ANICHIN_CO_BASE, img),
                    status = if (isCompleted) "Completed" else "Ongoing",
                    episodeBadge = badge.ifBlank { "Anichin" }
                )
            )
        }
        return out
    }

    suspend fun fetchAnichinCoDetail(seriesId: String): VideoSeriesDetail? {
        var pageUrl = seriesId.removePrefix("ac:").trim()
        if (pageUrl.isBlank()) return null
        val html = fetchText(pageUrl, ANICHIN_CO_BASE) ?: return null
        var doc = Jsoup.parse(html, ANICHIN_CO_BASE)

        // When card URL pointed to an episode permalink or stripped non-matching slug, follow breadcrumb to `/series/...`
        if (doc.select(".eplister li a[href]").isEmpty()) {
            val parent = doc.selectFirst(".breadcrumb a[href*=/series/], .nvs.nvsc a[href], .allc a[href]")
                ?.attr("href")
                ?.takeIf { it.isNotBlank() }
            if (parent != null) {
                val pUrl = resolveAbsUrl(ANICHIN_CO_BASE, parent)
                fetchText(pUrl, ANICHIN_CO_BASE)?.let {
                    pageUrl = pUrl
                    doc = Jsoup.parse(it, ANICHIN_CO_BASE)
                }
            }
        }

        val title = doc.selectFirst("h1.entry-title, h1")?.text()?.trim().orEmpty().ifBlank { "Anichin Donghua" }
        val poster = doc.selectFirst(".thumb img, img")?.let {
            resolveAbsUrl(ANICHIN_CO_BASE, it.attr("data-src").ifBlank { it.attr("src") })
        }.orEmpty()
        val synopsis = doc.select(".entry-content p, .sinopsis p").text().trim()
        val eps = doc.select(".eplister li a[href]").mapNotNull { a ->
            val u = resolveAbsUrl(ANICHIN_CO_BASE, a.attr("href"))
            if (u.isBlank()) null
            else {
                val num = a.selectFirst(".epl-num")?.text()?.trim().orEmpty()
                val t = a.selectFirst(".epl-title")?.text()?.trim().orEmpty().ifBlank { "Episode $num" }
                VideoEpisode("epurl:$u", t, num)
            }
        }.ifEmpty {
            listOf(VideoEpisode("epurl:$pageUrl", "Tonton Episode", "1"))
        }

        val statusText = doc.select(".spe span").text()
        val isCompleted = statusText.contains("Completed", true)
        return VideoSeriesDetail(
            series = VideoSeries(seriesId, VideoSourceType.ANICHIN_CO, title, poster, if (isCompleted) "Completed" else "Ongoing"),
            synopsis = synopsis,
            studio = "Anichin",
            genres = doc.select(".genxed a").map { it.text().trim() },
            episodes = eps
        )
    }

    // -------------------------------------------------------------------------
    // 4. AnimeXin Donghua (https://animexin.dev) — Live verified Themesia Donghua (17+ mirrors/ep)
    // -------------------------------------------------------------------------

    suspend fun fetchAnimeXinHome(): List<VideoSeries> {
        val html = fetchText("$ANIMEXIN_BASE/", ANIMEXIN_BASE) ?: return emptyList()
        return parseThemesiaCards(html, ANIMEXIN_BASE, VideoSourceType.ANIMEXIN, "ax:", "AnimeXin").take(32)
    }

    suspend fun searchAnimeXin(query: String): List<VideoSeries> {
        val enc = URLEncoder.encode(query.trim(), "UTF-8")
        val html = fetchText("$ANIMEXIN_BASE/?s=$enc", ANIMEXIN_BASE) ?: return emptyList()
        return parseThemesiaCards(html, ANIMEXIN_BASE, VideoSourceType.ANIMEXIN, "ax:", "AnimeXin").take(30)
    }

    suspend fun fetchAnimeXinDetail(seriesId: String): VideoSeriesDetail? {
        var pageUrl = seriesId.removePrefix("ax:").trim()
        if (pageUrl.isBlank()) return null
        val html = fetchText(pageUrl, ANIMEXIN_BASE) ?: return null
        var doc = Jsoup.parse(html, ANIMEXIN_BASE)
        if (doc.select(".eplister li a[href]").isEmpty()) {
            val parent = doc.selectFirst(".breadcrumb a[href*=/series/], .nvs.nvsc a[href], .allc a[href]")
                ?.attr("href")?.takeIf { it.isNotBlank() }
            if (parent != null) {
                val pUrl = resolveAbsUrl(ANIMEXIN_BASE, parent)
                fetchText(pUrl, ANIMEXIN_BASE)?.let {
                    pageUrl = pUrl
                    doc = Jsoup.parse(it, ANIMEXIN_BASE)
                }
            }
        }
        val title = doc.selectFirst("h1.entry-title, h1")?.text()?.trim().orEmpty().ifBlank { "AnimeXin Donghua" }
        val poster = doc.selectFirst(".thumb img, img")?.let {
            resolveAbsUrl(ANIMEXIN_BASE, it.attr("data-src").ifBlank { it.attr("src") })
        }.orEmpty()
        val synopsis = doc.select(".entry-content p, .sinopsis p").text().trim()
        val eps = doc.select(".eplister li a[href]").mapNotNull { a ->
            val u = resolveAbsUrl(ANIMEXIN_BASE, a.attr("href"))
            if (u.isBlank()) null
            else {
                val num = a.selectFirst(".epl-num")?.text()?.trim().orEmpty()
                val t = a.selectFirst(".epl-title")?.text()?.trim().orEmpty().ifBlank { "Episode $num" }
                VideoEpisode("epurl:$u", t, num)
            }
        }.ifEmpty {
            listOf(VideoEpisode("epurl:$pageUrl", "Tonton Episode", "1"))
        }
        val statusText = doc.select(".spe span").text()
        val isCompleted = statusText.contains("Completed", true)
        return VideoSeriesDetail(
            series = VideoSeries(seriesId, VideoSourceType.ANIMEXIN, title, poster, if (isCompleted) "Completed" else "Ongoing"),
            synopsis = synopsis,
            studio = "AnimeXin",
            genres = doc.select(".genxed a").map { it.text().trim() },
            episodes = eps
        )
    }

    private fun parseThemesiaCards(
        html: String,
        base: String,
        srcType: VideoSourceType,
        prefix: String,
        defaultBadge: String
    ): List<VideoSeries> {
        val doc = Jsoup.parse(html, base)
        val out = mutableListOf<VideoSeries>()
        val seen = HashSet<String>()
        for (card in doc.select("div.bs div.bsx, article.bs div.bsx")) {
            val a = card.selectFirst("a[href]") ?: continue
            val rawHref = resolveAbsUrl(base, a.attr("href"))
            if (rawHref.isBlank() || rawHref.contains("/genre/") || rawHref.contains("/tag/")) continue
            val cleanHref = rawHref.replace(Regex("-episode-\\d+[^/]*/?$"), "/")
            val title = a.attr("title").ifBlank { card.selectFirst(".tt, h2")?.text().orEmpty() }
                .replace(Regex("""\s+Episode\s+\d+.*$""", RegexOption.IGNORE_CASE), "")
                .trim()
            if (title.isBlank() || !seen.add(cleanHref)) continue
            val img = card.selectFirst("img")?.let { it.attr("data-src").ifBlank { it.attr("src") } }.orEmpty()
            val badge = card.selectFirst(".epx, .sb")?.text()?.trim().orEmpty()
            val isCompleted = badge.contains("Complete", true) || badge.contains("Tamat", true) || badge.contains("END", true)
            out.add(
                VideoSeries(
                    id = "$prefix$cleanHref",
                    source = srcType,
                    title = title,
                    posterUrl = resolveAbsUrl(base, img),
                    status = if (isCompleted) "Completed" else "Ongoing",
                    episodeBadge = badge.ifBlank { defaultBadge }
                )
            )
        }
        return out
    }

    /**
     * Unwraps internal `anichin.com.co/.../v/N/` mirror wrapper pages into the underlying player iframe URL.
     * Supports LiteSpeed lazy-loaded iframes (`data-litespeed-src` + `src="about:blank"`).
     */
    suspend fun unwrapInternalWrapperIfNeeded(rawUrl: String): String {
        if (!rawUrl.contains("anichin.com.co", ignoreCase = true) && !rawUrl.contains("anichin.my", ignoreCase = true)) {
            return rawUrl
        }
        val html = fetchText(rawUrl, "$ANICHIN_CO_BASE/") ?: return rawUrl
        return extractPlayerIframeFromHtml(html, rawUrl) ?: rawUrl
    }

    internal fun extractPlayerIframeFromHtml(html: String, baseUrl: String): String? {
        val doc = Jsoup.parse(html, baseUrl)
        val iframeSrc = doc.select("#pembed iframe, #embed_holder iframe, .video-content iframe, iframe")
            .firstNotNullOfOrNull { ifr ->
                listOf("data-litespeed-src", "data-lazy-src", "data-src", "src")
                    .firstNotNullOfOrNull { attr ->
                        ifr.attr(attr).trim().takeIf { v ->
                            v.isNotBlank() &&
                                !v.equals("about:blank", true) &&
                                !v.startsWith("javascript:", true) &&
                                !v.contains("googletagmanager", true) &&
                                !v.contains("facebook", true)
                        }
                    }
            } ?: return null
        return normalizeDailymotionPlayerUrl(resolveAbsUrl(baseUrl, iframeSrc))
    }

    internal fun normalizeDailymotionPlayerUrl(url: String): String {
        if (!url.contains("dailymotion.com/player", true) && !url.contains("dailymotion.com/embed", true)) {
            return url
        }
        val sep = if ('?' in url) '&' else '?'
        val extra = "ads=0&ui-start-screen-info=0&queue-enable=false&sharing-enable=false"
        return if (url.contains("ads=", true)) url else "$url${sep}$extra"
    }

    /**
     * Extracts playable `.m3u8` / `.mp4` / `vkuser.net` stream URLs embedded inside OK.ru `data-options` metadata.
     */
    fun extractOkRuStreamFromHtml(html: String): String? {
        val doc = Jsoup.parse(html)
        val optionsRaw = doc.selectFirst("[data-options]")?.attr("data-options").orEmpty()
        if (optionsRaw.isBlank()) return null
        val normalized = optionsRaw
            .replace("\\/", "/")
            .replace("\\u0026", "&")
            .replace("\\\"", "\"")
        val hlsMatch = Regex("""https?://[^"'\s<>\\]+(?:\.m3u8|\.mp4)[^"'\s<>\\]*""", RegexOption.IGNORE_CASE)
            .find(normalized)
            ?: Regex("""https?://ok\d+-\d+\.vkuser\.net/video\.m3u8[^"'\s<>\\]*""", RegexOption.IGNORE_CASE)
                .find(normalized)
            ?: Regex("""https?://[^"'\s<>\\]*vkuser\.net/\?[^"'\s<>\\]*ct=0[^"'\s<>\\]*""", RegexOption.IGNORE_CASE)
                .find(normalized)
        return hlsMatch?.value
    }

    // ─── DramaShort ID (https://dramashort.web.id) ─────────────────────────
    private val DRAMASHORT_BASE = "https://dramashort.web.id"

    suspend fun fetchDramaShortCatalog(limit: Int = 80): List<VideoSeries> {
        val raw = fetchText("$DRAMASHORT_BASE/api/catalog", "$DRAMASHORT_BASE/") ?: return emptyList()
        return parseDramaShortCatalogJson(raw, limit)
    }

    suspend fun searchDramaShort(query: String): List<VideoSeries> {
        val q = query.trim()
        if (q.isBlank()) return emptyList()
        val encoded = java.net.URLEncoder.encode(q, "UTF-8")
        val raw = fetchText("$DRAMASHORT_BASE/api/search?q=$encoded", "$DRAMASHORT_BASE/") ?: return emptyList()
        return parseDramaShortSearchJson(raw)
    }

    fun buildDramaShortDetail(series: VideoSeries): VideoSeriesDetail {
        val slug = series.id.removePrefix("dramashort:")
        val count = series.episodeBadge.filter { it.isDigit() }.toIntOrNull()?.coerceIn(1, 200) ?: 1
        val episodes = (1..count).map { ep ->
            VideoEpisode(
                id = "dramashort:$slug:$ep",
                title = "Episode $ep",
                episodeNumber = ep.toString()
            )
        }
        return VideoSeriesDetail(
            series = series,
            synopsis = "Short drama gratis Sub Indo (${episodes.size} episode).",
            episodes = episodes
        )
    }

    suspend fun fetchDramaShortStreams(episodeId: String): List<VideoStreamServer> {
        val parts = episodeId.removePrefix("dramashort:").split(":")
        val slug = parts.getOrNull(0).orEmpty().ifBlank { return emptyList() }
        val epNum = parts.getOrNull(1).orEmpty().ifBlank { "1" }
        val raw = fetchText("$DRAMASHORT_BASE/api/stream/$slug/$epNum", "$DRAMASHORT_BASE/") ?: return emptyList()
        return parseDramaShortStreamJson(raw)
    }

    internal fun parseDramaShortCatalogJson(rawJson: String, limit: Int = 80): List<VideoSeries> = runCatching {
        val root = JsonParser.parseString(rawJson).asJsonObject
        val data = root.getAsJsonObject("data") ?: return emptyList()
        val out = LinkedHashMap<String, VideoSeries>()
        listOf("featured", "items").forEach { key ->
            val arr = data.getAsJsonArray(key) ?: return@forEach
            for (el in arr) {
                if (out.size >= limit) break
                val item = el.takeIf { it.isJsonObject }?.asJsonObject ?: continue
                val series = mapDramaShortItem(item) ?: continue
                out.putIfAbsent(series.id, series)
            }
        }
        out.values.toList()
    }.getOrDefault(emptyList())

    internal fun parseDramaShortSearchJson(rawJson: String): List<VideoSeries> = runCatching {
        val root = JsonParser.parseString(rawJson).asJsonObject
        val data = root.get("data") ?: return emptyList()
        val arr = when {
            data.isJsonArray -> data.asJsonArray
            data.isJsonObject -> data.asJsonObject.getAsJsonArray("items") ?: data.asJsonObject.getAsJsonArray("results")
            else -> null
        } ?: return emptyList()
        arr.mapNotNull { el ->
            el.takeIf { it.isJsonObject }?.asJsonObject?.let(::mapDramaShortItem)
        }
    }.getOrDefault(emptyList())

    private fun mapDramaShortItem(obj: com.google.gson.JsonObject): VideoSeries? {
        val slug = obj.get("slug")?.takeIf { !it.isJsonNull }?.asString?.trim().orEmpty()
        val title = obj.get("title")?.takeIf { !it.isJsonNull }?.asString?.trim().orEmpty()
        if (slug.isBlank() || title.isBlank()) return null
        val poster = obj.get("posterUrl")?.takeIf { !it.isJsonNull }?.asString?.trim().orEmpty()
        val rating = obj.get("rating")?.takeIf { !it.isJsonNull }?.asString?.trim().orEmpty()
        val totalEp = obj.get("totalEpisodes")?.takeIf { !it.isJsonNull }?.asInt ?: 0
        return VideoSeries(
            id = "dramashort:$slug",
            source = VideoSourceType.DRAMASHORT,
            title = title,
            posterUrl = poster,
            status = "Short Drama",
            score = rating,
            episodeBadge = if (totalEp > 0) "EP $totalEp" else "Full"
        )
    }

    internal fun parseDramaShortStreamJson(rawJson: String): List<VideoStreamServer> = runCatching {
        val root = JsonParser.parseString(rawJson).asJsonObject
        val data = root.getAsJsonObject("data") ?: return emptyList()
        val servers = mutableListOf<VideoStreamServer>()
        data.getAsJsonArray("qualities")?.forEach { el ->
            val q = el.takeIf { it.isJsonObject }?.asJsonObject ?: return@forEach
            val label = q.get("label")?.takeIf { !it.isJsonNull }?.asString?.trim().orEmpty().ifBlank { "HLS" }
            val url = q.get("url")?.takeIf { !it.isJsonNull }?.asString?.trim().orEmpty()
            if (url.startsWith("http")) {
                servers.add(
                    VideoStreamServer(
                        name = "DramaShort ($label)",
                        quality = label,
                        url = url,
                        serverId = "dramashort:$label",
                        source = VideoSourceType.DRAMASHORT
                    )
                )
            }
        }
        val fallbackUrl = data.get("streamUrl")?.takeIf { !it.isJsonNull }?.asString?.trim().orEmpty()
        if (servers.isEmpty() && fallbackUrl.startsWith("http")) {
            servers.add(
                VideoStreamServer(
                    name = "DramaShort (Auto)",
                    quality = "720p",
                    url = fallbackUrl,
                    serverId = "dramashort:auto",
                    source = VideoSourceType.DRAMASHORT
                )
            )
        }
        servers
    }.getOrDefault(emptyList())

    // ─── DraCinema ID (https://www.dracinema.com) ──────────────────────────
    private val DRACINEMA_BASE = "https://www.dracinema.com"

    suspend fun fetchDraCinemaCollections(): List<VideoSeries> {
        val raw = fetchText("$DRACINEMA_BASE/collections", "$DRACINEMA_BASE/") ?: return emptyList()
        return parseDraCinemaCollectionsHtml(raw)
    }

    internal fun parseDraCinemaCollectionsHtml(html: String): List<VideoSeries> = runCatching {
        val doc = Jsoup.parse(html, DRACINEMA_BASE)
        val out = LinkedHashMap<String, VideoSeries>()
        doc.select("a[href*='/movie/']").forEach { a ->
            val href = a.attr("href").trim()
            val slug = Regex("""/movie/([a-zA-Z0-9_\-]+)""").find(href)?.groupValues?.getOrNull(1) ?: return@forEach
            val img = a.selectFirst("img")
            val poster = img?.let {
                listOf("src", "data-src", "data-lazy-src")
                    .firstNotNullOfOrNull { attr ->
                        val v = it.attr(attr).trim()
                        if (v.startsWith("http")) v else null
                    }
            }.orEmpty()
            val title = sequenceOf(
                a.attr("title"),
                img?.attr("alt").orEmpty(),
                a.selectFirst("h2, h3, h4, p, span")?.text().orEmpty(),
                slug.substringBeforeLast("-").replace("-", " ")
            ).map { it.replace(Regex("\\s+"), " ").trim() }
                .firstOrNull { it.length >= 3 }
                ?: return@forEach
            val id = "dracinema:$slug"
            out.putIfAbsent(
                id,
                VideoSeries(
                    id = id,
                    source = VideoSourceType.DRACINEMA,
                    title = title,
                    posterUrl = poster,
                    status = "Short Drama",
                    episodeBadge = "Full"
                )
            )
        }
        out.values.toList()
    }.getOrDefault(emptyList())

    fun buildDraCinemaDetail(series: VideoSeries): VideoSeriesDetail {
        val slug = series.id.removePrefix("dracinema:")
        val ep = VideoEpisode(
            id = "dracinema:$slug",
            title = "Tonton Sekarang (${series.title})",
            episodeNumber = "1"
        )
        return VideoSeriesDetail(
            series = series,
            synopsis = "Short drama dari DraCinema.com",
            episodes = listOf(ep)
        )
    }

    fun buildDraCinemaStreams(episodeId: String): List<VideoStreamServer> {
        val slug = episodeId.removePrefix("dracinema:")
        return listOf(
            VideoStreamServer(
                name = "DraCinema Player",
                quality = "Auto",
                url = "$DRACINEMA_BASE/play/$slug",
                serverId = "dracinema:$slug",
                source = VideoSourceType.DRACINEMA
            )
        )
    }
}
