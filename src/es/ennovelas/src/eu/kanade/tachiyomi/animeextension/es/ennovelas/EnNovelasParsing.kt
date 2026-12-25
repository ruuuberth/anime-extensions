package eu.kanade.tachiyomi.animeextension.es.ennovelas

import eu.kanade.tachiyomi.animesource.model.SEpisode
import kotlinx.coroutines.CancellationException
import org.jsoup.nodes.Document

internal object EnNovelasParsing {

    data class Season(
        val id: String,
        val number: String,
    )

    data class Episode(
        val url: String,
        val name: String,
        val number: Float,
    )

    data class Failure(
        val season: Season,
        val error: Exception,
    )

    data class ParseResult(
        val episodes: List<Episode>,
        val failures: List<Failure>,
    )

    fun loadEpisodes(document: Document, fetchSeason: (Season) -> Document): ParseResult {
        val seasons = seasons(document)
        if (seasons.isEmpty()) {
            return parseEpisodes(document)
        }
        val episodes = mutableListOf<Episode>()
        val failures = mutableListOf<Failure>()
        var nextNumber = 1F
        seasons.forEach { season ->
            val seasonDocument = try {
                fetchSeason(season)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                failures.add(Failure(season, e))
                return@forEach
            }
            seasonDocument.select(".block-post").forEach { element ->
                try {
                    val episodeNumber = digits(element.selectFirst("a .episodeNum span:nth-child(2)")!!.text()).ifEmpty { nextNumber.toString() }
                    episodes.add(
                        Episode(
                            url = element.selectFirst("a")!!.attr("href"),
                            name = "T${season.number} - E$episodeNumber - Cap" + element.selectFirst("a .title")!!.text().substringAfter("Cap"),
                            number = nextNumber,
                        ),
                    )
                    nextNumber += 1
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    failures.add(Failure(season, e))
                }
            }
        }
        return ParseResult(episodes, failures)
    }

    fun toSEpisodes(
        result: ParseResult,
        logFailure: (String, Exception) -> Unit,
        createEpisode: () -> SEpisode,
        setUrlWithoutDomain: SEpisode.(String) -> Unit,
    ): List<SEpisode> {
        result.failures.forEach { failure ->
            val message = if (failure.season.id.isEmpty() && failure.season.number.isEmpty()) {
                "Failed to parse episodes on a page without seasons"
            } else {
                "Failed to load episodes for season ${failure.season.number} (seriesID=${failure.season.id})"
            }
            logFailure(message, failure.error)
        }
        return result.episodes.map { episode ->
            createEpisode().apply {
                setUrlWithoutDomain(episode.url)
                name = episode.name
                episode_number = episode.number
            }
        }.reversed()
    }

    private fun seasons(document: Document): List<Season> = document.select(".listSeasons li[data-season]").map {
        Season(it.attr("data-season"), digits(it.text()))
    }.reversed()

    private fun parseEpisodes(document: Document): ParseResult {
        val episodes = mutableListOf<Episode>()
        val failures = mutableListOf<Failure>()
        document.select(".block-post").forEach { element ->
            try {
                val link = element.selectFirst("a") ?: error("Missing episode link")
                val url = link.attr("href")
                require(url.isNotBlank()) { "Missing episode link" }
                val title = link.selectFirst(".title")?.text()
                require(!title.isNullOrBlank()) { "Missing episode title" }
                val badge = link.selectFirst(".episodeNum span:nth-child(2)")?.text()
                val episodeNumber = digits(badge.orEmpty()).toFloatOrNull()
                    ?: throw IllegalArgumentException("Invalid episode number: $badge")
                episodes.add(
                    Episode(
                        url = url,
                        name = "Cap" + title.substringAfter("Cap"),
                        number = episodeNumber,
                    ),
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                failures.add(Failure(Season("", ""), e))
            }
        }
        return ParseResult(episodes, failures)
    }

    private fun digits(text: String): String = text.filter { it.isDigit() }
}
