package com.fh.multimedia.data.source

/**
 * Base contract for any pluggable content source provider.
 */
interface MediaSourceProvider {
    val sourceId: String
    val displayName: String
    val kind: MediaKind
    val defaultHeaders: SourceRequestHeaders
        get() = SourceRequestHeaders()
}

/**
 * Pluggable Video / Anime / Drama source contract.
 */
interface VideoSourceProvider : MediaSourceProvider {
    override val kind: MediaKind get() = MediaKind.VIDEO

    suspend fun fetchCatalog(page: Int = 1): Result<List<MediaItem>>
    suspend fun search(query: String, page: Int = 1): Result<List<MediaItem>>
    suspend fun fetchDetail(id: String): Result<MediaDetail>
    suspend fun resolveStreams(episodeId: String): Result<List<StreamSource>>
}

/**
 * Pluggable Comic / Manga / Manhwa source contract.
 */
interface ComicSourceProvider : MediaSourceProvider {
    override val kind: MediaKind get() = MediaKind.COMIC

    suspend fun fetchCatalog(page: Int = 1): Result<List<MediaItem>>
    suspend fun search(query: String, page: Int = 1): Result<List<MediaItem>>
    suspend fun fetchDetail(id: String): Result<MediaDetail>
    suspend fun fetchPages(chapterId: String): Result<PageContent>
}

/**
 * Pluggable Novel / Light Novel source contract.
 */
interface NovelSourceProvider : MediaSourceProvider {
    override val kind: MediaKind get() = MediaKind.NOVEL

    suspend fun fetchCatalog(page: Int = 1): Result<List<MediaItem>>
    suspend fun search(query: String, page: Int = 1): Result<List<MediaItem>>
    suspend fun fetchDetail(id: String): Result<MediaDetail>
    suspend fun fetchChapterText(chapterId: String): Result<PageContent>
}
