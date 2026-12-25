package eu.kanade.tachiyomi.animeextension.es.ennovelas

import eu.kanade.tachiyomi.network.GET
import okhttp3.Headers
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
    ): Request = GET(
        "$baseUrl/wp-content/themes/vo2022/temp/ajax/seasons.php?seriesID=$seasonId",
        headers = seasonHeaders(baseHeaders, responseUrl),
    )

    private fun seasonHeaders(
        baseHeaders: Headers,
        responseUrl: String,
    ): Headers = baseHeaders.newBuilder()
        .add("authority", responseUrl.substringAfter("://", responseUrl).substringBefore("/"))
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
