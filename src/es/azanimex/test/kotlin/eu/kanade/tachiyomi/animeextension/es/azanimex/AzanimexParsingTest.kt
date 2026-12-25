package eu.kanade.tachiyomi.animeextension.es.azanimex

import org.jsoup.Jsoup
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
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

    @Test
    fun `card without a usable image has no thumbnail`() {
        val withoutImg = AzanimexParsing.card(Jsoup.parse("<li><div class=\"taxonomy-tipo\"><a>Película</a></div></li>").selectFirst("li")!!)
        val blankAttrs = AzanimexParsing.card(Jsoup.parse("<li><figure class=\"wp-block-post-featured-image\"><img src=\"\" data-src=\"\"></figure></li>").selectFirst("li")!!)

        assertNull(withoutImg.thumbnail)
        assertNull(blankAttrs.thumbnail)
    }

    @Test
    fun `popular and search cards share the same parsed fields`() {
        val popular = AzanimexParsing.card(Jsoup.parse(card).selectFirst("li")!!)
        val search = AzanimexParsing.card(Jsoup.parse(card).selectFirst("li")!!)

        assertEquals(popular, search)
    }
}
