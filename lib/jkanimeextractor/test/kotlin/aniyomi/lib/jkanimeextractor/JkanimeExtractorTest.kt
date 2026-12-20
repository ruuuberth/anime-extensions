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
}
