package eu.kanade.tachiyomi.animeextension.es.animemovil

import androidx.preference.ListPreference
import androidx.preference.PreferenceScreen
import aniyomi.lib.megaextractor.MegaExtractor
import aniyomi.lib.mp4uploadextractor.Mp4uploadExtractor
import aniyomi.lib.streamwishextractor.StreamWishExtractor
import aniyomi.lib.universalextractor.UniversalExtractor
import aniyomi.lib.vidhideextractor.VidHideExtractor
import aniyomi.lib.voeextractor.VoeExtractor
import aniyomi.lib.youruploadextractor.YourUploadExtractor
import eu.kanade.tachiyomi.animeextension.es.animemovil.TvanimeParsing.ServerInfo
import eu.kanade.tachiyomi.animesource.ConfigurableAnimeSource
import eu.kanade.tachiyomi.animesource.model.AnimeFilter
import eu.kanade.tachiyomi.animesource.model.AnimeFilterList
import eu.kanade.tachiyomi.animesource.model.AnimesPage
import eu.kanade.tachiyomi.animesource.model.SAnime
import eu.kanade.tachiyomi.animesource.model.SEpisode
import eu.kanade.tachiyomi.animesource.model.Video
import eu.kanade.tachiyomi.network.GET
import eu.kanade.tachiyomi.util.asJsoup
import keiyoushi.annotation.Source
import keiyoushi.utils.AnimeHttpLegacySource
import keiyoushi.utils.firstInstanceOrNull
import keiyoushi.utils.getPreferencesLazy
import keiyoushi.utils.parallelCatchingFlatMapBlocking
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Request
import okhttp3.Response
import java.io.IOException
import java.net.URLEncoder
import java.util.Locale

