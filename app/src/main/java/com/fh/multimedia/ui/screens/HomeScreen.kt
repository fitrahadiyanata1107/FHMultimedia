package com.fh.multimedia.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.LibraryBooks
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Casino
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.filled.Update
import androidx.compose.material.icons.filled.Whatshot
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.fh.multimedia.R
import com.fh.multimedia.data.model.Comic
import com.fh.multimedia.data.model.NovelItem
import com.fh.multimedia.data.model.ReadingHistoryEntry
import com.fh.multimedia.data.model.SourceFilter
import com.fh.multimedia.data.model.VideoSeries
import com.fh.multimedia.ui.components.ComicGridCard
import com.fh.multimedia.ui.components.ErrorRetryBox
import com.fh.multimedia.ui.components.LoadingCenter
import com.fh.multimedia.ui.components.PaginationFooter
import com.fh.multimedia.ui.components.ShimmerLoadingGrid
import com.fh.multimedia.ui.components.filterComicsByPreferences
import com.fh.multimedia.ui.components.shouldBlurCover
import com.fh.multimedia.ui.theme.GoldBright
import com.fh.multimedia.ui.theme.VioletDeep
import com.fh.multimedia.ui.theme.VioletPrimary
import com.fh.multimedia.ui.viewmodel.MainViewModel
import com.fh.multimedia.ui.viewmodel.NovelViewModel
import com.fh.multimedia.ui.viewmodel.VideoViewModel

