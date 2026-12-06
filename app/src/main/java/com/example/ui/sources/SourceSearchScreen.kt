package com.example.ui.sources

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.MenuBook
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.R
import com.example.data.sources.SourceMangaPreview
import com.example.data.sources.SourceSortDirection
import com.example.ui.components.PixelEmptyState
import com.example.ui.components.PixelLoadingBar
import com.example.ui.components.RetroBox
import com.example.ui.components.RetroButton
import com.example.ui.components.RetroOutlinedButton
import com.example.ui.components.RetroTopBar
import com.example.ui.theme.LocalRetroPalette

@Composable
fun SourceSearchScreen(
    viewModel: SourceSearchViewModel,
    onBack: () -> Unit,
    onTitleClick: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val keyboardController = LocalSoftwareKeyboardController.current
    var sortMenuExpanded by remember { mutableStateOf(false) }
    val palette = LocalRetroPalette.current

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = palette.background,
        topBar = {
            RetroTopBar(
                title = uiState.sourceName,
                onBack = onBack,
                backLabel = stringResource(R.string.screen_back_label),
                backTestTag = "source_search_back",
                actions = {
                    Box(
                        modifier = Modifier
                            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                            .border(2.dp, palette.border)
                            .background(palette.surface)
                            .clickable { viewModel.openSourceInWebView() }
                            .testTag("source_open_webview"),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Language,
                            contentDescription = stringResource(R.string.open_source_webview),
                            tint = palette.textPrimary
                        )
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .windowInsetsPadding(WindowInsets.navigationBars)
        ) {
            val hasSortOptions = uiState.sortOptions.isNotEmpty()
            val isQueryBlank = uiState.query.isBlank()

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = uiState.query,
                    onValueChange = viewModel::onQueryChange,
                    placeholder = {
                        Text(
                            text = stringResource(R.string.source_search_placeholder),
                            color = palette.textSecondary
                        )
                    },
                    leadingIcon = {
                        IconButton(onClick = {
                            keyboardController?.hide()
                            viewModel.search(resetPage = true)
                        }) {
                            Icon(
                                imageVector = Icons.Filled.Search,
                                contentDescription = stringResource(R.string.source_search_placeholder),
                                tint = palette.accent
                            )
                        }
                    },
                    trailingIcon = {
                        if (uiState.query.isNotEmpty()) {
                            IconButton(onClick = {
                                viewModel.onQueryChange("")
                                viewModel.search(resetPage = true)
                            }) {
                                Icon(
                                    imageVector = Icons.Filled.Close,
                                    contentDescription = stringResource(R.string.clear_search),
                                    tint = palette.textPrimary
                                )
                            }
                        }
                    },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(
                        onSearch = {
                            keyboardController?.hide()
                            viewModel.search(resetPage = true)
                        }
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("source_search_input")
                )

                if (hasSortOptions) {
                    Spacer(modifier = Modifier.width(8.dp))
                    Box {
                        Box(
                            modifier = Modifier
                                .size(52.dp)
                                .border(
                                    2.dp,
                                    if (isQueryBlank) palette.border else palette.border.copy(alpha = 0.4f)
                                )
                                .background(palette.surface)
                                .clickable(enabled = isQueryBlank) { sortMenuExpanded = true }
                                .testTag("source_sort_button"),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Sort,
                                contentDescription = stringResource(R.string.source_sort_cd),
                                tint = if (isQueryBlank) palette.accent else palette.textSecondary
                            )
                        }

                        DropdownMenu(
                            expanded = sortMenuExpanded && isQueryBlank,
                            onDismissRequest = { sortMenuExpanded = false },
                            containerColor = palette.surface
                        ) {
                            val currentDir = uiState.selectedSort?.direction ?: SourceSortDirection.DESC
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = if (currentDir == SourceSortDirection.DESC) {
                                            stringResource(R.string.source_sort_desc)
                                        } else {
                                            stringResource(R.string.source_sort_asc)
                                        },
                                        color = palette.accent
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = if (currentDir == SourceSortDirection.DESC) {
                                            Icons.Filled.ArrowDownward
                                        } else {
                                            Icons.Filled.ArrowUpward
                                        },
                                        contentDescription = null,
                                        tint = palette.accent
                                    )
                                },
                                onClick = {
                                    viewModel.toggleSortDirection()
                                    sortMenuExpanded = false
                                }
                            )
                            HorizontalDivider(color = palette.border)
                            uiState.sortOptions.forEach { option ->
                                val isSelected = uiState.selectedSort?.optionId == option.id
                                DropdownMenuItem(
                                    text = { Text(option.label, color = palette.textPrimary) },
                                    trailingIcon = {
                                        if (isSelected) {
                                            Icon(
                                                imageVector = Icons.Filled.Check,
                                                contentDescription = null,
                                                tint = palette.accent
                                            )
                                        }
                                    },
                                    onClick = {
                                        viewModel.selectSortOption(option)
                                        sortMenuExpanded = false
                                    }
                                )
                            }
                        }
                    }
                }
            }

            if (hasSortOptions && !isQueryBlank) {
                Text(
                    text = stringResource(R.string.source_sort_disabled_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textSecondary,
                    modifier = Modifier
                        .padding(horizontal = 16.dp, vertical = 2.dp)
                        .testTag("source_sort_hint")
                )
            }

            when {
                uiState.isLoading -> {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        PixelLoadingBar()
                    }
                }

                uiState.errorMessage != null && uiState.results.isEmpty() -> {
                    SourceErrorView(
                        message = uiState.errorMessage.orEmpty(),
                        onRetry = { viewModel.search(resetPage = true) },
                        onOpenWebView = uiState.errorWebViewUrl?.let { url ->
                            { viewModel.openSourceInWebView(url) }
                        },
                        modifier = Modifier.fillMaxSize()
                    )
                }

                uiState.results.isEmpty() -> {
                    PixelEmptyState(
                        title = stringResource(R.string.source_search_empty_title),
                        subtitle = stringResource(R.string.source_search_empty_subtitle),
                        modifier = Modifier.fillMaxSize()
                    )
                }

                else -> {
                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(minSize = 148.dp),
                        contentPadding = PaddingValues(14.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag("source_search_grid")
                    ) {
                        items(
                            items = uiState.results,
                            key = { it.url }
                        ) { item ->
                            SourceMangaCard(
                                item = item,
                                onClick = { onTitleClick(item.url) }
                            )
                        }

                        if (uiState.errorMessage != null) {
                            item(span = { GridItemSpan(maxLineSpan) }) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 8.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = uiState.errorMessage.orEmpty(),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = palette.error,
                                        textAlign = TextAlign.Center
                                    )
                                    RetroOutlinedButton(onClick = { viewModel.search(resetPage = false) }) {
                                        Text(
                                            text = stringResource(R.string.btn_retry),
                                            style = MaterialTheme.typography.labelLarge
                                        )
                                    }
                                    uiState.errorWebViewUrl?.let { url ->
                                        RetroButton(onClick = { viewModel.openSourceInWebView(url) }) {
                                            Text(
                                                text = stringResource(R.string.open_source_webview),
                                                style = MaterialTheme.typography.labelMedium
                                            )
                                        }
                                    }
                                }
                            }
                        } else if (uiState.canLoadMore) {
                            item(span = { GridItemSpan(maxLineSpan) }) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 8.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (uiState.isLoadingMore) {
                                        PixelLoadingBar()
                                    } else {
                                        RetroOutlinedButton(
                                            onClick = { viewModel.search(resetPage = false) }
                                        ) {
                                            Text(
                                                text = stringResource(R.string.source_load_more),
                                                style = MaterialTheme.typography.labelLarge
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

@Composable
private fun SourceMangaCard(
    item: SourceMangaPreview,
    onClick: () -> Unit
) {
    val context = LocalContext.current
    val palette = LocalRetroPalette.current

    RetroBox(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("source_manga_card"),
        backgroundColor = palette.surface,
        borderColor = palette.border,
        shadowColor = palette.hardShadow
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(0.72f)
                    .background(palette.background),
                contentAlignment = Alignment.Center
            ) {
                if (!item.coverUrl.isNullOrBlank()) {
                    AsyncImage(
                        model = ImageRequest.Builder(context)
                            .data(item.coverUrl)
                            .crossfade(false)
                            .build(),
                        contentDescription = item.title,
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

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.dp)
                    .background(palette.border)
            )

            Text(
                text = item.title,
                style = MaterialTheme.typography.bodySmall,
                color = palette.textPrimary,
                maxLines = 2,
                minLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 8.dp)
            )
        }
    }
}

@Composable
fun SourceErrorView(
    message: String,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
    onOpenWebView: (() -> Unit)? = null
) {
    val palette = LocalRetroPalette.current
    Column(
        modifier = modifier.padding(28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = Icons.Filled.CloudOff,
            contentDescription = null,
            tint = palette.error,
            modifier = Modifier.size(44.dp)
        )
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text = message,
            style = MaterialTheme.typography.titleMedium,
            color = palette.textPrimary,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(16.dp))
        RetroButton(onClick = onRetry) {
            Text(
                text = stringResource(R.string.btn_retry),
                style = MaterialTheme.typography.labelLarge
            )
        }
        if (onOpenWebView != null) {
            Spacer(modifier = Modifier.height(10.dp))
            RetroOutlinedButton(
                onClick = onOpenWebView,
                modifier = Modifier.testTag("error_open_webview")
            ) {
                Icon(
                    imageVector = Icons.Filled.Language,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.open_source_webview),
                    style = MaterialTheme.typography.labelMedium
                )
            }
        }
    }
}
