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

    @Query("SELECT * FROM chapters WHERE titleId = :titleId ORDER BY sortOrder ASC, chapterNumber ASC, addedAt ASC")
    fun observeChaptersForTitle(titleId: Long): Flow<List<ChapterEntity>>

    @Query("SELECT * FROM chapters WHERE titleId = :titleId ORDER BY sortOrder ASC, chapterNumber ASC, addedAt ASC")
    suspend fun getChaptersForTitle(titleId: Long): List<ChapterEntity>

    @Query("SELECT * FROM chapters WHERE id = :chapterId")
    suspend fun getChapterById(chapterId: Long): ChapterEntity?

    @Query("SELECT * FROM chapters WHERE id = :chapterId")
    fun observeChapterById(chapterId: Long): Flow<ChapterEntity?>

    @Query("SELECT * FROM chapters WHERE titleId = :titleId AND sourceChapterUrl = :chapterUrl LIMIT 1")
    suspend fun getChapterBySourceUrl(titleId: Long, chapterUrl: String): ChapterEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertChapter(chapter: ChapterEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertChapters(chapters: List<ChapterEntity>): List<Long>

    @Update
    suspend fun updateChapter(chapter: ChapterEntity)

    @Update
    suspend fun updateChapters(chapters: List<ChapterEntity>)

    @Query("UPDATE chapters SET lastReadPage = :page, isRead = :isRead WHERE id = :chapterId")
    suspend fun updateChapterProgress(chapterId: Long, page: Int, isRead: Boolean)

    @Query("UPDATE chapters SET lastReadPage = :page, isRead = :isRead, pageCount = :pageCount WHERE id = :chapterId")
    suspend fun updateChapterProgressAndCount(chapterId: Long, page: Int, isRead: Boolean, pageCount: Int)

    @Query("UPDATE chapters SET isRead = :isRead WHERE id = :chapterId")
    suspend fun setChapterRead(chapterId: Long, isRead: Boolean)

    @Query("DELETE FROM chapters WHERE id = :chapterId")
    suspend fun deleteChapterById(chapterId: Long)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPages(pages: List<ChapterPageEntity>)

    @Query("DELETE FROM chapter_pages WHERE chapterId = :chapterId")
    suspend fun deletePagesForChapter(chapterId: Long)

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

    @Transaction
    suspend fun replaceChapterWithPages(
        chapter: ChapterEntity,
        pages: List<ChapterPageEntity>
    ): Long {
        updateChapter(chapter)
        deletePagesForChapter(chapter.id)
        val withFk = pages.map { it.copy(chapterId = chapter.id) }
        insertPages(withFk)
        return chapter.id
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
          AND chapters.downloaded = 1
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
          AND chapters.downloaded = 1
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

    @Query("SELECT * FROM online_chapter_progress WHERE sourceId = :sourceId AND titleUrl = :titleUrl")
    suspend fun getOnlineChapterProgressForTitle(
        sourceId: String,
        titleUrl: String
    ): List<OnlineChapterProgressEntity>

    @Query("SELECT * FROM online_chapter_progress WHERE sourceId = :sourceId AND chapterUrl = :chapterUrl LIMIT 1")
    suspend fun getOnlineChapterProgress(
        sourceId: String,
        chapterUrl: String
    ): OnlineChapterProgressEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertOnlineChapterProgress(progress: OnlineChapterProgressEntity)

    @Query("SELECT * FROM cover_palettes WHERE titleKey = :titleKey LIMIT 1")
    suspend fun getCoverPalette(titleKey: String): CoverPaletteEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCoverPalette(palette: CoverPaletteEntity)

    @Query("DELETE FROM cover_palettes WHERE titleKey = :titleKey")
    suspend fun deleteCoverPalette(titleKey: String)
}
