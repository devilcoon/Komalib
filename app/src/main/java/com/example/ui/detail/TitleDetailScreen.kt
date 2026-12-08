package com.example.ui.detail

import android.Manifest
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.defaultMinSize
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.DownloadForOffline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Cloud
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.MenuBook
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
import com.example.data.local.ChapterEntity
import com.example.data.local.DownloadTaskEntity
import com.example.data.local.MangaTitleEntity
import com.example.data.model.DownloadStatus
import com.example.data.model.ReadingStatus
import com.example.data.palette.CoverPaletteManager
import com.example.ui.components.BlurredCoverBackdrop
import com.example.ui.components.accentColor
import com.example.ui.components.displayLabel

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun TitleDetailScreen(
    viewModel: TitleDetailViewModel,
    onBack: () -> Unit,
    onOpenChapter: (Long) -> Unit,
    onOpenOnlineChapter: (String, String, String) -> Unit = { _, _, _ -> },
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current

    var showEditDialog by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var showStatusMenu by remember { mutableStateOf(false) }
    var showAddChapterDialog by remember { mutableStateOf(false) }

    val archiveLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            viewModel.importArchiveAsChapter(uri)
        }
    }

    val folderLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri: Uri? ->
        if (uri != null) {
            viewModel.importFolderAsChapter(uri)
        }
    }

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

    val title = uiState.title
    val themeBg = MaterialTheme.colorScheme.background
    val themePrimary = MaterialTheme.colorScheme.primary
    val themeOutline = MaterialTheme.colorScheme.outlineVariant
    val themeSurface = MaterialTheme.colorScheme.surface
    val resolvedDynamic = remember(
        uiState.coverColors,
        uiState.dynamicCoverColorsEnabled,
        themeBg,
        themePrimary,
        themeOutline,
        themeSurface
    ) {
        CoverPaletteManager.resolveForTheme(
            coverColors = if (uiState.dynamicCoverColorsEnabled) uiState.coverColors else null,
            screenBackground = themeBg,
            fallbackPrimary = themePrimary,
            fallbackOutline = themeOutline,
            fallbackReaderHud = themeSurface
        )
    }

    val accentColor by animateColorAsState(
        targetValue = resolvedDynamic.accent,
        animationSpec = tween(durationMillis = 400),
        label = "detailAccent"
    )
    val onAccentColor by animateColorAsState(
        targetValue = resolvedDynamic.onAccent,
        animationSpec = tween(durationMillis = 400),
        label = "detailOnAccent"
    )

    val showBlurBackdrop = uiState.blurredCoverBackgroundEnabled && !title?.coverUri.isNullOrBlank()

    Box(modifier = modifier.fillMaxSize()) {
        BlurredCoverBackdrop(
            coverUri = title?.coverUri,
            blurredBitmap = uiState.blurredCoverBitmap,
            enabled = showBlurBackdrop
        )

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = if (showBlurBackdrop) Color.Transparent else MaterialTheme.colorScheme.background,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            topBar = {
                TopAppBar(
                    title = {
                        Text(
                            text = title?.title ?: "",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = if (showBlurBackdrop) Color.Transparent else MaterialTheme.colorScheme.surface
                    ),
                    navigationIcon = {
                        IconButton(
                            onClick = onBack,
                            modifier = Modifier.testTag("detail_back_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = stringResource(R.string.back_cd)
                            )
                        }
                    },
                    actions = {
                        if (title != null) {
                            IconButton(
                                onClick = { showEditDialog = true },
                                modifier = Modifier.testTag("edit_title_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Edit,
                                    contentDescription = stringResource(R.string.edit_title_cd)
                                )
                            }
                            IconButton(
                                onClick = { showDeleteConfirm = true },
                                modifier = Modifier.testTag("delete_title_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Delete,
                                    contentDescription = stringResource(R.string.delete_title_cd),
                                    tint = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                    }
                )
            }
        ) { innerPadding ->
            if (uiState.isLoading) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(color = accentColor)
                }
                return@Scaffold
            }

            if (title == null) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                    contentAlignment = Alignment.Center
                ) {
                    Text(stringResource(R.string.empty_filter_title))
                }
                return@Scaffold
            }

            val genresList = remember(title.genres) {
                title.genres.split(',')
                    .map { it.trim() }
                    .filter { it.isNotEmpty() }
            }
            val readCount = uiState.chapters.count { it.isRead }
            val continueChapterId = uiState.continueChapter?.id
            val hasDynamicAccent = uiState.dynamicCoverColorsEnabled && uiState.coverColors != null

            val openChapterResolved: (ChapterEntity) -> Unit = { ch ->
                val sId = title.sourceId
                val tUrl = title.sourceUrl
                val cUrl = ch.sourceChapterUrl
                if (!ch.downloaded && !sId.isNullOrBlank() && !tUrl.isNullOrBlank() && !cUrl.isNullOrBlank()) {
                    onOpenOnlineChapter(sId, tUrl, cUrl)
                } else {
                    onOpenChapter(ch.id)
                }
            }

            val listContent: @Composable () -> Unit = {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    item {
                        AnimatedVisibility(
                            visible = uiState.isImportingChapter ||
                                (uiState.isBackgroundRefreshing && uiState.chapters.isEmpty())
                        ) {
                            LinearProgressIndicator(
                                color = accentColor,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }

                // Cover + metadata header
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        Card(
                            shape = MaterialTheme.shapes.medium,
                            border = if (hasDynamicAccent) BorderStroke(1.5.dp, accentColor.copy(alpha = 0.65f)) else null,
                            modifier = Modifier
                                .width(126.dp)
                                .aspectRatio(0.70f)
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                                contentAlignment = Alignment.Center
                            ) {
                                if (!title.coverUri.isNullOrBlank()) {
                                    AsyncImage(
                                        model = ImageRequest.Builder(context)
                                            .data(Uri.parse(title.coverUri))
                                            .crossfade(true)
                                            .build(),
                                        contentDescription = title.title,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Outlined.MenuBook,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(38.dp)
                                    )
                                }
                            }
                        }

                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = title.title,
                                style = MaterialTheme.typography.headlineSmall,
                                color = MaterialTheme.colorScheme.onBackground,
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis
                            )

                            Box {
                                val statusBadgeColor = if (hasDynamicAccent) accentColor else title.status.accentColor()
                                AssistChip(
                                    onClick = { showStatusMenu = true },
                                    label = { Text(title.status.displayLabel()) },
                                    leadingIcon = {
                                        Box(
                                            modifier = Modifier
                                                .size(9.dp)
                                                .clip(RoundedCornerShape(50))
                                                .background(statusBadgeColor)
                                        )
                                    },
                                    border = BorderStroke(1.dp, statusBadgeColor.copy(alpha = 0.6f)),
                                    colors = AssistChipDefaults.assistChipColors(
                                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.85f)
                                    ),
                                    modifier = Modifier.testTag("detail_status_chip")
                                )

                                DropdownMenu(
                                    expanded = showStatusMenu,
                                    onDismissRequest = { showStatusMenu = false }
                                ) {
                                    ReadingStatus.entries.forEach { s ->
                                        DropdownMenuItem(
                                            text = { Text(s.displayLabel()) },
                                            onClick = {
                                                viewModel.updateStatus(s)
                                                showStatusMenu = false
                                            }
                                        )
                                    }
                                }
                            }

                            Text(
                                text = "Глав: ${uiState.chapters.size} • Прочитано: $readCount",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )

                            if (uiState.chapters.isNotEmpty()) {
                                val overallProgress = (readCount.toFloat() / uiState.chapters.size.toFloat())
                                    .coerceIn(0f, 1f)
                                LinearProgressIndicator(
                                    progress = { overallProgress },
                                    color = accentColor,
                                    trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(6.dp)
                                        .clip(RoundedCornerShape(3.dp))
                                )
                            }
                        }
                    }
                }

                // Continue Reading primary button
                item {
                    val continueChapter = uiState.continueChapter
                    if (continueChapter != null) {
                        val hasProgress = continueChapter.lastReadPage > 0 || title.lastReadChapterId != null
                        val prefix = if (hasProgress) {
                            stringResource(R.string.continue_reading)
                        } else {
                            stringResource(R.string.start_reading)
                        }
                        Button(
                            onClick = { openChapterResolved(continueChapter) },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = accentColor,
                                contentColor = onAccentColor
                            ),
                            shape = MaterialTheme.shapes.medium,
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 50.dp)
                                .testTag("continue_reading_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.PlayArrow,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "$prefix • ${continueChapter.name}",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                // Genres
                if (genresList.isNotEmpty()) {
                    item {
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            genresList.forEach { genre ->
                                AssistChip(
                                    onClick = {},
                                    label = { Text(genre) },
                                    colors = AssistChipDefaults.assistChipColors(
                                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.85f)
                                    )
                                )
                            }
                        }
                    }
                }

                // Description
                item {
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.9f)
                        ),
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = title.description.ifBlank { stringResource(R.string.no_description) },
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (title.description.isBlank()) {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            },
                            modifier = Modifier.padding(14.dp)
                        )
                    }
                }

                // Chapters Header + Add Chapter (local) / Refresh + Batch Downloads (online)
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${stringResource(R.string.chapters_header)} (${uiState.chapters.size})",
                                style = MaterialTheme.typography.titleLarge,
                                color = accentColor,
                                modifier = Modifier.weight(1f)
                            )
                            if (uiState.isOnlineTitle) {
                                OutlinedButton(
                                    onClick = { viewModel.refreshOnlineChapters(userInitiated = true) },
                                    enabled = !uiState.isRefreshingChapters,
                                    border = BorderStroke(1.dp, accentColor.copy(alpha = 0.65f)),
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = accentColor),
                                    modifier = Modifier.testTag("refresh_chapters_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Refresh,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(stringResource(R.string.refresh_chapters))
                                }
                            } else {
                                OutlinedButton(
                                    onClick = { showAddChapterDialog = true },
                                    border = BorderStroke(1.dp, accentColor.copy(alpha = 0.65f)),
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = accentColor),
                                    modifier = Modifier.testTag("add_chapter_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Add,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(stringResource(R.string.add_chapter))
                                }
                            }
                        }

                        if (uiState.isOnlineTitle && uiState.chapters.isNotEmpty()) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = {
                                        runWithNotificationPermission {
                                            viewModel.downloadAllChapters()
                                        }
                                    },
                                    border = BorderStroke(1.dp, accentColor.copy(alpha = 0.65f)),
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = accentColor),
                                    modifier = Modifier
                                        .weight(1f)
                                        .defaultMinSize(minHeight = 48.dp)
                                        .testTag("detail_download_all_button")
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

                                OutlinedButton(
                                    onClick = {
                                        runWithNotificationPermission {
                                            viewModel.downloadUnreadChapters()
                                        }
                                    },
                                    border = BorderStroke(1.dp, accentColor.copy(alpha = 0.65f)),
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = accentColor),
                                    modifier = Modifier
                                        .weight(1f)
                                        .defaultMinSize(minHeight = 48.dp)
                                        .testTag("detail_download_unread_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Download,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = stringResource(R.string.download_unread),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }

                if (uiState.chapters.isEmpty()) {
                    item {
                        Text(
                            text = stringResource(
                                if (uiState.isOnlineTitle) {
                                    R.string.no_online_chapters_yet
                                } else {
                                    R.string.no_chapters_yet
                                }
                            ),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    items(
                        items = uiState.chapters,
                        key = { it.id }
                    ) { chapter ->
                        val isCurrent = chapter.id == continueChapterId && !chapter.isRead
                        val task = chapter.sourceChapterUrl?.let { uiState.tasksByChapterUrl[it] }
                        ChapterRow(
                            chapter = chapter,
                            isOnlineTitle = uiState.isOnlineTitle,
                            isCurrent = isCurrent,
                            task = task,
                            accentColor = accentColor,
                            onOpen = { openChapterResolved(chapter) },
                            onToggleRead = { viewModel.toggleChapterRead(chapter) },
                            onDelete = { viewModel.deleteChapter(chapter) },
                            onDownload = {
                                runWithNotificationPermission {
                                    viewModel.downloadChapter(chapter)
                                }
                            },
                            onDeleteDownload = { viewModel.deleteChapterDownload(chapter) },
                            onPauseDownload = { task?.let { viewModel.pauseDownload(it.id) } },
                            onResumeDownload = { task?.let { viewModel.resumeDownload(it.id) } },
                            onCancelDownload = { task?.let { viewModel.cancelDownload(it.id) } }
                        )
                    }
                }
            }
            }

            if (uiState.isOnlineTitle) {
                PullToRefreshBox(
                    isRefreshing = uiState.isRefreshingChapters,
                    onRefresh = { viewModel.refreshOnlineChapters(userInitiated = true) },
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    listContent()
                }
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    listContent()
                }
            }
        }
    }

    if (showAddChapterDialog) {
        AlertDialog(
            onDismissRequest = { showAddChapterDialog = false },
            title = { Text(stringResource(R.string.add_chapter)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(
                        onClick = {
                            showAddChapterDialog = false
                            archiveLauncher.launch(
                                arrayOf(
                                    "application/zip",
                                    "application/x-cbz",
                                    "application/vnd.comicbook+zip",
                                    "application/octet-stream",
                                    "*/*"
                                )
                            )
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Filled.Archive, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(stringResource(R.string.import_cbz_zip))
                    }
                    OutlinedButton(
                        onClick = {
                            showAddChapterDialog = false
                            folderLauncher.launch(null)
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Filled.CreateNewFolder, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(stringResource(R.string.import_folder))
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showAddChapterDialog = false }) {
                    Text(stringResource(R.string.btn_cancel))
                }
            }
        )
    }

    if (showEditDialog && title != null) {
        EditTitleDialog(
            title = title,
            onDismiss = { showEditDialog = false },
            onSave = { name, desc, genres, status ->
                viewModel.updateMetadata(name, desc, genres, status)
                showEditDialog = false
            }
        )
    }

    if (showDeleteConfirm && title != null) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text(stringResource(R.string.delete_title_confirm_title)) },
            text = { Text(stringResource(R.string.delete_title_confirm_body, title.title)) },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteConfirm = false
                        viewModel.deleteTitle(onDeleted = onBack)
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    ),
                    modifier = Modifier.testTag("confirm_delete_title_button")
                ) {
                    Text(stringResource(R.string.btn_delete))
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text(stringResource(R.string.btn_cancel))
                }
            }
        )
    }
}

