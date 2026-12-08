package com.example.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import com.example.R
import com.example.data.model.AppThemeMode
import com.example.data.model.ReadingStatus
import com.example.data.model.SortOption
import com.example.ui.theme.StatusCompletedColor
import com.example.ui.theme.StatusDroppedColor
import com.example.ui.theme.StatusPlannedColor
import com.example.ui.theme.StatusReadingColor

@Composable
fun ReadingStatus.displayLabel(): String = when (this) {
    ReadingStatus.READING -> stringResource(R.string.status_reading)
    ReadingStatus.COMPLETED -> stringResource(R.string.status_completed)
    ReadingStatus.PLANNED -> stringResource(R.string.status_planned)
    ReadingStatus.DROPPED -> stringResource(R.string.status_dropped)
}

fun ReadingStatus.accentColor(): Color = when (this) {
    ReadingStatus.READING -> StatusReadingColor
    ReadingStatus.COMPLETED -> StatusCompletedColor
    ReadingStatus.PLANNED -> StatusPlannedColor
    ReadingStatus.DROPPED -> StatusDroppedColor
}

@Composable
fun SortOption.displayLabel(): String = when (this) {
    SortOption.DATE_ADDED_DESC -> stringResource(R.string.sort_date_desc)
    SortOption.DATE_ADDED_ASC -> stringResource(R.string.sort_date_asc)
    SortOption.TITLE_ASC -> stringResource(R.string.sort_title_asc)
    SortOption.TITLE_DESC -> stringResource(R.string.sort_title_desc)
}

@Composable
fun AppThemeMode.displayLabel(): String = when (this) {
    AppThemeMode.DARK -> stringResource(R.string.theme_dark)
    AppThemeMode.LIGHT -> stringResource(R.string.theme_light)
    AppThemeMode.SYSTEM -> stringResource(R.string.theme_system)
}
