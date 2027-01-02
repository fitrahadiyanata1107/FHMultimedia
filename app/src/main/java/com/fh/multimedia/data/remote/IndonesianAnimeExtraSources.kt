package com.fh.multimedia.data.remote

import com.fh.multimedia.data.model.VideoEpisode
import com.fh.multimedia.data.model.VideoSeries
import com.fh.multimedia.data.model.VideoSeriesDetail
import com.fh.multimedia.data.model.VideoSourceType
import com.fh.multimedia.data.model.VideoStreamServer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.jsoup.Jsoup
import java.net.URI
import java.net.URLEncoder

/**
 * Lightweight HTML scrapers for 5 verified-live Indonesian anime sources:
 * AnoBoy, Kuramanime, Kuronime, Oploverz, and Nimegami.
 * Uses standard Jsoup selectors + safe iframe/direct stream extraction.
 */
class IndonesianAnimeExtraSources(private val client: OkHttpClient) {

    data class SiteConfig(
        val source: VideoSourceType,
        val baseUrl: String,
        val searchPath: String,
        val idPrefix: String,
        val extraPaths: List<String> = emptyList(),
        val fallbackBaseUrls: List<String> = emptyList()
    )

    private val sites = mapOf(
        VideoSourceType.ANOBOY to SiteConfig(
            VideoSourceType.ANOBOY, "https://anoboy.art", "/?s=", "anoboy",
            extraPaths = listOf("/anime-list/", "/page/2/", "/page/3/")
        ),
        VideoSourceType.KURAMANIME to SiteConfig(
            VideoSourceType.KURAMANIME, "https://v21.kuramanime.bet", "/anime?search=", "kuramanime",
            extraPaths = listOf("/anime?order_by=updated", "/anime?order_by=popular", "/quick/movie")
        ),
        VideoSourceType.KURONIME to SiteConfig(
            VideoSourceType.KURONIME, "https://kuronime.sbs", "/?s=", "kuronime",
            extraPaths = listOf("/anime/", "/movie/", "/page/2/")
        ),
        VideoSourceType.OPLOVERZ to SiteConfig(
            VideoSourceType.OPLOVERZ, "https://oploverz.mov", "/?s=", "oploverz",
            extraPaths = listOf("/anime/", "/page/2/", "/page/3/")
        ),
        VideoSourceType.NIMEGAMI to SiteConfig(
            VideoSourceType.NIMEGAMI, "https://nimegami.id", "/?s=", "nimegami",
            extraPaths = listOf("/anime-list/", "/page/2/", "/page/3/")
        ),
        VideoSourceType.NONTONANIMEID to SiteConfig(
            VideoSourceType.NONTONANIMEID, "https://nontonanimeid.stream", "/?s=", "nontonanimeid",
            extraPaths = listOf("/anime/", "/movie/", "/page/2/")
        ),
        VideoSourceType.ANIMEKU to SiteConfig(
            VideoSourceType.ANIMEKU, "https://animeku.im", "/?s=", "animeku",
            extraPaths = listOf("/anime-list", "/movie", "/donghua-list")
        ),
        VideoSourceType.LK21 to SiteConfig(
            VideoSourceType.LK21, "https://tv14.lk21official.cc", "/?s=", "lk21",
            extraPaths = listOf("/populer", "/rating", "/latest", "/genre/action", "/genre/horror", "/genre/comedy", "/genre/romance", "/genre/sci-fi", "/genre/anime"),
            fallbackBaseUrls = listOf("https://lk21.film")
        ),
        VideoSourceType.KLIKXXI to SiteConfig(
            VideoSourceType.KLIKXXI, "https://klikxxi.stream", "/?s=", "klikxxi",
            extraPaths = listOf("/page/2/", "/page/3/", "/genre/action/", "/genre/horror/", "/genre/comedy/", "/genre/romance/")
        ),
        VideoSourceType.NONTONDRAMA to SiteConfig(
            VideoSourceType.NONTONDRAMA, "https://tv1.nontondrama.vip", "/?s=", "nontondrama",
            extraPaths = listOf("/series/", "/populer/", "/rating/", "/latest/")
        ),
        VideoSourceType.DRAKORID to SiteConfig(
            VideoSourceType.DRAKORID, "https://drakorid.bar", "/?s=", "drakorid",
            extraPaths = listOf("/page/2/", "/page/3/", "/category/drama-korea/", "/category/drama-china/")
        ),
        VideoSourceType.CUTAD to SiteConfig(
            VideoSourceType.CUTAD, "https://www.cutad.web.id", "/search?q=", "cutad",
            extraPaths = listOf("/category/mobodrama", "/category/dotdrama", "/category/microdrama")
        ),
        VideoSourceType.DCPLAY to SiteConfig(
            VideoSourceType.DCPLAY, "https://www.nontondramachina.me", "/search?q=", "dcplay",
            extraPaths = listOf("/dracin", "/kdrama", "/donghua")
        )
    )

