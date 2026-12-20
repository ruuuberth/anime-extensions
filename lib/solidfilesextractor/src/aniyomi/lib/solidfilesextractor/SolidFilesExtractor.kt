package aniyomi.lib.solidfilesextractor

import eu.kanade.tachiyomi.animesource.model.Video
import eu.kanade.tachiyomi.network.GET
import eu.kanade.tachiyomi.network.awaitSuccess
import keiyoushi.utils.useAsJsoup
import okhttp3.OkHttpClient

class SolidFilesExtractor(private val client: OkHttpClient) {
    suspend fun videosFromUrl(url: String, prefix: String = ""): List<Video> {
        val document = client.newCall(GET(url)).awaitSuccess().useAsJsoup()
        return document.select("script").mapNotNull { script ->
            val data = script.data()
            if (!data.contains("\"downloadUrl\":")) return@mapNotNull null
            val videoUrl = data.substringAfter("\"downloadUrl\":").substringBefore(",").replace("\"", "")
            if (videoUrl.isBlank()) return@mapNotNull null
            Video(videoUrl, prefix + "SolidFiles", videoUrl)
        }
    }
}
