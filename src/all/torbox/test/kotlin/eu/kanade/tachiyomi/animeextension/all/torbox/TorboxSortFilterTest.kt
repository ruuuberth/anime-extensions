package eu.kanade.tachiyomi.animeextension.all.torbox

import eu.kanade.tachiyomi.animesource.model.AnimeFilter
import org.junit.Assert.assertEquals
import org.junit.Test

class TorboxSortFilterTest {

    @Test
    fun `stored index maps to the matching sort type`() {
        val index = Torbox.SortType.entries.indexOf(Torbox.SortType.Size)
        val filter = Torbox.SortFilter(Torbox.SortType.Size, false)
        filter.state = AnimeFilter.Sort.Selection(index, false)

        assertEquals(Torbox.SortType.Size to false, filter.getSelection())
    }

    @Test
    fun `index past the last sort type falls back to default`() {
        val filter = Torbox.SortFilter()
        filter.state = AnimeFilter.Sort.Selection(Torbox.SortType.entries.size, true)

        assertEquals(Torbox.SortType.Default to true, filter.getSelection())
    }

    @Test
    fun `negative index falls back to default and keeps the order`() {
        val filter = Torbox.SortFilter()
        filter.state = AnimeFilter.Sort.Selection(-1, false)

        assertEquals(Torbox.SortType.Default to false, filter.getSelection())
    }

    @Test
    fun `missing selection falls back to default`() {
        val filter = Torbox.SortFilter()
        filter.state = null

        assertEquals(Torbox.SortType.Default to true, filter.getSelection())
    }
}
