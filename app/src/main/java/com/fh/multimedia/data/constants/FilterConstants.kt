package com.fh.multimedia.data.constants

data class FilterOption(
    val id: String,
    val label: String
)

object FilterConstants {
    val contentRatings = listOf(
        FilterOption("safe", "Safe"),
        FilterOption("suggestive", "Suggestive"),
        FilterOption("erotica", "Erotica"),
        FilterOption("pornographic", "Adult")
    )

    val statuses = listOf(
        FilterOption("ongoing", "Ongoing"),
        FilterOption("completed", "Completed"),
        FilterOption("hiatus", "Hiatus"),
        FilterOption("cancelled", "Cancelled")
    )

    val demographics = listOf(
        FilterOption("shounen", "Shounen"),
        FilterOption("shoujo", "Shoujo"),
        FilterOption("seinen", "Seinen"),
        FilterOption("josei", "Josei"),
        FilterOption("none", "None")
    )

    val publicationTypes = listOf(
        FilterOption("manga", "Manga (JP)"),
        FilterOption("manhwa", "Manhwa (KR)"),
        FilterOption("manhua", "Manhua (CN)")
    )

    val genres = listOf(
        FilterOption("391b0423-d847-456f-aff0-8b0cfc03066b", "Action"),
        FilterOption("87cc87cd-a395-47af-b27a-93258283bbc6", "Adventure"),
        FilterOption("4d32cc48-9f00-4cca-9b5a-a839f0764984", "Comedy"),
        FilterOption("b9af3a63-f058-46de-a9a0-e0c13906197a", "Drama"),
        FilterOption("cdc58593-87dd-415e-bbc0-2ec27bf404cc", "Fantasy"),
        FilterOption("f8f62932-27da-4fe4-8ee1-6779a8c5edba", "Horror"),
        FilterOption("3e2b8dae-350e-4ab8-a8ce-016e844b9f0d", "Mystery"),
        FilterOption("423e2eae-a7a2-4a8b-ac03-a8351462d71d", "Romance"),
        FilterOption("256c8bd9-4904-4360-bf4f-508a76d67183", "Sci-Fi"),
        FilterOption("e5301a23-ebd9-49dd-a0cb-2add944c7fe9", "Slice of Life"),
        FilterOption("ee968100-4191-4968-93d3-f82d72be7e46", "Thriller"),
        FilterOption("33771934-028e-4cb3-8744-691e866a923e", "Sports"),
        FilterOption("b29d6a3d-1569-4e7a-8caf-7557bc92cd5d", "Supernatural"),
        FilterOption("3b60b75c-a2d7-4860-ab56-05f391bb889c", "Psychological")
    )

    val themes = listOf(
        FilterOption("a3c67850-4684-4761-9c58-6e6a7e781e71", "Isekai"),
        FilterOption("df33b754-73a3-4c54-80e6-1a74a8058539", "Martial Arts"),
        FilterOption("65761a2b-415e-47f3-bef2-a9dababba7a7", "Magic"),
        FilterOption("2bd2e8d0-ce18-4c43-91a1-8b9ae6823f25", "Harem"),
        FilterOption("0bc90acb-ccc1-44ca-a34a-b5936f7e96a4", "Video Games"),
        FilterOption("0234a31e-a729-4e28-9d6a-3f87c4966b9e", "Time Travel"),
        FilterOption("5bd0e105-4481-44ca-b6e7-7544da56b1a3", "Demons"),
        FilterOption("d7d1730f-6eb0-4ba6-9437-602cac3860ec", "Tragedy"),
        FilterOption("e64f6742-c834-471d-8d72-dd51fc02b835", "Cooking"),
        FilterOption("81183756-1453-4c81-aa9e-f6e1b63be016", "Music")
    )

    val sortOptions = listOf(
        FilterOption("relevance", "Relevance"),
        FilterOption("latestUploadedChapter", "Latest Upload"),
        FilterOption("followedCount", "Most Followed"),
        FilterOption("rating", "Top Rated"),
        FilterOption("year", "Newest Year"),
        FilterOption("title", "Title (A-Z)")
    )

