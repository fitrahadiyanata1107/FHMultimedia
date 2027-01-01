package com.fh.multimedia.data.remote

import com.fh.multimedia.data.model.ResolvedPlayableStream
import com.fh.multimedia.data.model.SubtitleCue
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
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder

/**
 * Live Video Library source inspired by Kototoro + Cloudstream/Loklok stream extraction:
 * - Anime Ongoing Sub Indo (Otakudesu)
 * - Samehadaku Recent, Popular, Movies & Completed (Sub Indo)
 * - Donghua Ongoing, Completed & Latest Releases (Anichin Sub Indo)
 * Extracts direct MP4/M3U8 streams where available for native Media3 ExoPlayer playback.
 */
data class VideoHomeCatalog(
    val latestUploads: List<VideoSeries> = emptyList(),
    val completedVideos: List<VideoSeries> = emptyList(),
    val moviesHdList: List<VideoSeries> = emptyList(),
    // NetPrime & NoFlix Per-Category Movie & TV Catalogs
    val moviesTrending: List<VideoSeries> = emptyList(),
    val moviesIndonesia: List<VideoSeries> = emptyList(),
    val moviesNowPlaying: List<VideoSeries> = emptyList(),
    val moviesTopRated: List<VideoSeries> = emptyList(),
    val moviesAction: List<VideoSeries> = emptyList(),
    val moviesSciFi: List<VideoSeries> = emptyList(),
    val moviesHorror: List<VideoSeries> = emptyList(),
    val moviesComedy: List<VideoSeries> = emptyList(),
    val moviesUpcoming: List<VideoSeries> = emptyList(),
    // Aniways Per-Category Anime Catalogs
    val aniwaysAiringToday: List<VideoSeries> = emptyList(),
    val aniwaysTrending: List<VideoSeries> = emptyList(),
    val aniwaysTopRanked: List<VideoSeries> = emptyList(),
    val aniwaysSeasonal: List<VideoSeries> = emptyList(),
    val dramaAsia: List<VideoSeries> = emptyList(),
    val dramaBoxList: List<VideoSeries> = emptyList(),
    val webDracinList: List<VideoSeries> = emptyList(),
    val dramaShortList: List<VideoSeries> = emptyList(),
    val draCinemaList: List<VideoSeries> = emptyList(),
    val anoboyList: List<VideoSeries> = emptyList(),
    val kuramanimeList: List<VideoSeries> = emptyList(),
    val kuronimeList: List<VideoSeries> = emptyList(),
    val oploverzList: List<VideoSeries> = emptyList(),
    val nimegamiList: List<VideoSeries> = emptyList(),
    val nontonAnimeIdList: List<VideoSeries> = emptyList(),
    val animekuList: List<VideoSeries> = emptyList(),
    val lk21List: List<VideoSeries> = emptyList(),
    val klikxxiList: List<VideoSeries> = emptyList(),
    val nontonDramaList: List<VideoSeries> = emptyList(),
    val drakorIdList: List<VideoSeries> = emptyList(),
    val cutadList: List<VideoSeries> = emptyList(),
    val dcplayList: List<VideoSeries> = emptyList(),
    val reelShortList: List<VideoSeries> = emptyList(),
    val anichinCoList: List<VideoSeries> = emptyList(),
    val animeXinList: List<VideoSeries> = emptyList(),
    val ongoingAnime: List<VideoSeries> = emptyList(),
    val popularAnime: List<VideoSeries> = emptyList(),
    val samehadakuRecent: List<VideoSeries> = emptyList(),
    val animeIndo: List<VideoSeries> = emptyList(),
    val animasuMovies: List<VideoSeries> = emptyList(),
    val movieAnime: List<VideoSeries> = emptyList(),
    val donghuaOngoing: List<VideoSeries> = emptyList(),
    val donghuaLatest: List<VideoSeries> = emptyList(),
    val donghuaWorld: List<VideoSeries> = emptyList()
)

