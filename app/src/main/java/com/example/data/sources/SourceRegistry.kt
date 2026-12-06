package com.example.data.sources

import com.example.data.network.NetworkClient

class SourceRegistry(networkClient: NetworkClient) {

    val sources: List<MangaSource> = listOf(
        ExampleSource(networkClient)
        // TODO: Добавляйте новые реализации MangaSource сюда
    )

    fun getById(id: String): MangaSource? = sources.firstOrNull { it.id == id }
}
