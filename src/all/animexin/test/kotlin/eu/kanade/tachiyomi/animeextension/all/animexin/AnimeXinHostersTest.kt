package eu.kanade.tachiyomi.animeextension.all.animexin

import eu.kanade.tachiyomi.animesource.model.Video
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AnimeXinHostersTest {

    private val called = mutableListOf<String>()

    private val allEnabled = setOf("ok.ru", "dailymotion", "dood", "gdriveplayer", "youtube", "vidstreaming", "rumble", "mega", "dtube")

    private fun extractor(tag: String) = HosterVideos { url, _ ->
        called += tag
        listOf(Video(videoUrl = url, videoTitle = tag))
    }

    private fun hosters() = AnimeXinHosters(
        okru = extractor("ok.ru"),
        dailymotion = extractor("dailymotion"),
        dood = extractor("dood"),
        gdriveplayer = extractor("gdriveplayer"),
        youTube = extractor("youtube"),
        vidstreaming = extractor("vidstreaming"),
        rumble = extractor("rumble"),
        mega = extractor("mega"),
        dtube = extractor("dtube"),
    )

    @Test
    fun `ok ru videos are extracted when the hoster is enabled`() = runBlocking {
        val url = "https://ok.ru/videoembed/16857702992436"

        val videos = hosters().videos(url, "Hardsub English Ok.ru AX", allEnabled)

        assertEquals(listOf("ok.ru"), called)
        assertEquals(url, videos.single().videoUrl)
    }

    @Test
    fun `dailymotion videos are extracted when the hoster is enabled`() = runBlocking {
        val url = "https://geo.dailymotion.com/player/xhojl.html?video=kqYPfTQKMq6s1bNMVoq"

        val videos = hosters().videos(url, "Hardsub English Dailymotion AX", allEnabled)

        assertEquals(listOf("dailymotion"), called)
        assertEquals(url, videos.single().videoUrl)
    }

    @Test
    fun `dood videos are extracted when the hoster is enabled`() = runBlocking {
        val url = "https://dood.so/e/pbk6uaa4gtpt"

        val videos = hosters().videos(url, "All Sub Player Dood AX", allEnabled)

        assertEquals(listOf("dood"), called)
        assertEquals(url, videos.single().videoUrl)
    }

    @Test
    fun `gdriveplayer videos are extracted when the hoster is enabled`() = runBlocking {
        val url = "https://gdriveplayer.top/embed.html?file=abc"

        val videos = hosters().videos(url, "Gdriveplayer AX", allEnabled)

        assertEquals(listOf("gdriveplayer"), called)
        assertEquals(url, videos.single().videoUrl)
    }

    @Test
    fun `youtube videos are extracted when the hoster is enabled`() = runBlocking {
        val url = "https://www.youtube.com/watch?v=kqYPfTQKMq6"

        val videos = hosters().videos(url, "YouTube AX", allEnabled)

        assertEquals(listOf("youtube"), called)
        assertEquals(url, videos.single().videoUrl)
    }

    @Test
    fun `vidstreaming videos are extracted when the hoster is enabled`() = runBlocking {
        val url = "https://vidstreaming.example/watch/movie"

        val videos = hosters().videos(url, "Vidstreaming AX", allEnabled)

        assertEquals(listOf("vidstreaming"), called)
        assertEquals(url, videos.single().videoUrl)
    }

    @Test
    fun `disabling ok ru removes its videos`() = runBlocking {
        val url = "https://ok.ru/videoembed/16857702992436"

        val videos = hosters().videos(url, "Hardsub English Ok.ru AX", allEnabled - "ok.ru")

        assertTrue(videos.isEmpty())
        assertTrue(called.isEmpty())
    }

    @Test
    fun `disabling dailymotion removes its videos`() = runBlocking {
        val url = "https://geo.dailymotion.com/player/xhojl.html?video=kqYPfTQKMq6s1bNMVoq"

        val videos = hosters().videos(url, "Hardsub English Dailymotion AX", allEnabled - "dailymotion")

        assertTrue(videos.isEmpty())
        assertTrue(called.isEmpty())
    }

    @Test
    fun `disabling dood removes its videos`() = runBlocking {
        val url = "https://dood.so/e/pbk6uaa4gtpt"

        val videos = hosters().videos(url, "All Sub Player Dood AX", allEnabled - "dood")

        assertTrue(videos.isEmpty())
        assertTrue(called.isEmpty())
    }

    @Test
    fun `disabling gdriveplayer removes its videos`() = runBlocking {
        val url = "https://gdriveplayer.top/embed.html?file=abc"

        val videos = hosters().videos(url, "Gdriveplayer AX", allEnabled - "gdriveplayer")

        assertTrue(videos.isEmpty())
        assertTrue(called.isEmpty())
    }

    @Test
    fun `disabling youtube removes its videos`() = runBlocking {
        val url = "https://www.youtube.com/watch?v=kqYPfTQKMq6"

        val videos = hosters().videos(url, "YouTube AX", allEnabled - "youtube")

        assertTrue(videos.isEmpty())
        assertTrue(called.isEmpty())
    }

    @Test
    fun `disabling vidstreaming removes its videos`() = runBlocking {
        val url = "https://vidstreaming.example/watch/movie"

        val videos = hosters().videos(url, "Vidstreaming AX", allEnabled - "vidstreaming")

        assertTrue(videos.isEmpty())
        assertTrue(called.isEmpty())
    }

    @Test
    fun `disabling one hoster does not affect the other hosters`() = runBlocking {
        val url = "https://ok.ru/videoembed/16857702992436"

        val videos = hosters().videos(url, "Hardsub English Ok.ru AX", allEnabled - "dood")

        assertEquals(listOf("ok.ru"), called)
        assertEquals(url, videos.single().videoUrl)
    }

    @Test
    fun `a url without a known hoster extracts nothing`() = runBlocking {
        val videos = hosters().videos("https://odysee.com/\$/embed/@Dontreto:9/x", "Hardsub English Odysee AX", allEnabled)

        assertTrue(videos.isEmpty())
        assertTrue(called.isEmpty())
    }

    @Test
    fun `rumble videos are extracted when the hoster is enabled`() = runBlocking {
        val url = "https://rumble.com/embed/v7hvkyg/?pub=4qfz5q"

        val videos = hosters().videos(url, "Hardsub English Rumble AX", allEnabled)

        assertEquals(listOf("rumble"), called)
        assertEquals(url, videos.single().videoUrl)
    }

    @Test
    fun `mega videos are extracted when the hoster is enabled`() = runBlocking {
        val url = "https://mega.nz/embed/6lwRGL6D#yu2yfFzjW19qEnL190j1DopFrg5Jy7y36VUPenUTnts"

        val videos = hosters().videos(url, "Hardsub English Mega AX", allEnabled)

        assertEquals(listOf("mega"), called)
        assertEquals(url, videos.single().videoUrl)
    }

    @Test
    fun `my3cloud dood mirrors are extracted when the dood hoster is enabled`() = runBlocking {
        val url = "https://my3cloud.com/e/pbk6uaa4gtpt"

        val videos = hosters().videos(url, "All Sub Player Dood AX", allEnabled)

        assertEquals(listOf("dood"), called)
        assertEquals(url, videos.single().videoUrl)
    }

    @Test
    fun `disabling rumble removes its videos`() = runBlocking {
        val url = "https://rumble.com/embed/v7hvkyg/?pub=4qfz5q"

        val videos = hosters().videos(url, "Hardsub English Rumble AX", allEnabled - "rumble")

        assertTrue(videos.isEmpty())
        assertTrue(called.isEmpty())
    }

    @Test
    fun `disabling mega removes its videos`() = runBlocking {
        val url = "https://mega.nz/embed/6lwRGL6D#yu2yfFzjW19qEnL190j1DopFrg5Jy7y36VUPenUTnts"

        val videos = hosters().videos(url, "Hardsub English Mega AX", allEnabled - "mega")

        assertTrue(videos.isEmpty())
        assertTrue(called.isEmpty())
    }

    @Test
    fun `disabling dood removes my3cloud mirrors too`() = runBlocking {
        val url = "https://my3cloud.com/e/pbk6uaa4gtpt"

        val videos = hosters().videos(url, "All Sub Player Dood AX", allEnabled - "dood")

        assertTrue(videos.isEmpty())
        assertTrue(called.isEmpty())
    }

    @Test
    fun `dtube videos are extracted when the hoster is enabled`() = runBlocking {
        val url = "https://play.d.tube?v=WioZ3pCpfHj5doz46L8kDt"

        val videos = hosters().videos(url, "Dtube Indo AX", allEnabled)

        assertEquals(listOf("dtube"), called)
        assertEquals(url, videos.single().videoUrl)
    }

    @Test
    fun `disabling dtube removes its videos`() = runBlocking {
        val url = "https://play.d.tube?v=WioZ3pCpfHj5doz46L8kDt"

        val videos = hosters().videos(url, "Dtube Indo AX", allEnabled - "dtube")

        assertTrue(videos.isEmpty())
        assertTrue(called.isEmpty())
    }

    @Test
    fun `odysee embeds extract nothing because the hoster is unsupported`() = runBlocking {
        val url = "https://odysee.com/\$/embed/@Dontreto:9/AX-against-the-gods-ep-68-eng:c"

        val videos = hosters().videos(url, "Hardsub English Odysee AX", allEnabled)

        assertTrue(videos.isEmpty())
        assertTrue(called.isEmpty())
    }

    @Test
    fun `a url that only mentions play d tube outside the host is not a dtube mirror`() = runBlocking {
        val url = "https://example.com/watch?ref=play.d.tube&v=WioZ3pCpfHj5doz46L8kDt"

        val videos = hosters().videos(url, "Dtube Indo AX", allEnabled)

        assertTrue(videos.isEmpty())
        assertTrue(called.isEmpty())
    }

    @Test
    fun `a text that is not a url does not reach the dtube extractor`() = runBlocking {
        val videos = hosters().videos("play.d.tube?v=WioZ3pCpfHj5doz46L8kDt", "Dtube Indo AX", allEnabled)

        assertTrue(videos.isEmpty())
        assertTrue(called.isEmpty())
    }

    @Test
    fun `the dtube preference value enables the dtube hoster`() = runBlocking {
        val dtubeValue = AnimeXin.HOSTER_ENTRY_VALUES[AnimeXin.HOSTER_NAMES.indexOf("Dtube")]
        val url = "https://play.d.tube?v=WioZ3pCpfHj5doz46L8kDt"

        val videos = hosters().videos(url, "Dtube Indo AX", setOf(dtubeValue))

        assertEquals(listOf("dtube"), called)
        assertEquals(url, videos.single().videoUrl)
    }
}
