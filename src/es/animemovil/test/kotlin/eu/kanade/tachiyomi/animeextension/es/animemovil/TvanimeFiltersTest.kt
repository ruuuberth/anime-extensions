package eu.kanade.tachiyomi.animeextension.es.animemovil

import eu.kanade.tachiyomi.animesource.model.AnimeFilterList
import org.junit.Assert.assertEquals
import org.junit.Test

class TvanimeFiltersTest {

    @Test
    fun `default filters add no search parameters`() {
        val parameters = TvanimeFilters.getSearchQuery("  ", TvanimeFilters.FILTER_LIST).parameters()

        assertEquals(emptyList<Pair<String, String>>(), parameters)
    }

    @Test
    fun `empty filter list falls back to the defaults without parameters`() {
        val parameters = TvanimeFilters.getSearchQuery("", AnimeFilterList()).parameters()

        assertEquals(emptyList<Pair<String, String>>(), parameters)
    }

    @Test
    fun `selected filters use the platform query values`() {
        val filters = TvanimeFilters.FILTER_LIST
        filters.filterIsInstance<TvanimeFilters.GenreFilter>().single().state = 2
        filters.filterIsInstance<TvanimeFilters.StatusFilter>().single().state = 2
        filters.filterIsInstance<TvanimeFilters.TypeFilter>().single().state = 3

        val parameters = TvanimeFilters.getSearchQuery("  ", filters).parameters()

        assertEquals(
            listOf("genre" to "accion", "status" to "airing", "type" to "OVA"),
            parameters,
        )
    }

    @Test
    fun `text search ignores the other filters`() {
        val filters = TvanimeFilters.FILTER_LIST
        filters.filterIsInstance<TvanimeFilters.GenreFilter>().single().state = 2

        val parameters = TvanimeFilters.getSearchQuery("  naruto  ", filters).parameters()

        assertEquals(listOf("q" to "naruto"), parameters)
    }

    @Test
    fun `text search ignores every active filter`() {
        val filters = TvanimeFilters.FILTER_LIST
        filters.filterIsInstance<TvanimeFilters.GenreFilter>().single().state = 2
        filters.filterIsInstance<TvanimeFilters.StatusFilter>().single().state = 2
        filters.filterIsInstance<TvanimeFilters.TypeFilter>().single().state = 3

        val parameters = TvanimeFilters.getSearchQuery("  naruto  ", filters).parameters()

        assertEquals(listOf("q" to "naruto"), parameters)
    }
}
