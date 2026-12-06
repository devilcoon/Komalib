package com.example.ui.reader

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.local.ChapterEntity
import com.example.data.local.ChapterPageEntity
import com.example.data.local.MangaTitleEntity
import com.example.data.model.ReaderMode
import com.example.data.model.ReadingDirection
import com.example.data.preferences.SettingsRepository
import com.example.data.repository.MangaRepository
import com.example.util.NaturalOrderComparator
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ReaderUiState(
    val title: MangaTitleEntity? = null,
    val chapter: ChapterEntity? = null,
    val pages: List<ChapterPageEntity> = emptyList(),
    val currentPage: Int = 0,
    val readerMode: ReaderMode = ReaderMode.VERTICAL_STRIP,
    val readingDirection: ReadingDirection = ReadingDirection.LTR,
    val prevChapterId: Long? = null,
    val nextChapterId: Long? = null,
    val isLoading: Boolean = true
)

class ReaderViewModel(
    private val initialChapterId: Long,
    private val repository: MangaRepository,
    private val settingsRepository: SettingsRepository
) : ViewModel() {

    private val persistScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _uiState = MutableStateFlow(ReaderUiState())
    val uiState: StateFlow<ReaderUiState> = _uiState.asStateFlow()

    private val activeChapterId = MutableStateFlow(initialChapterId)

    init {
        viewModelScope.launch {
            val settings = settingsRepository.settingsFlow.first()
            _uiState.update {
                it.copy(
                    readerMode = settings.defaultReaderMode,
                    readingDirection = settings.defaultReadingDirection
                )
            }
            loadChapter(initialChapterId)
        }
    }

    fun loadChapter(chapterId: Long) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true) }
            activeChapterId.value = chapterId

            val chapter = repository.getChapterById(chapterId)
            if (chapter == null) {
                _uiState.update { it.copy(isLoading = false) }
                return@launch
            }

            val titleWithChapters = repository.observeTitleWithChapters(chapter.titleId).first()
            val sortedChapters = titleWithChapters?.chapters?.sortedWith { a, b ->
                val numCmp = a.chapterNumber.compareTo(b.chapterNumber)
                if (numCmp != 0) numCmp else NaturalOrderComparator.compare(a.name, b.name)
            }.orEmpty()

            val currentIndex = sortedChapters.indexOfFirst { it.id == chapterId }
            val prevId = if (currentIndex > 0) sortedChapters[currentIndex - 1].id else null
            val nextId = if (currentIndex in 0 until sortedChapters.lastIndex) {
                sortedChapters[currentIndex + 1].id
            } else null

            val pages = repository.observePagesForChapter(chapterId).first()
            val startPage = chapter.lastReadPage.coerceIn(0, (pages.size - 1).coerceAtLeast(0))

            _uiState.update {
                it.copy(
                    title = titleWithChapters?.title,
                    chapter = chapter,
                    pages = pages,
                    currentPage = startPage,
                    prevChapterId = prevId,
                    nextChapterId = nextId,
                    isLoading = false
                )
            }

            repository.updateReadingProgress(
                titleId = chapter.titleId,
                chapterId = chapter.id,
                pageIndex = startPage,
                totalPages = pages.size
            )
        }
    }

    fun onPageChanged(pageIndex: Int) {
        val state = _uiState.value
        val pagesCount = state.pages.size
        if (pagesCount == 0) return
        val clamped = pageIndex.coerceIn(0, pagesCount - 1)
        if (clamped == state.currentPage) return

        _uiState.update { it.copy(currentPage = clamped) }
        val chapter = state.chapter ?: return
        persistScope.launch {
            repository.updateReadingProgress(
                titleId = chapter.titleId,
                chapterId = chapter.id,
                pageIndex = clamped,
                totalPages = pagesCount
            )
        }
    }

    fun persistCurrentProgressSyncSafe() {
        val state = _uiState.value
        val chapter = state.chapter ?: return
        val pagesCount = state.pages.size
        if (pagesCount == 0) return
        persistScope.launch {
            repository.updateReadingProgress(
                titleId = chapter.titleId,
                chapterId = chapter.id,
                pageIndex = state.currentPage,
                totalPages = pagesCount
            )
        }
    }

    fun toggleReaderMode() {
        _uiState.update {
            val next = if (it.readerMode == ReaderMode.VERTICAL_STRIP) {
                ReaderMode.PAGED
            } else {
                ReaderMode.VERTICAL_STRIP
            }
            it.copy(readerMode = next)
        }
    }

    fun setReaderMode(mode: ReaderMode) {
        _uiState.update { it.copy(readerMode = mode) }
    }

    fun toggleReadingDirection() {
        _uiState.update {
            val next = if (it.readingDirection == ReadingDirection.LTR) {
                ReadingDirection.RTL
            } else {
                ReadingDirection.LTR
            }
            it.copy(readingDirection = next)
        }
    }

    fun setReadingDirection(direction: ReadingDirection) {
        _uiState.update { it.copy(readingDirection = direction) }
    }

    class Factory(
        private val chapterId: Long,
        private val repository: MangaRepository,
        private val settingsRepository: SettingsRepository
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return ReaderViewModel(chapterId, repository, settingsRepository) as T
        }
    }
}
