package com.example.data.local

import androidx.room.Dao
import androidx.room.Embedded
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Relation
import androidx.room.Transaction
import androidx.room.Update
import com.example.data.model.ReadingStatus
import kotlinx.coroutines.flow.Flow

data class MangaTitleWithChapters(
    @Embedded val title: MangaTitleEntity,
    @Relation(
        parentColumn = "id",
        entityColumn = "titleId"
    )
    val chapters: List<ChapterEntity>
)

@Dao
interface MangaDao {
    @Transaction
    @Query("SELECT * FROM manga_titles WHERE isInLibrary = 1 ORDER BY addedAt DESC")
    fun observeAllTitlesWithChapters(): Flow<List<MangaTitleWithChapters>>

    @Transaction
    @Query("SELECT * FROM manga_titles WHERE id = :titleId")
    fun observeTitleWithChapters(titleId: Long): Flow<MangaTitleWithChapters?>

    @Query("SELECT * FROM manga_titles WHERE isInLibrary = 1 ORDER BY addedAt DESC")
    fun observeAllTitles(): Flow<List<MangaTitleEntity>>

    @Query("SELECT * FROM manga_titles WHERE id = :titleId")
    suspend fun getTitleById(titleId: Long): MangaTitleEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTitle(title: MangaTitleEntity): Long

    @Update
    suspend fun updateTitle(title: MangaTitleEntity)

    @Query("DELETE FROM manga_titles WHERE id = :titleId")
    suspend fun deleteTitleById(titleId: Long)

    @Query("UPDATE manga_titles SET status = :status WHERE id = :titleId")
    suspend fun updateTitleStatus(titleId: Long, status: ReadingStatus)

    @Query(
        "UPDATE manga_titles SET lastReadChapterId = :chapterId, lastReadAt = :timestamp WHERE id = :titleId"
    )
    suspend fun updateLastReadChapter(titleId: Long, chapterId: Long, timestamp: Long)

    @Query("SELECT * FROM chapters WHERE titleId = :titleId ORDER BY chapterNumber ASC, addedAt ASC")
    fun observeChaptersForTitle(titleId: Long): Flow<List<ChapterEntity>>

    @Query("SELECT * FROM chapters WHERE titleId = :titleId ORDER BY chapterNumber ASC, addedAt ASC")
    suspend fun getChaptersForTitle(titleId: Long): List<ChapterEntity>

    @Query("SELECT * FROM chapters WHERE id = :chapterId")
    suspend fun getChapterById(chapterId: Long): ChapterEntity?

    @Query("SELECT * FROM chapters WHERE id = :chapterId")
    fun observeChapterById(chapterId: Long): Flow<ChapterEntity?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertChapter(chapter: ChapterEntity): Long

    @Query("UPDATE chapters SET lastReadPage = :page, isRead = :isRead WHERE id = :chapterId")
    suspend fun updateChapterProgress(chapterId: Long, page: Int, isRead: Boolean)

    @Query("UPDATE chapters SET isRead = :isRead WHERE id = :chapterId")
    suspend fun setChapterRead(chapterId: Long, isRead: Boolean)

    @Query("DELETE FROM chapters WHERE id = :chapterId")
    suspend fun deleteChapterById(chapterId: Long)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPages(pages: List<ChapterPageEntity>)

    @Query("SELECT * FROM chapter_pages WHERE chapterId = :chapterId ORDER BY pageIndex ASC")
    fun observePagesForChapter(chapterId: Long): Flow<List<ChapterPageEntity>>

    @Query("SELECT * FROM chapter_pages WHERE chapterId = :chapterId ORDER BY pageIndex ASC")
    suspend fun getPagesForChapter(chapterId: Long): List<ChapterPageEntity>

    @Transaction
    suspend fun insertChapterWithPages(
        chapter: ChapterEntity,
        pages: List<ChapterPageEntity>
    ): Long {
        val chapterId = insertChapter(chapter)
        val withFk = pages.map { it.copy(chapterId = chapterId) }
        insertPages(withFk)
        return chapterId
    }

    @Query("SELECT * FROM manga_titles WHERE sourceId = :sourceId AND sourceUrl = :sourceUrl LIMIT 1")
    suspend fun getTitleBySource(sourceId: String, sourceUrl: String): MangaTitleEntity?

    @Query("SELECT * FROM manga_titles WHERE sourceId = :sourceId AND sourceUrl = :sourceUrl LIMIT 1")
    fun observeTitleBySource(sourceId: String, sourceUrl: String): Flow<MangaTitleEntity?>

    @Query(
        """
        SELECT chapters.sourceChapterUrl FROM chapters
        INNER JOIN manga_titles ON chapters.titleId = manga_titles.id
        WHERE manga_titles.sourceId = :sourceId
          AND manga_titles.sourceUrl = :titleUrl
          AND chapters.sourceChapterUrl IS NOT NULL
        """
    )
    fun observeDownloadedChapterUrls(sourceId: String, titleUrl: String): Flow<List<String>>

    @Query(
        """
        SELECT chapters.* FROM chapters
        INNER JOIN manga_titles ON chapters.titleId = manga_titles.id
        WHERE manga_titles.sourceId = :sourceId
          AND manga_titles.sourceUrl = :titleUrl
          AND chapters.sourceChapterUrl = :chapterUrl
        LIMIT 1
        """
    )
    suspend fun getDownloadedChapter(sourceId: String, titleUrl: String, chapterUrl: String): ChapterEntity?

    @Query("UPDATE manga_titles SET lastReadAt = :timestamp WHERE id = :titleId")
    suspend fun updateTitleLastReadAt(titleId: Long, timestamp: Long)

    @Query("SELECT * FROM online_chapter_progress WHERE sourceId = :sourceId AND titleUrl = :titleUrl")
    fun observeOnlineChapterProgressForTitle(
        sourceId: String,
        titleUrl: String
    ): Flow<List<OnlineChapterProgressEntity>>

    @Query("SELECT * FROM online_chapter_progress WHERE sourceId = :sourceId AND chapterUrl = :chapterUrl LIMIT 1")
    suspend fun getOnlineChapterProgress(
        sourceId: String,
        chapterUrl: String
    ): OnlineChapterProgressEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertOnlineChapterProgress(progress: OnlineChapterProgressEntity)

    @Query("SELECT * FROM reader_stats WHERE id = 1")
    fun observeReaderStats(): Flow<ReaderStatsEntity?>

    @Query("SELECT * FROM reader_stats WHERE id = 1")
    suspend fun getReaderStats(): ReaderStatsEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertReaderStats(stats: ReaderStatsEntity)

    @Query("SELECT * FROM achievements ORDER BY target ASC, id ASC")
    fun observeAchievements(): Flow<List<AchievementEntity>>

    @Query("SELECT * FROM achievements")
    suspend fun getAchievements(): List<AchievementEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAchievements(achievements: List<AchievementEntity>)

    @Query("SELECT * FROM last_read_session WHERE id = 1")
    fun observeLastReadSession(): Flow<LastReadSessionEntity?>

    @Query("SELECT * FROM last_read_session WHERE id = 1")
    suspend fun getLastReadSession(): LastReadSessionEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertLastReadSession(session: LastReadSessionEntity)

    @Query("DELETE FROM last_read_session")
    suspend fun clearLastReadSession()

    @Query("SELECT * FROM chapter_xp_log WHERE rewardKey = :rewardKey LIMIT 1")
    suspend fun getXpLog(rewardKey: String): ChapterXpLogEntity?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertXpLog(entry: ChapterXpLogEntity)
}
