package eu.kanade.tachiyomi.animeextension.es.azanimex

import eu.kanade.tachiyomi.animesource.model.AnimeFilterList
import eu.kanade.tachiyomi.animesource.model.AnimesPage
import eu.kanade.tachiyomi.animesource.model.SAnime
import eu.kanade.tachiyomi.animesource.model.SEpisode
import eu.kanade.tachiyomi.animesource.model.Video
import eu.kanade.tachiyomi.network.GET
import eu.kanade.tachiyomi.network.POST
import eu.kanade.tachiyomi.network.awaitSuccess
import keiyoushi.annotation.Source
import keiyoushi.utils.ParsedAnimeHttpLegacySource
import keiyoushi.utils.bodyString
import keiyoushi.utils.isSameHostAs
import keiyoushi.utils.parseAs
import keiyoushi.utils.useAsJsoup
import kotlinx.coroutines.CancellationException
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element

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

    override fun popularAnimeNextPageSelector(): String = AzanimexParsing.NEXT_PAGE_SELECTOR

    // ============================== Episodes ==============================
    override fun episodeListSelector() = throw Exception("Not used")

    override fun episodeFromElement(element: Element): SEpisode = throw Exception("Not used")

    override suspend fun getEpisodeList(anime: SAnime): List<SEpisode> {
        val document = client.newCall(GET(baseUrl + anime.url, headers)).awaitSuccess().useAsJsoup()
        val sourceUrl = alistSourceUrl(document)
        val episodes = mutableListOf<AList.Episode>()
        var page = 1
        while (true) {
            val response = client.newCall(
                POST(
                    AList.apiUrl(sourceUrl),
                    headers,
                    AList.requestBody(sourceUrl, page).toRequestBody("application/json".toMediaType()),
                ),
            ).awaitSuccess()
            val listing = AList.listing(sourceUrl, response.bodyString())
            episodes += listing.episodes
            if (!listing.hasMore || listing.episodes.isEmpty()) break
            page++
        }
        return episodes.map { episode ->
            SEpisode.create().apply {
                name = episode.name
                episode_number = episode.number
                url = episode.url
            }
        }
    }

    private fun alistSourceUrl(document: Document): String {
        val siteHost = baseUrl.toHttpUrl().host
        return document.select("a[href]").mapNotNull { anchor ->
            anchor.absUrl("href").takeIf { url ->
                url.toHttpUrlOrNull()?.let { it.host.endsWith("az-animex.com") && it.host != siteHost } == true
            }
        }.firstOrNull() ?: throw Exception("No se encontró la URL de los episodios")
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

    override fun searchAnimeRequest(page: Int, query: String, filters: AnimeFilterList): Request = GET(
        AzanimexParsing.searchUrl(baseUrl, page, query),
        headers,
    )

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
    }
}
