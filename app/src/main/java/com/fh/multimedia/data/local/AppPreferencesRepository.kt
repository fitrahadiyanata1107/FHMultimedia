package com.fh.multimedia.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.fh.multimedia.data.model.AccountSyncSnapshot
import com.fh.multimedia.data.model.BookmarkEntry
import com.fh.multimedia.data.model.Chapter
import com.fh.multimedia.data.model.Comic
import com.fh.multimedia.data.model.FavoriteEntry
import com.fh.multimedia.data.model.LlmProvider
import com.fh.multimedia.data.model.NovelBookmarkEntry
import com.fh.multimedia.data.model.NovelChapter
import com.fh.multimedia.data.model.NovelHistoryEntry
import com.fh.multimedia.data.model.NovelItem
import com.fh.multimedia.data.model.ReadingHistoryEntry
import com.fh.multimedia.data.model.UserPreferences
import com.fh.multimedia.data.model.VideoEpisode
import com.fh.multimedia.data.model.VideoSeries
import com.fh.multimedia.data.model.VideoWatchProgressEntry
import com.fh.multimedia.data.model.VideoWatchlistEntry
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "fh_multimedia_prefs")

class AppPreferencesRepository(private val context: Context) {

    private val gson = Gson()
    @Volatile
    var onLocalDataMutated: (() -> Unit)? = null

    private fun notifyMutated() {
        onLocalDataMutated?.invoke()
    }

    private object Keys {
        val PREFERENCES = stringPreferencesKey("user_preferences")
        val HISTORY = stringPreferencesKey("reading_history")
        val BOOKMARKS = stringPreferencesKey("bookmarks")
        val FAVORITES = stringPreferencesKey("favorites")
        val SEARCH_HISTORY = stringPreferencesKey("search_history")
        val VIDEO_WATCHLIST = stringPreferencesKey("video_watchlist")
        val VIDEO_HISTORY = stringPreferencesKey("video_history")
        val UNPLAYABLE_VIDEOS = stringPreferencesKey("unplayable_videos_v2")
        val NOVEL_BOOKMARKS = stringPreferencesKey("novel_bookmarks")
        val NOVEL_HISTORY = stringPreferencesKey("novel_history")
    }

    @Suppress("SENSELESS_COMPARISON")
    private fun sanitizePreferences(raw: UserPreferences?): UserPreferences {
        if (raw == null) return UserPreferences()
        return raw.copy(
            ttsRate = if (raw.ttsRateCustomized != true && raw.ttsRate in 0.98f..1.02f) {
                1.35f
            } else {
                raw.ttsRate.coerceIn(0.70f, 2.25f)
            },
            useLlmNarrative = raw.useLlmNarrative ?: true,
            llmProvider = raw.llmProvider ?: LlmProvider.LOCAL_HERMES_LLM,
            llmApiKey = if (raw.llmApiKey == null) "" else raw.llmApiKey,
            llmModel = if (raw.llmModel == null || raw.llmModel.isBlank()) "gemini-2.5-flash" else raw.llmModel,
            llmBaseUrl = if (raw.llmBaseUrl == null) "" else raw.llmBaseUrl,
            localLlmModelId = if (raw.localLlmModelId == null || raw.localLlmModelId.isBlank()) "hermes_storyteller_builtin" else raw.localLlmModelId,
            hermesAutonomousEnabled = raw.hermesAutonomousEnabled ?: false,
            hermesEnabled = raw.hermesEnabled ?: true,
            expressiveTtsEnabled = raw.expressiveTtsEnabled ?: true,
            ttsEngineMode = if (raw.ttsModeCustomized != true && (raw.ttsEngineMode.isNullOrBlank() || raw.ttsEngineMode == "SHERPA_NEURAL_OFFLINE")) {
                "GEMINI_NATIVE_TTS"
            } else {
                raw.ttsEngineMode?.ifBlank { null } ?: "GEMINI_NATIVE_TTS"
            },
            ttsCloudApiKey = if (raw.ttsKeyCustomized != true && raw.ttsCloudApiKey.isNullOrBlank()) {
                com.fh.multimedia.data.model.DEFAULT_OPTIONAL_GEMINI_API_KEY
            } else {
                raw.ttsCloudApiKey ?: ""
            },
            ttsKeyCustomized = raw.ttsKeyCustomized ?: false,
            ttsModeCustomized = raw.ttsModeCustomized ?: false,
            ttsRateCustomized = raw.ttsRateCustomized ?: false,
            ttsElevenVoiceId = raw.ttsElevenVoiceId?.ifBlank { null } ?: "21m00Tcm4TlvDq8ikWAM",
            sherpaModelId = raw.sherpaModelId?.ifBlank { null } ?: "id_news_medium",
            googleAccountEmail = raw.googleAccountEmail ?: "",
            googleAccountName = raw.googleAccountName ?: "",
            cloudSyncUrl = raw.cloudSyncUrl ?: "",
            autoCloudSync = raw.autoCloudSync ?: true
        )
    }

