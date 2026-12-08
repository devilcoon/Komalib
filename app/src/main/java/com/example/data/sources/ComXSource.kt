package com.example.data.sources

import com.example.data.network.AuthRequiredException
import com.example.data.network.ChapterNotFoundException
import com.example.data.network.NetworkClient
import org.json.JSONArray
import org.json.JSONObject
import org.jsoup.nodes.Document
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Locale

class ComXSource(
    private val networkClient: NetworkClient
) : MangaSource {

    override val id: String = SOURCE_ID
    override val name: String = "Com-X"
    override val baseUrl: String = BASE_URL

    override val supportedSortOptions: List<SourceSortOption> = listOf(
        SourceSortOption(id = "rating", label = "Популярности", defaultDirection = SourceSortDirection.DESC),
        SourceSortOption(id = "date", label = "Дате добавления", defaultDirection = SourceSortDirection.DESC),
        SourceSortOption(id = "editdate", label = "Дате обновления", defaultDirection = SourceSortDirection.DESC),
        SourceSortOption(id = "news_read", label = "Посещаемости", defaultDirection = SourceSortDirection.DESC),
        SourceSortOption(id = "comm_num", label = "Комментариям", defaultDirection = SourceSortDirection.DESC),
        SourceSortOption(id = "ltitle", label = "Алфавиту", defaultDirection = SourceSortDirection.ASC)
    )

    @Volatile
    var lastSearchHasNextPage: Boolean = false
        private set

    @Volatile
    var preferredImageHost: String? = null
        private set

    override suspend fun search(query: String, page: Int): List<SourceMangaPreview> {
        return search(query = query, page = page, sort = null)
    }

    override suspend fun search(
        query: String,
        page: Int,
        sort: SourceSortSelection?
    ): List<SourceMangaPreview> {
        val trimmed = query.trim()
        val fetched = if (trimmed.isEmpty()) {
            val url = if (page <= 1) {
                "$BASE_URL/comix-read/"
            } else {
                "$BASE_URL/comix-read/page/$page/"
            }
            val selectedSort = sort?.takeIf { s ->
                supportedSortOptions.any { it.id == s.optionId }
            } ?: SourceSortSelection(optionId = "rating", direction = SourceSortDirection.DESC)

            networkClient.postFormDocumentResult(
                sourceId = id,
                url = url,
                formFields = mapOf(
                    "dlenewssortby" to selectedSort.optionId,
                    "dledirection" to selectedSort.direction.paramValue,
                    "set_new_sort" to "dle_sort_cat_1",
                    "set_direction_sort" to "dle_direction_cat_1"
                )
            )
        } else {
            val encodedQuery = URLEncoder.encode(trimmed, "UTF-8").replace("+", "%20")
            val safePage = page.coerceAtLeast(1)
            val url = "$BASE_URL/search/$encodedQuery/page/$safePage/"
            networkClient.fetchDocumentResult(
                sourceId = id,
                url = url
            )
        }

        val doc = fetched.document
        lastSearchHasNextPage = parseHasNextPage(doc)
        return parseCatalogCards(doc)
    }

    override suspend fun getDetails(url: String): SourceMangaDetails {
        val resolvedUrl = toAbsoluteUrl(url)
        val fetched = networkClient.fetchDocumentResult(
            sourceId = id,
            url = resolvedUrl,
            handleAuth403 = true
        )
        val doc = fetched.document
        checkAuthRequired(doc, resolvedUrl)

        val title = doc.selectFirst("header.page__header h1")?.text()?.trim()
            ?.takeIf { it.isNotEmpty() }
            ?: "Без названия"

        val posterImg = doc.selectFirst("div.page__poster img")
        val coverUrl = posterImg?.let { img ->
            img.absUrl("data-src").takeIf { it.isNotBlank() }
                ?: img.absUrl("src").takeIf { it.isNotBlank() }
        }

        val baseDescription = doc.selectFirst("div.page__text")?.text()?.trim().orEmpty()
        val metaFields = parsePageListMetadata(doc)
        val fullDescription = buildString {
            if (metaFields.isNotEmpty()) {
                metaFields.forEach { (label, value) ->
                    append(label).append(": ").append(value).append('\n')
                }
                if (baseDescription.isNotBlank()) {
                    append('\n')
                }
            }
            append(baseDescription)
        }.trim()

        val genres = doc.select("div.page__tags a")
            .map { it.text().trim() }
            .filter { it.isNotEmpty() }
            .distinct()

        return SourceMangaDetails(
            title = title,
            description = fullDescription,
            genres = genres,
            coverUrl = coverUrl
        )
    }

    override suspend fun getChapters(titleUrl: String): List<SourceChapter> {
        val resolvedUrl = toAbsoluteUrl(titleUrl)
        val fetched = networkClient.fetchDocumentResult(
            sourceId = id,
            url = resolvedUrl,
            handleAuth403 = true
        )
        val doc = fetched.document
        checkAuthRequired(doc, resolvedUrl)

        val jsonText = extractWindowDataJson(doc) ?: return emptyList()
        val root = JSONObject(jsonText)
        val newsId = root.optLong("news_id", 0L).takeIf { it > 0L }
            ?.toString()
            ?: root.optString("news_id").trim()
        if (newsId.isEmpty()) return emptyList()

        val chaptersJson = root.optJSONArray("chapters") ?: JSONArray()
        val parsed = mutableListOf<SourceChapter>()
        val total = chaptersJson.length()
        val dateParser = SimpleDateFormat("d.M.yyyy", Locale.ROOT).apply { isLenient = true }

        for (i in 0 until total) {
            val item = chaptersJson.optJSONObject(i) ?: continue
            val chapterId = item.optString("id").trim()
                .ifEmpty { item.optLong("id", 0L).takeIf { it > 0L }?.toString().orEmpty() }
            if (chapterId.isEmpty()) continue

            val rawTitle = item.optString("title").trim()
            val fallbackNum = (total - i).toFloat()
            val number = item.optDouble("number", Double.NaN).let { d ->
                if (d.isNaN()) fallbackNum else d.toFloat()
            }
            val dateStr = item.optString("date").trim()
            val validDate = dateStr.takeIf {
                it.isNotEmpty() && runCatching { dateParser.parse(it) != null }.getOrDefault(false)
            }

            val displayBase = rawTitle.ifEmpty { "Глава ${formatChapterNumber(number)}" }
            val fullName = if (validDate != null) "$displayBase ($validDate)" else displayBase

            parsed.add(
                SourceChapter(
                    name = fullName,
                    url = "$BASE_URL/reader/$newsId/$chapterId",
                    number = number,
                    date = validDate
                )
            )
        }

        // JSON chapters list is ordered newest-to-oldest; reverse to chronological reading order
        return parsed.reversed()
    }

    override suspend fun getPages(chapterUrl: String): List<String> {
        val resolvedUrl = toAbsoluteUrl(chapterUrl)
        val fetched = networkClient.fetchDocumentResult(
            sourceId = id,
            url = resolvedUrl,
            isChapterRequest = true
        )
        val doc = fetched.document

        if (fetched.finalUrl.contains("/404.html", ignoreCase = true) ||
            doc.text().contains(REMOVED_BY_RIGHTS_TEXT, ignoreCase = true)
        ) {
            throw ChapterNotFoundException("Глава недоступна")
        }

        val jsonText = extractWindowDataJson(doc, stopBeforeNextWindow = true)
            ?: throw ChapterNotFoundException("Глава недоступна")

        val root = JSONObject(jsonText)
        val imagesArray = root.optJSONArray("images") ?: JSONArray()
        if (imagesArray.length() == 0) {
            throw ChapterNotFoundException("Глава недоступна")
        }

        val imageNames = buildList {
            for (i in 0 until imagesArray.length()) {
                val name = imagesArray.optString(i).trim().trimStart('/')
                if (name.isNotEmpty()) add(name)
            }
        }
        if (imageNames.isEmpty()) {
            throw ChapterNotFoundException("Глава недоступна")
        }

        val jsonHost = root.optString("host").trim()
            .removePrefix("https://").removePrefix("http://").trimEnd('/')
        val jsonHostRu = root.optString("host_ru").trim()
            .removePrefix("https://").removePrefix("http://").trimEnd('/')

        val candidateHosts = buildList {
            preferredImageHost?.let { add(it) }
            if (jsonHost.isNotBlank()) add(jsonHost)
            if (jsonHostRu.isNotBlank()) add(jsonHostRu)
            add(HOST_IMG)
            add(HOST_RUS)
        }.distinct()

        val firstImage = imageNames.first()
        var workingHost = candidateHosts.firstOrNull() ?: HOST_IMG
        for (host in candidateHosts) {
            val probeUrl = "https://$host/comix/$firstImage"
            if (networkClient.probeImageReachable(probeUrl, refererUrl = "$BASE_URL/")) {
                workingHost = host
                preferredImageHost = host
                break
            }
        }

        return imageNames.map { imageName ->
            "https://$workingHost/comix/$imageName"
        }
    }

    fun alternateImageUrl(failedUrl: String): String? {
        val currentHost = failedUrl
            .removePrefix("https://")
            .removePrefix("http://")
            .substringBefore('/')
        val altHost = when (currentHost) {
            HOST_IMG -> HOST_RUS
            HOST_RUS -> HOST_IMG
            else -> return null
        }
        return failedUrl.replaceFirst("://$currentHost/", "://$altHost/")
    }

    fun rememberWorkingHostFromUrl(url: String) {
        val host = url.removePrefix("https://").removePrefix("http://").substringBefore('/')
        if (host == HOST_IMG || host == HOST_RUS) {
            preferredImageHost = host
        }
    }

    internal fun parseCatalogCards(doc: Document): List<SourceMangaPreview> {
        return doc.select("#dle-content > .readed").mapNotNull { card ->
            val linkEl = card.selectFirst(".readed__title > a") ?: return@mapNotNull null
            val href = linkEl.absUrl("href").trim()
            if (href.isEmpty()) return@mapNotNull null

            val rawTitle = linkEl.ownText().trim().ifEmpty { linkEl.text().trim() }
            val cleanTitle = if (rawTitle.contains(" / ")) {
                rawTitle.substringAfterLast(" / ").trim()
            } else {
                rawTitle
            }
            if (cleanTitle.isEmpty()) return@mapNotNull null

            val imgEl = card.selectFirst("img")
            val coverUrl = imgEl?.let { img ->
                img.absUrl("data-src").takeIf { it.isNotBlank() }
                    ?: img.absUrl("src").takeIf { it.isNotBlank() }
            }

            SourceMangaPreview(
                title = cleanTitle,
                coverUrl = coverUrl,
                url = href
            )
        }
    }

    internal fun parseHasNextPage(doc: Document): Boolean {
        val lastChild = doc.selectFirst("div.pagination__pages")?.children()?.lastOrNull()
        return lastChild?.tagName()?.equals("a", ignoreCase = true) == true
    }

    internal fun parsePageListMetadata(doc: Document): List<Pair<String, String>> {
        val result = mutableListOf<Pair<String, String>>()
        for (li in doc.select(".page__list > li")) {
            val labelText = li.selectFirst("div")?.text()?.trim()?.trimEnd(':') ?: continue
            val matchedLabel = KNOWN_META_LABELS.firstOrNull { label ->
                labelText.equals(label, ignoreCase = true) ||
                    labelText.startsWith(label, ignoreCase = true)
            } ?: continue

            val linkValue = li.select("a").joinToString(", ") { it.text().trim() }.trim()
            val value = linkValue.ifEmpty { li.ownText().trim() }
            if (value.isNotEmpty()) {
                result.add(matchedLabel to value)
            }
        }
        return result
    }

    internal fun extractWindowDataJson(
        doc: Document,
        stopBeforeNextWindow: Boolean = false
    ): String? {
        for (script in doc.select("script")) {
            val data = script.data()
            if (!data.contains(WINDOW_DATA_MARKER)) continue

            val startIdx = data.indexOf(WINDOW_DATA_MARKER)
            val eqIdx = data.indexOf('=', startIdx + WINDOW_DATA_MARKER.length)
            if (eqIdx < 0) continue

            var body = data.substring(eqIdx + 1).trimStart()
            if (stopBeforeNextWindow) {
                val nextWinIdx = body.indexOf("window.", startIndex = 0)
                if (nextWinIdx > 0) {
                    body = body.substring(0, nextWinIdx)
                }
            }

            val lastSemi = body.lastIndexOf(';')
            if (lastSemi > 0) {
                body = body.substring(0, lastSemi)
            }

            val trimmed = body.trim()
            if (trimmed.startsWith("{") && trimmed.endsWith("}")) {
                return trimmed
            }
            // Fallback: balance braces if trailing JS follows
            val firstBrace = trimmed.indexOf('{')
            val lastBrace = trimmed.lastIndexOf('}')
            if (firstBrace >= 0 && lastBrace > firstBrace) {
                return trimmed.substring(firstBrace, lastBrace + 1)
            }
        }
        return null
    }

    private fun checkAuthRequired(doc: Document, url: String) {
        val infoMsg = doc.selectFirst(".message-info__content")?.text().orEmpty()
        if (infoMsg.contains("не имеют доступа", ignoreCase = true)) {
            throw AuthRequiredException(url = url, sourceId = id)
        }
    }

    private fun toAbsoluteUrl(url: String): String {
        val trimmed = url.trim()
        return when {
            trimmed.startsWith("http://") || trimmed.startsWith("https://") -> trimmed
            trimmed.startsWith("/") -> "$BASE_URL$trimmed"
            else -> "$BASE_URL/$trimmed"
        }
    }

    private fun formatChapterNumber(number: Float): String {
        return if (number == number.toInt().toFloat()) {
            number.toInt().toString()
        } else {
            number.toString()
        }
    }

    companion object {
        const val SOURCE_ID = "comx"
        const val BASE_URL = "https://com-x.life"
        const val HOST_IMG = "img.com-x.life"
        const val HOST_RUS = "rus.com-x.life"
        private const val WINDOW_DATA_MARKER = "window.__DATA__"
        private const val REMOVED_BY_RIGHTS_TEXT = "Выпуск был удален по требованию правообладателя"
        private val KNOWN_META_LABELS = listOf(
            "Год",
            "Издатель",
            "Автор",
            "Художник",
            "Статус",
            "Тип выпуска"
        )
    }
}
