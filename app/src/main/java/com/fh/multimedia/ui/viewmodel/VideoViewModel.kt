package com.fh.multimedia.ui.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.fh.multimedia.ai.TranslationDomain
import com.fh.multimedia.data.local.AppPreferencesRepository
import com.fh.multimedia.data.model.ResolvedPlayableStream
import com.fh.multimedia.data.model.SubtitleCue
import com.fh.multimedia.data.model.SubtitleTrackItem
import com.fh.multimedia.data.model.VideoEpisode
import com.fh.multimedia.data.model.VideoSeries
import com.fh.multimedia.data.model.VideoSeriesDetail
import com.fh.multimedia.data.model.VideoSourceType
import com.fh.multimedia.data.model.VideoStreamServer
import com.fh.multimedia.data.model.VideoWatchProgressEntry
import com.fh.multimedia.data.model.VideoWatchlistEntry
import com.fh.multimedia.data.remote.TranslateService
import com.fh.multimedia.data.remote.VideoLibrarySource
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap

enum class VideoSpecialFilter {
    ALL,
    LATEST,
    COMPLETED,
    WATCHLIST
}

data class VideoLibraryUiState(
    val isLoading: Boolean = true,
    val isRefreshing: Boolean = false,
    val latestUploads: List<VideoSeries> = emptyList(),
    val completedVideos: List<VideoSeries> = emptyList(),
    val moviesHdList: List<VideoSeries> = emptyList(),
    val moviesTrending: List<VideoSeries> = emptyList(),
    val moviesIndonesia: List<VideoSeries> = emptyList(),
    val moviesNowPlaying: List<VideoSeries> = emptyList(),
    val moviesTopRated: List<VideoSeries> = emptyList(),
    val moviesAction: List<VideoSeries> = emptyList(),
    val moviesSciFi: List<VideoSeries> = emptyList(),
    val moviesHorror: List<VideoSeries> = emptyList(),
    val moviesComedy: List<VideoSeries> = emptyList(),
    val moviesUpcoming: List<VideoSeries> = emptyList(),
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
    val animeIndo: List<VideoSeries> = emptyList(),
    val animasuMovies: List<VideoSeries> = emptyList(),
    val donghuaWorld: List<VideoSeries> = emptyList(),
    val ongoingAnime: List<VideoSeries> = emptyList(),
    val popularAnime: List<VideoSeries> = emptyList(),
    val samehadakuAnime: List<VideoSeries> = emptyList(),
    val movieAnime: List<VideoSeries> = emptyList(),
    val donghuaOngoing: List<VideoSeries> = emptyList(),
    val donghuaList: List<VideoSeries> = emptyList(),

    val watchlist: List<VideoWatchlistEntry> = emptyList(),
    val watchHistory: List<VideoWatchProgressEntry> = emptyList(),
    val unplayableKeys: Set<String> = emptySet(),
    val unplayableToast: String? = null,

    val searchQuery: String = "",
    val specialFilter: VideoSpecialFilter = VideoSpecialFilter.ALL,
    val sourceFilter: VideoSourceType? = null,
    val searchResults: List<VideoSeries> = emptyList(),
    val isSearching: Boolean = false,
    val error: String? = null,

    val selectedSeries: VideoSeries? = null,
    val seriesDetail: VideoSeriesDetail? = null,
    val isLoadingDetail: Boolean = false,
    val detailError: String? = null,

    val activeEpisode: VideoEpisode? = null,
    val initialSeekMs: Long = 0L,
    val servers: List<VideoStreamServer> = emptyList(),
    val activeServer: VideoStreamServer? = null,
    val triedServersCount: Int = 0,
    val triedServerKeys: Set<String> = emptySet(),
    val resolvedStream: ResolvedPlayableStream? = null,
    val forceEmbedWebView: Boolean = false,
    val isLoadingStream: Boolean = false,
    val streamError: String? = null,

    // CC / Subtitle & YouTube-Style AI Auto-Translate State
    val ccEnabled: Boolean = false,
    val ccTargetLang: String = "id", // "orig", "id", "en", "ms", "ja", "ko", "zh-CN"
    val aiAutoTranslateEnabled: Boolean = false,
    val isDiscoveringAiSub: Boolean = false,
    val aiAutoTranslateStatus: String = "",
    val aiSpeechSourceLang: String = "en-US", // "en-US", "ja-JP", "ko-KR", "zh-CN"
    val activeSubTrack: SubtitleTrackItem? = null,
    val discoveredSubTracks: List<SubtitleTrackItem> = emptyList(),
    val rawSubtitleCues: List<SubtitleCue> = emptyList(),
    val translatedSubtitleCues: List<SubtitleCue> = emptyList(),
    val isTranslatingSubs: Boolean = false,
    val liveEmbeddedOriginalText: String = "",
    val liveEmbeddedTranslatedText: String = "",
    val visiblePageCount: Int = 1,
)

