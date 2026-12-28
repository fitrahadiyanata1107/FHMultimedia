package com.fh.multimedia.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.MutatePriority
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.automirrored.filled.NavigateBefore
import androidx.compose.material.icons.automirrored.filled.NavigateNext
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ChatBubbleOutline
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.SubcomposeAsyncImage
import coil.compose.SubcomposeAsyncImageContent
import com.fh.multimedia.data.constants.FilterConstants
import com.fh.multimedia.data.model.OcrBlockItem
import com.fh.multimedia.data.model.OcrScript
import com.fh.multimedia.data.model.ReaderMode
import com.fh.multimedia.data.model.SpeakerRole
import com.fh.multimedia.ui.components.ErrorRetryBox
import com.fh.multimedia.ui.components.LoadingCenter
import com.fh.multimedia.ui.theme.GoldBright
import com.fh.multimedia.ui.theme.RoseAdult
import com.fh.multimedia.ui.theme.VioletPrimary
import com.fh.multimedia.ui.viewmodel.ReaderViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.roundToInt
import kotlin.time.Duration.Companion.milliseconds

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReaderScreen(
    viewModel: ReaderViewModel,
    onBack: () -> Unit
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val prefs by viewModel.preferences.collectAsStateWithLifecycle()
    val ttsState by viewModel.ttsState.collectAsStateWithLifecycle()

    val pages = state.activePages(prefs.useDataSaver)
    val snackbarHostState = remember { SnackbarHostState() }
    val view = LocalView.current
    val density = LocalDensity.current

    // Screen Always On while inside ReaderScreen (when enabled)
    DisposableEffect(view, prefs.keepScreenOn) {
        view.keepScreenOn = prefs.keepScreenOn
        onDispose {
            view.keepScreenOn = false
        }
    }

    var showHud by remember { mutableStateOf(true) }
    var showTopMenu by remember { mutableStateOf(false) }
    var showSettingsSheet by remember { mutableStateOf(false) }
    var showChaptersSheet by remember { mutableStateOf(false) }
    var showDialogueSheet by remember { mutableStateOf(false) }
    val coroutineScope = rememberCoroutineScope()
    var autoReadAnchorProvider by remember { mutableStateOf<() -> Triple<Int, Int, Float?>>({ Triple(state.currentPageIndex, 0, null) }) }

    // Auto-hide top & bottom black HUD banners cleanly after brief inactivity
    LaunchedEffect(
        showHud,
        showTopMenu,
        showSettingsSheet,
        showChaptersSheet,
        showDialogueSheet,
        state.isAutoReadActive,
        state.isContinuousAutoScroll
    ) {
        if (showHud && !showTopMenu && !showSettingsSheet && !showChaptersSheet && !showDialogueSheet) {
            val timeoutMs = if (state.isAutoReadActive || state.isContinuousAutoScroll) 2200L else 3600L
            delay(timeoutMs.milliseconds)
            if (!showTopMenu && !showSettingsSheet && !showChaptersSheet && !showDialogueSheet) {
                showHud = false
            }
        }
    }

    LaunchedEffect(prefs.isHermesAutonomousEnabled(), pages.size, state.currentChapter?.id) {
        if (prefs.isHermesAutonomousEnabled() && pages.isNotEmpty()) {
            viewModel.ensureAutonomousAnalysisRunning(state.currentPageIndex)
        }
    }

    LaunchedEffect(state.statusMessage) {
        state.statusMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.clearStatusMessage()
        }
    }

    Scaffold(
        containerColor = Color.Black,
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .background(Color.Black)
        ) {
            when {
                state.isLoading -> LoadingCenter(caption = "Memuat halaman chapter...")
                state.error != null -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        ErrorRetryBox(
                            message = state.error ?: "Failed to load pages",
                            onRetry = {
                                state.currentChapter?.let { viewModel.switchChapter(it) }
                            }
                        )
                    }
                }
                pages.isNotEmpty() -> {
                    key(state.currentChapter?.id ?: "") {
                    val loadedPages = remember { mutableStateMapOf<Int, Boolean>() }

                    if (prefs.readerMode == ReaderMode.VERTICAL_SCROLL) {
                        val listState = rememberLazyListState(
                            initialFirstVisibleItemIndex = state.currentPageIndex
                        )
                        val latestState by rememberUpdatedState(state)
                        val latestTts by rememberUpdatedState(ttsState)
                        val latestPrefs by rememberUpdatedState(prefs)

                        var isUserDragging by remember { mutableStateOf(false) }
                        var isProgrammaticJump by remember { mutableStateOf(false) }

                        LaunchedEffect(listState.interactionSource) {
                            listState.interactionSource.interactions.collect { interaction ->
                                when (interaction) {
                                    is DragInteraction.Start -> isUserDragging = true
                                    is DragInteraction.Stop, is DragInteraction.Cancel -> isUserDragging = false
                                }
                            }
                        }

                        val computeDominantAnchor: () -> Triple<Int, Int, Float?> = {
                            if (isProgrammaticJump) {
                                Triple(latestState.currentPageIndex.coerceIn(0, pages.lastIndex.coerceAtLeast(0)), 0, null)
                            } else {
                                val layout = listState.layoutInfo
                                val vpH = layout.viewportSize.height.toFloat().coerceAtLeast(400f)
                                val ocrMap = latestState.pageOcrResults

                                val focalY = vpH * 0.28f
                                val validItems = layout.visibleItemsInfo.filter { it.index in pages.indices }
                                val bestItem = validItems.firstOrNull { item ->
                                    item.offset <= focalY && (item.offset + item.size) >= focalY
                                } ?: validItems.maxByOrNull { item ->
                                    val visTop = maxOf(0f, item.offset.toFloat())
                                    val visBottom = minOf(vpH, (item.offset + item.size).toFloat())
                                    (visBottom - visTop).coerceAtLeast(0f)
                                }

                                if (bestItem != null) {
                                    val itemH = bestItem.size.toFloat().coerceAtLeast(1f)
                                    val anchorFrac = ((vpH * 0.06f - bestItem.offset.toFloat()) / itemH).coerceIn(0f, 0.98f)
                                    val blocks = ocrMap[bestItem.index]
                                    if (!blocks.isNullOrEmpty()) {
                                        val firstVisibleBubble = blocks.indexOfFirst { blk ->
                                            if (blk.imageHeight <= 0) false
                                            else {
                                                val h = blk.imageHeight.toFloat()
                                                val bTopY = bestItem.offset + bestItem.size * (blk.box.top / h)
                                                val bBottomY = bestItem.offset + bestItem.size * (blk.box.bottom / h)
                                                bBottomY >= vpH * 0.07f && bTopY <= vpH * 0.94f
                                            }
                                        }
                                        if (firstVisibleBubble >= 0) {
                                            Triple(bestItem.index, firstVisibleBubble, null)
                                        } else {
                                            Triple(bestItem.index, -1, anchorFrac)
                                        }
                                    } else {
                                        // Not scanned yet: preserve exact vertical scroll fraction so it starts right where user is looking
                                        Triple(bestItem.index, -1, anchorFrac)
                                    }
                                } else {
                                    Triple(listState.firstVisibleItemIndex.coerceIn(0, pages.lastIndex.coerceAtLeast(0)), 0, null)
                                }
                            }
                        }

                        LaunchedEffect(listState, pages.size) {
                            autoReadAnchorProvider = computeDominantAnchor
                        }

                        val dominantVisiblePage by remember(pages.size) {
                            derivedStateOf {
                                val layout = listState.layoutInfo
                                val vpH = layout.viewportSize.height.toFloat().coerceAtLeast(400f)
                                layout.visibleItemsInfo
                                    .filter { it.index in pages.indices }
                                    .maxByOrNull { item ->
                                        val visTop = maxOf(0f, item.offset.toFloat())
                                        val visBottom = minOf(vpH, (item.offset + item.size).toFloat())
                                        (visBottom - visTop).coerceAtLeast(0f)
                                    }?.index ?: listState.firstVisibleItemIndex
                            }
                        }

                        LaunchedEffect(dominantVisiblePage) {
                            // Keep page index updated as user scrolls manually without fighting Slider jumps or speech engine
                            if (!isProgrammaticJump && !latestState.isSpeakingModeActive && dominantVisiblePage in pages.indices) {
                                viewModel.onPageChanged(dominantVisiblePage, fromUserScroll = true)
                            }
                        }

                        // Explicit manual jump from bottom Page Slider or Left/Right tap
                        LaunchedEffect(state.userJumpNonce) {
                            if (state.userJumpNonce > 0L && state.currentPageIndex in pages.indices) {
                                isProgrammaticJump = true
                                try {
                                    val dist = kotlin.math.abs(listState.firstVisibleItemIndex - state.currentPageIndex)
                                    if (dist <= 1 && !latestState.isContinuousAutoScroll) {
                                        listState.animateScrollToItem(state.currentPageIndex)
                                    } else {
                                        listState.scrollToItem(state.currentPageIndex)
                                    }
                                } finally {
                                    isProgrammaticJump = false
                                }
                            }
                        }

                        // Track whether scrolling actually progressed (prevents auto-skipping short chapters while images load)
                        var hasScrolledDown by remember { mutableStateOf(false) }
                        LaunchedEffect(listState.firstVisibleItemIndex, listState.firstVisibleItemScrollOffset) {
                            if (listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 80) {
                                hasScrolledDown = true
                            }
                        }

                        // Auto-advance to next chapter when user or continuous scroll reaches chapter end
                        val isAtChapterBottom by remember(pages.size) {
                            derivedStateOf {
                                pages.isNotEmpty() &&
                                    !listState.canScrollForward &&
                                    listState.layoutInfo.visibleItemsInfo.any { it.index == pages.size }
                            }
                        }
                        LaunchedEffect(isAtChapterBottom, hasScrolledDown, state.isContinuousAutoScroll) {
                            val readyToAutoAdvance = isAtChapterBottom &&
                                !latestState.isSpeakingModeActive &&
                                latestState.autoAdvanceTargetChapterTitle == null &&
                                (hasScrolledDown || latestState.isContinuousAutoScroll)

                            if (readyToAutoAdvance) {
                                delay(if (hasScrolledDown) 350.milliseconds else 3000.milliseconds)
                                if (!listState.canScrollForward &&
                                    !latestState.isSpeakingModeActive &&
                                    (hasScrolledDown || latestState.isContinuousAutoScroll)
                                ) {
                                    viewModel.onChapterEndReached(
                                        fromContinuousAutoScroll = latestState.isContinuousAutoScroll
                                    )
                                }
                            } else if (!isAtChapterBottom &&
                                latestState.autoAdvanceTargetChapterTitle != null &&
                                !latestState.isSpeakingModeActive &&
                                !latestState.isContinuousAutoScroll
                            ) {
                                viewModel.cancelAutoNextChapter()
                            }
                        }

                        // Smooth glide to next page when speech advances while continuous scroll is paused
                        LaunchedEffect(state.currentPageIndex) {
                            if (!latestState.isContinuousAutoScroll && !isProgrammaticJump &&
                                listState.firstVisibleItemIndex != state.currentPageIndex &&
                                !isUserDragging
                            ) {
                                isProgrammaticJump = true
                                try {
                                    val targetInfo = listState.layoutInfo.visibleItemsInfo
                                        .firstOrNull { it.index == state.currentPageIndex }
                                    val currInfo = listState.layoutInfo.visibleItemsInfo
                                        .firstOrNull { it.index == listState.firstVisibleItemIndex }

                                    if (targetInfo != null) {
                                        val durationMs = (1400f / latestPrefs.autoScrollSpeed).toInt().coerceIn(500, 2800)
                                        listState.animateScrollBy(
                                            value = targetInfo.offset.toFloat(),
                                            animationSpec = tween(durationMillis = durationMs, easing = FastOutSlowInEasing)
                                        )
                                    } else if (currInfo != null && state.currentPageIndex == listState.firstVisibleItemIndex + 1) {
                                        val durationMs = (1400f / latestPrefs.autoScrollSpeed).toInt().coerceIn(500, 2800)
                                        val remaining = (currInfo.size + currInfo.offset).toFloat().coerceAtLeast(300f)
                                        listState.animateScrollBy(
                                            value = remaining,
                                            animationSpec = tween(durationMillis = durationMs, easing = FastOutSlowInEasing)
                                        )
                                    } else {
                                        listState.animateScrollToItem(state.currentPageIndex)
                                    }
                                } finally {
                                    isProgrammaticJump = false
                                }
                            }
                        }

                        // Unified Continuous Cross-Page Dialogue-Synchronized Smooth Scroll Engine (with live manual-drag resync)
                        LaunchedEffect(
                            state.isContinuousAutoScroll,
                            state.isAutoReadActive
                        ) {
                            if (state.isContinuousAutoScroll) {
                                val silentBasePxPerSec = with(density) { 54.dp.toPx() }
                                val calmAutoReadPxPerSec = with(density) { 38.dp.toPx() }
                                var outerReachEnd = false

                                while (latestState.isContinuousAutoScroll && !outerReachEnd && coroutineContext.isActive) {
                                    // If user is currently dragging/flinging or programmatic Slider jump is active, wait smoothly
                                    if (isUserDragging || isProgrammaticJump || listState.isScrollInProgress) {
                                        val wasDrag = isUserDragging
                                        while (latestState.isContinuousAutoScroll && (isUserDragging || isProgrammaticJump || listState.isScrollInProgress)) {
                                            delay(70.milliseconds)
                                        }
                                        if (wasDrag && latestState.isContinuousAutoScroll && latestState.isSpeakingModeActive) {
                                            val (newPage, newBubble, newFrac) = computeDominantAnchor()
                                            viewModel.syncAfterManualScroll(newPage, newBubble, newFrac)
                                        }
                                        continue
                                    }

                                    var interruptedByUser = false
                                    try {
                                        listState.scroll(MutatePriority.Default) {
                                            var lastNanos = 0L
                                            var trackedKey = Pair(-1, -1)
                                            var bubbleStartNanos = 0L
                                            var currentVel = 0f
                                            var stuckAtBottomSec = 0f

                                            while (latestState.isContinuousAutoScroll && !outerReachEnd && !isProgrammaticJump) {
                                                withFrameNanos { now ->
                                                    if (lastNanos != 0L) {
                                                        val dtSec = ((now - lastNanos) / 1_000_000_000f).coerceIn(0f, 0.05f)
                                                        val speed = latestPrefs.autoScrollSpeed

                                                        // Track exact target bubble from lockstep ViewModel (fallback to TTS / currentPage)
                                                        val targetPage = when {
                                                            latestState.activeTargetPage >= 0 -> latestState.activeTargetPage
                                                            latestTts.isSpeaking && latestTts.activePageIndex >= 0 -> latestTts.activePageIndex
                                                            else -> latestState.currentPageIndex
                                                        }
                                                        val targetIdx = when {
                                                            latestState.activeTargetPage >= 0 && latestState.activeTargetBubble >= 0 -> latestState.activeTargetBubble
                                                            latestTts.isSpeaking && latestTts.activeBubbleIndex >= 0 -> latestTts.activeBubbleIndex
                                                            else -> -1
                                                        }

                                                        val currInfo = listState.layoutInfo.visibleItemsInfo
                                                            .firstOrNull { it.index == targetPage }
                                                        val viewportH = listState.layoutInfo.viewportSize.height.toFloat().coerceAtLeast(400f)

                                                        val pageBlocks = latestState.pageOcrResults[targetPage].orEmpty()
                                                        val targetBlock = if (targetIdx >= 0) pageBlocks.getOrNull(targetIdx) else null
                                                        val isTargetImageLoaded = loadedPages[targetPage] == true

                                                        val key = targetPage to targetIdx
                                                        if (key != trackedKey) {
                                                            trackedKey = key
                                                            bubbleStartNanos = now
                                                        }

                                                        val desiredVel: Float = when {
                                                            // 1. Page not yet visible in viewport -> cruise calmly toward target page
                                                            currInfo == null -> {
                                                                val baseUnit = if (latestState.isAutoReadActive) {
                                                                    calmAutoReadPxPerSec * speed.coerceIn(0.75f, 3.0f) * 2.5f
                                                                } else {
                                                                    silentBasePxPerSec * speed.coerceAtMost(4.0f) * 2.0f
                                                                }
                                                                if (targetPage > listState.firstVisibleItemIndex) baseUnit else -baseUnit
                                                            }

                                                            // 2. Lockstep target bubble with decoded real image size
                                                            targetBlock != null && targetBlock.imageHeight > 0 && isTargetImageLoaded -> {
                                                                val estDurNs = (latestTts.activeBubbleDurationMs.coerceAtLeast(900L)) * 1_000_000f
                                                                val isCurrentlySpeakingThis = latestTts.isSpeaking &&
                                                                    latestTts.activePageIndex == targetPage &&
                                                                    latestTts.activeBubbleIndex == targetIdx

                                                                val t = if (isCurrentlySpeakingThis) {
                                                                    ((now - bubbleStartNanos) / estDurNs).coerceIn(0f, 1f)
                                                                } else 0f

                                                                val currCenterImgY = (targetBlock.box.top + targetBlock.box.bottom) / 2f
                                                                val currBubbleSpanImgY = targetBlock.box.top + (targetBlock.box.bottom - targetBlock.box.top) * (t / 0.80f).coerceIn(0f, 1f)
                                                                val effectiveImgY = if (isCurrentlySpeakingThis) {
                                                                    (currCenterImgY * 0.65f) + (currBubbleSpanImgY * 0.35f)
                                                                } else {
                                                                    currCenterImgY
                                                                }

                                                                val bubbleScreenY = currInfo.offset + currInfo.size * (effectiveImgY / targetBlock.imageHeight.toFloat()).coerceIn(0f, 1f)

                                                                // Report bubble visually arrived inside reading zone so ViewModel speaks it IN SYNC!
                                                                val inReadingZone = (bubbleScreenY >= viewportH * 0.05f && bubbleScreenY <= viewportH * 0.78f) ||
                                                                    (bubbleScreenY > viewportH * 0.78f && !listState.canScrollForward) ||
                                                                    (bubbleScreenY < viewportH * 0.05f && !listState.canScrollBackward)
                                                                if (inReadingZone) {
                                                                    viewModel.reportBubbleReadyInViewport(targetPage, targetIdx)
                                                                }

                                                                // Smooth cinematic lead-ahead glide during the last 38% so next bubble enters seamlessly
                                                                val targetScreenY = if (isCurrentlySpeakingThis && t > 0.62f) {
                                                                    val leadT = ((t - 0.62f) / 0.38f).coerceIn(0f, 1f)
                                                                    val nextSamePage = pageBlocks.getOrNull(targetIdx + 1)
                                                                    val nextScreenY: Float? = when {
                                                                        nextSamePage != null && nextSamePage.imageHeight > 0 -> {
                                                                            val ny = (nextSamePage.box.top + nextSamePage.box.bottom) / 2f
                                                                            currInfo.offset + currInfo.size * (ny / nextSamePage.imageHeight.toFloat()).coerceIn(0f, 1f)
                                                                        }
                                                                        latestState.isAutoReadActive && loadedPages[targetPage + 1] == true -> {
                                                                            val nextPageInfo = listState.layoutInfo.visibleItemsInfo
                                                                                .firstOrNull { it.index == targetPage + 1 }
                                                                            val nextPageFirst = latestState.pageOcrResults[targetPage + 1]?.firstOrNull()
                                                                            if (nextPageInfo != null && nextPageFirst != null && nextPageFirst.imageHeight > 0) {
                                                                                val ny = (nextPageFirst.box.top + nextPageFirst.box.bottom) / 2f
                                                                                nextPageInfo.offset + nextPageInfo.size * (ny / nextPageFirst.imageHeight.toFloat()).coerceIn(0f, 1f)
                                                                            } else null
                                                                        }
                                                                        else -> null
                                                                    }
                                                                    if (nextScreenY != null) {
                                                                        bubbleScreenY + (nextScreenY - bubbleScreenY) * (leadT * 0.45f)
                                                                    } else bubbleScreenY
                                                                } else {
                                                                    bubbleScreenY
                                                                }

                                                                val desiredScreenY = viewportH * 0.35f
                                                                val rawDelta = targetScreenY - desiredScreenY
                                                                val targetDelta = if (latestState.isAutoReadActive) {
                                                                    rawDelta
                                                                } else {
                                                                    val maxDelta = ((currInfo.offset + currInfo.size) - viewportH * 0.42f).coerceAtLeast(0f)
                                                                    val minDelta = currInfo.offset.toFloat().coerceAtMost(0f)
                                                                    rawDelta.coerceIn(minDelta, maxDelta)
                                                                }

                                                                val effectiveSpeed = speed.coerceIn(0.45f, 3.2f)
                                                                val maxGlideVel = if (kotlin.math.abs(targetDelta) > viewportH * 0.45f) {
                                                                    calmAutoReadPxPerSec * effectiveSpeed * 3.1f
                                                                } else {
                                                                    calmAutoReadPxPerSec * effectiveSpeed * 1.9f
                                                                }
                                                                if (kotlin.math.abs(targetDelta) > 6f) {
                                                                    (targetDelta * 1.65f * effectiveSpeed.coerceAtMost(2.2f)).coerceIn(-maxGlideVel, maxGlideVel)
                                                                } else {
                                                                    0f
                                                                }
                                                            }

                                                            // 3. Scanning / image loading / countdown wait -> gentle hold/drift
                                                            latestState.scanningPageIndex != null ||
                                                                latestState.autoAdvanceCountdownSec != null ||
                                                                (targetBlock != null && !isTargetImageLoaded) -> {
                                                                val driftUnit = calmAutoReadPxPerSec * speed.coerceIn(0.5f, 2.5f)
                                                                when {
                                                                    currInfo.offset > viewportH * 0.25f -> driftUnit * 1.15f
                                                                    latestState.autoAdvanceCountdownSec != null -> driftUnit * 0.5f
                                                                    else -> 0f
                                                                }
                                                            }

                                                            // 4. Artwork-only panel during Auto-Read vs user-controlled Silent Auto-Scroll (up to 8x)
                                                            latestState.isAutoReadActive -> {
                                                                calmAutoReadPxPerSec * speed.coerceIn(0.5f, 3.0f) * 0.65f
                                                            }
                                                            else -> silentBasePxPerSec * speed
                                                        }

                                                        // Critically-damped velocity smoothing so transitions feel silky and unhurried
                                                        val damping = if (latestState.isAutoReadActive) 5.5f else 8.5f
                                                        val accelFactor = (damping * dtSec).coerceIn(0f, 1f)
                                                        currentVel += (desiredVel - currentVel) * accelFactor
                                                        val stepPx = currentVel * dtSec

                                                        if (kotlin.math.abs(stepPx) > 0.05f) {
                                                            val consumed = scrollBy(stepPx)
                                                            if (stepPx > 0f && consumed < 0.05f && !listState.canScrollForward) {
                                                                val movedPastTop = listState.firstVisibleItemIndex > 0 ||
                                                                    listState.firstVisibleItemScrollOffset > 80
                                                                stuckAtBottomSec += dtSec
                                                                if (movedPastTop || stuckAtBottomSec >= 2.8f) {
                                                                    if (!latestState.isSpeakingModeActive) {
                                                                        viewModel.onChapterEndReached(fromContinuousAutoScroll = true)
                                                                    }
                                                                    outerReachEnd = true
                                                                }
                                                            } else {
                                                                stuckAtBottomSec = 0f
                                                            }
                                                        } else if (listState.canScrollForward) {
                                                            stuckAtBottomSec = 0f
                                                        }
                                                    }
                                                    lastNanos = now
                                                }
                                            }
                                        }
                                    } catch (ce: CancellationException) {
                                        if (!coroutineContext.isActive) throw ce
                                        interruptedByUser = true
                                    }

                                    if (interruptedByUser && !outerReachEnd && latestState.isContinuousAutoScroll) {
                                        while (latestState.isContinuousAutoScroll && (isUserDragging || listState.isScrollInProgress)) {
                                            delay(70.milliseconds)
                                        }
                                        delay(120.milliseconds)
                                        if (latestState.isContinuousAutoScroll && latestState.isSpeakingModeActive) {
                                            val (newPage, newBubble, newFrac) = computeDominantAnchor()
                                            viewModel.syncAfterManualScroll(newPage, newBubble, newFrac)
                                        }
                                    }
                                }
                            }
                        }

                        LazyColumn(
                            state = listState,
                            modifier = Modifier.fillMaxSize()
                        ) {
                            itemsIndexed(pages, key = { idx, url -> "${idx}_$url" }) { index, url ->
                                val activeIdx = if (ttsState.isSpeaking &&
                                    ttsState.activePageIndex == index &&
                                    ttsState.activeBubbleIndex >= 0
                                ) {
                                    ttsState.activeBubbleIndex
                                } else -1

                                Box(
                                    modifier = Modifier.fillMaxWidth(),
                                    contentAlignment = Alignment.Center
                                ) {
                                    ComicPageItem(
                                        imageUrl = url,
                                        pageIndex = index,
                                        isScanning = state.scanningPageIndex == index,
                                        ocrBlocks = if (state.showOcrOverlay) state.pageOcrResults[index].orEmpty() else emptyList(),
                                        translatedBitmap = if (state.showOcrOverlay) state.translatedBitmaps[index] else null,
                                        activeBubbleIndex = activeIdx,
                                        activeSfxBadge = if (ttsState.activePageIndex == index) state.activeSfxBadge else null,
                                        fillWidth = true,
                                        scalePercent = 0.95f,
                                        onImageLoadedChange = { ready -> loadedPages[index] = ready },
                                        onTapCenter = { showHud = !showHud },
                                        onTapPrevPage = {
                                            if (index > 0) {
                                                viewModel.jumpToPageManual(index - 1)
                                            }
                                        },
                                        onTapNextPage = {
                                            if (index + 1 < pages.size) {
                                                viewModel.jumpToPageManual(index + 1)
                                            } else {
                                                coroutineScope.launch {
                                                    listState.animateScrollToItem(pages.size)
                                                }
                                                viewModel.onChapterEndReached(fromContinuousAutoScroll = false)
                                            }
                                        }
                                    )
                                }
                            }

                            item {
                                EndOfChapterBanner(
                                    nextChapterTitle = viewModel.nextChapter()?.let { "Ch. ${it.chapter} — ${it.title}" },
                                    countdownSec = if (state.autoAdvanceTargetChapterTitle != null) state.autoAdvanceCountdownSec else null,
                                    onNextChapter = {
                                        viewModel.nextChapter()?.let {
                                            viewModel.switchChapter(
                                                chapter = it,
                                                keepAutoScroll = state.isContinuousAutoScroll,
                                                keepAutoRead = state.isAutoReadActive
                                            )
                                        }
                                    },
                                    onCancelAutoAdvance = { viewModel.cancelAutoNextChapter() },
                                    onBackToDetail = onBack
                                )
                            }
                        }
                    } else {
                        val isRtl = prefs.readerMode == ReaderMode.HORIZONTAL_RTL
                        val pagerState = rememberPagerState(
                            initialPage = state.currentPageIndex.coerceIn(0, pages.lastIndex),
                            pageCount = { pages.size + 1 }
                        )

                        val latestStateH by rememberUpdatedState(state)
                        val latestPrefsH by rememberUpdatedState(prefs)
                        var isPagerProgrammaticJump by remember { mutableStateOf(false) }

                        LaunchedEffect(pages.size) {
                            autoReadAnchorProvider = {
                                Triple(pagerState.currentPage.coerceIn(0, pages.lastIndex.coerceAtLeast(0)), 0, null)
                            }
                        }

                        // Report bubble readiness cleanly once Horizontal page finishes settling & decoding
                        LaunchedEffect(
                            pagerState.currentPage,
                            pagerState.isScrollInProgress,
                            state.activeTargetPage,
                            state.activeTargetBubble,
                            loadedPages[state.activeTargetPage]
                        ) {
                            val targetP = state.activeTargetPage
                            val targetB = state.activeTargetBubble
                            if (targetP >= 0 && targetB >= 0 &&
                                pagerState.currentPage == targetP &&
                                !pagerState.isScrollInProgress &&
                                loadedPages[targetP] == true
                            ) {
                                viewModel.reportBubbleReadyInViewport(targetP, targetB)
                            }
                        }

                        LaunchedEffect(pagerState.currentPage, pagerState.isScrollInProgress) {
                            if (pagerState.currentPage >= pages.size) {
                                if (!latestStateH.isSpeakingModeActive) {
                                    viewModel.onChapterEndReached(
                                        fromContinuousAutoScroll = latestStateH.isContinuousAutoScroll
                                    )
                                }
                            } else if (!pagerState.isScrollInProgress && !isPagerProgrammaticJump) {
                                if (latestStateH.autoAdvanceTargetChapterTitle != null &&
                                    !latestStateH.isSpeakingModeActive &&
                                    !latestStateH.isContinuousAutoScroll
                                ) {
                                    viewModel.cancelAutoNextChapter()
                                }
                                if (latestStateH.isSpeakingModeActive) {
                                    if (pagerState.currentPage != latestStateH.currentPageIndex) {
                                        viewModel.jumpToPageManual(pagerState.currentPage, alreadyAtVisualPage = true)
                                    }
                                } else {
                                    viewModel.onPageChanged(pagerState.currentPage, fromUserScroll = true)
                                }
                            }
                        }

                        LaunchedEffect(state.userJumpNonce, state.currentPageIndex) {
                            if (pagerState.currentPage != state.currentPageIndex &&
                                state.currentPageIndex in pages.indices
                            ) {
                                isPagerProgrammaticJump = true
                                try {
                                    val durationMs = (1200f / prefs.autoScrollSpeed).toInt().coerceIn(350, 2200)
                                    pagerState.animateScrollToPage(
                                        page = state.currentPageIndex,
                                        animationSpec = tween(durationMillis = durationMs, easing = FastOutSlowInEasing)
                                    )
                                } finally {
                                    isPagerProgrammaticJump = false
                                }
                            }
                        }

                        // Continuous auto-scroll for Horizontal mode (yields to Read Aloud / Auto Read when active)
                        LaunchedEffect(state.isContinuousAutoScroll) {
                            if (state.isContinuousAutoScroll) {
                                while (latestStateH.isContinuousAutoScroll) {
                                    if (latestStateH.isSpeakingModeActive) {
                                        delay(300.milliseconds)
                                        continue
                                    }
                                    val intervalMs = (4200f / latestPrefsH.autoScrollSpeed).toLong().coerceIn(800L, 12000L)
                                    delay(intervalMs.milliseconds)
                                    if (!latestStateH.isContinuousAutoScroll || latestStateH.isSpeakingModeActive) continue
                                    val next = pagerState.currentPage + 1
                                    if (next <= pages.size) {
                                        pagerState.animateScrollToPage(
                                            page = next,
                                            animationSpec = tween(durationMillis = 1000, easing = FastOutSlowInEasing)
                                        )
                                        if (next >= pages.size) break
                                    } else {
                                        viewModel.onChapterEndReached(fromContinuousAutoScroll = true)
                                        break
                                    }
                                }
                            }
                        }

                        HorizontalPager(
                            state = pagerState,
                            reverseLayout = isRtl,
                            modifier = Modifier.fillMaxSize()
                        ) { pageIdx ->
                            if (pageIdx >= pages.size) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .pointerInput(Unit) {
                                            detectTapGestures(onTap = { showHud = !showHud })
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    EndOfChapterBanner(
                                        nextChapterTitle = viewModel.nextChapter()?.let { "Ch. ${it.chapter} — ${it.title}" },
                                        countdownSec = if (state.autoAdvanceTargetChapterTitle != null) state.autoAdvanceCountdownSec else null,
                                        onNextChapter = {
                                            viewModel.nextChapter()?.let {
                                                viewModel.switchChapter(
                                                    chapter = it,
                                                    keepAutoScroll = state.isContinuousAutoScroll,
                                                    keepAutoRead = state.isAutoReadActive
                                                )
                                            }
                                        },
                                        onCancelAutoAdvance = { viewModel.cancelAutoNextChapter() },
                                        onBackToDetail = onBack
                                    )
                                }
                            } else {
                                val activeIdx = if (ttsState.isSpeaking &&
                                    ttsState.activePageIndex == pageIdx &&
                                    ttsState.activeBubbleIndex >= 0
                                ) {
                                    ttsState.activeBubbleIndex
                                } else -1

                                Box(
                                    modifier = Modifier.fillMaxSize(),
                                    contentAlignment = Alignment.Center
                                ) {
                                    ComicPageItem(
                                        imageUrl = pages[pageIdx],
                                        pageIndex = pageIdx,
                                        isScanning = state.scanningPageIndex == pageIdx,
                                        ocrBlocks = if (state.showOcrOverlay) state.pageOcrResults[pageIdx].orEmpty() else emptyList(),
                                        translatedBitmap = if (state.showOcrOverlay) state.translatedBitmaps[pageIdx] else null,
                                        activeBubbleIndex = activeIdx,
                                        activeSfxBadge = if (ttsState.activePageIndex == pageIdx) state.activeSfxBadge else null,
                                        fillWidth = false,
                                        scalePercent = 0.95f,
                                        onImageLoadedChange = { ready -> loadedPages[pageIdx] = ready },
                                        onTapCenter = { showHud = !showHud },
                                        onTapPrevPage = {
                                            if (pageIdx > 0) {
                                                coroutineScope.launch {
                                                    pagerState.animateScrollToPage(pageIdx - 1)
                                                }
                                            }
                                        },
                                        onTapNextPage = {
                                            if (pageIdx + 1 <= pages.size) {
                                                coroutineScope.launch {
                                                    pagerState.animateScrollToPage(pageIdx + 1)
                                                }
                                            }
                                        }
                                    )
                                }
                            }
                        }
                    }
                    }
                }
            }

            // Live Listen / Auto Read Status Pill
            AnimatedVisibility(
                visible = state.isSpeakingModeActive || state.autoAdvanceCountdownSec != null,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = if (showHud) 68.dp else 14.dp)
            ) {
                Surface(
                    color = Color(0xFF1E1B4B).copy(alpha = 0.92f),
                    shape = CircleShape,
                    modifier = Modifier.border(1.dp, GoldBright.copy(alpha = 0.7f), CircleShape)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.GraphicEq,
                            contentDescription = null,
                            tint = GoldBright,
                            modifier = Modifier.size(16.dp)
                        )
                        val countdown = state.autoAdvanceCountdownSec
                        val nextChLabel = state.autoAdvanceTargetChapterTitle
                        val modePrefix = if (state.isAutoReadActive) "Auto Read • " else ""
                        val speakerTag = buildString {
                            append(ttsState.activeCharacterName.ifBlank { ttsState.activeSpeakerLabel })
                            if (ttsState.activeEmotionLabel.isNotBlank() && ttsState.activeEmotionLabel != "Normal") {
                                append(" • ${ttsState.activeEmotionLabel}")
                            }
                        }
                        val statusText = when {
                            countdown != null && nextChLabel != null ->
                                String.format(Locale.US, "Chapter selesai • Lanjut %s (%.1fs)...", nextChLabel, countdown)
                            countdown != null -> String.format(Locale.US, "Meluncur ke halaman berikutnya %.1fs...", countdown)
                            state.scanningPageIndex != null -> "${modePrefix}AI menganalisa gambar & dialog..."
                            state.activeSfxBadge != null -> "${modePrefix}SFX: ${state.activeSfxBadge} • Hal ${state.currentPageIndex + 1}"
                            ttsState.activeSpeakerLabel.isNotBlank() -> "${modePrefix}${speakerTag} • Hal ${state.currentPageIndex + 1}"
                            state.isAutoReadActive -> "Auto Read aktif"
                            else -> "Listen Mode aktif"
                        }
                        Text(
                            text = statusText,
                            color = Color.White,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }

            // Compact Floating Bottom Subtitle + Controller when HUD auto-hides during Auto Read / Auto Scroll
            val subPageIdx = if (ttsState.activePageIndex >= 0) ttsState.activePageIndex else state.currentPageIndex
            val activeSubBlock = if (ttsState.isSpeaking && ttsState.activeBubbleIndex >= 0) {
                state.pageOcrResults[subPageIdx]?.getOrNull(ttsState.activeBubbleIndex)
            } else null

            AnimatedVisibility(
                visible = !showHud && (state.isContinuousAutoScroll || state.isSpeakingModeActive),
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(horizontal = 12.dp, vertical = 12.dp)
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (state.isAutoReadActive && activeSubBlock != null) {
                        val subText = activeSubBlock.translatedText.ifBlank { activeSubBlock.originalText }
                        Surface(
                            color = Color(0xFF0E0E12).copy(alpha = 0.88f),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, speakerColor(activeSubBlock.speakerRole).copy(alpha = 0.75f), RoundedCornerShape(14.dp))
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Surface(
                                    color = speakerColor(activeSubBlock.speakerRole),
                                    shape = RoundedCornerShape(6.dp)
                                ) {
                                    val roleLbl = buildString {
                                        append(activeSubBlock.characterName.ifBlank { activeSubBlock.speakerRole.label })
                                        if (activeSubBlock.emotion.label != "Normal") {
                                            append(" • ${activeSubBlock.emotion.label}")
                                        }
                                    }
                                    Text(
                                        text = roleLbl,
                                        color = Color.White,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                                    )
                                }
                                Text(
                                    text = subText,
                                    color = Color.White,
                                    fontSize = 12.sp,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (state.isAutoReadActive) {
                            TtsSpeedPill(
                                speed = prefs.ttsRate,
                                onSlower = { viewModel.adjustTtsRate(-0.15f) },
                                onFaster = { viewModel.adjustTtsRate(0.15f) },
                                modifier = Modifier.padding(end = 6.dp)
                            )
                            Surface(
                                color = RoseAdult.copy(alpha = 0.92f),
                                shape = CircleShape,
                                modifier = Modifier
                                    .padding(end = 8.dp)
                                    .clickable { viewModel.stopSpeaking() }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(Icons.Default.Stop, contentDescription = "Stop Auto Read", tint = Color.White, modifier = Modifier.size(15.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text(
                                        text = "Stop Auto Read",
                                        color = Color.White,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                        AutoScrollSpeedPill(
                            isScrolling = state.isContinuousAutoScroll,
                            speed = prefs.autoScrollSpeed,
                            onToggleScroll = { viewModel.toggleContinuousAutoScroll() },
                            onSlower = { viewModel.adjustAutoScrollSpeed(-0.25f) },
                            onFaster = { viewModel.adjustAutoScrollSpeed(0.25f) }
                        )
                    }
                }
            }

            // Top HUD (Auto-hiding Black Top Banner matching FH Comic layout)
            AnimatedVisibility(
                visible = showHud,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier.align(Alignment.TopCenter)
            ) {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = Color(0xFF0E0E12).copy(alpha = 0.94f),
                        titleContentColor = Color.White,
                        navigationIconContentColor = Color.White,
                        actionIconContentColor = Color.White
                    ),
                    navigationIcon = {
                        IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                        }
                    },
                    title = {
                        Column {
                            Text(
                                text = state.comic?.title ?: "AI Comic Reader",
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "Chapter ${state.currentChapter?.chapter ?: "?"} • Hal ${state.currentPageIndex + 1}/${maxOf(1, pages.size)}",
                                fontSize = 12.sp,
                                color = Color(0xFFD1D5DB)
                            )
                        }
                    },
                    actions = {
                        // Top-right Auto Read Dialog icon (speech bubble with play symbol) matching FH Comic
                        IconButton(
                            onClick = {
                                val starting = !state.isAutoReadActive
                                val (anchorPage, anchorBubble, anchorFrac) = autoReadAnchorProvider()
                                viewModel.toggleAutoRead(anchorPage, anchorBubble, anchorFrac)
                                if (starting) showHud = false
                            }
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (state.isAutoReadActive) VioletPrimary.copy(alpha = 0.35f)
                                        else Color.Transparent
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                AutoReadDialogIcon(
                                    tint = if (state.isAutoReadActive) GoldBright else Color.White,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }

                        Box {
                            IconButton(onClick = { showTopMenu = true }) {
                                Icon(Icons.Default.MoreVert, contentDescription = "More Options")
                            }
                            DropdownMenu(
                                expanded = showTopMenu,
                                onDismissRequest = { showTopMenu = false }
                            ) {
                                DropdownMenuItem(
                                    text = { Text("AI Scan Halaman Ini") },
                                    leadingIcon = { Icon(Icons.Default.Translate, contentDescription = null) },
                                    onClick = {
                                        showTopMenu = false
                                        viewModel.scanAndTranslatePage()
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text(if (state.showOcrOverlay) "Sembunyikan Overlay OCR" else "Tampilkan Overlay OCR") },
                                    leadingIcon = {
                                        Icon(
                                            if (state.showOcrOverlay) Icons.Default.Visibility else Icons.Default.VisibilityOff,
                                            contentDescription = null
                                        )
                                    },
                                    onClick = {
                                        showTopMenu = false
                                        viewModel.toggleOcrOverlayVisibility()
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("Daftar Dialog & Pembicara") },
                                    leadingIcon = { Icon(Icons.Default.ChatBubbleOutline, contentDescription = null) },
                                    onClick = {
                                        showTopMenu = false
                                        showDialogueSheet = true
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("Pilih Chapter (${state.chapters.size})") },
                                    leadingIcon = { Icon(Icons.AutoMirrored.Filled.List, contentDescription = null) },
                                    onClick = {
                                        showTopMenu = false
                                        showChaptersSheet = true
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("Pengaturan Reader & TTS") },
                                    leadingIcon = { Icon(Icons.Default.Settings, contentDescription = null) },
                                    onClick = {
                                        showTopMenu = false
                                        showSettingsSheet = true
                                    }
                                )
                            }
                        }
                    }
                )
            }

            // Bottom HUD: AI Actions (AI Scan + Read Aloud + Auto Read) + Speed Controls + Page Slider
            AnimatedVisibility(
                visible = showHud && pages.isNotEmpty(),
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 12.dp, start = 12.dp, end = 12.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    // Row 1: AI Translate + Read Aloud + Auto Read (FH Comic Dialog Stream Mode)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val isScanningCurrent = state.scanningPageIndex == state.currentPageIndex
                        val hasScannedCurrent = state.pageOcrResults.containsKey(state.currentPageIndex)
                        val isOcrActive = hasScannedCurrent && state.showOcrOverlay

                        Surface(
                            color = when {
                                isOcrActive -> VioletPrimary
                                hasScannedCurrent && !state.showOcrOverlay -> Color(0xFF1F2937).copy(alpha = 0.72f)
                                else -> Color(0xFF1F2937).copy(alpha = 0.92f)
                            },
                            shape = CircleShape,
                            modifier = Modifier
                                .border(
                                    1.dp,
                                    if (isOcrActive || !hasScannedCurrent) VioletPrimary else Color.Gray.copy(alpha = 0.6f),
                                    CircleShape
                                )
                                .clickable { viewModel.toggleOcrScanButton(state.currentPageIndex) }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 11.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (isScanningCurrent) {
                                    CircularProgressIndicator(
                                        color = GoldBright,
                                        strokeWidth = 2.dp,
                                        modifier = Modifier.size(16.dp)
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Default.Translate,
                                        contentDescription = null,
                                        tint = if (hasScannedCurrent && !state.showOcrOverlay) Color.LightGray else GoldBright,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                                Spacer(Modifier.width(5.dp))
                                Text(
                                    text = when {
                                        isScanningCurrent -> "Scanning..."
                                        hasScannedCurrent && state.showOcrOverlay -> "OCR ON (${state.pageOcrResults[state.currentPageIndex]?.size ?: 0})"
                                        hasScannedCurrent -> "OCR OFF"
                                        else -> "AI Scan"
                                    },
                                    color = if (hasScannedCurrent && !state.showOcrOverlay) Color.LightGray else Color.White,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }

                        // FH Comic Continuous Auto Read Button
                        Surface(
                            color = if (state.isAutoReadActive) GoldBright else Color(0xFF0F172A).copy(alpha = 0.94f),
                            shape = CircleShape,
                            modifier = Modifier
                                .border(1.dp, if (state.isAutoReadActive) GoldBright else VioletPrimary, CircleShape)
                                .clickable {
                                    val starting = !state.isAutoReadActive
                                    val (anchorPage, anchorBubble, anchorFrac) = autoReadAnchorProvider()
                                    viewModel.toggleAutoRead(anchorPage, anchorBubble, anchorFrac)
                                    if (starting) showHud = false
                                }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 11.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (state.isAutoReadActive) {
                                    Icon(
                                        imageVector = Icons.Default.Stop,
                                        contentDescription = null,
                                        tint = Color(0xFF111827),
                                        modifier = Modifier.size(16.dp)
                                    )
                                } else {
                                    AutoReadDialogIcon(
                                        tint = GoldBright,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                                Spacer(Modifier.width(5.dp))
                                Text(
                                    text = if (state.isAutoReadActive) "Stop Auto" else "Auto Read",
                                    color = if (state.isAutoReadActive) Color(0xFF111827) else Color.White,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.ExtraBold
                                )
                            }
                        }

                        if (!state.pageOcrResults[state.currentPageIndex].isNullOrEmpty()) {
                            FloatingActionButton(
                                onClick = { showDialogueSheet = true },
                                containerColor = Color(0xFF1F2937),
                                contentColor = GoldBright,
                                modifier = Modifier.size(34.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.ChatBubbleOutline,
                                    contentDescription = "Dialogue Flow",
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }

                    // Row 2: Smooth Auto-Scroll + Voice TTS Speed -/+ Controls
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        AutoScrollSpeedPill(
                            isScrolling = state.isContinuousAutoScroll,
                            speed = prefs.autoScrollSpeed,
                            onToggleScroll = { viewModel.toggleContinuousAutoScroll() },
                            onSlower = { viewModel.adjustAutoScrollSpeed(-0.25f) },
                            onFaster = { viewModel.adjustAutoScrollSpeed(0.25f) }
                        )
                        TtsSpeedPill(
                            speed = prefs.ttsRate,
                            onSlower = { viewModel.adjustTtsRate(-0.15f) },
                            onFaster = { viewModel.adjustTtsRate(0.15f) }
                        )
                    }

                    // Row 3: Page Slider & Chapter Nav
                    Surface(
                        color = Color.Black.copy(alpha = 0.82f),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(
                                enabled = viewModel.previousChapter() != null,
                                onClick = { viewModel.previousChapter()?.let { viewModel.switchChapter(it) } }
                            ) {
                                Icon(
                                    Icons.AutoMirrored.Filled.NavigateBefore,
                                    contentDescription = "Prev Chapter",
                                    tint = if (viewModel.previousChapter() != null) Color.White else Color.Gray
                                )
                            }

                            if (pages.size > 1) {
                                Slider(
                                    value = state.currentPageIndex.toFloat(),
                                    onValueChange = { viewModel.jumpToPageManual(it.roundToInt()) },
                                    valueRange = 0f..(pages.lastIndex).toFloat(),
                                    colors = SliderDefaults.colors(
                                        thumbColor = GoldBright,
                                        activeTrackColor = VioletPrimary
                                    ),
                                    modifier = Modifier.weight(1f)
                                )
                            } else {
                                Spacer(Modifier.weight(1f))
                            }

                            Text(
                                text = "${state.currentPageIndex + 1}/${pages.size}",
                                color = Color.White,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 6.dp)
                            )

                            IconButton(
                                enabled = viewModel.nextChapter() != null,
                                onClick = { viewModel.nextChapter()?.let { viewModel.switchChapter(it) } }
                            ) {
                                Icon(
                                    Icons.AutoMirrored.Filled.NavigateNext,
                                    contentDescription = "Next Chapter",
                                    tint = if (viewModel.nextChapter() != null) Color.White else Color.Gray
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showDialogueSheet) {
        val blocks = state.pageOcrResults[state.currentPageIndex].orEmpty()
        ModalBottomSheet(onDismissRequest = { showDialogueSheet = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Dialog Halaman ${state.currentPageIndex + 1} (${blocks.size} balon)",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                LazyColumn(
                    modifier = Modifier.height(340.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    itemsIndexed(blocks) { idx, block ->
                        val roleColor = speakerColor(block.speakerRole)
                        Card(
                            shape = RoundedCornerShape(12.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                            modifier = Modifier.clickable { viewModel.speakSingleLine(block) }
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Row(
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Surface(
                                        color = roleColor,
                                        shape = RoundedCornerShape(6.dp),
                                        modifier = Modifier.clickable {
                                            viewModel.cycleBubbleSpeakerRole(state.currentPageIndex, idx)
                                        }
                                    ) {
                                        val badgeLabel = buildString {
                                            append("#${idx + 1} • ")
                                            if (block.characterName.isNotBlank() && block.characterName != block.speakerRole.label) {
                                                append("${block.characterName} (${block.speakerRole.label})")
                                            } else {
                                                append(block.speakerRole.label)
                                            }
                                            if (block.emotion.label != "Normal") {
                                                append(" • ${block.emotion.label}")
                                            }
                                            append(" ↻")
                                        }
                                        Text(
                                            text = badgeLabel,
                                            color = Color.White,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                                        )
                                    }
                                    Text(
                                        text = block.visualCue.ifBlank { "Ketuk badge ganti suara" },
                                        fontSize = 10.sp,
                                        color = VioletPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.padding(start = 6.dp)
                                    )
                                }
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = block.translatedText.ifBlank { block.originalText },
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                                if (block.translatedText != block.originalText) {
                                    Spacer(Modifier.height(4.dp))
                                    Text(
                                        text = "Original: ${block.originalText}",
                                        fontSize = 11.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(16.dp))
            }
        }
    }

    if (showChaptersSheet) {
        ModalBottomSheet(onDismissRequest = { showChaptersSheet = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
            ) {
                Text(
                    text = "Switch Chapter (${state.chapters.size})",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(bottom = 8.dp)
                )
                LazyColumn(
                    modifier = Modifier.height(360.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(state.chapters, key = { it.id }) { ch ->
                        val active = ch.id == state.currentChapter?.id
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    showChaptersSheet = false
                                    viewModel.switchChapter(ch)
                                },
                            colors = CardDefaults.cardColors(
                                containerColor = if (active) VioletPrimary.copy(alpha = 0.25f)
                                else MaterialTheme.colorScheme.surfaceVariant
                            )
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Ch. ${ch.chapter} — ${ch.title}",
                                        fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = FilterConstants.languageDisplay(ch.translatedLanguage),
                                        fontSize = 11.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                if (active) {
                                    Text("Reading", color = VioletPrimary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(20.dp))
            }
        }
    }

    if (showSettingsSheet) {
        ReaderSettingsBottomSheet(
            viewModel = viewModel,
            onDismiss = { showSettingsSheet = false }
        )
    }
}

@Composable
private fun AutoScrollSpeedPill(
    isScrolling: Boolean,
    speed: Float,
    onToggleScroll: () -> Unit,
    onSlower: () -> Unit,
    onFaster: () -> Unit
) {
    Surface(
        color = Color(0xFF111827).copy(alpha = 0.92f),
        shape = CircleShape,
        modifier = Modifier.border(
            1.dp,
            if (isScrolling) GoldBright else VioletPrimary.copy(alpha = 0.7f),
            CircleShape
        )
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(if (isScrolling) VioletPrimary else Color(0xFF1F2937))
                    .clickable(onClick = onToggleScroll)
                    .padding(horizontal = 10.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = if (isScrolling) Icons.Default.Pause else Icons.Default.PlayArrow,
                    contentDescription = "Auto Scroll",
                    tint = GoldBright,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(Modifier.width(4.dp))
                Text(
                    text = if (isScrolling) "Auto" else "Scroll",
                    color = Color.White,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            IconButton(
                onClick = onSlower,
                modifier = Modifier.size(28.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Remove,
                    contentDescription = "Slower Scroll",
                    tint = Color.White,
                    modifier = Modifier.size(16.dp)
                )
            }

            Text(
                text = String.format(Locale.US, "%.2fx", speed),
                color = GoldBright,
                fontSize = 11.sp,
                fontWeight = FontWeight.ExtraBold
            )

            IconButton(
                onClick = onFaster,
                modifier = Modifier.size(28.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Add,
                    contentDescription = "Faster Scroll",
                    tint = Color.White,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

@Composable
private fun TtsSpeedPill(
    speed: Float,
    onSlower: () -> Unit,
    onFaster: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = Color(0xFF111827).copy(alpha = 0.92f),
        shape = CircleShape,
        modifier = modifier.border(1.dp, GoldBright.copy(alpha = 0.75f), CircleShape)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = "Suara",
                color = Color.White,
                fontSize = 10.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(horizontal = 4.dp)
            )
            IconButton(onClick = onSlower, modifier = Modifier.size(26.dp)) {
                Icon(
                    imageVector = Icons.Default.Remove,
                    contentDescription = "Perlambat Suara TTS",
                    tint = Color.White,
                    modifier = Modifier.size(15.dp)
                )
            }
            Text(
                text = String.format(Locale.US, "%.2fx", speed.coerceIn(0.70f, 2.25f)),
                color = GoldBright,
                fontSize = 11.sp,
                fontWeight = FontWeight.ExtraBold
            )
            IconButton(onClick = onFaster, modifier = Modifier.size(26.dp)) {
                Icon(
                    imageVector = Icons.Default.Add,
                    contentDescription = "Percepat Suara TTS",
                    tint = Color.White,
                    modifier = Modifier.size(15.dp)
                )
            }
        }
    }
}

private fun speakerColor(role: SpeakerRole): Color = when (role) {
    SpeakerRole.ADULT_MALE -> Color(0xFF2563EB)
    SpeakerRole.YOUNG_MAN -> Color(0xFF0284C7)
    SpeakerRole.VILLAIN_MALE -> Color(0xFF4338CA)
    SpeakerRole.ADULT_FEMALE -> Color(0xFFDB2777)
    SpeakerRole.YOUNG_WOMAN -> Color(0xFFE11D48)
    SpeakerRole.CUTE_GIRL -> Color(0xFFF472B6)
    SpeakerRole.BOY -> Color(0xFF0891B2)
    SpeakerRole.GIRL -> Color(0xFFEC4899)
    SpeakerRole.ELDER -> Color(0xFF92400E)
    SpeakerRole.ELDER_FEMALE -> Color(0xFFB45309)
    SpeakerRole.MONSTER -> Color(0xFFB91C1C)
    SpeakerRole.SYSTEM_AI -> Color(0xFF0D9488)
    SpeakerRole.NARRATOR -> Color(0xFF6D28D9)
}

@Composable
private fun ComicPageItem(
    imageUrl: String,
    pageIndex: Int,
    isScanning: Boolean,
    ocrBlocks: List<OcrBlockItem>,
    translatedBitmap: android.graphics.Bitmap? = null,
    activeBubbleIndex: Int,
    activeSfxBadge: String? = null,
    fillWidth: Boolean,
    scalePercent: Float = 0.95f,
    onImageLoadedChange: (Boolean) -> Unit = {},
    onTapCenter: () -> Unit,
    onTapPrevPage: () -> Unit = {},
    onTapNextPage: () -> Unit = {}
) {
    var scale by remember(imageUrl) { mutableFloatStateOf(1f) }
    var offset by remember(imageUrl) { mutableStateOf(Offset.Zero) }
    var boxSize by remember { mutableStateOf(IntSize.Zero) }
    var isImageReady by remember(imageUrl) { mutableStateOf(false) }

    val transformState = rememberTransformableState { zoomChange, panChange, _ ->
        val newScale = (scale * zoomChange).coerceIn(1f, 3.5f)
        scale = newScale
        offset = if (newScale > 1f) {
            offset + panChange
        } else {
            Offset.Zero
        }
    }

    val containerModifier = if (!fillWidth) {
        Modifier.fillMaxSize(scalePercent)
    } else {
        Modifier.fillMaxWidth(scalePercent)
    }

    val knownAspect = ocrBlocks.firstOrNull()?.let { b ->
        if (b.imageWidth > 0 && b.imageHeight > 0) b.imageWidth.toFloat() / b.imageHeight.toFloat() else null
    }

    Box(
        modifier = containerModifier
            .onSizeChanged { boxSize = it }
            .pointerInput(boxSize, onTapPrevPage, onTapNextPage, onTapCenter) {
                detectTapGestures(
                    onTap = { tapOffset ->
                        val ratioX = if (boxSize.width > 0) tapOffset.x / boxSize.width.toFloat() else 0.5f
                        when {
                            ratioX < 0.28f -> onTapPrevPage()
                            ratioX > 0.72f -> onTapNextPage()
                            else -> onTapCenter()
                        }
                    },
                    onDoubleTap = {
                        if (scale > 1.2f) {
                            scale = 1f
                            offset = Offset.Zero
                        } else {
                            scale = 2f
                        }
                    }
                )
            }
            .then(if (scale > 1f || !fillWidth) Modifier.transformable(transformState) else Modifier)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                translationX = offset.x
                translationY = offset.y
            },
        contentAlignment = Alignment.Center
    ) {
        val pageCtx = androidx.compose.ui.platform.LocalContext.current
        val pageRequest = remember(imageUrl, pageCtx) {
            val origin = runCatching {
                val u = android.net.Uri.parse(imageUrl)
                if (!u.scheme.isNullOrBlank() && !u.host.isNullOrBlank()) "${u.scheme}://${u.host}/" else null
            }.getOrNull()
            coil.request.ImageRequest.Builder(pageCtx)
                .data(imageUrl)
                .apply {
                    if (origin != null) addHeader("Referer", origin)
                    addHeader("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36")
                }
                .crossfade(true)
                .build()
        }
        SubcomposeAsyncImage(
            model = pageRequest,
            contentDescription = "Page ${pageIndex + 1}",
            contentScale = if (fillWidth) ContentScale.FillWidth else ContentScale.Fit,
            modifier = if (fillWidth) Modifier.fillMaxWidth() else Modifier.fillMaxSize()
        ) {
            val stateSuccess = painter.state is coil.compose.AsyncImagePainter.State.Success
            LaunchedEffect(stateSuccess) {
                isImageReady = stateSuccess
                onImageLoadedChange(stateSuccess)
            }

            when (painter.state) {
                is coil.compose.AsyncImagePainter.State.Loading -> {
                    val loadingMod = if (fillWidth && knownAspect != null) {
                        Modifier
                            .fillMaxWidth()
                            .aspectRatio(knownAspect)
                    } else {
                        Modifier
                            .fillMaxWidth()
                            .height(340.dp)
                    }
                    Box(
                        modifier = loadingMod.background(Color(0xFF111827)),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            CircularProgressIndicator(color = VioletPrimary)
                            Spacer(Modifier.height(8.dp))
                            Text("Loading page ${pageIndex + 1}...", color = Color.Gray, fontSize = 12.sp)
                        }
                    }
                }
                is coil.compose.AsyncImagePainter.State.Error -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(260.dp)
                            .background(Color(0xFF1F2937)),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("Failed to load page ${pageIndex + 1}", color = Color.LightGray)
                    }
                }
                else -> {
                    var renderedSize by remember(imageUrl) { mutableStateOf(IntSize.Zero) }
                    val imgModifier = (if (fillWidth) Modifier.fillMaxWidth() else Modifier.fillMaxSize())
                        .onSizeChanged { renderedSize = it }
                    Box(
                        modifier = if (fillWidth) Modifier.fillMaxWidth() else Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        if (translatedBitmap != null && !translatedBitmap.isRecycled) {
                            val composeBmp = remember(translatedBitmap) { translatedBitmap.asImageBitmap() }
                            Image(
                                bitmap = composeBmp,
                                contentDescription = "Page ${pageIndex + 1} Translated",
                                contentScale = if (fillWidth) ContentScale.FillWidth else ContentScale.Fit,
                                modifier = imgModifier
                            )
                        } else {
                            this@SubcomposeAsyncImage.SubcomposeAsyncImageContent(
                                modifier = imgModifier
                            )
                        }
                        val activeSize = if (renderedSize.width > 0 && renderedSize.height > 0) renderedSize else boxSize
                        val translatedOnlyBlocks = remember(ocrBlocks) {
                            ocrBlocks.filter {
                                it.translatedText.isNotBlank() &&
                                    !it.translatedText.trim().equals(it.originalText.trim(), ignoreCase = true)
                            }
                        }
                        if (ocrBlocks.isNotEmpty() && activeSize.width > 0 && activeSize.height > 0) {
                            if (translatedBitmap != null && !translatedBitmap.isRecycled) {
                                // Translation is rendered cleanly onto the comic bitmap itself (Panelglass + Kites style);
                                // only render a sleek active speech / Manga_Voice SFX spotlight highlight while reading aloud!
                                if (activeBubbleIndex in ocrBlocks.indices) {
                                    ActiveSpeechSpotlightOverlay(
                                        block = ocrBlocks[activeBubbleIndex],
                                        activeSfxBadge = activeSfxBadge,
                                        containerSize = activeSize,
                                        fillWidth = fillWidth,
                                        modifier = Modifier.matchParentSize()
                                    )
                                }
                            } else if (translatedOnlyBlocks.isNotEmpty()) {
                                val mappedActiveIdx = if (activeBubbleIndex in ocrBlocks.indices) {
                                    translatedOnlyBlocks.indexOf(ocrBlocks[activeBubbleIndex])
                                } else -1
                                OcrBlocksOverlay(
                                    blocks = translatedOnlyBlocks,
                                    activeBubbleIndex = mappedActiveIdx,
                                    containerSize = activeSize,
                                    fillWidth = fillWidth,
                                    modifier = Modifier.matchParentSize()
                                )
                            } else if (activeBubbleIndex in ocrBlocks.indices) {
                                // Comic already in Indonesian: keep bubbles 100% original, only highlight active bubble when spoken
                                ActiveSpeechSpotlightOverlay(
                                    block = ocrBlocks[activeBubbleIndex],
                                    activeSfxBadge = activeSfxBadge,
                                    containerSize = activeSize,
                                    fillWidth = fillWidth,
                                    modifier = Modifier.matchParentSize()
                                )
                            }
                        }
                    }
                }
            }
        }

        if (isScanning) {
            ScanningLaserOverlay()
        }
    }
}

@Composable
private fun ActiveSpeechSpotlightOverlay(
    block: OcrBlockItem,
    activeSfxBadge: String?,
    containerSize: IntSize,
    fillWidth: Boolean,
    modifier: Modifier = Modifier
) {
    if (block.imageWidth <= 0 || block.imageHeight <= 0) return
    val density = LocalDensity.current
    val containerW = containerSize.width.toFloat()
    val containerH = containerSize.height.toFloat()
    val imgW = block.imageWidth.toFloat()
    val imgH = block.imageHeight.toFloat()

    val scaleX: Float
    val scaleY: Float
    val offsetX: Float
    val offsetY: Float
    if (fillWidth) {
        scaleX = containerW / imgW
        scaleY = containerH / imgH
        offsetX = 0f
        offsetY = 0f
    } else {
        val imgAspect = imgW / imgH
        val boxAspect = containerW / containerH
        val fitScale = if (imgAspect > boxAspect) containerW / imgW else containerH / imgH
        scaleX = fitScale
        scaleY = fitScale
        offsetX = if (imgAspect > boxAspect) 0f else (containerW - imgW * fitScale) / 2f
        offsetY = if (imgAspect > boxAspect) (containerH - imgH * fitScale) / 2f else 0f
    }

    val box = block.bubbleBox
    val left = (box.left * scaleX + offsetX - 4f).coerceIn(0f, containerW)
    val top = (box.top * scaleY + offsetY - 4f).coerceIn(0f, containerH)
    val right = (box.right * scaleX + offsetX + 4f).coerceIn(left + 20f, containerW.coerceAtLeast(left + 20f))
    val bottom = (box.bottom * scaleY + offsetY + 4f).coerceIn(top + 20f, containerH.coerceAtLeast(top + 20f))
    val shape = if (block.isEnclosedBubble) RoundedCornerShape(42) else RoundedCornerShape(10.dp)
    val accent = if (activeSfxBadge != null) RoseAdult else GoldBright

    Box(modifier = modifier) {
        Box(
            modifier = Modifier
                .offset { IntOffset(left.roundToInt(), top.roundToInt()) }
                .size(
                    width = with(density) { (right - left).toDp() },
                    height = with(density) { (bottom - top).toDp() }
                )
                .background(accent.copy(alpha = if (activeSfxBadge != null) 0.18f else 0.11f), shape)
                .border(2.dp, accent.copy(alpha = 0.85f), shape)
        )
    }
}

@Composable
private fun OcrBlocksOverlay(
    blocks: List<OcrBlockItem>,
    activeBubbleIndex: Int,
    containerSize: IntSize,
    fillWidth: Boolean,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    val textMeasurer = rememberTextMeasurer()
    val first = blocks.firstOrNull() ?: return
    if (first.imageWidth <= 0 || first.imageHeight <= 0) return

    val containerW = containerSize.width.toFloat()
    val containerH = containerSize.height.toFloat()
    val imgW = first.imageWidth.toFloat()
    val imgH = first.imageHeight.toFloat()

    val scaleX: Float
    val scaleY: Float
    val offsetX: Float
    val offsetY: Float

    if (fillWidth) {
        scaleX = containerW / imgW
        scaleY = containerH / imgH
        offsetX = 0f
        offsetY = 0f
    } else {
        val imgAspect = imgW / imgH
        val boxAspect = containerW / containerH
        val fitScale = if (imgAspect > boxAspect) containerW / imgW else containerH / imgH
        scaleX = fitScale
        scaleY = fitScale
        offsetX = if (imgAspect > boxAspect) 0f else (containerW - imgW * fitScale) / 2f
        offsetY = if (imgAspect > boxAspect) (containerH - imgH * fitScale) / 2f else 0f
    }

    LaunchedEffect(first.id, containerSize, fillWidth) {
        android.util.Log.i(
            "FhOcrDiag",
            "Overlay img=${first.imageWidth}x${first.imageHeight} container=${containerSize.width}x${containerSize.height} fillW=$fillWidth scale=($scaleX,$scaleY) off=($offsetX,$offsetY) blk0=(${first.box.left},${first.box.top},${first.box.right},${first.box.bottom})"
        )
    }

    Box(modifier = modifier) {
        blocks.forEachIndexed { idx, block ->
            val displayText = block.translatedText.ifBlank { block.originalText }.trim()
            if (displayText.isEmpty()) return@forEachIndexed

            // Map BOTH original glyph box and detected speech balloon box to screen coordinates
            val origLeft = (block.box.left * scaleX + offsetX).coerceIn(0f, containerW)
            val origTop = (block.box.top * scaleY + offsetY).coerceIn(0f, containerH)
            val origRight = (block.box.right * scaleX + offsetX).coerceIn(origLeft, containerW)
            val origBottom = (block.box.bottom * scaleY + offsetY).coerceIn(origTop, containerH)

            val padEraserX = with(density) { 4.dp.toPx() }
            val padEraserY = with(density) { 3.dp.toPx() }
            val rawTextLeft = (origLeft - padEraserX).coerceIn(0f, containerW)
            val rawTextTop = (origTop - padEraserY).coerceIn(0f, containerH)
            val rawTextRight = (origRight + padEraserX).coerceIn(rawTextLeft + 8f, containerW.coerceAtLeast(rawTextLeft + 8f))
            val rawTextBottom = (origBottom + padEraserY).coerceIn(rawTextTop + 8f, containerH.coerceAtLeast(rawTextTop + 8f))

            val targetBox = block.bubbleBox
            var rawLeft = minOf(rawTextLeft, targetBox.left * scaleX + offsetX).coerceIn(0f, (containerW - 36f).coerceAtLeast(0f))
            var rawTop = minOf(rawTextTop, targetBox.top * scaleY + offsetY).coerceIn(0f, (containerH - 22f).coerceAtLeast(0f))
            var rawRight = maxOf(rawTextRight, targetBox.right * scaleX + offsetX).coerceIn(rawLeft + 36f, containerW.coerceAtLeast(rawLeft + 36f))
            var rawBottom = maxOf(rawTextBottom, targetBox.bottom * scaleY + offsetY).coerceIn(rawTop + 22f, containerH.coerceAtLeast(rawTop + 22f))

            // Ensure narrow vertical strips get enough horizontal room so words wrap at word boundaries instead of letter-by-letter
            val minReadablePx = with(density) { 88.dp.toPx() }.coerceAtMost(containerW * 0.42f)
            val curW = rawRight - rawLeft
            if (!block.isEnclosedBubble && curW < minReadablePx && displayText.length > 10) {
                val centerX = (origLeft + origRight) / 2f
                rawLeft = (centerX - minReadablePx / 2f).coerceIn(0f, (containerW - minReadablePx).coerceAtLeast(0f))
                rawRight = (rawLeft + minReadablePx).coerceAtMost(containerW)
            }

            val bubbleWPx = (rawRight - rawLeft).coerceAtLeast(28f)
            val initialBubbleHPx = (rawBottom - rawTop).coerceAtLeast(22f)

            val isActive = idx == activeBubbleIndex
            val roleColor = speakerColor(block.speakerRole)
            val sampledBg = Color(block.bgColorArgb)
            val fillColor = when {
                isActive -> Color(0xFFFEF08A)
                block.isEnclosedBubble -> sampledBg
                else -> sampledBg.copy(alpha = 0.96f)
            }
            val inkColor = if (isActive) Color(0xFF141414) else Color(block.textColorArgb)
            val bubbleShape = if (block.isEnclosedBubble) RoundedCornerShape(42) else RoundedCornerShape(8.dp)

            val padFracX = if (block.isEnclosedBubble) 0.06f else 0.05f
            val padFracY = if (block.isEnclosedBubble) 0.06f else 0.05f
            val safeWPx = (bubbleWPx * (1f - padFracX * 2f)).roundToInt().coerceAtLeast(18)
            val safeHPx = (initialBubbleHPx * (1f - padFracY * 2f)).roundToInt().coerceAtLeast(16)

            val (fittedSp, requiredHPx) = remember(displayText, safeWPx, safeHPx, isActive) {
                var low = 5.0f
                var high = if (block.isEnclosedBubble) 18.5f else 15.5f
                var best = low
                repeat(10) {
                    val mid = (low + high) / 2f
                    val result = textMeasurer.measure(
                        text = displayText,
                        style = TextStyle(
                            fontSize = mid.sp,
                            lineHeight = (mid * 1.10f).sp,
                            fontWeight = if (isActive) FontWeight.Bold else FontWeight.SemiBold,
                            textAlign = TextAlign.Center
                        ),
                        overflow = TextOverflow.Clip,
                        softWrap = true,
                        constraints = Constraints(
                            maxWidth = safeWPx,
                            maxHeight = safeHPx
                        )
                    )
                    if (!result.hasVisualOverflow) {
                        best = mid
                        low = mid
                    } else {
                        high = mid
                    }
                }
                val finalMeasure = textMeasurer.measure(
                    text = displayText,
                    style = TextStyle(
                        fontSize = best.sp,
                        lineHeight = (best * 1.10f).sp,
                        fontWeight = if (isActive) FontWeight.Bold else FontWeight.SemiBold,
                        textAlign = TextAlign.Center
                    ),
                    softWrap = true,
                    constraints = Constraints(maxWidth = safeWPx)
                )
                best to maxOf(initialBubbleHPx, finalMeasure.size.height / (1f - padFracY * 2f) + 4f)
            }

            // Expand vertically centered over the original glyphs if needed so full translation NEVER truncates with "..."
            val finalHPx = requiredHPx.coerceAtMost(containerH - rawTop)
            val centerY = (origTop + origBottom) / 2f
            val bubbleY = if (finalHPx > initialBubbleHPx + 2f) {
                (centerY - finalHPx / 2f).coerceIn(0f, (containerH - finalHPx).coerceAtLeast(0f)).roundToInt()
            } else {
                rawTop.roundToInt()
            }
            val bubbleX = rawLeft.roundToInt()
            val bubbleWDp = with(density) { bubbleWPx.toDp() }
            val bubbleHDp = with(density) { finalHPx.toDp() }

            // 1. Complete eraser mask directly over raw foreign OCR glyphs
            Box(
                modifier = Modifier
                    .offset { IntOffset(rawTextLeft.roundToInt(), rawTextTop.roundToInt()) }
                    .size(
                        width = with(density) { (rawTextRight - rawTextLeft).toDp() },
                        height = with(density) { (rawTextBottom - rawTextTop).toDp() }
                    )
                    .background(fillColor, RoundedCornerShape(6.dp))
            )

            // 2. Centered in-bubble typeset container directly on top of the speech bubble / original text
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .offset { IntOffset(bubbleX, bubbleY) }
                    .size(width = bubbleWDp, height = bubbleHDp)
                    .background(fillColor, bubbleShape)
                    .then(
                        if (isActive) {
                            Modifier.border(2.dp, GoldBright, bubbleShape)
                        } else if (!block.isEnclosedBubble) {
                            Modifier.border(0.75.dp, roleColor.copy(alpha = 0.45f), bubbleShape)
                        } else {
                            Modifier
                        }
                    )
                    .padding(
                        horizontal = with(density) { (bubbleWPx * padFracX).toDp() },
                        vertical = with(density) { (finalHPx * padFracY).toDp() }
                    )
            ) {
                Text(
                    text = displayText,
                    color = inkColor,
                    fontSize = fittedSp.sp,
                    lineHeight = (fittedSp * 1.10f).sp,
                    fontWeight = if (isActive) FontWeight.Bold else FontWeight.SemiBold,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

@Composable
private fun ScanningLaserOverlay() {
    val transition = rememberInfiniteTransition(label = "ocr_scan")
    val progress by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(1100, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "scan_line"
    )

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF2E1065).copy(alpha = 0.22f))
    ) {
        val yOffset = maxHeight * progress
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(4.dp)
                .offset(y = yOffset)
                .background(
                    Brush.horizontalGradient(
                        listOf(Color.Transparent, GoldBright, VioletPrimary, GoldBright, Color.Transparent)
                    )
                )
        )
    }
}

@Composable
private fun EndOfChapterBanner(
    nextChapterTitle: String?,
    countdownSec: Float? = null,
    onNextChapter: () -> Unit,
    onCancelAutoAdvance: () -> Unit = {},
    onBackToDetail: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(20.dp),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFF1E1B4B))
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = "Chapter Complete!",
                color = GoldBright,
                fontWeight = FontWeight.ExtraBold,
                fontSize = 18.sp
            )
            Spacer(Modifier.height(6.dp))
            if (nextChapterTitle != null) {
                Text(
                    text = if (countdownSec != null) {
                        String.format(Locale.US, "Otomatis lanjut ke %s dalam %.1fs...", nextChapterTitle, countdownSec)
                    } else {
                        "Up Next: $nextChapterTitle"
                    },
                    color = Color.White,
                    fontSize = 13.sp
                )
                Spacer(Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (countdownSec != null) {
                        Button(
                            onClick = onCancelAutoAdvance,
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF374151)),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Batal", fontWeight = FontWeight.Bold)
                        }
                    }
                    Button(
                        onClick = onNextChapter,
                        colors = ButtonDefaults.buttonColors(containerColor = VioletPrimary),
                        modifier = Modifier.weight(1.4f)
                    ) {
                        Text("Lanjut Chapter", fontWeight = FontWeight.Bold)
                    }
                }
            } else {
                Text(
                    text = "You have reached the latest available chapter.",
                    color = Color(0xFFD1D5DB),
                    fontSize = 13.sp
                )
                Spacer(Modifier.height(12.dp))
                Button(onClick = onBackToDetail, modifier = Modifier.fillMaxWidth()) {
                    Text("Back to Comic Details")
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun ReaderSettingsBottomSheet(
    viewModel: ReaderViewModel,
    onDismiss: () -> Unit
) {
    val prefs by viewModel.preferences.collectAsStateWithLifecycle()
    val ttsState by viewModel.ttsState.collectAsStateWithLifecycle()

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text("Reader & AI Settings", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text("Screen Always On", fontWeight = FontWeight.SemiBold)
                    Text("Layar tetap menyala saat membaca komik", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Switch(checked = prefs.keepScreenOn, onCheckedChange = { viewModel.setKeepScreenOn(it) })
            }

            Text("Reading Mode", fontWeight = FontWeight.SemiBold)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ReaderMode.entries.forEach { mode ->
                    FilterChip(
                        selected = prefs.readerMode == mode,
                        onClick = { viewModel.setReaderMode(mode) },
                        label = { Text(mode.label, fontSize = 12.sp) }
                    )
                }
            }

            Column {
                Text(
                    "Kecepatan Auto-Scroll: ${String.format(Locale.US, "%.2fx", prefs.autoScrollSpeed)}",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Slider(
                    value = prefs.autoScrollSpeed.coerceIn(0.25f, 8.0f),
                    onValueChange = { viewModel.setAutoScrollSpeed(it) },
                    valueRange = 0.25f..8.0f
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(0.5f, 1.0f, 2.0f, 4.0f, 6.0f, 8.0f).forEach { preset ->
                        FilterChip(
                            selected = kotlin.math.abs(prefs.autoScrollSpeed - preset) < 0.05f,
                            onClick = { viewModel.setAutoScrollSpeed(preset) },
                            label = { Text("${preset.let { if (it % 1f == 0f) it.toInt().toString() else it.toString() }}x", fontSize = 11.sp) }
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text("Data Saver Quality", fontWeight = FontWeight.SemiBold)
                    Text("Faster loading with smaller images", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Switch(checked = prefs.useDataSaver, onCheckedChange = { viewModel.setDataSaver(it) })
            }

            Text("OCR Source Script", fontWeight = FontWeight.SemiBold)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OcrScript.entries.forEach { script ->
                    FilterChip(
                        selected = prefs.ocrScript == script,
                        onClick = { viewModel.setOcrScript(script) },
                        label = { Text(script.label, fontSize = 12.sp) }
                    )
                }
            }

            Text("Translate To", fontWeight = FontWeight.SemiBold)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                FilterConstants.translateTargetLanguages.take(12).forEach { lang ->
                    FilterChip(
                        selected = prefs.targetTranslateLang == lang.id,
                        onClick = { viewModel.setTargetLanguage(lang.id) },
                        label = { Text(lang.label, fontSize = 12.sp) }
                    )
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.GraphicEq, contentDescription = null, tint = VioletPrimary)
                Spacer(Modifier.width(6.dp))
                Text("AI Multi-Voice (TTS)", fontWeight = FontWeight.SemiBold)
            }

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Kecepatan Suara TTS: ${String.format(Locale.US, "%.2fx", prefs.ttsRate.coerceIn(0.70f, 2.25f))}", fontSize = 13.sp, fontWeight = FontWeight.Medium)
                Slider(
                    value = prefs.ttsRate.coerceIn(0.70f, 2.25f),
                    onValueChange = { viewModel.setTtsRate(kotlin.math.round(it * 20f) / 20f) },
                    valueRange = 0.70f..2.25f
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    listOf(1.0f, 1.35f, 1.6f, 1.85f, 2.1f).forEach { preset ->
                        FilterChip(
                            selected = kotlin.math.abs(prefs.ttsRate - preset) < 0.04f,
                            onClick = { viewModel.setTtsRate(preset) },
                            label = { Text("${preset}x", fontSize = 10.sp) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            Column {
                Text(
                    "Jeda Auto-Scroll Halaman: ${String.format(Locale.US, "%.1fs", prefs.ttsPageDelayMs / 1000f)}",
                    fontSize = 13.sp
                )
                Slider(
                    value = prefs.ttsPageDelayMs.toFloat(),
                    onValueChange = { viewModel.setTtsPageDelay(it.toLong()) },
                    valueRange = 800f..3500f
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text("Read Translated Text", fontWeight = FontWeight.Medium)
                    Text("Off = speak original OCR text", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Switch(checked = prefs.ttsReadTranslated, onCheckedChange = { viewModel.setTtsReadTranslated(it) })
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text("Auto-Scroll Next Page (TTS)", fontWeight = FontWeight.Medium)
                    Text("Scroll perlahan ke halaman berikutnya (95% view)", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Switch(checked = prefs.ttsAutoAdvance, onCheckedChange = { viewModel.setTtsAutoAdvance(it) })
            }

            Text(
                text = if (ttsState.isInitialized) "${ttsState.availableVoices.size} system TTS voices ready" else "Initializing TTS...",
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(bottom = 24.dp)
            )
        }
    }
}

/**
 * Custom FH Comic style speech-bubble-with-play icon ([💬▶]) drawn crisply via Canvas.
 */
@Composable
private fun AutoReadDialogIcon(
    tint: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val strokePx = (w * 0.085f).coerceAtLeast(2.2f)
        val r = w * 0.12f

        val bubblePath = Path().apply {
            moveTo(w * 0.14f + r, h * 0.14f)
            lineTo(w * 0.86f - r, h * 0.14f)
            quadraticTo(w * 0.86f, h * 0.14f, w * 0.86f, h * 0.14f + r)
            lineTo(w * 0.86f, h * 0.70f - r)
            quadraticTo(w * 0.86f, h * 0.70f, w * 0.86f - r, h * 0.70f)
            lineTo(w * 0.34f, h * 0.70f)
            lineTo(w * 0.14f, h * 0.88f)
            lineTo(w * 0.14f, h * 0.14f + r)
            quadraticTo(w * 0.14f, h * 0.14f, w * 0.14f + r, h * 0.14f)
            close()
        }
        drawPath(
            path = bubblePath,
            color = tint,
            style = Stroke(width = strokePx, cap = StrokeCap.Round, join = StrokeJoin.Round)
        )

        val playPath = Path().apply {
            moveTo(w * 0.42f, h * 0.29f)
            lineTo(w * 0.65f, h * 0.42f)
            lineTo(w * 0.42f, h * 0.55f)
            close()
        }
        drawPath(path = playPath, color = tint)
    }
}
