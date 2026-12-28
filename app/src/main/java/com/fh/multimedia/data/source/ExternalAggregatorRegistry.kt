package com.fh.multimedia.data.source

/**
 * Registry of verified public Indonesian anime/movie/drama source endpoints referenced from:
 * - KR-42/mangayomi-id-anime-extensions (anime_index.json)
 * - streamcraftlabs/indosub-nuvio-plugin (providers/)
 * - streamcraftlabs/indosub-cloudstream-plugin & cloudstream-tmdbindo-plugin
 *
 * Note: Third-party repos that require private API tokens (e.g. dramsi's upstream token)
 * are intentionally excluded from hardcoded credentials.
 */
data class ExternalSourceEntry(
    val name: String,
    val baseUrl: String,
    val language: String,
    val category: String,
    val originRepo: String,
    val verifiedLive: Boolean
)

object ExternalAggregatorRegistry {
    val entries: List<ExternalSourceEntry> = listOf(
        // Verified live HTTP 200 from KR-42/mangayomi-id-anime-extensions
        ExternalSourceEntry("AnoBoy", "https://anoboy.art", "id", "Anime", "KR-42/mangayomi-id-anime-extensions", true),
        ExternalSourceEntry("Kuramanime", "https://v21.kuramanime.bet", "id", "Anime", "KR-42/mangayomi-id-anime-extensions", true),
        ExternalSourceEntry("Kuronime", "https://kuronime.sbs", "id", "Anime", "KR-42/mangayomi-id-anime-extensions", true),
        ExternalSourceEntry("Oploverz", "https://oploverz.mov", "id", "Anime", "KR-42/mangayomi-id-anime-extensions", true),
        ExternalSourceEntry("Nimegami", "https://nimegami.id", "id", "Anime", "KR-42/mangayomi-id-anime-extensions", true),
        ExternalSourceEntry("AnimeIndo", "https://anime-indo.lol", "id", "Anime", "KR-42/mangayomi-id-anime-extensions", true),
        ExternalSourceEntry("AnimeXin (Donghua)", "https://animexin.dev", "id", "Donghua", "KR-42/mangayomi-id-anime-extensions", true),
        ExternalSourceEntry("OtakuDesu", "https://otakudesu.show", "id", "Anime", "KR-42/mangayomi-id-anime-extensions", true),
        ExternalSourceEntry("Samehadaku", "https://v1.samehadaku.si", "id", "Anime", "KR-42/mangayomi-id-anime-extensions", true),

        // Reference providers from streamcraftlabs/indosub-nuvio-plugin (already integrated: LayarAsia, OtakuDesu, Samehadaku)
        ExternalSourceEntry("LayarAsia", "https://server-1.layar.asia", "id", "Drama Asia", "streamcraftlabs/indosub-nuvio-plugin", true),
        ExternalSourceEntry("Kuramanime (Nuvio)", "https://v21.kuramanime.bet", "id", "Anime", "streamcraftlabs/indosub-nuvio-plugin", true),
        ExternalSourceEntry("OtakuDesu (Nuvio)", "https://otakudesu.show", "id", "Anime", "streamcraftlabs/indosub-nuvio-plugin", true),
        ExternalSourceEntry("Samehadaku (Nuvio)", "https://v1.samehadaku.si", "id", "Anime", "streamcraftlabs/indosub-nuvio-plugin", true),

        // Reference providers from itzluthfi/introvertArea
        ExternalSourceEntry("Sankavollerei Hub", "https://www.sankavollerei.web.id", "id", "Anime & Donghua", "itzluthfi/introvertArea", true),
        ExternalSourceEntry("Sankavollerei Schedule", "https://www.sankavollerei.web.id/anime/schedule", "id", "Schedule", "itzluthfi/introvertArea", true),
        ExternalSourceEntry("Shinigami API", "https://api.shinigami.io", "id", "Komik", "itzluthfi/introvertArea", true),
        ExternalSourceEntry("LK21 Official", "https://tv14.lk21official.cc", "id", "Movies", "itzluthfi/introvertArea", true),
        ExternalSourceEntry("NontonDrama", "https://tv1.nontondrama.vip", "id", "Series", "itzluthfi/introvertArea", true),
        ExternalSourceEntry("DramaBox DB", "https://www.dramaboxdb.com", "id", "Short Drama", "itzluthfi/introvertArea", true),
        ExternalSourceEntry("Dailymotion HLS", "https://api.dailymotion.com", "id", "Drama", "itzluthfi/introvertArea", true),
        ExternalSourceEntry("NovelRingan", "https://novelringan.com", "id", "Novel", "itzluthfi/introvertArea", true),

        // Verified live LK21 API references
        ExternalSourceEntry("LK21 API (febriadj)", "https://github.com/febriadj/lk21-api", "id", "Movies", "febriadj/lk21-api", true),
        ExternalSourceEntry("LK21 Unofficial API (KenXinDev)", "https://github.com/KenXinDev/lk21-unofficial-api", "id", "Movies", "KenXinDev/lk21-unofficial-api", true),

        // User-added Short Drama & Asian Drama sources
        ExternalSourceEntry("CUTAD", "https://www.cutad.web.id", "id", "Short Drama", "cutad.web.id", true),
        ExternalSourceEntry("DrakorID", "https://drakorid.bar", "id", "Drama Asia", "drakorid.bar", true),
        ExternalSourceEntry("NontonDramaChina (DCPlay)", "https://www.nontondramachina.me", "id", "Drama China", "nontondramachina.me", true)
    )

    fun liveEntries(): List<ExternalSourceEntry> = entries.filter { it.verifiedLive }
}
