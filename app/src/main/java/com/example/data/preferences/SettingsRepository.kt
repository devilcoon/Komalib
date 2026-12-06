package com.example.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.model.LibraryViewStyle
import com.example.data.model.ReaderMode
import com.example.data.model.ReadingDirection
import com.example.data.model.RetroPalette
import com.example.data.sources.SourceSortDirection
import com.example.data.sources.SourceSortSelection
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "komalib_settings")

data class UserSettings(
    val retroPalette: RetroPalette = RetroPalette.TERMINAL,
    val libraryViewStyle: LibraryViewStyle = LibraryViewStyle.CARTRIDGE,
    val crtScanlinesEnabled: Boolean = true,
    val crtVignetteEnabled: Boolean = true,
    val crtInReaderEnabled: Boolean = false,
    val minimalReaderHud: Boolean = false,
    val chapterClearBannerEnabled: Boolean = true,
    val defaultReaderMode: ReaderMode = ReaderMode.VERTICAL_STRIP,
    val defaultReadingDirection: ReadingDirection = ReadingDirection.LTR,
    val storageFolderUri: String? = null,
    val storageFolderName: String? = null
)

class SettingsRepository(private val context: Context) {
    private object Keys {
        val RETRO_PALETTE = stringPreferencesKey("retro_palette")
        val LIBRARY_VIEW_STYLE = stringPreferencesKey("library_view_style")
        val CRT_SCANLINES = booleanPreferencesKey("crt_scanlines")
        val CRT_VIGNETTE = booleanPreferencesKey("crt_vignette")
        val CRT_IN_READER = booleanPreferencesKey("crt_in_reader")
        val MINIMAL_READER_HUD = booleanPreferencesKey("minimal_reader_hud")
        val CHAPTER_CLEAR_BANNER = booleanPreferencesKey("chapter_clear_banner")
        val DEFAULT_READER_MODE = stringPreferencesKey("default_reader_mode")
        val DEFAULT_READING_DIRECTION = stringPreferencesKey("default_reading_direction")
        val STORAGE_FOLDER_URI = stringPreferencesKey("storage_folder_uri")
        val STORAGE_FOLDER_NAME = stringPreferencesKey("storage_folder_name")
    }

    val settingsFlow: Flow<UserSettings> = context.dataStore.data.map { prefs ->
        val palette = prefs[Keys.RETRO_PALETTE]?.let { name ->
            RetroPalette.entries.firstOrNull { it.name == name }
        } ?: RetroPalette.TERMINAL

        val viewStyle = prefs[Keys.LIBRARY_VIEW_STYLE]?.let { name ->
            LibraryViewStyle.entries.firstOrNull { it.name == name }
        } ?: LibraryViewStyle.CARTRIDGE

        val readerMode = prefs[Keys.DEFAULT_READER_MODE]?.let { name ->
            ReaderMode.entries.firstOrNull { it.name == name }
        } ?: ReaderMode.VERTICAL_STRIP

        val direction = prefs[Keys.DEFAULT_READING_DIRECTION]?.let { name ->
            ReadingDirection.entries.firstOrNull { it.name == name }
        } ?: ReadingDirection.LTR

        UserSettings(
            retroPalette = palette,
            libraryViewStyle = viewStyle,
            crtScanlinesEnabled = prefs[Keys.CRT_SCANLINES] ?: true,
            crtVignetteEnabled = prefs[Keys.CRT_VIGNETTE] ?: true,
            crtInReaderEnabled = prefs[Keys.CRT_IN_READER] ?: false,
            minimalReaderHud = prefs[Keys.MINIMAL_READER_HUD] ?: false,
            chapterClearBannerEnabled = prefs[Keys.CHAPTER_CLEAR_BANNER] ?: true,
            defaultReaderMode = readerMode,
            defaultReadingDirection = direction,
            storageFolderUri = prefs[Keys.STORAGE_FOLDER_URI],
            storageFolderName = prefs[Keys.STORAGE_FOLDER_NAME]
        )
    }

    fun observeSourceSort(sourceId: String): Flow<SourceSortSelection?> {
        val optionKey = stringPreferencesKey("source_sort_option_$sourceId")
        val dirKey = stringPreferencesKey("source_sort_dir_$sourceId")
        return context.dataStore.data.map { prefs ->
            val optionId = prefs[optionKey] ?: return@map null
            val direction = prefs[dirKey]?.let { name ->
                SourceSortDirection.entries.firstOrNull { it.name == name }
            } ?: SourceSortDirection.DESC
            SourceSortSelection(optionId = optionId, direction = direction)
        }
    }

    suspend fun setSourceSort(sourceId: String, selection: SourceSortSelection) {
        val optionKey = stringPreferencesKey("source_sort_option_$sourceId")
        val dirKey = stringPreferencesKey("source_sort_dir_$sourceId")
        context.dataStore.edit { prefs ->
            prefs[optionKey] = selection.optionId
            prefs[dirKey] = selection.direction.name
        }
    }

    suspend fun setRetroPalette(palette: RetroPalette) {
        context.dataStore.edit { it[Keys.RETRO_PALETTE] = palette.name }
    }

    suspend fun setLibraryViewStyle(style: LibraryViewStyle) {
        context.dataStore.edit { it[Keys.LIBRARY_VIEW_STYLE] = style.name }
    }

    suspend fun setCrtScanlinesEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.CRT_SCANLINES] = enabled }
    }

    suspend fun setCrtVignetteEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.CRT_VIGNETTE] = enabled }
    }

    suspend fun setCrtInReaderEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.CRT_IN_READER] = enabled }
    }

    suspend fun setMinimalReaderHud(enabled: Boolean) {
        context.dataStore.edit { it[Keys.MINIMAL_READER_HUD] = enabled }
    }

    suspend fun setChapterClearBannerEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.CHAPTER_CLEAR_BANNER] = enabled }
    }

    suspend fun setDefaultReaderMode(mode: ReaderMode) {
        context.dataStore.edit { it[Keys.DEFAULT_READER_MODE] = mode.name }
    }

    suspend fun setDefaultReadingDirection(direction: ReadingDirection) {
        context.dataStore.edit { it[Keys.DEFAULT_READING_DIRECTION] = direction.name }
    }

    suspend fun setStorageFolder(uri: String?, displayName: String?) {
        context.dataStore.edit { prefs ->
            if (uri == null) {
                prefs.remove(Keys.STORAGE_FOLDER_URI)
                prefs.remove(Keys.STORAGE_FOLDER_NAME)
            } else {
                prefs[Keys.STORAGE_FOLDER_URI] = uri
                if (displayName != null) {
                    prefs[Keys.STORAGE_FOLDER_NAME] = displayName
                } else {
                    prefs.remove(Keys.STORAGE_FOLDER_NAME)
                }
            }
        }
    }
}
