package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        MangaTitleEntity::class,
        ChapterEntity::class,
        ChapterPageEntity::class,
        DownloadTaskEntity::class,
        OnlineChapterProgressEntity::class,
        CoverPaletteEntity::class
    ],
    version = 6,
    exportSchema = false
)
@TypeConverters(RoomConverters::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun mangaDao(): MangaDao
    abstract fun downloadDao(): DownloadDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE manga_titles ADD COLUMN sourceId TEXT")
                db.execSQL("ALTER TABLE manga_titles ADD COLUMN sourceUrl TEXT")
                db.execSQL("ALTER TABLE chapters ADD COLUMN sourceChapterUrl TEXT")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS download_tasks (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        workId TEXT NOT NULL,
                        sourceId TEXT NOT NULL,
                        titleUrl TEXT NOT NULL,
                        titleName TEXT NOT NULL,
                        titleCoverUrl TEXT,
                        titleDescription TEXT NOT NULL,
                        titleGenres TEXT NOT NULL,
                        chapterUrl TEXT NOT NULL,
                        chapterName TEXT NOT NULL,
                        chapterNumber REAL NOT NULL,
                        status TEXT NOT NULL,
                        downloadedPages INTEGER NOT NULL,
                        totalPages INTEGER NOT NULL,
                        errorMessage TEXT,
                        createdAt INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE manga_titles ADD COLUMN isInLibrary INTEGER NOT NULL DEFAULT 1")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS online_chapter_progress (
                        sourceId TEXT NOT NULL,
                        titleUrl TEXT NOT NULL,
                        chapterUrl TEXT NOT NULL,
                        chapterName TEXT NOT NULL,
                        chapterNumber REAL NOT NULL,
                        lastReadPage INTEGER NOT NULL,
                        pageCount INTEGER NOT NULL,
                        isRead INTEGER NOT NULL,
                        updatedAt INTEGER NOT NULL,
                        PRIMARY KEY(sourceId, chapterUrl)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS index_online_chapter_progress_sourceId_titleUrl ON online_chapter_progress(sourceId, titleUrl)"
                )
            }
        }

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // Historical v4 tables; dropped cleanly in MIGRATION_4_5.
                db.execSQL("CREATE TABLE IF NOT EXISTS reader_stats (id INTEGER NOT NULL PRIMARY KEY, totalXp INTEGER NOT NULL, level INTEGER NOT NULL, chaptersCompleted INTEGER NOT NULL, titlesCompleted INTEGER NOT NULL, currentStreakDays INTEGER NOT NULL, lastReadDateEpochDay INTEGER NOT NULL)")
                db.execSQL("CREATE TABLE IF NOT EXISTS achievements (id TEXT NOT NULL PRIMARY KEY, title TEXT NOT NULL, description TEXT NOT NULL, unlocked INTEGER NOT NULL, unlockedAt INTEGER, progress INTEGER NOT NULL, target INTEGER NOT NULL)")
                db.execSQL("CREATE TABLE IF NOT EXISTS last_read_session (id INTEGER NOT NULL PRIMARY KEY, isOnline INTEGER NOT NULL, localTitleId INTEGER, localChapterId INTEGER, sourceId TEXT, titleUrl TEXT, chapterUrl TEXT, titleName TEXT NOT NULL, chapterName TEXT NOT NULL, pageIndex INTEGER NOT NULL, updatedAt INTEGER NOT NULL)")
                db.execSQL("CREATE TABLE IF NOT EXISTS chapter_xp_log (rewardKey TEXT NOT NULL PRIMARY KEY, kind TEXT NOT NULL, completedAt INTEGER NOT NULL)")
            }
        }

        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("DROP TABLE IF EXISTS reader_stats")
                db.execSQL("DROP TABLE IF EXISTS achievements")
                db.execSQL("DROP TABLE IF EXISTS last_read_session")
                db.execSQL("DROP TABLE IF EXISTS chapter_xp_log")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS cover_palettes (
                        titleKey TEXT NOT NULL PRIMARY KEY,
                        coverUri TEXT NOT NULL,
                        dominantArgb INTEGER,
                        vibrantArgb INTEGER,
                        mutedArgb INTEGER,
                        darkMutedArgb INTEGER,
                        updatedAt INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE chapters ADD COLUMN releaseDate TEXT")
                db.execSQL("ALTER TABLE chapters ADD COLUMN sortOrder INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE chapters ADD COLUMN downloaded INTEGER NOT NULL DEFAULT 1")
                db.execSQL("ALTER TABLE chapters ADD COLUMN localPath TEXT")
                db.execSQL("UPDATE chapters SET localPath = sourcePath WHERE sourcePath != ''")
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS index_chapters_titleId_sourceChapterUrl ON chapters(titleId, sourceChapterUrl)"
                )
            }
        }

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "komalib_database"
                )
                    .addMigrations(
                        MIGRATION_1_2,
                        MIGRATION_2_3,
                        MIGRATION_3_4,
                        MIGRATION_4_5,
                        MIGRATION_5_6
                    )
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
