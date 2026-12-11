package eu.kanade.tachiyomi.animeextension.all.javgg

import keiyoushi.utils.tryParse
import org.jsoup.nodes.Document
import java.text.SimpleDateFormat
import java.util.Locale

internal object JavggParsing {

    data class EpisodeInfo(
        val url: String,
        val dateUpload: Long,
    )

    fun episodes(document: Document): List<EpisodeInfo> {
        val dateFormat = SimpleDateFormat("MMM. dd, yyyy", Locale.ENGLISH)
        return if (document.select(".dooplay_player_option").any()) {
            listOf(
                EpisodeInfo(
                    url = document.location(),
                    dateUpload = dateFormat.tryParse(
                        document.selectFirst("span.date[itemprop=dateCreated]")?.text(),
                    ),
                ),
            )
        } else {
            emptyList()
        }
    }
}
