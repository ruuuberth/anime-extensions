package eu.kanade.tachiyomi.animeextension.es.legionanime

import org.junit.Assert.assertEquals
import org.junit.Test

class LegionAnimeUrlsTest {

    private val baseUrl = "https://legionanime.club"

    @Test
    fun `listing requests append the api path and pagination offset`() {
        assertEquals(
            "$baseUrl/api/v2/directories?studio=0&not_genre=&year=&orderBy=4&language=&type=&duration=&search=&letter=0&limit=24&genre=&season=&page=24&status=",
            LegionAnimeUrls.listing(baseUrl, page = 2, orderBy = 4),
        )
    }

    @Test
    fun `search builds the directories query with filters`() {
        assertEquals(
            "$baseUrl/api/v2/directories?studio=1&not_genre=2&year=&orderBy=3&language=&type=&duration=&search=naruto&letter=0&limit=24&genre=4&season=&page=0&status=1",
            LegionAnimeUrls.search(
                baseUrl = baseUrl,
                page = 1,
                query = "naruto",
                genre = "4",
                orderBy = "3",
                excludeGenre = "2",
                studio = "1",
                status = "1",
            ),
        )
    }

    @Test
    fun `episode links use the v2 api path of the configured base url`() {
        assertEquals(
            "https://mirror.example/api/v2/episode_links/77",
            LegionAnimeUrls.episodeLinks("https://mirror.example", "77"),
        )
    }

    @Test
    fun `episode detail urls use the v1 api path of the configured base url`() {
        assertEquals(
            "https://mirror.example/api/v1/episodes/42",
            LegionAnimeUrls.episodes("https://mirror.example", "42"),
        )
    }
}
