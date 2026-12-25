package eu.kanade.tachiyomi.animeextension.es.ennovelas

import okhttp3.Headers
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import kotlin.time.Duration.Companion.seconds

internal object EnNovelasSeasonRequests {
    fun client(baseClient: OkHttpClient): OkHttpClient = baseClient.newBuilder()
        .connectTimeout(30.seconds)
        .writeTimeout(35.seconds)
        .readTimeout(35.seconds)
        .build()

    fun request(
        baseUrl: String,
        seasonId: String,
        responseUrl: String,
        baseHeaders: Headers,
    ): Request = Request.Builder()
        .url("$baseUrl/wp-content/themes/vo2022/temp/ajax/seasons.php?seriesID=$seasonId")
        .headers(seasonHeaders(baseHeaders, responseUrl))
        .build()

    private fun authority(responseUrl: String): String {
        val parsed = responseUrl.toHttpUrlOrNull()
        if (parsed != null) {
            val defaultPort = when (parsed.scheme) {
                "http" -> 80
                "https" -> 443
                else -> null
            }
            return if (parsed.port == defaultPort) parsed.host else "${parsed.host}:${parsed.port}"
        }
        return responseUrl.substringAfter("://", responseUrl).substringBefore('/')
    }

    private fun seasonHeaders(
        baseHeaders: Headers,
        responseUrl: String,
    ): Headers = baseHeaders.newBuilder()
        .add("authority", authority(responseUrl))
        .add("referer", responseUrl)
        .add("accept", "*/*")
        .add("accept-language", "es-MX,es;q=0.9,en;q=0.8")
        .add("sec-ch-ua", "\"Google Chrome\";v=\"119\", \"Chromium\";v=\"119\", \"Not?A_Brand\";v=\"24\"")
        .add("sec-ch-ua-mobile", "?0")
        .add("sec-ch-ua-platform", "\"Windows\"")
        .add("sec-fetch-dest", "empty")
        .add("sec-fetch-mode", "cors")
        .add("sec-fetch-site", "same-origin")
        .add("x-requested-with", "XMLHttpRequest")
        .build()
}
