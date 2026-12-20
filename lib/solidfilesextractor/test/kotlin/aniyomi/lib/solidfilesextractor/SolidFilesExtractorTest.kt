package aniyomi.lib.solidfilesextractor

import eu.kanade.tachiyomi.animesource.model.Video
import okhttp3.OkHttpClient
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import org.junit.Assert.assertEquals
import org.junit.Test

class SolidFilesExtractorTest {

    private val extractor = SolidFilesExtractor(OkHttpClient())

    private fun page(script: String): Document =
        Jsoup.parse("""<html><body><script>$script</script></body></html>""")

    @Test
    fun `blank download url is skipped`() {
        val videos = extractor.videosFromDocument(page("""{"downloadUrl":"","other":1}"""), "")

        assertEquals(emptyList<Video>(), videos)
    }

    @Test
    fun `valid download url is extracted with the prefix`() {
        val videos = extractor.videosFromDocument(page("""{"downloadUrl":"https://cdn.example/video.mp4","other":1}"""), "ES ")

        assertEquals(1, videos.size)
        assertEquals("https://cdn.example/video.mp4", videos.single().videoUrl)
        assertEquals("ES SolidFiles", videos.single().videoTitle)
    }

    @Test
    fun `missing download url is skipped`() {
        val videos = extractor.videosFromDocument(page("""{"other":1}"""), "")

        assertEquals(emptyList<Video>(), videos)
    }

    @Test
    fun `multiple scripts extract only the matching download url`() {
        val html = """<html><body><script>no data</script><script>{"downloadUrl":"https://cdn.example/video.mp4","other":1}</script></body></html>"""
        val videos = extractor.videosFromDocument(Jsoup.parse(html), "")

        assertEquals(1, videos.size)
        assertEquals("https://cdn.example/video.mp4", videos.single().videoUrl)
    }
}
