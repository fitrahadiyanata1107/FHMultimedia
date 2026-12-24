package com.fh.multimedia.ai

import android.content.Context
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import com.fh.multimedia.data.model.OcrBlockItem
import com.fh.multimedia.data.model.SpeakerRole
import com.fh.multimedia.data.model.TtsEngineMode
import com.fh.multimedia.data.model.UserPreferences
import com.fh.multimedia.data.model.VoiceEmotion
import kotlin.math.abs
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import java.util.ArrayDeque
import java.util.Locale
import java.util.UUID
import kotlin.coroutines.resume

data class TtsUiState(
    val isInitialized: Boolean = false,
    val isSpeaking: Boolean = false,
    val activePageIndex: Int = -1,
    val activeBubbleIndex: Int = -1,
    val activeSpeakerLabel: String = "",
    val activeCharacterName: String = "",
    val activeEmotionLabel: String = "",
    val activeEngineLabel: String = "",
    val activeBubbleDurationMs: Long = 2000L,
    val availableVoices: List<Voice> = emptyList(),
    val selectedVoiceName: String? = null,
    val rate: Float = 1.0f,
    val pitch: Float = 1.0f
)

private data class QueuedSpeechItem(
    val pageIndex: Int,
    val bubbleIndex: Int,
    val role: SpeakerRole,
    val characterName: String = "",
    val emotion: VoiceEmotion = VoiceEmotion.NEUTRAL,
    val text: String,
    val voice: Voice?,
    val pitch: Float,
    val rate: Float,
    val volume: Float = 1.0f,
    val estimatedDurationMs: Long
)

/**
 * Multi-voice expressive Text-to-Speech manager for AI Comic Listen & Auto Read modes.
 * Supports both queue-based playback and strict 1-to-1 lockstep single-bubble speaking
 * so audio NEVER runs ahead of smooth comic scrolling.
 */
