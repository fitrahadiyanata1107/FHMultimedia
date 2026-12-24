package com.fh.multimedia.ui.viewmodel

import android.graphics.Bitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.fh.multimedia.ai.ComicOcrEngine
import com.fh.multimedia.ai.ComicSfxEngine
import com.fh.multimedia.ai.ComicTtsManager
import com.fh.multimedia.ai.LanguageDetector
import com.fh.multimedia.ai.LlmNarrativeEngine
import com.fh.multimedia.ai.TtsUiState
import com.fh.multimedia.data.local.AppPreferencesRepository
import com.fh.multimedia.data.model.Chapter
import com.fh.multimedia.data.model.Comic
import com.fh.multimedia.data.model.OcrBlockItem
import com.fh.multimedia.data.model.OcrScript
import com.fh.multimedia.data.model.ReaderMode
import com.fh.multimedia.data.model.SpeakerRole
import com.fh.multimedia.data.model.UserPreferences
import com.fh.multimedia.data.repository.ComicRepository
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.round
import kotlin.time.Duration.Companion.milliseconds

data class ReaderUiState(
    val isLoading: Boolean = true,
    val comic: Comic? = null,
    val chapters: List<Chapter> = emptyList(),
    val currentChapter: Chapter? = null,
    val dataUrls: List<String> = emptyList(),
    val dataSaverUrls: List<String> = emptyList(),
    val currentPageIndex: Int = 0,
    val scanningPageIndex: Int? = null,
    val pageOcrResults: Map<Int, List<OcrBlockItem>> = emptyMap(),
    val translatedBitmaps: Map<Int, Bitmap> = emptyMap(),
    val showOcrOverlay: Boolean = true,
    val isAutoReadActive: Boolean = false,
    val isContinuousAutoScroll: Boolean = false,
    val activeTargetPage: Int = -1,
    val activeTargetBubble: Int = -1,
    val activeSfxBadge: String? = null,
    val userJumpNonce: Long = 0L,
    val autoAdvanceCountdownSec: Float? = null,
    val autoAdvanceTargetChapterTitle: String? = null,
    val statusMessage: String? = null,
    val error: String? = null
) {
    val isSpeakingModeActive: Boolean get() = isAutoReadActive

    fun activePages(useDataSaver: Boolean): List<String> =
        if (useDataSaver && dataSaverUrls.isNotEmpty()) dataSaverUrls else dataUrls
}

