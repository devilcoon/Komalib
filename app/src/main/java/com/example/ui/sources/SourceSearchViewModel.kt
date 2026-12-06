package com.example.ui.sources

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.network.toReadableSourceError
import com.example.data.sources.MangaSource
import com.example.data.sources.SourceMangaPreview
import com.example.data.sources.SourceRegistry
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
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
    val errorMessage: String? = null
)

class SourceSearchViewModel(
    private val sourceId: String,
    sourceRegistry: SourceRegistry
) : ViewModel() {

    private val source: MangaSource? = sourceRegistry.getById(sourceId)

    private val _uiState = MutableStateFlow(
        SourceSearchUiState(sourceName = source?.name ?: sourceId)
    )
    val uiState: StateFlow<SourceSearchUiState> = _uiState.asStateFlow()

    init {
        search(resetPage = true)
    }

    fun onQueryChange(newQuery: String) {
        _uiState.update { it.copy(query = newQuery) }
    }

    fun search(resetPage: Boolean = true) {
        val activeSource = source ?: run {
            _uiState.update { it.copy(errorMessage = "Источник не найден", isLoading = false) }
            return
        }

        val targetPage = if (resetPage) 1 else _uiState.value.currentPage + 1
        val queryText = _uiState.value.query.trim()

        viewModelScope.launch {
            _uiState.update {
                if (resetPage) {
                    it.copy(isLoading = true, errorMessage = null)
                } else {
                    it.copy(isLoadingMore = true, errorMessage = null)
                }
            }

            runCatching {
                activeSource.search(queryText, targetPage)
            }.onSuccess { list ->
                _uiState.update { current ->
                    val merged = if (resetPage) {
                        list
                    } else {
                        (current.results + list).distinctBy { it.url }
                    }
                    current.copy(
                        results = merged,
                        currentPage = targetPage,
                        canLoadMore = list.isNotEmpty(),
                        isLoading = false,
                        isLoadingMore = false,
                        errorMessage = null
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        isLoadingMore = false,
                        errorMessage = err.toReadableSourceError()
                    )
                }
            }
        }
    }

    class Factory(
        private val sourceId: String,
        private val sourceRegistry: SourceRegistry
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return SourceSearchViewModel(sourceId, sourceRegistry) as T
        }
    }
}
