package eu.kanade.tachiyomi.animeextension.es.animemovil

import eu.kanade.tachiyomi.animesource.model.AnimeFilter
import eu.kanade.tachiyomi.animesource.model.AnimeFilterList
import keiyoushi.utils.firstInstanceOrNull

internal object TvanimeFilters {

    open class UriPartFilter(
        displayName: String,
        private val options: Array<Pair<String, String>>,
    ) : AnimeFilter.Select<String>(displayName, options.map { it.first }.toTypedArray()) {
        fun value(): String = options[state].second
    }

    class GenreFilter : UriPartFilter("Géneros", GENRES)
    class TypeFilter : UriPartFilter("Tipos", TYPES)
    class StatusFilter : UriPartFilter("Estados", STATUSES)

    val FILTER_LIST: AnimeFilterList
        get() = AnimeFilterList(
            AnimeFilter.Header("La busqueda por texto ignora el filtro"),
            GenreFilter(),
            TypeFilter(),
            StatusFilter(),
        )

    fun getSearchQuery(query: String, filters: AnimeFilterList): SearchQuery {
        val effective = if (filters.isEmpty()) FILTER_LIST else filters
        return SearchQuery(
            text = query,
            genre = effective.firstInstanceOrNull<GenreFilter>()?.value().orEmpty(),
            status = effective.firstInstanceOrNull<StatusFilter>()?.value().orEmpty(),
            type = effective.firstInstanceOrNull<TypeFilter>()?.value().orEmpty(),
        )
    }

    private val GENRES = arrayOf(
        "Seleccionar" to "",
        "3D" to "3d",
        "Acción" to "accion",
        "Ahegao" to "ahegao",
        "Anal" to "anal",
        "Antropomórfico" to "antropomorfico",
        "Artes Marciales" to "artes-marciales",
        "Aventura" to "aventura",
        "Bondage" to "bondage",
        "Carreras" to "carreras",
        "Casadas" to "casadas",
        "Chikan" to "chikan",
        "Ciencia Ficción" to "ciencia-ficcion",
        "Comedia" to "comedia",
        "Deportes" to "deportes",
        "Detectives" to "detectives",
        "Drama" to "drama",
        "Ecchi" to "ecchi",
        "Elenco Adulto" to "elenco-adulto",
        "Elfas" to "elfas",
        "Enfermeras" to "enfermeras",
        "Escolares" to "escolares",
        "Espacial" to "espacial",
        "Fantasía" to "fantasia",
        "Futanari" to "futanari",
        "Gal" to "gal",
        "Gore" to "gore",
        "Gourmet" to "gourmet",
        "Hardcore" to "hardcore",
        "Harem" to "harem",
        "Histórico" to "historico",
        "Idols (Hombre)" to "idols-hombre",
        "Idols (Mujer)" to "idols-mujer",
        "Incesto" to "incesto",
        "Infantil" to "infantil",
        "Isekai" to "isekai",
        "Josei" to "josei",
        "Juegos Estrategia" to "juegos-estrategia",
        "Juegos Sexuales" to "juegos-sexuales",
        "Mahou Shoujo" to "mahou-shoujo",
        "Maids" to "maids",
        "Mecha" to "mecha",
        "Milfs" to "milfs",
        "Militar" to "militar",
        "Misterio" to "misterio",
        "Mitología" to "mitologia",
        "Música" to "musica",
        "Netorare" to "netorare",
        "Ninfomania" to "ninfomania",
        "Ninjas" to "ninjas",
        "Orgias" to "orgias",
        "Oyakodon" to "oyakodon",
        "Paizuri" to "paizuri",
        "Parodia" to "parodia",
        "Petit" to "petit",
        "Psicológico" to "psicologico",
        "Recuentos de la Vida" to "recuentos-de-la-vida",
        "Romance" to "romance",
        "Samurai" to "samurai",
        "Seinen" to "seinen",
        "Shota" to "shota",
        "Shoujo" to "shoujo",
        "Shoujo Ai" to "shoujo-ai",
        "Shounen" to "shounen",
        "Shounen Ai" to "shounen-ai",
        "Sobrenatural" to "sobrenatural",
        "Softcore" to "softcore",
        "Succubus" to "succubus",
        "Superpoderes" to "superpoderes",
        "Suspenso" to "suspenso",
        "Teacher" to "teacher",
        "Tentaculos" to "tentaculos",
        "Terror" to "terror",
        "Tetonas" to "tetonas",
        "Threesome" to "threesome",
        "Vampiros" to "vampiros",
        "Vanilla" to "vanilla",
        "Violacion" to "violacion",
        "Virgenes" to "virgenes",
        "Yaoi" to "yaoi",
        "Yuri" to "yuri",
    )

    private val TYPES = arrayOf(
        "Seleccionar" to "",
        "Especial" to "Especial",
        "ONA" to "ONA",
        "OVA" to "OVA",
        "Película" to "Película",
        "TV Anime" to "TV Anime",
    )

    private val STATUSES = arrayOf(
        "Seleccionar" to "",
        "Finalizado" to "finished",
        "En emisión" to "airing",
        "Próximamente" to "upcoming",
    )
}

internal data class SearchQuery(
    val text: String = "",
    val genre: String = "",
    val status: String = "",
    val type: String = "",
) {

    fun parameters(): List<Pair<String, String>> = buildList {
        if (text.isNotBlank()) {
            add("q" to text.trim())
        } else {
            if (genre.isNotBlank()) add("genre" to genre)
            if (status.isNotBlank()) add("status" to status)
            if (type.isNotBlank()) add("type" to type)
        }
    }
}
