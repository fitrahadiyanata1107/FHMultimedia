package com.fh.multimedia.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import coil.compose.AsyncImage
import com.fh.multimedia.data.constants.FilterConstants
import com.fh.multimedia.data.model.Chapter
import com.fh.multimedia.data.model.ComicSourceType
import com.fh.multimedia.data.model.CoverArt
import com.fh.multimedia.ui.components.ContentRatingBadge
import com.fh.multimedia.ui.components.ErrorRetryBox
import com.fh.multimedia.ui.components.LoadingCenter
import com.fh.multimedia.ui.components.SourceBadge
import com.fh.multimedia.ui.components.StatusBadge
import com.fh.multimedia.ui.theme.GoldBright
import com.fh.multimedia.ui.theme.RoseAdult
import com.fh.multimedia.ui.theme.VioletPrimary
import com.fh.multimedia.ui.viewmodel.ComicDetailViewModel
import com.fh.multimedia.ui.viewmodel.MainViewModel
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ComicDetailScreen(
    detailViewModel: ComicDetailViewModel,
    mainViewModel: MainViewModel,
    onBack: () -> Unit,
    onOpenChapter: (mangaId: String, chapterId: String, pageIndex: Int) -> Unit
) {
    val state by detailViewModel.state.collectAsStateWithLifecycle()
    val bookmarks by mainViewModel.bookmarks.collectAsStateWithLifecycle()
    val favorites by mainViewModel.favorites.collectAsStateWithLifecycle()
    val history by mainViewModel.history.collectAsStateWithLifecycle()

    var selectedTab by remember { mutableIntStateOf(0) }
    var expandSynopsis by remember { mutableStateOf(false) }
    var showLanguageMenu by remember { mutableStateOf(false) }
    var previewCover by remember { mutableStateOf<CoverArt?>(null) }

    val comic = state.comic
    val isBookmarked = comic != null && bookmarks.any { it.comic.id == comic.id }
    val favEntry = comic?.let { c -> favorites.firstOrNull { it.comic.id == c.id } }
    val isFavoriteComic = favEntry != null
    val favChapterIds = favEntry?.chapters?.map { it.id }?.toSet() ?: emptySet()
    val historyEntry = comic?.let { c -> history.firstOrNull { it.comic.id == c.id } }
    val readChapterIds = historyEntry?.readChapterIds?.toSet() ?: emptySet()

    Scaffold(
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                ),
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                title = {
                    Text(
                        text = comic?.title ?: "Comic Details",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                actions = {
                    if (comic != null) {
                        IconButton(onClick = { detailViewModel.toggleFavoriteComic() }) {
                            Icon(
                                imageVector = if (isFavoriteComic) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                                contentDescription = "Favorite",
                                tint = if (isFavoriteComic) RoseAdult else MaterialTheme.colorScheme.onBackground
                            )
                        }
                        IconButton(onClick = { detailViewModel.toggleBookmark() }) {
                            Icon(
                                imageVector = if (isBookmarked) Icons.Default.Bookmark else Icons.Default.BookmarkBorder,
                                contentDescription = "Bookmark",
                                tint = if (isBookmarked) VioletPrimary else MaterialTheme.colorScheme.onBackground
                            )
                        }
                    }
                }
            )
        }
    ) { padding ->
        if (state.isLoading) {
            Box(Modifier.padding(padding)) {
                LoadingCenter(caption = "Memuat detail komik...")
            }
            return@Scaffold
        }

        if (comic == null) {
            Box(Modifier.padding(padding)) {
                ErrorRetryBox(
                    message = state.error ?: "Comic not found",
                    onRetry = { detailViewModel.loadAll() }
                )
            }
            return@Scaffold
        }

        val displayedChapters = remember(state.chapters, state.sortDescending, state.chapterSearchQuery) {
            val searched = if (state.chapterSearchQuery.isBlank()) {
                state.chapters
            } else {
                state.chapters.filter {
                    it.chapter.contains(state.chapterSearchQuery, ignoreCase = true) ||
                        it.title.contains(state.chapterSearchQuery, ignoreCase = true)
                }
            }
            if (state.sortDescending) {
                searched.sortedByDescending { it.chapter.toDoubleOrNull() ?: 0.0 }
            } else {
                searched.sortedBy { it.chapter.toDoubleOrNull() ?: 0.0 }
            }
        }

        val firstOrResumeChapter: Pair<Chapter, Int>? = remember(state.chapters, historyEntry) {
            val resume = historyEntry?.lastChapter
            if (resume != null) {
                resume to historyEntry.lastPageIndex
            } else {
                val first = state.chapters
                    .filter {
                        !it.isUnavailable && (
                            it.pageCount > 0 ||
                                it.id.startsWith("komiku_ch::") ||
                                it.id.startsWith("bacakomik_ch::") ||
                                it.id.startsWith("komikindo_ch::") ||
                                it.id.startsWith("shinigami_ch::") ||
                                it.id.startsWith("weebcentral_ch::") ||
                                it.id.startsWith("mangapill_ch::") ||
                                comic.resolvedSource() in setOf(
                                    ComicSourceType.KOMIKU,
                                    ComicSourceType.BACAKOMIK,
                                    ComicSourceType.KOMIKINDO,
                                    ComicSourceType.SHINIGAMI,
                                    ComicSourceType.WEEBCENTRAL,
                                    ComicSourceType.MANGAPILL
                                )
                            )
                    }
                    .minByOrNull { it.chapter.toDoubleOrNull() ?: Double.MAX_VALUE }
                    ?: state.chapters.lastOrNull()
                first?.let { it to 0 }
            }
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(bottom = 32.dp)
        ) {
            // Header Banner
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .clip(RoundedCornerShape(18.dp))
                ) {
                    AsyncImage(
                        model = comic.coverLargeUrl.ifEmpty { comic.coverImageUrl },
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .matchParentSize()
                            .blur(20.dp)
                    )
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .background(
                                Brush.verticalGradient(
                                    listOf(
                                        Color.Black.copy(alpha = 0.55f),
                                        MaterialTheme.colorScheme.background.copy(alpha = 0.92f)
                                    )
                                )
                            )
                    )

                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        AsyncImage(
                            model = comic.coverLargeUrl.ifEmpty { comic.coverImageUrl },
                            contentDescription = comic.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .width(114.dp)
                                .height(164.dp)
                                .clip(RoundedCornerShape(12.dp))
                        )
                        Spacer(Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = comic.title,
                                style = MaterialTheme.typography.titleLarge,
                                color = Color.White,
                                fontWeight = FontWeight.ExtraBold
                            )
                            if (comic.altTitle.isNotBlank() && comic.altTitle != comic.title) {
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = comic.altTitle,
                                    fontSize = 12.sp,
                                    color = Color(0xFFD1D5DB),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (comic.authors.isNotEmpty()) {
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = "By ${comic.authors.joinToString(", ")}",
                                    fontSize = 12.sp,
                                    color = Color(0xFFE5E7EB)
                                )
                            }
                            Spacer(Modifier.height(8.dp))
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                StatusBadge(status = comic.status)
                                SourceBadge(source = comic.resolvedSource())
                                ContentRatingBadge(rating = comic.contentRating)
                                comic.demographic?.let { demo ->
                                    Surface(
                                        color = VioletPrimary.copy(alpha = 0.28f),
                                        shape = RoundedCornerShape(6.dp)
                                    ) {
                                        Text(
                                            text = demo.replaceFirstChar { it.uppercase() },
                                            color = Color.White,
                                            fontSize = 10.sp,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                            }
                            Spacer(Modifier.height(10.dp))
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                comic.bayesianRating?.let { rating ->
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Default.Star, contentDescription = null, tint = GoldBright, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text(
                                            text = String.format(Locale.US, "%.2f", rating),
                                            color = Color.White,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 13.sp
                                        )
                                    }
                                }
                                Text(
                                    text = "${comic.follows} follows",
                                    color = Color(0xFFD1D5DB),
                                    fontSize = 12.sp
                                )
                            }
                        }
                    }
                }
            }

            // Read CTA
            if (firstOrResumeChapter != null) {
                item {
                    val (targetCh, pageIdx) = firstOrResumeChapter
                    val isResume = historyEntry?.lastChapter != null
                    Button(
                        onClick = {
                            onOpenChapter(comic.id, targetCh.id, pageIdx)
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = VioletPrimary),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp)
                            .height(48.dp)
                    ) {
                        Icon(Icons.Default.PlayArrow, contentDescription = null, tint = GoldBright)
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = if (isResume) {
                                "Continue Ch. ${targetCh.chapter} (Page ${pageIdx + 1})"
                            } else {
                                "Start Reading • Ch. ${targetCh.chapter}"
                            },
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            // Synopsis & Tags
            item {
                Column(modifier = Modifier.padding(horizontal = 16.dp)) {
                    Text(
                        text = comic.description,
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = if (expandSynopsis) Int.MAX_VALUE else 4,
                        overflow = TextOverflow.Ellipsis,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.clickable { expandSynopsis = !expandSynopsis }
                    )
                    Text(
                        text = if (expandSynopsis) "Show less" else "Read more",
                        color = VioletPrimary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier
                            .padding(top = 4.dp)
                            .clickable { expandSynopsis = !expandSynopsis }
                    )
                    Spacer(Modifier.height(10.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        comic.flatTags.take(12).forEach { tag ->
                            AssistChip(
                                onClick = {},
                                label = { Text(tag, fontSize = 11.sp) }
                            )
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                }
            }

            // Tabs
            item {
                TabRow(selectedTabIndex = selectedTab) {
                    Tab(
                        selected = selectedTab == 0,
                        onClick = { selectedTab = 0 },
                        text = { Text("Chapters (${state.chapters.size})") }
                    )
                    Tab(
                        selected = selectedTab == 1,
                        onClick = { selectedTab = 1 },
                        text = { Text("Comments (${state.comments.size})") }
                    )
                    Tab(
                        selected = selectedTab == 2,
                        onClick = { selectedTab = 2 },
                        text = { Text("Covers (${state.covers.size})") }
                    )
                }
            }

            when (selectedTab) {
                0 -> {
                    item {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedTextField(
                                value = state.chapterSearchQuery,
                                onValueChange = { detailViewModel.updateChapterSearch(it) },
                                placeholder = { Text("Filter chapter...") },
                                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.weight(1f)
                            )

                            Box {
                                OutlinedButton(onClick = { showLanguageMenu = true }) {
                                    Icon(Icons.Default.Language, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text(state.selectedLanguage.uppercase(), fontSize = 12.sp)
                                }
                                DropdownMenu(
                                    expanded = showLanguageMenu,
                                    onDismissRequest = { showLanguageMenu = false }
                                ) {
                                    FilterConstants.chapterLanguages.forEach { lang ->
                                        DropdownMenuItem(
                                            text = { Text(lang.label) },
                                            onClick = {
                                                showLanguageMenu = false
                                                detailViewModel.loadChapters(lang.id)
                                            }
                                        )
                                    }
                                }
                            }

                            IconButton(onClick = { detailViewModel.toggleSortOrder() }) {
                                Icon(Icons.AutoMirrored.Filled.Sort, contentDescription = "Sort Order")
                            }
                        }
                    }

                    if (state.isChaptersLoading) {
                        item {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(24.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                CircularProgressIndicator(color = VioletPrimary)
                            }
                        }
                    } else if (displayedChapters.isEmpty()) {
                        item {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(24.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text("No chapters available for this filter.")
                            }
                        }
                    } else {
                        items(displayedChapters, key = { it.id }) { chapter ->
                            val isRead = chapter.id in readChapterIds
                            val isFav = chapter.id in favChapterIds
                            ChapterRow(
                                chapter = chapter,
                                isRead = isRead,
                                isFavorite = isFav,
                                onClick = { onOpenChapter(comic.id, chapter.id, 0) },
                                onToggleFav = { detailViewModel.toggleFavoriteChapter(chapter) }
                            )
                        }
                    }
                }

                1 -> {
                    if (state.isCommentsLoading) {
                        item {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(24.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                CircularProgressIndicator(color = VioletPrimary)
                            }
                        }
                    } else if (state.comments.isEmpty()) {
                        item {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(28.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "No forum comments fetched for this comic yet.",
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    } else {
                        items(state.comments, key = { it.id }) { comment ->
                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 6.dp),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text(
                                            text = comment.username,
                                            fontWeight = FontWeight.Bold,
                                            color = VioletPrimary
                                        )
                                        Text(
                                            text = comment.timestamp,
                                            fontSize = 11.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Spacer(Modifier.height(6.dp))
                                    Text(text = comment.content, style = MaterialTheme.typography.bodyMedium)
                                }
                            }
                        }
                    }
                }

                2 -> {
                    if (state.isCoversLoading) {
                        item {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(24.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                CircularProgressIndicator(color = VioletPrimary)
                            }
                        }
                    } else {
                        val rows = state.covers.chunked(2)
                        items(rows) { pair ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 6.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                pair.forEach { cover ->
                                    Card(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clickable { previewCover = cover },
                                        shape = RoundedCornerShape(12.dp)
                                    ) {
                                        Box {
                                            AsyncImage(
                                                model = cover.thumb256,
                                                contentDescription = "Volume ${cover.volume ?: "?"}",
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .aspectRatio(0.7f)
                                            )
                                            Surface(
                                                color = Color.Black.copy(alpha = 0.7f),
                                                shape = RoundedCornerShape(6.dp),
                                                modifier = Modifier
                                                    .align(Alignment.BottomStart)
                                                    .padding(8.dp)
                                            ) {
                                                Text(
                                                    text = "Vol. ${cover.volume ?: "—"} (${cover.locale ?: "?"})",
                                                    color = Color.White,
                                                    fontSize = 11.sp,
                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                                if (pair.size == 1) Spacer(Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
        }
    }

    previewCover?.let { cover ->
        Dialog(onDismissRequest = { previewCover = null }) {
            Card(shape = RoundedCornerShape(16.dp)) {
                AsyncImage(
                    model = cover.imageUrl,
                    contentDescription = null,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { previewCover = null }
                )
            }
        }
    }
}

@Composable
private fun ChapterRow(
    chapter: Chapter,
    isRead: Boolean,
    isFavorite: Boolean,
    onClick: () -> Unit,
    onToggleFav: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp)
            .clickable(enabled = !chapter.isUnavailable, onClick = onClick),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (isRead) {
                MaterialTheme.colorScheme.surface.copy(alpha = 0.6f)
            } else {
                MaterialTheme.colorScheme.surface
            }
        )
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "Ch. ${chapter.chapter}",
                        fontWeight = FontWeight.Bold,
                        color = if (isRead) MaterialTheme.colorScheme.onSurfaceVariant else VioletPrimary
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = FilterConstants.languageDisplay(chapter.translatedLanguage),
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (chapter.title.isNotBlank() && chapter.title != "Chapter ${chapter.chapter}") {
                    Text(
                        text = chapter.title,
                        fontSize = 13.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        color = if (isRead) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface
                    )
                }
                val meta = buildString {
                    if (!chapter.scanlationGroup.isNullOrBlank()) append("${chapter.scanlationGroup} • ")
                    if (chapter.pageCount > 0) {
                        append("${chapter.pageCount} pages")
                    } else if (chapter.publishAt.isNotBlank()) {
                        append(chapter.publishAt)
                    } else {
                        append("Tap to read")
                    }
                    if (isRead) append(" • Read")
                }
                Text(
                    text = meta,
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            IconButton(onClick = onToggleFav) {
                Icon(
                    imageVector = if (isFavorite) Icons.Default.Star else Icons.Default.StarBorder,
                    contentDescription = "Favorite Chapter",
                    tint = if (isFavorite) GoldBright else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
