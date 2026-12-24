package com.fh.multimedia.data.source

/**
 * High-level content category supported by the unified multi-source provider layer.
 */
enum class MediaKind {
    VIDEO,
    COMIC,
    NOVEL
}

/**
 * Unified catalog/search item so UI layers stay decoupled from raw provider schemas.
 */
data class MediaItem(
    val id: String,
    val sourceId: String,
    val kind: MediaKind,
    val title: String,
    val coverUrl: String = "",
    val status: String = "Ongoing",
    val badge: String = "",
    val score: String = ""
)

/**
 * Unified episode (for video) or chapter (for comic/novel) entry.
 */
data class EpisodeOrChapter(
    val id: String,
    val sourceId: String,
    val title: String,
    val number: String = "",
    val date: String = ""
)

/**
 * Unified detail representation across video, comic, and novel providers.
 */
data class MediaDetail(
    val item: MediaItem,
    val synopsis: String = "",
    val genres: List<String> = emptyList(),
    val studioOrAuthor: String = "",
    val entries: List<EpisodeOrChapter> = emptyList()
)

/**
 * Resolved playable video stream or embed target along with required HTTP headers.
 */
data class StreamSource(
    val name: String,
    val quality: String = "Auto",
    val url: String,
    val isDirectMedia: Boolean = false,
    val headers: Map<String, String> = emptyMap(),
    val subtitles: List<SubtitleRef> = emptyList()
)

/**
 * Subtitle track metadata attached to a resolved [StreamSource].
 */
data class SubtitleRef(
    val label: String,
    val lang: String,
    val url: String
)

/**
 * Unified content payload for comic pages (image URLs) or novel chapters (clean text paragraphs).
 */
data class PageContent(
    val imageUrls: List<String> = emptyList(),
    val textParagraphs: List<String> = emptyList(),
    val headers: Map<String, String> = emptyMap()
)

/**
 * Reusable dynamic HTTP header specification to bypass hotlink protection across CDNs.
 */
data class SourceRequestHeaders(
    val userAgent: String = DEFAULT_MOBILE_UA,
    val referer: String? = null,
    val origin: String? = null,
    val authToken: String? = null,
    val extra: Map<String, String> = emptyMap()
) {
    fun toMap(): Map<String, String> = buildMap {
        put("User-Agent", userAgent)
        referer?.takeIf { it.isNotBlank() }?.let { put("Referer", it) }
        origin?.takeIf { it.isNotBlank() }?.let { put("Origin", it) }
        authToken?.takeIf { it.isNotBlank() }?.let { put("Authorization", "Bearer $it") }
        putAll(extra)
    }

    companion object {
        const val DEFAULT_MOBILE_UA =
            "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/131.0.0.0 Mobile Safari/537.36"
    }
}
