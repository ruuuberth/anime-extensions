package eu.kanade.tachiyomi.animeextension.all.anizone

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AniZoneXDataTest {

    /** AniZone hex-escapes every double quote in the x-data payload. */
    private val q = """"""""

    private fun xData(vararg pairs: Pair<String, String>): String =
        pairs.joinToString(" ") { (key, value) -> "$key: JSON.parse('$value')" }

    /** A payload the size of a real AniZone listing, built without a network call. */
    private fun largePayload(key: String): String {
        val sb = StringBuilder("$key: JSON.parse('")
        repeat(4_000) { i ->
            sb.append(q).append('k').append(i).append(q).append(':').append(q).append('v').append(i).append(q).append(',')
        }
        sb.append("')")
        return sb.toString()
    }

    @Test
    fun `reads the argument of the requested key`() {
        val payload = xData("other" to "{a:1}", "items" to "[{id:1}]", "next" to "2")

        assertEquals("[{id:1}]", payload.findRawJsonParseArg("items"))
    }

    @Test
    fun `reads the first key of the attribute`() {
        val payload = xData("items" to "[{id:1}]", "other" to "{a:1}")

        assertEquals("[{id:1}]", payload.findRawJsonParseArg("items"))
    }

    @Test
    fun `keeps escaped quotes inside the argument`() {
        // The value ends on the first unescaped quote, not at the escaped ones.
        val payload = """title: JSON.parse('${q}He said ${q}hi${q}${q}')"""

        assertEquals("""${q}He said ${q}hi${q}${q}""", payload.findRawJsonParseArg("title"))
    }

    @Test
    fun `skips a doubled backslash before a quote`() {
        // "\\" followed by a quote is a literal backslash plus the closing quote, not an escaped one.
        val payload = """a: JSON.parse('x\\')"""

        assertEquals("""x\\""", payload.findRawJsonParseArg("a"))
    }

    @Test
    fun `tolerates whitespace between the key and the call`() {
        // The old regex allowed "\s*" there; the scanner must not get stricter.
        val payload = "items:\n\t JSON.parse('[{id:1}]')"

        assertEquals("[{id:1}]", payload.findRawJsonParseArg("items"))
    }

    @Test
    fun `a key that precedes JSON parse only as part of a longer name is skipped`() {
        val payload = "otherKey: JSON.parse('ignore'), items: JSON.parse('[ok]')"

        assertEquals("[ok]", payload.findRawJsonParseArg("items"))
    }

    @Test
    fun `does not match a longer key that ends with the requested one`() {
        val payload = xData("myItems" to "[{id:9}]")

        assertNull(payload.findRawJsonParseArg("items"))
    }

    @Test
    fun `a key that is absent, or an unterminated value, yields nothing`() {
        assertNull(xData("items" to "[{id:1}]").findRawJsonParseArg("anmTitles"))
        assertNull("items: JSON.parse('[never closed".findRawJsonParseArg("items"))
    }

    @Test
    fun `an empty attribute yields nothing`() {
        assertNull("".findRawJsonParseArg("items"))
    }

    @Test
    fun `scans a real-sized payload without exhausting the stack`() {
        // The regression: the old regex recursed per character here and threw StackOverflowError.
        val payload = largePayload("items")
        val extracted = payload.findRawJsonParseArg("items")

        val body = payload.substring(payload.indexOf('\'') + 1, payload.length - 2)
        assertEquals(body, extracted)
    }
}
