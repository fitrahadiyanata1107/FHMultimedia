package com.fh.multimedia.data.remote

import com.fh.multimedia.data.model.AtHomeResponseDto
import com.fh.multimedia.data.model.ChapterFeedResponseDto
import com.fh.multimedia.data.model.CoverListResponseDto
import com.fh.multimedia.data.model.MangaListResponseDto
import com.fh.multimedia.data.model.MangaSingleResponseDto
import com.fh.multimedia.data.model.MangaStatisticsResponseDto
import com.fh.multimedia.data.model.UserCustomListResponseDto
import retrofit2.http.GET
import retrofit2.http.Path
import retrofit2.http.Query
import retrofit2.http.QueryMap

interface MangaDexApi {

    @GET("manga")
    suspend fun getMangaList(
        @Query("limit") limit: Int = 30,
        @Query("offset") offset: Int = 0,
        @Query("title") title: String? = null,
        @Query("ids[]") ids: List<String>? = null,
        @Query("includes[]") includes: List<String> = listOf("cover_art", "author", "artist"),
        @Query("contentRating[]") contentRating: List<String>? = null,
        @Query("status[]") status: List<String>? = null,
        @Query("publicationDemographic[]") demographic: List<String>? = null,
        @Query("originalLanguage[]") originalLanguage: List<String>? = null,
        @Query("availableTranslatedLanguage[]") availableTranslatedLanguage: List<String>? = null,
        @Query("includedTags[]") includedTags: List<String>? = null,
        @Query("hasAvailableChapters") hasAvailableChapters: String? = "true",
        @QueryMap order: Map<String, String> = emptyMap()
    ): MangaListResponseDto

    @GET("manga/{id}")
    suspend fun getMangaById(
        @Path("id") id: String,
        @Query("includes[]") includes: List<String> = listOf("cover_art", "author", "artist")
    ): MangaSingleResponseDto

    @GET("manga/random")
    suspend fun getRandomManga(
        @Query("includes[]") includes: List<String> = listOf("cover_art", "author", "artist"),
        @Query("contentRating[]") contentRating: List<String> = listOf("safe", "suggestive")
    ): MangaSingleResponseDto

    @GET("statistics/manga")
    suspend fun getMangaStatistics(
        @Query("manga[]") mangaIds: List<String>
    ): MangaStatisticsResponseDto

    @GET("manga/{id}/feed")
    suspend fun getMangaChapters(
        @Path("id") mangaId: String,
        @Query("limit") limit: Int = 96,
        @Query("offset") offset: Int = 0,
        @Query("translatedLanguage[]") translatedLanguages: List<String>? = null,
        @Query("includes[]") includes: List<String> = listOf("scanlation_group"),
        @Query("order[chapter]") orderChapter: String = "desc",
        @Query("order[volume]") orderVolume: String = "desc"
    ): ChapterFeedResponseDto

    @GET("cover")
    suspend fun getMangaCovers(
        @Query("manga[]") mangaId: String,
        @Query("limit") limit: Int = 100,
        @Query("order[volume]") orderVolume: String = "asc"
    ): CoverListResponseDto

    @GET("at-home/server/{chapterId}")
    suspend fun getChapterAtHome(
        @Path("chapterId") chapterId: String
    ): AtHomeResponseDto

    @GET("user/{userId}/list")
    suspend fun getUserCustomLists(
        @Path("userId") userId: String = "0dd9b63a-f561-4632-b739-84397cb60ca7",
        @Query("limit") limit: Int = 10
    ): UserCustomListResponseDto
}
