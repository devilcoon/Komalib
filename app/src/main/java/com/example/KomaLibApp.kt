package com.example

import android.app.Application
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.disk.DiskCache
import coil.memory.MemoryCache
import com.example.data.local.AppDatabase
import com.example.data.preferences.SettingsRepository
import com.example.data.repository.MangaRepository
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

    override fun onCreate() {
        super.onCreate()
        val database = AppDatabase.getInstance(this)
        zipArchiveCache = ZipArchiveCache(this)
        fileImporter = LocalFileImporter(this)
        mangaRepository = MangaRepository(database.mangaDao(), fileImporter)
        settingsRepository = SettingsRepository(this)
    }

    override fun newImageLoader(): ImageLoader {
        return ImageLoader.Builder(this)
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
