package eu.kanade.tachiyomi.animeextension.es.ennovelas

import okhttp3.Headers
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.concurrent.TimeUnit

class EnNovelasSeasonRequestsTest {

    private val responseUrl = "https://l.ennovelas-tv.com:8443/wp-content/themes/vo2022/template-parts/content.php?page=7#fragement"

    @Test
    fun `season request is a GET for the requested season with headers derived from the response URL`() {
        val baseHeaders = Headers.Builder().add("x-base", "base").build()

        val request = EnNovelasSeasonRequests.request(
            baseUrl = "https://l.ennovelas-tv.com",
            seasonId = "42",
            responseUrl = responseUrl,
            baseHeaders = baseHeaders,
        )

        assertEquals("GET", request.method)
        assertEquals(
            "https://l.ennovelas-tv.com/wp-content/themes/vo2022/temp/ajax/seasons.php?seriesID=42",
            request.url.toString(),
        )
        assertEquals("base", request.header("x-base"))
        assertEquals("l.ennovelas-tv.com:8443", request.header("authority"))
        assertEquals(responseUrl, request.header("referer"))
        assertEquals("*/*", request.header("accept"))
        assertEquals("es-MX,es;q=0.9,en;q=0.8", request.header("accept-language"))
        assertEquals("\"Google Chrome\";v=\"119\", \"Chromium\";v=\"119\", \"Not?A_Brand\";v=\"24\"", request.header("sec-ch-ua"))
        assertEquals("?0", request.header("sec-ch-ua-mobile"))
        assertEquals("\"Windows\"", request.header("sec-ch-ua-platform"))
        assertEquals("empty", request.header("sec-fetch-dest"))
        assertEquals("cors", request.header("sec-fetch-mode"))
        assertEquals("same-origin", request.header("sec-fetch-site"))
        assertEquals("XMLHttpRequest", request.header("x-requested-with"))
    }

    @Test
    fun `season request omits the default https port from authority`() {
        val baseHeaders = Headers.Builder().build()

        val request = EnNovelasSeasonRequests.request(
            baseUrl = "https://l.ennovelas-tv.com",
            seasonId = "9",
            responseUrl = "https://example.com:443/wp-content/foo",
            baseHeaders = baseHeaders,
        )

        assertEquals("example.com", request.header("authority"))
    }

    @Test
    fun `season request falls back when the response url cannot be parsed`() {
        val baseHeaders = Headers.Builder().build()

        val request = EnNovelasSeasonRequests.request(
            baseUrl = "https://l.ennovelas-tv.com",
            seasonId = "9",
            responseUrl = "not a valid url/with/path",
            baseHeaders = baseHeaders,
        )

        assertEquals("not a valid url", request.header("authority"))
    }

    @Test
    fun `season request handles response url without slash delimiter`() {
        val baseHeaders = Headers.Builder().build()

        val request = EnNovelasSeasonRequests.request(
            baseUrl = "https://l.ennovelas-tv.com",
            seasonId = "9",
            responseUrl = "not a valid url",
            baseHeaders = baseHeaders,
        )

        assertEquals("not a valid url", request.header("authority"))
    }

    @Test
    fun `season request handles empty response url`() {
        val baseHeaders = Headers.Builder().build()

        val request = EnNovelasSeasonRequests.request(
            baseUrl = "https://l.ennovelas-tv.com",
            seasonId = "9",
            responseUrl = "",
            baseHeaders = baseHeaders,
        )

        assertEquals("", request.header("authority"))
    }

    @Test
    fun `season client uses the dedicated timeouts`() {
        val baseClient = OkHttpClient.Builder()
            .connectTimeout(1, TimeUnit.SECONDS)
            .readTimeout(1, TimeUnit.SECONDS)
            .writeTimeout(1, TimeUnit.SECONDS)
            .build()

        val client = EnNovelasSeasonRequests.client(baseClient)

        assertEquals(30_000, client.connectTimeoutMillis)
        assertEquals(35_000, client.readTimeoutMillis)
        assertEquals(35_000, client.writeTimeoutMillis)
    }
}
