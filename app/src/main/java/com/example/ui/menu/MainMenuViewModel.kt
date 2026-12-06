package com.example.ui.menu

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.download.DownloadManager
import com.example.data.local.LastReadSessionEntity
import com.example.data.local.MangaTitleEntity
import com.example.data.local.ReaderStatsEntity
import com.example.data.model.DownloadStatus
import com.example.data.model.ReadingStatus
import com.example.data.preferences.SettingsRepository
import com.example.data.repository.MangaRepository
import com.example.data.storage.ImportedChapterData
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class MainMenuUiState(
    val lastReadSession: LastReadSessionEntity? = null,
    val stats: ReaderStatsEntity = ReaderStatsEntity(),
    val existingTitles: List<MangaTitleEntity> = emptyList(),
    val activeDownloadCount: Int = 0,
    val isImporting: Boolean = false,
    val pendingImport: ImportedChapterData? = null
)

class MainMenuViewModel(
    private val repository: MangaRepository,
    private val settingsRepository: SettingsRepository,
    private val downloadManager: DownloadManager
) : ViewModel() {

    private val isImporting = MutableStateFlow(false)
    private val pendingImport = MutableStateFlow<ImportedChapterData?>(null)

    private val _events = MutableSharedFlow<String>()
    val events = _events.asSharedFlow()

    val uiState: StateFlow<MainMenuUiState> = combine(
        repository.observeLastReadSession(),
        repository.observeReaderStats(),
        repository.allTitles,
        downloadManager.observeAllTasks(),
        combine(isImporting, pendingImport) { loading, pending -> loading to pending }
    ) { lastSession, stats, titles, tasks, (loading, pending) ->
        val activeDownloads = tasks.count {
            it.status == DownloadStatus.QUEUED || it.status == DownloadStatus.DOWNLOADING
        }
        MainMenuUiState(
            lastReadSession = lastSession,
            stats = stats,
            existingTitles = titles,
            activeDownloadCount = activeDownloads,
            isImporting = loading,
            pendingImport = pending
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = MainMenuUiState()
    )

    fun importArchiveUri(uri: Uri) {
        viewModelScope.launch {
            isImporting.value = true
            val storageUri = settingsRepository.settingsFlow.first().storageFolderUri
            val result = repository.prepareArchiveImport(uri, storageUri)
            isImporting.value = false
            result.onSuccess { data ->
                pendingImport.value = data
            }.onFailure { err ->
                _events.emit(err.message ?: "Ошибка импорта архива")
            }
        }
    }

    fun importFolderUri(uri: Uri) {
        viewModelScope.launch {
            isImporting.value = true
            val result = repository.prepareFolderImport(uri)
            isImporting.value = false
            result.onSuccess { data ->
                pendingImport.value = data
            }.onFailure { err ->
                _events.emit(err.message ?: "Ошибка импорта папки")
            }
        }
    }

    fun dismissPendingImport() {
        val pending = pendingImport.value
        if (pending != null && pending.sourceType == com.example.data.model.ChapterSourceType.ARCHIVE) {
            viewModelScope.launch {
                runCatching {
                    java.io.File(pending.sourcePath).takeIf {
                        !pending.sourcePath.startsWith("content://") && it.exists()
                    }?.delete()
                }
            }
        }
        pendingImport.value = null
    }

    fun confirmImportNewTitle(
        titleName: String,
        description: String,
        genres: String,
        status: ReadingStatus,
        chapterName: String
    ) {
        val data = pendingImport.value ?: return
        viewModelScope.launch {
            isImporting.value = true
            runCatching {
                repository.saveImportedChapterToNewTitle(
                    titleName = titleName,
                    description = description,
                    genres = genres,
                    status = status,
                    chapterName = chapterName,
                    imported = data
                )
            }.onSuccess {
                pendingImport.value = null
                _events.emit("Тайтл добавлен в библиотеку")
            }.onFailure { err ->
                _events.emit(err.message ?: "Не удалось сохранить тайтл")
            }
            isImporting.value = false
        }
    }

    fun confirmImportExistingTitle(
        titleId: Long,
        chapterName: String
    ) {
        val data = pendingImport.value ?: return
        viewModelScope.launch {
            isImporting.value = true
            runCatching {
                repository.saveImportedChapterToExistingTitle(
                    titleId = titleId,
                    chapterName = chapterName,
                    imported = data
                )
            }.onSuccess {
                pendingImport.value = null
                _events.emit("Глава добавлена в тайтл")
            }.onFailure { err ->
                _events.emit(err.message ?: "Не удалось добавить главу")
            }
            isImporting.value = false
        }
    }

    class Factory(
        private val repository: MangaRepository,
        private val settingsRepository: SettingsRepository,
        private val downloadManager: DownloadManager
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return MainMenuViewModel(repository, settingsRepository, downloadManager) as T
        }
    }
}
