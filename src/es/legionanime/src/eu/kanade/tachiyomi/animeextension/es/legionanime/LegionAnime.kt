package eu.kanade.tachiyomi.animeextension.es.legionanime

import androidx.preference.ListPreference
import androidx.preference.PreferenceScreen
import aniyomi.lib.doodextractor.DoodExtractor
import aniyomi.lib.jkanimeextractor.JkanimeExtractor
import aniyomi.lib.mediafireextractor.MediaFireExtractor
import aniyomi.lib.mp4uploadextractor.Mp4uploadExtractor
import aniyomi.lib.okruextractor.OkruExtractor
import aniyomi.lib.streamtapeextractor.StreamTapeExtractor
import aniyomi.lib.streamwishextractor.StreamWishExtractor
import aniyomi.lib.uqloadextractor.UqloadExtractor
import aniyomi.lib.youruploadextractor.YourUploadExtractor
import eu.kanade.tachiyomi.animesource.ConfigurableAnimeSource
import eu.kanade.tachiyomi.animesource.model.AnimeFilterList
import eu.kanade.tachiyomi.animesource.model.AnimesPage
import eu.kanade.tachiyomi.animesource.model.SAnime
import eu.kanade.tachiyomi.animesource.model.SEpisode
import eu.kanade.tachiyomi.animesource.model.Video
import eu.kanade.tachiyomi.network.GET
import eu.kanade.tachiyomi.network.POST
import eu.kanade.tachiyomi.util.asJsoup
import keiyoushi.annotation.Source
import keiyoushi.utils.ParsedAnimeHttpLegacySource
import keiyoushi.utils.getPreferencesLazy
import keiyoushi.utils.parallelCatchingFlatMapBlocking
import kotlinx.serialization.json.Json
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element
import uy.kohesive.injekt.injectLazy
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.text.SimpleDateFormat
import java.util.Locale

