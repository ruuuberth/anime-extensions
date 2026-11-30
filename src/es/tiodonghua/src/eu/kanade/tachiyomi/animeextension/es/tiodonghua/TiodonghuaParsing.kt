package eu.kanade.tachiyomi.animeextension.es.tiodonghua

import eu.kanade.tachiyomi.animesource.model.SAnime
import org.jsoup.nodes.Document

internal object TiodonghuaParsing {

    data class Details(
        val title: String,
        val description: String?,
        val genre: String,
        val thumbnailUrl: String?,
        val status: Int,
    )

    data class HosterInfo(
        val url: String,
        val name: String,
    )

    data class EpisodeInfo(
        val number: Float,
        val name: String,
        val url: String,
    )

    private val EPISODE_REGEX = Regex("""Capítulo\s+(\d+(?:\.\d+)?)""")

    fun details(document: Document): Details {
        val titleElement = document.selectFirst("h1")
        return Details(
            title = titleElement?.text()?.trim().orEmpty(),
            description = document.selectFirst("p.leading-relaxed.max-w-3xl")?.text()
                ?: document.selectFirst("meta[property=og:description]")?.attr("content"),
            genre = document.select("a[href^=\"/explorar?genre=\"]").joinToString { it.text() },
            thumbnailUrl = document.select("meta[property=og:image]")
                .firstOrNull { "/posters/" in it.attr("content") }
                ?.attr("content")
                ?: document.selectFirst("meta[property=og:image]")?.attr("content"),
            status = when {
                titleElement?.previousElementSibling()?.text()?.contains("En Emisión", true) == true -> SAnime.ONGOING
                titleElement?.previousElementSibling()?.text()?.contains("Finalizado", true) == true -> SAnime.COMPLETED
                else -> SAnime.UNKNOWN
            },
        )
    }

    fun hosters(document: Document): List<HosterInfo> = NextJsPayload.sourceList(document).mapNotNull { source ->
        if (!source.embedUrl.startsWith("http")) return@mapNotNull null
        HosterInfo(
            url = source.embedUrl,
            name = source.server.name.ifBlank { source.name }.ifBlank { "Servidor" },
        )
    }.distinctBy { it.url }

    fun staticEpisodes(document: Document): List<EpisodeInfo> = document.select("a[href^=\"/ver/\"]").mapNotNull { element ->
        val number = EPISODE_REGEX.find(element.text())?.groupValues?.get(1)?.toFloatOrNull() ?: return@mapNotNull null
        EpisodeInfo(
            number = number,
            name = "Episodio ${numberText(number)}",
            url = element.attr("href"),
        )
    }.distinctBy { it.url }.sortedByDescending { it.number }

    fun numberText(number: Float): String = if (number % 1 == 0F) number.toInt().toString() else number.toString()
}
