package com.example.data.sources

import com.example.data.network.NetworkClient

/**
 * Пустой источник-заглушка.
 * Реализуйте методы ниже с помощью networkClient.fetchDocument(...) и Jsoup для подключения сайта.
 */
class ExampleSource(
    @Suppress("unused") private val networkClient: NetworkClient
) : MangaSource {

    override val id: String = "example_source"

    override val name: String = "Example Source"

    override val baseUrl: String = "https://example.com"

    override suspend fun search(query: String, page: Int): List<SourceMangaPreview> {
        // TODO: Сформируйте URL поиска (учитывая query и page) и загрузите HTML через networkClient.fetchDocument(id, url)
        // TODO: Распарсите карточки манги через Jsoup и верните List<SourceMangaPreview>
        return emptyList()
    }

    override suspend fun getDetails(url: String): SourceMangaDetails {
        // TODO: Загрузите страницу тайтла через networkClient.fetchDocument(id, url)
        // TODO: Извлеките название, описание, жанры и URL обложки
        return SourceMangaDetails(
            title = "Example Manga",
            description = "TODO: Добавьте парсинг описания в ExampleSource.getDetails()",
            genres = emptyList(),
            coverUrl = null
        )
    }

    override suspend fun getChapters(titleUrl: String): List<SourceChapter> {
        // TODO: Загрузите список глав со страницы тайтла и верните List<SourceChapter>
        return emptyList()
    }

    override suspend fun getPages(chapterUrl: String): List<String> {
        // TODO: Загрузите страницу главы через networkClient.fetchDocument(id, chapterUrl)
        // TODO: Извлеките прямые URL изображений страниц и верните List<String>
        return emptyList()
    }
}
