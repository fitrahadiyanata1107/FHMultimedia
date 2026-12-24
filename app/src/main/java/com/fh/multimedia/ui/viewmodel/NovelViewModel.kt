package com.fh.multimedia.ui.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.fh.multimedia.ai.ComicTtsManager
import com.fh.multimedia.ai.LanguageDetector
import com.fh.multimedia.ai.LlmNarrativeEngine
import com.fh.multimedia.ai.NovelNarrativeSegment
import com.fh.multimedia.ai.TranslationDomain
import com.fh.multimedia.data.local.AppPreferencesRepository
import com.fh.multimedia.data.model.NovelBookmarkEntry
import com.fh.multimedia.data.model.NovelChapter
import com.fh.multimedia.data.model.NovelChapterContent
import com.fh.multimedia.data.model.NovelDetail
import com.fh.multimedia.data.model.NovelHistoryEntry
import com.fh.multimedia.data.model.NovelItem
import com.fh.multimedia.data.model.NovelReaderTheme
import com.fh.multimedia.data.model.NovelSourceType
import com.fh.multimedia.data.model.OcrBlockItem
import com.fh.multimedia.data.model.OcrBox
import com.fh.multimedia.data.model.SpeakerRole
import com.fh.multimedia.data.model.UserPreferences
import com.fh.multimedia.data.model.VoiceEmotion
import com.fh.multimedia.data.remote.NovelLibrarySource
import com.fh.multimedia.data.remote.TranslateService
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

data class NovelUiState(
    val isLoading: Boolean = true,
    val isRefreshing: Boolean = false,
    val latestIndo: List<NovelItem> = emptyList(),
    val sekteNovel: List<NovelItem> = emptyList(),
    val novelRingan: List<NovelItem> = emptyList(),
    val kakuyomu: List<NovelItem> = emptyList(),
    val syosetu: List<NovelItem> = emptyList(),
    val gutendex: List<NovelItem> = emptyList(),
    val bookmarks: List<NovelBookmarkEntry> = emptyList(),
    val history: List<NovelHistoryEntry> = emptyList(),

    val searchQuery: String = "",
    val sourceFilter: NovelSourceType? = null,
    val showBookmarksOnly: Boolean = false,
    val searchResults: List<NovelItem> = emptyList(),
    val isSearching: Boolean = false,
    val error: String? = null,

    val selectedNovel: NovelItem? = null,
    val novelDetail: NovelDetail? = null,
    val isLoadingDetail: Boolean = false,
    val detailError: String? = null,

    val activeChapter: NovelChapter? = null,
    val chapterContent: NovelChapterContent? = null,
    val displayedParagraphs: List<String> = emptyList(),
    val initialParagraphIndex: Int = 0,
    val isLoadingChapter: Boolean = false,
    val chapterError: String? = null,

    // Novel Reading Mode features: Auto Translate, Auto Read, Auto Scroll
    val autoTranslateEnabled: Boolean = false,
    val translateTargetLang: String = "id", // "id", "en", "ms"
    val isTranslating: Boolean = false,

    val autoScrollEnabled: Boolean = false,
    val autoScrollSpeed: Float = 2.0f, // 1.0x .. 8.0x

    val autoReadEnabled: Boolean = false,
    val spokenParagraphIndex: Int = -1,
    val spokenCharacterLabel: String = "",
    val spokenEmotionLabel: String = "",
    val spokenSegmentPreview: String = "",

    // Superior Reader Settings from NovelLibrary / LNReader / Tsukuyomi
    val readerFontSizeSp: Int = 16,
    val readerTheme: NovelReaderTheme = NovelReaderTheme.OLED_DARK,
    val ttsRate: Float = 1.35f,
    val visiblePageCount: Int = 1,
)

