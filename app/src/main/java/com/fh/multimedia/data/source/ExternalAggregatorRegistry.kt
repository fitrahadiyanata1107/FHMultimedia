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
        ExternalSourceEntry("Samehadaku (Nuvio)", "https://v1.samehadaku.si", "id", "Anime", "streamcraftlabs/indosub-nuvio-plugin", true)
    )

    fun liveEntries(): List<ExternalSourceEntry> = entries.filter { it.verifiedLive }
}
