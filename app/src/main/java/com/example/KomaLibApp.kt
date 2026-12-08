package com.example

import android.app.Application
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.disk.DiskCache
import coil.memory.MemoryCache
import com.example.data.download.ChapterCbzSaver
import com.example.data.download.DownloadManager
import com.example.data.local.AppDatabase
import com.example.data.local.DownloadDao
import com.example.data.network.CaptchaController
import com.example.data.network.NetworkClient
import com.example.data.palette.CoverPaletteManager
import com.example.data.preferences.SettingsRepository
import com.example.data.repository.MangaRepository
import com.example.data.sources.OnlineReaderSessionCache
import com.example.data.sources.SourceRegistry
import com.example.data.storage.LocalFileImporter
import com.example.data.storage.ZipArchiveCache
import com.example.data.storage.ZipPageFetcher

class KomaLibApp : Application(), ImageLoaderFactory {

    lateinit var zipArchiveCache: ZipArchiveCache
        private set

    lateinit var fileImporter: LocalFileImporter
        private set

    lateinit var mangaRepository: MangaRepository
        private set

    lateinit var settingsRepository: SettingsRepository
        private set

    lateinit var captchaController: CaptchaController
        private set

    lateinit var networkClient: NetworkClient
        private set

    lateinit var sourceRegistry: SourceRegistry
        private set

    lateinit var onlineReaderSessionCache: OnlineReaderSessionCache
        private set

    lateinit var downloadDao: DownloadDao
        private set

    lateinit var chapterCbzSaver: ChapterCbzSaver
        private set

    lateinit var downloadManager: DownloadManager
        private set

    lateinit var coverPaletteManager: CoverPaletteManager
        private set

    override fun onCreate() {
        super.onCreate()
        val database = AppDatabase.getInstance(this)
        zipArchiveCache = ZipArchiveCache(this)
        fileImporter = LocalFileImporter(this)
        mangaRepository = MangaRepository(database.mangaDao(), fileImporter)
        settingsRepository = SettingsRepository(this)
        downloadDao = database.downloadDao()
        captchaController = CaptchaController()
        networkClient = NetworkClient(this, captchaController)
        sourceRegistry = SourceRegistry(networkClient)
        onlineReaderSessionCache = OnlineReaderSessionCache()
        chapterCbzSaver = ChapterCbzSaver(this, settingsRepository)
        downloadManager = DownloadManager(this, downloadDao, database.mangaDao())
        coverPaletteManager = CoverPaletteManager(this, database.mangaDao(), networkClient)
    }

    override fun newImageLoader(): ImageLoader {
        return ImageLoader.Builder(this)
            .okHttpClient { networkClient.okHttpClient }
            .components {
                add(ZipPageFetcher.Factory(this@KomaLibApp, zipArchiveCache))
            }
            .memoryCache {
                MemoryCache.Builder(this)
                    .maxSizePercent(0.25)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(cacheDir.resolve("image_cache"))
                    .maxSizeBytes(250L * 1024 * 1024)
                    .build()
            }
            .respectCacheHeaders(false)
            .build()
    }
}
