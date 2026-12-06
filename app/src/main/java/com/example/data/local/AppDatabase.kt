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
        DownloadTaskEntity::class
    ],
    version = 2,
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

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "komalib_database"
                )
                    .addMigrations(MIGRATION_1_2)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
