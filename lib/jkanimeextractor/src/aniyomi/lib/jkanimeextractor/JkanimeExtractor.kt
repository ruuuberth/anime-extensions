package aniyomi.lib.jkanimeextractor

import eu.kanade.tachiyomi.animesource.model.Video
import eu.kanade.tachiyomi.network.GET
import eu.kanade.tachiyomi.network.POST
import eu.kanade.tachiyomi.network.awaitSuccess
import keiyoushi.utils.bodyString
import keiyoushi.utils.parseAs
import keiyoushi.utils.useAsJsoup
import kotlinx.serialization.Serializable
import okhttp3.Headers
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.OkHttpClient
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import org.jsoup.nodes.Document

class JkanimeExtractor(
    private val client: OkHttpClient,
    private val baseUrl: String = "https://jkanime.net",
) {
    suspend fun getNozomiFromUrl(url: String, prefix: String = ""): List<Video> {
        val dataKeyHeaders = Headers.Builder().add("Referer", url).build()
        val document = client.newCall(GET(url, dataKeyHeaders)).awaitSuccess().useAsJsoup()
        val dataKey = document.select("form input[value]").attr("value")

        val gsplayBody = "data=$dataKey".toRequestBody("application/x-www-form-urlencoded".toMediaTypeOrNull())
        val location = client.newCall(POST("$baseUrl/gsplay/redirect_post.php", dataKeyHeaders, gsplayBody))
            .awaitSuccess().use { it.request.url.toString() }
        val postKey = location.substringAfter("player.html#")

        val nozomiBody = "v=$postKey".toRequestBody("application/x-www-form-urlencoded".toMediaTypeOrNull())
        val nozomiUrl = client.newCall(POST("$baseUrl/gsplay/api.php", body = nozomiBody))
            .awaitSuccess().bodyString().parseAs<NozomiResponse>().file
            ?.takeIf { it.isNotBlank() }
            ?: return emptyList()

        return listOf(Video(videoUrl = nozomiUrl, videoTitle = "${prefix}Nozomi"))
    }

    fun parseVideoFromDpPlayer(response: Response, quality: String = ""): List<Video> {
        val script = response.useAsJsoup()
            .selectFirst("""script:containsData(new DPlayer\({)""")
            ?.data() ?: return emptyList()
        val streamUrl = script.substringAfter("url: '").substringBefore("'")
        if (streamUrl.isBlank()) return emptyList()
        return listOf(Video(videoUrl = streamUrl, videoTitle = quality))
    }

    suspend fun getDesuFromUrl(url: String, prefix: String = ""): List<Video> {
        val document = client.newCall(GET(url)).awaitSuccess().useAsJsoup()
        val script = document.selectFirst("""script:containsData(new DPlayer\({)""")?.data()
            ?: document.selectFirst("script:containsData(var parts = {)")?.data()
            ?: return emptyList()
        val streamUrl = script.substringAfter("url: '").substringBefore("'")
        if (streamUrl.isBlank()) return emptyList()
        return listOf(Video(videoUrl = streamUrl, videoTitle = "${prefix}Desu"))
    }

    suspend fun getDesukaFromUrl(url: String, prefix: String = ""): List<Video> {
        val response = client.newCall(GET(url)).awaitSuccess()
        val contentType = response.header("Content-Type") ?: ""
        if (contentType.startsWith("video/")) {
            val realUrl = response.request.url.toString()
            return listOf(Video(videoUrl = realUrl, videoTitle = "${prefix}Desuka"))
        }
        return parseVideoFromDpPlayer(response, "${prefix}Desuka")
    }

    suspend fun getMagiFromUrl(url: String, prefix: String = ""): List<Video> {
        val document = client.newCall(GET(url)).awaitSuccess().useAsJsoup()
        val videoUrl = document.selectFirst("""source[src*=".m3u8"]""")?.attr("src") ?: return emptyList()
        return listOf(Video(videoUrl = videoUrl, videoTitle = "${prefix}Magi"))
    }

    suspend fun getMediafireFromUrl(url: String, prefix: String = ""): List<Video> {
        val document = client.newCall(GET(url)).awaitSuccess().useAsJsoup()
        val downloadUrl = document.selectFirst("a#downloadButton")?.attr("href")
        if (!downloadUrl.isNullOrBlank()) {
            return listOf(Video(videoUrl = downloadUrl, videoTitle = "${prefix}MediaFire"))
        }
        return emptyList()
    }

    suspend fun amazonExtractor(url: String): String {
        val document = client.newCall(GET(url.replace(".com", ".tv"))).awaitSuccess().useAsJsoup()
        val videoUrl = amazonVideoUrlFromDocument(document) ?: return ""
        return try {
            if (client.newCall(GET(videoUrl)).awaitSuccess().use { it.code } == 200) videoUrl else ""
        } catch (_: Exception) {
            ""
        }
    }

    internal fun amazonVideoUrlFromDocument(document: Document): String? = document.selectFirst("script:containsData(sources: [)")?.data()
        ?.substringAfter("[{\"file\":\"", missingDelimiterValue = "")
        ?.substringBefore("\",", missingDelimiterValue = "")
        ?.replace("\\", "")
        ?.takeIf { it.isNotBlank() }
}

@Serializable
private data class NozomiResponse(
    val file: String? = null,
)
