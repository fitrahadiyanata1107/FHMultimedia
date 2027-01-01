package com.fh.multimedia.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.LibraryBooks
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.automirrored.filled.ViewList
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.fh.multimedia.data.constants.FilterConstants
import com.fh.multimedia.data.constants.FilterOption
import com.fh.multimedia.data.model.NovelItem
import com.fh.multimedia.data.model.SearchFilters
import com.fh.multimedia.data.model.SourceFilter
import com.fh.multimedia.data.model.VideoSeries
import com.fh.multimedia.ui.components.ComicGridCard
import com.fh.multimedia.ui.components.ComicListRow
import com.fh.multimedia.ui.components.ErrorRetryBox
import com.fh.multimedia.ui.components.LoadingCenter
import com.fh.multimedia.ui.components.filterComicsByPreferences
import com.fh.multimedia.ui.components.shouldBlurCover
import com.fh.multimedia.ui.theme.GoldBright
import com.fh.multimedia.ui.theme.VioletPrimary
import com.fh.multimedia.ui.viewmodel.MainViewModel
import com.fh.multimedia.ui.viewmodel.NovelViewModel
import com.fh.multimedia.ui.viewmodel.VideoViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SearchScreen(
    viewModel: MainViewModel,
    onComicClick: (String) -> Unit,
    modifier: Modifier = Modifier,
    videoViewModel: VideoViewModel? = null,
    novelViewModel: NovelViewModel? = null,
    onVideoClick: (VideoSeries) -> Unit = {},
    onNovelClick: (NovelItem) -> Unit = {}
) {
    val searchState by viewModel.searchState.collectAsStateWithLifecycle()
    val prefs by viewModel.preferences.collectAsStateWithLifecycle()
    val bookmarks by viewModel.bookmarks.collectAsStateWithLifecycle()
    val searchHistory by viewModel.searchHistory.collectAsStateWithLifecycle()
    val bookmarkedIds = bookmarks.map { it.comic.id }.toSet()
    val videoState = videoViewModel?.state?.collectAsStateWithLifecycle()?.value
    val novelState = novelViewModel?.state?.collectAsStateWithLifecycle()?.value
    var mediaTabIdx by remember { mutableIntStateOf(0) } // 0=Semua, 1=Komik, 2=Novel, 3=Movies

    val focusManager = LocalFocusManager.current
    var showFilterSheet by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        viewModel.ensureSearchReady()
    }

    val filteredResults = filterComicsByPreferences(searchState.results, prefs)
    val activeFilterCount = with(searchState.filters) {
        ratings.size + statuses.size + demographics.size + publicationTypes.size + tagIds.size + languages.size
    }

    Column(modifier = modifier.fillMaxSize()) {
        // Search Input Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = searchState.filters.query,
                onValueChange = { viewModel.updateSearchQuery(it) },
                placeholder = { Text("Cari Komik, Novel, Movies & Drama...") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                trailingIcon = {
                    if (searchState.filters.query.isNotEmpty()) {
                        IconButton(onClick = {
                            viewModel.updateSearchQuery("")
                            viewModel.executeSearch(searchState.filters.copy(query = ""))
                            videoViewModel?.search("")
                            novelViewModel?.search("")
                        }) {
                            Icon(Icons.Default.Clear, contentDescription = "Clear")
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = {
                    focusManager.clearFocus()
                    val q = searchState.filters.query
                    viewModel.executeSearch()
                    videoViewModel?.search(q)
                    novelViewModel?.search(q)
                }),
                modifier = Modifier.weight(1f)
            )

            IconButton(onClick = { showFilterSheet = true }) {
                BadgedBox(
                    badge = {
                        if (activeFilterCount > 0) {
                            Badge { Text("$activeFilterCount") }
                        }
                    }
                ) {
                    Icon(Icons.Default.FilterList, contentDescription = "Filters")
                }
            }

            IconButton(onClick = { viewModel.toggleSearchViewMode() }) {
                Icon(
                    imageVector = if (searchState.isGridMode) Icons.AutoMirrored.Filled.ViewList else Icons.Default.GridView,
                    contentDescription = "Toggle View"
                )
            }
        }

        // Media Classification Chips (OpalPlayer Komik / Novel / Movies)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf(
                "Semua Media" to Icons.Default.Apps,
                "Komik" to Icons.AutoMirrored.Filled.LibraryBooks,
                "Novel" to Icons.AutoMirrored.Filled.MenuBook,
                "Movies / Video" to Icons.Default.PlayCircle
            ).forEachIndexed { idx, (lbl, ic) ->
                FilterChip(
                    selected = mediaTabIdx == idx,
                    onClick = { mediaTabIdx = idx },
                    leadingIcon = { Icon(ic, contentDescription = null, modifier = Modifier.size(14.dp)) },
                    label = { Text(lbl, fontSize = 12.sp, fontWeight = FontWeight.SemiBold) }
                )
            }
        }

        // Source Library Chips
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            SourceFilter.entries.forEach { src ->
                val ic = when (src) {
                    SourceFilter.ALL -> Icons.Default.Apps
                    SourceFilter.KOMIKU, SourceFilter.BACAKOMIK, SourceFilter.KOMIKINDO, SourceFilter.SHINIGAMI -> Icons.Default.Translate
                    else -> Icons.Default.Public
                }
                FilterChip(
                    selected = searchState.filters.sourceFilter == src,
                    onClick = {
                        viewModel.executeSearch(searchState.filters.copy(sourceFilter = src))
                    },
                    leadingIcon = { Icon(ic, contentDescription = null, modifier = Modifier.size(14.dp)) },
                    label = { Text(src.label, fontSize = 12.sp) }
                )
            }
        }


        // Trending & Recent Search Chips
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            searchHistory.take(5).forEach { past ->
                AssistChip(
                    onClick = {
                        viewModel.executeSearch(searchState.filters.copy(query = past))
                    },
                    label = { Text(past, fontSize = 12.sp) }
                )
            }
            FilterConstants.trendingQueries.forEach { trend ->
                if (trend !in searchHistory) {
                    AssistChip(
                        onClick = {
                            viewModel.executeSearch(searchState.filters.copy(query = trend))
                        },
                        label = { Text(trend, fontSize = 12.sp) }
                    )
                }
            }
        }

        // Results header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "${filteredResults.size} results",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (activeFilterCount > 0) {
                TextButton(onClick = { viewModel.clearSearchFilters() }) {
                    Text("Clear filters ($activeFilterCount)")
                }
            }
        }

        // Results list / grid
        when {
            searchState.isLoading -> LoadingCenter(caption = "Mencari katalog...")
            searchState.error != null && filteredResults.isEmpty() -> {
                ErrorRetryBox(
                    message = searchState.error ?: "No results found",
                    onRetry = { viewModel.executeSearch() }
                )
            }
            else -> {
                val queryActive = searchState.filters.query.isNotBlank()
                val videoResults = if (queryActive && (mediaTabIdx == 0 || mediaTabIdx == 3)) {
                    videoState?.searchResults.orEmpty().filter { !videoState?.unplayableKeys.orEmpty().contains("${it.source}_${it.id}") }
                } else emptyList()
                val novelResults = if (queryActive && (mediaTabIdx == 0 || mediaTabIdx == 2)) {
                    novelState?.searchResults.orEmpty()
                } else emptyList()
                val comicList = if (mediaTabIdx == 0 || mediaTabIdx == 1) filteredResults else emptyList()

                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (videoResults.isNotEmpty()) {
                        item {
                            Text("Movies & Video (${videoResults.size})", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = VioletPrimary)
                        }
                        items(videoResults, key = { "sv_${it.source}_${it.id}" }) { vid ->
                            Card(
                                modifier = Modifier.fillMaxWidth().clickable { onVideoClick(vid) },
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Row(modifier = Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                    AsyncImage(
                                        model = vid.posterUrl,
                                        contentDescription = vid.title,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.width(52.dp).height(72.dp).clip(RoundedCornerShape(8.dp))
                                    )
                                    Spacer(Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(vid.title, fontWeight = FontWeight.Bold, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text("${vid.source.label} • ${vid.episodeBadge}", fontSize = 12.sp, color = GoldBright)
                                    }
                                }
                            }
                        }
                    }

                    if (novelResults.isNotEmpty()) {
                        item {
                            Text("Novel (${novelResults.size})", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = GoldBright)
                        }
                        items(novelResults, key = { "sn_${it.source}_${it.id}" }) { nov ->
                            Card(
                                modifier = Modifier.fillMaxWidth().clickable { onNovelClick(nov) },
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Row(modifier = Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(nov.title, fontWeight = FontWeight.Bold, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text("${nov.source.label} • ${nov.badge}", fontSize = 12.sp, color = VioletPrimary)
                                    }
                                }
                            }
                        }
                    }

                    if (comicList.isNotEmpty()) {
                        if (queryActive && (videoResults.isNotEmpty() || novelResults.isNotEmpty())) {
                            item {
                                Text("Komik (${comicList.size})", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                            }
                        }
                        if (searchState.isGridMode) {
                            val rows = comicList.chunked(2)
                            items(rows) { pair ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    pair.forEach { comic ->
                                        ComicGridCard(
                                            comic = comic,
                                            isBookmarked = comic.id in bookmarkedIds,
                                            blurCover = shouldBlurCover(comic, prefs),
                                            onClick = { onComicClick(comic.id) },
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                    if (pair.size == 1) Spacer(Modifier.weight(1f))
                                }
                            }
                        } else {
                            items(comicList, key = { it.id }) { comic ->
                                ComicListRow(
                                    comic = comic,
                                    isBookmarked = comic.id in bookmarkedIds,
                                    blurCover = shouldBlurCover(comic, prefs),
                                    onClick = { onComicClick(comic.id) }
                                )
                            }
                        }
                    }

                    if (searchState.canLoadMore) {
                        item {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 8.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                if (searchState.isLoadingMore) {
                                    CircularProgressIndicator(
                                        color = VioletPrimary,
                                        modifier = Modifier.size(28.dp)
                                    )
                                } else {
                                    OutlinedButton(
                                        onClick = { viewModel.loadMoreSearch() },
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text("Load More")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showFilterSheet) {
        SearchFilterBottomSheet(
            currentFilters = searchState.filters,
            onDismiss = { showFilterSheet = false },
            onApply = { newFilters ->
                showFilterSheet = false
                viewModel.executeSearch(newFilters)
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun SearchFilterBottomSheet(
    currentFilters: SearchFilters,
    onDismiss: () -> Unit,
    onApply: (SearchFilters) -> Unit
) {
    var draft by remember { mutableStateOf(currentFilters) }
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        contentWindowInsets = { WindowInsets(0) }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 24.dp + navBottom),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Advanced Filters", style = MaterialTheme.typography.titleLarge)
                TextButton(onClick = { draft = SearchFilters(query = draft.query) }) {
                    Text("Reset")
                }
            }

            FilterGroupSection(
                title = "Sort By",
                options = FilterConstants.sortOptions,
                selectedIds = setOf(draft.sortBy),
                onToggle = { id -> draft = draft.copy(sortBy = id) }
            )

            FilterGroupSection(
                title = "Publication Type",
                options = FilterConstants.publicationTypes,
                selectedIds = draft.publicationTypes,
                onToggle = { id ->
                    val next = if (id in draft.publicationTypes) draft.publicationTypes - id else draft.publicationTypes + id
                    draft = draft.copy(publicationTypes = next)
                }
            )

            FilterGroupSection(
                title = "Status",
                options = FilterConstants.statuses,
                selectedIds = draft.statuses,
                onToggle = { id ->
                    val next = if (id in draft.statuses) draft.statuses - id else draft.statuses + id
                    draft = draft.copy(statuses = next)
                }
            )

            FilterGroupSection(
                title = "Content Rating",
                options = FilterConstants.contentRatings,
                selectedIds = draft.ratings,
                onToggle = { id ->
                    val next = if (id in draft.ratings) draft.ratings - id else draft.ratings + id
                    draft = draft.copy(ratings = next)
                }
            )

            FilterGroupSection(
                title = "Demographic",
                options = FilterConstants.demographics,
                selectedIds = draft.demographics,
                onToggle = { id ->
                    val next = if (id in draft.demographics) draft.demographics - id else draft.demographics + id
                    draft = draft.copy(demographics = next)
                }
            )

            FilterGroupSection(
                title = "Genres",
                options = FilterConstants.genres,
                selectedIds = draft.tagIds,
                onToggle = { id ->
                    val next = if (id in draft.tagIds) draft.tagIds - id else draft.tagIds + id
                    draft = draft.copy(tagIds = next)
                }
            )

            FilterGroupSection(
                title = "Themes",
                options = FilterConstants.themes,
                selectedIds = draft.tagIds,
                onToggle = { id ->
                    val next = if (id in draft.tagIds) draft.tagIds - id else draft.tagIds + id
                    draft = draft.copy(tagIds = next)
                }
            )

            Button(
                onClick = { onApply(draft) },
                colors = ButtonDefaults.buttonColors(containerColor = VioletPrimary),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 24.dp)
            ) {
                Text("Apply Filters", fontWeight = FontWeight.Bold)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FilterGroupSection(
    title: String,
    options: List<FilterOption>,
    selectedIds: Set<String>,
    onToggle: (String) -> Unit
) {
    Column {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold
        )
        Spacer(Modifier.height(6.dp))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            options.forEach { opt ->
                FilterChip(
                    selected = opt.id in selectedIds,
                    onClick = { onToggle(opt.id) },
                    label = { Text(opt.label, fontSize = 12.sp) }
                )
            }
        }
    }
}
