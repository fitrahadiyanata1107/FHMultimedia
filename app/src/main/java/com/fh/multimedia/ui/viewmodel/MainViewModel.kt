package com.fh.multimedia.ui.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.fh.multimedia.data.local.AppPreferencesRepository
import com.fh.multimedia.data.model.AppThemeMode
import com.fh.multimedia.data.model.BookmarkEntry
import com.fh.multimedia.data.model.Comic
import com.fh.multimedia.data.model.FavoriteEntry
import com.fh.multimedia.data.model.ForumActivityItem
import com.fh.multimedia.data.model.OcrScript
import com.fh.multimedia.data.model.ReaderMode
import com.fh.multimedia.data.model.ReadingHistoryEntry
import com.fh.multimedia.data.model.SearchFilters
import com.fh.multimedia.data.model.SourceFilter
import com.fh.multimedia.data.model.UserPreferences
import com.fh.multimedia.data.repository.ComicRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

/**
 * UI state for Discover and Comic Catalog tabs with pagination support.
 */
data class HomeUiState(
    val isLoading: Boolean = true,
    val selectedSource: SourceFilter = SourceFilter.ALL,
    val topComics: List<Comic> = emptyList(),
    val popularComics: List<Comic> = emptyList(),
    val latestComics: List<Comic> = emptyList(),
    val randomDiscover: List<Comic> = emptyList(),
    val komikuPopular: List<Comic> = emptyList(),
    val komikuHot: List<Comic> = emptyList(),
    val komikuManhwa: List<Comic> = emptyList(),
    val komikuManhua: List<Comic> = emptyList(),
    val komikuLatest: List<Comic> = emptyList(),
    val bacakomikLatest: List<Comic> = emptyList(),
    val komikindoLatest: List<Comic> = emptyList(),
    val shinigamiLatest: List<Comic> = emptyList(),
    val weebCentralLatest: List<Comic> = emptyList(),
    val mangaPillLatest: List<Comic> = emptyList(),
    val kaizenPopular: List<Comic> = emptyList(),
    val kaizenAction: List<Comic> = emptyList(),
    val kaizenRomance: List<Comic> = emptyList(),
    val anilistTrending: List<Comic> = emptyList(),
    val jikanTop: List<Comic> = emptyList(),
    val kitsuTrending: List<Comic> = emptyList(),
    val forumActivity: List<ForumActivityItem> = emptyList(),
    val error: String? = null,
    val isLoadingMore: Boolean = false,
    val canLoadMore: Boolean = true
)

/**
 * UI state for cross-source search with pagination.
 */
data class SearchUiState(
    val filters: SearchFilters = SearchFilters(),
    val results: List<Comic> = emptyList(),
    val isLoading: Boolean = false,
    val isLoadingMore: Boolean = false,
    val error: String? = null,
    val isGridMode: Boolean = true,
    val canLoadMore: Boolean = true
)

/**
 * Main ViewModel coordinating Discover, Komik catalog, Search, Preferences, and Library state.
 *
 * Uses bounded concurrency and staged pagination so app startup remains lightweight and responsive.
 */
