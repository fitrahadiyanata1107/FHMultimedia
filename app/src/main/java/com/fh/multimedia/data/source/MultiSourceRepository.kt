package com.fh.multimedia.data.source

import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import java.util.concurrent.ConcurrentHashMap

/**
 * Central plugin-based repository managing independent [VideoSourceProvider], [ComicSourceProvider],
 * and [NovelSourceProvider] implementations without coupling UI layers to raw source formats.
 *
 * Adding a new source only requires implementing the matching interface and calling the
 * corresponding `register*Provider(...)` method.
 */
class MultiSourceRepository {

    private val videoProviders = ConcurrentHashMap<String, VideoSourceProvider>()
    private val comicProviders = ConcurrentHashMap<String, ComicSourceProvider>()
    private val novelProviders = ConcurrentHashMap<String, NovelSourceProvider>()

    fun registerVideoProvider(provider: VideoSourceProvider) {
        videoProviders[provider.sourceId] = provider
    }

    fun registerComicProvider(provider: ComicSourceProvider) {
        comicProviders[provider.sourceId] = provider
    }

    fun registerNovelProvider(provider: NovelSourceProvider) {
        novelProviders[provider.sourceId] = provider
    }

    fun getVideoProviders(): List<VideoSourceProvider> = videoProviders.values.toList()
    fun getComicProviders(): List<ComicSourceProvider> = comicProviders.values.toList()
    fun getNovelProviders(): List<NovelSourceProvider> = novelProviders.values.toList()

    /**
     * Queries all registered video providers in parallel while isolating individual source failures.
     */
    suspend fun searchAllVideos(query: String, page: Int = 1): List<MediaItem> = coroutineScope {
        videoProviders.values.map { provider ->
            async {
                provider.search(query, page).getOrDefault(emptyList())
            }
        }.awaitAll().flatten().distinctBy { "${it.sourceId}:${it.id}" }
    }

    /**
     * Queries all registered comic providers in parallel while isolating individual source failures.
     */
    suspend fun searchAllComics(query: String, page: Int = 1): List<MediaItem> = coroutineScope {
        comicProviders.values.map { provider ->
            async {
                provider.search(query, page).getOrDefault(emptyList())
            }
        }.awaitAll().flatten().distinctBy { "${it.sourceId}:${it.id}" }
    }

    /**
     * Queries all registered novel providers in parallel while isolating individual source failures.
     */
    suspend fun searchAllNovels(query: String, page: Int = 1): List<MediaItem> = coroutineScope {
        novelProviders.values.map { provider ->
            async {
                provider.search(query, page).getOrDefault(emptyList())
            }
        }.awaitAll().flatten().distinctBy { "${it.sourceId}:${it.id}" }
    }

    fun videoProvider(sourceId: String): VideoSourceProvider? = videoProviders[sourceId]
    fun comicProvider(sourceId: String): ComicSourceProvider? = comicProviders[sourceId]
    fun novelProvider(sourceId: String): NovelSourceProvider? = novelProviders[sourceId]
}
