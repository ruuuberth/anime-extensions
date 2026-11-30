package eu.kanade.tachiyomi.animeextension.es.samatodenvideos

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
internal data class BloggerRoot(
    val entry: BloggerEntry? = null,
    val feed: BloggerFeed? = null,
)

@Serializable
internal data class BloggerFeed(
    val entry: List<BloggerEntry> = emptyList(),
    @SerialName("openSearch\$totalResults") val totalResults: BloggerValue? = null,
    @SerialName("openSearch\$startIndex") val startIndex: BloggerValue? = null,
    @SerialName("openSearch\$itemsPerPage") val itemsPerPage: BloggerValue? = null,
)

@Serializable
internal data class BloggerValue(
    @SerialName("\$t") val value: String? = null,
)

@Serializable
internal data class BloggerEntry(
    val content: BloggerValue? = null,
    val title: BloggerValue? = null,
    val published: BloggerValue? = null,
    @SerialName("media\$thumbnail") val mediaThumbnail: BloggerThumbnail? = null,
    val category: List<BloggerCategory> = emptyList(),
    val link: List<BloggerLink> = emptyList(),
)

@Serializable
internal data class BloggerThumbnail(
    val url: String? = null,
)

@Serializable
internal data class BloggerCategory(
    val term: String? = null,
)

@Serializable
internal data class BloggerLink(
    val rel: String? = null,
    val href: String? = null,
)

@Serializable
internal data class EpisodePayload(
    val videoUrl: String,
    val thumbnail: String? = null,
    val referer: String? = null,
)