class NovelViewModel(
    private val source: NovelLibrarySource,
    private val translateService: TranslateService,
    private val prefsRepository: AppPreferencesRepository,
    private val ttsManager: ComicTtsManager,
    private val llmNarrativeEngine: LlmNarrativeEngine
) : ViewModel() {

    private val _state = MutableStateFlow(NovelUiState())
    val state: StateFlow<NovelUiState> = _state.asStateFlow()

    @Volatile
    private var latestPrefs: UserPreferences = UserPreferences()

    private var homeJob: Job? = null
    private var translateJob: Job? = null
    private var autoReadJob: Job? = null
    private var hasInitializedCatalog = false

    init {
        observePersistence()
    }

    /** Lazily loads the Novel catalog on first visit to Novel tab or Discover Novel filter. */
    fun ensureLoaded() {
        if (hasInitializedCatalog && _state.value.latestIndo.isNotEmpty()) return
        hasInitializedCatalog = true
        loadHome(forceSpinner = _state.value.latestIndo.isEmpty())
    }

    /** Advances client-side pagination window for smooth infinite scroll. */
    fun loadMoreNovels() {
        _state.value = _state.value.copy(visiblePageCount = _state.value.visiblePageCount + 1)
    }

    private fun observePersistence() {
        viewModelScope.launch {
            prefsRepository.preferencesFlow.collect { prefs ->
                latestPrefs = prefs
                _state.value = _state.value.copy(ttsRate = prefs.ttsRate.coerceIn(0.70f, 2.25f))
            }
        }
        viewModelScope.launch {
            prefsRepository.novelBookmarksFlow.collect { list ->
                _state.value = _state.value.copy(bookmarks = list)
            }
        }
        viewModelScope.launch {
            prefsRepository.novelHistoryFlow.collect { list ->
                _state.value = _state.value.copy(history = list)
            }
        }
    }

    fun loadHome(forceSpinner: Boolean = false) {
        homeJob?.cancel()
        homeJob = viewModelScope.launch {
            val hasData = _state.value.latestIndo.isNotEmpty() || _state.value.syosetu.isNotEmpty()
            _state.value = _state.value.copy(
                isLoading = forceSpinner && !hasData,
                isRefreshing = hasData || !forceSpinner,
                error = null
            )
            source.fetchHomeCatalog()
                .onSuccess { cat ->
                    Log.i(
                        "FhNovel",
                        "Novels ready: indo=${cat.latestIndo.size}, sekte=${cat.sekteNovel.size}, ringan=${cat.novelRingan.size}, syosetu=${cat.syosetu.size}, gutendex=${cat.gutendex.size}"
                    )
                    _state.value = _state.value.copy(
                        isLoading = false,
                        isRefreshing = false,
                        latestIndo = cat.latestIndo,
                        sekteNovel = cat.sekteNovel,
                        novelRingan = cat.novelRingan,
                        kakuyomu = cat.kakuyomu,
                        syosetu = cat.syosetu,
                        gutendex = cat.gutendex
                    )
                }
                .onFailure { err ->
                    _state.value = _state.value.copy(
                        isLoading = false,
                        isRefreshing = false,
                        error = if (!hasData) err.localizedMessage ?: "Gagal memuat Novel Library" else null
                    )
                }
        }
    }

    fun setFilter(filter: NovelSourceType?, bookmarksOnly: Boolean = false) {
        _state.value = _state.value.copy(sourceFilter = filter, showBookmarksOnly = bookmarksOnly)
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

    fun search(query: String = _state.value.searchQuery, filter: NovelSourceType? = _state.value.sourceFilter) {
        val clean = query.trim()
        if (clean.isEmpty()) {
            _state.value = _state.value.copy(searchQuery = "", searchResults = emptyList(), isSearching = false)
            return
        }
        viewModelScope.launch {
            _state.value = _state.value.copy(searchQuery = clean, isSearching = true)
            source.searchNovels(clean, filter)
                .onSuccess { list ->
                    _state.value = _state.value.copy(isSearching = false, searchResults = list)
                }
                .onFailure {
                    _state.value = _state.value.copy(isSearching = false)
                }
        }
    }

    fun toggleBookmark(novel: NovelItem) {
        viewModelScope.launch {
            prefsRepository.toggleNovelBookmark(novel)
        }
    }

    fun removeHistoryItem(novelId: String) {
        viewModelScope.launch {
            prefsRepository.removeNovelHistoryItem(novelId)
        }
    }

    fun openNovel(novel: NovelItem, resumeEntry: NovelHistoryEntry? = null) {
        viewModelScope.launch {
            _state.value = _state.value.copy(
                selectedNovel = novel,
                novelDetail = null,
                isLoadingDetail = true,
                detailError = null
            )
            source.fetchNovelDetail(novel)
                .onSuccess { detail ->
                    // Auto-enable translate when non-Indo novel is opened
                    val needsTranslate = novel.language != "id"
                    _state.value = _state.value.copy(
                        novelDetail = detail,
                        isLoadingDetail = false,
                        autoTranslateEnabled = needsTranslate
                    )
                    if (resumeEntry != null) {
                        val ch = detail.chapters.firstOrNull { it.id == resumeEntry.lastChapter.id }
                            ?: resumeEntry.lastChapter
                        openChapter(ch, startParagraph = resumeEntry.lastParagraphIndex)
                    }
                }
                .onFailure { err ->
                    _state.value = _state.value.copy(
                        isLoadingDetail = false,
                        detailError = err.localizedMessage ?: "Gagal memuat detail novel"
                    )
                }
        }
    }

    fun closeNovel() {
        closeChapterReader()
        _state.value = _state.value.copy(
            selectedNovel = null,
            novelDetail = null,
            detailError = null
        )
    }

    fun openChapter(chapter: NovelChapter, startParagraph: Int? = null, continueAutoRead: Boolean = false) {
        val novel = _state.value.selectedNovel ?: return
        val hist = _state.value.history.firstOrNull {
            it.novel.id == novel.id && it.novel.source == novel.source
        }
        val initialIdx = startParagraph ?: if (hist?.lastChapter?.id == chapter.id) hist.lastParagraphIndex else 0

        translateJob?.cancel()
        stopAutoRead(keepFlag = continueAutoRead)

        viewModelScope.launch {
            _state.value = _state.value.copy(
                activeChapter = chapter,
                chapterContent = null,
                displayedParagraphs = emptyList(),
                initialParagraphIndex = initialIdx,
                isLoadingChapter = true,
                chapterError = null,
                spokenParagraphIndex = -1
            )
            source.fetchChapterContent(chapter)
                .onSuccess { content ->
                    val detectedLang = LanguageDetector.detectPageLanguage(
                        texts = content.paragraphs.take(8),
                        chapterLangHint = novel.language
                    )
                    val targetShort = _state.value.translateTargetLang.take(2).lowercase()
                    val effectiveAutoTranslate = if (detectedLang == targetShort) false else _state.value.autoTranslateEnabled

                    _state.value = _state.value.copy(
                        chapterContent = content,
                        displayedParagraphs = content.paragraphs,
                        autoTranslateEnabled = effectiveAutoTranslate,
                        isLoadingChapter = false
                    )
                    prefsRepository.recordNovelProgress(novel, chapter, initialIdx, content.paragraphs.size)
                    com.fh.multimedia.FloatingPopupState.currentTitle = novel.title
                    com.fh.multimedia.FloatingPopupState.currentSubtitle = content.title.ifBlank { chapter.title }
                    com.fh.multimedia.FloatingPopupState.activeEmbedUrl = null
                    if (effectiveAutoTranslate) {
                        applyTranslation(content.paragraphs, _state.value.translateTargetLang)
                    }
                    if (continueAutoRead && _state.value.autoReadEnabled) {
                        startAutoReadFrom(initialIdx)
                    }
                }
                .onFailure { err ->
                    _state.value = _state.value.copy(
                        isLoadingChapter = false,
                        chapterError = err.localizedMessage ?: "Gagal memuat teks chapter"
                    )
                }
        }
    }

    fun saveParagraphProgress(paragraphIndex: Int) {
        val novel = _state.value.selectedNovel ?: return
        val ch = _state.value.activeChapter ?: return
        val total = _state.value.displayedParagraphs.size
        viewModelScope.launch {
            prefsRepository.recordNovelProgress(novel, ch, paragraphIndex, total)
        }
    }

    fun toggleAutoTranslate(enabled: Boolean = !_state.value.autoTranslateEnabled) {
        _state.value = _state.value.copy(autoTranslateEnabled = enabled)
        val raw = _state.value.chapterContent?.paragraphs.orEmpty()
        if (raw.isEmpty()) return
        if (enabled) {
            applyTranslation(raw, _state.value.translateTargetLang)
        } else {
            translateJob?.cancel()
            _state.value = _state.value.copy(displayedParagraphs = raw, isTranslating = false)
        }
    }

    fun setTranslateTargetLang(lang: String) {
        _state.value = _state.value.copy(translateTargetLang = lang, autoTranslateEnabled = true)
        val raw = _state.value.chapterContent?.paragraphs.orEmpty()
        if (raw.isNotEmpty()) {
            applyTranslation(raw, lang)
        }
    }

    private fun applyTranslation(rawParagraphs: List<String>, targetLang: String) {
        translateJob?.cancel()
        translateJob = viewModelScope.launch {
            _state.value = _state.value.copy(isTranslating = true)
            val sourceHint = _state.value.selectedNovel?.language
            val detected = LanguageDetector.detectPageLanguage(rawParagraphs.take(8), sourceHint)
            if (detected == targetLang.take(2).lowercase()) {
                _state.value = _state.value.copy(
                    displayedParagraphs = rawParagraphs,
                    autoTranslateEnabled = false,
                    isTranslating = false
                )
                return@launch
            }
            val mapped = runCatching {
                val map = translateService.translateBatch(
                    texts = rawParagraphs,
                    targetLang = targetLang,
                    sourceLangHint = detected,
                    domain = TranslationDomain.NOVEL_PROSE
                )
                rawParagraphs.map { p -> map[p] ?: p }
            }.getOrDefault(rawParagraphs)
            _state.value = _state.value.copy(
                displayedParagraphs = mapped,
                isTranslating = false
            )
        }
    }

    fun toggleAutoScroll(enabled: Boolean = !_state.value.autoScrollEnabled) {
        _state.value = _state.value.copy(autoScrollEnabled = enabled)
    }

    fun setAutoScrollSpeed(speed: Float) {
        _state.value = _state.value.copy(autoScrollSpeed = speed.coerceIn(0.5f, 8.0f))
    }

    fun adjustFontSize(delta: Int) {
        val next = (_state.value.readerFontSizeSp + delta).coerceIn(12, 28)
        _state.value = _state.value.copy(readerFontSizeSp = next)
    }

    fun setReaderTheme(theme: NovelReaderTheme) {
        _state.value = _state.value.copy(readerTheme = theme)
    }

    fun toggleAutoRead(startFromIndex: Int = 0) {
        if (_state.value.autoReadEnabled) {
            stopAutoRead(keepFlag = false)
        } else {
            _state.value = _state.value.copy(autoReadEnabled = true, autoScrollEnabled = true)
            startAutoReadFrom(startFromIndex)
        }
    }

    private fun startAutoReadFrom(startIdx: Int) {
        autoReadJob?.cancel()
        autoReadJob = viewModelScope.launch {
            val lang = if (_state.value.autoTranslateEnabled) {
                _state.value.translateTargetLang
            } else {
                _state.value.selectedNovel?.language ?: "id"
            }
            val novelTitle = _state.value.selectedNovel?.title ?: "Novel"
            val chapterKey = "${_state.value.selectedNovel?.id ?: "nv"}_${_state.value.activeChapter?.id ?: "ch"}"
            val narrativeCache = mutableMapOf<Int, List<NovelNarrativeSegment>>()

            var idx = startIdx.coerceAtLeast(0)
            while (_state.value.autoReadEnabled) {
                val paras = _state.value.displayedParagraphs
                if (idx >= paras.size) {
                    // Automatically advance to next chapter when reaching end!
                    val moved = openAdjacentChapter(delta = 1, continueAutoRead = true)
                    if (!moved) {
                        stopAutoRead(keepFlag = false)
                    }
                    return@launch
                }

                // Fetch LLM / Hybrid Reasoning narrative segmentation in sliding window of 6 paragraphs
                if (!narrativeCache.containsKey(idx)) {
                    val prefs = runCatching { prefsRepository.preferencesFlow.first() }.getOrDefault(UserPreferences())
                    val batch = llmNarrativeEngine.buildNovelNarrativePlan(
                        novelTitle = novelTitle,
                        chapterKey = chapterKey,
                        paragraphs = paras,
                        startIndex = idx,
                        windowSize = 6,
                        langCode = lang,
                        prefs = prefs
                    )
                    narrativeCache.putAll(batch)
                }

                val text = paras[idx]
                saveParagraphProgress(idx)
                val segments = narrativeCache[idx].orEmpty().ifEmpty {
                    listOf(
                        NovelNarrativeSegment(
                            paragraphIndex = idx,
                            segmentIndex = 0,
                            text = text,
                            speakerRole = SpeakerRole.NARRATOR,
                            characterName = "Narator",
                            emotion = VoiceEmotion.NEUTRAL
                        )
                    )
                }

                var prevRole: SpeakerRole? = null
                for (sIdx in segments.indices) {
                    val seg = segments[sIdx]
                    if (!_state.value.autoReadEnabled) return@launch
                    _state.value = _state.value.copy(
                        spokenParagraphIndex = idx,
                        spokenCharacterLabel = "${seg.characterName} (${seg.speakerRole.label})",
                        spokenEmotionLabel = seg.emotion.label,
                        spokenSegmentPreview = seg.text
                    )
                    if (prevRole != null) {
                        delay(if (prevRole == seg.speakerRole) 10.milliseconds else 40.milliseconds)
                        if (!_state.value.autoReadEnabled) return@launch
                    }
                    val activePrefs = latestPrefs
                    val activeRate = _state.value.ttsRate.coerceIn(0.70f, 2.25f)
                    val expressive = activePrefs.isExpressiveTtsEnabled()

                    // Prefetch next segment in parallel for gapless novel narration
                    segments.getOrNull(sIdx + 1)?.let { nextSeg ->
                        val nextBlock = OcrBlockItem(
                            id = "novel_p_${idx}_s_${nextSeg.segmentIndex}",
                            originalText = nextSeg.text,
                            translatedText = nextSeg.text,
                            narrativeText = nextSeg.text,
                            characterName = nextSeg.characterName,
                            emotion = nextSeg.emotion,
                            box = OcrBox(0f, 0f, 1f, 1f),
                            imageWidth = 100,
                            imageHeight = 100,
                            speakerRole = nextSeg.speakerRole
                        )
                        ttsManager.prefetchBubble(nextBlock, useTranslated = true, langCode = lang, baseRate = activeRate, expressive = expressive)
                    }

                    val block = OcrBlockItem(
                        id = "novel_p_${idx}_s_${seg.segmentIndex}",
                        originalText = seg.text,
                        translatedText = seg.text,
                        narrativeText = seg.text,
                        characterName = seg.characterName,
                        emotion = seg.emotion,
                        box = OcrBox(0f, 0f, 1f, 1f),
                        imageWidth = 100,
                        imageHeight = 100,
                        speakerRole = seg.speakerRole
                    )
                    val ok = ttsManager.speakBubbleSuspend(
                        pageIndex = 0,
                        bubbleIndex = idx,
                        block = block,
                        useTranslated = true,
                        langCode = lang,
                        baseRate = activeRate,
                        expressive = expressive
                    )
                    if (!ok || !_state.value.autoReadEnabled) return@launch
                    prevRole = seg.speakerRole
                }
                delay(20.milliseconds)
                idx++
            }
        }
    }

    fun setTtsRate(rate: Float) {
        val clamped = rate.coerceIn(0.70f, 2.25f)
        ttsManager.setRate(clamped)
        _state.value = _state.value.copy(ttsRate = clamped)
        viewModelScope.launch {
            prefsRepository.updatePreferences {
                it.copy(
                    ttsRate = clamped,
                    ttsRateCustomized = true
                )
            }
        }
    }

    fun stopAutoRead(keepFlag: Boolean = false) {
        autoReadJob?.cancel()
        ttsManager.stop()
        _state.value = _state.value.copy(
            autoReadEnabled = if (keepFlag) _state.value.autoReadEnabled else false,
            spokenParagraphIndex = -1,
            spokenCharacterLabel = "",
            spokenEmotionLabel = "",
            spokenSegmentPreview = ""
        )
    }

    fun openAdjacentChapter(delta: Int, continueAutoRead: Boolean = _state.value.autoReadEnabled): Boolean {
        val chs = _state.value.novelDetail?.chapters ?: return false
        val cur = _state.value.activeChapter ?: return false
        val idx = chs.indexOfFirst { it.id == cur.id }
        if (idx < 0) return false
        val target = chs.getOrNull(idx + delta) ?: return false
        openChapter(target, startParagraph = 0, continueAutoRead = continueAutoRead)
        return true
    }

    fun closeChapterReader() {
        translateJob?.cancel()
        stopAutoRead(keepFlag = false)
        _state.value = _state.value.copy(
            activeChapter = null,
            chapterContent = null,
            displayedParagraphs = emptyList(),
            chapterError = null,
            autoScrollEnabled = false
        )
    }

    class Factory(
        private val source: NovelLibrarySource,
        private val translateService: TranslateService,
        private val prefsRepository: AppPreferencesRepository,
        private val ttsManager: ComicTtsManager,
        private val llmNarrativeEngine: LlmNarrativeEngine
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return NovelViewModel(source, translateService, prefsRepository, ttsManager, llmNarrativeEngine) as T
        }
    }
}
