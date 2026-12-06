package com.example.data.download

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.WorkerParameters
import com.example.KomaLibApp
import com.example.R
import com.example.data.model.DownloadStatus
import com.example.data.network.AuthRequiredException
import com.example.data.network.CaptchaCancelledException
import com.example.data.network.ChapterNotFoundException
import com.example.data.network.GuardFailedException
import com.example.data.network.NoNetworkException
import com.example.data.network.toReadableSourceError
import com.example.data.sources.ComXSource
import com.example.data.sources.MangaSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.concurrent.atomic.AtomicInteger

class ChapterDownloadWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    private val app: KomaLibApp
        get() = applicationContext as KomaLibApp

    private val notificationManager: NotificationManager by lazy {
        applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    }

    override suspend fun doWork(): Result {
        val taskId = inputData.getLong(KEY_TASK_ID, -1L)
        if (taskId <= 0L) return Result.failure()

        ensureNotificationChannel()

        val downloadDao = app.downloadDao
        val task = downloadDao.getTaskById(taskId) ?: return Result.success()
        if (task.status == DownloadStatus.CANCELLED || task.status == DownloadStatus.PAUSED) {
            return Result.success()
        }

        return app.downloadManager.queueExecutionMutex.withLock {
            val currentTask = downloadDao.getTaskById(taskId) ?: return@withLock Result.success()
            if (currentTask.status == DownloadStatus.CANCELLED ||
                currentTask.status == DownloadStatus.PAUSED ||
                isStopped
            ) {
                return@withLock Result.success()
            }

            try {
                runCatching {
                    setForeground(
                        buildForegroundInfo(
                            taskId = taskId,
                            title = currentTask.titleName,
                            subtitle = "${currentTask.chapterName} • Подготовка…",
                            progress = 0,
                            max = 0,
                            indeterminate = true
                        )
                    )
                }

                downloadDao.updateStatus(taskId, DownloadStatus.DOWNLOADING, null)

                val source = app.sourceRegistry.getById(currentTask.sourceId)
                    ?: throw IllegalStateException("Источник не найден: ${currentTask.sourceId}")

                val pageUrls = source.getPages(currentTask.chapterUrl)
                if (pageUrls.isEmpty()) {
                    throw ChapterNotFoundException("Глава не найдена или не содержит страниц")
                }

                val totalPages = pageUrls.size
                downloadDao.updateProgress(taskId, 0, totalPages)

                val tempDir = app.downloadManager.tempDirForChapter(
                    currentTask.sourceId,
                    currentTask.chapterUrl
                ).apply { mkdirs() }

                val completedCount = AtomicInteger(0)
                val concurrencySemaphore = Semaphore(permits = 3)
                val refererForImages = if (source is ComXSource) {
                    "${source.baseUrl}/"
                } else {
                    currentTask.chapterUrl
                }

                val pageFiles: List<File> = coroutineScope {
                    pageUrls.mapIndexed { index, imageUrl ->
                        async(Dispatchers.IO) {
                            concurrencySemaphore.withPermit {
                                if (isStopped) {
                                    throw CancellationException("Stopped")
                                }
                                val latest = downloadDao.getTaskById(taskId)
                                if (latest == null ||
                                    latest.status == DownloadStatus.PAUSED ||
                                    latest.status == DownloadStatus.CANCELLED
                                ) {
                                    throw CancellationException("Paused or cancelled")
                                }

                                val existing = findExistingPageFile(tempDir, index)
                                val savedFile = if (existing != null && existing.length() > 0L) {
                                    existing
                                } else {
                                    val (bytes, contentType) = downloadImageWithFallback(
                                        source = source,
                                        imageUrl = imageUrl,
                                        refererUrl = refererForImages
                                    )
                                    val ext = resolveImageExtension(imageUrl, contentType)
                                    val fileName = "%04d.%s".format(index + 1, ext)
                                    val targetFile = File(tempDir, fileName)
                                    val tmpFile = File(tempDir, "$fileName.part")
                                    FileOutputStream(tmpFile).use { out -> out.write(bytes) }
                                    if (!tmpFile.renameTo(targetFile)) {
                                        tmpFile.copyTo(targetFile, overwrite = true)
                                        tmpFile.delete()
                                    }
                                    targetFile
                                }

                                val done = completedCount.incrementAndGet()
                                downloadDao.updateProgress(taskId, done, totalPages)
                                runCatching {
                                    setForeground(
                                        buildForegroundInfo(
                                            taskId = taskId,
                                            title = currentTask.titleName,
                                            subtitle = "${currentTask.chapterName} • $done / $totalPages",
                                            progress = done,
                                            max = totalPages,
                                            indeterminate = false
                                        )
                                    )
                                }
                                savedFile
                            }
                        }
                    }.awaitAll()
                }

                val packed = app.chapterCbzSaver.packAndSaveCbz(
                    titleName = currentTask.titleName,
                    chapterName = currentTask.chapterName,
                    pageFiles = pageFiles
                )

                app.mangaRepository.saveDownloadedCbzChapter(
                    sourceId = currentTask.sourceId,
                    titleUrl = currentTask.titleUrl,
                    titleName = currentTask.titleName,
                    titleDescription = currentTask.titleDescription,
                    titleGenres = currentTask.titleGenres,
                    titleCoverUrl = currentTask.titleCoverUrl,
                    chapterUrl = currentTask.chapterUrl,
                    chapterName = currentTask.chapterName,
                    chapterNumber = currentTask.chapterNumber,
                    cbzPath = packed.destinationPath,
                    pageLocators = packed.pageLocators
                )

                downloadDao.updateProgress(taskId, totalPages, totalPages)
                downloadDao.updateStatus(taskId, DownloadStatus.COMPLETED, null)
                tempDir.deleteRecursively()

                Result.success()
            } catch (cancel: CancellationException) {
                val latest = downloadDao.getTaskById(taskId)
                if (latest != null &&
                    latest.status != DownloadStatus.PAUSED &&
                    latest.status != DownloadStatus.CANCELLED
                ) {
                    downloadDao.updateStatus(taskId, DownloadStatus.PAUSED, null)
                }
                Result.success()
            } catch (err: Throwable) {
                downloadDao.updateStatus(
                    taskId,
                    DownloadStatus.FAILED,
                    err.toReadableSourceError()
                )
                Result.failure()
            }
        }
    }

    private suspend fun downloadImageWithFallback(
        source: MangaSource,
        imageUrl: String,
        refererUrl: String
    ): Pair<ByteArray, String?> {
        return try {
            val result = app.networkClient.downloadImageBytes(
                sourceId = source.id,
                imageUrl = imageUrl,
                refererUrl = refererUrl
            )
            if (source is ComXSource) {
                source.rememberWorkingHostFromUrl(imageUrl)
            }
            result
        } catch (err: Throwable) {
            if (err is CancellationException ||
                err is NoNetworkException ||
                err is AuthRequiredException ||
                err is GuardFailedException ||
                err is CaptchaCancelledException
            ) {
                throw err
            }
            val fallbackUrl = (source as? ComXSource)?.alternateImageUrl(imageUrl) ?: throw err
            val fallbackResult = app.networkClient.downloadImageBytes(
                sourceId = source.id,
                imageUrl = fallbackUrl,
                refererUrl = refererUrl
            )
            source.rememberWorkingHostFromUrl(fallbackUrl)
            fallbackResult
        }
    }

    private fun findExistingPageFile(dir: File, index: Int): File? {
        val prefix = "%04d.".format(index + 1)
        return dir.listFiles()?.firstOrNull { file ->
            file.isFile && file.name.startsWith(prefix) && !file.name.endsWith(".part")
        }
    }

    private fun resolveImageExtension(url: String, contentType: String?): String {
        val mimeExt = when {
            contentType == null -> null
            contentType.contains("png", ignoreCase = true) -> "png"
            contentType.contains("webp", ignoreCase = true) -> "webp"
            contentType.contains("gif", ignoreCase = true) -> "gif"
            contentType.contains("jpeg", ignoreCase = true) ||
                contentType.contains("jpg", ignoreCase = true) -> "jpg"
            else -> null
        }
        if (mimeExt != null) return mimeExt

        val cleanPath = url.substringBefore('?').substringBefore('#')
        val ext = cleanPath.substringAfterLast('.', "").lowercase()
        return if (ext in setOf("jpg", "jpeg", "png", "webp", "gif")) ext else "jpg"
    }

    private fun ensureNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                applicationContext.getString(R.string.download_channel_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = applicationContext.getString(R.string.download_channel_desc)
            }
            notificationManager.createNotificationChannel(channel)
        }
    }

    private fun buildForegroundInfo(
        taskId: Long,
        title: String,
        subtitle: String,
        progress: Int,
        max: Int,
        indeterminate: Boolean
    ): ForegroundInfo {
        val notification = NotificationCompat.Builder(applicationContext, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle(title)
            .setContentText(subtitle)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setProgress(max, progress, indeterminate)
            .build()

        val notificationId = NOTIFICATION_BASE_ID + (taskId % 10000).toInt()
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ForegroundInfo(
                notificationId,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            )
        } else {
            ForegroundInfo(notificationId, notification)
        }
    }

    companion object {
        const val KEY_TASK_ID = "task_id"
        private const val CHANNEL_ID = "komalib_downloads"
        private const val NOTIFICATION_BASE_ID = 4100
    }
}
