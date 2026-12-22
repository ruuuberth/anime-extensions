package keiyoushi.utils

import eu.kanade.tachiyomi.animesource.model.Video
import org.junit.Assert.assertEquals
import org.junit.Test

class VideoSortTest {

    private fun video(title: String): Video = Video(videoUrl = "https://example.com/video", videoTitle = title)

    private fun sortedTitles(
        titles: List<String>,
        server: String,
        quality: String,
        language: String? = null,
    ): List<String> = titles
        .map(::video)
        .sortedWith(preferredVideoComparator(server, quality, language))
        .map(Video::videoTitle)

    @Test
    fun `orders by language then server then quality then resolution`() {
        val titles = listOf(
            "Other 480p",
            "Other 1080p",
            "720p show",
            "Voe 480p",
            "SUB 480p",
            "SUB Voe 720p",
        )

        val result = sortedTitles(titles, server = "Voe", quality = "720p", language = "SUB")

        assertEquals(
            listOf(
                "SUB Voe 720p",
                "SUB 480p",
                "Voe 480p",
                "720p show",
                "Other 1080p",
                "Other 480p",
            ),
            result,
        )
    }

    @Test
    fun `null language keeps server then quality then resolution order`() {
        val titles = listOf(
            "Other 480p",
            "Other 1080p",
            "720p show",
            "Voe 480p",
        )

        val result = sortedTitles(titles, server = "Voe", quality = "720p")

        assertEquals(
            listOf(
                "Voe 480p",
                "720p show",
                "Other 1080p",
                "Other 480p",
            ),
            result,
        )
    }

    @Test
    fun `language server and quality comparisons ignore case`() {
        val titles = listOf(
            "other 480p",
            "SUB VOE 1080P",
            "Sub voe 720p",
        )

        val result = sortedTitles(titles, server = "voe", quality = "720p", language = "sub")

        assertEquals(
            listOf(
                "Sub voe 720p",
                "SUB VOE 1080P",
                "other 480p",
            ),
            result,
        )
    }

    @Test
    fun `resolution sorts descending and missing resolution goes last`() {
        val titles = listOf(
            "a 480p",
            "b 1080P",
            "c 720p",
            "d",
        )

        val result = sortedTitles(titles, server = "Voe", quality = "2160p")

        assertEquals(
            listOf(
                "b 1080P",
                "c 720p",
                "a 480p",
                "d",
            ),
            result,
        )
    }

    @Test
    fun `equal keys compare as zero and keep input order`() {
        val comparator = preferredVideoComparator("Voe", "720p", "SUB")
        val first = video("first show 1080p")
        val second = video("second show 1080p")

        assertEquals(0, comparator.compare(first, second))
        assertEquals(
            listOf("first show 1080p", "second show 1080p"),
            listOf(first, second).sortedWith(comparator).map(Video::videoTitle),
        )
    }
}
