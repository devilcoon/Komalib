package com.example.ui.settings

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.model.LibraryViewStyle
import com.example.data.model.ReaderMode
import com.example.data.model.RetroPalette
import com.example.ui.components.RetroBox
import com.example.ui.components.RetroButton
import com.example.ui.components.RetroChoiceChip
import com.example.ui.components.RetroOutlinedButton
import com.example.ui.components.RetroTopBar
import com.example.ui.components.displayLabel
import com.example.ui.theme.LocalRetroPalette
import com.example.ui.theme.toColors

@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val palette = LocalRetroPalette.current

    val storagePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri: Uri? ->
        if (uri != null) {
            viewModel.setStorageFolder(uri)
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = palette.background,
        topBar = {
            RetroTopBar(
                title = stringResource(R.string.settings_title),
                onBack = onBack,
                backTestTag = "settings_back_button"
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .windowInsetsPadding(WindowInsets.navigationBars),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Appearance: Retro Palette + Library View Style
            item {
                RetroSettingsSection(title = stringResource(R.string.settings_appearance)) {
                    Text(
                        text = stringResource(R.string.settings_palette),
                        style = MaterialTheme.typography.titleMedium,
                        color = palette.textPrimary
                    )
                    Spacer(modifier = Modifier.height(10.dp))

                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        RetroPalette.entries.chunked(2).forEach { rowPalettes ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                rowPalettes.forEach { p ->
                                    val pColors = p.toColors()
                                    val selected = settings.retroPalette == p
                                    Row(
                                        modifier = Modifier
                                            .weight(1f)
                                            .defaultMinSize(minHeight = 48.dp)
                                            .border(
                                                2.dp,
                                                if (selected) palette.accent else palette.border.copy(alpha = 0.55f)
                                            )
                                            .background(if (selected) palette.surfaceElevated else palette.background)
                                            .clickable { viewModel.setRetroPalette(p) }
                                            .padding(horizontal = 10.dp, vertical = 8.dp)
                                            .testTag("palette_option_${p.name.lowercase()}"),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(18.dp)
                                                .border(1.5.dp, pColors.textPrimary)
                                                .background(pColors.background)
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(8.dp)
                                                    .align(Alignment.BottomEnd)
                                                    .background(pColors.accent)
                                            )
                                        }
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = p.displayLabel(),
                                            style = MaterialTheme.typography.labelMedium,
                                            color = if (selected) palette.accent else palette.textPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    Text(
                        text = stringResource(R.string.settings_library_view),
                        style = MaterialTheme.typography.titleMedium,
                        color = palette.textPrimary
                    )
                    Spacer(modifier = Modifier.height(8.dp))

                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        LibraryViewStyle.entries.forEach { style ->
                            RetroChoiceChip(
                                label = style.displayLabel(),
                                selected = settings.libraryViewStyle == style,
                                onClick = { viewModel.setLibraryViewStyle(style) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .defaultMinSize(minHeight = 48.dp)
                                    .testTag("library_style_${style.name.lowercase()}")
                            )
                        }
                    }
                }
            }

            // CRT Effects section
            item {
                RetroSettingsSection(title = stringResource(R.string.settings_crt)) {
                    RetroToggleRow(
                        label = stringResource(R.string.settings_crt_scanlines),
                        checked = settings.crtScanlinesEnabled,
                        onToggle = { viewModel.setCrtScanlinesEnabled(!settings.crtScanlinesEnabled) },
                        testTag = "toggle_crt_scanlines"
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    RetroToggleRow(
                        label = stringResource(R.string.settings_crt_vignette),
                        checked = settings.crtVignetteEnabled,
                        onToggle = { viewModel.setCrtVignetteEnabled(!settings.crtVignetteEnabled) },
                        testTag = "toggle_crt_vignette"
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    RetroToggleRow(
                        label = stringResource(R.string.settings_crt_reader),
                        checked = settings.crtInReaderEnabled,
                        onToggle = { viewModel.setCrtInReaderEnabled(!settings.crtInReaderEnabled) },
                        testTag = "toggle_crt_reader"
                    )
                }
            }

            // Reader settings
            item {
                RetroSettingsSection(title = stringResource(R.string.settings_reader)) {
                    Text(
                        text = stringResource(R.string.settings_default_mode),
                        style = MaterialTheme.typography.titleMedium,
                        color = palette.textPrimary
                    )
                    Spacer(modifier = Modifier.height(8.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        RetroChoiceChip(
                            label = stringResource(R.string.reader_mode_vertical),
                            selected = settings.defaultReaderMode == ReaderMode.VERTICAL_STRIP,
                            onClick = { viewModel.setDefaultReaderMode(ReaderMode.VERTICAL_STRIP) },
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("default_reader_mode_vertical_strip")
                        )
                        RetroChoiceChip(
                            label = stringResource(R.string.reader_mode_paged),
                            selected = settings.defaultReaderMode == ReaderMode.PAGED,
                            onClick = { viewModel.setDefaultReaderMode(ReaderMode.PAGED) },
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("default_reader_mode_paged")
                        )
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    RetroToggleRow(
                        label = stringResource(R.string.settings_minimal_hud),
                        checked = settings.minimalReaderHud,
                        onToggle = { viewModel.setMinimalReaderHud(!settings.minimalReaderHud) },
                        testTag = "toggle_minimal_hud"
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    RetroToggleRow(
                        label = stringResource(R.string.settings_chapter_clear_banner),
                        checked = settings.chapterClearBannerEnabled,
                        onToggle = { viewModel.setChapterClearBannerEnabled(!settings.chapterClearBannerEnabled) },
                        testTag = "toggle_chapter_clear_banner"
                    )
                }
            }

            // Storage Folder section
            item {
                RetroSettingsSection(title = stringResource(R.string.settings_storage)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Filled.Folder,
                            contentDescription = null,
                            tint = palette.accent,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.settings_storage_folder),
                            style = MaterialTheme.typography.titleMedium,
                            color = palette.textPrimary
                        )
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    val folderDisplay = settings.storageFolderName
                        ?: settings.storageFolderUri
                        ?: stringResource(R.string.storage_default_internal)

                    Text(
                        text = folderDisplay,
                        style = MaterialTheme.typography.bodyMedium,
                        color = palette.textSecondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )

                    Spacer(modifier = Modifier.height(14.dp))

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        RetroButton(
                            onClick = { storagePickerLauncher.launch(null) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("select_storage_folder_button")
                        ) {
                            Text(
                                text = stringResource(R.string.settings_change_folder),
                                style = MaterialTheme.typography.labelSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        if (settings.storageFolderUri != null) {
                            RetroOutlinedButton(
                                onClick = viewModel::resetStorageFolder,
                                modifier = Modifier.testTag("reset_storage_folder_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.RestartAlt,
                                    contentDescription = stringResource(R.string.settings_reset_folder),
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RetroSettingsSection(
    title: String,
    content: @Composable () -> Unit
) {
    val palette = LocalRetroPalette.current
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            color = palette.accent,
            modifier = Modifier.padding(bottom = 8.dp)
        )
        RetroBox(
            modifier = Modifier.fillMaxWidth(),
            backgroundColor = palette.surface,
            borderColor = palette.border,
            shadowColor = palette.hardShadow
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp)
            ) {
                content()
            }
        }
    }
}

@Composable
private fun RetroToggleRow(
    label: String,
    checked: Boolean,
    onToggle: () -> Unit,
    testTag: String
) {
    val palette = LocalRetroPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 48.dp)
            .border(1.5.dp, palette.border.copy(alpha = 0.6f))
            .background(palette.background)
            .clickable(onClick = onToggle)
            .padding(horizontal = 12.dp, vertical = 10.dp)
            .testTag(testTag),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = palette.textPrimary,
            modifier = Modifier.weight(1f)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Box(
            modifier = Modifier
                .border(1.5.dp, if (checked) palette.accent else palette.border)
                .background(if (checked) palette.accent else palette.surface)
                .padding(horizontal = 8.dp, vertical = 4.dp)
        ) {
            Text(
                text = if (checked) "ON" else "OFF",
                style = MaterialTheme.typography.labelSmall,
                color = if (checked) palette.onAccent else palette.textSecondary
            )
        }
    }
}
