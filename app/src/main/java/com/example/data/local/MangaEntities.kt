package com.example.data.local

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.TypeConverter
import com.example.data.model.ChapterSourceType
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
    val lastReadAt: Long? = null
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
    indices = [Index(value = ["titleId"])]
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
    val addedAt: Long = System.currentTimeMillis()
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
}
