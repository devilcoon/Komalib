package com.example.ui.settings

import android.content.Intent
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.model.LibraryViewStyle
import com.example.data.model.ReaderMode
import com.example.data.model.RetroPalette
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
    private val contentResolver: android.content.ContentResolver
) : ViewModel() {

    val settings: StateFlow<UserSettings> = settingsRepository.settingsFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = UserSettings()
    )

    fun setRetroPalette(palette: RetroPalette) {
        viewModelScope.launch {
            settingsRepository.setRetroPalette(palette)
        }
    }

    fun setLibraryViewStyle(style: LibraryViewStyle) {
        viewModelScope.launch {
            settingsRepository.setLibraryViewStyle(style)
        }
    }

    fun setCrtScanlinesEnabled(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepository.setCrtScanlinesEnabled(enabled)
        }
    }

    fun setCrtVignetteEnabled(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepository.setCrtVignetteEnabled(enabled)
        }
    }

    fun setCrtInReaderEnabled(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepository.setCrtInReaderEnabled(enabled)
        }
    }

    fun setMinimalReaderHud(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepository.setMinimalReaderHud(enabled)
        }
    }

    fun setChapterClearBannerEnabled(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepository.setChapterClearBannerEnabled(enabled)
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
        private val contentResolver: android.content.ContentResolver
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return SettingsViewModel(settingsRepository, fileImporter, contentResolver) as T
        }
    }
}
