package eu.kanade.tachiyomi.animeextension.es.tiodonghua

import eu.kanade.tachiyomi.animesource.model.Hoster
import eu.kanade.tachiyomi.animesource.model.SAnime
import eu.kanade.tachiyomi.animesource.model.SEpisode
import org.jsoup.nodes.Document

internal object TiodonghuaParsing {

    fun details(document: Document): SAnime = SAnime.create()

    fun hosters(document: Document): List<Hoster> = emptyList()

    fun staticEpisodes(document: Document): List<SEpisode> = emptyList()

    fun numberText(number: Float): String = if (number % 1 == 0F) number.toInt().toString() else number.toString()
}
