package com.fh.multimedia

import android.accounts.AccountManager
import android.app.Activity
import android.app.PictureInPictureParams
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.util.Rational
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.LibraryBooks
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.Bookmarks
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.PlayCircleOutline
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.sp
import androidx.core.net.toUri
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import coil.Coil
import com.fh.multimedia.data.model.AppThemeMode
import com.fh.multimedia.data.model.ComicSourceType
import com.fh.multimedia.data.model.LlmProvider
import com.fh.multimedia.data.model.NovelSourceType
import com.fh.multimedia.data.model.SearchFilters
import com.fh.multimedia.data.model.VideoSourceType
import com.fh.multimedia.data.sync.GoogleAuthHelper
import com.fh.multimedia.data.sync.GoogleAuthResult
import com.fh.multimedia.ui.components.FhMultimediaTopBar
import com.fh.multimedia.ui.screens.ComicDetailScreen
import com.fh.multimedia.ui.screens.HomeScreen
import com.fh.multimedia.ui.screens.LibraryScreen
import com.fh.multimedia.ui.screens.LocalAiStudioDialog
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Public
import com.fh.multimedia.ui.screens.BrowserScreen
import com.fh.multimedia.ui.screens.IptvScreen
import com.fh.multimedia.ui.screens.MusicScreen
import com.fh.multimedia.ui.screens.NovelLibraryScreen
import com.fh.multimedia.ui.screens.PopupModeSheet
import com.fh.multimedia.ui.screens.ReaderScreen
import com.fh.multimedia.ui.screens.SearchScreen
import com.fh.multimedia.ui.screens.SettingsSheet
import com.fh.multimedia.ui.screens.VideoLibraryScreen
import com.fh.multimedia.ui.theme.FhMultimediaTheme
import com.fh.multimedia.ui.viewmodel.ComicDetailViewModel
import com.fh.multimedia.ui.viewmodel.MainViewModel
import com.fh.multimedia.ui.viewmodel.NovelViewModel
import com.fh.multimedia.ui.viewmodel.ReaderViewModel
import com.fh.multimedia.ui.viewmodel.VideoViewModel
import kotlinx.coroutines.launch

/**
 * Single-activity entry point for FH Multimedia hosting edge-to-edge Compose navigation,
 * Picture-in-Picture support, and Floating Overlay controls.
 */
class MainActivity : ComponentActivity() {
    private var autoPopupEnabledFlag by mutableStateOf(false)
    private var isInPipModeState by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val app = application as FhMultimediaApp
        Coil.setImageLoader(app.imageLoader)

        setContent {
            FhMultimediaRoot(
                app = app,
                isInPipMode = isInPipModeState,
                onSyncAutoPopup = { enabled ->
                    autoPopupEnabledFlag = enabled
                    updatePipParams(enabled)
                },
                onTriggerPipNow = { enterPipPopupMode() },
                onStartOverlay = {
                    if (!FloatingPopupService.canDrawOverlay(this)) {
                        val intent = Intent(
                            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                            "package:$packageName".toUri()
                        )
                        startActivity(intent)
                    } else {
                        FloatingPopupService.startPopup(this)
                    }
                },
                onStopOverlay = { FloatingPopupService.stopPopup(this) }
            )
        }
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (autoPopupEnabledFlag) {
            enterPipPopupMode()
            if (FloatingPopupService.canDrawOverlay(this)) {
                FloatingPopupService.startPopup(this)
            }
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onPictureInPictureModeChanged(isInPictureInPictureMode: Boolean) {
        @Suppress("DEPRECATION")
        super.onPictureInPictureModeChanged(isInPictureInPictureMode)
        isInPipModeState = isInPictureInPictureMode
    }

    private fun updatePipParams(autoEnter: Boolean) {
        val builder = PictureInPictureParams.Builder()
            .setAspectRatio(Rational(9, 16))
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            builder.setAutoEnterEnabled(autoEnter)
        }
        runCatching { setPictureInPictureParams(builder.build()) }
    }

