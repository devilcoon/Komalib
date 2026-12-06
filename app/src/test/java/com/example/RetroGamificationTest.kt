package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AppDatabase
import com.example.data.local.ChapterEntity
import com.example.data.local.MangaTitleEntity
import com.example.data.model.ChapterSourceType
import com.example.data.model.ReadingStatus
import com.example.data.repository.MangaRepository
import com.example.data.storage.LocalFileImporter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class RetroGamificationTest {

    private lateinit var context: Context
    private lateinit var db: AppDatabase
    private lateinit var repository: MangaRepository

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repository = MangaRepository(db.mangaDao(), LocalFileImporter(context))
    }

    @After
    fun teardown() {
        db.close()
    }

    @Test
    fun `completing chapter awards XP once unlocks first chapter and saves last session`() = runTest {
        val dao = db.mangaDao()
        val titleId = dao.insertTitle(
            MangaTitleEntity(title = "Retro Manga", status = ReadingStatus.READING)
        )
        val ch1Id = dao.insertChapter(
            ChapterEntity(
                titleId = titleId,
                name = "Глава 1",
                chapterNumber = 1f,
                sourceType = ChapterSourceType.ARCHIVE,
                sourcePath = "memory://ch1.cbz",
                pageCount = 10
            )
        )
        val ch2Id = dao.insertChapter(
            ChapterEntity(
                titleId = titleId,
                name = "Глава 2",
                chapterNumber = 2f,
                sourceType = ChapterSourceType.ARCHIVE,
                sourcePath = "memory://ch2.cbz",
                pageCount = 10
            )
        )

        // Open page 0 (not complete yet)
        val openReward = repository.updateReadingProgress(
            titleId = titleId,
            chapterId = ch1Id,
            pageIndex = 0,
            totalPages = 10,
            epochDayProvider = { 20_000L }
        )
        assertNull(openReward)

        val session = repository.observeLastReadSession().first()
        assertNotNull(session)
        assertEquals(ch1Id, session?.localChapterId)
        assertEquals("Retro Manga", session?.titleName)

        // Reach last page of ch1 -> unlocks "Первая глава" (+25 + 50 = 75 XP)
        val clearReward = repository.updateReadingProgress(
            titleId = titleId,
            chapterId = ch1Id,
            pageIndex = 9,
            totalPages = 10,
            epochDayProvider = { 20_000L }
        )
        assertNotNull(clearReward)
        assertEquals(75, clearReward?.xpEarned)
        assertTrue(clearReward?.unlockedAchievements?.contains("Первая глава") == true)

        // Revisiting last page of ch1 should NOT double-award XP
        val duplicateReward = repository.updateReadingProgress(
            titleId = titleId,
            chapterId = ch1Id,
            pageIndex = 9,
            totalPages = 10,
            epochDayProvider = { 20_000L }
        )
        assertNull(duplicateReward)

        // Complete ch2 on next day -> completes title & increments streak to 2
        val secondClear = repository.updateReadingProgress(
            titleId = titleId,
            chapterId = ch2Id,
            pageIndex = 9,
            totalPages = 10,
            epochDayProvider = { 20_001L }
        )
        assertNotNull(secondClear)
        assertTrue(secondClear?.unlockedAchievements?.contains("Завершён первый тайтл") == true)

        val stats = repository.observeReaderStats().first()
        assertEquals(2, stats.chaptersCompleted)
        assertEquals(1, stats.titlesCompleted)
        assertEquals(2, stats.currentStreakDays)
        assertTrue(stats.totalXp >= 250)
        assertEquals(MangaRepository.levelForXp(stats.totalXp), stats.level)

        // Deleting title clears last read session
        repository.deleteTitle(titleId)
        assertNull(repository.observeLastReadSession().first())
    }
}