    val preferencesFlow: Flow<UserPreferences> = context.dataStore.data.map { prefs ->
        val parsed = prefs[Keys.PREFERENCES]?.let { json ->
            runCatching { gson.fromJson(json, UserPreferences::class.java) }.getOrNull()
        }
        sanitizePreferences(parsed)
    }

    val historyFlow: Flow<List<ReadingHistoryEntry>> = context.dataStore.data.map { prefs ->
        prefs[Keys.HISTORY]?.let { json ->
            val type = object : TypeToken<List<ReadingHistoryEntry>>() {}.type
            runCatching { gson.fromJson<List<ReadingHistoryEntry>>(json, type) }.getOrNull()
        } ?: emptyList()
    }

    val bookmarksFlow: Flow<List<BookmarkEntry>> = context.dataStore.data.map { prefs ->
        prefs[Keys.BOOKMARKS]?.let { json ->
            val type = object : TypeToken<List<BookmarkEntry>>() {}.type
            runCatching { gson.fromJson<List<BookmarkEntry>>(json, type) }.getOrNull()
        } ?: emptyList()
    }

    val favoritesFlow: Flow<List<FavoriteEntry>> = context.dataStore.data.map { prefs ->
        prefs[Keys.FAVORITES]?.let { json ->
            val type = object : TypeToken<List<FavoriteEntry>>() {}.type
            runCatching { gson.fromJson<List<FavoriteEntry>>(json, type) }.getOrNull()
        } ?: emptyList()
    }

    val searchHistoryFlow: Flow<List<String>> = context.dataStore.data.map { prefs ->
        prefs[Keys.SEARCH_HISTORY]?.let { json ->
            val type = object : TypeToken<List<String>>() {}.type
            runCatching { gson.fromJson<List<String>>(json, type) }.getOrNull()
        } ?: emptyList()
    }

    val videoWatchlistFlow: Flow<List<VideoWatchlistEntry>> = context.dataStore.data.map { prefs ->
        prefs[Keys.VIDEO_WATCHLIST]?.let { json ->
            val type = object : TypeToken<List<VideoWatchlistEntry>>() {}.type
            runCatching { gson.fromJson<List<VideoWatchlistEntry>>(json, type) }.getOrNull()
        } ?: emptyList()
    }

    val videoHistoryFlow: Flow<List<VideoWatchProgressEntry>> = context.dataStore.data.map { prefs ->
        prefs[Keys.VIDEO_HISTORY]?.let { json ->
            val type = object : TypeToken<List<VideoWatchProgressEntry>>() {}.type
            runCatching { gson.fromJson<List<VideoWatchProgressEntry>>(json, type) }.getOrNull()
        } ?: emptyList()
    }

    val unplayableVideosFlow: Flow<Set<String>> = context.dataStore.data.map { prefs ->
        prefs[Keys.UNPLAYABLE_VIDEOS]?.let { json ->
            val type = object : TypeToken<Set<String>>() {}.type
            runCatching { gson.fromJson<Set<String>>(json, type) }.getOrNull()
        } ?: emptySet()
    }

