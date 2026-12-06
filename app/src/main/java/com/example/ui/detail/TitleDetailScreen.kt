package com.example.ui.detail

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.MenuBook
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import com.example.data.local.ChapterEntity
import com.example.data.local.MangaTitleEntity
import com.example.data.model.ReadingStatus
import com.example.ui.components.PixelEmptyState
import com.example.ui.components.PixelLoadingBar
import com.example.ui.components.RetroBox
import com.example.ui.components.RetroButton
import com.example.ui.components.RetroChoiceChip
import com.example.ui.components.RetroImportSourceDialog
import com.example.ui.components.RetroOutlinedButton
import com.example.ui.components.RetroTopBar
import com.example.ui.components.SegmentedPixelProgressBar
import com.example.ui.components.accentColor
import com.example.ui.components.displayLabel
import com.example.ui.theme.LocalRetroPalette

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TitleDetailScreen(
    viewModel: TitleDetailViewModel,
    onBack: () -> Unit,
    onOpenChapter: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val palette = LocalRetroPalette.current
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

    LaunchedEffect(Unit) {
        viewModel.events.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    val title = uiState.title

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
                title = title?.title ?: "",
                onBack = onBack,
                backLabel = stringResource(R.string.screen_back_label),
                backTestTag = "detail_back_button",
                actions = {
                    if (title != null) {
                        IconButton(
                            onClick = { showEditDialog = true },
                            modifier = Modifier.testTag("edit_title_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Edit,
                                contentDescription = stringResource(R.string.edit_title_cd),
                                tint = palette.textPrimary
                            )
                        }
                        IconButton(
                            onClick = { showDeleteConfirm = true },
                            modifier = Modifier.testTag("delete_title_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Delete,
                                contentDescription = stringResource(R.string.delete_title_cd),
                                tint = palette.error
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
                PixelLoadingBar()
            }
            return@Scaffold
        }

        if (title == null) {
            PixelEmptyState(
                title = stringResource(R.string.empty_filter_title),
                subtitle = stringResource(R.string.empty_filter_subtitle),
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            )
            return@Scaffold
        }

        val genresList = remember(title.genres) {
            title.genres.split(',')
                .map { it.trim() }
                .filter { it.isNotEmpty() }
        }
        val readCount = uiState.chapters.count { it.isRead }
        val continueChapterId = uiState.continueChapter?.id

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .windowInsetsPadding(WindowInsets.navigationBars),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                AnimatedVisibility(visible = uiState.isImportingChapter) {
                    PixelLoadingBar(modifier = Modifier.fillMaxWidth())
                }
            }

            // Level Select Header Card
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
                            if (!title.coverUri.isNullOrBlank()) {
                                AsyncImage(
                                    model = ImageRequest.Builder(context)
                                        .data(Uri.parse(title.coverUri))
                                        .crossfade(false)
                                        .build(),
                                    contentDescription = title.title,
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
                                text = title.title,
                                style = MaterialTheme.typography.headlineSmall,
                                color = palette.textPrimary,
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis
                            )

                            Box {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .border(2.dp, title.status.accentColor())
                                        .background(palette.surfaceElevated)
                                        .clickable { showStatusMenu = true }
                                        .padding(horizontal = 8.dp, vertical = 5.dp)
                                        .testTag("detail_status_chip")
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(8.dp)
                                            .background(title.status.accentColor())
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = title.status.displayLabel(),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = palette.textPrimary
                                    )
                                }

                                DropdownMenu(
                                    expanded = showStatusMenu,
                                    onDismissRequest = { showStatusMenu = false },
                                    containerColor = palette.surface
                                ) {
                                    ReadingStatus.entries.forEach { s ->
                                        DropdownMenuItem(
                                            text = { Text(s.displayLabel(), color = palette.textPrimary) },
                                            onClick = {
                                                viewModel.updateStatus(s)
                                                showStatusMenu = false
                                            }
                                        )
                                    }
                                }
                            }

                            Text(
                                text = stringResource(R.string.detail_stats_fmt, uiState.chapters.size, readCount),
                                style = MaterialTheme.typography.labelSmall,
                                color = palette.accent
                            )
                        }
                    }
                }
            }

            // Continue Reading CTA
            item {
                val continueChapter = uiState.continueChapter
                if (continueChapter != null) {
                    val hasProgress = continueChapter.lastReadPage > 0 || title.lastReadChapterId != null
                    val prefix = if (hasProgress) {
                        stringResource(R.string.continue_reading)
                    } else {
                        stringResource(R.string.start_reading)
                    }
                    RetroButton(
                        onClick = { onOpenChapter(continueChapter.id) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("continue_reading_button")
                    ) {
                        Text(
                            text = "► $prefix • ${continueChapter.name}",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                }
            }

            // Genres
            if (genresList.isNotEmpty()) {
                item {
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        genresList.forEach { genre ->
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

            // Description
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.5.dp, palette.border.copy(alpha = 0.5f))
                        .background(palette.surface)
                        .padding(12.dp)
                ) {
                    Text(
                        text = title.description.ifBlank { stringResource(R.string.no_description) },
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (title.description.isBlank()) palette.textSecondary else palette.textPrimary
                    )
                }
            }

            // Chapters Header + Add Chapter
            item {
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
                        color = palette.accent,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    RetroOutlinedButton(
                        onClick = { showAddChapterDialog = true },
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                        modifier = Modifier.testTag("add_chapter_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Add,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = stringResource(R.string.add_chapter),
                            style = MaterialTheme.typography.labelSmall
                        )
                    }
                }
            }

            if (uiState.chapters.isEmpty()) {
                item {
                    Text(
                        text = stringResource(R.string.no_chapters_yet),
                        style = MaterialTheme.typography.bodyMedium,
                        color = palette.textSecondary
                    )
                }
            } else {
                items(
                    items = uiState.chapters,
                    key = { it.id }
                ) { chapter ->
                    val isCurrent = chapter.id == continueChapterId && !chapter.isRead
                    LevelSelectChapterRow(
                        chapter = chapter,
                        isCurrentLevel = isCurrent,
                        onOpen = { onOpenChapter(chapter.id) },
                        onToggleRead = { viewModel.toggleChapterRead(chapter) },
                        onDelete = { viewModel.deleteChapter(chapter) }
                    )
                }
            }
        }
    }

    if (showAddChapterDialog) {
        RetroImportSourceDialog(
            onDismiss = { showAddChapterDialog = false },
            onPickArchive = {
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
            onPickFolder = { folderLauncher.launch(null) }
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
            containerColor = palette.surface,
            titleContentColor = palette.textPrimary,
            textContentColor = palette.textPrimary,
            title = {
                Text(
                    text = stringResource(R.string.delete_title_confirm_title),
                    style = MaterialTheme.typography.headlineSmall
                )
            },
            text = {
                Text(
                    text = stringResource(R.string.delete_title_confirm_body, title.title),
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                RetroButton(
                    onClick = {
                        showDeleteConfirm = false
                        viewModel.deleteTitle(onDeleted = onBack)
                    },
                    containerColor = palette.error,
                    contentColor = palette.onAccent,
                    modifier = Modifier.testTag("confirm_delete_title_button")
                ) {
                    Text(
                        text = stringResource(R.string.btn_delete),
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            },
            dismissButton = {
                RetroOutlinedButton(onClick = { showDeleteConfirm = false }) {
                    Text(
                        text = stringResource(R.string.btn_cancel),
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }
        )
    }
}

@Composable
private fun LevelSelectChapterRow(
    chapter: ChapterEntity,
    isCurrentLevel: Boolean,
    onOpen: () -> Unit,
    onToggleRead: () -> Unit,
    onDelete: () -> Unit
) {
    val palette = LocalRetroPalette.current
    val borderColor = when {
        isCurrentLevel -> palette.accent
        chapter.isRead -> palette.border.copy(alpha = 0.55f)
        else -> palette.border
    }

    RetroBox(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("chapter_item_${chapter.id}"),
        backgroundColor = if (isCurrentLevel) palette.surfaceElevated else palette.surface,
        borderColor = borderColor,
        shadowColor = palette.hardShadow
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onOpen)
                .padding(horizontal = 10.dp, vertical = 10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Level marker button: ★ for read, ► for current, [ ] for unread
                Box(
                    modifier = Modifier
                        .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                        .border(
                            1.5.dp,
                            when {
                                chapter.isRead -> palette.accent
                                isCurrentLevel -> palette.textPrimary
                                else -> palette.border.copy(alpha = 0.5f)
                            }
                        )
                        .background(palette.background)
                        .clickable(onClick = onToggleRead)
                        .testTag("chapter_read_toggle_${chapter.id}"),
                    contentAlignment = Alignment.Center
                ) {
                    val marker = when {
                        chapter.isRead -> "★"
                        isCurrentLevel -> "►"
                        else -> "·"
                    }
                    Text(
                        text = marker,
                        style = MaterialTheme.typography.labelLarge,
                        color = when {
                            chapter.isRead -> palette.accent
                            isCurrentLevel -> palette.textPrimary
                            else -> palette.textSecondary
                        }
                    )
                }

                Spacer(modifier = Modifier.width(10.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = chapter.name,
                        style = MaterialTheme.typography.titleMedium,
                        color = if (chapter.isRead) palette.textSecondary else palette.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    val subtitle = if (!chapter.isRead && chapter.lastReadPage > 0 && chapter.pageCount > 0) {
                        stringResource(
                            R.string.chapter_progress_fmt,
                            chapter.lastReadPage + 1,
                            chapter.pageCount
                        )
                    } else {
                        stringResource(R.string.chapter_pages_fmt, chapter.pageCount)
                    }
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textSecondary
                    )
                }

                IconButton(
                    onClick = onDelete,
                    modifier = Modifier.testTag("chapter_delete_${chapter.id}")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.DeleteOutline,
                        contentDescription = stringResource(R.string.btn_delete),
                        tint = palette.textSecondary
                    )
                }
            }

            if (!chapter.isRead && chapter.lastReadPage > 0 && chapter.pageCount > 1) {
                Spacer(modifier = Modifier.height(6.dp))
                SegmentedPixelProgressBar(
                    progress = ((chapter.lastReadPage + 1).toFloat() / chapter.pageCount.toFloat()).coerceIn(0f, 1f),
                    segments = 10,
                    fillColor = palette.accent,
                    segmentHeight = 6.dp,
                    modifier = Modifier.fillMaxWidth()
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
    val palette = LocalRetroPalette.current
    var name by remember(title) { mutableStateOf(title.title) }
    var description by remember(title) { mutableStateOf(title.description) }
    var genres by remember(title) { mutableStateOf(title.genres) }
    var status by remember(title) { mutableStateOf(title.status) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.surface,
        titleContentColor = palette.textPrimary,
        textContentColor = palette.textPrimary,
        title = {
            Text(
                text = stringResource(R.string.edit_title_dialog),
                style = MaterialTheme.typography.headlineSmall
            )
        },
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
                    color = palette.accent
                )
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    ReadingStatus.entries.forEach { itemStatus ->
                        RetroChoiceChip(
                            label = itemStatus.displayLabel(),
                            selected = status == itemStatus,
                            onClick = { status = itemStatus }
                        )
                    }
                }
            }
        },
        confirmButton = {
            RetroButton(
                onClick = { onSave(name, description, genres, status) },
                modifier = Modifier.testTag("save_title_edit_button")
            ) {
                Text(
                    text = stringResource(R.string.btn_save),
                    style = MaterialTheme.typography.labelLarge
                )
            }
        },
        dismissButton = {
            RetroOutlinedButton(onClick = onDismiss) {
                Text(
                    text = stringResource(R.string.btn_cancel),
                    style = MaterialTheme.typography.labelLarge
                )
            }
        }
    )
}
