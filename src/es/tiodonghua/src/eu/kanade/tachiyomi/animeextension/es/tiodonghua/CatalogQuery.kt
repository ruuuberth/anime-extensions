package eu.kanade.tachiyomi.animeextension.es.tiodonghua

internal data class CatalogQuery(
    val text: String = "",
    val status: String = "",
    val year: String = "",
    val sort: String = "latest",
    val genres: List<String> = emptyList(),
) {

    fun parameters(): List<Pair<String, String>> = buildList {
        if (text.isNotBlank()) add("q" to text.trim())
        if (status.isNotBlank()) add("status" to status)
        if (year.isNotBlank()) add("year" to year)
        if (sort.isNotBlank() && sort != "latest") add("sort" to sort)
        val selectedGenres = genres.filter(String::isNotBlank)
        if (selectedGenres.isNotEmpty()) add("genres" to selectedGenres.joinToString(","))
    }
}
