package com.fh.multimedia.ai

import android.graphics.Bitmap
import android.util.Log
import com.fh.multimedia.data.model.LlmProvider
import com.fh.multimedia.data.model.OcrBlockItem
import com.fh.multimedia.data.model.SpeakerRole
import com.fh.multimedia.data.model.UserPreferences
import com.fh.multimedia.data.model.VoiceEmotion
import com.google.gson.Gson
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

data class NovelNarrativeSegment(
    val paragraphIndex: Int,
    val segmentIndex: Int,
    val text: String,
    val speakerRole: SpeakerRole,
    val characterName: String,
    val emotion: VoiceEmotion
)

/**
 * Large Language Model (LLM) Reasoning & Narrative Engine + Visual Comic Panel Character Reasoner.
 *
 * Dual-tier execution:
 * 1) Cloud Multimodal Vision & Reasoning LLM (Google Gemini Vision, OpenAI, Groq, OpenRouter, or local Ollama)
 *    when configured in Preferences: inspects actual drawn characters in comic panels + dialogue/novel narrative
 *    context to cast multiple vivid character voices, emotions, and natural human-sounding narration.
 * 2) Zero-Key Hybrid On-Device AI Reasoner (always active fallback & offline mode): fuses ComicVisualCharacterAnalyzer
 *    bitmap cues (bubble tail direction pointing at character, pastel/warm female vs cool/dark male portrait tones,
 *    jagged burst vs thought cloud vs dark monster balloons) with multi-turn scene cast memory, gender/archetype cues,
 *    and narrative quote/narration segmentation for Comics & Novels.
 */
