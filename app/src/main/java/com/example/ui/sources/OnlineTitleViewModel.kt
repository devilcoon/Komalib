package com.example.ui.sources

import android.graphics.Bitmap
import android.os.Build
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.download.DownloadManager
import com.example.data.local.DownloadTaskEntity
import com.example.data.local.OnlineChapterProgressEntity
import com.example.data.network.ChapterNotFoundException
import com.example.data.network.NetworkClient
import com.example.data.network.toReadableSourceError
import com.example.data.network.webViewRecoveryUrl
import com.example.data.palette.CoverColors
import com.example.data.palette.CoverPaletteManager
import com.example.data.preferences.SettingsRepository
import com.example.data.repository.MangaRepository
import com.example.data.sources.MangaSource
import com.example.data.sources.OnlineReaderSeed
import com.example.data.sources.OnlineReaderSessionCache
import com.example.data.sources.SourceChapter
import com.example.data.sources.SourceMangaDetails
import com.example.data.sources.SourceRegistry
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class ChapterReadErrorState(
    val chapter: SourceChapter,
    val message: String,
    val webViewUrl: String?
)

data class OnlineTitleUiState(
    val sourceName: String = "",
    val details: SourceMangaDetails? = null,
    val chapters: List<SourceChapter> = emptyList(),
    val isInLibrary: Boolean = false,
    val localTitleId: Long? = null,
    val downloadedChapterUrls: Set<String> = emptySet(),
    val progressByChapterUrl: Map<String, OnlineChapterProgressEntity> = emptyMap(),
    val tasksByChapterUrl: Map<String, DownloadTaskEntity> = emptyMap(),
    val allTasks: List<DownloadTaskEntity> = emptyList(),
    val coverColors: CoverColors? = null,
    val blurredCoverBitmap: Bitmap? = null,
    val dynamicCoverColorsEnabled: Boolean = true,
    val blurredCoverBackgroundEnabled: Boolean = true,
    val isLoading: Boolean = true,
    val openingChapterUrl: String? = null,
    val chapterReadError: ChapterReadErrorState? = null,
    val errorMessage: String? = null,
    val errorWebViewUrl: String? = null
)

