package com.example.ui.sources

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.network.NetworkClient
import com.example.data.network.toReadableSourceError
import com.example.data.network.webViewRecoveryUrl
import com.example.data.preferences.SettingsRepository
import com.example.data.sources.ComXSource
import com.example.data.sources.MangaSource
import com.example.data.sources.SourceMangaPreview
import com.example.data.sources.SourceRegistry
import com.example.data.sources.SourceSortDirection
import com.example.data.sources.SourceSortOption
import com.example.data.sources.SourceSortSelection
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class SourceSearchUiState(
    val sourceName: String = "",
    val query: String = "",
    val results: List<SourceMangaPreview> = emptyList(),
    val currentPage: Int = 1,
    val canLoadMore: Boolean = false,
    val isLoading: Boolean = false,
    val isLoadingMore: Boolean = false,
    val errorMessage: String? = null,
    val errorWebViewUrl: String? = null,
    val sortOptions: List<SourceSortOption> = emptyList(),
    val selectedSort: SourceSortSelection? = null
)

class SourceSearchViewModel(
    private val sourceId: String,
    sourceRegistry: SourceRegistry,
    private val networkClient: NetworkClient,
    private val settingsRepository: SettingsRepository
) : ViewModel() {

    private val source: MangaSource? = sourceRegistry.getById(sourceId)

    private val _uiState = MutableStateFlow(
        SourceSearchUiState(
            sourceName = source?.name ?: sourceId,
            sortOptions = source?.supportedSortOptions.orEmpty()
        )
    )
    val uiState: StateFlow<SourceSearchUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            val options = source?.supportedSortOptions.orEmpty()
            val saved = if (options.isNotEmpty()) {
                settingsRepository.observeSourceSort(sourceId).first()
            } else {
                null
            }
            val resolved = resolveSortSelection(options, saved)
            _uiState.update { it.copy(sortOptions = options, selectedSort = resolved) }
            search(resetPage = true)
        }
    }

    private fun resolveSortSelection(
        options: List<SourceSortOption>,
        saved: SourceSortSelection?
    ): SourceSortSelection? {
        if (options.isEmpty()) return null
        if (saved != null && options.any { it.id == saved.optionId }) {
            return saved
        }
        val first = options.first()
        return SourceSortSelection(optionId = first.id, direction = first.defaultDirection)
    }

    fun onQueryChange(newQuery: String) {
        _uiState.update { it.copy(query = newQuery) }
    }

    fun selectSortOption(option: SourceSortOption) {
        val current = _uiState.value.selectedSort
        val newSelection = if (current?.optionId == option.id) {
            current
        } else {
            SourceSortSelection(optionId = option.id, direction = option.defaultDirection)
        }
        if (newSelection == current) return
        applySortSelection(newSelection)
    }

    fun setSortDirection(direction: SourceSortDirection) {
        val current = _uiState.value.selectedSort ?: return
        if (current.direction == direction) return
        applySortSelection(current.copy(direction = direction))
    }

    fun toggleSortDirection() {
        val current = _uiState.value.selectedSort ?: return
        val next = if (current.direction == SourceSortDirection.DESC) {
            SourceSortDirection.ASC
        } else {
            SourceSortDirection.DESC
        }
        applySortSelection(current.copy(direction = next))
    }

    private fun applySortSelection(selection: SourceSortSelection) {
        _uiState.update { it.copy(selectedSort = selection) }
        viewModelScope.launch {
            settingsRepository.setSourceSort(sourceId, selection)
        }
        if (_uiState.value.query.isBlank()) {
            search(resetPage = true)
        }
    }

    fun search(resetPage: Boolean = true) {
        val activeSource = source ?: run {
            _uiState.update { it.copy(errorMessage = "Источник не найден", isLoading = false) }
            return
        }

        val targetPage = if (resetPage) 1 else _uiState.value.currentPage + 1
        val queryText = _uiState.value.query.trim()
        val sortSelection = _uiState.value.selectedSort

        viewModelScope.launch {
            _uiState.update {
                if (resetPage) {
                    it.copy(isLoading = true, errorMessage = null, errorWebViewUrl = null)
                } else {
                    it.copy(isLoadingMore = true, errorMessage = null, errorWebViewUrl = null)
                }
            }

            runCatching {
                activeSource.search(queryText, targetPage, sortSelection)
            }.onSuccess { list ->
                val hasMore = (activeSource as? ComXSource)?.lastSearchHasNextPage ?: list.isNotEmpty()
                _uiState.update { current ->
                    val merged = if (resetPage) {
                        list
                    } else {
                        (current.results + list).distinctBy { it.url }
                    }
                    current.copy(
                        results = merged,
                        currentPage = targetPage,
                        canLoadMore = hasMore,
                        isLoading = false,
                        isLoadingMore = false,
                        errorMessage = null,
                        errorWebViewUrl = null
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        isLoadingMore = false,
                        errorMessage = err.toReadableSourceError(),
                        errorWebViewUrl = err.webViewRecoveryUrl()?.first
                    )
                }
            }
        }
    }

    fun openSourceInWebView(url: String? = null) {
        val targetUrl = url ?: source?.baseUrl?.takeIf { it.isNotBlank() } ?: return
        viewModelScope.launch {
            val completed = networkClient.openInWebView(url = targetUrl, sourceId = sourceId)
            if (completed) {
                search(resetPage = true)
            }
        }
    }

    class Factory(
        private val sourceId: String,
        private val sourceRegistry: SourceRegistry,
        private val networkClient: NetworkClient,
        private val settingsRepository: SettingsRepository
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return SourceSearchViewModel(
                sourceId = sourceId,
                sourceRegistry = sourceRegistry,
                networkClient = networkClient,
                settingsRepository = settingsRepository
            ) as T
        }
    }
}
