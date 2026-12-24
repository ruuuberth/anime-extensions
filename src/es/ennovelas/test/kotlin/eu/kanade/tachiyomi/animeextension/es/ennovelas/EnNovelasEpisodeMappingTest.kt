package eu.kanade.tachiyomi.animeextension.es.ennovelas

import eu.kanade.tachiyomi.animesource.model.SEpisode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

class EnNovelasEpisodeMappingTest {

    @Suppress("PropertyName")
    private class FakeEpisode : SEpisode {
        override var url: String = ""
        override var name: String = ""
        override var date_upload: Long = 0L
        override var episode_number: Float = 0f
        override var fillermark: Boolean = false
        override var scanlator: String? = null
        override var summary: String? = null
        override var preview_url: String? = null
    }

    @Test
    fun `maps parsed episodes to reversed SEpisode instances with their fields`() {
        val parsed = EnNovelasParsing.ParseResult(
            episodes = listOf(
                EnNovelasParsing.Episode("/cap-1", "T1 - E1 - Cap 1", 1f),
                EnNovelasParsing.Episode("/cap-2", "T1 - E2 - Cap 2", 2f),
            ),
            failures = emptyList(),
        )

        val episodes = EnNovelasParsing.toSEpisodes(
            parsed,
            logFailure = { _, _ -> },
            createEpisode = { FakeEpisode() },
            setUrlWithoutDomain = { url -> this.url = url },
        )

        assertTrue(episodes.all { it is FakeEpisode })
        assertEquals(listOf("/cap-2", "/cap-1"), episodes.map { it.url })
        assertEquals(listOf("T1 - E2 - Cap 2", "T1 - E1 - Cap 1"), episodes.map { it.name })
        assertEquals(listOf(2f, 1f), episodes.map { it.episode_number })
    }

    @Test
    fun `logs failures from episodes parsed on a page without seasons`() {
        val failureError = IllegalArgumentException("Invalid episode number")
        val parsed = EnNovelasParsing.ParseResult(
            episodes = emptyList(),
            failures = listOf(
                EnNovelasParsing.Failure(EnNovelasParsing.Season("", ""), failureError),
            ),
        )
        val logged = mutableListOf<Pair<String, Exception>>()

        EnNovelasParsing.toSEpisodes(
            parsed,
            logFailure = { message, exception -> logged.add(message to exception) },
            createEpisode = { error("should not create episodes") },
            setUrlWithoutDomain = { error("should not map urls") },
        )

        assertEquals(listOf("Failed to parse episodes on a page without seasons"), logged.map { it.first })
        assertSame(failureError, logged.single().second)
    }

    @Test
    fun `logs every failed season with its number series id and error`() {
        val firstError = IOException("down")
        val secondError = IllegalStateException("broken html")
        val parsed = EnNovelasParsing.ParseResult(
            episodes = emptyList(),
            failures = listOf(
                EnNovelasParsing.Failure(EnNovelasParsing.Season("22", "2"), firstError),
                EnNovelasParsing.Failure(EnNovelasParsing.Season("11", "1"), secondError),
            ),
        )
        val logged = mutableListOf<Pair<String, Exception>>()

        val episodes = EnNovelasParsing.toSEpisodes(
            parsed,
            logFailure = { message, error -> logged.add(message to error) },
            createEpisode = { error("should not create episodes") },
            setUrlWithoutDomain = { error("should not map urls") },
        )

        assertTrue(episodes.isEmpty())
        assertEquals(
            listOf(
                "Failed to load episodes for season 2 (seriesID=22)",
                "Failed to load episodes for season 1 (seriesID=11)",
            ),
            logged.map { it.first },
        )
        assertSame(firstError, logged[0].second)
        assertSame(secondError, logged[1].second)
    }
}