@Source
abstract class AnimeMovil :
    AnimeHttpLegacySource(),
    ConfigurableAnimeSource {

    override val supportsLatest = false

    private val preferences by getPreferencesLazy()

    companion object {
        private const val PREF_QUALITY_KEY = "preferred_quality"
        private const val PREF_QUALITY_DEFAULT = "1080"
        private val QUALITY_LIST = arrayOf("1080", "720", "480", "360")

        private const val PREF_SERVER_KEY = "preferred_server"
        private const val PREF_SERVER_DEFAULT = "VIP"
        private val SERVER_LIST = arrayOf(
            "VIP",
            "Mega",
            "Voe",
            "MP4Upload",
            "StreamWish",
            "YourUpload",
            "VidHide",
        )
    }

    private val megaExtractor by lazy { MegaExtractor(client, headers) }
    private val mp4uploadExtractor by lazy { Mp4uploadExtractor(client) }
    private val streamWishExtractor by lazy { StreamWishExtractor(client, headers) }
    private val vidHideExtractor by lazy { VidHideExtractor(client, headers) }
    private val voeExtractor by lazy { VoeExtractor(client, headers) }
    private val yourUploadExtractor by lazy { YourUploadExtractor(client) }
    private val universalExtractor by lazy { UniversalExtractor(client) }

    override fun popularAnimeRequest(page: Int) = GET("$baseUrl/directorio?page=$page", headers)

    override fun popularAnimeParse(response: Response): AnimesPage {
        val document = response.asJsoup()
        val currentPage = response.request.url.queryParameter("page")?.toIntOrNull() ?: 1
        val animeList = TvanimeParsing.catalogItems(document).map { item ->
            SAnime.create().apply {
                setUrlWithoutDomain(item.url)
                title = item.title
                thumbnail_url = item.thumbnailUrl
                status = mapStatus(item.status)
            }
        }
        return AnimesPage(animeList, TvanimeParsing.hasNextCatalogPage(document, currentPage))
    }

    override fun latestUpdatesRequest(page: Int) = popularAnimeRequest(page)

    override fun latestUpdatesParse(response: Response) = popularAnimeParse(response)

    override fun searchAnimeRequest(page: Int, query: String, filters: AnimeFilterList): Request {
        val filterList = if (filters.isEmpty()) getFilterList() else filters
        val genreFilter = filterList.firstInstanceOrNull<GenreFilter>()
        val statusFilter = filterList.firstInstanceOrNull<StatusFilter>()
        val typeFilter = filterList.firstInstanceOrNull<TypeFilter>()

        val params = HashMap<String, String>()
        if (genreFilter != null && genreFilter.state != 0) {
            params["genre"] = genreFilter.toUriPart()
        }
        if (statusFilter != null && statusFilter.state != 0) {
            params["status"] = statusFilter.toUriPart()
        }
        if (typeFilter != null && typeFilter.state != 0) {
            params["type"] = typeFilter.toUriPart()
        }
        params["page"] = "$page"

        return if (query.isNotBlank()) {
            GET("$baseUrl/directorio?page=$page&q=$query", headers)
        } else {
            GET("$baseUrl/directorio?${urlEncodeUTF8(params)}", headers)
        }
    }

    override fun searchAnimeParse(response: Response) = popularAnimeParse(response)

    override fun animeDetailsParse(response: Response): SAnime {
        val info = TvanimeParsing.animeInfo(response.asJsoup())
        return SAnime.create().apply {
            title = info.title
            description = info.description
            thumbnail_url = info.thumbnailUrl
            genre = info.genre
            status = mapStatus(info.status)
        }
    }

    override fun episodeListParse(response: Response): List<SEpisode> {
        val document = response.asJsoup()
        val cards = TvanimeParsing.episodeCards(document).toMutableList()
        val slug = TvanimeParsing.episodeSlug(document)
        val total = TvanimeParsing.episodeTotal(document)
        if (slug != null && total != null && cards.isNotEmpty() && total > cards.size) {
            val lastPage = (total + cards.size - 1) / cards.size
            val ajaxHeaders = headers.newBuilder().add("X-Requested-With", "XMLHttpRequest").build()
            for (page in 2..lastPage) {
                val request = GET("$baseUrl/anime/$slug/episodes/$page", ajaxHeaders)
                val response = client.newCall(request).execute()
                if (!response.isSuccessful) throw IOException("Unexpected code ${response.code}")
                cards += TvanimeParsing.episodeCards(response.asJsoup())
            }
        }
        return cards.mapIndexed { idx, card ->
            SEpisode.create().apply {
                setUrlWithoutDomain(card.url)
                name = card.name
                episode_number = card.number ?: (idx + 1).toFloat()
            }
        }
    }

    override fun videoListParse(response: Response): List<Video> {
        val document = response.asJsoup()
        return TvanimeParsing.serverButtons(document).parallelCatchingFlatMapBlocking { server ->
            serverVideoResolver(server)
        }
    }

    private suspend fun serverVideoResolver(server: ServerInfo): List<Video> {
        val host = server.url.toHttpUrlOrNull()?.host.orEmpty().lowercase(Locale.ROOT)
        return when {
            server.provider == "vip" || host.contains("dotanborito") -> {
                listOf(Video(videoUrl = server.url, videoTitle = "${server.name}:HLS"))
            }

            host.contains("mega.nz") || host.contains("mega.co.nz") -> {
                megaExtractor.videosFromUrl(server.url)
            }

            host.contains("voe") -> {
                voeExtractor.videosFromUrl(server.url)
            }

            host.contains("mp4upload") -> {
                mp4uploadExtractor.videosFromUrl(server.url, headers)
            }

            host.contains("wish") || host.contains("ghbrisk") -> {
                streamWishExtractor.videosFromUrl(server.url, videoNameGen = { "${server.name}:$it" })
            }

            host.contains("yourupload") -> {
                yourUploadExtractor.videoFromUrl(server.url, headers = headers)
            }

            host.contains("vidhide") || host.contains("ryderjet") -> {
                vidHideExtractor.videosFromUrl(server.url, videoNameGen = { "${server.name}:$it" })
            }

            else -> {
                universalExtractor.videosFromUrl(server.url, headers)
            }
        }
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

    override fun getFilterList(): AnimeFilterList = AnimeFilterList(
        AnimeFilter.Header("La busqueda por texto ignora el filtro"),
        GenreFilter(),
        TypeFilter(),
        StatusFilter(),
    )

    private fun mapStatus(status: String): Int = when (status) {
        "Finalizado" -> SAnime.COMPLETED
        "En emisión" -> SAnime.ONGOING
        else -> SAnime.UNKNOWN
    }

    private class GenreFilter :
        UriPartFilter(
            "Géneros",
            arrayOf(
                Pair("Seleccionar", ""),
                Pair("3D", "3d"),
                Pair("Acción", "accion"),
                Pair("Ahegao", "ahegao"),
                Pair("Anal", "anal"),
                Pair("Antropomórfico", "antropomorfico"),
                Pair("Artes Marciales", "artes-marciales"),
                Pair("Aventura", "aventura"),
                Pair("Bondage", "bondage"),
                Pair("Carreras", "carreras"),
                Pair("Casadas", "casadas"),
                Pair("Chikan", "chikan"),
                Pair("Ciencia Ficción", "ciencia-ficcion"),
                Pair("Comedia", "comedia"),
                Pair("Deportes", "deportes"),
                Pair("Detectives", "detectives"),
                Pair("Drama", "drama"),
                Pair("Ecchi", "ecchi"),
                Pair("Elenco Adulto", "elenco-adulto"),
                Pair("Elfas", "elfas"),
                Pair("Enfermeras", "enfermeras"),
                Pair("Escolares", "escolares"),
                Pair("Espacial", "espacial"),
                Pair("Fantasía", "fantasia"),
                Pair("Futanari", "futanari"),
                Pair("Gal", "gal"),
                Pair("Gore", "gore"),
                Pair("Gourmet", "gourmet"),
                Pair("Hardcore", "hardcore"),
                Pair("Harem", "harem"),
                Pair("Histórico", "historico"),
                Pair("Idols (Hombre)", "idols-hombre"),
                Pair("Idols (Mujer)", "idols-mujer"),
                Pair("Incesto", "incesto"),
                Pair("Infantil", "infantil"),
                Pair("Isekai", "isekai"),
                Pair("Josei", "josei"),
                Pair("Juegos Estrategia", "juegos-estrategia"),
                Pair("Juegos Sexuales", "juegos-sexuales"),
                Pair("Mahou Shoujo", "mahou-shoujo"),
                Pair("Maids", "maids"),
                Pair("Mecha", "mecha"),
                Pair("Milfs", "milfs"),
                Pair("Militar", "militar"),
                Pair("Misterio", "misterio"),
                Pair("Mitología", "mitologia"),
                Pair("Música", "musica"),
                Pair("Netorare", "netorare"),
                Pair("Ninfomania", "ninfomania"),
                Pair("Ninjas", "ninjas"),
                Pair("Orgias", "orgias"),
                Pair("Oyakodon", "oyakodon"),
                Pair("Paizuri", "paizuri"),
                Pair("Parodia", "parodia"),
                Pair("Petit", "petit"),
                Pair("Psicológico", "psicologico"),
                Pair("Recuentos de la Vida", "recuentos-de-la-vida"),
                Pair("Romance", "romance"),
                Pair("Samurai", "samurai"),
                Pair("Seinen", "seinen"),
                Pair("Shota", "shota"),
                Pair("Shoujo", "shoujo"),
                Pair("Shoujo Ai", "shoujo-ai"),
                Pair("Shounen", "shounen"),
                Pair("Shounen Ai", "shounen-ai"),
                Pair("Sobrenatural", "sobrenatural"),
                Pair("Softcore", "softcore"),
                Pair("Succubus", "succubus"),
                Pair("Superpoderes", "superpoderes"),
                Pair("Suspenso", "suspenso"),
                Pair("Teacher", "teacher"),
                Pair("Tentaculos", "tentaculos"),
                Pair("Terror", "terror"),
                Pair("Tetonas", "tetonas"),
                Pair("Threesome", "threesome"),
                Pair("Vampiros", "vampiros"),
                Pair("Vanilla", "vanilla"),
                Pair("Violacion", "violacion"),
                Pair("Virgenes", "virgenes"),
                Pair("Yaoi", "yaoi"),
                Pair("Yuri", "yuri"),
            ),
        )

    private class TypeFilter :
        UriPartFilter(
            "Tipos",
            arrayOf(
                Pair("Seleccionar", ""),
                Pair("Especial", "Especial"),
                Pair("ONA", "ONA"),
                Pair("OVA", "OVA"),
                Pair("Película", "Película"),
                Pair("TV Anime", "TV Anime"),
            ),
        )

    private class StatusFilter :
        UriPartFilter(
            "Estados",
            arrayOf(
                Pair("Seleccionar", ""),
                Pair("Finalizado", "finished"),
                Pair("En emisión", "airing"),
                Pair("Próximamente", "upcoming"),
            ),
        )

    private open class UriPartFilter(displayName: String, val vals: Array<Pair<String, String>>) : AnimeFilter.Select<String>(displayName, vals.map { it.first }.toTypedArray()) {
        fun toUriPart() = vals[state].second
    }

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

    private fun urlEncodeUTF8(s: String?): String? = URLEncoder.encode(s, "UTF-8")

    private fun urlEncodeUTF8(map: Map<*, *>): String {
        val sb = StringBuilder()
        for ((key, value) in map) {
            if (sb.isNotEmpty()) {
                sb.append("&")
            }
            sb.append(String.format("%s=%s", urlEncodeUTF8(key.toString()), urlEncodeUTF8(value.toString())))
        }
        return sb.toString()
    }
}
