package eu.kanade.tachiyomi.animeextension.ar.donghuarabic

import android.util.Log
import aniyomi.lib.dailymotionextractor.DailymotionExtractor
import aniyomi.lib.doodextractor.DoodExtractor
import aniyomi.lib.okruextractor.OkruExtractor
import aniyomi.lib.playlistutils.PlaylistUtils
import aniyomi.lib.rumbleextractor.RumbleExtractor
import aniyomi.lib.streamtapeextractor.StreamTapeExtractor
import eu.kanade.tachiyomi.animesource.model.AnimeFilterList
import eu.kanade.tachiyomi.animesource.model.AnimesPage
import eu.kanade.tachiyomi.animesource.model.Hoster
import eu.kanade.tachiyomi.animesource.model.SAnime
import eu.kanade.tachiyomi.animesource.model.SEpisode
import eu.kanade.tachiyomi.animesource.model.Video
import keiyoushi.network.get
import keiyoushi.network.post
import keiyoushi.utils.Source
import keiyoushi.utils.bodyString
import keiyoushi.utils.parseAs
import keiyoushi.utils.toJsonRequestBody
import kotlinx.coroutines.async
import kotlinx.coroutines.supervisorScope
import kotlinx.serialization.json.Json
import okhttp3.Headers
import okhttp3.HttpUrl.Companion.toHttpUrl

@keiyoushi.annotation.Source
abstract class DonghuaArabic : Source() {

    override val supportsLatest = true

    override fun getFilterList(): AnimeFilterList = DonghuaArabicFilters.FILTER_LIST

    override val json = Json { ignoreUnknownKeys = true }

    private val supabaseHeaders: Headers by lazy {
        headers.newBuilder()
            .add("apikey", SUPABASE_KEY)
            .add("Authorization", "Bearer $SUPABASE_KEY")
            .add("Accept", "application/json")
            .build()
    }

    private val dailymotionExtractor by lazy { DailymotionExtractor(client, headers) }
    private val doodExtractor by lazy { DoodExtractor(client) }
    private val okruExtractor by lazy { OkruExtractor(client, headers) }
    private val playlistUtils by lazy { PlaylistUtils(client, headers) }
    private val rumbleExtractor by lazy { RumbleExtractor(client, headers) }
    private val streamtapeExtractor by lazy { StreamTapeExtractor(client) }

    override suspend fun getPopularAnime(page: Int): AnimesPage {
        if (page < 1) return AnimesPage(emptyList(), false)
        val offset = (page - 1) * POPULAR_PAGE_SIZE
        val url = supabaseUrl(
            "anime",
            "select" to SELECT_ANIME,
            "is_popular" to "eq.true",
            "is_published" to "eq.true",
            "order" to "rating.desc",
            "limit" to "${POPULAR_PAGE_SIZE + 1}",
            "offset" to "$offset",
        )
        val items = fetchAnimeList(url)
        return AnimesPage(
            items.take(POPULAR_PAGE_SIZE).map { it.toSAnime() },
            items.size > POPULAR_PAGE_SIZE,
        )
    }

    override suspend fun getLatestUpdates(page: Int): AnimesPage {
        val episodesUrl = supabaseUrl(
            "episodes",
            "select" to SELECT_LATEST_EPISODE,
            "show_in_latest_updates" to "eq.true",
            "is_published" to "eq.true",
            "order" to "created_at.desc",
            "limit" to "60",
        )
        val episodes = fetchEpisodeList(episodesUrl)
        if (episodes.isEmpty()) return AnimesPage(emptyList(), false)

        val animeIds = episodes.map { it.animeId }.filter { it.isNotBlank() }.distinct()
        if (animeIds.isEmpty()) return AnimesPage(emptyList(), false)
        val animeUrl = supabaseUrl(
            "anime",
            "select" to SELECT_LATEST_ANIME,
            "id" to "in.(${animeIds.joinToString(",")})",
            "is_published" to "eq.true",
        )
        val animeById = fetchAnimeList(animeUrl).associateBy { it.id }
        val animes = latestUpdateAnimes(episodes, animeById)
        val pageResult = pageSlice(animes, page, LATEST_UPDATES_PAGE_SIZE)
        return AnimesPage(pageResult.items.map { it.toSAnime() }, pageResult.hasNext)
    }

