package eu.kanade.tachiyomi.animeextension.es.animeytes

import android.content.SharedPreferences
import androidx.preference.ListPreference
import androidx.preference.PreferenceScreen
import aniyomi.lib.burstcloudextractor.BurstCloudExtractor
import aniyomi.lib.filemoonextractor.FilemoonExtractor
import aniyomi.lib.megaextractor.MegaExtractor
import aniyomi.lib.okruextractor.OkruExtractor
import aniyomi.lib.universalextractor.UniversalExtractor
import aniyomi.lib.youruploadextractor.YourUploadExtractor
import eu.kanade.tachiyomi.animesource.ConfigurableAnimeSource
import eu.kanade.tachiyomi.animesource.model.AnimeFilterList
import eu.kanade.tachiyomi.animesource.model.AnimesPage
import eu.kanade.tachiyomi.animesource.model.Hoster
import eu.kanade.tachiyomi.animesource.model.SAnime
import eu.kanade.tachiyomi.animesource.model.SEpisode
import eu.kanade.tachiyomi.animesource.model.Video
import eu.kanade.tachiyomi.animesource.online.AnimeHttpSource
import eu.kanade.tachiyomi.network.GET
import keiyoushi.annotation.Source
import keiyoushi.utils.bodyString
import keiyoushi.utils.getPreferencesLazy
import keiyoushi.utils.parseAs
import keiyoushi.utils.toJsonString
import keiyoushi.utils.tryParse
import keiyoushi.utils.useAsJsoup
import kotlinx.serialization.Serializable
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Request
import okhttp3.Response
import org.jsoup.Jsoup
import org.jsoup.nodes.Element
import java.text.SimpleDateFormat
import java.util.Locale

/**
 * AnimeYT, the Spanish anime site.
 *
 * The old domain (animeyt.es) now 301s to a parked domain, so the source points at
 * animeyt.cc, which serves the same catalogue with Spanish and Latin American subtitles.
 * The site also moved away from the AnimeStream theme, so the catalogue, details,
 * episodes and players are parsed here directly.
 */
