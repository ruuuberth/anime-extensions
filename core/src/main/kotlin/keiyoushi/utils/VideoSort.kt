package keiyoushi.utils

import eu.kanade.tachiyomi.animesource.model.Video

private val QUALITY_REGEX = Regex("""(\d+)p""", RegexOption.IGNORE_CASE)

fun preferredVideoComparator(
    server: String,
    quality: String,
    language: String? = null,
): Comparator<Video> {
    val base = compareByDescending<Video> { it.videoTitle.contains(server, ignoreCase = true) }
        .thenByDescending { it.videoTitle.contains(quality, ignoreCase = true) }
        .thenByDescending { QUALITY_REGEX.find(it.videoTitle)?.groupValues?.get(1)?.toIntOrNull() ?: 0 }
    return if (language == null) {
        base
    } else {
        compareByDescending<Video> { it.videoTitle.contains(language, ignoreCase = true) }.then(base)
    }
}
