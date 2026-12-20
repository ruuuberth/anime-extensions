package eu.kanade.tachiyomi.animeextension.all.anizone

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LivewireDtoTest {

    @Test
    fun `an empty components list yields no html instead of throwing`() {
        assertNull(LivewireDto(emptyList()).firstHtml())
    }

    @Test
    fun `the first component provides its cleaned snapshot and html`() {
        val dto = LivewireDto(
            listOf(
                LivewireDto.ComponentDto(
                    snapshot = """{\"memo\":{\"id\":7}}""",
                    effects = LivewireDto.ComponentDto.EffectsDto(
                        html = """<p>a\"b\"\nc</p>""",
                    ),
                ),
                LivewireDto.ComponentDto(
                    snapshot = """{\"memo\":{\"id\":8}}""",
                    effects = LivewireDto.ComponentDto.EffectsDto(
                        html = """<p>ignored</p>""",
                    ),
                ),
            ),
        )

        val html = requireNotNull(dto.firstHtml())

        assertEquals("""{"memo":{"id":7}}""", html.snapshot)
        assertEquals("""<p>a"b"c</p>""", html.html)
    }
}
