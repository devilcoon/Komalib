package com.example.ui.sources

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.BookmarkAdded
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.DownloadForOffline
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.outlined.MenuBook
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.R
import com.example.data.local.DownloadTaskEntity
import com.example.data.local.OnlineChapterProgressEntity
import com.example.data.model.DownloadStatus
import com.example.data.sources.SourceChapter
import com.example.ui.components.PixelLoadingBar
import com.example.ui.components.RetroBox
import com.example.ui.components.RetroButton
import com.example.ui.components.RetroOutlinedButton
import com.example.ui.components.RetroTopBar
import com.example.ui.components.SegmentedPixelProgressBar
import com.example.ui.theme.LocalRetroPalette

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OnlineTitleScreen(
    viewModel: OnlineTitleViewModel,
    onBack: () -> Unit,
    onOpenLocalTitle: (Long) -> Unit,
    onOpenLocalChapter: (Long) -> Unit,
    onOpenOnlineChapter: (String, String, String) -> Unit,
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current
    val palette = LocalRetroPalette.current

    var showDownloadsSheet by remember { mutableStateOf(false) }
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

    val activeDownloadCount = uiState.allTasks.count {
        it.status == DownloadStatus.QUEUED || it.status == DownloadStatus.DOWNLOADING
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = palette.background,
        snackbarHost = {
            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier.windowInsetsPadding(WindowInsets.navigationBars)
            )
        },
        topBar = {
            RetroTopBar(
                title = uiState.details?.title ?: uiState.sourceName,
                onBack = onBack,
                backLabel = stringResource(R.string.screen_back_label),
                backTestTag = "online_title_back",
                actions = {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Box(
                            modifier = Modifier
                                .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                                .border(2.dp, palette.border)
                                .background(palette.surface)
                                .clickable { viewModel.openInWebView() }
                                .testTag("online_title_webview"),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Language,
                                contentDescription = stringResource(R.string.open_source_webview),
                                tint = palette.textPrimary
                            )
                        }
                        Box(
                            modifier = Modifier
                                .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                                .border(2.dp, palette.border)
                                .background(palette.surface)
                                .clickable { showDownloadsSheet = true }
                                .padding(horizontal = 6.dp)
                                .testTag("online_title_downloads"),
                            contentAlignment = Alignment.Center
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Filled.Download,
                                    contentDescription = stringResource(R.string.downloads_title),
                                    tint = palette.textPrimary,
                                    modifier = Modifier.size(18.dp)
                                )
                                if (activeDownloadCount > 0) {
                                    Spacer(modifier = Modifier.width(3.dp))
                                    Text(
                                        text = activeDownloadCount.toString(),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = palette.accent
                                    )
                                }
                            }
                        }
                    }
                }
            )
        }
    ) { innerPadding ->
        when {
            uiState.isLoading -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                    contentAlignment = Alignment.Center
                ) {
                    PixelLoadingBar()
                }
            }

            uiState.errorMessage != null && uiState.details == null -> {
                SourceErrorView(
                    message = uiState.errorMessage.orEmpty(),
                    onRetry = viewModel::load,
                    onOpenWebView = uiState.errorWebViewUrl?.let { { viewModel.openInWebView() } },
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                )
            }

            uiState.details != null -> {
                val details = uiState.details!!
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .windowInsetsPadding(WindowInsets.navigationBars),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    item {
                        RetroBox(
                            modifier = Modifier.fillMaxWidth(),
                            backgroundColor = palette.surface,
                            borderColor = palette.border,
                            shadowColor = palette.hardShadow
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                horizontalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .width(114.dp)
                                        .aspectRatio(0.72f)
                                        .border(2.dp, palette.border)
                                        .background(palette.background),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (!details.coverUrl.isNullOrBlank()) {
                                        AsyncImage(
                                            model = ImageRequest.Builder(context)
                                                .data(details.coverUrl)
                                                .crossfade(false)
                                                .build(),
                                            contentDescription = details.title,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    } else {
                                        Icon(
                                            imageVector = Icons.Outlined.MenuBook,
                                            contentDescription = null,
                                            tint = palette.textSecondary,
                                            modifier = Modifier.size(34.dp)
                                        )
                                    }
                                }

                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = details.title,
                                        style = MaterialTheme.typography.headlineSmall,
                                        color = palette.textPrimary,
                                        maxLines = 3,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = uiState.sourceName,
                                        style = MaterialTheme.typography.labelLarge,
                                        color = palette.accent
                                    )
                                    Text(
                                        text = stringResource(R.string.detail_stats_fmt, uiState.chapters.size, uiState.progressByChapterUrl.values.count { it.isRead }),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = palette.textSecondary
                                    )
                                }
                            }
                        }
                    }

                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            val localId = uiState.localTitleId
                            if (uiState.isInLibrary && localId != null) {
                                RetroOutlinedButton(
                                    onClick = { onOpenLocalTitle(localId) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("in_library_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.BookmarkAdded,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = stringResource(R.string.in_library),
                                        style = MaterialTheme.typography.labelSmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            } else {
                                RetroButton(
                                    onClick = viewModel::addToLibrary,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("add_to_library_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.BookmarkAdd,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = stringResource(R.string.add_to_library),
                                        style = MaterialTheme.typography.labelSmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }

                            RetroOutlinedButton(
                                onClick = {
                                    runWithNotificationPermission {
                                        viewModel.downloadAllChapters()
                                    }
                                },
                                enabled = uiState.chapters.isNotEmpty(),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("download_all_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.DownloadForOffline,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = stringResource(R.string.download_all),
                                    style = MaterialTheme.typography.labelSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    if (details.genres.isNotEmpty()) {
                        item {
                            FlowRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                details.genres.forEach { genre ->
                                    Box(
                                        modifier = Modifier
                                            .border(1.5.dp, palette.border.copy(alpha = 0.7f))
                                            .background(palette.surface)
                                            .padding(horizontal = 8.dp, vertical = 4.dp)
                                    ) {
                                        Text(
                                            text = genre,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = palette.textPrimary
                                        )
                                    }
                                }
                            }
                        }
                    }

                    item {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.5.dp, palette.border.copy(alpha = 0.5f))
                                .background(palette.surface)
                                .padding(12.dp)
                        ) {
                            Text(
                                text = details.description.ifBlank { stringResource(R.string.no_description) },
                                style = MaterialTheme.typography.bodyMedium,
                                color = palette.textPrimary
                            )
                        }
                    }

                    item {
                        Text(
                            text = "${stringResource(R.string.chapters_header)} (${uiState.chapters.size})",
                            style = MaterialTheme.typography.titleLarge,
                            color = palette.accent
                        )
                    }

                    if (uiState.chapters.isEmpty()) {
                        item {
                            Text(
                                text = stringResource(R.string.error_chapter_not_found),
                                style = MaterialTheme.typography.bodyMedium,
                                color = palette.textSecondary
                            )
                        }
                    } else {
                        items(
                            items = uiState.chapters,
                            key = { it.url }
                        ) { chapter ->
                            val isDownloaded = chapter.url in uiState.downloadedChapterUrls
                            val task = uiState.tasksByChapterUrl[chapter.url]
                            val progress = uiState.progressByChapterUrl[chapter.url]
                            val isOpening = uiState.openingChapterUrl == chapter.url
                            OnlineChapterRow(
                                chapter = chapter,
                                isDownloaded = isDownloaded,
                                progress = progress,
                                isOpening = isOpening,
                                task = task,
                                onRead = {
                                    viewModel.openChapter(
                                        chapter = chapter,
                                        onOpenLocalChapter = onOpenLocalChapter,
                                        onOpenOnlineChapter = onOpenOnlineChapter
                                    )
                                },
                                onDownload = {
                                    runWithNotificationPermission {
                                        viewModel.downloadChapter(chapter)
                                    }
                                },
                                onPause = { task?.let { viewModel.pauseDownload(it.id) } },
                                onResume = { task?.let { viewModel.resumeDownload(it.id) } },
                                onCancel = { task?.let { viewModel.cancelDownload(it.id) } }
                            )
                        }
                    }
                }
            }
        }
    }

    if (showDownloadsSheet) {
        DownloadsBottomSheet(
            tasks = uiState.allTasks,
            onPause = viewModel::pauseDownload,
            onResume = viewModel::resumeDownload,
            onCancel = viewModel::cancelDownload,
            onClearCompleted = viewModel::clearFinishedDownloads,
            onDismiss = { showDownloadsSheet = false }
        )
    }

    uiState.chapterReadError?.let { err ->
        AlertDialog(
            onDismissRequest = viewModel::dismissChapterReadError,
            containerColor = palette.surface,
            titleContentColor = palette.textPrimary,
            textContentColor = palette.textPrimary,
            title = {
                Text(
                    text = err.chapter.name,
                    style = MaterialTheme.typography.headlineSmall,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            },
            text = { Text(err.message, style = MaterialTheme.typography.bodyMedium) },
            confirmButton = {
                RetroButton(
                    onClick = {
                        viewModel.dismissChapterReadError()
                        viewModel.openChapter(
                            chapter = err.chapter,
                            onOpenLocalChapter = onOpenLocalChapter,
                            onOpenOnlineChapter = onOpenOnlineChapter
                        )
                    }
                ) {
                    Text(
                        text = stringResource(R.string.btn_retry),
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (err.webViewUrl != null) {
                        RetroOutlinedButton(
                            onClick = {
                                viewModel.openChapterErrorInWebView(
                                    onOpenLocalChapter = onOpenLocalChapter,
                                    onOpenOnlineChapter = onOpenOnlineChapter
                                )
                            }
                        ) {
                            Text(
                                text = stringResource(R.string.open_source_webview),
                                style = MaterialTheme.typography.labelSmall
                            )
                        }
                    }
                    RetroOutlinedButton(onClick = viewModel::dismissChapterReadError) {
                        Text(
                            text = stringResource(R.string.btn_cancel),
                            style = MaterialTheme.typography.labelSmall
                        )
                    }
                }
            }
        )
    }
}

@Composable
private fun OnlineChapterRow(
    chapter: SourceChapter,
    isDownloaded: Boolean,
    progress: OnlineChapterProgressEntity?,
    isOpening: Boolean,
    task: DownloadTaskEntity?,
    onRead: () -> Unit,
    onDownload: () -> Unit,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onCancel: () -> Unit
) {
    val isRead = progress?.isRead == true
    val palette = LocalRetroPalette.current

    RetroBox(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("online_chapter_row"),
        backgroundColor = palette.surface,
        borderColor = if (isRead) palette.border.copy(alpha = 0.55f) else palette.border,
        shadowColor = palette.hardShadow
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(enabled = !isOpening, onClick = onRead)
                .padding(horizontal = 12.dp, vertical = 10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (isRead) "★" else "►",
                    style = MaterialTheme.typography.labelLarge,
                    color = if (isRead) palette.accent else palette.textPrimary,
                    modifier = Modifier.width(22.dp)
                )

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = chapter.name,
                        style = MaterialTheme.typography.titleMedium,
                        color = if (isRead) palette.textSecondary else palette.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val progressHint = when {
                        isRead -> stringResource(R.string.chapter_read_badge)
                        progress != null && progress.lastReadPage > 0 && progress.pageCount > 0 ->
                            stringResource(
                                R.string.chapter_progress_fmt,
                                progress.lastReadPage + 1,
                                progress.pageCount
                            )
                        else -> null
                    }
                    val statusText = when {
                        task != null && task.status == DownloadStatus.DOWNLOADING -> if (task.totalPages > 0) {
                            stringResource(R.string.download_status_downloading, task.downloadedPages, task.totalPages)
                        } else {
                            stringResource(R.string.download_status_queued)
                        }
                        task != null && task.status == DownloadStatus.QUEUED -> stringResource(R.string.download_status_queued)
                        task != null && task.status == DownloadStatus.PAUSED -> stringResource(
                            R.string.download_status_paused,
                            task.downloadedPages,
                            task.totalPages
                        )
                        task != null && task.status == DownloadStatus.FAILED -> task.errorMessage ?: stringResource(R.string.download_status_failed)
                        isDownloaded && progressHint != null -> "${stringResource(R.string.chapter_downloaded)} • $progressHint"
                        isDownloaded -> stringResource(R.string.chapter_downloaded)
                        progressHint != null -> "${stringResource(R.string.read_chapter)} • $progressHint"
                        else -> stringResource(R.string.read_chapter)
                    }
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = statusText,
                        style = MaterialTheme.typography.bodySmall,
                        color = when {
                            task?.status == DownloadStatus.FAILED -> palette.error
                            isDownloaded -> palette.success
                            isRead -> palette.textSecondary
                            else -> palette.accent
                        },
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                when {
                    isOpening -> {
                        Text(
                            text = "...",
                            style = MaterialTheme.typography.labelLarge,
                            color = palette.accent,
                            modifier = Modifier.padding(horizontal = 8.dp)
                        )
                    }
                    isDownloaded -> {
                        Icon(
                            imageVector = Icons.Filled.CheckCircle,
                            contentDescription = stringResource(R.string.chapter_downloaded),
                            tint = palette.success
                        )
                    }
                    task != null && (task.status == DownloadStatus.QUEUED || task.status == DownloadStatus.DOWNLOADING) -> {
                        IconButton(onClick = onPause) {
                            Icon(
                                imageVector = Icons.Filled.Pause,
                                contentDescription = stringResource(R.string.download_pause_cd),
                                tint = palette.textPrimary
                            )
                        }
                        IconButton(onClick = onCancel) {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = stringResource(R.string.download_cancel_cd),
                                tint = palette.error
                            )
                        }
                    }
                    task != null && task.status == DownloadStatus.PAUSED -> {
                        IconButton(onClick = onResume) {
                            Icon(
                                imageVector = Icons.Filled.PlayArrow,
                                contentDescription = stringResource(R.string.download_resume_cd),
                                tint = palette.accent
                            )
                        }
                        IconButton(onClick = onCancel) {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = stringResource(R.string.download_cancel_cd),
                                tint = palette.error
                            )
                        }
                    }
                    task != null && task.status == DownloadStatus.FAILED -> {
                        IconButton(onClick = onResume) {
                            Icon(
                                imageVector = Icons.Filled.Refresh,
                                contentDescription = stringResource(R.string.download_retry_cd),
                                tint = palette.accent
                            )
                        }
                        IconButton(onClick = onCancel) {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = stringResource(R.string.download_cancel_cd),
                                tint = palette.error
                            )
                        }
                    }
                    else -> {
                        RetroOutlinedButton(
                            onClick = onDownload,
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                            modifier = Modifier.testTag("download_chapter_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Download,
                                contentDescription = null,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = stringResource(R.string.download_chapter),
                                style = MaterialTheme.typography.labelSmall
                            )
                        }
                    }
                }
            }

            if (!isDownloaded && task != null &&
                (task.status == DownloadStatus.DOWNLOADING || task.status == DownloadStatus.PAUSED)
            ) {
                Spacer(modifier = Modifier.height(6.dp))
                val fraction = if (task.totalPages > 0) {
                    (task.downloadedPages.toFloat() / task.totalPages.toFloat()).coerceIn(0f, 1f)
                } else 0.1f
                SegmentedPixelProgressBar(
                    progress = fraction,
                    segments = 10,
                    fillColor = palette.accent,
                    segmentHeight = 6.dp,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}
