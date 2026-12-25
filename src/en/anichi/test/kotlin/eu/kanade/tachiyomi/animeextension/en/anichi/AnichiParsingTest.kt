package eu.kanade.tachiyomi.animeextension.en.anichi

import kotlinx.coroutines.runBlocking
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

class AnichiParsingTest {

    private fun document(html: String): Document = Jsoup.parse(html, "https://anichi.to/watch/current")

    private fun item(href: String, name: String, thumbnail: String): String = """
        <div class="item">
            <a href="$href"></a>
            <div class="info"><span class="name">$name</span></div>
            <img data-src="$thumbnail">
        </div>
    """.trimIndent()

    private fun watchOrderItem(href: String, name: String, thumbnail: String): String = """
        <div class="item flexserieslist">
            <a href="$href"></a>
            <div class="info"><span class="name">$name</span></div>
            <img data-src="$thumbnail">
        </div>
    """.trimIndent()

    private fun page(items: String): Document = document(
        """
        <section class="series-reco">
            <h2>Recommended</h2>
            $items
        </section>
        """.trimIndent(),
    )

    private fun loadRelated(
        pageDocument: Document,
        animeId: String? = "123",
        currentAnimePath: String = "/watch/current",
        loadWatchOrder: suspend (String) -> Document = { document("") },
        title: (Element) -> String = { it.text() },
        logFailure: (String, Exception) -> Unit = { _, _ -> },
    ): List<AnichiParsing.RelatedAnime> = runBlocking {
        AnichiParsing.loadRelated(
            document = pageDocument,
            currentAnimePath = currentAnimePath,
            animeId = animeId,
            watchOrderItemSelector = ".item.flexserieslist",
            recommendedSectionSelector = "section.series-reco",
            loadWatchOrder = loadWatchOrder,
            title = title,
            logFailure = logFailure,
        )
    }

    @Test
    fun `loads watch order before recommended and skips current and duplicate entries`() {
        val requestedIds = mutableListOf<String>()
        val watchOrder = document(
            watchOrderItem("https://anichi.to/watch/wo-1/ep-4?x=1", "Watch One", "https://img.example/wo1.jpg") +
                watchOrderItem("https://anichi.to/watch/current", "Current", "https://img.example/current.jpg") +
                watchOrderItem("https://anichi.to/watch/shared", "Shared Watch", "https://img.example/shared-watch.jpg"),
        )
        val pageDocument = page(
            item("https://anichi.to/watch/rec-1?y=2", "Recommended One", "https://img.example/rec1.jpg") +
                item("https://anichi.to/watch/shared", "Shared Recommended", "https://img.example/shared-rec.jpg"),
        )

        val result = loadRelated(
            pageDocument = pageDocument,
            loadWatchOrder = { id ->
                requestedIds.add(id)
                watchOrder
            },
            logFailure = { _, _ -> error("should not log") },
        )

        assertEquals(listOf("123"), requestedIds)
        assertEquals(
            listOf(
                AnichiParsing.RelatedAnime("/watch/wo-1", "Watch One", "https://img.example/wo1.jpg"),
                AnichiParsing.RelatedAnime("/watch/shared", "Shared Watch", "https://img.example/shared-watch.jpg"),
                AnichiParsing.RelatedAnime("/watch/rec-1", "Recommended One", "https://img.example/rec1.jpg"),
            ),
            result,
        )
    }

    @Test
    fun `a failing watch order is logged while recommended animes still load`() {
        val failure = IOException("watch order endpoint down")
        val logged = mutableListOf<Pair<String, Exception>>()

        val result = loadRelated(
            pageDocument = page(item("https://anichi.to/watch/rec-1", "Recommended One", "https://img.example/rec1.jpg")),
            animeId = "456",
            loadWatchOrder = { throw failure },
            logFailure = { message, error -> logged.add(message to error) },
        )

        val (message, loggedError) = logged.single()
        assertEquals("Failed to load watch order for anime 456", message)
        assertSame(failure, loggedError)
        assertEquals(
            listOf(AnichiParsing.RelatedAnime("/watch/rec-1", "Recommended One", "https://img.example/rec1.jpg")),
            result,
        )
    }

    @Test
    fun `a page without anime id skips the watch order request and still loads recommended`() {
        val logged = mutableListOf<Pair<String, Exception>>()

        val result = loadRelated(
            pageDocument = page(item("https://anichi.to/anime/rec-2", "Recommended Two", "https://img.example/rec2.jpg")),
            animeId = " ",
            loadWatchOrder = { error("should not request watch order") },
            logFailure = { message, error -> logged.add(message to error) },
        )

        assertTrue(logged.isEmpty())
        assertEquals(
            listOf(AnichiParsing.RelatedAnime("/anime/rec-2", "Recommended Two", "https://img.example/rec2.jpg")),
            result,
        )
    }

    @Test
    fun `an empty watch order document keeps the recommended animes`() {
        val logged = mutableListOf<Pair<String, Exception>>()

        val result = loadRelated(
            pageDocument = page(item("https://anichi.to/watch/rec-3", "Recommended Three", "https://img.example/rec3.jpg")),
            loadWatchOrder = { document("") },
            logFailure = { message, error -> logged.add(message to error) },
        )

        assertTrue(logged.isEmpty())
        assertEquals(
            listOf(AnichiParsing.RelatedAnime("/watch/rec-3", "Recommended Three", "https://img.example/rec3.jpg")),
            result,
        )
    }
}
