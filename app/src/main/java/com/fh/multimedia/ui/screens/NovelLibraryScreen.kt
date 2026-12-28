package com.fh.multimedia.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.automirrored.filled.NavigateBefore
import androidx.compose.material.icons.automirrored.filled.NavigateNext
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.fh.multimedia.data.model.NovelChapter
import com.fh.multimedia.data.model.NovelHistoryEntry
import com.fh.multimedia.data.model.NovelItem
import com.fh.multimedia.data.model.NovelReaderTheme
import com.fh.multimedia.data.model.NovelSourceType
import com.fh.multimedia.ui.components.ErrorRetryBox
import com.fh.multimedia.ui.components.LoadingCenter
import com.fh.multimedia.ui.theme.GoldBright
import com.fh.multimedia.ui.theme.VioletPrimary
import com.fh.multimedia.ui.viewmodel.NovelUiState
import com.fh.multimedia.ui.viewmodel.NovelViewModel
import kotlinx.coroutines.delay
import kotlin.time.Duration.Companion.milliseconds

@Composable
fun NovelLibraryScreen(
    viewModel: NovelViewModel,
    modifier: Modifier = Modifier
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val bookmarkedKeys = remember(state.bookmarks) {
        state.bookmarks.map { "${it.novel.source}_${it.novel.id}" }.toSet()
    }

    LaunchedEffect(Unit) {
        viewModel.ensureLoaded()
    }

    Column(modifier = modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = state.searchQuery,
                onValueChange = { viewModel.onQueryChange(it) },
                placeholder = { Text("Cari Novel Indo, Light Novel, Klasik...") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                trailingIcon = {
                    if (state.searchQuery.isNotBlank()) {
                        IconButton(onClick = { viewModel.search("") }) {
                            Icon(Icons.Default.Close, contentDescription = "Clear")
                        }
                    }
                },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { viewModel.search() }),
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(14.dp)
            )
            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.clickable(enabled = !state.isRefreshing) { viewModel.loadHome(forceSpinner = false) }
            ) {
                Box(modifier = Modifier.padding(12.dp), contentAlignment = Alignment.Center) {
                    if (state.isRefreshing) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(Icons.Default.Refresh, contentDescription = "Refresh Novel", modifier = Modifier.size(20.dp))
                    }
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilterChip(
                selected = state.sourceFilter == null && !state.showBookmarksOnly,
                onClick = { viewModel.setFilter(null, false) },
                leadingIcon = { Icon(Icons.Default.Apps, contentDescription = null, modifier = Modifier.size(14.dp)) },
                label = { Text("All Novel", fontSize = 12.sp) }
            )
            FilterChip(
                selected = state.showBookmarksOnly,
                onClick = { viewModel.setFilter(null, true) },
                leadingIcon = { Icon(Icons.Default.Bookmark, contentDescription = null, modifier = Modifier.size(14.dp)) },
                label = { Text("Bookmark (${state.bookmarks.size})", fontSize = 12.sp) }
            )
            NovelSourceType.entries.forEach { src ->
                val srcIcon = when {
                    src.label.contains("ID", ignoreCase = true) -> Icons.Default.Translate
                    else -> Icons.Default.Public
                }
                FilterChip(
                    selected = state.sourceFilter == src,
                    onClick = { viewModel.setFilter(src, false) },
                    leadingIcon = { Icon(srcIcon, contentDescription = null, modifier = Modifier.size(14.dp)) },
                    label = { Text(src.label, fontSize = 12.sp) }
                )
            }
        }

        Spacer(Modifier.height(6.dp))

        when {
            state.searchQuery.isNotBlank() -> {
                if (state.isSearching) {
                    LoadingCenter(caption = "Mencari novel...")
                } else if (state.searchResults.isEmpty()) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("Novel tidak ditemukan untuk \"${state.searchQuery}\"")
                            Spacer(Modifier.height(8.dp))
                            Button(onClick = { viewModel.search() }) { Text("Cari Ulang") }
                        }
                    }
                } else {
                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(130.dp),
                        contentPadding = PaddingValues(16.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(state.searchResults, key = { "${it.source}_${it.id}" }) { item ->
                            NovelGridCard(
                                item = item,
                                isBookmarked = bookmarkedKeys.contains("${item.source}_${item.id}"),
                                onToggleBookmark = { viewModel.toggleBookmark(item) },
                                onClick = { viewModel.openNovel(item) }
                            )
                        }
                    }
                }
            }
            state.showBookmarksOnly -> {
                if (state.bookmarks.isEmpty() && state.history.isEmpty()) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(
                            "Bookmark & riwayat novel masih kosong.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        if (state.history.isNotEmpty()) {
                            item {
                                NovelContinueReadingCarousel(
                                    entries = state.history,
                                    onResume = { viewModel.openNovel(it.novel, resumeEntry = it) },
                                    onRemove = { viewModel.removeHistoryItem(it.novel.id) }
                                )
                            }
                        }
                        if (state.bookmarks.isNotEmpty()) {
                            item {
                                NovelSectionCarousel(
                                    title = "Bookmark Novel (${state.bookmarks.size})",
                                    subtitle = "Novel tersimpan",
                                    items = state.bookmarks.map { it.novel },
                                    bookmarkedKeys = bookmarkedKeys,
                                    onToggleBookmark = { viewModel.toggleBookmark(it) },
                                    onItemClick = { viewModel.openNovel(it) }
                                )
                            }
                        }
                    }
                }
            }
            state.isLoading -> LoadingCenter(caption = "Memuat Novel Library...")
            state.error != null -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    ErrorRetryBox(message = state.error ?: "Error", onRetry = { viewModel.loadHome(forceSpinner = true) })
                }
            }
            else -> {
                val filter = state.sourceFilter
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(18.dp)
                ) {
                    item {
                        val novelScheduleItems = remember(state.sekteNovel, state.history) {
                            (state.sekteNovel + state.history.map { it.novel })
                                .distinctBy { "${it.source}_${it.id}" }
                                .map { n ->
                                    com.fh.multimedia.ui.components.ScheduleCardItem(
                                        id = "${n.source}_${n.id}",
                                        title = n.title,
                                        badge = n.status,
                                        subtitle = n.source.label,
                                        posterUrl = n.coverUrl,
                                        onClick = { viewModel.openNovel(n) }
                                    )
                                }
                        }
                        com.fh.multimedia.ui.components.WeeklyScheduleBar(
                            title = "Jadwal Update Novel",
                            items = novelScheduleItems
                        )
                    }
                    // Lanjut Baca (Riwayat Novel) — selalu tampil di paling atas
                    if (state.history.isNotEmpty()) {
                        item {
                            NovelContinueReadingCarousel(
                                entries = state.history,
                                onResume = { viewModel.openNovel(it.novel, resumeEntry = it) },
                                onRemove = { viewModel.removeHistoryItem(it.novel.id) }
                            )
                        }
                    }
                    if ((filter == null || filter == NovelSourceType.SEKTENOVEL) && state.sekteNovel.isNotEmpty()) {
                        item {
                            NovelSectionCarousel(
                                title = "SekteNovel Bahasa Indonesia",
                                subtitle = "Wuxia, Xianxia & Light Novel Sub Indo",
                                items = state.sekteNovel,
                                bookmarkedKeys = bookmarkedKeys,
                                onToggleBookmark = { viewModel.toggleBookmark(it) },
                                onItemClick = { viewModel.openNovel(it) }
                            )
                        }
                    }
                    if ((filter == null || filter == NovelSourceType.NOVELRINGAN) && state.novelRingan.isNotEmpty()) {
                        item {
                            NovelSectionCarousel(
                                title = "NovelRingan Sub Indonesia",
                                subtitle = "Koleksi Isekai & Fantasi Lengkap",
                                items = state.novelRingan,
                                bookmarkedKeys = bookmarkedKeys,
                                onToggleBookmark = { viewModel.toggleBookmark(it) },
                                onItemClick = { viewModel.openNovel(it) }
                            )
                        }
                    }
                    if ((filter == null || filter == NovelSourceType.KAKUYOMU) && state.kakuyomu.isNotEmpty()) {
                        item {
                            NovelSectionCarousel(
                                title = "Kakuyomu Top Weekly (Auto-Translate)",
                                subtitle = "Web Novel populer Jepang dengan Auto Translate ID",
                                items = state.kakuyomu,
                                bookmarkedKeys = bookmarkedKeys,
                                onToggleBookmark = { viewModel.toggleBookmark(it) },
                                onItemClick = { viewModel.openNovel(it) }
                            )
                        }
                    }
                    if ((filter == null || filter == NovelSourceType.SYOSETU) && state.syosetu.isNotEmpty()) {
                        item {
                            NovelSectionCarousel(
                                title = "Syosetu Web Novel (Auto-Translate)",
                                subtitle = "Web Novel Jepang populer (bisa langsung Auto Translate ID)",
                                items = state.syosetu,
                                bookmarkedKeys = bookmarkedKeys,
                                onToggleBookmark = { viewModel.toggleBookmark(it) },
                                onItemClick = { viewModel.openNovel(it) }
                            )
                        }
                    }
                    if ((filter == null || filter == NovelSourceType.GUTENDEX) && state.gutendex.isNotEmpty()) {
                        item {
                            NovelSectionCarousel(
                                title = "Karya Klasik Dunia (Gutendex)",
                                subtitle = "Bacaan gratis lengkap + Auto Translate & Auto Read",
                                items = state.gutendex,
                                bookmarkedKeys = bookmarkedKeys,
                                onToggleBookmark = { viewModel.toggleBookmark(it) },
                                onItemClick = { viewModel.openNovel(it) }
                            )
                        }
                    }
                }
            }
        }
    }

    if (state.selectedNovel != null && state.activeChapter == null) {
        val sel = state.selectedNovel!!
        val isSaved = bookmarkedKeys.contains("${sel.source}_${sel.id}")
        val histEntry = state.history.firstOrNull { it.novel.id == sel.id && it.novel.source == sel.source }
        NovelDetailDialog(
            state = state,
            isBookmarked = isSaved,
            historyEntry = histEntry,
            onToggleBookmark = { viewModel.toggleBookmark(sel) },
            onDismiss = { viewModel.closeNovel() },
            onRetry = { viewModel.openNovel(sel) },
            onChapterClick = { ch -> viewModel.openChapter(ch) }
        )
    }

    if (state.activeChapter != null) {
        NovelReaderDialog(
            state = state,
            onDismiss = { viewModel.closeChapterReader() },
            onPrevChapter = { viewModel.openAdjacentChapter(-1) },
            onNextChapter = { viewModel.openAdjacentChapter(1) },
            onSelectChapter = { ch -> viewModel.openChapter(ch) },
            onToggleTranslate = { viewModel.toggleAutoTranslate() },
            onSelectTranslateLang = { viewModel.setTranslateTargetLang(it) },
            onToggleAutoScroll = { viewModel.toggleAutoScroll() },
            onChangeAutoScrollSpeed = { viewModel.setAutoScrollSpeed(it) },
            onToggleAutoRead = { startIdx -> viewModel.toggleAutoRead(startIdx) },
            onChangeTtsRate = { viewModel.setTtsRate(it) },
            onAdjustFontSize = { viewModel.adjustFontSize(it) },
            onSelectReaderTheme = { viewModel.setReaderTheme(it) },
            onSaveProgress = { viewModel.saveParagraphProgress(it) }
        )
    }
}

