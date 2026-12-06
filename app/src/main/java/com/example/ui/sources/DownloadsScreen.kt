package com.example.ui.sources

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.download.DownloadManager
import com.example.data.local.DownloadTaskEntity
import com.example.data.model.DownloadStatus
import com.example.ui.components.PixelEmptyState
import com.example.ui.components.RetroBox
import com.example.ui.components.RetroOutlinedButton
import com.example.ui.components.RetroTopBar
import com.example.ui.components.SegmentedPixelProgressBar
import com.example.ui.theme.LocalRetroPalette
import kotlinx.coroutines.launch

@Composable
fun DownloadsScreen(
    downloadManager: DownloadManager,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tasks by downloadManager.observeAllTasks().collectAsStateWithLifecycle(initialValue = emptyList())
    val scope = rememberCoroutineScope()
    val palette = LocalRetroPalette.current

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = palette.background,
        topBar = {
            RetroTopBar(
                title = stringResource(R.string.downloads_title),
                onBack = onBack,
                backTestTag = "downloads_back_button",
                actions = {
                    if (tasks.any { it.status == DownloadStatus.COMPLETED }) {
                        RetroOutlinedButton(
                            onClick = { scope.launch { downloadManager.clearFinishedTasks() } },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.downloads_clear),
                                style = MaterialTheme.typography.labelSmall
                            )
                        }
                    }
                }
            )
        }
    ) { innerPadding ->
        if (tasks.isEmpty()) {
            PixelEmptyState(
                title = stringResource(R.string.downloads_title),
                subtitle = stringResource(R.string.downloads_empty),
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
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(items = tasks, key = { it.id }) { task ->
                    RetroDownloadTaskRow(
                        task = task,
                        onPause = { scope.launch { downloadManager.pauseTask(task.id) } },
                        onResume = { scope.launch { downloadManager.resumeTask(task.id) } },
                        onCancel = { scope.launch { downloadManager.cancelTask(task.id) } }
                    )
                }
            }
        }
    }
}

@Composable
fun RetroDownloadTaskRow(
    task: DownloadTaskEntity,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onCancel: () -> Unit
) {
    val palette = LocalRetroPalette.current
    RetroBox(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("download_task_${task.id}"),
        backgroundColor = palette.surface,
        borderColor = palette.border,
        shadowColor = palette.hardShadow
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = task.titleName,
                        style = MaterialTheme.typography.labelMedium,
                        color = palette.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = task.chapterName,
                        style = MaterialTheme.typography.titleMedium,
                        color = palette.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(3.dp))
                    val statusText = when (task.status) {
                        DownloadStatus.QUEUED -> stringResource(R.string.download_status_queued)
                        DownloadStatus.DOWNLOADING -> if (task.totalPages > 0) {
                            stringResource(
                                R.string.download_status_downloading,
                                task.downloadedPages,
                                task.totalPages
                            )
                        } else {
                            stringResource(R.string.download_status_queued)
                        }
                        DownloadStatus.PAUSED -> stringResource(
                            R.string.download_status_paused,
                            task.downloadedPages,
                            task.totalPages
                        )
                        DownloadStatus.COMPLETED -> stringResource(
                            R.string.download_status_completed,
                            task.totalPages
                        )
                        DownloadStatus.FAILED -> task.errorMessage ?: stringResource(R.string.download_status_failed)
                        DownloadStatus.CANCELLED -> stringResource(R.string.download_cancel_cd)
                    }
                    Text(
                        text = statusText,
                        style = MaterialTheme.typography.bodySmall,
                        color = when (task.status) {
                            DownloadStatus.FAILED -> palette.error
                            DownloadStatus.COMPLETED -> palette.success
                            else -> palette.accent
                        },
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                when (task.status) {
                    DownloadStatus.QUEUED, DownloadStatus.DOWNLOADING -> {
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
                    DownloadStatus.PAUSED -> {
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
                    DownloadStatus.FAILED -> {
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
                    DownloadStatus.COMPLETED -> {
                        Box(
                            modifier = Modifier
                                .border(1.5.dp, palette.success)
                                .background(palette.background)
                                .padding(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.CheckCircle,
                                contentDescription = null,
                                tint = palette.success,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                    DownloadStatus.CANCELLED -> Unit
                }
            }

            if (task.status == DownloadStatus.DOWNLOADING || task.status == DownloadStatus.PAUSED) {
                Spacer(modifier = Modifier.height(8.dp))
                val fraction = if (task.totalPages > 0) {
                    (task.downloadedPages.toFloat() / task.totalPages.toFloat()).coerceIn(0f, 1f)
                } else 0.1f
                SegmentedPixelProgressBar(
                    progress = fraction,
                    segments = 12,
                    fillColor = palette.accent,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}
