package com.fh.multimedia.data.model

/**
 * Unified content classification inspired by OpalPlayer (comic-detection + library store):
 * ensures every external item, search result, or link is routed strictly into Comic, Novel, or Video.
 */
enum class MediaLibraryCategory(val label: String) {
    COMIC("Komik"),
    NOVEL("Novel"),
    VIDEO("Video")
}

object MediaClassifier {

    private val novelKeywords = setOf(
        "novel", "light novel", "webnovel", "web novel", "ln", "ranobe",
        "fiction", "syosetu", "kakuyomu", "sektenovel", "novelringan", "gutendex"
    )

    private val videoKeywords = setOf(
        "anime", "ova", "ona", "movie", "film", "drama", "donghua", "series",
        "tv show", "episode", "dramabox", "layarasia", "vidlink", "vidzee", "embed.su",
        "mp4", "m3u8"
    )

    fun classifyMetadata(
        formatOrType: String?,
        tags: List<String> = emptyList(),
        urlOrId: String = ""
    ): MediaLibraryCategory {
        val raw = buildString {
            append(formatOrType.orEmpty().lowercase())
            append(' ')
            append(tags.joinToString(" ").lowercase())
            append(' ')
            append(urlOrId.lowercase())
        }
        if (novelKeywords.any { raw.contains(it) }) {
            return MediaLibraryCategory.NOVEL
        }
        if (videoKeywords.any { raw.contains(it) }) {
            return MediaLibraryCategory.VIDEO
        }
        return MediaLibraryCategory.COMIC
    }
}
