package com.fh.multimedia.data.model

import com.google.gson.JsonElement

// ==================== Domain Models ====================

enum class ComicSourceType(val label: String) {
    MANGADEX("MangaDex"),
    KOMIKU("Komiku ID"),
    BACAKOMIK("BacaKomik ID"),
    KOMIKINDO("KomikIndo ID"),
    SHINIGAMI("Shinigami ID"),
    WEEBCENTRAL("WeebCentral EN"),
    MANGAPILL("MangaPill EN"),
    KAIZEN("Kaizen EN/RAW"),
    ANILIST("AniList"),
    JIKAN("Jikan MAL"),
    KITSU("Kitsu")
}

enum class SourceFilter(val label: String) {
    ALL("All Sources"),
    KOMIKU("Komiku (Indo)"),
    BACAKOMIK("BacaKomik (Indo)"),
    KOMIKINDO("KomikIndo (Indo)"),
    SHINIGAMI("Shinigami (Indo)"),
    WEEBCENTRAL("WeebCentral (EN)"),
    MANGAPILL("MangaPill (EN)"),
    KAIZEN("Kaizen (Manga)"),
    MANGADEX("MangaDex"),
    ANILIST("AniList"),
    JIKAN("Jikan (MAL)"),
    KITSU("Kitsu")
}

data class Comic(
    val id: String,
    val source: ComicSourceType? = ComicSourceType.MANGADEX,
    val title: String,
    val altTitle: String = "",
    val description: String = "No description available.",
    val contentRating: String = "safe",
    val status: String = "unknown",
    val year: Int? = null,
    val updatedAt: String = "",
    val tags: List<TagGroup> = emptyList(),
    val flatTags: List<String> = emptyList(),
    val coverImageUrl: String = "",
    val coverLargeUrl: String = "",
    val authors: List<String> = emptyList(),
    val artists: List<String> = emptyList(),
    val demographic: String? = null,
    val availableTranslatedLanguages: List<String> = emptyList(),
    val latestUploadedChapter: String? = null,
    val originalLanguage: String = "ja",
    val averageRating: Double? = null,
    val bayesianRating: Double? = null,
    val follows: Int = 0,
    val commentsThreadId: Int? = null,
    val commentsCount: Int = 0
) {
    fun resolvedSource(): ComicSourceType = when {
        id.startsWith("komiku::") -> ComicSourceType.KOMIKU
        id.startsWith("bacakomik::") -> ComicSourceType.BACAKOMIK
        id.startsWith("komikindo::") -> ComicSourceType.KOMIKINDO
        id.startsWith("shinigami::") -> ComicSourceType.SHINIGAMI
        id.startsWith("weebcentral::") -> ComicSourceType.WEEBCENTRAL
        id.startsWith("mangapill::") -> ComicSourceType.MANGAPILL
        id.startsWith("kaizen::") -> ComicSourceType.KAIZEN
        id.startsWith("anilist::") -> ComicSourceType.ANILIST
        id.startsWith("jikan::") -> ComicSourceType.JIKAN
        id.startsWith("kitsu::") -> ComicSourceType.KITSU
        else -> source ?: ComicSourceType.MANGADEX
    }
}

data class TagGroup(
    val group: String,
    val tags: List<String>
)

data class Chapter(
    val id: String,
    val mangaId: String,
    val chapter: String,
    val volume: String? = null,
    val title: String,
    val pageCount: Int = 0,
    val translatedLanguage: String = "en",
    val publishAt: String = "",
    val readableAt: String = "",
    val externalUrl: String? = null,
    val isUnavailable: Boolean = false,
    val scanlationGroup: String? = null
)

data class ChapterPages(
    val chapterId: String,
    val dataUrls: List<String>,
    val dataSaverUrls: List<String>
)

data class CoverArt(
    val id: String,
    val mangaId: String,
    val fileName: String,
    val volume: String? = null,
    val locale: String? = null,
    val imageUrl: String,
    val thumb256: String
)

data class ForumComment(
    val id: String,
    val username: String,
    val avatarUrl: String?,
    val timestamp: String,
    val content: String
)

data class ForumActivityItem(
    val id: String,
    val username: String,
    val actionTitle: String,
    val snippet: String,
    val timestamp: String,
    val threadUrl: String?
)

// ==================== OCR & Translation Models ====================

data class OcrBox(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float
)

enum class SpeakerRole(val label: String) {
    ADULT_MALE("Pria Dewasa"),
    YOUNG_MAN("Pemuda / MC"),
    VILLAIN_MALE("Antagonis Pria"),
    ADULT_FEMALE("Wanita Dewasa"),
    YOUNG_WOMAN("Gadis / Heroine"),
    CUTE_GIRL("Gadis Ceria"),
    BOY("Anak Laki"),
    GIRL("Anak Perempuan"),
    ELDER("Kakek / Tetua"),
    ELDER_FEMALE("Nenek / Guru"),
    MONSTER("Monster / Iblis"),
    SYSTEM_AI("Sistem / Batin"),
    NARRATOR("Narator")
}

