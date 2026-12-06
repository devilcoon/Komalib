package com.example.data.repository

import android.net.Uri
import com.example.data.local.AchievementEntity
import com.example.data.local.AppDatabase
import com.example.data.local.ChapterEntity
import com.example.data.local.ChapterPageEntity
import com.example.data.local.ChapterXpLogEntity
import com.example.data.local.LastReadSessionEntity
import com.example.data.local.MangaDao
import com.example.data.local.MangaTitleEntity
import com.example.data.local.MangaTitleWithChapters
import com.example.data.local.OnlineChapterProgressEntity
import com.example.data.local.ReaderStatsEntity
import com.example.data.model.ChapterSourceType
import com.example.data.model.ReadingStatus
import com.example.data.storage.ImportedChapterData
import com.example.data.storage.LocalFileImporter
import com.example.util.NaturalOrderComparator
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

data class ChapterClearReward(
    val xpEarned: Int,
    val totalXp: Int,
    val level: Int,
    val unlockedAchievements: List<String>
)

class MangaRepository(
    private val dao: MangaDao,
    private val importer: LocalFileImporter
) {
    private val rewardMutex = Mutex()

    private val _chapterClearRewards = MutableSharedFlow<ChapterClearReward>(extraBufferCapacity = 8)
    val chapterClearRewards: SharedFlow<ChapterClearReward> = _chapterClearRewards.asSharedFlow()

    val allTitlesWithChapters: Flow<List<MangaTitleWithChapters>> = dao.observeAllTitlesWithChapters()
    val allTitles: Flow<List<MangaTitleEntity>> = dao.observeAllTitles()

    fun observeReaderStats(): Flow<ReaderStatsEntity> =
        dao.observeReaderStats().map { it ?: ReaderStatsEntity() }

    fun observeAchievements(): Flow<List<AchievementEntity>> =
        dao.observeAchievements().map { list ->
            if (list.isEmpty()) AppDatabase.Companion.DEFAULT_ACHIEVEMENTS else list
        }

    fun observeLastReadSession(): Flow<LastReadSessionEntity?> =
        dao.observeLastReadSession()

    fun observeTitleWithChapters(titleId: Long): Flow<MangaTitleWithChapters?> =
        dao.observeTitleWithChapters(titleId)

    fun observeChapter(chapterId: Long): Flow<ChapterEntity?> =
        dao.observeChapterById(chapterId)

    fun observePagesForChapter(chapterId: Long): Flow<List<ChapterPageEntity>> =
        dao.observePagesForChapter(chapterId)

    suspend fun getChaptersForTitle(titleId: Long): List<ChapterEntity> =
        dao.getChaptersForTitle(titleId)

    suspend fun getChapterById(chapterId: Long): ChapterEntity? =
        dao.getChapterById(chapterId)

    suspend fun prepareArchiveImport(
        archiveUri: Uri,
        storageFolderUri: String?
    ): Result<ImportedChapterData> = importer.importArchive(archiveUri, storageFolderUri)

    suspend fun prepareFolderImport(treeUri: Uri): Result<ImportedChapterData> =
        importer.importFolder(treeUri)

    suspend fun saveImportedChapterToNewTitle(
        titleName: String,
        description: String,
        genres: String,
        status: ReadingStatus,
        chapterName: String,
        imported: ImportedChapterData
    ): Long {
        val now = System.currentTimeMillis()
        val titleId = dao.insertTitle(
            MangaTitleEntity(
                title = titleName.trim().ifBlank { imported.suggestedTitleName },
                description = description.trim(),
                genres = genres.trim(),
                status = status,
                coverUri = imported.coverUri,
                addedAt = now
            )
        )
        insertChapterUnderTitle(titleId, chapterName, imported)
        return titleId
    }

    suspend fun saveImportedChapterToExistingTitle(
        titleId: Long,
        chapterName: String,
        imported: ImportedChapterData
    ): Long {
        val existingTitle = dao.getTitleById(titleId)
        if (existingTitle != null && existingTitle.coverUri.isNullOrBlank() && imported.coverUri != null) {
            dao.updateTitle(existingTitle.copy(coverUri = imported.coverUri))
        }
        return insertChapterUnderTitle(titleId, chapterName, imported)
    }

    private suspend fun insertChapterUnderTitle(
        titleId: Long,
        chapterName: String,
        imported: ImportedChapterData
    ): Long {
        val existingChapters = dao.getChaptersForTitle(titleId)
        val fallbackNum = (existingChapters.size + 1).toFloat()
        val cleanName = chapterName.trim().ifBlank { imported.suggestedChapterName }
        val chapterNumber = NaturalOrderComparator.extractLeadingChapterNumber(cleanName, fallbackNum)

        val chapter = ChapterEntity(
            titleId = titleId,
            name = cleanName,
            chapterNumber = chapterNumber,
            sourceType = imported.sourceType,
            sourcePath = imported.sourcePath,
            pageCount = imported.pageLocators.size,
            lastReadPage = 0,
            isRead = false,
            addedAt = System.currentTimeMillis()
        )
        val pages = imported.pageLocators.mapIndexed { index, (locator, fileName) ->
            ChapterPageEntity(
                chapterId = 0,
                pageIndex = index,
                pageLocator = locator,
                fileName = fileName
            )
        }
        return dao.insertChapterWithPages(chapter, pages)
    }

    suspend fun updateTitleMetadata(
        titleId: Long,
        title: String,
        description: String,
        genres: String,
        status: ReadingStatus
    ) {
        val current = dao.getTitleById(titleId) ?: return
        dao.updateTitle(
            current.copy(
                title = title.trim().ifBlank { current.title },
                description = description.trim(),
                genres = genres.trim(),
                status = status
            )
        )
        if (status == ReadingStatus.COMPLETED) {
            rewardTitleCompletionIfNeeded("title_local_$titleId")
        }
    }

    suspend fun updateTitleStatus(titleId: Long, status: ReadingStatus) {
        dao.updateTitleStatus(titleId, status)
        if (status == ReadingStatus.COMPLETED) {
            rewardTitleCompletionIfNeeded("title_local_$titleId")
        }
    }

    suspend fun updateTitleCover(titleId: Long, coverUri: String) {
        val current = dao.getTitleById(titleId) ?: return
        dao.updateTitle(current.copy(coverUri = coverUri))
    }

    suspend fun deleteTitle(titleId: Long) {
        val chapters = dao.getChaptersForTitle(titleId)
        chapters.filter { it.sourceType == ChapterSourceType.ARCHIVE }
            .forEach { importer.deleteManagedArchiveIfOwned(it.sourcePath) }
        val lastSession = dao.getLastReadSession()
        if (lastSession != null && !lastSession.isOnline && lastSession.localTitleId == titleId) {
            dao.clearLastReadSession()
        }
        dao.deleteTitleById(titleId)
    }

    suspend fun deleteChapter(chapter: ChapterEntity) {
        if (chapter.sourceType == ChapterSourceType.ARCHIVE) {
            importer.deleteManagedArchiveIfOwned(chapter.sourcePath)
        }
        val lastSession = dao.getLastReadSession()
        if (lastSession != null && !lastSession.isOnline && lastSession.localChapterId == chapter.id) {
            dao.clearLastReadSession()
        }
        dao.deleteChapterById(chapter.id)
    }

    suspend fun updateReadingProgress(
        titleId: Long,
        chapterId: Long,
        pageIndex: Int,
        totalPages: Int,
        markReadIfLastPage: Boolean = true,
        epochDayProvider: () -> Long = { currentLocalEpochDay() }
    ): ChapterClearReward? {
        val chapter = dao.getChapterById(chapterId) ?: return null
        val now = System.currentTimeMillis()
        val clampedPage = pageIndex.coerceIn(0, (totalPages - 1).coerceAtLeast(0))
        val reachedEnd = markReadIfLastPage && totalPages > 0 && clampedPage >= totalPages - 1
        val newIsRead = chapter.isRead || reachedEnd
        dao.updateChapterProgress(chapterId, clampedPage, newIsRead)
        dao.updateLastReadChapter(titleId, chapterId, now)

        val title = dao.getTitleById(titleId)
        val sourceChapterUrl = chapter.sourceChapterUrl
        if (!sourceChapterUrl.isNullOrBlank() && title?.sourceId != null && !title.sourceUrl.isNullOrBlank()) {
            val existingOnline = dao.getOnlineChapterProgress(title.sourceId, sourceChapterUrl)
            dao.upsertOnlineChapterProgress(
                OnlineChapterProgressEntity(
                    sourceId = title.sourceId,
                    titleUrl = title.sourceUrl,
                    chapterUrl = sourceChapterUrl,
                    chapterName = chapter.name,
                    chapterNumber = chapter.chapterNumber,
                    lastReadPage = clampedPage,
                    pageCount = totalPages.coerceAtLeast(chapter.pageCount),
                    isRead = (existingOnline?.isRead == true) || newIsRead,
                    updatedAt = now
                )
            )
        }

        dao.upsertLastReadSession(
            LastReadSessionEntity(
                id = 1,
                isOnline = false,
                localTitleId = titleId,
                localChapterId = chapterId,
                sourceId = title?.sourceId,
                titleUrl = title?.sourceUrl,
                chapterUrl = chapter.sourceChapterUrl,
                titleName = title?.title.orEmpty(),
                chapterName = chapter.name,
                pageIndex = clampedPage,
                updatedAt = now
            )
        )

        recordDailyReadingActivity(epochDayProvider())

        if (reachedEnd && !chapter.isRead) {
            val allChapters = dao.getChaptersForTitle(titleId)
            val titleCompleted = allChapters.isNotEmpty() && allChapters.all {
                if (it.id == chapterId) true else it.isRead
            }
            val rewardKey = if (!sourceChapterUrl.isNullOrBlank() && title?.sourceId != null) {
                "chapter_online_${title.sourceId}_$sourceChapterUrl"
            } else {
                "chapter_local_$chapterId"
            }
            return rewardChapterCompletion(
                rewardKey = rewardKey,
                titleRewardKey = if (titleCompleted) "title_local_$titleId" else null,
                epochDay = epochDayProvider()
            )
        }
        return null
    }

    suspend fun toggleChapterRead(chapterId: Long, isRead: Boolean) {
        dao.setChapterRead(chapterId, isRead)
        val chapter = dao.getChapterById(chapterId) ?: return
        val title = dao.getTitleById(chapter.titleId) ?: return
        val sourceChapterUrl = chapter.sourceChapterUrl
        if (!sourceChapterUrl.isNullOrBlank() && title.sourceId != null && !title.sourceUrl.isNullOrBlank()) {
            val existing = dao.getOnlineChapterProgress(title.sourceId, sourceChapterUrl)
            dao.upsertOnlineChapterProgress(
                OnlineChapterProgressEntity(
                    sourceId = title.sourceId,
                    titleUrl = title.sourceUrl,
                    chapterUrl = sourceChapterUrl,
                    chapterName = chapter.name,
                    chapterNumber = chapter.chapterNumber,
                    lastReadPage = existing?.lastReadPage ?: chapter.lastReadPage,
                    pageCount = existing?.pageCount ?: chapter.pageCount,
                    isRead = isRead,
                    updatedAt = System.currentTimeMillis()
                )
            )
        }
        if (isRead) {
            val allChapters = dao.getChaptersForTitle(chapter.titleId)
            val titleCompleted = allChapters.isNotEmpty() && allChapters.all { it.isRead }
            val rewardKey = if (!sourceChapterUrl.isNullOrBlank() && title.sourceId != null) {
                "chapter_online_${title.sourceId}_$sourceChapterUrl"
            } else {
                "chapter_local_$chapterId"
            }
            rewardChapterCompletion(
                rewardKey = rewardKey,
                titleRewardKey = if (titleCompleted) "title_local_${chapter.titleId}" else null,
                epochDay = currentLocalEpochDay()
            )
        }
    }

    fun observeTitleBySource(sourceId: String, sourceUrl: String): Flow<MangaTitleEntity?> =
        dao.observeTitleBySource(sourceId, sourceUrl)

    fun observeDownloadedChapterUrls(sourceId: String, titleUrl: String): Flow<List<String>> =
        dao.observeDownloadedChapterUrls(sourceId, titleUrl)

    fun observeOnlineChapterProgress(
        sourceId: String,
        titleUrl: String
    ): Flow<List<OnlineChapterProgressEntity>> =
        dao.observeOnlineChapterProgressForTitle(sourceId, titleUrl)

    suspend fun getOnlineChapterProgress(
        sourceId: String,
        chapterUrl: String
    ): OnlineChapterProgressEntity? = dao.getOnlineChapterProgress(sourceId, chapterUrl)

    suspend fun getDownloadedChapter(
        sourceId: String,
        titleUrl: String,
        chapterUrl: String
    ): ChapterEntity? = dao.getDownloadedChapter(sourceId, titleUrl, chapterUrl)

    suspend fun ensureOnlineTitleVisited(
        sourceId: String,
        titleUrl: String,
        titleName: String,
        description: String,
        genres: String,
        coverUrl: String?
    ): Long {
        val existing = dao.getTitleBySource(sourceId, titleUrl)
        if (existing != null) return existing.id
        return dao.insertTitle(
            MangaTitleEntity(
                title = titleName.ifBlank { "Без названия" },
                description = description,
                genres = genres,
                status = ReadingStatus.READING,
                coverUri = coverUrl,
                addedAt = System.currentTimeMillis(),
                sourceId = sourceId,
                sourceUrl = titleUrl,
                isInLibrary = false
            )
        )
    }

    suspend fun ensureOnlineTitleInLibrary(
        sourceId: String,
        titleUrl: String,
        titleName: String,
        description: String,
        genres: String,
        coverUrl: String?
    ): Long {
        val existing = dao.getTitleBySource(sourceId, titleUrl)
        if (existing != null) {
            if (!existing.isInLibrary) {
                dao.updateTitle(
                    existing.copy(
                        isInLibrary = true,
                        addedAt = System.currentTimeMillis(),
                        title = titleName.ifBlank { existing.title },
                        description = description.ifBlank { existing.description },
                        genres = genres.ifBlank { existing.genres },
                        coverUri = coverUrl ?: existing.coverUri
                    )
                )
            }
            return existing.id
        }
        return dao.insertTitle(
            MangaTitleEntity(
                title = titleName.ifBlank { "Без названия" },
                description = description,
                genres = genres,
                status = ReadingStatus.READING,
                coverUri = coverUrl,
                addedAt = System.currentTimeMillis(),
                sourceId = sourceId,
                sourceUrl = titleUrl,
                isInLibrary = true
            )
        )
    }

    suspend fun updateOnlineReadingProgress(
        sourceId: String,
        titleUrl: String,
        titleName: String,
        titleDescription: String,
        titleGenres: String,
        titleCoverUrl: String?,
        chapterUrl: String,
        chapterName: String,
        chapterNumber: Float,
        pageIndex: Int,
        totalPages: Int,
        markReadIfLastPage: Boolean = true,
        epochDayProvider: () -> Long = { currentLocalEpochDay() }
    ): ChapterClearReward? {
        val titleId = ensureOnlineTitleVisited(
            sourceId = sourceId,
            titleUrl = titleUrl,
            titleName = titleName,
            description = titleDescription,
            genres = titleGenres,
            coverUrl = titleCoverUrl
        )
        val existing = dao.getOnlineChapterProgress(sourceId, chapterUrl)
        val now = System.currentTimeMillis()
        val clampedPage = pageIndex.coerceIn(0, (totalPages - 1).coerceAtLeast(0))
        val reachedEnd = markReadIfLastPage && totalPages > 0 && clampedPage >= totalPages - 1
        val wasAlreadyRead = existing?.isRead == true
        val newIsRead = wasAlreadyRead || reachedEnd

        dao.upsertOnlineChapterProgress(
            OnlineChapterProgressEntity(
                sourceId = sourceId,
                titleUrl = titleUrl,
                chapterUrl = chapterUrl,
                chapterName = chapterName,
                chapterNumber = chapterNumber,
                lastReadPage = clampedPage,
                pageCount = totalPages,
                isRead = newIsRead,
                updatedAt = now
            )
        )
        dao.updateTitleLastReadAt(titleId, now)

        val downloadedChapter = dao.getDownloadedChapter(sourceId, titleUrl, chapterUrl)
        if (downloadedChapter != null) {
            dao.updateChapterProgress(downloadedChapter.id, clampedPage, downloadedChapter.isRead || newIsRead)
            dao.updateLastReadChapter(titleId, downloadedChapter.id, now)
        }

        dao.upsertLastReadSession(
            LastReadSessionEntity(
                id = 1,
                isOnline = downloadedChapter == null,
                localTitleId = if (downloadedChapter != null) titleId else null,
                localChapterId = downloadedChapter?.id,
                sourceId = sourceId,
                titleUrl = titleUrl,
                chapterUrl = chapterUrl,
                titleName = titleName.ifBlank { "Онлайн" },
                chapterName = chapterName,
                pageIndex = clampedPage,
                updatedAt = now
            )
        )

        recordDailyReadingActivity(epochDayProvider())

        if (reachedEnd && !wasAlreadyRead) {
            return rewardChapterCompletion(
                rewardKey = "chapter_online_${sourceId}_$chapterUrl",
                titleRewardKey = null,
                epochDay = epochDayProvider()
            )
        }
        return null
    }

    suspend fun saveDownloadedCbzChapter(
        sourceId: String,
        titleUrl: String,
        titleName: String,
        titleDescription: String,
        titleGenres: String,
        titleCoverUrl: String?,
        chapterUrl: String,
        chapterName: String,
        chapterNumber: Float,
        cbzPath: String,
        pageLocators: List<Pair<String, String>>
    ): Long {
        val titleId = ensureOnlineTitleInLibrary(
            sourceId = sourceId,
            titleUrl = titleUrl,
            titleName = titleName,
            description = titleDescription,
            genres = titleGenres,
            coverUrl = titleCoverUrl ?: pageLocators.firstOrNull()?.first
        )

        val existingTitle = dao.getTitleById(titleId)
        if (existingTitle != null && existingTitle.coverUri.isNullOrBlank()) {
            val fallbackCover = titleCoverUrl ?: pageLocators.firstOrNull()?.first
            if (!fallbackCover.isNullOrBlank()) {
                dao.updateTitle(existingTitle.copy(coverUri = fallbackCover))
            }
        }

        val existingChapter = dao.getDownloadedChapter(sourceId, titleUrl, chapterUrl)
        if (existingChapter != null) {
            return existingChapter.id
        }

        val onlineProgress = dao.getOnlineChapterProgress(sourceId, chapterUrl)
        val initialLastPage = (onlineProgress?.lastReadPage ?: 0)
            .coerceIn(0, (pageLocators.size - 1).coerceAtLeast(0))
        val initialIsRead = onlineProgress?.isRead ?: false

        val chapter = ChapterEntity(
            titleId = titleId,
            name = chapterName,
            chapterNumber = chapterNumber,
            sourceType = ChapterSourceType.ARCHIVE,
            sourcePath = cbzPath,
            pageCount = pageLocators.size,
            lastReadPage = initialLastPage,
            isRead = initialIsRead,
            addedAt = System.currentTimeMillis(),
            sourceChapterUrl = chapterUrl
        )
        val pages = pageLocators.mapIndexed { index, (locator, fileName) ->
            ChapterPageEntity(
                chapterId = 0,
                pageIndex = index,
                pageLocator = locator,
                fileName = fileName
            )
        }
        return dao.insertChapterWithPages(chapter, pages)
    }

    private suspend fun ensureGamificationRowsLocked(): ReaderStatsEntity {
        val existingStats = dao.getReaderStats()
        val stats = existingStats ?: ReaderStatsEntity().also { dao.upsertReaderStats(it) }
        val existingAchievements = dao.getAchievements()
        if (existingAchievements.size < AppDatabase.Companion.DEFAULT_ACHIEVEMENTS.size) {
            val existingIds = existingAchievements.map { it.id }.toSet()
            val missing = AppDatabase.Companion.DEFAULT_ACHIEVEMENTS.filter { it.id !in existingIds }
            if (missing.isNotEmpty()) {
                dao.upsertAchievements(missing)
            }
        }
        return stats
    }

    suspend fun recordDailyReadingActivity(epochDay: Long = currentLocalEpochDay()) {
        rewardMutex.withLock {
            val stats = ensureGamificationRowsLocked()
            val updated = updateStreak(stats, epochDay)
            if (updated != stats) {
                dao.upsertReaderStats(updated)
                evaluateAchievementsLocked(updated)
            }
        }
    }

    private suspend fun rewardTitleCompletionIfNeeded(titleRewardKey: String) {
        rewardMutex.withLock {
            val stats = ensureGamificationRowsLocked()
            if (dao.getXpLog(titleRewardKey) != null) return
            dao.insertXpLog(
                ChapterXpLogEntity(
                    rewardKey = titleRewardKey,
                    kind = "TITLE",
                    completedAt = System.currentTimeMillis()
                )
            )
            var updatedStats = stats.copy(
                titlesCompleted = stats.titlesCompleted + 1,
                totalXp = stats.totalXp + TITLE_CLEAR_BONUS_XP
            )
            updatedStats = updatedStats.copy(level = levelForXp(updatedStats.totalXp))
            val unlocked = evaluateAchievementsLocked(updatedStats)
            if (unlocked.isNotEmpty()) {
                val bonus = unlocked.size * ACHIEVEMENT_BONUS_XP
                val newXp = updatedStats.totalXp + bonus
                updatedStats = updatedStats.copy(totalXp = newXp, level = levelForXp(newXp))
            }
            dao.upsertReaderStats(updatedStats)
        }
    }

    private suspend fun rewardChapterCompletion(
        rewardKey: String,
        titleRewardKey: String?,
        epochDay: Long
    ): ChapterClearReward? {
        return rewardMutex.withLock {
            var stats = ensureGamificationRowsLocked()
            stats = updateStreak(stats, epochDay)

            val chapterAlreadyRewarded = dao.getXpLog(rewardKey) != null
            var xpEarned = 0
            var chaptersCompleted = stats.chaptersCompleted
            var titlesCompleted = stats.titlesCompleted

            if (!chapterAlreadyRewarded) {
                dao.insertXpLog(
                    ChapterXpLogEntity(
                        rewardKey = rewardKey,
                        kind = "CHAPTER",
                        completedAt = System.currentTimeMillis()
                    )
                )
                chaptersCompleted += 1
                xpEarned += CHAPTER_CLEAR_XP
            }

            if (titleRewardKey != null && dao.getXpLog(titleRewardKey) == null) {
                dao.insertXpLog(
                    ChapterXpLogEntity(
                        rewardKey = titleRewardKey,
                        kind = "TITLE",
                        completedAt = System.currentTimeMillis()
                    )
                )
                titlesCompleted += 1
                xpEarned += TITLE_CLEAR_BONUS_XP
            }

            if (xpEarned == 0) {
                dao.upsertReaderStats(stats)
                evaluateAchievementsLocked(stats)
                return@withLock null
            }

            var newTotalXp = stats.totalXp + xpEarned
            var updatedStats = stats.copy(
                totalXp = newTotalXp,
                level = levelForXp(newTotalXp),
                chaptersCompleted = chaptersCompleted,
                titlesCompleted = titlesCompleted
            )

            val unlockedTitles = evaluateAchievementsLocked(updatedStats)
            if (unlockedTitles.isNotEmpty()) {
                val achBonus = unlockedTitles.size * ACHIEVEMENT_BONUS_XP
                xpEarned += achBonus
                newTotalXp += achBonus
                updatedStats = updatedStats.copy(
                    totalXp = newTotalXp,
                    level = levelForXp(newTotalXp)
                )
            }

            dao.upsertReaderStats(updatedStats)

            val reward = ChapterClearReward(
                xpEarned = xpEarned,
                totalXp = updatedStats.totalXp,
                level = updatedStats.level,
                unlockedAchievements = unlockedTitles
            )
            _chapterClearRewards.tryEmit(reward)
            reward
        }
    }

    private suspend fun evaluateAchievementsLocked(stats: ReaderStatsEntity): List<String> {
        val currentList = dao.getAchievements().ifEmpty { AppDatabase.Companion.DEFAULT_ACHIEVEMENTS }
        val now = System.currentTimeMillis()
        val newlyUnlocked = mutableListOf<String>()

        val updated = currentList.map { ach ->
            val rawProgress = when (ach.id) {
                AppDatabase.Companion.AchievementIds.FIRST_CHAPTER -> stats.chaptersCompleted
                AppDatabase.Companion.AchievementIds.TEN_CHAPTERS -> stats.chaptersCompleted
                AppDatabase.Companion.AchievementIds.HUNDRED_CHAPTERS -> stats.chaptersCompleted
                AppDatabase.Companion.AchievementIds.FIRST_TITLE_COMPLETED -> stats.titlesCompleted
                AppDatabase.Companion.AchievementIds.STREAK_7_DAYS -> stats.currentStreakDays
                else -> ach.progress
            }
            val clampedProgress = rawProgress.coerceIn(0, ach.target)
            val shouldUnlock = ach.unlocked || rawProgress >= ach.target
            if (!ach.unlocked && shouldUnlock) {
                newlyUnlocked += ach.title
            }
            ach.copy(
                progress = clampedProgress,
                unlocked = shouldUnlock,
                unlockedAt = if (shouldUnlock) (ach.unlockedAt ?: now) else null
            )
        }
        dao.upsertAchievements(updated)
        return newlyUnlocked
    }

    private fun updateStreak(stats: ReaderStatsEntity, epochDay: Long): ReaderStatsEntity {
        if (stats.lastReadDateEpochDay == epochDay && stats.currentStreakDays > 0) {
            return stats
        }
        val newStreak = when {
            stats.lastReadDateEpochDay == 0L -> 1
            epochDay == stats.lastReadDateEpochDay + 1L -> stats.currentStreakDays + 1
            epochDay > stats.lastReadDateEpochDay + 1L -> 1
            else -> stats.currentStreakDays.coerceAtLeast(1)
        }
        return stats.copy(
            currentStreakDays = newStreak,
            lastReadDateEpochDay = maxOf(stats.lastReadDateEpochDay, epochDay)
        )
    }

    companion object {
        const val CHAPTER_CLEAR_XP = 25
        const val TITLE_CLEAR_BONUS_XP = 100
        const val ACHIEVEMENT_BONUS_XP = 50
        const val XP_PER_LEVEL = 100

        fun levelForXp(totalXp: Int): Int = (totalXp.coerceAtLeast(0) / XP_PER_LEVEL) + 1

        fun currentLocalEpochDay(): Long {
            val nowMs = System.currentTimeMillis()
            val offsetMs = java.util.TimeZone.getDefault().getOffset(nowMs)
            return (nowMs + offsetMs) / 86_400_000L
        }
    }
}
