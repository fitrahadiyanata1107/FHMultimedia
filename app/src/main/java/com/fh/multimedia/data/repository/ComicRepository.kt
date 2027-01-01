package com.fh.multimedia.data.repository

import com.fh.multimedia.data.model.Chapter
import com.fh.multimedia.data.model.ChapterDto
import com.fh.multimedia.data.model.ChapterPages
import com.fh.multimedia.data.model.Comic
import com.fh.multimedia.data.model.ComicSourceType
import com.fh.multimedia.data.model.CoverArt
import com.fh.multimedia.data.model.ForumActivityItem
import com.fh.multimedia.data.model.ForumComment
import com.fh.multimedia.data.model.MangaDto
import com.fh.multimedia.data.model.MangaStatDto
import com.fh.multimedia.data.model.SearchFilters
import com.fh.multimedia.data.model.SourceFilter
import com.fh.multimedia.data.model.TagGroup
import com.fh.multimedia.data.remote.ExternalCatalogSources
import com.fh.multimedia.data.remote.ForumScraper
import com.fh.multimedia.data.remote.KaizenComicSource
import com.fh.multimedia.data.remote.KomikuSource
import com.fh.multimedia.data.remote.MangaDexApi
import com.fh.multimedia.data.remote.MangaPillSource
import com.fh.multimedia.data.remote.SankaComicSources
import com.fh.multimedia.data.remote.ShinigamiSource
import com.fh.multimedia.data.remote.TranslateService
import com.fh.multimedia.data.remote.WeebCentralSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap

