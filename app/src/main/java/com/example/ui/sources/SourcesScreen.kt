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
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Public
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.download.DownloadManager
import com.example.data.model.DownloadStatus
import com.example.data.sources.MangaSource
import com.example.data.sources.SourceRegistry
import com.example.ui.components.PixelEmptyState
import com.example.ui.components.RetroBox
import com.example.ui.components.RetroTopBar
import com.example.ui.theme.LocalRetroPalette
import kotlinx.coroutines.launch

@Composable
fun SourcesScreen(
    sourceRegistry: SourceRegistry,
    downloadManager: DownloadManager,
    onBack: () -> Unit,
    onSourceClick: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val tasks by downloadManager.observeAllTasks().collectAsStateWithLifecycle(initialValue = emptyList())
    val activeCount = tasks.count {
        it.status == DownloadStatus.QUEUED || it.status == DownloadStatus.DOWNLOADING
    }
    var showDownloadsSheet by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val palette = LocalRetroPalette.current

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = palette.background,
        topBar = {
            RetroTopBar(
                title = stringResource(R.string.sources_title),
                onBack = onBack,
                backTestTag = "sources_back_button",
                actions = {
                    Box(
                        modifier = Modifier
                            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                            .border(2.dp, palette.border)
                            .background(palette.surface)
                            .clickable { showDownloadsSheet = true }
                            .padding(horizontal = 8.dp)
                            .testTag("sources_downloads_button"),
                        contentAlignment = Alignment.Center
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Filled.Download,
                                contentDescription = stringResource(R.string.downloads_title),
                                tint = palette.textPrimary,
                                modifier = Modifier.size(18.dp)
                            )
                            if (activeCount > 0) {
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = activeCount.toString(),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = palette.accent
                                )
                            }
                        }
                    }
                }
            )
        }
    ) { innerPadding ->
        val sources = sourceRegistry.sources
        if (sources.isEmpty()) {
            PixelEmptyState(
                title = stringResource(R.string.sources_title),
                subtitle = stringResource(R.string.sources_empty),
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            )
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .windowInsetsPadding(WindowInsets.navigationBars),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(items = sources, key = { it.id }) { source ->
                    SourceRowCard(
                        source = source,
                        onClick = { onSourceClick(source.id) }
                    )
                }
            }
        }
    }

    if (showDownloadsSheet) {
        DownloadsBottomSheet(
            tasks = tasks,
            onPause = { id -> scope.launch { downloadManager.pauseTask(id) } },
            onResume = { id -> scope.launch { downloadManager.resumeTask(id) } },
            onCancel = { id -> scope.launch { downloadManager.cancelTask(id) } },
            onClearCompleted = { scope.launch { downloadManager.clearFinishedTasks() } },
            onDismiss = { showDownloadsSheet = false }
        )
    }
}

@Composable
private fun SourceRowCard(
    source: MangaSource,
    onClick: () -> Unit
) {
    val palette = LocalRetroPalette.current
    RetroBox(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("source_item_${source.id}"),
        backgroundColor = palette.surface,
        borderColor = palette.border,
        shadowColor = palette.hardShadow
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick)
                .padding(horizontal = 14.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .border(2.dp, palette.accent)
                    .background(palette.background),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Filled.Public,
                    contentDescription = null,
                    tint = palette.accent
                )
            }
            Spacer(modifier = Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = source.name,
                    style = MaterialTheme.typography.titleMedium,
                    color = palette.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = source.baseUrl,
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = palette.accent
            )
        }
    }
}