    val novelBookmarksFlow: Flow<List<NovelBookmarkEntry>> = context.dataStore.data.map { prefs ->
        prefs[Keys.NOVEL_BOOKMARKS]?.let { json ->
            val type = object : TypeToken<List<NovelBookmarkEntry>>() {}.type
            runCatching { gson.fromJson<List<NovelBookmarkEntry>>(json, type) }.getOrNull()
        } ?: emptyList()
    }

    val novelHistoryFlow: Flow<List<NovelHistoryEntry>> = context.dataStore.data.map { prefs ->
        prefs[Keys.NOVEL_HISTORY]?.let { json ->
            val type = object : TypeToken<List<NovelHistoryEntry>>() {}.type
            runCatching { gson.fromJson<List<NovelHistoryEntry>>(json, type) }.getOrNull()
        } ?: emptyList()
    }

    suspend fun updatePreferences(transform: (UserPreferences) -> UserPreferences) {
        context.dataStore.edit { prefs ->
            val current = sanitizePreferences(
                prefs[Keys.PREFERENCES]?.let {
                    runCatching { gson.fromJson(it, UserPreferences::class.java) }.getOrNull()
                }
            )
            prefs[Keys.PREFERENCES] = gson.toJson(transform(current))
        }
    }

    suspend fun recordReadingProgress(
        comic: Comic,
        chapter: Chapter,
        pageIndex: Int,
        totalPages: Int,
        totalChaptersCount: Int
    ) {
        context.dataStore.edit { prefs ->
            val type = object : TypeToken<List<ReadingHistoryEntry>>() {}.type
            val list = prefs[Keys.HISTORY]?.let {
                runCatching { gson.fromJson<List<ReadingHistoryEntry>>(it, type) }.getOrNull()
            }?.toMutableList() ?: mutableListOf()

            val existingIdx = list.indexOfFirst { it.comic.id == comic.id }
            val updatedEntry = if (existingIdx >= 0) {
                val existing = list[existingIdx]
                val readIds = (existing.readChapterIds + chapter.id).distinct()
                list.removeAt(existingIdx)
                existing.copy(
                    comic = comic,
                    lastChapter = chapter,
                    lastPageIndex = pageIndex,
                    totalPages = maxOf(totalPages, existing.totalPages),
                    readChapterIds = readIds,
                    totalChaptersCount = maxOf(totalChaptersCount, existing.totalChaptersCount),
                    lastReadAtMillis = System.currentTimeMillis()
                )
            } else {
                ReadingHistoryEntry(
                    comic = comic,
                    lastChapter = chapter,
                    lastPageIndex = pageIndex,
                    totalPages = totalPages,
                    readChapterIds = listOf(chapter.id),
                    totalChaptersCount = totalChaptersCount,
                    lastReadAtMillis = System.currentTimeMillis()
                )
            }
            list.add(0, updatedEntry)
            prefs[Keys.HISTORY] = gson.toJson(list.take(60))
        }
        notifyMutated()
    }

    suspend fun removeHistoryItem(comicId: String) {
        context.dataStore.edit { prefs ->
            val type = object : TypeToken<List<ReadingHistoryEntry>>() {}.type
            val list = prefs[Keys.HISTORY]?.let {
                runCatching { gson.fromJson<List<ReadingHistoryEntry>>(it, type) }.getOrNull()
            }.orEmpty().filterNot { it.comic.id == comicId }
            prefs[Keys.HISTORY] = gson.toJson(list)
        }
    }

    suspend fun clearHistory() {
        context.dataStore.edit { it.remove(Keys.HISTORY) }
    }

    suspend fun toggleBookmark(comic: Comic) {
        context.dataStore.edit { prefs ->
            val type = object : TypeToken<List<BookmarkEntry>>() {}.type
            val list = prefs[Keys.BOOKMARKS]?.let {
                runCatching { gson.fromJson<List<BookmarkEntry>>(it, type) }.getOrNull()
            }?.toMutableList() ?: mutableListOf()

            val idx = list.indexOfFirst { it.comic.id == comic.id }
            if (idx >= 0) {
                list.removeAt(idx)
            } else {
                list.add(0, BookmarkEntry(comic, System.currentTimeMillis()))
            }
            prefs[Keys.BOOKMARKS] = gson.toJson(list.take(100))
        }
        notifyMutated()
    }

