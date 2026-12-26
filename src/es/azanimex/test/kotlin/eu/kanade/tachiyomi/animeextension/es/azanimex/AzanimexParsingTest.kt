package eu.kanade.tachiyomi.animeextension.es.azanimex

import okhttp3.HttpUrl.Companion.toHttpUrl
import org.jsoup.Jsoup
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class AzanimexParsingTest {

    private val card = """
        <li class="wp-block-post post type-post">
            <figure class="wp-block-post-featured-image">
                <a href="https://www.az-animex.com/look-back/">
                    <img src="https://img.example/look-back.jpg" data-src="https://img.example/old.jpg" alt="Look Back">
                </a>
            </figure>
            <div class="taxonomy-tipo"><a href="/tipo/pelicula/">Película</a></div>
            <div class="taxonomy-version"><a href="/version/bd/">BD</a></div>
            <div class="az-ptl-wrapper">
                <a class="az-ptl-tag" href="/genero/drama/" data-full="Drama"><span>Drama</span></a>
                <a class="az-ptl-tag" href="/genero/shounen/" data-full="Shounen"><span>Shounen</span></a>
            </div>
            <h2 class="entradas-titulo wp-block-post-title"><a href="https://www.az-animex.com/look-back/">Look Back [1080p]</a></h2>
        </li>
    """.trimIndent()

    @Test
    fun `card parsing reads the current cover title and tags`() {
        val parsed = AzanimexParsing.card(Jsoup.parse(card).selectFirst("li")!!)

        assertEquals("https://www.az-animex.com/look-back/", parsed.url)
        assertEquals("Look Back", parsed.title)
        assertEquals("https://img.example/look-back.jpg", parsed.thumbnail)
        assertEquals("Drama, Shounen, Tipo: Película", parsed.genre)
    }

    private val details = """
        <html>
            <body>
                <div class="taxonomy-tipo etipo"><a href="/tipo/serie/">Serie</a></div>
                <div class="taxonomy-version eversion"><a href="/version/bd/">BD</a></div>
                <h1 class="post-tit wp-block-post-title">Mushoku Tensei II</h1>
                <div class="taxonomy-genero egenero"><a>Aventura</a><a>Drama</a></div>
                <div class="wp-block-post-excerpt__excerpt"><p>Un héroe reencarnado despierta en un mundo nuevo.</p></div>
                <main class="col1-main"><span class="col1-topspan">Episodios</span></main>
                <main class="col1-maintrans"><span class="col1-span">12 de 12</span></main>
                <main class="col1-main"><span class="col1-topspan">Fansub</span></main>
                <main class="col1-maintrans"><span class="col1-span"><a>Hakoniwa Subs</a></span></main>
            </body>
        </html>
    """.trimIndent()

    private val detailsInfo = """
        <div class="aij-field"><span class="aij-key">Fecha de emisión</span><span class="aij-val">09-07-2023</span></div>
        <div class="aij-field"><span class="aij-key">Estudio</span><span class="aij-val">Studio Bind</span></div>
        <div class="aij-field"><span class="aij-key">Duración</span><span class="aij-val">23 minutos</span></div>
        <div class="aij-field"><span class="aij-key">Resolución</span><span class="aij-val">1920x1080p</span></div>
        <div class="aij-field"><span class="aij-key">Formato</span><span class="aij-val">MKV</span></div>
    """.trimIndent()

    private fun details(html: String = details, info: String? = detailsInfo) = AzanimexParsing.details(Jsoup.parse(html), info)

    @Test
    fun `details parses the live layout and marks complete seasons as completed`() {
        val parsed = details()

        assertEquals("Mushoku Tensei II", parsed.title)
        assertEquals("Aventura, Drama", parsed.genre)
        assertEquals("Studio Bind", parsed.author)
        assertEquals(eu.kanade.tachiyomi.animesource.model.SAnime.COMPLETED, parsed.status)
        assertTrue(parsed.description.startsWith("Un héroe reencarnado"))
        assertTrue(parsed.description.contains("\n\nInformación:\n"))
        assertTrue(parsed.description.contains("• Año: 2023"))
        assertTrue(parsed.description.contains("• Episodios: 12 de 12"))
        assertTrue(parsed.description.contains("• Duración: 23 minutos"))
        assertTrue(parsed.description.contains("• Fansub: Hakoniwa Subs"))
        assertTrue(parsed.description.contains("• Versión: BD"))
        assertTrue(parsed.description.contains("• Resolución: 1920x1080p"))
        assertTrue(parsed.description.contains("• Formato: MKV"))
    }

    @Test
    fun `details keeps an unfinished episode count as ongoing`() {
        val parsed = details(details.replace("12 de 12", "7 de 12"), detailsInfo)

        assertEquals(eu.kanade.tachiyomi.animesource.model.SAnime.ONGOING, parsed.status)
    }

    @Test
    fun `details without an episode count stays ongoing`() {
        val withoutEpisodes = details
            .replace("""<main class="col1-main"><span class="col1-topspan">Episodios</span></main>""", "")
            .replace("""<main class="col1-maintrans"><span class="col1-span">12 de 12</span></main>""", "")

        assertEquals(eu.kanade.tachiyomi.animesource.model.SAnime.ONGOING, details(withoutEpisodes, detailsInfo).status)
    }

    @Test
    fun `details omits the extra information section when nothing extra is available`() {
        val bare = """
            <html><body>
                <h1 class="post-tit">Bare title</h1>
                <div class="wp-block-post-excerpt__excerpt"><p>Only the synopsis.</p></div>
            </body></html>
        """.trimIndent()

        assertEquals("Only the synopsis.", details(bare, null).description)
    }

    @Test
    fun `info request url reads the instance key and rest endpoint from the page`() {
        val document = Jsoup.parse("""<div data-atb-config="{&quot;instanceKey&quot;:&quot;66914_atb-123&quot;,&quot;restUrl&quot;:&quot;https:\/\/www.az-animex.com\/wp-json\/ajax-tabs\/v1\/tab-content&quot;,&quot;initialTab&quot;:0}"></div>""")

        assertEquals(
            "https://www.az-animex.com/wp-json/ajax-tabs/v1/tab-content?instance_key=66914_atb-123&tab_index=1",
            AzanimexParsing.infoRequestUrl(document),
        )
    }

    @Test
    fun `card without a usable image has no thumbnail`() {
        val withoutImg = AzanimexParsing.card(Jsoup.parse("<li><div class=\"taxonomy-tipo\"><a>Película</a></div></li>").selectFirst("li")!!)
        val blankAttrs = AzanimexParsing.card(Jsoup.parse("<li><figure class=\"wp-block-post-featured-image\"><img src=\"\" data-src=\"\"></figure></li>").selectFirst("li")!!)

        assertNull(withoutImg.thumbnail)
        assertNull(blankAttrs.thumbnail)
    }

    @Test
    fun `search url encodes the complete query and keeps it in the s parameter`() {
        val query = "Naruto & Friends #1 ñ"

        val url = AzanimexParsing.searchUrl("https://www.az-animex.com", 1, query).toHttpUrl()

        assertEquals("/", url.encodedPath)
        assertEquals(listOf(query), url.queryParameterValues("s"))
        assertFalse(url.toString().contains(query))
    }

    @Test
    fun `search url keeps page path while encoding the query`() {
        val query = "A & B"

        val url = AzanimexParsing.searchUrl("https://www.az-animex.com", 2, query).toHttpUrl()

        assertEquals(listOf("page", "2"), url.pathSegments)
        assertEquals(query, url.queryParameter("s"))
    }

    @Test
    fun `pagination has a next page after pages one and two`() {
        val first = Jsoup.parse("""<nav><span class="page-numbers current">1</span><a class="page-numbers" href="?query-22-page=2">2</a><a class="page-numbers" href="?query-22-page=153">153</a></nav>""")
        val second = Jsoup.parse("""<nav><a class="page-numbers" href="?query-22-page=1">1</a><span class="page-numbers current">2</span><a class="page-numbers" href="?query-22-page=3">3</a><span class="page-numbers dots">…</span><a class="page-numbers" href="?query-22-page=153">153</a></nav>""")

        assertTrue(AzanimexParsing.hasNextPage(first))
        assertTrue(AzanimexParsing.hasNextPage(second))
    }

    @Test
    fun `pagination has a next page on an intermediate page including escaped ampersands`() {
        val document = Jsoup.parse("""<nav><a class="page-numbers" href="https://www.az-animex.com/?s=a">1</a><span class="page-numbers current">2</span><a class="page-numbers" href="https://www.az-animex.com/page/3/?s=a&amp;query-22-page=2">3</a></nav>""")

        assertTrue(AzanimexParsing.hasNextPage(document))
    }

    @Test
    fun `pagination stops on the last page`() {
        val document = Jsoup.parse("""<nav><a class="page-numbers" href="https://www.az-animex.com/?s=a">1</a><span class="page-numbers dots">…</span><a class="page-numbers" href="https://www.az-animex.com/page/152/?s=a">152</a><span aria-current="page" class="page-numbers current">153</span></nav>""")

        assertFalse(AzanimexParsing.hasNextPage(document))
    }

    @Test
    fun `pagination ignores next arrow after the current page`() {
        val document = Jsoup.parse("""<nav><a class="page-numbers" href="https://www.az-animex.com/page/152/?s=a">152</a><span aria-current="page" class="page-numbers current">153</span><a class="page-numbers next" href="https://www.az-animex.com/page/154/?s=a">Next</a></nav>""")

        assertFalse(AzanimexParsing.hasNextPage(document))
    }

    @Test
    fun `deeplink urls resolve to the slug search`() {
        val baseUrl = "https://www.az-animex.com"

        assertEquals("look-back", AzanimexParsing.searchQueryFromUrl("https://www.az-animex.com/look-back/", baseUrl))
        assertEquals("look-back", AzanimexParsing.searchQueryFromUrl("https://www.az-animex.com/look-back", baseUrl))
        assertEquals("look-back", AzanimexParsing.searchQueryFromUrl("https://az-animex.com/look-back/", baseUrl))
        assertEquals("look-back", AzanimexParsing.searchQueryFromUrl("http://www.az-animex.com/look-back/", baseUrl))
        assertEquals("look-back", AzanimexParsing.searchQueryFromUrl("http://az-animex.com/look-back", baseUrl))
    }

    @Test
    fun `deeplink urls use the last segment of multi segment paths`() {
        assertEquals(
            "look-back",
            AzanimexParsing.searchQueryFromUrl("https://www.az-animex.com/category/look-back/", "https://www.az-animex.com"),
        )
    }

    @Test
    fun `foreign host and empty path urls are rejected`() {
        val baseUrl = "https://www.az-animex.com"

        assertThrows(Exception::class.java) {
            AzanimexParsing.searchQueryFromUrl("https://example.com/look-back/", baseUrl)
        }
        assertThrows(Exception::class.java) {
            AzanimexParsing.searchQueryFromUrl("https://www.az-animex.com/", baseUrl)
        }
    }

    @Test
    fun `plain queries and non web urls are not deeplinks`() {
        val baseUrl = "https://www.az-animex.com"

        assertNull(AzanimexParsing.searchQueryFromUrl("look back", baseUrl))
        assertNull(AzanimexParsing.searchQueryFromUrl("magnet:?xt=urn:btih:x", baseUrl))
        assertNull(AzanimexParsing.searchQueryFromUrl("ftp://www.az-animex.com/look-back/", baseUrl))
    }
}
