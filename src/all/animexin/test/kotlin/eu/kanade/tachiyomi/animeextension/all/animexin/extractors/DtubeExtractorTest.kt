package eu.kanade.tachiyomi.animeextension.all.animexin.extractors

import okhttp3.Headers
import okhttp3.OkHttpClient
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
}
