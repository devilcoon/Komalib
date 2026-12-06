package com.example.data.download

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import com.example.data.preferences.SettingsRepository
import com.example.data.storage.ZipPageUri
import com.example.util.NaturalOrderComparator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

data class PackedCbzResult(
    val destinationPath: String,
    val pageLocators: List<Pair<String, String>>
)

class ChapterCbzSaver(
    private val context: Context,
    private val settingsRepository: SettingsRepository
) {
    private val internalStorageDir: File
        get() = File(context.filesDir, "manga_storage").apply { mkdirs() }

    suspend fun packAndSaveCbz(
        titleName: String,
        chapterName: String,
        pageFiles: List<File>
    ): PackedCbzResult = withContext(Dispatchers.IO) {
        val sortedFiles = pageFiles
            .filter { it.exists() && it.length() > 0L }
            .sortedWith { a, b -> NaturalOrderComparator.compare(a.name, b.name) }

        if (sortedFiles.isEmpty()) {
            error("Не удалось сохранить страницы главы")
        }

        val tempZip = File(context.cacheDir, "pack_${UUID.randomUUID()}.cbz")
        try {
            ZipOutputStream(FileOutputStream(tempZip).buffered()).use { zos ->
                sortedFiles.forEach { file ->
                    zos.putNextEntry(ZipEntry(file.name))
                    file.inputStream().use { input ->
                        input.copyTo(zos, bufferSize = 32 * 1024)
                    }
                    zos.closeEntry()
                }
            }

            val storageFolderUri = settingsRepository.settingsFlow.first().storageFolderUri
            val safeFileName = buildSafeCbzFilename(titleName, chapterName)
            val destinationPath = persistCbzToStorage(tempZip, safeFileName, storageFolderUri)

            val locators = sortedFiles.map { file ->
                ZipPageUri.build(destinationPath, file.name) to file.name
            }

            PackedCbzResult(
                destinationPath = destinationPath,
                pageLocators = locators
            )
        } finally {
            if (tempZip.exists()) {
                tempZip.delete()
            }
        }
    }

    private fun persistCbzToStorage(
        tempZip: File,
        fileName: String,
        storageFolderUri: String?
    ): String {
        if (!storageFolderUri.isNullOrBlank()) {
            val treeUri = Uri.parse(storageFolderUri)
            val createdUri = runCatching {
                val treeDocId = DocumentsContract.getTreeDocumentId(treeUri)
                val parentDocUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, treeDocId)
                DocumentsContract.createDocument(
                    context.contentResolver,
                    parentDocUri,
                    "application/x-cbz",
                    fileName
                )
            }.getOrNull()

            if (createdUri != null) {
                val copied = runCatching {
                    context.contentResolver.openOutputStream(createdUri)?.use { out ->
                        tempZip.inputStream().use { input ->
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

        val targetFile = File(internalStorageDir, "${UUID.randomUUID()}.cbz")
        tempZip.inputStream().use { input ->
            FileOutputStream(targetFile).use { output ->
                input.copyTo(output, bufferSize = 64 * 1024)
            }
        }
        return targetFile.absolutePath
    }

    private fun buildSafeCbzFilename(titleName: String, chapterName: String): String {
        val raw = "${titleName}_$chapterName"
            .replace(Regex("""[\\/:*?"<>|]"""), "_")
            .trim('_', ' ', '.')
            .take(80)
            .ifBlank { "chapter_${System.currentTimeMillis()}" }
        return "$raw.cbz"
    }
}