    suspend fun toggleFavoriteChapter(comic: Comic, chapter: Chapter) {
        context.dataStore.edit { prefs ->
            val type = object : TypeToken<List<FavoriteEntry>>() {}.type
            val list = prefs[Keys.FAVORITES]?.let {
                runCatching { gson.fromJson<List<FavoriteEntry>>(it, type) }.getOrNull()
            }?.toMutableList() ?: mutableListOf()

            val idx = list.indexOfFirst { it.comic.id == comic.id }
            if (idx >= 0) {
                val entry = list[idx]
                val hasChapter = entry.chapters.any { it.id == chapter.id }
                val newChapters = if (hasChapter) {
                    entry.chapters.filterNot { it.id == chapter.id }
                } else {
                    listOf(chapter) + entry.chapters
                }
                if (newChapters.isEmpty()) {
                    list.removeAt(idx)
                } else {
                    list[idx] = entry.copy(comic = comic, chapters = newChapters, favoritedAtMillis = System.currentTimeMillis())
                }
            } else {
                list.add(0, FavoriteEntry(comic = comic, chapters = listOf(chapter)))
            }
            prefs[Keys.FAVORITES] = gson.toJson(list)
        }
        notifyMutated()
    }

    suspend fun toggleFavoriteComic(comic: Comic) {
        context.dataStore.edit { prefs ->
            val type = object : TypeToken<List<FavoriteEntry>>() {}.type
            val list = prefs[Keys.FAVORITES]?.let {
                runCatching { gson.fromJson<List<FavoriteEntry>>(it, type) }.getOrNull()
            }?.toMutableList() ?: mutableListOf()

            val idx = list.indexOfFirst { it.comic.id == comic.id }
            if (idx >= 0) {
                list.removeAt(idx)
            } else {
                list.add(0, FavoriteEntry(comic = comic, chapters = emptyList()))
            }
            prefs[Keys.FAVORITES] = gson.toJson(list)
        }
    }

    suspend fun addSearchQuery(query: String) {
        val clean = query.trim()
        if (clean.isEmpty()) return
        context.dataStore.edit { prefs ->
            val type = object : TypeToken<List<String>>() {}.type
            val list = prefs[Keys.SEARCH_HISTORY]?.let {
                runCatching { gson.fromJson<List<String>>(it, type) }.getOrNull()
            }?.toMutableList() ?: mutableListOf()

            list.removeAll { it.equals(clean, ignoreCase = true) }
            list.add(0, clean)
            prefs[Keys.SEARCH_HISTORY] = gson.toJson(list.take(20))
        }
    }

    suspend fun removeSearchQuery(query: String) {
        context.dataStore.edit { prefs ->
            val type = object : TypeToken<List<String>>() {}.type
            val list = prefs[Keys.SEARCH_HISTORY]?.let {
                runCatching { gson.fromJson<List<String>>(it, type) }.getOrNull()
            }.orEmpty().filterNot { it == query }
            prefs[Keys.SEARCH_HISTORY] = gson.toJson(list)
        }
    }

    suspend fun clearSearchHistory() {
        context.dataStore.edit { it.remove(Keys.SEARCH_HISTORY) }
    }

    suspend fun toggleVideoWatchlist(series: VideoSeries) {
        context.dataStore.edit { prefs ->
            val type = object : TypeToken<List<VideoWatchlistEntry>>() {}.type
            val list = prefs[Keys.VIDEO_WATCHLIST]?.let {
                runCatching { gson.fromJson<List<VideoWatchlistEntry>>(it, type) }.getOrNull()
            }?.toMutableList() ?: mutableListOf()

            val idx = list.indexOfFirst { it.series.id == series.id && it.series.source == series.source }
            if (idx >= 0) {
                list.removeAt(idx)
            } else {
                list.add(0, VideoWatchlistEntry(series, System.currentTimeMillis()))
            }
            prefs[Keys.VIDEO_WATCHLIST] = gson.toJson(list.take(120))
        }
        notifyMutated()
    }

