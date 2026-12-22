package aniyomi.lib.serverresolver

import eu.kanade.tachiyomi.animesource.model.Video
import kotlinx.coroutines.runBlocking
import okhttp3.Headers
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.jsoup.Jsoup
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ServerVideoResolverTest {

    private val resolver = ServerVideoResolver(OkHttpClient(), Headers.Builder().build())
    private val videoUrl = "https://cdn.example/video.mp4"

    @Test
    fun `alias matching is case insensitive`() {
        assertEquals("voe", resolver.match("https://cdn.example/VOE/e/1"))
        assertEquals("streamwish", resolver.match("https://cdn.example/KSWPLAYER/embed/1"))
    }

    @Test
    fun `non-empty server name is matched instead of the url`() {
        assertEquals("filemoon", resolver.match("https://voe.example/e/abc", "Filemoon"))
        assertNull(resolver.match("https://voe.example/e/abc", "Unknown"))
    }

    @Test
    fun `blank server name falls back to the url`() {
        assertEquals("voe", resolver.match("https://voe.example/e/abc", ""))
        assertEquals("voe", resolver.match("https://voe.example/e/abc", null))
    }

    @Test
    fun `earlier table entry wins over a later matching entry`() {
        assertEquals("voe", resolver.match("https://voe.example/ok.ru/embed"))
        assertEquals("yourupload", resolver.match("https://yourupload.example/burst"))
    }

    @Test
    fun `unknown host resolves to null`() = runBlocking {
        assertNull(resolver.resolve("https://unknown.example/e/1"))
    }

    @Test
    fun `unknown server name overrides a matching url`() = runBlocking {
        assertNull(resolver.resolve("https://voe.example/e/abc", serverName = "Unknown"))
    }

    @Test
    fun `matched hoster with no playable media returns an empty list`() = runBlocking {
        assertEquals(emptyList<Video>(), resolver.resolve("https://filemoon.example/"))
    }

    @Test
    fun `amazon ids are url encoded in api requests`() = runBlocking {
        val requests = mutableListOf<Request>()
        val client = OkHttpClient.Builder()
            .addInterceptor { chain ->
                val request = chain.request()
                requests += request
                val body = when (requests.size) {
                    1 -> """<html><body><script>var shareId = "share&1";</script></body></html>"""
                    2 -> """{"id":"ep?2"}"""
                    else -> """{"FOLDER":"folder","tempLink":"$videoUrl"}"""
                }
                Response.Builder()
                    .request(request)
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .body(body.toResponseBody("text/html".toMediaType()))
                    .build()
            }
            .build()
        val resolver = ServerVideoResolver(client, Headers.Builder().build())

        val videos = resolver.resolve("https://amazon.example/share", serverName = "Amazon")

        assertEquals(1, videos?.size)
        assertEquals(videoUrl, videos?.single()?.videoUrl)
        assertEquals(" Amazon", videos?.single()?.videoTitle)
        assertEquals("share&1", requests[1].url.queryParameter("shareId"))
        assertEquals(listOf("drive", "v1", "shares", "share&1"), requests[1].url.pathSegments)
        assertEquals(listOf("drive", "v1", "nodes", "ep?2", "children"), requests[2].url.pathSegments)
    }

    @Test
    fun `convention aliases are unique`() {
        val aliases = ServerVideoResolver.conventions.flatMap { it.second }
        val normalized = aliases.map { it.lowercase() }

        assertEquals(normalized.size, normalized.distinct().size)
        assertEquals(1, aliases.count { it == "ds2play" })
        assertEquals(1, aliases.count { it == "bembed" })
    }

    @Test
    fun `amazon share id is parsed from the share script`() {
        val document = Jsoup.parse("""<html><body><script>var shareId = "share-123";</script></body></html>""")

        assertEquals("share-123", resolver.parseAmazonShareId(document))
    }

    @Test
    fun `amazon share id rejects missing empty or unterminated values`() {
        val missingScript = Jsoup.parse("""<html><body><script>var other = "x";</script></body></html>""")
        val emptyValue = Jsoup.parse("""<html><body><script>var shareId = "";</script></body></html>""")
        val missingMarker = Jsoup.parse("""<html><body><script>var shareId = abc;</script></body></html>""")
        val unterminatedValue = Jsoup.parse("""<html><body><script>var shareId = "share-123;</script></body></html>""")

        assertNull(resolver.parseAmazonShareId(missingScript))
        assertNull(resolver.parseAmazonShareId(emptyValue))
        assertNull(resolver.parseAmazonShareId(missingMarker))
        assertNull(resolver.parseAmazonShareId(unterminatedValue))
    }

    @Test
    fun `amazon episode id is parsed from the share json`() {
        assertEquals("ep-42", resolver.parseAmazonEpId("""{"id":"ep-42","kind":"FILE"}"""))
    }

    @Test
    fun `amazon episode id rejects missing empty or unterminated values`() {
        assertNull(resolver.parseAmazonEpId("""{"kind":"FOLDER"}"""))
        assertNull(resolver.parseAmazonEpId("""{"id":""}"""))
        assertNull(resolver.parseAmazonEpId("""{"id":"ep-42}"""))
    }

    @Test
    fun `amazon video url is parsed after the folder marker`() {
        val json = """{"FOLDER":"folder","tempLink":"$videoUrl"}"""

        assertEquals(videoUrl, resolver.parseAmazonVideoUrl(json))
    }

    @Test
    fun `amazon video url rejects missing markers empty and unterminated values`() {
        assertNull(resolver.parseAmazonVideoUrl("""{"tempLink":"$videoUrl"}"""))
        assertNull(resolver.parseAmazonVideoUrl("""{"FOLDER":"folder"}"""))
        assertNull(resolver.parseAmazonVideoUrl("""{"FOLDER":"folder","tempLink":""}"""))
        assertNull(resolver.parseAmazonVideoUrl("""{"FOLDER":"folder","tempLink":"$videoUrl}"""))
    }
}