class OnlineTitleViewModel(
    private val sourceId: String,
    private val titleUrl: String,
    sourceRegistry: SourceRegistry,
    private val mangaRepository: MangaRepository,
    private val downloadManager: DownloadManager,
    private val networkClient: NetworkClient,
    private val onlineReaderSessionCache: OnlineReaderSessionCache,
    private val settingsRepository: SettingsRepository,
    private val coverPaletteManager: CoverPaletteManager
) : ViewModel() {

    private val source: MangaSource? = sourceRegistry.getById(sourceId)
    private val paletteKey = CoverPaletteManager.onlineKey(sourceId, titleUrl)

    private val detailsState = MutableStateFlow<SourceMangaDetails?>(null)
    private val chaptersState = MutableStateFlow<List<SourceChapter>>(emptyList())
    private val loadingState = MutableStateFlow(true)
    private val errorState = MutableStateFlow<String?>(null)
    private val errorWebViewUrlState = MutableStateFlow<String?>(null)
    private val openingChapterUrlState = MutableStateFlow<String?>(null)
    private val chapterReadErrorState = MutableStateFlow<ChapterReadErrorState?>(null)
    private val blurredBitmapState = MutableStateFlow<Bitmap?>(null)

    private val _events = MutableSharedFlow<String>()
    val events = _events.asSharedFlow()

    private val coreFlow = combine(
        detailsState,
        chaptersState,
        loadingState,
        errorState,
        errorWebViewUrlState
    ) { d, c, l, e, w -> CoreLoadState(d, c, l, e, w) }

    private val progressAndTasksFlow = combine(
        mangaRepository.observeTitleBySource(sourceId, titleUrl),
        mangaRepository.observeDownloadedChapterUrls(sourceId, titleUrl),
        mangaRepository.observeOnlineChapterProgress(sourceId, titleUrl),
        downloadManager.observeTasksForTitle(sourceId, titleUrl),
        downloadManager.observeAllTasks()
    ) { localTitle, downloadedUrls, progressList, titleTasks, allTasks ->
        LocalDataState(
            localTitleId = localTitle?.takeIf { it.isInLibrary }?.id,
            isInLibrary = localTitle?.isInLibrary == true,
            downloadedUrls = downloadedUrls.toSet(),
            progressByUrl = progressList.associateBy { it.chapterUrl },
            tasksByUrl = titleTasks.associateBy { it.chapterUrl },
            allTasks = allTasks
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
            coverColors = palettes[paletteKey],
            blurredCoverBitmap = blurredBmp
        )
    }

    val uiState: StateFlow<OnlineTitleUiState> = combine(
        coreFlow,
        progressAndTasksFlow,
        openingChapterUrlState,
        chapterReadErrorState,
        appearanceFlow
    ) { core, localData, openingUrl, readError, appearance ->
        OnlineTitleUiState(
            sourceName = source?.name ?: sourceId,
            details = core.details,
            chapters = core.chapters,
            isInLibrary = localData.isInLibrary,
            localTitleId = localData.localTitleId,
            downloadedChapterUrls = localData.downloadedUrls,
            progressByChapterUrl = localData.progressByUrl,
            tasksByChapterUrl = localData.tasksByUrl,
            allTasks = localData.allTasks,
            coverColors = appearance.coverColors,
            blurredCoverBitmap = appearance.blurredCoverBitmap,
            dynamicCoverColorsEnabled = appearance.dynamicCoverColorsEnabled,
            blurredCoverBackgroundEnabled = appearance.blurredCoverBackgroundEnabled,
            isLoading = core.isLoading,
            openingChapterUrl = openingUrl,
            chapterReadError = readError,
            errorMessage = core.errorMessage,
            errorWebViewUrl = core.errorWebViewUrl
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = OnlineTitleUiState(sourceName = source?.name ?: sourceId)
    )

    init {
        load()
    }

    fun load() {
        val activeSource = source ?: run {
            loadingState.value = false
            errorState.value = "Источник не найден"
            errorWebViewUrlState.value = null
            return
        }

        viewModelScope.launch {
            loadingState.value = true
            errorState.value = null
            errorWebViewUrlState.value = null
            runCatching {
                coroutineScope {
                    val d = async { activeSource.getDetails(titleUrl) }
                    val c = async { activeSource.getChapters(titleUrl) }
                    d.await() to c.await()
                }
            }.onSuccess { (details, chapters) ->
                detailsState.value = details
                chaptersState.value = chapters
                loadingState.value = false
                if (!details.coverUrl.isNullOrBlank()) {
                    coverPaletteManager.requestExtraction(
                        titleKey = paletteKey,
                        coverUri = details.coverUrl,
                        sourceBaseUrl = activeSource.baseUrl
                    )
                    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
                        blurredBitmapState.value = coverPaletteManager.getOrCreateBlurredBackdrop(
                            coverUri = details.coverUrl,
                            sourceBaseUrl = activeSource.baseUrl
                        )
                    }
                }
                runCatching {
                    mangaRepository.ensureOnlineTitleVisited(
                        sourceId = sourceId,
                        titleUrl = titleUrl,
                        titleName = details.title,
                        description = details.description,
                        genres = details.genres.joinToString(", "),
                        coverUrl = details.coverUrl
                    )
                }
            }.onFailure { err ->
                loadingState.value = false
                errorState.value = err.toReadableSourceError()
                errorWebViewUrlState.value = err.webViewRecoveryUrl()?.first
            }
        }
    }

    fun openChapter(
        chapter: SourceChapter,
        onOpenLocalChapter: (Long) -> Unit,
        onOpenOnlineChapter: (String, String, String) -> Unit
    ) {
        if (openingChapterUrlState.value != null) return
        val activeSource = source ?: return

        viewModelScope.launch {
            val downloaded = mangaRepository.getDownloadedChapter(sourceId, titleUrl, chapter.url)
            if (downloaded != null) {
                onOpenLocalChapter(downloaded.id)
                return@launch
            }

            openingChapterUrlState.value = chapter.url
            chapterReadErrorState.value = null
            runCatching {
                val pages = activeSource.getPages(chapter.url)
                if (pages.isEmpty()) {
                    throw ChapterNotFoundException("Глава недоступна")
                }
                pages
            }.onSuccess { pages ->
                onlineReaderSessionCache.put(
                    OnlineReaderSeed(
                        sourceId = sourceId,
                        titleUrl = titleUrl,
                        details = detailsState.value,
                        chapters = chaptersState.value,
                        initialChapterUrl = chapter.url,
                        preloadedPageUrls = pages
                    )
                )
                openingChapterUrlState.value = null
                onOpenOnlineChapter(sourceId, titleUrl, chapter.url)
            }.onFailure { err ->
                openingChapterUrlState.value = null
                chapterReadErrorState.value = ChapterReadErrorState(
                    chapter = chapter,
                    message = err.toReadableSourceError(),
                    webViewUrl = err.webViewRecoveryUrl()?.first
                )
            }
        }
    }

    fun dismissChapterReadError() {
        chapterReadErrorState.value = null
    }

    fun openChapterErrorInWebView(
        onOpenLocalChapter: (Long) -> Unit,
        onOpenOnlineChapter: (String, String, String) -> Unit
    ) {
        val err = chapterReadErrorState.value ?: return
        val targetUrl = err.webViewUrl ?: err.chapter.url
        chapterReadErrorState.value = null
        viewModelScope.launch {
            val completed = networkClient.openInWebView(url = targetUrl, sourceId = sourceId)
            if (completed) {
                openChapter(err.chapter, onOpenLocalChapter, onOpenOnlineChapter)
            }
        }
    }

    fun openInWebView() {
        val targetUrl = errorWebViewUrlState.value ?: titleUrl
        viewModelScope.launch {
            val completed = networkClient.openInWebView(url = targetUrl, sourceId = sourceId)
            if (completed) {
                load()
            }
        }
    }

    fun addToLibrary() {
        val details = detailsState.value ?: return
        val chapters = chaptersState.value
        viewModelScope.launch {
            runCatching {
                mangaRepository.ensureOnlineTitleInLibrary(
                    sourceId = sourceId,
                    titleUrl = titleUrl,
                    titleName = details.title,
                    description = details.description,
                    genres = details.genres.joinToString(", "),
                    coverUrl = details.coverUrl,
                    chapters = chapters
                )
            }.onSuccess {
                _events.emit("Тайтл добавлен в библиотеку")
            }.onFailure { err ->
                _events.emit(err.toReadableSourceError())
            }
        }
    }

    fun downloadChapter(chapter: SourceChapter) {
        val details = detailsState.value ?: return
        viewModelScope.launch {
            downloadManager.enqueueChapter(sourceId, titleUrl, details, chapter)
            _events.emit("Глава «${chapter.name}» добавлена в очередь")
        }
    }

    fun downloadAllChapters() {
        val details = detailsState.value ?: return
        val chapters = chaptersState.value
        if (chapters.isEmpty()) return
        viewModelScope.launch {
            downloadManager.enqueueAllChapters(sourceId, titleUrl, details, chapters)
            _events.emit("Главы добавлены в очередь загрузок")
        }
    }

    fun pauseDownload(taskId: Long) {
        viewModelScope.launch { downloadManager.pauseTask(taskId) }
    }

    fun resumeDownload(taskId: Long) {
        viewModelScope.launch { downloadManager.resumeTask(taskId) }
    }

    fun cancelDownload(taskId: Long) {
        viewModelScope.launch { downloadManager.cancelTask(taskId) }
    }

    fun clearFinishedDownloads() {
        viewModelScope.launch { downloadManager.clearFinishedTasks() }
    }

    private data class CoreLoadState(
        val details: SourceMangaDetails?,
        val chapters: List<SourceChapter>,
        val isLoading: Boolean,
        val errorMessage: String?,
        val errorWebViewUrl: String?
    )

    private data class LocalDataState(
        val localTitleId: Long?,
        val isInLibrary: Boolean,
        val downloadedUrls: Set<String>,
        val progressByUrl: Map<String, OnlineChapterProgressEntity>,
        val tasksByUrl: Map<String, DownloadTaskEntity>,
        val allTasks: List<DownloadTaskEntity>
    )

    private data class AppearanceState(
        val dynamicCoverColorsEnabled: Boolean,
        val blurredCoverBackgroundEnabled: Boolean,
        val coverColors: CoverColors?,
        val blurredCoverBitmap: Bitmap?
    )

    class Factory(
        private val sourceId: String,
        private val titleUrl: String,
        private val sourceRegistry: SourceRegistry,
        private val mangaRepository: MangaRepository,
        private val downloadManager: DownloadManager,
        private val networkClient: NetworkClient,
        private val onlineReaderSessionCache: OnlineReaderSessionCache,
        private val settingsRepository: SettingsRepository,
        private val coverPaletteManager: CoverPaletteManager
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return OnlineTitleViewModel(
                sourceId = sourceId,
                titleUrl = titleUrl,
                sourceRegistry = sourceRegistry,
                mangaRepository = mangaRepository,
                downloadManager = downloadManager,
                networkClient = networkClient,
                onlineReaderSessionCache = onlineReaderSessionCache,
                settingsRepository = settingsRepository,
                coverPaletteManager = coverPaletteManager
            ) as T
        }
    }
}
