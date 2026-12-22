package eu.kanade.tachiyomi.animeextension.es.ennovelas

import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

class EnNovelasParsingTest {

    private fun document(html: String): Document = Jsoup.parse(html, "https://l.ennovelas-tv.com/")

    private fun episode(badge: String, title: String, href: String): String = """
        <div class="block-post">
            <a href="$href">
                <span class="episodeNum"><span>Temporada</span><span>$badge</span></span>
                <span class="title">$title</span>
            </a>
        </div>
    """.trimIndent()

    private val seasonsHtml = """
        <div class="listSeasons">
            <li data-season="11">Temporada 1</li>
            <li data-season="22">Temporada 2</li>
        </div>
    """.trimIndent()

    private val singleSeasonHtml = """
        <div class="listSeasons">
            <li data-season="11">Temporada 1</li>
        </div>
    """.trimIndent()

    @Test
    fun `loads seasons in reverse order and numbers episodes continuously`() {
        val requested = mutableListOf<String>()
        val result = EnNovelasParsing.loadEpisodes(document(seasonsHtml)) { season ->
            requested.add(season.id)
            when (season.id) {
                "22" -> document(episode("4", "Cap 4", "/cap-4") + episode("5", "Cap 5", "/cap-5"))
                else -> document(episode("1", "Cap 1", "/cap-1"))
            }
        }

        assertEquals(listOf("22", "11"), requested)
        assertTrue(result.failures.isEmpty())
        assertEquals(listOf("/cap-4", "/cap-5", "/cap-1"), result.episodes.map { it.url })
        assertEquals(listOf("T2 - E4 - Cap 4", "T2 - E5 - Cap 5", "T1 - E1 - Cap 1"), result.episodes.map { it.name })
        assertEquals(listOf(1f, 2f, 3f), result.episodes.map { it.number })
    }

    @Test
    fun `a failing season is recorded while the remaining seasons still parse`() {
        val result = EnNovelasParsing.loadEpisodes(document(seasonsHtml)) { season ->
            when (season.id) {
                "22" -> throw IOException("season endpoint down")
                else -> document(episode("1", "Cap 1", "/cap-1"))
            }
        }

        val failure = result.failures.single()
        assertEquals(EnNovelasParsing.Season("22", "2"), failure.season)
        assertEquals("season endpoint down", failure.error.message)
        assertEquals(listOf("T1 - E1 - Cap 1"), result.episodes.map { it.name })
        assertEquals(1f, result.episodes.single().number)
    }

    @Test
    fun `a season with broken markup keeps its valid episodes and records the broken one`() {
        val broken = """<div class="block-post"><a href="/cap-3"></a></div>"""
        val result = EnNovelasParsing.loadEpisodes(document(seasonsHtml)) { season ->
            if (season.id == "22") document(episode("4", "Cap 4", "/cap-4") + broken + episode("6", "Cap 6", "/cap-6")) else document(episode("1", "Cap 1", "/cap-1"))
        }

        assertEquals("22", result.failures.single().season.id)
        assertTrue(result.failures.single().error is NullPointerException)
        assertEquals(listOf("/cap-4", "/cap-6", "/cap-1"), result.episodes.map { it.url })
        assertEquals(listOf("T2 - E4 - Cap 4", "T2 - E6 - Cap 6", "T1 - E1 - Cap 1"), result.episodes.map { it.name })
        assertEquals(listOf(1f, 2f, 3f), result.episodes.map { it.number })
    }

    @Test
    fun `when every season fails the result reports each failure and has no episodes`() {
        val result = EnNovelasParsing.loadEpisodes(document(seasonsHtml)) { season ->
            throw IOException("boom ${season.id}")
        }

        assertEquals(listOf("22", "11"), result.failures.map { it.season.id })
        assertTrue(result.episodes.isEmpty())
    }

    @Test
    fun `a season without a numeric badge falls back to the running episode number`() {
        val result = EnNovelasParsing.loadEpisodes(document(singleSeasonHtml)) {
            document(episode("E", "Cap 1", "/cap-1"))
        }

        assertEquals(listOf("T1 - E1.0 - Cap 1"), result.episodes.map { it.name })
        assertEquals(1f, result.episodes.single().number)
    }

    @Test
    fun `a page without seasons parses its episode blocks directly`() {
        var fetchCalled = false
        val html = episode("7", "Cap 7", "/cap-7") + episode("8", "Cap 8", "/cap-8")
        val result = EnNovelasParsing.loadEpisodes(document(html)) {
            fetchCalled = true
            error("should not fetch seasons")
        }

        assertFalse(fetchCalled)
        assertTrue(result.failures.isEmpty())
        assertEquals(listOf("Cap 7", "Cap 8"), result.episodes.map { it.name })
        assertEquals(listOf(7f, 8f), result.episodes.map { it.number })
    }

    @Test
    fun `a season without episode blocks records no failure and does not consume episode numbers`() {
        val requested = mutableListOf<String>()
        val result = EnNovelasParsing.loadEpisodes(document(seasonsHtml)) { season ->
            requested.add(season.id)
            if (season.id == "22") document("") else document(episode("1", "Cap 1", "/cap-1"))
        }

        assertEquals(listOf("22", "11"), requested)
        assertTrue(result.failures.isEmpty())
        assertEquals(listOf("T1 - E1 - Cap 1"), result.episodes.map { it.name })
        assertEquals(1f, result.episodes.single().number)
    }
}
