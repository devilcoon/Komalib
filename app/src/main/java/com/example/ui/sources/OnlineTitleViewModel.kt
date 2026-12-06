package com.example.ui.sources

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.download.DownloadManager
import com.example.data.local.DownloadTaskEntity
import com.example.data.network.NetworkClient
import com.example.data.network.toReadableSourceError
import com.example.data.network.webViewRecoveryUrl
import com.example.data.repository.MangaRepository
import com.example.data.sources.MangaSource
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

data class OnlineTitleUiState(
    val sourceName: String = "",
    val details: SourceMangaDetails? = null,
    val chapters: List<SourceChapter> = emptyList(),
    val localTitleId: Long? = null,
    val downloadedChapterUrls: Set<String> = emptySet(),
    val tasksByChapterUrl: Map<String, DownloadTaskEntity> = emptyMap(),
    val allTasks: List<DownloadTaskEntity> = emptyList(),
    val isLoading: Boolean = true,
    val errorMessage: String? = null,
    val errorWebViewUrl: String? = null
)

class OnlineTitleViewModel(
    private val sourceId: String,
    private val titleUrl: String,
    sourceRegistry: SourceRegistry,
    private val mangaRepository: MangaRepository,
    private val downloadManager: DownloadManager,
    private val networkClient: NetworkClient
) : ViewModel() {

    private val source: MangaSource? = sourceRegistry.getById(sourceId)

    private val detailsState = MutableStateFlow<SourceMangaDetails?>(null)
    private val chaptersState = MutableStateFlow<List<SourceChapter>>(emptyList())
    private val loadingState = MutableStateFlow(true)
    private val errorState = MutableStateFlow<String?>(null)
    private val errorWebViewUrlState = MutableStateFlow<String?>(null)

    private val _events = MutableSharedFlow<String>()
    val events = _events.asSharedFlow()

    val uiState: StateFlow<OnlineTitleUiState> = combine(
        combine(detailsState, chaptersState, loadingState, errorState, errorWebViewUrlState) { d, c, l, e, w ->
            Penta(d, c, l, e, w)
        },
        mangaRepository.observeTitleBySource(sourceId, titleUrl),
        mangaRepository.observeDownloadedChapterUrls(sourceId, titleUrl),
        downloadManager.observeTasksForTitle(sourceId, titleUrl),
        downloadManager.observeAllTasks()
    ) { (details, chapters, loading, error, webViewUrl), localTitle, downloadedUrls, titleTasks, allTasks ->
        OnlineTitleUiState(
            sourceName = source?.name ?: sourceId,
            details = details,
            chapters = chapters,
            localTitleId = localTitle?.id,
            downloadedChapterUrls = downloadedUrls.toSet(),
            tasksByChapterUrl = titleTasks.associateBy { it.chapterUrl },
            allTasks = allTasks,
            isLoading = loading,
            errorMessage = error,
            errorWebViewUrl = webViewUrl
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
            }.onFailure { err ->
                loadingState.value = false
                errorState.value = err.toReadableSourceError()
                errorWebViewUrlState.value = err.webViewRecoveryUrl()?.first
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
        viewModelScope.launch {
            runCatching {
                mangaRepository.ensureOnlineTitleInLibrary(
                    sourceId = sourceId,
                    titleUrl = titleUrl,
                    titleName = details.title,
                    description = details.description,
                    genres = details.genres.joinToString(", "),
                    coverUrl = details.coverUrl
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

    suspend fun findLocalChapterId(chapterUrl: String): Long? {
        return mangaRepository.getDownloadedChapter(sourceId, titleUrl, chapterUrl)?.id
    }

    private data class Penta<A, B, C, D, E>(
        val first: A,
        val second: B,
        val third: C,
        val fourth: D,
        val fifth: E
    )

    class Factory(
        private val sourceId: String,
        private val titleUrl: String,
        private val sourceRegistry: SourceRegistry,
        private val mangaRepository: MangaRepository,
        private val downloadManager: DownloadManager,
        private val networkClient: NetworkClient
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return OnlineTitleViewModel(
                sourceId = sourceId,
                titleUrl = titleUrl,
                sourceRegistry = sourceRegistry,
                mangaRepository = mangaRepository,
                downloadManager = downloadManager,
                networkClient = networkClient
            ) as T
        }
    }
}
