package eu.kanade.tachiyomi.animeextension.es.tiodonghua

import keiyoushi.utils.extractNextJs
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.jsoup.nodes.Document

/**
 * Season and hoster extraction from the site's Next.js hydration payload.
 *
 * It lives apart from the source class so it can be exercised by the module's unit tests
 * without an Android runtime.
 *
 * Every field of [SeasonDto] and [SourceDto] is optional, so the predicate cannot be inferred
 * from their serial descriptors: it has to describe the payload shape explicitly.
 */
internal object NextJsPayload {

    /** Matches a season array: `[{ "season_number": 1, "episodes": [{ "id": … }] }]`. */
    val seasons: (JsonElement) -> Boolean = { element ->
        element is JsonArray && (element.firstOrNull() as? JsonObject)?.get("episodes") is JsonArray
    }

    /** Matches a hoster array: `[{ "name": …, "server": { "name": … }, "embed_url": … }]`. */
    val sources: (JsonElement) -> Boolean = { element ->
        element is JsonArray && (element.firstOrNull() as? JsonObject)?.get("embed_url") is JsonPrimitive
    }

    fun seasonList(document: Document): List<SeasonDto> = document.extractNextJs<List<SeasonDto>>(seasons).orEmpty()

    fun sourceList(document: Document): List<SourceDto> = document.extractNextJs<List<SourceDto>>(sources).orEmpty()
}
