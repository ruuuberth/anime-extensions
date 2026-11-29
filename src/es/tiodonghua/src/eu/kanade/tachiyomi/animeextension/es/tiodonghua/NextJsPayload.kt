package eu.kanade.tachiyomi.animeextension.es.tiodonghua

import keiyoushi.utils.extractNextJs
import org.jsoup.nodes.Document

/**
 * Season and hoster extraction from the site's Next.js hydration payload.
 *
 * It lives apart from the source class so it can be exercised by the module's unit tests
 * without an Android runtime.
 */
internal object NextJsPayload {

    fun seasonList(document: Document): List<SeasonDto> = document.extractNextJs<List<SeasonDto>>().orEmpty()

    fun sourceList(document: Document): List<SourceDto> = document.extractNextJs<List<SourceDto>>().orEmpty()
}
