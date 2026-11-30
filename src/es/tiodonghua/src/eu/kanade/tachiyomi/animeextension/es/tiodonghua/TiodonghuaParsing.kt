package eu.kanade.tachiyomi.animeextension.es.tiodonghua

import eu.kanade.tachiyomi.animesource.model.Hoster
import eu.kanade.tachiyomi.animesource.model.SAnime
import eu.kanade.tachiyomi.animesource.model.SEpisode
import org.jsoup.nodes.Document

internal object TiodonghuaParsing {

    private val EPISODE_REGEX = Regex("""Capítulo\s+(\d+(?:\.\d+)?)""")

    fun details(document: Document): SAnime {
        val titleElement = document.selectFirst("h1")
        return SAnime.create().apply {
            title = titleElement?.text()?.trim().orEmpty()
            description = document.selectFirst("p.leading-relaxed.max-w-3xl")?.text()
                ?: document.selectFirst("meta[property=og:description]")?.attr("content")
            genre = document.select("a[href^=\"/explorar?genre=\"]").joinToString { it.text() }
            thumbnail_url = document.select("meta[property=og:image]")
                .firstOrNull { "/posters/" in it.attr("content") }
                ?.attr("content")
                ?: document.selectFirst("meta[property=og:image]")?.attr("content")
            status = when {
                titleElement?.previousElementSibling()?.text()?.contains("En Emisión", true) == true -> SAnime.ONGOING
                titleElement?.previousElementSibling()?.text()?.contains("Finalizado", true) == true -> SAnime.COMPLETED
                else -> SAnime.UNKNOWN
            }
        }
    }

    fun hosters(document: Document): List<Hoster> = NextJsPayload.sourceList(document).mapNotNull { source ->
        if (!source.embedUrl.startsWith("http")) return@mapNotNull null
        Hoster(
            hosterUrl = source.embedUrl,
            hosterName = source.server.name.ifBlank { source.name }.ifBlank { "Servidor" },
        )
    }.distinctBy { it.hosterUrl }

    fun staticEpisodes(document: Document): List<SEpisode> = document.select("a[href^=\"/ver/\"]").mapNotNull { element ->
        val number = EPISODE_REGEX.find(element.text())?.groupValues?.get(1)?.toFloatOrNull() ?: return@mapNotNull null
        SEpisode.create().apply {
            setUrlWithoutDomain(element.attr("abs:href"))
            name = "Episodio ${numberText(number)}"
            episode_number = number
        }
    }.distinctBy { it.url }.sortedByDescending { it.episode_number }

    fun numberText(number: Float): String = if (number % 1 == 0F) number.toInt().toString() else number.toString()
}
