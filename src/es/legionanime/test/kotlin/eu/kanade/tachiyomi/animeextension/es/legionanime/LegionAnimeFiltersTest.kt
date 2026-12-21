package eu.kanade.tachiyomi.animeextension.es.legionanime

import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.Assert.assertEquals
import org.junit.Test

class LegionAnimeFiltersTest {

    @Test
    fun `default filters use empty values and zero studio`() {
        val params = LegionAnimeFilters.searchParams(LegionAnimeFilters.FILTER_LIST)

        assertEquals("", params.genre)
        assertEquals("", params.excludeGenre)
        assertEquals("0", params.studio)
        assertEquals("", params.status)
        assertEquals("", params.orderBy)
    }

    @Test
    fun `selected filters join mapped ids with commas`() {
        val filters = LegionAnimeFilters.FILTER_LIST
        val genres = filters.filterIsInstance<LegionAnimeFilters.TagFilter>().single()
        genres.state.single { it.name == "Acción" }.state = true
        genres.state.single { it.name == "Comedia" }.state = true
        val exclude = filters.filterIsInstance<LegionAnimeFilters.ExcludeTagFilter>().single()
        exclude.state.single { it.name == "Drama" }.state = true
        val studios = filters.filterIsInstance<LegionAnimeFilters.StudioFilter>().single()
        studios.state.single { it.name == "TMS Entertainment" }.state = true
        filters.filterIsInstance<LegionAnimeFilters.StateFilter>().single().state = 1
        filters.filterIsInstance<LegionAnimeFilters.OrderByFilter>().single().state = 3

        val params = LegionAnimeFilters.searchParams(filters)

        assertEquals("1,12", params.genre)
        assertEquals("13", params.excludeGenre)
        assertEquals("4", params.studio)
        assertEquals("1", params.status)
        assertEquals("3", params.orderBy)
    }

    @Test
    fun `selected filters encode comma joined ids once in the search url`() {
        val filters = LegionAnimeFilters.FILTER_LIST
        val genres = filters.filterIsInstance<LegionAnimeFilters.TagFilter>().single()
        genres.state.single { it.name == "Acción" }.state = true
        genres.state.single { it.name == "Comedia" }.state = true
        val studios = filters.filterIsInstance<LegionAnimeFilters.StudioFilter>().single()
        studios.state.single { it.name == "TMS Entertainment" }.state = true
        val params = LegionAnimeFilters.searchParams(filters)

        val url = LegionAnimeUrls.search(
            baseUrl = "https://legionanime.club",
            page = 2,
            query = "a & b",
            genre = params.genre,
            orderBy = params.orderBy,
            excludeGenre = params.excludeGenre,
            studio = params.studio,
            status = params.status,
        ).toHttpUrl()

        assertEquals("1,12", url.queryParameter("genre"))
        assertEquals("4", url.queryParameter("studio"))
        assertEquals("a & b", url.queryParameter("search"))
        assertEquals("24", url.queryParameter("page"))
    }
}
