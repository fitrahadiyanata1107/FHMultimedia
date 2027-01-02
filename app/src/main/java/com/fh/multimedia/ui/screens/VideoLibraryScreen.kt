package com.fh.multimedia.ui.screens

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.app.DownloadManager
import android.app.PictureInPictureParams
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.util.Rational
import androidx.core.net.toUri
import android.widget.Toast
import android.view.MotionEvent
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import com.fh.multimedia.data.remote.AdBlocker
import android.widget.FrameLayout
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.automirrored.filled.NavigateBefore
import androidx.compose.material.icons.automirrored.filled.NavigateNext
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ClosedCaption
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.NewReleases
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.text.CueGroup
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import com.fh.multimedia.FhMultimediaApp
import okhttp3.OkHttpClient
import okhttp3.Request
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap
import com.fh.multimedia.data.model.VideoEpisode
import com.fh.multimedia.data.model.VideoSeries
import com.fh.multimedia.data.model.VideoSourceType
import com.fh.multimedia.data.model.VideoStreamServer
import com.fh.multimedia.data.model.VideoWatchProgressEntry
import com.fh.multimedia.ui.components.ErrorRetryBox
import com.fh.multimedia.ui.components.LoadingCenter
import com.fh.multimedia.ui.theme.GoldBright
import com.fh.multimedia.ui.theme.VioletPrimary
import com.fh.multimedia.ui.viewmodel.VideoLibraryUiState
import com.fh.multimedia.ui.viewmodel.VideoSpecialFilter
import com.fh.multimedia.ui.viewmodel.VideoViewModel
import kotlinx.coroutines.delay
import java.util.Locale
import kotlin.time.Duration.Companion.milliseconds

