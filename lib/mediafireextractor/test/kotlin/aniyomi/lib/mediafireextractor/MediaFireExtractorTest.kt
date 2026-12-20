package aniyomi.lib.mediafireextractor

import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Test

class MediaFireExtractorTest {

    private val extractor = MediaFireExtractor(OkHttpClient())

    @Test
    fun `relative download url is resolved against the page url`() {
        val resolved = extractor.resolveDownloadUrl("https://www.mediafire.com/file/abc/video", "/download/abc")

        assertEquals("https://www.mediafire.com/download/abc", resolved)
    }

    @Test
    fun `absolute download url is kept`() {
        val resolved = extractor.resolveDownloadUrl(
            "https://www.mediafire.com/file/abc/video",
            "https://download.mediafire.com/abc/file.mp4",
        )

        assertEquals("https://download.mediafire.com/abc/file.mp4", resolved)
    }

    @Test
    fun `blank download url stays blank`() {
        val resolved = extractor.resolveDownloadUrl("https://www.mediafire.com/file/abc/video", "")

        assertEquals("", resolved)
    }
}
