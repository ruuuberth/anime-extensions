package keiyoushi.utils

import org.junit.Assert.assertEquals
import org.junit.Test
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

class DateTest {
    private fun formatter(): SimpleDateFormat = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
        timeZone = TimeZone.getTimeZone("UTC")
    }

    @Test
    fun `returns zero for null`() {
        assertEquals(0L, formatter().tryParse(null))
    }

    @Test
    fun `returns zero for unparseable input`() {
        assertEquals(0L, formatter().tryParse("not-a-date"))
        assertEquals(0L, formatter().tryParse(""))
    }

    @Test
    fun `returns timestamp for valid input`() {
        assertEquals(1_798_070_400_000L, formatter().tryParse("2026-12-24"))
        assertEquals(0L, formatter().tryParse("1970-01-01"))
    }
}
