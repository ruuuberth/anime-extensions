package eu.kanade.tachiyomi.animeextension.all.newgrounds

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class VisualLinksResponse(
    val simples: Map<String, Map<String, VisualLink>> = emptyMap(),
)

@Serializable
data class VisualLink(
    val id: String,
    val title: String,
    val user: VisualLinkUser,
)

@Serializable
data class VisualLinkUser(
    @SerialName("user_name") val userName: String,
)

@Serializable
data class VideoSourcesResponse(
    val sources: Map<String, List<VideoSourceEntry>> = emptyMap(),
)

@Serializable
data class VideoSourceEntry(
    val src: String,
)