class ComicTtsManager(
    context: Context,
    okHttpClient: okhttp3.OkHttpClient? = null
) {

    private val _state = MutableStateFlow(TtsUiState())
    val state: StateFlow<TtsUiState> = _state.asStateFlow()

    private val mainScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val appContext = context.applicationContext
    val sherpaEngine = SherpaNeuralTtsEngine(appContext, okHttpClient)
    private val studioEngine = StudioCloudTtsEngine(appContext, okHttpClient)
    val sherpaState: StateFlow<SherpaUiState> get() = sherpaEngine.uiState

    @Volatile
    private var currentPrefs: UserPreferences = UserPreferences()
    private var activeNeuralJob: Job? = null
    private val rebindMutex = kotlinx.coroutines.sync.Mutex()
    private val failedVoiceNames = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()
    private var tts: TextToSpeech? = null
    private var onQueueCompleted: (() -> Unit)? = null
    private var onSingleUtteranceFinished: (() -> Unit)? = null
    @Volatile
    private var needsRebind: Boolean = false
    @Volatile
    private var lastUtteranceSucceeded: Boolean = false

    private val pendingQueue = ArrayDeque<QueuedSpeechItem>()
    private var currentItem: QueuedSpeechItem? = null
    private var previousSpokenRole: SpeakerRole? = null
    private var activeUtteranceId: String? = null
    private var queueSessionToken: Long = 0L
    private var pauseJob: Job? = null
    private var activeLocale: Locale = Locale("id", "ID")
    private var appliedVoiceName: String? = null

    init {
        bindTtsEngineSync(onBound = null)
    }

    private fun bindTtsEngineSync(onBound: ((Boolean) -> Unit)?) {
        runCatching { tts?.shutdown() }
        tts = null
        appliedVoiceName = null
        needsRebind = false
        val created = TextToSpeech(appContext) { status ->
            if (status == TextToSpeech.SUCCESS) {
                val engine = tts
                if (engine != null) {
                    val voices = runCatching {
                        engine.voices
                            ?.filter { !it.isNetworkConnectionRequired }
                            ?.sortedWith(
                                compareBy<Voice> { it.locale.displayLanguage }
                                    .thenBy { it.name }
                            ).orEmpty()
                            .ifEmpty {
                                engine.voices
                                    ?.filter { it.locale.language in setOf("id", "en") }
                                    ?.sortedBy { it.name }
                                    .orEmpty()
                            }
                    }.getOrDefault(emptyList())

                    val defaultVoice = voices.firstOrNull { it.locale.language == "id" }
                        ?: engine.defaultVoice
                        ?: voices.firstOrNull()

                    _state.value = _state.value.copy(
                        isInitialized = true,
                        availableVoices = voices,
                        selectedVoiceName = defaultVoice?.name
                    )
                    attachUtteranceListener(engine)
                    android.util.Log.i("AIComicTts", "TTS bound cleanly (voices=${voices.size})")
                    onBound?.invoke(true)
                } else {
                    onBound?.invoke(false)
                }
            } else {
                android.util.Log.w("AIComicTts", "TTS init failed status=$status")
                _state.value = _state.value.copy(isInitialized = false)
                needsRebind = true
                onBound?.invoke(false)
            }
        }
        tts = created
    }

    private suspend fun ensureTtsBoundAndReady(): TextToSpeech? {
        val current = tts
        if (current != null && _state.value.isInitialized && !needsRebind) {
            return current
        }
        rebindMutex.lock()
        try {
            val recheck = tts
            if (recheck != null && _state.value.isInitialized && !needsRebind) {
                return recheck
            }
            android.util.Log.i("AIComicTts", "Rebinding TextToSpeech engine (needsRebind=$needsRebind, init=${_state.value.isInitialized})")
            val boundOk = withTimeoutOrNull(5000L) {
                suspendCancellableCoroutine<Boolean> { cont ->
                    mainScope.launch {
                        bindTtsEngineSync { ok ->
                            if (cont.isActive) cont.resume(ok)
                        }
                    }
                }
            } ?: false
            return if (boundOk) tts else null
        } finally {
            rebindMutex.unlock()
        }
    }

    private fun attachUtteranceListener(engine: TextToSpeech) {
        engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {
                if (utteranceId == null || utteranceId != activeUtteranceId) return
                val item = currentItem ?: return
                _state.value = _state.value.copy(
                    isSpeaking = true,
                    activePageIndex = item.pageIndex,
                    activeBubbleIndex = item.bubbleIndex,
                    activeSpeakerLabel = item.role.label,
                    activeCharacterName = item.characterName.ifBlank { item.role.label },
                    activeEmotionLabel = item.emotion.label,
                    activeBubbleDurationMs = item.estimatedDurationMs
                )
            }

            override fun onDone(utteranceId: String?) {
                if (utteranceId == null || utteranceId != activeUtteranceId) return
                lastUtteranceSucceeded = true
                val singleCallback = onSingleUtteranceFinished
                if (singleCallback != null) {
                    onSingleUtteranceFinished = null
                    activeUtteranceId = null
                    currentItem = null
                    _state.value = _state.value.copy(
                        isSpeaking = false,
                        activePageIndex = -1,
                        activeBubbleIndex = -1,
                        activeSpeakerLabel = "",
                        activeCharacterName = "",
                        activeEmotionLabel = ""
                    )
                    mainScope.launch { singleCallback.invoke() }
                    return
                }

                val token = queueSessionToken
                val finishedRole = currentItem?.role
                pauseJob?.cancel()
                pauseJob = mainScope.launch {
                    advanceAfterBubble(token, finishedRole)
                }
            }

            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) {
                lastUtteranceSucceeded = false
                currentItem?.voice?.name?.let { failedVoiceNames.add(it) }
                handleUtteranceFailure(utteranceId)
            }

            override fun onError(utteranceId: String?, errorCode: Int) {
                android.util.Log.w("AIComicTts", "Utterance onError id=$utteranceId code=$errorCode")
                lastUtteranceSucceeded = false
                currentItem?.voice?.name?.let { failedVoiceNames.add(it) }
                if (errorCode == TextToSpeech.ERROR_SERVICE || errorCode == TextToSpeech.ERROR_NOT_INSTALLED_YET) {
                    needsRebind = true
                }
                handleUtteranceFailure(utteranceId)
            }
        })
    }

    /**
     * Speaks a single bubble with exact character voice/pitch/rate and suspends until finished.
     * Used by scroll-locked Auto Read / Read Aloud so speech only plays once the bubble is on screen.
     */
    suspend fun speakBubbleSuspend(
        pageIndex: Int,
        bubbleIndex: Int,
        block: OcrBlockItem,
        useTranslated: Boolean,
        langCode: String,
        baseRate: Float = _state.value.rate,
        expressive: Boolean = true
    ): Boolean {
        val raw = when {
            useTranslated && block.narrativeText.isNotBlank() -> block.narrativeText
            useTranslated && block.translatedText.isNotBlank() -> block.translatedText
            block.narrativeText.isNotBlank() -> block.narrativeText
            else -> block.originalText
        }
        val normalized = DialogueNormalizer.normalizeForSpeech(raw)
        if (normalized.isBlank()) return true
        val clean = if (expressive) formatExpressiveScriptSpeech(normalized, block.emotion) else normalized

        val isSeamlessFollowup = lastUtteranceSucceeded &&
            !_state.value.isSpeaking &&
            onSingleUtteranceFinished == null &&
            currentItem == null
        if (!isSeamlessFollowup) {
            cancelInternalQueueOnly()
        } else {
            queueSessionToken++
            pauseJob?.cancel()
            pauseJob = null
            pendingQueue.clear()
        }
        val token = ++queueSessionToken

        val wordCountEst = clean.split(Regex("\\s+")).size.coerceAtLeast(1)
        val neuralEstMs = ((wordCountEst / (2.4f * baseRate.coerceIn(0.70f, 2.25f))) * 1000f).toLong().coerceIn(700L, 12000L)

        // Tier 1 & Tier 2: Optional Studio Cloud Actor (Gemini / OpenAI / ElevenLabs) -> Offline Sherpa Neural VITS
        if (hasAdvancedEngineFor(langCode)) {
            val spokeNeural = trySpeakWithAdvancedEnginesSuspend(
                pageIndex = pageIndex,
                bubbleIndex = bubbleIndex,
                block = block,
                speechText = normalized,
                langCode = langCode,
                baseRate = baseRate,
                expressive = expressive,
                estDurationMs = neuralEstMs,
                expectedToken = token
            )
            if (spokeNeural) {
                return true
            }
            if (token != queueSessionToken) {
                return false
            }
        }

        var engine = ensureTtsBoundAndReady() ?: return false

        val langPrefix = langCode.lowercase().take(2)
        val locale = if (langPrefix == "id") Locale.forLanguageTag("id-ID") else Locale.forLanguageTag(langCode)
        activeLocale = locale

        val allVoices = _state.value.availableVoices.ifEmpty {
            runCatching { engine.voices?.toList().orEmpty() }.getOrDefault(emptyList())
        }
        val localeVoices = allVoices.filter {
            it.locale.language.equals(locale.language, ignoreCase = true)
        }
        val selectedVoice = pickVoiceForCharacter(block.speakerRole, block.characterName, localeVoices)

        val (rolePitch, roleRate, roleVol) = prosodyFor(
            role = block.speakerRole,
            emotion = if (expressive) block.emotion else VoiceEmotion.NEUTRAL,
            characterName = block.characterName,
            text = clean,
            baseRate = baseRate
        )
        val wordCount = clean.split(Regex("\\s+")).size.coerceAtLeast(1)
        val estDurationMs = ((wordCount / (2.4f * roleRate)) * 1000f).toLong().coerceIn(850L, 11500L)

        val item = QueuedSpeechItem(
            pageIndex = pageIndex,
            bubbleIndex = bubbleIndex,
            role = block.speakerRole,
            characterName = block.characterName.ifBlank { block.speakerRole.label },
            emotion = block.emotion,
            text = clean,
            voice = selectedVoice,
            pitch = rolePitch,
            rate = roleRate,
            volume = roleVol,
            estimatedDurationMs = estDurationMs
        )

        var spoken = speakItemOnceSuspend(engine, item, token, preferQueueAdd = isSeamlessFollowup, forceLocaleOnly = false)
        if (!spoken && token == queueSessionToken) {
            // Engine unbound mid-session or broken custom voice -> rebind & retry with safe locale default
            needsRebind = true
            appliedVoiceName = null
            engine = ensureTtsBoundAndReady() ?: return false
            spoken = speakItemOnceSuspend(engine, item, token, preferQueueAdd = false, forceLocaleOnly = true)
        }
        return spoken
    }

    private suspend fun speakItemOnceSuspend(
        engine: TextToSpeech,
        item: QueuedSpeechItem,
        token: Long,
        preferQueueAdd: Boolean,
        forceLocaleOnly: Boolean
    ): Boolean {
        val completed = withTimeoutOrNull(item.estimatedDurationMs + 8500L) {
            suspendCancellableCoroutine<Boolean> { cont ->
                if (token != queueSessionToken) {
                    if (cont.isActive) cont.resume(false)
                    return@suspendCancellableCoroutine
                }

                currentItem = item
                val uttId = "utt_${UUID.randomUUID()}"
                activeUtteranceId = uttId

                onSingleUtteranceFinished = {
                    if (cont.isActive) cont.resume(token == queueSessionToken && lastUtteranceSucceeded)
                }

                cont.invokeOnCancellation {
                    if (activeUtteranceId == uttId) {
                        onSingleUtteranceFinished = null
                        runCatching { engine.stop() }
                    }
                }

                val targetVoice = if (forceLocaleOnly) null else item.voice
                if (targetVoice != null) {
                    if (appliedVoiceName != targetVoice.name) {
                        val voiceResult = runCatching { engine.setVoice(targetVoice) }.getOrDefault(TextToSpeech.ERROR)
                        appliedVoiceName = if (voiceResult == TextToSpeech.SUCCESS) targetVoice.name else null
                        if (appliedVoiceName == null) {
                            applyLocaleFallback(engine, activeLocale)
                        }
                    }
                } else {
                    appliedVoiceName = null
                    applyLocaleFallback(engine, activeLocale)
                }

                engine.setPitch(item.pitch)
                engine.setSpeechRate(item.rate)

                _state.value = _state.value.copy(
                    isSpeaking = true,
                    activePageIndex = item.pageIndex,
                    activeBubbleIndex = item.bubbleIndex,
                    activeSpeakerLabel = item.role.label,
                    activeCharacterName = item.characterName,
                    activeEmotionLabel = item.emotion.label,
                    activeBubbleDurationMs = item.estimatedDurationMs
                )

                val params = Bundle().apply {
                    putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, item.volume)
                }
                val queueMode = if (preferQueueAdd) TextToSpeech.QUEUE_ADD else TextToSpeech.QUEUE_FLUSH
                android.util.Log.i(
                    "AIComicTts",
                    "speak() p=${item.pageIndex} b=${item.bubbleIndex} mode=$queueMode role=${item.role} text='${item.text.take(36)}'"
                )
                val enqueueStatus = runCatching {
                    engine.speak(item.text, queueMode, params, uttId)
                }.getOrDefault(TextToSpeech.ERROR)

                if (enqueueStatus == TextToSpeech.ERROR) {
                    android.util.Log.w("AIComicTts", "engine.speak returned ERROR for '${item.text.take(24)}'")
                    lastUtteranceSucceeded = false
                    onSingleUtteranceFinished = null
                    activeUtteranceId = null
                    currentItem = null
                    _state.value = _state.value.copy(
                        isSpeaking = false,
                        activePageIndex = -1,
                        activeBubbleIndex = -1,
                        activeSpeakerLabel = ""
                    )
                    if (cont.isActive) cont.resume(false)
                }
            }
        }
        if (completed == null) {
            android.util.Log.w("AIComicTts", "speakItemOnceSuspend timed out for '${item.text.take(24)}'")
            lastUtteranceSucceeded = false
            onSingleUtteranceFinished = null
            activeUtteranceId = null
            currentItem = null
            _state.value = _state.value.copy(
                isSpeaking = false,
                activePageIndex = -1,
                activeBubbleIndex = -1,
                activeSpeakerLabel = ""
            )
            return false
        }
        return completed
    }

    /**
     * Speaks a sequence of comic dialogue bubbles one-by-one (used for single-line preview or simple playback).
     */
    fun speakDialogueSequence(
        blocks: List<OcrBlockItem>,
        useTranslated: Boolean,
        langCode: String,
        pageIndex: Int = 0,
        baseRate: Float = _state.value.rate,
        onComplete: (() -> Unit)? = null
    ) {
        val advancedReady = hasAdvancedEngineFor(langCode)
        val engine = tts
        if (!advancedReady && (engine == null || !_state.value.isInitialized)) {
            onComplete?.invoke()
            return
        }

        val cleanItems = blocks.mapIndexedNotNull { idx, block ->
            val raw = when {
                useTranslated && block.narrativeText.isNotBlank() -> block.narrativeText
                useTranslated && block.translatedText.isNotBlank() -> block.translatedText
                block.narrativeText.isNotBlank() -> block.narrativeText
                else -> block.originalText
            }
            val clean = DialogueNormalizer.normalizeForSpeech(raw)
            if (clean.isBlank()) null else block to clean
        }

        if (cleanItems.isEmpty()) {
            onComplete?.invoke()
            return
        }

        cancelInternalQueueOnly()
        val token = ++queueSessionToken
        onQueueCompleted = onComplete

        if (advancedReady) {
            val expressive = currentPrefs.isExpressiveTtsEnabled()
            activeNeuralJob = mainScope.launch {
                try {
                    cleanItems.forEachIndexed { bubbleIdx, (block, speechText) ->
                        if (token != queueSessionToken) return@launch
                        cleanItems.getOrNull(bubbleIdx + 1)?.let { (nextBlock, nextText) ->
                            prefetchText(nextBlock, nextText, langCode, baseRate, expressive)
                        }
                        val wordCount = speechText.split(Regex("\\s+")).size.coerceAtLeast(1)
                        val estDurationMs = ((wordCount / (2.5f * baseRate.coerceIn(0.70f, 2.25f))) * 1000f).toLong().coerceIn(700L, 10000L)
                        val spokeNeural = trySpeakWithAdvancedEnginesSuspend(
                            pageIndex = pageIndex,
                            bubbleIndex = bubbleIdx,
                            block = block,
                            speechText = speechText,
                            langCode = langCode,
                            baseRate = baseRate,
                            expressive = expressive,
                            estDurationMs = estDurationMs,
                            expectedToken = token
                        )
                        if (!spokeNeural && token == queueSessionToken) {
                            // Fall back to Android Expressive TTS for this line without canceling activeNeuralJob
                            speakAndroidSingleLineSuspend(
                                pageIndex = pageIndex,
                                bubbleIndex = bubbleIdx,
                                block = block,
                                rawText = speechText,
                                langCode = langCode,
                                baseRate = baseRate,
                                expressive = expressive,
                                expectedToken = token
                            )
                        }
                    }
                    if (token == queueSessionToken) {
                        _state.value = _state.value.copy(
                            isSpeaking = false,
                            activePageIndex = -1,
                            activeBubbleIndex = -1,
                            activeSpeakerLabel = "",
                            activeCharacterName = "",
                            activeEmotionLabel = ""
                        )
                        val doneCb = onQueueCompleted
                        onQueueCompleted = null
                        doneCb?.invoke()
                    }
                } catch (_: CancellationException) {
                    // Normal cancellation
                }
            }
            return
        }

        val boundEngine = engine ?: run {
            onComplete?.invoke()
            return
        }

        val langPrefix = langCode.lowercase().take(2)
        val locale = if (langPrefix == "id") Locale.forLanguageTag("id-ID") else Locale.forLanguageTag(langCode)
        activeLocale = locale
        appliedVoiceName = null

        val allVoices = _state.value.availableVoices.ifEmpty {
            runCatching { boundEngine.voices?.toList().orEmpty() }.getOrDefault(emptyList())
        }
        val localeVoices = allVoices.filter {
            it.locale.language.equals(locale.language, ignoreCase = true)
        }

        cleanItems.forEachIndexed { bubbleIdx, (block, speechText) ->
            val (rolePitch, roleRate, roleVol) = prosodyFor(
                role = block.speakerRole,
                emotion = block.emotion,
                characterName = block.characterName,
                text = speechText,
                baseRate = baseRate
            )
            val wordCount = speechText.split(Regex("\\s+")).size.coerceAtLeast(1)
            val estDurationMs = ((wordCount / (2.5f * roleRate)) * 1000f).toLong().coerceIn(850L, 9500L)

            pendingQueue.addLast(
                QueuedSpeechItem(
                    pageIndex = pageIndex,
                    bubbleIndex = bubbleIdx,
                    role = block.speakerRole,
                    characterName = block.characterName.ifBlank { block.speakerRole.label },
                    emotion = block.emotion,
                    text = speechText,
                    voice = pickVoiceForCharacter(block.speakerRole, block.characterName, localeVoices),
                    pitch = rolePitch,
                    rate = roleRate,
                    volume = roleVol,
                    estimatedDurationMs = estDurationMs
                )
            )
        }

        speakNextInQueue(token)
    }

    fun speak(
        text: String,
        langCode: String = "id",
        rate: Float = _state.value.rate,
        pitch: Float = _state.value.pitch,
        onComplete: (() -> Unit)? = null
    ) {
        val clean = DialogueNormalizer.normalizeForSpeech(text)
        if (tts == null || clean.isEmpty() || !_state.value.isInitialized) return

        cancelInternalQueueOnly()
        val token = ++queueSessionToken
        onQueueCompleted = onComplete
        activeLocale = if (langCode.startsWith("id", ignoreCase = true)) Locale.forLanguageTag("id-ID") else Locale.forLanguageTag(langCode)
        appliedVoiceName = null

        pendingQueue.addLast(
            QueuedSpeechItem(
                pageIndex = 0,
                bubbleIndex = 0,
                role = SpeakerRole.NARRATOR,
                text = clean,
                voice = null,
                pitch = pitch.coerceIn(0.55f, 1.65f),
                rate = rate.coerceIn(0.70f, 2.25f),
                estimatedDurationMs = 2000L
            )
        )
        _state.value = _state.value.copy(rate = rate, pitch = pitch)
        speakNextInQueue(token)
    }

    private fun speakNextInQueue(expectedToken: Long) {
        if (expectedToken != queueSessionToken) return
        val engine = tts ?: return

        val next = pendingQueue.pollFirst()
        if (next == null) {
            finishQueue(expectedToken)
            return
        }

        currentItem = next
        val uttId = "utt_${UUID.randomUUID()}"
        activeUtteranceId = uttId

        val targetVoice = next.voice
        if (targetVoice != null) {
            if (appliedVoiceName != targetVoice.name) {
                val voiceResult = runCatching { engine.setVoice(targetVoice) }.getOrDefault(TextToSpeech.ERROR)
                appliedVoiceName = if (voiceResult == TextToSpeech.SUCCESS) targetVoice.name else null
                if (appliedVoiceName == null) {
                    applyLocaleFallback(engine, activeLocale)
                }
            }
        } else if (appliedVoiceName != null || previousSpokenRole == null) {
            appliedVoiceName = null
            applyLocaleFallback(engine, activeLocale)
        }

        engine.setPitch(next.pitch)
        engine.setSpeechRate(next.rate)

        _state.value = _state.value.copy(
            isSpeaking = true,
            activePageIndex = next.pageIndex,
            activeBubbleIndex = next.bubbleIndex,
            activeSpeakerLabel = next.role.label,
            activeCharacterName = next.characterName.ifBlank { next.role.label },
            activeEmotionLabel = next.emotion.label,
            activeBubbleDurationMs = next.estimatedDurationMs
        )

        val params = Bundle().apply {
            putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, next.volume)
        }
        val enqueueStatus = engine.speak(next.text, TextToSpeech.QUEUE_FLUSH, params, uttId)
        if (enqueueStatus == TextToSpeech.ERROR) {
            val finishedRole = next.role
            pauseJob?.cancel()
            pauseJob = mainScope.launch {
                advanceAfterBubble(expectedToken, finishedRole)
            }
        }
    }

    private suspend fun advanceAfterBubble(expectedToken: Long, finishedRole: SpeakerRole?) {
        if (expectedToken != queueSessionToken) return
        previousSpokenRole = finishedRole

        val nextPeek = pendingQueue.peekFirst()
        if (nextPeek == null) {
            finishQueue(expectedToken)
            return
        }

        val pauseMs = if (nextPeek.role == finishedRole) 150L else 280L
        delay(pauseMs)
        if (expectedToken == queueSessionToken) {
            speakNextInQueue(expectedToken)
        }
    }

    private fun handleUtteranceFailure(utteranceId: String?) {
        if (utteranceId != null && utteranceId != activeUtteranceId) return
        val singleCallback = onSingleUtteranceFinished
        if (singleCallback != null) {
            onSingleUtteranceFinished = null
            activeUtteranceId = null
            currentItem = null
            _state.value = _state.value.copy(
                isSpeaking = false,
                activePageIndex = -1,
                activeBubbleIndex = -1,
                activeSpeakerLabel = ""
            )
            mainScope.launch { singleCallback.invoke() }
            return
        }

        val token = queueSessionToken
        val finishedRole = currentItem?.role
        pauseJob?.cancel()
        pauseJob = mainScope.launch {
            advanceAfterBubble(token, finishedRole)
        }
    }

    private fun finishQueue(expectedToken: Long) {
        if (expectedToken != queueSessionToken) return
        activeUtteranceId = null
        currentItem = null
        previousSpokenRole = null
        _state.value = _state.value.copy(
            isSpeaking = false,
            activePageIndex = -1,
            activeBubbleIndex = -1,
            activeSpeakerLabel = ""
        )
        val callback = onQueueCompleted
        onQueueCompleted = null
        callback?.invoke()
    }

    private fun applyLocaleFallback(engine: TextToSpeech, locale: Locale) {
        val langResult = engine.setLanguage(locale)
        if (langResult == TextToSpeech.LANG_MISSING_DATA || langResult == TextToSpeech.LANG_NOT_SUPPORTED) {
            engine.language = Locale.US
        }
    }

    private fun pickVoiceForCharacter(
        role: SpeakerRole,
        characterName: String,
        localeVoices: List<Voice>
    ): Voice? {
        if (localeVoices.isEmpty()) return null

        val localVoices = localeVoices.filter { !it.isNetworkConnectionRequired && it.name !in failedVoiceNames }
        val pool = localVoices.ifEmpty { localeVoices.filter { it.name !in failedVoiceNames } }.ifEmpty { return null }

        val femaleHints = listOf("female", "woman", "idc", "ide", "idg", "sfg", "tpf", "iol", "#female", "f00", "f01", "f02")
        val maleHints = listOf("male", "man", "idd", "idf", "idh", "iom", "tpm", "gba", "#male", "m00", "m01", "m02")

        val femalePool = pool.filter { v ->
            val key = "${v.name} ${v.features.orEmpty().joinToString(" ")}".lowercase()
            femaleHints.any { it in key } && !key.contains("male-")
        }.ifEmpty { pool }

        val malePool = pool.filter { v ->
            val key = "${v.name} ${v.features.orEmpty().joinToString(" ")}".lowercase()
            maleHints.any { it in key } && !key.contains("female")
        }.ifEmpty { pool }

        val nameShift = abs(characterName.trim().lowercase().hashCode()) % 4
        return when (role) {
            SpeakerRole.ADULT_FEMALE -> femalePool[nameShift % femalePool.size]
            SpeakerRole.YOUNG_WOMAN -> femalePool[(1 + nameShift) % femalePool.size]
            SpeakerRole.CUTE_GIRL -> femalePool[(2 + nameShift) % femalePool.size]
            SpeakerRole.GIRL -> femalePool[(3 + nameShift) % femalePool.size]
            SpeakerRole.ELDER_FEMALE -> femalePool.last()
            SpeakerRole.ADULT_MALE -> malePool[nameShift % malePool.size]
            SpeakerRole.YOUNG_MAN -> malePool[(1 + nameShift) % malePool.size]
            SpeakerRole.VILLAIN_MALE -> malePool.last()
            SpeakerRole.BOY -> malePool[(2 + nameShift) % malePool.size]
            SpeakerRole.ELDER -> malePool[(3 + nameShift) % malePool.size]
            SpeakerRole.MONSTER -> malePool.first()
            SpeakerRole.SYSTEM_AI -> femalePool.first()
            SpeakerRole.NARRATOR -> femalePool.lastOrNull() ?: pool.first()
        }
    }

    private fun prosodyFor(
        role: SpeakerRole,
        emotion: VoiceEmotion,
        characterName: String,
        text: String,
        baseRate: Float
    ): Triple<Float, Float, Float> {
        var pitch = when (role) {
            SpeakerRole.MONSTER -> 0.50f
            SpeakerRole.ELDER -> 0.69f
            SpeakerRole.VILLAIN_MALE -> 0.72f
            SpeakerRole.ADULT_MALE -> 0.83f
            SpeakerRole.YOUNG_MAN -> 0.94f
            SpeakerRole.NARRATOR -> 0.97f
            SpeakerRole.SYSTEM_AI -> 1.03f
            SpeakerRole.ELDER_FEMALE -> 1.06f
            SpeakerRole.ADULT_FEMALE -> 1.16f
            SpeakerRole.YOUNG_WOMAN -> 1.27f
            SpeakerRole.BOY -> 1.36f
            SpeakerRole.CUTE_GIRL -> 1.39f
            SpeakerRole.GIRL -> 1.54f
        }
        var rate = when (role) {
            SpeakerRole.MONSTER -> baseRate * 0.78f
            SpeakerRole.ELDER -> baseRate * 0.84f
            SpeakerRole.ELDER_FEMALE -> baseRate * 0.86f
            SpeakerRole.VILLAIN_MALE -> baseRate * 0.90f
            SpeakerRole.NARRATOR -> baseRate * 0.93f
            SpeakerRole.ADULT_MALE -> baseRate * 0.97f
            SpeakerRole.ADULT_FEMALE -> baseRate * 0.99f
            SpeakerRole.YOUNG_MAN -> baseRate * 1.04f
            SpeakerRole.YOUNG_WOMAN -> baseRate * 1.04f
            SpeakerRole.SYSTEM_AI -> baseRate * 1.06f
            SpeakerRole.BOY -> baseRate * 1.08f
            SpeakerRole.CUTE_GIRL -> baseRate * 1.08f
            SpeakerRole.GIRL -> baseRate * 1.10f
        }
        var volume = 1.0f

        // Subtle distinct micro-timbre per named character so two same-archetype characters sound different
        if (characterName.isNotBlank() && role != SpeakerRole.NARRATOR && role != SpeakerRole.SYSTEM_AI) {
            val slot = (abs(characterName.lowercase().hashCode()) % 5) - 2 // -2..+2
            pitch += slot * 0.018f
        }

        // Expressive Emotion Script-to-Speech modulation for lifelike dramatic delivery
        when (emotion) {
            VoiceEmotion.EXCITED -> {
                pitch += 0.10f
                rate *= 1.09f
            }
            VoiceEmotion.TRIUMPHANT -> {
                pitch += 0.06f
                rate *= 0.96f
                volume = 1.0f
            }
            VoiceEmotion.ANGRY -> {
                pitch -= 0.11f
                rate *= 1.13f
                volume = 1.0f
            }
            VoiceEmotion.TERRIFIED -> {
                pitch += 0.14f
                rate *= 1.15f
                volume = 0.96f
            }
            VoiceEmotion.URGENT -> {
                pitch += 0.09f
                rate *= 1.14f
                volume = 0.98f
            }
            VoiceEmotion.SAD -> {
                pitch -= 0.09f
                rate *= 0.83f
                volume = 0.89f
            }
            VoiceEmotion.CRYING -> {
                pitch -= 0.06f
                rate *= 0.78f
                volume = 0.85f
            }
            VoiceEmotion.TENDER -> {
                pitch += 0.06f
                rate *= 0.88f
                volume = 0.92f
            }
            VoiceEmotion.WHISPER -> {
                pitch -= 0.07f
                rate *= 0.84f
                volume = 0.72f
            }
            VoiceEmotion.SARCASTIC -> {
                pitch -= 0.04f
                rate *= 0.91f
                volume = 0.95f
            }
            VoiceEmotion.MYSTERIOUS -> {
                pitch -= 0.12f
                rate *= 0.81f
                volume = 0.90f
            }
            VoiceEmotion.NEUTRAL -> Unit
        }

        val trimmed = text.trim()
        if (trimmed.endsWith("?!")) {
            pitch += 0.08f
            rate *= 1.05f
        } else if (trimmed.endsWith("?")) {
            pitch += 0.07f
        } else if (trimmed.endsWith("!")) {
            pitch += 0.05f
            rate *= 1.04f
        } else if (trimmed.contains("...")) {
            rate *= 0.90f
        }

        return Triple(pitch.coerceIn(0.45f, 1.80f), rate.coerceIn(0.70f, 2.25f), volume.coerceIn(0.65f, 1.0f))
    }

    /**
     * Shapes punctuation cadence for Android TTS so emotional pauses, sharp exclamations,
     * and hesitant dialogue sound naturally dramatic instead of flat monotone.
     */
    private fun formatExpressiveScriptSpeech(text: String, emotion: VoiceEmotion): String {
        var out = text.trim()
        if (out.isEmpty()) return out
        when (emotion) {
            VoiceEmotion.CRYING, VoiceEmotion.TERRIFIED -> {
                // Soften rushed sentences into slightly hesitant emotional phrasing
                out = out.replace(Regex("""^(Tolong|Maaf|Jangan|Kenapa|Aku)\s+""", RegexOption.IGNORE_CASE), "$1... ")
            }
            VoiceEmotion.ANGRY, VoiceEmotion.TRIUMPHANT -> {
                out = out.replace(Regex("""^(Sialan|Diam|Hancurkan|Rasakan|Mati)\s+""", RegexOption.IGNORE_CASE), "$1! ")
            }
            VoiceEmotion.MYSTERIOUS, VoiceEmotion.WHISPER -> {
                out = out.replace(Regex("""\s+dan\s+""", RegexOption.IGNORE_CASE), ", dan ")
            }
            VoiceEmotion.SARCASTIC -> {
                out = out.replace(Regex("""^(Oh|Hah|Cih|Tentu|Memangnya)\s+""", RegexOption.IGNORE_CASE), "$1, ")
            }
            else -> Unit
        }
        return out
    }

    fun previewExpressiveSample(role: SpeakerRole, emotion: VoiceEmotion, langCode: String = "id") {
        val sampleLine = when (emotion) {
            VoiceEmotion.ANGRY -> "Berani-beraninya kau menghalangi jalanku!"
            VoiceEmotion.TERRIFIED -> "Tolong... monster itu mendekat sangat cepat!"
            VoiceEmotion.TRIUMPHANT -> "Sekarang waktunya kita menangkan pertarungan ini!"
            VoiceEmotion.CRYING -> "Maaf... aku tidak sempat menyelamatkan mereka semua."
            VoiceEmotion.SAD -> "Andai saja waktu itu aku mengambil keputusan yang berbeda."
            VoiceEmotion.TENDER -> "Jangan khawatir lagi, semuanya akan baik-baik saja."
            VoiceEmotion.WHISPER -> "Sst, jangan bersuara, ada yang mengawasi kita dari atas."
            VoiceEmotion.URGENT -> "Awas di belakangmu! Cepat menghindar sekarang!"
            VoiceEmotion.SARCASTIC -> "Oh, hebat sekali rencanamu yang berantakan itu."
            VoiceEmotion.MYSTERIOUS -> "Ada rahasia gelap tersembunyi di balik gerbang itu."
            VoiceEmotion.EXCITED -> "Luar biasa! Kekuatan kita akhirnya bangkit!"
            VoiceEmotion.NEUTRAL -> "Halo, suara ekspresif FH Multimedia siap membacakan cerita."
        }
        val dummy = OcrBlockItem(
            id = "preview",
            originalText = sampleLine,
            translatedText = sampleLine,
            narrativeText = sampleLine,
            box = com.fh.multimedia.data.model.OcrBox(0f, 0f, 10f, 10f),
            imageWidth = 100,
            imageHeight = 100,
            speakerRole = role,
            emotion = emotion,
            characterName = role.label
        )
        speakDialogueSequence(listOf(dummy), useTranslated = true, langCode = langCode)
    }

    fun setRate(rate: Float) {
        val clamped = rate.coerceIn(0.70f, 2.25f)
        tts?.setSpeechRate(clamped)
        _state.value = _state.value.copy(rate = clamped)
    }

    fun prefetchBubble(
        block: OcrBlockItem,
        useTranslated: Boolean,
        langCode: String,
        baseRate: Float = _state.value.rate,
        expressive: Boolean = currentPrefs.isExpressiveTtsEnabled()
    ) {
        val raw = when {
            useTranslated && block.narrativeText.isNotBlank() -> block.narrativeText
            useTranslated && block.translatedText.isNotBlank() -> block.translatedText
            block.narrativeText.isNotBlank() -> block.narrativeText
            else -> block.originalText
        }
        val normalized = DialogueNormalizer.normalizeForSpeech(raw)
        if (normalized.isBlank()) return
        prefetchText(block, normalized, langCode, baseRate, expressive)
    }

    private fun prefetchText(
        block: OcrBlockItem,
        normalizedText: String,
        langCode: String,
        baseRate: Float,
        expressive: Boolean
    ) {
        val mode = currentPrefs.resolvedTtsEngineMode()
        val apiKey = currentPrefs.effectiveTtsCloudApiKey()
        if (!mode.requiresApiKey || apiKey.isBlank()) return
        val emotion = if (expressive) block.emotion else VoiceEmotion.NEUTRAL
        studioEngine.prefetch(
            mode = mode,
            apiKey = apiKey,
            elevenVoiceId = currentPrefs.resolvedElevenVoiceId(),
            text = normalizedText,
            role = block.speakerRole,
            emotion = emotion,
            langCode = langCode,
            speed = baseRate
        )
    }

    fun updatePreferences(prefs: UserPreferences) {
        val keyChanged = currentPrefs.effectiveTtsCloudApiKey() != prefs.effectiveTtsCloudApiKey() ||
            currentPrefs.resolvedTtsEngineMode() != prefs.resolvedTtsEngineMode()
        currentPrefs = prefs
        val targetRate = prefs.ttsRate.coerceIn(0.70f, 2.25f)
        if (_state.value.rate != targetRate) {
            tts?.setSpeechRate(targetRate)
            _state.value = _state.value.copy(rate = targetRate)
        }
        if (keyChanged) {
            studioEngine.clearQuotaCooldown()
        }
        if (prefs.resolvedTtsEngineMode() == TtsEngineMode.SYSTEM_EXPRESSIVE) {
            mainScope.launch {
                runCatching { sherpaEngine.release() }
            }
        }
    }

    suspend fun downloadSherpaModel(modelId: String): Result<Unit> = sherpaEngine.downloadModel(modelId)

    suspend fun deleteSherpaModel(modelId: String) = sherpaEngine.deleteModel(modelId)

    private suspend fun speakAndroidSingleLineSuspend(
        pageIndex: Int,
        bubbleIndex: Int,
        block: OcrBlockItem,
        rawText: String,
        langCode: String,
        baseRate: Float,
        expressive: Boolean,
        expectedToken: Long
    ) {
        if (expectedToken != queueSessionToken) return
        val engine = ensureTtsBoundAndReady() ?: return
        val clean = if (expressive) formatExpressiveScriptSpeech(rawText, block.emotion) else rawText
        val langPrefix = langCode.lowercase().take(2)
        val locale = if (langPrefix == "id") Locale.forLanguageTag("id-ID") else Locale.forLanguageTag(langCode)
        activeLocale = locale
        val allVoices = _state.value.availableVoices.ifEmpty {
            runCatching { engine.voices?.toList().orEmpty() }.getOrDefault(emptyList())
        }
        val localeVoices = allVoices.filter { it.locale.language.equals(locale.language, ignoreCase = true) }
        val selectedVoice = pickVoiceForCharacter(block.speakerRole, block.characterName, localeVoices)
        val (rolePitch, roleRate, roleVol) = prosodyFor(
            role = block.speakerRole,
            emotion = if (expressive) block.emotion else VoiceEmotion.NEUTRAL,
            characterName = block.characterName,
            text = clean,
            baseRate = baseRate
        )
        val wordCount = clean.split(Regex("\\s+")).size.coerceAtLeast(1)
        val estDurationMs = ((wordCount / (2.4f * roleRate)) * 1000f).toLong().coerceIn(850L, 11500L)
        val item = QueuedSpeechItem(
            pageIndex = pageIndex,
            bubbleIndex = bubbleIndex,
            role = block.speakerRole,
            characterName = block.characterName.ifBlank { block.speakerRole.label },
            emotion = block.emotion,
            text = clean,
            voice = selectedVoice,
            pitch = rolePitch,
            rate = roleRate,
            volume = roleVol,
            estimatedDurationMs = estDurationMs
        )
        speakItemOnceSuspend(engine, item, expectedToken, preferQueueAdd = false, forceLocaleOnly = false)
    }

    private fun hasAdvancedEngineFor(langCode: String): Boolean {
        val mode = currentPrefs.resolvedTtsEngineMode()
        if (mode == TtsEngineMode.SYSTEM_EXPRESSIVE) return false
        if (mode.requiresApiKey && currentPrefs.effectiveTtsCloudApiKey().isNotBlank()) return true
        return sherpaEngine.chooseBestDownloadedModel(currentPrefs.resolvedSherpaModelId(), langCode) != null
    }

    private suspend fun trySpeakWithAdvancedEnginesSuspend(
        pageIndex: Int,
        bubbleIndex: Int,
        block: OcrBlockItem,
        speechText: String,
        langCode: String,
        baseRate: Float,
        expressive: Boolean,
        estDurationMs: Long,
        expectedToken: Long
    ): Boolean {
        val mode = currentPrefs.resolvedTtsEngineMode()
        val emotion = if (expressive) block.emotion else VoiceEmotion.NEUTRAL

        suspend fun publishActive(engineLabel: String) {
            _state.value = _state.value.copy(
                isSpeaking = true,
                activePageIndex = pageIndex,
                activeBubbleIndex = bubbleIndex,
                activeSpeakerLabel = block.speakerRole.label,
                activeCharacterName = block.characterName.ifBlank { block.speakerRole.label },
                activeEmotionLabel = emotion.label,
                activeEngineLabel = engineLabel,
                activeBubbleDurationMs = estDurationMs
            )
        }

        // 1) Optional Pro Studio Cloud Actor (Gemini / OpenAI / ElevenLabs)
        if (mode.requiresApiKey) {
            val apiKey = currentPrefs.effectiveTtsCloudApiKey()
            if (apiKey.isNotBlank() && expectedToken == queueSessionToken) {
                publishActive(mode.label)
                val studioOk = studioEngine.speakSuspend(
                    mode = mode,
                    apiKey = apiKey,
                    elevenVoiceId = currentPrefs.resolvedElevenVoiceId(),
                    text = speechText,
                    role = block.speakerRole,
                    emotion = emotion,
                    langCode = langCode,
                    speed = baseRate
                )
                if (studioOk && expectedToken == queueSessionToken) {
                    lastUtteranceSucceeded = true
                    _state.value = _state.value.copy(
                        isSpeaking = false,
                        activePageIndex = -1,
                        activeBubbleIndex = -1,
                        activeSpeakerLabel = "",
                        activeCharacterName = "",
                        activeEmotionLabel = ""
                    )
                    return true
                }
            }
        }

        // 2) Free Offline Neural VITS/Piper Engine (Sherpa-ONNX)
        if (expectedToken == queueSessionToken) {
            val modelId = sherpaEngine.chooseBestDownloadedModel(currentPrefs.resolvedSherpaModelId(), langCode)
            if (modelId != null) {
                publishActive("Neural Offline ($modelId)")
                val sherpaOk = sherpaEngine.speakSuspend(
                    text = speechText,
                    modelId = modelId,
                    role = block.speakerRole,
                    emotion = emotion,
                    speed = baseRate,
                    expressive = expressive
                )
                if (sherpaOk && expectedToken == queueSessionToken) {
                    lastUtteranceSucceeded = true
                    _state.value = _state.value.copy(
                        isSpeaking = false,
                        activePageIndex = -1,
                        activeBubbleIndex = -1,
                        activeSpeakerLabel = "",
                        activeCharacterName = "",
                        activeEmotionLabel = ""
                    )
                    return true
                }
            }
        }

        return false
    }

    private fun cancelInternalQueueOnly() {
        queueSessionToken++
        lastUtteranceSucceeded = false
        activeNeuralJob?.cancel()
        activeNeuralJob = null
        sherpaEngine.stop()
        studioEngine.stop()
        pauseJob?.cancel()
        pauseJob = null
        pendingQueue.clear()
        currentItem = null
        activeUtteranceId = null
        previousSpokenRole = null
        onQueueCompleted = null
        onSingleUtteranceFinished?.let { cb ->
            onSingleUtteranceFinished = null
            cb.invoke()
        }
        val stopOk = runCatching { tts?.stop() }.getOrDefault(TextToSpeech.ERROR)
        if (stopOk == TextToSpeech.ERROR) {
            needsRebind = true
        }
    }

    fun stop() {
        cancelInternalQueueOnly()
        _state.value = _state.value.copy(
            isSpeaking = false,
            activePageIndex = -1,
            activeBubbleIndex = -1,
            activeSpeakerLabel = ""
        )
    }

    fun shutdown() {
        stop()
        mainScope.cancel()
        tts?.shutdown()
        tts = null
        CoroutineScope(Dispatchers.IO).launch {
            runCatching { sherpaEngine.release() }
        }
    }
}
