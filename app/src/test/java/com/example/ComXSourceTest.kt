package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.network.AuthRequiredException
import com.example.data.network.CaptchaController
import com.example.data.network.GuardFailedException
import com.example.data.network.NetworkClient
import com.example.data.network.toReadableSourceError
import com.example.data.sources.ComXSource
import com.example.data.sources.SourceRegistry
import org.json.JSONObject
import org.jsoup.Jsoup
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ComXSourceTest {

    private lateinit var networkClient: NetworkClient
    private lateinit var source: ComXSource

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        networkClient = NetworkClient(context, CaptchaController())
        source = ComXSource(networkClient)
    }

    @Test
    fun sourceIsRegisteredInRegistry() {
        val registry = SourceRegistry(networkClient)
        assertTrue(registry.sources.any { it.id == ComXSource.SOURCE_ID })
        assertEquals("https://com-x.life", registry.getById(ComXSource.SOURCE_ID)?.baseUrl)
    }

    @Test
    fun parseCatalogCardsHandlesSplitTitlesAndCoverAttributes() {
        val html = """
            <html><body>
              <div id="dle-content">
                <div class="readed">
                  <div class="readed__img"><img data-src="/uploads/posts/spider.jpg" src="/placeholder.png" /></div>
                  <div class="readed__title"><a href="/123-spider-man.html">Amazing Spider-Man / Удивительный Человек-Паук<span>extra</span></a></div>
                </div>
                <div class="readed">
                  <div class="readed__img"><img src="https://com-x.life/uploads/batman.jpg" /></div>
                  <div class="readed__title"><a href="/456-batman.html">Бэтмен</a></div>
                </div>
              </div>
            </body></html>
        """.trimIndent()

        val doc = Jsoup.parse(html, ComXSource.BASE_URL)
        val cards = source.parseCatalogCards(doc)

        assertEquals(2, cards.size)
        assertEquals("Удивительный Человек-Паук", cards[0].title)
        assertEquals("https://com-x.life/123-spider-man.html", cards[0].url)
        assertEquals("https://com-x.life/uploads/posts/spider.jpg", cards[0].coverUrl)

        assertEquals("Бэтмен", cards[1].title)
        assertEquals("https://com-x.life/456-batman.html", cards[1].url)
        assertEquals("https://com-x.life/uploads/batman.jpg", cards[1].coverUrl)
    }

    @Test
    fun parseHasNextPageChecksLastChildTagName() {
        val withNext = Jsoup.parse(
            """<div class="pagination__pages"><span>1</span><a href="/page/2/">2</a><a href="/page/2/">Вперед</a></div>""",
            ComXSource.BASE_URL
        )
        val withoutNext = Jsoup.parse(
            """<div class="pagination__pages"><a href="/page/1/">1</a><span>2</span></div>""",
            ComXSource.BASE_URL
        )
        assertTrue(source.parseHasNextPage(withNext))
        assertFalse(source.parseHasNextPage(withoutNext))
    }

    @Test
    fun parsePageListMetadataExtractsFieldsFromLinkAndOwnText() {
        val html = """
            <ul class="page__list">
              <li><div>Год:</div> <a href="/year/2023/">2023</a></li>
              <li><div>Издатель:</div> <a href="/pub/marvel/">Marvel</a></li>
              <li><div>Автор:</div> Стэн Ли</li>
              <li><div>Художник:</div> <a href="/art/ditko/">Стив Дитко</a></li>
              <li><div>Статус:</div> Продолжается</li>
              <li><div>Тип выпуска:</div> Серия</li>
            </ul>
        """.trimIndent()
        val doc = Jsoup.parse(html, ComXSource.BASE_URL)
        val meta = source.parsePageListMetadata(doc)

        assertEquals(
            listOf(
                "Год" to "2023",
                "Издатель" to "Marvel",
                "Автор" to "Стэн Ли",
                "Художник" to "Стив Дитко",
                "Статус" to "Продолжается",
                "Тип выпуска" to "Серия"
            ),
            meta
        )
    }

    @Test
    fun extractWindowDataJsonParsesTitleAndReaderScripts() {
        val titleHtml = """
            <html><head></head><body>
              <script>
                window.__DATA__ = {"news_id": 789, "chapters": [{"id": 102, "title": "Глава 2", "number": 2, "date": "15.04.2024"}, {"id": 101, "title": "Глава 1", "number": 1, "date": "01.04.2024"}]};
              </script>
            </body></html>
        """.trimIndent()
        val titleDoc = Jsoup.parse(titleHtml, ComXSource.BASE_URL)
        val titleJsonText = source.extractWindowDataJson(titleDoc)!!
        val titleJson = JSONObject(titleJsonText)
        assertEquals(789, titleJson.getInt("news_id"))
        assertEquals(2, titleJson.getJSONArray("chapters").length())

        val readerHtml = """
            <html><body>
              <script>
                window.__DATA__ = {"host":"img.com-x.life","host_ru":"rus.com-x.life","images":["789/101/001.jpg","789/101/002.jpg"]};window.__EXTRA__ = {"foo":1};
              </script>
            </body></html>
        """.trimIndent()
        val readerDoc = Jsoup.parse(readerHtml, ComXSource.BASE_URL)
        val readerJsonText = source.extractWindowDataJson(readerDoc, stopBeforeNextWindow = true)!!
        val readerJson = JSONObject(readerJsonText)
        assertEquals("img.com-x.life", readerJson.getString("host"))
        assertEquals(2, readerJson.getJSONArray("images").length())
    }

    @Test
    fun alternateImageUrlSwitchesBetweenComXHosts() {
        assertEquals(
            "https://rus.com-x.life/comix/1/2/001.jpg",
            source.alternateImageUrl("https://img.com-x.life/comix/1/2/001.jpg")
        )
        assertEquals(
            "https://img.com-x.life/comix/1/2/001.jpg",
            source.alternateImageUrl("https://rus.com-x.life/comix/1/2/001.jpg")
        )
        assertNull(source.alternateImageUrl("https://other.example.com/comix/001.jpg"))
    }

    @Test
    fun protectionAndAuthErrorMessagesMatchSpecification() {
        assertEquals(
            "Нужна авторизация на сайте",
            AuthRequiredException("https://com-x.life/123.html", "comx").toReadableSourceError()
        )
        assertEquals(
            "Открой источник в WebView, чтобы пройти защиту сайта",
            GuardFailedException("https://com-x.life/comix-read/", "comx").toReadableSourceError()
        )
    }
}
