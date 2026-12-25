package eu.kanade.tachiyomi.animeextension.es.azanimex

import org.jsoup.nodes.Element

internal object AzanimexParsing {
    data class Card(
        val url: String,
        val title: String,
        val thumbnail: String?,
        val genre: String,
    )

    fun card(element: Element): Card {
        val link = element.selectFirst("h2.wp-block-post-title a")
        val genres = element.select(".az-ptl-tag")
            .map { it.text().trim() }
            .filter(String::isNotEmpty)
            .toMutableList()
        val type = element.selectFirst(".taxonomy-tipo a")?.text()?.trim().orEmpty()
        if (type.isNotEmpty()) {
            genres += "Tipo: $type"
        }

        return Card(
            url = link?.attr("href").orEmpty(),
            title = link?.text()?.substringBefore("[")?.trim().orEmpty(),
            thumbnail = element.selectFirst("figure.wp-block-post-featured-image img")?.let { image ->
                image.attr("src").ifBlank { image.attr("data-src") }.ifBlank { null }
            },
            genre = genres.joinToString(", "),
        )
    }
}
