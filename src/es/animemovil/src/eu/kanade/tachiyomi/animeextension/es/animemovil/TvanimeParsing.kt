package eu.kanade.tachiyomi.animeextension.es.animemovil

import org.jsoup.nodes.Document

internal object TvanimeParsing {

    data class CatalogItem(
        val url: String,
        val title: String,
        val thumbnailUrl: String,
        val status: String,
    )

    data class AnimeInfo(
        val title: String,
        val description: String,
        val thumbnailUrl: String,
        val genre: String,
        val status: String,
    )

    data class EpisodeInfo(
        val url: String,
        val name: String,
        val number: Float?,
    )

    data class ServerInfo(
        val url: String,
        val name: String,
        val provider: String,
    )

    fun catalogItems(document: Document): List<CatalogItem> =
        document.select(".catalog-grid article.anime-card").map { card ->
            CatalogItem(
                url = card.selectFirst(".anime-card-title a")?.absUrl("href")
                    ?: card.selectFirst(".anime-card-image")?.absUrl("href").orEmpty(),
                title = card.selectFirst(".anime-card-title")?.text().orEmpty(),
                thumbnailUrl = card.selectFirst(".anime-card-image img")?.absUrl("src").orEmpty(),
                status = card.select(".anime-card-meta span")
                    .map { it.text().trim() }
                    .firstOrNull { it == "Finalizado" || it == "En emisión" || it == "Próximamente" }
                    .orEmpty(),
            )
        }

    fun hasNextCatalogPage(document: Document, currentPage: Int): Boolean =
        document.select(".catalog-pagination nav a")
            .mapNotNull { it.text().trim().toIntOrNull() }
            .any { it > currentPage }

    fun animeInfo(document: Document): AnimeInfo = AnimeInfo(
        title = document.selectFirst(".anime-title")?.text().orEmpty(),
        description = document.selectFirst(".anime-synopsis")?.text().orEmpty(),
        thumbnailUrl = document.selectFirst(".anime-poster img")?.absUrl("src").orEmpty(),
        genre = document.select(".anime-genres a").joinToString { it.text() },
        status = document.selectFirst(".anime-status")?.text()?.trim().orEmpty(),
    )

    fun episodeCards(document: Document): List<EpisodeInfo> =
        document.select(".episode-grid a.episode-card").map { card ->
            EpisodeInfo(
                url = card.absUrl("href"),
                name = card.selectFirst("strong")?.text()?.trim().orEmpty(),
                number = card.selectFirst(".episode-number")?.text()?.trim()
                    ?.removePrefix("E")
                    ?.toFloatOrNull(),
            )
        }

    fun episodeTotal(document: Document): Int? =
        document.selectFirst(".episode-page-info")
            ?.select("strong")
            ?.last()
            ?.text()
            ?.trim()
            ?.toIntOrNull()

    fun episodeSlug(document: Document): String? =
        document.selectFirst("#episodes-content")
            ?.attr("data-anime-slug")
            ?.trim()
            ?.takeIf { it.isNotEmpty() }

    fun serverButtons(document: Document): List<ServerInfo> =
        document.select("button.watch-server").mapNotNull { button ->
            val url = button.attr("data-server-url").trim()
            if (url.isEmpty()) {
                null
            } else {
                ServerInfo(
                    url = url,
                    name = button.attr("data-server-name").trim(),
                    provider = button.attr("data-server-provider").trim(),
                )
            }
        }
}