    fun baseUrlFor(source: VideoSourceType): String = sites[source]?.baseUrl ?: ""

    private fun fetchHtml(url: String, referer: String): String? = runCatching {
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36")
            .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
            .header("Accept-Language", "id-ID,id;q=0.9,en-US;q=0.8,en;q=0.7")
            .header("Referer", referer)
            .build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return null
            resp.body?.string()
        }
    }.getOrNull()

    var dynamicMirrorProvider: ((VideoSourceType) -> List<String>)? = null

    private fun fetchHtmlWithFallback(cfg: SiteConfig, path: String): String? {
        val dynamic = dynamicMirrorProvider?.invoke(cfg.source).orEmpty()
        val candidates = (listOf(cfg.baseUrl) + cfg.fallbackBaseUrls + dynamic).distinct()
        for (base in candidates) {
            val url = if (path.isBlank()) base else "$base$path"
            val html = fetchHtml(url, "$base/")
            if (!html.isNullOrBlank()) return html
        }
        return null
    }

    suspend fun fetchHome(source: VideoSourceType, limit: Int = Int.MAX_VALUE): List<VideoSeries> = withContext(Dispatchers.IO) {
        val cfg = sites[source] ?: return@withContext emptyList()
        val out = LinkedHashMap<String, VideoSeries>()
        val pages = listOf("") + cfg.extraPaths
        for (path in pages) {
            if (out.size >= limit) break
            val html = fetchHtmlWithFallback(cfg, path) ?: continue
            for (item in parseCatalog(html, cfg, limit - out.size)) {
                out.putIfAbsent(item.id, item)
            }
        }
        out.values.toList()
    }

    /**
     * Fetches live genre pages (`/genre/<slug>/` + page 2-3) from any HTML source
     * supported by [sites] so tapping a genre chip loads full remote catalogs on demand.
     */
    suspend fun fetchGenre(source: VideoSourceType, genreLabel: String, maxPages: Int = 3): List<VideoSeries> =
        withContext(Dispatchers.IO) {
            val cfg = sites[source] ?: return@withContext emptyList()
            val slug = when (genreLabel.lowercase().trim()) {
                "komedi" -> "comedy"
                "romantis" -> "romance"
                "kriminal" -> "crime"
                "misteri" -> "mystery"
                "sci-fi" -> "sci-fi"
                "drakor" -> "drama"
                else -> genreLabel.lowercase().trim().replace(" ", "-")
            }
            val out = LinkedHashMap<String, VideoSeries>()
            for (page in 1..maxPages) {
                val path = if (page == 1) "/genre/$slug/" else "/genre/$slug/page/$page/"
                val html = fetchHtmlWithFallback(cfg, path) ?: continue
                for (item in parseCatalog(html, cfg, Int.MAX_VALUE)) {
                    out.putIfAbsent(item.id, item)
                }
            }
            out.values.toList()
        }

    suspend fun search(source: VideoSourceType, query: String, limit: Int = 20): List<VideoSeries> = withContext(Dispatchers.IO) {
        val cfg = sites[source] ?: return@withContext emptyList()
        val q = query.trim()
        if (q.isBlank()) return@withContext emptyList()
        val encoded = URLEncoder.encode(q, "UTF-8")
        val html = fetchHtmlWithFallback(cfg, "${cfg.searchPath}$encoded") ?: return@withContext emptyList()
        parseCatalog(html, cfg, limit)
    }

    suspend fun fetchDetail(series: VideoSeries): VideoSeriesDetail? = withContext(Dispatchers.IO) {
        val cfg = sites[series.source] ?: return@withContext null
        val pageUrl = series.id.removePrefix("${cfg.idPrefix}:")
        if (!pageUrl.startsWith("http")) return@withContext null
        val html = fetchHtml(pageUrl, "${cfg.baseUrl}/") ?: return@withContext null
        parseDetail(html, pageUrl, series, cfg)
    }

    suspend fun fetchStreams(episodeId: String, source: VideoSourceType): List<VideoStreamServer> = withContext(Dispatchers.IO) {
        val cfg = sites[source] ?: return@withContext emptyList()
        val epUrl = episodeId.removePrefix("${cfg.idPrefix}:ep:")
        if (!epUrl.startsWith("http")) return@withContext emptyList()
        val html = fetchHtml(epUrl, "${cfg.baseUrl}/") ?: return@withContext emptyList()
        parseStreams(html, epUrl, source)
    }

    private fun resolveUrl(baseUrl: String, href: String): String {
        val h = href.trim()
        if (h.isBlank()) return ""
        return runCatching {
            when {
                h.startsWith("http://") || h.startsWith("https://") -> h
                h.startsWith("//") -> "https:$h"
                else -> URI(baseUrl).resolve(h).toString()
            }
        }.getOrDefault("")
    }

    private fun parseCatalog(html: String, cfg: SiteConfig, limit: Int): List<VideoSeries> {
        val doc = Jsoup.parse(html, cfg.baseUrl)
        val out = LinkedHashMap<String, VideoSeries>()
        val anchors = doc.select(
            "article a[href], .bsx a[href], .product__item a[href], .anime__item a[href], .listupd a[href], .jdlz a[href], .thumb a[href], .amv a[href], .content-thumbnail a[href], .gmr-slider-content-thumbnail a[href], a[itemprop='url']"
        )
        for (a in anchors) {
            if (out.size >= limit) break
            val href = resolveUrl(cfg.baseUrl, a.attr("href"))
            if (!href.startsWith("http") || href == "${cfg.baseUrl}/" || href.contains("#")) continue
            val lowerHref = href.lowercase()
            if (listOf("/genre/", "/country/", "/year/", "/tag/", "/cast/", "/director/", "/network/", "/quality/", "/category/", "/page/").any { lowerHref.contains(it) }) continue
            val img = a.selectFirst("img") ?: a.parent()?.selectFirst("img")
                ?: a.closest("article, .gmr-box-content, .item")?.selectFirst("img")
            val title = sequenceOf(
                a.attr("title"),
                a.selectFirst(".tt, .title, h2, h3, h4, .entry-title")?.text().orEmpty(),
                img?.attr("alt").orEmpty(),
                a.text()
            ).map {
                it.replace(Regex("(?i)^permalink ke:\\s*"), "")
                    .replace(Regex("\\s+"), " ")
                    .trim()
            }.firstOrNull {
                it.length >= 3 &&
                    !it.equals("home", true) &&
                    !it.equals("next", true) &&
                    !it.startsWith("Trailer untuk ", ignoreCase = true)
            } ?: continue
            val poster = img?.let {
                listOf("data-src", "data-lazy-src", "data-litespeed-src", "src")
                    .firstNotNullOfOrNull { attr ->
                        resolveUrl(cfg.baseUrl, it.attr(attr)).takeIf { u -> u.startsWith("http") && !u.contains("data:image") }
                    }
            }.orEmpty()
            if (poster.isBlank()) continue
            val badge = a.selectFirst(".epx, .ep, .typez, .bt, .status, .badge")?.text()?.trim().orEmpty()
            val id = "${cfg.idPrefix}:$href"
            out.putIfAbsent(
                id,
                VideoSeries(
                    id = id,
                    source = cfg.source,
                    title = title,
                    posterUrl = poster,
                    status = "Anime Sub ID",
                    episodeBadge = badge
                )
            )
        }
        return out.values.toList()
    }

    private fun parseDetail(html: String, pageUrl: String, series: VideoSeries, cfg: SiteConfig): VideoSeriesDetail {
        val doc = Jsoup.parse(html, pageUrl)
        val synopsis = doc.selectFirst(".entry-content p, .sinopsis, .desc, .anime__details__text p, .summary")?.text()?.trim().orEmpty()
        val epLinks = doc.select(".eplister a[href], .eps_lst a[href], .episodelist a[href], a[href*='/episode/'], a[href*='-episode-']")
        val episodes = LinkedHashMap<String, VideoEpisode>()
        for (a in epLinks) {
            val href = resolveUrl(pageUrl, a.attr("href"))
            if (!href.startsWith("http")) continue
            val epTitle = a.text().replace(Regex("\\s+"), " ").trim().ifBlank { "Episode ${episodes.size + 1}" }
            val epNum = Regex("""(?i)(?:ep|episode)\s*(\d+)""").find(epTitle)?.groupValues?.getOrNull(1)
                ?: (episodes.size + 1).toString()
            val id = "${cfg.idPrefix}:ep:$href"
            episodes.putIfAbsent(id, VideoEpisode(id = id, title = epTitle, episodeNumber = epNum))
        }
        // Fallback: if the clicked card is already an episode page, play it directly.
        if (episodes.isEmpty()) {
            val id = "${cfg.idPrefix}:ep:$pageUrl"
            episodes[id] = VideoEpisode(id = id, title = series.title, episodeNumber = "1")
        }
        return VideoSeriesDetail(
            series = series,
            synopsis = synopsis,
            episodes = episodes.values.toList()
        )
    }

    private fun parseStreams(html: String, epUrl: String, source: VideoSourceType): List<VideoStreamServer> {
        val doc = Jsoup.parse(html, epUrl)
        val servers = mutableListOf<VideoStreamServer>()
        val seen = HashSet<String>()

        // 1. Direct m3u8 / mp4 URLs in page HTML or scripts (skip ad/promo/CTA media)
        val adMediaKeywords = listOf("banner", "iklan", "ads", "bandar", "klikhoki", "cta-remake", "800x450", "wp-content/uploads")
        if (source != VideoSourceType.KLIKXXI) {
            Regex("""https?://[^"'\s<>\\]+(?:\.m3u8|\.mp4)[^"'\s<>\\]*""", RegexOption.IGNORE_CASE)
                .findAll(html)
                .forEach { m ->
                    val url = m.value.replace("\\/", "/")
                    val lower = url.lowercase()
                    if (!AdBlocker.isAdRequest(url) && adMediaKeywords.none { lower.contains(it) } && seen.add(url)) {
                        servers.add(
                            VideoStreamServer(
                                name = "${source.label} (Direct)",
                                quality = "HD",
                                url = url,
                                serverId = "${source.name}:direct:${servers.size}",
                                source = source
                            )
                        )
                    }
                }
        }

        // 2. Embedded player iframes
        doc.select("#pembed iframe, #embed_holder iframe, .video-content iframe, .player-embed iframe, iframe")
            .forEach { ifr ->
                val src = listOf("data-litespeed-src", "data-lazy-src", "data-src", "src")
                    .firstNotNullOfOrNull { attr ->
                        resolveUrl(epUrl, ifr.attr(attr)).takeIf { u ->
                            u.startsWith("http") &&
                                !u.contains("googletagmanager", true) &&
                                !u.contains("facebook.com", true) &&
                                !u.contains("disqus", true) &&
                                !AdBlocker.isAdRequest(u)
                        }
                    } ?: return@forEach
                if (seen.add(src)) {
                    servers.add(
                        VideoStreamServer(
                            name = "${source.label} (Mirror ${servers.size + 1})",
                            quality = "Embed",
                            url = src,
                            serverId = "${source.name}:iframe:${servers.size}",
                            source = source
                        )
                    )
                }
            }

        // 3. Fallback: open the episode page itself in the ad-blocked WebView player
        if (servers.isEmpty()) {
            servers.add(
                VideoStreamServer(
                    name = "${source.label} (Web Player)",
                    quality = "Auto",
                    url = epUrl,
                    serverId = "${source.name}:web",
                    source = source
                )
            )
        }
        return servers
    }
}
