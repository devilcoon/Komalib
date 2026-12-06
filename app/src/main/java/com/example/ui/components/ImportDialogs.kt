package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.MangaTitleEntity
import com.example.data.model.ReadingStatus
import com.example.data.storage.ImportedChapterData
import com.example.ui.theme.LocalRetroPalette

@Composable
fun RetroImportSourceDialog(
    onDismiss: () -> Unit,
    onPickArchive: () -> Unit,
    onPickFolder: () -> Unit
) {
    val palette = LocalRetroPalette.current
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.surface,
        titleContentColor = palette.textPrimary,
        textContentColor = palette.textPrimary,
        title = {
            Text(
                text = stringResource(R.string.import_sheet_title),
                style = MaterialTheme.typography.headlineSmall
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(2.dp, palette.border)
                        .background(palette.surfaceElevated)
                        .clickable {
                            onDismiss()
                            onPickArchive()
                        }
                        .padding(12.dp)
                        .testTag("import_cbz_option"),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Filled.Archive,
                        contentDescription = null,
                        tint = palette.accent,
                        modifier = Modifier.size(24.dp)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.import_cbz_zip),
                            style = MaterialTheme.typography.titleMedium,
                            color = palette.textPrimary
                        )
                        Text(
                            text = stringResource(R.string.import_cbz_zip_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.textSecondary
                        )
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(2.dp, palette.border)
                        .background(palette.surfaceElevated)
                        .clickable {
                            onDismiss()
                            onPickFolder()
                        }
                        .padding(12.dp)
                        .testTag("import_folder_option"),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Filled.CreateNewFolder,
                        contentDescription = null,
                        tint = palette.accent,
                        modifier = Modifier.size(24.dp)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.import_folder),
                            style = MaterialTheme.typography.titleMedium,
                            color = palette.textPrimary
                        )
                        Text(
                            text = stringResource(R.string.import_folder_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.textSecondary
                        )
                    }
                }
            }
        },
        confirmButton = {
            RetroOutlinedButton(onClick = onDismiss) {
                Text(
                    text = stringResource(R.string.btn_cancel),
                    style = MaterialTheme.typography.labelLarge
                )
            }
        }
    )
}

@Composable
fun RetroImportOptionsDialog(
    imported: ImportedChapterData,
    existingTitles: List<MangaTitleEntity>,
    onDismiss: () -> Unit,
    onConfirmNewTitle: (String, String, String, ReadingStatus, String) -> Unit,
    onConfirmExistingTitle: (Long, String) -> Unit
) {
    val palette = LocalRetroPalette.current
    var addToExisting by remember { mutableStateOf(false) }
    var titleName by remember(imported) { mutableStateOf(imported.suggestedTitleName) }
    var chapterName by remember(imported) { mutableStateOf(imported.suggestedChapterName) }
    var genres by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var status by remember { mutableStateOf(ReadingStatus.READING) }
    var selectedTitleId by remember(existingTitles) {
        mutableLongStateOf(existingTitles.firstOrNull()?.id ?: -1L)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.surface,
        titleContentColor = palette.textPrimary,
        textContentColor = palette.textPrimary,
        title = {
            Column {
                Text(
                    text = stringResource(R.string.import_dialog_title),
                    style = MaterialTheme.typography.headlineSmall
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = stringResource(R.string.found_pages_fmt, imported.pageLocators.size),
                    style = MaterialTheme.typography.labelMedium,
                    color = palette.accent
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (existingTitles.isNotEmpty()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        RetroChoiceChip(
                            label = stringResource(R.string.import_mode_new_title),
                            selected = !addToExisting,
                            onClick = { addToExisting = false },
                            modifier = Modifier.weight(1f)
                        )
                        RetroChoiceChip(
                            label = stringResource(R.string.import_mode_existing_title),
                            selected = addToExisting,
                            onClick = { addToExisting = true },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                if (!addToExisting) {
                    OutlinedTextField(
                        value = titleName,
                        onValueChange = { titleName = it },
                        label = { Text(stringResource(R.string.field_title_name)) },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("import_title_name_input")
                    )
                    OutlinedTextField(
                        value = chapterName,
                        onValueChange = { chapterName = it },
                        label = { Text(stringResource(R.string.field_chapter_name)) },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("import_chapter_name_input")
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
                        maxLines = 4,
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
                } else {
                    OutlinedTextField(
                        value = chapterName,
                        onValueChange = { chapterName = it },
                        label = { Text(stringResource(R.string.field_chapter_name)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text(
                        text = stringResource(R.string.select_existing_title),
                        style = MaterialTheme.typography.labelMedium,
                        color = palette.accent
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        existingTitles.forEach { titleEntity ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .border(
                                        1.dp,
                                        if (selectedTitleId == titleEntity.id) palette.accent else palette.border.copy(alpha = 0.4f)
                                    )
                                    .clickable { selectedTitleId = titleEntity.id }
                                    .padding(vertical = 4.dp, horizontal = 6.dp)
                            ) {
                                RadioButton(
                                    selected = selectedTitleId == titleEntity.id,
                                    onClick = { selectedTitleId = titleEntity.id }
                                )
                                Text(
                                    text = titleEntity.title,
                                    style = MaterialTheme.typography.bodyMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            RetroButton(
                onClick = {
                    if (!addToExisting) {
                        onConfirmNewTitle(titleName, description, genres, status, chapterName)
                    } else if (selectedTitleId > 0L) {
                        onConfirmExistingTitle(selectedTitleId, chapterName)
                    }
                },
                modifier = Modifier.testTag("confirm_import_button")
            ) {
                Text(
                    text = stringResource(R.string.btn_import),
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

@Composable
fun RetroChoiceChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalRetroPalette.current
    Box(
        modifier = modifier
            .border(
                width = 2.dp,
                color = if (selected) palette.accent else palette.border.copy(alpha = 0.6f)
            )
            .background(if (selected) palette.accent else palette.surfaceElevated)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = if (selected) palette.onAccent else palette.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
