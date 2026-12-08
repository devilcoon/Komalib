package com.example

import android.content.Context
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AppDatabase
import com.example.data.local.ChapterEntity
import com.example.data.model.ChapterSourceType
import com.example.data.repository.MangaRepository
import com.example.data.sources.SourceChapter
import com.example.data.storage.LocalFileImporter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class OnlineLibraryChaptersTest {

    private lateinit var context: Context
    private lateinit var db: AppDatabase
    private lateinit var repository: MangaRepository

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repository = MangaRepository(db.mangaDao(), LocalFileImporter(context))
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun `adding online title saves all chapters with metadata and downloaded flags`() = runTest {
        val remoteChapters = listOf(
            SourceChapter(name = "Глава 1 (01.04.2024)", url = "https://com-x.life/reader/1/1", number = 1f, date = "01.04.2024"),
            SourceChapter(name = "Глава 2 (08.04.2024)", url = "https://com-x.life/reader/1/2", number = 2f, date = "08.04.2024")
        )

        val titleId = repository.ensureOnlineTitleInLibrary(
            sourceId = "comx",
            titleUrl = "https://com-x.life/1-test.html",
            titleName = "Тестовый комикс",
            description = "Описание",
            genres = "Экшен",
            coverUrl = "https://com-x.life/cover.jpg",
            chapters = remoteChapters
        )

        val stored = repository.getChaptersForTitle(titleId)
        assertEquals(2, stored.size)
        assertEquals("Глава 1 (01.04.2024)", stored[0].name)
        assertEquals(1f, stored[0].chapterNumber)
        assertEquals("https://com-x.life/reader/1/1", stored[0].sourceChapterUrl)
        assertEquals("01.04.2024", stored[0].releaseDate)
        assertEquals(0, stored[0].sortOrder)
        assertEquals(ChapterSourceType.ONLINE, stored[0].sourceType)
        assertFalse(stored[0].downloaded)
        assertNull(stored[0].localPath)
        assertFalse(stored[0].isRead)
        assertEquals(0, stored[0].lastReadPage)
        assertEquals(1, stored[1].sortOrder)
    }

    @Test
    fun `previously downloaded chapter is matched by url when full list is added`() = runTest {
        repository.saveDownloadedCbzChapter(
            sourceId = "comx",
            titleUrl = "https://com-x.life/2-test.html",
            titleName = "Комикс 2",
            titleDescription = "",
            titleGenres = "",
            titleCoverUrl = null,
            chapterUrl = "https://com-x.life/reader/2/20",
            chapterName = "Глава 2",
            chapterNumber = 2f,
            cbzPath = "/tmp/ch2.cbz",
            pageLocators = listOf("/tmp/ch2.cbz#001.jpg" to "001.jpg")
        )

        val titleId = repository.ensureOnlineTitleInLibrary(
            sourceId = "comx",
            titleUrl = "https://com-x.life/2-test.html",
            titleName = "Комикс 2",
            description = "",
            genres = "",
            coverUrl = null,
            chapters = listOf(
                SourceChapter("Глава 1", "https://com-x.life/reader/2/10", 1f, "01.01.2024"),
                SourceChapter("Глава 2", "https://com-x.life/reader/2/20", 2f, "02.01.2024"),
                SourceChapter("Глава 3", "https://com-x.life/reader/2/30", 3f, "03.01.2024")
            )
        )

        val chapters = repository.getChaptersForTitle(titleId)
        assertEquals(3, chapters.size)
        assertFalse(chapters[0].downloaded)
        assertTrue(chapters[1].downloaded)
        assertEquals("/tmp/ch2.cbz", chapters[1].localPath)
        assertFalse(chapters[2].downloaded)

        val downloadedUrls = repository.observeDownloadedChapterUrls("comx", "https://com-x.life/2-test.html").first()
        assertEquals(listOf("https://com-x.life/reader/2/20"), downloadedUrls)
    }

    @Test
    fun `syncOnlineChapters adds new chapters without losing read or downloaded state`() = runTest {
        val titleId = repository.ensureOnlineTitleInLibrary(
            sourceId = "comx",
            titleUrl = "https://com-x.life/3-test.html",
            titleName = "Комикс 3",
            description = "",
            genres = "",
            coverUrl = null,
            chapters = listOf(
                SourceChapter("Глава 1", "https://com-x.life/reader/3/1", 1f, "01.01.2024"),
                SourceChapter("Глава 2", "https://com-x.life/reader/3/2", 2f, "02.01.2024")
            )
        )

        val initial = repository.getChaptersForTitle(titleId)
        repository.toggleChapterRead(initial[0].id, true)
        repository.saveDownloadedCbzChapter(
            sourceId = "comx",
            titleUrl = "https://com-x.life/3-test.html",
            titleName = "Комикс 3",
            titleDescription = "",
            titleGenres = "",
            titleCoverUrl = null,
            chapterUrl = "https://com-x.life/reader/3/2",
            chapterName = "Глава 2",
            chapterNumber = 2f,
            cbzPath = "/tmp/c3_2.cbz",
            pageLocators = listOf("/tmp/c3_2.cbz#1.jpg" to "1.jpg")
        )

        val added = repository.syncOnlineChapters(
            titleId = titleId,
            sourceId = "comx",
            titleUrl = "https://com-x.life/3-test.html",
            remoteChapters = listOf(
                SourceChapter("Глава 1", "https://com-x.life/reader/3/1", 1f, "01.01.2024"),
                SourceChapter("Глава 2", "https://com-x.life/reader/3/2", 2f, "02.01.2024"),
                SourceChapter("Глава 3", "https://com-x.life/reader/3/3", 3f, "03.01.2024")
            )
        )

        assertEquals(1, added)
        val after = repository.getChaptersForTitle(titleId)
        assertEquals(3, after.size)
        assertTrue(after[0].isRead)
        assertTrue(after[1].downloaded)
        assertEquals("/tmp/c3_2.cbz", after[1].localPath)
        assertFalse(after[2].downloaded)
        assertFalse(after[2].isRead)
    }

    @Test
    fun `deleteChapterDownload keeps chapter and read progress while clearing localPath`() = runTest {
        val titleId = repository.ensureOnlineTitleInLibrary(
            sourceId = "comx",
            titleUrl = "https://com-x.life/4-test.html",
            titleName = "Комикс 4",
            description = "",
            genres = "",
            coverUrl = null,
            chapters = listOf(SourceChapter("Глава 1", "https://com-x.life/reader/4/1", 1f, "01.01.2024"))
        )
        repository.saveDownloadedCbzChapter(
            sourceId = "comx",
            titleUrl = "https://com-x.life/4-test.html",
            titleName = "Комикс 4",
            titleDescription = "",
            titleGenres = "",
            titleCoverUrl = null,
            chapterUrl = "https://com-x.life/reader/4/1",
            chapterName = "Глава 1",
            chapterNumber = 1f,
            cbzPath = "/tmp/c4_1.cbz",
            pageLocators = listOf("/tmp/c4_1.cbz#1.jpg" to "1.jpg")
        )
        val downloaded = repository.getChaptersForTitle(titleId).single()
        repository.toggleChapterRead(downloaded.id, true)

        val latest = repository.getChapterById(downloaded.id)!!
        repository.deleteChapterDownload(latest)

        val reverted = repository.getChapterById(downloaded.id)!!
        assertFalse(reverted.downloaded)
        assertNull(reverted.localPath)
        assertEquals(ChapterSourceType.ONLINE, reverted.sourceType)
        assertTrue(reverted.isRead)
    }

    @Test
    fun `migration 5 to 6 adds chapter columns and marks existing chapters downloaded`() {
        val dbName = "migration_5_6_test.db"
        context.deleteDatabase(dbName)

        val helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(dbName)
                .callback(object : SupportSQLiteOpenHelper.Callback(5) {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        db.execSQL(
                            "CREATE TABLE IF NOT EXISTS manga_titles (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, title TEXT NOT NULL, description TEXT NOT NULL, genres TEXT NOT NULL, status TEXT NOT NULL, coverUri TEXT, addedAt INTEGER NOT NULL, lastReadChapterId INTEGER, lastReadAt INTEGER, sourceId TEXT, sourceUrl TEXT, isInLibrary INTEGER NOT NULL)"
                        )
                        db.execSQL(
                            "CREATE TABLE IF NOT EXISTS chapters (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, titleId INTEGER NOT NULL, name TEXT NOT NULL, chapterNumber REAL NOT NULL, sourceType TEXT NOT NULL, sourcePath TEXT NOT NULL, pageCount INTEGER NOT NULL, lastReadPage INTEGER NOT NULL, isRead INTEGER NOT NULL, addedAt INTEGER NOT NULL, sourceChapterUrl TEXT, FOREIGN KEY(titleId) REFERENCES manga_titles(id) ON DELETE CASCADE)"
                        )
                        db.execSQL("INSERT INTO manga_titles (id, title, description, genres, status, addedAt, isInLibrary) VALUES (1, 'Local', '', '', 'READING', 100, 1)")
                        db.execSQL("INSERT INTO chapters (id, titleId, name, chapterNumber, sourceType, sourcePath, pageCount, lastReadPage, isRead, addedAt) VALUES (10, 1, 'Ch 1', 1.0, 'ARCHIVE', '/data/ch1.cbz', 12, 3, 0, 100)")
                    }

                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
                })
                .build()
        )

        val sqlDb = helper.writableDatabase
        AppDatabase.MIGRATION_5_6.migrate(sqlDb)

        sqlDb.query("SELECT downloaded, localPath, sortOrder, releaseDate FROM chapters WHERE id = 10").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals(1, c.getInt(0))
            assertEquals("/data/ch1.cbz", c.getString(1))
            assertEquals(0, c.getInt(2))
            assertTrue(c.isNull(3))
        }

        sqlDb.close()
        helper.close()
        context.deleteDatabase(dbName)
    }
}