    override suspend fun getSearchAnime(
        page: Int,
        query: String,
        filters: AnimeFilterList,
    ): AnimesPage {
        if (page < 1) return AnimesPage(emptyList(), false)
        val plan = planSearch(query)
        val queryUrls = plan.catalogUrl?.let { listOf(it) }
            ?: listOfNotNull(plan.titleUrl, plan.genreUrl, plan.yearUrl)

        val lists = supervisorScope {
            queryUrls.map { url -> async { fetchAnimeList(url) } }.map { it.await() }
        }

        val params = DonghuaArabicFilters.searchParameters(filters)
        val results = filterAndSortAnime(
            mergeAnimeResults(*lists.toTypedArray()),
            params.status,
            params.genre,
            params.sort,
        )
        val pageResult = pageSlice(results, page, SEARCH_PAGE_SIZE)
        return AnimesPage(pageResult.items.map { it.toSAnime() }, pageResult.hasNext)
    }

    override suspend fun getAnimeDetails(anime: SAnime): SAnime {
        val slug = animeSlug(anime.url)
        val url = supabaseUrl(
            "anime",
            "select" to SELECT_ANIME,
            "slug" to "eq.$slug",
            "is_published" to "eq.true",
            "limit" to "1",
        )
        val details = fetchAnimeList(url).firstOrNull() ?: return anime
        return details.toSAnime().apply { initialized = true }
    }

    override suspend fun getEpisodeList(anime: SAnime): List<SEpisode> {
        val slug = animeSlug(anime.url)
        val animeId = fetchAnimeId(slug) ?: return emptyList()
        val url = supabaseUrl(
            "episodes",
            "select" to SELECT_EPISODE,
            "anime_id" to "eq.$animeId",
            "is_published" to "eq.true",
            "order" to "episode_number.desc.nullslast",
        )
        return fetchEpisodeList(url).map { it.toEpisode(slug) }
    }

    override suspend fun getHosterList(episode: SEpisode): List<Hoster> {
        val route = parseWatchRoute(episode.url)
        val episodeDto = if (route != null) {
            val animeId = fetchAnimeId(route.slug) ?: return emptyList()
            fetchEpisodeForRoute(animeId, route.segment)
        } else if (isUuid(episode.url.trim())) {
            fetchEpisodeById(episode.url.trim())
        } else {
            null
        }
        val episode = episodeDto ?: return emptyList()

        return episode.videoSources.orEmpty().mapNotNull { source ->
            val normalized = normalizeHoster(source.name, source.url) ?: return@mapNotNull null
            Hoster(
                hosterUrl = normalized.url,
                hosterName = source.name.trim().ifEmpty { normalized.provider.displayName },
                internalData = normalized.provider.name,
            )
        }
    }

    override suspend fun getVideoList(hoster: Hoster): List<Video> {
        val provider = runCatching { HosterProvider.valueOf(hoster.internalData.trim()) }.getOrNull()
            ?: detectProvider(hoster.hosterName, hoster.hosterUrl)
        val url = hoster.hosterUrl.trim()
        if (url.isEmpty()) return emptyList()
        val label = hoster.hosterName.trim().ifEmpty { provider.displayName }
        return runCatching {
            when (provider) {
                HosterProvider.DAILYMOTION -> dailymotionExtractor.videosFromUrl(url, prefix = "$label - ")
                HosterProvider.RUMBLE -> rumbleExtractor.videosFromUrl(url, prefix = label)
                HosterProvider.OKRU -> okruExtractor.videosFromUrl(url)
                HosterProvider.ODYSEE -> odyseeVideos(url, label)
                HosterProvider.STREAMTAPE -> streamtapeExtractor.videosFromUrl(url, quality = label)
                HosterProvider.DOOD -> doodExtractor.videosFromUrl(url)
                HosterProvider.BITCHUTE -> bitchuteVideos(url, label)
                HosterProvider.MUX -> playlistUtils.extractFromHls(url, videoNameGen = { "$label $it" })
                HosterProvider.VIDEAS -> videasVideos(url, label)
                HosterProvider.DIRECT -> directVideos(url, label)
                HosterProvider.YOUTUBE,
                HosterProvider.FEMBED,
                HosterProvider.VIDHIDE,
                HosterProvider.SIBNET,
                HosterProvider.UNKNOWN,
                -> emptyList()
            }
        }.onFailure { Log.e(TAG, "Failed to extract videos from provider $provider", it) }.getOrDefault(emptyList())
    }

    override fun getAnimeUrl(anime: SAnime): String {
        val slug = animeSlug(anime.url)
        return if (slug.isEmpty()) baseUrl else "$baseUrl/anime/$slug"
    }

    override fun getEpisodeUrl(episode: SEpisode): String {
        val url = episode.url.trim()
        return when {
            url.startsWith("http://") || url.startsWith("https://") -> url
            url.startsWith("/") -> "$baseUrl$url"
            else -> "$baseUrl/$url"
        }
    }

