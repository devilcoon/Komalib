package com.example.ui.reader

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.download.DownloadManager
import com.example.data.local.ChapterEntity
import com.example.data.local.ChapterPageEntity
import com.example.data.local.DownloadTaskEntity
import com.example.data.local.MangaTitleEntity
import com.example.data.model.DownloadStatus
import com.example.data.model.ReaderMode
import com.example.data.model.ReadingDirection
import com.example.data.network.ChapterNotFoundException
import com.example.data.network.NetworkClient
import com.example.data.network.toReadableSourceError
import com.example.data.network.webViewRecoveryUrl
import com.example.data.preferences.SettingsRepository
import com.example.data.repository.ChapterClearReward
import com.example.data.repository.MangaRepository
import com.example.data.sources.ComXSource
import com.example.data.sources.MangaSource
import com.example.data.sources.OnlineReaderSessionCache
import com.example.data.sources.SourceChapter
import com.example.data.sources.SourceMangaDetails
import com.example.data.sources.SourceRegistry
import com.example.util.NaturalOrderComparator
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

sealed class ReaderTarget {
    data class Local(val chapterId: Long) : ReaderTarget()
    data class Online(
        val sourceId: String,
        val titleUrl: String,
        val chapterUrl: String
    ) : ReaderTarget()
}

data class ReaderUiState(
    val title: MangaTitleEntity? = null,
    val chapter: ChapterEntity? = null,
    val pages: List<ChapterPageEntity> = emptyList(),
    val currentPage: Int = 0,
    val readerMode: ReaderMode = ReaderMode.VERTICAL_STRIP,
    val readingDirection: ReadingDirection = ReadingDirection.LTR,
    val prevChapterId: Long? = null,
    val nextChapterId: Long? = null,
    val isLoading: Boolean = true,
    val isOnlineChapter: Boolean = false,
    val chapterKey: String = "",
    val onlineTitleName: String = "",
    val onlineChapterName: String = "",
    val chapterNumber: Float = 1f,
    val titleProgress: Float = 0f,
    val minimalHud: Boolean = false,
    val chapterClearBannerEnabled: Boolean = true,
    val activeRewardBanner: ChapterClearReward? = null,
    val sourceBaseUrl: String? = null,
    val userAgent: String? = null,
    val hasPrevOnlineChapter: Boolean = false,
    val hasNextOnlineChapter: Boolean = false,
    val isChapterDownloaded: Boolean = false,
    val chapterDownloadTask: DownloadTaskEntity? = null,
    val errorMessage: String? = null,
    val errorWebViewUrl: String? = null
)

