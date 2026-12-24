package aniyomi.lib.playlistutils

import eu.kanade.tachiyomi.animesource.model.Track
import okhttp3.Headers
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Test

class PlaylistUtilsTest {

    private val masterUrl = "https://cdn.example/show/master.m3u8"

    private fun playlistUtils(
        body: String,
        requests: MutableList<Request> = mutableListOf(),
        headers: Headers = Headers.Builder().build(),
    ): PlaylistUtils = PlaylistUtils(
        OkHttpClient.Builder().addInterceptor { chain ->
            requests += chain.request()
            Response.Builder()
                .request(chain.request())
                .protocol(Protocol.HTTP_1_1)
                .code(200)
                .message("OK")
                .body(body.toResponseBody("application/vnd.apple.mpegurl".toMediaType()))
                .build()
        }.build(),
        headers,
    )

    @Test
    fun `sorts variants by descending bandwidth and resolves relative urls against the master`() {
        val requests = mutableListOf<Request>()
        val playlist = """
            #EXTM3U
            #EXT-X-STREAM-INF:BANDWIDTH=800000,RESOLUTION=640x360
            variants/360.m3u8
            #EXT-X-STREAM-INF:BANDWIDTH=2500000,RESOLUTION=1280x720
            /streams/720.m3u8
            #EXT-X-STREAM-INF:BANDWIDTH=1200000,RESOLUTION=854x480
            ../shared/480.m3u8
        """.trimIndent()

        val videos = playlistUtils(playlist, requests)
            .extractFromHls(masterUrl, videoNameGen = { "Prefix - $it" })

        assertEquals(listOf(masterUrl), requests.map { it.url.toString() })
        assertEquals(
            listOf(
                "https://cdn.example/streams/720.m3u8",
                "https://cdn.example/shared/480.m3u8",
                "https://cdn.example/show/variants/360.m3u8",
            ),
            videos.map { it.videoUrl },
        )
        assertEquals(
            listOf(
                "Prefix - 720p (1280x720) - 2.50 Mbps",
                "Prefix - 480p (854x480) - 1.20 Mbps",
                "Prefix - 360p (640x360) - 800 kbps",
            ),
            videos.map { it.videoTitle },
        )
    }

    @Test
    fun `falls back to a single video when the master has no variants`() {
        val playlist = """
            #EXTM3U
            #EXT-X-TARGETDURATION:10
            #EXTINF:10.0,
            segment.ts
            #EXT-X-ENDLIST
        """.trimIndent()
        val subtitles = listOf(Track("https://subs.example/subs.vtt", "English"))
        val audio = listOf(Track("https://audio.example/en.m3u8", "English"))

        val video = playlistUtils(playlist)
            .extractFromHls(
                masterUrl,
                videoNameGen = { "Prefix $it" },
                subtitleList = subtitles,
                audioList = audio,
            )
            .single()

        assertEquals(masterUrl, video.videoUrl)
        assertEquals("Prefix Video", video.videoTitle)
        assertEquals(listOf("English"), video.subtitleTracks.orEmpty().map { it.lang })
        assertEquals(listOf("https://subs.example/subs.vtt"), video.subtitleTracks.orEmpty().map { it.url })
        assertEquals(listOf("English"), video.audioTracks.orEmpty().map { it.lang })
        assertEquals(listOf("https://audio.example/en.m3u8"), video.audioTracks.orEmpty().map { it.url })
    }

    @Test
    fun `attaches audio and subtitle renditions and external tracks to each variant`() {
        val playlist = """
            #EXTM3U
            #EXT-X-MEDIA:TYPE=AUDIO,GROUP-ID="audio",NAME="English",DEFAULT=NO,AUTOSELECT=YES,LANGUAGE="eng",URI="audio/en.m3u8"
            #EXT-X-MEDIA:TYPE=AUDIO,GROUP-ID="audio",NAME="Spanish",DEFAULT=YES,AUTOSELECT=YES,LANGUAGE="spa",URI="audio/es.m3u8"
            #EXT-X-MEDIA:TYPE=SUBTITLES,GROUP-ID="subs",NAME="English",DEFAULT=YES,AUTOSELECT=YES,LANGUAGE="eng",URI="subs/en.m3u8"
            #EXT-X-MEDIA:TYPE=SUBTITLES,GROUP-ID="subs",NAME="French",DEFAULT=NO,AUTOSELECT=NO,LANGUAGE="fra",URI="subs/fr.m3u8"
            #EXT-X-STREAM-INF:BANDWIDTH=1200000,RESOLUTION=854x480,AUDIO="audio",SUBTITLES="subs"
            low/index.m3u8
            #EXT-X-STREAM-INF:BANDWIDTH=2800000,RESOLUTION=1280x720,AUDIO="audio",SUBTITLES="subs"
            high/index.m3u8
        """.trimIndent()
        val subtitles = listOf(Track("https://subs.example/external.vtt", "External"))
        val audio = listOf(Track("https://audio.example/external.m3u8", "External"))

        val videos = playlistUtils(playlist)
            .extractFromHls(
                masterUrl,
                subtitleList = subtitles,
                audioList = audio,
            )

        assertEquals(
            listOf(
                "https://cdn.example/show/high/index.m3u8",
                "https://cdn.example/show/low/index.m3u8",
            ),
            videos.map { it.videoUrl },
        )
        videos.forEach { video ->
            assertEquals(listOf("External", "Spanish", "English"), video.audioTracks.orEmpty().map { it.lang })
            assertEquals(
                listOf(
                    "https://audio.example/external.m3u8",
                    "https://cdn.example/show/audio/es.m3u8",
                    "https://cdn.example/show/audio/en.m3u8",
                ),
                video.audioTracks.orEmpty().map { it.url },
            )
            assertEquals(listOf("External", "English", "French"), video.subtitleTracks.orEmpty().map { it.lang })
            assertEquals(
                listOf(
                    "https://subs.example/external.vtt",
                    "https://cdn.example/show/subs/en.m3u8",
                    "https://cdn.example/show/subs/fr.m3u8",
                ),
                video.subtitleTracks.orEmpty().map { it.url },
            )
        }
    }

    @Test
    fun `sends generated referer headers with the master and video requests`() {
        val requests = mutableListOf<Request>()
        val playlist = """
            #EXTM3U
            #EXT-X-STREAM-INF:BANDWIDTH=1200000,RESOLUTION=854x480
            low.m3u8
        """.trimIndent()
        val headers = Headers.Builder().add("X-Base", "kept").build()

        val video = playlistUtils(playlist, requests, headers)
            .extractFromHls(masterUrl, referer = "https://ref.example/watch?v=1")
            .single()

        val request = requests.single()
        assertEquals("GET", request.method)
        assertEquals(masterUrl, request.url.toString())
        assertEquals("kept", request.header("X-Base"))
        assertEquals("*/*", request.header("Accept"))
        assertEquals("https://ref.example", request.header("Origin"))
        assertEquals("https://ref.example/watch?v=1", request.header("Referer"))
        assertEquals("kept", video.headers?.get("X-Base"))
        assertEquals("*/*", video.headers?.get("Accept"))
        assertEquals("https://ref.example", video.headers?.get("Origin"))
        assertEquals("https://ref.example/watch?v=1", video.headers?.get("Referer"))
    }
}
