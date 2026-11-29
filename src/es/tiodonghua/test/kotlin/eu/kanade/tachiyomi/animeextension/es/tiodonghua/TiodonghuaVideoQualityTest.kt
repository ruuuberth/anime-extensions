package eu.kanade.tachiyomi.animeextension.es.tiodonghua

import eu.kanade.tachiyomi.animesource.model.Video
import org.junit.Assert.assertEquals
import org.junit.Test

class TiodonghuaVideoQualityTest {

    @Test
    fun `preferred quality comes first and the rest are ordered by quality`() {
        val videos = listOf(video("360p"), video("1080p"), video("720p"))

        val sorted = VideoQuality.sort(videos, "720")

        assertEquals(listOf("720p", "1080p", "360p"), sorted.map { it.videoTitle })
    }

    @Test
    fun `an unavailable preferred quality falls back without dropping videos`() {
        val videos = listOf(video("360p"), video("Unknown quality"), video("720p"))

        val sorted = VideoQuality.sort(videos, "1080")

        assertEquals(listOf("720p", "360p", "Unknown quality"), sorted.map { it.videoTitle })
        assertEquals(videos.size, sorted.size)
    }

    private fun video(quality: String): Video = Video(
        videoUrl = "https://videos.example/$quality",
        videoTitle = quality,
    )
}
