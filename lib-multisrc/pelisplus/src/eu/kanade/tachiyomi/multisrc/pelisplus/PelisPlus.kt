package eu.kanade.tachiyomi.multisrc.pelisplus

import androidx.preference.ListPreference
import androidx.preference.PreferenceScreen
import aniyomi.lib.serverresolver.ServerVideoResolver
import aniyomi.lib.universalextractor.UniversalExtractor
import eu.kanade.tachiyomi.animesource.ConfigurableAnimeSource
import eu.kanade.tachiyomi.animesource.model.Video
import keiyoushi.utils.ParsedAnimeHttpLegacySource
import keiyoushi.utils.getPreferencesLazy
import kotlinx.serialization.json.Json
import org.jsoup.nodes.Element
import uy.kohesive.injekt.injectLazy

abstract class PelisPlus :
    ParsedAnimeHttpLegacySource(),
    ConfigurableAnimeSource {

    override val supportsLatest = false

    protected val json: Json by injectLazy()

    val preferences by getPreferencesLazy()

    /*--------------------------------Video extractors------------------------------------*/
    private val videoResolver by lazy { ServerVideoResolver(client, headers) }
    private val universalExtractor by lazy { UniversalExtractor(client) }

    /**
     * Don't run this in parallel since [UniversalExtractor] uses Webview doesn't support multi-thread.
     */
    suspend fun serverVideoResolver(url: String, prefix: String = "", serverName: String? = ""): List<Video> {
        return videoResolver.resolve(url, prefix, serverName)
            ?: universalExtractor.videosFromUrl(url, headers, prefix = "$prefix ")
    }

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

    override fun setupPreferenceScreen(screen: PreferenceScreen) {
        ListPreference(screen.context).apply {
            key = PREF_SERVER_KEY
            title = "Preferred server"
            entries = SERVER_LIST
            entryValues = SERVER_LIST
            setDefaultValue(PREF_SERVER_DEFAULT)
            summary = "%s"
        }.also(screen::addPreference)

        ListPreference(screen.context).apply {
            key = PREF_QUALITY_KEY
            title = "Preferred quality"
            entries = QUALITY_LIST
            entryValues = QUALITY_LIST
            setDefaultValue(PREF_QUALITY_DEFAULT)
            summary = "%s"
        }.also(screen::addPreference)
    }

    companion object {
        val REGEX_LINK = """https?://(www\.)?[-a-zA-Z0-9@:%._+~#=]{1,256}\.[a-zA-Z0-9()]{1,6}\b([-a-zA-Z0-9()@:%_+.~#?&/=]*)""".toRegex()

        const val PREF_SERVER_KEY = "preferred_server"
        const val PREF_SERVER_DEFAULT = "VidHide"
        val SERVER_LIST = arrayOf(
            "YourUpload", "BurstCloud", "Voe", "Mp4Upload", "Doodstream",
            "Upload", "Upstream", "StreamTape", "Amazon",
            "Fastream", "Filemoon", "StreamWish", "Okru", "Streamlare",
            "VidGuard", "VidHide", "StreamHide", "Tomatomatela",
        )

        const val PREF_QUALITY_KEY = "preferred_quality"
        const val PREF_QUALITY_DEFAULT = "1080"
        val QUALITY_LIST = arrayOf("1080", "720", "480", "360")
    }

    fun fetchUrls(text: String?): List<String> {
        if (text.isNullOrEmpty()) {
            return listOf()
        }
        return REGEX_LINK.findAll(text).map { it.value.trim().removeSurrounding("\"") }.toList()
    }

    fun String.getLang(): String = when {
        arrayOf("0", "lat").any(this) -> "[LAT]"
        arrayOf("1", "cast").any(this) -> "[CAST]"
        arrayOf("2", "eng", "sub").any(this) -> "[SUB]"
        else -> ""
    }

    private fun Array<String>.any(url: String): Boolean = this.any { url.contains(it, ignoreCase = true) }

    override fun latestUpdatesNextPageSelector() = throw UnsupportedOperationException()
    override fun latestUpdatesFromElement(element: Element) = throw UnsupportedOperationException()
    override fun latestUpdatesRequest(page: Int) = throw UnsupportedOperationException()
    override fun latestUpdatesSelector() = throw UnsupportedOperationException()

    override fun searchAnimeFromElement(element: Element) = popularAnimeFromElement(element)
    override fun searchAnimeNextPageSelector() = popularAnimeNextPageSelector()
    override fun searchAnimeSelector() = popularAnimeSelector()

    override fun episodeListSelector() = throw UnsupportedOperationException()
    override fun episodeFromElement(element: Element) = throw UnsupportedOperationException()

    override fun videoListSelector() = throw UnsupportedOperationException()
    override fun videoFromElement(element: Element) = throw UnsupportedOperationException()
}