class LlmNarrativeEngine(
    private val okHttpClient: OkHttpClient,
    private val localHermesAiEngine: LocalHermesAiEngine? = null
) {
    private val gson = Gson()
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()
    private val llmClient by lazy {
        okHttpClient.newBuilder()
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(32, TimeUnit.SECONDS)
            .callTimeout(36, TimeUnit.SECONDS)
            .build()
    }

    // Recent character memory per comic/novel chapter so voice casting stays consistent across pages/paragraphs
    private val chapterCastMemory = ConcurrentHashMap<String, MutableList<Pair<String, SpeakerRole>>>()

    val hermesUiState: kotlinx.coroutines.flow.StateFlow<HermesEngineUiState>?
        get() = localHermesAiEngine?.state

    fun syncAutonomousMode(enabled: Boolean) {
        localHermesAiEngine?.setAutonomousAgentActive(enabled)
    }

    fun notifyAutonomousScanned(comicTitle: String, pageIndex: Int, castCount: Int) {
        localHermesAiEngine?.notifyAutonomousPageAnalyzed(comicTitle, pageIndex, castCount)
    }

    /**
     * Rescue Vision-LLM OCR via local Ollama (`ceodaniyal/local-llm-ocr-ollama` pattern)
     * when on-device OCR missed stylized/blurry comic panels while `OLLAMA_VISION` is enabled.
     */
    suspend fun extractComicBlocksWithOllamaVision(
        bitmap: Bitmap?,
        pageIndex: Int,
        prefs: UserPreferences
    ): List<OcrBlockItem> = withContext(Dispatchers.IO) {
        if (bitmap == null || prefs.resolvedLlmProvider() != LlmProvider.OLLAMA_VISION) return@withContext emptyList()
        val lines = OllamaVisionOcrEngine.extractComicLinesWithVision(
            okHttpClient = okHttpClient,
            bitmap = bitmap,
            baseUrl = prefs.llmBaseUrl,
            model = prefs.llmModel.ifBlank { "qwen2.5vl:3b" }
        )
        if (lines.isEmpty()) return@withContext emptyList()
        val w = bitmap.width.coerceAtLeast(100)
        val h = bitmap.height.coerceAtLeast(100)
        val stepH = h.toFloat() / lines.size.coerceAtLeast(1)
        lines.mapIndexed { idx, txt ->
            val top = idx * stepH
            OcrBlockItem(
                id = "ollama_${pageIndex}_$idx",
                originalText = txt,
                box = com.fh.multimedia.data.model.OcrBox(
                    left = w * 0.08f,
                    top = (top + 6f).coerceIn(0f, h.toFloat() - 20f),
                    right = w * 0.92f,
                    bottom = (top + stepH - 6f).coerceIn(top + 12f, h.toFloat())
                ),
                imageWidth = w,
                imageHeight = h
            )
        }
    }

    suspend fun enhanceComicPageNarrative(
        comicTitle: String,
        chapterKey: String,
        pageIndex: Int,
        bitmap: Bitmap?,
        blocks: List<OcrBlockItem>,
        targetLang: String,
        prefs: UserPreferences,
        rightToLeft: Boolean = false
    ): List<OcrBlockItem> = withContext(Dispatchers.Default) {
        if (blocks.isEmpty()) return@withContext blocks
        if (!prefs.isLlmNarrativeEnabled()) return@withContext blocks

        val visuals = if (bitmap != null) {
            ComicVisualCharacterAnalyzer.analyzePanelCharacters(bitmap, blocks, rightToLeft = rightToLeft)
        } else {
            emptyList()
        }
        val seriesKey = comicTitle.trim().lowercase().ifBlank { chapterKey.substringBefore("_") }

        // First run rich Hybrid Visual + Re-ID + Narrative Reasoning + Memory Hub locally
        val hybridBlocks = applyHybridComicReasoning(
            seriesKey = seriesKey,
            chapterKey = chapterKey,
            pageIndex = pageIndex,
            blocks = blocks,
            visuals = visuals,
            targetLang = targetLang
        )

        // Check if external Cloud Multimodal Vision / Reasoning LLM is enabled & configured
        val provider = prefs.resolvedLlmProvider()
        val canCallCloud = when (provider) {
            LlmProvider.LOCAL_HERMES_LLM, LlmProvider.ON_DEVICE_HYBRID -> false
            LlmProvider.FREE_OPENSOURCE_AI -> true
            LlmProvider.OLLAMA_VISION -> true
            LlmProvider.GEMINI -> prefs.llmApiKey.isNotBlank()
            LlmProvider.OPENAI_COMPATIBLE -> prefs.llmApiKey.isNotBlank() || prefs.llmBaseUrl.contains("127.0.0.1") ||
                prefs.llmBaseUrl.contains("192.168.") || prefs.llmBaseUrl.contains("localhost")
        }

        val postCloudBlocks = if (!canCallCloud) {
            hybridBlocks
        } else {
            val cloudEnhanced = withContext(Dispatchers.IO) {
                runCatching {
                    requestCloudComicVisionCast(
                        comicTitle = comicTitle,
                        chapterKey = chapterKey,
                        pageIndex = pageIndex,
                        bitmap = bitmap,
                        blocks = hybridBlocks,
                        visuals = visuals,
                        targetLang = targetLang,
                        prefs = prefs
                    )
                }.onFailure { err ->
                    Log.w("AIComicLLM", "Cloud Vision LLM fallback to Hybrid: ${err.message}")
                }.getOrNull()
            }
            cloudEnhanced ?: hybridBlocks
        }

        // Local Hermes AI Storytelling & Language Refinement (heavy focus on character voice + storytelling flow)
        val finalBlocks = if (localHermesAiEngine != null &&
            (provider == LlmProvider.LOCAL_HERMES_LLM || provider == LlmProvider.ON_DEVICE_HYBRID)
        ) {
            localHermesAiEngine.refineComicStorytellingFlow(
                comicTitle = comicTitle,
                chapterKey = chapterKey,
                pageIndex = pageIndex,
                blocks = postCloudBlocks,
                visuals = visuals,
                targetLang = targetLang
            )
        } else {
            postCloudBlocks
        }

        // Persist characters & Magi-style dialogue transcript into Memory Hub (Mimirs-Memory-Hub pattern)
        val turns = mutableListOf<TranscriptTurn>()
        finalBlocks.forEachIndexed { idx, blk ->
            val v = visuals.getOrNull(idx)
            val memNode = CharacterMemoryHub.upsertCharacterMemory(
                seriesKey = seriesKey,
                suggestedName = blk.characterName,
                role = blk.speakerRole,
                emotion = blk.emotion,
                embedding = v?.faceBodyEmbedding ?: FloatArray(0),
                visualSummary = blk.visualCue,
                spokenLine = blk.narrativeText.ifBlank { blk.translatedText.ifBlank { blk.originalText } }
            )
            turns += TranscriptTurn(
                pageIndex = pageIndex,
                panelIndex = v?.panelIndex ?: 0,
                clusterId = memNode.clusterId,
                characterName = blk.characterName.ifBlank { blk.speakerRole.label },
                role = blk.speakerRole,
                emotion = blk.emotion,
                text = blk.narrativeText.ifBlank { blk.translatedText.ifBlank { blk.originalText } }
            )
        }
        CharacterMemoryHub.recordTranscriptTurns(chapterKey, turns)
        updateChapterCastMemory(chapterKey, finalBlocks.map { it.characterName to it.speakerRole })
        val totalCast = CharacterMemoryHub.getAllCastSummary(seriesKey, maxCast = 30).size
        localHermesAiEngine?.notifyAutonomousPageAnalyzed(
            comicTitle = comicTitle.ifBlank { "Komik" },
            pageIndex = pageIndex,
            detectedCastCount = totalCast
        )
        finalBlocks
    }

    suspend fun buildNovelNarrativePlan(
        novelTitle: String,
        chapterKey: String,
        paragraphs: List<String>,
        startIndex: Int,
        windowSize: Int,
        langCode: String,
        prefs: UserPreferences
    ): Map<Int, List<NovelNarrativeSegment>> = withContext(Dispatchers.Default) {
        if (paragraphs.isEmpty()) return@withContext emptyMap()
        val safeStart = startIndex.coerceIn(0, paragraphs.size - 1)
        val safeEnd = (safeStart + windowSize).coerceAtMost(paragraphs.size)
        val slice = paragraphs.subList(safeStart, safeEnd)

        val hybridMap = buildHybridNovelSegments(
            chapterKey = chapterKey,
            paragraphs = slice,
            startOffset = safeStart,
            precedingContext = paragraphs.subList((safeStart - 3).coerceAtLeast(0), safeStart)
        )

        if (!prefs.isLlmNarrativeEnabled()) return@withContext hybridMap

        val provider = prefs.resolvedLlmProvider()
        val canCallCloud = when (provider) {
            LlmProvider.LOCAL_HERMES_LLM, LlmProvider.ON_DEVICE_HYBRID -> false
            LlmProvider.FREE_OPENSOURCE_AI -> true
            LlmProvider.OLLAMA_VISION -> true
            LlmProvider.GEMINI -> prefs.llmApiKey.isNotBlank()
            LlmProvider.OPENAI_COMPATIBLE -> prefs.llmApiKey.isNotBlank() || prefs.llmBaseUrl.contains("127.0.0.1") ||
                prefs.llmBaseUrl.contains("192.168.") || prefs.llmBaseUrl.contains("localhost")
        }
        if (!canCallCloud) return@withContext hybridMap

        val cloudMap = withContext(Dispatchers.IO) {
            runCatching {
                requestCloudNovelReasoning(
                    novelTitle = novelTitle,
                    chapterKey = chapterKey,
                    slice = slice,
                    startOffset = safeStart,
                    langCode = langCode,
                    prefs = prefs
                )
            }.onFailure { err ->
                Log.w("AIComicLLM", "Cloud Novel LLM fallback to Hybrid: ${err.message}")
            }.getOrNull()
        }
        cloudMap ?: hybridMap
    }

    // ==================== Layer 1: Hybrid On-Device Visual + Reasoning Narrative Engine ====================

    private fun applyHybridComicReasoning(
        seriesKey: String,
        chapterKey: String,
        pageIndex: Int,
        blocks: List<OcrBlockItem>,
        visuals: List<VisualBubbleContext>,
        targetLang: String
    ): List<OcrBlockItem> {
        val prevCast = chapterCastMemory[chapterKey].orEmpty()
        var activeMale: SpeakerRole = prevCast.lastOrNull { isMaleRole(it.second) }?.second ?: SpeakerRole.YOUNG_MAN
        var activeFemale: SpeakerRole = prevCast.lastOrNull { isFemaleRole(it.second) }?.second ?: SpeakerRole.YOUNG_WOMAN
        var lastSpeakerRole: SpeakerRole = prevCast.lastOrNull()?.second ?: SpeakerRole.NARRATOR
        var activeFemaleName = prevCast.lastOrNull { isFemaleRole(it.second) }?.first?.ifBlank { "Karakter Wanita" } ?: "Karakter Wanita"
        var activeMaleName = prevCast.lastOrNull { isMaleRole(it.second) }?.first?.ifBlank { "Karakter Pria" } ?: "Karakter Pria"
        val panelTailSlotCast = mutableMapOf<String, Pair<SpeakerRole, String>>()
        val intraPageClusterCast = mutableMapOf<Int, Pair<SpeakerRole, String>>()
        var lastPanelIdx = -1

        return blocks.mapIndexed { idx, block ->
            val vis = visuals.getOrNull(idx)
            val panelIdx = vis?.panelIndex ?: ((block.box.top + block.box.bottom) * 0.5f / (block.imageHeight.coerceAtLeast(100) * 0.26f)).toInt()
            if (lastPanelIdx != -1 && panelIdx != lastPanelIdx) {
                panelTailSlotCast.clear()
            }
            lastPanelIdx = panelIdx

            val displayText = block.translatedText.ifBlank { block.originalText }
            val low = "${block.originalText} $displayText".lowercase()

            // 1. Determine precise emotion & delivery style
            val emotion = inferEmotion(low, displayText, vis)

            // 2. Magi + ReID + Tail Resolution (1 bubble = 1 single consistent character identity)
            val tailSlotKey = vis?.pointedRegionSlot
            val clusterId = vis?.clusterIndex ?: -1
            val clusterMatch = if (clusterId >= 0) intraPageClusterCast[clusterId] else null
            val reidSeriesMatch = if (vis != null && vis.faceBodyEmbedding.isNotEmpty() && !vis.isRectangularCaption) {
                CharacterMemoryHub.findBestMatchingCharacter(
                    seriesKey = seriesKey,
                    embedding = vis.faceBodyEmbedding,
                    minSimilarity = 0.83f
                )?.let { it.speakerRole to it.displayName }
            } else null

            val rememberedTailSpeaker = if (tailSlotKey != null && vis.tailDirection != BubbleTailDirection.NONE) {
                panelTailSlotCast[tailSlotKey]
            } else null

            val isCaptionOrSystem = vis?.isRectangularCaption == true ||
                (block.originalText.trim().startsWith("[") && block.originalText.trim().endsWith("]"))

            val (role, charName) = when {
                !isCaptionOrSystem && rememberedTailSpeaker != null -> rememberedTailSpeaker
                !isCaptionOrSystem && clusterMatch != null -> clusterMatch
                !isCaptionOrSystem && reidSeriesMatch != null -> reidSeriesMatch
                else -> resolveComicCharacterRole(
                    idx = idx,
                    total = blocks.size,
                    low = low,
                    rawOriginal = block.originalText,
                    displayText = displayText,
                    baseRole = block.speakerRole,
                    vis = vis,
                    emotion = emotion,
                    activeMale = activeMale,
                    activeFemale = activeFemale,
                    lastSpeakerRole = lastSpeakerRole,
                    activeFemaleName = activeFemaleName,
                    activeMaleName = activeMaleName
                )
            }

            if (role != SpeakerRole.NARRATOR && role != SpeakerRole.SYSTEM_AI) {
                if (tailSlotKey != null && vis?.tailDirection != BubbleTailDirection.NONE) {
                    panelTailSlotCast[tailSlotKey] = role to charName
                }
                if (clusterId >= 0 && !intraPageClusterCast.containsKey(clusterId)) {
                    intraPageClusterCast[clusterId] = role to charName
                }
            }

            when {
                isFemaleRole(role) -> {
                    activeFemale = role
                    if (charName.isNotBlank()) activeFemaleName = charName
                    lastSpeakerRole = role
                }
                isMaleRole(role) -> {
                    activeMale = role
                    if (charName.isNotBlank()) activeMaleName = charName
                    lastSpeakerRole = role
                }
                role == SpeakerRole.MONSTER || role == SpeakerRole.ELDER -> {
                    lastSpeakerRole = role
                }
            }

            // 3. Humanize text specifically for continuous, flowing storytelling speech without altering original meaning
            val prevDisplayText = if (idx > 0) blocks[idx - 1].let { it.translatedText.ifBlank { it.originalText } } else ""
            val nextDisplayText = if (idx + 1 < blocks.size) blocks[idx + 1].let { it.translatedText.ifBlank { it.originalText } } else ""
            val narrativeLine = craftContinuousStorytellingLine(
                rawText = displayText,
                prevText = prevDisplayText,
                nextText = nextDisplayText,
                role = role,
                prevRole = if (idx > 0) lastSpeakerRole else null,
                emotion = emotion,
                targetLang = targetLang
            )

            block.copy(
                speakerRole = role,
                emotion = emotion,
                characterName = charName.ifBlank { role.label },
                narrativeText = narrativeLine,
                visualCue = vis?.visualCueText.orEmpty()
            )
        }
    }

    private fun resolveComicCharacterRole(
        idx: Int,
        total: Int,
        low: String,
        rawOriginal: String,
        displayText: String,
        baseRole: SpeakerRole,
        vis: VisualBubbleContext?,
        emotion: VoiceEmotion,
        activeMale: SpeakerRole,
        activeFemale: SpeakerRole,
        lastSpeakerRole: SpeakerRole,
        activeFemaleName: String,
        activeMaleName: String
    ): Pair<SpeakerRole, String> {
        val trimOrig = rawOriginal.trim()
        val isBracketSystem = (trimOrig.startsWith("[") && trimOrig.endsWith("]")) ||
            Regex("\\b(system|status|skill|quest|level up|hp|mp|warning|notif|peringatan sistem)\\b").containsMatchIn(low)
        if (isBracketSystem && (vis?.isRectangularCaption != false || trimOrig.startsWith("["))) {
            return SpeakerRole.SYSTEM_AI to "Sistem"
        }

        if (vis?.isRectangularCaption == true && !low.contains("?") && !low.contains("!") &&
            !Regex("\\b(aku|saya|kau|kamu|tolong|hebat|kenapa)\\b").containsMatchIn(low)
        ) {
            return SpeakerRole.NARRATOR to "Narator"
        }

        if (baseRole == SpeakerRole.MONSTER || (vis != null && vis.monsterVisualScore >= 0.55f)) {
            return SpeakerRole.MONSTER to "Monster / Iblis"
        }

        // Explicit elder female vs elder male
        if (Regex("\\b(nenek|eyang putri|grandma|grandmother|bu tua|tabib wanita)\\b").containsMatchIn(low)) {
            return SpeakerRole.ELDER_FEMALE to "Nenek"
        }
        if (baseRole == SpeakerRole.ELDER) {
            return SpeakerRole.ELDER to "Tetua"
        }

        // Child Girl / Boy cues
        if (baseRole == SpeakerRole.GIRL || Regex("\\b(gadis kecil|adik perempuan|onii-chan|onee-chan|little girl|kyaa+)\\b").containsMatchIn(low)) {
            return SpeakerRole.GIRL to "Anak Perempuan"
        }
        if (baseRole == SpeakerRole.BOY || Regex("\\b(anak kecil|bocah|adik laki|little boy|mommy|daddy)\\b").containsMatchIn(low)) {
            return SpeakerRole.BOY to "Anak Laki-laki"
        }

        // Rich textual gender / archetype markers
        val strongFemaleText = Regex(
            """\b(nona|putri|ratu|permaisuri|dewi|ibu|mama|bunda|kakak perempuan|mbak|wanita|gadis|perempuan|cewek|suamiku|nona muda|princess|queen|lady|miss|her highness|onee-sama|sensei wanita)\b"""
        ).containsMatchIn(low) || Regex("""\b(iya nih|aduh|ih|ihh|ya ampun|masa sih|beneran nih|hihi|kyaa)\b""").containsMatchIn(low)

        val cuteGirlText = Regex("""\b(lucu|imut|cantik|kawaii|hehehe|ihh|malu|kyaa|manis banget|yatta|hore)\b""").containsMatchIn(low)
        val matureFemaleText = Regex("""\b(ratu|permaisuri|nona besar|ibu|mama|nyonya|madam|lady|dewi|command)\b""").containsMatchIn(low)

        val strongVillainText = Regex(
            """\b(hahaha|kuahaha|bwahaha|mati kau|hancurkan|serangga|manusia lemah|bodoh|sampah|tunduk|berlututlah|tuanku kegelapan)\b"""
        ).containsMatchIn(low) && (vis?.isDarkSinisterBubble == true || vis?.isJaggedBurst == true || low.contains("!"))

        val strongMaleText = Regex(
            """\b(gue|gw|bro|bang|bung|pangeran|raja|komandan|kapten|ksatria|pendekar|pedangku|pria|lelaki|istriku|sir|king|lord|commander|captain)\b"""
        ).containsMatchIn(low)

        // Direct visual character analysis from comic artwork around bubble tail!
        val visFem = vis?.femaleVisualScore ?: 0f
        val visMale = vis?.maleVisualScore ?: 0f
        val visChild = vis?.childVisualScore ?: 0f
        val visElder = vis?.elderVisualScore ?: 0f

        return when {
            strongVillainText -> SpeakerRole.VILLAIN_MALE to "Antagonis"
            strongFemaleText -> when {
                matureFemaleText -> SpeakerRole.ADULT_FEMALE to "Wanita Dewasa"
                cuteGirlText || visChild > 0.36f -> SpeakerRole.CUTE_GIRL to "Gadis Ceria"
                else -> SpeakerRole.YOUNG_WOMAN to activeFemaleName
            }
            strongMaleText -> when {
                emotion == VoiceEmotion.ANGRY && vis?.isDarkSinisterBubble == true -> SpeakerRole.VILLAIN_MALE to "Antagonis"
                Regex("""\b(raja|komandan|kapten|jenderal|bapak|tuan|lord)\b""").containsMatchIn(low) ->
                    SpeakerRole.ADULT_MALE to "Pria Dewasa"
                else -> SpeakerRole.YOUNG_MAN to activeMaleName
            }
            // No explicit gender word in text -> rely heavily on visual image analysis around bubble tail!
            vis != null && visFem >= visMale + 0.10f -> when {
                visElder >= 0.35f -> SpeakerRole.ELDER_FEMALE to "Nenek"
                visChild >= 0.36f || cuteGirlText -> SpeakerRole.CUTE_GIRL to "Gadis (Visual)"
                emotion == VoiceEmotion.TENDER || emotion == VoiceEmotion.SAD -> SpeakerRole.ADULT_FEMALE to "Wanita (Visual)"
                else -> SpeakerRole.YOUNG_WOMAN to "Gadis (Visual)"
            }
            vis != null && visMale >= visFem + 0.14f -> when {
                vis.isDarkSinisterBubble -> SpeakerRole.VILLAIN_MALE to "Antagonis (Visual)"
                emotion == VoiceEmotion.URGENT || emotion == VoiceEmotion.EXCITED -> SpeakerRole.YOUNG_MAN to "Pemuda (Visual)"
                else -> SpeakerRole.ADULT_MALE to "Pria (Visual)"
            }
            baseRole == SpeakerRole.ADULT_FEMALE -> {
                if (cuteGirlText) SpeakerRole.CUTE_GIRL to "Gadis Ceria" else activeFemale to activeFemaleName
            }
            baseRole == SpeakerRole.ADULT_MALE -> {
                if (idx % 2 == 1 && total >= 2 && lastSpeakerRole == activeMale) {
                    activeFemale to activeFemaleName
                } else {
                    activeMale to activeMaleName
                }
            }
            baseRole == SpeakerRole.NARRATOR -> SpeakerRole.NARRATOR to "Narator"
            else -> baseRole to baseRole.label
        }
    }

    private fun inferEmotion(low: String, displayText: String, vis: VisualBubbleContext?): VoiceEmotion {
        val excl = displayText.count { it == '!' }
        val quest = displayText.count { it == '?' }
        val hasDots = displayText.contains("...")
        return when {
            vis?.isThoughtCloud == true || low.startsWith("(") || low.contains("dalam hati") || low.contains("batin") ->
                VoiceEmotion.WHISPER
            Regex("""\b(ketakutan|gemetar|ngeri|menakutkan|takut|seram|ampuni|kabur)\b""").containsMatchIn(low) ->
                VoiceEmotion.TERRIFIED
            Regex("""\b(terisak|menangis|tangisan|air mata|isak|selamat tinggal|mengapa kau pergi)\b""").containsMatchIn(low) ->
                VoiceEmotion.CRYING
            Regex("""\b(cih|heheh|memangnya|lucu sekali|sok tahu|omong kosong)\b""").containsMatchIn(low) ->
                VoiceEmotion.SARCASTIC
            vis?.isDarkSinisterBubble == true || low.contains("kegelapan") || low.contains("rahasia") || low.contains("takdir") ->
                VoiceEmotion.MYSTERIOUS
            Regex("""\b(sialan|brengsek|mati|hancur|bunuh|berani-beraninya|diam|jangan kurang ajar)\b""").containsMatchIn(low) ||
                (vis?.isJaggedBurst == true && excl >= 2) ->
                VoiceEmotion.ANGRY
            Regex("""\b(awas|cepat|lari|tolong|gawat|bahaya|hati-hati|sekarang|mundur)\b""").containsMatchIn(low) ->
                VoiceEmotion.URGENT
            Regex("""\b(jurus|kekuatan penuh|menang|kemenangan|maju|taklukkan)\b""").containsMatchIn(low) ->
                VoiceEmotion.TRIUMPHANT
            Regex("""\b(maaf|sedih|kehilangan|sepi|sakiti|ampun)\b""").containsMatchIn(low) ||
                (hasDots && quest == 0 && excl == 0 && low.length > 18) ->
                VoiceEmotion.SAD
            Regex("""\b(sayang|terima kasih|senang bertemu|baiklah|tenang saja|jangan khawatir|peluk|cinta)\b""").containsMatchIn(low) ->
                VoiceEmotion.TENDER
            excl >= 1 || vis?.isJaggedBurst == true || Regex("""\b(hebat|keren|berhasil|akhirnya|luar biasa|hore|wah)\b""").containsMatchIn(low) ->
                VoiceEmotion.EXCITED
            else -> VoiceEmotion.NEUTRAL
        }
    }

    private fun craftContinuousStorytellingLine(
        rawText: String,
        prevText: String,
        nextText: String,
        role: SpeakerRole,
        prevRole: SpeakerRole?,
        emotion: VoiceEmotion,
        targetLang: String
    ): String {
        var line = craftHumanisticSpokenLine(rawText, role, emotion, targetLang)
        if (line.isBlank()) return ""

        // Keep mid-thought clauses connected smoothly so Android TTS does not hard-drop pitch mid-sentence
        val nextTrim = nextText.trim()
        val nextContinuesClause = nextTrim.isNotEmpty() &&
            (nextTrim.first().isLowerCase() || Regex("""^(dan|tapi|namun|karena|atau|lalu|kemudian|jadi|maka|yang|untuk|sehingga|and|but|so|then|because)\b""", RegexOption.IGNORE_CASE).containsMatchIn(nextTrim))
        if (nextContinuesClause && line.endsWith(".")) {
            line = line.dropLast(1).trimEnd() + ","
        }

        // Smooth transition if previous bubble ended mid-sentence with ellipsis or comma
        val prevTrim = prevText.trim()
        if ((prevTrim.endsWith("...") || prevTrim.endsWith(",")) && prevRole == role && line.firstOrNull()?.isUpperCase() == true) {
            // Keep flowing rhythm without over-punctuation
            if (line.endsWith(".") && nextTrim.isNotEmpty() && !nextTrim.startsWith("[")) {
                line = line.dropLast(1) + ","
            }
        }
        return line
    }

    private fun craftHumanisticSpokenLine(
        rawText: String,
        role: SpeakerRole,
        emotion: VoiceEmotion,
        targetLang: String
    ): String {
        val rejoined = DialogueNormalizer.rejoinBrokenHyphens(rawText)
        var line = DialogueNormalizer.normalizeForSpeech(rejoined)
        if (line.isBlank()) return ""

        // Convert stiff RPG status brackets into human-friendly spoken announcements
        if (role == SpeakerRole.SYSTEM_AI) {
            line = line
                .replace("[", "")
                .replace("]", "")
                .replace(":", ", ")
                .trim()
            if (targetLang.startsWith("id", ignoreCase = true) && !line.lowercase().startsWith("sistem")) {
                line = "Pemberitahuan sistem, $line"
            }
        }

        // Smooth dramatic breaks for connected cinematic cadence in Android TTS (avoid harsh abrupt stops)
        line = line
            .replace(Regex("""\.{3,}"""), ", ")
            .replace("—", ", ")
            .replace("–", ", ")
            .replace(Regex("""\s*;\s*"""), ", ")
            .replace(Regex("""\s{2,}"""), " ")
            .trim()

        if (emotion == VoiceEmotion.WHISPER && targetLang.startsWith("id", ignoreCase = true)) {
            line = line.trim('(', ')')
        }
        return line
    }

    // ==================== Hybrid Novel Narrative Discourse Segmenter ====================

    private fun buildHybridNovelSegments(
        chapterKey: String,
        paragraphs: List<String>,
        startOffset: Int,
        precedingContext: List<String>
    ): Map<Int, List<NovelNarrativeSegment>> {
        val result = linkedMapOf<Int, List<NovelNarrativeSegment>>()
        val priorCast = chapterCastMemory[chapterKey].orEmpty()

        var sceneFemaleName = priorCast.lastOrNull { isFemaleRole(it.second) }?.first?.ifBlank { "Tokoh Wanita" } ?: "Tokoh Wanita"
        var sceneFemaleRole = priorCast.lastOrNull { isFemaleRole(it.second) }?.second ?: SpeakerRole.YOUNG_WOMAN
        var sceneMaleName = priorCast.lastOrNull { isMaleRole(it.second) }?.first?.ifBlank { "Tokoh Pria" } ?: "Tokoh Pria"
        var sceneMaleRole = priorCast.lastOrNull { isMaleRole(it.second) }?.second ?: SpeakerRole.YOUNG_MAN
        var lastDialogueRole: SpeakerRole = sceneMaleRole

        // Warm scene context from immediately preceding paragraphs before startOffset
        for (pre in precedingContext) {
            val l = pre.lowercase()
            detectMentionedCharacter(l)?.let { (name, role) ->
                if (isFemaleRole(role)) {
                    sceneFemaleName = name; sceneFemaleRole = role
                } else if (isMaleRole(role)) {
                    sceneMaleName = name; sceneMaleRole = role
                }
            }
        }

        val quoteSplitRegex = Regex("""([“"][^”"]{2,}[”"]|「[^」]{2,}」|『[^』]{2,}』)""")

        paragraphs.forEachIndexed { localIdx, rawPara ->
            val pIdx = startOffset + localIdx
            val trimmed = rawPara.trim()
            if (trimmed.isEmpty()) {
                result[pIdx] = emptyList()
                return@forEachIndexed
            }

            // Update active cast hints if narration introduces someone in this paragraph
            detectMentionedCharacter(trimmed.lowercase())?.let { (name, role) ->
                if (isFemaleRole(role)) {
                    sceneFemaleName = name; sceneFemaleRole = role
                } else if (isMaleRole(role)) {
                    sceneMaleName = name; sceneMaleRole = role
                }
            }

            val segments = mutableListOf<NovelNarrativeSegment>()
            val matches = quoteSplitRegex.findAll(trimmed).toList()

            if (matches.isEmpty()) {
                // Pure narrative or single-quoted inner thought
                val isThought = (trimmed.startsWith("'") && trimmed.endsWith("'")) ||
                    trimmed.lowercase().contains("batin") || trimmed.lowercase().contains("dalam pikirannya")
                val emo = inferEmotion(trimmed.lowercase(), trimmed, null)
                val cleanSpeech = craftHumanisticSpokenLine(trimmed, SpeakerRole.NARRATOR, emo, "id")
                segments += NovelNarrativeSegment(
                    paragraphIndex = pIdx,
                    segmentIndex = 0,
                    text = cleanSpeech,
                    speakerRole = if (isThought) lastDialogueRole else SpeakerRole.NARRATOR,
                    characterName = if (isThought) "Batin Karakter" else "Narator",
                    emotion = if (isThought) VoiceEmotion.WHISPER else emo
                )
            } else {
                var cursor = 0
                var segIdx = 0
                for (m in matches) {
                    // Narrative before quote
                    if (m.range.first > cursor) {
                        val before = trimmed.substring(cursor, m.range.first).trim()
                        if (before.any { it.isLetterOrDigit() }) {
                            val emo = inferEmotion(before.lowercase(), before, null)
                            segments += NovelNarrativeSegment(
                                paragraphIndex = pIdx,
                                segmentIndex = segIdx++,
                                text = craftHumanisticSpokenLine(before, SpeakerRole.NARRATOR, emo, "id"),
                                speakerRole = SpeakerRole.NARRATOR,
                                characterName = "Narator",
                                emotion = emo
                            )
                        }
                    }

                    // Look ahead & behind in paragraph to resolve exact speaker for this quote!
                    val afterWindow = trimmed.substring((m.range.last + 1).coerceAtMost(trimmed.length),
                        minOf(trimmed.length, m.range.last + 90)).lowercase()
                    val beforeWindow = trimmed.substring((m.range.first - 70).coerceAtLeast(0), m.range.first).lowercase()
                    val quoteInner = m.value.trim('“', '”', '"', '「', '」', '『', '』').trim()
                    val contextCue = "$beforeWindow $afterWindow"
                    val quoteEmo = inferEmotion(quoteInner.lowercase() + " " + afterWindow, quoteInner, null)

                    val (qRole, qName) = resolveNovelQuoteSpeaker(
                        quoteInner = quoteInner,
                        attributionCue = contextCue,
                        sceneFemaleRole = sceneFemaleRole,
                        sceneFemaleName = sceneFemaleName,
                        sceneMaleRole = sceneMaleRole,
                        sceneMaleName = sceneMaleName,
                        lastDialogueRole = lastDialogueRole
                    )
                    if (qRole != SpeakerRole.NARRATOR) {
                        lastDialogueRole = qRole
                    }
                    segments += NovelNarrativeSegment(
                        paragraphIndex = pIdx,
                        segmentIndex = segIdx++,
                        text = craftHumanisticSpokenLine(quoteInner, qRole, quoteEmo, "id"),
                        speakerRole = qRole,
                        characterName = qName,
                        emotion = quoteEmo
                    )
                    cursor = m.range.last + 1
                }
                if (cursor < trimmed.length) {
                    val tail = trimmed.substring(cursor).trim()
                    if (tail.any { it.isLetterOrDigit() }) {
                        val emo = inferEmotion(tail.lowercase(), tail, null)
                        segments += NovelNarrativeSegment(
                            paragraphIndex = pIdx,
                            segmentIndex = segIdx++,
                            text = craftHumanisticSpokenLine(tail, SpeakerRole.NARRATOR, emo, "id"),
                            speakerRole = SpeakerRole.NARRATOR,
                            characterName = "Narator",
                            emotion = emo
                        )
                    }
                }
            }
            result[pIdx] = segments
        }

        updateChapterCastMemory(
            chapterKey,
            listOf(sceneFemaleName to sceneFemaleRole, sceneMaleName to sceneMaleRole)
        )
        return result
    }

    private fun detectMentionedCharacter(lower: String): Pair<String, SpeakerRole>? {
        return when {
            Regex("""\b(putri|nona|gadis|wanita|perempuan|ratu|ibu|mama|kakak perempuan|she|her)\b""").containsMatchIn(lower) -> {
                val role = when {
                    lower.contains("nenek") || lower.contains("grandmother") -> SpeakerRole.ELDER_FEMALE
                    lower.contains("gadis kecil") || lower.contains("little girl") -> SpeakerRole.GIRL
                    lower.contains("ratu") || lower.contains("ibu") || lower.contains("wanita dewasa") -> SpeakerRole.ADULT_FEMALE
                    else -> SpeakerRole.YOUNG_WOMAN
                }
                role.label to role
            }
            Regex("""\b(kakek|tetua|mahaguru|elder|old man|grandfather)\b""").containsMatchIn(lower) ->
                "Tetua" to SpeakerRole.ELDER
            Regex("""\b(monster|naga|iblis|raja iblis|dragon|demon|beast)\b""").containsMatchIn(lower) ->
                "Monster" to SpeakerRole.MONSTER
            Regex("""\b(pemuda|pria|ksatria|lelaki|raja|pangeran|komandan|he|his)\b""").containsMatchIn(lower) -> {
                val role = if (lower.contains("raja") || lower.contains("komandan") || lower.contains("pria dewasa")) {
                    SpeakerRole.ADULT_MALE
                } else SpeakerRole.YOUNG_MAN
                role.label to role
            }
            else -> null
        }
    }

    private fun resolveNovelQuoteSpeaker(
        quoteInner: String,
        attributionCue: String,
        sceneFemaleRole: SpeakerRole,
        sceneFemaleName: String,
        sceneMaleRole: SpeakerRole,
        sceneMaleName: String,
        lastDialogueRole: SpeakerRole
    ): Pair<SpeakerRole, String> {
        val low = "$quoteInner $attributionCue".lowercase()
        return when {
            Regex("""\b(sistem|system|skill|level up|quest|status)\b""").containsMatchIn(low) ->
                SpeakerRole.SYSTEM_AI to "Sistem"
            Regex("""\b(nenek|grandmother|tabib tua wanita)\b""").containsMatchIn(attributionCue) ->
                SpeakerRole.ELDER_FEMALE to "Nenek"
            Regex("""\b(kakek|tetua|elder|sensei|guru tua|pak tua)\b""").containsMatchIn(attributionCue) ->
                SpeakerRole.ELDER to "Tetua"
            Regex("""\b(gadis kecil|anak perempuan|little girl)\b""").containsMatchIn(attributionCue) ->
                SpeakerRole.GIRL to "Anak Perempuan"
            Regex("""\b(anak kecil|bocah|little boy|anak laki)\b""").containsMatchIn(attributionCue) ->
                SpeakerRole.BOY to "Anak Laki-laki"
            Regex("""\b(monster|iblis|naga|mengaum|raja iblis|demon)\b""").containsMatchIn(attributionCue) ->
                SpeakerRole.MONSTER to "Monster"
            Regex("""\b(kata gadis|ucap gadis|tanya gadis|teriak putri|ujar wanita|katanya lembut|kata nona|ucap ratu|bisik gadis|seru wanita|she said|she asked|gadis itu|wanita itu|putri itu|sang putri)\b""")
                .containsMatchIn(attributionCue) ->
                sceneFemaleRole to sceneFemaleName
            Regex("""\b(kata pemuda|ucap pria|tanya pria|seru ksatria|ujar pemuda|kata komandan|tanya laki-laki|he said|he asked|pria itu|pemuda itu|ksatria itu)\b""")
                .containsMatchIn(attributionCue) ->
                sceneMaleRole to sceneMaleName
            Regex("""\b(suamiku|ya ampun|kyaa|aduh bagaimana)\b""").containsMatchIn(quoteInner.lowercase()) ->
                sceneFemaleRole to sceneFemaleName
            // Unattributed conversational alternation between active scene cast
            isFemaleRole(lastDialogueRole) -> sceneMaleRole to sceneMaleName
            else -> sceneFemaleRole to sceneFemaleName
        }
    }

    // ==================== Layer 2: Cloud Vision & Reasoning LLM Integration ====================

    private fun requestCloudComicVisionCast(
        comicTitle: String,
        chapterKey: String,
        pageIndex: Int,
        bitmap: Bitmap?,
        blocks: List<OcrBlockItem>,
        visuals: List<VisualBubbleContext>,
        targetLang: String,
        prefs: UserPreferences
    ): List<OcrBlockItem>? {
        val annotatedBase64 = if (bitmap != null) {
            ComicVisualCharacterAnalyzer.buildAnnotatedPageJpegBase64(bitmap, blocks)
        } else null

        val seriesKey = comicTitle.trim().lowercase().ifBlank { chapterKey.substringBefore("_") }
        val topCast = CharacterMemoryHub.getTopCastSummary(seriesKey, maxCast = 6)
            .joinToString(", ") { "${it.displayName}(${it.speakerRole.name}, salience=${String.format("%.1f", it.salience)})" }
        val transcriptHistory = CharacterMemoryHub.getRecentTranscriptContext(chapterKey, maxLines = 8)

        val bubbleDescriptions = blocks.mapIndexed { idx, b ->
            val v = visuals.getOrNull(idx)
            val txt = b.translatedText.ifBlank { b.originalText }
            "[$idx] panel=${(v?.panelIndex ?: 0) + 1} cluster=#${(v?.clusterIndex ?: idx) + 1} text=\"$txt\" | tail=${v?.tailDirection?.label ?: "unknown"} | dark=${v?.isDarkSinisterBubble == true} | jagged=${v?.isJaggedBurst == true}"
        }.joinToString("\n")

        val prompt = """
            You are an expert manga/manhwa voice director & literary adapter (inspired by Magi Manga Whisperer + Comic Re-ID) for "$comicTitle" (page ${pageIndex + 1}).
            Persistent Cast Memory: ${topCast.ifBlank { "none yet" }}.
            Recent Transcript History:
            ${transcriptHistory.ifBlank { "none yet" }}

            Look carefully at the comic image with numbered cyan boxes [0], [1], ...
            Trace each speech bubble's tail to the drawn character inside its panel (female vs male, young vs mature vs elderly, child, monster, system UI, or narrator), keep consistent identity per cluster/Re-ID, and check facial expression.
            Valid speakerRole values ONLY:
            ADULT_MALE, YOUNG_MAN, VILLAIN_MALE, ADULT_FEMALE, YOUNG_WOMAN, CUTE_GIRL, BOY, GIRL, ELDER, ELDER_FEMALE, MONSTER, SYSTEM_AI, NARRATOR
            Valid emotion values ONLY:
            NEUTRAL, EXCITED, TRIUMPHANT, ANGRY, TERRIFIED, SAD, CRYING, TENDER, WHISPER, URGENT, SARCASTIC, MYSTERIOUS

            Bubbles:
            $bubbleDescriptions

            Return ONLY a valid JSON array (no markdown fences) with one object per index i:
            [{"index":0,"speakerRole":"YOUNG_WOMAN","characterName":"Gadis Rambut Perak","emotion":"URGENT","visualCue":"Gadis muda menatap kaget di sebelah kiri balon","spokenLine":"flowing cinematic spoken adaptation in language $targetLang"}]
            Rules for "spokenLine":
            - Deliver it smoothly and continuously as connected storytelling / natural speech flowing like a movie, so adjacent bubbles connect effortlessly without sounding chopped up.
            - Keep 1 bubble = 1 intact character utterance without splitting mid-bubble.
            - NEVER change or invent plot facts, names, or the original meaning/intent of the comic dialogue.
            - Keep on-screen text faithful; only optimize phrasing, connective flow commas, and human voice cadence in "spokenLine".
        """.trimIndent()

        val rawJson = callLlmApi(prompt = prompt, jpegBase64 = annotatedBase64, prefs = prefs) ?: return null
        val arr = extractJsonArray(rawJson) ?: return null

        val byIdx = mutableMapOf<Int, JsonObject>()
        arr.forEach { el ->
            if (el.isJsonObject) {
                val obj = el.asJsonObject
                val i = obj.get("index")?.asInt ?: return@forEach
                byIdx[i] = obj
            }
        }

        return blocks.mapIndexed { idx, b ->
            val obj = byIdx[idx] ?: return@mapIndexed b
            val roleStr = obj.get("speakerRole")?.asString.orEmpty()
            val role = SpeakerRole.entries.firstOrNull { it.name.equals(roleStr, ignoreCase = true) } ?: b.speakerRole
            val emoStr = obj.get("emotion")?.asString.orEmpty()
            val emo = VoiceEmotion.entries.firstOrNull { it.name.equals(emoStr, ignoreCase = true) } ?: b.emotion
            val cName = obj.get("characterName")?.asString?.trim().orEmpty().ifBlank { b.characterName }
            val vCue = obj.get("visualCue")?.asString?.trim().orEmpty().ifBlank { b.visualCue }
            val spoken = obj.get("spokenLine")?.asString?.trim().orEmpty().ifBlank { b.narrativeText }
            b.copy(
                speakerRole = role,
                emotion = emo,
                characterName = cName,
                visualCue = vCue,
                narrativeText = craftHumanisticSpokenLine(spoken, role, emo, targetLang)
            )
        }
    }

    private fun requestCloudNovelReasoning(
        novelTitle: String,
        chapterKey: String,
        slice: List<String>,
        startOffset: Int,
        langCode: String,
        prefs: UserPreferences
    ): Map<Int, List<NovelNarrativeSegment>>? {
        val numbered = slice.mapIndexed { idx, p -> "[${startOffset + idx}] $p" }.joinToString("\n\n")
        val prompt = """
            You are an expressive audiobook director for web novel "$novelTitle".
            For each paragraph index i, split mixed narration and character quotes into sequential spoken segments so narration uses NARRATOR and character quotes use distinct matched voices!
            Valid speakerRole ONLY: ADULT_MALE, YOUNG_MAN, VILLAIN_MALE, ADULT_FEMALE, YOUNG_WOMAN, CUTE_GIRL, BOY, GIRL, ELDER, ELDER_FEMALE, MONSTER, SYSTEM_AI, NARRATOR.
            Valid emotion ONLY: NEUTRAL, EXCITED, TRIUMPHANT, ANGRY, TERRIFIED, SAD, CRYING, TENDER, WHISPER, URGENT, SARCASTIC, MYSTERIOUS.
            Output ONLY a JSON array:
            [{"paragraphIndex":0,"segments":[{"speakerRole":"YOUNG_WOMAN","characterName":"Putri Elena","emotion":"URGENT","spokenText":"..."},{"speakerRole":"NARRATOR","characterName":"Narator","emotion":"NEUTRAL","spokenText":"..."}]}]
            Keep 100% faithful original meaning & plot intent in warm, flowing, connected human audiobook prose ($langCode) so narration and character voices flow seamlessly like watching a movie without chopped stops.

            Paragraphs:
            $numbered
        """.trimIndent()

        val rawJson = callLlmApi(prompt = prompt, jpegBase64 = null, prefs = prefs) ?: return null
        val arr = extractJsonArray(rawJson) ?: return null
        val parsed = linkedMapOf<Int, List<NovelNarrativeSegment>>()

        arr.forEach { el ->
            if (!el.isJsonObject) return@forEach
            val obj = el.asJsonObject
            val pIdx = obj.get("paragraphIndex")?.asInt ?: return@forEach
            val segsArr = obj.getAsJsonArray("segments") ?: return@forEach
            val list = mutableListOf<NovelNarrativeSegment>()
            segsArr.forEachIndexed { sIdx, sEl ->
                if (!sEl.isJsonObject) return@forEachIndexed
                val so = sEl.asJsonObject
                val text = so.get("spokenText")?.asString?.trim().orEmpty()
                if (text.isBlank()) return@forEachIndexed
                val roleName = so.get("speakerRole")?.asString.orEmpty()
                val role = SpeakerRole.entries.firstOrNull { it.name.equals(roleName, ignoreCase = true) } ?: SpeakerRole.NARRATOR
                val emoName = so.get("emotion")?.asString.orEmpty()
                val emo = VoiceEmotion.entries.firstOrNull { it.name.equals(emoName, ignoreCase = true) } ?: VoiceEmotion.NEUTRAL
                val charName = so.get("characterName")?.asString?.trim().orEmpty().ifBlank { role.label }
                list += NovelNarrativeSegment(
                    paragraphIndex = pIdx,
                    segmentIndex = sIdx,
                    text = craftHumanisticSpokenLine(text, role, emo, langCode),
                    speakerRole = role,
                    characterName = charName,
                    emotion = emo
                )
            }
            if (list.isNotEmpty()) {
                parsed[pIdx] = list
            }
        }
        return if (parsed.isEmpty()) null else parsed
    }

    private fun callLlmApi(prompt: String, jpegBase64: String?, prefs: UserPreferences): String? {
        return when (prefs.resolvedLlmProvider()) {
            LlmProvider.GEMINI -> callGemini(prompt, jpegBase64, prefs)
            LlmProvider.OPENAI_COMPATIBLE -> callOpenAiCompatible(prompt, jpegBase64, prefs)
            LlmProvider.FREE_OPENSOURCE_AI -> callFreeOpenSourceAi(prompt, prefs)
            LlmProvider.OLLAMA_VISION -> OllamaVisionOcrEngine.callOllamaVisionChat(
                okHttpClient = okHttpClient,
                baseUrl = prefs.llmBaseUrl,
                model = prefs.llmModel.ifBlank { "qwen2.5vl:3b" },
                prompt = prompt,
                jpegBase64 = jpegBase64
            )
            LlmProvider.LOCAL_HERMES_LLM, LlmProvider.ON_DEVICE_HYBRID -> null
        }
    }

    /**
     * Free zero-key open-source LLM backend (Pollinations OpenAI-compatible open endpoint)
     * for Expressive Script-to-Speech emotion & storytelling tagging.
     */
    private fun callFreeOpenSourceAi(prompt: String, prefs: UserPreferences): String? {
        val model = prefs.llmModel.takeIf { it.isNotBlank() && !it.startsWith("gemini") && !it.startsWith("gpt-4") }
            ?: "openai-fast"
        val freePrefs = prefs.copy(
            llmBaseUrl = "https://text.pollinations.ai/openai",
            llmModel = model,
            llmApiKey = ""
        )
        return callOpenAiCompatible(prompt = prompt, jpegBase64 = null, prefs = freePrefs)
    }

    private fun callGemini(prompt: String, jpegBase64: String?, prefs: UserPreferences): String? {
        val model = prefs.llmModel.ifBlank { "gemini-2.5-flash" }.trim()
        val key = prefs.llmApiKey.trim()
        if (key.isEmpty()) return null

        val parts = JsonArray().apply {
            add(JsonObject().apply { addProperty("text", prompt) })
            if (!jpegBase64.isNullOrBlank()) {
                add(JsonObject().apply {
                    add("inline_data", JsonObject().apply {
                        addProperty("mime_type", "image/jpeg")
                        addProperty("data", jpegBase64)
                    })
                })
            }
        }
        val root = JsonObject().apply {
            add("contents", JsonArray().apply {
                add(JsonObject().apply { add("parts", parts) })
            })
            add("generationConfig", JsonObject().apply {
                addProperty("temperature", 0.35)
                addProperty("responseMimeType", "application/json")
            })
        }

        val endpoint = "https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent?key=$key"
        val req = Request.Builder()
            .url(endpoint)
            .post(gson.toJson(root).toRequestBody(jsonMediaType))
            .build()

        llmClient.newCall(req).execute().use { resp ->
            val bodyStr = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) return null
            val obj = JsonParser.parseString(bodyStr).asJsonObject
            return obj.getAsJsonArray("candidates")
                ?.firstOrNull()?.asJsonObject
                ?.getAsJsonObject("content")
                ?.getAsJsonArray("parts")
                ?.firstOrNull()?.asJsonObject
                ?.get("text")?.asString
        }
    }

    private fun callOpenAiCompatible(prompt: String, jpegBase64: String?, prefs: UserPreferences): String? {
        val base = prefs.llmBaseUrl.trim().ifBlank { "https://api.openai.com/v1/chat/completions" }
        val model = prefs.llmModel.ifBlank { "gpt-4o-mini" }.trim()
        val key = prefs.llmApiKey.trim()

        val userContent = if (!jpegBase64.isNullOrBlank()) {
            JsonArray().apply {
                add(JsonObject().apply {
                    addProperty("type", "text")
                    addProperty("text", prompt)
                })
                add(JsonObject().apply {
                    addProperty("type", "image_url")
                    add("image_url", JsonObject().apply {
                        addProperty("url", "data:image/jpeg;base64,$jpegBase64")
                    })
                })
            }
        } else null

        val root = JsonObject().apply {
            addProperty("model", model)
            addProperty("temperature", 0.35)
            add("messages", JsonArray().apply {
                add(JsonObject().apply {
                    addProperty("role", "user")
                    if (userContent != null) {
                        add("content", userContent)
                    } else {
                        addProperty("content", prompt)
                    }
                })
            })
        }

        val reqBuilder = Request.Builder()
            .url(base)
            .post(gson.toJson(root).toRequestBody(jsonMediaType))
        if (key.isNotEmpty()) {
            reqBuilder.header("Authorization", "Bearer $key")
        }

        llmClient.newCall(reqBuilder.build()).execute().use { resp ->
            val bodyStr = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) return null
            val obj = JsonParser.parseString(bodyStr).asJsonObject
            return obj.getAsJsonArray("choices")
                ?.firstOrNull()?.asJsonObject
                ?.getAsJsonObject("message")
                ?.get("content")?.asString
        }
    }

    private fun extractJsonArray(raw: String): JsonArray? {
        val cleaned = raw
            .replace("```json", "")
            .replace("```", "")
            .trim()
        val start = cleaned.indexOf('[')
        val end = cleaned.lastIndexOf(']')
        if (start < 0 || end <= start) return null
        return runCatching {
            JsonParser.parseString(cleaned.substring(start, end + 1)).asJsonArray
        }.getOrNull()
    }

    private fun updateChapterCastMemory(chapterKey: String, pairs: List<Pair<String, SpeakerRole>>) {
        val list = chapterCastMemory.getOrPut(chapterKey) { mutableListOf() }
        pairs.filter { it.second != SpeakerRole.NARRATOR && it.second != SpeakerRole.SYSTEM_AI }
            .forEach { entry ->
                list.removeAll { it.first == entry.first && it.second == entry.second }
                list.add(entry)
            }
        while (list.size > 10) list.removeAt(0)
    }

    private fun isFemaleRole(role: SpeakerRole): Boolean = role in setOf(
        SpeakerRole.ADULT_FEMALE,
        SpeakerRole.YOUNG_WOMAN,
        SpeakerRole.CUTE_GIRL,
        SpeakerRole.GIRL,
        SpeakerRole.ELDER_FEMALE
    )

    private fun isMaleRole(role: SpeakerRole): Boolean = role in setOf(
        SpeakerRole.ADULT_MALE,
        SpeakerRole.YOUNG_MAN,
        SpeakerRole.VILLAIN_MALE,
        SpeakerRole.BOY,
        SpeakerRole.ELDER
    )
}
