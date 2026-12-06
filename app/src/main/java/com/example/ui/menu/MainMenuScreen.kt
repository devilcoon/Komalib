package com.example.ui.menu

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.local.LastReadSessionEntity
import com.example.ui.components.PixelLoadingBar
import com.example.ui.components.RetroBox
import com.example.ui.components.RetroImportOptionsDialog
import com.example.ui.components.RetroImportSourceDialog
import com.example.ui.theme.LocalRetroPalette

private enum class MenuActionId {
    CONTINUE,
    LIBRARY,
    SOURCES,
    DOWNLOADS,
    ACHIEVEMENTS,
    ADD_FILE,
    SETTINGS
}

private data class GameMenuEntry(
    val id: MenuActionId,
    val label: String,
    val subtitle: String? = null,
    val badge: String? = null,
    val testTag: String
)

@Composable
fun MainMenuScreen(
    viewModel: MainMenuViewModel,
    onContinueLocal: (Long) -> Unit,
    onContinueOnline: (String, String, String) -> Unit,
    onNavigateLibrary: () -> Unit,
    onNavigateSources: () -> Unit,
    onNavigateDownloads: () -> Unit,
    onNavigateAchievements: () -> Unit,
    onNavigateSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val palette = LocalRetroPalette.current
    val snackbarHostState = remember { SnackbarHostState() }

    var showImportSheet by remember { mutableStateOf(false) }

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
        viewModel.events.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    val lastSession = uiState.lastReadSession
    val entries = buildList {
        if (lastSession != null && (lastSession.localChapterId != null || !lastSession.chapterUrl.isNullOrBlank())) {
            val subtitle = buildString {
                if (lastSession.titleName.isNotBlank()) {
                    append(lastSession.titleName)
                }
                if (lastSession.chapterName.isNotBlank()) {
                    if (isNotEmpty()) append(" • ")
                    append(lastSession.chapterName)
                }
            }.ifBlank { null }
            add(
                GameMenuEntry(
                    id = MenuActionId.CONTINUE,
                    label = stringResource(R.string.menu_continue),
                    subtitle = subtitle,
                    testTag = "menu_item_continue"
                )
            )
        }
        add(GameMenuEntry(MenuActionId.LIBRARY, stringResource(R.string.menu_library), testTag = "menu_item_library"))
        add(GameMenuEntry(MenuActionId.SOURCES, stringResource(R.string.menu_sources), testTag = "menu_item_sources"))
        add(
            GameMenuEntry(
                id = MenuActionId.DOWNLOADS,
                label = stringResource(R.string.menu_downloads),
                badge = if (uiState.activeDownloadCount > 0) uiState.activeDownloadCount.toString() else null,
                testTag = "menu_item_downloads"
            )
        )
        add(GameMenuEntry(MenuActionId.ACHIEVEMENTS, stringResource(R.string.menu_achievements), testTag = "menu_item_achievements"))
        add(GameMenuEntry(MenuActionId.ADD_FILE, stringResource(R.string.menu_add_file), testTag = "menu_item_add_file"))
        add(GameMenuEntry(MenuActionId.SETTINGS, stringResource(R.string.menu_settings), testTag = "menu_item_settings"))
    }

    var selectedIndex by remember(entries.size) { mutableIntStateOf(0) }
    val clampedIndex = selectedIndex.coerceIn(0, (entries.size - 1).coerceAtLeast(0))

    val executeEntry: (GameMenuEntry) -> Unit = { entry ->
        when (entry.id) {
            MenuActionId.CONTINUE -> {
                openLastSession(
                    session = lastSession,
                    onContinueLocal = onContinueLocal,
                    onContinueOnline = onContinueOnline
                )
            }
            MenuActionId.LIBRARY -> onNavigateLibrary()
            MenuActionId.SOURCES -> onNavigateSources()
            MenuActionId.DOWNLOADS -> onNavigateDownloads()
            MenuActionId.ACHIEVEMENTS -> onNavigateAchievements()
            MenuActionId.ADD_FILE -> showImportSheet = true
            MenuActionId.SETTINGS -> onNavigateSettings()
        }
    }

    val infiniteTransition = rememberInfiniteTransition(label = "menu_cursor")
    val arrowAlpha by infiniteTransition.animateFloat(
        initialValue = 1f,
        targetValue = 0.20f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 480),
            repeatMode = RepeatMode.Reverse
        ),
        label = "menu_arrow_blink"
    )

    val swipeStepPx = with(LocalDensity.current) { 36.dp.toPx() }
    var dragAccumulator by remember { mutableFloatStateOf(0f) }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = palette.background,
        snackbarHost = {
            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier.windowInsetsPadding(WindowInsets.navigationBars)
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .windowInsetsPadding(WindowInsets.statusBars)
                .windowInsetsPadding(WindowInsets.navigationBars)
                .pointerInput(entries.size) {
                    detectVerticalDragGestures(
                        onDragStart = { dragAccumulator = 0f },
                        onDragEnd = { dragAccumulator = 0f },
                        onDragCancel = { dragAccumulator = 0f },
                        onVerticalDrag = { _, dragAmount ->
                            dragAccumulator += dragAmount
                            while (dragAccumulator >= swipeStepPx) {
                                selectedIndex = (selectedIndex + 1).coerceAtMost(entries.lastIndex)
                                dragAccumulator -= swipeStepPx
                            }
                            while (dragAccumulator <= -swipeStepPx) {
                                selectedIndex = (selectedIndex - 1).coerceAtLeast(0)
                                dragAccumulator += swipeStepPx
                            }
                        }
                    )
                },
            contentAlignment = Alignment.Center
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 520.dp)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Pixel Title Logo
                PixelKomaLibLogo(
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(modifier = Modifier.height(10.dp))

                // Player Level / XP Status strip
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(2.dp, palette.border.copy(alpha = 0.7f))
                        .background(palette.surface)
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.achievements_level_fmt, uiState.stats.level),
                        style = MaterialTheme.typography.titleSmall,
                        color = palette.accent
                    )
                    Text(
                        text = stringResource(R.string.achievements_xp_fmt, uiState.stats.totalXp),
                        style = MaterialTheme.typography.labelMedium,
                        color = palette.textPrimary
                    )
                }

                Spacer(modifier = Modifier.height(18.dp))

                AnimatedVisibility(visible = uiState.isImporting) {
                    PixelLoadingBar(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 12.dp)
                    )
                }

                // Game Title Vertical Menu
                RetroBox(
                    modifier = Modifier.fillMaxWidth(),
                    backgroundColor = palette.surface,
                    borderColor = palette.border,
                    shadowColor = palette.hardShadow
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        entries.forEachIndexed { idx, entry ->
                            val isSelected = idx == clampedIndex
                            val itemBg = if (isSelected) palette.textPrimary else Color.Transparent
                            val itemFg = if (isSelected) palette.background else palette.textPrimary
                            val itemSubFg = if (isSelected) {
                                palette.background.copy(alpha = 0.85f)
                            } else {
                                palette.textSecondary
                            }

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .defaultMinSize(minHeight = 48.dp)
                                    .background(itemBg)
                                    .then(
                                        if (isSelected) {
                                            Modifier.border(2.dp, palette.accent)
                                        } else {
                                            Modifier
                                        }
                                    )
                                    .clickable {
                                        selectedIndex = idx
                                        executeEntry(entry)
                                    }
                                    .padding(horizontal = 12.dp, vertical = 10.dp)
                                    .testTag(entry.testTag),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = if (isSelected) "►" else " ",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (isSelected) {
                                        palette.accent.copy(alpha = arrowAlpha)
                                    } else {
                                        Color.Transparent
                                    },
                                    modifier = Modifier.width(22.dp)
                                )

                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = entry.label,
                                        style = MaterialTheme.typography.labelLarge,
                                        color = itemFg,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (!entry.subtitle.isNullOrBlank()) {
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(
                                            text = entry.subtitle,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = itemSubFg,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }

                                if (entry.badge != null) {
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Box(
                                        modifier = Modifier
                                            .border(1.5.dp, if (isSelected) palette.background else palette.accent)
                                            .background(palette.accent)
                                            .padding(horizontal = 6.dp, vertical = 2.dp)
                                    ) {
                                        Text(
                                            text = entry.badge,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = palette.onAccent
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                Text(
                    text = stringResource(R.string.menu_hint),
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.textSecondary,
                    textAlign = TextAlign.Center
                )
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
            existingTitles = uiState.existingTitles,
            onDismiss = viewModel::dismissPendingImport,
            onConfirmNewTitle = viewModel::confirmImportNewTitle,
            onConfirmExistingTitle = viewModel::confirmImportExistingTitle
        )
    }
}

private fun openLastSession(
    session: LastReadSessionEntity?,
    onContinueLocal: (Long) -> Unit,
    onContinueOnline: (String, String, String) -> Unit
) {
    if (session == null) return
    val localChapterId = session.localChapterId
    if (!session.isOnline && localChapterId != null) {
        onContinueLocal(localChapterId)
    } else if (session.sourceId != null && session.titleUrl != null && session.chapterUrl != null) {
        onContinueOnline(session.sourceId, session.titleUrl, session.chapterUrl)
    } else if (localChapterId != null) {
        onContinueLocal(localChapterId)
    }
}

@Composable
private fun PixelKomaLibLogo(modifier: Modifier = Modifier) {
    val palette = LocalRetroPalette.current
    RetroBox(
        modifier = modifier,
        backgroundColor = palette.surfaceElevated,
        borderColor = palette.border,
        shadowColor = palette.hardShadow
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 16.dp, horizontal = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Pixel decorative banner strip
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(10.dp)
            ) {
                val blockW = 8.dp.toPx()
                val gap = 4.dp.toPx()
                var x = 0f
                var i = 0
                while (x < size.width) {
                    val col = if (i % 2 == 0) palette.accent else palette.textPrimary
                    drawRect(
                        color = col,
                        topLeft = Offset(x, 2.dp.toPx()),
                        size = Size(blockW, 6.dp.toPx())
                    )
                    x += blockW + gap
                    i++
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Hard offset shadow text for KOMALIB logo
            Box(contentAlignment = Alignment.Center) {
                Text(
                    text = "KOMALIB",
                    style = MaterialTheme.typography.displayLarge,
                    color = palette.hardShadow,
                    modifier = Modifier.padding(start = 4.dp, top = 4.dp)
                )
                Text(
                    text = "KOMALIB",
                    style = MaterialTheme.typography.displayLarge,
                    color = palette.accent
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = "8-BIT MANGA & COMIC SYSTEM",
                style = MaterialTheme.typography.labelSmall,
                color = palette.textPrimary,
                textAlign = TextAlign.Center
            )
        }
    }
}
