package eu.kanade.tachiyomi.animeextension.all.animexin.extractors

import aniyomi.lib.playlistutils.PlaylistUtils
import eu.kanade.tachiyomi.animesource.model.Video
import eu.kanade.tachiyomi.network.GET
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json
import okhttp3.Headers
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient

class DtubeExtractor(private val client: OkHttpClient, private val headers: Headers) {

    private val json = Json { ignoreUnknownKeys = true }
    private val playlistUtils by lazy { PlaylistUtils(client, headers) }

    fun videosFromUrl(url: String, prefix: String = ""): List<Video> {
        val id = videoId(url) ?: return emptyList()
        val response = client.newCall(GET("$API_URL/videos/$id", headers)).execute()
        val payload = response.use { if (it.isSuccessful) it.body.string() else null } ?: return emptyList()
        val streamUrl = streamUrl(payload) ?: return emptyList()
        return playlistUtils.extractFromHls(
            streamUrl,
            referer = "$PLAY_URL/",
            videoNameGen = { quality -> "$prefix $quality" },
        )
    }

    internal fun videoId(url: String): String? = url.toHttpUrlOrNull()?.queryParameter("v")?.takeIf { it.isNotBlank() }

    internal fun streamUrl(payload: String): String? = runCatching {
        json.decodeFromString<DtubeVideo>(payload).videoUrl?.takeIf { it.isNotBlank() }
    }.getOrNull()

    @Serializable
    internal data class DtubeVideo(@SerialName("video_url") val videoUrl: String? = null)

    private companion object {
        private const val API_URL = "https://api.d.tube"
        private const val PLAY_URL = "https://play.d.tube"
    }
}
