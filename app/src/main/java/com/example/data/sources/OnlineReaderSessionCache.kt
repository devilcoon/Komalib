package com.example.data.sources

import java.util.concurrent.ConcurrentHashMap

data class OnlineReaderSeed(
    val sourceId: String,
    val titleUrl: String,
    val details: SourceMangaDetails?,
    val chapters: List<SourceChapter>,
    val initialChapterUrl: String,
    val preloadedPageUrls: List<String>? = null
)

class OnlineReaderSessionCache {
    private val cache = ConcurrentHashMap<String, OnlineReaderSeed>()

    fun put(seed: OnlineReaderSeed) {
        cache[key(seed.sourceId, seed.titleUrl)] = seed
    }

    fun get(sourceId: String, titleUrl: String): OnlineReaderSeed? {
        return cache[key(sourceId, titleUrl)]
    }

    fun consumePreloadedPages(
        sourceId: String,
        titleUrl: String,
        chapterUrl: String
    ): List<String>? {
        val k = key(sourceId, titleUrl)
        val seed = cache[k] ?: return null
        if (seed.initialChapterUrl == chapterUrl && !seed.preloadedPageUrls.isNullOrEmpty()) {
            cache[k] = seed.copy(preloadedPageUrls = null)
            return seed.preloadedPageUrls
        }
        return null
    }

    private fun key(sourceId: String, titleUrl: String): String = "$sourceId|$titleUrl"
}
