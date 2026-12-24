package com.fh.multimedia.data.source

import com.fh.multimedia.data.model.VideoSourceType
import com.fh.multimedia.data.remote.VideoLibrarySource

/**
 * Adapter wrapping the verified `sankavollerei.web.id` / OtakuDesu / Samehadaku / Donghua API
 * (confirmed via static inspection of `Sankanime_2.2.0_(1).apk`) into the unified [VideoSourceProvider] contract.
 */
class SankaAnimeVideoProvider(
    private val videoLibrarySource: VideoLibrarySource
) : VideoSourceProvider {

    override val sourceId: String = "sanka_anime"
    override val displayName: String = "Sankanime / SankaVollerei"
    override val defaultHeaders: SourceRequestHeaders = SourceRequestHeaders(
        referer = "https://www.sankavollerei.web.id/",
        origin = "https://www.sankavollerei.web.id"
    )

    override suspend fun fetchCatalog(page: Int): Result<List<MediaItem>> =
        videoLibrarySource.fetchHomeCatalog().map { cat ->
            (cat.ongoingAnime + cat.samehadakuRecent + cat.donghuaLatest)
                .distinctBy { "${it.source}_${it.id}" }
                .map { s ->
                    MediaItem(
                        id = s.id,
                        sourceId = sourceId,
                        kind = MediaKind.VIDEO,
                        title = s.title,
                        coverUrl = s.posterUrl,
                        status = s.status,
                        badge = s.episodeBadge,
                        score = s.score
                    )
                }
        }

    override suspend fun search(query: String, page: Int): Result<List<MediaItem>> =
        videoLibrarySource.searchVideos(query, VideoSourceType.OTAKUDESU).map { list ->
            list.map { s ->
                MediaItem(
                    id = s.id,
                    sourceId = sourceId,
                    kind = MediaKind.VIDEO,
                    title = s.title,
                    coverUrl = s.posterUrl,
                    status = s.status,
                    badge = s.episodeBadge,
                    score = s.score
                )
            }
        }

    override suspend fun fetchDetail(id: String): Result<MediaDetail> {
        val dummy = com.fh.multimedia.data.model.VideoSeries(
            id = id,
            source = VideoSourceType.OTAKUDESU,
            title = ""
        )
        return videoLibrarySource.fetchSeriesDetail(dummy).map { d ->
            MediaDetail(
                item = MediaItem(
                    id = d.series.id,
                    sourceId = sourceId,
                    kind = MediaKind.VIDEO,
                    title = d.series.title,
                    coverUrl = d.series.posterUrl,
                    status = d.series.status,
                    badge = d.series.episodeBadge,
                    score = d.series.score
                ),
                synopsis = d.synopsis,
                genres = d.genres,
                studioOrAuthor = d.studio,
                entries = d.episodes.map { ep ->
                    EpisodeOrChapter(
                        id = ep.id,
                        sourceId = sourceId,
                        title = ep.title,
                        number = ep.episodeNumber,
                        date = ep.date
                    )
                }
            )
        }
    }

    override suspend fun resolveStreams(episodeId: String): Result<List<StreamSource>> =
        videoLibrarySource.fetchEpisodeStreams(VideoSourceType.OTAKUDESU, episodeId).map { servers ->
            servers.map { srv ->
                val resolved = videoLibrarySource.resolvePlayableStream(srv).getOrNull()
                StreamSource(
                    name = srv.name,
                    quality = srv.quality,
                    url = resolved?.playUrl ?: srv.url,
                    isDirectMedia = resolved?.isDirectMedia ?: false,
                    headers = resolved?.customHeaders?.ifEmpty { defaultHeaders.toMap() }
                        ?: defaultHeaders.toMap(),
                    subtitles = resolved?.subtitles?.map { sub ->
                        SubtitleRef(label = sub.label, lang = sub.lang, url = sub.url)
                    }.orEmpty()
                )
            }.filter { it.url.isNotBlank() }
        }
}
