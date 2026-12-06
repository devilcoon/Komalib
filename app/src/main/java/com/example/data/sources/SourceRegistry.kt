package com.example.data.sources

import com.example.data.network.NetworkClient

class SourceRegistry(networkClient: NetworkClient) {

    val sources: List<MangaSource> = listOf(
        ComXSource(networkClient),
        ExampleSource(networkClient)
    )

    fun getById(id: String): MangaSource? = sources.firstOrNull { it.id == id }
}
