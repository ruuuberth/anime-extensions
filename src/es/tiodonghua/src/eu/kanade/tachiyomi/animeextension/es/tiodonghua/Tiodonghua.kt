package eu.kanade.tachiyomi.animeextension.es.tiodonghua

import aniyomi.lib.filemoonextractor.FilemoonExtractor
import aniyomi.lib.universalextractor.UniversalExtractor
import aniyomi.lib.vidhideextractor.VidHideExtractor
import aniyomi.lib.voeextractor.VoeExtractor
import eu.kanade.tachiyomi.animesource.model.AnimeFilterList
import eu.kanade.tachiyomi.animesource.model.AnimesPage
import eu.kanade.tachiyomi.animesource.model.Hoster
import eu.kanade.tachiyomi.animesource.model.SAnime
import eu.kanade.tachiyomi.animesource.model.SEpisode
import eu.kanade.tachiyomi.animesource.model.Video
import eu.kanade.tachiyomi.animesource.online.AnimeHttpSource
import eu.kanade.tachiyomi.network.GET
import keiyoushi.annotation.Source
import keiyoushi.utils.extractNextJs
import keiyoushi.utils.tryParse
import keiyoushi.utils.useAsJsoup
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Request
import okhttp3.Response
import org.jsoup.nodes.Document
import java.text.SimpleDateFormat
import java.util.Locale

/**
 * TioDonghua moved from anime.tiodonghua.com (no DNS) to tiodonghua.lat and replaced
 * AnimeStream with a Next.js site. The catalogue and details are server-rendered HTML;
 * all seasons and the episode sources are available in the RSC payload.
 */
@Source
abstract class Tiodonghua : AnimeHttpSource() {

    override val supportsLatest = true

    override fun popularAnimeRequest(page: Int): Request = GET("$baseUrl/explorar?sort=popular", headers)

    override fun popularAnimeParse(response: Response): AnimesPage = animeListParse(response)

    override fun latestUpdatesRequest(page: Int): Request = GET("$baseUrl/explorar?sort=latest", headers)

    override fun latestUpdatesParse(response: Response): AnimesPage = animeListParse(response)

    override fun searchAnimeRequest(page: Int, query: String, filters: AnimeFilterList): Request {
        val url = "$baseUrl/explorar".toHttpUrl().newBuilder()
            .addQueryParameter("q", query.trim())
            .build()
        return GET(url.toString(), headers)
    }

    override fun searchAnimeParse(response: Response): AnimesPage = animeListParse(response)

    private fun animeListParse(response: Response): AnimesPage {
        val document = response.useAsJsoup()
        val animes = document.select("a[href^=\"/donghua/\"]").mapNotNull { element ->
            val title = element.selectFirst("h3")?.text()?.trim() ?: return@mapNotNull null
            SAnime.create().apply {
                setUrlWithoutDomain(element.attr("abs:href"))
                this.title = title
                thumbnail_url = element.selectFirst("img")?.attr("abs:src")
            }
        }.distinctBy { it.url }
        // The complete catalogue is returned on one page; filters and search are server-side.
        return AnimesPage(animes, false)
    }

    override fun animeDetailsParse(response: Response): SAnime {
        val document = response.useAsJsoup()
        val titleElement = document.selectFirst("h1")
        return SAnime.create().apply {
            title = titleElement?.text()?.trim().orEmpty()
            description = document.selectFirst("p.leading-relaxed.max-w-3xl")?.text()
                ?: document.selectFirst("meta[property=og:description]")?.attr("content")
            genre = document.select("a[href^=\"/explorar?genre=\"]").joinToString { it.text() }
            thumbnail_url = document.select("meta[property=og:image]")
                .firstOrNull { "/posters/" in it.attr("content") }
                ?.attr("content")
                ?: document.selectFirst("meta[property=og:image]")?.attr("content")
            status = when {
                titleElement?.previousElementSibling()?.text()?.contains("En Emisión", true) == true -> SAnime.ONGOING
                titleElement?.previousElementSibling()?.text()?.contains("Finalizado", true) == true -> SAnime.COMPLETED
                else -> SAnime.UNKNOWN
            }
        }
    }

