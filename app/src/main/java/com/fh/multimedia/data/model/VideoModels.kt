package com.fh.multimedia.data.model

enum class VideoSourceType(val label: String) {
    OTAKUDESU("Anime Sub ID"),
    SAMEHADAKU("Samehadaku ID"),
    DONGHUA("Donghua ID"),
    ANIMEINDO("AnimeIndo ID"),
    ANIMASU("Animasu Movie"),
    LAYARASIA("Drama Asia ID"),
    DONGHUAWORLD("Donghua World"),
    DRAMABOX("DramaBox Short ID"),
    WEBDRACIN("WebDracin ID"),
    REELSHORT("ReelShort ID"),
    DRAMASHORT("DramaShort ID"),
    DRACINEMA("DraCinema ID"),
    ANICHIN_CO("Anichin Donghua"),
    ANIMEXIN("AnimeXin Donghua"),
    ANOBOY("AnoBoy ID"),
    KURAMANIME("Kuramanime ID"),
    KURONIME("Kuronime ID"),
    OPLOVERZ("Oploverz ID"),
    NIMEGAMI("Nimegami ID"),
    NONTONANIMEID("NontonAnimeID"),
    ANIMEKU("AnimeKu ID"),
    LK21("LK21 Movies ID"),
    KLIKXXI("KLIKXXI Movies ID"),
    NONTONDRAMA("NontonDrama ID"),
    DRAKORID("DrakorID"),
    CUTAD("CUTAD Short Drama"),
    DCPLAY("NontonDramaChina ID"),
    MOVIES_HD("Movies & Series HD"),
    ANIWAYS("Aniways Anime")
}

data class VideoSeries(
    val id: String,
    val source: VideoSourceType,
    val title: String,
    val posterUrl: String = "",
    val status: String = "Ongoing",
    val episodeBadge: String = "",
    val score: String = "",
    val directEpisodeSlug: String? = null
)

data class VideoEpisode(
    val id: String,
    val title: String,
    val episodeNumber: String = "",
    val date: String = ""
)

data class VideoStreamServer(
    val name: String,
    val quality: String = "Default",
    val url: String = "",
    val serverId: String? = null,
    val source: VideoSourceType = VideoSourceType.OTAKUDESU
)

data class SubtitleTrackItem(
    val label: String,
    val lang: String,
    val url: String
)

data class SubtitleCue(
    val startMs: Long,
    val endMs: Long,
    val originalText: String,
    val translatedText: String? = null
)

data class ResolvedPlayableStream(
    val playUrl: String,
    val isDirectMedia: Boolean,
    val embedUrl: String,
    val subtitles: List<SubtitleTrackItem> = emptyList(),
    val customHeaders: Map<String, String> = emptyMap()
)

data class VideoSeriesDetail(
    val series: VideoSeries,
    val synopsis: String,
    val studio: String = "",
    val genres: List<String> = emptyList(),
    val episodes: List<VideoEpisode> = emptyList(),
    val trailerYoutubeKey: String = ""
)

data class VideoWatchlistEntry(
    val series: VideoSeries,
    val addedAtMillis: Long = System.currentTimeMillis()
)

data class VideoWatchProgressEntry(
    val series: VideoSeries,
    val lastEpisode: VideoEpisode,
    val lastPositionMs: Long = 0L,
    val durationMs: Long = 0L,
    val watchedEpisodeIds: List<String> = emptyList(),
    val updatedAtMillis: Long = System.currentTimeMillis()
)