    suspend fun recordVideoProgress(
        series: VideoSeries,
        episode: VideoEpisode,
        positionMs: Long,
        durationMs: Long
    ) {
        context.dataStore.edit { prefs ->
            val type = object : TypeToken<List<VideoWatchProgressEntry>>() {}.type
            val list = prefs[Keys.VIDEO_HISTORY]?.let {
                runCatching { gson.fromJson<List<VideoWatchProgressEntry>>(it, type) }.getOrNull()
            }?.toMutableList() ?: mutableListOf()

            val idx = list.indexOfFirst { it.series.id == series.id && it.series.source == series.source }
            val updated = if (idx >= 0) {
                val existing = list.removeAt(idx)
                val watched = (existing.watchedEpisodeIds + episode.id).distinct()
                existing.copy(
                    series = series,
                    lastEpisode = episode,
                    lastPositionMs = positionMs.coerceAtLeast(0L),
                    durationMs = maxOf(durationMs, existing.durationMs),
                    watchedEpisodeIds = watched,
                    updatedAtMillis = System.currentTimeMillis()
                )
            } else {
                VideoWatchProgressEntry(
                    series = series,
                    lastEpisode = episode,
                    lastPositionMs = positionMs.coerceAtLeast(0L),
                    durationMs = durationMs.coerceAtLeast(0L),
                    watchedEpisodeIds = listOf(episode.id),
                    updatedAtMillis = System.currentTimeMillis()
                )
            }
            list.add(0, updated)
            prefs[Keys.VIDEO_HISTORY] = gson.toJson(list.take(80))
        }
        notifyMutated()
    }

    suspend fun removeVideoHistoryItem(seriesId: String) {
        context.dataStore.edit { prefs ->
            val type = object : TypeToken<List<VideoWatchProgressEntry>>() {}.type
            val list = prefs[Keys.VIDEO_HISTORY]?.let {
                runCatching { gson.fromJson<List<VideoWatchProgressEntry>>(it, type) }.getOrNull()
            }.orEmpty().filterNot { it.series.id == seriesId }
            prefs[Keys.VIDEO_HISTORY] = gson.toJson(list)
        }
    }

    suspend fun markVideoUnplayable(videoKey: String) {
        context.dataStore.edit { prefs ->
            val type = object : TypeToken<Set<String>>() {}.type
            val current = prefs[Keys.UNPLAYABLE_VIDEOS]?.let {
                runCatching { gson.fromJson<Set<String>>(it, type) }.getOrNull()
            }?.toMutableSet() ?: mutableSetOf()
            current.add(videoKey)
            prefs[Keys.UNPLAYABLE_VIDEOS] = gson.toJson(current)
        }
    }

    suspend fun toggleNovelBookmark(novel: NovelItem) {
        context.dataStore.edit { prefs ->
            val type = object : TypeToken<List<NovelBookmarkEntry>>() {}.type
            val list = prefs[Keys.NOVEL_BOOKMARKS]?.let {
                runCatching { gson.fromJson<List<NovelBookmarkEntry>>(it, type) }.getOrNull()
            }?.toMutableList() ?: mutableListOf()
            val idx = list.indexOfFirst { it.novel.id == novel.id && it.novel.source == novel.source }
            if (idx >= 0) list.removeAt(idx) else list.add(0, NovelBookmarkEntry(novel, System.currentTimeMillis()))
            prefs[Keys.NOVEL_BOOKMARKS] = gson.toJson(list.take(120))
        }
        notifyMutated()
    }

