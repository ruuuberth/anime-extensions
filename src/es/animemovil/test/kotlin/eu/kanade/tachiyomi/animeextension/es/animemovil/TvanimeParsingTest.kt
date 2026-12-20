package eu.kanade.tachiyomi.animeextension.es.animemovil

import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TvanimeParsingTest {

    private val url = "https://tvanime.tv/anime/one-piece"

    private fun document(html: String): Document = Jsoup.parse(html, url)

    private val catalogHtml = """
        <html><body>
        <div class="catalog-grid">
            <article class="anime-card">
                <a class="anime-card-image" href="https://tvanime.tv/anime/one-piece">
                    <img src="https://cdn.hentaila.com/covers/1.jpg" alt="One Piece">
                    <span class="anime-card-type">TV</span>
                </a>
                <div class="anime-card-body">
                    <h2 class="anime-card-title"><a href="https://tvanime.tv/anime/one-piece">One Piece</a></h2>
                    <div class="anime-card-meta"><span>1999</span><span>En emisión</span></div>
                </div>
            </article>
            <article class="anime-card">
                <a class="anime-card-image" href="/anime/relative-slug">
                    <img src="/covers/2.jpg" alt="Relative">
                </a>
                <div class="anime-card-body">
                    <h2 class="anime-card-title"><a href="/anime/relative-slug">Relative</a></h2>
                    <div class="anime-card-meta"><span>2020</span></div>
                </div>
            </article>
        </div>
        </body></html>
    """.trimIndent()

    private val paginationHtml = """
        <html><body>
        <div class="catalog-pagination">
            <nav aria-label="Paginación del catálogo">
                <span class="pagination-disabled">«</span>
                <span class="pagination-disabled">‹</span>
                <span class="pagination-current" aria-current="page">1</span>
                <a href="https://tvanime.tv/directorio?page=2">2</a>
                <a href="https://tvanime.tv/directorio?page=3">3</a>
            </nav>
        </div>
        </body></html>
    """.trimIndent()

    private val lastPageHtml = """
        <html><body>
        <div class="catalog-pagination">
            <nav aria-label="Paginación del catálogo">
                <a href="https://tvanime.tv/directorio?page=22">«</a>
                <a href="https://tvanime.tv/directorio?page=23">‹</a>
                <a href="https://tvanime.tv/directorio?page=22">22</a>
                <a href="https://tvanime.tv/directorio?page=23">23</a>
                <span class="pagination-current" aria-current="page">24</span>
            </nav>
        </div>
        </body></html>
    """.trimIndent()

    private val animeHtml = """
        <html><body>
        <section class="anime-hero">
            <div class="anime-poster"><img src="https://cdn.hentaila.com/covers/1235.jpg" alt="Majime na Kimi ni Hamaru Karada The Animation"></div>
            <div class="anime-info">
                <div class="anime-status">En emisión</div>
                <h1 class="anime-title">Majime na Kimi ni Hamaru Karada The Animation</h1>
                <p class="anime-synopsis">La sinopsis del anime.</p>
                <div class="anime-genres">
                    <a href="https://tvanime.tv/genero/tetonas">Tetonas</a>
                    <a href="https://tvanime.tv/genero/vanilla">Vanilla</a>
                </div>
            </div>
        </section>
        </body></html>
    """.trimIndent()

    private val episodesHtml = """
        <html><body>
        <div id="episodes-content" data-anime-slug="one-piece">
            <div class="episode-page-info">
                <span>Mostrando</span><strong>1</strong><span>-</span><strong>50</strong><span>de</span><strong>1180</strong>
            </div>
            <div class="episode-grid">
                <a class="episode-card" href="https://tvanime.tv/anime/one-piece/episodio/episodio-1">
                    <div class="episode-card-image">
                        <img src="https://cdn.hentaila.com/screenshots/1/1.jpg" alt="">
                        <span class="episode-number">E1</span>
                    </div>
                    <div class="episode-card-body"><strong>Episodio 1</strong></div>
                </a>
                <a class="episode-card" href="/anime/one-piece/episodio/episodio-51">
                    <div class="episode-card-image"><span class="episode-number">E51</span></div>
                    <div class="episode-card-body"><strong>Episodio 51</strong></div>
                </a>
            </div>
        </div>
        </body></html>
    """.trimIndent()

    private val serversHtml = """
        <html><body>
        <section class="watch-servers">
            <button type="button" class="watch-server active"
                data-server-url="https://cdn.dotanborito.net/m3u8/447e78"
                data-server-name="VIP" data-server-language="SUB" data-server-priority="2" data-server-provider="vip">
                <span>VIP</span>
            </button>
            <button type="button" class="watch-server"
                data-server-url="https://voe.sx/e/l6jh6psqp0n3"
                data-server-name="Voe" data-server-language="SUB" data-server-priority="4" data-server-provider="">
                <span>Voe</span>
            </button>
            <button type="button" class="watch-server"
                data-server-url="   "
                data-server-name="Broken" data-server-language="SUB" data-server-priority="100" data-server-provider="">
                <span>Broken</span>
            </button>
        </section>
        </body></html>
    """.trimIndent()

    @Test
    fun `catalog items are parsed from the anime cards`() {
        val items = TvanimeParsing.catalogItems(document(catalogHtml))

        assertEquals(2, items.size)
        assertEquals("https://tvanime.tv/anime/one-piece", items[0].url)
        assertEquals("One Piece", items[0].title)
        assertEquals("https://cdn.hentaila.com/covers/1.jpg", items[0].thumbnailUrl)
        assertEquals("En emisión", items[0].status)
        assertEquals("https://tvanime.tv/anime/relative-slug", items[1].url)
        assertEquals("https://tvanime.tv/covers/2.jpg", items[1].thumbnailUrl)
    }

    @Test
    fun `catalog cards without a link are skipped`() {
        val html = """
            <html><body>
            <div class="catalog-grid">
                <article class="anime-card">
                    <div class="anime-card-body">
                        <h2 class="anime-card-title"><a>Broken</a></h2>
                    </div>
                </article>
                <article class="anime-card">
                    <a class="anime-card-image" href="/anime/valid">
                        <img src="/covers/3.jpg" alt="Valid">
                    </a>
                    <div class="anime-card-body">
                        <h2 class="anime-card-title"><a href="/anime/valid">Valid</a></h2>
                    </div>
                </article>
            </div>
            </body></html>
        """.trimIndent()

        val items = TvanimeParsing.catalogItems(document(html))

        assertEquals(1, items.size)
        assertEquals("https://tvanime.tv/anime/valid", items[0].url)
    }

    @Test
    fun `catalog status stays empty when the card shows no known status`() {
        val items = TvanimeParsing.catalogItems(document(catalogHtml))

        assertEquals("", items[1].status)
    }

    @Test
    fun `catalog next page exists when a higher page is linked`() {
        assertTrue(TvanimeParsing.hasNextCatalogPage(document(paginationHtml), 1))
    }

    @Test
    fun `catalog next page is absent on the last page`() {
        assertFalse(TvanimeParsing.hasNextCatalogPage(document(lastPageHtml), 24))
    }

    @Test
    fun `anime info is parsed from the hero section`() {
        val info = TvanimeParsing.animeInfo(document(animeHtml))

        assertEquals("Majime na Kimi ni Hamaru Karada The Animation", info.title)
        assertEquals("La sinopsis del anime.", info.description)
        assertEquals("https://cdn.hentaila.com/covers/1235.jpg", info.thumbnailUrl)
        assertEquals("Tetonas, Vanilla", info.genre)
        assertEquals("En emisión", info.status)
    }

    @Test
    fun `episode cards are parsed with number and name`() {
        val cards = TvanimeParsing.episodeCards(document(episodesHtml))

        assertEquals(2, cards.size)
        assertEquals("https://tvanime.tv/anime/one-piece/episodio/episodio-1", cards[0].url)
        assertEquals("Episodio 1", cards[0].name)
        assertEquals(1f, cards[0].number)
        assertEquals("https://tvanime.tv/anime/one-piece/episodio/episodio-51", cards[1].url)
        assertEquals("Episodio 51", cards[1].name)
        assertEquals(51f, cards[1].number)
    }

    @Test
    fun `episode number is null when the badge is missing`() {
        val html = episodesHtml.replace("""<span class="episode-number">E1</span>""", "")

        val cards = TvanimeParsing.episodeCards(document(html))

        assertNull(cards[0].number)
        assertEquals(51f, cards[1].number)
    }

    @Test
    fun `episode total is read from the page info`() {
        assertEquals(1180, TvanimeParsing.episodeTotal(document(episodesHtml)))
    }

    @Test
    fun `episode total is null without the page info`() {
        val html = episodesHtml.replace(Regex("""<div class="episode-page-info">.*?</div>""", RegexOption.DOT_MATCHES_ALL), "")

        assertNull(TvanimeParsing.episodeTotal(document(html)))
    }

    @Test
    fun `episode slug is read from the episodes content`() {
        assertEquals("one-piece", TvanimeParsing.episodeSlug(document(episodesHtml)))
        assertNull(TvanimeParsing.episodeSlug(document(animeHtml)))
    }

    @Test
    fun `server buttons are parsed with url, name and provider`() {
        val servers = TvanimeParsing.serverButtons(document(serversHtml))

        assertEquals(2, servers.size)
        assertEquals("https://cdn.dotanborito.net/m3u8/447e78", servers[0].url)
        assertEquals("VIP", servers[0].name)
        assertEquals("vip", servers[0].provider)
        assertEquals("https://voe.sx/e/l6jh6psqp0n3", servers[1].url)
        assertEquals("Voe", servers[1].name)
        assertEquals("", servers[1].provider)
    }

    @Test
    fun `server buttons with a blank url are skipped`() {
        val servers = TvanimeParsing.serverButtons(document(serversHtml))

        assertTrue(servers.none { it.name == "Broken" })
    }
}
