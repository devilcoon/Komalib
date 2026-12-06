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
        OnlineChapterProgressEntity::class
    ],
    version = 3,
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

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "komalib_database"
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