@Source
abstract class LegionAnime :
    ParsedAnimeHttpLegacySource(),
    ConfigurableAnimeSource {

    override val supportsLatest = true

    private val json: Json by injectLazy()

    private val preferences by getPreferencesLazy()

    private val headers1 = headersBuilder().add("json", JSON_STRING).add("User-Agent", "android l3gi0n4N1mE %E6%9C%AC%E7%89%A9").build()

    override fun animeDetailsRequest(anime: SAnime): Request = episodeListRequest(anime)

    override fun animeDetailsParse(document: Document): SAnime {
        val details = LegionAnimeParsing.details(json, document.body().text())
        val studio = details.studioIds
            .mapNotNull { id -> STUDIOS_MAP.filter { it.value == id }.keys.firstOrNull() }
        val thumb = fetchJikanThumbnail(client, json, details.malId)

        return SAnime.create().apply {
            title = details.title
            if (thumb != null) {
                thumbnail_url = thumb
            }
            description = details.description
            genre = details.genre
            author = studio.joinToString { it }
            status = LegionAnimeParsing.animeStatus(details.status)
        }
    }

    override fun episodeListRequest(anime: SAnime): Request = GET(anime.url, headers1)
    override fun episodeListParse(response: Response): List<SEpisode> {
        val episodes = LegionAnimeParsing.episodes(json, response.asJsoup().body().text())

        return episodes.map {
            SEpisode.create().apply {
                name = "Episodio " + it.name
                url = LegionAnimeUrls.episodeLinks(baseUrl, it.id)
                date_upload = parseDate(it.releaseDate.orEmpty())
            }
        }
    }

    override fun latestUpdatesRequest(page: Int): Request {
        val body = FormBody.Builder().add("apyki", API_KEY).build()
        return POST(
            LegionAnimeUrls.listing(baseUrl, page, orderBy = 2),
            headers = headers1,
            body = body,
        )
    }

    override fun latestUpdatesParse(response: Response): AnimesPage = popularAnimeParse(response)

    override fun popularAnimeRequest(page: Int): Request {
        val body = FormBody.Builder().add("apyki", API_KEY).build()
        return POST(
            LegionAnimeUrls.listing(baseUrl, page, orderBy = 4),
            headers = headers1,
            body = body,
        )
    }

    override fun popularAnimeParse(response: Response): AnimesPage = animeListParse(response, hasNextPage = true)

    override fun searchAnimeParse(response: Response): AnimesPage = animeListParse(response, hasNextPage = false)

    private fun animeListParse(response: Response, hasNextPage: Boolean): AnimesPage {
        val animes = LegionAnimeParsing.animeItems(json, response.asJsoup().body().text()).map {
            SAnime.create().apply {
                title = it.title
                url = LegionAnimeUrls.episodes(baseUrl, it.id)
                thumbnail_url = LegionAnimeParsing.thumbnailUrl(it.imageUrl, AIP.random())
            }
        }
        return AnimesPage(animes, LegionAnimeParsing.hasNextPage(hasNextPage, animes.size))
    }

    override fun searchAnimeRequest(page: Int, query: String, filters: AnimeFilterList): Request {
        val requestBody = FormBody.Builder().add("apyki", API_KEY).build()
        val params = LegionAnimeFilters.searchParams(filters)

        val url = LegionAnimeUrls.search(
            baseUrl = baseUrl,
            page = page,
            query = query,
            genre = params.genre,
            orderBy = params.orderBy,
            excludeGenre = params.excludeGenre,
            studio = params.studio,
            status = params.status,
        )

        return POST(
            url,
            headers = headers1,
            body = requestBody,
        )
    }

    override fun videoListRequest(episode: SEpisode): Request {
        val body = FormBody.Builder().add("apyki", API_KEY).build()
        return POST(
            episode.url,
            headers1,
            body,
        )
    }

    override fun videoListParse(response: Response): List<Video> {
        val players = LegionAnimeParsing.players(json, response.asJsoup().body().text())
        return players.parallelCatchingFlatMapBlocking {
            parseExtractors(LegionAnimeParsing.playerUrl(it.name), it.server)
        }
    }

    private suspend fun parseExtractors(
        url: String,
        server: String,
    ): List<Video> = when (LegionAnimeParsing.hoster(url)) {
        Hoster.STREAM_WISH -> {
            StreamWishExtractor(client, headers).videosFromUrl(url, prefix = "StreamWish")
        }
        Hoster.MEDIA_FIRE -> {
            listOfNotNull(MediaFireExtractor(client).getVideoFromUrl(url, server))
        }
        Hoster.STREAM_TAPE -> {
            listOfNotNull(StreamTapeExtractor(client).videoFromUrl(url, server))
        }
        Hoster.JKANIME -> {
            JkanimeExtractor(client).getDesuFromUrl(url)
        }
        Hoster.AMAZON -> {
            val videoUrl = JkanimeExtractor(client).amazonExtractor(url).takeIf { it.isNotBlank() } ?: return emptyList()
            listOf(Video(videoUrl, server, videoUrl))
        }
        Hoster.YOUR_UPLOAD -> {
            YourUploadExtractor(client).videoFromUrl(url, headers)
        }
        Hoster.MP4_UPLOAD -> {
            Mp4uploadExtractor(client).videosFromUrl(url, headers)
        }
        Hoster.DOOD -> {
            listOfNotNull(DoodExtractor(client).videoFromUrl(url))
        }
        Hoster.OKRU -> {
            OkruExtractor(client).videosFromUrl(url)
        }
        Hoster.FLV_VIDEO -> {
            listOf(Video(url, "VideoFLV", url))
        }
        Hoster.ANIME_CEN -> {
            listOf(Video(url, "AnimeCen", url))
        }
        Hoster.UQLOAD -> {
            UqloadExtractor(client).videosFromUrl(url)
        }
        Hoster.UNKNOWN -> {
            emptyList()
        }
    }

    /* --FilterStuff-- */

    override fun getFilterList(): AnimeFilterList = LegionAnimeFilters.FILTER_LIST

    override fun setupPreferenceScreen(screen: PreferenceScreen) {
        val qualities = arrayOf(
            "Okru:1080p", "Okru:720p", "Okru:480p", "Okru:360p", "Okru:240p", // Okru
            "Xtreme S", "Nozomi", "Desu", "F1S-TAPE", "F1NIX", // video servers without resolution
        )
        val videoQualityPref = ListPreference(screen.context).apply {
            key = "preferred_quality"
            title = "Preferred quality"
            entries = qualities
            entryValues = qualities
            setDefaultValue("Desu")
            summary = "%s"

            setOnPreferenceChangeListener { _, newValue ->
                val selected = newValue as String
                val index = findIndexOfValue(selected)
                val entry = entryValues[index] as String
                preferences.edit().putString(key, entry).apply()
                true
            }
        }

        screen.addPreference(videoQualityPref)
    }

    private fun List<Video>.sortIfContains(item: String): List<Video> {
        val newList = mutableListOf<Video>()
        for (video in this) {
            if (item in video.videoTitle) {
                newList.add(0, video)
            } else {
                newList.add(video)
            }
        }
        return newList
    }

    override fun List<Video>.sortVideos(): List<Video> {
        val quality = preferences.getString("preferred_quality", "desu")!!
        return sortIfContains(quality)
    }

    private fun parseDate(dateStr: String): Long = runCatching { DATE_FORMATTER.parse(dateStr)?.time }
        .getOrNull() ?: 0L
    companion object {
        private val DATE_FORMATTER by lazy {
            SimpleDateFormat("dd-MM-yyyy", Locale.ENGLISH)
        }
    }

    /* --Unused stuff-- */

    override fun popularAnimeSelector(): String = throw UnsupportedOperationException()

    override fun popularAnimeFromElement(element: Element): SAnime = throw UnsupportedOperationException()

    override fun popularAnimeNextPageSelector(): String = throw UnsupportedOperationException()

    override fun videoFromElement(element: Element): Video = throw UnsupportedOperationException()

    override fun videoListSelector(): String = throw UnsupportedOperationException()

    override fun searchAnimeSelector(): String = throw UnsupportedOperationException()

    override fun searchAnimeFromElement(element: Element): SAnime = throw UnsupportedOperationException()

    override fun searchAnimeNextPageSelector(): String = throw UnsupportedOperationException()

    override fun episodeFromElement(element: Element): SEpisode = throw UnsupportedOperationException()

    override fun episodeListSelector(): String = throw UnsupportedOperationException()

    override fun latestUpdatesFromElement(element: Element): SAnime = throw UnsupportedOperationException()

    override fun latestUpdatesNextPageSelector(): String = throw UnsupportedOperationException()

    override fun latestUpdatesSelector(): String = throw UnsupportedOperationException()
}

internal fun fetchJikanThumbnail(
    client: OkHttpClient,
    json: Json,
    malId: String?,
): String? {
    if (malId == null) return null

    val encodedMalId = URLEncoder.encode(malId, StandardCharsets.UTF_8)

    return try {
        val request = Request.Builder().url("https://api.jikan.moe/v4/anime/$encodedMalId").build()
        client.newCall(request).execute().use { response ->
            if (response.isSuccessful) {
                LegionAnimeParsing.jikanThumbnail(json, response.body.string())
            } else {
                null
            }
        }
    } catch (_: Exception) {
        null
    }
}
