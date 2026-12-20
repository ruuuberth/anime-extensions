package aniyomi.lib.doodextractor

import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Test

class DoodExtractorTest {

    private val extractor = DoodExtractor(OkHttpClient())

    @Test
    fun `referer keeps the https scheme of the dood base url exactly once`() {
        val headers = extractor.doodHeaders("https://dood.example")

        assertEquals("https://dood.example/", headers["Referer"])
    }

    @Test
    fun `referer keeps the http scheme of the dood base url exactly once`() {
        val headers = extractor.doodHeaders("http://dood.example")

        assertEquals("http://dood.example/", headers["Referer"])
    }
}
