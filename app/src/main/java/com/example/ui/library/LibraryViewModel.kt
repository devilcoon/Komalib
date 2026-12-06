package com.example.ui.library

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.local.MangaTitleWithChapters
import com.example.data.model.LibraryViewStyle
import com.example.data.model.ReadingStatus
import com.example.data.model.SortOption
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
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class LibraryUiState(
    val items: List<MangaTitleWithChapters> = emptyList(),
    val totalCount: Int = 0,
    val searchQuery: String = "",
    val selectedStatus: ReadingStatus? = null,
    val sortOption: SortOption = SortOption.DATE_ADDED_DESC,
    val viewStyle: LibraryViewStyle = LibraryViewStyle.CARTRIDGE,
    val isImporting: Boolean = false,
    val pendingImport: ImportedChapterData? = null
)

class LibraryViewModel(
    private val repository: MangaRepository,
    private val settingsRepository: SettingsRepository
) : ViewModel() {

    private val searchQuery = MutableStateFlow("")
    private val selectedStatus = MutableStateFlow<ReadingStatus?>(null)
    private val sortOption = MutableStateFlow(SortOption.DATE_ADDED_DESC)
    private val isImporting = MutableStateFlow(false)
    private val pendingImport = MutableStateFlow<ImportedChapterData?>(null)

    private val _events = MutableSharedFlow<String>()
    val events = _events.asSharedFlow()

    val uiState: StateFlow<LibraryUiState> = combine(
        repository.allTitlesWithChapters,
        searchQuery,
        selectedStatus,
        sortOption,
        combine(
            isImporting,
            pendingImport,
            settingsRepository.settingsFlow.map { it.libraryViewStyle }
        ) { loading, pending, style -> Triple(loading, pending, style) }
    ) { allItems, query, status, sort, (loading, pending, style) ->
        val filtered = allItems.filter { item ->
            val matchesQuery = query.isBlank() ||
                item.title.title.contains(query.trim(), ignoreCase = true) ||
                item.title.genres.contains(query.trim(), ignoreCase = true)
            val matchesStatus = status == null || item.title.status == status
            matchesQuery && matchesStatus
        }

        val sorted = when (sort) {
            SortOption.DATE_ADDED_DESC -> filtered.sortedByDescending { it.title.addedAt }
            SortOption.DATE_ADDED_ASC -> filtered.sortedBy { it.title.addedAt }
            SortOption.TITLE_ASC -> filtered.sortedBy { it.title.title.lowercase() }
            SortOption.TITLE_DESC -> filtered.sortedByDescending { it.title.title.lowercase() }
        }

        LibraryUiState(
            items = sorted,
            totalCount = allItems.size,
            searchQuery = query,
            selectedStatus = status,
            sortOption = sort,
            viewStyle = style,
            isImporting = loading,
            pendingImport = pending
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = LibraryUiState()
    )

    fun onSearchQueryChange(query: String) {
        searchQuery.value = query
    }

    fun onStatusFilterSelected(status: ReadingStatus?) {
        selectedStatus.value = status
    }

    fun onSortOptionSelected(option: SortOption) {
        sortOption.value = option
    }

    fun updateTitleStatus(titleId: Long, status: ReadingStatus) {
        viewModelScope.launch {
            repository.updateTitleStatus(titleId, status)
        }
    }

    fun deleteTitle(titleId: Long) {
        viewModelScope.launch {
            repository.deleteTitle(titleId)
            _events.emit("Тайтл удалён из библиотеки")
        }
    }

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
        private val settingsRepository: SettingsRepository
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return LibraryViewModel(repository, settingsRepository) as T
        }
    }
}
