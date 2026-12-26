package eu.kanade.tachiyomi.animeextension.ar.donghuarabic

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
internal data class AnimeDto(
    val id: String = "",
    val title: String? = null,
    @SerialName("title_en")
    val titleEn: String? = null,
    val description: String? = null,
    @SerialName("cover_image")
    val coverImage: String? = null,
    @SerialName("banner_image")
    val bannerImage: String? = null,
    val genres: List<String>? = null,
    @SerialName("episodes_count")
    val episodesCount: Int? = null,
    val rating: Double? = null,
    val status: String? = null,
    val year: Int? = null,
    val slug: String = "",
    @SerialName("created_at")
    val createdAt: String? = null,
    @SerialName("is_published")
    val isPublished: Boolean? = null,
)

@Serializable
internal data class AnimeIdDto(
    val id: String = "",
)

@Serializable
internal data class EpisodeDto(
    val id: String = "",
    @SerialName("anime_id")
    val animeId: String = "",
    @SerialName("episode_number")
    val episodeNumber: Double? = null,
    @SerialName("episode_end")
    val episodeEnd: Double? = null,
    val quality: String? = null,
    val title: String? = null,
    @SerialName("created_at")
    val createdAt: String? = null,
    @SerialName("show_in_latest_updates")
    val showInLatestUpdates: Boolean? = null,
    @SerialName("is_published")
    val isPublished: Boolean? = null,
    @SerialName("content_type")
    val contentType: String? = null,
    @SerialName("video_sources")
    val videoSources: List<VideoSourceDto>? = null,
)

@Serializable
internal data class VideoSourceDto(
    val name: String = "",
    val url: String = "",
)

@Serializable
internal data class VideasEmbedDto(
    val items: List<VideasEmbedItem> = emptyList(),
    @SerialName("playback_token")
    val playbackToken: String = "",
    @SerialName("session_id")
    val sessionId: String = "",
)

@Serializable
internal data class VideasEmbedItem(
    val asset: VideasAsset = VideasAsset(),
)

@Serializable
internal data class VideasAsset(
    val uid: String = "",
)

@Serializable
internal data class VideasPlaybackRequest(
    @SerialName("asset_id")
    val assetId: String,
    @SerialName("playback_token")
    val playbackToken: String,
    @SerialName("session_id")
    val sessionId: String,
)

@Serializable
internal data class VideasPlaybackDto(
    @SerialName("hls_url")
    val hlsUrl: VideasUrlDto? = null,
)

@Serializable
internal data class VideasUrlDto(
    val url: String = "",
)
