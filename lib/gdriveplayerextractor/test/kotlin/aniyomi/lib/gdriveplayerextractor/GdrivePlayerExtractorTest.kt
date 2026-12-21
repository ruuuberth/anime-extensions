package aniyomi.lib.gdriveplayerextractor

import eu.kanade.tachiyomi.animesource.model.Video
import okhttp3.Headers
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GdrivePlayerExtractorTest {

    private val headers = Headers.Builder().build()
    private val pageUrl = "https://gdriveplayer.us/embed.php?hash=abc"
    private val packedPassword =
        """null,"118a97a114a32a112a97a115a115a32a61a32a34a115a101a99a114a101a116a34";"""

    private fun client(body: String, requests: MutableList<Request> = mutableListOf()) =
        OkHttpClient.Builder().addInterceptor { chain ->
            requests += chain.request()
            Response.Builder()
                .request(chain.request())
                .protocol(Protocol.HTTP_1_1)
                .code(200)
                .message("Fixture")
                .body(body.toResponseBody("text/html".toMediaType()))
                .build()
        }.build()

    private fun packed(data: String): String = "x}('$data',62,1,''.split('|'),0,{}))"

    private fun extractor(
        body: String,
        decrypt: (String, String, String) -> String? = { _, _, _ ->
            throw AssertionError("decrypt must not be called")
        },
        requests: MutableList<Request> = mutableListOf(),
    ) = GdrivePlayerExtractor(client(body, requests), decrypt)

    private fun videos(body: String) = extractor(body).videosFromUrl(pageUrl, "Anime", headers)

    @Test
    fun `returns no videos when the page has no packed player`() {
        assertTrue(videos("<html><body>no player here</body></html>").isEmpty())
    }

    @Test
    fun `returns no videos when the data field is missing`() {
        assertTrue(videos(packed(packedPassword)).isEmpty())
    }

    @Test
    fun `returns no videos when the sojson field is missing`() {
        assertTrue(
            videos(packed("""data="{"ct":"cipher","s":"salt"}";var pass = "secret";""")).isEmpty(),
        )
    }

    @Test
    fun `returns no videos when the password field is missing`() {
        assertTrue(
            videos(packed("""data="{"ct":"cipher","s":"salt"}";null,"112a97a115a115";""")).isEmpty(),
        )
    }

    @Test
    fun `returns no videos when the data field is not json`() {
        assertTrue(
            videos(packed("""data="not-json";$packedPassword""")).isEmpty(),
        )
    }

    @Test
    fun `returns no videos when the encrypted payload has no salt`() {
        assertTrue(
            videos(packed("""data="{"ct":"cipher"}";$packedPassword""")).isEmpty(),
        )
    }

    @Test
    fun `returns no videos when the encrypted payload has no ciphertext`() {
        assertTrue(
            videos(packed("""data="{"s":"salt"}";$packedPassword""")).isEmpty(),
        )
    }

    @Test
    fun `returns no videos when the sojson cannot be decoded`() {
        assertTrue(
            videos(packed("""data="{"ct":"cipher","s":"salt"}";null,"999999999999999999999999999999";""")).isEmpty(),
        )
    }

    @Test
    fun `returns no videos when the encrypted payload fields are not strings`() {
        val payloads = listOf(
            """data="{"ct":"cipher","s":null}";""",
            """data="{"ct":"cipher","s":{}}";""",
            """data="{"ct":null,"s":"salt"}";""",
            """data="{"ct":{},"s":"salt"}";""",
        )

        payloads.forEach { payload ->
            assertTrue(videos(packed(payload + packedPassword)).isEmpty())
        }
    }

    @Test
    fun `returns no videos when the encrypted payload cannot be decrypted`() {
        val body = packed("""data="{"ct":"%%%","s":"salt"}";$packedPassword""")
        val extractor = GdrivePlayerExtractor(client(body))

        assertTrue(extractor.videosFromUrl(pageUrl, "Anime", headers).isEmpty())
    }

    @Test
    fun `extracts the videos from a valid player page`() {
        val requests = mutableListOf<Request>()
        val decrypted = packed("""file":"//cdn.example/video.mp4?token=x";res=720""")
        val extractor = extractor(
            packed("""data="{"ct":"cipher","s":"salt"}";$packedPassword"""),
            decrypt = { ciphertext, salt, password ->
                if (ciphertext == "cipher" && salt == "salt" && password == "secret") decrypted else null
            },
            requests = requests,
        )

        val videos: List<Video> = extractor.videosFromUrl(pageUrl, "Anime", headers)

        assertEquals("https://gdriveplayer.to/embed.php?hash=abc", requests.single().url.toString())
        assertEquals(1, videos.size)
        assertEquals("https://cdn.example/video.mp4?token=x&res=720", videos.single().videoUrl)
        assertEquals("GDRIVE 720p - Anime", videos.single().videoTitle)
    }
}
