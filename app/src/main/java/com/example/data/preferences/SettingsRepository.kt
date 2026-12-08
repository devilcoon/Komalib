package com.example.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.model.AppThemeMode
import com.example.data.model.ReaderMode
import com.example.data.model.ReadingDirection
import com.example.data.sources.SourceSortDirection
import com.example.data.sources.SourceSortSelection
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "komalib_settings")

data class UserSettings(
    val themeMode: AppThemeMode = AppThemeMode.DARK,
    val dynamicCoverColorsEnabled: Boolean = true,
    val blurredCoverBackgroundEnabled: Boolean = true,
    val defaultReaderMode: ReaderMode = ReaderMode.VERTICAL_STRIP,
    val defaultReadingDirection: ReadingDirection = ReadingDirection.LTR,
    val storageFolderUri: String? = null,
    val storageFolderName: String? = null
)

class SettingsRepository(private val context: Context) {
    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val DYNAMIC_COVER_COLORS = booleanPreferencesKey("dynamic_cover_colors")
        val BLURRED_COVER_BACKGROUND = booleanPreferencesKey("blurred_cover_background")
        val DEFAULT_READER_MODE = stringPreferencesKey("default_reader_mode")
        val DEFAULT_READING_DIRECTION = stringPreferencesKey("default_reading_direction")
        val STORAGE_FOLDER_URI = stringPreferencesKey("storage_folder_uri")
        val STORAGE_FOLDER_NAME = stringPreferencesKey("storage_folder_name")
    }

    val settingsFlow: Flow<UserSettings> = context.dataStore.data.map { prefs ->
        val theme = prefs[Keys.THEME_MODE]?.let { name ->
            AppThemeMode.entries.firstOrNull { it.name == name }
        } ?: AppThemeMode.DARK

        val readerMode = prefs[Keys.DEFAULT_READER_MODE]?.let { name ->
            ReaderMode.entries.firstOrNull { it.name == name }
        } ?: ReaderMode.VERTICAL_STRIP

        val direction = prefs[Keys.DEFAULT_READING_DIRECTION]?.let { name ->
            ReadingDirection.entries.firstOrNull { it.name == name }
        } ?: ReadingDirection.LTR

        UserSettings(
            themeMode = theme,
            dynamicCoverColorsEnabled = prefs[Keys.DYNAMIC_COVER_COLORS] ?: true,
            blurredCoverBackgroundEnabled = prefs[Keys.BLURRED_COVER_BACKGROUND] ?: true,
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

    suspend fun setThemeMode(mode: AppThemeMode) {
        context.dataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setDynamicCoverColorsEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.DYNAMIC_COVER_COLORS] = enabled }
    }

    suspend fun setBlurredCoverBackgroundEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.BLURRED_COVER_BACKGROUND] = enabled }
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