    suspend fun recordNovelProgress(
        novel: NovelItem,
        chapter: NovelChapter,
        paragraphIndex: Int,
        totalParagraphs: Int
    ) {
        context.dataStore.edit { prefs ->
            val type = object : TypeToken<List<NovelHistoryEntry>>() {}.type
            val list = prefs[Keys.NOVEL_HISTORY]?.let {
                runCatching { gson.fromJson<List<NovelHistoryEntry>>(it, type) }.getOrNull()
            }?.toMutableList() ?: mutableListOf()
            val idx = list.indexOfFirst { it.novel.id == novel.id && it.novel.source == novel.source }
            val updated = if (idx >= 0) {
                val existing = list.removeAt(idx)
                val readIds = (existing.readChapterIds + chapter.id).distinct()
                existing.copy(
                    novel = novel,
                    lastChapter = chapter,
                    lastParagraphIndex = paragraphIndex.coerceAtLeast(0),
                    totalParagraphs = maxOf(totalParagraphs, existing.totalParagraphs),
                    readChapterIds = readIds,
                    updatedAtMillis = System.currentTimeMillis()
                )
            } else {
                NovelHistoryEntry(
                    novel = novel,
                    lastChapter = chapter,
                    lastParagraphIndex = paragraphIndex.coerceAtLeast(0),
                    totalParagraphs = totalParagraphs.coerceAtLeast(0),
                    readChapterIds = listOf(chapter.id),
                    updatedAtMillis = System.currentTimeMillis()
                )
            }
            list.add(0, updated)
            prefs[Keys.NOVEL_HISTORY] = gson.toJson(list.take(80))
        }
        notifyMutated()
    }

    suspend fun exportAccountSnapshot(accountEmail: String, accountHash: String): AccountSyncSnapshot {
        val prefs = context.dataStore.data.first()
        val userPrefs = sanitizePreferences(
            prefs[Keys.PREFERENCES]?.let { runCatching { gson.fromJson(it, UserPreferences::class.java) }.getOrNull() }
        )
        return AccountSyncSnapshot(
            accountEmail = accountEmail,
            accountHash = accountHash,
            updatedAtMillis = System.currentTimeMillis(),
            preferences = userPrefs.copy(llmApiKey = ""),
            history = prefs[Keys.HISTORY]?.let {
                runCatching { gson.fromJson<List<ReadingHistoryEntry>>(it, object : TypeToken<List<ReadingHistoryEntry>>() {}.type) }.getOrNull()
            }.orEmpty(),
            bookmarks = prefs[Keys.BOOKMARKS]?.let {
                runCatching { gson.fromJson<List<BookmarkEntry>>(it, object : TypeToken<List<BookmarkEntry>>() {}.type) }.getOrNull()
            }.orEmpty(),
            favorites = prefs[Keys.FAVORITES]?.let {
                runCatching { gson.fromJson<List<FavoriteEntry>>(it, object : TypeToken<List<FavoriteEntry>>() {}.type) }.getOrNull()
            }.orEmpty(),
            searchHistory = prefs[Keys.SEARCH_HISTORY]?.let {
                runCatching { gson.fromJson<List<String>>(it, object : TypeToken<List<String>>() {}.type) }.getOrNull()
            }.orEmpty(),
            videoWatchlist = prefs[Keys.VIDEO_WATCHLIST]?.let {
                runCatching { gson.fromJson<List<VideoWatchlistEntry>>(it, object : TypeToken<List<VideoWatchlistEntry>>() {}.type) }.getOrNull()
            }.orEmpty(),
            videoHistory = prefs[Keys.VIDEO_HISTORY]?.let {
                runCatching { gson.fromJson<List<VideoWatchProgressEntry>>(it, object : TypeToken<List<VideoWatchProgressEntry>>() {}.type) }.getOrNull()
            }.orEmpty(),
            novelBookmarks = prefs[Keys.NOVEL_BOOKMARKS]?.let {
                runCatching { gson.fromJson<List<NovelBookmarkEntry>>(it, object : TypeToken<List<NovelBookmarkEntry>>() {}.type) }.getOrNull()
            }.orEmpty(),
            novelHistory = prefs[Keys.NOVEL_HISTORY]?.let {
                runCatching { gson.fromJson<List<NovelHistoryEntry>>(it, object : TypeToken<List<NovelHistoryEntry>>() {}.type) }.getOrNull()
            }.orEmpty()
        )
    }

