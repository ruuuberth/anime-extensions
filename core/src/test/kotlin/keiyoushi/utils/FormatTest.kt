package keiyoushi.utils

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import java.util.Locale

class FormatTest {
    private lateinit var previousLocale: Locale

    @Before
    fun setUp() {
        previousLocale = Locale.getDefault()
        Locale.setDefault(Locale.US)
    }

    @After
    fun tearDown() {
        Locale.setDefault(previousLocale)
    }

    @Test
    fun `formats gigabytes`() {
        assertEquals("1.00 GB", 1_000_000_000L.formatBytes())
        assertEquals("1.50 GB", 1_500_000_000L.formatBytes())
    }

    @Test
    fun `formats megabytes`() {
        assertEquals("1.00 MB", 1_000_000L.formatBytes())
        assertEquals("2.50 MB", 2_500_000L.formatBytes())
    }

    @Test
    fun `formats kilobytes`() {
        assertEquals("1.00 KB", 1_000L.formatBytes())
        assertEquals("1.50 KB", 1_500L.formatBytes())
    }

    @Test
    fun `formats bytes`() {
        assertEquals("2 bytes", 2L.formatBytes())
        assertEquals("999 bytes", 999L.formatBytes())
    }

    @Test
    fun `formats one byte`() {
        assertEquals("1 byte", 1L.formatBytes())
    }

    @Test
    fun `returns empty for zero and negative values`() {
        assertEquals("", 0L.formatBytes())
        assertEquals("", (-1L).formatBytes())
        assertEquals("", Long.MIN_VALUE.formatBytes())
    }
}
