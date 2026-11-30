package eu.kanade.tachiyomi.animeextension.es.tiodonghua

internal data class CatalogQuery(
    val text: String = "",
    val status: String = "",
    val year: String = "",
    val sort: String = "latest",
    val genres: List<String> = emptyList(),
) {

    fun parameters(): List<Pair<String, String>> = emptyList()
}