@Composable
fun HomeScreen(
    viewModel: MainViewModel,
    onComicClick: (String) -> Unit,
    onResumeChapter: (mangaId: String, chapterId: String, pageIndex: Int) -> Unit,
    onNavigateToSearch: () -> Unit,
    modifier: Modifier = Modifier,
    isUnifiedDiscover: Boolean = true,
    videoViewModel: VideoViewModel? = null,
    novelViewModel: NovelViewModel? = null,
    onVideoClick: (VideoSeries) -> Unit = {},
    onNovelClick: (NovelItem) -> Unit = {}
) {
    val homeState by viewModel.homeState.collectAsStateWithLifecycle()
    val prefs by viewModel.preferences.collectAsStateWithLifecycle()
    val history by viewModel.history.collectAsStateWithLifecycle()
    val bookmarks by viewModel.bookmarks.collectAsStateWithLifecycle()
    val bookmarkedIds = bookmarks.map { it.comic.id }.toSet()
    val videoState = videoViewModel?.state?.collectAsStateWithLifecycle()?.value
    val novelState = novelViewModel?.state?.collectAsStateWithLifecycle()?.value
    var unifiedFilterIdx by remember { mutableIntStateOf(0) } // 0=Semua, 1=Komik, 2=Novel, 3=Movies
    var expandedComicSection by remember { mutableStateOf<Pair<String, List<Comic>>?>(null) }
    val listState = rememberLazyListState()

    LaunchedEffect(isUnifiedDiscover, unifiedFilterIdx) {
        if (!isUnifiedDiscover) {
            viewModel.ensureComicCatalogLoaded()
        } else {
            when (unifiedFilterIdx) {
                2 -> novelViewModel?.ensureLoaded()
                3 -> videoViewModel?.ensureLoaded()
            }
        }
    }
    val showComicsInDiscover = !isUnifiedDiscover || unifiedFilterIdx == 0 || unifiedFilterIdx == 1
    val showNovelsInDiscover = isUnifiedDiscover && (unifiedFilterIdx == 0 || unifiedFilterIdx == 2)
    val showVideosInDiscover = isUnifiedDiscover && (unifiedFilterIdx == 0 || unifiedFilterIdx == 3)

    val topComics = filterComicsByPreferences(homeState.topComics, prefs)
    val popularComics = filterComicsByPreferences(homeState.popularComics, prefs)
    val randomComics = filterComicsByPreferences(homeState.randomDiscover, prefs)
    val latestComics = filterComicsByPreferences(homeState.latestComics, prefs)

    val komikuPopular = homeState.komikuPopular
    val komikuHot = homeState.komikuHot
    val komikuManhwa = homeState.komikuManhwa
    val komikuManhua = homeState.komikuManhua
    val komikuLatest = homeState.komikuLatest
    val bacakomikLatest = homeState.bacakomikLatest
    val komikindoLatest = homeState.komikindoLatest
    val shinigamiLatest = homeState.shinigamiLatest
    val weebCentralLatest = homeState.weebCentralLatest
    val mangaPillLatest = homeState.mangaPillLatest
    val kaizenPopular = homeState.kaizenPopular
    val kaizenAction = homeState.kaizenAction
    val kaizenRomance = homeState.kaizenRomance
    val anilistTrending = homeState.anilistTrending
    val jikanTop = homeState.jikanTop
    val kitsuTrending = homeState.kitsuTrending

    val selectedSource = homeState.selectedSource
    val showDex = showComicsInDiscover && (selectedSource == SourceFilter.ALL || selectedSource == SourceFilter.MANGADEX)
    val showKomiku = showComicsInDiscover && (selectedSource == SourceFilter.ALL || selectedSource == SourceFilter.KOMIKU)
    val showBacaKomik = showComicsInDiscover && (selectedSource == SourceFilter.ALL || selectedSource == SourceFilter.BACAKOMIK)
    val showKomikIndo = showComicsInDiscover && (selectedSource == SourceFilter.ALL || selectedSource == SourceFilter.KOMIKINDO)
    val showShinigami = showComicsInDiscover && (selectedSource == SourceFilter.ALL || selectedSource == SourceFilter.SHINIGAMI)
    val showWeebCentral = showComicsInDiscover && (selectedSource == SourceFilter.ALL || selectedSource == SourceFilter.WEEBCENTRAL)
    val showMangaPill = showComicsInDiscover && (selectedSource == SourceFilter.ALL || selectedSource == SourceFilter.MANGAPILL)
    val showKaizen = showComicsInDiscover && (selectedSource == SourceFilter.ALL || selectedSource == SourceFilter.KAIZEN)
    val showAniList = showComicsInDiscover && (selectedSource == SourceFilter.ALL || selectedSource == SourceFilter.ANILIST)
    val showJikan = showComicsInDiscover && (selectedSource == SourceFilter.ALL || selectedSource == SourceFilter.JIKAN)
    val showKitsu = showComicsInDiscover && (selectedSource == SourceFilter.ALL || selectedSource == SourceFilter.KITSU)

    val combinedLatest = when (selectedSource) {
        SourceFilter.MANGADEX -> latestComics
        SourceFilter.KOMIKU -> komikuLatest
        SourceFilter.BACAKOMIK -> bacakomikLatest
        SourceFilter.KOMIKINDO -> komikindoLatest
        SourceFilter.SHINIGAMI -> shinigamiLatest
        SourceFilter.WEEBCENTRAL -> weebCentralLatest
        SourceFilter.MANGAPILL -> mangaPillLatest
        SourceFilter.KAIZEN -> kaizenPopular
        SourceFilter.ANILIST -> anilistTrending
        SourceFilter.JIKAN -> jikanTop
        SourceFilter.KITSU -> kitsuTrending
        SourceFilter.ALL -> {
            // Prioritas Bahasa Indonesia (Komiku, BacaKomik, KomikIndo, Shinigami) -> English (WeebCentral, MangaPill, Kaizen, MangaDex)
            (komikuLatest + bacakomikLatest + komikindoLatest + shinigamiLatest + weebCentralLatest + mangaPillLatest + kaizenPopular + latestComics)
                .distinctBy { it.id }
        }
    }

    if (homeState.isLoading && combinedLatest.isEmpty()) {
        Column(
            verticalArrangement = Arrangement.spacedBy(16.dp),
            modifier = modifier.fillMaxSize().padding(top = 16.dp)
        ) {
            ShimmerLoadingGrid()
            LoadingCenter(caption = "Memuat katalog terbaru...")
        }
        return
    }

    val shouldTriggerLoadMore by remember {
        derivedStateOf {
            val lastVisible = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            val total = listState.layoutInfo.totalItemsCount
            total > 4 && lastVisible >= total - 3
        }
    }
    LaunchedEffect(shouldTriggerLoadMore) {
        if (shouldTriggerLoadMore && showComicsInDiscover && !homeState.isLoadingMore && homeState.canLoadMore) {
            viewModel.loadMoreLatest()
        }
    }

    LazyColumn(
        state = listState,
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        if (!isUnifiedDiscover) {
            item {
                val comicScheduleItems = remember(homeState.latestComics, homeState.popularComics) {
                    (homeState.latestComics + homeState.popularComics)
                        .distinctBy { it.id }
                        .map { c ->
                            com.fh.multimedia.ui.components.ScheduleCardItem(
                                id = c.id,
                                title = c.title,
                                badge = c.status,
                                subtitle = c.source?.label ?: "Komik",
                                posterUrl = c.coverImageUrl,
                                onClick = { onComicClick(c.id) }
                            )
                        }
                }
                com.fh.multimedia.ui.components.WeeklyScheduleBar(
                    title = "Jadwal Update Komik",
                    items = comicScheduleItems
                )
            }
        }
        // Hero Banner hanya di tab Komik, bukan di Discover
        if (!isUnifiedDiscover) {
            item {
                HeroBanner(
                    featuredComic = topComics.firstOrNull() ?: komikuPopular.firstOrNull() ?: popularComics.firstOrNull(),
                    onBrowseClick = onNavigateToSearch,
                    onFeaturedClick = { id -> onComicClick(id) },
                    onRandomClick = {
                        val pool = randomComics.ifEmpty { combinedLatest }
                        pool.randomOrNull()?.let { onComicClick(it.id) }
                    }
                )
            }
        }

        // Library Type Switcher (Discover = Semua Komik / Novel / Movies)
        if (isUnifiedDiscover) {
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(
                        "Semua (Komik/Novel/Movies)" to Icons.Default.Apps,
                        "Komik" to Icons.AutoMirrored.Filled.LibraryBooks,
                        "Novel" to Icons.AutoMirrored.Filled.MenuBook,
                        "Movies & Video" to Icons.Default.PlayCircle
                    ).forEachIndexed { idx, (lbl, ic) ->
                        FilterChip(
                            selected = unifiedFilterIdx == idx,
                            onClick = { unifiedFilterIdx = idx },
                            leadingIcon = {
                                Icon(
                                    imageVector = ic,
                                    contentDescription = null,
                                    modifier = Modifier.size(15.dp)
                                )
                            },
                            label = { Text(lbl, fontSize = 12.sp, fontWeight = FontWeight.SemiBold) }
                        )
                    }
                }
            }
        }

        // Movies & Video Carousel in Unified Discover
        if (showVideosInDiscover && videoState != null) {
            val discoverVideos = (videoState.moviesTrending + videoState.moviesIndonesia + videoState.aniwaysTrending + videoState.moviesHdList + videoState.latestUploads)
                .filter { !videoState.unplayableKeys.contains("${it.source}_${it.id}") }
                .distinctBy { "${it.source}_${it.id}" }
                .take(24)
            if (discoverVideos.isNotEmpty()) {
                item {
                    SectionHeader(
                        title = "Movies, Drama & Anime Terbaru",
                        subtitle = "Video & Serial Multi-Sub",
                        icon = Icons.Default.Movie,
                        iconTint = GoldBright
                    )
                    Spacer(Modifier.height(10.dp))
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(discoverVideos, key = { "dv_${it.source}_${it.id}" }) { vid ->
                            Card(
                                modifier = Modifier
                                    .width(136.dp)
                                    .clickable { onVideoClick(vid) },
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Column {
                                    AsyncImage(
                                        model = vid.posterUrl,
                                        contentDescription = vid.title,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(175.dp)
                                    )
                                    Text(
                                        text = vid.title,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.padding(8.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Novel Carousel in Unified Discover
        if (showNovelsInDiscover && novelState != null) {
            val discoverNovels = (novelState.sekteNovel + novelState.novelRingan + novelState.kakuyomu + novelState.syosetu)
                .distinctBy { "${it.source}_${it.id}" }
                .take(18)
            if (discoverNovels.isNotEmpty()) {
                item {
                    SectionHeader(
                        title = "Novel & Light Novel Terbaru",
                        subtitle = "Sub Indo, Syosetu & Kakuyomu",
                        icon = Icons.AutoMirrored.Filled.MenuBook,
                        iconTint = Color(0xFFA78BFA)
                    )
                    Spacer(Modifier.height(10.dp))
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(discoverNovels, key = { "dn_${it.source}_${it.id}" }) { nov ->
                            Card(
                                modifier = Modifier
                                    .width(148.dp)
                                    .clickable { onNovelClick(nov) },
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Column(modifier = Modifier.padding(10.dp)) {
                                    Text(
                                        text = nov.source.label,
                                        fontSize = 10.sp,
                                        color = VioletPrimary,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Spacer(Modifier.height(4.dp))
                                    Text(
                                        text = nov.title,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 3,
                                        overflow = TextOverflow.Ellipsis,
                                        lineHeight = 16.sp
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Comic Source Switcher
        if (showComicsInDiscover) {
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SourceFilter.entries.forEach { src ->
                        val srcIcon = when (src) {
                            SourceFilter.ALL -> Icons.Default.Apps
                            SourceFilter.KOMIKU, SourceFilter.BACAKOMIK, SourceFilter.KOMIKINDO, SourceFilter.SHINIGAMI -> Icons.Default.Translate
                            SourceFilter.KAIZEN -> Icons.Default.Whatshot
                            SourceFilter.ANILIST, SourceFilter.JIKAN, SourceFilter.KITSU -> Icons.Default.Star
                            else -> Icons.Default.Public
                        }
                        FilterChip(
                            selected = selectedSource == src,
                            onClick = { viewModel.selectHomeSource(src) },
                            leadingIcon = {
                                Icon(srcIcon, contentDescription = null, modifier = Modifier.size(14.dp))
                            },
                            label = { Text(src.label, fontSize = 12.sp) }
                        )
                    }
                }
            }
        }

        // Continue Reading
        if (showComicsInDiscover && history.isNotEmpty()) {
            item {
                SectionHeader(
                    title = "Continue Reading",
                    subtitle = "Pick up right where you left off",
                    icon = Icons.Default.History,
                    iconTint = Color(0xFF22D3EE)
                )
                Spacer(Modifier.height(10.dp))
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(history.take(10), key = { it.comic.id }) { entry ->
                        ContinueReadingCard(
                            entry = entry,
                            onClick = {
                                val ch = entry.lastChapter
                                if (ch != null) {
                                    onResumeChapter(entry.comic.id, ch.id, entry.lastPageIndex)
                                } else {
                                    onComicClick(entry.comic.id)
                                }
                            }
                        )
                    }
                }
            }
        }

        // Komiku Populer (Bahasa Indonesia)
        if (showKomiku && komikuPopular.isNotEmpty()) {
            item {
                SectionHeader(
                    title = "Komiku Rekomendasi (ID)",
                    subtitle = "Komik populer Bahasa Indonesia",
                    icon = Icons.Default.Whatshot,
                    iconTint = Color(0xFF22D3EE),
                    actionLabel = "Semua (${komikuPopular.size})",
                    onActionClick = { expandedComicSection = "Komiku Rekomendasi (ID)" to komikuPopular }
                )
                Spacer(Modifier.height(10.dp))
                HorizontalComicCarousel(
                    comics = komikuPopular,
                    bookmarkedIds = bookmarkedIds,
                    blurCheck = { false },
                    onComicClick = onComicClick
                )
            }
        }

        // Komiku Manhwa
        if (showKomiku && komikuManhwa.isNotEmpty()) {
            item {
                SectionHeader(
                    title = "Manhwa Korea (ID)",
                    subtitle = "Koleksi manhwa pilihan dari Komiku",
                    actionLabel = "Semua (${komikuManhwa.size})",
                    onActionClick = { expandedComicSection = "Manhwa Korea (ID)" to komikuManhwa }
                )
                Spacer(Modifier.height(10.dp))
                HorizontalComicCarousel(
                    comics = komikuManhwa,
                    bookmarkedIds = bookmarkedIds,
                    blurCheck = { false },
                    onComicClick = onComicClick
                )
            }
        }

        // Komiku Manhua
        if (showKomiku && komikuManhua.isNotEmpty()) {
            item {
                SectionHeader(
                    title = "Manhua China (ID)",
                    subtitle = "Koleksi manhua pilihan dari Komiku",
                    actionLabel = "Semua (${komikuManhua.size})",
                    onActionClick = { expandedComicSection = "Manhua China (ID)" to komikuManhua }
                )
                Spacer(Modifier.height(10.dp))
                HorizontalComicCarousel(
                    comics = komikuManhua,
                    bookmarkedIds = bookmarkedIds,
                    blurCheck = { false },
                    onComicClick = onComicClick
                )
            }
        }

        // Komiku Hot
        if (showKomiku && komikuHot.isNotEmpty()) {
            item {
                SectionHeader(
                    title = "Komiku Hot",
                    subtitle = "Sedang ramai dibaca minggu ini",
                    actionLabel = "Semua (${komikuHot.size})",
                    onActionClick = { expandedComicSection = "Komiku Hot" to komikuHot }
                )
                Spacer(Modifier.height(10.dp))
                HorizontalComicCarousel(
                    comics = komikuHot,
                    bookmarkedIds = bookmarkedIds,
                    blurCheck = { false },
                    onComicClick = onComicClick
                )
            }
        }

        // BacaKomik (Bahasa Indonesia)
        if (showBacaKomik && bacakomikLatest.isNotEmpty()) {
            item {
                SectionHeader(
                    title = "BacaKomik Update (ID)",
                    subtitle = "Rilis terbaru Bahasa Indonesia dari BacaKomik",
                    actionLabel = "Semua (${bacakomikLatest.size})",
                    onActionClick = { expandedComicSection = "BacaKomik Update (ID)" to bacakomikLatest }
                )
                Spacer(Modifier.height(10.dp))
                HorizontalComicCarousel(
                    comics = bacakomikLatest,
                    bookmarkedIds = bookmarkedIds,
                    blurCheck = { false },
                    onComicClick = onComicClick
                )
            }
        }

        // KomikIndo (Bahasa Indonesia)
        if (showKomikIndo && komikindoLatest.isNotEmpty()) {
            item {
                SectionHeader(
                    title = "KomikIndo Update (ID)",
                    subtitle = "Koleksi komik Bahasa Indonesia dari KomikIndo",
                    actionLabel = "Semua (${komikindoLatest.size})",
                    onActionClick = { expandedComicSection = "KomikIndo Update (ID)" to komikindoLatest }
                )
                Spacer(Modifier.height(10.dp))
                HorizontalComicCarousel(
                    comics = komikindoLatest,
                    bookmarkedIds = bookmarkedIds,
                    blurCheck = { false },
                    onComicClick = onComicClick
                )
            }
        }

        // Shinigami ID (API v1)
        if (showShinigami && shinigamiLatest.isNotEmpty()) {
            item {
                SectionHeader(
                    title = "Shinigami ID",
                    subtitle = "Project komik Bahasa Indonesia resolusi tinggi dari Shinigami",
                    actionLabel = "Semua (${shinigamiLatest.size})",
                    onActionClick = { expandedComicSection = "Shinigami ID" to shinigamiLatest }
                )
                Spacer(Modifier.height(10.dp))
                HorizontalComicCarousel(
                    comics = shinigamiLatest,
                    bookmarkedIds = bookmarkedIds,
                    blurCheck = { false },
                    onComicClick = onComicClick
                )
            }
        }

        // WeebCentral (English)
        if (showWeebCentral && weebCentralLatest.isNotEmpty()) {
            item {
                SectionHeader(
                    title = "WeebCentral (EN)",
                    subtitle = "High-resolution English manga & manhwa chapters",
                    actionLabel = "Semua (${weebCentralLatest.size})",
                    onActionClick = { expandedComicSection = "WeebCentral (EN)" to weebCentralLatest }
                )
                Spacer(Modifier.height(10.dp))
                HorizontalComicCarousel(
                    comics = weebCentralLatest,
                    bookmarkedIds = bookmarkedIds,
                    blurCheck = { false },
                    onComicClick = onComicClick
                )
            }
        }

        // MangaPill (Kototoro / English)
        if (showMangaPill && mangaPillLatest.isNotEmpty()) {
            item {
                SectionHeader(
                    title = "MangaPill / Kototoro (EN)",
                    subtitle = "Kototoro library English comics & manga",
                    actionLabel = "Semua (${mangaPillLatest.size})",
                    onActionClick = { expandedComicSection = "MangaPill / Kototoro (EN)" to mangaPillLatest }
                )
                Spacer(Modifier.height(10.dp))
                HorizontalComicCarousel(
                    comics = mangaPillLatest,
                    bookmarkedIds = bookmarkedIds,
                    blurCheck = { false },
                    onComicClick = onComicClick
                )
            }
        }

        // Kaizen Manga (serene-brew/kaizen-app - per kategori)
        if (showKaizen && kaizenPopular.isNotEmpty()) {
            item {
                SectionHeader(
                    title = "Kaizen Manga Popular (EN)",
                    subtitle = "Koleksi populer dari Kaizen App",
                    actionLabel = "Semua (${kaizenPopular.size})",
                    onActionClick = { expandedComicSection = "Kaizen Manga Popular (EN)" to kaizenPopular }
                )
                Spacer(Modifier.height(10.dp))
                HorizontalComicCarousel(
                    comics = kaizenPopular,
                    bookmarkedIds = bookmarkedIds,
                    blurCheck = { false },
                    onComicClick = onComicClick
                )
            }
        }
        if (showKaizen && kaizenAction.isNotEmpty()) {
            item {
                SectionHeader(
                    title = "Kaizen: Action & Fantasy",
                    subtitle = "Kategori Action & Fantasy dari Kaizen App",
                    actionLabel = "Semua (${kaizenAction.size})",
                    onActionClick = { expandedComicSection = "Kaizen: Action & Fantasy" to kaizenAction }
                )
                Spacer(Modifier.height(10.dp))
                HorizontalComicCarousel(
                    comics = kaizenAction,
                    bookmarkedIds = bookmarkedIds,
                    blurCheck = { false },
                    onComicClick = onComicClick
                )
            }
        }
        if (showKaizen && kaizenRomance.isNotEmpty()) {
            item {
                SectionHeader(
                    title = "Kaizen: Romance & Drama",
                    subtitle = "Kategori Romance & Drama dari Kaizen App",
                    actionLabel = "Semua (${kaizenRomance.size})",
                    onActionClick = { expandedComicSection = "Kaizen: Romance & Drama" to kaizenRomance }
                )
                Spacer(Modifier.height(10.dp))
                HorizontalComicCarousel(
                    comics = kaizenRomance,
                    bookmarkedIds = bookmarkedIds,
                    blurCheck = { false },
                    onComicClick = onComicClick
                )
            }
        }

        // AniList Trending (apideposu.com)
        if (showAniList && anilistTrending.isNotEmpty()) {
            item {
                SectionHeader(
                    title = "AniList Trending",
                    subtitle = "Global top trending manga & manhwa",
                    actionLabel = "Semua (${anilistTrending.size})",
                    onActionClick = { expandedComicSection = "AniList Trending" to anilistTrending }
                )
                Spacer(Modifier.height(10.dp))
                HorizontalComicCarousel(
                    comics = anilistTrending,
                    bookmarkedIds = bookmarkedIds,
                    blurCheck = { false },
                    onComicClick = onComicClick
                )
            }
        }

        // Kitsu Top Manga (apideposu.com)
        if (showKitsu && kitsuTrending.isNotEmpty()) {
            item {
                SectionHeader(
                    title = "Kitsu Popular",
                    subtitle = "Most read community titles on Kitsu",
                    actionLabel = "Semua (${kitsuTrending.size})",
                    onActionClick = { expandedComicSection = "Kitsu Popular" to kitsuTrending }
                )
                Spacer(Modifier.height(10.dp))
                HorizontalComicCarousel(
                    comics = kitsuTrending,
                    bookmarkedIds = bookmarkedIds,
                    blurCheck = { false },
                    onComicClick = onComicClick
                )
            }
        }

        // Jikan MyAnimeList Top (apideposu.com)
        if (showJikan && jikanTop.isNotEmpty()) {
            item {
                SectionHeader(
                    title = "MyAnimeList Top (Jikan)",
                    subtitle = "Highest ranked series on MAL",
                    actionLabel = "Semua (${jikanTop.size})",
                    onActionClick = { expandedComicSection = "MyAnimeList Top (Jikan)" to jikanTop }
                )
                Spacer(Modifier.height(10.dp))
                HorizontalComicCarousel(
                    comics = jikanTop,
                    bookmarkedIds = bookmarkedIds,
                    blurCheck = { false },
                    onComicClick = onComicClick
                )
            }
        }

        // MangaDex Top Picks
        if (showDex && topComics.isNotEmpty()) {
            item {
                SectionHeader(
                    title = "MangaDex Top Picks",
                    subtitle = "Curated fan favorites",
                    actionLabel = "Semua (${topComics.size})",
                    onActionClick = { expandedComicSection = "MangaDex Top Picks" to topComics }
                )
                Spacer(Modifier.height(10.dp))
                HorizontalComicCarousel(
                    comics = topComics,
                    bookmarkedIds = bookmarkedIds,
                    blurCheck = { shouldBlurCover(it, prefs) },
                    onComicClick = onComicClick
                )
            }
        }

        // MangaDex Popular Now
        if (showDex && popularComics.isNotEmpty()) {
            item {
                SectionHeader(
                    title = "Most Followed",
                    subtitle = "Trending across MangaDex",
                    actionLabel = "Semua (${popularComics.size})",
                    onActionClick = { expandedComicSection = "Most Followed" to popularComics }
                )
                Spacer(Modifier.height(10.dp))
                HorizontalComicCarousel(
                    comics = popularComics,
                    bookmarkedIds = bookmarkedIds,
                    blurCheck = { shouldBlurCover(it, prefs) },
                    onComicClick = onComicClick
                )
            }
        }

        // Random Discovery
        if (showDex && randomComics.isNotEmpty()) {
            item {
                SectionHeader(
                    title = "Random Discovery",
                    subtitle = "Hidden gems selected for you",
                    actionLabel = "Semua (${randomComics.size})",
                    onActionClick = { expandedComicSection = "Random Discovery" to randomComics }
                )
                Spacer(Modifier.height(10.dp))
                HorizontalComicCarousel(
                    comics = randomComics,
                    bookmarkedIds = bookmarkedIds,
                    blurCheck = { shouldBlurCover(it, prefs) },
                    onComicClick = onComicClick
                )
            }
        }

        // Community Activity Feed
        if (showDex && homeState.forumActivity.isNotEmpty()) {
            item {
                SectionHeader(title = "Community Buzz", subtitle = "Latest discussions on MangaDex Forums")
                Spacer(Modifier.height(10.dp))
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(homeState.forumActivity.take(8), key = { it.id }) { activity ->
                        Card(
                            modifier = Modifier.width(260.dp),
                            shape = RoundedCornerShape(14.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Default.Forum,
                                        contentDescription = null,
                                        tint = VioletPrimary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = activity.username,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Text(
                                        text = activity.timestamp,
                                        fontSize = 10.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = activity.actionTitle,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (activity.snippet.isNotBlank()) {
                                    Spacer(Modifier.height(4.dp))
                                    Text(
                                        text = activity.snippet,
                                        fontSize = 11.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Latest Updates Header
        if (showComicsInDiscover) {
            item {
                SectionHeader(
                    title = "Latest Updates",
                    subtitle = "Freshly released chapters",
                    icon = Icons.Default.Update,
                    iconTint = Color(0xFF22D3EE)
                )
            }

            if (homeState.error != null && combinedLatest.isEmpty()) {
                item {
                    ErrorRetryBox(message = homeState.error ?: "Failed to load", onRetry = { viewModel.loadHome() })
                }
            } else {
                val rows = combinedLatest.chunked(2)
                items(rows) { pair ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp),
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
                        if (pair.size == 1) {
                            Spacer(Modifier.weight(1f))
                        }
                    }
                }

                item {
                    PaginationFooter(
                        isLoadingMore = homeState.isLoadingMore,
                        canLoadMore = homeState.canLoadMore,
                        onLoadMore = { viewModel.loadMoreLatest() }
                    )
                }
            }
        }
    }

    expandedComicSection?.let { (sectionTitle, sectionItems) ->
        Dialog(
            onDismissRequest = { expandedComicSection = null },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth(0.95f)
                    .fillMaxHeight(0.88f),
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surface
            ) {
                Column(modifier = Modifier.fillMaxSize()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = sectionTitle,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${sectionItems.size} komik tersedia",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(onClick = { expandedComicSection = null }) {
                            Icon(Icons.Default.Close, contentDescription = "Tutup")
                        }
                    }
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(2),
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        gridItems(sectionItems, key = { it.id }) { comic ->
                            ComicGridCard(
                                comic = comic,
                                isBookmarked = comic.id in bookmarkedIds,
                                blurCover = shouldBlurCover(comic, prefs),
                                onClick = {
                                    expandedComicSection = null
                                    onComicClick(comic.id)
                                },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HeroBanner(
    featuredComic: Comic?,
    onBrowseClick: () -> Unit,
    onFeaturedClick: (String) -> Unit,
    onRandomClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(
                Brush.linearGradient(
                    listOf(Color(0xFF1E0B4B), Color(0xFF0E1330), Color(0xFF0A1B2E))
                )
            )
            .border(
                width = 1.dp,
                brush = Brush.linearGradient(
                    listOf(Color(0xFF22D3EE).copy(alpha = 0.55f), VioletPrimary.copy(alpha = 0.45f), GoldBright.copy(alpha = 0.4f))
                ),
                shape = RoundedCornerShape(20.dp)
            )
            .padding(18.dp)
    ) {
        Column {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Image(
                    painter = painterResource(id = R.drawable.ic_launcher_foreground),
                    contentDescription = "FH Multimedia",
                    modifier = Modifier
                        .size(26.dp)
                        .clip(RoundedCornerShape(7.dp))
                )
                Surface(
                    color = GoldBright.copy(alpha = 0.16f),
                    shape = RoundedCornerShape(50)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.AutoAwesome,
                            contentDescription = null,
                            tint = GoldBright,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = "FH MULTIMEDIA AI",
                            color = GoldBright,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            Spacer(Modifier.height(12.dp))

            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Read. Translate.\nListen.",
                        color = Color.White,
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "On-device AI OCR translates raw Japanese, Korean & Chinese panels, with AI voice narration.",
                        color = Color(0xFFD1D5DB),
                        fontSize = 12.sp,
                        lineHeight = 17.sp
                    )
                }

                if (featuredComic != null) {
                    Spacer(Modifier.width(12.dp))
                    AsyncImage(
                        model = featuredComic.coverImageUrl,
                        contentDescription = featuredComic.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .width(86.dp)
                            .height(124.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { onFeaturedClick(featuredComic.id) }
                    )
                }
            }

            Spacer(Modifier.height(14.dp))

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FeatureChip(icon = Icons.Default.Translate, label = "AI OCR")
                FeatureChip(icon = Icons.Default.RecordVoiceOver, label = "AI Voice")
            }

            Spacer(Modifier.height(14.dp))

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(
                    onClick = onBrowseClick,
                    colors = ButtonDefaults.buttonColors(containerColor = VioletPrimary),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Explore", fontWeight = FontWeight.Bold)
                }
                OutlinedButton(
                    onClick = onRandomClick,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White)
                ) {
                    Icon(Icons.Default.Casino, contentDescription = null, tint = GoldBright, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Random")
                }
            }
        }
    }
}

@Composable
private fun FeatureChip(icon: ImageVector, label: String) {
    Surface(
        color = Color.White.copy(alpha = 0.1f),
        shape = RoundedCornerShape(8.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        ) {
            Icon(icon, contentDescription = null, tint = GoldBright, modifier = Modifier.size(13.dp))
            Spacer(Modifier.width(4.dp))
            Text(text = label, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Medium)
        }
    }
}

@Composable
private fun SectionHeader(
    title: String,
    subtitle: String,
    icon: ImageVector = Icons.Default.AutoAwesome,
    iconTint: Color = Color(0xFF22D3EE),
    actionLabel: String? = null,
    onActionClick: (() -> Unit)? = null
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            modifier = Modifier
                .weight(1f)
                .then(
                    if (onActionClick != null) Modifier.clickable { onActionClick() } else Modifier
                ),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(
                        Brush.linearGradient(
                            listOf(iconTint.copy(alpha = 0.22f), VioletPrimary.copy(alpha = 0.18f))
                        )
                    )
                    .border(
                        width = 0.8.dp,
                        color = iconTint.copy(alpha = 0.45f),
                        shape = RoundedCornerShape(10.dp)
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier.size(18.dp)
                )
            }
            Spacer(Modifier.width(10.dp))
            Column {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        if (actionLabel != null && onActionClick != null) {
            androidx.compose.material3.TextButton(onClick = onActionClick) {
                Text(actionLabel, color = VioletPrimary, fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
            }
        }
    }
}

@Composable
private fun HorizontalComicCarousel(
    comics: List<Comic>,
    bookmarkedIds: Set<String>,
    blurCheck: (Comic) -> Boolean,
    onComicClick: (String) -> Unit
) {
    LazyRow(
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        items(comics, key = { it.id }) { comic ->
            ComicGridCard(
                comic = comic,
                isBookmarked = comic.id in bookmarkedIds,
                blurCover = blurCheck(comic),
                onClick = { onComicClick(comic.id) },
                modifier = Modifier.width(148.dp)
            )
        }
    }
}

@Composable
private fun ContinueReadingCard(
    entry: ReadingHistoryEntry,
    onClick: () -> Unit
) {
    val progress = if (entry.totalPages > 0) {
        ((entry.lastPageIndex + 1).toFloat() / entry.totalPages).coerceIn(0f, 1f)
    } else 0f

    Card(
        modifier = Modifier
            .width(240.dp)
            .clickable(onClick = onClick),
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
                    .width(56.dp)
                    .height(80.dp)
                    .clip(RoundedCornerShape(8.dp))
            )
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = entry.comic.title,
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    text = "Ch. ${entry.lastChapter?.chapter ?: "?"} • Pg ${entry.lastPageIndex + 1}/${maxOf(1, entry.totalPages)}",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(8.dp))
                LinearProgressIndicator(
                    progress = { progress },
                    color = VioletPrimary,
                    trackColor = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(5.dp)
                        .clip(RoundedCornerShape(4.dp))
                )
                Spacer(Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.PlayArrow,
                        contentDescription = null,
                        tint = GoldBright,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(Modifier.width(3.dp))
                    Text(
                        text = "Resume",
                        color = VioletPrimary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}
