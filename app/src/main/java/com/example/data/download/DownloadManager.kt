package com.example.data.download

import android.content.Context
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.example.data.local.DownloadDao
import com.example.data.local.DownloadTaskEntity
import com.example.data.local.MangaDao
import com.example.data.model.DownloadStatus
import com.example.data.sources.SourceChapter
import com.example.data.sources.SourceMangaDetails
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.sync.Mutex
import java.io.File
import java.security.MessageDigest
import java.util.UUID

class DownloadManager(
    private val context: Context,
    private val downloadDao: DownloadDao,
    private val mangaDao: MangaDao
) {
    val queueExecutionMutex = Mutex()
    private val workManager: WorkManager by lazy { WorkManager.getInstance(context) }

    fun observeAllTasks(): Flow<List<DownloadTaskEntity>> = downloadDao.observeAllTasks()

    fun observeTasksForTitle(sourceId: String, titleUrl: String): Flow<List<DownloadTaskEntity>> =
        downloadDao.observeTasksForTitle(sourceId, titleUrl)

    suspend fun enqueueChapter(
        sourceId: String,
        titleUrl: String,
        details: SourceMangaDetails,
        chapter: SourceChapter
    ) {
        val alreadyDownloaded = mangaDao.getDownloadedChapter(sourceId, titleUrl, chapter.url)
        if (alreadyDownloaded != null) return

        val existingTask = downloadDao.getLatestTaskForChapter(sourceId, chapter.url)
        if (existingTask != null) {
            when (existingTask.status) {
                DownloadStatus.QUEUED, DownloadStatus.DOWNLOADING -> return
                DownloadStatus.PAUSED, DownloadStatus.FAILED -> {
                    resumeTask(existingTask.id)
                    return
                }
                DownloadStatus.COMPLETED, DownloadStatus.CANCELLED -> Unit
            }
        }

        val taskId = downloadDao.insertTask(
            DownloadTaskEntity(
                sourceId = sourceId,
                titleUrl = titleUrl,
                titleName = details.title,
                titleCoverUrl = details.coverUrl,
                titleDescription = details.description,
                titleGenres = details.genres.joinToString(", "),
                chapterUrl = chapter.url,
                chapterName = chapter.name,
                chapterNumber = chapter.number,
                status = DownloadStatus.QUEUED
            )
        )
        scheduleWorker(taskId)
    }

    suspend fun enqueueAllChapters(
        sourceId: String,
        titleUrl: String,
        details: SourceMangaDetails,
        chapters: List<SourceChapter>
    ) {
        chapters.forEach { chapter ->
            enqueueChapter(sourceId, titleUrl, details, chapter)
        }
    }

    suspend fun pauseTask(taskId: Long) {
        val task = downloadDao.getTaskById(taskId) ?: return
        downloadDao.updateStatus(taskId, DownloadStatus.PAUSED, null)
        cancelWorker(task)
    }

    suspend fun resumeTask(taskId: Long) {
        val task = downloadDao.getTaskById(taskId) ?: return
        if (task.status == DownloadStatus.COMPLETED || task.status == DownloadStatus.CANCELLED) return
        downloadDao.updateStatus(taskId, DownloadStatus.QUEUED, null)
        scheduleWorker(taskId)
    }

    suspend fun cancelTask(taskId: Long) {
        val task = downloadDao.getTaskById(taskId) ?: return
        downloadDao.updateStatus(taskId, DownloadStatus.CANCELLED, null)
        cancelWorker(task)
        tempDirForChapter(task.sourceId, task.chapterUrl).deleteRecursively()
        downloadDao.deleteTaskById(taskId)
    }

    suspend fun clearFinishedTasks() {
        downloadDao.clearFinishedTasks()
    }

    suspend fun clearTasksForChapter(sourceId: String, chapterUrl: String) {
        downloadDao.deleteTasksForChapter(sourceId, chapterUrl)
    }

    fun tempDirForChapter(sourceId: String, chapterUrl: String): File {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest("$sourceId|$chapterUrl".toByteArray())
            .joinToString("") { "%02x".format(it) }
        return File(context.cacheDir, "download_tmp/$digest")
    }

    private suspend fun scheduleWorker(taskId: Long) {
        val request = OneTimeWorkRequestBuilder<ChapterDownloadWorker>()
            .setInputData(workDataOf(ChapterDownloadWorker.KEY_TASK_ID to taskId))
            .setConstraints(
                Constraints.Builder()
                    .setRequiredNetworkType(NetworkType.CONNECTED)
                    .build()
            )
            .build()

        downloadDao.updateWorkId(taskId, request.id.toString())
        workManager.enqueueUniqueWork(
            uniqueWorkName(taskId),
            ExistingWorkPolicy.REPLACE,
            request
        )
    }

    private fun cancelWorker(task: DownloadTaskEntity) {
        workManager.cancelUniqueWork(uniqueWorkName(task.id))
        if (task.workId.isNotBlank()) {
            runCatching { workManager.cancelWorkById(UUID.fromString(task.workId)) }
        }
    }

    private fun uniqueWorkName(taskId: Long) = "download_chapter_$taskId"
}