    private suspend fun fetchAnimeList(url: String): List<AnimeDto> = runCatching {
        client.get(url, supabaseHeaders).bodyString().parseAs<List<AnimeDto>>(json)
    }.onFailure { Log.e(TAG, "Failed to fetch anime list from $url", it) }.getOrDefault(emptyList())

    private suspend fun fetchEpisodeList(url: String): List<EpisodeDto> = runCatching {
        client.get(url, supabaseHeaders).bodyString().parseAs<List<EpisodeDto>>(json)
    }.onFailure { Log.e(TAG, "Failed to fetch episode list from $url", it) }.getOrDefault(emptyList())

    private suspend fun fetchAnimeId(slug: String): String? {
        val url = supabaseUrl(
            "anime",
            "select" to "id",
            "slug" to "eq.$slug",
            "is_published" to "eq.true",
            "limit" to "1",
        )
        return runCatching {
            client.get(url, supabaseHeaders)
                .bodyString()
                .parseAs<List<AnimeIdDto>>(json)
                .firstOrNull()
                ?.id
        }.onFailure { Log.e(TAG, "Failed to fetch anime id from $url", it) }.getOrNull()?.takeIf { it.isNotBlank() }
    }

    private suspend fun fetchEpisodeForRoute(animeId: String, segment: String): EpisodeDto? {
        val url = episodeRouteUrl(animeId, segment) ?: return null
        return fetchEpisodeList(url).firstOrNull()
    }

    private suspend fun fetchEpisodeById(id: String): EpisodeDto? {
        val url = supabaseUrl(
            "episodes",
            "select" to SELECT_EPISODE_SOURCES,
            "id" to "eq.$id",
            "is_published" to "eq.true",
            "limit" to "1",
        )
        return fetchEpisodeList(url).firstOrNull()
    }

    private suspend fun odyseeVideos(url: String, label: String): List<Video> {
        val html = client.get(url, headers).bodyString()
        val contentUrl = extractOdyseeContentUrl(html) ?: return emptyList()
        return listOf(Video(videoUrl = contentUrl, videoTitle = label))
    }

    private suspend fun bitchuteVideos(url: String, label: String): List<Video> {
        val html = client.get(url, headers).bodyString()
        val mediaUrl = extractBitchuteMediaUrl(html) ?: return emptyList()
        val videoHeaders = headers.newBuilder()
            .set("Referer", url)
            .build()
        return listOf(Video(videoUrl = mediaUrl, videoTitle = label, headers = videoHeaders))
    }

    private suspend fun videasVideos(embedUrl: String, label: String): List<Video> {
        val embedId = VIDEAS_EMBED_ID_REGEX.find(embedUrl)?.groupValues?.get(1) ?: return emptyList()
        val apiHeaders = headers.newBuilder()
            .add("Accept", "application/json")
            .add("Origin", "https://app.videas.com")
            .add("Referer", embedUrl)
            .build()
        val embed = client.get("https://app.videas.com/api/visitor/embed/$embedId/", apiHeaders)
            .bodyString()
            .parseAs<VideasEmbedDto>(json)
        val assetId = embed.items.firstOrNull()?.asset?.uid?.takeIf { it.isNotBlank() } ?: return emptyList()
        val body = VideasPlaybackRequest(assetId, embed.playbackToken, embed.sessionId).toJsonRequestBody(json)
        val playback = client.post("https://app.videas.com/api/visitor/playback/info/", apiHeaders, body)
            .bodyString()
            .parseAs<VideasPlaybackDto>(json)
        val hlsUrl = playback.hlsUrl?.url?.trim().orEmpty()
        if (hlsUrl.isEmpty()) return emptyList()
        val absoluteUrl = when {
            hlsUrl.startsWith("http://") || hlsUrl.startsWith("https://") -> hlsUrl
            hlsUrl.startsWith("/") -> "https://app.videas.com$hlsUrl"
            else -> "https://app.videas.com/$hlsUrl"
        }
        return playlistUtils.extractFromHls(
            absoluteUrl,
            referer = embedUrl,
            videoNameGen = { "$label $it" },
        )
    }

    private fun directVideos(url: String, label: String): List<Video> {
        val direct = directSourceUrl(url) ?: return emptyList()
        if (direct.contains(".m3u8", ignoreCase = true)) {
            return playlistUtils.extractFromHls(direct, videoNameGen = { "$label $it" })
        }
        return listOf(Video(videoUrl = direct, videoTitle = label, headers = headers))
    }

