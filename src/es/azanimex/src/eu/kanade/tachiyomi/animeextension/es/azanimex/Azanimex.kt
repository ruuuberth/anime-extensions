package eu.kanade.tachiyomi.animeextension.es.azanimex

import eu.kanade.tachiyomi.animesource.model.AnimeFilterList
import eu.kanade.tachiyomi.animesource.model.AnimesPage
import eu.kanade.tachiyomi.animesource.model.SAnime
import eu.kanade.tachiyomi.animesource.model.SEpisode
import eu.kanade.tachiyomi.animesource.model.Video
import eu.kanade.tachiyomi.network.GET
import eu.kanade.tachiyomi.network.awaitSuccess
import eu.kanade.tachiyomi.util.asJsoup
import keiyoushi.annotation.Source
import keiyoushi.utils.ParsedAnimeHttpLegacySource
import keiyoushi.utils.isSameHostAs
import keiyoushi.utils.parseAs
import keiyoushi.utils.useAsJsoup
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Request
import okhttp3.Response
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element
import java.net.URLEncoder

@Source
abstract class Azanimex : ParsedAnimeHttpLegacySource() {

    override val supportsLatest = false

    // ============================== Popular ===============================
    override fun popularAnimeRequest(page: Int): Request {
        val url = if (page > 1) "$baseUrl/?query-22-page=$page" else baseUrl
        return GET(url)
    }
    override fun popularAnimeSelector(): String = "li.wp-block-post"

    override fun popularAnimeFromElement(element: Element): SAnime = SAnime.create().apply {
        val card = AzanimexParsing.card(element)
        setUrlWithoutDomain(card.url)
        title = card.title
        thumbnail_url = card.thumbnail
        genre = card.genre
    }

    override fun popularAnimeNextPageSelector(): String = "a.page-numbers:not(.prev):not(.next)"

    // ============================== Episodes ==============================
    override fun episodeListSelector() = throw Exception("Not used")

    override fun episodeFromElement(element: Element): SEpisode = throw Exception("Not used")

    private fun getPathFromUrl(url: String): String {
        val cleanUrl = url.replace("https://", "").replace("http://", "")
        return cleanUrl.substringAfter("/").replace("//", "/").replaceFirst("es/", "")
    }

    override fun episodeListParse(response: Response): List<SEpisode> {
        val document = response.asJsoup()

        val mainUrl = document.select("a.su-button[href*='.az-animex.com']").firstOrNull()
            ?.attr("href") ?: throw Exception("No se encontró la URL de los episodios")

        val updatedUrl = updateDomainInUrl(mainUrl)

        val path = getPathFromUrl(updatedUrl)

        val url1 = updatedUrl.substringAfter("https://").substringBefore("/")

        val apiUrl = "https://$url1/api?path=$path"

        val apiResponse = client.newCall(
            GET(apiUrl, headers = headers),
        ).execute()

        return try {
            val json = Json { ignoreUnknownKeys = true }
            val responseBody = apiResponse.body.string()
            val result = json.decodeFromString<OneDriveResponse>(responseBody)

            val episodes = mutableListOf<SEpisode>()

            result.file?.let { file ->
                if (file.name.endsWith(".mp4")) {
                    val episode = SEpisode.create().apply {
                        val animeurl = "https://$url1/api/raw/?path=$path"
                        name = file.name.substringAfter("] ").substringBeforeLast(" [")
                        episode_number = parseEpisodeNumber(file.name)

                        url = animeurl
                    }
                    episodes.add(episode)
                }
            }

            result.folder?.value?.forEach { file ->
                if (file.name.endsWith(".mp4")) {
                    val episode = SEpisode.create().apply {
                        val fileUrl = URLEncoder.encode(file.name, "UTF-8")
                        val animeurl = "https://$url1/api/raw/?path=$path/$fileUrl"

                        // Ajuste para extraer correctamente el nombre del episodio
                        name = file.name.substringAfter("] ").substringBeforeLast(" [")
                        episode_number = parseEpisodeNumber(file.name)

                        url = animeurl
                    }
                    episodes.add(episode)
                }
            }
            episodes.sortedByDescending { it.name }
        } catch (e: Exception) {
            throw Exception("Error al procesar los episodios: ${e.message}, Respuesta JSON: ")
        }
    }

