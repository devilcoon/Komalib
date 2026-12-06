package com.example.data.repository

import android.net.Uri
import com.example.data.local.ChapterEntity
import com.example.data.local.ChapterPageEntity
import com.example.data.local.MangaDao
import com.example.data.local.MangaTitleEntity
import com.example.data.local.MangaTitleWithChapters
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
    }

    suspend fun toggleChapterRead(chapterId: Long, isRead: Boolean) {
        dao.setChapterRead(chapterId, isRead)
    }
}
