package com.example.ui.achievements

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.local.AchievementEntity
import com.example.data.local.AppDatabase
import com.example.data.local.ReaderStatsEntity
import com.example.data.repository.MangaRepository
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

data class AchievementsUiState(
    val stats: ReaderStatsEntity = ReaderStatsEntity(),
    val achievements: List<AchievementEntity> = AppDatabase.Companion.DEFAULT_ACHIEVEMENTS
)

class AchievementsViewModel(
    repository: MangaRepository
) : ViewModel() {

    val uiState: StateFlow<AchievementsUiState> = combine(
        repository.observeReaderStats(),
        repository.observeAchievements()
    ) { stats, achievements ->
        AchievementsUiState(
            stats = stats,
            achievements = achievements
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = AchievementsUiState()
    )

    class Factory(
        private val repository: MangaRepository
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return AchievementsViewModel(repository) as T
        }
    }
}
