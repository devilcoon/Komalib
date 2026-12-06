package com.example.data.storage

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import com.example.data.model.ChapterSourceType
import com.example.util.NaturalOrderComparator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import java.util.zip.ZipFile

data class ImportedChapterData(
    val suggestedTitleName: String,
    val suggestedChapterName: String,
    val sourceType: ChapterSourceType,
    val sourcePath: String,
    val pageLocators: List<Pair<String, String>>, // (pageLocator, fileName)
    val coverUri: String?
)

class LocalFileImporter(private val context: Context) {

    private val internalStorageDir: File
        get() = File(context.filesDir, "manga_storage").apply { mkdirs() }

    suspend fun importArchive(
        archiveUri: Uri,
        storageFolderUri: String?
    ): Result<ImportedChapterData> = withContext(Dispatchers.IO) {
        runCatching {
            val originalName = queryDisplayName(archiveUri) ?: "chapter.cbz"
            val baseName = originalName
                .substringBeforeLast('.')
                .ifBlank { "Глава" }

            // Copy to local temp file first to inspect ZIP central directory reliably
            val tempFile = File(context.cacheDir, "import_${UUID.randomUUID()}.cbz")
            try {
                context.contentResolver.openInputStream(archiveUri)?.use { input ->
                    FileOutputStream(tempFile).use { output ->
                        input.copyTo(output, bufferSize = 64 * 1024)
                    }
                } ?: error("Не удалось открыть выбранный архив")

                val sortedEntries = ZipFile(tempFile).use { zip ->
                    zip.entries().asSequence()
                        .filter { !it.isDirectory && NaturalOrderComparator.isSupportedImageName(it.name) }
                        .map { it.name }
                        .sortedWith(NaturalOrderComparator)
                        .toList()
                }

                if (sortedEntries.isEmpty()) {
                    error("В архиве не найдено изображений (JPG, PNG, WEBP)")
                }

                val destinationPath = persistArchive(tempFile, originalName, storageFolderUri)
                val pages = sortedEntries.map { entryName ->
                    val locator = ZipPageUri.build(destinationPath, entryName)
                    val fileName = entryName.substringAfterLast('/')
                    locator to fileName
                }

                ImportedChapterData(
                    suggestedTitleName = deriveTitleName(baseName),
                    suggestedChapterName = baseName,
                    sourceType = ChapterSourceType.ARCHIVE,
                    sourcePath = destinationPath,
                    pageLocators = pages,
                    coverUri = pages.firstOrNull()?.first
                )
            } finally {
                if (tempFile.exists()) {
                    tempFile.delete()
                }
            }
        }
    }

    suspend fun importFolder(treeUri: Uri): Result<ImportedChapterData> = withContext(Dispatchers.IO) {
        runCatching {
            val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION
            runCatching {
                context.contentResolver.takePersistableUriPermission(treeUri, flags)
            }

            val folderName = resolveTreeDisplayName(treeUri) ?: "Глава"
            val docId = DocumentsContract.getTreeDocumentId(treeUri)
            val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, docId)

            val imageDocs = mutableListOf<Pair<String, Uri>>() // (displayName, docUri)
            val projection = arrayOf(
                DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                DocumentsContract.Document.COLUMN_MIME_TYPE
            )

            context.contentResolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
                val idIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                val nameIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                val mimeIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)

                while (cursor.moveToNext()) {
                    val childId = if (idIdx >= 0) cursor.getString(idIdx) else continue
                    val displayName = if (nameIdx >= 0) cursor.getString(nameIdx) ?: "" else ""
                    val mimeType = if (mimeIdx >= 0) cursor.getString(mimeIdx) ?: "" else ""

                    if (mimeType == DocumentsContract.Document.MIME_TYPE_DIR) continue
                    val isImage = mimeType.startsWith("image/") ||
                        NaturalOrderComparator.isSupportedImageName(displayName)
                    if (isImage) {
                        val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, childId)
                        imageDocs.add(displayName to docUri)
                    }
                }
            }

            if (imageDocs.isEmpty()) {
                error("В выбранной папке не найдено изображений")
            }

            val sortedDocs = imageDocs.sortedWith { a, b ->
                NaturalOrderComparator.compare(a.first, b.first)
            }

            val pages = sortedDocs.map { (name, uri) ->
                uri.toString() to name
            }

            ImportedChapterData(
                suggestedTitleName = deriveTitleName(folderName),
                suggestedChapterName = folderName,
                sourceType = ChapterSourceType.FOLDER,
                sourcePath = treeUri.toString(),
                pageLocators = pages,
                coverUri = pages.firstOrNull()?.first
            )
        }
    }

    fun resolveTreeDisplayName(treeUri: Uri): String? {
        val docId = runCatching { DocumentsContract.getTreeDocumentId(treeUri) }.getOrNull()
        if (docId != null) {
            val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
            queryDisplayName(docUri)?.let { return it }
            val tail = docId.substringAfterLast(':').substringAfterLast('/')
            if (tail.isNotBlank()) return tail
        }
        return treeUri.lastPathSegment?.substringAfterLast(':')?.substringAfterLast('/')
    }

    fun deleteManagedArchiveIfOwned(sourcePath: String) {
        if (!sourcePath.startsWith("content://")) {
            val file = File(sourcePath)
            if (file.exists() && file.parentFile?.absolutePath == internalStorageDir.absolutePath) {
                file.delete()
            }
        }
    }

    private fun persistArchive(
        tempFile: File,
        originalName: String,
        storageFolderUri: String?
    ): String {
        if (!storageFolderUri.isNullOrBlank()) {
            val treeUri = Uri.parse(storageFolderUri)
            val createdUri = runCatching {
                val treeDocId = DocumentsContract.getTreeDocumentId(treeUri)
                val parentDocUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, treeDocId)
                val safeName = originalName.ifBlank { "${UUID.randomUUID()}.cbz" }
                val mime = if (safeName.lowercase().endsWith(".zip")) {
                    "application/zip"
                } else {
                    "application/x-cbz"
                }
                DocumentsContract.createDocument(
                    context.contentResolver,
                    parentDocUri,
                    mime,
                    safeName
                )
            }.getOrNull()

            if (createdUri != null) {
                val copied = runCatching {
                    context.contentResolver.openOutputStream(createdUri)?.use { out ->
                        tempFile.inputStream().use { input ->
                            input.copyTo(out, bufferSize = 64 * 1024)
                        }
                    }
                    true
                }.getOrDefault(false)
                if (copied) {
                    return createdUri.toString()
                }
            }
        }

        val ext = originalName.substringAfterLast('.', "cbz").lowercase()
        val safeExt = if (ext == "zip") "zip" else "cbz"
        val targetFile = File(internalStorageDir, "${UUID.randomUUID()}.$safeExt")
        tempFile.inputStream().use { input ->
            FileOutputStream(targetFile).use { output ->
                input.copyTo(output, bufferSize = 64 * 1024)
            }
        }
        return targetFile.absolutePath
    }

    private fun queryDisplayName(uri: Uri): String? {
        return runCatching {
            context.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) cursor.getString(idx) else null
                } else null
            }
        }.getOrNull()
    }

    private fun deriveTitleName(rawName: String): String {
        val cleaned = rawName
            .replace(Regex("""(?i)\b(ch|chapter|глава|том|vol|volume)\s*[\d.,-]+.*$"""), "")
            .replace('_', ' ')
            .trim(' ', '-', '_', '.')
        return cleaned.ifBlank { rawName.trim() }
    }
}