class ReaderViewModel(
    private val initialTarget: ReaderTarget,
    private val repository: MangaRepository,
    private val settingsRepository: SettingsRepository,
    private val sourceRegistry: SourceRegistry? = null,
    private val networkClient: NetworkClient? = null,
    private val downloadManager: DownloadManager? = null,
    private val onlineReaderSessionCache: OnlineReaderSessionCache? = null
) : ViewModel() {

    private val persistScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _uiState = MutableStateFlow(ReaderUiState())
    val uiState: StateFlow<ReaderUiState> = _uiState.asStateFlow()

    private val _events = MutableSharedFlow<String>()
    val events = _events.asSharedFlow()

    private var activeOnlineSource: MangaSource? = null
    private var activeOnlineTitleUrl: String? = null
    private var activeOnlineDetails: SourceMangaDetails? = null
    private var activeOnlineChapters: List<SourceChapter> = emptyList()
    private var activeOnlineChapter: SourceChapter? = null
    private var onlineDownloadObserverJob: Job? = null
    private var bannerDismissJob: Job? = null

    init {
        viewModelScope.launch {
            settingsRepository.settingsFlow.collectLatest { settings ->
                _uiState.update {
                    it.copy(
                        minimalHud = settings.minimalReaderHud,
                        chapterClearBannerEnabled = settings.chapterClearBannerEnabled
                    )
                }
            }
        }
        viewModelScope.launch {
            val settings = settingsRepository.settingsFlow.first()
            _uiState.update {
                it.copy(
                    readerMode = settings.defaultReaderMode,
                    readingDirection = settings.defaultReadingDirection,
                    minimalHud = settings.minimalReaderHud,
                    chapterClearBannerEnabled = settings.chapterClearBannerEnabled
                )
            }
            when (initialTarget) {
                is ReaderTarget.Local -> loadChapter(initialTarget.chapterId)
                is ReaderTarget.Online -> loadOnlineChapter(
                    sourceId = initialTarget.sourceId,
                    titleUrl = initialTarget.titleUrl,
                    chapterUrl = initialTarget.chapterUrl
                )
            }
        }
    }

    fun loadChapter(chapterId: Long) {
        onlineDownloadObserverJob?.cancel()
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null, errorWebViewUrl = null) }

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

            val titleProgress = if (sortedChapters.isNotEmpty()) {
                val readCount = sortedChapters.count { it.isRead }
                val effective = maxOf(readCount, if (currentIndex >= 0) currentIndex + 1 else 0)
                (effective.toFloat() / sortedChapters.size.toFloat()).coerceIn(0f, 1f)
            } else 0f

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
                    isLoading = false,
                    isOnlineChapter = false,
                    chapterKey = "local_$chapterId",
                    chapterNumber = chapter.chapterNumber.takeIf { num -> num > 0f }
                        ?: ((currentIndex + 1).coerceAtLeast(1)).toFloat(),
                    titleProgress = titleProgress,
                    sourceBaseUrl = null,
                    userAgent = null,
                    hasPrevOnlineChapter = false,
                    hasNextOnlineChapter = false,
                    errorMessage = null,
                    errorWebViewUrl = null
                )
            }

            val reward = repository.updateReadingProgress(
                titleId = chapter.titleId,
                chapterId = chapter.id,
                pageIndex = startPage,
                totalPages = pages.size
            )
            handleRewardIfPresent(reward)
        }
    }

    fun loadOnlineChapter(
        sourceId: String,
        titleUrl: String,
        chapterUrl: String
    ) {
        val source = sourceRegistry?.getById(sourceId)
        if (source == null) {
            _uiState.update {
                it.copy(
                    isLoading = false,
                    isOnlineChapter = true,
                    errorMessage = "Источник не найден"
                )
            }
            return
        }

        activeOnlineSource = source
        activeOnlineTitleUrl = titleUrl
        observeOnlineDownloadState(sourceId, titleUrl, chapterUrl)

        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isLoading = true,
                    isOnlineChapter = true,
                    chapter = null,
                    pages = emptyList(),
                    chapterKey = "online_${sourceId}_$chapterUrl",
                    sourceBaseUrl = source.baseUrl,
                    userAgent = networkClient?.userAgent,
                    errorMessage = null,
                    errorWebViewUrl = null
                )
            }

            runCatching {
                val seed = onlineReaderSessionCache?.get(sourceId, titleUrl)
                val details = activeOnlineDetails ?: seed?.details
                val existingChapters = activeOnlineChapters.ifEmpty { seed?.chapters.orEmpty() }

                val (resolvedDetails, resolvedChapters, pageUrls) = coroutineScope {
                    val detailsDeferred = if (details == null) {
                        async { source.getDetails(titleUrl) }
                    } else null
                    val chaptersDeferred = if (existingChapters.isEmpty()) {
                        async { source.getChapters(titleUrl) }
                    } else null
                    val preloaded = onlineReaderSessionCache?.consumePreloadedPages(sourceId, titleUrl, chapterUrl)
                    val pagesDeferred = if (preloaded == null) {
                        async { source.getPages(chapterUrl) }
                    } else null

                    Triple(
                        details ?: detailsDeferred?.await(),
                        existingChapters.ifEmpty { chaptersDeferred?.await().orEmpty() },
                        preloaded ?: pagesDeferred?.await().orEmpty()
                    )
                }

                if (pageUrls.isEmpty()) {
                    throw ChapterNotFoundException("Глава недоступна")
                }

                activeOnlineDetails = resolvedDetails
                activeOnlineChapters = resolvedChapters

                val currentIndex = resolvedChapters.indexOfFirst { it.url == chapterUrl }
                val currentChapter = resolvedChapters.getOrNull(currentIndex)
                    ?: SourceChapter(name = "Глава", url = chapterUrl, number = 0f)
                activeOnlineChapter = currentChapter

                val savedProgress = repository.getOnlineChapterProgress(sourceId, chapterUrl)
                val startPage = (savedProgress?.lastReadPage ?: 0)
                    .coerceIn(0, (pageUrls.size - 1).coerceAtLeast(0))

                val pageEntities = pageUrls.mapIndexed { index, url ->
                    ChapterPageEntity(
                        id = (index + 1).toLong(),
                        chapterId = 0L,
                        pageIndex = index,
                        pageLocator = url,
                        fileName = "page_${index + 1}"
                    )
                }

                Triple(currentChapter, currentIndex, Pair(pageEntities, startPage))
            }.onSuccess { (currentChapter, currentIndex, pagesAndStart) ->
                val (pageEntities, startPage) = pagesAndStart
                val hasPrev = currentIndex > 0
                val hasNext = currentIndex in 0 until activeOnlineChapters.lastIndex
                val titleName = activeOnlineDetails?.title.orEmpty()
                val titleProgress = if (activeOnlineChapters.isNotEmpty() && currentIndex >= 0) {
                    ((currentIndex + 1).toFloat() / activeOnlineChapters.size.toFloat()).coerceIn(0f, 1f)
                } else 0f

                _uiState.update {
                    it.copy(
                        pages = pageEntities,
                        currentPage = startPage,
                        isLoading = false,
                        isOnlineChapter = true,
                        chapterKey = "online_${sourceId}_$chapterUrl",
                        onlineTitleName = titleName,
                        onlineChapterName = currentChapter.name,
                        chapterNumber = currentChapter.number.takeIf { num -> num > 0f }
                            ?: ((currentIndex + 1).coerceAtLeast(1)).toFloat(),
                        titleProgress = titleProgress,
                        sourceBaseUrl = source.baseUrl,
                        userAgent = networkClient?.userAgent,
                        hasPrevOnlineChapter = hasPrev,
                        hasNextOnlineChapter = hasNext,
                        errorMessage = null,
                        errorWebViewUrl = null
                    )
                }

                val details = activeOnlineDetails
                persistScope.launch {
                    val reward = repository.updateOnlineReadingProgress(
                        sourceId = sourceId,
                        titleUrl = titleUrl,
                        titleName = details?.title.orEmpty(),
                        titleDescription = details?.description.orEmpty(),
                        titleGenres = details?.genres?.joinToString(", ").orEmpty(),
                        titleCoverUrl = details?.coverUrl,
                        chapterUrl = currentChapter.url,
                        chapterName = currentChapter.name,
                        chapterNumber = currentChapter.number,
                        pageIndex = startPage,
                        totalPages = pageEntities.size
                    )
                    handleRewardIfPresent(reward)
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        isOnlineChapter = true,
                        errorMessage = err.toReadableSourceError(),
                        errorWebViewUrl = err.webViewRecoveryUrl()?.first ?: chapterUrl
                    )
                }
            }
        }
    }

    private fun handleRewardIfPresent(reward: ChapterClearReward?) {
        if (reward == null) return
        if (!_uiState.value.chapterClearBannerEnabled) return
        viewModelScope.launch {
            bannerDismissJob?.cancel()
            _uiState.update { it.copy(activeRewardBanner = reward) }
            bannerDismissJob = launch {
                delay(1500L)
                _uiState.update { it.copy(activeRewardBanner = null) }
            }
        }
    }

    private fun observeOnlineDownloadState(
        sourceId: String,
        titleUrl: String,
        chapterUrl: String
    ) {
        onlineDownloadObserverJob?.cancel()
        val dm = downloadManager ?: return
        onlineDownloadObserverJob = viewModelScope.launch {
            combine(
                repository.observeDownloadedChapterUrls(sourceId, titleUrl),
                dm.observeTasksForTitle(sourceId, titleUrl)
            ) { downloadedUrls, tasks ->
                val isDownloaded = chapterUrl in downloadedUrls
                val task = tasks.firstOrNull { it.chapterUrl == chapterUrl }
                isDownloaded to task
            }.collectLatest { (isDownloaded, task) ->
                _uiState.update {
                    it.copy(
                        isChapterDownloaded = isDownloaded,
                        chapterDownloadTask = task
                    )
                }
            }
        }
    }

    fun retryOnlineLoad() {
        val target = initialTarget as? ReaderTarget.Online ?: return
        val chapterUrl = activeOnlineChapter?.url ?: target.chapterUrl
        loadOnlineChapter(
            sourceId = target.sourceId,
            titleUrl = activeOnlineTitleUrl ?: target.titleUrl,
            chapterUrl = chapterUrl
        )
    }

    fun openInWebViewAndRetry() {
        val target = initialTarget as? ReaderTarget.Online ?: return
        val client = networkClient ?: return
        val url = _uiState.value.errorWebViewUrl ?: activeOnlineChapter?.url ?: target.chapterUrl
        viewModelScope.launch {
            val solved = client.openInWebView(url = url, sourceId = target.sourceId)
            if (solved) {
                retryOnlineLoad()
            }
        }
    }

    fun loadPrevChapter() {
        val state = _uiState.value
        persistCurrentProgressSyncSafe()
        if (!state.isOnlineChapter) {
            state.prevChapterId?.let { loadChapter(it) }
            return
        }
        val target = initialTarget as? ReaderTarget.Online ?: return
        val currentUrl = activeOnlineChapter?.url ?: target.chapterUrl
        val idx = activeOnlineChapters.indexOfFirst { it.url == currentUrl }
        if (idx > 0) {
            loadOnlineChapter(target.sourceId, activeOnlineTitleUrl ?: target.titleUrl, activeOnlineChapters[idx - 1].url)
        }
    }

    fun loadNextChapter() {
        val state = _uiState.value
        persistCurrentProgressSyncSafe()
        if (!state.isOnlineChapter) {
            state.nextChapterId?.let { loadChapter(it) }
            return
        }
        val target = initialTarget as? ReaderTarget.Online ?: return
        val currentUrl = activeOnlineChapter?.url ?: target.chapterUrl
        val idx = activeOnlineChapters.indexOfFirst { it.url == currentUrl }
        if (idx in 0 until activeOnlineChapters.lastIndex) {
            loadOnlineChapter(target.sourceId, activeOnlineTitleUrl ?: target.titleUrl, activeOnlineChapters[idx + 1].url)
        }
    }

    fun downloadCurrentOnlineChapter() {
        val state = _uiState.value
        if (!state.isOnlineChapter || state.isChapterDownloaded) return
        val task = state.chapterDownloadTask
        if (task != null && (task.status == DownloadStatus.QUEUED || task.status == DownloadStatus.DOWNLOADING)) {
            return
        }
        val target = initialTarget as? ReaderTarget.Online ?: return
        val dm = downloadManager ?: return
        val chapter = activeOnlineChapter ?: return
        val details = activeOnlineDetails ?: SourceMangaDetails(
            title = state.onlineTitleName.ifBlank { "Без названия" },
            description = "",
            genres = emptyList(),
            coverUrl = null
        )

        viewModelScope.launch {
            dm.enqueueChapter(
                sourceId = target.sourceId,
                titleUrl = activeOnlineTitleUrl ?: target.titleUrl,
                details = details,
                chapter = chapter
            )
            _events.emit("Глава добавлена в очередь загрузок")
        }
    }

    fun alternateImageUrl(failedUrl: String): String? {
        return (activeOnlineSource as? ComXSource)?.alternateImageUrl(failedUrl)
    }

    fun rememberWorkingHostFromUrl(url: String) {
        (activeOnlineSource as? ComXSource)?.rememberWorkingHostFromUrl(url)
    }

    fun onPageChanged(pageIndex: Int) {
        val state = _uiState.value
        val pagesCount = state.pages.size
        if (pagesCount == 0) return
        val clamped = pageIndex.coerceIn(0, pagesCount - 1)
        if (clamped == state.currentPage) return

        _uiState.update { it.copy(currentPage = clamped) }
        persistPageProgress(state, clamped, pagesCount)
    }

    fun persistCurrentProgressSyncSafe() {
        val state = _uiState.value
        val pagesCount = state.pages.size
        if (pagesCount == 0) return
        persistPageProgress(state, state.currentPage, pagesCount)
    }

    private fun persistPageProgress(state: ReaderUiState, pageIndex: Int, pagesCount: Int) {
        if (!state.isOnlineChapter) {
            val chapter = state.chapter ?: return
            persistScope.launch {
                val reward = repository.updateReadingProgress(
                    titleId = chapter.titleId,
                    chapterId = chapter.id,
                    pageIndex = pageIndex,
                    totalPages = pagesCount
                )
                handleRewardIfPresent(reward)
            }
        } else {
            val target = initialTarget as? ReaderTarget.Online ?: return
            val chapter = activeOnlineChapter ?: return
            val details = activeOnlineDetails
            persistScope.launch {
                val reward = repository.updateOnlineReadingProgress(
                    sourceId = target.sourceId,
                    titleUrl = activeOnlineTitleUrl ?: target.titleUrl,
                    titleName = details?.title.orEmpty(),
                    titleDescription = details?.description.orEmpty(),
                    titleGenres = details?.genres?.joinToString(", ").orEmpty(),
                    titleCoverUrl = details?.coverUrl,
                    chapterUrl = chapter.url,
                    chapterName = chapter.name,
                    chapterNumber = chapter.number,
                    pageIndex = pageIndex,
                    totalPages = pagesCount
                )
                handleRewardIfPresent(reward)
            }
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

    class Factory(
        private val target: ReaderTarget,
        private val repository: MangaRepository,
        private val settingsRepository: SettingsRepository,
        private val sourceRegistry: SourceRegistry? = null,
        private val networkClient: NetworkClient? = null,
        private val downloadManager: DownloadManager? = null,
        private val onlineReaderSessionCache: OnlineReaderSessionCache? = null
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return ReaderViewModel(
                initialTarget = target,
                repository = repository,
                settingsRepository = settingsRepository,
                sourceRegistry = sourceRegistry,
                networkClient = networkClient,
                downloadManager = downloadManager,
                onlineReaderSessionCache = onlineReaderSessionCache
            ) as T
        }
    }
}
