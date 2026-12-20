package aniyomi.lib.mediafireextractor

import eu.kanade.tachiyomi.animesource.model.Video
import eu.kanade.tachiyomi.network.GET
import eu.kanade.tachiyomi.network.awaitSuccess
import keiyoushi.utils.useAsJsoup
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient

class MediaFireExtractor(private val client: OkHttpClient) {
    suspend fun getVideoFromUrl(url: String, prefix: String = ""): Video? {
        val document = client.newCall(GET(url)).awaitSuccess().useAsJsoup()
        val downloadUrl = document.selectFirst("a#downloadButton")?.attr("href")
            ?.let { resolveDownloadUrl(url, it) }
        if (!downloadUrl.isNullOrBlank()) {
            val quality = if (prefix.isBlank()) "MediaFire" else "$prefix-MediaFire"
            return Video(videoUrl = downloadUrl, videoTitle = quality)
        }
        return null
    }

    internal fun resolveDownloadUrl(pageUrl: String, href: String): String {
        if (href.isBlank()) return href
        return pageUrl.toHttpUrlOrNull()?.resolve(href)?.toString() ?: href
    }
}
