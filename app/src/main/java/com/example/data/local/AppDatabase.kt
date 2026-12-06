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
        ReaderStatsEntity::class,
        AchievementEntity::class,
        LastReadSessionEntity::class,
        ChapterXpLogEntity::class
    ],
    version = 4,
    exportSchema = false
)
@TypeConverters(RoomConverters::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun mangaDao(): MangaDao
    abstract fun downloadDao(): DownloadDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        object AchievementIds {
            const val FIRST_CHAPTER = "first_chapter"
            const val TEN_CHAPTERS = "ten_chapters"
            const val HUNDRED_CHAPTERS = "hundred_chapters"
            const val FIRST_TITLE_COMPLETED = "first_title_completed"
            const val STREAK_7_DAYS = "streak_7_days"
        }

        val DEFAULT_ACHIEVEMENTS = listOf(
            AchievementEntity(
                id = AchievementIds.FIRST_CHAPTER,
                title = "Первая глава",
                description = "Прочитать первую главу до конца",
                target = 1
            ),
            AchievementEntity(
                id = AchievementIds.TEN_CHAPTERS,
                title = "10 глав",
                description = "Прочитать 10 глав манги или комиксов",
                target = 10
            ),
            AchievementEntity(
                id = AchievementIds.HUNDRED_CHAPTERS,
                title = "100 глав",
                description = "Прочитать 100 глав манги или комиксов",
                target = 100
            ),
            AchievementEntity(
                id = AchievementIds.FIRST_TITLE_COMPLETED,
                title = "Завершён первый тайтл",
                description = "Завершить первый тайтл в библиотеке",
                target = 1
            ),
            AchievementEntity(
                id = AchievementIds.STREAK_7_DAYS,
                title = "Серия 7 дней подряд",
                description = "Читать 7 дней подряд без перерыва",
                target = 7
            )
        )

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
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS reader_stats (
                        id INTEGER NOT NULL PRIMARY KEY,
                        totalXp INTEGER NOT NULL,
                        level INTEGER NOT NULL,
                        chaptersCompleted INTEGER NOT NULL,
                        titlesCompleted INTEGER NOT NULL,
                        currentStreakDays INTEGER NOT NULL,
                        lastReadDateEpochDay INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS achievements (
                        id TEXT NOT NULL PRIMARY KEY,
                        title TEXT NOT NULL,
                        description TEXT NOT NULL,
                        unlocked INTEGER NOT NULL,
                        unlockedAt INTEGER,
                        progress INTEGER NOT NULL,
                        target INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS last_read_session (
                        id INTEGER NOT NULL PRIMARY KEY,
                        isOnline INTEGER NOT NULL,
                        localTitleId INTEGER,
                        localChapterId INTEGER,
                        sourceId TEXT,
                        titleUrl TEXT,
                        chapterUrl TEXT,
                        titleName TEXT NOT NULL,
                        chapterName TEXT NOT NULL,
                        pageIndex INTEGER NOT NULL,
                        updatedAt INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS chapter_xp_log (
                        rewardKey TEXT NOT NULL PRIMARY KEY,
                        kind TEXT NOT NULL,
                        completedAt INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                seedGamificationSql(db)
            }
        }

        internal fun seedGamificationSql(db: SupportSQLiteDatabase) {
            db.execSQL(
                """
                INSERT OR IGNORE INTO reader_stats (
                    id, totalXp, level, chaptersCompleted, titlesCompleted, currentStreakDays, lastReadDateEpochDay
                ) VALUES (1, 0, 1, 0, 0, 0, 0)
                """.trimIndent()
            )
            DEFAULT_ACHIEVEMENTS.forEach { achievement ->
                db.execSQL(
                    """
                    INSERT OR IGNORE INTO achievements (
                        id, title, description, unlocked, unlockedAt, progress, target
                    ) VALUES (?, ?, ?, 0, NULL, 0, ?)
                    """.trimIndent(),
                    arrayOf<Any>(
                        achievement.id,
                        achievement.title,
                        achievement.description,
                        achievement.target
                    )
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
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4)
                    .addCallback(
                        object : Callback() {
                            override fun onCreate(db: SupportSQLiteDatabase) {
                                super.onCreate(db)
                                seedGamificationSql(db)
                            }
                        }
                    )
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
