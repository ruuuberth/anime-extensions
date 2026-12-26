package eu.kanade.tachiyomi.animeextension.es.azanimex

import eu.kanade.tachiyomi.animesource.model.SAnime
import keiyoushi.utils.isSameHostAs
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element

internal object AzanimexParsing {
    const val NEXT_PAGE_SELECTOR = ".page-numbers.current ~ a.page-numbers:not(.prev):not(.next)"
    data class Details(
        val title: String,
        val description: String,
        val genre: String,
        val author: String,
        val status: Int,
    )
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

    fun details(
        document: Document,
        infoHtml: String?,
    ): Details {
        val info = infoDocument(infoHtml)
        val fields = info?.select(".aij-field")
            ?.mapNotNull { field ->
                val key = field.selectFirst(".aij-key")?.text()?.trim().orEmpty()
                val value = field.selectFirst(".aij-val")?.text()?.cleanText().orEmpty()
                if (key.isBlank() || value.isBlank()) null else key to value
            }
            ?.toMap()
            .orEmpty()
        val episodes = labeledValue(document, "Episodios")
        val fansub = labeledValue(document, "Fansub") ?: infoValue(fields, "Fansub")
        val version = document.selectFirst(".taxonomy-version.eversion a")?.text()?.trim()?.takeIf(String::isNotEmpty)
        val year = infoValue(fields, "Fecha de emisión")
            ?.let { YEAR_REGEX.find(it)?.value }
        val extras = buildList {
            year?.let { add("Año" to it) }
            episodes?.let { add("Episodios" to it) }
            infoValue(fields, "Duración")?.let { add("Duración" to it) }
            fansub?.let { add("Fansub" to it) }
            version?.let { add("Versión" to it) }
            infoValue(fields, "Resolución")?.let { add("Resolución" to it) }
            infoValue(fields, "Formato")?.let { add("Formato" to it) }
        }
        val synopsis = document.selectFirst(".wp-block-post-excerpt__excerpt")?.wholeText()?.cleanText().orEmpty()
        val description = buildString {
            append(synopsis)
            if (extras.isNotEmpty()) {
                if (isNotBlank()) append("\n\n")
                append("Información:\n")
                extras.forEach { (key, value) -> append("• $key: $value\n") }
            }
        }.trim()

        return Details(
            title = document.selectFirst("h1.wp-block-post-title")?.text()?.trim().orEmpty(),
            description = description,
            genre = document.select(".taxonomy-genero.egenero a").joinToString(", ") { it.text().trim() },
            author = infoValue(fields, "Estudio").orEmpty(),
            status = episodeStatus(episodes),
        )
    }

    fun hasNextPage(document: Document): Boolean = document.selectFirst(NEXT_PAGE_SELECTOR) != null

    fun searchQueryFromUrl(query: String, baseUrl: String): String? {
        val url = query.toHttpUrlOrNull() ?: return null
        if (url.scheme != "http" && url.scheme != "https") return null
        if (!url.isSameHostAs(baseUrl, ignoreWww = true)) {
            throw Exception("Unsupported url")
        }
        return url.pathSegments.lastOrNull { it.isNotBlank() }
            ?: throw Exception("Unsupported url")
    }

    fun searchUrl(
        baseUrl: String,
        page: Int,
        query: String,
    ): String {
        val builder = baseUrl.toHttpUrl().newBuilder()
        if (page > 1) {
            builder.addPathSegment("page").addPathSegment(page.toString())
        }
        return builder.addQueryParameter("s", query).build().toString()
    }

    fun infoRequestUrl(document: Document): String? {
        val config = document.selectFirst("[data-atb-config]")?.attr("data-atb-config") ?: return null
        val instanceKey = INSTANCE_KEY_REGEX.find(config)?.groupValues?.get(1) ?: return null
        val restUrl = REST_URL_REGEX.find(config)?.groupValues?.get(1)?.replace("\\/", "/") ?: return null
        val separator = if ('?' in restUrl) "&" else "?"
        return "$restUrl${separator}instance_key=$instanceKey&tab_index=1"
    }

    private fun infoDocument(infoHtml: String?): Document? = infoHtml?.let { Jsoup.parse(it, "https://www.az-animex.com") }

    private fun infoValue(info: Map<String, String>, key: String): String? = info.entries.firstOrNull { it.key.equals(key, ignoreCase = true) }?.value?.takeIf(String::isNotBlank)

    private fun labeledValue(
        document: Document,
        label: String,
    ): String? = document.select(".col1-main")
        .firstOrNull { it.selectFirst(".col1-topspan")?.text()?.trim().equals(label, ignoreCase = true) }
        ?.nextElementSibling()
        ?.takeIf { it.hasClass("col1-maintrans") }
        ?.text()
        ?.cleanText()
        ?.takeIf(String::isNotEmpty)

    private fun episodeStatus(episodes: String?): Int {
        val match = EPISODE_STATUS_REGEX.find(episodes.orEmpty())
        val watched = match?.groupValues?.get(1)?.toIntOrNull()
        val total = match?.groupValues?.get(2)?.toIntOrNull()
        return if (watched != null && watched == total && total != null) SAnime.COMPLETED else SAnime.ONGOING
    }

    private fun String.cleanText(): String = replace(WHITESPACE_REGEX, " ").trim()

    private val YEAR_REGEX = Regex("(\\d{4})")
    private val INSTANCE_KEY_REGEX = Regex("""\"instanceKey\"\s*:\s*\"([^\"]+)\"""")
    private val REST_URL_REGEX = Regex("""\"restUrl\"\s*:\s*\"([^\"]+)\"""")
    private val EPISODE_STATUS_REGEX = Regex("""(\d+)\s+de\s+(\d+)""", RegexOption.IGNORE_CASE)
    private val WHITESPACE_REGEX = Regex("\\s+")
}
