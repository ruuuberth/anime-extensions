package eu.kanade.tachiyomi.animeextension.en.animesogo

import eu.kanade.tachiyomi.animesource.model.AnimeFilterList
import eu.kanade.tachiyomi.multisrc.anikototheme.AnikotoTheme
import eu.kanade.tachiyomi.multisrc.anikototheme.AnikotoThemeFilters
import eu.kanade.tachiyomi.multisrc.anikototheme.AnikotoThemeFilters.addListQueryParameter
import eu.kanade.tachiyomi.multisrc.anikototheme.AnikotoThemeFilters.addQueryParameterIfNotEmpty
import eu.kanade.tachiyomi.network.GET
import keiyoushi.annotation.Source
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.Request
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element

@Source
abstract class AnimeSogo :
    AnikotoTheme(
        hosterNames = listOf("HD-1", "HD-2", "HD-3", "VidPlay-1", "Kiwi-Stream"),
    ) {

    override val useEpisodeTitles = false

    // =================== Selector Overrides ==============================

    override val metaContainerSelector = "div.bl-meta"
    override val scoreLabelName = "Scores"
    override val aliasContainerSelector = "div.alias"
    override val metaExclusionLabels = listOf("Genres", "Status", "Studios", "Producers", "Scores")
    override val recommendedSectionSelector = "aside.sidebar section"
    override val synopsisContentSelector = "div.synopsis > div.content"
    override val detailThumbnailSelector = "section#w-info div.poster img"
    override val listingThumbnailSelector = "a.poster img"
    override val watchOrderItemSelector = "a.item"

    // =================== Episode List Override ===========================

    override fun episodeListSelector() = "ul.episodes > li > a"

    // =================== Server Name Mapping =============================

    override fun extractBaseServerName(rawName: String): String {
        val base = super.extractBaseServerName(rawName)
        return when (base) {
            "Server" -> "Kiwi-Stream"
            else -> base
        }
    }

    override fun getServerDisplayName(serverName: String): String = when {
        serverName.startsWith("Server", true) -> {
            val suffix = serverName.substringAfter("Server", "").trim()
            "Kiwi-Stream" + if (suffix.isNotEmpty()) " $suffix" else ""
        }
        else -> serverName.trimEnd('-', ' ')
    }

    // =================== Video Server List Override ======================

    override fun parseServerListData(document: Document): List<VideoData> {
        val servers = document.select("div.type").flatMap { elem ->
            val label = resolveTypeLabel(elem)
            elem.select("a.server").mapNotNull { serverElem ->
                val rawName = serverElem.selectFirst("span")?.text()?.trim()?.takeIf(String::isNotBlank)
                    ?: return@mapNotNull null
                VideoData(label, serverElem.attr("data-link-id"), getServerDisplayName(rawName))
            }
        }

        updateDiscoveredServers(servers.map { it.serverName }, isMapper = false)

        val effectiveTypeToggle = typeToggle
        val effectiveHostToggle = hostToggle

        return servers.filter { data ->
            data.serverId.isNotBlank() &&
                isTypeEnabled(data.type, effectiveTypeToggle) &&
                effectiveHostToggle.contains(data.serverName, true)
        }
    }

    // =================== Search Override =================================

    override fun searchAnimeRequest(page: Int, query: String, filters: AnimeFilterList): Request {
        val params = AnikotoThemeFilters.getSearchParameters(filters)
        val vrf = if (query.isNotBlank()) vrfEncrypt(query) else ""

        val url = baseUrl.toHttpUrl().newBuilder().apply {
            addPathSegment("filter")
            addQueryParameter("keyword", query)
            addQueryParameter("page", page.toString())
            addQueryParameter("vrf", vrf)

            addListQueryParameter("genre", params.genres)
            addListQueryParameter("season", params.seasons)
            addListQueryParameter("year", params.years)
            addListQueryParameter("term_type", params.types)
            addListQueryParameter("status", params.statuses)
            addListQueryParameter("language", params.languages)
            addListQueryParameter("rating", params.ratings.map { it.lowercase().replace("-", "_") })
            addQueryParameterIfNotEmpty("sort", params.sort)
        }.build().toString()

        return GET(url, docHeaders, cacheControl)
    }

    // =================== Thumbnail Override ==============================

    override fun extractRelatedThumbnail(element: Element): String? {
        val style = element.selectFirst("[style*='background-image']")?.attr("style") ?: return null
        return BACKGROUND_IMAGE_URL_REGEX.find(style)?.groupValues?.get(1)
    }

    companion object {
        private val BACKGROUND_IMAGE_URL_REGEX =
            Regex("""background-image\s*:\s*url\(['"]?([^'")\s]+)['"]?\)""")
    }
}