@Composable
private fun NovelContinueReadingCarousel(
    entries: List<NovelHistoryEntry>,
    onResume: (NovelHistoryEntry) -> Unit,
    onRemove: (NovelHistoryEntry) -> Unit
) {
    Column {
        Column(modifier = Modifier.padding(horizontal = 16.dp)) {
            Text("Lanjut Baca Novel", fontWeight = FontWeight.Bold, fontSize = 18.sp)
            Text("Progres & bab terakhir otomatis tersimpan", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.height(10.dp))
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            items(entries, key = { "nh_${it.novel.source}_${it.novel.id}" }) { entry ->
                val frac = if (entry.totalParagraphs > 0) {
                    ((entry.lastParagraphIndex + 1).toFloat() / entry.totalParagraphs.toFloat()).coerceIn(0.08f, 1f)
                } else 0.2f
                Card(
                    modifier = Modifier
                        .width(210.dp)
                        .clickable { onResume(entry) },
                    shape = RoundedCornerShape(14.dp),
                    elevation = CardDefaults.cardElevation(defaultElevation = 3.dp)
                ) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(color = VioletPrimary.copy(alpha = 0.2f), shape = RoundedCornerShape(6.dp)) {
                                Text(
                                    entry.novel.source.label,
                                    color = VioletPrimary,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                            IconButton(onClick = { onRemove(entry) }, modifier = Modifier.size(22.dp)) {
                                Icon(Icons.Default.Close, contentDescription = "Hapus", modifier = Modifier.size(14.dp))
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(entry.novel.title, fontWeight = FontWeight.Bold, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(entry.lastChapter.title, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Spacer(Modifier.height(6.dp))
                        LinearProgressIndicator(progress = { frac }, modifier = Modifier.fillMaxWidth().height(4.dp), color = VioletPrimary)
                        Spacer(Modifier.height(4.dp))
                        Text("Paragraf #${entry.lastParagraphIndex + 1} • ${entry.readChapterIds.size} bab", fontSize = 10.sp, color = GoldBright)
                    }
                }
            }
        }
    }
}

@Composable
private fun NovelSectionCarousel(
    title: String,
    subtitle: String,
    items: List<NovelItem>,
    bookmarkedKeys: Set<String>,
    onToggleBookmark: (NovelItem) -> Unit,
    onItemClick: (NovelItem) -> Unit,
    icon: ImageVector = Icons.AutoMirrored.Filled.MenuBook
) {
    var showAllDialog by remember { mutableStateOf(false) }
    Column {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { showAllDialog = true }
                .padding(horizontal = 16.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(RoundedCornerShape(9.dp))
                    .background(VioletPrimary.copy(alpha = 0.16f))
                    .border(0.8.dp, Color(0xFFA78BFA).copy(alpha = 0.45f), RoundedCornerShape(9.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = "Lihat semua $title", tint = Color(0xFFA78BFA), modifier = Modifier.size(18.dp))
            }
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(title, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                Text(subtitle, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text(
                text = "Semua (${items.size})",
                fontSize = 11.sp,
                color = Color(0xFFA78BFA),
                fontWeight = FontWeight.SemiBold
            )
        }
        Spacer(Modifier.height(10.dp))
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            items(items, key = { "${it.source}_${it.id}" }) { item ->
                Box(modifier = Modifier.width(138.dp)) {
                    NovelGridCard(
                        item = item,
                        isBookmarked = bookmarkedKeys.contains("${item.source}_${item.id}"),
                        onToggleBookmark = { onToggleBookmark(item) },
                        onClick = { onItemClick(item) }
                    )
                }
            }
        }
    }
    if (showAllDialog) {
        Dialog(
            onDismissRequest = { showAllDialog = false },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Surface(
                modifier = Modifier.fillMaxSize(),
                color = MaterialTheme.colorScheme.background
            ) {
                Column(modifier = Modifier.fillMaxSize()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = { showAllDialog = false }) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Tutup")
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(title, fontWeight = FontWeight.Bold, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("${items.size} judul • $subtitle", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(120.dp),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        items(items, key = { "all_${it.source}_${it.id}" }) { item ->
                            NovelGridCard(
                                item = item,
                                isBookmarked = bookmarkedKeys.contains("${item.source}_${item.id}"),
                                onToggleBookmark = { onToggleBookmark(item) },
                                onClick = {
                                    showAllDialog = false
                                    onItemClick(item)
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun NovelGridCard(
    item: NovelItem,
    isBookmarked: Boolean,
    onToggleBookmark: () -> Unit,
    onClick: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(14.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 3.dp)
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(0.72f)
                    .background(
                        Brush.linearGradient(
                            listOf(Color(0xFF2B1C4E), Color(0xFF161326), Color(0xFF0E1B2E))
                        )
                    ),
                contentAlignment = Alignment.Center
            ) {
                // Styled Editorial Book Cover behind AsyncImage so no card ever looks blank
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(12.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.MenuBook,
                        contentDescription = null,
                        tint = GoldBright.copy(alpha = 0.85f),
                        modifier = Modifier.size(30.dp)
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = item.title,
                        color = Color.White.copy(alpha = 0.92f),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                        lineHeight = 14.sp
                    )
                }
                if (item.coverUrl.isNotBlank()) {
                    AsyncImage(
                        model = item.coverUrl,
                        contentDescription = item.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.72f))))
                )
                Surface(
                    color = VioletPrimary.copy(alpha = 0.9f),
                    shape = RoundedCornerShape(6.dp),
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(6.dp)
                ) {
                    Text(
                        text = item.source.label,
                        color = Color.White,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                    )
                }
                Surface(
                    color = Color.Black.copy(alpha = 0.65f),
                    shape = CircleShape,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp)
                        .clickable { onToggleBookmark() }
                ) {
                    Icon(
                        imageVector = if (isBookmarked) Icons.Default.Bookmark else Icons.Default.BookmarkBorder,
                        contentDescription = "Bookmark",
                        tint = if (isBookmarked) GoldBright else Color.White,
                        modifier = Modifier
                            .padding(5.dp)
                            .size(16.dp)
                    )
                }
                if (item.badge.isNotBlank()) {
                    Surface(
                        color = Color.Black.copy(alpha = 0.75f),
                        shape = RoundedCornerShape(6.dp),
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(6.dp)
                    ) {
                        Text(
                            text = item.badge,
                            color = GoldBright,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
            }
            Text(
                text = item.title,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                lineHeight = 15.sp,
                modifier = Modifier.padding(8.dp)
            )
        }
    }
}

@Composable
private fun NovelDetailDialog(
    state: NovelUiState,
    isBookmarked: Boolean,
    historyEntry: NovelHistoryEntry?,
    onToggleBookmark: () -> Unit,
    onDismiss: () -> Unit,
    onRetry: () -> Unit,
    onChapterClick: (NovelChapter) -> Unit
) {
    val novel = state.novelDetail?.novel ?: state.selectedNovel ?: return
    val readIds = remember(historyEntry) { historyEntry?.readChapterIds.orEmpty().toSet() }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                    Text(
                        text = novel.title,
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = onToggleBookmark) {
                        Icon(
                            imageVector = if (isBookmarked) Icons.Default.Bookmark else Icons.Default.BookmarkBorder,
                            contentDescription = "Bookmark",
                            tint = if (isBookmarked) GoldBright else MaterialTheme.colorScheme.onSurface
                        )
                    }
                }

                when {
                    state.isLoadingDetail -> LoadingCenter(caption = "Memuat daftar bab novel...")
                    state.detailError != null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        ErrorRetryBox(message = state.detailError, onRetry = onRetry)
                    }
                    else -> {
                        val detail = state.novelDetail
                        LazyColumn(
                            contentPadding = PaddingValues(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            item {
                                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    Box(
                                        modifier = Modifier
                                            .width(104.dp)
                                            .aspectRatio(0.7f)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(Color(0xFF1A1828)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        if (novel.coverUrl.isNotBlank()) {
                                            AsyncImage(
                                                model = novel.coverUrl,
                                                contentDescription = novel.title,
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier.fillMaxSize()
                                            )
                                        } else {
                                            Icon(Icons.AutoMirrored.Filled.MenuBook, contentDescription = null, tint = VioletPrimary, modifier = Modifier.size(36.dp))
                                        }
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(novel.title, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                                        if (novel.author.isNotBlank()) {
                                            Text("Penulis: ${novel.author}", fontSize = 12.sp)
                                        }
                                        Text("${novel.source.label} • ${novel.status}", fontSize = 12.sp, color = VioletPrimary)
                                        Spacer(Modifier.height(6.dp))
                                        FilterChip(
                                            selected = isBookmarked,
                                            onClick = onToggleBookmark,
                                            leadingIcon = {
                                                Icon(
                                                    if (isBookmarked) Icons.Default.Bookmark else Icons.Default.BookmarkBorder,
                                                    contentDescription = null,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                            },
                                            label = { Text(if (isBookmarked) "Di Bookmark" else "Bookmark Novel", fontSize = 11.sp) }
                                        )
                                    }
                                }
                                if (detail != null) {
                                    Spacer(Modifier.height(10.dp))
                                    Text(
                                        text = detail.synopsis,
                                        fontSize = 12.sp,
                                        lineHeight = 17.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 6,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Spacer(Modifier.height(12.dp))
                                    Text("Daftar Bab (${detail.chapters.size})", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                                }
                            }
                            items(detail?.chapters.orEmpty(), key = { it.id }) { ch ->
                                val isRead = readIds.contains(ch.id)
                                val isLast = historyEntry?.lastChapter?.id == ch.id
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    tonalElevation = if (isLast) 4.dp else 2.dp,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { onChapterClick(ch) }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            imageVector = if (isRead) Icons.Default.CheckCircle else Icons.AutoMirrored.Filled.MenuBook,
                                            contentDescription = null,
                                            tint = if (isLast) GoldBright else VioletPrimary
                                        )
                                        Spacer(Modifier.width(10.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(ch.title, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                            if (isLast) {
                                                Text(
                                                    "Terakhir dibaca • Paragraf #${(historyEntry?.lastParagraphIndex ?: 0) + 1}",
                                                    fontSize = 11.sp,
                                                    color = VioletPrimary
                                                )
                                            } else if (isRead) {
                                                Text("Sudah dibaca", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@kotlin.OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NovelReaderDialog(
    state: NovelUiState,
    onDismiss: () -> Unit,
    onPrevChapter: () -> Unit,
    onNextChapter: () -> Unit,
    onSelectChapter: (NovelChapter) -> Unit,
    onToggleTranslate: () -> Unit,
    onSelectTranslateLang: (String) -> Unit,
    onToggleAutoScroll: () -> Unit,
    onChangeAutoScrollSpeed: (Float) -> Unit,
    onToggleAutoRead: (Int) -> Unit,
    onChangeTtsRate: (Float) -> Unit,
    onAdjustFontSize: (Int) -> Unit,
    onSelectReaderTheme: (NovelReaderTheme) -> Unit,
    onSaveProgress: (Int) -> Unit
) {
    val ch = state.activeChapter ?: return
    val view = LocalView.current
    DisposableEffect(view) {
        view.keepScreenOn = true
        onDispose {
            view.keepScreenOn = false
        }
    }
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = state.initialParagraphIndex.coerceAtLeast(0))
    var showBars by remember { mutableStateOf(true) }
    var showChapterSheet by remember { mutableStateOf(false) }
    var showPrefsSheet by remember { mutableStateOf(false) }

    val bgColor = Color(state.readerTheme.bgColorArgb)
    val textColor = Color(state.readerTheme.textColorArgb)
    val barBgColor = if (state.readerTheme == NovelReaderTheme.SEPIA || state.readerTheme == NovelReaderTheme.PAPER_LIGHT) {
        Color(0xFFECE6D4)
    } else {
        Color(0xFF161724)
    }
    val barTextColor = if (state.readerTheme == NovelReaderTheme.SEPIA || state.readerTheme == NovelReaderTheme.PAPER_LIGHT) {
        Color(0xFF1F1D2B)
    } else {
        Color.White
    }

    BackHandler { onDismiss() }

    LaunchedEffect(state.spokenParagraphIndex, state.autoReadEnabled) {
        if (state.autoReadEnabled && state.spokenParagraphIndex >= 0 && state.spokenParagraphIndex < state.displayedParagraphs.size) {
            runCatching {
                listState.animateScrollToItem(state.spokenParagraphIndex, scrollOffset = -120)
            }
        }
    }

    LaunchedEffect(state.autoScrollEnabled, state.autoScrollSpeed, state.autoReadEnabled, state.isLoadingChapter) {
        if (state.autoScrollEnabled && !state.autoReadEnabled && !state.isLoadingChapter) {
            while (state.autoScrollEnabled && !state.autoReadEnabled) {
                val pxPerFrame = state.autoScrollSpeed * 0.95f
                listState.scrollBy(pxPerFrame)
                delay(16.milliseconds)
            }
        }
    }

    LaunchedEffect(listState.firstVisibleItemIndex, state.activeChapter?.id) {
        if (!state.isLoadingChapter && state.displayedParagraphs.isNotEmpty()) {
            onSaveProgress(listState.firstVisibleItemIndex)
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = bgColor
        ) {
            Scaffold(
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.safeDrawing),
                containerColor = bgColor,
                topBar = {
                    if (showBars) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(barBgColor)
                                .padding(horizontal = 4.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(onClick = onDismiss) {
                                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Close", tint = barTextColor)
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = state.selectedNovel?.title.orEmpty(),
                                    color = barTextColor,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = state.chapterContent?.title ?: ch.title,
                                    color = if (state.readerTheme == NovelReaderTheme.PAPER_LIGHT || state.readerTheme == NovelReaderTheme.SEPIA) VioletPrimary else GoldBright,
                                    fontSize = 11.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            IconButton(onClick = onToggleTranslate) {
                                Icon(
                                    Icons.Default.Translate,
                                    contentDescription = "Auto Translate",
                                    tint = if (state.autoTranslateEnabled) VioletPrimary else barTextColor
                                )
                            }
                            IconButton(onClick = { onToggleAutoRead(listState.firstVisibleItemIndex) }) {
                                Icon(
                                    if (state.autoReadEnabled) Icons.Default.Pause else Icons.Default.RecordVoiceOver,
                                    contentDescription = "Auto Read",
                                    tint = if (state.autoReadEnabled) GoldBright else barTextColor
                                )
                            }
                            IconButton(onClick = onToggleAutoScroll) {
                                Icon(
                                    Icons.Default.SwapVert,
                                    contentDescription = "Auto Scroll",
                                    tint = if (state.autoScrollEnabled) GoldBright else barTextColor
                                )
                            }
                            IconButton(onClick = { showPrefsSheet = true }) {
                                Icon(Icons.Default.TextFields, contentDescription = "Tampilan", tint = barTextColor)
                            }
                            IconButton(onClick = { showChapterSheet = true }) {
                                Icon(Icons.AutoMirrored.Filled.List, contentDescription = "Daftar Bab", tint = barTextColor)
                            }
                        }
                    }
                },
                bottomBar = {
                    if (showBars) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(barBgColor)
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                FilterChip(
                                    selected = state.autoTranslateEnabled,
                                    onClick = onToggleTranslate,
                                    leadingIcon = { Icon(Icons.Default.Translate, contentDescription = null, modifier = Modifier.size(15.dp)) },
                                    label = {
                                        val lbl = if (state.autoTranslateEnabled) "Translate: ${state.translateTargetLang.uppercase()}" else "Auto Translate"
                                        Text(lbl, fontSize = 11.sp)
                                    }
                                )
                                FilterChip(
                                    selected = state.autoReadEnabled,
                                    onClick = { onToggleAutoRead(listState.firstVisibleItemIndex) },
                                    leadingIcon = {
                                        Icon(
                                            if (state.autoReadEnabled) Icons.Default.Pause else Icons.Default.RecordVoiceOver,
                                            contentDescription = null,
                                            modifier = Modifier.size(15.dp)
                                        )
                                    },
                                    label = { Text(if (state.autoReadEnabled) "Auto Read ON" else "Auto Read", fontSize = 11.sp) }
                                )
                                FilterChip(
                                    selected = state.autoScrollEnabled,
                                    onClick = onToggleAutoScroll,
                                    leadingIcon = { Icon(Icons.Default.SwapVert, contentDescription = null, modifier = Modifier.size(15.dp)) },
                                    label = { Text(if (state.autoScrollEnabled) "Scroll ON" else "Auto Scroll", fontSize = 11.sp) }
                                )
                                FilterChip(
                                    selected = false,
                                    onClick = onPrevChapter,
                                    leadingIcon = { Icon(Icons.AutoMirrored.Filled.NavigateBefore, contentDescription = null, modifier = Modifier.size(15.dp)) },
                                    label = { Text("Prev", fontSize = 11.sp) }
                                )
                                FilterChip(
                                    selected = false,
                                    onClick = onNextChapter,
                                    trailingIcon = { Icon(Icons.AutoMirrored.Filled.NavigateNext, contentDescription = null, modifier = Modifier.size(15.dp)) },
                                    label = { Text("Next", fontSize = 11.sp) }
                                )
                            }

                            if (state.autoTranslateEnabled) {
                                Row(
                                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("Bahasa:", color = barTextColor, fontSize = 11.sp)
                                    listOf("id" to "Indonesia", "en" to "English", "ms" to "Melayu").forEach { (code, name) ->
                                        FilterChip(
                                            selected = state.translateTargetLang == code,
                                            onClick = { onSelectTranslateLang(code) },
                                            label = { Text(name, fontSize = 11.sp) }
                                        )
                                    }
                                }
                            }

                            if (state.autoScrollEnabled && !state.autoReadEnabled) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text("Kecepatan ${String.format("%.1fx", state.autoScrollSpeed)}", color = VioletPrimary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                    Slider(
                                        value = state.autoScrollSpeed,
                                        onValueChange = onChangeAutoScrollSpeed,
                                        valueRange = 0.5f..8.0f,
                                        modifier = Modifier.weight(1f).height(26.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            ) { innerPad ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPad)
                ) {
                    when {
                        state.isLoadingChapter -> LoadingCenter(caption = "Memuat isi novel...")
                        state.chapterError != null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            ErrorRetryBox(message = state.chapterError, onRetry = { onSelectChapter(ch) })
                        }
                        else -> {
                            LazyColumn(
                                state = listState,
                                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
                                verticalArrangement = Arrangement.spacedBy(14.dp),
                                modifier = Modifier
                                    .fillMaxSize()
                                    .clickable { showBars = !showBars }
                            ) {
                                item {
                                    Text(
                                        text = state.chapterContent?.title ?: ch.title,
                                        color = if (state.readerTheme == NovelReaderTheme.PAPER_LIGHT || state.readerTheme == NovelReaderTheme.SEPIA) VioletPrimary else GoldBright,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = (state.readerFontSizeSp + 4).sp,
                                        lineHeight = (state.readerFontSizeSp + 10).sp
                                    )
                                    if (state.isTranslating) {
                                        Spacer(Modifier.height(6.dp))
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp, color = VioletPrimary)
                                            Text("Menerjemahkan bab otomatis...", color = VioletPrimary, fontSize = 12.sp)
                                        }
                                    }
                                    Spacer(Modifier.height(8.dp))
                                }
                                itemsIndexed(state.displayedParagraphs) { idx, paragraph ->
                                    val isSpoken = state.autoReadEnabled && idx == state.spokenParagraphIndex
                                    Surface(
                                        color = if (isSpoken) VioletPrimary.copy(alpha = 0.25f) else Color.Transparent,
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text(
                                            text = paragraph,
                                            color = if (isSpoken) barTextColor else textColor,
                                            fontSize = state.readerFontSizeSp.sp,
                                            lineHeight = (state.readerFontSizeSp + 10).sp,
                                            modifier = Modifier.padding(if (isSpoken) 10.dp else 2.dp)
                                        )
                                    }
                                }
                                item {
                                    Spacer(Modifier.height(16.dp))
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Button(onClick = onPrevChapter) { Text("Bab Sebelumnya") }
                                        Button(onClick = onNextChapter) { Text("Bab Berikutnya") }
                                    }
                                }
                            }
                        }
                    }

                    if (state.autoReadEnabled && state.spokenCharacterLabel.isNotBlank()) {
                        Surface(
                            color = Color(0xFF151232).copy(alpha = 0.92f),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .padding(start = 12.dp, bottom = 14.dp, end = 88.dp)
                                .border(1.dp, GoldBright.copy(alpha = 0.65f), RoundedCornerShape(14.dp))
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.RecordVoiceOver,
                                    contentDescription = null,
                                    tint = GoldBright,
                                    modifier = Modifier.size(16.dp)
                                )
                                Column {
                                    Text(
                                        text = if (state.spokenEmotionLabel.isNotBlank() && state.spokenEmotionLabel != "Normal") {
                                            "${state.spokenCharacterLabel} • ${state.spokenEmotionLabel}"
                                        } else {
                                            state.spokenCharacterLabel
                                        },
                                        color = GoldBright,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (state.spokenSegmentPreview.isNotBlank()) {
                                        Text(
                                            text = state.spokenSegmentPreview,
                                            color = Color.White,
                                            fontSize = 11.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (!showBars) {
                        Surface(
                            color = VioletPrimary.copy(alpha = 0.8f),
                            shape = CircleShape,
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(14.dp)
                                .clickable { showBars = true }
                        ) {
                            Text(
                                text = "Menu",
                                color = Color.White,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                            )
                        }
                    }
                }
            }
        }
    }

    if (showPrefsSheet) {
        ModalBottomSheet(onDismissRequest = { showPrefsSheet = false }) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("Pengaturan Mode Baca Novel", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Ukuran Huruf (${state.readerFontSizeSp}sp)", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { onAdjustFontSize(-1) }) { Text("A-") }
                        Button(onClick = { onAdjustFontSize(1) }) { Text("A+") }
                    }
                }
                Text("Tema Latar Pembaca", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    NovelReaderTheme.entries.forEach { theme ->
                        FilterChip(
                            selected = state.readerTheme == theme,
                            onClick = { onSelectReaderTheme(theme) },
                            label = { Text(theme.label, fontSize = 12.sp) }
                        )
                    }
                }
                Text(
                    text = "Kecepatan Suara TTS (Auto Read): ${String.format(java.util.Locale.US, "%.2fx", state.ttsRate)}",
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 13.sp
                )
                Slider(
                    value = state.ttsRate.coerceIn(0.70f, 2.25f),
                    onValueChange = { onChangeTtsRate(kotlin.math.round(it * 20f) / 20f) },
                    valueRange = 0.70f..2.25f
                )
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(1.0f, 1.25f, 1.35f, 1.5f, 1.75f, 2.0f).forEach { preset ->
                        FilterChip(
                            selected = kotlin.math.abs(state.ttsRate - preset) < 0.04f,
                            onClick = { onChangeTtsRate(preset) },
                            label = { Text("${preset}x", fontSize = 11.sp) }
                        )
                    }
                }
                Spacer(Modifier.height(14.dp))
            }
        }
    }

    if (showChapterSheet) {
        ModalBottomSheet(onDismissRequest = { showChapterSheet = false }) {
            val chs = state.novelDetail?.chapters.orEmpty()
            Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
                Text("Daftar Bab (${chs.size})", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                Spacer(Modifier.height(10.dp))
                LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.height(340.dp)) {
                    items(chs, key = { it.id }) { item ->
                        val isCur = item.id == ch.id
                        Surface(
                            color = if (isCur) VioletPrimary.copy(alpha = 0.25f) else MaterialTheme.colorScheme.surfaceVariant,
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    showChapterSheet = false
                                    onSelectChapter(item)
                                }
                        ) {
                            Text(
                                text = item.title,
                                color = if (isCur) GoldBright else MaterialTheme.colorScheme.onSurface,
                                fontWeight = if (isCur) FontWeight.Bold else FontWeight.Normal,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}
