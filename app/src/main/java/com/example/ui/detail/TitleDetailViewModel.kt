package com.example.ui.detail

import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.download.DownloadManager
import com.example.data.local.ChapterEntity
import com.example.data.local.DownloadTaskEntity
import com.example.data.local.MangaTitleEntity
import com.example.data.model.ReadingStatus
import com.example.data.network.toReadableSourceError
import com.example.data.palette.CoverColors
import com.example.data.palette.CoverPaletteManager
import com.example.data.preferences.SettingsRepository
import com.example.data.repository.MangaRepository
import com.example.data.sources.SourceChapter
import com.example.data.sources.SourceMangaDetails
import com.example.data.sources.SourceRegistry
import com.example.util.NaturalOrderComparator
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class TitleDetailUiState(
    val title: MangaTitleEntity? = null,
    val chapters: List<ChapterEntity> = emptyList(),
    val continueChapter: ChapterEntity? = null,
    val isOnlineTitle: Boolean = false,
    val tasksByChapterUrl: Map<String, DownloadTaskEntity> = emptyMap(),
    val isRefreshingChapters: Boolean = false,
    val isBackgroundRefreshing: Boolean = false,
    val coverColors: CoverColors? = null,
    val blurredCoverBitmap: Bitmap? = null,
    val dynamicCoverColorsEnabled: Boolean = true,
    val blurredCoverBackgroundEnabled: Boolean = true,
    val isLoading: Boolean = true,
    val isImportingChapter: Boolean = false
)

