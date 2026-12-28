package com.fh.multimedia.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.LibraryBooks
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.fh.multimedia.data.model.NovelHistoryEntry
import com.fh.multimedia.data.model.NovelItem
import com.fh.multimedia.data.model.ReadingHistoryEntry
import com.fh.multimedia.data.model.VideoSeries
import com.fh.multimedia.data.model.VideoWatchProgressEntry
import com.fh.multimedia.ui.components.ComicGridCard
import com.fh.multimedia.ui.components.shouldBlurCover
import com.fh.multimedia.ui.theme.GoldBright
import com.fh.multimedia.ui.theme.RoseAdult
import com.fh.multimedia.ui.theme.VioletPrimary
import com.fh.multimedia.ui.viewmodel.MainViewModel
import com.fh.multimedia.ui.viewmodel.NovelViewModel
import com.fh.multimedia.ui.viewmodel.VideoViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun LibraryScreen(
    viewModel: MainViewModel,
    videoViewModel: VideoViewModel,
    novelViewModel: NovelViewModel,
    onComicClick: (String) -> Unit,
    onResumeChapter: (mangaId: String, chapterId: String, pageIndex: Int) -> Unit,
    onResumeVideo: (VideoWatchProgressEntry) -> Unit,
    onOpenVideo: (VideoSeries) -> Unit,
    onResumeNovel: (NovelHistoryEntry) -> Unit,
    onOpenNovel: (NovelItem) -> Unit,
    onSearchQuerySelected: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val history by viewModel.history.collectAsStateWithLifecycle()
    val bookmarks by viewModel.bookmarks.collectAsStateWithLifecycle()
    val favorites by viewModel.favorites.collectAsStateWithLifecycle()
    val searchHistory by viewModel.searchHistory.collectAsStateWithLifecycle()
    val prefs by viewModel.preferences.collectAsStateWithLifecycle()
    val videoState by videoViewModel.state.collectAsStateWithLifecycle()
    val novelState by novelViewModel.state.collectAsStateWithLifecycle()

    var selectedTab by remember { mutableIntStateOf(0) }
    var libCategory by remember { mutableIntStateOf(0) } // 0=All, 1=Komik, 2=Video, 3=Novel
    var filterQuery by remember { mutableStateOf("") }
    var confirmClearDialog by remember { mutableStateOf<String?>(null) }

    val totalHistory = history.size + videoState.watchHistory.size + novelState.history.size
    val totalBookmarks = bookmarks.size + videoState.watchlist.size + novelState.bookmarks.size

    val tabs = listOf(
        "History ($totalHistory)",
        "Bookmarks ($totalBookmarks)",
        "Favorites (${favorites.size})",
        "Searches (${searchHistory.size})"
    )

    Column(modifier = modifier.fillMaxSize()) {
        val tabIcons = listOf(
            Icons.Default.History,
            Icons.Default.Bookmark,
            Icons.Default.Favorite,
            Icons.Default.Search
        )
        TabRow(selectedTabIndex = selectedTab) {
            tabs.forEachIndexed { idx, title ->
                Tab(
                    selected = selectedTab == idx,
                    onClick = { selectedTab = idx },
                    icon = { Icon(tabIcons[idx], contentDescription = null, modifier = Modifier.size(16.dp)) },
                    text = {
                        Text(
                            text = title,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            fontSize = 11.sp
                        )
                    }
                )
            }
        }

        if (selectedTab != 3) {
            OutlinedTextField(
                value = filterQuery,
                onValueChange = { filterQuery = it },
                placeholder = { Text("Filter Komik / Video / Novel...") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp)
            )
            if (selectedTab in 0..1) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(
                        "Semua" to Icons.Default.Apps,
                        "Komik" to Icons.AutoMirrored.Filled.LibraryBooks,
                        "Video" to Icons.Default.PlayCircle,
                        "Novel" to Icons.AutoMirrored.Filled.MenuBook
                    ).forEachIndexed { idx, (lbl, ic) ->
                        FilterChip(
                            selected = libCategory == idx,
                            onClick = { libCategory = idx },
                            leadingIcon = { Icon(ic, contentDescription = null, modifier = Modifier.size(14.dp)) },
                            label = { Text(lbl, fontSize = 11.sp) }
                        )
                    }
                }
            }
        }

        com.fh.multimedia.ui.components.OfflineStorageCard(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
        )

        com.fh.multimedia.ui.components.TelegramBackupCard(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            backupJsonProvider = {
                """{"comics":${history.size},"videos":${videoState.watchHistory.size},"novels":${novelState.history.size},"bookmarks":${bookmarks.size}}"""
            }
        )

        when (selectedTab) {
            0 -> {
                val comicItems = if (libCategory in listOf(0, 1)) history.filter {
                    filterQuery.isBlank() || it.comic.title.contains(filterQuery, ignoreCase = true)
                } else emptyList()
                val videoItems = if (libCategory in listOf(0, 2)) videoState.watchHistory.filter {
                    filterQuery.isBlank() || it.series.title.contains(filterQuery, ignoreCase = true)
                } else emptyList()
                val novelItems = if (libCategory in listOf(0, 3)) novelState.history.filter {
                    filterQuery.isBlank() || it.novel.title.contains(filterQuery, ignoreCase = true)
                } else emptyList()

                if (comicItems.isEmpty() && videoItems.isEmpty() && novelItems.isEmpty()) {
                    EmptyLibraryState(
                        icon = Icons.Default.History,
                        title = "Belum ada riwayat Komik / Video / Novel",
                        subtitle = "Progres baca dan tonton akan tersimpan otomatis di sini."
                    )
                } else {
                    if (comicItems.isNotEmpty()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.End
                        ) {
                            TextButton(onClick = { confirmClearDialog = "history" }) {
                                Text("Clear Comic History", color = RoseAdult)
                            }
                        }
                    }
                    LazyColumn(
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        if (videoItems.isNotEmpty()) {
                            item {
                                Text("Progres Video (${videoItems.size})", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = VioletPrimary)
                            }
                            items(videoItems, key = { "vh_${it.series.source}_${it.series.id}" }) { entry ->
                                val frac = if (entry.durationMs > 0L) (entry.lastPositionMs.toFloat() / entry.durationMs.toFloat()).coerceIn(0.05f, 1f) else 0.15f
                                Card(
                                    modifier = Modifier.fillMaxWidth().clickable { onResumeVideo(entry) },
                                    shape = RoundedCornerShape(14.dp)
                                ) {
                                    Row(modifier = Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                        AsyncImage(
                                            model = entry.series.posterUrl,
                                            contentDescription = entry.series.title,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.width(56.dp).height(76.dp).clip(RoundedCornerShape(8.dp))
                                        )
                                        Spacer(Modifier.width(10.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(entry.series.title, fontWeight = FontWeight.Bold, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Text("${entry.lastEpisode.title} • ${entry.watchedEpisodeIds.size} ep", fontSize = 12.sp, color = VioletPrimary)
                                            Spacer(Modifier.height(4.dp))
                                            LinearProgressIndicator(progress = { frac }, modifier = Modifier.fillMaxWidth().height(4.dp), color = VioletPrimary)
                                        }
                                        IconButton(onClick = { videoViewModel.removeHistoryItem(entry.series.id) }) {
                                            Icon(Icons.Default.DeleteOutline, contentDescription = "Hapus", tint = RoseAdult)
                                        }
                                    }
                                }
                            }
                        }
                        if (novelItems.isNotEmpty()) {
                            item {
                                Text("Progres Novel (${novelItems.size})", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = GoldBright)
                            }
                            items(novelItems, key = { "nh_${it.novel.source}_${it.novel.id}" }) { entry ->
                                val frac = if (entry.totalParagraphs > 0) ((entry.lastParagraphIndex + 1).toFloat() / entry.totalParagraphs.toFloat()).coerceIn(0.08f, 1f) else 0.2f
                                Card(
                                    modifier = Modifier.fillMaxWidth().clickable { onResumeNovel(entry) },
                                    shape = RoundedCornerShape(14.dp)
                                ) {
                                    Row(modifier = Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(entry.novel.title, fontWeight = FontWeight.Bold, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Text("${entry.lastChapter.title} • Paragraf #${entry.lastParagraphIndex + 1}", fontSize = 12.sp, color = GoldBright)
                                            Spacer(Modifier.height(4.dp))
                                            LinearProgressIndicator(progress = { frac }, modifier = Modifier.fillMaxWidth().height(4.dp), color = GoldBright)
                                        }
                                        IconButton(onClick = { novelViewModel.removeHistoryItem(entry.novel.id) }) {
                                            Icon(Icons.Default.DeleteOutline, contentDescription = "Hapus", tint = RoseAdult)
                                        }
                                    }
                                }
                            }
                        }
                        if (comicItems.isNotEmpty()) {
                            item {
                                Text("Progres Komik (${comicItems.size})", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                            }
                            items(comicItems, key = { it.comic.id }) { entry ->
                                HistoryItemCard(
                                    entry = entry,
                                    onComicClick = { onComicClick(entry.comic.id) },
                                    onResume = {
                                        val ch = entry.lastChapter
                                        if (ch != null) {
                                            onResumeChapter(entry.comic.id, ch.id, entry.lastPageIndex)
                                        } else {
                                            onComicClick(entry.comic.id)
                                        }
                                    },
                                    onRemove = { viewModel.removeHistoryItem(entry.comic.id) }
                                )
                            }
                        }
                    }
                }
            }

            1 -> {
                val comicBms = if (libCategory in listOf(0, 1)) bookmarks.filter {
                    filterQuery.isBlank() || it.comic.title.contains(filterQuery, ignoreCase = true)
                } else emptyList()
                val videoBms = if (libCategory in listOf(0, 2)) videoState.watchlist.filter {
                    filterQuery.isBlank() || it.series.title.contains(filterQuery, ignoreCase = true)
                } else emptyList()
                val novelBms = if (libCategory in listOf(0, 3)) novelState.bookmarks.filter {
                    filterQuery.isBlank() || it.novel.title.contains(filterQuery, ignoreCase = true)
                } else emptyList()

                if (comicBms.isEmpty() && videoBms.isEmpty() && novelBms.isEmpty()) {
                    EmptyLibraryState(
                        icon = Icons.Default.Bookmark,
                        title = "Belum ada bookmark Komik / Video / Novel",
                        subtitle = "Simpan komik, watchlist video, atau novel untuk akses cepat di sini."
                    )
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        if (videoBms.isNotEmpty()) {
                            item {
                                Text("Watchlist Video (${videoBms.size})", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = VioletPrimary)
                            }
                            items(videoBms, key = { "vb_${it.series.source}_${it.series.id}" }) { wl ->
                                Card(
                                    modifier = Modifier.fillMaxWidth().clickable { onOpenVideo(wl.series) },
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    Row(modifier = Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                        AsyncImage(
                                            model = wl.series.posterUrl,
                                            contentDescription = wl.series.title,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.width(50.dp).height(68.dp).clip(RoundedCornerShape(8.dp))
                                        )
                                        Spacer(Modifier.width(10.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(wl.series.title, fontWeight = FontWeight.Bold, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Text("${wl.series.source.label} • ${wl.series.status}", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                        IconButton(onClick = { videoViewModel.toggleWatchlist(wl.series) }) {
                                            Icon(Icons.Default.Bookmark, contentDescription = "Hapus", tint = GoldBright)
                                        }
                                    }
                                }
                            }
                        }
                        if (novelBms.isNotEmpty()) {
                            item {
                                Text("Bookmark Novel (${novelBms.size})", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = GoldBright)
                            }
                            items(novelBms, key = { "nb_${it.novel.source}_${it.novel.id}" }) { nb ->
                                Card(
                                    modifier = Modifier.fillMaxWidth().clickable { onOpenNovel(nb.novel) },
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    Row(modifier = Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(nb.novel.title, fontWeight = FontWeight.Bold, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Text("${nb.novel.source.label} • ${nb.novel.status}", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                        IconButton(onClick = { novelViewModel.toggleBookmark(nb.novel) }) {
                                            Icon(Icons.Default.Bookmark, contentDescription = "Hapus", tint = GoldBright)
                                        }
                                    }
                                }
                            }
                        }
                        if (comicBms.isNotEmpty()) {
                            item {
                                Text("Bookmark Komik (${comicBms.size})", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                            }
                            val rows = comicBms.chunked(2)
                            items(rows) { pair ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    pair.forEach { bm ->
                                        ComicGridCard(
                                            comic = bm.comic,
                                            isBookmarked = true,
                                            blurCover = shouldBlurCover(bm.comic, prefs),
                                            onClick = { onComicClick(bm.comic.id) },
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                    if (pair.size == 1) Spacer(Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }
            }

            2 -> {
                val items = favorites.filter {
                    filterQuery.isBlank() || it.comic.title.contains(filterQuery, ignoreCase = true)
                }
                if (items.isEmpty()) {
                    EmptyLibraryState(
                        icon = Icons.Default.Favorite,
                        title = "No favorites yet",
                        subtitle = "Mark comics or chapters as favorites to see them here."
                    )
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(items, key = { it.comic.id }) { fav ->
                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onComicClick(fav.comic.id) },
                                shape = RoundedCornerShape(14.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                            ) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        AsyncImage(
                                            model = fav.comic.coverImageUrl,
                                            contentDescription = fav.comic.title,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier
                                                .width(56.dp)
                                                .height(78.dp)
                                                .clip(RoundedCornerShape(8.dp))
                                        )
                                        Spacer(Modifier.width(12.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = fav.comic.title,
                                                style = MaterialTheme.typography.titleMedium,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Spacer(Modifier.height(4.dp))
                                            Text(
                                                text = if (fav.chapters.isEmpty()) "Favorite Series" else "${fav.chapters.size} favorite chapters",
                                                fontSize = 12.sp,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        Icon(
                                            imageVector = Icons.Default.Favorite,
                                            contentDescription = null,
                                            tint = RoseAdult
                                        )
                                    }

                                    if (fav.chapters.isNotEmpty()) {
                                        Spacer(Modifier.height(8.dp))
                                        fav.chapters.take(4).forEach { ch ->
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clip(RoundedCornerShape(8.dp))
                                                    .clickable { onResumeChapter(fav.comic.id, ch.id, 0) }
                                                    .padding(vertical = 6.dp, horizontal = 8.dp),
                                                horizontalArrangement = Arrangement.SpaceBetween
                                            ) {
                                                Text(
                                                    text = "Ch. ${ch.chapter} — ${ch.title}",
                                                    fontSize = 12.sp,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.weight(1f)
                                                )
                                                Text(
                                                    text = "Read",
                                                    fontSize = 12.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = VioletPrimary
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            3 -> {
                if (searchHistory.isEmpty()) {
                    EmptyLibraryState(
                        icon = Icons.Default.Search,
                        title = "No search history",
                        subtitle = "Your recent searches will be saved here."
                    )
                } else {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.End
                    ) {
                        TextButton(onClick = { confirmClearDialog = "searches" }) {
                            Text("Clear All", color = RoseAdult)
                        }
                    }
                    LazyColumn(
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(searchHistory, key = { it }) { query ->
                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onSearchQuerySelected(query) },
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(10.dp))
                                    Text(query, modifier = Modifier.weight(1f))
                                    IconButton(onClick = { viewModel.removeSearchHistoryItem(query) }) {
                                        Icon(Icons.Default.DeleteOutline, contentDescription = "Remove")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    confirmClearDialog?.let { target ->
        AlertDialog(
            onDismissRequest = { confirmClearDialog = null },
            title = { Text("Confirm Clear") },
            text = {
                Text(
                    if (target == "history") "Remove all reading history entries?"
                    else "Remove all past search queries?"
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    if (target == "history") viewModel.clearHistory() else viewModel.clearSearchHistory()
                    confirmClearDialog = null
                }) {
                    Text("Clear", color = RoseAdult)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmClearDialog = null }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun HistoryItemCard(
    entry: ReadingHistoryEntry,
    onComicClick: () -> Unit,
    onResume: () -> Unit,
    onRemove: () -> Unit
) {
    val formatter = remember { SimpleDateFormat("dd MMM, HH:mm", Locale.getDefault()) }
    val dateLabel = formatter.format(Date(entry.lastReadAtMillis))
    val progress = if (entry.totalChaptersCount > 0) {
        (entry.readChapterIds.size.toFloat() / entry.totalChaptersCount).coerceIn(0f, 1f)
    } else if (entry.totalPages > 0) {
        ((entry.lastPageIndex + 1).toFloat() / entry.totalPages).coerceIn(0f, 1f)
    } else 0f

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onComicClick),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Row(
            modifier = Modifier.padding(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AsyncImage(
                model = entry.comic.coverImageUrl,
                contentDescription = entry.comic.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .width(68.dp)
                    .height(96.dp)
                    .clip(RoundedCornerShape(10.dp))
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = entry.comic.title,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Ch. ${entry.lastChapter?.chapter ?: "?"} • Page ${entry.lastPageIndex + 1}/${maxOf(1, entry.totalPages)}",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "Last read $dateLabel",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(6.dp))
                LinearProgressIndicator(
                    progress = { progress },
                    color = VioletPrimary,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(5.dp)
                        .clip(RoundedCornerShape(4.dp))
                )
                Spacer(Modifier.height(8.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Button(
                        onClick = onResume,
                        colors = ButtonDefaults.buttonColors(containerColor = VioletPrimary),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                        modifier = Modifier.height(32.dp)
                    ) {
                        Icon(Icons.Default.PlayArrow, contentDescription = null, tint = GoldBright, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Resume", fontSize = 12.sp)
                    }
                    IconButton(onClick = onRemove, modifier = Modifier.size(32.dp)) {
                        Icon(Icons.Default.DeleteOutline, contentDescription = "Remove", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyLibraryState(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = VioletPrimary.copy(alpha = 0.7f),
                modifier = Modifier.size(56.dp)
            )
            Spacer(Modifier.height(12.dp))
            Text(title, style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(6.dp))
            Text(
                subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
