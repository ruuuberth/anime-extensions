package eu.kanade.tachiyomi.animeextension.es.tiodonghua

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
internal class SeasonDto(
    @SerialName("season_number") val seasonNumber: Int = 1,
    val episodes: List<EpisodeDto> = emptyList(),
)

@Serializable
internal class EpisodeDto(
    val id: Int = 0,
    @SerialName("episode_number") val number: Float = 0F,
    @SerialName("published_at") val publishedAt: String? = null,
)

@Serializable
internal class SourceDto(
    val name: String = "",
    val server: ServerDto = ServerDto(),
    @SerialName("embed_url") val embedUrl: String = "",
)

@Serializable
internal class ServerDto(val name: String = "")
