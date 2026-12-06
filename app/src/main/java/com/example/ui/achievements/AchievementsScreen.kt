package com.example.ui.achievements

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.local.AchievementEntity
import com.example.data.repository.MangaRepository
import com.example.ui.components.PixelAchievementIcon
import com.example.ui.components.RetroBox
import com.example.ui.components.RetroTopBar
import com.example.ui.components.SegmentedPixelProgressBar
import com.example.ui.theme.LocalRetroPalette

@Composable
fun AchievementsScreen(
    viewModel: AchievementsViewModel,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val palette = LocalRetroPalette.current
    val stats = uiState.stats
    val xpWithinLevel = stats.totalXp % MangaRepository.XP_PER_LEVEL
    val xpProgress = xpWithinLevel.toFloat() / MangaRepository.XP_PER_LEVEL.toFloat()

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = palette.background,
        topBar = {
            RetroTopBar(
                title = stringResource(R.string.achievements_title),
                onBack = onBack,
                backTestTag = "achievements_back_button"
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .windowInsetsPadding(WindowInsets.navigationBars),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                RetroBox(
                    modifier = Modifier.fillMaxWidth(),
                    backgroundColor = palette.surfaceElevated,
                    borderColor = palette.border,
                    shadowColor = palette.hardShadow
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = stringResource(R.string.achievements_level_fmt, stats.level),
                                style = MaterialTheme.typography.headlineSmall,
                                color = palette.accent
                            )
                            Text(
                                text = stringResource(R.string.achievements_xp_fmt, stats.totalXp),
                                style = MaterialTheme.typography.labelLarge,
                                color = palette.textPrimary
                            )
                        }

                        SegmentedPixelProgressBar(
                            progress = xpProgress,
                            segments = 10,
                            fillColor = palette.accent,
                            modifier = Modifier.fillMaxWidth()
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = stringResource(R.string.achievements_chapters_stat_fmt, stats.chaptersCompleted),
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.textPrimary
                            )
                            Text(
                                text = stringResource(R.string.achievements_streak_stat_fmt, stats.currentStreakDays),
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.secondaryAccent
                            )
                        }
                    }
                }
            }

            items(
                items = uiState.achievements,
                key = { it.id }
            ) { achievement ->
                AchievementCard(achievement = achievement)
            }
        }
    }
}

@Composable
private fun AchievementCard(achievement: AchievementEntity) {
    val palette = LocalRetroPalette.current
    val unlocked = achievement.unlocked
    val borderColor = if (unlocked) palette.accent else palette.border.copy(alpha = 0.55f)

    RetroBox(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("achievement_card_${achievement.id}"),
        backgroundColor = if (unlocked) palette.surfaceElevated else palette.surface,
        borderColor = borderColor,
        shadowColor = palette.hardShadow
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .border(2.dp, borderColor)
                    .background(palette.background),
                contentAlignment = Alignment.Center
            ) {
                PixelAchievementIcon(
                    achievementId = achievement.id,
                    unlocked = unlocked,
                    modifier = Modifier.size(38.dp)
                )
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = achievement.title,
                        style = MaterialTheme.typography.titleMedium,
                        color = if (unlocked) palette.textPrimary else palette.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Box(
                        modifier = Modifier
                            .border(1.5.dp, borderColor)
                            .background(if (unlocked) palette.accent else palette.background)
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = if (unlocked) {
                                stringResource(R.string.achievement_unlocked_badge)
                            } else {
                                "${achievement.progress}/${achievement.target}"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = if (unlocked) palette.onAccent else palette.textSecondary
                        )
                    }
                }

                Spacer(modifier = Modifier.height(4.dp))

                Text(
                    text = achievement.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textSecondary
                )

                Spacer(modifier = Modifier.height(8.dp))

                val fraction = if (achievement.target > 0) {
                    (achievement.progress.toFloat() / achievement.target.toFloat()).coerceIn(0f, 1f)
                } else 0f

                SegmentedPixelProgressBar(
                    progress = if (unlocked) 1f else fraction,
                    segments = 8,
                    fillColor = if (unlocked) palette.accent else palette.textSecondary,
                    borderColor = borderColor,
                    segmentHeight = 7.dp,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}
