package eu.kanade.tachiyomi.animeextension.en.anichi

import eu.kanade.tachiyomi.multisrc.anikototheme.AnikotoTheme
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element

internal object AnichiParsing {

    data class RelatedAnime(
        val url: String,
        val title: String,
        val thumbnailUrl: String?,
    )

    suspend fun loadRelated(
        document: Document,
        currentAnimePath: String,
        animeId: String?,
        watchOrderItemSelector: String,
        recommendedSectionSelector: String,
        loadWatchOrder: suspend (String) -> Document,
        title: (Element) -> String,
        logFailure: (String, Exception) -> Unit,
    ): List<RelatedAnime> {
        val resultList = mutableListOf<RelatedAnime>()

        if (!animeId.isNullOrBlank()) {
            try {
                val relatedDoc = loadWatchOrder(animeId)
                addItems(relatedDoc.select(watchOrderItemSelector), currentAnimePath, title, resultList)
            } catch (e: Exception) {
                logFailure("Failed to load watch order for anime $animeId", e)
            }
        }

        document.select(recommendedSectionSelector).firstOrNull {
            it.select("h2").text().contains("Recommended", ignoreCase = true)
        }?.select(".item")?.let { elements ->
            addItems(elements, currentAnimePath, title, resultList)
        }

        return resultList.distinctBy { it.url }
    }

    fun extractAnimePath(href: String?): String? {
        if (href.isNullOrBlank()) return null
        val path = try {
            href.substringBefore("?").toHttpUrl().encodedPath
        } catch (_: Exception) {
            return null
        }
        return EP_URL_SUFFIX_REGEX.replace(path, "").takeIf { it.startsWith("/watch/") || it.startsWith("/anime/") }
    }

    fun extractThumbnail(element: Element): String? = element.selectFirst("img")
        ?.let {
            it.attr("data-src")
                .ifBlank {
                    it.attr("src")
                }
        }

    private fun addItems(
        elements: List<Element>,
        currentAnimePath: String,
        title: (Element) -> String,
        target: MutableList<RelatedAnime>,
    ) {
        elements.forEach { element ->
            val href = element.selectFirst("a[href]")?.attr("href") ?: return@forEach
            val path = extractAnimePath(href) ?: return@forEach
            if (path == currentAnimePath) return@forEach
            val nameElement = element.selectFirst(".info .name") ?: return@forEach
            target.add(
                RelatedAnime(
                    url = path,
                    title = title(nameElement),
                    thumbnailUrl = extractThumbnail(element),
                ),
            )
        }
    }

    private val EP_URL_SUFFIX_REGEX = AnikotoTheme.EP_URL_SUFFIX_REGEX
}
