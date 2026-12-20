package eu.kanade.tachiyomi.animeextension.all.animexin

import eu.kanade.tachiyomi.animesource.model.Video

internal fun interface HosterVideos {
    suspend fun videos(url: String, name: String): List<Video>
}

internal class AnimeXinHosters(
    private val okru: HosterVideos,
    private val dailymotion: HosterVideos,
    private val dood: HosterVideos,
    private val gdriveplayer: HosterVideos,
    private val youTube: HosterVideos,
    private val vidstreaming: HosterVideos,
) {
    suspend fun videos(url: String, name: String, enabledHosters: Set<String>): List<Video> =
        when {
            enabledHosters.contains("ok.ru") && url.contains("ok.ru") -> okru.videos(url, name)

            enabledHosters.contains("dailymotion") && url.contains("dailymotion") -> dailymotion.videos(url, name)

            enabledHosters.contains("dood") && url.contains("https://dood") -> dood.videos(url, name)

            enabledHosters.contains("gdriveplayer") && url.contains("gdriveplayer") -> gdriveplayer.videos(url, name)

            enabledHosters.contains("youtube") && url.contains("youtube.com") -> youTube.videos(url, name)

            enabledHosters.contains("vidstreaming") && url.contains("vidstreaming") -> vidstreaming.videos(url, name)

            else -> emptyList()
        }
}