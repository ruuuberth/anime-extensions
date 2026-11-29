package eu.kanade.tachiyomi.animeextension.es.tiodonghua

import kotlinx.serialization.json.Json
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.BeforeClass
import org.junit.Test
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.addSingleton

/**
 * Exercises the Next.js payload handling of the source with hydration fixtures, without the app.
 *
 * `extractNextJs` needs the `jsonInstance` that the app registers through Injekt, so the tests
 * register one themselves, the same way `core`'s own `NextJsTest` does.
 */
class TiodonghuaNextJsTest {

    companion object {
        @JvmStatic
        @BeforeClass
        fun registerJson() {
            Injekt.addSingleton(Json { ignoreUnknownKeys = true })
        }
    }

    /** Builds the pages-router payload (`<script id="__NEXT_DATA__">`) around [pageProps]. */
    private fun document(pageProps: String): Document = Jsoup.parse(
        """<html><body><script id="__NEXT_DATA__" type="application/json">{"props":{"pageProps":$pageProps}}</script></body></html>""",
    )

    @Test
    fun `season list is extracted from the hydrated payload`() {
        val seasons = NextJsPayload.seasonList(
            document(
                """
                {"seasons":[{"season_number":1,"episodes":[
                  {"id":251,"episode_number":179,"published_at":"2026-11-22T00:00:00+00:00"},
                  {"id":359,"episode_number":190}
                ]}]}
                """,
            ),
        )

        assertEquals(1, seasons.size)
        assertEquals(1, seasons.single().seasonNumber)
        assertEquals(listOf(179F, 190F), seasons.single().episodes.map { it.number })
        assertEquals("2026-11-22T00:00:00+00:00", seasons.single().episodes.first().publishedAt)
    }

    @Test
    fun `every season of the payload is returned`() {
        val seasons = NextJsPayload.seasonList(
            document(
                """
                {"seasons":[
                  {"season_number":1,"episodes":[{"id":1,"episode_number":1}]},
                  {"season_number":2,"episodes":[{"id":2,"episode_number":13}]}
                ]}
                """,
            ),
        )

        assertEquals(listOf(1, 2), seasons.map { it.seasonNumber })
        assertEquals(listOf(1F, 13F), seasons.map { it.episodes.single().number })
    }

    @Test
    fun `hoster list is extracted from the hydrated payload`() {
        val sources = NextJsPayload.sourceList(
            document(
                """
                {"sources":[
                  {"name":"Morencius","server":{"name":"Morencius"},"embed_url":"https://morencius.com/e/abc"},
                  {"name":"Voe","server":{"name":"Voe"},"embed_url":"https://voe.sx/e/def"}
                ]}
                """,
            ),
        )

        assertEquals(listOf("https://morencius.com/e/abc", "https://voe.sx/e/def"), sources.map { it.embedUrl })
        assertEquals(listOf("Morencius", "Voe"), sources.map { it.server.name })
    }

    @Test
    fun `a page without a payload yields no seasons`() {
        val document = Jsoup.parse("""<html><body><a href="/ver/251">Ver Episodio 179 Capítulo 179</a></body></html>""")

        assertTrue(NextJsPayload.seasonList(document).isEmpty())
        assertTrue(NextJsPayload.sourceList(document).isEmpty())
    }
}
