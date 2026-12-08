package com.example.data.repository

import android.net.Uri
import com.example.data.local.ChapterEntity
import com.example.data.local.ChapterPageEntity
import com.example.data.local.MangaDao
import com.example.data.local.MangaTitleEntity
import com.example.data.local.MangaTitleWithChapters
import com.example.data.local.OnlineChapterProgressEntity
import com.example.data.model.ChapterSourceType
import com.example.data.model.ReadingStatus
import com.example.data.sources.SourceChapter
import com.example.data.storage.ImportedChapterData
import com.example.data.storage.LocalFileImporter
import com.example.util.NaturalOrderComparator
import kotlinx.coroutines.flow.Flow

class MangaRepository(
    private val dao: MangaDao,
    private val importer: LocalFileImporter
) {
    val allTitlesWithChapters: Flow<List<MangaTitleWithChapters>> = dao.observeAllTitlesWithChapters()
    val allTitles: Flow<List<MangaTitleEntity>> = dao.observeAllTitles()

    fun observeTitleWithChapters(titleId: Long): Flow<MangaTitleWithChapters?> =
        dao.observeTitleWithChapters(titleId)

    fun observeChapter(chapterId: Long): Flow<ChapterEntity?> =
        dao.observeChapterById(chapterId)

    fun observePagesForChapter(chapterId: Long): Flow<List<ChapterPageEntity>> =
        dao.observePagesForChapter(chapterId)

    suspend fun getChaptersForTitle(titleId: Long): List<ChapterEntity> =
        dao.getChaptersForTitle(titleId)

    suspend fun getChapterById(chapterId: Long): ChapterEntity? =
        dao.getChapterById(chapterId)

    suspend fun prepareArchiveImport(
        archiveUri: Uri,
        storageFolderUri: String?
    ): Result<ImportedChapterData> = importer.importArchive(archiveUri, storageFolderUri)

    suspend fun prepareFolderImport(treeUri: Uri): Result<ImportedChapterData> =
        importer.importFolder(treeUri)

    suspend fun saveImportedChapterToNewTitle(
        titleName: String,
        description: String,
        genres: String,
        status: ReadingStatus,
        chapterName: String,
        imported: ImportedChapterData
    ): Long {
        val now = System.currentTimeMillis()
        val titleId = dao.insertTitle(
            MangaTitleEntity(
                title = titleName.trim().ifBlank { imported.suggestedTitleName },
                description = description.trim(),
                genres = genres.trim(),
                status = status,
                coverUri = imported.coverUri,
                addedAt = now
            )
        )
        insertChapterUnderTitle(titleId, chapterName, imported)
        return titleId
    }

    suspend fun saveImportedChapterToExistingTitle(
        titleId: Long,
        chapterName: String,
        imported: ImportedChapterData
    ): Long {
        val existingTitle = dao.getTitleById(titleId)
        if (existingTitle != null && existingTitle.coverUri.isNullOrBlank() && imported.coverUri != null) {
            dao.updateTitle(existingTitle.copy(coverUri = imported.coverUri))
        }
        return insertChapterUnderTitle(titleId, chapterName, imported)
    }

    private suspend fun insertChapterUnderTitle(
        titleId: Long,
        chapterName: String,
        imported: ImportedChapterData
    ): Long {
        val existingChapters = dao.getChaptersForTitle(titleId)
        val fallbackNum = (existingChapters.size + 1).toFloat()
        val cleanName = chapterName.trim().ifBlank { imported.suggestedChapterName }
        val chapterNumber = NaturalOrderComparator.extractLeadingChapterNumber(cleanName, fallbackNum)

        val chapter = ChapterEntity(
            titleId = titleId,
            name = cleanName,
            chapterNumber = chapterNumber,
            sourceType = imported.sourceType,
            sourcePath = imported.sourcePath,
            pageCount = imported.pageLocators.size,
            lastReadPage = 0,
            isRead = false,
            addedAt = System.currentTimeMillis(),
            downloaded = true,
            localPath = imported.sourcePath
        )
        val pages = imported.pageLocators.mapIndexed { index, (locator, fileName) ->
            ChapterPageEntity(
                chapterId = 0,
                pageIndex = index,
                pageLocator = locator,
                fileName = fileName
            )
        }
        return dao.insertChapterWithPages(chapter, pages)
    }

    suspend fun updateTitleMetadata(
        titleId: Long,
        title: String,
        description: String,
        genres: String,
        status: ReadingStatus
    ) {
        val current = dao.getTitleById(titleId) ?: return
        dao.updateTitle(
            current.copy(
                title = title.trim().ifBlank { current.title },
                description = description.trim(),
                genres = genres.trim(),
                status = status
            )
        )
    }

    suspend fun updateTitleStatus(titleId: Long, status: ReadingStatus) {
        dao.updateTitleStatus(titleId, status)
    }

    suspend fun updateTitleCover(titleId: Long, coverUri: String) {
        val current = dao.getTitleById(titleId) ?: return
        dao.updateTitle(current.copy(coverUri = coverUri))
        dao.deleteCoverPalette("local_$titleId")
    }

    suspend fun deleteTitle(titleId: Long) {
        val chapters = dao.getChaptersForTitle(titleId)
        chapters.filter { it.downloaded && it.sourceType == ChapterSourceType.ARCHIVE }
            .forEach { importer.deleteManagedArchiveIfOwned(it.localPath ?: it.sourcePath) }
        dao.deleteCoverPalette("local_$titleId")
        dao.deleteTitleById(titleId)
    }

    suspend fun deleteChapter(chapter: ChapterEntity) {
        if (chapter.downloaded && chapter.sourceType == ChapterSourceType.ARCHIVE) {
            importer.deleteManagedArchiveIfOwned(chapter.localPath ?: chapter.sourcePath)
        }
        dao.deleteChapterById(chapter.id)
    }

    suspend fun deleteChapterDownload(chapter: ChapterEntity) {
        val path = chapter.localPath ?: chapter.sourcePath
        if (path.isNotBlank() && chapter.sourceType == ChapterSourceType.ARCHIVE) {
            importer.deleteManagedArchiveIfOwned(path)
        }
        dao.deletePagesForChapter(chapter.id)
        dao.updateChapter(
            chapter.copy(
                sourceType = ChapterSourceType.ONLINE,
                sourcePath = "",
                localPath = null,
                downloaded = false
            )
        )
    }

    suspend fun updateReadingProgress(
        titleId: Long,
        chapterId: Long,
        pageIndex: Int,
        totalPages: Int,
        markReadIfLastPage: Boolean = true
    ) {
        val chapter = dao.getChapterById(chapterId) ?: return
        val now = System.currentTimeMillis()
        val clampedPage = pageIndex.coerceIn(0, (totalPages - 1).coerceAtLeast(0))
        val reachedEnd = markReadIfLastPage && totalPages > 0 && clampedPage >= totalPages - 1
        val newIsRead = chapter.isRead || reachedEnd
        dao.updateChapterProgress(chapterId, clampedPage, newIsRead)
        dao.updateLastReadChapter(titleId, chapterId, now)

        val title = dao.getTitleById(titleId)
        val sourceChapterUrl = chapter.sourceChapterUrl
        if (!sourceChapterUrl.isNullOrBlank() && title?.sourceId != null && !title.sourceUrl.isNullOrBlank()) {
            val existingOnline = dao.getOnlineChapterProgress(title.sourceId, sourceChapterUrl)
            dao.upsertOnlineChapterProgress(
                OnlineChapterProgressEntity(
                    sourceId = title.sourceId,
                    titleUrl = title.sourceUrl,
                    chapterUrl = sourceChapterUrl,
                    chapterName = chapter.name,
                    chapterNumber = chapter.chapterNumber,
                    lastReadPage = clampedPage,
                    pageCount = totalPages.coerceAtLeast(chapter.pageCount),
                    isRead = (existingOnline?.isRead == true) || newIsRead,
                    updatedAt = now
                )
            )
        }
    }

    suspend fun toggleChapterRead(chapterId: Long, isRead: Boolean) {
        dao.setChapterRead(chapterId, isRead)
        val chapter = dao.getChapterById(chapterId) ?: return
        val title = dao.getTitleById(chapter.titleId) ?: return
        val sourceChapterUrl = chapter.sourceChapterUrl
        if (!sourceChapterUrl.isNullOrBlank() && title.sourceId != null && !title.sourceUrl.isNullOrBlank()) {
            val existing = dao.getOnlineChapterProgress(title.sourceId, sourceChapterUrl)
            dao.upsertOnlineChapterProgress(
                OnlineChapterProgressEntity(
                    sourceId = title.sourceId,
                    titleUrl = title.sourceUrl,
                    chapterUrl = sourceChapterUrl,
                    chapterName = chapter.name,
                    chapterNumber = chapter.chapterNumber,
                    lastReadPage = existing?.lastReadPage ?: chapter.lastReadPage,
                    pageCount = existing?.pageCount ?: chapter.pageCount,
                    isRead = isRead,
                    updatedAt = System.currentTimeMillis()
                )
            )
        }
    }

    suspend fun getTitleBySource(sourceId: String, sourceUrl: String): MangaTitleEntity? =
        dao.getTitleBySource(sourceId, sourceUrl)

    fun observeTitleBySource(sourceId: String, sourceUrl: String): Flow<MangaTitleEntity?> =
        dao.observeTitleBySource(sourceId, sourceUrl)

    fun observeDownloadedChapterUrls(sourceId: String, titleUrl: String): Flow<List<String>> =
        dao.observeDownloadedChapterUrls(sourceId, titleUrl)

    fun observeOnlineChapterProgress(
        sourceId: String,
        titleUrl: String
    ): Flow<List<OnlineChapterProgressEntity>> =
        dao.observeOnlineChapterProgressForTitle(sourceId, titleUrl)

    suspend fun getOnlineChapterProgress(
        sourceId: String,
        chapterUrl: String
    ): OnlineChapterProgressEntity? = dao.getOnlineChapterProgress(sourceId, chapterUrl)

    suspend fun getDownloadedChapter(
        sourceId: String,
        titleUrl: String,
        chapterUrl: String
    ): ChapterEntity? = dao.getDownloadedChapter(sourceId, titleUrl, chapterUrl)

    suspend fun ensureOnlineTitleVisited(
        sourceId: String,
        titleUrl: String,
        titleName: String,
        description: String,
        genres: String,
        coverUrl: String?
    ): Long {
        val existing = dao.getTitleBySource(sourceId, titleUrl)
        if (existing != null) return existing.id
        return dao.insertTitle(
            MangaTitleEntity(
                title = titleName.ifBlank { "Без названия" },
                description = description,
                genres = genres,
                status = ReadingStatus.READING,
                coverUri = coverUrl,
                addedAt = System.currentTimeMillis(),
                sourceId = sourceId,
                sourceUrl = titleUrl,
                isInLibrary = false
            )
        )
    }

    suspend fun ensureOnlineTitleInLibrary(
        sourceId: String,
        titleUrl: String,
        titleName: String,
        description: String,
        genres: String,
        coverUrl: String?,
        chapters: List<SourceChapter> = emptyList()
    ): Long {
        val existing = dao.getTitleBySource(sourceId, titleUrl)
        val titleId = if (existing != null) {
            if (!existing.isInLibrary) {
                dao.updateTitle(
                    existing.copy(
                        isInLibrary = true,
                        addedAt = System.currentTimeMillis(),
                        title = titleName.ifBlank { existing.title },
                        description = description.ifBlank { existing.description },
                        genres = genres.ifBlank { existing.genres },
                        coverUri = coverUrl ?: existing.coverUri
                    )
                )
            }
            existing.id
        } else {
            dao.insertTitle(
                MangaTitleEntity(
                    title = titleName.ifBlank { "Без названия" },
                    description = description,
                    genres = genres,
                    status = ReadingStatus.READING,
                    coverUri = coverUrl,
                    addedAt = System.currentTimeMillis(),
                    sourceId = sourceId,
                    sourceUrl = titleUrl,
                    isInLibrary = true
                )
            )
        }

        if (chapters.isNotEmpty()) {
            syncOnlineChapters(
                titleId = titleId,
                sourceId = sourceId,
                titleUrl = titleUrl,
                remoteChapters = chapters
            )
        }
        return titleId
    }

    suspend fun syncOnlineChapters(
        titleId: Long,
        sourceId: String,
        titleUrl: String,
        remoteChapters: List<SourceChapter>
    ): Int {
        if (remoteChapters.isEmpty()) return 0

        val existingChapters = dao.getChaptersForTitle(titleId)
        val existingByUrl = existingChapters
            .filter { !it.sourceChapterUrl.isNullOrBlank() }
            .associateBy { it.sourceChapterUrl!! }
        val progressList = dao.getOnlineChapterProgressForTitle(sourceId, titleUrl)
        val progressByUrl = progressList.associateBy { it.chapterUrl }

        val toUpdate = mutableListOf<ChapterEntity>()
        val toInsert = mutableListOf<ChapterEntity>()
        val now = System.currentTimeMillis()

        remoteChapters.forEachIndexed { index, remote ->
            val progress = progressByUrl[remote.url]
            val existing = existingByUrl[remote.url]
            if (existing != null) {
                val mergedIsRead = existing.isRead || (progress?.isRead == true)
                val mergedLastPage = if (progress != null && progress.lastReadPage > existing.lastReadPage) {
                    progress.lastReadPage
                } else {
                    existing.lastReadPage
                }
                val mergedPageCount = if (existing.pageCount > 0) {
                    existing.pageCount
                } else {
                    progress?.pageCount ?: 0
                }
                val updated = existing.copy(
                    name = remote.name.ifBlank { existing.name },
                    chapterNumber = remote.number,
                    releaseDate = remote.date ?: existing.releaseDate,
                    sortOrder = index,
                    isRead = mergedIsRead,
                    lastReadPage = mergedLastPage,
                    pageCount = mergedPageCount
                )
                if (updated != existing) {
                    toUpdate.add(updated)
                }
            } else {
                toInsert.add(
                    ChapterEntity(
                        titleId = titleId,
                        name = remote.name,
                        chapterNumber = remote.number,
                        sourceType = ChapterSourceType.ONLINE,
                        sourcePath = "",
                        pageCount = progress?.pageCount ?: 0,
                        lastReadPage = progress?.lastReadPage ?: 0,
                        isRead = progress?.isRead ?: false,
                        addedAt = now + index,
                        sourceChapterUrl = remote.url,
                        releaseDate = remote.date,
                        sortOrder = index,
                        downloaded = false,
                        localPath = null
                    )
                )
            }
        }

        if (toUpdate.isNotEmpty()) {
            dao.updateChapters(toUpdate)
        }
        if (toInsert.isNotEmpty()) {
            dao.insertChapters(toInsert)
        }

        val title = dao.getTitleById(titleId)
        if (title != null && title.lastReadChapterId == null && progressList.isNotEmpty()) {
            val latestProgress = progressList.maxByOrNull { it.updatedAt }
            if (latestProgress != null) {
                val matched = dao.getChapterBySourceUrl(titleId, latestProgress.chapterUrl)
                if (matched != null) {
                    dao.updateLastReadChapter(titleId, matched.id, latestProgress.updatedAt)
                }
            }
        }

        return toInsert.size
    }

    suspend fun updateOnlineReadingProgress(
        sourceId: String,
        titleUrl: String,
        titleName: String,
        titleDescription: String,
        titleGenres: String,
        titleCoverUrl: String?,
        chapterUrl: String,
        chapterName: String,
        chapterNumber: Float,
        pageIndex: Int,
        totalPages: Int,
        markReadIfLastPage: Boolean = true
    ) {
        val titleId = ensureOnlineTitleVisited(
            sourceId = sourceId,
            titleUrl = titleUrl,
            titleName = titleName,
            description = titleDescription,
            genres = titleGenres,
            coverUrl = titleCoverUrl
        )
        val existing = dao.getOnlineChapterProgress(sourceId, chapterUrl)
        val now = System.currentTimeMillis()
        val clampedPage = pageIndex.coerceIn(0, (totalPages - 1).coerceAtLeast(0))
        val reachedEnd = markReadIfLastPage && totalPages > 0 && clampedPage >= totalPages - 1
        val newIsRead = (existing?.isRead == true) || reachedEnd

        dao.upsertOnlineChapterProgress(
            OnlineChapterProgressEntity(
                sourceId = sourceId,
                titleUrl = titleUrl,
                chapterUrl = chapterUrl,
                chapterName = chapterName,
                chapterNumber = chapterNumber,
                lastReadPage = clampedPage,
                pageCount = totalPages,
                isRead = newIsRead,
                updatedAt = now
            )
        )
        dao.updateTitleLastReadAt(titleId, now)

        val chapterEntity = dao.getChapterBySourceUrl(titleId, chapterUrl)
        if (chapterEntity != null) {
            val mergedCount = totalPages.coerceAtLeast(chapterEntity.pageCount)
            dao.updateChapterProgressAndCount(
                chapterId = chapterEntity.id,
                page = clampedPage,
                isRead = chapterEntity.isRead || newIsRead,
                pageCount = mergedCount
            )
            dao.updateLastReadChapter(titleId, chapterEntity.id, now)
        }
    }

    suspend fun saveDownloadedCbzChapter(
        sourceId: String,
        titleUrl: String,
        titleName: String,
        titleDescription: String,
        titleGenres: String,
        titleCoverUrl: String?,
        chapterUrl: String,
        chapterName: String,
        chapterNumber: Float,
        cbzPath: String,
        pageLocators: List<Pair<String, String>>
    ): Long {
        val titleId = ensureOnlineTitleInLibrary(
            sourceId = sourceId,
            titleUrl = titleUrl,
            titleName = titleName,
            description = titleDescription,
            genres = genresOrEmpty(titleGenres),
            coverUrl = titleCoverUrl ?: pageLocators.firstOrNull()?.first
        )

        val existingTitle = dao.getTitleById(titleId)
        if (existingTitle != null && existingTitle.coverUri.isNullOrBlank()) {
            val fallbackCover = titleCoverUrl ?: pageLocators.firstOrNull()?.first
            if (!fallbackCover.isNullOrBlank()) {
                dao.updateTitle(existingTitle.copy(coverUri = fallbackCover))
            }
        }

        val existingDownloaded = dao.getDownloadedChapter(sourceId, titleUrl, chapterUrl)
        if (existingDownloaded != null) {
            return existingDownloaded.id
        }

        val existingStub = dao.getChapterBySourceUrl(titleId, chapterUrl)
        val onlineProgress = dao.getOnlineChapterProgress(sourceId, chapterUrl)
        val rawLastPage = maxOf(existingStub?.lastReadPage ?: 0, onlineProgress?.lastReadPage ?: 0)
        val initialLastPage = rawLastPage.coerceIn(0, (pageLocators.size - 1).coerceAtLeast(0))
        val initialIsRead = (existingStub?.isRead == true) || (onlineProgress?.isRead == true)

        val pages = pageLocators.mapIndexed { index, (locator, fileName) ->
            ChapterPageEntity(
                chapterId = existingStub?.id ?: 0L,
                pageIndex = index,
                pageLocator = locator,
                fileName = fileName
            )
        }

        if (existingStub != null) {
            val updated = existingStub.copy(
                name = existingStub.name.ifBlank { chapterName },
                chapterNumber = chapterNumber,
                sourceType = ChapterSourceType.ARCHIVE,
                sourcePath = cbzPath,
                localPath = cbzPath,
                downloaded = true,
                pageCount = pageLocators.size,
                lastReadPage = initialLastPage,
                isRead = initialIsRead
            )
            return dao.replaceChapterWithPages(updated, pages)
        }

        val existingCount = dao.getChaptersForTitle(titleId).size
        val chapter = ChapterEntity(
            titleId = titleId,
            name = chapterName,
            chapterNumber = chapterNumber,
            sourceType = ChapterSourceType.ARCHIVE,
            sourcePath = cbzPath,
            pageCount = pageLocators.size,
            lastReadPage = initialLastPage,
            isRead = initialIsRead,
            addedAt = System.currentTimeMillis(),
            sourceChapterUrl = chapterUrl,
            sortOrder = existingCount,
            downloaded = true,
            localPath = cbzPath
        )
        return dao.insertChapterWithPages(chapter, pages)
    }

    private fun genresOrEmpty(value: String): String = value
}
