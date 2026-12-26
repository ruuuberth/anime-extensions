package eu.kanade.tachiyomi.animeextension.ar.donghuarabic

import eu.kanade.tachiyomi.animesource.model.SAnime
import eu.kanade.tachiyomi.animesource.model.SEpisode
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import java.math.BigDecimal
import java.net.URI
import java.net.URLDecoder
import java.text.Collator
import java.time.OffsetDateTime
import java.util.Locale

private val YEAR_REGEX = Regex("""^\d{4}$""")
private val UUID_REGEX = Regex("""^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$""")
private val DIRECT_MEDIA_REGEX = Regex("""\.(mp4|m3u8)(\?|#|$)""", RegexOption.IGNORE_CASE)
private val RUMBLE_CDN_REGEX = Regex("""cdn\.rumble\.cloud""", RegexOption.IGNORE_CASE)
private val IFRAME_SRC_REGEX = Regex("""src=["']([^"']+)["']""", RegexOption.IGNORE_CASE)
private val SEARCH_REPLACEMENT_REGEX = Regex("""[%,()]""")
private val ODYSEE_CONTENT_URL_REGEX = Regex(""""contentUrl"\s*:\s*"([^"]+)"""")
private val BITCHUTE_MEDIA_URL_REGEX = Regex("""var\s+media_url\s*=\s*['"]([^'"]+)['"]""")
private val DAILYMOTION_DAILY_REGEX = Regex("""dai\.ly/([a-zA-Z0-9]+)""")
private val DAILYMOTION_PLAYER_HTML_REGEX = Regex("""geo\.dailymotion\.com/player\.html\?[^"'\s>]*video=([a-zA-Z0-9]+)""")
private val DAILYMOTION_IFRAME_REGEX = Regex("""src=["'][^"']*(?:video=|embed/video/)([a-zA-Z0-9]+)""", RegexOption.IGNORE_CASE)
private val DAILYMOTION_URL_REGEX = Regex("""dailymotion\.com/(?:embed/)?video/([a-zA-Z0-9]+)""")
private val DAILYMOTION_PLAYER_REGEX = Regex("""geo\.dailymotion\.com/player/[^"'\s>]*[?&]video=([a-zA-Z0-9]+)""")
private val SHORT_ALNUM_REGEX = Regex("""^[a-zA-Z0-9]{5,}$""")
private val RUMBLE_PREFIXED_ID_REGEX = Regex("""^v[a-zA-Z0-9]{4,}$""", RegexOption.IGNORE_CASE)
private val OKRU_PATH_REGEX = Regex("""/video(?:embed)?/(\d+)""")
private val NON_DIGIT_REGEX = Regex("""\D""")
private val ODYSEE_EMBED_URL_REGEX = Regex("""odysee\.com/\$/embed/""", RegexOption.IGNORE_CASE)
private val STREAMTAPE_SHORT_ID_REGEX = Regex("""^[a-zA-Z0-9]{6,}$""")
private val BITCHUTE_EMBED_REGEX = Regex("""bitchute\.com/embed/([A-Za-z0-9]+)""", RegexOption.IGNORE_CASE)
private val DOOD_HOST_REGEX = Regex("""https?://([a-zA-Z0-9.-]+)/(?:d|e)/""", RegexOption.IGNORE_CASE)
private val DOOD_ID_REGEX = Regex("""/(?:d|e)/([a-zA-Z0-9]+)""")
private val MUX_PLAYLIST_REGEX = Regex("""(?:player|stream)\.mux\.com/([A-Za-z0-9]+)""")
private val VIDEAS_EMBED_REGEX = Regex("""app\.videas\.com/embed/([A-Za-z0-9-]+)""")

internal enum class HosterProvider {
    DAILYMOTION,
    RUMBLE,
    OKRU,
    ODYSEE,
    STREAMTAPE,
    DOOD,
    BITCHUTE,
    MUX,
    VIDEAS,
    DIRECT,
    YOUTUBE,
    FEMBED,
    VIDHIDE,
    SIBNET,
    UNKNOWN,
    ;

    val supported: Boolean
        get() = when (this) {
            YOUTUBE, FEMBED, VIDHIDE, SIBNET, UNKNOWN -> false
            else -> true
        }

    val displayName: String
        get() = when (this) {
            DAILYMOTION -> "Dailymotion"
            RUMBLE -> "Rumble"
            OKRU -> "OK.ru"
            ODYSEE -> "Odysee"
            STREAMTAPE -> "Streamtape"
            DOOD -> "Doodstream"
            BITCHUTE -> "Bitchute"
            MUX -> "Mux"
            VIDEAS -> "Videas"
            DIRECT -> "Direct"
            YOUTUBE -> "YouTube"
            FEMBED -> "Fembed"
            VIDHIDE -> "VidHide"
            SIBNET -> "Sibnet"
            UNKNOWN -> "Server"
        }
}

internal data class NormalizedHoster(
    val provider: HosterProvider,
    val url: String,
)

internal data class PageResult<T>(
    val items: List<T>,
    val hasNext: Boolean,
)

internal fun sanitizeSearchQuery(query: String): String {
    val decoded = runCatching {
        URLDecoder.decode(query.replace("+", "%2B"), Charsets.UTF_8.name())
    }.getOrDefault(query)
    return SEARCH_REPLACEMENT_REGEX.replace(decoded, " ").trim()
}

internal fun isYearQuery(query: String): Boolean = YEAR_REGEX.matches(query)

internal fun parseDateMillis(value: String?): Long {
    if (value.isNullOrBlank()) return 0L
    return runCatching {
        OffsetDateTime.parse(value).toInstant().toEpochMilli()
    }.getOrDefault(0L)
}

internal fun formatEpisodeNumber(value: Double?): String = BigDecimal.valueOf(value ?: 0.0).stripTrailingZeros().toPlainString()

internal fun EpisodeDto.isTrailer(): Boolean = contentType?.trim()?.equals("trailer", ignoreCase = true) == true

internal fun EpisodeDto.isRange(): Boolean = episodeEnd != null && episodeEnd != episodeNumber

internal fun EpisodeDto.displayTitle(): String {
    val rawTitle = title?.trim().orEmpty()
    return when {
        isTrailer() -> rawTitle.ifEmpty { "🎬 PV" }
        isRange() -> "الحلقات ${formatEpisodeNumber(episodeNumber)}-${formatEpisodeNumber(episodeEnd)}"
        rawTitle.isNotEmpty() -> rawTitle
        else -> "الحلقة ${formatEpisodeNumber(episodeNumber)}"
    }
}

internal fun EpisodeDto.watchSegment(): String = if (isTrailer()) "pv" else formatEpisodeNumber(episodeNumber)

internal fun watchPath(slug: String, segment: String): String = "/anime/$slug/episode-$segment"

internal fun EpisodeDto.toEpisode(
    slug: String,
    createEpisode: () -> SEpisode = { SEpisode.create() },
): SEpisode = createEpisode().apply {
    url = watchPath(slug, watchSegment())
    name = displayTitle()
    episode_number = (episodeNumber ?: 0.0).toFloat()
    date_upload = parseDateMillis(createdAt)
}

internal fun String.toAnimeStatus(): Int = when (trim().lowercase()) {
    "ongoing" -> SAnime.ONGOING
    "completed", "movie" -> SAnime.COMPLETED
    "coming_soon", "upcoming" -> SAnime.ONGOING
    "cancelled", "canceled" -> SAnime.CANCELLED
    "on_hiatus", "hiatus" -> SAnime.ON_HIATUS
    else -> SAnime.UNKNOWN
}

internal fun AnimeDto.toSAnime(
    createAnime: () -> SAnime = { SAnime.create() },
): SAnime = createAnime().apply {
    url = slug
    title = title?.trim().orEmpty().ifEmpty { titleEn?.trim().orEmpty() }
    thumbnail_url = coverImage?.trim()?.takeIf { it.isNotEmpty() }
    background_url = bannerImage?.trim()?.takeIf { it.isNotEmpty() }
    description = this@toSAnime.description?.trim()?.takeIf { it.isNotEmpty() }
    genre = genres.orEmpty().map { it.trim() }.filter { it.isNotEmpty() }.joinToString(", ").takeIf { it.isNotEmpty() }
    status = this@toSAnime.status.orEmpty().toAnimeStatus()
}

internal fun mergeAnimeResults(vararg lists: List<AnimeDto>): List<AnimeDto> {
    val merged = LinkedHashMap<String, AnimeDto>()
    for (list in lists) {
        for (anime in list) {
            if (!merged.containsKey(anime.id)) merged[anime.id] = anime
        }
    }
    return merged.values.toList()
}

internal fun latestUpdateAnimes(
    episodes: List<EpisodeDto>,
    animeById: Map<String, AnimeDto>,
): List<AnimeDto> = episodes
    .sortedByDescending { parseDateMillis(it.createdAt) }
    .mapNotNull { animeById[it.animeId] }
    .distinctBy { it.id }

internal fun filterAndSortAnime(
    animes: List<AnimeDto>,
    status: String,
    genre: String,
    sort: String,
): List<AnimeDto> {
    val filtered = animes
        .filter { status == "all" || it.status == status }
        .filter { genre.isEmpty() || it.genres.orEmpty().contains(genre) }
    return when (sort) {
        "latest" -> filtered.sortedByDescending { parseDateMillis(it.createdAt) }
        "title" -> {
            val collator = Collator.getInstance(Locale.forLanguageTag("ar"))
            filtered.sortedWith(Comparator { a, b -> collator.compare(a.title.orEmpty(), b.title.orEmpty()) })
        }
        else -> filtered.sortedByDescending { it.rating ?: 0.0 }
    }
}

internal fun <T> pageSlice(items: List<T>, page: Int, pageSize: Int): PageResult<T> {
    val start = (page - 1) * pageSize
    if (start < 0 || start >= items.size) return PageResult(emptyList(), false)
    val end = minOf(start + pageSize, items.size)
    return PageResult(items.subList(start, end), end < items.size)
}

internal fun isUuid(value: String): Boolean = UUID_REGEX.matches(value)

internal fun animeSlug(value: String): String {
    val raw = value.trim()
    val path = if (raw.startsWith("http://") || raw.startsWith("https://")) {
        runCatching { URI(raw).path }.getOrNull() ?: raw
    } else {
        raw
    }
    val segments = path.split('/').filter { it.isNotEmpty() }
    val animeIndex = segments.indexOf("anime")
    val candidate = if (animeIndex >= 0 && segments.size > animeIndex + 1) {
        segments[animeIndex + 1]
    } else {
        segments.lastOrNull().orEmpty()
    }
    return candidate.substringBefore('?').substringBefore('#').trim()
}

internal fun extractIframeSrc(raw: String): String = IFRAME_SRC_REGEX.find(raw)?.groupValues?.get(1).orEmpty()

internal data class WatchRoute(
    val slug: String,
    val segment: String,
)

internal fun parseWatchRoute(value: String): WatchRoute? {
    val raw = value.trim()
    if (raw.isEmpty()) return null
    val path = if (raw.startsWith("http://") || raw.startsWith("https://")) {
        runCatching { URI(raw).rawPath }.getOrNull() ?: return null
    } else {
        raw.substringBefore('?').substringBefore('#')
    }
    val segments = path.split('/').filter { it.isNotEmpty() }
    val animeIndex = segments.indexOf("anime")
    if (animeIndex < 0 || segments.size <= animeIndex + 2) return null
    val slug = segments[animeIndex + 1]
    val episodeSegment = segments[animeIndex + 2]
    if (slug.isEmpty() || !episodeSegment.startsWith("episode-")) return null
    val segment = episodeSegment.removePrefix("episode-")
    if (segment.isEmpty()) return null
    return WatchRoute(slug, segment)
}

internal fun extractOdyseeContentUrl(html: String): String? = ODYSEE_CONTENT_URL_REGEX.find(html)?.groupValues?.get(1)
    ?.let(::unescapePlaybackUrl)
    ?.takeIf { it.isNotBlank() }

internal fun extractBitchuteMediaUrl(html: String): String? = BITCHUTE_MEDIA_URL_REGEX.find(html)?.groupValues?.get(1)
    ?.let(::unescapePlaybackUrl)
    ?.takeIf { it.isNotBlank() }

internal fun unescapePlaybackUrl(value: String): String = value
    .replace("\\/", "/")
    .replace("\\u0026", "&")
    .replace("\\u003d", "=")
    .replace("\\u003D", "=")

internal fun directSourceUrl(raw: String): String? {
    val trimmed = raw.trim()
    if (trimmed.isEmpty()) return null
    val source = extractIframeSrc(trimmed).ifEmpty { trimmed }
    val matches = DIRECT_MEDIA_REGEX.containsMatchIn(source) ||
        RUMBLE_CDN_REGEX.containsMatchIn(source) ||
        DIRECT_MEDIA_REGEX.containsMatchIn(trimmed) ||
        RUMBLE_CDN_REGEX.containsMatchIn(trimmed)
    return source.takeIf { matches }
}

internal fun detectProvider(name: String, rawUrl: String): HosterProvider {
    val lowerName = name.lowercase()
    val raw = rawUrl.trim()
    val source = extractIframeSrc(raw).ifEmpty { raw }.lowercase()
    val combined = "${raw.lowercase()} $source"
    if (RUMBLE_CDN_REGEX.containsMatchIn(combined)) return HosterProvider.DIRECT
    if ("rumble.com" in combined || "rumble_" in combined || "rumble(\"play\"" in combined) return HosterProvider.RUMBLE
    if ("dai.ly" in combined || "dailymotion.com" in combined) return HosterProvider.DAILYMOTION
    if ("ok.ru" in combined || "okru" in combined) return HosterProvider.OKRU
    if ("odysee.com" in combined || "lbry://" in combined) return HosterProvider.ODYSEE
    if ("streamtape.com" in combined || "streamta.pe" in combined) return HosterProvider.STREAMTAPE
    if ("bitchute.com" in combined) return HosterProvider.BITCHUTE
    if ("player.mux.com" in combined || "stream.mux.com" in combined) return HosterProvider.MUX
    if ("app.videas.com" in combined || "videas.com" in combined) return HosterProvider.VIDEAS
    if ("youtube.com" in combined || "youtu.be" in combined) return HosterProvider.YOUTUBE
    if ("fembed.co" in combined || "fembed.com" in combined) return HosterProvider.FEMBED
    if ("hgcloud" in combined) return HosterProvider.VIDHIDE
    if ("sibnet" in combined) return HosterProvider.SIBNET
    if ("playmogo.com" in combined || "my3cloud.com" in combined) return HosterProvider.DOOD
    if (lowerName.contains("dailymotion")) return HosterProvider.DAILYMOTION
    if (lowerName.contains("rumble")) return HosterProvider.RUMBLE
    if (lowerName.contains("ok.ru") || lowerName.contains("okru")) return HosterProvider.OKRU
    if (lowerName.contains("odysee") || lowerName.contains("lbry")) return HosterProvider.ODYSEE
    if (lowerName.contains("streamtape")) return HosterProvider.STREAMTAPE
    if (lowerName.contains("bitchute")) return HosterProvider.BITCHUTE
    if (lowerName.contains("mux")) return HosterProvider.MUX
    if (lowerName.contains("videas")) return HosterProvider.VIDEAS
    if (lowerName.contains("youtube") || lowerName.contains("يوتيوب")) return HosterProvider.YOUTUBE
    if (lowerName.contains("fembed")) return HosterProvider.FEMBED
    if (lowerName.contains("dood") || lowerName.contains("doodstream")) return HosterProvider.DOOD
    if (lowerName.contains("sibnet")) return HosterProvider.SIBNET
    if (directSourceUrl(raw) != null) return HosterProvider.DIRECT
    return HosterProvider.UNKNOWN
}

internal fun normalizeHoster(name: String, rawUrl: String): NormalizedHoster? {
    val provider = detectProvider(name, rawUrl)
    if (!provider.supported) return null
    val normalized = normalizeForProvider(provider, rawUrl) ?: return null
    if (normalized.isBlank()) return null
    return NormalizedHoster(provider, normalized)
}

internal fun normalizeHosterUrl(name: String, rawUrl: String): String? = normalizeHoster(name, rawUrl)?.url

private fun normalizeForProvider(provider: HosterProvider, rawUrl: String): String? = when (provider) {
    HosterProvider.DAILYMOTION -> dailymotionId(rawUrl)?.let { "https://geo.dailymotion.com/player/xhojl.html?video=$it" }
    HosterProvider.RUMBLE -> rumbleId(rawUrl)?.let { "https://rumble.com/embed/$it/?pub=4m0zd9&rel=0" }
    HosterProvider.OKRU -> okruId(rawUrl)?.let { "https://ok.ru/videoembed/$it" }
    HosterProvider.ODYSEE -> odyseeEmbedUrl(rawUrl)
    HosterProvider.STREAMTAPE -> streamtapeId(rawUrl)?.let { "https://streamtape.com/e/$it/" }
    HosterProvider.DOOD -> doodUrl(rawUrl)
    HosterProvider.BITCHUTE -> bitchuteEmbedUrl(rawUrl)
    HosterProvider.MUX -> muxPlaylistUrl(rawUrl)
    HosterProvider.VIDEAS -> videasEmbedUrl(rawUrl)
    HosterProvider.DIRECT -> directSourceUrl(rawUrl)
    HosterProvider.YOUTUBE, HosterProvider.FEMBED, HosterProvider.VIDHIDE, HosterProvider.SIBNET, HosterProvider.UNKNOWN -> null
}

private fun dailymotionId(raw: String): String? {
    val source = extractIframeSrc(raw).ifEmpty { raw }
    val match = DAILYMOTION_DAILY_REGEX.find(source)
        ?: DAILYMOTION_PLAYER_HTML_REGEX.find(source)
        ?: DAILYMOTION_IFRAME_REGEX.find(raw)
        ?: DAILYMOTION_URL_REGEX.find(source)
        ?: DAILYMOTION_PLAYER_REGEX.find(source)
    match?.groupValues?.get(1)?.takeIf { it.isNotBlank() }?.let { return it }
    val trimmed = raw.trim()
    return trimmed.takeIf { SHORT_ALNUM_REGEX.matches(it) }
}

private val RUMBLE_REGEXES = listOf(
    Regex("""rumble\.com/embed/(v[a-zA-Z0-9]+)/?""", RegexOption.IGNORE_CASE),
    Regex("""rumble\.com/(v[a-zA-Z0-9]+)(?:[-/?.]|$)""", RegexOption.IGNORE_CASE),
    Regex("""[?&](?:v|video)=((?:v)?[a-zA-Z0-9]+)""", RegexOption.IGNORE_CASE),
    Regex("""["']video["']\s*:\s*["']((?:v)?[a-zA-Z0-9]+)["']""", RegexOption.IGNORE_CASE),
    Regex("""Rumble\([^)]*["']video["']\s*:\s*["']((?:v)?[a-zA-Z0-9]+)["']""", RegexOption.IGNORE_CASE),
    Regex("""id=["']rumble_((?:v)?[a-zA-Z0-9]+)["']""", RegexOption.IGNORE_CASE),
    Regex("""rumble_((?:v)?[a-zA-Z0-9]+)""", RegexOption.IGNORE_CASE),
)

private fun rumbleId(raw: String): String? {
    val candidates = listOf(extractIframeSrc(raw), raw).filter { it.isNotBlank() }
    for (candidate in candidates) {
        for (regex in RUMBLE_REGEXES) {
            val id = regex.find(candidate)?.groupValues?.get(1)?.trim().orEmpty()
            if (id.isNotEmpty()) return if (id.startsWith("v")) id else "v$id"
        }
    }
    val trimmed = raw.trim()
    return when {
        RUMBLE_PREFIXED_ID_REGEX.matches(trimmed) -> trimmed
        SHORT_ALNUM_REGEX.matches(trimmed) && !trimmed.contains("<") -> "v$trimmed"
        else -> null
    }
}

private fun okruId(raw: String): String? {
    val match = OKRU_PATH_REGEX.find(raw)
    val id = match?.groupValues?.get(1) ?: raw.replace(NON_DIGIT_REGEX, "")
    return id.takeIf { it.isNotEmpty() }
}

private fun odyseeEmbedUrl(raw: String): String? {
    val value = extractIframeSrc(raw).ifBlank { raw }.trim()
    if (value.isEmpty()) return null
    if (ODYSEE_EMBED_URL_REGEX.containsMatchIn(value)) return value
    if (value.startsWith("lbry://", ignoreCase = true)) {
        return "https://odysee.com/\$/embed/${value.substring(7)}"
    }
    runCatching {
        val segments = URI(value).rawPath.orEmpty().split('/').filter { it.isNotEmpty() }
        val embedIndex = segments.indices.firstOrNull { index ->
            segments[index] == "\$" && segments.getOrNull(index + 1) == "embed"
        } ?: -1
        if (embedIndex >= 0) return value
        val channel = segments.firstOrNull { it.startsWith("@") }.orEmpty()
        val id = segments.reversed().firstOrNull { !it.startsWith("@") && it != "\$" && it != "embed" }.orEmpty()
        if (channel.isNotEmpty() && id.isNotEmpty()) return "https://odysee.com/\$/embed/$channel/$id"
        if (id.isNotEmpty()) return "https://odysee.com/\$/embed/$id"
    }
    val trimmed = value.trim('/')
    return trimmed.takeIf { it.isNotEmpty() }?.let { "https://odysee.com/\$/embed/$it" }
}

private val STREAMTAPE_REGEXES = listOf(
    Regex("""streamtape\.com/(?:v|e|embed)/([a-zA-Z0-9]+)""", RegexOption.IGNORE_CASE),
    Regex("""streamta\.pe/(?:v|e|embed)/([a-zA-Z0-9]+)""", RegexOption.IGNORE_CASE),
    Regex("""/(?:v|e|embed)/([a-zA-Z0-9]+)""", RegexOption.IGNORE_CASE),
    Regex("""(?:id|video)=([a-zA-Z0-9]{6,})""", RegexOption.IGNORE_CASE),
)

private fun streamtapeId(raw: String): String? {
    val source = extractIframeSrc(raw).ifBlank { raw }
    for (candidate in listOf(source, raw)) {
        for (regex in STREAMTAPE_REGEXES) {
            val id = regex.find(candidate)?.groupValues?.get(1).orEmpty()
            if (id.isNotEmpty()) return id
        }
    }
    val trimmed = raw.trim()
    return trimmed.takeIf { STREAMTAPE_SHORT_ID_REGEX.matches(it) }
}

private fun bitchuteEmbedUrl(raw: String): String? {
    val source = extractIframeSrc(raw).ifBlank { raw }.trim()
    val match = BITCHUTE_EMBED_REGEX.find(source)
    return match?.let { "https://www.bitchute.com/embed/${it.groupValues[1]}" }
        ?: source.takeIf { it.isNotBlank() }
}

private fun doodUrl(raw: String): String? {
    val source = extractIframeSrc(raw).ifBlank { raw }
    val host = DOOD_HOST_REGEX.find(source)?.groupValues?.get(1)
        ?: "dood.to"
    val id = DOOD_ID_REGEX.find(source)?.groupValues?.get(1)
        ?: raw.trim()
    if (id.isBlank()) return null
    return "https://$host/e/$id"
}

private fun muxPlaylistUrl(raw: String): String? {
    val value = extractIframeSrc(raw).ifBlank { raw }.trim()
    val match = MUX_PLAYLIST_REGEX.find(value) ?: return null
    return "https://stream.mux.com/${match.groupValues[1]}.m3u8"
}

private fun videasEmbedUrl(raw: String): String? {
    val value = extractIframeSrc(raw).ifBlank { raw }.trim()
    val match = VIDEAS_EMBED_REGEX.find(value) ?: return null
    return "https://app.videas.com/embed/${match.groupValues[1]}/"
}

internal const val SELECT_ANIME = "id,title,title_en,description,cover_image,banner_image,genres,rating,status,slug,created_at"
internal const val SELECT_EPISODE_SOURCES = "anime_id,episode_number,episode_end,title,created_at,content_type,video_sources"
private const val SUPABASE_URL = "https://bufmsnhskftbrjvagftv.supabase.co/rest/v1"
internal val PUBLISHED_FILTER = "is_published" to "eq.true"

private fun postgrestQuoted(value: String): String = "\"" + value.replace("\\", "\\\\").replace("\"", "\\\"") + "\""

internal data class SearchPlan(
    val catalogUrl: HttpUrl? = null,
    val titleUrl: HttpUrl? = null,
    val genreUrl: HttpUrl? = null,
    val yearUrl: HttpUrl? = null,
)

internal fun planSearch(rawQuery: String): SearchPlan {
    val query = sanitizeSearchQuery(rawQuery)
    if (query.isEmpty()) {
        val catalogUrl = supabaseUrl(
            "anime",
            "select" to SELECT_ANIME,
            PUBLISHED_FILTER,
            "limit" to "200",
        )
        return SearchPlan(catalogUrl = catalogUrl)
    }
    val titleUrl = supabaseUrl(
        "anime",
        "select" to SELECT_ANIME,
        PUBLISHED_FILTER,
        "or" to "(title.ilike.%$query%,title_en.ilike.%$query%,description.ilike.%$query%)",
        "limit" to "200",
    )
    val genreUrl = supabaseUrl(
        "anime",
        "select" to SELECT_ANIME,
        PUBLISHED_FILTER,
        "genres" to "cs.{${postgrestQuoted(query)}}",
        "limit" to "200",
    )
    val yearUrl = if (isYearQuery(query)) {
        supabaseUrl(
            "anime",
            "select" to SELECT_ANIME,
            PUBLISHED_FILTER,
            "year" to "eq.${query.toInt(10)}",
            "limit" to "200",
        )
    } else {
        null
    }
    return SearchPlan(titleUrl = titleUrl, genreUrl = genreUrl, yearUrl = yearUrl)
}

internal fun supabaseUrl(table: String, vararg params: Pair<String, String>): HttpUrl {
    val builder = "$SUPABASE_URL/$table".toHttpUrl().newBuilder()
    params.forEach { (key, value) -> builder.addQueryParameter(key, value) }
    return builder.build()
}

internal fun episodeRouteUrl(animeId: String, segment: String): HttpUrl? {
    val number = segment.toDoubleOrNull()?.takeIf { it.isFinite() }
    val routeParams = when {
        segment.equals("pv", ignoreCase = true) -> arrayOf(
            "anime_id" to "eq.$animeId",
            "content_type" to "eq.trailer",
            "order" to "created_at.asc",
        )
        number != null -> arrayOf(
            "anime_id" to "eq.$animeId",
            "episode_number" to "eq.${formatEpisodeNumber(number)}",
            "content_type" to "neq.trailer",
        )
        isUuid(segment) -> arrayOf("id" to "eq.$segment")
        else -> return null
    }
    return supabaseUrl(
        "episodes",
        "select" to SELECT_EPISODE_SOURCES,
        *routeParams,
        PUBLISHED_FILTER,
        "limit" to "1",
    )
}
