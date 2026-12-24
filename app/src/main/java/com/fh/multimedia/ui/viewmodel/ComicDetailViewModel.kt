package com.fh.multimedia.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.fh.multimedia.data.local.AppPreferencesRepository
import com.fh.multimedia.data.model.Chapter
import com.fh.multimedia.data.model.Comic
import com.fh.multimedia.data.model.CoverArt
import com.fh.multimedia.data.model.ForumComment
import com.fh.multimedia.data.repository.ComicRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class ComicDetailUiState(
    val isLoading: Boolean = true,
    val comic: Comic? = null,
    val chapters: List<Chapter> = emptyList(),
    val covers: List<CoverArt> = emptyList(),
    val comments: List<ForumComment> = emptyList(),
    val isChaptersLoading: Boolean = false,
    val isCommentsLoading: Boolean = false,
    val isCoversLoading: Boolean = false,
    val selectedLanguage: String = "all",
    val sortDescending: Boolean = true,
    val chapterSearchQuery: String = "",
    val error: String? = null
)

class ComicDetailViewModel(
    private val mangaId: String,
    private val repository: ComicRepository,
    private val prefsRepo: AppPreferencesRepository
) : ViewModel() {

    private val _state = MutableStateFlow(ComicDetailUiState())
    val state: StateFlow<ComicDetailUiState> = _state.asStateFlow()

    init {
        loadAll()
    }

    fun loadAll() {
        viewModelScope.launch {
            _state.value = _state.value.copy(isLoading = true, error = null)
            repository.fetchMangaById(mangaId)
                .onSuccess { comic ->
                    _state.value = _state.value.copy(comic = comic, isLoading = false)
                    loadChapters()
                    loadCovers()
                    comic.commentsThreadId?.let { threadId ->
                        loadComments(threadId, comic.commentsCount)
                    }
                }
                .onFailure { err ->
                    _state.value = _state.value.copy(
                        isLoading = false,
                        error = err.localizedMessage ?: "Failed to load comic details"
                    )
                }
        }
    }

    fun loadChapters(language: String = _state.value.selectedLanguage) {
        viewModelScope.launch {
            _state.value = _state.value.copy(isChaptersLoading = true, selectedLanguage = language)
            repository.fetchChapters(mangaId, language)
                .onSuccess { list ->
                    _state.value = _state.value.copy(chapters = list, isChaptersLoading = false)
                }
                .onFailure {
                    _state.value = _state.value.copy(isChaptersLoading = false)
                }
        }
    }

    private fun loadCovers() {
        viewModelScope.launch {
            _state.value = _state.value.copy(isCoversLoading = true)
            repository.fetchCoverArts(mangaId)
                .onSuccess { list ->
                    _state.value = _state.value.copy(covers = list, isCoversLoading = false)
                }
                .onFailure {
                    _state.value = _state.value.copy(isCoversLoading = false)
                }
        }
    }

    private fun loadComments(threadId: Int, repliesCount: Int) {
        viewModelScope.launch {
            _state.value = _state.value.copy(isCommentsLoading = true)
            val list = repository.fetchForumComments(threadId, repliesCount)
            _state.value = _state.value.copy(comments = list, isCommentsLoading = false)
        }
    }

    fun toggleSortOrder() {
        _state.value = _state.value.copy(sortDescending = !_state.value.sortDescending)
    }

    fun updateChapterSearch(query: String) {
        _state.value = _state.value.copy(chapterSearchQuery = query)
    }

    fun toggleBookmark() {
        val comic = _state.value.comic ?: return
        viewModelScope.launch { prefsRepo.toggleBookmark(comic) }
    }

    fun toggleFavoriteComic() {
        val comic = _state.value.comic ?: return
        viewModelScope.launch { prefsRepo.toggleFavoriteComic(comic) }
    }

    fun toggleFavoriteChapter(chapter: Chapter) {
        val comic = _state.value.comic ?: return
        viewModelScope.launch { prefsRepo.toggleFavoriteChapter(comic, chapter) }
    }

    class Factory(
        private val mangaId: String,
        private val repository: ComicRepository,
        private val prefsRepo: AppPreferencesRepository
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return ComicDetailViewModel(mangaId, repository, prefsRepo) as T
        }
    }
}
