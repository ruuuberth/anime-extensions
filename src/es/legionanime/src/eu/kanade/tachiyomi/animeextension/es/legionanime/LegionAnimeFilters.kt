package eu.kanade.tachiyomi.animeextension.es.legionanime

import eu.kanade.tachiyomi.animesource.model.AnimeFilter
import eu.kanade.tachiyomi.animesource.model.AnimeFilterList
import keiyoushi.utils.firstInstanceOrNull

internal object LegionAnimeFilters {

    data class SearchParams(
        val genre: String,
        val excludeGenre: String,
        val studio: String,
        val status: String,
        val orderBy: String,
    )

    open class UriPartFilter(
        displayName: String,
        private val options: Array<Pair<String, String>>,
    ) : AnimeFilter.Select<String>(displayName, options.map { it.first }.toTypedArray()) {
        fun value(): String = options[state].second
    }

    class TagCheckBox(tag: String) : AnimeFilter.CheckBox(tag, false)

    private fun checkboxesFrom(tagArray: Map<String, Int>): List<TagCheckBox> = tagArray.map { TagCheckBox(it.key) }

    class TagFilter(name: String, checkBoxes: List<TagCheckBox>) : AnimeFilter.Group<TagCheckBox>(name, checkBoxes)

    class StudioFilter(name: String, checkBoxes: List<TagCheckBox>) : AnimeFilter.Group<TagCheckBox>(name, checkBoxes)

    class ExcludeTagFilter(name: String, checkBoxes: List<TagCheckBox>) : AnimeFilter.Group<TagCheckBox>(name, checkBoxes)

    class StateFilter :
        UriPartFilter(
            "Estado",
            arrayOf(
                Pair("<Seleccionar>", ""),
                Pair("Emision", "1"),
                Pair("Finalizado", "2"),
                Pair("Proximamente", "3"),
            ),
        )

    class OrderByFilter :
        UriPartFilter(
            "Ordenar Por",
            arrayOf(
                Pair("<Seleccionar>", ""),
                Pair("Fecha (Menor a Mayor)", "0"),
                Pair("Recientemente vistos por otros", "1"),
                Pair("Fecha (Mayor a Menor)", "2"),
                Pair("A-Z", "3"),
                Pair("Más Visitado", "4"),
                Pair("Z-A", "5"),
                Pair("Mejor Calificación", "6"),
                Pair("Peor Calificación", "7"),
                Pair("Últimos Agregados en app", "8"),
                Pair("Primeros Agregados en app", "9"),
            ),
        )

    val FILTER_LIST: AnimeFilterList
        get() = AnimeFilterList(
            TagFilter("Generos", checkboxesFrom(GENRES)),
            OrderByFilter(),
            StateFilter(),
            StudioFilter("Estudio", checkboxesFrom(STUDIOS_MAP)),
            ExcludeTagFilter("Excluir Genero", checkboxesFrom(GENRES)),
        )

    fun searchParams(filters: AnimeFilterList): SearchParams {
        val effective = if (filters.isEmpty()) FILTER_LIST else filters
        val genre = effective.firstInstanceOrNull<TagFilter>()?.state
            ?.filter { it.state }
            ?.map { it.name }
            .orEmpty()
        val excludeGenre = effective.firstInstanceOrNull<ExcludeTagFilter>()?.state
            ?.filter { it.state }
            ?.map { it.name }
            .orEmpty()
        val studio = effective.firstInstanceOrNull<StudioFilter>()?.state
            ?.filter { it.state }
            ?.map { it.name }
            .orEmpty()
        return SearchParams(
            genre = joinIds(genre, GENRES),
            excludeGenre = joinIds(excludeGenre, GENRES),
            studio = joinIds(studio, STUDIOS_MAP, fallback = "0"),
            status = effective.firstInstanceOrNull<StateFilter>()?.value().orEmpty(),
            orderBy = effective.firstInstanceOrNull<OrderByFilter>()?.value().orEmpty(),
        )
    }

    private fun joinIds(selected: List<String>, ids: Map<String, Int>, fallback: String = ""): String = selected
        .mapNotNull { ids[it] }
        .joinToString(",")
        .ifEmpty { fallback }
}