class ReaderViewModel(
    private val mangaId: String,
    initialChapterId: String,
    initialPage: Int,
    private val repository: ComicRepository,
    private val prefsRepo: AppPreferencesRepository,
    private val ocrEngine: ComicOcrEngine,
    private val ttsManager: ComicTtsManager,
    private val llmNarrativeEngine: LlmNarrativeEngine
) : ViewModel() {

    val preferences: StateFlow<UserPreferences> = prefsRepo.preferencesFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, UserPreferences())

    val ttsState: StateFlow<TtsUiState> = ttsManager.state

    private val _state = MutableStateFlow(ReaderUiState(currentPageIndex = initialPage.coerceAtLeast(0)))
    val state: StateFlow<ReaderUiState> = _state.asStateFlow()

    private var autoAdvanceJob: Job? = null
    private var prefetchJob: Job? = null
    private var autoReadPrefetchJob: Job? = null
    private var chapterLoadJob: Job? = null
    private val inFlightScans = mutableMapOf<Int, Deferred<Result<List<OcrBlockItem>>>>()
    private val viewportReadyBubble = MutableStateFlow<Pair<Int, Int>?>(null)

    fun reportBubbleReadyInViewport(pageIndex: Int, bubbleIndex: Int) {
        val target = pageIndex to bubbleIndex
        if (viewportReadyBubble.value != target) {
            viewportReadyBubble.value = target
        }
    }

    init {
        loadContextAndChapter(initialChapterId, initialPage.coerceAtLeast(0))
    }

    private fun loadContextAndChapter(chapterId: String, startPage: Int) {
        chapterLoadJob?.cancel()
        chapterLoadJob = viewModelScope.launch {
            _state.value = _state.value.copy(isLoading = true, error = null)

            val comic = repository.fetchMangaById(mangaId).getOrNull()
            val chapters = repository.fetchChapters(mangaId).getOrDefault(emptyList())
            val currentChapter = chapters.firstOrNull { it.id == chapterId }
                ?: Chapter(
                    id = chapterId,
                    mangaId = mangaId,
                    chapter = "?",
                    title = "Chapter",
                    translatedLanguage = when {
                        chapterId.startsWith("komiku_ch::") -> "id"
                        chapterId.startsWith("bacakomik_ch::") -> "id"
                        chapterId.startsWith("komikindo_ch::") -> "id"
                        else -> comic?.originalLanguage ?: "en"
                    }
                )

            _state.value = _state.value.copy(
                comic = comic,
                chapters = chapters,
                currentChapter = currentChapter
            )

            loadChapterPages(chapterId, startPage)
        }
    }

    fun switchChapter(
        chapter: Chapter,
        keepAutoScroll: Boolean = false,
        keepAutoRead: Boolean = false
    ) {
        autoAdvanceJob?.cancel()
        prefetchJob?.cancel()
        autoReadPrefetchJob?.cancel()
        inFlightScans.values.forEach { it.cancel() }
        inFlightScans.clear()
        viewportReadyBubble.value = null
        chapterLoadJob?.cancel()
        ttsManager.stop()

        chapterLoadJob = viewModelScope.launch {
            _state.value = _state.value.copy(
                isLoading = true,
                currentChapter = chapter,
                currentPageIndex = 0,
                pageOcrResults = emptyMap(),
                translatedBitmaps = emptyMap(),
                scanningPageIndex = null,
                activeSfxBadge = null,
                isAutoReadActive = keepAutoRead,
                isContinuousAutoScroll = keepAutoScroll || keepAutoRead,
                activeTargetPage = -1,
                activeTargetBubble = -1,
                autoAdvanceCountdownSec = null,
                autoAdvanceTargetChapterTitle = null,
                error = null
            )
            loadChapterPages(
                chapterId = chapter.id,
                startPage = 0,
                autoReadOnReady = keepAutoRead
            )
        }
    }

    private suspend fun loadChapterPages(
        chapterId: String,
        startPage: Int,
        autoReadOnReady: Boolean = false
    ) {
        repository.fetchChapterPages(chapterId)
            .onSuccess { pages ->
                val clampedPage = startPage.coerceIn(0, (pages.dataUrls.size - 1).coerceAtLeast(0))
                val isEmptyPages = pages.dataUrls.isEmpty()
                _state.value = _state.value.copy(
                    isLoading = false,
                    dataUrls = pages.dataUrls,
                    dataSaverUrls = pages.dataSaverUrls,
                    currentPageIndex = clampedPage,
                    isAutoReadActive = if (isEmptyPages) false else _state.value.isAutoReadActive,
                    isContinuousAutoScroll = if (isEmptyPages) false else _state.value.isContinuousAutoScroll,
                    error = if (isEmptyPages) "No pages available for this chapter." else null
                )
                if (!isEmptyPages) {
                    saveProgress(clampedPage)
                    when {
                        autoReadOnReady && _state.value.isAutoReadActive -> startAutoReadFromPage(clampedPage)
                        preferences.value.isHermesAutonomousEnabled() -> ensureAutonomousAnalysisRunning(clampedPage, forceRestart = true)
                        else -> prefetchPageOcr(clampedPage)
                    }
                }
            }
            .onFailure { err ->
                _state.value = _state.value.copy(
                    isLoading = false,
                    isAutoReadActive = false,
                    isContinuousAutoScroll = false,
                    error = err.localizedMessage ?: "Failed to load chapter pages"
                )
            }
    }

    fun onPageChanged(index: Int, fromUserScroll: Boolean = true) {
        val total = _state.value.activePages(preferences.value.useDataSaver).size
        if (total == 0) return
        val clamped = index.coerceIn(0, total - 1)
        if (clamped != _state.value.currentPageIndex) {
            if (fromUserScroll && !_state.value.isContinuousAutoScroll) {
                autoAdvanceJob?.cancel()
                _state.value = _state.value.copy(
                    autoAdvanceCountdownSec = null,
                    autoAdvanceTargetChapterTitle = null
                )
            }
            _state.value = _state.value.copy(currentPageIndex = clamped)
            saveProgress(clamped)
            prefetchPageOcr(clamped + 1)
            ensureAutonomousAnalysisRunning(clamped)

            if (_state.value.isAutoReadActive) {
                prefetchAutoReadWindow(clamped)
            }
        }
    }

    fun jumpToPageManual(index: Int, alreadyAtVisualPage: Boolean = false) {
        val st = _state.value
        val total = st.activePages(preferences.value.useDataSaver).size
        if (total == 0) return
        val clamped = index.coerceIn(0, total - 1)
        val nextNonce = if (alreadyAtVisualPage) st.userJumpNonce else st.userJumpNonce + 1L

        if (st.isAutoReadActive) {
            autoAdvanceJob?.cancel()
            autoReadPrefetchJob?.cancel()
            viewportReadyBubble.value = null
            ttsManager.stop()
            _state.value = _state.value.copy(
                currentPageIndex = clamped,
                userJumpNonce = nextNonce,
                activeTargetPage = clamped,
                activeTargetBubble = 0,
                autoAdvanceCountdownSec = null,
                autoAdvanceTargetChapterTitle = null
            )
            saveProgress(clamped)
            startAutoReadFromPage(clamped, initialBubbleIndex = 0)
        } else {
            autoAdvanceJob?.cancel()
            _state.value = _state.value.copy(
                currentPageIndex = clamped,
                userJumpNonce = nextNonce,
                autoAdvanceCountdownSec = null,
                autoAdvanceTargetChapterTitle = null
            )
            saveProgress(clamped)
            prefetchPageOcr(clamped + 1)
            ensureAutonomousAnalysisRunning(clamped)
        }
    }

    fun syncAfterManualScroll(pageIndex: Int, bubbleIndex: Int, anchorYFraction: Float? = null) {
        val st = _state.value
        val total = st.activePages(preferences.value.useDataSaver).size
        if (total == 0) return
        val clampedPage = pageIndex.coerceIn(0, total - 1)
        val safeBubble = if (anchorYFraction != null && bubbleIndex < 0) -1 else bubbleIndex.coerceAtLeast(0)

        if (st.isAutoReadActive) {
            autoAdvanceJob?.cancel()
            autoReadPrefetchJob?.cancel()
            viewportReadyBubble.value = null
            ttsManager.stop()
            _state.value = _state.value.copy(
                currentPageIndex = clampedPage,
                activeTargetPage = clampedPage,
                activeTargetBubble = safeBubble,
                autoAdvanceCountdownSec = null,
                autoAdvanceTargetChapterTitle = null
            )
            saveProgress(clampedPage)
            startAutoReadFromPage(clampedPage, initialBubbleIndex = safeBubble, initialAnchorFractionY = anchorYFraction)
        } else {
            onPageChanged(clampedPage, fromUserScroll = true)
        }
    }

    private fun saveProgress(pageIndex: Int) {
        val st = _state.value
        val comic = st.comic ?: return
        val chapter = st.currentChapter ?: return
        val totalPages = st.activePages(preferences.value.useDataSaver).size
        viewModelScope.launch {
            if (prefsRepo.preferencesFlow.first().autoBookmark) {
                prefsRepo.recordReadingProgress(
                    comic = comic,
                    chapter = chapter,
                    pageIndex = pageIndex,
                    totalPages = totalPages,
                    totalChaptersCount = st.chapters.size
                )
            }
        }
    }

    fun toggleOcrOverlayVisibility() {
        val next = !_state.value.showOcrOverlay
        _state.value = _state.value.copy(
            showOcrOverlay = next,
            statusMessage = if (next) "Terjemahan OCR: ON" else "Terjemahan OCR: OFF"
        )
    }

    /**
     * Toggles Translation/OCR overlay ON/OFF directly from the Reading Mode OCR / AI Scans button:
     * - If current page is already scanned -> toggles translation overlay ON/OFF immediately.
     * - If not yet scanned -> enables overlay and scans/translates the current page.
     */
    fun toggleOcrScanButton(pageIndex: Int = _state.value.currentPageIndex) {
        val st = _state.value
        if (st.pageOcrResults.containsKey(pageIndex)) {
            val next = !st.showOcrOverlay
            _state.value = st.copy(
                showOcrOverlay = next,
                statusMessage = if (next) "Terjemahan OCR: ON" else "Terjemahan OCR: OFF"
            )
            if (next) {
                val url = st.activePages(preferences.value.useDataSaver).getOrNull(pageIndex)
                val cached = st.pageOcrResults[pageIndex].orEmpty()
                if (url != null && cached.isNotEmpty() && !st.translatedBitmaps.containsKey(pageIndex)) {
                    renderTranslatedBitmapAsync(url, pageIndex, cached)
                }
            }
        } else {
            scanAndTranslatePage(pageIndex = pageIndex)
        }
    }

    fun scanAndTranslatePage(
        pageIndex: Int = _state.value.currentPageIndex
    ) {
        val st = _state.value
        val prefs = preferences.value
        val pages = st.activePages(prefs.useDataSaver)
        val url = pages.getOrNull(pageIndex) ?: return

        val cached = st.pageOcrResults[pageIndex]
        if (cached != null) {
            _state.value = _state.value.copy(showOcrOverlay = true)
            if (cached.isNotEmpty() && !st.translatedBitmaps.containsKey(pageIndex)) {
                renderTranslatedBitmapAsync(url, pageIndex, cached)
            }
            prefetchPageOcr(pageIndex + 1)
            return
        }

        autoAdvanceJob?.cancel()
        viewModelScope.launch {
            val blocksResult = ensurePageScanned(pageIndex, showScanningIndicator = true)
            blocksResult.onSuccess { enriched ->
                val bmp = _state.value.translatedBitmaps[pageIndex]
                _state.value = _state.value.copy(
                    showOcrOverlay = true,
                    statusMessage = if (enriched.isNotEmpty() && bmp == null) {
                        "Dialog sudah Bahasa Indonesia (tidak diterjemahkan ulang)"
                    } else null
                )
                if (enriched.isEmpty()) {
                    _state.value = _state.value.copy(
                        statusMessage = "Tidak ada dialog terdeteksi di halaman ${pageIndex + 1}"
                    )
                }
                prefetchPageOcr(pageIndex + 1)
            }.onFailure { err ->
                _state.value = _state.value.copy(
                    scanningPageIndex = null,
                    statusMessage = "OCR gagal: ${err.localizedMessage ?: "Unknown error"}"
                )
            }
        }
    }

    private fun pruneTranslatedBitmaps(
        map: Map<Int, android.graphics.Bitmap>,
        keepAroundPage: Int
    ): Map<Int, android.graphics.Bitmap> {
        if (map.size <= 5) return map
        return map.filterKeys { kotlin.math.abs(it - keepAroundPage) <= 2 }
    }

    private fun renderTranslatedBitmapAsync(url: String, pageIndex: Int, blocks: List<OcrBlockItem>) {
        if (!hasTranslatedContent(blocks)) return
        viewModelScope.launch {
            val bmp = ocrEngine.renderTranslatedBitmap(url, blocks)
            if (bmp != null) {
                _state.value = _state.value.copy(
                    translatedBitmaps = pruneTranslatedBitmaps(_state.value.translatedBitmaps + (pageIndex to bmp), pageIndex)
                )
            }
        }
    }

    private fun hasTranslatedContent(blocks: List<OcrBlockItem>): Boolean {
        return blocks.any {
            it.translatedText.isNotBlank() &&
                !it.translatedText.trim().equals(it.originalText.trim(), ignoreCase = true)
        }
    }

    private fun resolvedChapterLangHint(): String? {
        val st = _state.value
        val ch = st.currentChapter
        return when {
            ch?.id?.startsWith("komiku_ch::") == true -> "id"
            ch?.id?.startsWith("bacakomik_ch::") == true -> "id"
            ch?.id?.startsWith("komikindo_ch::") == true -> "id"
            !ch?.translatedLanguage.isNullOrBlank() -> ch?.translatedLanguage
            else -> st.comic?.originalLanguage
        }
    }

    private fun prefetchPageOcr(pageIndex: Int) {
        val st = _state.value
        val prefs = preferences.value
        val pages = st.activePages(prefs.useDataSaver)
        val url = pages.getOrNull(pageIndex) ?: return
        if (st.pageOcrResults.containsKey(pageIndex)) return

        prefetchJob?.cancel()
        prefetchJob = viewModelScope.launch {
            processSinglePage(url, pageIndex, prefs).onSuccess { enriched ->
                val bmp = if (enriched.isNotEmpty() && hasTranslatedContent(enriched)) {
                    ocrEngine.renderTranslatedBitmap(url, enriched)
                } else null
                _state.value = _state.value.copy(
                    pageOcrResults = _state.value.pageOcrResults + (pageIndex to enriched),
                    translatedBitmaps = if (bmp != null) {
                        pruneTranslatedBitmaps(_state.value.translatedBitmaps + (pageIndex to bmp), pageIndex)
                    } else _state.value.translatedBitmaps
                )
            }
        }
    }

    private suspend fun processSinglePage(
        url: String,
        pageIndex: Int,
        prefs: UserPreferences
    ): Result<List<OcrBlockItem>> {
        val chapterLang = resolvedChapterLangHint()

        val ocrResult = ocrEngine.recognizeFromUrlWithBitmap(
            imageUrl = url,
            script = prefs.ocrScript,
            chapterLangHint = chapterLang,
            useTesseract = prefs.isHermesEnabled()
        )

        return ocrResult.map { (rawBlocks, decodedBitmap) ->
            val blocks = if (rawBlocks.isEmpty() && prefs.resolvedLlmProvider() == com.fh.multimedia.data.model.LlmProvider.OLLAMA_VISION) {
                llmNarrativeEngine.extractComicBlocksWithOllamaVision(decodedBitmap, pageIndex, prefs)
            } else {
                rawBlocks
            }
            if (blocks.isEmpty()) return@map emptyList()

            // Adaptive ML + Lexical language detection on actual OCR text
            val detectedPageLang = LanguageDetector.detectPageLanguage(
                texts = blocks.map { it.originalText },
                chapterLangHint = chapterLang
            )
            val targetShort = prefs.targetTranslateLang.take(2).lowercase()
            val alreadyTargetLang = detectedPageLang == targetShort ||
                (chapterLang?.take(2).equals(targetShort, ignoreCase = true) && detectedPageLang !in listOf("ja", "ko", "zh"))

            val translatedBlocks = if (alreadyTargetLang) {
                blocks.map { it.copy(translatedText = it.originalText) }
            } else {
                val translations = repository.translateLines(
                    texts = blocks.map { it.originalText },
                    targetLang = prefs.targetTranslateLang,
                    sourceLangHint = detectedPageLang
                )
                blocks.map { block ->
                    val tr = translations[block.originalText] ?: block.originalText
                    block.copy(translatedText = tr)
                }
            }

            if (!prefs.isLlmNarrativeEnabled()) {
                return@map translatedBlocks.map { blk ->
                    blk.copy(
                        narrativeText = com.fh.multimedia.ai.DialogueNormalizer.rejoinBrokenHyphens(
                            blk.translatedText.ifBlank { blk.originalText }
                        )
                    )
                }
            }

            // LLM Reasoning & Visual Comic Panel Character Analysis reuses the already-decoded bitmap (zero double decode)
            val stSnapshot = _state.value
            val speakLang = if (alreadyTargetLang) detectedPageLang else prefs.targetTranslateLang
            val isRtlManga = prefs.ocrScript == OcrScript.JAPANESE ||
                (prefs.ocrScript == OcrScript.AUTO && stSnapshot.comic?.originalLanguage == "ja")
            llmNarrativeEngine.enhanceComicPageNarrative(
                comicTitle = stSnapshot.comic?.title ?: "Comic",
                chapterKey = "${mangaId}_${stSnapshot.currentChapter?.id ?: "ch"}",
                pageIndex = pageIndex,
                bitmap = decodedBitmap,
                blocks = translatedBlocks,
                targetLang = speakLang,
                prefs = prefs,
                rightToLeft = isRtlManga
            )
        }
    }

    private suspend fun ensurePageScanned(pageIndex: Int, showScanningIndicator: Boolean): Result<List<OcrBlockItem>> {
        val st = _state.value
        val cached = st.pageOcrResults[pageIndex]
        if (cached != null) return Result.success(cached)

        val prefs = preferences.value
        val pages = st.activePages(prefs.useDataSaver)
        val url = pages.getOrNull(pageIndex)
            ?: return Result.failure(IllegalStateException("Page index out of bounds"))

        val existing = inFlightScans[pageIndex]
        val deferred = if (existing != null && existing.isActive) {
            existing
        } else {
            viewModelScope.async {
                if (showScanningIndicator) {
                    _state.value = _state.value.copy(scanningPageIndex = pageIndex, statusMessage = null)
                }
                val res = processSinglePage(url, pageIndex, prefs)
                res.onSuccess { enriched ->
                    val bmp = if (enriched.isNotEmpty() && hasTranslatedContent(enriched)) {
                        ocrEngine.renderTranslatedBitmap(url, enriched)
                    } else null
                    _state.value = _state.value.copy(
                        scanningPageIndex = if (_state.value.scanningPageIndex == pageIndex) null else _state.value.scanningPageIndex,
                        pageOcrResults = _state.value.pageOcrResults + (pageIndex to enriched),
                        translatedBitmaps = if (bmp != null) {
                            pruneTranslatedBitmaps(_state.value.translatedBitmaps + (pageIndex to bmp), pageIndex)
                        } else _state.value.translatedBitmaps
                    )
                }.onFailure {
                    if (_state.value.scanningPageIndex == pageIndex) {
                        _state.value = _state.value.copy(scanningPageIndex = null)
                    }
                }
                inFlightScans.remove(pageIndex)
                res
            }.also { inFlightScans[pageIndex] = it }
        }
        return deferred.await()
    }

    private fun prefetchAutoReadWindow(fromPage: Int) {
        val pagesCount = _state.value.activePages(preferences.value.useDataSaver).size
        autoReadPrefetchJob?.cancel()
        autoReadPrefetchJob = viewModelScope.launch {
            for (offset in 1..2) {
                if (!_state.value.isAutoReadActive) break
                val target = fromPage + offset
                if (target < pagesCount && !_state.value.pageOcrResults.containsKey(target)) {
                    ensurePageScanned(target, showScanningIndicator = false)
                    delay(120.milliseconds)
                }
            }
        }
    }

    fun toggleAutoRead(
        pageIndex: Int = _state.value.currentPageIndex,
        startBubbleIndex: Int = 0,
        anchorYFraction: Float? = null
    ) {
        if (_state.value.isAutoReadActive) {
            stopSpeaking()
            return
        }
        val total = _state.value.activePages(preferences.value.useDataSaver).size
        val safePage = if (total > 0) pageIndex.coerceIn(0, total - 1) else pageIndex.coerceAtLeast(0)
        val safeBubble = if (anchorYFraction != null && startBubbleIndex < 0) -1 else startBubbleIndex.coerceAtLeast(0)

        autoAdvanceJob?.cancel()
        prefetchJob?.cancel()
        autoReadPrefetchJob?.cancel()
        autonomousAnalysisJob?.cancel()
        viewportReadyBubble.value = null
        ttsManager.stop()

        _state.value = _state.value.copy(
            isAutoReadActive = true,
            isContinuousAutoScroll = true,
            showOcrOverlay = true,
            currentPageIndex = safePage,
            activeTargetPage = safePage,
            activeTargetBubble = safeBubble,
            autoAdvanceCountdownSec = null,
            autoAdvanceTargetChapterTitle = null
        )
        startAutoReadFromPage(safePage, safeBubble, anchorYFraction)
    }

    private fun startAutoReadFromPage(
        startPageIndex: Int,
        initialBubbleIndex: Int = 0,
        initialAnchorFractionY: Float? = null
    ) {
        autoAdvanceJob?.cancel()
        autonomousAnalysisJob?.cancel()
        autoAdvanceJob = viewModelScope.launch {
            var pageIndex = startPageIndex
            var startBubble = initialBubbleIndex
            var pendingAnchorFractionY = initialAnchorFractionY

            while (_state.value.isAutoReadActive) {
                val prefs = preferences.value
                val pagesCount = _state.value.activePages(prefs.useDataSaver).size
                if (pageIndex >= pagesCount) {
                    handleEndOfChapterInAutoRead()
                    return@launch
                }

                if (pageIndex != _state.value.currentPageIndex) {
                    _state.value = _state.value.copy(currentPageIndex = pageIndex)
                    saveProgress(pageIndex)
                }

                prefetchAutoReadWindow(pageIndex)

                val showLoader = !_state.value.pageOcrResults.containsKey(pageIndex)
                val result = ensurePageScanned(pageIndex, showScanningIndicator = showLoader)
                if (!_state.value.isAutoReadActive) return@launch

                val blocks = result.getOrElse { emptyList() }
                if (blocks.isEmpty()) {
                    pendingAnchorFractionY = null
                    _state.value = _state.value.copy(
                        activeTargetPage = pageIndex,
                        activeTargetBubble = -1
                    )
                    val glidePauseMs = (850f / prefs.autoScrollSpeed.coerceIn(0.6f, 2.5f)).toLong().coerceIn(380L, 1250L)
                    delay(glidePauseMs.milliseconds)
                    pageIndex++
                    startBubble = 0
                    continue
                }

                val anchorFrac = pendingAnchorFractionY
                pendingAnchorFractionY = null
                val effectiveStartBubble = if (startBubble >= 0) {
                    startBubble.coerceIn(0, blocks.lastIndex)
                } else if (anchorFrac != null) {
                    val matchedIdx = blocks.indexOfFirst { blk ->
                        val h = blk.imageHeight.toFloat().coerceAtLeast(1f)
                        val centerFrac = ((blk.box.top + blk.box.bottom) / 2f) / h
                        val bottomFrac = blk.box.bottom / h
                        centerFrac >= (anchorFrac - 0.04f) || bottomFrac >= (anchorFrac + 0.02f)
                    }
                    if (matchedIdx >= 0) {
                        matchedIdx
                    } else {
                        // User already scrolled past the last dialogue bubble on this page -> advance cleanly
                        pageIndex++
                        startBubble = 0
                        continue
                    }
                } else {
                    0
                }

                val finishedPage = speakBubblesLockstep(
                    pageIndex = pageIndex,
                    blocks = blocks,
                    startBubbleIndex = effectiveStartBubble,
                    prefs = prefs
                )
                if (!finishedPage) return@launch

                pageIndex++
                startBubble = 0
            }
        }
    }

    private suspend fun speakBubblesLockstep(
        pageIndex: Int,
        blocks: List<OcrBlockItem>,
        startBubbleIndex: Int,
        prefs: UserPreferences
    ): Boolean {
        val detectedSpeakLang = LanguageDetector.detectPageLanguage(
            texts = blocks.map { it.originalText },
            chapterLangHint = resolvedChapterLangHint()
        )
        val useTranslatedSpeech = prefs.ttsReadTranslated && _state.value.showOcrOverlay
        val speakLang = if (useTranslatedSpeech) {
            if (detectedSpeakLang == prefs.targetTranslateLang.take(2).lowercase()) detectedSpeakLang
            else prefs.targetTranslateLang
        } else {
            detectedSpeakLang.takeIf { it != "und" } ?: resolvedChapterLangHint() ?: "id"
        }

        val safeStart = startBubbleIndex.coerceIn(0, blocks.size)
        var prevRole: SpeakerRole? = null

        for (bIdx in safeStart until blocks.size) {
            if (!_state.value.isAutoReadActive) return false

            val block = blocks[bIdx]

            // 1. Direct the scroll camera to bring (pageIndex, bIdx) into the reading zone
            _state.value = _state.value.copy(
                currentPageIndex = pageIndex,
                activeTargetPage = pageIndex,
                activeTargetBubble = bIdx
            )

            // 2. Wait until the bubble image is decoded AND inside the visible viewport before speaking
            if (_state.value.isContinuousAutoScroll) {
                withTimeoutOrNull(10_000L) {
                    viewportReadyBubble.first { readyPair ->
                        readyPair == (pageIndex to bIdx) ||
                            !_state.value.isContinuousAutoScroll ||
                            !_state.value.isAutoReadActive
                    }
                }
            }

            if (!_state.value.isAutoReadActive) return false

            // 3. Connected storytelling transition between consecutive bubbles (near-seamless on same speaker)
            if (prevRole != null) {
                val breathMs = if (prevRole == block.speakerRole) 0L else 20L
                delay(breathMs.milliseconds)
                if (!_state.value.isAutoReadActive) return false
            }

            // 4. Manga_Voice SFX sound & emphasis pulse integration inside Auto Read / Read Aloud
            val sfxMatch = ComicSfxEngine.classifyBlock(block)
            if (sfxMatch != null) {
                _state.value = _state.value.copy(activeSfxBadge = sfxMatch.category.badgeLabel)
                viewModelScope.launch {
                    ComicSfxEngine.playProceduralSfx(sfxMatch.category, sfxMatch.intensity)
                }
                if (sfxMatch.isPureSfx) {
                    delay(460.milliseconds)
                    _state.value = _state.value.copy(activeSfxBadge = null)
                    prevRole = block.speakerRole
                    continue
                }
            } else if (_state.value.activeSfxBadge != null) {
                _state.value = _state.value.copy(activeSfxBadge = null)
            }

            // Pre-fetch next bubble (or first bubble of next page) in background for gapless storytelling
            val upcomingBlock = blocks.getOrNull(bIdx + 1)
                ?: _state.value.pageOcrResults[pageIndex + 1]?.firstOrNull()
            if (upcomingBlock != null) {
                ttsManager.prefetchBubble(
                    block = upcomingBlock,
                    useTranslated = useTranslatedSpeech,
                    langCode = speakLang,
                    baseRate = prefs.ttsRate,
                    expressive = prefs.isExpressiveTtsEnabled()
                )
            }

            // 5. Speak strictly THIS single bubble on screen and await completion
            android.util.Log.i(
                "FhAutoRead",
                "Speaking page=$pageIndex bubble=$bIdx/${blocks.size} role=${block.speakerRole} rate=${prefs.ttsRate} chars=${block.narrativeText.ifBlank { block.translatedText }.length}"
            )
            var spoke = ttsManager.speakBubbleSuspend(
                pageIndex = pageIndex,
                bubbleIndex = bIdx,
                block = block,
                useTranslated = useTranslatedSpeech,
                langCode = speakLang,
                baseRate = prefs.ttsRate,
                expressive = prefs.isExpressiveTtsEnabled()
            )
            if (!spoke && _state.value.isAutoReadActive) {
                delay(220.milliseconds)
                spoke = ttsManager.speakBubbleSuspend(
                    pageIndex = pageIndex,
                    bubbleIndex = bIdx,
                    block = block,
                    useTranslated = useTranslatedSpeech,
                    langCode = speakLang,
                    baseRate = prefs.ttsRate,
                    expressive = prefs.isExpressiveTtsEnabled()
                )
            }
            if (!spoke) {
                android.util.Log.w("FhAutoRead", "TTS failed on page=$pageIndex bubble=$bIdx")
            }
            if (_state.value.activeSfxBadge != null) {
                _state.value = _state.value.copy(activeSfxBadge = null)
            }
            prevRole = block.speakerRole
        }

        _state.value = _state.value.copy(
            activeTargetPage = -1,
            activeTargetBubble = -1,
            activeSfxBadge = null
        )
        return true
    }

    private fun handleEndOfChapterInAutoRead() {
        val nextCh = nextChapter()
        if (nextCh != null) {
            triggerAutoNextChapter(
                nextCh = nextCh,
                keepScroll = true,
                keepAutoRead = true,
                delayMs = 1350L
            )
        } else {
            _state.value = _state.value.copy(
                isAutoReadActive = false,
                isContinuousAutoScroll = false,
                autoAdvanceCountdownSec = null,
                autoAdvanceTargetChapterTitle = null,
                statusMessage = "Semua chapter sudah selesai dibaca"
            )
        }
    }

    fun speakSingleLine(block: OcrBlockItem) {
        val prefs = preferences.value
        val useTranslated = prefs.ttsReadTranslated && _state.value.showOcrOverlay
        val lang = if (useTranslated) prefs.targetTranslateLang
        else (resolvedChapterLangHint() ?: "id")
        ttsManager.speakDialogueSequence(
            blocks = listOf(block),
            useTranslated = useTranslated,
            langCode = lang,
            baseRate = prefs.ttsRate
        )
    }

    fun cycleBubbleSpeakerRole(pageIndex: Int, bubbleIndex: Int) {
        val blocks = _state.value.pageOcrResults[pageIndex] ?: return
        val target = blocks.getOrNull(bubbleIndex) ?: return
        val roles = com.fh.multimedia.data.model.SpeakerRole.entries
        val nextRole = roles[(roles.indexOf(target.speakerRole) + 1) % roles.size]
        val updated = blocks.toMutableList().apply {
            this[bubbleIndex] = target.copy(speakerRole = nextRole)
        }
        _state.value = _state.value.copy(
            pageOcrResults = _state.value.pageOcrResults + (pageIndex to updated)
        )
        speakSingleLine(updated[bubbleIndex])
    }

    fun onChapterEndReached(fromContinuousAutoScroll: Boolean) {
        if (_state.value.isLoading || _state.value.isSpeakingModeActive) return
        if (autoAdvanceJob?.isActive == true && _state.value.autoAdvanceTargetChapterTitle != null) return

        val nextCh = nextChapter()
        if (nextCh == null) {
            if (fromContinuousAutoScroll) {
                _state.value = _state.value.copy(
                    isContinuousAutoScroll = false,
                    statusMessage = "Anda sudah di chapter terbaru"
                )
            }
            return
        }

        triggerAutoNextChapter(
            nextCh = nextCh,
            keepScroll = fromContinuousAutoScroll || _state.value.isContinuousAutoScroll,
            keepAutoRead = false,
            delayMs = 1350L
        )
    }

    private fun triggerAutoNextChapter(
        nextCh: Chapter,
        keepScroll: Boolean,
        keepAutoRead: Boolean = false,
        delayMs: Long = 1400L
    ) {
        autoAdvanceJob?.cancel()
        val label = "Ch. ${nextCh.chapter}"
        autoAdvanceJob = viewModelScope.launch {
            var remaining = delayMs
            while (remaining > 0) {
                _state.value = _state.value.copy(
                    autoAdvanceCountdownSec = remaining / 1000f,
                    autoAdvanceTargetChapterTitle = label
                )
                val step = minOf(150L, remaining)
                delay(step.milliseconds)
                remaining -= step
            }
            _state.value = _state.value.copy(
                autoAdvanceCountdownSec = null,
                autoAdvanceTargetChapterTitle = null
            )
            switchChapter(
                chapter = nextCh,
                keepAutoScroll = keepScroll,
                keepAutoRead = keepAutoRead
            )
        }
    }

    fun cancelAutoNextChapter() {
        if (_state.value.autoAdvanceTargetChapterTitle != null) {
            autoAdvanceJob?.cancel()
            viewportReadyBubble.value = null
            _state.value = _state.value.copy(
                autoAdvanceCountdownSec = null,
                autoAdvanceTargetChapterTitle = null,
                activeTargetPage = -1,
                activeTargetBubble = -1,
                isContinuousAutoScroll = false,
                isAutoReadActive = false
            )
        }
    }

    fun stopSpeaking() {
        autoAdvanceJob?.cancel()
        autoReadPrefetchJob?.cancel()
        viewportReadyBubble.value = null
        ttsManager.stop()
        _state.value = _state.value.copy(
            isAutoReadActive = false,
            isContinuousAutoScroll = false,
            activeTargetPage = -1,
            activeTargetBubble = -1,
            autoAdvanceCountdownSec = null,
            autoAdvanceTargetChapterTitle = null
        )
    }

    fun setTtsRate(rate: Float) {
        val clamped = rate.coerceIn(0.70f, 2.25f)
        ttsManager.setRate(clamped)
        viewModelScope.launch {
            prefsRepo.updatePreferences {
                it.copy(
                    ttsRate = clamped,
                    ttsRateCustomized = true
                )
            }
        }
    }

    fun adjustTtsRate(delta: Float) {
        val cur = preferences.value.ttsRate
        val rounded = round(((cur + delta).coerceIn(0.70f, 2.25f)) * 20f) / 20f
        setTtsRate(rounded)
    }

    fun setTtsPageDelay(delayMs: Long) {
        viewModelScope.launch {
            prefsRepo.updatePreferences { it.copy(ttsPageDelayMs = delayMs.coerceIn(800L, 3500L)) }
        }
    }

    fun toggleContinuousAutoScroll() {
        val next = !_state.value.isContinuousAutoScroll
        _state.value = _state.value.copy(isContinuousAutoScroll = next)
    }

    fun stopContinuousAutoScroll() {
        if (_state.value.isContinuousAutoScroll) {
            _state.value = _state.value.copy(isContinuousAutoScroll = false)
        }
    }

    fun adjustAutoScrollSpeed(delta: Float) {
        val current = preferences.value.autoScrollSpeed
        val step = when {
            delta > 0f && current >= 2.0f -> 0.5f
            delta < 0f && current > 2.0f -> -0.5f
            else -> delta
        }
        setAutoScrollSpeed(current + step)
    }

    fun setAutoScrollSpeed(speed: Float) {
        val clamped = (kotlin.math.round(speed * 4f) / 4f).coerceIn(0.25f, 8.0f)
        viewModelScope.launch {
            prefsRepo.updatePreferences { it.copy(autoScrollSpeed = clamped) }
        }
    }

    fun setTtsAutoAdvance(enabled: Boolean) {
        viewModelScope.launch {
            prefsRepo.updatePreferences { it.copy(ttsAutoAdvance = enabled) }
        }
    }

    fun setTtsReadTranslated(readTranslated: Boolean) {
        viewModelScope.launch {
            prefsRepo.updatePreferences { it.copy(ttsReadTranslated = readTranslated) }
        }
    }

    fun setKeepScreenOn(enabled: Boolean) {
        viewModelScope.launch {
            prefsRepo.updatePreferences { it.copy(keepScreenOn = enabled) }
        }
    }

    fun setReaderMode(mode: ReaderMode) {
        viewModelScope.launch {
            prefsRepo.updatePreferences { it.copy(readerMode = mode) }
        }
    }

    fun setDataSaver(enabled: Boolean) {
        viewModelScope.launch {
            prefsRepo.updatePreferences { it.copy(useDataSaver = enabled) }
        }
    }

    fun setOcrScript(script: OcrScript) {
        viewModelScope.launch {
            prefsRepo.updatePreferences { it.copy(ocrScript = script) }
            _state.value = _state.value.copy(pageOcrResults = emptyMap())
        }
    }

    fun setTargetLanguage(langCode: String) {
        viewModelScope.launch {
            prefsRepo.updatePreferences { it.copy(targetTranslateLang = langCode) }
            _state.value = _state.value.copy(pageOcrResults = emptyMap())
        }
    }

    private var autonomousAnalysisJob: kotlinx.coroutines.Job? = null
    private var autonomousChapterKey: String = ""

    /**
     * Continuously analyzes comic panels, character identities (Magi/Re-ID + Memory Hub),
     * and unbroken Hermes AI Storytelling scripts in the background whenever Hermes Autonomous
     * mode is active so Auto Read always has ready, cohesive storytelling narration.
     */
    fun ensureAutonomousAnalysisRunning(focusPage: Int = _state.value.currentPageIndex, forceRestart: Boolean = false) {
        val prefs = preferences.value
        if (!prefs.isHermesAutonomousEnabled()) return
        val st = _state.value
        if (st.isAutoReadActive) return
        val pages = st.activePages(prefs.useDataSaver)
        if (pages.isEmpty()) return
        val chapterId = st.currentChapter?.id ?: "chapter"
        if (!forceRestart && autonomousChapterKey == chapterId && autonomousAnalysisJob?.isActive == true) {
            return
        }
        autonomousAnalysisJob?.cancel()
        autonomousChapterKey = chapterId
        autonomousAnalysisJob = viewModelScope.launch {
            val safeFocus = focusPage.coerceIn(0, pages.lastIndex)
            val windowEnd = minOf(pages.lastIndex, safeFocus + 2)
            val orderedIndices = (safeFocus..windowEnd).toList()
            for (pageIdx in orderedIndices) {
                if (!preferences.value.isHermesAutonomousEnabled()) break
                val latestState = _state.value
                if (latestState.isAutoReadActive) break
                if (latestState.currentChapter?.id != chapterId) break
                if (latestState.pageOcrResults.containsKey(pageIdx)) continue
                ensurePageScanned(pageIdx, showScanningIndicator = false)
                delay(450.milliseconds)
            }
        }
    }

    fun clearStatusMessage() {
        _state.value = _state.value.copy(statusMessage = null)
    }

    fun nextChapter(): Chapter? {
        val curr = _state.value.currentChapter ?: return null
        val available = _state.value.chapters.filter { !it.isUnavailable || it.id == curr.id }
        val sortedAsc = available.sortedWith(
            compareBy<Chapter> { it.chapter.toDoubleOrNull() ?: Double.MAX_VALUE }
                .thenBy { it.publishAt }
                .thenBy { it.id }
        )

        val currNum = curr.chapter.toDoubleOrNull()
        if (currNum != null) {
            val higher = sortedAsc.filter { ch ->
                val n = ch.chapter.toDoubleOrNull()
                n != null && n > currNum + 0.0001
            }
            if (higher.isNotEmpty()) {
                val nextNum = higher.first().chapter.toDoubleOrNull()!!
                val sameNumCandidates = higher.filter { ch ->
                    val n = ch.chapter.toDoubleOrNull()
                    n != null && kotlin.math.abs(n - nextNum) < 0.0001
                }
                return sameNumCandidates.firstOrNull {
                    it.translatedLanguage.equals(curr.translatedLanguage, ignoreCase = true)
                } ?: sameNumCandidates.firstOrNull {
                    it.translatedLanguage.equals("id", ignoreCase = true)
                } ?: sameNumCandidates.first()
            }
        }

        val idx = sortedAsc.indexOfFirst { it.id == curr.id }
        return if (idx >= 0 && idx + 1 < sortedAsc.size) sortedAsc[idx + 1] else null
    }

    fun previousChapter(): Chapter? {
        val curr = _state.value.currentChapter ?: return null
        val available = _state.value.chapters.filter { !it.isUnavailable || it.id == curr.id }
        val sortedAsc = available.sortedWith(
            compareBy<Chapter> { it.chapter.toDoubleOrNull() ?: Double.MAX_VALUE }
                .thenBy { it.publishAt }
                .thenBy { it.id }
        )

        val currNum = curr.chapter.toDoubleOrNull()
        if (currNum != null) {
            val lower = sortedAsc.filter { ch ->
                val n = ch.chapter.toDoubleOrNull()
                n != null && n < currNum - 0.0001
            }
            if (lower.isNotEmpty()) {
                val prevNum = lower.last().chapter.toDoubleOrNull()!!
                val sameNumCandidates = lower.filter { ch ->
                    val n = ch.chapter.toDoubleOrNull()
                    n != null && kotlin.math.abs(n - prevNum) < 0.0001
                }
                return sameNumCandidates.firstOrNull {
                    it.translatedLanguage.equals(curr.translatedLanguage, ignoreCase = true)
                } ?: sameNumCandidates.firstOrNull {
                    it.translatedLanguage.equals("id", ignoreCase = true)
                } ?: sameNumCandidates.first()
            }
        }

        val idx = sortedAsc.indexOfFirst { it.id == curr.id }
        return if (idx > 0) sortedAsc[idx - 1] else null
    }

    override fun onCleared() {
        super.onCleared()
        autoAdvanceJob?.cancel()
        autoReadPrefetchJob?.cancel()
        autonomousAnalysisJob?.cancel()
        prefetchJob?.cancel()
        chapterLoadJob?.cancel()
        inFlightScans.clear()
        ttsManager.stop()
        ocrEngine.releaseHeavyMemory()
    }

    class Factory(
        private val mangaId: String,
        private val chapterId: String,
        private val initialPage: Int,
        private val repository: ComicRepository,
        private val prefsRepo: AppPreferencesRepository,
        private val ocrEngine: ComicOcrEngine,
        private val ttsManager: ComicTtsManager,
        private val llmNarrativeEngine: LlmNarrativeEngine
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return ReaderViewModel(
                mangaId, chapterId, initialPage, repository, prefsRepo, ocrEngine, ttsManager, llmNarrativeEngine
            ) as T
        }
    }
}