    companion object {
        private const val TAG = "DonghuaArabic"
        private const val SUPABASE_KEY = "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJpc3MiOiJzdXBhYmFzZSIsInJlZiI6ImJ1Zm1zbmhza2Z0YnJqdmFnZnR2Iiwicm9sZSI6ImFub24iLCJpYXQiOjE3Nzc4NDIwMzcsImV4cCI6MjA5MzQxODAzN30.ZaBufGc1I8YEsXGtBd6-BGwt-2CHKv0l5q95laI4P44"
        private const val SELECT_LATEST_ANIME = "id,title,title_en,slug,cover_image,is_published"
        private const val SELECT_LATEST_EPISODE = "id,anime_id,episode_number,episode_end,quality,title,content_type,created_at,show_in_latest_updates"
        private const val SELECT_EPISODE = "id,anime_id,episode_number,episode_end,quality,title,created_at,show_in_latest_updates,is_published,content_type"
        private const val POPULAR_PAGE_SIZE = 12
        private const val LATEST_UPDATES_PAGE_SIZE = 12
        private const val SEARCH_PAGE_SIZE = 12
    }
}

private const val SUPABASE_URL = "https://bufmsnhskftbrjvagftv.supabase.co/rest/v1"
private const val SELECT_ANIME = "id,title,title_en,description,cover_image,banner_image,genres,episodes_count,rating,status,year,slug,is_published,created_at"
private const val SELECT_EPISODE_SOURCES = "id,anime_id,episode_number,episode_end,quality,title,created_at,show_in_latest_updates,is_published,content_type,video_sources"

private fun postgrestQuoted(value: String): String = "\"" + value.replace("\\", "\\\\").replace("\"", "\\\"") + "\""

internal data class SearchPlan(
    val catalogUrl: String? = null,
    val titleUrl: String? = null,
    val genreUrl: String? = null,
    val yearUrl: String? = null,
)

internal fun planSearch(rawQuery: String): SearchPlan {
    val query = sanitizeSearchQuery(rawQuery)
    if (query.isEmpty()) {
        val catalogUrl = supabaseUrl(
            "anime",
            "select" to SELECT_ANIME,
            "is_published" to "eq.true",
            "limit" to "200",
        )
        return SearchPlan(catalogUrl = catalogUrl)
    }
    val titleUrl = supabaseUrl(
        "anime",
        "select" to SELECT_ANIME,
        "is_published" to "eq.true",
        "or" to "(title.ilike.%$query%,title_en.ilike.%$query%,description.ilike.%$query%)",
        "limit" to "200",
    )
    val genreUrl = supabaseUrl(
        "anime",
        "select" to SELECT_ANIME,
        "is_published" to "eq.true",
        "genres" to "cs.{${postgrestQuoted(query)}}",
        "limit" to "200",
    )
    val yearUrl = if (isYearQuery(query)) {
        supabaseUrl(
            "anime",
            "select" to SELECT_ANIME,
            "is_published" to "eq.true",
            "year" to "eq.${query.toInt(10)}",
            "limit" to "200",
        )
    } else {
        null
    }
    return SearchPlan(titleUrl = titleUrl, genreUrl = genreUrl, yearUrl = yearUrl)
}

private val VIDEAS_EMBED_ID_REGEX = Regex("""/embed/([A-Za-z0-9-]+)""")

private fun supabaseUrl(table: String, vararg params: Pair<String, String>): String {
    val builder = "$SUPABASE_URL/$table".toHttpUrl().newBuilder()
    params.forEach { (key, value) -> builder.addQueryParameter(key, value) }
    return builder.build().toString()
}

internal fun episodeRouteUrl(animeId: String, segment: String): String? {
    val number = segment.toDoubleOrNull()?.takeIf { it.isFinite() }
    val params = when {
        segment.equals("pv", ignoreCase = true) -> arrayOf(
            "select" to SELECT_EPISODE_SOURCES,
            "anime_id" to "eq.$animeId",
            "content_type" to "eq.trailer",
            "is_published" to "eq.true",
            "order" to "created_at.asc",
            "limit" to "1",
        )
        number != null -> arrayOf(
            "select" to SELECT_EPISODE_SOURCES,
            "anime_id" to "eq.$animeId",
            "episode_number" to "eq.${formatEpisodeNumber(number)}",
            "content_type" to "neq.trailer",
            "is_published" to "eq.true",
            "limit" to "1",
        )
        isUuid(segment) -> arrayOf(
            "select" to SELECT_EPISODE_SOURCES,
            "id" to "eq.$segment",
            "is_published" to "eq.true",
            "limit" to "1",
        )
        else -> return null
    }
    return supabaseUrl("episodes", *params)
}
