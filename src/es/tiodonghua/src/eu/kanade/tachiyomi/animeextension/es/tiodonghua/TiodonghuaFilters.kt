package eu.kanade.tachiyomi.animeextension.es.tiodonghua

import eu.kanade.tachiyomi.animesource.model.AnimeFilter
import eu.kanade.tachiyomi.animesource.model.AnimeFilterList

internal object TiodonghuaFilters {

    open class QueryPartFilter(
        displayName: String,
        private val options: Array<Pair<String, String>>,
    ) : AnimeFilter.Select<String>(
        displayName,
        options.map { it.first }.toTypedArray(),
    ) {
        fun value(): String = options[state].second
    }

    class StatusFilter : QueryPartFilter("Estado", STATUS)
    class YearFilter : QueryPartFilter("Año de estreno", YEARS)
    class SortFilter : QueryPartFilter("Ordenar por", SORT)

    class GenreCheckBox(name: String, val slug: String) : AnimeFilter.CheckBox(name)

    class GenresFilter :
        AnimeFilter.Group<GenreCheckBox>(
            "Géneros",
            GENRES.map { (name, slug) -> GenreCheckBox(name, slug) },
        )

    val FILTER_LIST: AnimeFilterList
        get() = AnimeFilterList(
            StatusFilter(),
            YearFilter(),
            SortFilter(),
            GenresFilter(),
        )

    fun getSearchParameters(query: String, filters: AnimeFilterList): CatalogQuery {
        val status = filters.filterIsInstance<StatusFilter>().firstOrNull()?.value().orEmpty()
        val year = filters.filterIsInstance<YearFilter>().firstOrNull()?.value().orEmpty()
        val sort = filters.filterIsInstance<SortFilter>().firstOrNull()?.value() ?: "latest"
        val genres = filters.filterIsInstance<GenresFilter>().firstOrNull()
            ?.state
            ?.filter { it.state }
            ?.map { it.slug }
            .orEmpty()
        return CatalogQuery(query.trim(), status, year, sort, genres)
    }

    private val STATUS = arrayOf(
        "Todos" to "",
        "En emisión" to "ongoing",
        "Finalizados" to "completed",
        "Próximamente" to "upcoming",
    )

    private val YEARS = arrayOf(
        "Todos los años" to "",
        "2026" to "2026",
        "2025" to "2025",
        "2024" to "2024",
        "2023" to "2023",
        "2022" to "2022",
        "Anteriores a 2022" to "before_2022",
    )

    private val SORT = arrayOf(
        "Más recientes" to "latest",
        "Más vistos" to "popular",
        "Mejor calificados" to "rating",
        "Nombre (A - Z)" to "az",
        "Nombre (Z - A)" to "za",
    )

    private val GENRES = arrayOf(
        "Acción" to "accion",
        "Artes Marciales (Wuxia)" to "artes-marciales-wuxia",
        "Aventura" to "aventura",
        "Ciencia Ficción" to "ciencia-ficcion",
        "Comedia" to "comedia",
        "Cultivo" to "cultivo",
        "Demonios" to "demonios",
        "Dioses e Inmortales" to "dioses-e-inmortales",
        "Drama" to "drama",
        "Escolar" to "escolar",
        "Fantasía Oriental (Xuanhuan)" to "fantasia-oriental-xuanhuan",
        "Harem" to "harem",
        "Histórico" to "historico",
        "Lucha" to "lucha",
        "Magia" to "magia",
        "Militar" to "militar",
        "Misterio" to "misterio",
        "Mitología" to "mitologia",
        "Reencarnación" to "reencarnacion",
        "Romance" to "romance",
        "Seinen" to "seinen",
        "Shonen" to "shonen",
        "Sobrenatural" to "sobrenatural",
        "Superpoderes" to "superpoderes",
        "Venganza" to "venganza",
    )
}
