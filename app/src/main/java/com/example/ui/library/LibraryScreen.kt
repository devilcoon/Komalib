package com.example.ui.library

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.local.MangaTitleWithChapters
import com.example.data.model.ReadingStatus
import com.example.data.model.SortOption
import com.example.ui.components.LibraryShelfCard
import com.example.ui.components.PixelEmptyState
import com.example.ui.components.PixelLoadingBar
import com.example.ui.components.RetroButton
import com.example.ui.components.RetroChoiceChip
import com.example.ui.components.RetroImportOptionsDialog
import com.example.ui.components.RetroImportSourceDialog
import com.example.ui.components.RetroOutlinedButton
import com.example.ui.components.RetroTopBar
import com.example.ui.components.ShelfPlankDivider
import com.example.ui.components.displayLabel
import com.example.ui.theme.LocalRetroPalette

@Composable
fun LibraryScreen(
    viewModel: LibraryViewModel,
    onBack: () -> Unit,
    onTitleClick: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val palette = LocalRetroPalette.current
    val snackbarHostState = remember { SnackbarHostState() }

    var showImportSheet by remember { mutableStateOf(false) }
    var showSortMenu by remember { mutableStateOf(false) }
    var contextItem by remember { mutableStateOf<MangaTitleWithChapters?>(null) }
    var deleteConfirmItem by remember { mutableStateOf<MangaTitleWithChapters?>(null) }

    val archivePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            viewModel.importArchiveUri(uri)
        }
    }

    val folderPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri: Uri? ->
        if (uri != null) {
            viewModel.importFolderUri(uri)
        }
    }

    LaunchedEffect(Unit) {
        viewModel.events.collect { message ->
            snackbarHostState.showSnackbar(message)
        }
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
                title = if (uiState.totalCount > 0) {
                    "${stringResource(R.string.library_title)} [${uiState.totalCount}]"
                } else {
                    stringResource(R.string.library_title)
                },
                onBack = onBack,
                backTestTag = "library_back_button",
                actions = {
                    Box {
                        Box(
                            modifier = Modifier
                                .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                                .border(2.dp, palette.border)
                                .background(palette.surface)
                                .clickable { showSortMenu = true }
                                .testTag("sort_button"),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Sort,
                                contentDescription = stringResource(R.string.sort_title),
                                tint = palette.textPrimary
                            )
                        }
                        DropdownMenu(
                            expanded = showSortMenu,
                            onDismissRequest = { showSortMenu = false },
                            containerColor = palette.surface
                        ) {
                            SortOption.entries.forEach { option ->
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = option.displayLabel(),
                                            color = palette.textPrimary
                                        )
                                    },
                                    trailingIcon = {
                                        if (uiState.sortOption == option) {
                                            Icon(
                                                imageVector = Icons.Filled.Check,
                                                contentDescription = null,
                                                tint = palette.accent
                                            )
                                        }
                                    },
                                    onClick = {
                                        viewModel.onSortOptionSelected(option)
                                        showSortMenu = false
                                    },
                                    modifier = Modifier.testTag("sort_option_${option.name.lowercase()}")
                                )
                            }
                        }
                    }
                }
            )
        },
        floatingActionButton = {
            RetroButton(
                onClick = { showImportSheet = true },
                modifier = Modifier
                    .windowInsetsPadding(WindowInsets.navigationBars)
                    .testTag("import_fab")
            ) {
                Icon(
                    imageVector = Icons.Filled.Add,
                    contentDescription = stringResource(R.string.import_fab_cd),
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = stringResource(R.string.import_action),
                    style = MaterialTheme.typography.labelLarge
                )
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            // Search bar
            OutlinedTextField(
                value = uiState.searchQuery,
                onValueChange = viewModel::onSearchQueryChange,
                placeholder = {
                    Text(
                        text = stringResource(R.string.search_placeholder),
                        color = palette.textSecondary
                    )
                },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Filled.Search,
                        contentDescription = null,
                        tint = palette.accent
                    )
                },
                trailingIcon = {
                    if (uiState.searchQuery.isNotEmpty()) {
                        IconButton(
                            onClick = { viewModel.onSearchQueryChange("") },
                            modifier = Modifier.testTag("clear_search_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = stringResource(R.string.clear_search),
                                tint = palette.textPrimary
                            )
                        }
                    }
                },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 8.dp)
                    .testTag("library_search_input")
            )

            // Status filter plaques
            LazyRow(
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                item {
                    RetroChoiceChip(
                        label = stringResource(R.string.filter_all),
                        selected = uiState.selectedStatus == null,
                        onClick = { viewModel.onStatusFilterSelected(null) },
                        modifier = Modifier
                            .defaultMinSize(minHeight = 40.dp)
                            .testTag("filter_chip_all")
                    )
                }
                items(ReadingStatus.entries) { status ->
                    RetroChoiceChip(
                        label = status.displayLabel(),
                        selected = uiState.selectedStatus == status,
                        onClick = {
                            viewModel.onStatusFilterSelected(
                                if (uiState.selectedStatus == status) null else status
                            )
                        },
                        modifier = Modifier
                            .defaultMinSize(minHeight = 40.dp)
                            .testTag("filter_chip_${status.name.lowercase()}")
                    )
                }
            }

            AnimatedVisibility(visible = uiState.isImporting) {
                PixelLoadingBar(modifier = Modifier.fillMaxWidth())
            }

            when {
                uiState.totalCount == 0 && !uiState.isImporting -> {
                    PixelEmptyState(
                        title = stringResource(R.string.empty_library_title),
                        subtitle = stringResource(R.string.empty_library_subtitle),
                        actionLabel = stringResource(R.string.import_action),
                        actionTestTag = "empty_import_button",
                        onAction = { showImportSheet = true },
                        modifier = Modifier.fillMaxSize()
                    )
                }
                uiState.items.isEmpty() && !uiState.isImporting -> {
                    PixelEmptyState(
                        title = stringResource(R.string.empty_filter_title),
                        subtitle = stringResource(R.string.empty_filter_subtitle),
                        modifier = Modifier.fillMaxSize()
                    )
                }
                else -> {
                    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                        val columns = (maxWidth / 116.dp).toInt().coerceIn(2, 4)
                        val shelfRows = remember(uiState.items, columns) {
                            uiState.items.chunked(columns)
                        }

                        LazyColumn(
                            contentPadding = PaddingValues(
                                start = 12.dp,
                                end = 12.dp,
                                top = 10.dp,
                                bottom = 96.dp
                            ),
                            verticalArrangement = Arrangement.spacedBy(14.dp),
                            modifier = Modifier
                                .fillMaxSize()
                                .testTag("library_grid")
                        ) {
                            items(
                                items = shelfRows,
                                key = { row -> row.joinToString("_") { it.title.id.toString() } }
                            ) { rowItems ->
                                Column(modifier = Modifier.fillMaxWidth()) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 4.dp),
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        rowItems.forEach { item ->
                                            LibraryShelfCard(
                                                item = item,
                                                viewStyle = uiState.viewStyle,
                                                onClick = { onTitleClick(item.title.id) },
                                                onLongClick = { contextItem = item },
                                                modifier = Modifier.weight(1f)
                                            )
                                        }
                                        val remaining = columns - rowItems.size
                                        repeat(remaining) {
                                            Spacer(modifier = Modifier.weight(1f))
                                        }
                                    }
                                    Spacer(modifier = Modifier.height(4.dp))
                                    ShelfPlankDivider()
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showImportSheet) {
        RetroImportSourceDialog(
            onDismiss = { showImportSheet = false },
            onPickArchive = {
                archivePickerLauncher.launch(
                    arrayOf(
                        "application/zip",
                        "application/x-cbz",
                        "application/vnd.comicbook+zip",
                        "application/octet-stream",
                        "*/*"
                    )
                )
            },
            onPickFolder = { folderPickerLauncher.launch(null) }
        )
    }

    val pending = uiState.pendingImport
    if (pending != null) {
        RetroImportOptionsDialog(
            imported = pending,
            existingTitles = uiState.items.map { it.title },
            onDismiss = viewModel::dismissPendingImport,
            onConfirmNewTitle = viewModel::confirmImportNewTitle,
            onConfirmExistingTitle = viewModel::confirmImportExistingTitle
        )
    }

    contextItem?.let { item ->
        AlertDialog(
            onDismissRequest = { contextItem = null },
            containerColor = palette.surface,
            titleContentColor = palette.textPrimary,
            textContentColor = palette.textPrimary,
            title = {
                Text(
                    text = item.title.title,
                    style = MaterialTheme.typography.headlineSmall,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = stringResource(R.string.context_change_status),
                        style = MaterialTheme.typography.labelLarge,
                        color = palette.accent
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        ReadingStatus.entries.forEach { status ->
                            RetroChoiceChip(
                                label = status.displayLabel(),
                                selected = item.title.status == status,
                                onClick = {
                                    viewModel.updateTitleStatus(item.title.id, status)
                                    contextItem = null
                                },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(4.dp))

                    RetroButton(
                        onClick = {
                            contextItem = null
                            deleteConfirmItem = item
                        },
                        containerColor = palette.error,
                        contentColor = palette.onAccent,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = stringResource(R.string.context_delete_title),
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                }
            },
            confirmButton = {
                RetroOutlinedButton(onClick = { contextItem = null }) {
                    Text(
                        text = stringResource(R.string.btn_cancel),
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }
        )
    }

    deleteConfirmItem?.let { item ->
        AlertDialog(
            onDismissRequest = { deleteConfirmItem = null },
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
                    text = stringResource(R.string.delete_title_confirm_body, item.title.title),
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                RetroButton(
                    onClick = {
                        viewModel.deleteTitle(item.title.id)
                        deleteConfirmItem = null
                    },
                    containerColor = palette.error,
                    contentColor = palette.onAccent
                ) {
                    Text(
                        text = stringResource(R.string.btn_delete),
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            },
            dismissButton = {
                RetroOutlinedButton(onClick = { deleteConfirmItem = null }) {
                    Text(
                        text = stringResource(R.string.btn_cancel),
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }
        )
    }
}