enum class VoiceEmotion(val label: String) {
    NEUTRAL("Normal"),
    EXCITED("Semangat"),
    TRIUMPHANT("Heroik / Epik"),
    ANGRY("Marah / Murka"),
    TERRIFIED("Ketakutan / Ngeri"),
    SAD("Sedih / Pilu"),
    CRYING("Terisak / Haru"),
    TENDER("Lembut / Hangat"),
    WHISPER("Bisik / Batin"),
    URGENT("Panik / Tegas"),
    SARCASTIC("Sarkas / Mengejek"),
    MYSTERIOUS("Misterius")
}

enum class LlmProvider(val label: String) {
    LOCAL_HERMES_LLM("Local Hermes AI (On-Device)"),
    FREE_OPENSOURCE_AI("Open-Source AI Gratis (Tanpa Key)"),
    OLLAMA_VISION("Ollama Vision OCR + LLM (qwen2.5vl)"),
    ON_DEVICE_HYBRID("Hybrid AI Offline + Visual"),
    GEMINI("Google Gemini Vision (Multimodal)"),
    OPENAI_COMPATIBLE("OpenAI / Groq / OpenRouter")
}

data class OcrBlockItem(
    val id: String,
    val originalText: String,
    val translatedText: String = "",
    val box: OcrBox,
    val imageWidth: Int,
    val imageHeight: Int,
    val speakerRole: SpeakerRole = SpeakerRole.NARRATOR,
    val bubbleBox: OcrBox = box,
    val isEnclosedBubble: Boolean = false,
    val bgColorArgb: Int = 0xFFFFFFFF.toInt(),
    val textColorArgb: Int = 0xFF1B1B1B.toInt(),
    val emotion: VoiceEmotion = VoiceEmotion.NEUTRAL,
    val characterName: String = "",
    val narrativeText: String = "",
    val visualCue: String = ""
)

enum class OcrScript(val label: String) {
    AUTO("Auto (All Scripts)"),
    JAPANESE("Japanese"),
    KOREAN("Korean"),
    CHINESE("Chinese"),
    LATIN("English / Latin")
}

enum class ReaderMode(val label: String) {
    VERTICAL_SCROLL("Vertical Webtoon"),
    HORIZONTAL_LTR("Horizontal (L → R)"),
    HORIZONTAL_RTL("Manga (R → L)")
}

enum class AppThemeMode(val label: String) {
    DARK("Dark (OLED Violet)"),
    LIGHT("Light")
}

enum class DnsMode(val label: String) {
    ADGUARD_DOH("AdGuard AdBlock DoH (Tanpa Iklan)"),
    CLOUDFLARE_DOH("Cloudflare DoH (1.1.1.1)"),
    GOOGLE_DOH("Google DoH (8.8.8.8)"),
    SYSTEM("System DNS")
}

// ==================== Persistence Models ====================

data class ReadingHistoryEntry(
    val comic: Comic,
    val lastChapter: Chapter?,
    val lastPageIndex: Int = 0,
    val totalPages: Int = 0,
    val readChapterIds: List<String> = emptyList(),
    val totalChaptersCount: Int = 0,
    val lastReadAtMillis: Long = System.currentTimeMillis()
)

data class BookmarkEntry(
    val comic: Comic,
    val bookmarkedAtMillis: Long = System.currentTimeMillis()
)

data class FavoriteEntry(
    val comic: Comic,
    val chapters: List<Chapter> = emptyList(),
    val favoritedAtMillis: Long = System.currentTimeMillis()
)

