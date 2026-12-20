package eu.kanade.tachiyomi.animeextension.all.anizone

internal fun String.findRawJsonParseArg(key: String): String? {
    val keyEnd = "$key:"
    var from = 0
    while (true) {
        val start = indexOf(keyEnd, from)
        if (start == -1) return null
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
                '\\' -> {
                    if (i + 1 >= length) return null
                    i += 2
                }
                '\'' -> return substring(valueStart, i)
                else -> i++
            }
        }
        return null
    }
}
