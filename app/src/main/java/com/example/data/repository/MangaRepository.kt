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
            addedAt = System.currentTimeMillis()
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
    }

    suspend fun deleteTitle(titleId: Long) {
        val chapters = dao.getChaptersForTitle(titleId)
        chapters.filter { it.sourceType == ChapterSourceType.ARCHIVE }
            .forEach { importer.deleteManagedArchiveIfOwned(it.sourcePath) }
        dao.deleteTitleById(titleId)
    }

    suspend fun deleteChapter(chapter: ChapterEntity) {
        if (chapter.sourceType == ChapterSourceType.ARCHIVE) {
            importer.deleteManagedArchiveIfOwned(chapter.sourcePath)
        }
        dao.deleteChapterById(chapter.id)
    }

    suspend fun updateReadingProgress(
        titleId: Long,
        chapterId: Long,
        pageIndex: Int,
        totalPages: Int,
        markReadIfLastPage: Boolean = true
    ) {
        val chapter = dao.getChapterById(chapterId) ?: return
        val clampedPage = pageIndex.coerceIn(0, (totalPages - 1).coerceAtLeast(0))
        val reachedEnd = markReadIfLastPage && totalPages > 0 && clampedPage >= totalPages - 1
        val newIsRead = chapter.isRead || reachedEnd
        dao.updateChapterProgress(chapterId, clampedPage, newIsRead)
        dao.updateLastReadChapter(titleId, chapterId, System.currentTimeMillis())

        val sourceChapterUrl = chapter.sourceChapterUrl
        val title = dao.getTitleById(titleId)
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
                    updatedAt = System.currentTimeMillis()
                )
            )
        }
    }

    suspend fun toggleChapterRead(chapterId: Long, isRead: Boolean) {
        dao.setChapterRead(chapterId, isRead)
        val chapter = dao.getChapterById(chapterId) ?: return
        val sourceChapterUrl = chapter.sourceChapterUrl ?: return
        val title = dao.getTitleById(chapter.titleId) ?: return
        val sourceId = title.sourceId ?: return
        val titleUrl = title.sourceUrl ?: return
        val existing = dao.getOnlineChapterProgress(sourceId, sourceChapterUrl)
        dao.upsertOnlineChapterProgress(
            OnlineChapterProgressEntity(
                sourceId = sourceId,
                titleUrl = titleUrl,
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
        coverUrl: String?
    ): Long {
        val existing = dao.getTitleBySource(sourceId, titleUrl)
        if (existing != null) {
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
            return existing.id
        }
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
                isInLibrary = true
            )
        )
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
                updatedAt = System.currentTimeMillis()
            )
        )
        dao.updateTitleLastReadAt(titleId, System.currentTimeMillis())

        val downloadedChapter = dao.getDownloadedChapter(sourceId, titleUrl, chapterUrl)
        if (downloadedChapter != null) {
            dao.updateChapterProgress(downloadedChapter.id, clampedPage, downloadedChapter.isRead || newIsRead)
            dao.updateLastReadChapter(titleId, downloadedChapter.id, System.currentTimeMillis())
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
            genres = titleGenres,
            coverUrl = titleCoverUrl ?: pageLocators.firstOrNull()?.first
        )

        val existingTitle = dao.getTitleById(titleId)
        if (existingTitle != null && existingTitle.coverUri.isNullOrBlank()) {
            val fallbackCover = titleCoverUrl ?: pageLocators.firstOrNull()?.first
            if (!fallbackCover.isNullOrBlank()) {
                dao.updateTitle(existingTitle.copy(coverUri = fallbackCover))
            }
        }

        val existingChapter = dao.getDownloadedChapter(sourceId, titleUrl, chapterUrl)
        if (existingChapter != null) {
            return existingChapter.id
        }

        val onlineProgress = dao.getOnlineChapterProgress(sourceId, chapterUrl)
        val initialLastPage = (onlineProgress?.lastReadPage ?: 0)
            .coerceIn(0, (pageLocators.size - 1).coerceAtLeast(0))
        val initialIsRead = onlineProgress?.isRead ?: false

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
            sourceChapterUrl = chapterUrl
        )
        val pages = pageLocators.mapIndexed { index, (locator, fileName) ->
            ChapterPageEntity(
                chapterId = 0,
                pageIndex = index,
                pageLocator = locator,
                fileName = fileName
            )
        }
        return dao.insertChapterWithPages(chapter, pages)
    }
}