    private fun parseEpisodeNumber(filename: String): Float = EPISODE_NUMBER_REGEX.find(filename)?.groupValues?.get(1)?.toFloatOrNull() ?: 0f

    private fun updateDomainInUrl(url: String): String = when {
        url.contains("series-am") -> url.replace("series-am", "series-am2")
        url.contains("series-nz") -> url.replace("series-nz", "series-nz2")
        else -> url
    }

    // =========================== Anime Details ===========================
    override suspend fun getAnimeDetails(anime: SAnime): SAnime {
        val document = client.newCall(animeDetailsRequest(anime)).awaitSuccess().useAsJsoup()
        val infoHtml = fetchDetailsInfo(document)
        return toSAnime(document, infoHtml, anime.url)
    }

    override fun animeDetailsParse(document: Document): SAnime = toSAnime(document, null, document.location())

    private fun toSAnime(
        document: Document,
        infoHtml: String?,
        url: String,
    ): SAnime {
        val details = AzanimexParsing.details(document, infoHtml)
        return SAnime.create().apply {
            this.url = url
            title = details.title
            thumbnail_url = document.selectFirst("figure.wp-block-post-featured-image img")?.attr("src")
            description = details.description
            genre = details.genre
            author = details.author
            status = details.status
        }
    }

    private suspend fun fetchDetailsInfo(document: Document): String? = try {
        val infoUrl = AzanimexParsing.infoRequestUrl(document) ?: return null
        val url = infoUrl.toHttpUrlOrNull() ?: return null
        if (!url.isSameHostAs(baseUrl, ignoreWww = true)) return null
        client.newCall(GET(infoUrl, headers)).awaitSuccess().parseAs<TabContentResponse>().html
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        null
    }

    // =============================== Search ===============================
    override fun searchAnimeFromElement(element: Element): SAnime = SAnime.create().apply {
        val card = AzanimexParsing.card(element)
        setUrlWithoutDomain(card.url)
        title = card.title
        thumbnail_url = card.thumbnail
        genre = card.genre
    }

    override fun searchAnimeNextPageSelector(): String = popularAnimeNextPageSelector()

    override fun searchAnimeSelector(): String = popularAnimeSelector()

    override suspend fun getSearchAnime(page: Int, query: String, filters: AnimeFilterList): AnimesPage {
        if (query.startsWith("https://")) {
            val url = query.toHttpUrl()
            if (!url.isSameHostAs(baseUrl)) {
                throw Exception("Unsupported url")
            }
            val id = url.pathSegments.getOrNull(1)
                ?: throw Exception("Unsupported url")
            return getSearchAnime(page, "$PREFIX_SEARCH$id", filters)
        } else if (query.startsWith(PREFIX_SEARCH)) {
            val id = query.removePrefix(PREFIX_SEARCH)
            return super.getSearchAnime(page, id, filters)
        }
        return super.getSearchAnime(page, query, filters)
    }

    override fun searchAnimeRequest(page: Int, query: String, filters: AnimeFilterList): Request {
        val url = if (page > 1) {
            "$baseUrl/page/$page/?s=$query"
        } else {
            "$baseUrl/?s=$query"
        }

        return GET(url, headers)
    }

    // ============================ Video URLS =============================

    override fun videoListSelector() = throw Exception("Not used")

    override fun videoFromElement(element: Element) = throw Exception("Not used")

    override suspend fun getVideoList(episode: SEpisode): List<Video> {
        val videoUrl = episode.url
        val video = Video(videoUrl, "az-animex", videoUrl)
        return listOf(video)
    }

    // =============================== Latest ===============================
    override fun latestUpdatesRequest(page: Int): Request = throw UnsupportedOperationException()

    override fun latestUpdatesSelector(): String = throw UnsupportedOperationException()

    override fun latestUpdatesFromElement(element: Element): SAnime = throw UnsupportedOperationException()

    override fun latestUpdatesNextPageSelector() = throw UnsupportedOperationException()

    companion object {
        const val PREFIX_SEARCH = "id:"
        private val EPISODE_NUMBER_REGEX = Regex("""-(\d+)\s*\[""")
    }
}