class VideoViewModel(
    private val source: VideoLibrarySource,
    private val translateService: TranslateService,
    private val prefsRepository: AppPreferencesRepository
) : ViewModel() {

    private val _state = MutableStateFlow(VideoLibraryUiState())
    val state: StateFlow<VideoLibraryUiState> = _state.asStateFlow()

    private val embeddedCueTranslationCache = ConcurrentHashMap<String, String>()
    private var embeddedTranslateJob: Job? = null
    private var subLoadJob: Job? = null
    private var homeLoadJob: Job? = null
    private var lastSavedProgressMs: Long = -1L
    private var hasInitializedCatalog = false

    init {
        observePersistence()
    }

    /** Lazily loads the Video catalog on first visit to Movies tab or Discover Movies filter. */
    fun ensureLoaded() {
        if (hasInitializedCatalog && _state.value.latestUploads.isNotEmpty()) return
        hasInitializedCatalog = true
        loadHome(forceSpinner = _state.value.latestUploads.isEmpty())
    }

    /** Advances pagination window for Movies/Anime/Donghua sections. */
    fun loadMoreVideos() {
        _state.value = _state.value.copy(visiblePageCount = _state.value.visiblePageCount + 1)
    }

    private fun observePersistence() {
        viewModelScope.launch {
            prefsRepository.videoWatchlistFlow.collect { list ->
                _state.value = _state.value.copy(watchlist = list)
            }
        }
        viewModelScope.launch {
            prefsRepository.videoHistoryFlow.collect { list ->
                _state.value = _state.value.copy(watchHistory = list)
            }
        }
        viewModelScope.launch {
            prefsRepository.unplayableVideosFlow.collect { hidden ->
                _state.value = _state.value.copy(unplayableKeys = hidden)
            }
        }
    }

    fun clearUnplayableToast() {
        _state.value = _state.value.copy(unplayableToast = null)
    }

    fun markSeriesUnplayableAndClose(series: VideoSeries, reason: String? = null) {
        val key = "${series.source}_${series.id}"
        viewModelScope.launch {
            prefsRepository.markVideoUnplayable(key)
            _state.value = _state.value.copy(
                unplayableKeys = _state.value.unplayableKeys + key,
                activeEpisode = null,
                resolvedStream = null,
                activeServer = null,
                servers = emptyList(),
                selectedSeries = null,
                seriesDetail = null,
                unplayableToast = reason ?: "\"${series.title}\" tidak dapat diputar dan disembunyikan dari daftar."
            )
        }
    }

    fun loadHome(forceSpinner: Boolean = false) {
        homeLoadJob?.cancel()
        homeLoadJob = viewModelScope.launch {
            val hasData = _state.value.latestUploads.isNotEmpty()
            _state.value = _state.value.copy(
                isLoading = forceSpinner && !hasData,
                isRefreshing = hasData || !forceSpinner,
                error = null
            )
            source.fetchHomeCatalog()
                .onSuccess { cat ->
                    Log.i(
                        "FhVideo",
                        "Loaded video library: latest=${cat.latestUploads.size}, completed=${cat.completedVideos.size}, dramaAsia=${cat.dramaAsia.size}, animeIndo=${cat.animeIndo.size}, animasu=${cat.animasuMovies.size}, donghuaWorld=${cat.donghuaWorld.size}, ongoing=${cat.ongoingAnime.size}, donghua=${cat.donghuaLatest.size}"
                    )
                    _state.value = _state.value.copy(
                        isLoading = false,
                        isRefreshing = false,
                        latestUploads = cat.latestUploads,
                        completedVideos = cat.completedVideos,
                        moviesHdList = cat.moviesHdList,
                        moviesTrending = cat.moviesTrending,
                        moviesIndonesia = cat.moviesIndonesia,
                        moviesNowPlaying = cat.moviesNowPlaying,
                        moviesTopRated = cat.moviesTopRated,
                        moviesAction = cat.moviesAction,
                        moviesSciFi = cat.moviesSciFi,
                        moviesHorror = cat.moviesHorror,
                        moviesComedy = cat.moviesComedy,
                        moviesUpcoming = cat.moviesUpcoming,
                        aniwaysAiringToday = cat.aniwaysAiringToday,
                        aniwaysTrending = cat.aniwaysTrending,
                        aniwaysTopRanked = cat.aniwaysTopRanked,
                        aniwaysSeasonal = cat.aniwaysSeasonal,
                        dramaAsia = cat.dramaAsia,
                        dramaBoxList = cat.dramaBoxList,
                        webDracinList = cat.webDracinList,
                        dramaShortList = cat.dramaShortList,
                        draCinemaList = cat.draCinemaList,
                        anoboyList = cat.anoboyList,
                        kuramanimeList = cat.kuramanimeList,
                        kuronimeList = cat.kuronimeList,
                        oploverzList = cat.oploverzList,
                        nimegamiList = cat.nimegamiList,
                        nontonAnimeIdList = cat.nontonAnimeIdList,
                        animekuList = cat.animekuList,
                        lk21List = cat.lk21List,
                        klikxxiList = cat.klikxxiList,
                        nontonDramaList = cat.nontonDramaList,
                        drakorIdList = cat.drakorIdList,
                        cutadList = cat.cutadList,
                        dcplayList = cat.dcplayList,
                        reelShortList = cat.reelShortList,
                        anichinCoList = cat.anichinCoList,
                        animeXinList = cat.animeXinList,
                        animeIndo = cat.animeIndo,
                        animasuMovies = cat.animasuMovies,
                        donghuaWorld = cat.donghuaWorld,
                        ongoingAnime = cat.ongoingAnime,
                        popularAnime = cat.popularAnime,
                        samehadakuAnime = cat.samehadakuRecent,
                        movieAnime = cat.movieAnime,
                        donghuaOngoing = cat.donghuaOngoing,
                        donghuaList = cat.donghuaLatest
                    )
                }
                .onFailure { err ->
                    _state.value = _state.value.copy(
                        isLoading = false,
                        isRefreshing = false,
                        error = if (_state.value.latestUploads.isEmpty()) {
                            err.localizedMessage ?: "Gagal memuat Video Library"
                        } else {
                            null
                        }
                    )
                }
        }
    }

    fun setSpecialFilter(filter: VideoSpecialFilter) {
        _state.value = _state.value.copy(specialFilter = filter, sourceFilter = null)
    }

    fun setSourceFilter(filter: VideoSourceType?) {
        _state.value = _state.value.copy(
            sourceFilter = filter,
            specialFilter = VideoSpecialFilter.ALL
        )
        if (_state.value.searchQuery.isNotBlank()) {
            search(_state.value.searchQuery, filter)
        }
    }

    fun onQueryChange(q: String) {
        _state.value = _state.value.copy(searchQuery = q)
        if (q.isBlank()) {
            _state.value = _state.value.copy(searchResults = emptyList(), isSearching = false)
        }
    }

    fun search(query: String = _state.value.searchQuery, filter: VideoSourceType? = _state.value.sourceFilter) {
        val clean = query.trim()
        if (clean.isEmpty()) {
            _state.value = _state.value.copy(searchQuery = "", searchResults = emptyList(), isSearching = false)
            return
        }
        viewModelScope.launch {
            _state.value = _state.value.copy(searchQuery = clean, isSearching = true)
            source.searchVideos(clean, filter)
                .onSuccess { list ->
                    _state.value = _state.value.copy(isSearching = false, searchResults = list)
                }
                .onFailure {
                    _state.value = _state.value.copy(isSearching = false)
                }
        }
    }

    fun toggleWatchlist(series: VideoSeries) {
        viewModelScope.launch {
            prefsRepository.toggleVideoWatchlist(series)
        }
    }

    fun removeHistoryItem(seriesId: String) {
        viewModelScope.launch {
            prefsRepository.removeVideoHistoryItem(seriesId)
        }
    }

    fun openSeries(series: VideoSeries, autoResumeEntry: VideoWatchProgressEntry? = null) {
        viewModelScope.launch {
            _state.value = _state.value.copy(
                selectedSeries = series,
                seriesDetail = null,
                isLoadingDetail = true,
                detailError = null
            )
            source.fetchSeriesDetail(series)
                .onSuccess { detail ->
                    _state.value = _state.value.copy(
                        seriesDetail = detail,
                        isLoadingDetail = false
                    )
                    if (autoResumeEntry != null) {
                        val ep = detail.episodes.firstOrNull { it.id == autoResumeEntry.lastEpisode.id }
                            ?: autoResumeEntry.lastEpisode
                        playEpisode(ep, resumeMs = autoResumeEntry.lastPositionMs)
                    }
                }
                .onFailure { err ->
                    _state.value = _state.value.copy(
                        isLoadingDetail = false,
                        detailError = err.localizedMessage ?: "Gagal memuat detail \"${series.title}\". Periksa koneksi atau DNS."
                    )
                }
        }
    }

    fun closeSeries() {
        _state.value = _state.value.copy(
            selectedSeries = null,
            seriesDetail = null,
            detailError = null
        )
    }

    fun playEpisode(episode: VideoEpisode, resumeMs: Long? = null) {
        val series = _state.value.selectedSeries ?: return
        val historyEntry = _state.value.watchHistory.firstOrNull {
            it.series.id == series.id && it.series.source == series.source
        }
        val seekStart = resumeMs
            ?: if (historyEntry?.lastEpisode?.id == episode.id) historyEntry.lastPositionMs else 0L
        lastSavedProgressMs = -1L

        viewModelScope.launch {
            // Save initial watch history immediately so even WebView streams track watched episodes
            prefsRepository.recordVideoProgress(series, episode, seekStart, 0L)

            _state.value = _state.value.copy(
                activeEpisode = episode,
                initialSeekMs = seekStart,
                servers = emptyList(),
                activeServer = null,
                triedServersCount = 0,
                triedServerKeys = emptySet(),
                resolvedStream = null,
                forceEmbedWebView = false,
                isLoadingStream = true,
                streamError = null,
                activeSubTrack = null,
                discoveredSubTracks = emptyList(),
                isDiscoveringAiSub = false,
                aiAutoTranslateStatus = "",
                rawSubtitleCues = emptyList(),
                translatedSubtitleCues = emptyList(),
                liveEmbeddedOriginalText = "",
                liveEmbeddedTranslatedText = ""
            )
            var streamListResult = source.fetchEpisodeStreams(series.source, episode.id)
            if (streamListResult.isFailure || streamListResult.getOrNull().isNullOrEmpty()) {
                kotlinx.coroutines.delay(450L)
                streamListResult = source.fetchEpisodeStreams(series.source, episode.id)
            }
            streamListResult
                .onSuccess { list ->
                    if (list.isEmpty()) {
                        _state.value = _state.value.copy(
                            isLoadingStream = false,
                            streamError = "Belum ada server stream aktif untuk episode ini. Ketuk Coba Ulang atau ganti episode."
                        )
                    } else {
                        val preferred = list.firstOrNull { it.url.isNotBlank() } ?: list.first()
                        _state.value = _state.value.copy(servers = list)
                        selectServerWithAutoFallback(preferred, list)
                    }
                }
                .onFailure { err ->
                    _state.value = _state.value.copy(
                        isLoadingStream = false,
                        streamError = err.localizedMessage ?: "Gagal mengambil daftar server stream. Periksa koneksi atau DNS."
                    )
                }
        }
    }

    private fun serverKey(server: VideoStreamServer): String =
        "${server.name}|${server.url}|${server.serverId.orEmpty()}"

    private fun selectServerWithAutoFallback(initialServer: VideoStreamServer, allServers: List<VideoStreamServer>) {
        viewModelScope.launch {
            _state.value = _state.value.copy(
                activeServer = initialServer,
                forceEmbedWebView = false,
                isLoadingStream = true,
                streamError = null,
                activeSubTrack = null,
                discoveredSubTracks = emptyList(),
                isDiscoveringAiSub = false,
                aiAutoTranslateStatus = "",
                rawSubtitleCues = emptyList(),
                translatedSubtitleCues = emptyList(),
                liveEmbeddedOriginalText = "",
                liveEmbeddedTranslatedText = ""
            )
            val ordered = (listOf(initialServer) + allServers.filter { it != initialServer })
            val tried = _state.value.triedServerKeys.toMutableSet()
            for (srv in ordered) {
                tried.add(serverKey(srv))
                var stream = source.resolvePlayableStream(srv).getOrNull()
                if (stream == null || stream.playUrl.isBlank()) {
                    // Automatic short retry absorbs transient DNS / connection hiccups
                    // so users don't have to back out and re-open the episode.
                    kotlinx.coroutines.delay(450L)
                    stream = source.resolvePlayableStream(srv).getOrNull()
                }
                if (stream != null && stream.playUrl.isNotBlank()) {
                    _state.value = _state.value.copy(
                        activeServer = srv,
                        triedServerKeys = tried,
                        triedServersCount = tried.size,
                        resolvedStream = stream,
                        isLoadingStream = false
                    )
                    com.fh.multimedia.FloatingPopupState.currentTitle = _state.value.selectedSeries?.title ?: "Video Player"
                    com.fh.multimedia.FloatingPopupState.currentSubtitle = _state.value.activeEpisode?.title ?: srv.name
                    com.fh.multimedia.FloatingPopupState.activeEmbedUrl = stream.embedUrl
                    val initialTrack = stream.subtitles.firstOrNull { it.lang.take(2).equals("id", true) }
                        ?: stream.subtitles.firstOrNull()
                    if (initialTrack != null) {
                        selectSubtitleTrack(initialTrack)
                    } else if (_state.value.aiAutoTranslateEnabled) {
                        triggerAiSubtitleDiscovery()
                    }
                    return@launch
                }
            }
            _state.value = _state.value.copy(
                triedServerKeys = tried,
                triedServersCount = tried.size,
                isLoadingStream = false,
                streamError = "Semua server stream belum merespons. Ketuk Coba Ulang, ganti server, atau cek DNS di Settings."
            )
        }
    }

    fun selectServer(server: VideoStreamServer, resetTriedHistory: Boolean = false) {
        viewModelScope.launch {
            val nextTried = if (resetTriedHistory) {
                setOf(serverKey(server))
            } else {
                _state.value.triedServerKeys + serverKey(server)
            }
            _state.value = _state.value.copy(
                activeServer = server,
                triedServerKeys = nextTried,
                triedServersCount = nextTried.size,
                forceEmbedWebView = false,
                isLoadingStream = true,
                streamError = null,
                activeSubTrack = null,
                discoveredSubTracks = emptyList(),
                isDiscoveringAiSub = false,
                aiAutoTranslateStatus = "",
                rawSubtitleCues = emptyList(),
                translatedSubtitleCues = emptyList(),
                liveEmbeddedOriginalText = "",
                liveEmbeddedTranslatedText = ""
            )
            source.resolvePlayableStream(server)
                .onSuccess { stream ->
                    _state.value = _state.value.copy(
                        resolvedStream = stream,
                        isLoadingStream = false
                    )
                    com.fh.multimedia.FloatingPopupState.currentTitle = _state.value.selectedSeries?.title ?: "Video Player"
                    com.fh.multimedia.FloatingPopupState.currentSubtitle = _state.value.activeEpisode?.title ?: server.name
                    com.fh.multimedia.FloatingPopupState.activeEmbedUrl = stream.embedUrl
                    val firstSub = stream.subtitles.firstOrNull { it.lang.take(2).equals("id", true) }
                        ?: stream.subtitles.firstOrNull()
                    if (firstSub != null) {
                        selectSubtitleTrack(firstSub)
                    } else if (_state.value.aiAutoTranslateEnabled) {
                        triggerAiSubtitleDiscovery()
                    }
                }
                .onFailure {
                    if (!switchToNextWorkingServer()) {
                        _state.value = _state.value.copy(
                            isLoadingStream = false,
                            streamError = "Server \"${server.name}\" tidak merespons. Silakan pilih server lain, ubah ke Web Player, atau buka di Browser."
                        )
                    }
                }
        }
    }

    /**
     * Automatically switches to the next untested server when the current player/source fails.
     * Returns true if another candidate server was found and started, false if exhausted.
     */
    fun switchToNextWorkingServer(): Boolean {
        val list = _state.value.servers
        if (list.isEmpty()) return false
        val tried = _state.value.triedServerKeys.toMutableSet()
        _state.value.activeServer?.let { tried.add(serverKey(it)) }

        val nextServer = list.firstOrNull { serverKey(it) !in tried }
        if (nextServer == null) {
            _state.value = _state.value.copy(
                triedServerKeys = tried,
                triedServersCount = tried.size,
                isLoadingStream = false,
                streamError = "Semua ${list.size} server gagal memuat. Coba server lain manual, ganti DNS (Cloudflare/AdGuard) di Settings, atau Buka di Browser."
            )
            return false
        }
        Log.w("FhVideo", "Auto-switching failed server '${_state.value.activeServer?.name}' -> '${nextServer.name}'")
        selectServer(nextServer)
        return true
    }

    fun selectSubtitleTrack(track: SubtitleTrackItem) {
        subLoadJob?.cancel()
        subLoadJob = viewModelScope.launch {
            _state.value = _state.value.copy(activeSubTrack = track, isTranslatingSubs = true)
            val cues = source.fetchAndParseSubtitles(track.url)
            _state.value = _state.value.copy(rawSubtitleCues = cues)
            applySubtitleTranslation(cues, _state.value.ccTargetLang)
        }
    }

    fun setCcEnabled(enabled: Boolean) {
        _state.value = _state.value.copy(
            ccEnabled = enabled,
            aiAutoTranslateEnabled = if (!enabled) false else _state.value.aiAutoTranslateEnabled
        )
    }

    /**
     * YouTube-style AI Auto-Translate toggle for videos (works with or without built-in CC):
     * 1. Translates existing stream subtitles to target language (ID).
     * 2. When CC is missing, auto-discovers cloud subtitles (Wyzie/OpenSubtitles) and translates cues.
     * 3. Enables live caption capture (WebView tracks/DOM + On-device Speech-to-Translate fallback).
     */
    fun toggleAiAutoTranslate() {
        val enable = !_state.value.aiAutoTranslateEnabled
        if (!enable) {
            _state.value = _state.value.copy(
                aiAutoTranslateEnabled = false,
                isDiscoveringAiSub = false,
                aiAutoTranslateStatus = "",
                liveEmbeddedOriginalText = "",
                liveEmbeddedTranslatedText = ""
            )
            return
        }

        val targetLang = if (_state.value.ccTargetLang == "orig") "id" else _state.value.ccTargetLang
        _state.value = _state.value.copy(
            aiAutoTranslateEnabled = true,
            ccEnabled = true,
            ccTargetLang = targetLang
        )

        val rawCues = _state.value.rawSubtitleCues
        if (rawCues.isNotEmpty()) {
            _state.value = _state.value.copy(aiAutoTranslateStatus = "AI Translate CC -> ${targetLang.uppercase()}")
            subLoadJob?.cancel()
            subLoadJob = viewModelScope.launch {
                applySubtitleTranslation(rawCues, targetLang)
            }
        } else {
            val streamSubs = _state.value.resolvedStream?.subtitles.orEmpty()
            if (streamSubs.isNotEmpty()) {
                selectSubtitleTrack(streamSubs.first())
            } else {
                triggerAiSubtitleDiscovery()
            }
        }
    }

    fun setAiSpeechSourceLang(langTag: String) {
        _state.value = _state.value.copy(aiSpeechSourceLang = langTag)
    }

    private fun triggerAiSubtitleDiscovery() {
        val series = _state.value.selectedSeries ?: return
        val episode = _state.value.activeEpisode ?: return
        subLoadJob?.cancel()
        subLoadJob = viewModelScope.launch {
            _state.value = _state.value.copy(
                isDiscoveringAiSub = true,
                aiAutoTranslateStatus = "Mencari subtitle AI..."
            )
            val discovered = runCatching { source.autoDiscoverSubtitles(series, episode) }
                .getOrDefault(emptyList())
            _state.value = _state.value.copy(
                discoveredSubTracks = discovered,
                isDiscoveringAiSub = false
            )
            val picked = discovered.firstOrNull { !it.lang.take(2).equals(_state.value.ccTargetLang, true) }
                ?: discovered.firstOrNull()
            if (picked != null) {
                _state.value = _state.value.copy(
                    activeSubTrack = picked,
                    aiAutoTranslateStatus = "${picked.label} -> ${_state.value.ccTargetLang.uppercase()}"
                )
                val cues = source.fetchAndParseSubtitles(picked.url)
                _state.value = _state.value.copy(rawSubtitleCues = cues)
                if (cues.isNotEmpty()) {
                    applySubtitleTranslation(cues, _state.value.ccTargetLang)
                } else {
                    _state.value = _state.value.copy(
                        aiAutoTranslateStatus = "Live AI Speech (${_state.value.aiSpeechSourceLang.take(2).uppercase()} -> ${_state.value.ccTargetLang.uppercase()})"
                    )
                }
            } else {
                _state.value = _state.value.copy(
                    aiAutoTranslateStatus = "Live AI Speech (${_state.value.aiSpeechSourceLang.take(2).uppercase()} -> ${_state.value.ccTargetLang.uppercase()})"
                )
            }
        }
    }

    fun setCcTargetLang(langCode: String) {
        _state.value = _state.value.copy(ccTargetLang = langCode, ccEnabled = true)
        val rawCues = _state.value.rawSubtitleCues
        if (rawCues.isNotEmpty()) {
            subLoadJob?.cancel()
            subLoadJob = viewModelScope.launch {
                applySubtitleTranslation(rawCues, langCode)
            }
        }
        val curEmb = _state.value.liveEmbeddedOriginalText
        if (curEmb.isNotBlank()) {
            onEmbeddedCueTextChanged(curEmb)
        }
    }

    private suspend fun applySubtitleTranslation(rawCues: List<SubtitleCue>, targetLang: String) {
        if (targetLang == "orig") {
            _state.value = _state.value.copy(
                translatedSubtitleCues = rawCues,
                isTranslatingSubs = false
            )
            return
        }
        _state.value = _state.value.copy(isTranslatingSubs = true)
        val uniqueLines = rawCues.map { it.originalText }.distinct()
        val translatedMap = if (uniqueLines.isNotEmpty()) {
            runCatching {
                translateService.translateBatch(
                    texts = uniqueLines,
                    targetLang = targetLang,
                    sourceLangHint = _state.value.activeSubTrack?.lang,
                    domain = TranslationDomain.VIDEO_SUBTITLE
                )
            }.getOrDefault(emptyMap())
        } else {
            emptyMap()
        }
        val mapped = rawCues.map { cue ->
            cue.copy(translatedText = translatedMap[cue.originalText] ?: cue.originalText)
        }
        _state.value = _state.value.copy(
            translatedSubtitleCues = mapped,
            isTranslatingSubs = false
        )
    }

    fun onEmbeddedCueTextChanged(rawText: String) {
        val clean = rawText.trim()
        if (clean.isBlank()) {
            _state.value = _state.value.copy(liveEmbeddedOriginalText = "", liveEmbeddedTranslatedText = "")
            return
        }
        val st = _state.value
        val targetLang = st.ccTargetLang
        if ((!st.ccEnabled && !st.aiAutoTranslateEnabled) || (targetLang == "orig" && !st.aiAutoTranslateEnabled)) {
            _state.value = st.copy(
                liveEmbeddedOriginalText = clean,
                liveEmbeddedTranslatedText = clean
            )
            return
        }
        val effectiveTarget = if (targetLang == "orig") "id" else targetLang
        val cacheKey = "$effectiveTarget:$clean"
        embeddedCueTranslationCache[cacheKey]?.let { cached ->
            _state.value = _state.value.copy(
                liveEmbeddedOriginalText = clean,
                liveEmbeddedTranslatedText = cached
            )
            return
        }
        _state.value = _state.value.copy(
            liveEmbeddedOriginalText = clean,
            liveEmbeddedTranslatedText = clean
        )
        embeddedTranslateJob?.cancel()
        embeddedTranslateJob = viewModelScope.launch {
            val translated = runCatching {
                translateService.translate(
                    text = clean,
                    targetLang = effectiveTarget,
                    sourceLangHint = st.aiSpeechSourceLang.take(2),
                    domain = TranslationDomain.VIDEO_SUBTITLE
                )
            }.getOrDefault(clean)
            embeddedCueTranslationCache[cacheKey] = translated
            if (_state.value.liveEmbeddedOriginalText == clean) {
                _state.value = _state.value.copy(liveEmbeddedTranslatedText = translated)
            }
        }
    }

    fun saveWatchProgress(positionMs: Long, durationMs: Long, force: Boolean = false) {
        val series = _state.value.selectedSeries ?: return
        val ep = _state.value.activeEpisode ?: return
        if (!force && lastSavedProgressMs >= 0L && kotlin.math.abs(positionMs - lastSavedProgressMs) < 4000L) {
            return
        }
        lastSavedProgressMs = positionMs
        viewModelScope.launch {
            prefsRepository.recordVideoProgress(series, ep, positionMs, durationMs)
        }
    }

    fun toggleEmbedFallback() {
        _state.value = _state.value.copy(forceEmbedWebView = !_state.value.forceEmbedWebView)
    }

    fun playAdjacentEpisode(deltaFromOlderToNewer: Int) {
        val eps = _state.value.seriesDetail?.episodes ?: return
        val cur = _state.value.activeEpisode ?: return
        val idx = eps.indexOfFirst { it.id == cur.id }
        if (idx < 0) return
        val firstNum = Regex("""\d+""").find(eps.first().episodeNumber.ifBlank { eps.first().title })?.value?.toIntOrNull()
        val lastNum = Regex("""\d+""").find(eps.last().episodeNumber.ifBlank { eps.last().title })?.value?.toIntOrNull()
        val isAscending = when {
            firstNum != null && lastNum != null && firstNum != lastNum -> firstNum < lastNum
            else -> _state.value.selectedSeries?.source in setOf(
                VideoSourceType.DRAMABOX,
                VideoSourceType.WEBDRACIN,
        VideoSourceType.DRAMASHORT,
                VideoSourceType.REELSHORT
            )
        }
        val targetIdx = if (isAscending) idx + deltaFromOlderToNewer else idx - deltaFromOlderToNewer
        val target = eps.getOrNull(targetIdx) ?: return
        playEpisode(target)
    }

    fun closePlayer() {
        subLoadJob?.cancel()
        embeddedTranslateJob?.cancel()
        _state.value = _state.value.copy(
            activeEpisode = null,
            resolvedStream = null,
            activeServer = null,
            servers = emptyList(),
            forceEmbedWebView = false,
            aiAutoTranslateEnabled = false,
            isDiscoveringAiSub = false,
            aiAutoTranslateStatus = "",
            discoveredSubTracks = emptyList(),
            streamError = null,
            rawSubtitleCues = emptyList(),
            translatedSubtitleCues = emptyList(),
            liveEmbeddedOriginalText = "",
            liveEmbeddedTranslatedText = ""
        )
    }

    class Factory(
        private val source: VideoLibrarySource,
        private val translateService: TranslateService,
        private val prefsRepository: AppPreferencesRepository
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return VideoViewModel(source, translateService, prefsRepository) as T
        }
    }
}
