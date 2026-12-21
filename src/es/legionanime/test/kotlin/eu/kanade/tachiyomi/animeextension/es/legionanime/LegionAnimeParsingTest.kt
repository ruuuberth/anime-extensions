package eu.kanade.tachiyomi.animeextension.es.legionanime

import eu.kanade.tachiyomi.animesource.model.SAnime
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LegionAnimeParsingTest {

    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun `details read the anime fields from the response`() {
        val details = LegionAnimeParsing.details(
            json,
            """{"response":{"anime":{"name":"Frieren","synopsis":"Una maga","genres":"Fantasía, Aventura","studios":"1, 4, 999","mal_id":"52991","status":"En emisión"}}}""",
        )

        assertEquals("Frieren", details.title)
        assertEquals("Una maga", details.description)
        assertEquals("Fantasía, Aventura", details.genre)
        assertEquals(listOf(1, 4, 999), details.studioIds)
        assertEquals("52991", details.malId)
        assertEquals("En emisión", details.status)
    }

    @Test
    fun `details fall back to empty values when fields are missing or null`() {
        val details = LegionAnimeParsing.details(
            json,
            """{"response":{"anime":{"name":null,"synopsis":null,"genres":null,"studios":null,"mal_id":null,"status":null}}}""",
        )

        assertEquals("", details.title)
        assertNull(details.description)
        assertEquals("", details.genre)
        assertTrue(details.studioIds.isEmpty())
        assertNull(details.malId)
        assertEquals("", details.status)
    }

    @Test
    fun `details tolerate missing response and malformed json`() {
        val missing = LegionAnimeParsing.details(json, "{}")
        val malformed = LegionAnimeParsing.details(json, "<html>not json</html>")

        assertEquals("", missing.title)
        assertNull(missing.malId)
        assertEquals("", malformed.title)
        assertTrue(malformed.studioIds.isEmpty())
    }

    @Test
    fun `jikan thumbnail reads the large image url and tolerates missing fields`() {
        val url = LegionAnimeParsing.jikanThumbnail(
            json,
            """{"data":{"images":{"jpg":{"large_image_url":"https://cdn.example/frieren.jpg"}}}}""",
        )
        val missing = LegionAnimeParsing.jikanThumbnail(json, """{"data":{"images":{}}}""")
        val fromNull = LegionAnimeParsing.jikanThumbnail(json, """{"data":null}""")

        assertEquals("https://cdn.example/frieren.jpg", url)
        assertNull(missing)
        assertNull(fromNull)
    }

    @Test
    fun `episodes skip entries without id or name and keep valid ones`() {
        val episodes = LegionAnimeParsing.episodes(
            json,
            """{"response":{"episodes":[
                {"id":"1","name":"1","release_date":"01-01-2020"},
                {"id":null,"name":"2","release_date":"02-01-2020"},
                {"name":"3","release_date":"03-01-2020"},
                {"id":"4","name":null,"release_date":"04-01-2020"},
                {"id":"5","name":"5"}
            ]}}""",
        )

        assertEquals(
            listOf(
                LegionAnimeParsing.EpisodeItem(id = "1", name = "1", releaseDate = "01-01-2020"),
                LegionAnimeParsing.EpisodeItem(id = "5", name = "5", releaseDate = null),
            ),
            episodes,
        )
    }

    @Test
    fun `episodes return an empty list when the response or episodes are missing`() {
        assertTrue(LegionAnimeParsing.episodes(json, "{}").isEmpty())
        assertTrue(LegionAnimeParsing.episodes(json, """{"response":null}""").isEmpty())
        assertTrue(LegionAnimeParsing.episodes(json, """{"response":{"episodes":null}}""").isEmpty())
    }

    @Test
    fun `anime list skips entries without id and defaults missing fields`() {
        val items = LegionAnimeParsing.animeItems(
            json,
            """{"response":[
                {"id":"10","nombre":"Uno","img_url":"/1.jpg"},
                {"id":null,"nombre":"Dos","img_url":"/2.jpg"},
                {"nombre":"Tres","img_url":"/3.jpg"},
                {"id":"40","nombre":null,"img_url":null}
            ]}""",
        )

        assertEquals(
            listOf(
                LegionAnimeParsing.AnimeItem(id = "10", title = "Uno", imageUrl = "/1.jpg"),
                LegionAnimeParsing.AnimeItem(id = "40", title = "", imageUrl = null),
            ),
            items,
        )
    }

    @Test
    fun `anime list returns an empty list when the response is missing or null`() {
        assertTrue(LegionAnimeParsing.animeItems(json, "{}").isEmpty())
        assertTrue(LegionAnimeParsing.animeItems(json, """{"response":null}""").isEmpty())
    }

    @Test
    fun `players skip entries without option or name and keep valid ones`() {
        val players = LegionAnimeParsing.players(
            json,
            """{"response":{"players":[
                {"option":"Desu","name":"F-https://video.example/stream"},
                {"option":null,"name":"Nope"},
                {"option":"Okru","name":null},
                {"option":"Okru","name":""}
            ]}}""",
        )

        assertEquals(
            listOf(LegionAnimeParsing.PlayerItem(server = "Desu", name = "F-https://video.example/stream")),
            players,
        )
    }

    @Test
    fun `players return an empty list when the response or players are missing`() {
        assertTrue(LegionAnimeParsing.players(json, "{}").isEmpty())
        assertTrue(LegionAnimeParsing.players(json, """{"response":null}""").isEmpty())
        assertTrue(LegionAnimeParsing.players(json, """{"response":{"players":null}}""").isEmpty())
    }

    @Test
    fun `details tolerate non object response and filter non numeric studios`() {
        val nonObject = LegionAnimeParsing.details(json, """{"response":[]}""")
        val mixedStudios = LegionAnimeParsing.details(
            json,
            """{"response":{"anime":{"studios":"abc, 2, , 4"}}}""",
        )

        assertEquals("", nonObject.title)
        assertEquals(listOf(2, 4), mixedStudios.studioIds)
    }

    @Test
    fun `jikan thumbnail tolerates malformed json and null images`() {
        assertNull(LegionAnimeParsing.jikanThumbnail(json, "<html>not json</html>"))
        assertNull(LegionAnimeParsing.jikanThumbnail(json, """{"data":{"images":{"jpg":null}}}"""))
    }

    @Test
    fun `episodes skip non object entries blank ids and malformed json`() {
        val episodes = LegionAnimeParsing.episodes(
            json,
            """{"response":{"episodes":[null, 5, "text", [], {"id":" ","name":"blank"}, {"id":"7","name":"7"}]}}""",
        )

        assertEquals(listOf(LegionAnimeParsing.EpisodeItem(id = "7", name = "7", releaseDate = null)), episodes)
        assertTrue(LegionAnimeParsing.episodes(json, "<html>not json</html>").isEmpty())
    }

    @Test
    fun `anime list skips non object entries blank ids and malformed json`() {
        val items = LegionAnimeParsing.animeItems(
            json,
            """{"response":[null, 7, "text", [], {"id":" ","nombre":"blank"}, {"id":"9","nombre":"Nueve","img_url":"/9.jpg"}]}""",
        )

        assertEquals(
            listOf(LegionAnimeParsing.AnimeItem(id = "9", title = "Nueve", imageUrl = "/9.jpg")),
            items,
        )
        assertTrue(LegionAnimeParsing.animeItems(json, "<html>not json</html>").isEmpty())
    }

    @Test
    fun `players skip non object entries blank options and malformed json`() {
        val players = LegionAnimeParsing.players(
            json,
            """{"response":{"players":[null, "text", [], {"option":" ","name":"blank"}, {"option":"Okru","name":"F-https://video.example/stream"}]}}""",
        )

        assertEquals(
            listOf(LegionAnimeParsing.PlayerItem(server = "Okru", name = "F-https://video.example/stream")),
            players,
        )
        assertTrue(LegionAnimeParsing.players(json, "<html>not json</html>").isEmpty())
    }

    @Test
    fun `player url keeps forward urls and reverses encoded ones`() {
        assertEquals(
            "https://video.example/stream",
            LegionAnimeParsing.playerUrl("F-https://video.example/stream"),
        )
        assertEquals(
            "https://video.example/player?id=1",
            LegionAnimeParsing.playerUrl("Desu-1=di?reyalp/elpmaxe.oediv//:sptth"),
        )
    }

    @Test
    fun `anime status maps known values and falls back to unknown`() {
        assertEquals(SAnime.ONGOING, LegionAnimeParsing.animeStatus("En emisión"))
        assertEquals(SAnime.COMPLETED, LegionAnimeParsing.animeStatus("Finalizado"))
        assertEquals(SAnime.UNKNOWN, LegionAnimeParsing.animeStatus(""))
        assertEquals(SAnime.UNKNOWN, LegionAnimeParsing.animeStatus("Próximamente"))
    }

    @Test
    fun `listing only continues when requested and the page has results`() {
        assertTrue(LegionAnimeParsing.hasNextPage(hasMorePages = true, itemCount = 1))
        assertFalse(LegionAnimeParsing.hasNextPage(hasMorePages = true, itemCount = 0))
        assertFalse(LegionAnimeParsing.hasNextPage(hasMorePages = false, itemCount = 1))
    }

    @Test
    fun `thumbnail url prepends the prefix only when there is an image`() {
        assertEquals(
            "https://cdn.example/1.jpg",
            LegionAnimeParsing.thumbnailUrl("/1.jpg", "https://cdn.example"),
        )
        assertNull(LegionAnimeParsing.thumbnailUrl(null, "https://cdn.example"))
    }
}
