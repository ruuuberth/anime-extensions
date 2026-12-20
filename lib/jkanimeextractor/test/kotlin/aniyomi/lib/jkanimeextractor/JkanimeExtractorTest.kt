package aniyomi.lib.jkanimeextractor

import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.concurrent.atomic.AtomicInteger

class JkanimeExtractorTest {

    private val videoUrl = "https://cdn.example/amazon.mp4"

    private fun extractor(
        html: String,
        calls: AtomicInteger? = null,
    ): JkanimeExtractor {
        val client = OkHttpClient.Builder()
            .addInterceptor { chain ->
                calls?.incrementAndGet()
                val isVideoRequest = chain.request().url.toString() == videoUrl
                val body = if (isVideoRequest) "" else html
                Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .body(body.toResponseBody("text/html".toMediaType()))
                    .build()
            }
            .build()
        return JkanimeExtractor(client)
    }

    @Test
    fun `missing sources script returns an empty url`() = runBlocking {
        val calls = AtomicInteger()
        val result = extractor("<html><body><script>const player = {}</script></body></html>", calls = calls)
            .amazonExtractor("https://amazon.com/dp/test")

        assertEquals("", result)
        assertEquals(1, calls.get())
    }

    @Test
    fun `sources script returns the available video url`() = runBlocking {
        val html = """<html><body><script>sources: [{"file":"$videoUrl","label":"HD"}]</script></body></html>"""
        val result = extractor(html).amazonExtractor("https://amazon.com/dp/test")

        assertEquals(videoUrl, result)
    }
}
