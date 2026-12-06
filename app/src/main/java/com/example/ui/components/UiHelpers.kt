package com.example.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import com.example.R
import com.example.data.model.LibraryViewStyle
import com.example.data.model.ReadingStatus
import com.example.data.model.RetroPalette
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
fun RetroPalette.displayLabel(): String = when (this) {
    RetroPalette.TERMINAL -> stringResource(R.string.palette_terminal)
    RetroPalette.AMBER -> stringResource(R.string.palette_amber)
    RetroPalette.GAME_BOY -> stringResource(R.string.palette_gameboy)
    RetroPalette.NES -> stringResource(R.string.palette_nes)
}

@Composable
fun LibraryViewStyle.displayLabel(): String = when (this) {
    LibraryViewStyle.CARTRIDGE -> stringResource(R.string.view_style_cartridge)
    LibraryViewStyle.CASSETTE -> stringResource(R.string.view_style_cassette)
    LibraryViewStyle.COVER_ONLY -> stringResource(R.string.view_style_cover)
}