@Composable
fun VideoLibraryScreen(
    viewModel: VideoViewModel,
    modifier: Modifier = Modifier
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val bookmarkedKeys = remember(state.watchlist) {
        state.watchlist.map { "${it.series.source}_${it.series.id}" }.toSet()
    }
    val watchedEntries = remember(state.watchHistory) {
        state.watchHistory.associateBy { "${it.series.source}_${it.series.id}" }
    }

    LaunchedEffect(Unit) {
        viewModel.ensureLoaded()
    }

    androidx.compose.runtime.CompositionLocalProvider(LocalWatchedVideoMap provides watchedEntries) {
    Column(modifier = modifier.fillMaxSize()) {
        // Search Bar + Manual Refresh Terbaru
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
                placeholder = { Text("Cari Anime, Drama Asia, Donghua...") },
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
                        Icon(Icons.Default.Refresh, contentDescription = "Refresh Terbaru", modifier = Modifier.size(20.dp))
                    }
                }
            }
        }

        var selectedCategory by remember { mutableStateOf<String?>(null) }
        val chipRowScroll = rememberScrollState()
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(chipRowScroll)
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilterChip(
                selected = selectedCategory == null && state.sourceFilter == null && state.specialFilter == VideoSpecialFilter.ALL,
                onClick = {
                    selectedCategory = null
                    viewModel.setSpecialFilter(VideoSpecialFilter.ALL)
                },
                leadingIcon = { Icon(Icons.Default.Apps, contentDescription = null, modifier = Modifier.size(14.dp)) },
                label = { Text("Semua", fontSize = 12.sp) }
            )
            FilterChip(
                selected = state.specialFilter == VideoSpecialFilter.LATEST,
                onClick = {
                    selectedCategory = null
                    viewModel.setSpecialFilter(VideoSpecialFilter.LATEST)
                },
                leadingIcon = { Icon(Icons.Default.NewReleases, contentDescription = null, modifier = Modifier.size(14.dp)) },
                label = { Text("Terbaru", fontSize = 12.sp) }
            )
            FilterChip(
                selected = state.specialFilter == VideoSpecialFilter.COMPLETED,
                onClick = {
                    selectedCategory = null
                    viewModel.setSpecialFilter(VideoSpecialFilter.COMPLETED)
                },
                leadingIcon = { Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(14.dp)) },
                label = { Text("Tamat", fontSize = 12.sp) }
            )
            FilterChip(
                selected = state.specialFilter == VideoSpecialFilter.WATCHLIST,
                onClick = {
                    selectedCategory = null
                    viewModel.setSpecialFilter(VideoSpecialFilter.WATCHLIST)
                },
                leadingIcon = {
                    Icon(Icons.Default.Bookmark, contentDescription = null, modifier = Modifier.size(14.dp))
                },
                label = { Text("Watchlist (${state.watchlist.size})", fontSize = 12.sp) }
            )
            listOf(
                Triple("ANIME", "Anime", Icons.Default.LiveTv),
                Triple("DONGHUA", "Donghua", Icons.Default.Public),
                Triple("SHORT_DRAMA", "Short Drama", Icons.Default.PlayCircle),
                Triple("DRAMA_ASIA", "Drama Asia", Icons.Default.PlayCircle),
                Triple("MOVIES", "Movies", Icons.Default.Movie)
            ).forEach { (catKey, catLabel, catIcon) ->
                FilterChip(
                    selected = selectedCategory == catKey,
                    onClick = {
                        selectedCategory = if (selectedCategory == catKey) null else catKey
                        viewModel.setSpecialFilter(VideoSpecialFilter.ALL)
                    },
                    leadingIcon = { Icon(catIcon, contentDescription = null, modifier = Modifier.size(14.dp)) },
                    label = { Text(catLabel, fontSize = 12.sp) }
                )
            }
        }

        Spacer(Modifier.height(6.dp))

        if (state.unplayableToast != null) {
            Surface(
                color = MaterialTheme.colorScheme.errorContainer,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = state.unplayableToast!!,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        fontSize = 12.sp,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = { viewModel.clearUnplayableToast() }, modifier = Modifier.size(22.dp)) {
                        Icon(Icons.Default.Close, contentDescription = "Tutup", tint = MaterialTheme.colorScheme.onErrorContainer, modifier = Modifier.size(16.dp))
                    }
                }
            }
        }

        val visibleFilter: (VideoSeries) -> Boolean = { series ->
            val playable = !state.unplayableKeys.contains("${series.source}_${series.id}")
            val catOk = when (selectedCategory) {
                "ANIME" -> series.source in setOf(
                    VideoSourceType.OTAKUDESU, VideoSourceType.SAMEHADAKU, VideoSourceType.ANIMEINDO,
                    VideoSourceType.ANIMASU, VideoSourceType.ANIWAYS, VideoSourceType.ANOBOY,
                    VideoSourceType.KURAMANIME, VideoSourceType.KURONIME, VideoSourceType.OPLOVERZ,
                    VideoSourceType.NIMEGAMI, VideoSourceType.NONTONANIMEID, VideoSourceType.ANIMEKU
                )
                "DONGHUA" -> series.source in setOf(
                    VideoSourceType.DONGHUA, VideoSourceType.DONGHUAWORLD,
                    VideoSourceType.ANICHIN_CO, VideoSourceType.ANIMEXIN
                )
                "SHORT_DRAMA" -> series.source in setOf(
                    VideoSourceType.DRAMABOX, VideoSourceType.WEBDRACIN,
                    VideoSourceType.DRAMASHORT
                )
                "DRAMA_ASIA" -> series.source == VideoSourceType.LAYARASIA
                "MOVIES" -> series.source in setOf(VideoSourceType.MOVIES_HD, VideoSourceType.LK21, VideoSourceType.KLIKXXI)
                else -> true
            }
            playable && catOk
        }

        when {
            state.searchQuery.isNotBlank() -> {
                val filteredSearch = state.searchResults.filter(visibleFilter)
                if (state.isSearching) {
                    LoadingCenter(caption = "Mencari video...")
                } else if (filteredSearch.isEmpty()) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("Tidak ada video ditemukan untuk \"${state.searchQuery}\"")
                            Spacer(Modifier.height(8.dp))
                            Button(onClick = { viewModel.search() }) {
                                Text("Cari Ulang")
                            }
                        }
                    }
                } else {
                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(130.dp),
                        contentPadding = PaddingValues(16.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(filteredSearch, key = { "${it.source}_${it.id}" }) { item ->
                            val isSaved = bookmarkedKeys.contains("${item.source}_${item.id}")
                            VideoSeriesCard(
                                item = item,
                                isBookmarked = isSaved,
                                onToggleBookmark = { viewModel.toggleWatchlist(item) },
                                onClick = { viewModel.openSeries(item) }
                            )
                        }
                    }
                }
            }
            state.specialFilter == VideoSpecialFilter.WATCHLIST -> {
                if (state.watchlist.isEmpty() && state.watchHistory.isEmpty()) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(
                            "Watchlist & riwayat tontonan masih kosong.\nKetuk ikon Bookmark pada video untuk menyimpan.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        if (state.watchHistory.isNotEmpty()) {
                            item {
                                VideoContinueWatchingCarousel(
                                    entries = state.watchHistory,
                                    onResumeClick = { entry -> viewModel.openSeries(entry.series, autoResumeEntry = entry) },
                                    onRemoveClick = { entry -> viewModel.removeHistoryItem(entry.series.id) }
                                )
                            }
                        }
                        if (state.watchlist.isNotEmpty()) {
                            item {
                                VideoSectionCarousel(
                                    title = "Daftar Watchlist (${state.watchlist.size})",
                                    subtitle = "Video tersimpan untuk ditonton nanti",
                                    items = state.watchlist.map { it.series },
                                    bookmarkedKeys = bookmarkedKeys,
                                    onToggleBookmark = { viewModel.toggleWatchlist(it) },
                                    onItemClick = { viewModel.openSeries(it) }
                                )
                            }
                        }
                    }
                }
            }
            state.isLoading -> LoadingCenter(caption = "Memuat Video Library...")
            state.error != null -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    ErrorRetryBox(message = state.error ?: "Error", onRetry = { viewModel.loadHome(forceSpinner = true) })
                }
            }
            state.specialFilter == VideoSpecialFilter.LATEST || state.specialFilter == VideoSpecialFilter.COMPLETED -> {
                val gridItems = (if (state.specialFilter == VideoSpecialFilter.COMPLETED) {
                    state.completedVideos
                } else {
                    state.latestUploads
                }).filter(visibleFilter)
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(130.dp),
                    contentPadding = PaddingValues(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(gridItems, key = { "${it.source}_${it.id}" }) { item ->
                        VideoSeriesCard(
                            item = item,
                            isBookmarked = bookmarkedKeys.contains("${item.source}_${item.id}"),
                            onToggleBookmark = { viewModel.toggleWatchlist(item) },
                            onClick = { viewModel.openSeries(item) }
                        )
                    }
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
                        val videoScheduleItems = remember(state.latestUploads, state.popularAnime) {
                            (state.latestUploads + state.popularAnime)
                                .distinctBy { "${it.source}_${it.id}" }
                                .map { s ->
                                    com.fh.multimedia.ui.components.ScheduleCardItem(
                                        id = "${s.source}_${s.id}",
                                        title = s.title,
                                        badge = s.episodeBadge.ifBlank { s.status },
                                        subtitle = s.source.label,
                                        posterUrl = s.posterUrl,
                                        onClick = { viewModel.openSeries(s) }
                                    )
                                }
                        }
                        com.fh.multimedia.ui.components.WeeklyScheduleBar(
                            title = "Jadwal Update Video",
                            items = videoScheduleItems
                        )
                    }
                    // 1. Lanjut Nonton (Riwayat Progress) — difilter sesuai chip kategori yang dipilih
                    val visibleHistory = state.watchHistory.filter { visibleFilter(it.series) }
                    if (visibleHistory.isNotEmpty()) {
                        item {
                            VideoContinueWatchingCarousel(
                                entries = visibleHistory,
                                onResumeClick = { entry -> viewModel.openSeries(entry.series, autoResumeEntry = entry) },
                                onRemoveClick = { entry -> viewModel.removeHistoryItem(entry.series.id) }
                            )
                        }
                        // 1b. Rekomendasi sesuai video terakhir yang ditonton pengguna
                        val lastWatched = visibleHistory.first().series
                        val watchedIds = visibleHistory.map { "${it.series.source}_${it.series.id}" }.toSet()
                        val recPool = (state.latestUploads + state.popularAnime + state.completedVideos +
                            state.dramaBoxList + state.webDracinList + state.dramaShortList + state.anichinCoList)
                            .distinctBy { "${it.source}_${it.id}" }
                            .filter(visibleFilter)
                            .filter { "${it.source}_${it.id}" !in watchedIds }
                            .sortedByDescending { candidate ->
                                var score = 0
                                if (candidate.source == lastWatched.source) score += 10
                                val words = lastWatched.title.lowercase().split(Regex("\\W+")).filter { it.length >= 4 }
                                score += words.count { candidate.title.lowercase().contains(it) } * 3
                                score
                            }
                            .take(15)
                        if (recPool.isNotEmpty()) {
                            item {
                                VideoSectionCarousel(
                                    title = "Rekomendasi Untuk Anda",
                                    subtitle = "Berdasarkan tontonan terakhir: ${lastWatched.title}",
                                    items = recPool,
                                    bookmarkedKeys = bookmarkedKeys,
                                    onToggleBookmark = { viewModel.toggleWatchlist(it) },
                                    onItemClick = { viewModel.openSeries(it) }
                                )
                            }
                        }
                    }
                    // 2. Watchlist Tersimpan
                    if (filter == null && state.watchlist.isNotEmpty()) {
                        item {
                            VideoSectionCarousel(
                                title = "Watchlist Tersimpan",
                                subtitle = "${state.watchlist.size} video disimpan",
                                items = state.watchlist.map { it.series },
                                bookmarkedKeys = bookmarkedKeys,
                                onToggleBookmark = { viewModel.toggleWatchlist(it) },
                                onItemClick = { viewModel.openSeries(it) }
                            )
                        }
                    }
                    // 3. Video Terbaru (Baru Diupload - Paling Atas)
                    val latestPool = if (filter == null) state.latestUploads else state.latestUploads.filter { it.source == filter }
                    if (latestPool.isNotEmpty()) {
                        item {
                            VideoSectionCarousel(
                                title = "Video Terbaru (Baru Diupload)",
                                subtitle = if (state.isRefreshing) "Memperbarui rilis terbaru..." else "Update upload terbaru lintas sumber",
                                items = latestPool,
                                bookmarkedKeys = bookmarkedKeys,
                                onToggleBookmark = { viewModel.toggleWatchlist(it) },
                                onItemClick = { viewModel.openSeries(it) }
                            )
                        }
                    }
                    // 4. Complete / Tamat Series
                    val completedPool = if (filter == null) state.completedVideos else state.completedVideos.filter { it.source == filter }
                    if (completedPool.isNotEmpty()) {
                        item {
                            VideoSectionCarousel(
                                title = "Complete / Tamat",
                                subtitle = "Serial & movie dengan episode sudah lengkap",
                                items = completedPool,
                                bookmarkedKeys = bookmarkedKeys,
                                onToggleBookmark = { viewModel.toggleWatchlist(it) },
                                onItemClick = { viewModel.openSeries(it) }
                            )
                        }
                    }
                    // 5. Movies & Series HD Per Category (NetPrime + NoFlix + App-Release)
                    val visibleMoviesTrending = state.moviesTrending.filter(visibleFilter)
                    val visibleMoviesIndo = state.moviesIndonesia.filter(visibleFilter)
                    val visibleMoviesNow = state.moviesNowPlaying.filter(visibleFilter)
                    val visibleMoviesTop = state.moviesTopRated.filter(visibleFilter)
                    val visibleMoviesAction = state.moviesAction.filter(visibleFilter)
                    val visibleMoviesSciFi = state.moviesSciFi.filter(visibleFilter)
                    val visibleMoviesHorror = state.moviesHorror.filter(visibleFilter)
                    val visibleMoviesComedy = state.moviesComedy.filter(visibleFilter)
                    val visibleMoviesUpcoming = state.moviesUpcoming.filter(visibleFilter)
                    val visibleMoviesHd = state.moviesHdList.filter(visibleFilter)
                    val movieCategories = listOf(
                        Triple("Trending Movies & TV (NetPrime)", "Film & serial paling ramai hari ini", visibleMoviesTrending),
                        Triple("Film & Serial Indonesia (NetPrime)", "Karya sinema & serial populer Indonesia", visibleMoviesIndo),
                        Triple("Sedang Tayang Bioskop (NetPrime)", "Rilis bioskop terbaru", visibleMoviesNow),
                        Triple("Top Rated Movies & Series (NoFlix)", "Rating tertinggi pilihan penonton", visibleMoviesTop),
                        Triple("Action & Adventure (NoFlix)", "Laga, petualangan & aksi cepat", visibleMoviesAction),
                        Triple("Sci-Fi & Fantasy (NoFlix)", "Fiksi ilmiah, fantasi & dunia paralel", visibleMoviesSciFi),
                        Triple("Horror & Thriller (NoFlix)", "Horor, misteri & ketegangan", visibleMoviesHorror),
                        Triple("Comedy, Family & Animasi (NoFlix)", "Komedi, keluarga & film animasi", visibleMoviesComedy),
                        Triple("Segera Tayang / Upcoming (NetPrime)", "Judul terbaru akan segera rilis", visibleMoviesUpcoming),
                        Triple("Movies & Series HD (Multi-Sub)", "Film Box Office & Serial TV terbaru", visibleMoviesHd)
                    ).filter { it.third.isNotEmpty() }

                    if (filter == null || filter == VideoSourceType.MOVIES_HD) {
                        val toShow = if (filter == VideoSourceType.MOVIES_HD) movieCategories else movieCategories.take(5)
                        toShow.forEach { (cTitle, cSub, cList) ->
                            item {
                                VideoSectionCarousel(
                                    title = cTitle,
                                    subtitle = cSub,
                                    items = cList,
                                    bookmarkedKeys = bookmarkedKeys,
                                    onToggleBookmark = { viewModel.toggleWatchlist(it) },
                                    onItemClick = { viewModel.openSeries(it) }
                                )
                            }
                        }
                    }

                    // 5a. Aniways Per-Category Anime Catalog (hazavi/aniways: AniList + AnimeX + FlixCloud)
                    val visibleAwAiring = state.aniwaysAiringToday.filter(visibleFilter)
                    val visibleAwTrending = state.aniwaysTrending.filter(visibleFilter)
                    val visibleAwTop = state.aniwaysTopRanked.filter(visibleFilter)
                    val visibleAwSeasonal = state.aniwaysSeasonal.filter(visibleFilter)
                    val aniwaysCategories = listOf(
                        Triple("Aniways: Airing Hari Ini", "Jadwal rilis anime hari ini (Sub/Dub)", visibleAwAiring),
                        Triple("Aniways: Trending Anime", "Anime global paling populer saat ini", visibleAwTrending),
                        Triple("Aniways: Top Ranked Anime", "Skor tertinggi sepanjang masa", visibleAwTop),
                        Triple("Aniways: Musim Ini (Seasonal)", "Serial anime ongoing musim aktif", visibleAwSeasonal)
                    ).filter { it.third.isNotEmpty() }

                    if (filter == null || filter == VideoSourceType.ANIWAYS) {
                        val toShowAw = if (filter == VideoSourceType.ANIWAYS) aniwaysCategories else aniwaysCategories.take(2)
                        toShowAw.forEach { (cTitle, cSub, cList) ->
                            item {
                                VideoSectionCarousel(
                                    title = cTitle,
                                    subtitle = cSub,
                                    items = cList,
                                    bookmarkedKeys = bookmarkedKeys,
                                    onToggleBookmark = { viewModel.toggleWatchlist(it) },
                                    onItemClick = { viewModel.openSeries(it) }
                                )
                            }
                        }
                    }
                    // 5b. Drama Asia (Drakor & Drachin - LayarAsia)
                    val visibleDramaAsia = state.dramaAsia.filter(visibleFilter)
                    if ((filter == null || filter == VideoSourceType.LAYARASIA) && visibleDramaAsia.isNotEmpty()) {
                        item {
                            VideoSectionCarousel(
                                title = "Drama Asia (Drakor & Drachin)",
                                subtitle = "LayarAsia Sub Indonesia",
                                items = visibleDramaAsia,
                                bookmarkedKeys = bookmarkedKeys,
                                onToggleBookmark = { viewModel.toggleWatchlist(it) },
                                onItemClick = { viewModel.openSeries(it) }
                            )
                        }
                    }
                    // 5b. WebDracin Multi-Platform Short Drama Sub Indo
                    val visibleWebDracin = state.webDracinList.filter(visibleFilter)
                    if ((filter == null || filter == VideoSourceType.WEBDRACIN) && visibleWebDracin.isNotEmpty()) {
                        item {
                            VideoSectionCarousel(
                                title = "WebDracin Multi-Platform ID",
                                subtitle = "DramaBox, Melolo & FreeReels MP4 Sub Indo",
                                items = visibleWebDracin,
                                bookmarkedKeys = bookmarkedKeys,
                                onToggleBookmark = { viewModel.toggleWatchlist(it) },
                                onItemClick = { viewModel.openSeries(it) }
                            )
                        }
                    }
                    // 5b2. DramaShort ID (MOMO Net Short)
                    val visibleDramaShort = state.dramaShortList.filter(visibleFilter)
                    if ((filter == null || filter == VideoSourceType.DRAMASHORT) && visibleDramaShort.isNotEmpty()) {
                        item {
                            VideoSectionCarousel(
                                title = "DramaShort ID",
                                subtitle = "Short drama gratis Sub Indo (1080p/720p HLS)",
                                items = visibleDramaShort,
                                bookmarkedKeys = bookmarkedKeys,
                                onToggleBookmark = { viewModel.toggleWatchlist(it) },
                                onItemClick = { viewModel.openSeries(it) }
                            )
                        }
                    }
                    // 5b3. 5 Indonesian Anime Sources (AnoBoy, Kuramanime, Kuronime, Oploverz, Nimegami)
                    listOf(
                        Triple(VideoSourceType.ANOBOY, "AnoBoy ID", state.anoboyList),
                        Triple(VideoSourceType.KURAMANIME, "Kuramanime ID", state.kuramanimeList),
                        Triple(VideoSourceType.KURONIME, "Kuronime ID", state.kuronimeList),
                        Triple(VideoSourceType.OPLOVERZ, "Oploverz ID", state.oploverzList),
                        Triple(VideoSourceType.NIMEGAMI, "Nimegami ID", state.nimegamiList),
                        Triple(VideoSourceType.NONTONANIMEID, "NontonAnimeID", state.nontonAnimeIdList),
                        Triple(VideoSourceType.ANIMEKU, "AnimeKu ID", state.animekuList),
                        Triple(VideoSourceType.LK21, "LK21 Movies ID", state.lk21List),
                        Triple(VideoSourceType.KLIKXXI, "KLIKXXI Movies ID", state.klikxxiList),
                        Triple(VideoSourceType.NONTONDRAMA, "NontonDrama Series ID", state.nontonDramaList),
                        Triple(VideoSourceType.DRAKORID, "DrakorID Asia", state.drakorIdList),
                        Triple(VideoSourceType.CUTAD, "CUTAD Short Drama", state.cutadList),
                        Triple(VideoSourceType.DCPLAY, "NontonDramaChina (DCPlay)", state.dcplayList)
                    ).forEach { (srcType, srcTitle, srcItems) ->
                        val visibleItems = srcItems.filter(visibleFilter)
                        if ((filter == null || filter == srcType) && visibleItems.isNotEmpty()) {
                            item(key = "sec_${srcType.name}") {
                                VideoSectionCarousel(
                                    title = srcTitle,
                                    subtitle = if (srcType == VideoSourceType.LK21 || srcType == VideoSourceType.KLIKXXI) {
                                        "Film & Series Sub Indo terbaru dari $srcTitle"
                                    } else {
                                        "Anime Sub Indo terbaru dari $srcTitle"
                                    },
                                    items = visibleItems,
                                    bookmarkedKeys = bookmarkedKeys,
                                    onToggleBookmark = { viewModel.toggleWatchlist(it) },
                                    onItemClick = { viewModel.openSeries(it) }
                                )
                            }
                        }
                    }
                    // 5d. Anichin Donghua (anichin.com.co)
                    val visibleAnichinCo = state.anichinCoList.filter(visibleFilter)
                    if ((filter == null || filter == VideoSourceType.ANICHIN_CO) && visibleAnichinCo.isNotEmpty()) {
                        item {
                            VideoSectionCarousel(
                                title = "Anichin Donghua Sub Indo",
                                subtitle = "Serial & update episode Donghua terbaru",
                                items = visibleAnichinCo,
                                bookmarkedKeys = bookmarkedKeys,
                                onToggleBookmark = { viewModel.toggleWatchlist(it) },
                                onItemClick = { viewModel.openSeries(it) }
                            )
                        }
                    }
                    // 5d2. AnimeXin Donghua (animexin.dev)
                    val visibleAnimeXin = state.animeXinList.filter(visibleFilter)
                    if ((filter == null || filter == VideoSourceType.ANIMEXIN) && visibleAnimeXin.isNotEmpty()) {
                        item {
                            VideoSectionCarousel(
                                title = "AnimeXin Donghua (Sub ID/EN)",
                                subtitle = "17+ mirror server (Dailymotion, Odysee, OK.ru)",
                                items = visibleAnimeXin,
                                bookmarkedKeys = bookmarkedKeys,
                                onToggleBookmark = { viewModel.toggleWatchlist(it) },
                                onItemClick = { viewModel.openSeries(it) }
                            )
                        }
                    }
                    // 5e. DramaBox Short Drama Sub Indo
                    val visibleDramaBox = state.dramaBoxList.filter(visibleFilter)
                    if ((filter == null || filter == VideoSourceType.DRAMABOX) && visibleDramaBox.isNotEmpty()) {
                        item {
                            VideoSectionCarousel(
                                title = "DramaBox Short Drama Sub Indo",
                                subtitle = "Drama pendek viral MP4 langsung putar",
                                items = visibleDramaBox,
                                bookmarkedKeys = bookmarkedKeys,
                                onToggleBookmark = { viewModel.toggleWatchlist(it) },
                                onItemClick = { viewModel.openSeries(it) }
                            )
                        }
                    }
                    if ((filter == null || filter == VideoSourceType.ANIMEINDO) && state.animeIndo.isNotEmpty()) {
                        item {
                            VideoSectionCarousel(
                                title = "AnimeIndo Update Terbaru",
                                subtitle = "Streaming cepat & direct MP4/HLS",
                                items = state.animeIndo,
                                bookmarkedKeys = bookmarkedKeys,
                                onToggleBookmark = { viewModel.toggleWatchlist(it) },
                                onItemClick = { viewModel.openSeries(it) }
                            )
                        }
                    }
                    if ((filter == null || filter == VideoSourceType.ANIMASU) && state.animasuMovies.isNotEmpty()) {
                        item {
                            VideoSectionCarousel(
                                title = "Animasu Series & Movie",
                                subtitle = "Katalog Anime & OVA Sub Indo",
                                items = state.animasuMovies,
                                bookmarkedKeys = bookmarkedKeys,
                                onToggleBookmark = { viewModel.toggleWatchlist(it) },
                                onItemClick = { viewModel.openSeries(it) }
                            )
                        }
                    }
                    if ((filter == null || filter == VideoSourceType.OTAKUDESU) && state.ongoingAnime.isNotEmpty()) {
                        item {
                            VideoSectionCarousel(
                                title = "Anime Ongoing Sub Indo",
                                subtitle = "Otakudesu rilis mingguan terbaru",
                                items = state.ongoingAnime,
                                bookmarkedKeys = bookmarkedKeys,
                                onToggleBookmark = { viewModel.toggleWatchlist(it) },
                                onItemClick = { viewModel.openSeries(it) }
                            )
                        }
                    }
                    if ((filter == null || filter == VideoSourceType.SAMEHADAKU) && state.popularAnime.isNotEmpty()) {
                        item {
                            VideoSectionCarousel(
                                title = "Populer & Trending Sub Indo",
                                subtitle = "Serial anime paling banyak ditonton",
                                items = state.popularAnime,
                                bookmarkedKeys = bookmarkedKeys,
                                onToggleBookmark = { viewModel.toggleWatchlist(it) },
                                onItemClick = { viewModel.openSeries(it) }
                            )
                        }
                    }
                    if ((filter == null || filter == VideoSourceType.SAMEHADAKU) && state.samehadakuAnime.isNotEmpty()) {
                        item {
                            VideoSectionCarousel(
                                title = "Samehadaku Update Harian",
                                subtitle = "Episode terbaru Subtitle Indonesia",
                                items = state.samehadakuAnime,
                                bookmarkedKeys = bookmarkedKeys,
                                onToggleBookmark = { viewModel.toggleWatchlist(it) },
                                onItemClick = { viewModel.openSeries(it) }
                            )
                        }
                    }
                    if ((filter == null || filter == VideoSourceType.SAMEHADAKU) && state.movieAnime.isNotEmpty()) {
                        item {
                            VideoSectionCarousel(
                                title = "Movie & OVA Sub Indo",
                                subtitle = "Film layar lebar & spesial",
                                items = state.movieAnime,
                                bookmarkedKeys = bookmarkedKeys,
                                onToggleBookmark = { viewModel.toggleWatchlist(it) },
                                onItemClick = { viewModel.openSeries(it) }
                            )
                        }
                    }
                    if ((filter == null || filter == VideoSourceType.DONGHUAWORLD) && state.donghuaWorld.isNotEmpty()) {
                        item {
                            VideoSectionCarousel(
                                title = "Donghua World Multi-Sub",
                                subtitle = "Donghua global Sub Multi Bahasa",
                                items = state.donghuaWorld,
                                bookmarkedKeys = bookmarkedKeys,
                                onToggleBookmark = { viewModel.toggleWatchlist(it) },
                                onItemClick = { viewModel.openSeries(it) }
                            )
                        }
                    }
                    if ((filter == null || filter == VideoSourceType.DONGHUA) && state.donghuaOngoing.isNotEmpty()) {
                        item {
                            VideoSectionCarousel(
                                title = "Donghua 3D Series",
                                subtitle = "Serial Donghua lengkap Sub Indo",
                                items = state.donghuaOngoing,
                                bookmarkedKeys = bookmarkedKeys,
                                onToggleBookmark = { viewModel.toggleWatchlist(it) },
                                onItemClick = { viewModel.openSeries(it) }
                            )
                        }
                    }
                    if ((filter == null || filter == VideoSourceType.DONGHUA) && state.donghuaList.isNotEmpty()) {
                        item {
                            VideoSectionCarousel(
                                title = "Donghua Rilis Terbaru",
                                subtitle = "Episode Donghua terbaru hari ini",
                                items = state.donghuaList.filter(visibleFilter),
                                bookmarkedKeys = bookmarkedKeys,
                                onToggleBookmark = { viewModel.toggleWatchlist(it) },
                                onItemClick = { viewModel.openSeries(it) }
                            )
                        }
                    }
                    // Bagian Paling Bawah: Direktori Semua Video Berdasarkan Kategori
                    if (filter == null) {
                        val categories = listOf(
                            "Trending Movies & TV (NetPrime)" to visibleMoviesTrending,
                            "Film & Serial Indonesia (NetPrime)" to visibleMoviesIndo,
                            "Sedang Tayang Bioskop (NetPrime)" to visibleMoviesNow,
                            "Top Rated Movies & TV (NoFlix)" to visibleMoviesTop,
                            "Action & Adventure (NoFlix)" to visibleMoviesAction,
                            "Sci-Fi & Fantasy (NoFlix)" to visibleMoviesSciFi,
                            "Horror & Thriller (NoFlix)" to visibleMoviesHorror,
                            "Comedy & Animasi (NoFlix)" to visibleMoviesComedy,
                            "Segera Tayang / Upcoming (NetPrime)" to visibleMoviesUpcoming,
                            "Aniways: Airing Hari Ini" to visibleAwAiring,
                            "Aniways: Trending Anime" to visibleAwTrending,
                            "Aniways: Top Ranked Anime" to visibleAwTop,
                            "Aniways: Musim Ini" to visibleAwSeasonal,
                            "Drama Korea & Asia (LayarAsia)" to visibleDramaAsia,
                            "WebDracin Short Drama ID" to visibleWebDracin,
        "DramaShort ID" to visibleDramaShort,
                            "Drama Pendek (DramaBox ID)" to visibleDramaBox,
                            "Anichin Donghua Sub Indo" to visibleAnichinCo,
                            "Complete / Tamat Series" to state.completedVideos.filter(visibleFilter),
                            "AnimeIndo Sub Indo" to state.animeIndo.filter(visibleFilter),
                            "Anime Ongoing (Otakudesu)" to state.ongoingAnime.filter(visibleFilter),
                            "Populer & Trending (Samehadaku)" to state.popularAnime.filter(visibleFilter),
                            "Animasu Series & Movie" to state.animasuMovies.filter(visibleFilter),
                            "Donghua World Multi-Sub" to state.donghuaWorld.filter(visibleFilter),
                            "Donghua 3D (Anichin)" to (state.donghuaOngoing + state.donghuaList).distinctBy { it.id }.filter(visibleFilter)
                        ).filter { it.second.isNotEmpty() }

                        if (categories.isNotEmpty()) {
                            item {
                                VideoCategoryDirectorySection(
                                    categories = categories,
                                    bookmarkedKeys = bookmarkedKeys,
                                    onToggleBookmark = { viewModel.toggleWatchlist(it) },
                                    onItemClick = { viewModel.openSeries(it) }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (state.selectedSeries != null) {
        val sel = state.selectedSeries!!
        val isSaved = bookmarkedKeys.contains("${sel.source}_${sel.id}")
        val histEntry = state.watchHistory.firstOrNull { it.series.id == sel.id && it.series.source == sel.source }
        VideoSeriesDetailDialog(
            state = state,
            isBookmarked = isSaved,
            historyEntry = histEntry,
            onToggleBookmark = { viewModel.toggleWatchlist(sel) },
            onDismiss = { viewModel.closeSeries() },
            onRetry = { state.selectedSeries?.let { viewModel.openSeries(it) } },
            onSelectRelated = { rel -> viewModel.openSeries(rel) },
            onEpisodeClick = { ep -> viewModel.playEpisode(ep) }
        )
    }

    if (state.activeEpisode != null) {
        val sel = state.selectedSeries
        val isSaved = sel != null && bookmarkedKeys.contains("${sel.source}_${sel.id}")
        VideoPlayerDialog(
            state = state,
            isBookmarked = isSaved,
            onToggleBookmark = { sel?.let { viewModel.toggleWatchlist(it) } },
            onDismiss = { viewModel.closePlayer() },
            onSelectServer = { viewModel.selectServer(it) },
            onSelectEpisode = { viewModel.playEpisode(it) },
            onToggleEmbedMode = { viewModel.toggleEmbedFallback() },
            onPrevEp = { viewModel.playAdjacentEpisode(-1) },
            onNextEp = { viewModel.playAdjacentEpisode(1) },
            onToggleCc = { viewModel.setCcEnabled(!state.ccEnabled) },
            onToggleAiTranslate = { viewModel.toggleAiAutoTranslate() },
            onSelectAiSpeechLang = { viewModel.setAiSpeechSourceLang(it) },
            onSelectCcLang = { viewModel.setCcTargetLang(it) },
            onSelectSubTrack = { viewModel.selectSubtitleTrack(it) },
            onEmbeddedCueChanged = { viewModel.onEmbeddedCueTextChanged(it) },
            onSaveProgress = { pos, dur, force -> viewModel.saveWatchProgress(pos, dur, force) },
            onAutoNextServer = { viewModel.switchToNextWorkingServer() },
            onHideUnplayable = { sel?.let { viewModel.markSeriesUnplayableAndClose(it) } }
        )
    }
    }
}

@Composable
private fun VideoContinueWatchingCarousel(
    entries: List<VideoWatchProgressEntry>,
    onResumeClick: (VideoWatchProgressEntry) -> Unit,
    onRemoveClick: (VideoWatchProgressEntry) -> Unit
) {
    Column {
        Column(modifier = Modifier.padding(horizontal = 16.dp)) {
            Text("Lanjut Nonton (Riwayat Video)", fontWeight = FontWeight.Bold, fontSize = 18.sp)
            Text("Otomatis menyimpan progres & episode terakhir", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.height(10.dp))
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            items(entries, key = { "hist_${it.series.source}_${it.series.id}" }) { entry ->
                val frac = if (entry.durationMs > 0L) {
                    (entry.lastPositionMs.toFloat() / entry.durationMs.toFloat()).coerceIn(0f, 1f)
                } else 0.15f
                Card(
                    modifier = Modifier
                        .width(190.dp)
                        .clickable { onResumeClick(entry) },
                    shape = RoundedCornerShape(14.dp),
                    elevation = CardDefaults.cardElevation(defaultElevation = 3.dp)
                ) {
                    Column {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(16f / 9f)
                        ) {
                            AsyncImage(
                                model = entry.series.posterUrl,
                                contentDescription = entry.series.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(Color.Black.copy(alpha = 0.35f))
                            )
                            IconButton(
                                onClick = { onRemoveClick(entry) },
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .size(28.dp)
                            ) {
                                Icon(Icons.Default.Close, contentDescription = "Hapus", tint = Color.White, modifier = Modifier.size(16.dp))
                            }
                            Icon(
                                imageVector = Icons.Default.PlayCircle,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier
                                    .align(Alignment.Center)
                                    .size(38.dp)
                            )
                            Surface(
                                color = Color.Black.copy(alpha = 0.78f),
                                shape = RoundedCornerShape(6.dp),
                                modifier = Modifier
                                    .align(Alignment.BottomStart)
                                    .padding(6.dp)
                            ) {
                                Text(
                                    text = if (entry.lastPositionMs > 0L) {
                                        "Resume ${formatDurationMs(entry.lastPositionMs)}"
                                    } else {
                                        "Lanjut Putar"
                                    },
                                    color = GoldBright,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                        LinearProgressIndicator(
                            progress = { frac },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(3.dp),
                            color = VioletPrimary
                        )
                        Column(modifier = Modifier.padding(8.dp)) {
                            Text(
                                text = entry.series.title,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${entry.lastEpisode.title} • ${entry.watchedEpisodeIds.size} ep ditonton",
                                fontSize = 10.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun VideoSectionCarousel(
    title: String,
    subtitle: String,
    items: List<VideoSeries>,
    bookmarkedKeys: Set<String>,
    onToggleBookmark: (VideoSeries) -> Unit,
    onItemClick: (VideoSeries) -> Unit
) {
    val headerIcon = when {
        title.contains("Watchlist", ignoreCase = true) -> Icons.Default.Bookmark
        title.contains("Complete", ignoreCase = true) || title.contains("Tamat", ignoreCase = true) -> Icons.Default.CheckCircle
        title.contains("Terbaru", ignoreCase = true) -> Icons.Default.NewReleases
        title.contains("Aniways", ignoreCase = true) || title.contains("Anime", ignoreCase = true) -> Icons.Default.LiveTv
        else -> Icons.Default.Movie
    }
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
                    .background(GoldBright.copy(alpha = 0.16f))
                    .border(0.8.dp, GoldBright.copy(alpha = 0.45f), RoundedCornerShape(9.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(headerIcon, contentDescription = "Lihat semua $title", tint = GoldBright, modifier = Modifier.size(18.dp))
            }
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(title, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                Text(subtitle, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text(
                text = "Semua (${items.size})",
                fontSize = 11.sp,
                color = GoldBright,
                fontWeight = FontWeight.SemiBold
            )
        }
        Spacer(Modifier.height(10.dp))
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            items(items, key = { "${it.source}_${it.id}" }) { item ->
                Box(modifier = Modifier.width(136.dp)) {
                    VideoSeriesCard(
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
        val tagFilters = listOf(
            "Semua", "Action", "Adventure", "Horror", "Thriller", "Kriminal", "Misteri",
            "Komedi", "Romantis", "Sci-Fi", "Anime", "Donghua", "Drakor",
            "CEO", "Lahir Kembali", "Identitas", "Kultivasi", "Dewa", "Dokter", "Rahasia",
            "Cina", "India", "Jepang", "Korea", "Thailand", "Bluray", "2025", "2026", "Terpopuler"
        )
        var selectedTag by remember { mutableStateOf("Semua") }
        val dialogCtx = LocalContext.current
        val primarySource = remember(items) {
            items.map { it.source }.distinct().singleOrNull()
        }
        val liveGenreClient = remember(dialogCtx) {
            (dialogCtx.applicationContext as? FhMultimediaApp)?.okHttpClient
                ?.let { com.fh.multimedia.data.remote.IndonesianAnimeExtraSources(it) }
        }
        var liveGenreItems by remember(selectedTag, primarySource) { mutableStateOf<List<VideoSeries>>(emptyList()) }
        var isLoadingGenre by remember(selectedTag, primarySource) { mutableStateOf(false) }

        LaunchedEffect(selectedTag, primarySource) {
            val src = primarySource ?: return@LaunchedEffect
            val fetcher = liveGenreClient ?: return@LaunchedEffect
            if (selectedTag == "Semua" || selectedTag == "Terpopuler" || selectedTag == "2025" || selectedTag == "2026" || selectedTag == "Bluray") {
                liveGenreItems = emptyList()
                isLoadingGenre = false
                return@LaunchedEffect
            }
            if (src in setOf(
                    VideoSourceType.LK21, VideoSourceType.KLIKXXI, VideoSourceType.ANIMEKU,
                    VideoSourceType.NONTONANIMEID, VideoSourceType.ANOBOY, VideoSourceType.KURAMANIME,
                    VideoSourceType.KURONIME, VideoSourceType.OPLOVERZ, VideoSourceType.NIMEGAMI,
                    VideoSourceType.NONTONDRAMA, VideoSourceType.DRAKORID,
                    VideoSourceType.CUTAD, VideoSourceType.DCPLAY
                )
            ) {
                isLoadingGenre = true
                liveGenreItems = runCatching { fetcher.fetchGenre(src, selectedTag, maxPages = 3) }.getOrDefault(emptyList())
                isLoadingGenre = false
            }
        }

        val filteredItems = remember(items, selectedTag, liveGenreItems) {
            when (selectedTag) {
                "Semua" -> items
                "Terpopuler" -> items.sortedByDescending { it.score.toDoubleOrNull() ?: 0.0 }
                else -> {
                    val needle = selectedTag.lowercase()
                    val aliases = when (needle) {
                        "komedi" -> listOf("komedi", "comedy")
                        "horror" -> listOf("horror", "horor")
                        "cina" -> listOf("cina", "china", "chinese", "donghua")
                        "jepang" -> listOf("jepang", "japan", "japanese", "anime")
                        "korea" -> listOf("korea", "korean", "drakor", "kdrama")
                        "romance", "romantis" -> listOf("romance", "romantis", "love", "cinta")
                        "sci-fi" -> listOf("sci-fi", "scifi", "science fiction")
                        else -> listOf(needle)
                    }
                    val localMatches = items.filter { item ->
                        val hay = "${item.title} ${item.status} ${item.episodeBadge} ${item.id}".lowercase()
                        aliases.any { hay.contains(it) }
                    }
                    (liveGenreItems + localMatches).distinctBy { "${it.source}_${it.id}" }
                }
            }
        }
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
                            Text("${filteredItems.size} judul • $subtitle", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 16.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        tagFilters.forEach { tag ->
                            FilterChip(
                                selected = selectedTag == tag,
                                onClick = { selectedTag = tag },
                                label = { Text(tag, fontSize = 11.sp) }
                            )
                        }
                    }
                    val pageSize = 30
                    val totalPages = ((filteredItems.size + pageSize - 1) / pageSize).coerceAtLeast(1)
                    var currentPage by remember(selectedTag, filteredItems.size) { mutableIntStateOf(1) }
                    val safePage = currentPage.coerceIn(1, totalPages)
                    val pagedItems = remember(filteredItems, safePage) {
                        val start = (safePage - 1) * pageSize
                        filteredItems.subList(start.coerceAtMost(filteredItems.size), (start + pageSize).coerceAtMost(filteredItems.size))
                    }
                    val gridState = rememberLazyGridState()
                    LaunchedEffect(safePage, selectedTag) {
                        gridState.scrollToItem(0)
                    }
                    LazyVerticalGrid(
                        state = gridState,
                        columns = GridCells.Adaptive(120.dp),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        items(pagedItems, key = { "all_${it.source}_${it.id}" }) { item ->
                            VideoSeriesCard(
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
                    if (totalPages > 1) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedButton(
                                onClick = { currentPage = (safePage - 1).coerceAtLeast(1) },
                                enabled = safePage > 1
                            ) {
                                Text("Sebelumnya", fontSize = 12.sp)
                            }
                            Text(
                                text = "Hal $safePage / $totalPages (${filteredItems.size})",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            OutlinedButton(
                                onClick = { currentPage = (safePage + 1).coerceAtMost(totalPages) },
                                enabled = safePage < totalPages
                            ) {
                                Text("Berikutnya", fontSize = 12.sp)
                            }
                        }
                    }
                }
            }
        }
    }
}

private val LocalWatchedVideoMap = androidx.compose.runtime.compositionLocalOf<Map<String, VideoWatchProgressEntry>> { emptyMap() }

@Composable
private fun VideoSeriesCard(
    item: VideoSeries,
    isBookmarked: Boolean = false,
    onToggleBookmark: (() -> Unit)? = null,
    onClick: () -> Unit
) {
    val watchEntry = LocalWatchedVideoMap.current["${item.source}_${item.id}"]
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
            ) {
                val context = LocalContext.current
                val posterRequest = remember(item.posterUrl, context) {
                    val referer = runCatching {
                        val u = android.net.Uri.parse(item.posterUrl)
                        if (!u.scheme.isNullOrBlank() && !u.host.isNullOrBlank()) "${u.scheme}://${u.host}/" else null
                    }.getOrNull()
                    coil.request.ImageRequest.Builder(context)
                        .data(item.posterUrl)
                        .apply {
                            if (referer != null) addHeader("Referer", referer)
                            addHeader("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36")
                        }
                        .crossfade(true)
                        .build()
                }
                AsyncImage(
                    model = posterRequest,
                    contentDescription = item.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                listOf(Color.Transparent, Color.Black.copy(alpha = 0.72f))
                            )
                        )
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
                if (watchEntry != null) {
                    val lastEpNum = Regex("""\d+""").find(watchEntry.lastEpisode.title)?.value?.toIntOrNull() ?: 0
                    val latestEpNum = Regex("""\d+""").find(item.episodeBadge)?.value?.toIntOrNull() ?: 0
                    val isFinished = watchEntry.durationMs > 0 && watchEntry.lastPositionMs >= (watchEntry.durationMs * 0.9).toLong()
                    val reachedLast = latestEpNum > 0 && lastEpNum >= latestEpNum
                    val hasNewEp = latestEpNum > 0 && lastEpNum > 0 && latestEpNum > lastEpNum && isFinished
                    val isFullyCompleted = (reachedLast && isFinished) || (latestEpNum == 0 && isFinished)

                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(6.dp)
                    ) {
                        when {
                            isFullyCompleted -> {
                                // Sudah ditonton sampai episode terakhir: lingkaran oranye + ceklis putih
                                Surface(
                                    color = Color(0xFFFF6D00),
                                    shape = CircleShape
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Check,
                                        contentDescription = "Selesai ditonton",
                                        tint = Color.White,
                                        modifier = Modifier
                                            .padding(3.dp)
                                            .size(14.dp)
                                    )
                                }
                            }
                            hasNewEp -> {
                                // Terdapat episode baru: hanya ceklis oranye tanpa lingkaran
                                Icon(
                                    imageVector = Icons.Default.Check,
                                    contentDescription = "Ada episode baru",
                                    tint = Color(0xFFFF6D00),
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            else -> {
                                // Belum ditonton sampai full episode: hanya lingkaran oranye
                                Surface(
                                    color = Color.Transparent,
                                    shape = CircleShape,
                                    border = androidx.compose.foundation.BorderStroke(2.5.dp, Color(0xFFFF6D00)),
                                    modifier = Modifier.size(18.dp)
                                ) {}
                            }
                        }
                    }
                }
                if (onToggleBookmark != null) {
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
                }
                Icon(
                    imageVector = Icons.Default.PlayCircle,
                    contentDescription = null,
                    tint = Color.White.copy(alpha = 0.9f),
                    modifier = Modifier
                        .align(Alignment.Center)
                        .size(34.dp)
                )
                if (item.episodeBadge.isNotBlank()) {
                    Surface(
                        color = Color.Black.copy(alpha = 0.75f),
                        shape = RoundedCornerShape(6.dp),
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(6.dp)
                    ) {
                        Text(
                            text = item.episodeBadge,
                            color = GoldBright,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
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
private fun VideoSeriesDetailDialog(
    state: VideoLibraryUiState,
    isBookmarked: Boolean,
    historyEntry: VideoWatchProgressEntry?,
    onToggleBookmark: () -> Unit,
    onDismiss: () -> Unit,
    onRetry: () -> Unit,
    onSelectRelated: (VideoSeries) -> Unit,
    onEpisodeClick: (VideoEpisode) -> Unit
) {
    val series = state.seriesDetail?.series ?: state.selectedSeries ?: return
    val baseTitle = remember(series.title) {
        series.title
            .replace(Regex("""\s*(?:season|s|part|cour|book|volume|vol\.?|bab|seri|arc)\s*\d+.*$""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""\s*\(\d+\)\s*$"""), "")
            .replace(Regex("""\s+(?:II|III|IV|V|VI|VII|VIII|IX|X)\s*$"""), "")
            .trim()
            .lowercase()
    }
    val relatedSeries = remember(series.id, baseTitle, state.latestUploads, state.completedVideos, state.searchResults, state.animeXinList, state.anichinCoList) {
        if (baseTitle.length < 4) emptyList()
        else {
            (state.searchResults + state.animeXinList + state.anichinCoList + state.donghuaWorld +
                state.donghuaOngoing + state.donghuaList + state.ongoingAnime + state.popularAnime +
                state.samehadakuAnime + state.latestUploads + state.completedVideos)
                .distinctBy { "${it.source}_${it.id}" }
                .filter { it.id != series.id && it.title.lowercase().contains(baseTitle) }
                .sortedBy { it.title }
                .take(10)
        }
    }
    val watchedIds = remember(historyEntry) { historyEntry?.watchedEpisodeIds.orEmpty().toSet() }
    var showTrailerKey by remember { mutableStateOf<String?>(null) }

    Dialog(
        onDismissRequest = onDismiss,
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
                        .padding(horizontal = 8.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                    Text(
                        text = series.title,
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = onToggleBookmark) {
                        Icon(
                            imageVector = if (isBookmarked) Icons.Default.Bookmark else Icons.Default.BookmarkBorder,
                            contentDescription = "Simpan Watchlist",
                            tint = if (isBookmarked) GoldBright else MaterialTheme.colorScheme.onSurface
                        )
                    }
                }

                when {
                    state.isLoadingDetail -> LoadingCenter(caption = "Memuat daftar episode...")
                    state.detailError != null -> Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        ErrorRetryBox(message = state.detailError, onRetry = onRetry)
                    }
                    else -> {
                        val detail = state.seriesDetail
                        LazyColumn(
                            contentPadding = PaddingValues(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            item {
                                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    AsyncImage(
                                        model = series.posterUrl,
                                        contentDescription = series.title,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .width(108.dp)
                                            .aspectRatio(0.7f)
                                            .clip(RoundedCornerShape(10.dp))
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(series.title, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                                        Spacer(Modifier.height(4.dp))
                                        Text(
                                            text = "${series.source.label} • ${series.status}",
                                            fontSize = 12.sp,
                                            color = VioletPrimary
                                        )
                                        if (detail?.studio?.isNotBlank() == true) {
                                            Text("Studio: ${detail.studio}", fontSize = 12.sp)
                                        }
                                        if (detail != null && detail.genres.isNotEmpty()) {
                                            Spacer(Modifier.height(4.dp))
                                            Text(
                                                text = detail.genres.joinToString(" • "),
                                                fontSize = 11.sp,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 2
                                            )
                                        }
                                        Spacer(Modifier.height(6.dp))
                                        Row(
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            modifier = Modifier.horizontalScroll(rememberScrollState())
                                        ) {
                                            FilterChip(
                                                selected = isBookmarked,
                                                onClick = onToggleBookmark,
                                                leadingIcon = {
                                                    Icon(
                                                        imageVector = if (isBookmarked) Icons.Default.Bookmark else Icons.Default.BookmarkBorder,
                                                        contentDescription = null,
                                                        modifier = Modifier.size(16.dp)
                                                    )
                                                },
                                                label = {
                                                    Text(if (isBookmarked) "Di Watchlist" else "Simpan ke Watchlist", fontSize = 11.sp)
                                                }
                                            )
                                            if (detail?.trailerYoutubeKey?.isNotBlank() == true) {
                                                FilterChip(
                                                    selected = false,
                                                    onClick = { showTrailerKey = detail.trailerYoutubeKey },
                                                    leadingIcon = {
                                                        Icon(
                                                            imageVector = Icons.Default.Movie,
                                                            contentDescription = null,
                                                            tint = GoldBright,
                                                            modifier = Modifier.size(16.dp)
                                                        )
                                                    },
                                                    label = { Text("Tonton Trailer", fontSize = 11.sp) }
                                                )
                                            }
                                        }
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
                                    if (relatedSeries.isNotEmpty()) {
                                        Text(
                                            text = "Seri / Season Terkait (${relatedSeries.size})",
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 14.sp
                                        )
                                        Spacer(Modifier.height(6.dp))
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .horizontalScroll(rememberScrollState()),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            relatedSeries.forEach { rel ->
                                                FilterChip(
                                                    selected = false,
                                                    onClick = { onSelectRelated(rel) },
                                                    label = {
                                                        Text(
                                                            text = rel.title,
                                                            fontSize = 11.sp,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                    }
                                                )
                                            }
                                        }
                                        Spacer(Modifier.height(10.dp))
                                    }
                                    Text(
                                        text = "Daftar Episode (${detail.episodes.size})",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 15.sp
                                    )
                                }
                            }

                            val episodes = detail?.episodes.orEmpty()
                            items(episodes, key = { it.id }) { ep ->
                                val isWatched = watchedIds.contains(ep.id)
                                val isLast = historyEntry?.lastEpisode?.id == ep.id
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    tonalElevation = if (isLast) 4.dp else 2.dp,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { onEpisodeClick(ep) }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            imageVector = if (isWatched) Icons.Default.CheckCircle else Icons.Default.PlayArrow,
                                            contentDescription = null,
                                            tint = if (isLast) GoldBright else if (isWatched) VioletPrimary else VioletPrimary.copy(alpha = 0.7f)
                                        )
                                        Spacer(Modifier.width(10.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = ep.title,
                                                fontSize = 13.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            val subLabel = buildString {
                                                if (isLast && (historyEntry?.lastPositionMs ?: 0L) > 0L) {
                                                    append("Terakhir ditonton (${formatDurationMs(historyEntry!!.lastPositionMs)})")
                                                } else if (isWatched) {
                                                    append("Sudah ditonton")
                                                }
                                                if (ep.date.isNotBlank()) {
                                                    if (isNotEmpty()) append(" • ")
                                                    append(ep.date)
                                                }
                                            }
                                            if (subLabel.isNotBlank()) {
                                                Text(
                                                    text = subLabel,
                                                    fontSize = 11.sp,
                                                    color = if (isLast) VioletPrimary else MaterialTheme.colorScheme.onSurfaceVariant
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
        }
    }

    if (!showTrailerKey.isNullOrBlank()) {
        val ytKey = showTrailerKey!!
        Dialog(onDismissRequest = { showTrailerKey = null }) {
            Card(
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.background(Color.Black)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Trailer Resmi", color = GoldBright, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        IconButton(onClick = { showTrailerKey = null }, modifier = Modifier.size(28.dp)) {
                            Icon(Icons.Default.Close, contentDescription = "Close", tint = Color.White)
                        }
                    }
                    AndroidView(
                        factory = { ctx ->
                            WebView(ctx).apply {
                                settings.javaScriptEnabled = true
                                settings.domStorageEnabled = true
                                settings.mediaPlaybackRequiresUserGesture = false
                                webChromeClient = WebChromeClient()
                                loadUrl("https://www.youtube.com/embed/$ytKey?autoplay=1")
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(16f / 9f)
                    )
                }
            }
        }
    }
}

@androidx.annotation.OptIn(UnstableApi::class)
@kotlin.OptIn(ExperimentalMaterial3Api::class)
@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun VideoPlayerDialog(
    state: VideoLibraryUiState,
    isBookmarked: Boolean,
    onToggleBookmark: () -> Unit,
    onDismiss: () -> Unit,
    onSelectServer: (VideoStreamServer) -> Unit,
    onSelectEpisode: (VideoEpisode) -> Unit,
    onToggleEmbedMode: () -> Unit,
    onPrevEp: () -> Unit,
    onNextEp: () -> Unit,
    onToggleCc: () -> Unit,
    onToggleAiTranslate: () -> Unit,
    onSelectAiSpeechLang: (String) -> Unit,
    onSelectCcLang: (String) -> Unit,
    onSelectSubTrack: (com.fh.multimedia.data.model.SubtitleTrackItem) -> Unit,
    onEmbeddedCueChanged: (String) -> Unit,
    onSaveProgress: (Long, Long, Boolean) -> Unit,
    onAutoNextServer: () -> Boolean,
    onHideUnplayable: () -> Unit
) {
    val ep = state.activeEpisode ?: return
    val stream = state.resolvedStream
    val useNativeExo = stream != null && stream.isDirectMedia && !state.forceEmbedWebView
    val context = LocalContext.current
    val appOkHttpClient = remember(context) {
        (context.applicationContext as? FhMultimediaApp)?.okHttpClient
    }
    val activity = remember(context) { context.findActivity() }
    var isFullscreen by remember { mutableStateOf(false) }
    var showControls by remember { mutableStateOf(true) }
    var showCcDialog by remember { mutableStateOf(false) }
    var showEpisodeSheet by remember { mutableStateOf(false) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var webPlaying by remember { mutableStateOf(true) }
    var isLocked by remember { mutableStateOf(false) }
    var isMuted by remember { mutableStateOf(false) }
    var speedIdx by remember { mutableIntStateOf(1) } // 1 -> 1.0x
    val speeds = listOf(0.5f, 1.0f, 1.25f, 1.5f, 2.0f)
    val isShortDrama = state.selectedSeries?.source in setOf(
        VideoSourceType.DRAMABOX,
        VideoSourceType.WEBDRACIN,
        VideoSourceType.DRAMASHORT
    )
    var resizeIdx by remember(isShortDrama, isFullscreen) {
        mutableIntStateOf(if (isShortDrama && isFullscreen) 1 else 0) // Fit / Zoom / Fill
    }
    val resizeLabels = listOf("Fit", "Zoom", "Fill")
    val resizeModes = listOf(
        AspectRatioFrameLayout.RESIZE_MODE_FIT,
        AspectRatioFrameLayout.RESIZE_MODE_ZOOM,
        AspectRatioFrameLayout.RESIZE_MODE_FILL
    )
    var isPlaying by remember { mutableStateOf(true) }
    var isBuffering by remember { mutableStateOf(true) }
    var positionMs by remember { mutableLongStateOf(0L) }
    var durationMs by remember { mutableLongStateOf(0L) }
    var exoErrorMsg by remember { mutableStateOf<String?>(null) }
    var seekFeedbackLabel by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(seekFeedbackLabel) {
        if (seekFeedbackLabel != null) {
            delay(850.milliseconds)
            seekFeedbackLabel = null
        }
    }

    // Real-time Internal Audio Capture -> Gemini 2.5 Flash -> OpenAI Whisper -> ML Kit natural Indonesian subtitle
    // (zero microphone usage; reuses granted MediaProjection token across episodes in the same player session)
    val app = remember(context) { context.applicationContext as? FhMultimediaApp }
    val appPrefs by (app?.preferencesRepository?.preferencesFlow?.collectAsStateWithLifecycle(initialValue = com.fh.multimedia.data.model.UserPreferences())
        ?: remember { mutableStateOf(com.fh.multimedia.data.model.UserPreferences()) })
    val internalAudioEngine = remember(app) {
        if (app != null) {
            com.fh.multimedia.ai.InternalAudioSubtitleEngine(app.okHttpClient, app.translateService)
        } else null
    }
    val mediaProjectionManager = remember(context) {
        context.getSystemService(Context.MEDIA_PROJECTION_SERVICE) as? android.media.projection.MediaProjectionManager
    }
    var mediaProjectionResultCode by remember { mutableIntStateOf(android.app.Activity.RESULT_CANCELED) }
    var mediaProjectionData by remember { mutableStateOf<Intent?>(null) }
    var hasRequestedProjection by remember { mutableStateOf(false) }
    var internalSubStatus by remember { mutableStateOf("") }

    val projectionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == android.app.Activity.RESULT_OK && result.data != null) {
            mediaProjectionResultCode = result.resultCode
            mediaProjectionData = result.data
            internalSubStatus = "Menyiapkan internal audio AI..."
        } else {
            internalSubStatus = "Izin internal audio ditolak. Gunakan CC bawaan atau aktifkan ulang."
        }
    }
    val needsInternalAudioCapture = (state.aiAutoTranslateEnabled || state.ccEnabled) &&
        !state.isDiscoveringAiSub &&
        state.rawSubtitleCues.isEmpty() &&
        state.resolvedStream != null

    LaunchedEffect(needsInternalAudioCapture) {
        if (needsInternalAudioCapture && mediaProjectionData == null && !hasRequestedProjection &&
            android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q && mediaProjectionManager != null
        ) {
            hasRequestedProjection = true
            runCatching {
                projectionLauncher.launch(mediaProjectionManager.createScreenCaptureIntent())
            }
        }
        if (!needsInternalAudioCapture) {
            hasRequestedProjection = false
        }
    }

    val coroutineScope = androidx.compose.runtime.rememberCoroutineScope()
    val currentOnEmbeddedCue by rememberUpdatedState(onEmbeddedCueChanged)

    DisposableEffect(
        needsInternalAudioCapture,
        mediaProjectionData,
        state.aiSpeechSourceLang,
        state.ccTargetLang,
        isPlaying,
        webPlaying,
        useNativeExo,
        appPrefs.llmApiKey,
        appPrefs.ttsCloudApiKey,
        appPrefs.whisperApiKey
    ) {
        val activePlayback = if (useNativeExo) isPlaying else webPlaying
        val projData = mediaProjectionData
        if (!needsInternalAudioCapture || projData == null || !activePlayback ||
            internalAudioEngine == null || mediaProjectionManager == null ||
            android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.Q
        ) {
            onDispose { }
        } else {
            val svcIntent = Intent(context, com.fh.multimedia.ai.InternalAudioCaptureService::class.java)
            var activeProjection: android.media.projection.MediaProjection? = null
            val startJob = coroutineScope.launch {
                runCatching { ContextCompat.startForegroundService(context, svcIntent) }
                // Wait until InternalAudioCaptureService enters FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
                // to satisfy Android 14+ / HyperOS strict MediaProjection requirement.
                val ready = kotlinx.coroutines.withTimeoutOrNull(3000L) {
                    var ok = com.fh.multimedia.ai.InternalAudioCaptureService.isForegroundReady.value
                    while (!ok && com.fh.multimedia.ai.InternalAudioCaptureService.lastError.value == null) {
                        delay(50.milliseconds)
                        ok = com.fh.multimedia.ai.InternalAudioCaptureService.isForegroundReady.value
                    }
                    ok
                } ?: false
                val mainHandler = android.os.Handler(android.os.Looper.getMainLooper())
                if (!ready) {
                    val svcErr = com.fh.multimedia.ai.InternalAudioCaptureService.lastError.value
                    mainHandler.post {
                        mediaProjectionData = null
                        internalSubStatus = if (!svcErr.isNullOrBlank()) {
                            "Izin tangkap audio internal perlu diberikan ulang."
                        } else {
                            "Layanan audio internal belum siap (timeout HyperOS)."
                        }
                    }
                    return@launch
                }
                val projection = runCatching {
                    mediaProjectionManager.getMediaProjection(mediaProjectionResultCode, projData)
                }.getOrElse { err ->
                    mainHandler.post {
                        mediaProjectionData = null
                        internalSubStatus = "Izin tangkap audio internal perlu diberikan ulang (${err.localizedMessage})."
                    }
                    null
                }
                activeProjection = projection
                if (projection != null) {
                    val geminiKey = appPrefs.llmApiKey.ifBlank { appPrefs.effectiveTtsCloudApiKey() }
                    internalAudioEngine.start(
                        scope = coroutineScope,
                        mediaProjection = projection,
                        sourceLang = state.aiSpeechSourceLang,
                        targetLang = state.ccTargetLang.ifBlank { "id" },
                        geminiApiKey = geminiKey,
                        whisperApiKey = appPrefs.whisperApiKey,
                        onSubtitleText = { txt -> mainHandler.post { currentOnEmbeddedCue(txt) } },
                        onStatusChanged = { st -> mainHandler.post { internalSubStatus = st } }
                    )
                } else {
                    mainHandler.post { internalSubStatus = "Izin tangkap audio internal belum aktif." }
                }
            }
            onDispose {
                startJob.cancel()
                internalAudioEngine.stop()
                runCatching { activeProjection?.stop() }
                runCatching { context.stopService(svcIntent) }
            }
        }
    }

    val currentOnNextEp by rememberUpdatedState(onNextEp)

    // Apply orientation + immersive system bars + keep-screen-on while video player is open
    DisposableEffect(isFullscreen, isShortDrama, activity) {
        val act = activity
        val window = act?.window
        if (act != null && window != null) {
            window.addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            val controller = WindowCompat.getInsetsController(window, window.decorView)
            if (isFullscreen) {
                act.requestedOrientation = if (isShortDrama) {
                    ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                } else {
                    ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                }
                controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                controller.hide(WindowInsetsCompat.Type.systemBars())
            } else {
                act.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                controller.show(WindowInsetsCompat.Type.systemBars())
            }
        }
        onDispose {
            if (act != null && window != null) {
                window.clearFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                act.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                WindowCompat.getInsetsController(window, window.decorView).show(WindowInsetsCompat.Type.systemBars())
            }
        }
    }

    BackHandler {
        if (isFullscreen) {
            isFullscreen = false
        } else {
            onDismiss()
        }
    }

    // Native Media3 ExoPlayer instance
    val exoPlayer = remember(stream?.playUrl, useNativeExo) {
        if (!useNativeExo || stream == null) null
        else {
            val refererHeader = stream.customHeaders["Referer"] ?: when (state.selectedSeries?.source) {
                VideoSourceType.ANIMEINDO -> "https://anime-indo.lol/"
                VideoSourceType.ANIMASU -> "https://animasuid.com/"
                VideoSourceType.LAYARASIA -> "https://server-1.layar.asia/"
                VideoSourceType.DONGHUAWORLD -> "https://donghuaworld.com/"
                VideoSourceType.DRAMABOX -> "https://www.dramaboxdb.com/"
                VideoSourceType.WEBDRACIN -> "https://webdracin.com/"
        VideoSourceType.DRAMASHORT -> "https://dramashort.web.id/"
        VideoSourceType.DRAMASHORT -> "https://www.dramashort.com/"
        VideoSourceType.ANOBOY -> "https://anoboy.art/"
        VideoSourceType.KURAMANIME -> "https://v21.kuramanime.bet/"
        VideoSourceType.KURONIME -> "https://kuronime.sbs/"
        VideoSourceType.OPLOVERZ -> "https://oploverz.mov/"
        VideoSourceType.NIMEGAMI -> "https://nimegami.id/"
        VideoSourceType.NONTONANIMEID -> "https://nontonanimeid.stream/"
        VideoSourceType.ANIMEKU -> "https://animeku.im/"
        VideoSourceType.LK21 -> "https://tv14.lk21official.cc/"
        VideoSourceType.KLIKXXI -> "https://klikxxi.stream/"
        VideoSourceType.NONTONDRAMA -> "https://tv1.nontondrama.vip/"
        VideoSourceType.DRAKORID -> "https://drakorid.bar/"
        VideoSourceType.CUTAD -> "https://www.cutad.web.id/"
        VideoSourceType.DCPLAY -> "https://www.nontondramachina.me/"
                VideoSourceType.ANICHIN_CO -> "https://anichin.com.co/"
                VideoSourceType.ANIMEXIN -> "https://animexin.dev/"
                else -> stream.embedUrl.ifBlank { "https://www.sankavollerei.web.id/" }
            }
            val mergedHeaders = buildMap {
                put("Referer", refererHeader)
                put("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 Chrome/131.0.0.0 Safari/537.36")
                putAll(stream.customHeaders)
            }
            val dsFactory = if (appOkHttpClient != null) {
                OkHttpDataSource.Factory(appOkHttpClient)
                    .setUserAgent("Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 Chrome/131.0.0.0 Safari/537.36")
                    .setDefaultRequestProperties(mergedHeaders)
            } else {
                androidx.media3.datasource.DefaultHttpDataSource.Factory()
                    .setUserAgent("Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 Chrome/131.0.0.0 Safari/537.36")
                    .setDefaultRequestProperties(mergedHeaders)
                    .setConnectTimeoutMs(15000)
                    .setReadTimeoutMs(20000)
                    .setAllowCrossProtocolRedirects(true)
            }
            ExoPlayer.Builder(context)
                .setMediaSourceFactory(DefaultMediaSourceFactory(dsFactory))
                .build()
                .apply {
                    setMediaItem(MediaItem.fromUri(stream.playUrl))
                    if (state.initialSeekMs > 2000L) {
                        seekTo(state.initialSeekMs)
                    }
                    playWhenReady = true
                    prepare()
                }
        }
    }

    DisposableEffect(exoPlayer) {
        exoErrorMsg = null
        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                isBuffering = playbackState == Player.STATE_BUFFERING
                if (exoPlayer != null && exoPlayer.duration > 0L) {
                    durationMs = exoPlayer.duration
                }
                if (playbackState == Player.STATE_ENDED) {
                    currentOnNextEp()
                }
            }
            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
            }
            override fun onCues(cueGroup: CueGroup) {
                val joined = cueGroup.cues.mapNotNull { it.text?.toString()?.trim() }
                    .filter { it.isNotEmpty() }
                    .joinToString("\n")
                onEmbeddedCueChanged(joined)
            }
            override fun onPlayerError(error: PlaybackException) {
                val cur = stream
                if (cur != null && cur.embedUrl.isNotBlank() && cur.embedUrl != cur.playUrl) {
                    onToggleEmbedMode()
                } else if (!onAutoNextServer()) {
                    exoErrorMsg = error.localizedMessage ?: "Gagal memutar stream langsung"
                }
            }
        }
        exoPlayer?.addListener(listener)
        onDispose {
            if (exoPlayer != null) {
                onSaveProgress(exoPlayer.currentPosition.coerceAtLeast(0L), exoPlayer.duration.coerceAtLeast(0L), true)
                exoPlayer.removeListener(listener)
                exoPlayer.release()
            }
        }
    }

    LaunchedEffect(exoPlayer, isMuted, speedIdx) {
        exoPlayer?.volume = if (isMuted) 0f else 1f
        exoPlayer?.playbackParameters = PlaybackParameters(speeds[speedIdx])
    }

    LaunchedEffect(exoPlayer) {
        while (exoPlayer != null) {
            val pos = exoPlayer.currentPosition.coerceAtLeast(0L)
            val dur = if (exoPlayer.duration > 0L) exoPlayer.duration else durationMs
            positionMs = pos
            if (dur > 0L) durationMs = dur
            if (pos > 0L) {
                onSaveProgress(pos, dur, false)
            }
            delay(400.milliseconds)
        }
    }

    // Auto-hide toolbar when playing
    LaunchedEffect(showControls, isPlaying, isLocked) {
        if (showControls && isPlaying && !isLocked) {
            delay(3600.milliseconds)
            showControls = false
        }
    }

    Dialog(
        onDismissRequest = {
            if (isFullscreen) isFullscreen = false else onDismiss()
        },
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = !isFullscreen)
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = Color.Black
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Header when in Tampilan Saat Ini (Inline / Portrait mode)
                if (!isFullscreen) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Color(0xFF0E0E14))
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Close", tint = Color.White)
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = ep.title,
                                color = Color.White,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            state.activeServer?.let { srv ->
                                Text(
                                    text = "${srv.name} • ${if (useNativeExo) "Media3 Player" else "Web Player"}",
                                    color = GoldBright,
                                    fontSize = 11.sp
                                )
                            }
                        }
                        // Bookmark / Watchlist button
                        IconButton(onClick = onToggleBookmark) {
                            Icon(
                                imageVector = if (isBookmarked) Icons.Default.Bookmark else Icons.Default.BookmarkBorder,
                                contentDescription = "Bookmark",
                                tint = if (isBookmarked) GoldBright else Color.White
                            )
                        }
                        // Offline Download button (when direct playable media stream is resolved)
                        if (stream != null && stream.isDirectMedia) {
                            IconButton(onClick = {
                                enqueueOfflineVideoDownload(
                                    context = context,
                                    title = "${state.selectedSeries?.title.orEmpty()} - ${ep.title}".trim(' ', '-'),
                                    url = stream.playUrl,
                                    referer = stream.customHeaders["Referer"]
                                )
                            }) {
                                Icon(Icons.Default.Download, contentDescription = "Download Video", tint = Color.White)
                            }
                        }
                        // System Picture-in-Picture (PiP) button (Android 8+)
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && activity != null) {
                            IconButton(onClick = {
                                runCatching {
                                    isFullscreen = true
                                    val params = PictureInPictureParams.Builder()
                                        .setAspectRatio(Rational(16, 9))
                                        .build()
                                    activity.enterPictureInPictureMode(params)
                                }
                            }) {
                                Icon(Icons.Default.PictureInPictureAlt, contentDescription = "PiP Mode", tint = GoldBright)
                            }
                        }
                        // Explicit Display Mode Toggle (Saat Ini vs Fullscreen)
                        Surface(
                            color = VioletPrimary.copy(alpha = 0.85f),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier
                                .clickable { isFullscreen = true }
                                .padding(end = 4.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(Icons.Default.Fullscreen, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                                Text("Fullscreen", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                        IconButton(onClick = { state.activeServer?.let(onSelectServer) }) {
                            Icon(Icons.Default.Refresh, contentDescription = "Reload", tint = Color.White)
                        }
                    }
                }

                // Video Viewport (16:9 Inline or FullScreen Edge-to-Edge)
                val swipeThresholdPx = with(LocalDensity.current) { 56.dp.toPx() }
                var swipeDragSum by remember(ep.id) { mutableFloatStateOf(0f) }
                Box(
                    modifier = if (isFullscreen) {
                        Modifier
                            .fillMaxSize()
                            .background(Color.Black)
                    } else if (state.selectedSeries?.source == VideoSourceType.KLIKXXI) {
                        Modifier
                            .fillMaxWidth()
                            .fillMaxHeight(0.66f)
                            .background(Color.Black)
                    } else {
                        Modifier
                            .fillMaxWidth()
                            .aspectRatio(16f / 9f)
                            .background(Color.Black)
                    }
                        .pointerInput(Unit) {
                            detectTapGestures(onTap = { showControls = !showControls })
                        }
                        .pointerInput(ep.id, isLocked, swipeThresholdPx) {
                            if (isLocked) return@pointerInput
                            detectVerticalDragGestures(
                                onDragStart = { swipeDragSum = 0f },
                                onVerticalDrag = { change, dragAmount ->
                                    change.consume()
                                    swipeDragSum += dragAmount
                                },
                                onDragEnd = {
                                    when {
                                        swipeDragSum <= -swipeThresholdPx -> onNextEp()
                                        swipeDragSum >= swipeThresholdPx -> onPrevEp()
                                    }
                                    swipeDragSum = 0f
                                },
                                onDragCancel = { swipeDragSum = 0f }
                            )
                        },
                    contentAlignment = Alignment.Center
                ) {
                    when {
                        state.isLoadingStream -> CircularProgressIndicator(color = GoldBright)
                        state.streamError != null -> Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.padding(16.dp)
                        ) {
                            Text(
                                text = state.streamError,
                                color = Color.White,
                                fontSize = 12.sp,
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center
                            )
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Button(
                                    onClick = { state.activeServer?.let(onSelectServer) }
                                ) {
                                    Text("Coba Ulang", fontSize = 11.sp)
                                }
                                if (state.servers.size > 1) {
                                    Button(onClick = { onAutoNextServer() }) {
                                        Text("Server Lain", fontSize = 11.sp)
                                    }
                                }
                                val browserUrl = stream?.embedUrl?.takeIf { it.startsWith("http") }
                                    ?: state.activeServer?.url?.takeIf { it.startsWith("http") }
                                if (browserUrl != null) {
                                    Button(
                                        onClick = {
                                            runCatching {
                                                context.startActivity(Intent(Intent.ACTION_VIEW, browserUrl.toUri()))
                                            }
                                        }
                                    ) {
                                        Text("Browser", fontSize = 11.sp)
                                    }
                                }
                            }
                        }
                        useNativeExo && exoPlayer != null -> {
                            AndroidView(
                                factory = { ctx ->
                                    PlayerView(ctx).apply {
                                        useController = false
                                        player = exoPlayer
                                        resizeMode = resizeModes[resizeIdx]
                                        var downX = 0f
                                        var downY = 0f
                                        var downTime = 0L
                                        var lastTapTime = 0L
                                        var pendingTapJob: kotlinx.coroutines.Job? = null
                                        setOnTouchListener { view, ev ->
                                            when (ev.actionMasked) {
                                                MotionEvent.ACTION_DOWN -> {
                                                    downX = ev.x
                                                    downY = ev.y
                                                    downTime = System.currentTimeMillis()
                                                }
                                                MotionEvent.ACTION_UP -> {
                                                    val dx = kotlin.math.abs(ev.x - downX)
                                                    val dy = kotlin.math.abs(ev.y - downY)
                                                    val now = System.currentTimeMillis()
                                                    if (dx < 30f && dy < 30f && now - downTime < 350L) {
                                                        if (now - lastTapTime < 280L && view.width > 0) {
                                                            // Double-tap Left (-10s) / Right (+10s) Seek Gesture (kaizen-app style)
                                                            lastTapTime = 0L
                                                            if (ev.x < view.width * 0.42f) {
                                                                val target = (exoPlayer.currentPosition - 10_000L).coerceAtLeast(0L)
                                                                exoPlayer.seekTo(target)
                                                                positionMs = target
                                                                seekFeedbackLabel = "-10d"
                                                            } else if (ev.x > view.width * 0.58f) {
                                                                val maxD = if (durationMs > 0L) durationMs else Long.MAX_VALUE
                                                                val target = (exoPlayer.currentPosition + 10_000L).coerceAtMost(maxD)
                                                                exoPlayer.seekTo(target)
                                                                positionMs = target
                                                                seekFeedbackLabel = "+10d"
                                                            } else {
                                                                if (exoPlayer.isPlaying) exoPlayer.pause() else exoPlayer.play()
                                                            }
                                                        } else {
                                                            lastTapTime = now
                                                            showControls = !showControls
                                                        }
                                                    }
                                                }
                                            }
                                            true
                                        }
                                    }
                                },
                                update = { pv ->
                                    if (pv.player !== exoPlayer) pv.player = exoPlayer
                                    pv.resizeMode = resizeModes[resizeIdx]
                                },
                                modifier = Modifier.fillMaxSize()
                            )

                            if (exoErrorMsg != null) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    modifier = Modifier
                                        .background(Color.Black.copy(alpha = 0.82f), RoundedCornerShape(12.dp))
                                        .padding(14.dp)
                                ) {
                                    Text(exoErrorMsg.orEmpty(), color = Color.White, fontSize = 12.sp)
                                    Spacer(Modifier.height(8.dp))
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Button(onClick = onToggleEmbedMode) {
                                            Text("Web Player", fontSize = 12.sp)
                                        }
                                        Button(onClick = onHideUnplayable) {
                                            Text("Hapus Video Rusak", fontSize = 12.sp)
                                        }
                                    }
                                }
                            } else if (isBuffering) {
                                CircularProgressIndicator(color = GoldBright)
                            }
                            if (!seekFeedbackLabel.isNullOrBlank()) {
                                Surface(
                                    color = Color.Black.copy(alpha = 0.78f),
                                    shape = RoundedCornerShape(20.dp),
                                    modifier = Modifier.align(Alignment.Center)
                                ) {
                                    Text(
                                        text = seekFeedbackLabel!!,
                                        color = GoldBright,
                                        fontWeight = FontWeight.ExtraBold,
                                        fontSize = 18.sp,
                                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 8.dp)
                                    )
                                }
                            }
                        }
                        stream != null -> {
                            val embedHeaders = remember(stream.embedUrl, stream.customHeaders) {
                                val ref = stream.customHeaders["Referer"] ?: when (state.selectedSeries?.source) {
                                    VideoSourceType.ANIMEINDO -> "https://anime-indo.lol/"
                                    VideoSourceType.ANIMASU -> "https://animasuid.com/"
                                    VideoSourceType.LAYARASIA -> "https://server-1.layar.asia/"
                                    VideoSourceType.DONGHUAWORLD -> "https://donghuaworld.com/"
                                    VideoSourceType.DRAMABOX -> "https://www.dramaboxdb.com/"
                                    VideoSourceType.WEBDRACIN -> "https://webdracin.com/"
        VideoSourceType.DRAMASHORT -> "https://dramashort.web.id/"
        VideoSourceType.DRAMASHORT -> "https://www.dramashort.com/"
        VideoSourceType.ANOBOY -> "https://anoboy.art/"
        VideoSourceType.KURAMANIME -> "https://v21.kuramanime.bet/"
        VideoSourceType.KURONIME -> "https://kuronime.sbs/"
        VideoSourceType.OPLOVERZ -> "https://oploverz.mov/"
        VideoSourceType.NIMEGAMI -> "https://nimegami.id/"
        VideoSourceType.NONTONANIMEID -> "https://nontonanimeid.stream/"
        VideoSourceType.ANIMEKU -> "https://animeku.im/"
        VideoSourceType.LK21 -> "https://tv14.lk21official.cc/"
        VideoSourceType.KLIKXXI -> "https://klikxxi.stream/"
        VideoSourceType.NONTONDRAMA -> "https://tv1.nontondrama.vip/"
        VideoSourceType.DRAKORID -> "https://drakorid.bar/"
        VideoSourceType.CUTAD -> "https://www.cutad.web.id/"
        VideoSourceType.DCPLAY -> "https://www.nontondramachina.me/"
                                    VideoSourceType.ANICHIN_CO -> "https://anichin.com.co/"
                                    VideoSourceType.ANIMEXIN -> "https://animexin.dev/"
                                    VideoSourceType.MOVIES_HD -> "https://www.themoviedb.org/"
                                    VideoSourceType.ANIWAYS -> "https://animex.one/"
                                    else -> "https://www.sankavollerei.web.id/"
                                }
                                mapOf("Referer" to ref)
                            }
                            val dohProxyHosts = remember { ConcurrentHashMap.newKeySet<String>() }
                            val failedServerGuard = remember(stream.embedUrl, state.activeServer) {
                                mutableStateOf(false)
                            }
                            AndroidView(
                                factory = { ctx ->
                                    val container = FrameLayout(ctx)
                                    val webView = WebView(ctx).apply {
                                        layoutParams = ViewGroup.LayoutParams(
                                            ViewGroup.LayoutParams.MATCH_PARENT,
                                            ViewGroup.LayoutParams.MATCH_PARENT
                                        )
                                        settings.javaScriptEnabled = true
                                        settings.domStorageEnabled = true
                                        settings.setSupportMultipleWindows(false)
                                        settings.javaScriptCanOpenWindowsAutomatically = false
                                        settings.mediaPlaybackRequiresUserGesture = false
                                        settings.mixedContentMode = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
                                        settings.userAgentString = "Mozilla/5.0 (Linux; Android 14; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"
                                        CookieManager.getInstance().setAcceptCookie(true)
                                        CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                                        addJavascriptInterface(
                                            object {
                                                @JavascriptInterface
                                                fun onCaption(text: String?) {
                                                    val clean = text?.trim().orEmpty()
                                                    if (clean.isNotEmpty()) {
                                                        post { onEmbeddedCueChanged(clean) }
                                                    }
                                                }
                                            },
                                            "FhVideoSubBridge"
                                        )
                                        webChromeClient = WebChromeClient()
                                        var downX = 0f
                                        var downY = 0f
                                        var downTime = 0L
                                        setOnTouchListener { _, ev ->
                                            when (ev.actionMasked) {
                                                MotionEvent.ACTION_DOWN -> {
                                                    downX = ev.x
                                                    downY = ev.y
                                                    downTime = System.currentTimeMillis()
                                                }
                                                MotionEvent.ACTION_UP -> {
                                                    val dx = kotlin.math.abs(ev.x - downX)
                                                    val dy = kotlin.math.abs(ev.y - downY)
                                                    if (dx < 30f && dy < 30f && System.currentTimeMillis() - downTime < 350L) {
                                                        showControls = !showControls
                                                    }
                                                }
                                            }
                                            false
                                        }
                                        webViewClient = object : WebViewClient() {
                                            override fun shouldInterceptRequest(
                                                view: WebView?,
                                                request: WebResourceRequest?
                                            ): WebResourceResponse? {
                                                val reqUrl = request?.url?.toString().orEmpty()
                                                if (reqUrl.isBlank()) return null
                                                if (request?.isForMainFrame != true && AdBlocker.isAdRequest(reqUrl, stream.embedUrl)) {
                                                    return AdBlocker.emptyResponseForUrl(reqUrl)
                                                }
                                                val host = request?.url?.host?.lowercase().orEmpty()
                                                val shouldProxyViaDoh = appOkHttpClient != null &&
                                                    request?.method.equals("GET", ignoreCase = true) &&
                                                    (host in dohProxyHosts)
                                                if (shouldProxyViaDoh && appOkHttpClient != null) {
                                                    proxyGetWithDoh(appOkHttpClient, reqUrl, request?.requestHeaders.orEmpty(), embedHeaders["Referer"])
                                                        ?.let { return it }
                                                }
                                                return super.shouldInterceptRequest(view, request)
                                            }

                                            override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                                                val targetUrl = request?.url?.toString().orEmpty()
                                                if (targetUrl.startsWith("intent:") || targetUrl.startsWith("market:") || targetUrl.startsWith("tg:")) {
                                                    return true
                                                }
                                                if (AdBlocker.isAdRequest(targetUrl, stream.embedUrl)) {
                                                    return true
                                                }
                                                return !AdBlocker.isSameOrAllowedPlayerHost(targetUrl, stream.embedUrl)
                                            }

                                            override fun onPageStarted(view: WebView?, url: String?, favicon: android.graphics.Bitmap?) {
                                                view?.evaluateJavascript(AdBlocker.ANTI_POPUP_JS, null)
                                            }

                                            override fun onPageFinished(view: WebView?, url: String?) {
                                                view?.evaluateJavascript(AdBlocker.ANTI_POPUP_JS, null)
                                                view?.evaluateJavascript(WEB_LIVE_CAPTION_CAPTURE_JS, null)
                                                if (url?.contains("klikxxi", ignoreCase = true) == true) {
                                                    val klikxxiCleanJs = """
                                                        (function(){
                                                          try {
                                                            window.open = function(){ return null; };
                                                            var s = document.createElement('style');
                                                            s.innerHTML = 'header,footer,.site-header,.site-footer,.sidebar,#sidebar,.widget,.gmr-banner,.banner,.popup,.modal,[id*="popup"],[class*="popup"],[id*="banner"],[class*="banner"],[class*="bottom-nav"],[class*="floating"],a[href*="bandar"],a[href*="klikhoki"],a[href*="t.me"]{display:none!important;visibility:hidden!important;pointer-events:none!important;}';
                                                            document.head.appendChild(s);
                                                            var player = document.querySelector('#muvipro_player_content_id, .gmr-embed-responsive, .player-embed, #pembed, iframe');
                                                            if (player) { player.scrollIntoView({behavior:'instant',block:'center'}); }
                                                            document.querySelectorAll('button,[class*="close"],[id*="close"]').forEach(function(el){
                                                              var txt = (el.innerText||'').trim();
                                                              if (txt === 'X' || txt === '×' || txt === 'Close' || txt === 'Tutup') { el.click(); }
                                                            });
                                                          } catch(e){}
                                                        })();
                                                    """.trimIndent()
                                                    view?.evaluateJavascript(klikxxiCleanJs, null)
                                                }
                                            }

                                            override fun onReceivedError(
                                                view: WebView?,
                                                request: WebResourceRequest?,
                                                error: WebResourceError?
                                            ) {
                                                val code = error?.errorCode ?: 0
                                                val desc = error?.description?.toString().orEmpty()
                                                if (desc.contains("ERR_ABORTED", ignoreCase = true)) return
                                                val reqHost = request?.url?.host?.lowercase().orEmpty()
                                                val isNetworkBlock = code in setOf(ERROR_HOST_LOOKUP, ERROR_CONNECT, ERROR_TIMEOUT, ERROR_FAILED_SSL_HANDSHAKE)
                                                if (isNetworkBlock && reqHost.isNotBlank() && appOkHttpClient != null && dohProxyHosts.add(reqHost)) {
                                                    if (request?.isForMainFrame == true) {
                                                        view?.post { view.loadUrl(stream.embedUrl, embedHeaders) }
                                                    }
                                                    return
                                                }
                                                if (request?.isForMainFrame == true && isNetworkBlock && !failedServerGuard.value) {
                                                    failedServerGuard.value = true
                                                    onAutoNextServer()
                                                }
                                            }

                                            override fun onReceivedHttpError(
                                                view: WebView?,
                                                request: WebResourceRequest?,
                                                errorResponse: WebResourceResponse?
                                            ) {
                                                val sc = errorResponse?.statusCode ?: 0
                                                val reqUrl = request?.url?.toString().orEmpty()
                                                val matchesMainEmbed = reqUrl.substringBefore("?") == stream.embedUrl.substringBefore("?")
                                                if (request?.isForMainFrame == true && matchesMainEmbed && sc in setOf(404, 410, 502, 504) && !failedServerGuard.value) {
                                                    failedServerGuard.value = true
                                                    onAutoNextServer()
                                                }
                                            }
                                        }
                                        tag = stream.embedUrl
                                        loadUrl(stream.embedUrl, embedHeaders)
                                    }
                                    webViewRef = webView
                                    container.addView(webView)
                                    container
                                },
                                update = { container ->
                                    val wv = container.getChildAt(0) as? WebView
                                    webViewRef = wv
                                    if (wv != null && wv.tag != stream.embedUrl) {
                                        wv.tag = stream.embedUrl
                                        wv.loadUrl(stream.embedUrl, embedHeaders)
                                    }
                                },
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                    }

                    // Live Subtitle / CC Overlay (External .vtt/.srt translated, Cloud AI, Live Web CC, OR Live Speech AI)
                    if (state.ccEnabled || state.aiAutoTranslateEnabled) {
                        val activeExternalCue = remember(positionMs, state.translatedSubtitleCues) {
                            state.translatedSubtitleCues.firstOrNull { cue ->
                                positionMs in cue.startMs..cue.endMs
                            }
                        }
                        val subTextToShow = activeExternalCue?.let { it.translatedText ?: it.originalText }
                            ?: state.liveEmbeddedTranslatedText
                        if (subTextToShow.isNotBlank()) {
                            Text(
                                text = subTextToShow,
                                color = Color.White,
                                fontSize = if (isFullscreen) 20.sp else 16.sp,
                                lineHeight = if (isFullscreen) 26.sp else 21.sp,
                                fontWeight = FontWeight.SemiBold,
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                                style = androidx.compose.ui.text.TextStyle(
                                    shadow = androidx.compose.ui.graphics.Shadow(
                                        color = Color.Black,
                                        offset = androidx.compose.ui.geometry.Offset(2f, 2f),
                                        blurRadius = 8f
                                    )
                                ),
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .padding(horizontal = 24.dp, vertical = if (showControls) 96.dp else 48.dp)
                            )
                        } else if (state.aiAutoTranslateEnabled && (internalSubStatus.isNotBlank() || state.aiAutoTranslateStatus.isNotBlank()) && showControls) {
                            Surface(
                                color = VioletPrimary.copy(alpha = 0.85f),
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .padding(horizontal = 20.dp, vertical = 68.dp)
                            ) {
                                Text(
                                    text = internalSubStatus.ifBlank { state.aiAutoTranslateStatus },
                                    color = Color.White,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                                )
                            }
                        }
                    }

                    // Video Player Standard Toolbar Overlay (Lock + Display Mode + SeekBar + Play/Pause/±10s/Speed/CC/Mute/Fit)
                    if (isFullscreen && showControls) {
                        Surface(
                            color = Color.Black.copy(alpha = 0.55f),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .padding(top = 12.dp)
                        ) {
                            Text(
                                text = "Swipe ↑ Next Ep  •  Swipe ↓ Prev Ep",
                                color = Color.White.copy(alpha = 0.9f),
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }
                    if (useNativeExo && exoPlayer != null) {
                        androidx.compose.animation.AnimatedVisibility(
                            visible = showControls,
                            enter = fadeIn(),
                            exit = fadeOut(),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(Color.Black.copy(alpha = if (isLocked) 0.15f else 0.42f))
                            ) {
                                if (isLocked) {
                                    Surface(
                                        color = Color.Black.copy(alpha = 0.72f),
                                        shape = CircleShape,
                                        modifier = Modifier
                                            .align(Alignment.CenterStart)
                                            .padding(16.dp)
                                            .clickable { isLocked = false }
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Lock,
                                            contentDescription = "Unlock",
                                            tint = GoldBright,
                                            modifier = Modifier.padding(10.dp)
                                        )
                                    }
                                } else {
                                    // Top Toolbar inside Video Viewport
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .align(Alignment.TopCenter)
                                            .background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.78f), Color.Transparent)))
                                            .padding(horizontal = 10.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        if (isFullscreen) {
                                            IconButton(onClick = { isFullscreen = false }) {
                                                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Exit Fullscreen", tint = Color.White)
                                            }
                                            Text(
                                                text = ep.title,
                                                color = Color.White,
                                                fontSize = 13.sp,
                                                fontWeight = FontWeight.Bold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f)
                                            )
                                        } else {
                                            Spacer(Modifier.weight(1f))
                                        }

                                        // Daftar Episode button (accessible in Fullscreen & Inline!)
                                        Surface(
                                            color = Color.Black.copy(alpha = 0.55f),
                                            shape = RoundedCornerShape(6.dp),
                                            modifier = Modifier
                                                .clickable { showEpisodeSheet = true }
                                                .padding(horizontal = 3.dp)
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(3.dp)
                                            ) {
                                                Icon(Icons.AutoMirrored.Filled.List, contentDescription = "Episodes", tint = GoldBright, modifier = Modifier.size(14.dp))
                                                Text("Episode", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                            }
                                        }
                                        // Lock Controls button
                                        IconButton(onClick = { isLocked = true }) {
                                            Icon(Icons.Default.LockOpen, contentDescription = "Lock", tint = Color.White, modifier = Modifier.size(20.dp))
                                        }
                                        // YouTube-style AI Auto Translate ON/OFF Button
                                        Surface(
                                            color = if (state.aiAutoTranslateEnabled) GoldBright else Color.Black.copy(alpha = 0.55f),
                                            shape = RoundedCornerShape(6.dp),
                                            modifier = Modifier
                                                .clickable { onToggleAiTranslate() }
                                                .padding(horizontal = 3.dp)
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(3.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.Translate,
                                                    contentDescription = "AI Auto Translate",
                                                    tint = if (state.aiAutoTranslateEnabled) Color.Black else GoldBright,
                                                    modifier = Modifier.size(14.dp)
                                                )
                                                Text(
                                                    text = if (state.aiAutoTranslateEnabled) "AI Trans ON" else "AI Trans",
                                                    color = if (state.aiAutoTranslateEnabled) Color.Black else Color.White,
                                                    fontSize = 10.sp,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }
                                        }
                                        // CC / Subtitle + Translate button
                                        Surface(
                                            color = if (state.ccEnabled) VioletPrimary.copy(alpha = 0.88f) else Color.Black.copy(alpha = 0.55f),
                                            shape = RoundedCornerShape(6.dp),
                                            modifier = Modifier
                                                .clickable { showCcDialog = true }
                                                .padding(horizontal = 4.dp)
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(3.dp)
                                            ) {
                                                Icon(Icons.Default.ClosedCaption, contentDescription = "CC", tint = Color.White, modifier = Modifier.size(14.dp))
                                                Text(
                                                    text = if (!state.ccEnabled) "CC Off" else "CC: ${state.ccTargetLang.uppercase()}",
                                                    color = Color.White,
                                                    fontSize = 10.sp,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }
                                        }
                                        // Aspect Ratio Fit/Zoom/Fill
                                        Surface(
                                            color = Color.Black.copy(alpha = 0.55f),
                                            shape = RoundedCornerShape(6.dp),
                                            modifier = Modifier
                                                .clickable { resizeIdx = (resizeIdx + 1) % resizeModes.size }
                                                .padding(horizontal = 4.dp)
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(3.dp)
                                            ) {
                                                Icon(Icons.Default.AspectRatio, contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp))
                                                Text(resizeLabels[resizeIdx], color = Color.White, fontSize = 10.sp)
                                            }
                                        }
                                        Spacer(Modifier.width(4.dp))
                                        // Speed button
                                        Surface(
                                            color = Color.Black.copy(alpha = 0.55f),
                                            shape = RoundedCornerShape(6.dp),
                                            modifier = Modifier.clickable { speedIdx = (speedIdx + 1) % speeds.size }
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(3.dp)
                                            ) {
                                                Icon(Icons.Default.Speed, contentDescription = null, tint = GoldBright, modifier = Modifier.size(14.dp))
                                                Text("${speeds[speedIdx]}x", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                            }
                                        }
                                    }

                                    // Center Playback Toolbar: Rewind 10s | Play/Pause | Forward 10s
                                    Row(
                                        modifier = Modifier.align(Alignment.Center),
                                        horizontalArrangement = Arrangement.spacedBy(24.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        IconButton(
                                            onClick = {
                                                val target = (exoPlayer.currentPosition - 10_000L).coerceAtLeast(0L)
                                                exoPlayer.seekTo(target)
                                                positionMs = target
                                            },
                                            modifier = Modifier
                                                .size(46.dp)
                                                .background(Color.Black.copy(alpha = 0.55f), CircleShape)
                                        ) {
                                            Icon(Icons.Default.Replay10, contentDescription = "Rewind 10s", tint = Color.White, modifier = Modifier.size(28.dp))
                                        }

                                        IconButton(
                                            onClick = {
                                                if (exoPlayer.isPlaying) exoPlayer.pause() else exoPlayer.play()
                                            },
                                            modifier = Modifier
                                                .size(58.dp)
                                                .background(VioletPrimary.copy(alpha = 0.9f), CircleShape)
                                        ) {
                                            Icon(
                                                imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                                contentDescription = "Play/Pause",
                                                tint = Color.White,
                                                modifier = Modifier.size(34.dp)
                                            )
                                        }

                                        IconButton(
                                            onClick = {
                                                val maxD = if (durationMs > 0) durationMs else Long.MAX_VALUE
                                                val target = (exoPlayer.currentPosition + 10_000L).coerceAtMost(maxD)
                                                exoPlayer.seekTo(target)
                                                positionMs = target
                                            },
                                            modifier = Modifier
                                                .size(46.dp)
                                                .background(Color.Black.copy(alpha = 0.55f), CircleShape)
                                        ) {
                                            Icon(Icons.Default.Forward10, contentDescription = "Forward 10s", tint = Color.White, modifier = Modifier.size(28.dp))
                                        }
                                    }

                                    // Bottom Video SeekBar & Tampilan Mode Toolbar
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .align(Alignment.BottomCenter)
                                            .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.85f))))
                                            .padding(horizontal = 10.dp, vertical = 6.dp)
                                    ) {
                                        val maxDur = durationMs.coerceAtLeast(1L).toFloat()
                                        var draggingPos by remember { mutableFloatStateOf(-1f) }
                                        val sliderVal = if (draggingPos >= 0f) draggingPos else positionMs.toFloat().coerceIn(0f, maxDur)

                                        Slider(
                                            value = sliderVal,
                                            onValueChange = { draggingPos = it },
                                            onValueChangeFinished = {
                                                val target = draggingPos.toLong().coerceIn(0L, durationMs.coerceAtLeast(0L))
                                                exoPlayer.seekTo(target)
                                                positionMs = target
                                                draggingPos = -1f
                                            },
                                            valueRange = 0f..maxDur,
                                            colors = SliderDefaults.colors(
                                                thumbColor = GoldBright,
                                                activeTrackColor = VioletPrimary,
                                                inactiveTrackColor = Color.White.copy(alpha = 0.3f)
                                            ),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(26.dp)
                                        )

                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = "${formatDurationMs(positionMs)} / ${formatDurationMs(durationMs)}",
                                                color = Color.White,
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Medium
                                            )
                                            Spacer(Modifier.weight(1f))
                                            IconButton(
                                                onClick = { isMuted = !isMuted },
                                                modifier = Modifier.size(32.dp)
                                            ) {
                                                Icon(
                                                    imageVector = if (isMuted) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
                                                    contentDescription = "Mute",
                                                    tint = Color.White,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            }
                                            IconButton(
                                                onClick = onPrevEp,
                                                modifier = Modifier.size(32.dp)
                                            ) {
                                                Icon(Icons.AutoMirrored.Filled.NavigateBefore, contentDescription = "Prev", tint = Color.White, modifier = Modifier.size(20.dp))
                                            }
                                            IconButton(
                                                onClick = onNextEp,
                                                modifier = Modifier.size(32.dp)
                                            ) {
                                                Icon(Icons.AutoMirrored.Filled.NavigateNext, contentDescription = "Next", tint = Color.White, modifier = Modifier.size(20.dp))
                                            }
                                            IconButton(
                                                onClick = { isFullscreen = !isFullscreen },
                                                modifier = Modifier.size(34.dp)
                                            ) {
                                                Icon(
                                                    imageVector = if (isFullscreen) Icons.Default.FullscreenExit else Icons.Default.Fullscreen,
                                                    contentDescription = "Fullscreen Toggle",
                                                    tint = GoldBright,
                                                    modifier = Modifier.size(22.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    } else if (!useNativeExo && stream != null) {
                        // Auto-hiding Title + Prev / Play-Pause / Next + Daftar Episode + Exit Fullscreen for WebView mode
                        androidx.compose.animation.AnimatedVisibility(
                            visible = showControls,
                            enter = fadeIn(),
                            exit = fadeOut(),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            Box(modifier = Modifier.fillMaxSize()) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .align(Alignment.TopCenter)
                                        .background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.85f), Color.Transparent)))
                                        .padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    if (isFullscreen) {
                                        IconButton(onClick = { isFullscreen = false }) {
                                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Exit Fullscreen", tint = Color.White)
                                        }
                                    }
                                    Text(
                                        text = "${state.selectedSeries?.title.orEmpty()} • ${ep.title}",
                                        color = Color.White,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Surface(
                                        color = if (state.aiAutoTranslateEnabled) GoldBright else Color.Black.copy(alpha = 0.65f),
                                        shape = RoundedCornerShape(6.dp),
                                        modifier = Modifier
                                            .clickable { onToggleAiTranslate() }
                                            .padding(end = 6.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 5.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Translate,
                                                contentDescription = "AI Auto Translate",
                                                tint = if (state.aiAutoTranslateEnabled) Color.Black else GoldBright,
                                                modifier = Modifier.size(14.dp)
                                            )
                                            Text(
                                                text = if (state.aiAutoTranslateEnabled) "AI Trans ON" else "AI Trans",
                                                color = if (state.aiAutoTranslateEnabled) Color.Black else Color.White,
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }
                                    Surface(
                                        color = Color.Black.copy(alpha = 0.65f),
                                        shape = RoundedCornerShape(6.dp),
                                        modifier = Modifier.clickable { showEpisodeSheet = true }
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                                        ) {
                                            Icon(Icons.AutoMirrored.Filled.List, contentDescription = null, tint = GoldBright, modifier = Modifier.size(14.dp))
                                            Text("Episode", color = Color.White, fontSize = 10.sp)
                                        }
                                    }
                                    if (isFullscreen) {
                                        IconButton(onClick = { isFullscreen = false }) {
                                            Icon(Icons.Default.FullscreenExit, contentDescription = "Keluar Fullscreen", tint = GoldBright)
                                        }
                                    }
                                }

                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .align(Alignment.BottomCenter)
                                        .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.82f))))
                                        .padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceEvenly
                                ) {
                                    IconButton(onClick = onPrevEp) {
                                        Icon(Icons.AutoMirrored.Filled.NavigateBefore, contentDescription = "Prev", tint = Color.White)
                                    }
                                    Surface(
                                        color = VioletPrimary.copy(alpha = 0.9f),
                                        shape = CircleShape,
                                        modifier = Modifier.clickable {
                                            webPlaying = !webPlaying
                                            webViewRef?.evaluateJavascript(
                                                "document.querySelectorAll('video').forEach(function(v){if(v.paused){v.play();}else{v.pause();}});",
                                                null
                                            )
                                        }
                                    ) {
                                        Icon(
                                            imageVector = if (webPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                            contentDescription = "Play/Pause",
                                            tint = Color.White,
                                            modifier = Modifier.padding(8.dp)
                                        )
                                    }
                                    IconButton(onClick = onNextEp) {
                                        Icon(Icons.AutoMirrored.Filled.NavigateNext, contentDescription = "Next", tint = Color.White)
                                    }
                                }
                            }
                        }
                    }
                    if (!isLocked && kotlin.math.abs(swipeDragSum) > 16f) {
                        val goingNext = swipeDragSum < 0f
                        val ready = kotlin.math.abs(swipeDragSum) >= swipeThresholdPx
                        val label = when {
                            goingNext && ready -> "↑ Lepas untuk Episode Berikutnya"
                            !goingNext && ready -> "↓ Lepas untuk Episode Sebelumnya"
                            goingNext -> "↑ Geser ke atas untuk Episode Berikutnya"
                            else -> "↓ Geser ke bawah untuk Episode Sebelumnya"
                        }
                        Surface(
                            color = if (ready) GoldBright.copy(alpha = 0.92f) else Color.Black.copy(alpha = 0.72f),
                            shape = RoundedCornerShape(18.dp),
                            modifier = Modifier
                                .align(Alignment.Center)
                                .padding(horizontal = 24.dp)
                        ) {
                            Text(
                                text = label,
                                color = if (ready) Color.Black else Color.White,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                            )
                        }
                    }
                }

                // Controls, Display Mode Switcher, Server Selector & Episode List in Inline Mode
                if (!isFullscreen) {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        item {
                            // Explicit Tampilan Selector + CC Subtitle/Translate + Engine Switcher Toolbar
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                FilterChip(
                                    selected = !isFullscreen,
                                    onClick = { isFullscreen = false },
                                    label = { Text("Tampilan Saat Ini", fontSize = 11.sp) }
                                )
                                FilterChip(
                                    selected = isFullscreen,
                                    onClick = { isFullscreen = true },
                                    leadingIcon = {
                                        Icon(Icons.Default.Fullscreen, contentDescription = null, modifier = Modifier.size(15.dp))
                                    },
                                    label = { Text("Fullscreen", fontSize = 11.sp) }
                                )
                                FilterChip(
                                    selected = false,
                                    onClick = { showEpisodeSheet = true },
                                    leadingIcon = {
                                        Icon(Icons.AutoMirrored.Filled.List, contentDescription = null, modifier = Modifier.size(15.dp))
                                    },
                                    label = { Text("Daftar Ep", fontSize = 11.sp) }
                                )
                                FilterChip(
                                    selected = state.aiAutoTranslateEnabled,
                                    onClick = { onToggleAiTranslate() },
                                    leadingIcon = {
                                        Icon(Icons.Default.Translate, contentDescription = null, modifier = Modifier.size(15.dp))
                                    },
                                    label = {
                                        Text(
                                            if (state.aiAutoTranslateEnabled) "AI Translate ON" else "AI Translate",
                                            fontSize = 11.sp
                                        )
                                    }
                                )
                                FilterChip(
                                    selected = state.ccEnabled,
                                    onClick = { showCcDialog = true },
                                    leadingIcon = {
                                        Icon(Icons.Default.ClosedCaption, contentDescription = null, modifier = Modifier.size(15.dp))
                                    },
                                    label = {
                                        val ccLbl = if (state.ccEnabled) "CC (${state.ccTargetLang.uppercase()})" else "CC Off"
                                        Text(ccLbl, fontSize = 11.sp)
                                    }
                                )
                                if (stream != null && stream.isDirectMedia) {
                                    FilterChip(
                                        selected = !state.forceEmbedWebView,
                                        onClick = onToggleEmbedMode,
                                        label = {
                                            Text(if (state.forceEmbedWebView) "Pakai Media3" else "Web Player", fontSize = 11.sp)
                                        }
                                    )
                                }
                            }

                            Spacer(Modifier.height(8.dp))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Surface(
                                    color = Color(0xFF1F2937),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.clickable(onClick = onPrevEp)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(Icons.AutoMirrored.Filled.NavigateBefore, contentDescription = null, tint = Color.White)
                                        Text("Prev Ep", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                    }
                                }
                                Surface(
                                    color = VioletPrimary,
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.clickable(onClick = onNextEp)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text("Next Ep", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                        Icon(Icons.AutoMirrored.Filled.NavigateNext, contentDescription = null, tint = Color.White)
                                    }
                                }
                            }

                            if (state.servers.isNotEmpty()) {
                                Spacer(Modifier.height(10.dp))
                                Text(
                                    text = "Pilih Server / Kualitas",
                                    color = Color.White,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState())
                                        .padding(vertical = 6.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    state.servers.forEach { srv ->
                                        FilterChip(
                                            selected = state.activeServer == srv,
                                            onClick = { onSelectServer(srv) },
                                            label = { Text(srv.name, fontSize = 11.sp) }
                                        )
                                    }
                                }
                            }

                            val allEps = state.seriesDetail?.episodes.orEmpty()
                            if (allEps.isNotEmpty()) {
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = "Episode Lainnya (${allEps.size})",
                                    color = Color.White,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }

                        val allEps = state.seriesDetail?.episodes.orEmpty()
                        items(allEps, key = { it.id }) { epItem ->
                            val isCurrent = epItem.id == ep.id
                            Surface(
                                color = if (isCurrent) VioletPrimary.copy(alpha = 0.25f) else Color(0xFF151722),
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onSelectEpisode(epItem) }
                            ) {
                                Row(
                                    modifier = Modifier.padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.PlayArrow,
                                        contentDescription = null,
                                        tint = if (isCurrent) GoldBright else Color.Gray,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        text = epItem.title,
                                        color = if (isCurrent) GoldBright else Color.White,
                                        fontSize = 12.sp,
                                        fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Normal,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCcDialog) {
        val langOptions = listOf(
            "orig" to "Asli (Original)",
            "id" to "Indonesia",
            "en" to "English",
            "ms" to "Melayu",
            "ja" to "Jepang",
            "ko" to "Korea",
            "zh-CN" to "Mandarin"
        )
        ModalBottomSheet(onDismissRequest = { showCcDialog = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Default.ClosedCaption, contentDescription = null, tint = VioletPrimary)
                        Text("Subtitle / CC & Terjemahan", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    }
                    Switch(checked = state.ccEnabled, onCheckedChange = { onToggleCc() })
                }

                val tracks = (stream?.subtitles.orEmpty() + state.discoveredSubTracks).distinctBy { it.url }
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("AI Auto-Translate (Mode YouTube)", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                            Text(
                                text = state.aiAutoTranslateStatus.ifBlank {
                                    "Cari subtitle otomatis & terjemahkan live speech jika CC kosong"
                                },
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(checked = state.aiAutoTranslateEnabled, onCheckedChange = { onToggleAiTranslate() })
                    }
                }
                if (state.aiAutoTranslateEnabled) {
                    val speechLangs = listOf(
                        "en-US" to "Audio English",
                        "ja-JP" to "Audio Jepang",
                        "ko-KR" to "Audio Korea",
                        "zh-CN" to "Audio Mandarin"
                    )
                    Text("Bahasa Suara Asli (untuk Live Speech AI):", fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        speechLangs.forEach { (tag, label) ->
                            FilterChip(
                                selected = state.aiSpeechSourceLang == tag,
                                onClick = { onSelectAiSpeechLang(tag) },
                                label = { Text(label, fontSize = 11.sp) }
                            )
                        }
                    }
                }
                if (tracks.isNotEmpty()) {
                    Text("Track Subtitle Stream (${tracks.size})", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        tracks.forEach { tr ->
                            FilterChip(
                                selected = state.activeSubTrack?.url == tr.url,
                                onClick = { onSelectSubTrack(tr) },
                                label = { Text("${tr.label} (${tr.lang})", fontSize = 12.sp) }
                            )
                        }
                    }
                } else {
                    Text(
                        text = if (useNativeExo) {
                            "Otomatis menangkap subtitle tersemat / HLS cues jika tersedia di stream."
                        } else {
                            "Mode Web Player menggunakan kontrol CC bawaan pemutar embed."
                        },
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.Default.Translate, contentDescription = null, tint = VioletPrimary, modifier = Modifier.size(18.dp))
                    Text("Terjemahkan Subtitle ke:", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                    if (state.isTranslatingSubs) {
                        CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    langOptions.forEach { (code, label) ->
                        FilterChip(
                            selected = state.ccTargetLang == code,
                            onClick = { onSelectCcLang(code) },
                            label = { Text(label, fontSize = 12.sp) }
                        )
                    }
                }
                Spacer(Modifier.height(16.dp))
            }
        }
    }

    if (showEpisodeSheet) {
        val allEps = state.seriesDetail?.episodes.orEmpty()
        ModalBottomSheet(onDismissRequest = { showEpisodeSheet = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 8.dp)
            ) {
                Text("Daftar Episode (${allEps.size})", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                Spacer(Modifier.height(10.dp))
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.height(340.dp)
                ) {
                    items(allEps, key = { it.id }) { epItem ->
                        val isCur = epItem.id == ep.id
                        Surface(
                            color = if (isCur) VioletPrimary.copy(alpha = 0.25f) else MaterialTheme.colorScheme.surfaceVariant,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    showEpisodeSheet = false
                                    onSelectEpisode(epItem)
                                }
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Default.PlayArrow,
                                    contentDescription = null,
                                    tint = if (isCur) GoldBright else VioletPrimary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = epItem.title,
                                    color = if (isCur) GoldBright else MaterialTheme.colorScheme.onSurface,
                                    fontWeight = if (isCur) FontWeight.Bold else FontWeight.Normal,
                                    fontSize = 13.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
                Spacer(Modifier.height(16.dp))
            }
        }
    }
}

@Composable
private fun VideoCategoryDirectorySection(
    categories: List<Pair<String, List<VideoSeries>>>,
    bookmarkedKeys: Set<String>,
    onToggleBookmark: (VideoSeries) -> Unit,
    onItemClick: (VideoSeries) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column(modifier = Modifier.padding(horizontal = 16.dp)) {
            Text("Daftar Lengkap Video per Kategori", fontWeight = FontWeight.Bold, fontSize = 18.sp)
            Text("Semua koleksi dari seluruh sumber video aktif", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        categories.forEach { (catTitle, list) ->
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Surface(
                    color = VioletPrimary.copy(alpha = 0.16f),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(catTitle, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = VioletPrimary)
                        Text("${list.size} judul", fontSize = 11.sp, color = GoldBright, fontWeight = FontWeight.SemiBold)
                    }
                }
                list.forEach { item ->
                    val isSaved = bookmarkedKeys.contains("${item.source}_${item.id}")
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        tonalElevation = 1.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onItemClick(item) }
                    ) {
                        Row(
                            modifier = Modifier.padding(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            AsyncImage(
                                model = item.posterUrl,
                                contentDescription = item.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .width(48.dp)
                                    .aspectRatio(0.75f)
                                    .clip(RoundedCornerShape(6.dp))
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(item.title, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    text = "${item.source.label} • ${item.status} ${if (item.episodeBadge.isNotBlank()) "• ${item.episodeBadge}" else ""}",
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            IconButton(onClick = { onToggleBookmark(item) }, modifier = Modifier.size(30.dp)) {
                                Icon(
                                    imageVector = if (isSaved) Icons.Default.Bookmark else Icons.Default.BookmarkBorder,
                                    contentDescription = "Bookmark",
                                    tint = if (isSaved) GoldBright else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun formatDurationMs(ms: Long): String {
    if (ms <= 0L) return "00:00"
    val totalSec = ms / 1000L
    val h = totalSec / 3600L
    val m = (totalSec % 3600L) / 60L
    val s = totalSec % 60L
    return if (h > 0L) {
        String.format(Locale.US, "%d:%02d:%02d", h, m, s)
    } else {
        String.format(Locale.US, "%02d:%02d", m, s)
    }
}

private fun enqueueOfflineVideoDownload(
    context: Context,
    title: String,
    url: String,
    referer: String?
) {
    runCatching {
        val safeName = title.replace(Regex("[^a-zA-Z0-9._\\- ]"), "_").take(50).trim().ifBlank { "video" }
        val ext = if (url.contains(".m3u8", true)) ".m3u8" else ".mp4"
        val req = DownloadManager.Request(url.toUri())
            .setTitle("FH Multimedia • $title")
            .setDescription("Mengunduh video untuk ditonton offline")
            .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
            .setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, "FH_Multimedia_$safeName$ext")
        req.addRequestHeader("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 Chrome/131.0.0.0 Safari/537.36")
        if (!referer.isNullOrBlank()) req.addRequestHeader("Referer", referer)
        val dm = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
        dm.enqueue(req)
        Toast.makeText(context, "Mengunduh ke Download/FH_Multimedia_$safeName$ext", Toast.LENGTH_LONG).show()
    }.onFailure {
        Toast.makeText(context, "Stream tipe ini tidak mendukung unduhan langsung", Toast.LENGTH_SHORT).show()
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

private fun proxyGetWithDoh(
    client: OkHttpClient,
    url: String,
    requestHeaders: Map<String, String>,
    defaultReferer: String?
): WebResourceResponse? {
    if (!url.startsWith("http://") && !url.startsWith("https://")) return null
    return runCatching {
        val reqBuilder = Request.Builder().url(url).get()
        requestHeaders.forEach { (k, v) ->
            if (k.isNotBlank() && v.isNotBlank() && !k.equals("Host", ignoreCase = true)) {
                reqBuilder.header(k, v)
            }
        }
        if (requestHeaders.keys.none { it.equals("Cookie", ignoreCase = true) }) {
            CookieManager.getInstance().getCookie(url)?.takeIf { it.isNotBlank() }?.let { cookie ->
                reqBuilder.header("Cookie", cookie)
            }
        }
        if (requestHeaders.keys.none { it.equals("Referer", ignoreCase = true) } && !defaultReferer.isNullOrBlank()) {
            reqBuilder.header("Referer", defaultReferer)
        }
        val resp = client.newCall(reqBuilder.build()).execute()
        if (resp.code == 204 || resp.code == 304 || resp.code == 403) {
            resp.close()
            return null
        }
        val body = resp.body
        if (body == null) {
            resp.close()
            return null
        }
        val cookieMgr = CookieManager.getInstance()
        resp.headers("Set-Cookie").forEach { sc ->
            if (sc.isNotBlank()) cookieMgr.setCookie(url, sc)
        }
        val contentType = resp.header("Content-Type").orEmpty()
        val mime = contentType.substringBefore(";").trim().ifBlank { "application/octet-stream" }
        val charset = contentType.substringAfter("charset=", "").substringBefore(";").trim().ifBlank { "utf-8" }
        val outHeaders = mutableMapOf<String, String>()
        resp.headers.forEach { (name, value) ->
            val low = name.lowercase()
            if (low != "x-frame-options" && low != "content-security-policy") {
                outHeaders[name] = value
            }
        }
        outHeaders["Access-Control-Allow-Origin"] = "*"
        outHeaders["Access-Control-Allow-Headers"] = "*"
        val reason = resp.message.ifBlank { "OK" }
        WebResourceResponse(
            mime,
            charset,
            resp.code.coerceIn(100, 599),
            reason,
            outHeaders,
            body.byteStream()
        )
    }.getOrNull()
}

private const val WEB_LIVE_CAPTION_CAPTURE_JS = """
    (function() {
        try {
            if (window.__fhCaptionHooked) return;
            window.__fhCaptionHooked = true;
            var lastSent = '';
            var sendCue = function(txt) {
                var clean = (txt || '').replace(/\s+/g, ' ').trim();
                if (clean && clean !== lastSent) {
                    lastSent = clean;
                    if (window.FhVideoSubBridge && window.FhVideoSubBridge.onCaption) {
                        window.FhVideoSubBridge.onCaption(clean);
                    }
                }
            };
            var scanDomAndTracks = function() {
                try {
                    var vids = document.querySelectorAll('video');
                    for (var i = 0; i < vids.length; i++) {
                        var tracks = vids[i].textTracks;
                        if (tracks) {
                            for (var j = 0; j < tracks.length; j++) {
                                var tr = tracks[j];
                                if (tr.mode === 'disabled') tr.mode = 'hidden';
                                if (tr.activeCues && tr.activeCues.length > 0) {
                                    var lines = [];
                                    for (var k = 0; k < tr.activeCues.length; k++) {
                                        if (tr.activeCues[k].text) lines.push(tr.activeCues[k].text);
                                    }
                                    if (lines.length > 0) sendCue(lines.join(' '));
                                }
                            }
                        }
                    }
                    var selectors = '.jw-text-track-cue, .vjs-text-track-display, .plyr__captions, [class*="caption-text"], [class*="subtitle-text"]';
                    var nodes = document.querySelectorAll(selectors);
                    for (var n = 0; n < nodes.length; n++) {
                        var t = nodes[n].innerText || '';
                        if (t.trim().length > 1) sendCue(t);
                    }
                } catch (e) {}
            };
            setInterval(scanDomAndTracks, 450);
        } catch (e) {}
    })();
"""