    suspend fun mergeAccountSnapshot(remote: AccountSyncSnapshot): AccountSyncSnapshot {
        var mergedResult: AccountSyncSnapshot? = null
        context.dataStore.edit { prefs ->
            val currentPrefs = sanitizePreferences(
                prefs[Keys.PREFERENCES]?.let { runCatching { gson.fromJson(it, UserPreferences::class.java) }.getOrNull() }
            )
            val localHist = prefs[Keys.HISTORY]?.let {
                runCatching { gson.fromJson<List<ReadingHistoryEntry>>(it, object : TypeToken<List<ReadingHistoryEntry>>() {}.type) }.getOrNull()
            }.orEmpty()
            val localBookmarks = prefs[Keys.BOOKMARKS]?.let {
                runCatching { gson.fromJson<List<BookmarkEntry>>(it, object : TypeToken<List<BookmarkEntry>>() {}.type) }.getOrNull()
            }.orEmpty()
            val localFavorites = prefs[Keys.FAVORITES]?.let {
                runCatching { gson.fromJson<List<FavoriteEntry>>(it, object : TypeToken<List<FavoriteEntry>>() {}.type) }.getOrNull()
            }.orEmpty()
            val localSearch = prefs[Keys.SEARCH_HISTORY]?.let {
                runCatching { gson.fromJson<List<String>>(it, object : TypeToken<List<String>>() {}.type) }.getOrNull()
            }.orEmpty()
            val localVidWl = prefs[Keys.VIDEO_WATCHLIST]?.let {
                runCatching { gson.fromJson<List<VideoWatchlistEntry>>(it, object : TypeToken<List<VideoWatchlistEntry>>() {}.type) }.getOrNull()
            }.orEmpty()
            val localVidHist = prefs[Keys.VIDEO_HISTORY]?.let {
                runCatching { gson.fromJson<List<VideoWatchProgressEntry>>(it, object : TypeToken<List<VideoWatchProgressEntry>>() {}.type) }.getOrNull()
            }.orEmpty()
            val localNovelBm = prefs[Keys.NOVEL_BOOKMARKS]?.let {
                runCatching { gson.fromJson<List<NovelBookmarkEntry>>(it, object : TypeToken<List<NovelBookmarkEntry>>() {}.type) }.getOrNull()
            }.orEmpty()
            val localNovelHist = prefs[Keys.NOVEL_HISTORY]?.let {
                runCatching { gson.fromJson<List<NovelHistoryEntry>>(it, object : TypeToken<List<NovelHistoryEntry>>() {}.type) }.getOrNull()
            }.orEmpty()

            // Merge Comic History by comic.id keeping latest timestamp & union of readChapterIds
            val mergedHistory = (localHist + remote.history)
                .groupBy { it.comic.id }
                .values
                .map { group ->
                    val newest = group.maxBy { it.lastReadAtMillis }
                    val allReadIds = group.flatMap { it.readChapterIds }.distinct()
                    newest.copy(
                        readChapterIds = allReadIds,
                        totalChaptersCount = group.maxOf { it.totalChaptersCount },
                        totalPages = group.maxOf { it.totalPages }
                    )
                }
                .sortedByDescending { it.lastReadAtMillis }
                .take(80)

            val mergedBookmarks = (localBookmarks + remote.bookmarks)
                .groupBy { it.comic.id }
                .values
                .map { group -> group.maxBy { it.bookmarkedAtMillis } }
                .sortedByDescending { it.bookmarkedAtMillis }
                .take(120)

            val mergedFavorites = (localFavorites + remote.favorites)
                .groupBy { it.comic.id }
                .values
                .map { group ->
                    val newest = group.maxBy { it.favoritedAtMillis }
                    val mergedChapters = group.flatMap { it.chapters }.distinctBy { it.id }
                    newest.copy(chapters = mergedChapters)
                }
                .sortedByDescending { it.favoritedAtMillis }

            val mergedSearch = (localSearch + remote.searchHistory).distinct().take(25)

            val mergedVidWl = (localVidWl + remote.videoWatchlist)
                .groupBy { "${it.series.id}_${it.series.source}" }
                .values
                .map { group -> group.maxBy { it.addedAtMillis } }
                .sortedByDescending { it.addedAtMillis }
                .take(120)

            val mergedVidHist = (localVidHist + remote.videoHistory)
                .groupBy { "${it.series.id}_${it.series.source}" }
                .values
                .map { group ->
                    val newest = group.maxBy { it.updatedAtMillis }
                    val watched = group.flatMap { it.watchedEpisodeIds }.distinct()
                    newest.copy(
                        watchedEpisodeIds = watched,
                        durationMs = group.maxOf { it.durationMs }
                    )
                }
                .sortedByDescending { it.updatedAtMillis }
                .take(100)

            val mergedNovelBm = (localNovelBm + remote.novelBookmarks)
                .groupBy { "${it.novel.id}_${it.novel.source}" }
                .values
                .map { group -> group.maxBy { it.addedAtMillis } }
                .sortedByDescending { it.addedAtMillis }
                .take(120)

            val mergedNovelHist = (localNovelHist + remote.novelHistory)
                .groupBy { "${it.novel.id}_${it.novel.source}" }
                .values
                .map { group ->
                    val newest = group.maxBy { it.updatedAtMillis }
                    val readIds = group.flatMap { it.readChapterIds }.distinct()
                    newest.copy(
                        readChapterIds = readIds,
                        totalParagraphs = group.maxOf { it.totalParagraphs }
                    )
                }
                .sortedByDescending { it.updatedAtMillis }
                .take(100)

            val now = System.currentTimeMillis()
            val updatedPrefs = currentPrefs.copy(
                lastSyncedAtMillis = now,
                googleAccountEmail = currentPrefs.googleAccountEmail.ifBlank { remote.accountEmail }
            )

            prefs[Keys.PREFERENCES] = gson.toJson(updatedPrefs)
            prefs[Keys.HISTORY] = gson.toJson(mergedHistory)
            prefs[Keys.BOOKMARKS] = gson.toJson(mergedBookmarks)
            prefs[Keys.FAVORITES] = gson.toJson(mergedFavorites)
            prefs[Keys.SEARCH_HISTORY] = gson.toJson(mergedSearch)
            prefs[Keys.VIDEO_WATCHLIST] = gson.toJson(mergedVidWl)
            prefs[Keys.VIDEO_HISTORY] = gson.toJson(mergedVidHist)
            prefs[Keys.NOVEL_BOOKMARKS] = gson.toJson(mergedNovelBm)
            prefs[Keys.NOVEL_HISTORY] = gson.toJson(mergedNovelHist)

            mergedResult = AccountSyncSnapshot(
                accountEmail = updatedPrefs.googleAccountEmail,
                accountHash = remote.accountHash,
                updatedAtMillis = now,
                preferences = updatedPrefs.copy(llmApiKey = ""),
                history = mergedHistory,
                bookmarks = mergedBookmarks,
                favorites = mergedFavorites,
                searchHistory = mergedSearch,
                videoWatchlist = mergedVidWl,
                videoHistory = mergedVidHist,
                novelBookmarks = mergedNovelBm,
                novelHistory = mergedNovelHist
            )
        }
        return mergedResult ?: exportAccountSnapshot(remote.accountEmail, remote.accountHash)
    }

    suspend fun removeNovelHistoryItem(novelId: String) {
        context.dataStore.edit { prefs ->
            val type = object : TypeToken<List<NovelHistoryEntry>>() {}.type
            val list = prefs[Keys.NOVEL_HISTORY]?.let {
                runCatching { gson.fromJson<List<NovelHistoryEntry>>(it, type) }.getOrNull()
            }.orEmpty().filterNot { it.novel.id == novelId }
            prefs[Keys.NOVEL_HISTORY] = gson.toJson(list)
        }
    }
}
