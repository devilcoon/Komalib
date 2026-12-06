package com.example.ui.reader

import android.Manifest
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.BrokenImage
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.ViewDay
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import coil.imageLoader
import coil.request.CachePolicy
import coil.request.ImageRequest
import coil.size.Size
import com.example.R
import com.example.data.local.ChapterPageEntity
import com.example.data.model.DownloadStatus
import com.example.data.model.ReaderMode
import com.example.data.model.ReadingDirection
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

@Composable
fun ReaderScreen(
    viewModel: ReaderViewModel,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    var showHud by remember { mutableStateOf(true) }
    var containerSize by remember { mutableStateOf(IntSize.Zero) }

    // Pinch-to-zoom state
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }

    var pendingDownloadAction by remember { mutableStateOf<(() -> Unit)?>(null) }
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) {
        pendingDownloadAction?.invoke()
        pendingDownloadAction = null
    }
    val runWithNotificationPermission: (() -> Unit) -> Unit = { action ->
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pendingDownloadAction = action
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            action()
        }
    }

    LaunchedEffect(Unit) {
        viewModel.events.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            viewModel.persistCurrentProgressSyncSafe()
        }
    }

    // Prefetch upcoming 3 pages with headers & cache enabled
    LaunchedEffect(uiState.currentPage, uiState.pages, uiState.sourceBaseUrl, uiState.userAgent) {
        val pages = uiState.pages
        if (pages.isEmpty()) return@LaunchedEffect
        val loader = context.imageLoader
        val start = (uiState.currentPage + 1).coerceAtMost(pages.size)
        val end = (uiState.currentPage + 4).coerceAtMost(pages.size)
        for (idx in start until end) {
            val req = buildPageImageRequest(
                context = context,
                locator = pages[idx].pageLocator,
                sourceBaseUrl = uiState.sourceBaseUrl,
                userAgent = uiState.userAgent
            )
            loader.enqueue(req)
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFF08090C))
            .onSizeChanged { containerSize = it }
    ) {
        if (uiState.isLoading) {
            CircularProgressIndicator(
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.align(Alignment.Center)
            )
            return@Box
        }

        if (uiState.errorMessage != null) {
            Column(
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Icon(
                    imageVector = Icons.Filled.CloudOff,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(48.dp)
                )
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = uiState.errorMessage.orEmpty(),
                    style = MaterialTheme.typography.titleMedium,
                    color = Color.White,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(16.dp))
                Button(onClick = viewModel::retryOnlineLoad) {
                    Text(stringResource(R.string.btn_retry))
                }
                if (uiState.errorWebViewUrl != null) {
                    Spacer(modifier = Modifier.height(10.dp))
                    FilledTonalButton(onClick = viewModel::openInWebViewAndRetry) {
                        Icon(
                            imageVector = Icons.Filled.Language,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(stringResource(R.string.open_source_webview))
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                TextButton(onClick = onBack) {
                    Text(stringResource(R.string.back_cd), color = Color(0xFFB4BAC8))
                }
            }
            return@Box
        }

        val pages = uiState.pages
        val hasLocalChapter = uiState.chapter != null
        val isReady = (hasLocalChapter || uiState.isOnlineChapter) && pages.isNotEmpty()
        if (!isReady) {
            Column(
                modifier = Modifier.align(Alignment.Center),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = stringResource(R.string.empty_filter_title),
                    color = Color.White
                )
                Spacer(modifier = Modifier.height(12.dp))
                TextButton(onClick = onBack) {
                    Text(stringResource(R.string.back_cd))
                }
            }
            return@Box
        }

        val hasPrevChapter = if (uiState.isOnlineChapter) uiState.hasPrevOnlineChapter else uiState.prevChapterId != null
        val hasNextChapter = if (uiState.isOnlineChapter) uiState.hasNextOnlineChapter else uiState.nextChapterId != null
        val displayTitle = if (uiState.isOnlineChapter) uiState.onlineTitleName else uiState.title?.title.orEmpty()
        val displayChapter = if (uiState.isOnlineChapter) uiState.onlineChapterName else uiState.chapter?.name.orEmpty()

        val pagerState = rememberPagerState(
            initialPage = uiState.currentPage.coerceIn(0, (pages.size - 1).coerceAtLeast(0)),
            pageCount = { pages.size }
        )
        val lazyListState = rememberLazyListState(
            initialFirstVisibleItemIndex = uiState.currentPage.coerceIn(0, (pages.size - 1).coerceAtLeast(0))
        )

        // Reset zoom and sync page when chapter changes
        LaunchedEffect(uiState.chapterKey) {
            scale = 1f
            offset = Offset.Zero
            val target = uiState.currentPage.coerceIn(0, (pages.size - 1).coerceAtLeast(0))
            pagerState.scrollToPage(target)
            lazyListState.scrollToItem(target)
        }

        // Sync scroll positions when switching reader mode
        LaunchedEffect(uiState.readerMode) {
            scale = 1f
            offset = Offset.Zero
            val target = uiState.currentPage.coerceIn(0, (pages.size - 1).coerceAtLeast(0))
            if (uiState.readerMode == ReaderMode.PAGED) {
                pagerState.scrollToPage(target)
            } else {
                lazyListState.scrollToItem(target)
            }
        }

        // Observe settled page in Paged mode
        LaunchedEffect(pagerState, uiState.readerMode) {
            if (uiState.readerMode == ReaderMode.PAGED) {
                snapshotFlow { pagerState.settledPage }
                    .distinctUntilChanged()
                    .collect { settled ->
                        scale = 1f
                        offset = Offset.Zero
                        viewModel.onPageChanged(settled)
                    }
            }
        }

        // Observe first visible item in Vertical Strip mode
        LaunchedEffect(lazyListState, uiState.readerMode) {
            if (uiState.readerMode == ReaderMode.VERTICAL_STRIP) {
                snapshotFlow { lazyListState.firstVisibleItemIndex }
                    .distinctUntilChanged()
                    .collect { idx ->
                        viewModel.onPageChanged(idx)
                    }
            }
        }

        val navigateToPage: (Int) -> Unit = { targetPage ->
            val clamped = targetPage.coerceIn(0, pages.lastIndex)
            scope.launch {
                if (uiState.readerMode == ReaderMode.PAGED) {
                    pagerState.animateScrollToPage(clamped)
                } else {
                    lazyListState.animateScrollToItem(clamped)
                }
            }
            viewModel.onPageChanged(clamped)
        }

        val handleEdgeTap: (Offset) -> Unit = { tapOffset ->
            val width = containerSize.width.toFloat().coerceAtLeast(1f)
            val ratio = tapOffset.x / width
            when {
                ratio < 0.28f -> {
                    val target = if (uiState.readingDirection == ReadingDirection.RTL) {
                        uiState.currentPage + 1
                    } else {
                        uiState.currentPage - 1
                    }
                    if (target in pages.indices) {
                        navigateToPage(target)
                    }
                }
                ratio > 0.72f -> {
                    val target = if (uiState.readingDirection == ReadingDirection.RTL) {
                        uiState.currentPage - 1
                    } else {
                        uiState.currentPage + 1
                    }
                    if (target in pages.indices) {
                        navigateToPage(target)
                    }
                }
                else -> {
                    showHud = !showHud
                }
            }
        }

        val handleDoubleTap: (Offset) -> Unit = { tapOffset ->
            if (scale > 1.05f) {
                scale = 1f
                offset = Offset.Zero
            } else {
                val targetScale = 2.2f
                val centerX = containerSize.width / 2f
                val centerY = containerSize.height / 2f
                val rawX = (centerX - tapOffset.x) * (targetScale - 1f)
                val rawY = (centerY - tapOffset.y) * (targetScale - 1f)
                val maxX = (containerSize.width * (targetScale - 1f)) / 2f
                val maxY = (containerSize.height * (targetScale - 1f)) / 2f
                scale = targetScale
                offset = Offset(
                    x = rawX.coerceIn(-maxX, maxX),
                    y = rawY.coerceIn(-maxY, maxY)
                )
            }
        }

        val aspectRatioCache = remember(uiState.chapterKey) { mutableStateMapOf<Int, Float>() }

        // Main Reader Content Surface with multi-touch pinch-zoom + edge taps
        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(uiState.readerMode, uiState.readingDirection, uiState.currentPage, pages.size) {
                    detectTapGestures(
                        onTap = { tapOffset -> handleEdgeTap(tapOffset) },
                        onDoubleTap = { tapOffset -> handleDoubleTap(tapOffset) }
                    )
                }
                .pointerInput(containerSize) {
                    awaitEachGesture {
                        awaitFirstDown(requireUnconsumed = false)
                        do {
                            val event = awaitPointerEvent()
                            val pressedCount = event.changes.count { it.pressed }
                            if (pressedCount >= 2) {
                                val zoom = event.calculateZoom()
                                val pan = event.calculatePan()
                                val newScale = (scale * zoom).coerceIn(1f, 3.5f)
                                val maxX = (containerSize.width * (newScale - 1f)) / 2f
                                val maxY = (containerSize.height * (newScale - 1f)) / 2f
                                val newOffset = if (newScale <= 1.01f) {
                                    Offset.Zero
                                } else {
                                    Offset(
                                        x = (offset.x + pan.x).coerceIn(-maxX, maxX),
                                        y = (offset.y + pan.y).coerceIn(-maxY, maxY)
                                    )
                                }
                                scale = newScale
                                offset = newOffset
                                event.changes.forEach { it.consume() }
                            } else if (pressedCount == 1 && scale > 1.02f) {
                                val pan = event.calculatePan()
                                if (pan != Offset.Zero) {
                                    val maxX = (containerSize.width * (scale - 1f)) / 2f
                                    val maxY = (containerSize.height * (scale - 1f)) / 2f
                                    offset = Offset(
                                        x = (offset.x + pan.x).coerceIn(-maxX, maxX),
                                        y = (offset.y + pan.y).coerceIn(-maxY, maxY)
                                    )
                                    event.changes.forEach { it.consume() }
                                }
                            }
                        } while (event.changes.any { it.pressed })
                    }
                }
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                        translationX = offset.x
                        translationY = offset.y
                    }
            ) {
                if (uiState.readerMode == ReaderMode.VERTICAL_STRIP) {
                    LazyColumn(
                        state = lazyListState,
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag("reader_vertical_list")
                    ) {
                        itemsIndexed(
                            items = pages,
                            key = { _, page -> "${uiState.chapterKey}_${page.id}_${page.pageLocator}" }
                        ) { index, page ->
                            VerticalStripPageItem(
                                page = page,
                                sourceBaseUrl = uiState.sourceBaseUrl,
                                userAgent = uiState.userAgent,
                                cachedAspectRatio = aspectRatioCache[index],
                                onAspectRatioMeasured = { ratio ->
                                    aspectRatioCache[index] = ratio
                                },
                                alternateUrlProvider = viewModel::alternateImageUrl,
                                onWorkingUrl = viewModel::rememberWorkingHostFromUrl
                            )
                        }

                        if (hasNextChapter || hasPrevChapter) {
                            item(key = "chapter_end_nav_${uiState.chapterKey}") {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .windowInsetsPadding(WindowInsets.navigationBars)
                                        .padding(horizontal = 24.dp, vertical = 28.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    if (hasNextChapter) {
                                        Button(
                                            onClick = viewModel::loadNextChapter,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("reader_end_next_chapter")
                                        ) {
                                            Text(stringResource(R.string.reader_next_chapter))
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Icon(
                                                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                                contentDescription = null
                                            )
                                        }
                                    }
                                    if (hasPrevChapter) {
                                        OutlinedButton(
                                            onClick = viewModel::loadPrevChapter,
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Icon(
                                                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                                                contentDescription = null
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(stringResource(R.string.reader_prev_chapter))
                                        }
                                    }
                                }
                            }
                        }
                    }
                } else {
                    HorizontalPager(
                        state = pagerState,
                        reverseLayout = uiState.readingDirection == ReadingDirection.RTL,
                        beyondViewportPageCount = 2,
                        key = { index -> "${uiState.chapterKey}_${pages[index].id}_${pages[index].pageLocator}" },
                        userScrollEnabled = scale <= 1.02f,
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag("reader_horizontal_pager")
                    ) { pageIndex ->
                        PagedPageItem(
                            page = pages[pageIndex],
                            sourceBaseUrl = uiState.sourceBaseUrl,
                            userAgent = uiState.userAgent,
                            alternateUrlProvider = viewModel::alternateImageUrl,
                            onWorkingUrl = viewModel::rememberWorkingHostFromUrl
                        )
                    }
                }
            }
        }

        // End-of-chapter "Next chapter" button in Paged mode when HUD is hidden
        if (!showHud && uiState.readerMode == ReaderMode.PAGED &&
            uiState.currentPage >= pages.lastIndex && hasNextChapter
        ) {
            FilledTonalButton(
                onClick = viewModel::loadNextChapter,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .windowInsetsPadding(WindowInsets.navigationBars)
                    .padding(bottom = 16.dp)
                    .testTag("reader_paged_end_next_chapter")
            ) {
                Text(stringResource(R.string.reader_next_chapter))
                Spacer(modifier = Modifier.width(4.dp))
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null
                )
            }
        }

        // Subtle always-on minimal page counter pill when HUD is hidden
        if (!showHud) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = Color.Black.copy(alpha = 0.55f),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .windowInsetsPadding(WindowInsets.navigationBars)
                    .padding(12.dp)
            ) {
                Text(
                    text = stringResource(
                        R.string.reader_page_fmt,
                        uiState.currentPage + 1,
                        pages.size
                    ),
                    style = MaterialTheme.typography.labelMedium,
                    color = Color.White,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                )
            }
        }

        // Top HUD Overlay
        AnimatedVisibility(
            visible = showHud,
            enter = fadeIn() + slideInVertically { -it },
            exit = fadeOut() + slideOutVertically { -it },
            modifier = Modifier.align(Alignment.TopCenter)
        ) {
            Surface(
                color = Color(0xE6101218),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .windowInsetsPadding(WindowInsets.statusBars)
                        .padding(horizontal = 8.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = {
                            viewModel.persistCurrentProgressSyncSafe()
                            onBack()
                        },
                        modifier = Modifier.testTag("reader_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.back_cd),
                            tint = Color.White
                        )
                    }

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(horizontal = 8.dp)
                    ) {
                        Text(
                            text = displayTitle,
                            style = MaterialTheme.typography.titleMedium,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = displayChapter,
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFFB4BAC8),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = Color(0xFF232836)
                    ) {
                        Text(
                            text = stringResource(
                                R.string.reader_page_fmt,
                                uiState.currentPage + 1,
                                pages.size
                            ),
                            style = MaterialTheme.typography.labelLarge,
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                }
            }
        }

        // Bottom HUD Overlay
        AnimatedVisibility(
            visible = showHud,
            enter = fadeIn() + slideInVertically { it },
            exit = fadeOut() + slideOutVertically { it },
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            Surface(
                color = Color(0xE6101218),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .windowInsetsPadding(WindowInsets.navigationBars)
                        .padding(horizontal = 16.dp, vertical = 10.dp)
                ) {
                    if (pages.size > 1) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "1",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFFB4BAC8)
                            )
                            Slider(
                                value = uiState.currentPage.toFloat(),
                                onValueChange = { value ->
                                    navigateToPage(value.toInt())
                                },
                                valueRange = 0f..(pages.size - 1).toFloat(),
                                colors = SliderDefaults.colors(
                                    thumbColor = MaterialTheme.colorScheme.primary,
                                    activeTrackColor = MaterialTheme.colorScheme.primary
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(horizontal = 8.dp)
                                    .testTag("reader_page_slider")
                            )
                            Text(
                                text = pages.size.toString(),
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFFB4BAC8)
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        FilledTonalButton(
                            onClick = viewModel::toggleReaderMode,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("reader_mode_toggle")
                        ) {
                            Icon(
                                imageVector = if (uiState.readerMode == ReaderMode.VERTICAL_STRIP) {
                                    Icons.Filled.ViewDay
                                } else {
                                    Icons.Filled.MenuBook
                                },
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (uiState.readerMode == ReaderMode.VERTICAL_STRIP) {
                                    stringResource(R.string.reader_mode_vertical)
                                } else {
                                    stringResource(R.string.reader_mode_paged)
                                },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        FilledTonalButton(
                            onClick = viewModel::toggleReadingDirection,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("reader_direction_toggle")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.SwapHoriz,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (uiState.readingDirection == ReadingDirection.LTR) {
                                    stringResource(R.string.reader_dir_ltr)
                                } else {
                                    stringResource(R.string.reader_dir_rtl)
                                },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    if (uiState.isOnlineChapter) {
                        Spacer(modifier = Modifier.height(6.dp))
                        val task = uiState.chapterDownloadTask
                        val isBusy = task != null &&
                            (task.status == DownloadStatus.QUEUED || task.status == DownloadStatus.DOWNLOADING)
                        OutlinedButton(
                            onClick = {
                                runWithNotificationPermission {
                                    viewModel.downloadCurrentOnlineChapter()
                                }
                            },
                            enabled = !uiState.isChapterDownloaded && !isBusy,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("reader_download_chapter")
                        ) {
                            Icon(
                                imageVector = if (uiState.isChapterDownloaded) {
                                    Icons.Filled.CheckCircle
                                } else {
                                    Icons.Filled.Download
                                },
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = when {
                                    uiState.isChapterDownloaded -> stringResource(R.string.chapter_downloaded)
                                    task?.status == DownloadStatus.DOWNLOADING && task.totalPages > 0 ->
                                        stringResource(
                                            R.string.download_status_downloading,
                                            task.downloadedPages,
                                            task.totalPages
                                        )
                                    task?.status == DownloadStatus.QUEUED ->
                                        stringResource(R.string.download_status_queued)
                                    else -> stringResource(R.string.reader_download_chapter)
                                },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    if (hasPrevChapter || hasNextChapter) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            TextButton(
                                onClick = viewModel::loadPrevChapter,
                                enabled = hasPrevChapter,
                                modifier = Modifier.testTag("reader_prev_chapter")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                                    contentDescription = null
                                )
                                Text(stringResource(R.string.reader_prev_chapter))
                            }
                            TextButton(
                                onClick = viewModel::loadNextChapter,
                                enabled = hasNextChapter,
                                modifier = Modifier.testTag("reader_next_chapter")
                            ) {
                                Text(stringResource(R.string.reader_next_chapter))
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                    contentDescription = null
                                )
                            }
                        }
                    }
                }
            }
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(bottom = 12.dp)
        )
    }
}