    private fun enterPipPopupMode() {
        if (!isInPipModeState) {
            val builder = PictureInPictureParams.Builder()
                .setAspectRatio(Rational(9, 16))
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                builder.setAutoEnterEnabled(autoPopupEnabledFlag)
            }
            runCatching { enterPictureInPictureMode(builder.build()) }
        }
    }
}

private object Routes {
    const val HOME = "home"
    const val SEARCH = "search"
    const val COMIC = "comic"
    const val NOVEL = "novel"
    const val VIDEO = "video"
    const val MUSIC = "music"
    const val IPTV = "iptv"
    const val BROWSER = "browser"
    const val LIBRARY = "library"
    const val DETAIL = "detail/{mangaId}"
    const val READER = "reader/{mangaId}/{chapterId}/{page}"

    fun detail(mangaId: String) = "detail/${Uri.encode(mangaId)}"
    fun reader(mangaId: String, chapterId: String, page: Int = 0) =
        "reader/${Uri.encode(mangaId)}/${Uri.encode(chapterId)}/$page"
}

@Composable
private fun FhMultimediaRoot(
    modifier: Modifier = Modifier,
    app: FhMultimediaApp,
    isInPipMode: Boolean,
    onSyncAutoPopup: (Boolean) -> Unit,
    onTriggerPipNow: () -> Unit,
    onStartOverlay: () -> Unit,
    onStopOverlay: () -> Unit
) {
    val mainViewModel: MainViewModel = viewModel(
        factory = MainViewModel.Factory(app.comicRepository, app.preferencesRepository)
    )
    val videoViewModel: VideoViewModel = viewModel(
        factory = VideoViewModel.Factory(
            source = app.videoLibrarySource,
            translateService = app.translateService,
            prefsRepository = app.preferencesRepository
        )
    )
    val novelViewModel: NovelViewModel = viewModel(
        factory = NovelViewModel.Factory(
            source = app.novelLibrarySource,
            translateService = app.translateService,
            prefsRepository = app.preferencesRepository,
            ttsManager = app.ttsManager,
            llmNarrativeEngine = app.llmNarrativeEngine
        )
    )

    val prefs by mainViewModel.preferences.collectAsStateWithLifecycle()
    val haptics = LocalHapticFeedback.current
    var showSettingsSheet by remember { mutableStateOf(false) }
    var showPopupSheet by remember { mutableStateOf(false) }
    var showAiStudioDialog by remember { mutableStateOf(false) }
    var overlayRunning by remember { mutableStateOf(FloatingPopupState.isRunning) }

    LaunchedEffect(prefs.autoPopupEnabled) {
        onSyncAutoPopup(prefs.autoPopupEnabled)
    }

    FhMultimediaTheme(darkTheme = prefs.themeMode == AppThemeMode.DARK) {
        val navController = rememberNavController()
        val navBackStackEntry by navController.currentBackStackEntryAsState()
        val currentRoute = navBackStackEntry?.destination?.route
        val topLevelRoutes = remember {
            listOf(Routes.HOME, Routes.SEARCH, Routes.COMIC, Routes.NOVEL, Routes.VIDEO, Routes.MUSIC, Routes.IPTV, Routes.BROWSER, Routes.LIBRARY)
        }
        val isTopLevel = !isInPipMode && currentRoute in topLevelRoutes

        val navigateTab: (String) -> Unit = { route ->
            if (currentRoute != route) {
                haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                navController.navigate(route) {
                    popUpTo(Routes.HOME) { saveState = true }
                    launchSingleTop = true
                    restoreState = true
                }
            }
        }

        Scaffold(
            topBar = {
                if (isTopLevel) {
                    FhMultimediaTopBar(
                        themeMode = prefs.themeMode,
                        isPopupActive = prefs.autoPopupEnabled || overlayRunning,
                        onToggleTheme = { mainViewModel.toggleTheme() },
                        onOpenAiStudio = { showAiStudioDialog = true },
                        onOpenPopupMenu = {
                            overlayRunning = FloatingPopupState.isRunning
                            showPopupSheet = true
                        },
                        onOpenSettings = { showSettingsSheet = true }
                    )
                }
            },
            bottomBar = {
                if (isTopLevel) {
                    val lilevyNavColors = androidx.compose.material3.NavigationBarItemDefaults.colors(
                        selectedIconColor = androidx.compose.ui.graphics.Color.White,
                        selectedTextColor = androidx.compose.ui.graphics.Color.White,
                        indicatorColor = androidx.compose.ui.graphics.Color(0xFFE50914),
                        unselectedIconColor = androidx.compose.ui.graphics.Color(0xFF9CA3AF),
                        unselectedTextColor = androidx.compose.ui.graphics.Color(0xFF9CA3AF)
                    )
                    NavigationBar(containerColor = androidx.compose.ui.graphics.Color(0xFF0B0B0F)) {
                        NavigationBarItem(
                            selected = currentRoute == Routes.HOME,
                            onClick = { navigateTab(Routes.HOME) },
                            colors = lilevyNavColors,
                            icon = { Icon(Icons.Default.Explore, contentDescription = stringResource(R.string.title_discover)) },
                            label = { Text(stringResource(R.string.title_discover), fontSize = 8.sp, maxLines = 1, softWrap = false) }
                        )
                        NavigationBarItem(
                            selected = currentRoute == Routes.SEARCH,
                            onClick = { navigateTab(Routes.SEARCH) },
                            colors = lilevyNavColors,
                            icon = { Icon(Icons.Default.Search, contentDescription = stringResource(R.string.title_search)) },
                            label = { Text(stringResource(R.string.title_search), fontSize = 8.sp, maxLines = 1, softWrap = false) }
                        )
                        NavigationBarItem(
                            selected = currentRoute == Routes.COMIC,
                            onClick = { navigateTab(Routes.COMIC) },
                            colors = lilevyNavColors,
                            icon = { Icon(Icons.AutoMirrored.Filled.LibraryBooks, contentDescription = stringResource(R.string.title_comics)) },
                            label = { Text(stringResource(R.string.title_comics), fontSize = 8.sp, maxLines = 1, softWrap = false) }
                        )
                        NavigationBarItem(
                            selected = currentRoute == Routes.NOVEL,
                            onClick = { navigateTab(Routes.NOVEL) },
                            colors = lilevyNavColors,
                            icon = { Icon(Icons.AutoMirrored.Filled.MenuBook, contentDescription = stringResource(R.string.title_novels)) },
                            label = { Text(stringResource(R.string.title_novels), fontSize = 8.sp, maxLines = 1, softWrap = false) }
                        )
                        NavigationBarItem(
                            selected = currentRoute == Routes.VIDEO,
                            onClick = { navigateTab(Routes.VIDEO) },
                            colors = lilevyNavColors,
                            icon = { Icon(Icons.Default.PlayCircleOutline, contentDescription = stringResource(R.string.title_movies)) },
                            label = { Text(stringResource(R.string.title_movies), fontSize = 8.sp, maxLines = 1, softWrap = false) }
                        )
                        NavigationBarItem(
                            selected = currentRoute == Routes.MUSIC,
                            onClick = { navigateTab(Routes.MUSIC) },
                            colors = lilevyNavColors,
                            icon = { Icon(Icons.Default.MusicNote, contentDescription = "Music") },
                            label = { Text("Music", fontSize = 8.sp, maxLines = 1, softWrap = false) }
                        )
                        NavigationBarItem(
                            selected = currentRoute == Routes.IPTV,
                            onClick = { navigateTab(Routes.IPTV) },
                            colors = lilevyNavColors,
                            icon = { Icon(Icons.Default.LiveTv, contentDescription = "IPTV") },
                            label = { Text("IPTV", fontSize = 8.sp, maxLines = 1, softWrap = false) }
                        )
                        NavigationBarItem(
                            selected = currentRoute == Routes.BROWSER,
                            onClick = { navigateTab(Routes.BROWSER) },
                            colors = lilevyNavColors,
                            icon = { Icon(Icons.Default.Public, contentDescription = "Browser") },
                            label = { Text("Browser", fontSize = 8.sp, maxLines = 1, softWrap = false) }
                        )
                        NavigationBarItem(
                            selected = currentRoute == Routes.LIBRARY,
                            onClick = { navigateTab(Routes.LIBRARY) },
                            colors = lilevyNavColors,
                            icon = { Icon(Icons.Default.Bookmarks, contentDescription = stringResource(R.string.title_library)) },
                            label = { Text(stringResource(R.string.title_library), fontSize = 8.sp, maxLines = 1, softWrap = false) }
                        )
                    }
                }
            },
            modifier = modifier
        ) { innerPadding ->
            NavHost(
                navController = navController,
                startDestination = Routes.HOME,
                enterTransition = {
                    fadeIn(tween(220)) + slideInHorizontally(animationSpec = tween(220)) { it / 12 }
                },
                exitTransition = {
                    fadeOut(tween(180))
                },
                popEnterTransition = {
                    fadeIn(tween(220)) + slideInHorizontally(animationSpec = tween(220)) { -it / 12 }
                },
                popExitTransition = {
                    fadeOut(tween(180))
                },
                modifier = if (isTopLevel) {
                    Modifier
                        .padding(innerPadding)
                        .consumeWindowInsets(innerPadding)
                        .imePadding()
                } else {
                    Modifier
                }
            ) {
                composable(Routes.HOME) {
                    HomeScreen(
                        viewModel = mainViewModel,
                        isUnifiedDiscover = true,
                        videoViewModel = videoViewModel,
                        novelViewModel = novelViewModel,
                        onComicClick = { id -> navController.navigate(Routes.detail(id)) },
                        onResumeChapter = { mangaId, chapterId, page ->
                            navController.navigate(Routes.reader(mangaId, chapterId, page))
                        },
                        onVideoClick = { series ->
                            videoViewModel.openSeries(series)
                            navigateTab(Routes.VIDEO)
                        },
                        onNovelClick = { novel ->
                            novelViewModel.openNovel(novel)
                            navigateTab(Routes.NOVEL)
                        },
                        onNavigateToSearch = { navigateTab(Routes.SEARCH) }
                    )
                }

                composable(Routes.SEARCH) {
                    SearchScreen(
                        viewModel = mainViewModel,
                        videoViewModel = videoViewModel,
                        novelViewModel = novelViewModel,
                        onComicClick = { id -> navController.navigate(Routes.detail(id)) },
                        onVideoClick = { series ->
                            videoViewModel.openSeries(series)
                            navigateTab(Routes.VIDEO)
                        },
                        onNovelClick = { novel ->
                            novelViewModel.openNovel(novel)
                            navigateTab(Routes.NOVEL)
                        }
                    )
                }

                composable(Routes.COMIC) {
                    HomeScreen(
                        viewModel = mainViewModel,
                        isUnifiedDiscover = false,
                        onComicClick = { id -> navController.navigate(Routes.detail(id)) },
                        onResumeChapter = { mangaId, chapterId, page ->
                            navController.navigate(Routes.reader(mangaId, chapterId, page))
                        },
                        onNavigateToSearch = { navigateTab(Routes.SEARCH) }
                    )
                }

                composable(Routes.NOVEL) {
                    NovelLibraryScreen(viewModel = novelViewModel)
                }

                composable(Routes.VIDEO) {
                    VideoLibraryScreen(viewModel = videoViewModel)
                }

                composable(Routes.MUSIC) {
                    MusicScreen()
                }

                composable(Routes.IPTV) {
                    IptvScreen()
                }
                composable(Routes.BROWSER) {
                    BrowserScreen()
                }

                composable(Routes.LIBRARY) {
                    LibraryScreen(
                        viewModel = mainViewModel,
                        videoViewModel = videoViewModel,
                        novelViewModel = novelViewModel,
                        onComicClick = { id -> navController.navigate(Routes.detail(id)) },
                        onResumeChapter = { mangaId, chapterId, page ->
                            navController.navigate(Routes.reader(mangaId, chapterId, page))
                        },
                        onResumeVideo = { entry ->
                            videoViewModel.openSeries(entry.series, autoResumeEntry = entry)
                            navigateTab(Routes.VIDEO)
                        },
                        onOpenVideo = { series ->
                            videoViewModel.openSeries(series)
                            navigateTab(Routes.VIDEO)
                        },
                        onResumeNovel = { entry ->
                            novelViewModel.openNovel(entry.novel, resumeEntry = entry)
                            navigateTab(Routes.NOVEL)
                        },
                        onOpenNovel = { novel ->
                            novelViewModel.openNovel(novel)
                            navigateTab(Routes.NOVEL)
                        },
                        onSearchQuerySelected = { query ->
                            mainViewModel.executeSearch(SearchFilters(query = query))
                            navigateTab(Routes.SEARCH)
                        }
                    )
                }

                composable(
                    route = Routes.DETAIL,
                    arguments = listOf(navArgument("mangaId") { type = NavType.StringType })
                ) { entry ->
                    val mangaId = Uri.decode(entry.arguments?.getString("mangaId").orEmpty())
                    val detailViewModel: ComicDetailViewModel = viewModel(
                        key = "detail_$mangaId",
                        factory = ComicDetailViewModel.Factory(
                            mangaId = mangaId,
                            repository = app.comicRepository,
                            prefsRepo = app.preferencesRepository
                        )
                    )
                    ComicDetailScreen(
                        detailViewModel = detailViewModel,
                        mainViewModel = mainViewModel,
                        onBack = { navController.popBackStack() },
                        onOpenChapter = { mId, cId, pageIdx ->
                            navController.navigate(Routes.reader(mId, cId, pageIdx))
                        }
                    )
                }

                composable(
                    route = Routes.READER,
                    arguments = listOf(
                        navArgument("mangaId") { type = NavType.StringType },
                        navArgument("chapterId") { type = NavType.StringType },
                        navArgument("page") { type = NavType.IntType }
                    )
                ) { entry ->
                    val mangaId = Uri.decode(entry.arguments?.getString("mangaId").orEmpty())
                    val chapterId = Uri.decode(entry.arguments?.getString("chapterId").orEmpty())
                    val page = entry.arguments?.getInt("page") ?: 0
                    val readerViewModel: ReaderViewModel = viewModel(
                        key = "reader_${mangaId}_$chapterId",
                        factory = ReaderViewModel.Factory(
                            mangaId = mangaId,
                            chapterId = chapterId,
                            initialPage = page,
                            repository = app.comicRepository,
                            prefsRepo = app.preferencesRepository,
                            ocrEngine = app.ocrEngine,
                            ttsManager = app.ttsManager,
                            llmNarrativeEngine = app.llmNarrativeEngine
                        )
                    )
                    ReaderScreen(
                        viewModel = readerViewModel,
                        onBack = { navController.popBackStack() }
                    )
                }
            }
        }

        if (showSettingsSheet) {
            val context = LocalContext.current
            val scope = rememberCoroutineScope()
            val googleAccountPickerLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.StartActivityForResult()
            ) { result ->
                if (result.resultCode == Activity.RESULT_OK) {
                    val acctName = result.data?.getStringExtra(AccountManager.KEY_ACCOUNT_NAME).orEmpty()
                    if (acctName.isNotBlank()) {
                        scope.launch {
                            app.accountSyncManager.signInGoogleAccount(acctName, acctName.substringBefore("@"))
                        }
                    }
                }
            }
            SettingsSheet(
                viewModel = mainViewModel,
                syncManager = app.accountSyncManager,
                ttsManager = app.ttsManager,
                otaUpdater = app.otaUpdater,
                onGoogleAccountSignInClick = {
                    scope.launch {
                        when (val res = GoogleAuthHelper.signInWithCredentialManager(context)) {
                            is GoogleAuthResult.Success -> {
                                app.accountSyncManager.signInGoogleAccount(res.email, res.displayName)
                            }
                            GoogleAuthResult.FallbackToAccountChooser, is GoogleAuthResult.Error -> {
                                runCatching {
                                    googleAccountPickerLauncher.launch(GoogleAuthHelper.createSystemGoogleAccountIntent())
                                }
                            }
                        }
                    }
                },
                onPreviewExpressiveTts = { role, emo ->
                    app.ttsManager.previewExpressiveSample(role, emo)
                },
                onOpenAiStudio = { showAiStudioDialog = true },
                onDismiss = { showSettingsSheet = false }
            )
        }

        if (showAiStudioDialog) {
            val homeSt by mainViewModel.homeState.collectAsStateWithLifecycle()
            val histSt by mainViewModel.history.collectAsStateWithLifecycle()
            val bmkSt by mainViewModel.bookmarks.collectAsStateWithLifecycle()
            val novelSt by novelViewModel.state.collectAsStateWithLifecycle()
            val videoSt by videoViewModel.state.collectAsStateWithLifecycle()
            val totalComicsLoaded = (
                homeSt.komikuLatest + homeSt.bacakomikLatest + homeSt.komikindoLatest +
                    homeSt.kaizenPopular + homeSt.weebCentralLatest + homeSt.mangaPillLatest + homeSt.latestComics
                ).distinctBy { it.id }.size
            val totalNovelsLoaded = (
                novelSt.sekteNovel + novelSt.novelRingan + novelSt.kakuyomu + novelSt.syosetu + novelSt.gutendex
                ).distinctBy { it.id }.size
            val totalVideosLoaded = (
                videoSt.latestUploads + videoSt.moviesTrending + videoSt.moviesHdList + videoSt.aniwaysTrending + videoSt.dramaBoxList
                ).distinctBy { it.id }.size

            LocalAiStudioDialog(
                hermesEngine = app.localHermesAiEngine,
                comicSourcesCount = ComicSourceType.entries.size,
                novelSourcesCount = NovelSourceType.entries.size,
                videoSourcesCount = VideoSourceType.entries.size,
                comicCountLoaded = totalComicsLoaded,
                novelCountLoaded = totalNovelsLoaded,
                videoCountLoaded = totalVideosLoaded,
                historyCount = histSt.size + videoSt.watchHistory.size + novelSt.history.size,
                bookmarksCount = bmkSt.size + videoSt.watchlist.size + novelSt.bookmarks.size,
                activeSeriesTitle = histSt.firstOrNull()?.comic?.title ?: homeSt.komikuLatest.firstOrNull()?.title ?: "comic",
                isHermesEnabled = prefs.isHermesEnabled(),
                onToggleHermesEnabled = { enabled ->
                    mainViewModel.updatePreferences {
                        it.copy(
                            hermesEnabled = enabled,
                            hermesAutonomousEnabled = if (enabled) it.hermesAutonomousEnabled else false,
                            useLlmNarrative = enabled,
                            localLlmModelId = if (enabled) it.localLlmModelId else "hermes_storyteller_builtin"
                        )
                    }
                    app.localHermesAiEngine.setHermesEnabled(enabled)
                    if (!enabled) {
                        app.ocrEngine.releaseHeavyMemory()
                    }
                },
                isAutonomousEnabled = prefs.isHermesAutonomousEnabled(),
                onToggleAutonomousMode = { enabled ->
                    mainViewModel.updatePreferences {
                        it.copy(
                            hermesAutonomousEnabled = enabled,
                            useLlmNarrative = if (enabled) true else it.useLlmNarrative,
                            llmProvider = if (enabled) LlmProvider.LOCAL_HERMES_LLM else it.llmProvider
                        )
                    }
                    app.localHermesAiEngine.setAutonomousAgentActive(enabled)
                },
                onSelectModelId = { mId ->
                    mainViewModel.updatePreferences { it.copy(localLlmModelId = mId) }
                },
                onDismiss = { showAiStudioDialog = false }
            )
        }

        if (showPopupSheet) {
            val context = LocalContext.current
            PopupModeSheet(
                autoPopupEnabled = prefs.autoPopupEnabled,
                overlayRunning = overlayRunning,
                canDrawOverlay = FloatingPopupService.canDrawOverlay(context),
                onToggleAutoPopup = { enabled ->
                    mainViewModel.updatePreferences { it.copy(autoPopupEnabled = enabled) }
                },
                onTriggerPipNow = onTriggerPipNow,
                onStartOverlay = {
                    onStartOverlay()
                    overlayRunning = FloatingPopupService.canDrawOverlay(context)
                },
                onStopOverlay = {
                    onStopOverlay()
                    overlayRunning = false
                },
                onDismiss = { showPopupSheet = false }
            )
        }
    }
}