@OptIn(ExperimentalCoroutinesApi::class)
class TitleDetailViewModel(
    private val titleId: Long,
    private val repository: MangaRepository,
    private val settingsRepository: SettingsRepository,
    private val coverPaletteManager: CoverPaletteManager,
    private val sourceRegistry: SourceRegistry? = null,
    private val downloadManager: DownloadManager? = null
) : ViewModel() {

    private val isImportingChapter = MutableStateFlow(false)
    private val isRefreshingChapters = MutableStateFlow(false)
    private val isBackgroundRefreshing = MutableStateFlow(false)
    private val blurredBitmapState = MutableStateFlow<Bitmap?>(null)
    private val _events = MutableSharedFlow<String>()
    val events = _events.asSharedFlow()

    private val titleWithChaptersFlow = repository.observeTitleWithChapters(titleId)

    private val downloadTasksFlow = titleWithChaptersFlow
        .map { it?.title?.let { t -> t.sourceId to t.sourceUrl } }
        .distinctUntilChanged()
        .flatMapLatest { pair ->
            val sourceId = pair?.first
            val titleUrl = pair?.second
            if (downloadManager != null && !sourceId.isNullOrBlank() && !titleUrl.isNullOrBlank()) {
                downloadManager.observeTasksForTitle(sourceId, titleUrl)
            } else {
                flowOf(emptyList())
            }
        }

    private val refreshAndImportFlow = combine(
        isImportingChapter,
        isRefreshingChapters,
        isBackgroundRefreshing,
        downloadTasksFlow
    ) { importing, manualRefreshing, bgRefreshing, tasks ->
        RefreshAndTasksState(
            isImportingChapter = importing,
            isRefreshingChapters = manualRefreshing,
            isBackgroundRefreshing = bgRefreshing,
            tasksByChapterUrl = tasks.associateBy { it.chapterUrl }
        )
    }

    private val appearanceFlow = combine(
        settingsRepository.settingsFlow,
        coverPaletteManager.palettesFlow,
        blurredBitmapState
    ) { settings, palettes, blurredBmp ->
        AppearanceState(
            dynamicCoverColorsEnabled = settings.dynamicCoverColorsEnabled,
            blurredCoverBackgroundEnabled = settings.blurredCoverBackgroundEnabled,
            coverColors = palettes[CoverPaletteManager.localKey(titleId)],
            blurredCoverBitmap = blurredBmp
        )
    }

    init {
        viewModelScope.launch {
            titleWithChaptersFlow
                .mapNotNull { it?.title?.coverUri }
                .distinctUntilChanged()
                .collect { coverUri ->
                    coverPaletteManager.requestExtraction(
                        titleKey = CoverPaletteManager.localKey(titleId),
                        coverUri = coverUri
                    )
                    if (android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.S) {
                        blurredBitmapState.value = coverPaletteManager.getOrCreateBlurredBackdrop(coverUri)
                    }
                }
        }

        viewModelScope.launch {
            val initialTitle = titleWithChaptersFlow
                .mapNotNull { it?.title }
                .firstOrNull { !it.sourceId.isNullOrBlank() && !it.sourceUrl.isNullOrBlank() }
            if (initialTitle != null) {
                refreshOnlineChapters(userInitiated = false)
            }
        }
    }

    val uiState: StateFlow<TitleDetailUiState> = combine(
        titleWithChaptersFlow,
        refreshAndImportFlow,
        appearanceFlow
    ) { titleWithChapters, extra, appearance ->
        if (titleWithChapters == null) {
            TitleDetailUiState(
                dynamicCoverColorsEnabled = appearance.dynamicCoverColorsEnabled,
                blurredCoverBackgroundEnabled = appearance.blurredCoverBackgroundEnabled,
                isLoading = false,
                isImportingChapter = extra.isImportingChapter
            )
        } else {
            val title = titleWithChapters.title
            val isOnline = !title.sourceId.isNullOrBlank() && !title.sourceUrl.isNullOrBlank()
            val sortedChapters = titleWithChapters.chapters.sortedWith { a, b ->
                if (isOnline) {
                    val orderCmp = a.sortOrder.compareTo(b.sortOrder)
                    if (orderCmp != 0) return@sortedWith orderCmp
                }
                val numCmp = a.chapterNumber.compareTo(b.chapterNumber)
                if (numCmp != 0) numCmp else NaturalOrderComparator.compare(a.name, b.name)
            }
            val resumeChapter = sortedChapters.firstOrNull { it.id == title.lastReadChapterId }
                ?: sortedChapters.firstOrNull { !it.isRead }
                ?: sortedChapters.firstOrNull()

            TitleDetailUiState(
                title = title,
                chapters = sortedChapters,
                continueChapter = resumeChapter,
                isOnlineTitle = isOnline,
                tasksByChapterUrl = extra.tasksByChapterUrl,
                isRefreshingChapters = extra.isRefreshingChapters,
                isBackgroundRefreshing = extra.isBackgroundRefreshing,
                coverColors = appearance.coverColors,
                blurredCoverBitmap = appearance.blurredCoverBitmap,
                dynamicCoverColorsEnabled = appearance.dynamicCoverColorsEnabled,
                blurredCoverBackgroundEnabled = appearance.blurredCoverBackgroundEnabled,
                isLoading = false,
                isImportingChapter = extra.isImportingChapter
            )
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = TitleDetailUiState()
    )

    fun refreshOnlineChapters(userInitiated: Boolean = true) {
        viewModelScope.launch {
            val title = titleWithChaptersFlow.firstOrNull()?.title ?: return@launch
            val sourceId = title.sourceId ?: return@launch
            val titleUrl = title.sourceUrl ?: return@launch
            val source = sourceRegistry?.getById(sourceId) ?: return@launch

            if (userInitiated) {
                isRefreshingChapters.value = true
            } else {
                isBackgroundRefreshing.value = true
            }

            runCatching {
                val remoteChapters = source.getChapters(titleUrl)
                repository.syncOnlineChapters(
                    titleId = title.id,
                    sourceId = sourceId,
                    titleUrl = titleUrl,
                    remoteChapters = remoteChapters
                )
            }.onSuccess { addedCount ->
                if (userInitiated) {
                    val msg = if (addedCount > 0) {
                        "Добавлено новых глав: $addedCount"
                    } else {
                        "Список глав актуален"
                    }
                    _events.emit(msg)
                }
            }.onFailure { err ->
                if (userInitiated) {
                    _events.emit(err.toReadableSourceError())
                }
            }

            isRefreshingChapters.value = false
            isBackgroundRefreshing.value = false
        }
    }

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

    fun deleteChapterDownload(chapter: ChapterEntity) {
        viewModelScope.launch {
            val title = titleWithChaptersFlow.firstOrNull()?.title
            repository.deleteChapterDownload(chapter)
            val sourceId = title?.sourceId
            val chapterUrl = chapter.sourceChapterUrl
            if (downloadManager != null && !sourceId.isNullOrBlank() && !chapterUrl.isNullOrBlank()) {
                downloadManager.clearTasksForChapter(sourceId, chapterUrl)
            }
            _events.emit("Загрузка главы удалена")
        }
    }

    fun downloadChapter(chapter: ChapterEntity) {
        val state = uiState.value
        val title = state.title ?: return
        val sourceId = title.sourceId ?: return
        val titleUrl = title.sourceUrl ?: return
        val chapterUrl = chapter.sourceChapterUrl ?: return
        val dm = downloadManager ?: return

        viewModelScope.launch {
            dm.enqueueChapter(
                sourceId = sourceId,
                titleUrl = titleUrl,
                details = buildSourceDetails(title),
                chapter = SourceChapter(
                    name = chapter.name,
                    url = chapterUrl,
                    number = chapter.chapterNumber,
                    date = chapter.releaseDate
                )
            )
            _events.emit("Глава «${chapter.name}» добавлена в очередь")
        }
    }

    fun downloadAllChapters() {
        val state = uiState.value
        val targets = state.chapters.filter { !it.downloaded && !it.sourceChapterUrl.isNullOrBlank() }
        enqueueBatchChapters(targets, emptyMessage = "Все главы уже скачаны")
    }

    fun downloadUnreadChapters() {
        val state = uiState.value
        val targets = state.chapters.filter { !it.downloaded && !it.isRead && !it.sourceChapterUrl.isNullOrBlank() }
        enqueueBatchChapters(targets, emptyMessage = "Все непрочитанные главы уже скачаны")
    }

    private fun enqueueBatchChapters(targets: List<ChapterEntity>, emptyMessage: String) {
        val state = uiState.value
        val title = state.title ?: return
        val sourceId = title.sourceId ?: return
        val titleUrl = title.sourceUrl ?: return
        val dm = downloadManager ?: return

        viewModelScope.launch {
            if (targets.isEmpty()) {
                _events.emit(emptyMessage)
                return@launch
            }
            val details = buildSourceDetails(title)
            val sourceChapters = targets.mapNotNull { ch ->
                val url = ch.sourceChapterUrl ?: return@mapNotNull null
                SourceChapter(
                    name = ch.name,
                    url = url,
                    number = ch.chapterNumber,
                    date = ch.releaseDate
                )
            }
            dm.enqueueAllChapters(sourceId, titleUrl, details, sourceChapters)
            _events.emit("В очередь добавлено глав: ${sourceChapters.size}")
        }
    }

    fun pauseDownload(taskId: Long) {
        viewModelScope.launch { downloadManager?.pauseTask(taskId) }
    }

    fun resumeDownload(taskId: Long) {
        viewModelScope.launch { downloadManager?.resumeTask(taskId) }
    }

    fun cancelDownload(taskId: Long) {
        viewModelScope.launch { downloadManager?.cancelTask(taskId) }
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

    private fun buildSourceDetails(title: MangaTitleEntity): SourceMangaDetails {
        return SourceMangaDetails(
            title = title.title,
            description = title.description,
            genres = title.genres.split(',').map { it.trim() }.filter { it.isNotEmpty() },
            coverUrl = title.coverUri
        )
    }

    private data class RefreshAndTasksState(
        val isImportingChapter: Boolean,
        val isRefreshingChapters: Boolean,
        val isBackgroundRefreshing: Boolean,
        val tasksByChapterUrl: Map<String, DownloadTaskEntity>
    )

    private data class AppearanceState(
        val dynamicCoverColorsEnabled: Boolean,
        val blurredCoverBackgroundEnabled: Boolean,
        val coverColors: CoverColors?,
        val blurredCoverBitmap: Bitmap?
    )

    class Factory(
        private val titleId: Long,
        private val repository: MangaRepository,
        private val settingsRepository: SettingsRepository,
        private val coverPaletteManager: CoverPaletteManager,
        private val sourceRegistry: SourceRegistry? = null,
        private val downloadManager: DownloadManager? = null
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return TitleDetailViewModel(
                titleId = titleId,
                repository = repository,
                settingsRepository = settingsRepository,
                coverPaletteManager = coverPaletteManager,
                sourceRegistry = sourceRegistry,
                downloadManager = downloadManager
            ) as T
        }
    }
}
