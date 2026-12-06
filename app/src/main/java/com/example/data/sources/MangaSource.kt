package com.example.data.sources

data class SourceMangaPreview(
    val title: String,
    val coverUrl: String?,
    val url: String
)

data class SourceMangaDetails(
    val title: String,
    val description: String,
    val genres: List<String>,
    val coverUrl: String?
)

data class SourceChapter(
    val name: String,
    val url: String,
    val number: Float
)

interface MangaSource {
    val id: String
    val name: String
    val baseUrl: String

    suspend fun search(query: String, page: Int = 1): List<SourceMangaPreview>

    suspend fun getDetails(url: String): SourceMangaDetails

    suspend fun getChapters(titleUrl: String): List<SourceChapter>

    suspend fun getPages(chapterUrl: String): List<String>
}