    val chapterLanguages = listOf(
        FilterOption("all", "All Languages"),
        FilterOption("en", "English"),
        FilterOption("id", "Indonesian"),
        FilterOption("ja", "Japanese"),
        FilterOption("ko", "Korean"),
        FilterOption("zh", "Chinese (Simplified)"),
        FilterOption("zh-hk", "Chinese (Traditional)"),
        FilterOption("es", "Spanish"),
        FilterOption("es-la", "Spanish (LATAM)"),
        FilterOption("fr", "French"),
        FilterOption("de", "German"),
        FilterOption("pt-br", "Portuguese (BR)"),
        FilterOption("ru", "Russian"),
        FilterOption("th", "Thai"),
        FilterOption("vi", "Vietnamese"),
        FilterOption("ar", "Arabic")
    )

    val translateTargetLanguages = listOf(
        FilterOption("id", "Indonesian"),
        FilterOption("en", "English"),
        FilterOption("ja", "Japanese"),
        FilterOption("ko", "Korean"),
        FilterOption("zh-CN", "Chinese (Simplified)"),
        FilterOption("zh-TW", "Chinese (Traditional)"),
        FilterOption("ms", "Malay"),
        FilterOption("es", "Spanish"),
        FilterOption("fr", "French"),
        FilterOption("de", "German"),
        FilterOption("it", "Italian"),
        FilterOption("pt", "Portuguese"),
        FilterOption("ru", "Russian"),
        FilterOption("ar", "Arabic"),
        FilterOption("hi", "Hindi"),
        FilterOption("th", "Thai"),
        FilterOption("vi", "Vietnamese"),
        FilterOption("tl", "Filipino"),
        FilterOption("tr", "Turkish"),
        FilterOption("nl", "Dutch"),
        FilterOption("pl", "Polish")
    )

    val languageNames: Map<String, String> = mapOf(
        "en" to "English",
        "id" to "Indonesian",
        "ja" to "Japanese",
        "ja-ro" to "Japanese (Romaji)",
        "ko" to "Korean",
        "zh" to "Chinese",
        "zh-hk" to "Chinese (Trad)",
        "fr" to "French",
        "de" to "German",
        "es" to "Spanish",
        "es-la" to "Spanish (LA)",
        "it" to "Italian",
        "pt" to "Portuguese",
        "pt-br" to "Portuguese (BR)",
        "ru" to "Russian",
        "th" to "Thai",
        "vi" to "Vietnamese",
        "ar" to "Arabic",
        "ms" to "Malay",
        "tl" to "Filipino",
        "tr" to "Turkish",
        "pl" to "Polish",
        "uk" to "Ukrainian"
    )

    val languageFlags: Map<String, String> = mapOf(
        "en" to "🇺🇸",
        "id" to "🇮🇩",
        "ja" to "🇯🇵",
        "ko" to "🇰🇷",
        "zh" to "🇨🇳",
        "zh-hk" to "🇭🇰",
        "fr" to "🇫🇷",
        "de" to "🇩🇪",
        "es" to "🇪🇸",
        "es-la" to "🇲🇽",
        "it" to "🇮🇹",
        "pt" to "🇵🇹",
        "pt-br" to "🇧🇷",
        "ru" to "🇷🇺",
        "th" to "🇹🇭",
        "vi" to "🇻🇳",
        "ar" to "🇸🇦",
        "ms" to "🇲🇾",
        "tl" to "🇵🇭",
        "tr" to "🇹🇷",
        "pl" to "🇵🇱",
        "uk" to "🇺🇦"
    )

    val trendingQueries = listOf(
        "Solo Leveling",
        "One Piece",
        "Jujutsu Kaisen",
        "Chainsaw Man",
        "Omniscient Reader",
        "Sakamoto Days",
        "Dandadan",
        "Frieren"
    )

    fun languageDisplay(code: String): String {
        val flag = languageFlags[code] ?: "🌐"
        val name = languageNames[code] ?: code.uppercase()
        return "$flag $name"
    }
}
