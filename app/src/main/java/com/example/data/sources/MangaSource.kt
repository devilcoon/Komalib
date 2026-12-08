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
    val number: Float,
    val date: String? = null
)

enum class SourceSortDirection(val paramValue: String) {
    DESC("desc"),
    ASC("asc")
}

data class SourceSortOption(
    val id: String,
    val label: String,
    val defaultDirection: SourceSortDirection = SourceSortDirection.DESC
)

data class SourceSortSelection(
    val optionId: String,
    val direction: SourceSortDirection = SourceSortDirection.DESC
)

interface MangaSource {
    val id: String
    val name: String
    val baseUrl: String

    val supportedSortOptions: List<SourceSortOption>
        get() = emptyList()

    suspend fun search(query: String, page: Int = 1): List<SourceMangaPreview>

    suspend fun search(
        query: String,
        page: Int = 1,
        sort: SourceSortSelection?
    ): List<SourceMangaPreview> = search(query, page)

    suspend fun getDetails(url: String): SourceMangaDetails

    suspend fun getChapters(titleUrl: String): List<SourceChapter>

    suspend fun getPages(chapterUrl: String): List<String>
}
