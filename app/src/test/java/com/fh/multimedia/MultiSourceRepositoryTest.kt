package com.fh.multimedia

import com.fh.multimedia.data.source.ComicSourceProvider
import com.fh.multimedia.data.source.HeaderInjectingInterceptor
import com.fh.multimedia.data.source.MediaDetail
import com.fh.multimedia.data.source.MediaItem
import com.fh.multimedia.data.source.MediaKind
import com.fh.multimedia.data.source.MultiSourceRepository
import com.fh.multimedia.data.source.NovelSourceProvider
import com.fh.multimedia.data.source.PageContent
import com.fh.multimedia.data.source.SourceRequestHeaders
import com.fh.multimedia.data.source.StreamSource
import com.fh.multimedia.data.source.VideoSourceProvider
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Unit tests verifying the pluggable [MultiSourceRepository], unified models, and dynamic header injection.
 */
class MultiSourceRepositoryTest {

    @Test
    fun `given registered video providers with one failing, when searching all, then isolates error and returns valid items`() = runTest {
        val repo = MultiSourceRepository()
        repo.registerVideoProvider(object : VideoSourceProvider {
            override val sourceId = "ok_src"
            override val displayName = "OK Source"
            override suspend fun fetchCatalog(page: Int) = Result.success(emptyList<MediaItem>())
            override suspend fun search(query: String, page: Int) = Result.success(
                listOf(MediaItem("ep1", sourceId, MediaKind.VIDEO, "Demo Anime $query"))
            )
            override suspend fun fetchDetail(id: String) = Result.success(
                MediaDetail(MediaItem(id, sourceId, MediaKind.VIDEO, "Demo"))
            )
            override suspend fun resolveStreams(episodeId: String) = Result.success(
                listOf(StreamSource("Direct", "720p", "https://example.com/v.mp4", true))
            )
        })
        repo.registerVideoProvider(object : VideoSourceProvider {
            override val sourceId = "broken_src"
            override val displayName = "Broken Source"
            override suspend fun fetchCatalog(page: Int) = Result.failure<List<MediaItem>>(RuntimeException("down"))
            override suspend fun search(query: String, page: Int) = Result.failure<List<MediaItem>>(RuntimeException("down"))
            override suspend fun fetchDetail(id: String) = Result.failure<MediaDetail>(RuntimeException("down"))
            override suspend fun resolveStreams(episodeId: String) = Result.failure<List<StreamSource>>(RuntimeException("down"))
        })

        val results = repo.searchAllVideos("naruto")
        assertEquals(1, results.size)
        assertEquals("ok_src", results.first().sourceId)
    }

    @Test
    fun `given comic and novel providers, when registered, then accessible by sourceId`() = runTest {
        val repo = MultiSourceRepository()
        repo.registerComicProvider(object : ComicSourceProvider {
            override val sourceId = "comic_demo"
            override val displayName = "Comic Demo"
            override suspend fun fetchCatalog(page: Int) = Result.success(emptyList<MediaItem>())
            override suspend fun search(query: String, page: Int) = Result.success(emptyList<MediaItem>())
            override suspend fun fetchDetail(id: String) = Result.failure<MediaDetail>(NotImplementedError())
            override suspend fun fetchPages(chapterId: String) = Result.success(PageContent(imageUrls = listOf("https://img.example.com/1.jpg")))
        })
        repo.registerNovelProvider(object : NovelSourceProvider {
            override val sourceId = "novel_demo"
            override val displayName = "Novel Demo"
            override suspend fun fetchCatalog(page: Int) = Result.success(emptyList<MediaItem>())
            override suspend fun search(query: String, page: Int) = Result.success(emptyList<MediaItem>())
            override suspend fun fetchDetail(id: String) = Result.failure<MediaDetail>(NotImplementedError())
            override suspend fun fetchChapterText(chapterId: String) = Result.success(PageContent(textParagraphs = listOf("Bab 1")))
        })

        assertTrue(repo.comicProvider("comic_demo") != null)
        assertTrue(repo.novelProvider("novel_demo") != null)
    }

    @Test
    fun `given dynamic host rules, when resolving headers, then injects referer and bearer token`() {
        val interceptor = HeaderInjectingInterceptor()
        interceptor.registerRule(
            "sankavollerei",
            SourceRequestHeaders(referer = "https://www.sankavollerei.web.id/", authToken = "tok123")
        )
        val headers = interceptor.resolveHeadersForHost("www.sankavollerei.web.id")
        assertEquals("https://www.sankavollerei.web.id/", headers["Referer"])
        assertEquals("Bearer tok123", headers["Authorization"])
    }
}
