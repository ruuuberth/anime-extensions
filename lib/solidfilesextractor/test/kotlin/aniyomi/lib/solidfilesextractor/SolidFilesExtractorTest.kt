package aniyomi.lib.solidfilesextractor

import eu.kanade.tachiyomi.animesource.model.Video
import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Test

class SolidFilesExtractorTest {

    private fun page(script: String): String =
        """<html><body><script>$script</script></body></html>"""

    private fun extractor(html: String): SolidFilesExtractor {
        val client = OkHttpClient.Builder()
            .addInterceptor { chain ->
                Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .body(html.toResponseBody("text/html".toMediaType()))
                    .build()
            }
            .build()
        return SolidFilesExtractor(client)
    }

    @Test
    fun `blank download url is skipped`() = runBlocking {
        val videos = extractor(page("""{"downloadUrl":"","other":1}"""))
            .videosFromUrl("https://solidfiles.example/video")

        assertEquals(emptyList<Video>(), videos)
    }

    @Test
    fun `valid download url is extracted with the prefix`() = runBlocking {
        val videos = extractor(page("""{"downloadUrl":"https://cdn.example/video.mp4","other":1}"""))
            .videosFromUrl("https://solidfiles.example/video", "ES ")

        assertEquals(1, videos.size)
        assertEquals("https://cdn.example/video.mp4", videos.single().videoUrl)
        assertEquals("ES SolidFiles", videos.single().videoTitle)
    }
}
