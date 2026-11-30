package eu.kanade.tachiyomi.animeextension.es.tiodonghua

import org.junit.Assert.assertEquals
import org.junit.Test

class TiodonghuaFiltersTest {

    @Test
    fun `default filters do not add query parameters`() {
        val parameters = TiodonghuaFilters.getSearchParameters("  ", TiodonghuaFilters.FILTER_LIST).parameters()

        assertEquals(emptyList<Pair<String, String>>(), parameters)
    }

    @Test
    fun `selected filters use the platform query values`() {
        val filters = TiodonghuaFilters.FILTER_LIST
        filters.filterIsInstance<TiodonghuaFilters.StatusFilter>().single().state = 2
        filters.filterIsInstance<TiodonghuaFilters.YearFilter>().single().state = 6
        filters.filterIsInstance<TiodonghuaFilters.SortFilter>().single().state = 2
        val genres = filters.filterIsInstance<TiodonghuaFilters.GenresFilter>().single()
        genres.state.single { it.name == "Acción" }.state = true
        genres.state.single { it.name == "Romance" }.state = true

        val parameters = TiodonghuaFilters.getSearchParameters("  cultivo  ", filters).parameters()

        assertEquals(
            listOf(
                "q" to "cultivo",
                "status" to "completed",
                "year" to "before_2022",
                "sort" to "rating",
                "genres" to "accion,romance",
            ),
            parameters,
        )
    }

    @Test
    fun `all platform genres are available`() {
        val genres = TiodonghuaFilters.FILTER_LIST
            .filterIsInstance<TiodonghuaFilters.GenresFilter>()
            .single()

        assertEquals(25, genres.state.size)
        assertEquals("accion", genres.state.first().slug)
        assertEquals("venganza", genres.state.last().slug)
    }
}