@Composable
private fun ChapterRow(
    chapter: ChapterEntity,
    isOnlineTitle: Boolean,
    isCurrent: Boolean,
    task: DownloadTaskEntity?,
    accentColor: Color,
    onOpen: () -> Unit,
    onToggleRead: () -> Unit,
    onDelete: () -> Unit,
    onDownload: () -> Unit,
    onDeleteDownload: () -> Unit,
    onPauseDownload: () -> Unit,
    onResumeDownload: () -> Unit,
    onCancelDownload: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("chapter_item_${chapter.id}"),
        colors = CardDefaults.cardColors(
            containerColor = if (isCurrent) {
                MaterialTheme.colorScheme.surfaceContainerHigh
            } else {
                MaterialTheme.colorScheme.surfaceContainerLow
            }
        ),
        border = if (isCurrent) BorderStroke(1.dp, accentColor.copy(alpha = 0.6f)) else null,
        shape = MaterialTheme.shapes.medium
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onOpen)
                .padding(horizontal = 8.dp, vertical = 8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onToggleRead,
                    modifier = Modifier.testTag("chapter_read_toggle_${chapter.id}")
                ) {
                    Icon(
                        imageVector = if (chapter.isRead) Icons.Filled.CheckCircle else Icons.Outlined.CheckCircle,
                        contentDescription = stringResource(
                            if (chapter.isRead) R.string.mark_unread_cd else R.string.mark_read_cd
                        ),
                        tint = if (chapter.isRead) accentColor else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = chapter.name,
                        style = MaterialTheme.typography.titleSmall,
                        color = if (chapter.isRead) {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(3.dp))
                    val progressText = when {
                        !chapter.isRead && chapter.lastReadPage > 0 && chapter.pageCount > 0 ->
                            stringResource(
                                R.string.chapter_progress_fmt,
                                chapter.lastReadPage + 1,
                                chapter.pageCount
                            )
                        chapter.pageCount > 0 ->
                            stringResource(R.string.chapter_pages_fmt, chapter.pageCount)
                        else -> null
                    }
                    val dateText = chapter.releaseDate?.takeIf {
                        it.isNotBlank() && !chapter.name.contains(it)
                    }
                    val taskStatusText = when (task?.status) {
                        DownloadStatus.DOWNLOADING -> if (task.totalPages > 0) {
                            stringResource(R.string.download_status_downloading, task.downloadedPages, task.totalPages)
                        } else {
                            stringResource(R.string.download_status_queued)
                        }
                        DownloadStatus.QUEUED -> stringResource(R.string.download_status_queued)
                        DownloadStatus.PAUSED -> stringResource(
                            R.string.download_status_paused,
                            task.downloadedPages,
                            task.totalPages
                        )
                        DownloadStatus.FAILED -> task.errorMessage ?: stringResource(R.string.download_status_failed)
                        else -> null
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (isOnlineTitle) {
                            Surface(
                                color = if (chapter.downloaded) {
                                    accentColor.copy(alpha = 0.16f)
                                } else {
                                    MaterialTheme.colorScheme.surfaceContainerHighest
                                },
                                shape = RoundedCornerShape(6.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                ) {
                                    Icon(
                                        imageVector = if (chapter.downloaded) {
                                            Icons.Filled.CloudDone
                                        } else {
                                            Icons.Outlined.Cloud
                                        },
                                        contentDescription = null,
                                        tint = if (chapter.downloaded) {
                                            accentColor
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                        modifier = Modifier.size(12.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = stringResource(
                                            if (chapter.downloaded) {
                                                R.string.chapter_downloaded
                                            } else {
                                                R.string.chapter_online_badge
                                            }
                                        ),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (chapter.downloaded) {
                                            accentColor
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        }
                                    )
                                }
                            }
                        }

                        val detailSubtitle = listOfNotNull(
                            taskStatusText,
                            progressText,
                            dateText
                        ).joinToString(" • ")

                        if (detailSubtitle.isNotEmpty()) {
                            Text(
                                text = detailSubtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = when {
                                    task?.status == DownloadStatus.FAILED -> MaterialTheme.colorScheme.error
                                    isCurrent -> accentColor
                                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                if (isOnlineTitle) {
                    when {
                        chapter.downloaded -> {
                            IconButton(
                                onClick = onDeleteDownload,
                                modifier = Modifier.testTag("chapter_delete_download_${chapter.id}")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.DeleteOutline,
                                    contentDescription = stringResource(R.string.delete_download),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        task != null && (task.status == DownloadStatus.QUEUED || task.status == DownloadStatus.DOWNLOADING) -> {
                            IconButton(onClick = onPauseDownload) {
                                Icon(
                                    imageVector = Icons.Filled.Pause,
                                    contentDescription = stringResource(R.string.download_pause_cd)
                                )
                            }
                            IconButton(onClick = onCancelDownload) {
                                Icon(
                                    imageVector = Icons.Filled.Close,
                                    contentDescription = stringResource(R.string.download_cancel_cd),
                                    tint = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                        task != null && task.status == DownloadStatus.PAUSED -> {
                            IconButton(onClick = onResumeDownload) {
                                Icon(
                                    imageVector = Icons.Filled.PlayArrow,
                                    contentDescription = stringResource(R.string.download_resume_cd)
                                )
                            }
                            IconButton(onClick = onCancelDownload) {
                                Icon(
                                    imageVector = Icons.Filled.Close,
                                    contentDescription = stringResource(R.string.download_cancel_cd),
                                    tint = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                        task != null && task.status == DownloadStatus.FAILED -> {
                            IconButton(onClick = onResumeDownload) {
                                Icon(
                                    imageVector = Icons.Filled.Refresh,
                                    contentDescription = stringResource(R.string.download_retry_cd)
                                )
                            }
                            IconButton(onClick = onCancelDownload) {
                                Icon(
                                    imageVector = Icons.Filled.Close,
                                    contentDescription = stringResource(R.string.download_cancel_cd),
                                    tint = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                        else -> {
                            IconButton(
                                onClick = onDownload,
                                modifier = Modifier.testTag("chapter_download_${chapter.id}")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Download,
                                    contentDescription = stringResource(R.string.download_chapter),
                                    tint = accentColor
                                )
                            }
                        }
                    }
                } else {
                    IconButton(
                        onClick = onDelete,
                        modifier = Modifier.testTag("chapter_delete_${chapter.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.DeleteOutline,
                            contentDescription = stringResource(R.string.btn_delete),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            if (isOnlineTitle && !chapter.downloaded && task != null &&
                (task.status == DownloadStatus.DOWNLOADING || task.status == DownloadStatus.PAUSED)
            ) {
                Spacer(modifier = Modifier.height(6.dp))
                val fraction = if (task.totalPages > 0) {
                    (task.downloadedPages.toFloat() / task.totalPages.toFloat()).coerceIn(0f, 1f)
                } else 0.1f
                LinearProgressIndicator(
                    progress = { fraction },
                    color = accentColor,
                    trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp)
                        .height(4.dp)
                        .clip(RoundedCornerShape(2.dp))
                )
            } else if (!chapter.isRead && chapter.lastReadPage > 0 && chapter.pageCount > 1) {
                Spacer(modifier = Modifier.height(4.dp))
                LinearProgressIndicator(
                    progress = {
                        ((chapter.lastReadPage + 1).toFloat() / chapter.pageCount.toFloat()).coerceIn(0f, 1f)
                    },
                    color = accentColor,
                    trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp)
                        .height(4.dp)
                        .clip(RoundedCornerShape(2.dp))
                )
            }
        }
    }
}

@Composable
private fun EditTitleDialog(
    title: MangaTitleEntity,
    onDismiss: () -> Unit,
    onSave: (String, String, String, ReadingStatus) -> Unit
) {
    var name by remember(title) { mutableStateOf(title.title) }
    var description by remember(title) { mutableStateOf(title.description) }
    var genres by remember(title) { mutableStateOf(title.genres) }
    var status by remember(title) { mutableStateOf(title.status) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.edit_title_dialog)) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(stringResource(R.string.field_title_name)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = genres,
                    onValueChange = { genres = it },
                    label = { Text(stringResource(R.string.field_genres)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text(stringResource(R.string.field_description)) },
                    minLines = 2,
                    maxLines = 5,
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    text = stringResource(R.string.field_status),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    ReadingStatus.entries.forEach { itemStatus ->
                        FilterChip(
                            selected = status == itemStatus,
                            onClick = { status = itemStatus },
                            label = { Text(itemStatus.displayLabel()) }
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(name, description, genres, status) },
                modifier = Modifier.testTag("save_title_edit_button")
            ) {
                Text(stringResource(R.string.btn_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.btn_cancel))
            }
        }
    )
}
