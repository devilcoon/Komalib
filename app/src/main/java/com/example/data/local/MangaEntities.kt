package com.example.data.local

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.TypeConverter
import com.example.data.model.ChapterSourceType
import com.example.data.model.DownloadStatus
import com.example.data.model.ReadingStatus

@Entity(tableName = "manga_titles")
data class MangaTitleEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val description: String = "",
    val genres: String = "",
    val status: ReadingStatus = ReadingStatus.READING,
    val coverUri: String? = null,
    val addedAt: Long = System.currentTimeMillis(),
    val lastReadChapterId: Long? = null,
    val lastReadAt: Long? = null,
    val sourceId: String? = null,
    val sourceUrl: String? = null,
    val isInLibrary: Boolean = true
)

@Entity(
    tableName = "chapters",
    foreignKeys = [
        ForeignKey(
            entity = MangaTitleEntity::class,
            parentColumns = ["id"],
            childColumns = ["titleId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["titleId"]),
        Index(value = ["titleId", "sourceChapterUrl"])
    ]
)
data class ChapterEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val titleId: Long,
    val name: String,
    val chapterNumber: Float,
    val sourceType: ChapterSourceType,
    val sourcePath: String,
    val pageCount: Int,
    val lastReadPage: Int = 0,
    val isRead: Boolean = false,
    val addedAt: Long = System.currentTimeMillis(),
    val sourceChapterUrl: String? = null,
    val releaseDate: String? = null,
    val sortOrder: Int = 0,
    val downloaded: Boolean = true,
    val localPath: String? = null
)

@Entity(
    tableName = "chapter_pages",
    foreignKeys = [
        ForeignKey(
            entity = ChapterEntity::class,
            parentColumns = ["id"],
            childColumns = ["chapterId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["chapterId"])]
)
data class ChapterPageEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val chapterId: Long,
    val pageIndex: Int,
    val pageLocator: String,
    val fileName: String
)

@Entity(tableName = "download_tasks")
data class DownloadTaskEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val workId: String = "",
    val sourceId: String,
    val titleUrl: String,
    val titleName: String,
    val titleCoverUrl: String? = null,
    val titleDescription: String = "",
    val titleGenres: String = "",
    val chapterUrl: String,
    val chapterName: String,
    val chapterNumber: Float,
    val status: DownloadStatus = DownloadStatus.QUEUED,
    val downloadedPages: Int = 0,
    val totalPages: Int = 0,
    val errorMessage: String? = null,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "online_chapter_progress",
    primaryKeys = ["sourceId", "chapterUrl"],
    indices = [Index(value = ["sourceId", "titleUrl"])]
)
data class OnlineChapterProgressEntity(
    val sourceId: String,
    val titleUrl: String,
    val chapterUrl: String,
    val chapterName: String,
    val chapterNumber: Float,
    val lastReadPage: Int = 0,
    val pageCount: Int = 0,
    val isRead: Boolean = false,
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "cover_palettes")
data class CoverPaletteEntity(
    @PrimaryKey val titleKey: String,
    val coverUri: String,
    val dominantArgb: Int?,
    val vibrantArgb: Int?,
    val mutedArgb: Int?,
    val darkMutedArgb: Int?,
    val updatedAt: Long = System.currentTimeMillis()
)

class RoomConverters {
    @TypeConverter
    fun fromReadingStatus(status: ReadingStatus): String = status.name

    @TypeConverter
    fun toReadingStatus(value: String): ReadingStatus =
        ReadingStatus.entries.firstOrNull { it.name == value } ?: ReadingStatus.READING

    @TypeConverter
    fun fromChapterSourceType(type: ChapterSourceType): String = type.name

    @TypeConverter
    fun toChapterSourceType(value: String): ChapterSourceType =
        ChapterSourceType.entries.firstOrNull { it.name == value } ?: ChapterSourceType.ARCHIVE

    @TypeConverter
    fun fromDownloadStatus(status: DownloadStatus): String = status.name

    @TypeConverter
    fun toDownloadStatus(value: String): DownloadStatus =
        DownloadStatus.entries.firstOrNull { it.name == value } ?: DownloadStatus.QUEUED
}
