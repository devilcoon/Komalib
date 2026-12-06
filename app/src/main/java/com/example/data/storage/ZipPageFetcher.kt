package com.example.data.storage

import android.content.Context
import android.net.Uri
import android.util.LruCache
import android.webkit.MimeTypeMap
import coil.ImageLoader
import coil.decode.DataSource
import coil.decode.ImageSource
import coil.fetch.FetchResult
import coil.fetch.Fetcher
import coil.fetch.SourceResult
import coil.request.Options
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okio.Buffer
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.zip.ZipFile

object ZipPageUri {
    private const val SCHEME = "komalib-zip"

    fun build(archiveSource: String, entryName: String): String {
        return Uri.Builder()
            .scheme(SCHEME)
            .authority("page")
            .appendQueryParameter("src", archiveSource)
            .appendQueryParameter("entry", entryName)
            .build()
            .toString()
    }

    fun isZipPageUri(uri: Uri): Boolean = uri.scheme == SCHEME

    fun parse(uri: Uri): Pair<String, String>? {
        if (uri.scheme != SCHEME) return null
        val src = uri.getQueryParameter("src") ?: return null
        val entry = uri.getQueryParameter("entry") ?: return null
        return src to entry
    }
}

class ZipArchiveCache(private val context: Context) {
    private val lock = Any()
    private val safMirrorDir: File by lazy {
        File(context.cacheDir, "cbz_mirror").apply { mkdirs() }
    }

    private val zipCache = object : LruCache<String, ZipFile>(4) {
        override fun entryRemoved(
            evicted: Boolean,
            key: String,
            oldValue: ZipFile,
            newValue: ZipFile?
        ) {
            runCatching { oldValue.close() }
        }
    }

    fun readEntryBytes(archiveSource: String, entryName: String): ByteArray {
        val localFile = resolveLocalArchiveFile(archiveSource)
        synchronized(lock) {
            val zipFile = zipCache.get(localFile.absolutePath) ?: ZipFile(localFile).also {
                zipCache.put(localFile.absolutePath, it)
            }
            val entry = zipFile.getEntry(entryName)
                ?: throw IllegalArgumentException("ZIP entry not found: $entryName")
            return zipFile.getInputStream(entry).use { input ->
                input.readBytes()
            }
        }
    }

    private fun resolveLocalArchiveFile(archiveSource: String): File {
        if (!archiveSource.startsWith("content://")) {
            val direct = File(archiveSource)
            if (direct.exists()) return direct
            throw IllegalStateException("Archive file missing: $archiveSource")
        }

        val hash = sha256(archiveSource)
        val cached = File(safMirrorDir, "$hash.cbz")
        if (cached.exists() && cached.length() > 0L) {
            return cached
        }

        val tmp = File(safMirrorDir, "$hash.tmp")
        val uri = Uri.parse(archiveSource)
        context.contentResolver.openInputStream(uri)?.use { input ->
            FileOutputStream(tmp).use { output ->
                input.copyTo(output, bufferSize = 64 * 1024)
            }
        } ?: throw IllegalStateException("Unable to open archive URI: $archiveSource")

        if (!tmp.renameTo(cached)) {
            tmp.copyTo(cached, overwrite = true)
            tmp.delete()
        }
        return cached
    }

    private fun sha256(value: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(value.toByteArray())
        return digest.joinToString("") { "%02x".format(it) }
    }

    fun evictAll() {
        synchronized(lock) {
            zipCache.evictAll()
        }
    }
}

class ZipPageFetcher(
    private val context: Context,
    private val archiveSource: String,
    private val entryName: String,
    private val archiveCache: ZipArchiveCache
) : Fetcher {

    override suspend fun fetch(): FetchResult = withContext(Dispatchers.IO) {
        val bytes = archiveCache.readEntryBytes(archiveSource, entryName)
        val buffer = Buffer().write(bytes)
        val ext = entryName.substringAfterLast('.', "").lowercase()
        val mimeType = MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext)
        SourceResult(
            source = ImageSource(source = buffer, context = context),
            mimeType = mimeType,
            dataSource = DataSource.DISK
        )
    }

    class Factory(
        private val context: Context,
        private val archiveCache: ZipArchiveCache
    ) : Fetcher.Factory<Uri> {
        override fun create(data: Uri, options: Options, imageLoader: ImageLoader): Fetcher? {
            val parsed = ZipPageUri.parse(data) ?: return null
            return ZipPageFetcher(
                context = context,
                archiveSource = parsed.first,
                entryName = parsed.second,
                archiveCache = archiveCache
            )
        }
    }
}
