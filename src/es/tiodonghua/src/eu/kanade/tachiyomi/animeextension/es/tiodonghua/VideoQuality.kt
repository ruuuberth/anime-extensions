package eu.kanade.tachiyomi.animeextension.es.tiodonghua

import eu.kanade.tachiyomi.animesource.model.Video

internal object VideoQuality {

    fun sort(videos: List<Video>, preferredQuality: String): List<Video> = videos
}
