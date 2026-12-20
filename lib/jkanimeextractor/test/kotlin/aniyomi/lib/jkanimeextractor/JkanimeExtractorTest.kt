package aniyomi.lib.jkanimeextractor

import okhttp3.OkHttpClient
import org.jsoup.Jsoup
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class JkanimeExtractorTest {

    private val extractor = JkanimeExtractor(OkHttpClient())
    private val videoUrl = "https://cdn.example/amazon.mp4"

    @Test
    fun `missing sources script returns null`() {
        val html = "<html><body><script>const player = {}</script></body></html>"

        assertNull(extractor.amazonVideoUrlFromDocument(Jsoup.parse(html)))
    }

    @Test
    fun `sources script returns the available video url`() {
        val html = """<html><body><script>sources: [{"file":"$videoUrl","label":"HD"}]</script></body></html>"""

        assertEquals(videoUrl, extractor.amazonVideoUrlFromDocument(Jsoup.parse(html)))
    }

    @Test
    fun `malformed sources script returns null`() {
        val html = "<html><body><script>sources: [{invalid json}]</script></body></html>"

        assertNull(extractor.amazonVideoUrlFromDocument(Jsoup.parse(html)))
    }

    @Test
    fun `truncated sources script returns null`() {
        val html = """<html><body><script>sources: [{"file":"https://cdn.example/amazon.mp4"</script></body></html>"""

        assertNull(extractor.amazonVideoUrlFromDocument(Jsoup.parse(html)))
    }

    @Test
    fun `empty file value returns null`() {
        val html = """<html><body><script>sources: [{"file":"","label":"HD"}]</script></body></html>"""

        assertNull(extractor.amazonVideoUrlFromDocument(Jsoup.parse(html)))
    }
}