class VideoLibrarySource(
    private val okHttpClient: OkHttpClient
) {
    private val extended = ExtendedVideoSources(okHttpClient)
    private val idAnimeExtra = IndonesianAnimeExtraSources(okHttpClient)
    companion object {
        private const val BASE = "https://www.sankavollerei.web.id"
        private const val UA = "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/126.0.0.0 Mobile Safari/537.36"
    }

    suspend fun fetchHomeCatalog(): Result<VideoHomeCatalog> =
        withContext(Dispatchers.IO) {
            runCatching {
                coroutineScope {
                    val animeHomeDef = async {
                        runCatching {
                            val json = getJson("$BASE/anime/home")
                            val arr = json.optJSONObject("data")?.optJSONObject("ongoing")?.optJSONArray("animeList")
                            parseAnimeList(arr, VideoSourceType.OTAKUDESU)
                        }.getOrDefault(emptyList())
                    }
                    val sameRecentDef = async {
                        runCatching {
                            val json = getJson("$BASE/anime/samehadaku/home")
                            val arr = json.optJSONObject("data")?.optJSONObject("recent")?.optJSONArray("animeList")
                            parseAnimeList(arr, VideoSourceType.SAMEHADAKU)
                        }.getOrDefault(emptyList())
                    }
                    val samePopDef = async {
                        runCatching {
                            val json = getJson("$BASE/anime/samehadaku/popular")
                            val arr = json.optJSONObject("data")?.optJSONArray("animeList")
                            parseAnimeList(arr, VideoSourceType.SAMEHADAKU)
                        }.getOrDefault(emptyList())
                    }
                    val sameMoviesDef = async {
                        runCatching {
                            val json = getJson("$BASE/anime/samehadaku/movies")
                            val arr = json.optJSONObject("data")?.optJSONArray("animeList")
                            parseAnimeList(arr, VideoSourceType.SAMEHADAKU)
                        }.getOrDefault(emptyList())
                    }
                    val donghuaOngoingDef = async {
                        runCatching {
                            val json = getJson("$BASE/anime/donghua/ongoing/1")
                            val arr = json.optJSONArray("ongoing_donghua") ?: json.optJSONArray("data")
                            parseDonghuaList(arr)
                        }.getOrDefault(emptyList())
                    }
                    val donghuaLatestDef = async {
                        runCatching {
                            val json = getJson("$BASE/anime/donghua/home")
                            val arr = json.optJSONArray("latest_release")
                            parseDonghuaList(arr)
                        }.getOrDefault(emptyList())
                    }
                    val sameCompletedDef = async {
                        runCatching {
                            val json = getJson("$BASE/anime/samehadaku/completed")
                            val arr = json.optJSONObject("data")?.optJSONArray("animeList")
                            parseAnimeList(arr, VideoSourceType.SAMEHADAKU).map {
                                it.copy(status = "Completed", episodeBadge = it.episodeBadge.ifBlank { "Complete" })
                            }
                        }.getOrDefault(emptyList())
                    }
                    val donghuaCompletedDef = async {
                        runCatching {
                            val json = getJson("$BASE/anime/donghua/completed/1")
                            val arr = json.optJSONArray("completed_donghua") ?: json.optJSONArray("data")
                            parseDonghuaList(arr).map {
                                it.copy(status = "Completed", episodeBadge = it.episodeBadge.ifBlank { "Complete" })
                            }
                        }.getOrDefault(emptyList())
                    }
                    val animeIndoDef = async { runCatching { extended.fetchAnimeIndoHome() }.getOrDefault(emptyList()) }
                    val animasuDef = async { runCatching { extended.fetchAnimasuHome() }.getOrDefault(emptyList()) }
                    val layarAsiaDef = async { runCatching { extended.fetchLayarAsiaHome() }.getOrDefault(emptyList()) }
                    val dramaBoxDef = async { runCatching { extended.fetchDramaBoxHome() }.getOrDefault(emptyList()) }
                    val moviesHdDef = async { runCatching { extended.fetchMoviesHdHome() }.getOrDefault(emptyList()) }
                    val moviesCatsDef = async { runCatching { extended.fetchMoviesHdCategories() }.getOrDefault(emptyMap()) }
                    val aniwaysCatsDef = async { runCatching { extended.fetchAniwaysCategories() }.getOrDefault(emptyMap()) }
                    val donghuaWorldDef = async { runCatching { extended.fetchDonghuaWorldHome() }.getOrDefault(emptyList()) }
                    val webDracinDef = async { runCatching { extended.verifiedExtra.fetchWebDracinHome() }.getOrDefault(emptyList()) }
            val dramaShortDef = async { runCatching { extended.verifiedExtra.fetchDramaShortCatalog(Int.MAX_VALUE) }.getOrDefault(emptyList()) }
            val draCinemaDef = async { runCatching { extended.verifiedExtra.fetchDraCinemaCollections() }.getOrDefault(emptyList()) }
            val anoboyDef = async { runCatching { idAnimeExtra.fetchHome(VideoSourceType.ANOBOY, Int.MAX_VALUE) }.getOrDefault(emptyList()) }
            val kuramanimeDef = async { runCatching { idAnimeExtra.fetchHome(VideoSourceType.KURAMANIME, Int.MAX_VALUE) }.getOrDefault(emptyList()) }
            val kuronimeDef = async { runCatching { idAnimeExtra.fetchHome(VideoSourceType.KURONIME, Int.MAX_VALUE) }.getOrDefault(emptyList()) }
            val oploverzDef = async { runCatching { idAnimeExtra.fetchHome(VideoSourceType.OPLOVERZ, Int.MAX_VALUE) }.getOrDefault(emptyList()) }
            val nimegamiDef = async { runCatching { idAnimeExtra.fetchHome(VideoSourceType.NIMEGAMI, Int.MAX_VALUE) }.getOrDefault(emptyList()) }
            val nontonAnimeIdDef = async { runCatching { idAnimeExtra.fetchHome(VideoSourceType.NONTONANIMEID, Int.MAX_VALUE) }.getOrDefault(emptyList()) }
            val animekuDef = async { runCatching { idAnimeExtra.fetchHome(VideoSourceType.ANIMEKU, Int.MAX_VALUE) }.getOrDefault(emptyList()) }
            val lk21Def = async { runCatching { idAnimeExtra.fetchHome(VideoSourceType.LK21, Int.MAX_VALUE) }.getOrDefault(emptyList()) }
            val klikxxiDef = async { runCatching { idAnimeExtra.fetchHome(VideoSourceType.KLIKXXI, Int.MAX_VALUE) }.getOrDefault(emptyList()) }
            val nontonDramaDef = async { runCatching { idAnimeExtra.fetchHome(VideoSourceType.NONTONDRAMA, 40) }.getOrDefault(emptyList()) }
            val drakorIdDef = async { runCatching { idAnimeExtra.fetchHome(VideoSourceType.DRAKORID, 40) }.getOrDefault(emptyList()) }
            val cutadDef = async { runCatching { idAnimeExtra.fetchHome(VideoSourceType.CUTAD, 40) }.getOrDefault(emptyList()) }
            val dcplayDef = async { runCatching { idAnimeExtra.fetchHome(VideoSourceType.DCPLAY, 40) }.getOrDefault(emptyList()) }
                    val reelShortDef = async { runCatching { extended.verifiedExtra.fetchReelShortHome() }.getOrDefault(emptyList()) }
                    val anichinCoDef = async { runCatching { extended.verifiedExtra.fetchAnichinCoHome() }.getOrDefault(emptyList()) }
                    val animeXinDef = async { runCatching { extended.verifiedExtra.fetchAnimeXinHome() }.getOrDefault(emptyList()) }

                    val ongoing = animeHomeDef.await()
                    val popular = samePopDef.await()
                    val sameRecent = sameRecentDef.await()
                    val movie = sameMoviesDef.await()
                    val dOngoing = donghuaOngoingDef.await()
                    val dLatest = donghuaLatestDef.await()
                    val sDone = sameCompletedDef.await()
                    val dDone = donghuaCompletedDef.await()
                    val aiHome = animeIndoDef.await()
                    val amHome = animasuDef.await()
                    val laHome = layarAsiaDef.await()
                    val dbHome = dramaBoxDef.await()
                    val mhHome = moviesHdDef.await()
                    val mhCats = moviesCatsDef.await()
                    val awCats = aniwaysCatsDef.await()
                    val dwHome = donghuaWorldDef.await()
                    val wdHome = webDracinDef.await()
            val dsHome = dramaShortDef.await()
            val dcHome = draCinemaDef.await()
            val abHome = anoboyDef.await()
            val kmHome = kuramanimeDef.await()
            val krHome = kuronimeDef.await()
            val opHome = oploverzDef.await()
            val ngHome = nimegamiDef.await()
            val naHome = nontonAnimeIdDef.await()
            val akHome = animekuDef.await()
            val lkHome = lk21Def.await()
            val kxHome = klikxxiDef.await()
            val ndHome = nontonDramaDef.await()
            val dkHome = drakorIdDef.await()
            val ctHome = cutadDef.await()
            val dcpHome = dcplayDef.await()
                    val rsHome = reelShortDef.await()
                    val acHome = anichinCoDef.await()
                    val axHome = animeXinDef.await()

                    val awAiring = awCats["airingToday"].orEmpty()
                    val awTrending = awCats["trending"].orEmpty()
                    val awTop = awCats["topRanked"].orEmpty()
                    val awSeasonal = awCats["seasonal"].orEmpty()
                    val mhTrend = mhCats["trending"].orEmpty()
                    val mhIndo = mhCats["indonesia"].orEmpty()
                    val mhNow = mhCats["now_playing"].orEmpty()
                    val mhTop = mhCats["top_rated"].orEmpty()
                    val mhAct = mhCats["action"].orEmpty()
                    val mhSci = mhCats["scifi"].orEmpty()
                    val mhHor = mhCats["horror"].orEmpty()
                    val mhCom = mhCats["comedy"].orEmpty()
                    val mhUp = mhCats["upcoming"].orEmpty()

                    // Latest fresh uploads across all sources in interleaved order at top of Home
                    val latestInterleaved = buildList {
                        val pools = listOf(laHome, wdHome, rsHome, dbHome, axHome, acHome, mhTrend.ifEmpty { mhHome }, awAiring, sameRecent, aiHome, dLatest, dwHome, ongoing, amHome)
                        val maxLen = pools.maxOfOrNull { it.size } ?: 0
                        for (i in 0 until maxLen) {
                            for (pool in pools) {
                                if (i < pool.size) add(pool[i])
                            }
                        }
                    }.distinctBy { "${it.source}_${it.id}" }.take(45)

                    // Completed / Tamat section ("Complete Chapter / Series")
                    val allCompleted = buildList {
                        addAll(sDone)
                        addAll(dDone)
                        addAll(awTop.filter { it.status.equals("Completed", ignoreCase = true) })
                        addAll(laHome.filter { it.status.equals("Completed", ignoreCase = true) })
                        addAll(wdHome.filter { it.status.equals("Completed", ignoreCase = true) })
                        addAll(rsHome.filter { it.status.equals("Completed", ignoreCase = true) })
                        addAll(acHome.filter { it.status.equals("Completed", ignoreCase = true) })
                        addAll(dbHome.filter { it.status.equals("Completed", ignoreCase = true) })
                        addAll((mhHome + mhTop).filter { it.status.equals("Completed", ignoreCase = true) })
                        addAll(amHome.filter { it.status.equals("Completed", ignoreCase = true) })
                        addAll(dwHome.filter { it.status.equals("Completed", ignoreCase = true) })
                    }.distinctBy { "${it.source}_${it.id}" }

                    VideoHomeCatalog(
                        latestUploads = latestInterleaved,
                        completedVideos = allCompleted,
                        moviesHdList = mhHome,
                        moviesTrending = mhTrend,
                        moviesIndonesia = mhIndo,
                        moviesNowPlaying = mhNow,
                        moviesTopRated = mhTop,
                        moviesAction = mhAct,
                        moviesSciFi = mhSci,
                        moviesHorror = mhHor,
                        moviesComedy = mhCom,
                        moviesUpcoming = mhUp,
                        aniwaysAiringToday = awAiring,
                        aniwaysTrending = awTrending,
                        aniwaysTopRanked = awTop,
                        aniwaysSeasonal = awSeasonal,
                        dramaAsia = laHome,
                        dramaBoxList = dbHome,
                        webDracinList = wdHome,
                dramaShortList = dsHome,
                draCinemaList = dcHome,
                anoboyList = abHome,
                kuramanimeList = kmHome,
                kuronimeList = krHome,
                oploverzList = opHome,
                nimegamiList = ngHome,
                nontonAnimeIdList = naHome,
                animekuList = akHome,
                lk21List = lkHome,
                klikxxiList = kxHome,
                nontonDramaList = ndHome,
                drakorIdList = dkHome,
                cutadList = ctHome,
                dcplayList = dcpHome,
                        reelShortList = rsHome,
                        anichinCoList = acHome,
                        animeXinList = axHome,
                        ongoingAnime = ongoing,
                        popularAnime = popular,
                        samehadakuRecent = sameRecent,
                        animeIndo = aiHome,
                        animasuMovies = amHome,
                        movieAnime = movie,
                        donghuaOngoing = dOngoing,
                        donghuaLatest = dLatest,
                        donghuaWorld = dwHome
                    )
                }
            }
        }

    suspend fun searchVideos(query: String, source: VideoSourceType? = null): Result<List<VideoSeries>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val q = query.trim()
                if (q.isEmpty()) {
                    val cat = fetchHomeCatalog().getOrThrow()
                    return@runCatching when (source) {
                        VideoSourceType.OTAKUDESU -> cat.ongoingAnime
                        VideoSourceType.SAMEHADAKU -> (cat.samehadakuRecent + cat.popularAnime + cat.movieAnime).distinctBy { it.id }
                        VideoSourceType.DONGHUA -> (cat.donghuaLatest + cat.donghuaOngoing).distinctBy { it.id }
                        VideoSourceType.ANIMEINDO -> cat.animeIndo
                        VideoSourceType.ANIMASU -> cat.animasuMovies
                        VideoSourceType.LAYARASIA -> cat.dramaAsia
                        VideoSourceType.DONGHUAWORLD -> cat.donghuaWorld
                        VideoSourceType.DRAMABOX -> cat.dramaBoxList
                        VideoSourceType.WEBDRACIN -> cat.webDracinList
            VideoSourceType.DRAMASHORT -> cat.dramaShortList
            VideoSourceType.DRACINEMA -> cat.draCinemaList
            VideoSourceType.ANOBOY -> cat.anoboyList
            VideoSourceType.KURAMANIME -> cat.kuramanimeList
            VideoSourceType.KURONIME -> cat.kuronimeList
            VideoSourceType.OPLOVERZ -> cat.oploverzList
            VideoSourceType.NIMEGAMI -> cat.nimegamiList
            VideoSourceType.NONTONANIMEID -> cat.nontonAnimeIdList
            VideoSourceType.ANIMEKU -> cat.animekuList
            VideoSourceType.LK21 -> cat.lk21List
            VideoSourceType.KLIKXXI -> cat.klikxxiList
            VideoSourceType.NONTONDRAMA -> cat.nontonDramaList
            VideoSourceType.DRAKORID -> cat.drakorIdList
            VideoSourceType.CUTAD -> cat.cutadList
            VideoSourceType.DCPLAY -> cat.dcplayList
                        VideoSourceType.REELSHORT -> cat.reelShortList
                        VideoSourceType.ANICHIN_CO -> cat.anichinCoList
                        VideoSourceType.ANIMEXIN -> cat.animeXinList
                        VideoSourceType.MOVIES_HD -> (cat.moviesTrending + cat.moviesHdList + cat.moviesIndonesia + cat.moviesTopRated).distinctBy { it.id }
                        VideoSourceType.ANIWAYS -> (cat.aniwaysAiringToday + cat.aniwaysTrending + cat.aniwaysTopRanked).distinctBy { it.id }
                        null -> cat.latestUploads
                    }
                }
                val encPath = URLEncoder.encode(q, "UTF-8").replace("+", "%20")
                val encQuery = URLEncoder.encode(q, "UTF-8")

                coroutineScope {
                    val otaDef = async {
                        if (source == null || source == VideoSourceType.OTAKUDESU) {
                            runCatching {
                                val json = getJson("$BASE/anime/search/$encPath")
                                parseAnimeList(json.optJSONObject("data")?.optJSONArray("animeList"), VideoSourceType.OTAKUDESU)
                            }.getOrDefault(emptyList())
                        } else emptyList()
                    }
                    val sameDef = async {
                        if (source == null || source == VideoSourceType.SAMEHADAKU) {
                            runCatching {
                                val json = getJson("$BASE/anime/samehadaku/search?q=$encQuery")
                                parseAnimeList(json.optJSONObject("data")?.optJSONArray("animeList"), VideoSourceType.SAMEHADAKU)
                            }.getOrDefault(emptyList())
                        } else emptyList()
                    }
                    val dongDef = async {
                        if (source == null || source == VideoSourceType.DONGHUA) {
                            runCatching {
                                val json = getJson("$BASE/anime/donghua/search/$encPath")
                                parseDonghuaList(json.optJSONArray("data") ?: json.optJSONArray("donghua"))
                            }.getOrDefault(emptyList())
                        } else emptyList()
                    }
                    val aiDef = async {
                        if (source == null || source == VideoSourceType.ANIMEINDO) {
                            runCatching { extended.searchAnimeIndo(q) }.getOrDefault(emptyList())
                        } else emptyList()
                    }
                    val amDef = async {
                        if (source == null || source == VideoSourceType.ANIMASU) {
                            runCatching { extended.searchAnimasu(q) }.getOrDefault(emptyList())
                        } else emptyList()
                    }
                    val laDef = async {
                        if (source == null || source == VideoSourceType.LAYARASIA) {
                            runCatching { extended.searchLayarAsia(q) }.getOrDefault(emptyList())
                        } else emptyList()
                    }
                    val dbDef = async {
                        if (source == null || source == VideoSourceType.DRAMABOX) {
                            runCatching { extended.searchDramaBox(q) }.getOrDefault(emptyList())
                        } else emptyList()
                    }
                    val wdDef = async {
                        if (source == null || source == VideoSourceType.WEBDRACIN) {
                            runCatching { extended.verifiedExtra.searchWebDracin(q) }.getOrDefault(emptyList())
                        } else emptyList()
                    }
                    val dsDef = async {
                        if (source == null || source == VideoSourceType.DRAMASHORT) {
                            runCatching { extended.verifiedExtra.searchDramaShort(q) }.getOrDefault(emptyList())
                        } else emptyList()
                    }
                    val rsDef = async {
                        if (source == null || source == VideoSourceType.REELSHORT) {
                            runCatching { extended.verifiedExtra.searchReelShort(q) }.getOrDefault(emptyList())
                        } else emptyList()
                    }
                    val acDef = async {
                        if (source == null || source == VideoSourceType.ANICHIN_CO) {
                            runCatching { extended.verifiedExtra.searchAnichinCo(q) }.getOrDefault(emptyList())
                        } else emptyList()
                    }
                    val axDef = async {
                        if (source == null || source == VideoSourceType.ANIMEXIN) {
                            runCatching { extended.verifiedExtra.searchAnimeXin(q) }.getOrDefault(emptyList())
                        } else emptyList()
                    }
                    val dwDef = async {
                        if (source == null || source == VideoSourceType.DONGHUAWORLD) {
                            runCatching { extended.searchDonghuaWorld(q) }.getOrDefault(emptyList())
                        } else emptyList()
                    }
                    val mhDef = async {
                        if (source == null || source == VideoSourceType.MOVIES_HD) {
                            runCatching { extended.searchMoviesHd(q) }.getOrDefault(emptyList())
                        } else emptyList()
                    }
                    val awDef = async {
                        if (source == null || source == VideoSourceType.ANIWAYS) {
                            runCatching { extended.searchAniways(q) }.getOrDefault(emptyList())
                        } else emptyList()
                    }
                    val extraSearchSources = listOf(
                        VideoSourceType.NONTONDRAMA,
                        VideoSourceType.DRAKORID,
                        VideoSourceType.CUTAD,
                        VideoSourceType.DCPLAY
                    )
                    val extraSearchDef = async {
                        extraSearchSources
                            .filter { source == null || source == it }
                            .flatMap { st -> runCatching { idAnimeExtra.search(st, q) }.getOrDefault(emptyList()) }
                    }

                    (laDef.await() + wdDef.await() + dsDef.await() + rsDef.await() + dbDef.await() + axDef.await() + acDef.await() +
                        mhDef.await() + awDef.await() + aiDef.await() + otaDef.await() + sameDef.await() +
                        amDef.await() + dwDef.await() + dongDef.await() + extraSearchDef.await())
                        .distinctBy { "${it.source}_${it.id}" }
                }
            }
        }

    suspend fun fetchSeriesDetail(series: VideoSeries): Result<VideoSeriesDetail> =
        withContext(Dispatchers.IO) {
            runCatching {
                when (series.source) {
                    VideoSourceType.OTAKUDESU -> {
                        val json = getJson("$BASE/anime/anime/${series.id}")
                        val data = json.optJSONObject("data") ?: error("Detail anime tidak ditemukan")
                        parseAnimeDetail(data, series)
                    }
                    VideoSourceType.SAMEHADAKU -> {
                        val json = getJson("$BASE/anime/samehadaku/anime/${series.id}")
                        val data = json.optJSONObject("data") ?: error("Detail samehadaku tidak ditemukan")
                        parseAnimeDetail(data, series)
                    }
                    VideoSourceType.DONGHUA -> {
                        val derivedSlug = series.id.replace(Regex("-episode-[0-9]+.*$"), "").trim('-')
                        val detailJson = runCatching { getJson("$BASE/anime/donghua/detail/$derivedSlug") }.getOrNull()
                        if (detailJson != null && detailJson.has("title")) {
                            val title = detailJson.optString("title").ifBlank { series.title }
                            val poster = detailJson.optString("poster").ifBlank { series.posterUrl }
                            val synopsis = detailJson.optString("synopsis").ifBlank { "Donghua Subtitle Indonesia" }
                            val studio = detailJson.optString("studio")
                            val genres = buildList {
                                val arr = detailJson.optJSONArray("genres") ?: JSONArray()
                                for (i in 0 until arr.length()) {
                                    when (val g = arr.opt(i)) {
                                        is String -> add(g)
                                        is JSONObject -> g.optString("name").ifBlank { g.optString("title") }.takeIf { it.isNotBlank() }?.let(::add)
                                    }
                                }
                            }
                            val epsArr = detailJson.optJSONArray("episodes_list") ?: JSONArray()
                            val eps = buildList {
                                for (i in 0 until epsArr.length()) {
                                    val ep = epsArr.optJSONObject(i) ?: continue
                                    val epSlug = ep.optString("slug").ifBlank { continue }
                                    val epName = ep.optString("episode").ifBlank { epSlug }
                                    add(VideoEpisode(id = epSlug, title = epName, episodeNumber = extractEpNumber(epName)))
                                }
                            }
                            VideoSeriesDetail(
                                series = series.copy(title = title, posterUrl = poster),
                                synopsis = synopsis,
                                studio = studio,
                                genres = genres,
                                episodes = eps
                            )
                        } else {
                            val epId = series.directEpisodeSlug ?: series.id
                            VideoSeriesDetail(
                                series = series,
                                synopsis = "Donghua Subtitle Indonesia (Anichin)",
                                episodes = listOf(
                                    VideoEpisode(
                                        id = epId,
                                        title = series.title,
                                        episodeNumber = extractEpNumber(series.episodeBadge.ifBlank { series.title })
                                    )
                                )
                            )
                        }
                    }
                    VideoSourceType.ANIMEINDO ->
                        extended.fetchAnimeIndoDetail(series.id) ?: error("Detail AnimeIndo tidak ditemukan")
                    VideoSourceType.ANIMASU ->
                        extended.fetchAnimasuDetail(series.id) ?: error("Detail Animasu tidak ditemukan")
                    VideoSourceType.LAYARASIA ->
                        extended.fetchLayarAsiaDetail(series.id) ?: error("Detail Drama Asia tidak ditemukan")
                    VideoSourceType.DONGHUAWORLD ->
                        extended.fetchDonghuaWorldDetail(series.id) ?: error("Detail DonghuaWorld tidak ditemukan")
                    VideoSourceType.DRAMABOX ->
                        extended.fetchDramaBoxDetail(series.id) ?: error("Episode DramaBox tidak tersedia")
                    VideoSourceType.WEBDRACIN ->
                        extended.verifiedExtra.fetchWebDracinDetail(series.id) ?: error("Detail WebDracin tidak ditemukan")
                    VideoSourceType.DRAMASHORT ->
                        extended.verifiedExtra.buildDramaShortDetail(series)
                    VideoSourceType.DRACINEMA ->
                        extended.verifiedExtra.buildDraCinemaDetail(series)
                    VideoSourceType.ANOBOY,
                    VideoSourceType.KURAMANIME,
                    VideoSourceType.KURONIME,
                    VideoSourceType.OPLOVERZ,
                    VideoSourceType.NIMEGAMI,
                    VideoSourceType.NONTONANIMEID,
                    VideoSourceType.ANIMEKU,
                    VideoSourceType.LK21,
                    VideoSourceType.KLIKXXI,
                    VideoSourceType.NONTONDRAMA,
                    VideoSourceType.DRAKORID,
                    VideoSourceType.CUTAD,
                    VideoSourceType.DCPLAY ->
                        idAnimeExtra.fetchDetail(series) ?: error("Detail ${series.source.label} tidak ditemukan")
                    VideoSourceType.REELSHORT ->
                        extended.verifiedExtra.fetchReelShortDetail(series.id) ?: error("Detail ReelShort tidak ditemukan")
                    VideoSourceType.ANICHIN_CO ->
                        extended.verifiedExtra.fetchAnichinCoDetail(series.id) ?: error("Detail Anichin Donghua tidak ditemukan")
                    VideoSourceType.ANIMEXIN ->
                        extended.verifiedExtra.fetchAnimeXinDetail(series.id) ?: error("Detail AnimeXin Donghua tidak ditemukan")
                    VideoSourceType.MOVIES_HD ->
                        extended.fetchMoviesHdDetail(series.id) ?: error("Detail Movie/Series HD tidak ditemukan")
                    VideoSourceType.ANIWAYS ->
                        extended.fetchAniwaysDetail(series.id) ?: error("Detail Aniways Anime tidak ditemukan")
                }
            }
        }

    suspend fun fetchEpisodeStreams(source: VideoSourceType, episodeId: String): Result<List<VideoStreamServer>> =
        withContext(Dispatchers.IO) {
            runCatching {
                when (source) {
                    VideoSourceType.OTAKUDESU, VideoSourceType.SAMEHADAKU -> {
                        val path = if (source == VideoSourceType.SAMEHADAKU) "/anime/samehadaku/episode/$episodeId" else "/anime/episode/$episodeId"
                        val json = getJson("$BASE$path")
                        val data = json.optJSONObject("data") ?: error("Stream tidak ditemukan")
                        val servers = mutableListOf<VideoStreamServer>()
                        val defaultUrl = data.optString("defaultStreamingUrl").trim()
                        if (defaultUrl.isNotBlank()) {
                            servers += VideoStreamServer(
                                name = "Auto HD (Direct/Embed)",
                                quality = "Auto",
                                url = defaultUrl,
                                source = source
                            )
                        }
                        val qualities = data.optJSONObject("server")?.optJSONArray("qualities") ?: JSONArray()
                        for (qIdx in 0 until qualities.length()) {
                            val qObj = qualities.optJSONObject(qIdx) ?: continue
                            val qLabel = qObj.optString("title").trim().ifBlank { "HD" }
                            val srvList = qObj.optJSONArray("serverList") ?: continue
                            for (sIdx in 0 until srvList.length()) {
                                val sObj = srvList.optJSONObject(sIdx) ?: continue
                                val sTitle = sObj.optString("title").trim().ifBlank { "Server" }
                                val srvId = sObj.optString("serverId").trim().ifBlank { continue }
                                servers += VideoStreamServer(
                                    name = "$sTitle ($qLabel)",
                                    quality = qLabel,
                                    serverId = srvId,
                                    source = source
                                )
                            }
                        }
                        // Prioritize higher quality direct-friendly servers first after Auto
                        servers
                    }
                    VideoSourceType.DONGHUA -> {
                        val json = getJson("$BASE/anime/donghua/episode/$episodeId")
                        val streaming = json.optJSONObject("streaming") ?: error("Stream donghua tidak ditemukan")
                        val servers = mutableListOf<VideoStreamServer>()
                        streaming.optJSONObject("main_url")?.let { mainObj ->
                            val u = mainObj.optString("url").trim()
                            val n = mainObj.optString("name").trim().ifBlank { "Utama" }
                            if (u.isNotBlank()) {
                                servers += VideoStreamServer(name = "$n (Utama)", quality = "HD", url = u, source = source)
                            }
                        }
                        val arr = streaming.optJSONArray("servers") ?: JSONArray()
                        for (i in 0 until arr.length()) {
                            val obj = arr.optJSONObject(i) ?: continue
                            val u = obj.optString("url").trim().ifBlank { continue }
                            val n = obj.optString("name").trim().ifBlank { "Server ${i + 1}" }
                            servers += VideoStreamServer(name = n, quality = "HD", url = u, source = source)
                        }
                        servers.distinctBy { it.url }
                    }
                    VideoSourceType.DRAMASHORT -> {
                        extended.verifiedExtra.fetchDramaShortStreams(episodeId).ifEmpty {
                            error("Stream DramaShort tidak ditemukan")
                        }
                    }
                    VideoSourceType.DRACINEMA -> {
                        extended.verifiedExtra.buildDraCinemaStreams(episodeId)
                    }
                    VideoSourceType.ANOBOY,
                    VideoSourceType.KURAMANIME,
                    VideoSourceType.KURONIME,
                    VideoSourceType.OPLOVERZ,
                    VideoSourceType.NIMEGAMI,
                    VideoSourceType.NONTONANIMEID,
                    VideoSourceType.ANIMEKU,
                    VideoSourceType.DRAMASHORT -> {
                        extended.verifiedExtra.fetchDramaShortStreams(episodeId).ifEmpty {
                            error("Stream DramaShort tidak ditemukan")
                        }
                    }
                    VideoSourceType.DRACINEMA -> {
                        extended.verifiedExtra.buildDraCinemaStreams(episodeId)
                    }
                    VideoSourceType.ANOBOY,
                    VideoSourceType.KURAMANIME,
                    VideoSourceType.KURONIME,
                    VideoSourceType.OPLOVERZ,
                    VideoSourceType.NIMEGAMI,
                    VideoSourceType.NONTONANIMEID,
                    VideoSourceType.ANIMEKU,
                    VideoSourceType.LK21,
                    VideoSourceType.KLIKXXI,
                    VideoSourceType.NONTONDRAMA,
                    VideoSourceType.DRAKORID,
                    VideoSourceType.CUTAD,
                    VideoSourceType.DCPLAY -> {
                        idAnimeExtra.fetchStreams(episodeId, source).ifEmpty {
                            error("Stream ${source.label} tidak ditemukan")
                        }
                    }
                    VideoSourceType.ANIMEINDO,
                    VideoSourceType.ANIMASU,
                    VideoSourceType.LAYARASIA,
                    VideoSourceType.DONGHUAWORLD,
                    VideoSourceType.DRAMABOX,
                    VideoSourceType.WEBDRACIN,
                    VideoSourceType.REELSHORT,
                    VideoSourceType.ANICHIN_CO,
                    VideoSourceType.ANIMEXIN,
                    VideoSourceType.MOVIES_HD,
                    VideoSourceType.ANIWAYS -> {
                        extended.fetchEpisodeServers(episodeId, source).ifEmpty {
                            error("Server stream tidak ditemukan")
                        }
                    }
                }
            }
        }

    /**
     * Resolves a server entry into either a direct .mp4/.m3u8 media stream for native Media3 ExoPlayer
     * (inspired by Cloudstream/Loklok link extractor) or falls back cleanly to the embed URL.
     */
    suspend fun resolvePlayableStream(server: VideoStreamServer): Result<ResolvedPlayableStream> =
        withContext(Dispatchers.IO) {
            runCatching {
                if (server.source == VideoSourceType.KLIKXXI || server.source == VideoSourceType.DRACINEMA) {
                    return@runCatching ResolvedPlayableStream(
                        playUrl = server.url,
                        isDirectMedia = false,
                        embedUrl = server.url
                    )
                }
                if (server.source in setOf(
                        VideoSourceType.ANIMEINDO,
                        VideoSourceType.ANIMASU,
                        VideoSourceType.LAYARASIA,
                        VideoSourceType.DONGHUAWORLD,
                        VideoSourceType.DRAMABOX,
                        VideoSourceType.WEBDRACIN,
                        VideoSourceType.REELSHORT,
                        VideoSourceType.ANICHIN_CO,
                        VideoSourceType.MOVIES_HD,
                        VideoSourceType.ANIWAYS
                    )
                ) {
                    return@runCatching extended.resolvePlayableStream(server)
                }
                val resolvedUrl = if (server.url.isNotBlank()) {
                    server.url
                } else {
                    val sid = server.serverId ?: error("Server ID kosong")
                    val endpoint = if (server.source == VideoSourceType.SAMEHADAKU) {
                        "$BASE/anime/samehadaku/server/$sid"
                    } else {
                        "$BASE/anime/server/$sid"
                    }
                    val json = getJson(endpoint)
                    json.optJSONObject("data")?.optString("url")?.trim()?.takeIf { it.isNotBlank() }
                        ?: error("URL stream server tidak tersedia")
                }

                if (isDirectVideoUrl(resolvedUrl)) {
                    return@runCatching ResolvedPlayableStream(
                        playUrl = resolvedUrl,
                        isDirectMedia = true,
                        embedUrl = resolvedUrl
                    )
                }

                // Extract direct .mp4 / .m3u8 / vkuser stream from player hosts (e.g., ok.ru, desustream, odcdn, vidhide)
                val extractedDirect = runCatching { tryExtractDirectMediaUrl(resolvedUrl) }.getOrNull()
                if (!extractedDirect.isNullOrBlank()) {
                    val refHeader = if (resolvedUrl.contains("ok.ru", ignoreCase = true)) {
                        mapOf("Referer" to "https://ok.ru/")
                    } else {
                        emptyMap()
                    }
                    ResolvedPlayableStream(
                        playUrl = extractedDirect,
                        isDirectMedia = true,
                        embedUrl = resolvedUrl,
                        customHeaders = refHeader
                    )
                } else {
                    ResolvedPlayableStream(
                        playUrl = resolvedUrl,
                        isDirectMedia = false,
                        embedUrl = resolvedUrl
                    )
                }
            }
        }

    private fun tryExtractDirectMediaUrl(embedUrl: String): String? {
        val req = Request.Builder()
            .url(embedUrl)
            .header("User-Agent", UA)
            .header("Referer", embedUrl)
            .build()
        okHttpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return null
            val body = resp.body?.string() ?: return null
            if (embedUrl.contains("ok.ru", ignoreCase = true)) {
                extended.verifiedExtra.extractOkRuStreamFromHtml(body)?.let { return it }
            }
            val normalizedBody = body
                .replace("\\/", "/")
                .replace("\\u0026", "&")
                .replace("&amp;", "&")
            val directMatch = Regex(
                """https?://[^\s"'<>\\]+\.(?:mp4|m3u8)(?:\?[^\s"'<>\\]*)?""",
                RegexOption.IGNORE_CASE
            ).find(normalizedBody)?.value
            return directMatch?.trimEnd('\\')
        }
    }

    private fun isDirectVideoUrl(url: String): Boolean {
        val lower = url.lowercase()
        return lower.contains(".mp4") || lower.contains(".m3u8") || lower.contains(".mkv")
    }

    suspend fun autoDiscoverSubtitles(series: VideoSeries, episode: VideoEpisode): List<SubtitleTrackItem> =
        extended.autoDiscoverSubtitles(series, episode)

    suspend fun fetchAndParseSubtitles(subUrl: String): List<SubtitleCue> =
        withContext(Dispatchers.IO) {
            runCatching {
                val req = Request.Builder().url(subUrl).header("User-Agent", UA).build()
                val text = okHttpClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) "" else resp.body?.string().orEmpty()
                }
                parseVttOrSrt(text)
            }.getOrDefault(emptyList())
        }

    private fun parseVttOrSrt(raw: String): List<SubtitleCue> {
        if (raw.isBlank()) return emptyList()
        val lines = raw.replace("\r\n", "\n").replace("\r", "\n").lines()
        val cues = mutableListOf<SubtitleCue>()
        val timeRegex = Regex("""(?:(\d{1,2}):)?(\d{2}):(\d{2})[.,](\d{3})\s*-->\s*(?:(\d{1,2}):)?(\d{2}):(\d{2})[.,](\d{3})""")
        var idx = 0
        while (idx < lines.size) {
            val m = timeRegex.find(lines[idx])
            if (m != null) {
                val startMs = toMillis(m.groupValues[1], m.groupValues[2], m.groupValues[3], m.groupValues[4])
                val endMs = toMillis(m.groupValues[5], m.groupValues[6], m.groupValues[7], m.groupValues[8])
                idx++
                val textBuf = StringBuilder()
                while (idx < lines.size && lines[idx].isNotBlank()) {
                    val cleaned = lines[idx].replace(Regex("<[^>]+>"), "").trim()
                    if (cleaned.isNotEmpty()) {
                        if (textBuf.isNotEmpty()) textBuf.append('\n')
                        textBuf.append(cleaned)
                    }
                    idx++
                }
                if (textBuf.isNotEmpty()) {
                    cues.add(SubtitleCue(startMs, endMs, textBuf.toString()))
                }
            } else {
                idx++
            }
        }
        return cues
    }

    private fun toMillis(h: String, m: String, s: String, ms: String): Long {
        val hours = h.toLongOrNull() ?: 0L
        val mins = m.toLongOrNull() ?: 0L
        val secs = s.toLongOrNull() ?: 0L
        val millis = ms.toLongOrNull() ?: 0L
        return ((hours * 3600L + mins * 60L + secs) * 1000L) + millis
    }

    private fun parseAnimeList(arr: JSONArray?, source: VideoSourceType): List<VideoSeries> {
        if (arr == null) return emptyList()
        return buildList {
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val id = obj.optString("animeId").trim().ifBlank { obj.optString("slug").trim() }.ifBlank { continue }
                val title = obj.optString("title").trim().ifBlank { continue }
                val poster = obj.optString("poster").trim()
                val epCount = obj.opt("episodes")?.toString()?.takeIf { it != "null" && it.isNotBlank() }
                val epLabel = obj.optString("releaseDay").trim().let { day ->
                    when {
                        epCount != null && day.isNotBlank() -> "Ep $epCount • $day"
                        epCount != null -> "Ep $epCount"
                        else -> day
                    }
                }
                add(
                    VideoSeries(
                        id = id,
                        source = source,
                        title = title,
                        posterUrl = poster,
                        status = obj.optString("status").ifBlank { "Ongoing" },
                        episodeBadge = epLabel,
                        score = obj.optString("score").trim()
                    )
                )
            }
        }.distinctBy { it.id }
    }

    private fun parseDonghuaList(arr: JSONArray?): List<VideoSeries> {
        if (arr == null) return emptyList()
        return buildList {
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val slug = obj.optString("slug").trim().ifBlank { continue }
                val title = obj.optString("title").trim().ifBlank { continue }
                val poster = obj.optString("poster").trim()
                val curEp = obj.optString("current_episode").trim()
                    .ifBlank { obj.optString("status").trim() }
                val isEpSlug = slug.contains("-episode-")
                add(
                    VideoSeries(
                        id = slug,
                        source = VideoSourceType.DONGHUA,
                        title = title,
                        posterUrl = poster,
                        status = obj.optString("status").ifBlank { "Ongoing" },
                        episodeBadge = curEp,
                        directEpisodeSlug = if (isEpSlug) slug else null
                    )
                )
            }
        }.distinctBy { it.id }
    }

    private fun parseAnimeDetail(data: JSONObject, base: VideoSeries): VideoSeriesDetail {
        val title = data.optString("title").trim().ifBlank { base.title }
        val poster = data.optString("poster").trim().ifBlank { base.posterUrl }
        val synObj = data.optJSONObject("synopsis")
        val synText = if (synObj != null) {
            val paras = synObj.optJSONArray("paragraphs") ?: JSONArray()
            buildString {
                for (i in 0 until paras.length()) {
                    val p = paras.optString(i).trim()
                    if (p.isNotBlank()) {
                        if (isNotEmpty()) append("\n\n")
                        append(p)
                    }
                }
            }
        } else {
            data.optString("synopsis").trim()
        }.ifBlank { "Anime Subtitle Indonesia" }

        val genres = buildList {
            val arr = data.optJSONArray("genreList") ?: JSONArray()
            for (i in 0 until arr.length()) {
                val g = arr.optJSONObject(i)?.optString("title")?.trim()
                if (!g.isNullOrBlank()) add(g)
            }
        }

        val epArr = data.optJSONArray("episodeList") ?: JSONArray()
        val episodes = buildList {
            for (i in 0 until epArr.length()) {
                val ep = epArr.optJSONObject(i) ?: continue
                val epId = ep.optString("episodeId").trim().ifBlank { ep.optString("slug").trim() }.ifBlank { continue }
                val epTitle = ep.optString("title").trim().ifBlank { "Episode ${ep.optString("eps")}" }
                val epNum = ep.opt("eps")?.toString()?.takeIf { it != "null" } ?: extractEpNumber(epTitle)
                val date = ep.optString("date").trim()
                add(VideoEpisode(id = epId, title = epTitle, episodeNumber = epNum, date = date))
            }
        }

        return VideoSeriesDetail(
            series = base.copy(
                title = title,
                posterUrl = poster,
                status = data.optString("status").ifBlank { base.status },
                score = data.optString("score").ifBlank { base.score }
            ),
            synopsis = synText,
            studio = data.optString("studios").trim(),
            genres = genres,
            episodes = episodes
        )
    }

    private fun extractEpNumber(text: String): String {
        Regex("(?i)(?:episode|ep\\.?)\\s*([0-9]+(?:\\.[0-9]+)?)").find(text)?.groupValues?.getOrNull(1)?.let { return it }
        return ""
    }

    private fun getJson(url: String): JSONObject {
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", UA)
            .header("Accept", "application/json,text/plain,*/*")
            .build()
        okHttpClient.newCall(request).execute().use { resp ->
            if (!resp.isSuccessful) error("Video HTTP ${resp.code} on $url")
            val body = resp.body?.string() ?: error("Empty response from $url")
            return JSONObject(body)
        }
    }
}
