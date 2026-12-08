package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.example.data.model.DownloadStatus
import kotlinx.coroutines.flow.Flow

@Dao
interface DownloadDao {

    @Query("SELECT * FROM download_tasks ORDER BY createdAt DESC")
    fun observeAllTasks(): Flow<List<DownloadTaskEntity>>

    @Query("SELECT * FROM download_tasks WHERE sourceId = :sourceId AND titleUrl = :titleUrl ORDER BY chapterNumber ASC")
    fun observeTasksForTitle(sourceId: String, titleUrl: String): Flow<List<DownloadTaskEntity>>

    @Query("SELECT * FROM download_tasks WHERE id = :taskId")
    suspend fun getTaskById(taskId: Long): DownloadTaskEntity?

    @Query("SELECT * FROM download_tasks WHERE sourceId = :sourceId AND chapterUrl = :chapterUrl ORDER BY id DESC LIMIT 1")
    suspend fun getLatestTaskForChapter(sourceId: String, chapterUrl: String): DownloadTaskEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTask(task: DownloadTaskEntity): Long

    @Query("UPDATE download_tasks SET workId = :workId WHERE id = :taskId")
    suspend fun updateWorkId(taskId: Long, workId: String)

    @Query("UPDATE download_tasks SET status = :status, errorMessage = :errorMessage WHERE id = :taskId")
    suspend fun updateStatus(taskId: Long, status: DownloadStatus, errorMessage: String? = null)

    @Query("UPDATE download_tasks SET downloadedPages = :downloaded, totalPages = :total WHERE id = :taskId")
    suspend fun updateProgress(taskId: Long, downloaded: Int, total: Int)

    @Query("DELETE FROM download_tasks WHERE id = :taskId")
    suspend fun deleteTaskById(taskId: Long)

    @Query("DELETE FROM download_tasks WHERE status IN ('COMPLETED', 'CANCELLED')")
    suspend fun clearFinishedTasks()

    @Query("DELETE FROM download_tasks WHERE sourceId = :sourceId AND chapterUrl = :chapterUrl")
    suspend fun deleteTasksForChapter(sourceId: String, chapterUrl: String)
}