data class UserPreferences(
    val themeMode: AppThemeMode = AppThemeMode.DARK,
    val dnsMode: DnsMode = DnsMode.ADGUARD_DOH,
    val hideAdult: Boolean = false,
    val blurAdultCovers: Boolean = true,
    val allowedRatings: Set<String> = setOf("safe", "suggestive", "erotica", "pornographic"),
    val preferredLanguages: List<String> = listOf("all"),
    val readerMode: ReaderMode = ReaderMode.VERTICAL_SCROLL,
    val useDataSaver: Boolean = false,
    val autoBookmark: Boolean = true,
    val ocrScript: OcrScript = OcrScript.AUTO,
    val targetTranslateLang: String = "id",
    val ttsRate: Float = 1.35f,
    val ttsPitch: Float = 1.0f,
    val ttsAutoAdvance: Boolean = true,
    val ttsPageDelayMs: Long = 1500L,
    val ttsReadTranslated: Boolean = true,
    val autoScrollSpeed: Float = 1.0f,
    val keepScreenOn: Boolean = true,
    val autoPopupEnabled: Boolean = false,
    val useLlmNarrative: Boolean? = true,
    val llmProvider: LlmProvider? = LlmProvider.LOCAL_HERMES_LLM,
    val llmApiKey: String = "",
    val whisperApiKey: String = "",
    val llmModel: String = "gemini-3.1-flash-lite",
    val llmBaseUrl: String = "",
    val localLlmModelId: String = "hermes_storyteller_builtin",
    val hermesAutonomousEnabled: Boolean? = false,
    val hermesEnabled: Boolean? = true,
    val expressiveTtsEnabled: Boolean? = true,
    val ttsEngineMode: String? = "GEMINI_NATIVE_TTS",
    val ttsCloudApiKey: String? = DEFAULT_OPTIONAL_GEMINI_API_KEY,
    val ttsKeyCustomized: Boolean? = false,
    val ttsModeCustomized: Boolean? = false,
    val ttsRateCustomized: Boolean? = false,
    val ttsElevenVoiceId: String? = "21m00Tcm4TlvDq8ikWAM",
    val sherpaModelId: String? = "id_news_medium",
    val googleAccountEmail: String = "",
    val googleAccountName: String = "",
    val cloudSyncUrl: String = "https://fh-multimedia-default-rtdb.firebaseio.com/",
    val autoCloudSync: Boolean? = true,
    val lastSyncedAtMillis: Long = 0L
) {
    fun isLlmNarrativeEnabled(): Boolean = (hermesEnabled != false) && (useLlmNarrative != false)
    fun resolvedLlmProvider(): LlmProvider = llmProvider ?: LlmProvider.LOCAL_HERMES_LLM
    fun resolvedLocalModelId(): String = localLlmModelId.ifBlank { "hermes_storyteller_builtin" }
    fun isHermesEnabled(): Boolean = hermesEnabled != false
    fun isHermesAutonomousEnabled(): Boolean = isHermesEnabled() && (hermesAutonomousEnabled == true)
    fun isExpressiveTtsEnabled(): Boolean = expressiveTtsEnabled != false
    fun resolvedTtsEngineMode(): TtsEngineMode = TtsEngineMode.fromRaw(ttsEngineMode)
    fun resolvedSherpaModelId(): String = sherpaModelId?.ifBlank { null } ?: "id_news_medium"
    fun effectiveTtsCloudApiKey(): String = ttsCloudApiKey?.ifBlank { null } ?: llmApiKey
    fun resolvedElevenVoiceId(): String = ttsElevenVoiceId?.ifBlank { null } ?: "21m00Tcm4TlvDq8ikWAM"
    fun isGoogleSignedIn(): Boolean = googleAccountEmail.isNotBlank()
    fun isAutoCloudSyncEnabled(): Boolean = (autoCloudSync != false) && isGoogleSignedIn()
}

enum class TtsEngineMode(
    val label: String,
    val badge: String,
    val description: String,
    val requiresApiKey: Boolean
) {
    SHERPA_NEURAL_OFFLINE(
        label = "Neural Offline (VITS/Piper)",
        badge = "GRATIS • OFFLINE",
        description = "AI Suara Manusia Neural gratis tanpa API key (Sherpa-ONNX ONNX). Fallback otomatis ke Google TTS sebelum paket suara diunduh.",
        requiresApiKey = false
    ),
    GEMINI_NATIVE_TTS(
        label = "Gemini 2.5 Flash Actor",
        badge = "STUDIO • MULTI-SUARA",
        description = "Kualitas aktor drama & storytelling terbaik (suara pria/wanita/anak/monster realistis). Gunakan Gemini API Key gratis/pro.",
        requiresApiKey = true
    ),
    OPENAI_ACTOR_TTS(
        label = "OpenAI gpt-4o-mini-tts",
        badge = "STUDIO • EMOSI",
        description = "Sutradara akting suara per emosi & karakter (coral, onyx, nova, ballad, ash). Butuh OpenAI API Key.",
        requiresApiKey = true
    ),
    ELEVENLABS_TTS(
        label = "ElevenLabs Multilingual v2",
        badge = "ULTRA HUMAN",
        description = "Suara hiper-realistis standar audiobook komersial (Indonesia & multibahasa). Butuh ElevenLabs API Key.",
        requiresApiKey = true
    ),
    SYSTEM_EXPRESSIVE(
        label = "Google Expressive TTS (Bawaan)",
        badge = "RINGAN • INSTAN",
        description = "Engine TTS bawaan Android dengan modulasi prosodi 12 emosi & casting karakter tanpa unduhan tambahan.",
        requiresApiKey = false
    );

    companion object {
        fun fromRaw(raw: String?): TtsEngineMode =
            entries.firstOrNull { it.name.equals(raw?.trim(), ignoreCase = true) }
                ?: GEMINI_NATIVE_TTS
    }
}

