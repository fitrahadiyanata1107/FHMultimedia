package com.fh.multimedia.data.model

enum class NovelSourceType(val label: String) {
    SEKTENOVEL("SekteNovel ID"),
    NOVELRINGAN("NovelRingan ID"),
    KAKUYOMU("Kakuyomu JP"),
    SYOSETU("Syosetu JP"),
    GUTENDEX("Gutendex Classics")
}

enum class NovelReaderTheme(
    val label: String,
    val bgColorArgb: Long,
    val textColorArgb: Long
) {
    OLED_DARK("Dark OLED", 0xFF101016, 0xFFE5E5EE),
    SEPIA("Sepia Kertas", 0xFFF4ECD8, 0xFF3E3021),
    MIDNIGHT("Biru Malam", 0xFF0E1624, 0xFFD9E3F0),
    PAPER_LIGHT("Terang", 0xFFFAFAFC, 0xFF1D1E26)
}

data class NovelItem(
    val id: String,
    val source: NovelSourceType,
    val title: String,
    val coverUrl: String = "",
    val author: String = "",
    val status: String = "Ongoing",
    val language: String = "id",
    val badge: String = ""
)

data class NovelChapter(
    val id: String,
    val title: String,
    val chapterNumber: String = ""
)

data class NovelDetail(
    val novel: NovelItem,
    val synopsis: String = "",
    val genres: List<String> = emptyList(),
    val chapters: List<NovelChapter> = emptyList()
)

data class NovelChapterContent(
    val chapterId: String,
    val title: String,
    val paragraphs: List<String>
)

data class NovelBookmarkEntry(
    val novel: NovelItem,
    val addedAtMillis: Long = System.currentTimeMillis()
)

data class NovelHistoryEntry(
    val novel: NovelItem,
    val lastChapter: NovelChapter,
    val lastParagraphIndex: Int = 0,
    val totalParagraphs: Int = 0,
    val readChapterIds: List<String> = emptyList(),
    val updatedAtMillis: Long = System.currentTimeMillis()
)
