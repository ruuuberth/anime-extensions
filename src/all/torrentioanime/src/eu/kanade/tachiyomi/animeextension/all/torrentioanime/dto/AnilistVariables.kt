package eu.kanade.tachiyomi.animeextension.all.torrentioanime.dto

import kotlinx.serialization.Serializable

@Serializable
data class AnilistVariables(
    val id: Int? = null,
    val page: Int? = null,
    val perPage: Int? = null,
    val sort: List<String>? = null,
    val status: List<String>? = null,
    val search: String? = null,
    val genres: List<String>? = null,
    val format: List<String>? = null,
    val year: String? = null,
    val season: String? = null,
    val seasonYear: Int? = null,
)
