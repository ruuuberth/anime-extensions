package eu.kanade.tachiyomi.animeextension.es.legionanime

import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.IOException

class LegionAnimeJikanTest {
    private val json = Json { ignoreUnknownKeys = true }

    private fun client(
        code: Int,
        body: String,
        requests: MutableList<Request> = mutableListOf(),
    ): OkHttpClient = OkHttpClient
        .Builder()
        .addInterceptor { chain ->
            requests += chain.request()
            Response
                .Builder()
                .request(chain.request())
                .protocol(Protocol.HTTP_1_1)
                .code(code)
                .message("Fixture")
                .body(body.toResponseBody("application/json".toMediaType()))
                .build()
        }.build()

    private fun <T> withClient(
        code: Int,
        body: String,
        requests: MutableList<Request> = mutableListOf(),
        block: (OkHttpClient) -> T,
    ): T = client(code, body, requests).use(block)

    @Test
    fun `jikan thumbnail requests the mal id url and reads the large image`() {
        val requests = mutableListOf<Request>()

        val thumbnail = withClient(
            200,
            """{"data":{"images":{"jpg":{"large_image_url":"https://cdn.example/frieren.jpg"}}}}""",
            requests,
        ) { fetchJikanThumbnail(it, json, "52991") }

        assertEquals("https://cdn.example/frieren.jpg", thumbnail)
        assertEquals(listOf("https://api.jikan.moe/v4/anime/52991"), requests.map { it.url.toString() })
    }

    @Test
    fun `jikan thumbnail encodes reserved characters in the mal id`() {
        val requests = mutableListOf<Request>()

        withClient(200, """{"data":{"images":{"jpg":{}}}}""", requests) {
            fetchJikanThumbnail(it, json, "12 3/4?x=y")
        }

        assertEquals(listOf("https://api.jikan.moe/v4/anime/12+3%2F4%3Fx%3Dy"), requests.map { it.url.toString() })
    }

    @Test
    fun `jikan thumbnail returns null for invalid json`() {
        withClient(200, "<html>not json</html>") {
            assertNull(fetchJikanThumbnail(it, json, "1"))
        }
    }

    @Test
    fun `jikan thumbnail returns null for an http error`() {
        withClient(500, """{"data":{"images":{"jpg":{"large_image_url":"https://cdn.example/error.jpg"}}}}""") {
            assertNull(fetchJikanThumbnail(it, json, "1"))
        }
    }

    @Test
    fun `jikan thumbnail returns null on network failure`() {
        OkHttpClient
            .Builder()
            .addInterceptor { throw IOException("offline") }
            .build()
            .use {
                assertNull(fetchJikanThumbnail(it, json, "1"))
            }
    }

    @Test
    fun `jikan thumbnail skips the request without mal id`() {
        val requests = mutableListOf<Request>()

        assertNull(
            withClient(200, "{}", requests) {
                fetchJikanThumbnail(it, json, null)
            },
        )
        assertEquals(emptyList<Request>(), requests)
    }
}