class ComicRepository(
    private val api: MangaDexApi,
    private val komikuSource: KomikuSource,
    private val sankaComicSources: SankaComicSources,
    private val shinigamiSource: ShinigamiSource,
    private val weebCentralSource: WeebCentralSource,
    private val mangaPillSource: MangaPillSource,
    private val kaizenComicSource: KaizenComicSource,
    private val externalSources: ExternalCatalogSources,
    private val translateService: TranslateService,
    private val forumScraper: ForumScraper
) {
    private val comicCache = ConcurrentHashMap<String, Comic>()
    private val komikuChaptersCache = ConcurrentHashMap<String, List<Chapter>>()
    private val bridgedChaptersCache = ConcurrentHashMap<String, List<Chapter>>()
    private val chapterPagesCache = ConcurrentHashMap<String, ChapterPages>()

    fun getCachedComic(id: String): Comic? = comicCache[id]

    suspend fun fetchLatestComics(limit: Int = 30, offset: Int = 0): Result<List<Comic>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val resp = api.getMangaList(
                    limit = limit,
                    offset = offset,
                    order = mapOf("order[updatedAt]" to "desc")
                )
                enrichWithStats(resp.data).also { list ->
                    list.forEach { comicCache[it.id] = it }
                }
            }
        }

    suspend fun fetchTopComics(): Result<List<Comic>> = withContext(Dispatchers.IO) {
        runCatching {
            val curatedIds = runCatching {
                val lists = api.getUserCustomLists().data
                val topList = lists.firstOrNull { it.id == "864f1275-0048-4ffd-b6ee-bde52f3bc80b" }
                    ?: lists.firstOrNull()
                topList?.relationships
                    ?.filter { it.type == "manga" }
                    ?.map { it.id }
                    ?.take(10)
                    .orEmpty()
            }.getOrDefault(emptyList())

            val mangaDtos = if (curatedIds.isNotEmpty()) {
                api.getMangaList(limit = curatedIds.size, ids = curatedIds, hasAvailableChapters = null).data
            } else {
                api.getMangaList(
                    limit = 15,
                    order = mapOf("order[followedCount]" to "desc")
                ).data
            }
            enrichWithStats(mangaDtos).also { list ->
                list.forEach { comicCache[it.id] = it }
            }
        }
    }

    suspend fun fetchPopularComics(limit: Int = 20): Result<List<Comic>> = withContext(Dispatchers.IO) {
        runCatching {
            val resp = api.getMangaList(
                limit = limit,
                order = mapOf("order[followedCount]" to "desc")
            )
            enrichWithStats(resp.data).also { list ->
                list.forEach { comicCache[it.id] = it }
            }
        }
    }

    suspend fun fetchRandomDiscover(): Result<List<Comic>> = withContext(Dispatchers.IO) {
        runCatching {
            val resp = api.getMangaList(
                limit = 40,
                contentRating = listOf("safe", "suggestive"),
                order = mapOf("order[rating]" to "desc")
            )
            val subset = resp.data.shuffled().take(10)
            enrichWithStats(subset).also { list ->
                list.forEach { comicCache[it.id] = it }
            }
        }
    }

    // ==================== Komiku (Bahasa Indonesia) ====================

    suspend fun fetchKomikuLatest(page: Int = 1): Result<List<Comic>> =
        komikuSource.fetchLatest(page).onSuccess { list ->
            list.forEach { comicCache[it.id] = it }
        }

    suspend fun fetchKomikuPopular(page: Int = 1): Result<List<Comic>> =
        komikuSource.fetchPopular(page).onSuccess { list ->
            list.forEach { comicCache[it.id] = it }
        }

    suspend fun fetchKomikuHot(page: Int = 1): Result<List<Comic>> =
        komikuSource.fetchHot(page).onSuccess { list ->
            list.forEach { comicCache[it.id] = it }
        }

    suspend fun fetchKomikuManhwa(page: Int = 1): Result<List<Comic>> =
        komikuSource.fetchByType("manhwa", page).onSuccess { list ->
            list.forEach { comicCache[it.id] = it }
        }

    suspend fun fetchKomikuManhua(page: Int = 1): Result<List<Comic>> =
        komikuSource.fetchByType("manhua", page).onSuccess { list ->
            list.forEach { comicCache[it.id] = it }
        }

    // ==================== External Catalog Sources ====================

    suspend fun fetchAniListTrending(page: Int = 1): Result<List<Comic>> =
        externalSources.fetchAniListTrending(page).onSuccess { list ->
            list.forEach { comicCache[it.id] = it }
        }

    suspend fun fetchJikanTop(page: Int = 1): Result<List<Comic>> =
        externalSources.fetchJikanTop(page).onSuccess { list ->
            list.forEach { comicCache[it.id] = it }
        }

    suspend fun fetchKitsuTrending(offset: Int = 0): Result<List<Comic>> =
        externalSources.fetchKitsuTrending(offset).onSuccess { list ->
            list.forEach { comicCache[it.id] = it }
        }

    // ==================== BacaKomik, KomikIndo & WeebCentral ====================

    suspend fun fetchBacaKomikLatest(): Result<List<Comic>> =
        sankaComicSources.fetchBacaKomikLatest().onSuccess { list ->
            list.forEach { comicCache[it.id] = it }
        }

    suspend fun fetchBacaKomikPopular(): Result<List<Comic>> =
        sankaComicSources.fetchBacaKomikPopular().onSuccess { list ->
            list.forEach { comicCache[it.id] = it }
        }

    suspend fun fetchKomikIndoLatest(): Result<List<Comic>> =
        sankaComicSources.fetchKomikIndoLatest().onSuccess { list ->
            list.forEach { comicCache[it.id] = it }
        }

    suspend fun fetchShinigamiLatest(page: Int = 1): Result<List<Comic>> =
        shinigamiSource.fetchLatest(page).onSuccess { list ->
            list.forEach { comicCache[it.id] = it }
        }

    suspend fun fetchShinigamiPopular(page: Int = 1): Result<List<Comic>> =
        shinigamiSource.fetchPopular(page).onSuccess { list ->
            list.forEach { comicCache[it.id] = it }
        }

    suspend fun fetchWeebCentralLatest(): Result<List<Comic>> =
        weebCentralSource.fetchLatest().onSuccess { list ->
            list.forEach { comicCache[it.id] = it }
        }

    suspend fun fetchMangaPillLatest(): Result<List<Comic>> =
        mangaPillSource.fetchLatest().onSuccess { list ->
            list.forEach { comicCache[it.id] = it }
        }

    suspend fun fetchKaizenPopular(): Result<List<Comic>> =
        kaizenComicSource.fetchPopular().onSuccess { list ->
            list.forEach { comicCache[it.id] = it }
        }

    suspend fun fetchKaizenCategory(genresCsv: String): Result<List<Comic>> =
        kaizenComicSource.fetchByCategory(genresCsv).onSuccess { list ->
            list.forEach { comicCache[it.id] = it }
        }

    // ==================== Detail, Chapters, Pages ====================

    suspend fun fetchMangaById(mangaId: String): Result<Comic> = withContext(Dispatchers.IO) {
        if (KomikuSource.isKomikuComicId(mangaId)) {
            return@withContext komikuSource.fetchDetailAndChapters(mangaId).map { (comic, chapters) ->
                comicCache[mangaId] = comic
                komikuChaptersCache[mangaId] = chapters
                comic
            }
        }

        if (SankaComicSources.isBacaKomikComicId(mangaId)) {
            return@withContext sankaComicSources.fetchBacaKomikDetail(mangaId).map { (comic, chapters) ->
                comicCache[mangaId] = comic
                komikuChaptersCache[mangaId] = chapters
                comic
            }
        }

        if (SankaComicSources.isKomikIndoComicId(mangaId)) {
            return@withContext sankaComicSources.fetchKomikIndoDetail(mangaId).map { (comic, chapters) ->
                comicCache[mangaId] = comic
                komikuChaptersCache[mangaId] = chapters
                comic
            }
        }

        if (ShinigamiSource.isShinigamiComicId(mangaId)) {
            return@withContext shinigamiSource.fetchDetailAndChapters(mangaId).map { (comic, chapters) ->
                comicCache[mangaId] = comic
                komikuChaptersCache[mangaId] = chapters
                comic
            }
        }

        if (WeebCentralSource.isWeebCentralComicId(mangaId)) {
            return@withContext weebCentralSource.fetchDetailAndChapters(mangaId).map { (comic, chapters) ->
                comicCache[mangaId] = comic
                komikuChaptersCache[mangaId] = chapters
                comic
            }
        }

        if (MangaPillSource.isMangaPillComicId(mangaId)) {
            return@withContext mangaPillSource.fetchDetailAndChapters(mangaId).map { (comic, chapters) ->
                comicCache[mangaId] = comic
                komikuChaptersCache[mangaId] = chapters
                comic
            }
        }

        if (KaizenComicSource.isKaizenComicId(mangaId)) {
            return@withContext kaizenComicSource.fetchDetailAndChapters(mangaId).map { (comic, chapters) ->
                comicCache[mangaId] = comic
                komikuChaptersCache[mangaId] = chapters
                comic
            }
        }

        if (ExternalCatalogSources.isExternalCatalogId(mangaId)) {
            val cached = comicCache[mangaId] ?: externalSources.getCached(mangaId)
            return@withContext if (cached != null) Result.success(cached)
            else Result.failure(IllegalStateException("Comic metadata not found in cache"))
        }

        runCatching {
            comicCache[mangaId]?.let { return@runCatching it }
            val dto = api.getMangaById(mangaId).data
                ?: error("Comic not found")
            val enriched = enrichWithStats(listOf(dto)).first()
            comicCache[mangaId] = enriched
            enriched
        }
    }

    suspend fun searchComics(filters: SearchFilters, offset: Int = 0, limit: Int = 24): Result<List<Comic>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val page = (offset / limit) + 1
                val results = when (filters.sourceFilter) {
                    SourceFilter.MANGADEX -> searchMangaDex(filters, offset, limit)
                    SourceFilter.KOMIKU -> searchKomiku(filters, page)
                    SourceFilter.BACAKOMIK -> searchBacaKomik(filters)
                    SourceFilter.KOMIKINDO -> searchKomikIndo(filters)
                    SourceFilter.SHINIGAMI -> searchShinigami(filters, page)
                    SourceFilter.WEEBCENTRAL -> searchWeebCentral(filters)
                    SourceFilter.MANGAPILL -> searchMangaPill(filters)
                    SourceFilter.KAIZEN -> searchKaizen(filters)
                    SourceFilter.ANILIST -> externalSources.searchAniList(filters.query, page, limit).getOrThrow()
                        .also { it.forEach { c -> comicCache[c.id] = c } }
                    SourceFilter.JIKAN -> externalSources.searchJikan(filters.query, page, limit).getOrThrow()
                        .also { it.forEach { c -> comicCache[c.id] = c } }
                    SourceFilter.KITSU -> externalSources.searchKitsu(filters.query, offset, limit).getOrThrow()
                        .also { it.forEach { c -> comicCache[c.id] = c } }
                    SourceFilter.ALL -> coroutineScope {
                        // Bahasa Indonesia priority sources
                        val komJob = async {
                            if (offset == 0 || filters.query.isBlank()) {
                                runCatching { searchKomiku(filters, page) }.getOrDefault(emptyList())
                            } else emptyList()
                        }
                        val bacaJob = async {
                            if (offset == 0 || filters.query.isBlank()) {
                                runCatching { searchBacaKomik(filters) }.getOrDefault(emptyList())
                            } else emptyList()
                        }
                        val indoJob = async {
                            if (offset == 0 || filters.query.isBlank()) {
                                runCatching { searchKomikIndo(filters) }.getOrDefault(emptyList())
                            } else emptyList()
                        }
                        val shinigamiJob = async {
                            if (offset == 0 || filters.query.isBlank()) {
                                runCatching { searchShinigami(filters, page) }.getOrDefault(emptyList())
                            } else emptyList()
                        }
                        // English priority source (WeebCentral + MangaPill + MangaDex)
                        val weebJob = async {
                            if (offset == 0 || filters.query.isBlank()) {
                                runCatching { searchWeebCentral(filters) }.getOrDefault(emptyList())
                            } else emptyList()
                        }
                        val pillJob = async {
                            if (offset == 0 || filters.query.isBlank()) {
                                runCatching { searchMangaPill(filters) }.getOrDefault(emptyList())
                            } else emptyList()
                        }
                        val kaizenJob = async {
                            if (offset == 0 || filters.query.isBlank()) {
                                runCatching { searchKaizen(filters) }.getOrDefault(emptyList())
                            } else emptyList()
                        }
                        val dexJob = async {
                            runCatching { searchMangaDex(filters, offset, 16) }.getOrDefault(emptyList())
                        }
                        // Remaining catalog sources
                        val aniJob = async {
                            runCatching { externalSources.searchAniList(filters.query, page, 10).getOrDefault(emptyList()) }
                                .getOrDefault(emptyList())
                                .also { it.forEach { c -> comicCache[c.id] = c } }
                        }
                        val kitsuJob = async {
                            runCatching { externalSources.searchKitsu(filters.query, offset, 10).getOrDefault(emptyList()) }
                                .getOrDefault(emptyList())
                                .also { it.forEach { c -> comicCache[c.id] = c } }
                        }

                        val allMerged = (komJob.await() + bacaJob.await() + indoJob.await() + shinigamiJob.await() +
                            weebJob.await() + pillJob.await() + kaizenJob.await() + dexJob.await() + aniJob.await() + kitsuJob.await())
                            .distinctBy { it.id }

                        prioritizeByLanguageAndQuery(allMerged, filters.query)
                    }
                }
                if (filters.sourceFilter == SourceFilter.ALL) {
                    results
                } else {
                    prioritizeByLanguageAndQuery(results, filters.query)
                }
            }
        }

    /**
     * Strict language priority for search results:
     * 1. Bahasa Indonesia ("id" / Indo sources)
     * 2. Bahasa Inggris ("en" / English sources)
     * 3. All remaining languages
     * Within the same language tier, higher title relevance to the query appears first.
     */
    private fun prioritizeByLanguageAndQuery(comics: List<Comic>, rawQuery: String): List<Comic> {
        val q = rawQuery.trim().lowercase()
        return comics.sortedWith(
            compareBy<Comic>(
                { languageTierRank(it) },
                { titleRelevanceRank(it, q) },
                { sourceTieBreaker(it.resolvedSource()) }
            )
        )
    }

    private fun languageTierRank(comic: Comic): Int {
        val src = comic.resolvedSource()
        val langs = comic.availableTranslatedLanguages.map { it.lowercase() }
        val hasId = src == ComicSourceType.KOMIKU ||
            src == ComicSourceType.BACAKOMIK ||
            src == ComicSourceType.KOMIKINDO ||
            src == ComicSourceType.SHINIGAMI ||
            langs.any { it == "id" || it == "id-id" || it == "indonesian" }
        if (hasId) return 0

        val hasEn = src == ComicSourceType.WEEBCENTRAL ||
            src == ComicSourceType.MANGAPILL ||
            src == ComicSourceType.KAIZEN ||
            langs.any { it == "en" || it == "en-us" || it == "english" }
        if (hasEn) return 1

        return 2
    }

    private fun titleRelevanceRank(comic: Comic, q: String): Int {
        if (q.isBlank()) return 0
        val title = comic.title.lowercase()
        val alt = comic.altTitle.lowercase()
        return when {
            title == q || alt == q -> 0
            title.startsWith(q) || alt.startsWith(q) -> 1
            title.contains(" $q") || alt.contains(" $q") -> 2
            title.contains(q) || alt.contains(q) -> 3
            else -> 4
        }
    }

    private fun sourceTieBreaker(source: ComicSourceType): Int = when (source) {
        ComicSourceType.KOMIKU -> 0
        ComicSourceType.BACAKOMIK -> 1
        ComicSourceType.KOMIKINDO -> 2
        ComicSourceType.SHINIGAMI -> 3
        ComicSourceType.WEEBCENTRAL -> 4
        ComicSourceType.MANGAPILL -> 5
        ComicSourceType.KAIZEN -> 6
        ComicSourceType.MANGADEX -> 7
        ComicSourceType.ANILIST -> 8
        ComicSourceType.JIKAN -> 9
        ComicSourceType.KITSU -> 10
    }

    private suspend fun searchMangaDex(filters: SearchFilters, offset: Int, limit: Int): List<Comic> {
        val origLangs = buildList {
            if ("manga" in filters.publicationTypes) add("ja")
            if ("manhwa" in filters.publicationTypes) add("ko")
            if ("manhua" in filters.publicationTypes) {
                add("zh")
                add("zh-hk")
            }
        }.ifEmpty { null }

        val orderMap = when (filters.sortBy) {
            "latestUploadedChapter" -> mapOf("order[latestUploadedChapter]" to "desc")
            "followedCount" -> mapOf("order[followedCount]" to "desc")
            "rating" -> mapOf("order[rating]" to "desc")
            "year" -> mapOf("order[year]" to "desc")
            "title" -> mapOf("order[title]" to "asc")
            else -> emptyMap()
        }

        val resp = api.getMangaList(
            limit = limit,
            offset = offset,
            title = filters.query.trim().ifEmpty { null },
            contentRating = filters.ratings.toList().ifEmpty { null },
            status = filters.statuses.toList().ifEmpty { null },
            demographic = filters.demographics.toList().ifEmpty { null },
            originalLanguage = origLangs,
            availableTranslatedLanguage = filters.languages.toList().ifEmpty { null },
            includedTags = filters.tagIds.toList().ifEmpty { null },
            order = orderMap
        )
        return enrichWithStats(resp.data).also { list ->
            list.forEach { comicCache[it.id] = it }
        }
    }

    private suspend fun searchKomiku(filters: SearchFilters, page: Int): List<Comic> {
        val res = when {
            filters.query.isNotBlank() -> komikuSource.search(filters.query)
            filters.publicationTypes.size == 1 -> komikuSource.fetchByType(filters.publicationTypes.first(), page)
            filters.sortBy == "followedCount" || filters.sortBy == "rating" -> komikuSource.fetchPopular(page)
            else -> komikuSource.fetchLatest(page)
        }
        return res.getOrDefault(emptyList()).also { list ->
            list.forEach { comicCache[it.id] = it }
        }
    }

    private suspend fun searchBacaKomik(filters: SearchFilters): List<Comic> {
        val res = when {
            filters.query.isNotBlank() -> sankaComicSources.searchBacaKomik(filters.query)
            filters.sortBy == "followedCount" || filters.sortBy == "rating" -> sankaComicSources.fetchBacaKomikPopular()
            else -> sankaComicSources.fetchBacaKomikLatest()
        }
        return res.getOrDefault(emptyList()).also { list ->
            list.forEach { comicCache[it.id] = it }
        }
    }

    private suspend fun searchKomikIndo(filters: SearchFilters): List<Comic> {
        val res = if (filters.query.isNotBlank()) {
            sankaComicSources.searchKomikIndo(filters.query)
        } else {
            sankaComicSources.fetchKomikIndoLatest()
        }
        return res.getOrDefault(emptyList()).also { list ->
            list.forEach { comicCache[it.id] = it }
        }
    }

    private suspend fun searchShinigami(filters: SearchFilters, page: Int): List<Comic> {
        val res = when {
            filters.query.isNotBlank() -> shinigamiSource.search(filters.query, page)
            filters.sortBy == "followedCount" || filters.sortBy == "rating" -> shinigamiSource.fetchPopular(page)
            else -> shinigamiSource.fetchLatest(page)
        }
        return res.getOrDefault(emptyList()).also { list ->
            list.forEach { comicCache[it.id] = it }
        }
    }

    private suspend fun searchWeebCentral(filters: SearchFilters): List<Comic> {
        val res = if (filters.query.isNotBlank()) {
            weebCentralSource.search(filters.query)
        } else {
            weebCentralSource.fetchLatest()
        }
        return res.getOrDefault(emptyList()).also { list ->
            list.forEach { comicCache[it.id] = it }
        }
    }

    private suspend fun searchMangaPill(filters: SearchFilters): List<Comic> {
        val res = if (filters.query.isNotBlank()) {
            mangaPillSource.search(filters.query)
        } else {
            mangaPillSource.fetchLatest()
        }
        return res.getOrDefault(emptyList()).also { list ->
            list.forEach { comicCache[it.id] = it }
        }
    }

    private suspend fun searchKaizen(filters: SearchFilters): List<Comic> {
        val res = if (filters.query.isNotBlank()) {
            kaizenComicSource.search(filters.query)
        } else {
            kaizenComicSource.fetchPopular()
        }
        return res.getOrDefault(emptyList()).also { list ->
            list.forEach { comicCache[it.id] = it }
        }
    }

    suspend fun fetchChapters(mangaId: String, languageFilter: String? = null): Result<List<Chapter>> =
        withContext(Dispatchers.IO) {
            if (MangaPillSource.isMangaPillComicId(mangaId)) {
                komikuChaptersCache[mangaId]?.let { return@withContext Result.success(it) }
                return@withContext mangaPillSource.fetchDetailAndChapters(mangaId).map { (comic, chapters) ->
                    comicCache[mangaId] = comic
                    komikuChaptersCache[mangaId] = chapters
                    chapters
                }
            }
            if (KaizenComicSource.isKaizenComicId(mangaId)) {
                komikuChaptersCache[mangaId]?.let { return@withContext Result.success(it) }
                return@withContext kaizenComicSource.fetchDetailAndChapters(mangaId).map { (comic, chapters) ->
                    comicCache[mangaId] = comic
                    komikuChaptersCache[mangaId] = chapters
                    chapters
                }
            }
            if (KomikuSource.isKomikuComicId(mangaId)) {
                komikuChaptersCache[mangaId]?.let { return@withContext Result.success(it) }
                return@withContext komikuSource.fetchDetailAndChapters(mangaId).map { (comic, chapters) ->
                    comicCache[mangaId] = comic
                    komikuChaptersCache[mangaId] = chapters
                    chapters
                }
            }

            if (SankaComicSources.isBacaKomikComicId(mangaId)) {
                komikuChaptersCache[mangaId]?.let { return@withContext Result.success(it) }
                return@withContext sankaComicSources.fetchBacaKomikDetail(mangaId).map { (comic, chapters) ->
                    comicCache[mangaId] = comic
                    komikuChaptersCache[mangaId] = chapters
                    chapters
                }
            }

            if (SankaComicSources.isKomikIndoComicId(mangaId)) {
                komikuChaptersCache[mangaId]?.let { return@withContext Result.success(it) }
                return@withContext sankaComicSources.fetchKomikIndoDetail(mangaId).map { (comic, chapters) ->
                    comicCache[mangaId] = comic
                    komikuChaptersCache[mangaId] = chapters
                    chapters
                }
            }

            if (ShinigamiSource.isShinigamiComicId(mangaId)) {
                komikuChaptersCache[mangaId]?.let { return@withContext Result.success(it) }
                return@withContext shinigamiSource.fetchDetailAndChapters(mangaId).map { (comic, chapters) ->
                    comicCache[mangaId] = comic
                    komikuChaptersCache[mangaId] = chapters
                    chapters
                }
            }

            if (WeebCentralSource.isWeebCentralComicId(mangaId)) {
                komikuChaptersCache[mangaId]?.let { return@withContext Result.success(it) }
                return@withContext weebCentralSource.fetchDetailAndChapters(mangaId).map { (comic, chapters) ->
                    comicCache[mangaId] = comic
                    komikuChaptersCache[mangaId] = chapters
                    chapters
                }
            }

            if (ExternalCatalogSources.isExternalCatalogId(mangaId)) {
                if (languageFilter == null || languageFilter == "all") {
                    bridgedChaptersCache[mangaId]?.let { return@withContext Result.success(it) }
                }
                val comic = comicCache[mangaId] ?: externalSources.getCached(mangaId)
                if (comic == null) return@withContext Result.success(emptyList())

                val queries = listOf(comic.title, comic.altTitle).filter { it.isNotBlank() }.distinct()
                val resolved = coroutineScope {
                    val komikuChaptersDeferred = async {
                        runCatching {
                            for (q in queries) {
                                val match = komikuSource.search(q).getOrDefault(emptyList()).firstOrNull()
                                if (match != null) {
                                    val (_, chs) = komikuSource.fetchDetailAndChapters(match.id).getOrThrow()
                                    if (chs.isNotEmpty()) return@runCatching chs
                                }
                            }
                            emptyList<Chapter>()
                        }.getOrDefault(emptyList())
                    }
                    val dexChaptersDeferred = async {
                        runCatching {
                            for (q in queries) {
                                val match = api.getMangaList(limit = 3, title = q).data.firstOrNull()
                                if (match != null) {
                                    val langList = languageFilter?.takeIf { it != "all" }?.let { listOf(it) }
                                    val feed = api.getMangaChapters(
                                        mangaId = match.id,
                                        limit = 96,
                                        offset = 0,
                                        translatedLanguages = langList
                                    )
                                    val mapped = feed.data.map { mapChapterDto(it, match.id) }
                                    if (mapped.isNotEmpty()) return@runCatching mapped
                                }
                            }
                            emptyList<Chapter>()
                        }.getOrDefault(emptyList())
                    }

                    val komCh = if (languageFilter == null || languageFilter == "all" || languageFilter == "id") {
                        komikuChaptersDeferred.await()
                    } else emptyList()
                    val dexCh = dexChaptersDeferred.await()
                    (komCh + dexCh).distinctBy { it.id }.sortedWith(
                        compareBy<Chapter> { ch ->
                            when (ch.translatedLanguage.lowercase()) {
                                "id", "id-id" -> 0
                                "en", "en-us" -> 1
                                else -> 2
                            }
                        }
                    )
                }
                if (languageFilter == null || languageFilter == "all") {
                    bridgedChaptersCache[mangaId] = resolved
                }
                return@withContext Result.success(resolved)
            }

            runCatching {
                val all = mutableListOf<Chapter>()
                var offset = 0
                val batchSize = 96
                val langList = languageFilter?.takeIf { it != "all" }?.let { listOf(it) }

                for (batch in 0 until 4) {
                    val resp = api.getMangaChapters(
                        mangaId = mangaId,
                        limit = batchSize,
                        offset = offset,
                        translatedLanguages = langList
                    )
                    val mapped = resp.data.map { mapChapterDto(it, mangaId) }
                    all += mapped
                    if (resp.data.size < batchSize) break
                    offset += batchSize
                }
                all.distinctBy { it.id }.sortedWith(
                    compareBy<Chapter> { ch ->
                        when (ch.translatedLanguage.lowercase()) {
                            "id", "id-id" -> 0
                            "en", "en-us" -> 1
                            else -> 2
                        }
                    }
                )
            }
        }

    suspend fun fetchChapterPages(chapterId: String): Result<ChapterPages> = withContext(Dispatchers.IO) {
        chapterPagesCache[chapterId]?.let { return@withContext Result.success(it) }

        if (KomikuSource.isKomikuChapterId(chapterId)) {
            return@withContext komikuSource.fetchChapterPages(chapterId).onSuccess { pages ->
                chapterPagesCache[chapterId] = pages
            }
        }

        if (SankaComicSources.isBacaKomikChapterId(chapterId)) {
            return@withContext sankaComicSources.fetchBacaKomikChapterPages(chapterId).onSuccess { pages ->
                chapterPagesCache[chapterId] = pages
            }
        }

        if (SankaComicSources.isKomikIndoChapterId(chapterId)) {
            return@withContext sankaComicSources.fetchKomikIndoChapterPages(chapterId).onSuccess { pages ->
                chapterPagesCache[chapterId] = pages
            }
        }

        if (ShinigamiSource.isShinigamiChapterId(chapterId)) {
            return@withContext shinigamiSource.fetchChapterPages(chapterId).onSuccess { pages ->
                chapterPagesCache[chapterId] = pages
            }
        }

        if (WeebCentralSource.isWeebCentralChapterId(chapterId)) {
            return@withContext weebCentralSource.fetchChapterPages(chapterId).onSuccess { pages ->
                chapterPagesCache[chapterId] = pages
            }
        }

        if (MangaPillSource.isMangaPillChapterId(chapterId)) {
            return@withContext mangaPillSource.fetchChapterPages(chapterId).onSuccess { pages ->
                chapterPagesCache[chapterId] = pages
            }
        }

        if (KaizenComicSource.isKaizenChapterId(chapterId)) {
            return@withContext kaizenComicSource.fetchChapterPages(chapterId).onSuccess { pages ->
                chapterPagesCache[chapterId] = pages
            }
        }

        runCatching {
            val resp = api.getChapterAtHome(chapterId)
            val base = resp.baseUrl.trimEnd('/')
            val hash = resp.chapter.hash
            val dataUrls = resp.chapter.data.map { "$base/data/$hash/$it" }
            val dataSaverUrls = resp.chapter.dataSaver.map { "$base/data-saver/$hash/$it" }
            ChapterPages(
                chapterId = chapterId,
                dataUrls = dataUrls,
                dataSaverUrls = dataSaverUrls
            ).also { chapterPagesCache[chapterId] = it }
        }
    }

    suspend fun fetchCoverArts(mangaId: String): Result<List<CoverArt>> = withContext(Dispatchers.IO) {
        if (KomikuSource.isKomikuComicId(mangaId) ||
            SankaComicSources.isBacaKomikComicId(mangaId) ||
            SankaComicSources.isKomikIndoComicId(mangaId) ||
            ShinigamiSource.isShinigamiComicId(mangaId) ||
            WeebCentralSource.isWeebCentralComicId(mangaId) ||
            MangaPillSource.isMangaPillComicId(mangaId) ||
            KaizenComicSource.isKaizenComicId(mangaId) ||
            ExternalCatalogSources.isExternalCatalogId(mangaId)
        ) {
            val cached = comicCache[mangaId]
            return@withContext if (cached != null && cached.coverLargeUrl.isNotBlank()) {
                Result.success(
                    listOf(
                        CoverArt(
                            id = "cover_$mangaId",
                            mangaId = mangaId,
                            fileName = "cover.jpg",
                            volume = "1",
                            locale = "en",
                            imageUrl = cached.coverLargeUrl,
                            thumb256 = cached.coverImageUrl
                        )
                    )
                )
            } else {
                Result.success(emptyList())
            }
        }

        runCatching {
            val resp = api.getMangaCovers(mangaId)
            resp.data.mapNotNull { cover ->
                val fileName = cover.attributes.fileName ?: return@mapNotNull null
                val imageUrl = "https://uploads.mangadex.org/covers/$mangaId/$fileName"
                val thumb256 = "https://uploads.mangadex.org/covers/$mangaId/$fileName.256.jpg"
                CoverArt(
                    id = cover.id,
                    mangaId = mangaId,
                    fileName = fileName,
                    volume = cover.attributes.volume,
                    locale = cover.attributes.locale,
                    imageUrl = imageUrl,
                    thumb256 = thumb256
                )
            }
        }
    }

    suspend fun translateLines(
        texts: List<String>,
        targetLang: String,
        sourceLangHint: String? = null
    ): Map<String, String> {
        return translateService.translateBatch(
            texts = texts,
            targetLang = targetLang,
            sourceLangHint = sourceLangHint,
            domain = com.fh.multimedia.ai.TranslationDomain.COMIC_DIALOGUE
        )
    }

    suspend fun fetchLatestForumActivity(): List<ForumActivityItem> =
        forumScraper.fetchLatestActivity()

    suspend fun fetchForumComments(threadId: Int, repliesCount: Int): List<ForumComment> =
        forumScraper.fetchThreadComments(threadId, repliesCount)

    private suspend fun enrichWithStats(dtos: List<MangaDto>): List<Comic> {
        val valid = dtos.filter { dto ->
            dto.relationships.any { it.type == "cover_art" }
        }
        if (valid.isEmpty()) return emptyList()

        val statsMap: Map<String, MangaStatDto> = runCatching {
            api.getMangaStatistics(valid.map { it.id }).statistics.orEmpty()
        }.getOrDefault(emptyMap())

        return valid.map { dto ->
            mapMangaDto(dto, statsMap[dto.id])
        }
    }

    private fun mapMangaDto(dto: MangaDto, stat: MangaStatDto?): Comic {
        val attrs = dto.attributes
        val primaryTitle = attrs.title?.get("en")
            ?: attrs.title?.values?.firstOrNull()
            ?: attrs.altTitles?.firstOrNull()?.values?.firstOrNull()
            ?: "Untitled"

        val altTitle = attrs.altTitles?.firstOrNull()?.values?.firstOrNull().orEmpty()
        val description = attrs.description?.get("en")
            ?: attrs.description?.values?.firstOrNull()
            ?: "No description available."

        val coverFile = dto.relationships
            .firstOrNull { it.type == "cover_art" }
            ?.attributes
            ?.asJsonObject
            ?.get("fileName")
            ?.asString

        val coverThumb = if (!coverFile.isNullOrBlank()) {
            "https://uploads.mangadex.org/covers/${dto.id}/$coverFile.256.jpg"
        } else ""
        val coverLarge = if (!coverFile.isNullOrBlank()) {
            "https://uploads.mangadex.org/covers/${dto.id}/$coverFile.512.jpg"
        } else ""

        val authors = dto.relationships
            .filter { it.type == "author" }
            .mapNotNull { rel ->
                runCatching { rel.attributes?.asJsonObject?.get("name")?.asString }.getOrNull()
            }
            .distinct()

        val artists = dto.relationships
            .filter { it.type == "artist" }
            .mapNotNull { rel ->
                runCatching { rel.attributes?.asJsonObject?.get("name")?.asString }.getOrNull()
            }
            .distinct()

        val tagEntries = attrs.tags.orEmpty()
        val grouped = tagEntries
            .groupBy { it.attributes?.group ?: "Other" }
            .map { (group, list) ->
                TagGroup(
                    group = group,
                    tags = list.mapNotNull { it.attributes?.name?.get("en") }
                )
            }
        val flatTags = tagEntries.mapNotNull { it.attributes?.name?.get("en") }

        return Comic(
            id = dto.id,
            source = ComicSourceType.MANGADEX,
            title = primaryTitle,
            altTitle = altTitle,
            description = description,
            contentRating = attrs.contentRating ?: "safe",
            status = attrs.status ?: "unknown",
            year = attrs.year,
            updatedAt = attrs.updatedAt ?: "",
            tags = grouped,
            flatTags = flatTags,
            coverImageUrl = coverThumb,
            coverLargeUrl = coverLarge,
            authors = authors,
            artists = artists,
            demographic = attrs.publicationDemographic,
            availableTranslatedLanguages = attrs.availableTranslatedLanguages.orEmpty(),
            latestUploadedChapter = attrs.latestUploadedChapter,
            originalLanguage = attrs.originalLanguage ?: "ja",
            averageRating = stat?.rating?.average,
            bayesianRating = stat?.rating?.bayesian,
            follows = stat?.follows ?: 0,
            commentsThreadId = stat?.comments?.threadId,
            commentsCount = stat?.comments?.repliesCount ?: 0
        )
    }

    private fun mapChapterDto(dto: ChapterDto, mangaId: String): Chapter {
        val attrs = dto.attributes
        val chNum = attrs.chapter ?: "0"
        val chTitle = attrs.title?.takeIf { it.isNotBlank() } ?: "Chapter $chNum"
        val groupName = dto.relationships
            .firstOrNull { it.type == "scanlation_group" }
            ?.attributes
            ?.let { el -> runCatching { el.asJsonObject?.get("name")?.asString }.getOrNull() }

        return Chapter(
            id = dto.id,
            mangaId = mangaId,
            chapter = chNum,
            volume = attrs.volume,
            title = chTitle,
            pageCount = attrs.pages ?: 0,
            translatedLanguage = attrs.translatedLanguage ?: "en",
            publishAt = attrs.publishAt ?: "",
            readableAt = attrs.readableAt ?: "",
            externalUrl = attrs.externalUrl,
            isUnavailable = attrs.isUnavailable ?: false,
            scanlationGroup = groupName
        )
    }
}
