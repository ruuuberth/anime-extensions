package eu.kanade.tachiyomi.animeextension.all.animexin

import android.content.SharedPreferences
import androidx.preference.PreferenceScreen
import aniyomi.lib.dailymotionextractor.DailymotionExtractor
import aniyomi.lib.doodextractor.DoodExtractor
import aniyomi.lib.gdriveplayerextractor.GdrivePlayerExtractor
import aniyomi.lib.megaextractor.MegaExtractor
import aniyomi.lib.okruextractor.OkruExtractor
import aniyomi.lib.rumbleextractor.RumbleExtractor
import eu.kanade.tachiyomi.animeextension.all.animexin.extractors.DtubeExtractor
import eu.kanade.tachiyomi.animeextension.all.animexin.extractors.VidstreamingExtractor
import eu.kanade.tachiyomi.animeextension.all.animexin.extractors.YouTubeExtractor
import eu.kanade.tachiyomi.animesource.model.Video
import eu.kanade.tachiyomi.multisrc.animestream.AnimeStream
import keiyoushi.annotation.Source
import keiyoushi.utils.addListPreference
import keiyoushi.utils.addSetPreference
import keiyoushi.utils.delegate
import org.jsoup.nodes.Document

@Source
abstract class AnimeXin : AnimeStream() {
    // =========================== Anime Details ============================
    override fun getAnimeDescription(document: Document): String? {
        val description = super.getAnimeDescription(document) ?: return null
        val englishIdx = description.indexOf("English", ignoreCase = true)
        val indonesiaIdx = description.indexOf("Indonesia", ignoreCase = true)

        return if (englishIdx != -1 && indonesiaIdx != -1 && englishIdx < indonesiaIdx) {
            val isIndo = preferences.langPref == "Indonesia"
            val result = if (isIndo) {
                description.substring(indonesiaIdx + "Indonesia".length)
            } else {
                description.substring(englishIdx + "English".length, indonesiaIdx)
            }
            result.trim().removePrefix(":").trim()
        } else {
            description
        }
    }

    // ============================ Video Links =============================
    private val dailymotionExtractor by lazy { DailymotionExtractor(client, headers) }
    private val doodExtractor by lazy { DoodExtractor(client) }
    private val dtubeExtractor by lazy { DtubeExtractor(client, headers) }
    private val gdrivePlayerExtractor by lazy { GdrivePlayerExtractor(client) }
    private val megaExtractor by lazy { MegaExtractor(client, headers) }
    private val okruExtractor by lazy { OkruExtractor(client) }
    private val rumbleExtractor by lazy { RumbleExtractor(client, headers) }
    private val vidstreamingExtractor by lazy { VidstreamingExtractor(client) }
    private val youTubeExtractor by lazy { YouTubeExtractor(client) }

    private val hosters = AnimeXinHosters(
        okru = HosterVideos { url, name -> okruExtractor.videosFromUrl(url, "$name - ") },
        dailymotion = HosterVideos { url, name -> dailymotionExtractor.videosFromUrl(url, "$name - ") },
        dood = HosterVideos { url, name -> doodExtractor.videosFromUrl(url, name) },
        gdriveplayer = HosterVideos { url, name ->
            val gdriveHeaders = headersBuilder()
                .add("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,image/avif,image/webp,*/*;q=0.8")
                .add("Referer", "$baseUrl/")
                .build()
            gdrivePlayerExtractor.videosFromUrl(url, name, gdriveHeaders)
        },
        youTube = HosterVideos { url, name -> youTubeExtractor.videosFromUrl(url, "$name - ") },
        vidstreaming = HosterVideos { url, name -> vidstreamingExtractor.videosFromUrl(url, "$name - ") },
        rumble = HosterVideos { url, name -> rumbleExtractor.videosFromUrl(url, "$name - ") },
        mega = HosterVideos { url, name -> megaExtractor.videosFromUrl(url, "$name - ") },
        dtube = HosterVideos { url, name -> dtubeExtractor.videosFromUrl(url, "$name - ") },
    )

    override suspend fun getVideoList(url: String, name: String): List<Video> = hosters.videos(url, name, preferences.enabledHosters)

    // ============================== Settings ==============================
    override fun setupPreferenceScreen(screen: PreferenceScreen) {
        super.setupPreferenceScreen(screen) // Quality preferences

        screen.addListPreference(
            key = PREF_LANG_KEY,
            title = PREF_LANG_TITLE,
            entries = PREF_LANG_VALUES,
            entryValues = PREF_LANG_VALUES,
            default = PREF_LANG_DEFAULT,
            summary = "%s",
        )

        screen.addSetPreference(
            key = PREF_HOSTER_KEY,
            title = "Enable/Disable Hosts",
            summary = "",
            entries = HOSTER_NAMES,
            entryValues = HOSTER_ENTRY_VALUES,
            default = PREF_HOSTER_DEFAULT,
        )
    }

    private val SharedPreferences.langPref by preferences.delegate(PREF_LANG_KEY, PREF_LANG_DEFAULT)
    private val SharedPreferences.enabledHosters by preferences.delegate(PREF_HOSTER_KEY, PREF_HOSTER_DEFAULT)

    // ============================= Utilities ==============================
    override fun List<Video>.sortVideos(): List<Video> {
        val quality = preferences.videoSortPref
        val language = preferences.langPref

        return sortedWith(
            compareBy(
                { it.videoTitle.contains(quality) },
                { it.videoTitle.contains(language, true) },
            ),
        ).reversed()
    }

    companion object {
        private const val PREF_LANG_KEY = "preferred_language"
        private const val PREF_LANG_TITLE = "Preferred Video Language"
        private const val PREF_LANG_DEFAULT = "All Sub"
        private val PREF_LANG_VALUES = listOf(
            "All Sub", "Arabic", "English", "German", "Indonesia", "Italian",
            "Polish", "Portuguese", "Spanish", "Thai", "Turkish",
        )

        private const val PREF_HOSTER_KEY = "hoster_selection"
        internal val HOSTER_NAMES = listOf("Ok.ru", "Dailymotion", "Dood", "Gdriveplayer", "YouTube", "Vidstreaming", "Rumble", "Mega", "Dtube")
        internal val HOSTER_ENTRY_VALUES = HOSTER_NAMES.map { it.lowercase() }
        private val PREF_HOSTER_DEFAULT = HOSTER_NAMES.map { it.lowercase() }.toSet()
    }
}