const val DEFAULT_OPTIONAL_GEMINI_API_KEY = ""

data class AccountSyncSnapshot(
    val accountEmail: String,
    val accountHash: String,
    val updatedAtMillis: Long = System.currentTimeMillis(),
    val preferencesUpdatedAtMillis: Long = 0L,
    val preferences: UserPreferences? = null,
    val history: List<ReadingHistoryEntry> = emptyList(),
    val bookmarks: List<BookmarkEntry> = emptyList(),
    val favorites: List<FavoriteEntry> = emptyList(),
    val searchHistory: List<String> = emptyList(),
    val videoWatchlist: List<VideoWatchlistEntry> = emptyList(),
    val videoHistory: List<VideoWatchProgressEntry> = emptyList(),
    val novelBookmarks: List<NovelBookmarkEntry> = emptyList(),
    val novelHistory: List<NovelHistoryEntry> = emptyList()
)

data class SearchFilters(
    val query: String = "",
    val sourceFilter: SourceFilter = SourceFilter.ALL,
    val ratings: Set<String> = emptySet(),
    val statuses: Set<String> = emptySet(),
    val demographics: Set<String> = emptySet(),
    val publicationTypes: Set<String> = emptySet(),
    val tagIds: Set<String> = emptySet(),
    val languages: Set<String> = emptySet(),
    val sortBy: String = "relevance"
)

// ==================== MangaDex API DTOs ====================

data class MangaListResponseDto(
    val result: String? = null,
    val data: List<MangaDto> = emptyList(),
    val limit: Int = 0,
    val offset: Int = 0,
    val total: Int = 0
)

data class MangaSingleResponseDto(
    val result: String? = null,
    val data: MangaDto? = null
)

data class MangaDto(
    val id: String,
    val type: String? = null,
    val attributes: MangaAttributesDto,
    val relationships: List<RelationshipDto> = emptyList()
)

data class MangaAttributesDto(
    val title: Map<String, String>? = null,
    val altTitles: List<Map<String, String>>? = null,
    val description: Map<String, String>? = null,
    val contentRating: String? = null,
    val status: String? = null,
    val year: Int? = null,
    val updatedAt: String? = null,
    val tags: List<TagDto>? = null,
    val publicationDemographic: String? = null,
    val availableTranslatedLanguages: List<String>? = null,
    val latestUploadedChapter: String? = null,
    val originalLanguage: String? = null
)

data class TagDto(
    val id: String? = null,
    val attributes: TagAttributesDto? = null
)

data class TagAttributesDto(
    val name: Map<String, String>? = null,
    val group: String? = null
)

data class RelationshipDto(
    val id: String,
    val type: String,
    val attributes: JsonElement? = null
)

data class MangaStatisticsResponseDto(
    val result: String? = null,
    val statistics: Map<String, MangaStatDto>? = null
)

data class MangaStatDto(
    val comments: CommentsStatDto? = null,
    val rating: RatingStatDto? = null,
    val follows: Int? = null
)

data class CommentsStatDto(
    val threadId: Int? = null,
    val repliesCount: Int? = null
)

data class RatingStatDto(
    val average: Double? = null,
    val bayesian: Double? = null
)

data class ChapterFeedResponseDto(
    val result: String? = null,
    val data: List<ChapterDto> = emptyList(),
    val limit: Int = 0,
    val offset: Int = 0,
    val total: Int = 0
)

data class ChapterDto(
    val id: String,
    val attributes: ChapterAttributesDto,
    val relationships: List<RelationshipDto> = emptyList()
)

data class ChapterAttributesDto(
    val volume: String? = null,
    val chapter: String? = null,
    val title: String? = null,
    val translatedLanguage: String? = null,
    val externalUrl: String? = null,
    val publishAt: String? = null,
    val readableAt: String? = null,
    val pages: Int? = null,
    val isUnavailable: Boolean? = null
)

data class AtHomeResponseDto(
    val result: String? = null,
    val baseUrl: String,
    val chapter: AtHomeChapterDto
)

data class AtHomeChapterDto(
    val hash: String,
    val data: List<String> = emptyList(),
    val dataSaver: List<String> = emptyList()
)

data class CoverListResponseDto(
    val result: String? = null,
    val data: List<CoverDto> = emptyList()
)

data class CoverDto(
    val id: String,
    val attributes: CoverAttributesDto,
    val relationships: List<RelationshipDto> = emptyList()
)

data class CoverAttributesDto(
    val volume: String? = null,
    val fileName: String? = null,
    val locale: String? = null
)

data class UserCustomListResponseDto(
    val data: List<CustomListDto> = emptyList()
)

data class CustomListDto(
    val id: String,
    val relationships: List<RelationshipDto> = emptyList()
)