    override fun seasonListParse(response: Response): List<SAnime> = throw UnsupportedOperationException()

    override fun episodeListParse(response: Response): List<SEpisode> {
        val document = response.useAsJsoup()
        val seasons = document.extractNextJs<List<SeasonDto>>().orEmpty()
        if (seasons.isEmpty()) return staticEpisodes(document)

        return seasons.flatMap { season ->
            season.episodes.map { episode ->
                SEpisode.create().apply {
                    url = "/ver/${episode.id}"
                    name = if (seasons.size > 1) "T${season.seasonNumber} · Episodio ${numberText(episode.number)}" else "Episodio ${numberText(episode.number)}"
                    episode_number = episode.number
                    date_upload = DATE_FORMAT.tryParse(episode.publishedAt)
                }
            }
        }.sortedByDescending { it.episode_number }
    }

    private fun staticEpisodes(document: Document): List<SEpisode> = document.select("a[href^=\"/ver/\"]").mapNotNull { element ->
        val number = EPISODE_REGEX.find(element.text())?.groupValues?.get(1)?.toFloatOrNull() ?: return@mapNotNull null
        SEpisode.create().apply {
            setUrlWithoutDomain(element.attr("abs:href"))
            name = "Episodio ${numberText(number)}"
            episode_number = number
        }
    }.distinctBy { it.url }.sortedByDescending { it.episode_number }

    override fun hosterListParse(response: Response): List<Hoster> {
        val document = response.useAsJsoup()
        return document.extractNextJs<List<SourceDto>>().orEmpty().mapNotNull { source ->
            if (!source.embedUrl.startsWith("http")) return@mapNotNull null
            Hoster(
                hosterUrl = source.embedUrl,
                hosterName = source.server.name.ifBlank { source.name }.ifBlank { "Servidor" },
            )
        }.distinctBy { it.hosterUrl }
    }

    private val filemoonExtractor by lazy { FilemoonExtractor(client) }
    private val vidHideExtractor by lazy { VidHideExtractor(client, headers) }
    private val voeExtractor by lazy { VoeExtractor(client, headers) }
    private val universalExtractor by lazy { UniversalExtractor(client) }

    override suspend fun getVideoList(hoster: Hoster): List<Video> {
        val url = hoster.hosterUrl
        val name = hoster.hosterName
        val host = url.toHttpUrlOrNull()?.host?.lowercase(Locale.ROOT).orEmpty()
        return when {
            "byse" in host || "filemoon" in host -> filemoonExtractor.videosFromUrl(url, "$name ", headers)
            "morencius" in host || "vidhide" in host -> vidHideExtractor.videosFromUrl(url) { "$name - $it" }
            "voe." in host -> voeExtractor.videosFromUrl(url, "$name ")
            else -> universalExtractor.videosFromUrl(url, headers, prefix = "$name ")
        }
    }

    @Serializable
    private class SeasonDto(
        @SerialName("season_number") val seasonNumber: Int = 1,
        val episodes: List<EpisodeDto> = emptyList(),
    )

    @Serializable
    private class EpisodeDto(
        val id: Int = 0,
        @SerialName("episode_number") val number: Float = 0F,
        @SerialName("published_at") val publishedAt: String? = null,
    )

    @Serializable
    private class SourceDto(
        val name: String = "",
        val server: ServerDto = ServerDto(),
        @SerialName("embed_url") val embedUrl: String = "",
    )

    @Serializable
    private class ServerDto(val name: String = "")

    companion object {
        private val DATE_FORMAT = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ssXXX", Locale.ROOT)
        private val EPISODE_REGEX = Regex("""Capítulo\s+(\d+(?:\.\d+)?)""")

        private fun numberText(number: Float): String = if (number % 1 == 0F) number.toInt().toString() else number.toString()
    }
}
