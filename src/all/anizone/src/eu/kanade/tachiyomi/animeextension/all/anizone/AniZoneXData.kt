package eu.kanade.tachiyomi.animeextension.all.anizone

/**
 * Finds the raw (still-escaped) argument to `key: JSON.parse('...')` in an Alpine.js
 * `x-data` attribute.
 *
 * Scans by hand instead of using a regex: AniZone hex-escapes every double quote in the payload,
 * so a quantified alternation over a ~42 KB attribute made the pattern recurse once per
 * character until the stack overflowed, and every listing (Popular, latest, search) crashed with
 * StackOverflowError. Here each position is visited at most once, and a backslash skips both it
 * and the character it escapes.
 *
 * Kept out of AniZone.kt so the scanning logic can be tested without a source instance or
 * the network.
 */
internal fun String.findRawJsonParseArg(key: String): String? {
    val keyEnd = "$key:"
    var from = 0
    while (true) {
        val start = indexOf(keyEnd, from)
        if (start == -1) return null
        // "myItems" must not match a lookup of "items".
        if (start > 0 && (this[start - 1].isLetterOrDigit() || this[start - 1] == '_')) {
            from = start + 1
            continue
        }
        var i = start + keyEnd.length
        while (i < length && this[i].isWhitespace()) i++
        val open = "JSON.parse('"
        if (i + open.length > length || substring(i, i + open.length) != open) return null
        i += open.length
        val valueStart = i
        while (i < length) {
            when (this[i]) {
                '\\' -> i += 2
                '\'' -> return substring(valueStart, i)
                else -> i++
            }
        }
        return null
    }
}