class MainViewModel(
    private val repository: ComicRepository,
    private val prefsRepo: AppPreferencesRepository
) : ViewModel() {

    val preferences: StateFlow<UserPreferences> = prefsRepo.preferencesFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, UserPreferences())

    val history: StateFlow<List<ReadingHistoryEntry>> = prefsRepo.historyFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val bookmarks: StateFlow<List<BookmarkEntry>> = prefsRepo.bookmarksFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val favorites: StateFlow<List<FavoriteEntry>> = prefsRepo.favoritesFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val searchHistory: StateFlow<List<String>> = prefsRepo.searchHistoryFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private val _homeState = MutableStateFlow(HomeUiState())
    val homeState: StateFlow<HomeUiState> = _homeState.asStateFlow()

    private val _searchState = MutableStateFlow(SearchUiState())
    val searchState: StateFlow<SearchUiState> = _searchState.asStateFlow()

    private val networkGate = Semaphore(3)
    private var latestOffset = 0
    private var komikuLatestPage = 1
    private var aniListPage = 1
    private var jikanPage = 1
    private var kitsuOffset = 0
    private var searchOffset = 0
    private var extendedCatalogLoaded = false
    private var searchInitialized = false

    init {
        loadHomeLight()
    }

    /**
     * Loads only Page 1 of the fast core Discover feed on startup to minimize RAM and network load.
     */
    fun loadHomeLight() {
        viewModelScope.launch {
            _homeState.value = _homeState.value.copy(isLoading = true, error = null, canLoadMore = true)
            latestOffset = 0
            komikuLatestPage = 1
            aniListPage = 1
            jikanPage = 1
            kitsuOffset = 0

            val komikuJob = launch {
                networkGate.withPermit {
                    repository.fetchKomikuLatest(1).onSuccess { list ->
                        _homeState.value = _homeState.value.copy(komikuLatest = list)
                    }
                }
            }
            val popularJob = launch {
                networkGate.withPermit {
                    repository.fetchPopularComics(limit = 12).onSuccess { list ->
                        _homeState.value = _homeState.value.copy(popularComics = list)
                    }
                }
            }
            val latestRes = networkGate.withPermit {
                repository.fetchLatestComics(limit = 16, offset = 0)
            }
            latestRes.onSuccess { list ->
                latestOffset = list.size
                _homeState.value = _homeState.value.copy(
                    isLoading = false,
                    latestComics = list,
                    canLoadMore = list.isNotEmpty()
                )
            }.onFailure { err ->
                Log.w("FhNet", "Discover initial load error: ${err.message}")
                _homeState.value = _homeState.value.copy(
                    isLoading = false,
                    error = if (_homeState.value.komikuLatest.isEmpty()) {
                        err.localizedMessage ?: "Gagal memuat katalog komik"
                    } else {
                        null
                    }
                )
            }
            komikuJob.join()
            popularJob.join()
        }
    }

    /**
     * Loads remaining comic catalog sources lazily when the user opens the Komik tab.
     */
    fun ensureComicCatalogLoaded() {
        if (extendedCatalogLoaded) return
        extendedCatalogLoaded = true
        viewModelScope.launch {
            launch { networkGate.withPermit { repository.fetchTopComics().onSuccess { list -> _homeState.value = _homeState.value.copy(topComics = list) } } }
            launch { networkGate.withPermit { repository.fetchKomikuPopular(1).onSuccess { list -> _homeState.value = _homeState.value.copy(komikuPopular = list) } } }
            launch { networkGate.withPermit { repository.fetchKomikuHot(1).onSuccess { list -> _homeState.value = _homeState.value.copy(komikuHot = list) } } }
            launch { networkGate.withPermit { repository.fetchBacaKomikLatest().onSuccess { list -> _homeState.value = _homeState.value.copy(bacakomikLatest = list) } } }
            launch { networkGate.withPermit { repository.fetchKomikIndoLatest().onSuccess { list -> _homeState.value = _homeState.value.copy(komikindoLatest = list) } } }
            launch { networkGate.withPermit { repository.fetchShinigamiLatest(1).onSuccess { list -> _homeState.value = _homeState.value.copy(shinigamiLatest = list) } } }
            launch { networkGate.withPermit { repository.fetchWeebCentralLatest().onSuccess { list -> _homeState.value = _homeState.value.copy(weebCentralLatest = list) } } }
            launch { networkGate.withPermit { repository.fetchMangaPillLatest().onSuccess { list -> _homeState.value = _homeState.value.copy(mangaPillLatest = list) } } }
            launch { networkGate.withPermit { repository.fetchKaizenPopular().onSuccess { list -> _homeState.value = _homeState.value.copy(kaizenPopular = list) } } }
            launch { networkGate.withPermit { repository.fetchAniListTrending(1).onSuccess { list -> _homeState.value = _homeState.value.copy(anilistTrending = list) } } }
            launch { networkGate.withPermit { repository.fetchJikanTop(1).onSuccess { list -> _homeState.value = _homeState.value.copy(jikanTop = list) } } }
            launch { networkGate.withPermit { repository.fetchKitsuTrending(0).onSuccess { list -> _homeState.value = _homeState.value.copy(kitsuTrending = list) } } }
        }
    }

    /** Full refresh invoked explicitly by user retry/refresh button. */
    fun loadHome() {
        extendedCatalogLoaded = false
        loadHomeLight()
        ensureComicCatalogLoaded()
    }

    /** Selects a comic source filter and lazily fetches its initial page if empty. */
    fun selectHomeSource(source: SourceFilter) {
        _homeState.value = _homeState.value.copy(selectedSource = source, canLoadMore = true)
        viewModelScope.launch {
            networkGate.withPermit {
                when (source) {
                    SourceFilter.KOMIKU -> if (_homeState.value.komikuLatest.isEmpty()) {
                        repository.fetchKomikuLatest(1).onSuccess { list -> _homeState.value = _homeState.value.copy(komikuLatest = list) }
                    }
                    SourceFilter.BACAKOMIK -> if (_homeState.value.bacakomikLatest.isEmpty()) {
                        repository.fetchBacaKomikLatest().onSuccess { list -> _homeState.value = _homeState.value.copy(bacakomikLatest = list) }
                    }
                    SourceFilter.KOMIKINDO -> if (_homeState.value.komikindoLatest.isEmpty()) {
                        repository.fetchKomikIndoLatest().onSuccess { list -> _homeState.value = _homeState.value.copy(komikindoLatest = list) }
                    }
                    SourceFilter.SHINIGAMI -> if (_homeState.value.shinigamiLatest.isEmpty()) {
                        repository.fetchShinigamiLatest(1).onSuccess { list -> _homeState.value = _homeState.value.copy(shinigamiLatest = list) }
                    }
                    SourceFilter.WEEBCENTRAL -> if (_homeState.value.weebCentralLatest.isEmpty()) {
                        repository.fetchWeebCentralLatest().onSuccess { list -> _homeState.value = _homeState.value.copy(weebCentralLatest = list) }
                    }
                    SourceFilter.MANGAPILL -> if (_homeState.value.mangaPillLatest.isEmpty()) {
                        repository.fetchMangaPillLatest().onSuccess { list -> _homeState.value = _homeState.value.copy(mangaPillLatest = list) }
                    }
                    SourceFilter.KAIZEN -> if (_homeState.value.kaizenPopular.isEmpty()) {
                        repository.fetchKaizenPopular().onSuccess { list -> _homeState.value = _homeState.value.copy(kaizenPopular = list) }
                    }
                    SourceFilter.ANILIST -> if (_homeState.value.anilistTrending.isEmpty()) {
                        repository.fetchAniListTrending(1).onSuccess { list -> _homeState.value = _homeState.value.copy(anilistTrending = list) }
                    }
                    SourceFilter.JIKAN -> if (_homeState.value.jikanTop.isEmpty()) {
                        repository.fetchJikanTop(1).onSuccess { list -> _homeState.value = _homeState.value.copy(jikanTop = list) }
                    }
                    SourceFilter.KITSU -> if (_homeState.value.kitsuTrending.isEmpty()) {
                        repository.fetchKitsuTrending(0).onSuccess { list -> _homeState.value = _homeState.value.copy(kitsuTrending = list) }
                    }
                    else -> Unit
                }
            }
        }
    }

    /** Loads the next page for the active Discover / Comic source feed. */
    fun loadMoreLatest() {
        val state = _homeState.value
        if (state.isLoadingMore || state.isLoading || !state.canLoadMore) return
        viewModelScope.launch {
            _homeState.value = state.copy(isLoadingMore = true)
            when (state.selectedSource) {
                SourceFilter.KOMIKU -> {
                    val nextPage = komikuLatestPage + 1
                    repository.fetchKomikuLatest(nextPage)
                        .onSuccess { list ->
                            komikuLatestPage = nextPage
                            val combined = (_homeState.value.komikuLatest + list).distinctBy { it.id }
                            _homeState.value = _homeState.value.copy(
                                komikuLatest = combined,
                                isLoadingMore = false,
                                canLoadMore = list.isNotEmpty()
                            )
                        }
                        .onFailure { _homeState.value = _homeState.value.copy(isLoadingMore = false) }
                }
                SourceFilter.ANILIST -> {
                    val nextPage = aniListPage + 1
                    repository.fetchAniListTrending(nextPage)
                        .onSuccess { list ->
                            aniListPage = nextPage
                            val combined = (_homeState.value.anilistTrending + list).distinctBy { it.id }
                            _homeState.value = _homeState.value.copy(
                                anilistTrending = combined,
                                isLoadingMore = false,
                                canLoadMore = list.isNotEmpty()
                            )
                        }
                        .onFailure { _homeState.value = _homeState.value.copy(isLoadingMore = false) }
                }
                SourceFilter.JIKAN -> {
                    val nextPage = jikanPage + 1
                    repository.fetchJikanTop(nextPage)
                        .onSuccess { list ->
                            jikanPage = nextPage
                            val combined = (_homeState.value.jikanTop + list).distinctBy { it.id }
                            _homeState.value = _homeState.value.copy(
                                jikanTop = combined,
                                isLoadingMore = false,
                                canLoadMore = list.isNotEmpty()
                            )
                        }
                        .onFailure { _homeState.value = _homeState.value.copy(isLoadingMore = false) }
                }
                SourceFilter.KITSU -> {
                    val nextOffset = kitsuOffset + 20
                    repository.fetchKitsuTrending(nextOffset)
                        .onSuccess { list ->
                            kitsuOffset = nextOffset
                            val combined = (_homeState.value.kitsuTrending + list).distinctBy { it.id }
                            _homeState.value = _homeState.value.copy(
                                kitsuTrending = combined,
                                isLoadingMore = false,
                                canLoadMore = list.isNotEmpty()
                            )
                        }
                        .onFailure { _homeState.value = _homeState.value.copy(isLoadingMore = false) }
                }
                else -> {
                    val komikuNext = komikuLatestPage + 1
                    if (state.selectedSource == SourceFilter.ALL) {
                        repository.fetchKomikuLatest(komikuNext).onSuccess { list ->
                            komikuLatestPage = komikuNext
                            val combinedKom = (_homeState.value.komikuLatest + list).distinctBy { it.id }
                            _homeState.value = _homeState.value.copy(komikuLatest = combinedKom)
                        }
                    }
                    repository.fetchLatestComics(limit = 18, offset = latestOffset)
                        .onSuccess { list ->
                            latestOffset += list.size
                            val combined = (_homeState.value.latestComics + list).distinctBy { it.id }
                            _homeState.value = _homeState.value.copy(
                                latestComics = combined,
                                isLoadingMore = false,
                                canLoadMore = list.isNotEmpty()
                            )
                        }
                        .onFailure {
                            _homeState.value = _homeState.value.copy(isLoadingMore = false)
                        }
                }
            }
        }
    }

    /** Lazily seeds Search tab initial popular results only when user navigates to Search. */
    fun ensureSearchReady() {
        if (searchInitialized) return
        searchInitialized = true
        executeSearch(SearchFilters(sortBy = "followedCount"))
    }

    fun updateSearchQuery(query: String) {
        _searchState.value = _searchState.value.copy(
            filters = _searchState.value.filters.copy(query = query)
        )
    }

    fun executeSearch(customFilters: SearchFilters? = null) {
        searchInitialized = true
        val activeFilters = customFilters ?: _searchState.value.filters
        viewModelScope.launch {
            if (activeFilters.query.isNotBlank()) {
                prefsRepo.addSearchQuery(activeFilters.query)
            }
            searchOffset = 0
            _searchState.value = _searchState.value.copy(
                filters = activeFilters,
                isLoading = true,
                error = null,
                canLoadMore = true
            )
            repository.searchComics(activeFilters, offset = 0, limit = 20)
                .onSuccess { list ->
                    searchOffset = list.size
                    _searchState.value = _searchState.value.copy(
                        results = prioritizeIndonesianFirst(list),
                        isLoading = false,
                        canLoadMore = list.size >= 16,
                        error = if (list.isEmpty()) "Tidak ada komik yang cocok dengan filter." else null
                    )
                }
                .onFailure { err ->
                    _searchState.value = _searchState.value.copy(
                        isLoading = false,
                        error = err.localizedMessage ?: "Pencarian gagal"
                    )
                }
        }
    }

    fun loadMoreSearch() {
        val st = _searchState.value
        if (st.isLoadingMore || st.isLoading || !st.canLoadMore) return
        viewModelScope.launch {
            _searchState.value = st.copy(isLoadingMore = true)
            repository.searchComics(st.filters, offset = searchOffset, limit = 20)
                .onSuccess { list ->
                    searchOffset += list.size
                    val merged = prioritizeIndonesianFirst((_searchState.value.results + list).distinctBy { it.id })
                    _searchState.value = _searchState.value.copy(
                        results = merged,
                        isLoadingMore = false,
                        canLoadMore = list.size >= 16
                    )
                }
                .onFailure {
                    _searchState.value = _searchState.value.copy(isLoadingMore = false)
                }
        }
    }

    private fun prioritizeIndonesianFirst(items: List<Comic>): List<Comic> =
        items.sortedBy { comic ->
            val lang = comic.originalLanguage.lowercase()
            val hasId = lang == "id" ||
                comic.availableTranslatedLanguages.any { it.equals("id", ignoreCase = true) } ||
                comic.source?.name in setOf("KOMIKU", "BACAKOMIK", "KOMIKINDO")
            val hasEn = lang == "en" ||
                comic.availableTranslatedLanguages.any { it.equals("en", ignoreCase = true) }
            when {
                hasId -> 0
                hasEn -> 1
                else -> 2
            }
        }

    fun toggleSearchViewMode() {
        _searchState.value = _searchState.value.copy(isGridMode = !_searchState.value.isGridMode)
    }

    fun clearSearchFilters() {
        val cleared = SearchFilters(query = _searchState.value.filters.query)
        executeSearch(cleared)
    }

    fun toggleTheme() {
        viewModelScope.launch {
            prefsRepo.updatePreferences { prefs ->
                val next = if (prefs.themeMode == AppThemeMode.DARK) AppThemeMode.LIGHT else AppThemeMode.DARK
                prefs.copy(themeMode = next)
            }
        }
    }

    fun updatePreferences(transform: (UserPreferences) -> UserPreferences) {
        viewModelScope.launch {
            prefsRepo.updatePreferences(transform)
        }
    }

    fun toggleBookmark(comic: Comic) {
        viewModelScope.launch { prefsRepo.toggleBookmark(comic) }
    }

    fun removeHistoryItem(comicId: String) {
        viewModelScope.launch { prefsRepo.removeHistoryItem(comicId) }
    }

    fun clearHistory() {
        viewModelScope.launch { prefsRepo.clearHistory() }
    }

    fun removeSearchHistoryItem(query: String) {
        viewModelScope.launch { prefsRepo.removeSearchQuery(query) }
    }

    fun clearSearchHistory() {
        viewModelScope.launch { prefsRepo.clearSearchHistory() }
    }

    fun updateReaderDefaults(readerMode: ReaderMode? = null, ocrScript: OcrScript? = null, targetLang: String? = null) {
        viewModelScope.launch {
            prefsRepo.updatePreferences { prefs ->
                prefs.copy(
                    readerMode = readerMode ?: prefs.readerMode,
                    ocrScript = ocrScript ?: prefs.ocrScript,
                    targetTranslateLang = targetLang ?: prefs.targetTranslateLang
                )
            }
        }
    }

    class Factory(
        private val repository: ComicRepository,
        private val prefsRepo: AppPreferencesRepository
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return MainViewModel(repository, prefsRepo) as T
        }
    }
}
