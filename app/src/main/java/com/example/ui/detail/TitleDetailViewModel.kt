package com.example.ui.detail

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.local.ChapterEntity
import com.example.data.local.MangaTitleEntity
import com.example.data.model.ReadingStatus
import com.example.data.preferences.SettingsRepository
import com.example.data.repository.MangaRepository
import com.example.util.NaturalOrderComparator
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class TitleDetailUiState(
    val title: MangaTitleEntity? = null,
    val chapters: List<ChapterEntity> = emptyList(),
    val continueChapter: ChapterEntity? = null,
    val isLoading: Boolean = true,
    val isImportingChapter: Boolean = false
)

class TitleDetailViewModel(
    private val titleId: Long,
    private val repository: MangaRepository,
    private val settingsRepository: SettingsRepository
) : ViewModel() {

    private val isImportingChapter = MutableStateFlow(false)
    private val _events = MutableSharedFlow<String>()
    val events = _events.asSharedFlow()

    val uiState: StateFlow<TitleDetailUiState> = combine(
        repository.observeTitleWithChapters(titleId),
        isImportingChapter
    ) { titleWithChapters, importing ->
        if (titleWithChapters == null) {
            TitleDetailUiState(isLoading = false, isImportingChapter = importing)
        } else {
            val sortedChapters = titleWithChapters.chapters.sortedWith { a, b ->
                val numCmp = a.chapterNumber.compareTo(b.chapterNumber)
                if (numCmp != 0) numCmp else NaturalOrderComparator.compare(a.name, b.name)
            }
            val title = titleWithChapters.title
            val resumeChapter = sortedChapters.firstOrNull { it.id == title.lastReadChapterId }
                ?: sortedChapters.firstOrNull { !it.isRead }
                ?: sortedChapters.firstOrNull()

            TitleDetailUiState(
                title = title,
                chapters = sortedChapters,
                continueChapter = resumeChapter,
                isLoading = false,
                isImportingChapter = importing
            )
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = TitleDetailUiState()
    )

    fun updateStatus(status: ReadingStatus) {
        viewModelScope.launch {
            repository.updateTitleStatus(titleId, status)
        }
    }

    fun updateMetadata(
        name: String,
        description: String,
        genres: String,
        status: ReadingStatus
    ) {
        viewModelScope.launch {
            repository.updateTitleMetadata(titleId, name, description, genres, status)
            _events.emit("Изменения сохранены")
        }
    }

    fun toggleChapterRead(chapter: ChapterEntity) {
        viewModelScope.launch {
            repository.toggleChapterRead(chapter.id, !chapter.isRead)
        }
    }

    fun deleteChapter(chapter: ChapterEntity) {
        viewModelScope.launch {
            repository.deleteChapter(chapter)
            _events.emit("Глава удалена")
        }
    }

    fun deleteTitle(onDeleted: () -> Unit) {
        viewModelScope.launch {
            repository.deleteTitle(titleId)
            onDeleted()
        }
    }

    fun importArchiveAsChapter(uri: Uri) {
        viewModelScope.launch {
            isImportingChapter.value = true
            val storageUri = settingsRepository.settingsFlow.first().storageFolderUri
            val result = repository.prepareArchiveImport(uri, storageUri)
            result.onSuccess { imported ->
                repository.saveImportedChapterToExistingTitle(
                    titleId = titleId,
                    chapterName = imported.suggestedChapterName,
                    imported = imported
                )
                _events.emit("Глава «${imported.suggestedChapterName}» добавлена")
            }.onFailure { err ->
                _events.emit(err.message ?: "Ошибка импорта архива")
            }
            isImportingChapter.value = false
        }
    }

    fun importFolderAsChapter(uri: Uri) {
        viewModelScope.launch {
            isImportingChapter.value = true
            val result = repository.prepareFolderImport(uri)
            result.onSuccess { imported ->
                repository.saveImportedChapterToExistingTitle(
                    titleId = titleId,
                    chapterName = imported.suggestedChapterName,
                    imported = imported
                )
                _events.emit("Глава «${imported.suggestedChapterName}» добавлена")
            }.onFailure { err ->
                _events.emit(err.message ?: "Ошибка импорта папки")
            }
            isImportingChapter.value = false
        }
    }

    class Factory(
        private val titleId: Long,
        private val repository: MangaRepository,
        private val settingsRepository: SettingsRepository
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return TitleDetailViewModel(titleId, repository, settingsRepository) as T
        }
    }
}
