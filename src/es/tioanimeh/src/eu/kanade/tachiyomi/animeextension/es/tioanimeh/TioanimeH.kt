package eu.kanade.tachiyomi.animeextension.es.tioanimeh

import androidx.preference.ListPreference
import androidx.preference.PreferenceScreen
import aniyomi.lib.mixdropextractor.MixDropExtractor
import aniyomi.lib.okruextractor.OkruExtractor
import aniyomi.lib.universalextractor.UniversalExtractor
import aniyomi.lib.vidguardextractor.VidGuardExtractor
import aniyomi.lib.voeextractor.VoeExtractor
import aniyomi.lib.youruploadextractor.YourUploadExtractor
import eu.kanade.tachiyomi.animesource.ConfigurableAnimeSource
import eu.kanade.tachiyomi.animesource.model.AnimeFilterList
import eu.kanade.tachiyomi.animesource.model.SAnime
import eu.kanade.tachiyomi.animesource.model.SEpisode
import eu.kanade.tachiyomi.animesource.model.Video
import eu.kanade.tachiyomi.network.GET
import eu.kanade.tachiyomi.util.asJsoup
import keiyoushi.annotation.Source
import keiyoushi.utils.ParsedAnimeHttpLegacySource
import keiyoushi.utils.getPreferencesLazy
import keiyoushi.utils.parallelCatchingFlatMapBlocking
import okhttp3.Request
import okhttp3.Response
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element
import java.util.Calendar
import java.util.Locale

private val RELATIVE_DATE_REGEX = Regex(
    """^Hace\s+(\d+)\s+(segundo|minuto|hora|dia|día|semana|mes|ano|año)(?:s|es)?$""",
    RegexOption.IGNORE_CASE,
)

/**
 * Converts TioAnime's relative publication ages ("Hace 5 dias") into epoch millis.
 * Returns 0L when the label is missing or not understood, so unknown stays unknown.
 */
private fun parseRelativeDate(value: String, nowMillis: Long): Long {
    val match = RELATIVE_DATE_REGEX.find(value.trim()) ?: return 0L
    val amount = match.groupValues[1].toIntOrNull() ?: return 0L
    val field = when (match.groupValues[2].lowercase(Locale.ROOT)) {
        "segundo" -> Calendar.SECOND
        "minuto" -> Calendar.MINUTE
        "hora" -> Calendar.HOUR_OF_DAY
        "dia", "día" -> Calendar.DAY_OF_YEAR
        "semana" -> Calendar.WEEK_OF_YEAR
        "mes" -> Calendar.MONTH
        "ano", "año" -> Calendar.YEAR
        else -> return 0L
    }
    return Calendar.getInstance().apply {
        timeInMillis = nowMillis
        add(field, -amount)
    }.timeInMillis
}

