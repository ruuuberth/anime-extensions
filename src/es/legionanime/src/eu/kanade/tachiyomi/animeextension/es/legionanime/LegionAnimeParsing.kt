package eu.kanade.tachiyomi.animeextension.es.legionanime

import eu.kanade.tachiyomi.animesource.model.SAnime
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

internal object LegionAnimeParsing {

    data class AnimeDetails(
        val title: String,
        val description: String?,
        val genre: String,
        val studioIds: List<Int>,
        val malId: String?,
        val status: String,
    )

    data class AnimeItem(
        val id: String,
        val title: String,
        val imageUrl: String?,
    )

    data class EpisodeItem(
        val id: String,
        val name: String,
        val releaseDate: String?,
    )

    data class PlayerItem(
        val server: String,
        val name: String,
    )

    fun details(json: Json, payload: String): AnimeDetails {
        val anime = decodeObject(json, payload)
            ?.get("response").asObject()
            ?.get("anime").asObject()

        return AnimeDetails(
            title = anime?.string("name").orEmpty(),
            description = anime?.string("synopsis"),
            genre = anime?.string("genres").orEmpty(),
            studioIds = anime?.string("studios")
                ?.split(",")
                ?.mapNotNull { it.trim().toIntOrNull() }
                .orEmpty(),
            malId = anime?.string("mal_id")?.takeIf { it.isNotBlank() },
            status = anime?.string("status").orEmpty(),
        )
    }

    fun jikanThumbnail(json: Json, payload: String): String? {
        val images = decodeObject(json, payload)
            ?.get("data").asObject()
            ?.get("images").asObject()
        val jpg = images?.get("jpg").asObject()

        return jpg?.string("large_image_url")?.takeIf { it.isNotBlank() }
    }

    fun episodes(json: Json, payload: String): List<EpisodeItem> {
        val episodes = decodeObject(json, payload)
            ?.get("response").asObject()
            ?.get("episodes").asArray()
            ?: return emptyList()

        return episodes.mapNotNull { element ->
            val item = element.asObject() ?: return@mapNotNull null
            val id = item.string("id")?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val name = item.string("name")?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            EpisodeItem(id, name, item.string("release_date"))
        }
    }

    fun animeItems(json: Json, payload: String): List<AnimeItem> {
        val items = decodeObject(json, payload)?.get("response").asArray() ?: return emptyList()

        return items.mapNotNull { element ->
            val item = element.asObject() ?: return@mapNotNull null
            val id = item.string("id")?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            AnimeItem(
                id = id,
                title = item.string("nombre").orEmpty(),
                imageUrl = item.string("img_url")?.takeIf { it.isNotBlank() },
            )
        }
    }

    fun players(json: Json, payload: String): List<PlayerItem> {
        val players = decodeObject(json, payload)
            ?.get("response").asObject()
            ?.get("players").asArray()
            ?: return emptyList()

        return players.mapNotNull { element ->
            val item = element.asObject() ?: return@mapNotNull null
            val server = item.string("option")?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val name = item.string("name")?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            PlayerItem(server, name)
        }
    }

    fun playerUrl(name: String): String = if (name.startsWith("F-")) {
        name.substringAfter("-")
    } else {
        name.substringAfter("-").reversed()
    }

    fun animeStatus(status: String): Int = when (status) {
        "En emisión" -> SAnime.ONGOING
        "Finalizado" -> SAnime.COMPLETED
        else -> SAnime.UNKNOWN
    }

    fun hasNextPage(hasMorePages: Boolean, itemCount: Int): Boolean = hasMorePages && itemCount > 0

    fun thumbnailUrl(imageUrl: String?, prefix: String): String? = imageUrl?.let { prefix + it }

    private fun decodeObject(json: Json, payload: String): JsonObject? = runCatching { json.decodeFromString<JsonObject>(payload) }.getOrNull()

    private fun JsonElement?.asObject(): JsonObject? = this as? JsonObject

    private fun JsonElement?.asArray(): JsonArray? = this as? JsonArray

    private fun JsonElement?.asString(): String? = (this as? JsonPrimitive)?.contentOrNull

    private fun JsonObject.string(key: String): String? = this[key].asString()
}
