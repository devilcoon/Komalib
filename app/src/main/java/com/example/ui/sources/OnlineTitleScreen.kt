package com.example.ui.sources

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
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
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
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

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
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
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = uiState.details?.title ?: uiState.sourceName,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("online_title_back")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.back_cd)
                        )
                    }
                },
                actions = {
                    IconButton(
                        onClick = viewModel::openInWebView,
                        modifier = Modifier.testTag("online_title_webview")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Language,
                            contentDescription = stringResource(R.string.open_source_webview)
                        )
                    }
                    IconButton(
                        onClick = { showDownloadsSheet = true },
                        modifier = Modifier.testTag("online_title_downloads")
                    ) {
                        BadgedBox(
                            badge = {
                                if (activeDownloadCount > 0) {
                                    Badge { Text(activeDownloadCount.toString()) }
                                }
                            }
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Download,
                                contentDescription = stringResource(R.string.downloads_title)
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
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
                    CircularProgressIndicator()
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
                        .padding(innerPadding),
                    contentPadding = PaddingValues(bottom = 32.dp)
                ) {
                    // Header: cover + title + source
                    item {
                        Box(modifier = Modifier.fillMaxWidth()) {
                            if (!details.coverUrl.isNullOrBlank()) {
                                AsyncImage(
                                    model = ImageRequest.Builder(context)
                                        .data(details.coverUrl)
                                        .build(),
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .matchParentSize()
                                        .alpha(0.14f)
                                )
                                Box(
                                    modifier = Modifier
                                        .matchParentSize()
                                        .background(
                                            Brush.verticalGradient(
                                                listOf(
                                                    Color.Transparent,
                                                    MaterialTheme.colorScheme.background
                                                )
                                            )
                                        )
                                )
                            }

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                horizontalArrangement = Arrangement.spacedBy(16.dp)
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                    modifier = Modifier
                                        .width(120.dp)
                                        .aspectRatio(0.72f)
                                ) {
                                    if (!details.coverUrl.isNullOrBlank()) {
                                        AsyncImage(
                                            model = ImageRequest.Builder(context)
                                                .data(details.coverUrl)
                                                .crossfade(true)
                                                .build(),
                                            contentDescription = details.title,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    } else {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = Icons.Outlined.MenuBook,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(36.dp)
                                            )
                                        }
                                    }
                                }

                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = details.title,
                                        style = MaterialTheme.typography.headlineSmall,
                                        maxLines = 3,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = uiState.sourceName,
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    Text(
                                        text = "${uiState.chapters.size} ${stringResource(R.string.chapters_header).lowercase()}",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }

                    // Action Buttons: В библиотеку + Скачать все
                    item {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            val localId = uiState.localTitleId
                            if (uiState.isInLibrary && localId != null) {
                                FilledTonalButton(
                                    onClick = { onOpenLocalTitle(localId) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("in_library_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.BookmarkAdded,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = stringResource(R.string.in_library),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            } else {
                                Button(
                                    onClick = viewModel::addToLibrary,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("add_to_library_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.BookmarkAdd,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = stringResource(R.string.add_to_library),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }

                            OutlinedButton(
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
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = stringResource(R.string.download_all),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    // Genres
                    if (details.genres.isNotEmpty()) {
                        item {
                            FlowRow(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                details.genres.forEach { genre ->
                                    AssistChip(
                                        onClick = {},
                                        label = {
                                            Text(
                                                text = genre,
                                                style = MaterialTheme.typography.labelMedium
                                            )
                                        }
                                    )
                                }
                            }
                        }
                    }

                    // Description
                    item {
                        Text(
                            text = details.description.ifBlank { stringResource(R.string.no_description) },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onBackground,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 8.dp)
                        )
                    }

                    // Chapters Header
                    item {
                        Text(
                            text = "${stringResource(R.string.chapters_header)} (${uiState.chapters.size})",
                            style = MaterialTheme.typography.titleLarge,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                        )
                    }

                    if (uiState.chapters.isEmpty()) {
                        item {
                            Text(
                                text = stringResource(R.string.error_chapter_not_found),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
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
            title = { Text(err.chapter.name, maxLines = 2, overflow = TextOverflow.Ellipsis) },
            text = { Text(err.message) },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.dismissChapterReadError()
                        viewModel.openChapter(
                            chapter = err.chapter,
                            onOpenLocalChapter = onOpenLocalChapter,
                            onOpenOnlineChapter = onOpenOnlineChapter
                        )
                    }
                ) {
                    Text(stringResource(R.string.btn_retry))
                }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (err.webViewUrl != null) {
                        TextButton(
                            onClick = {
                                viewModel.openChapterErrorInWebView(
                                    onOpenLocalChapter = onOpenLocalChapter,
                                    onOpenOnlineChapter = onOpenOnlineChapter
                                )
                            }
                        ) {
                            Text(stringResource(R.string.open_source_webview))
                        }
                    }
                    TextButton(onClick = viewModel::dismissChapterReadError) {
                        Text(stringResource(R.string.btn_cancel))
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
    Surface(
        onClick = onRead,
        enabled = !isOpening,
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp)
            .testTag("online_chapter_row")
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = chapter.name,
                        style = MaterialTheme.typography.titleMedium,
                        color = if (isRead) {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        },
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
                            task?.status == DownloadStatus.FAILED -> MaterialTheme.colorScheme.error
                            isDownloaded -> MaterialTheme.colorScheme.tertiary
                            isRead -> MaterialTheme.colorScheme.onSurfaceVariant
                            else -> MaterialTheme.colorScheme.primary
                        },
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                when {
                    isOpening -> {
                        CircularProgressIndicator(
                            modifier = Modifier
                                .padding(end = 6.dp)
                                .size(22.dp),
                            strokeWidth = 2.5.dp
                        )
                    }
                    isDownloaded -> {
                        Icon(
                            imageVector = Icons.Filled.CheckCircle,
                            contentDescription = stringResource(R.string.chapter_downloaded),
                            tint = MaterialTheme.colorScheme.tertiary
                        )
                    }
                    task != null && (task.status == DownloadStatus.QUEUED || task.status == DownloadStatus.DOWNLOADING) -> {
                        IconButton(onClick = onPause) {
                            Icon(
                                imageVector = Icons.Filled.Pause,
                                contentDescription = stringResource(R.string.download_pause_cd)
                            )
                        }
                        IconButton(onClick = onCancel) {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = stringResource(R.string.download_cancel_cd)
                            )
                        }
                    }
                    task != null && task.status == DownloadStatus.PAUSED -> {
                        IconButton(onClick = onResume) {
                            Icon(
                                imageVector = Icons.Filled.PlayArrow,
                                contentDescription = stringResource(R.string.download_resume_cd),
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                        IconButton(onClick = onCancel) {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = stringResource(R.string.download_cancel_cd)
                            )
                        }
                    }
                    task != null && task.status == DownloadStatus.FAILED -> {
                        IconButton(onClick = onResume) {
                            Icon(
                                imageVector = Icons.Filled.Refresh,
                                contentDescription = stringResource(R.string.download_retry_cd),
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                        IconButton(onClick = onCancel) {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = stringResource(R.string.download_cancel_cd)
                            )
                        }
                    }
                    else -> {
                        OutlinedButton(
                            onClick = onDownload,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            modifier = Modifier.testTag("download_chapter_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Download,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(stringResource(R.string.download_chapter))
                        }
                    }
                }
            }

            if (!isDownloaded && task != null &&
                (task.status == DownloadStatus.DOWNLOADING || task.status == DownloadStatus.PAUSED)
            ) {
                if (task.totalPages > 0) {
                    LinearProgressIndicator(
                        progress = {
                            (task.downloadedPages.toFloat() / task.totalPages.toFloat()).coerceIn(0f, 1f)
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(2.5.dp)
                    )
                } else {
                    LinearProgressIndicator(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(2.5.dp)
                    )
                }
            }
        }
    }
}
