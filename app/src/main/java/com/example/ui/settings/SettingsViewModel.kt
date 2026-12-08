package com.example.ui.settings

import android.content.ContentResolver
import android.content.Intent
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.model.AppThemeMode
import com.example.data.model.ReaderMode
import com.example.data.preferences.SettingsRepository
import com.example.data.preferences.UserSettings
import com.example.data.storage.LocalFileImporter
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class SettingsViewModel(
    private val settingsRepository: SettingsRepository,
    private val fileImporter: LocalFileImporter,
    private val contentResolver: ContentResolver
) : ViewModel() {

    val settings: StateFlow<UserSettings> = settingsRepository.settingsFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = UserSettings()
    )

    fun setThemeMode(mode: AppThemeMode) {
        viewModelScope.launch {
            settingsRepository.setThemeMode(mode)
        }
    }

    fun setDynamicCoverColorsEnabled(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepository.setDynamicCoverColorsEnabled(enabled)
        }
    }

    fun setBlurredCoverBackgroundEnabled(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepository.setBlurredCoverBackgroundEnabled(enabled)
        }
    }

    fun setDefaultReaderMode(mode: ReaderMode) {
        viewModelScope.launch {
            settingsRepository.setDefaultReaderMode(mode)
        }
    }

    fun setStorageFolder(treeUri: Uri) {
        viewModelScope.launch {
            val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or
                Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            runCatching {
                contentResolver.takePersistableUriPermission(treeUri, flags)
            }
            val displayName = fileImporter.resolveTreeDisplayName(treeUri)
            settingsRepository.setStorageFolder(treeUri.toString(), displayName)
        }
    }

    fun resetStorageFolder() {
        viewModelScope.launch {
            settingsRepository.setStorageFolder(null, null)
        }
    }

    class Factory(
        private val settingsRepository: SettingsRepository,
        private val fileImporter: LocalFileImporter,
        private val contentResolver: ContentResolver
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return SettingsViewModel(settingsRepository, fileImporter, contentResolver) as T
        }
    }
}