@Source
abstract class TioanimeH :
    ParsedAnimeHttpLegacySource(),
    ConfigurableAnimeSource {

    override val supportsLatest = true

    private val origen: TioAnimeHFilters.TioAnimeHFiltersData.ORIGEN
        get() = when (name) {
            "TioAnime" -> TioAnimeHFilters.TioAnimeHFiltersData.ORIGEN.ANIME
            else -> TioAnimeHFilters.TioAnimeHFiltersData.ORIGEN.HENTAI
        }

    private val preferences by getPreferencesLazy()

    companion object {
        private const val PREF_QUALITY_KEY = "preferred_quality"
        private const val PREF_QUALITY_DEFAULT = "1080"
        private val QUALITY_LIST = arrayOf("1080", "720", "480", "360")

        private const val PREF_SERVER_KEY = "preferred_server"
        private const val PREF_SERVER_DEFAULT = "Voe"
        private val SERVER_LIST = arrayOf(
            "YourUpload",
            "Voe",
            "VidGuard",
            "Okru",
        )
    }

    override fun popularAnimeSelector(): String = "ul.animes.list-unstyled.row li.col-6.col-sm-4.col-md-3.col-xl-2"

    override fun popularAnimeRequest(page: Int): Request = GET("$baseUrl/directorio?p=$page")

    override fun popularAnimeFromElement(element: Element): SAnime = SAnime.create().apply {
        url = element.select("article a").attr("href")
        title = element.select("article a h3").text()
        thumbnail_url = baseUrl + element.select("article a div figure img").attr("src")
    }

    override fun popularAnimeNextPageSelector(): String = ".pagination .active ~ li:not(.disabled)"

    override fun episodeListParse(response: Response): List<SEpisode> {
        val document = response.asJsoup()
        val epInfoScript = document.selectFirst("script:containsData(var episodes = )")?.data() ?: return emptyList()

        if (epInfoScript.substringAfter("episodes = [").substringBefore("];").isEmpty()) {
            return emptyList()
        }

        val epNumList = epInfoScript.substringAfter("episodes = [").substringBefore("];").split(",")
        val epSlug = epInfoScript.substringAfter("anime_info = [").substringBefore("];").replace("\"", "").split(",")[1]

        // `episodes_details` is index-aligned with `episodes`: the site's JS reverses both arrays
        // together when the user toggles order, so the server-rendered indices always match.
        // Do not filter blanks here: that would shift the alignment. tiohentai.com has no such
        // array at all, so its episodes keep date_upload = 0L.
        val epDates = epInfoScript
            .takeIf { "episodes_details = [" in it }
            ?.substringAfter("episodes_details = [")
            ?.substringBefore("];")
            .orEmpty()
            .split(",")
            .map { it.trim().removeSurrounding("\"") }
        val nowMillis = System.currentTimeMillis()

        return epNumList.mapIndexed { index, epNum ->
            SEpisode.create().apply {
                name = "Episodio $epNum"
                url = "/ver/$epSlug-$epNum"
                episode_number = epNum.toFloat()
                date_upload = epDates.getOrNull(index)?.let { parseRelativeDate(it, nowMillis) } ?: 0L
            }
        }
    }

    override fun episodeListSelector() = throw UnsupportedOperationException()

    override fun episodeFromElement(element: Element) = throw UnsupportedOperationException()

    /*--------------------------------Video extractors------------------------------------*/
    private val voeExtractor by lazy { VoeExtractor(client, headers) }
    private val vidGuardExtractor by lazy { VidGuardExtractor(client) }
    private val okruExtractor by lazy { OkruExtractor(client) }
    private val yourUploadExtractor by lazy { YourUploadExtractor(client) }
    private val mixDropExtractor by lazy { MixDropExtractor(client) }
    private val universalExtractor by lazy { UniversalExtractor(client) }

    override fun videoListParse(response: Response): List<Video> {
        val document = response.asJsoup()

        val serverList = document.selectFirst("script:containsData(var videos =)")
            ?.data()?.substringAfter("var videos = [[")?.substringBefore("]];")
            ?.replace("\"", "")?.split("],[") ?: return emptyList()

        return serverList.parallelCatchingFlatMapBlocking {
            val servers = it.split(",")
            val serverName = servers[0]
            val serverUrl = servers[1].replace("\\/", "/")
            when (serverName.lowercase()) {
                "voe" -> voeExtractor.videosFromUrl(serverUrl)
                "vidguard" -> vidGuardExtractor.videosFromUrl(serverUrl)
                "okru" -> okruExtractor.videosFromUrl(serverUrl)
                "yourupload" -> yourUploadExtractor.videoFromUrl(serverUrl, headers = headers)
                "mixdrop" -> mixDropExtractor.videosFromUrl(serverUrl)
                else -> universalExtractor.videosFromUrl(serverUrl, headers)
            }
        }
    }

    override fun videoListSelector() = throw UnsupportedOperationException()

    override fun videoFromElement(element: Element) = throw UnsupportedOperationException()

    override fun List<Video>.sortVideos(): List<Video> {
        val quality = preferences.getString(PREF_QUALITY_KEY, PREF_QUALITY_DEFAULT)!!
        val server = preferences.getString(PREF_SERVER_KEY, PREF_SERVER_DEFAULT)!!
        return this.sortedWith(
            compareBy(
                { it.videoTitle.contains(server, true) },
                { it.videoTitle.contains(quality) },
                { Regex("""(\d+)p""").find(it.videoTitle)?.groupValues?.get(1)?.toIntOrNull() ?: 0 },
            ),
        ).reversed()
    }

    override fun searchAnimeRequest(page: Int, query: String, filters: AnimeFilterList): Request {
        val params = TioAnimeHFilters.getSearchParameters(filters, origen)

        return when {
            query.isNotBlank() -> GET("$baseUrl/directorio?q=$query&p=$page", headers)
            params.filter.isNotBlank() -> GET("$baseUrl/directorio${params.getQuery()}&p=$page")
            else -> popularAnimeRequest(page)
        }
    }

    override fun searchAnimeFromElement(element: Element): SAnime = popularAnimeFromElement(element)

    override fun searchAnimeNextPageSelector(): String = popularAnimeNextPageSelector()

    override fun searchAnimeSelector(): String = popularAnimeSelector()

    override fun animeDetailsParse(document: Document): SAnime = SAnime.create().apply {
        title = document.select("h1.title").text()
        description = document.selectFirst("p.sinopsis")?.ownText().orEmpty()
        genre = document.select("p.genres span.btn.btn-sm.btn-primary.rounded-pill a").joinToString { it.text() }
        thumbnail_url = document.select(".thumb img").attr("abs:src")
        status = parseStatus(document.select("a.btn.btn-success.btn-block.status").text())
    }

    private fun parseStatus(statusString: String): Int = when {
        statusString.contains("En emision") -> SAnime.ONGOING
        statusString.contains("Finalizado") -> SAnime.COMPLETED
        else -> SAnime.UNKNOWN
    }

    override fun latestUpdatesNextPageSelector() = popularAnimeNextPageSelector()

    override fun latestUpdatesFromElement(element: Element): SAnime = SAnime.create().apply {
        title = element.select("article a h3").text()
        thumbnail_url = baseUrl + element.select("article a div figure img").attr("src")
        val slug = if (baseUrl.contains("hentai")) "/hentai/" else "/anime/"
        val fixUrl = element.select("article a").attr("href").split("-").toTypedArray()
        val realUrl = fixUrl.copyOf(fixUrl.size - 1).joinToString("-").replace("/ver/", slug)
        setUrlWithoutDomain(realUrl)
    }

    override fun latestUpdatesRequest(page: Int) = GET(baseUrl)

    override fun latestUpdatesSelector() = ".episodes li"

    override fun getFilterList(): AnimeFilterList = TioAnimeHFilters.getFilterList(origen)

    override fun setupPreferenceScreen(screen: PreferenceScreen) {
        ListPreference(screen.context).apply {
            key = PREF_QUALITY_KEY
            title = "Preferred quality"
            entries = QUALITY_LIST
            entryValues = QUALITY_LIST
            setDefaultValue(PREF_QUALITY_DEFAULT)
            summary = "%s"

            setOnPreferenceChangeListener { _, newValue ->
                val selected = newValue as String
                val index = findIndexOfValue(selected)
                val entry = entryValues[index] as String
                preferences.edit().putString(key, entry).apply()
                true
            }
        }.also(screen::addPreference)

        ListPreference(screen.context).apply {
            key = PREF_SERVER_KEY
            title = "Preferred server"
            entries = SERVER_LIST
            entryValues = SERVER_LIST
            setDefaultValue(PREF_SERVER_DEFAULT)
            summary = "%s"

            setOnPreferenceChangeListener { _, newValue ->
                val selected = newValue as String
                val index = findIndexOfValue(selected)
                val entry = entryValues[index] as String
                preferences.edit().putString(key, entry).apply()
                true
            }
        }.also(screen::addPreference)
    }
}
