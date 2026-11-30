package eu.kanade.tachiyomi.animeextension.es.animejl

import android.util.Log
import androidx.preference.ListPreference
import androidx.preference.PreferenceScreen
import aniyomi.lib.mp4uploadextractor.Mp4uploadExtractor
import aniyomi.lib.okruextractor.OkruExtractor
import aniyomi.lib.streamtapeextractor.StreamTapeExtractor
import aniyomi.lib.streamwishextractor.StreamWishExtractor
import aniyomi.lib.universalextractor.UniversalExtractor
import aniyomi.lib.uqloadextractor.UqloadExtractor
import aniyomi.lib.vidhideextractor.VidHideExtractor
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
import keiyoushi.utils.catchingFlatMapBlocking
import keiyoushi.utils.getPreferencesLazy
import okhttp3.Request
import okhttp3.Response
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element

@Source
abstract class Animejl :
    ParsedAnimeHttpLegacySource(),
    ConfigurableAnimeSource {

    override val supportsLatest = true

    private val preferences by getPreferencesLazy()

    companion object {
        private const val PREF_QUALITY_KEY = "preferred_quality"
        private const val PREF_QUALITY_DEFAULT = "720"
        private val QUALITY_LIST = arrayOf("1080", "720", "480", "360")

        private const val PREF_SERVER_KEY = "preferred_server"
        private const val PREF_SERVER_DEFAULT = "Hqq"
        private const val PREF_DISCOVERED_SERVERS_KEY = "discovered_servers"
        private val FALLBACK_SERVERS = arrayOf("Hqq", "Voe", "Uqload", "Mp4upload", "Okru", "YourUpload")

        // The site rotates hosts per anime, so the list is built from the servers actually seen in the
        // videos instead of a hardcoded catalog. Aliases keep a single label per host family.
        private val SERVER_ALIASES = mapOf(
            "ok" to "Okru",
            "yourupload" to "YourUpload",
            "streamtape" to "StreamTape",
            "playerwish" to "StreamWish",
            "strwish" to "StreamWish",
            "wishonly" to "StreamWish",
            "vidhidepre" to "VidHide",
            "vidhideplus" to "VidHide",
            "streamhidevid" to "VidHide",
        )

        private fun serverLabel(url: String): String {
            val host = url.substringAfter("://", "").substringBefore("/").removePrefix("www.")
            val name = host.substringBefore(".").replaceFirstChar { it.uppercaseChar() }
            return SERVER_ALIASES[name.lowercase()] ?: name
        }
    }

    override fun popularAnimeSelector(): String = "div.Container ul.ListAnimes li article"

    override fun popularAnimeRequest(page: Int): Request = GET("$baseUrl/animes?order=rating&page=$page")

    override fun popularAnimeFromElement(element: Element): SAnime {
        val anime = SAnime.create()
        anime.setUrlWithoutDomain(element.select("div.Description a.Button").attr("abs:href"))
        anime.title = element.select("a h3").text()
        anime.thumbnail_url = element.select("a div.Image figure img").attr("src").replace("/storage", "$baseUrl/storage")
        anime.description = element.select("div.Description p:eq(2)").text().removeSurrounding("\"")
        return anime
    }

    override fun popularAnimeNextPageSelector(): String = "ul.pagination li a[rel=\"next\"]"

    override fun episodeListParse(response: Response): List<SEpisode> {
        val document = response.asJsoup()
        val episodeList = mutableListOf<SEpisode>()

        val script = document.select("script:containsData(var episodes =)").firstOrNull()?.data() ?: return emptyList()

        val episodesPattern = Regex("var episodes = (\\[.*?]);", RegexOption.DOT_MATCHES_ALL)
        val episodesMatch = episodesPattern.find(script) ?: return emptyList()
        val episodesString = episodesMatch.groupValues[1]

        val animeInfoPattern = Regex("var anime_info = \\[(.*?)];")
        val animeInfoMatch = animeInfoPattern.find(script) ?: return emptyList()
        val animeInfo = animeInfoMatch.groupValues[1].split(",").map { it.trim('"') }

        val animeSlug = animeInfo.getOrNull(2) ?: ""
        val animeId = animeInfo.getOrNull(0) ?: ""
        val episodePattern = Regex("\\[(\\d+),\"(.*?)\",\"(.*?)\",\"(.*?)\"]")
        val episodeMatches = episodePattern.findAll(episodesString)

        episodeMatches.forEach { match ->
            try {
                val episodeNumber = match.groupValues[1].toIntOrNull() ?: 0
                val url = "$baseUrl/anime/$animeId/$animeSlug/episodio-$episodeNumber"
                val episode = SEpisode.create()
                episode.setUrlWithoutDomain(url)
                episode.episode_number = episodeNumber.toFloat()
                episode.name = "Episodio $episodeNumber"
                episodeList.add(episode)
            } catch (e: Exception) {
                Log.e("Animejl", "Error processing episode: ${e.message}")
            }
        }

        return episodeList.sortedByDescending { it.episode_number }
    }

    override fun episodeListSelector() = "uwu"

    override fun episodeFromElement(element: Element) = throw UnsupportedOperationException()

    /*--------------------------------Video extractors------------------------------------*/
    private val streamTapeExtractor by lazy { StreamTapeExtractor(client) }
    private val okruExtractor by lazy { OkruExtractor(client) }
    private val yourUploadExtractor by lazy { YourUploadExtractor(client) }
    private val streamWishExtractor by lazy { StreamWishExtractor(client, headers) }
    private val universalExtractor by lazy { UniversalExtractor(client) }
    private val vidHideExtractor by lazy { VidHideExtractor(client, headers) }
    private val voeExtractor by lazy { VoeExtractor(client, headers) }
    private val uqloadExtractor by lazy { UqloadExtractor(client) }
    private val mp4uploadExtractor by lazy { Mp4uploadExtractor(client) }

    private fun rememberServers(urls: List<String>) {
        val labels = urls.map(::serverLabel).filter { it.isNotBlank() }.toSet()
        if (labels.isEmpty()) return
        val stored = preferences.getStringSet(PREF_DISCOVERED_SERVERS_KEY, emptySet<String>()).orEmpty()
        if (stored.containsAll(labels)) return
        preferences.edit().putStringSet(PREF_DISCOVERED_SERVERS_KEY, stored + labels).apply()
    }

    private fun discoveredServers(): Set<String> {
        val stored = preferences.getStringSet(PREF_DISCOVERED_SERVERS_KEY, emptySet<String>()).orEmpty()
        return stored.ifEmpty { FALLBACK_SERVERS.toSet() }
    }

    override fun videoListParse(response: Response): List<Video> {
        val document = response.asJsoup()
        val scriptContent = document.selectFirst("script:containsData(var video = [)")?.data()
            ?: return emptyList()
        val videoPattern = Regex("""video\[\d+] = '<iframe src="(.*?)"""")
        val matches = videoPattern.findAll(scriptContent).toList()
        rememberServers(matches.map { it.groupValues[1] })
        return matches.catchingFlatMapBlocking { match ->
            val url = match.groupValues[1]
            when {
                url.contains("streamtape") -> listOfNotNull(streamTapeExtractor.videoFromUrl(url))
                url.contains("ok.ru") -> okruExtractor.videosFromUrl(url)
                url.contains("yourupload") -> yourUploadExtractor.videoFromUrl(url, headers)
                url.contains("streamwish") || url.contains("playerwish") -> streamWishExtractor.videosFromUrl(url)
                url.contains("streamhidevid") -> vidHideExtractor.videosFromUrl(url)
                url.contains("voe") -> voeExtractor.videosFromUrl(url)
                url.contains("uqload") -> uqloadExtractor.videosFromUrl(url)
                url.contains("mp4upload") -> mp4uploadExtractor.videosFromUrl(url, headers)
                else -> universalExtractor.videosFromUrl(url, headers)
            }
        }
    }

    override fun videoListSelector() = throw UnsupportedOperationException()

    override fun videoFromElement(element: Element) = throw UnsupportedOperationException()

    override fun searchAnimeRequest(page: Int, query: String, filters: AnimeFilterList): Request {
        val params = AnimejlFilters.getSearchParameters(filters)
        return when {
            query.isNotBlank() -> GET("$baseUrl/animes?q=$query&page=$page")
            params.filter.isNotBlank() -> GET("$baseUrl/animes${params.getQuery()}&page=$page")
            else -> popularAnimeRequest(page)
        }
    }

    override fun getFilterList(): AnimeFilterList = AnimejlFilters.FILTER_LIST

    override fun searchAnimeFromElement(element: Element) = popularAnimeFromElement(element)

    override fun searchAnimeNextPageSelector(): String = popularAnimeNextPageSelector()

    override fun searchAnimeSelector(): String = popularAnimeSelector()

    override fun animeDetailsParse(document: Document): SAnime {
        val anime = SAnime.create()
        anime.thumbnail_url =
            document.selectFirst("div.AnimeCover div.Image figure img")?.attr("abs:src").orEmpty()
        anime.title = document.selectFirst("div.Ficha.fchlt div.Container .Title")?.text().orEmpty()
        anime.description = document.selectFirst("div.Description")?.text()?.removeSurrounding("\"").orEmpty()
        anime.genre = document.select("nav.Nvgnrs a").joinToString { it.text() }
        anime.status = parseStatus(document.select("span.fa-tv").text())
        return anime
    }

    private fun parseStatus(statusString: String): Int = when {
        statusString.contains("En emision") -> SAnime.ONGOING
        statusString.contains("Finalizado") -> SAnime.COMPLETED
        else -> SAnime.UNKNOWN
    }

    override fun latestUpdatesNextPageSelector() = popularAnimeNextPageSelector()

    override fun latestUpdatesFromElement(element: Element) = popularAnimeFromElement(element)

    override fun latestUpdatesRequest(page: Int) = GET("$baseUrl/animes?order=updated&page=$page")

    override fun latestUpdatesSelector() = popularAnimeSelector()

    private fun preferredServer(): String = preferences.getString(PREF_SERVER_KEY, null)
        ?.takeIf { it in discoveredServers() }
        ?: PREF_SERVER_DEFAULT

    override fun List<Video>.sortVideos(): List<Video> {
        val quality = preferences.getString(PREF_QUALITY_KEY, PREF_QUALITY_DEFAULT)!!
        val server = preferredServer()
        return this.sortedWith(
            compareBy(
                { it.videoTitle.contains(server, true) },
                { it.videoTitle.contains(quality) },
                { Regex("""(\d+)p""").find(it.videoTitle)?.groupValues?.get(1)?.toIntOrNull() ?: 0 },
            ),
        ).reversed()
    }

    override fun setupPreferenceScreen(screen: PreferenceScreen) {
        val discovered = preferences.getStringSet(PREF_DISCOVERED_SERVERS_KEY, emptySet<String>()).orEmpty()
        val preferred = preferences.getString(PREF_SERVER_KEY, PREF_SERVER_DEFAULT) ?: PREF_SERVER_DEFAULT
        val servers = (discovered.ifEmpty { FALLBACK_SERVERS.toSet() } + preferred + PREF_SERVER_DEFAULT)
            .sorted()
            .toTypedArray()

        ListPreference(screen.context).apply {
            key = PREF_SERVER_KEY
            title = "Preferred server"
            entries = servers
            entryValues = servers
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
    }
}