private fun buildPageImageRequest(
    context: android.content.Context,
    locator: String,
    sourceBaseUrl: String?,
    userAgent: String?
): ImageRequest {
    val isRemote = locator.startsWith("http://") || locator.startsWith("https://")
    val data: Any = if (isRemote) locator else Uri.parse(locator)
    return ImageRequest.Builder(context)
        .data(data)
        .size(Size.ORIGINAL)
        .memoryCachePolicy(CachePolicy.ENABLED)
        .diskCachePolicy(CachePolicy.ENABLED)
        .crossfade(false)
        .apply {
            if (isRemote && !sourceBaseUrl.isNullOrBlank()) {
                setHeader("Referer", "${sourceBaseUrl.trimEnd('/')}/")
            }
            if (isRemote && !userAgent.isNullOrBlank()) {
                setHeader("User-Agent", userAgent)
            }
        }
        .build()
}

@Composable
private fun VerticalStripPageItem(
    page: ChapterPageEntity,
    sourceBaseUrl: String?,
    userAgent: String?,
    cachedAspectRatio: Float?,
    onAspectRatioMeasured: (Float) -> Unit,
    alternateUrlProvider: (String) -> String?,
    onWorkingUrl: (String) -> Unit
) {
    val context = LocalContext.current
    val ratio = cachedAspectRatio ?: 0.707f
    var activeLocator by remember(page.pageLocator) { mutableStateOf(page.pageLocator) }
    var triedAlternate by remember(page.pageLocator) { mutableStateOf(false) }
    var retryTick by remember(page.pageLocator) { mutableIntStateOf(0) }
    var hasError by remember(page.pageLocator) { mutableStateOf(false) }

    val model = remember(activeLocator, retryTick, sourceBaseUrl, userAgent) {
        buildPageImageRequest(context, activeLocator, sourceBaseUrl, userAgent)
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(ratio)
            .background(Color(0xFF0E1015)),
        contentAlignment = Alignment.Center
    ) {
        if (hasError) {
            PageRetryErrorPlaceholder(
                onRetry = {
                    hasError = false
                    retryTick++
                },
                modifier = Modifier.fillMaxSize()
            )
        } else {
            AsyncImage(
                model = model,
                contentDescription = page.fileName,
                contentScale = ContentScale.FillWidth,
                onSuccess = { success ->
                    if (activeLocator.startsWith("http")) {
                        onWorkingUrl(activeLocator)
                    }
                    val drawable = success.result.drawable
                    if (drawable.intrinsicWidth > 0 && drawable.intrinsicHeight > 0) {
                        val measured = drawable.intrinsicWidth.toFloat() / drawable.intrinsicHeight.toFloat()
                        if (measured in 0.1f..5f) {
                            onAspectRatioMeasured(measured)
                        }
                    }
                },
                onError = {
                    val alt = if (!triedAlternate) alternateUrlProvider(activeLocator) else null
                    if (alt != null) {
                        triedAlternate = true
                        activeLocator = alt
                    } else {
                        hasError = true
                    }
                },
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}

@Composable
private fun PagedPageItem(
    page: ChapterPageEntity,
    sourceBaseUrl: String?,
    userAgent: String?,
    alternateUrlProvider: (String) -> String?,
    onWorkingUrl: (String) -> Unit
) {
    val context = LocalContext.current
    var activeLocator by remember(page.pageLocator) { mutableStateOf(page.pageLocator) }
    var triedAlternate by remember(page.pageLocator) { mutableStateOf(false) }
    var retryTick by remember(page.pageLocator) { mutableIntStateOf(0) }
    var hasError by remember(page.pageLocator) { mutableStateOf(false) }

    val model = remember(activeLocator, retryTick, sourceBaseUrl, userAgent) {
        buildPageImageRequest(context, activeLocator, sourceBaseUrl, userAgent)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF08090C)),
        contentAlignment = Alignment.Center
    ) {
        if (hasError) {
            PageRetryErrorPlaceholder(
                onRetry = {
                    hasError = false
                    retryTick++
                },
                modifier = Modifier.fillMaxSize()
            )
        } else {
            AsyncImage(
                model = model,
                contentDescription = page.fileName,
                contentScale = ContentScale.Fit,
                onSuccess = {
                    if (activeLocator.startsWith("http")) {
                        onWorkingUrl(activeLocator)
                    }
                },
                onError = {
                    val alt = if (!triedAlternate) alternateUrlProvider(activeLocator) else null
                    if (alt != null) {
                        triedAlternate = true
                        activeLocator = alt
                    } else {
                        hasError = true
                    }
                },
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}

@Composable
private fun PageRetryErrorPlaceholder(
    onRetry: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clickable(onClick = onRetry)
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = Icons.Filled.BrokenImage,
            contentDescription = null,
            tint = Color(0xFFB4BAC8),
            modifier = Modifier.size(40.dp)
        )
        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = stringResource(R.string.reader_page_load_error),
            style = MaterialTheme.typography.bodyMedium,
            color = Color(0xFFE0E3EB),
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(10.dp))
        FilledTonalButton(onClick = onRetry) {
            Icon(
                imageVector = Icons.Filled.Refresh,
                contentDescription = null,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(stringResource(R.string.btn_retry))
        }
    }
}
