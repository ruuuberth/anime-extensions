package eu.kanade.tachiyomi.animeextension.es.tiodonghua

import eu.kanade.tachiyomi.animesource.model.SAnime
import kotlinx.serialization.json.Json
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.BeforeClass
import org.junit.Test
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.addSingleton

class TiodonghuaParsingTest {

    companion object {
        private const val BASE_URL = "https://tiodonghua.lat"

        @JvmStatic
        @BeforeClass
        fun registerJson() {
            Injekt.addSingleton(Json { ignoreUnknownKeys = true })
        }
    }

    private fun document(html: String): Document = Jsoup.parse(html, BASE_URL)

    private fun payload(body: String): Document = document(
        """<html><body><script id="__NEXT_DATA__" type="application/json">{"props":{"pageProps":$body}}</script></body></html>""",
    )

    @Test
    fun `details read the title, description, genres, poster and ongoing status`() {
        val details = TiodonghuaParsing.details(
            document(
                """
                <html><head>
                <meta property="og:image" content="https://cdn.tiodonghua.lat/otros/banner.jpg">
                <meta property="og:image" content="https://cdn.tiodonghua.lat/posters/frieren.jpg">
                </head><body>
                <div class="estado">En Emisión</div>
                <h1>  Frieren  </h1>
                <p class="leading-relaxed max-w-3xl">Una maga elfa recorre el mundo.</p>
                <a href="/explorar?genre=Fantas%C3%ADa">Fantasía</a>
                <a href="/explorar?genre=Aventura">Aventura</a>
                </body></html>
                """,
            ),
        )

        assertEquals("Frieren", details.title)
        assertEquals("Una maga elfa recorre el mundo.", details.description)
        assertEquals("Fantasía, Aventura", details.genre)
        assertEquals("https://cdn.tiodonghua.lat/posters/frieren.jpg", details.thumbnailUrl)
        assertEquals(SAnime.ONGOING, details.status)
    }

    @Test
    fun `details fall back to the meta description, banner and completed status`() {
        val details = TiodonghuaParsing.details(
            document(
                """
                <html><head>
                <meta property="og:description" content="Descripción de la ficha">
                <meta property="og:image" content="https://cdn.tiodonghua.lat/otros/banner.jpg">
                </head><body>
                <span>Finalizado</span>
                <h1>Bleach</h1>
                </body></html>
                """,
            ),
        )

        assertEquals("Bleach", details.title)
        assertEquals("Descripción de la ficha", details.description)
        assertEquals("https://cdn.tiodonghua.lat/otros/banner.jpg", details.thumbnailUrl)
        assertEquals(SAnime.COMPLETED, details.status)
    }

    @Test
    fun `details of a page without status markers stay unknown and empty`() {
        val details = TiodonghuaParsing.details(document("<html><body><main></main></body></html>"))

        assertEquals("", details.title)
        assertNull(details.description)
        assertEquals(SAnime.UNKNOWN, details.status)
    }

    @Test
    fun `hosters keep the absolute embeds, fall back through the names and drop repeats`() {
        val hosters = TiodonghuaParsing.hosters(
            payload(
                """
                {"sources":[
                  {"name":"Morencius","server":{"name":"Morencius"},"embed_url":"https://morencius.com/e/abc"},
                  {"name":"","server":{"name":""},"embed_url":"https://voe.sx/e/def"},
                  {"name":"Alterno","server":{"name":""},"embed_url":"https://otro.example/e/ghi"},
                  {"name":"Relativo","server":{"name":"Relativo"},"embed_url":"/e/jkl"},
                  {"name":"Morencius","server":{"name":"Morencius"},"embed_url":"https://morencius.com/e/abc"}
                ]}
                """,
            ),
        )

        assertEquals(
            listOf("https://morencius.com/e/abc", "https://voe.sx/e/def", "https://otro.example/e/ghi"),
            hosters.map { it.url },
        )
        assertEquals(listOf("Morencius", "Servidor", "Alterno"), hosters.map { it.name })
    }

    @Test
    fun `a page without a payload yields no hosters`() {
        assertEquals(emptyList<TiodonghuaParsing.HosterInfo>(), TiodonghuaParsing.hosters(document("<html><body></body></html>")))
    }

    @Test
    fun `static episodes read the number, name and url and sort them newest first`() {
        val episodes = TiodonghuaParsing.staticEpisodes(
            document(
                """
                <html><body><main>
                <a href="/ver/251">Ver Episodio 179 Capítulo 179</a>
                <a href="/ver/250">Ver Episodio 178.5 Capítulo 178.5</a>
                <a href="/ver/249">Tráiler</a>
                <a href="/ver/251">Ver Episodio 179 Capítulo 179</a>
                </main></body></html>
                """,
            ),
        )

        assertEquals(listOf(179F, 178.5F), episodes.map { it.number })
        assertEquals(listOf("Episodio 179", "Episodio 178.5"), episodes.map { it.name })
        assertEquals(listOf("/ver/251", "/ver/250"), episodes.map { it.url })
    }

    @Test
    fun `a page without episode links yields no static episodes`() {
        assertEquals(
            emptyList<TiodonghuaParsing.EpisodeInfo>(),
            TiodonghuaParsing.staticEpisodes(document("<html><body><a href=\"/donghua/x\">Ficha</a></body></html>")),
        )
    }
}
