package eu.kanade.tachiyomi.animeextension.es.legionanime

internal object LegionAnimeUrls {

    fun listing(baseUrl: String, page: Int, orderBy: Int): String =
        "$baseUrl/api/v2/directories?studio=0&not_genre=&year=&orderBy=$orderBy&language=&type=&duration=&search=&letter=0&limit=24&genre=&season=&page=${(page - 1) * 24}&status="

    fun search(
        baseUrl: String,
        page: Int,
        query: String,
        genre: String?,
        orderBy: String?,
        excludeGenre: String?,
        studio: String,
        status: String?,
    ): String = "$baseUrl/api/v2/directories?" +
        "studio=$studio&" +
        "not_genre=$excludeGenre&" +
        "year=&" +
        "orderBy=$orderBy&" +
        "language=&" +
        "type=&" +
        "duration=&" +
        "search=$query&" +
        "letter=0&" +
        "limit=24&" +
        "genre=$genre&" +
        "season=&" +
        "page=${(page - 1) * 24}&" +
        "status=$status"

    fun episodes(baseUrl: String, animeId: String): String = "$baseUrl/api/v1/episodes/$animeId"

    fun episodeLinks(baseUrl: String, episodeId: String): String = "$baseUrl/api/v2/episode_links/$episodeId"
}
