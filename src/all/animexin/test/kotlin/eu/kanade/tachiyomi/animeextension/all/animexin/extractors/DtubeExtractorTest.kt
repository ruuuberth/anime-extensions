package eu.kanade.tachiyomi.animeextension.all.animexin.extractors

import eu.kanade.tachiyomi.animesource.model.Video
import okhttp3.Headers
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DtubeExtractorTest {

    private val extractor = DtubeExtractor(OkHttpClient(), Headers.Builder().build())

    @Test
    fun `reads the video id from the play d tube query`() {
        assertEquals(
            "WioZ3pCpfHj5doz46L8kDt",
            extractor.videoId("https://play.d.tube?v=WioZ3pCpfHj5doz46L8kDt"),
        )
    }

    @Test
    fun `returns no id when the query is missing`() {
        assertNull(extractor.videoId("https://play.d.tube/"))
        assertNull(extractor.videoId("https://play.d.tube?v="))
    }

    @Test
    fun `reads the master playlist from the api payload`() {
        val payload = """
            {
              "id": "f0af346a-2288-41ad-9cd7-b701ee04929f",
              "title": "AX against the gods ep 68 eng",
              "status": "ready",
              "duration": 1392,
              "thumbnail_url": "https://nas1.d.tube/thumbnails/f0af346a.jpg",
              "video_url": "https://nas1.d.tube/videos/f0af346a-2288-41ad-9cd7-b701ee04929f/master.m3u8"
            }
        """.trimIndent()

        assertEquals(
            "https://nas1.d.tube/videos/f0af346a-2288-41ad-9cd7-b701ee04929f/master.m3u8",
            extractor.streamUrl(payload),
        )
    }

    @Test
    fun `returns no stream when the video is not ready`() {
        assertNull(extractor.streamUrl("""{"id":"abc","status":"processing","video_url":null}"""))
        assertNull(extractor.streamUrl("""{"id":"abc","status":"processing"}"""))
    }

    @Test
    fun `returns no stream for a payload that is not a video`() {
        assertNull(extractor.streamUrl("""{"error":"Video not found"}"""))
        assertNull(extractor.streamUrl("not json"))
    }

    @Test
    fun `a url without a video id extracts nothing`() {
        assertTrue(extractor.videosFromUrl("https://play.d.tube/").isEmpty())
        assertTrue(extractor.videosFromUrl("https://play.d.tube?v=").isEmpty())
    }

    @Test
    fun `returns no stream for a truncated payload`() {
        assertNull(extractor.streamUrl("""{"status":"ready","video_url":"https://nas1.d.tube/videos/abc/mast"""))
    }

    private fun apiClient(code: Int, body: String, requests: MutableList<Request>): OkHttpClient =
        OkHttpClient.Builder().addInterceptor { chain ->
            requests += chain.request()
            Response.Builder()
                .request(chain.request())
                .protocol(Protocol.HTTP_1_1)
                .code(code)
                .message("Fixture")
                .body(body.toResponseBody("application/json".toMediaType()))
                .build()
        }.build()

    @Test
    fun `videos request the dtube api with the video id and pass the stream url to the hls extractor`() {
        val requests = mutableListOf<Request>()
        val calls = mutableListOf<Triple<String, String, String>>()
        val payload = """
            {
              "status": "ready",
              "video_url": "https://nas1.d.tube/videos/f0af346a-2288-41ad-9cd7-b701ee04929f/master.m3u8"
            }
        """.trimIndent()
        val extractor = DtubeExtractor(
            apiClient(200, payload, requests),
            Headers.Builder().build(),
            hlsVideos = { streamUrl, referer, prefix ->
                calls += Triple(streamUrl, referer, prefix)
                listOf(Video(videoUrl = streamUrl, videoTitle = "$prefix - $referer"))
            },
        )

        val videos = extractor.videosFromUrl("https://play.d.tube?v=WioZ3pCpfHj5doz46L8kDt", "Dtube Indo AX")

        assertEquals("https://api.d.tube/videos/WioZ3pCpfHj5doz46L8kDt", requests.single().url.toString())
        assertEquals(
            listOf(
                Triple(
                    "https://nas1.d.tube/videos/f0af346a-2288-41ad-9cd7-b701ee04929f/master.m3u8",
                    "https://play.d.tube/",
                    "Dtube Indo AX",
                ),
            ),
            calls,
        )
        assertEquals(
            "https://nas1.d.tube/videos/f0af346a-2288-41ad-9cd7-b701ee04929f/master.m3u8",
            videos.single().videoUrl,
        )
    }

    @Test
    fun `a failed api response extracts nothing`() {
        val requests = mutableListOf<Request>()
        val extractor = DtubeExtractor(
            apiClient(404, """{"error":"Video not found"}""", requests),
            Headers.Builder().build(),
            hlsVideos = { _, _, _ -> throw AssertionError("hls must not be requested") },
        )

        assertTrue(extractor.videosFromUrl("https://play.d.tube?v=unknown", "Dtube").isEmpty())
        assertEquals(1, requests.size)
    }

    @Test
    fun `an api response without a stream url extracts nothing`() {
        val extractor = DtubeExtractor(
            apiClient(200, """{"status":"processing"}""", mutableListOf()),
            Headers.Builder().build(),
            hlsVideos = { _, _, _ -> throw AssertionError("hls must not be requested") },
        )

        assertTrue(extractor.videosFromUrl("https://play.d.tube?v=WioZ3pCpfHj5doz46L8kDt", "Dtube").isEmpty())
    }
}