@Source
abstract class AnimeYTES :
    AnimeHttpSource(),
    ConfigurableAnimeSource {

    override val supportsLatest = true

    private val preferences: SharedPreferences by getPreferencesLazy()

    companion object {
        private const val PREF_QUALITY_KEY = "preferred_quality"
        private const val PREF_QUALITY_DEFAULT = "1080"
        private val QUALITY_LIST = arrayOf("1080", "720", "480", "360")

        private const val PREF_SERVER_KEY = "preferred_server"
        private const val PREF_SERVER_DEFAULT = "Moon"
        private val SERVER_LIST = arrayOf("Moon", "Omega", "MEGA", "OK", "Alpha", "Your", "Byse", "Abyss", "Epsilon", "Mail")

        private val MEGA_HOSTS = setOf("mega.nz", "mega.co.nz")
        private const val MYTSUMI_HOST = "mytsumi"

        private val QUALITY_REGEX = Regex("""(\d+)p""")
        private val SOURCE_BUTTON_REGEX = Regex("""<button\b[^>]*\bdata-source-index="(\d+)"[^>]*\bdata-source-label="([^"]*)"[^>]*>""")
        private val SOURCE_TEMPLATE_REGEX = Regex("""<template\b[^>]*\bdata-source-template="(\d+)"[^>]*>(.*?)</template>""", RegexOption.DOT_MATCHES_ALL)
        private val DATE_FORMAT = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ssXXX", Locale.ROOT)
        private val EPISODE_NUMBER_REGEX = Regex("""(\d+(?:\.\d+)?)""")
        private val PUBLISHED_REGEX = Regex("""(\d+) publicados""")

        private const val EPISODES_PER_BLOCK = 50
    }

    // ============================== Catalogue ==============================
    private fun catalogueUrl(page: Int, order: String): String = if (page == 1) "$baseUrl/tv/?orden=$order" else "$baseUrl/tv/page/$page/?orden=$order"

    override fun popularAnimeRequest(page: Int): Request = GET(catalogueUrl(page, "popularidad"), headers)

    override fun popularAnimeParse(response: Response): AnimesPage = animeListParse(response)

    override fun latestUpdatesRequest(page: Int): Request = GET(catalogueUrl(page, "actualizados"), headers)

    override fun latestUpdatesParse(response: Response): AnimesPage = animeListParse(response)

    override fun searchAnimeRequest(page: Int, query: String, filters: AnimeFilterList): Request {
        val base = "$baseUrl/".toHttpUrlOrNull() ?: return GET(baseUrl, headers)
        val url = base.newBuilder()
            .apply {
                if (page > 1) addPathSegment("page").addPathSegment(page.toString())
                addQueryParameter("s", query.trim())
            }
            .build()
        return GET(url.toString(), headers)
    }

    override fun searchAnimeParse(response: Response): AnimesPage = animeListParse(response)

    private fun animeListParse(response: Response): AnimesPage {
        val document = response.useAsJsoup()
        val animeList = document.select("article.aniyt-anime-card").mapNotNull { element ->
            val link = element.selectFirst("h3 a[href]") ?: element.selectFirst("a.aniyt-anime-poster[href]")
                ?: return@mapNotNull null
            val image = element.selectFirst("img") ?: return@mapNotNull null
            SAnime.create().apply {
                setUrlWithoutDomain(link.attr("abs:href"))
                title = link.text().trim().ifBlank { image.attr("alt").trim() }
                thumbnail_url = image.attr("abs:data-src").ifBlank { image.attr("abs:src") }
            }
        }
        val hasNextPage = document.selectFirst(".aniyt-pagination a.next") != null
        return AnimesPage(animeList, hasNextPage)
    }

    // =============================== Details ===============================
    override fun animeDetailsRequest(anime: SAnime): Request = GET(baseUrl + anime.url, headers)

    override fun animeDetailsParse(response: Response): SAnime = SAnime.create().apply {
        val document = response.useAsJsoup()
        setUrlWithoutDomain(response.request.url.toString())
        title = document.selectFirst("h1.aniyt-series-title-line")?.text()?.trim()
            ?: document.selectFirst("h1")?.text()?.trim()
            ?: return@apply
        description = document.selectFirst(".aniyt-detail-synopsis")?.text()
        genre = document.selectFirst(".abismo-anime-meta-rail .is-genres")?.text()
            ?.split("·")
            ?.map { it.trim() }
            ?.filter { it.isNotBlank() }
            ?.joinToString()
        thumbnail_url = document.selectFirst(".aniyt-detail-poster img")?.let { image ->
            image.attr("abs:data-src").ifBlank { image.attr("abs:src") }
        }
        status = when {
            document.selectFirst(".abismo-anime-meta-rail .is-status")?.text()?.contains("Finalizado") == true -> SAnime.COMPLETED
            document.selectFirst(".abismo-anime-meta-rail .is-status")?.text()?.contains("En emisión") == true -> SAnime.ONGOING
            else -> SAnime.UNKNOWN
        }
    }

    override fun seasonListParse(response: Response): List<SAnime> = throw UnsupportedOperationException()

    // ============================== Episodes ==============================
    override fun episodeListRequest(anime: SAnime): Request = GET(baseUrl + anime.url, headers)

    override fun episodeListParse(response: Response): List<SEpisode> {
        val document = response.useAsJsoup()
        val episodes = document.select("article.aniyt-episode-card").mapNotNull { it.toEpisode() }
            .associateBy { it.url }
            .toMutableMap()

        // Long series only render the block with the newest episodes (Black Clover shows 20
        // of 170), so the rest are requested from the episode-browser endpoint.
        val browser = document.selectFirst("[data-abismo-episode-browser]")
        val animeId = browser?.attr("data-anime-id").orEmpty()
        val blocks = browser?.attr("data-blocks")?.toIntOrNull() ?: 1
        val published = browser?.text()?.let { PUBLISHED_REGEX.find(it)?.groupValues?.get(1)?.toIntOrNull() }
            ?: episodes.size

        if (animeId.isNotBlank() && blocks > 1 && published > episodes.size) {
            val renderedBlock = (episodes.values.maxOfOrNull { it.episode_number } ?: 0F)
                .toInt().let { if (it <= 0) -1 else (it - 1) / EPISODES_PER_BLOCK }
            for (block in 0 until blocks) {
                if (block == renderedBlock) continue
                fetchEpisodeBlock(animeId, block).forEach { episodes[it.url] = it }
            }
        }

        return episodes.values.sortedByDescending { it.episode_number }
    }

    private fun fetchEpisodeBlock(animeId: String, block: Int): List<SEpisode> {
        val base = "$baseUrl/wp-json/aniyt/v1/anime-episode-browser".toHttpUrlOrNull() ?: return emptyList()
        val url = base.newBuilder()
            .addQueryParameter("anime_id", animeId)
            .addQueryParameter("block", block.toString())
            .build()
        val json = runCatching {
            client.newCall(GET(url.toString(), headers)).execute().bodyString()
        }.getOrNull() ?: return emptyList()
        val html = runCatching { json.parseAs<EpisodeBlock>().html }.getOrNull() ?: return emptyList()
        return Jsoup.parse(html, baseUrl).select("article.aniyt-episode-card").mapNotNull { it.toEpisode() }
    }

    private fun Element.toEpisode(): SEpisode? {
        val link = selectFirst("a.aniyt-episode-media[href]") ?: return null
        val href = link.attr("abs:href").takeIf { it.startsWith("http") } ?: return null
        val code = selectFirst("span.aniyt-card-code")?.text()?.trim().orEmpty()
        val title = selectFirst("h3.aniyt-episode-card-title")?.text()?.trim().orEmpty()
        return SEpisode.create().apply {
            setUrlWithoutDomain(href)
            name = listOf(code, title).filter { it.isNotBlank() }.joinToString(" - ").ifBlank { "Episodio" }
            episode_number = EPISODE_NUMBER_REGEX.find(code)?.value?.toFloatOrNull() ?: 0F
            date_upload = DATE_FORMAT.tryParse(selectFirst("time[datetime]")?.attr("datetime"))
        }
    }

    // ============================== Hosters ===============================
    override fun hosterListRequest(episode: SEpisode): Request = GET(baseUrl + episode.url, headers)

    override fun hosterListParse(response: Response): List<Hoster> {
        val pageUrl = response.request.url.toString()
        val body = response.bodyString()
        val document = Jsoup.parse(body, pageUrl)
        val labels = SOURCE_BUTTON_REGEX.findAll(body).associate {
            it.groupValues[1] to it.groupValues[2]
        }

        // Newer episodes keep every source in a template. Parse the raw blocks because one
        // unclosed iframe in the site's HTML can hide the following buttons from Jsoup.
        val templateEmbeds = SOURCE_TEMPLATE_REGEX.findAll(body).mapNotNull { match ->
            val fragment = Jsoup.parse(match.groupValues[2], pageUrl)
            val url = fragment.selectFirst("iframe")?.embedUrl() ?: return@mapNotNull null
            url to labels[match.groupValues[1]].orEmpty()
        }
        val stageEmbeds = document.select(".aniyt-player-stage iframe").mapNotNull { iframe ->
            iframe.embedUrl()?.let { it to "" }
        }

        return (templateEmbeds + stageEmbeds)
            .distinctBy { it.first }
            .flatMap { (url, name) -> hostersFromEmbed(url, pageUrl, name) }
            .distinctBy { it.hosterUrl }
            .toList()
    }

    private fun Element.embedUrl(): String? {
        val url = attr("abs:data-src").ifBlank { attr("abs:src") }
            .let { if (it.startsWith("//")) "https:$it" else it }
        return url.takeIf { it.startsWith("http") }
    }

    private fun hostersFromEmbed(embed: String, referer: String, sourceName: String = ""): List<Hoster> {
        val host = embed.toHttpUrlOrNull()?.host?.lowercase(Locale.ROOT).orEmpty()
        if (MYTSUMI_HOST !in host) {
            // Some episodes embed the hoster directly instead of going through Mytsumi.
            val name = sourceName.ifBlank {
                host.removePrefix("www.").substringBefore('.')
                    .replaceFirstChar { it.uppercase(Locale.ROOT) }
            }.ifBlank { "Servidor" }
            return listOf(
                Hoster(
                    hosterUrl = embed,
                    hosterName = name,
                    internalData = HosterData("iframe").toJsonString(),
                ),
            )
        }

        // The container only lists its servers when opened directly (`open=1`).
        val openUrl = embed.toHttpUrlOrNull()?.newBuilder()
            ?.setQueryParameter("open", "1")
            ?.build()?.toString() ?: return emptyList()
        val playerHeaders = headers.newBuilder().set("Referer", referer).build()
        val html = runCatching {
            client.newCall(GET(openUrl, playerHeaders)).execute().bodyString()
        }.getOrNull() ?: return emptyList()

        val player = Jsoup.parse(html, openUrl)
        return player.select("button.mytsumi-tab[data-player-url]").mapNotNull { tab ->
            val url = tab.attr("data-player-url").takeIf { it.startsWith("http") } ?: return@mapNotNull null
            val name = tab.attr("data-player-label").ifBlank {
                tab.selectFirst(".mytsumi-tab-name")?.text().orEmpty()
            }.ifBlank { "Servidor" }
            val quality = tab.attr("title").substringAfterLast("·").trim()
            Hoster(
                hosterUrl = url,
                hosterName = if (quality.isNotBlank()) "$name $quality" else name,
                internalData = HosterData(tab.attr("data-player-kind")).toJsonString(),
            )
        }
    }

    // =============================== Videos ===============================
    private val okruExtractor by lazy { OkruExtractor(client, headers) }
    private val megaExtractor by lazy { MegaExtractor(client, headers) }
    private val filemoonExtractor by lazy { FilemoonExtractor(client) }
    private val yourUploadExtractor by lazy { YourUploadExtractor(client) }
    private val burstCloudExtractor by lazy { BurstCloudExtractor(client) }
    private val universalExtractor by lazy { UniversalExtractor(client) }

    override suspend fun getVideoList(hoster: Hoster): List<Video> {
        val url = hoster.hosterUrl
        val name = hoster.hosterName
        val host = url.toHttpUrlOrNull()?.host?.lowercase(Locale.ROOT).orEmpty()
        val kind = runCatching { hoster.internalData.parseAs<HosterData>().kind }.getOrNull()
        return when {
            kind == "video" -> listOf(Video(videoUrl = url, videoTitle = name, headers = headers))
            host == "ok.ru" || host.endsWith(".ok.ru") -> okruExtractor.videosFromUrl(url, "$name ")
            host in MEGA_HOSTS -> megaExtractor.videosFromUrl(url, "$name ")
            "filemoon" in host || "bysesukior" in host -> filemoonExtractor.videosFromUrl(url, "$name ", headers)
            "yourupload" in host -> yourUploadExtractor.videoFromUrl(url, headers, name = name)
            "burstcloud" in host -> burstCloudExtractor.videoFromUrl(url, headers, name = name)
            else -> universalExtractor.videosFromUrl(url, headers, prefix = "$name ")
        }.sortVideos()
    }

    override fun List<Video>.sortVideos(): List<Video> {
        val quality = preferences.getString(PREF_QUALITY_KEY, PREF_QUALITY_DEFAULT)!!
        val server = preferences.getString(PREF_SERVER_KEY, PREF_SERVER_DEFAULT)!!
        return sortedWith(
            compareByDescending<Video> { it.videoTitle.contains(server, true) }
                .thenByDescending { it.videoTitle.contains(quality, true) }
                .thenByDescending { QUALITY_REGEX.find(it.videoTitle)?.groupValues?.get(1)?.toIntOrNull() ?: 0 },
        )
    }

    override fun setupPreferenceScreen(screen: PreferenceScreen) {
        ListPreference(screen.context).apply {
            key = PREF_QUALITY_KEY
            title = "Preferred quality"
            entries = QUALITY_LIST
            entryValues = QUALITY_LIST
            setDefaultValue(PREF_QUALITY_DEFAULT)
            summary = "%s"
        }.also(screen::addPreference)

        ListPreference(screen.context).apply {
            key = PREF_SERVER_KEY
            title = "Preferred server"
            entries = SERVER_LIST
            entryValues = SERVER_LIST
            setDefaultValue(PREF_SERVER_DEFAULT)
            summary = "%s"
        }.also(screen::addPreference)
    }

    @Serializable
    private class HosterData(val kind: String = "")

    @Serializable
    private class EpisodeBlock(val html: String = "")
}
