package eu.kanade.tachiyomi.animeextension.es.tiodonghua

import eu.kanade.tachiyomi.animesource.model.Video

internal object VideoQuality {

    private val QUALITY_REGEX = Regex("""(?<!\d)(\d+)p\b""", RegexOption.IGNORE_CASE)

    fun sort(videos: List<Video>, preferredQuality: String): List<Video> {
        val preferred = preferredQuality.toIntOrNull()
        return videos.sortedWith(
            compareByDescending<Video> { preferred != null && quality(it) == preferred }
                .thenByDescending { quality(it) ?: 0 },
        )
    }

    private fun quality(video: Video): Int? = QUALITY_REGEX.find(video.videoTitle)
        ?.groupValues
        ?.get(1)
        ?.toIntOrNull()
}
