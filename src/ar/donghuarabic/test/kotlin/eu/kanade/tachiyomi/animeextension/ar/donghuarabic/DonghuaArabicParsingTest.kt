package eu.kanade.tachiyomi.animeextension.ar.donghuarabic

import eu.kanade.tachiyomi.animesource.model.AnimeFilterList
import eu.kanade.tachiyomi.animesource.model.AnimeUpdateStrategy
import eu.kanade.tachiyomi.animesource.model.FetchType
import eu.kanade.tachiyomi.animesource.model.SAnime
import eu.kanade.tachiyomi.animesource.model.SEpisode
import keiyoushi.utils.parseAs
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.BeforeClass
import org.junit.Test
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.addSingleton
import java.util.Locale

class DonghuaArabicParsingTest {

    companion object {
        @JvmStatic
        @BeforeClass
        fun registerJson() {
            Injekt.addSingleton(Json { ignoreUnknownKeys = true })
        }
    }

    @Suppress("PropertyName")
    private class FakeEpisode : SEpisode {
        override var url: String = ""
        override var name: String = ""
        override var date_upload: Long = 0L
        override var episode_number: Float = 0f
        override var fillermark: Boolean = false
        override var scanlator: String? = null
        override var summary: String? = null
        override var preview_url: String? = null
    }

    @Suppress("PropertyName")
    private class FakeAnime : SAnime {
        override var url: String = ""
        override var title: String = ""
        override var artist: String? = null
        override var author: String? = null
        override var description: String? = null
        override var genre: String? = null
        override var status: Int = 0
        override var thumbnail_url: String? = null
        override var background_url: String? = null
        override var update_strategy: AnimeUpdateStrategy = AnimeUpdateStrategy.ALWAYS_UPDATE
        override var fetch_type: FetchType = FetchType.Episodes
        override var season_number: Double = 0.0
        override var initialized: Boolean = false
    }

    private fun episode(
        animeId: String = "anime-id",
        number: Double? = 1.0,
        end: Double? = null,
        title: String? = null,
        type: String? = "episode",
        created: String? = "2026-05-08T17:11:19.944726+00:00",
    ) = EpisodeDto(
        animeId = animeId,
        episodeNumber = number,
        episodeEnd = end,
        title = title,
        createdAt = created,
        contentType = type,
    )

    private fun anime(
        id: String,
        title: String,
        rating: Double = 0.0,
        status: String = "ongoing",
        genres: List<String> = emptyList(),
        createdAt: String = "2026-01-01T00:00:00+00:00",
    ) = AnimeDto(
        id = id,
        title = title,
        rating = rating,
        status = status,
        genres = genres,
        createdAt = createdAt,
        slug = "slug-$id",
    )

    @Test
    fun `search query sanitization mirrors the site`() {
        assertEquals("action", sanitizeSearchQuery("  action  "))
        assertEquals("a b c", sanitizeSearchQuery(" a%20b(c), "))
        assertEquals("a b", sanitizeSearchQuery("a%2Cb"))
        assertEquals("a+b", sanitizeSearchQuery("a+b"))
        assertEquals("", sanitizeSearchQuery("%()"))
        assertTrue(isYearQuery("2025"))
        assertFalse(isYearQuery("20255"))
        assertFalse(isYearQuery("abcd"))
    }

    @Test
    fun `episode names and paths follow the site rules`() {
        assertEquals("🎬 PV", episode(type = "trailer").displayTitle())
        assertEquals("إعلان", episode(type = "trailer", title = "إعلان").displayTitle())
        assertEquals("الحلقات 1-3", episode(number = 1.0, end = 3.0).displayTitle())
        assertEquals("خاص", episode(number = 2.0, title = "خاص").displayTitle())
        assertEquals("الحلقة 12", episode(number = 12.0).displayTitle())
        assertEquals("1", formatEpisodeNumber(1.0))
        assertEquals("1.5", formatEpisodeNumber(1.5))
        assertEquals("pv", episode(type = "trailer").watchSegment())
        assertEquals("2", episode(number = 2.0, end = 4.0).watchSegment())
        assertEquals("/anime/ling-cage/episode-pv", watchPath("ling-cage", "pv"))
    }

    @Test
    fun `episode dto maps to an episode entry`() {
        val mapped = episode(number = 2.0, title = "الحلقة الثانية").toEpisode("ling-cage") { FakeEpisode() }

        assertEquals("/anime/ling-cage/episode-2", mapped.url)
        assertEquals("الحلقة الثانية", mapped.name)
        assertEquals(2F, mapped.episode_number)
        assertTrue(mapped.date_upload > 0L)
        assertEquals(0L, parseDateMillis("not a date"))
        assertEquals(0L, parseDateMillis(null))
    }

    @Test
    fun `anime dto maps to catalogue fields`() {
        val mapped = AnimeDto(
            id = "a1",
            title = " ",
            titleEn = "English Title",
            description = " وصف ",
            coverImage = "https://img.example/cover.jpg",
            bannerImage = "https://img.example/banner.jpg",
            genres = listOf("أكشن", " ", "خيال علمي"),
            status = "ongoing",
            slug = "my-anime",
        ).toSAnime { FakeAnime() }

        assertEquals("my-anime", mapped.url)
        assertEquals("English Title", mapped.title)
        assertEquals("https://img.example/cover.jpg", mapped.thumbnail_url)
        assertEquals("https://img.example/banner.jpg", mapped.background_url)
        assertEquals("وصف", mapped.description)
        assertEquals("أكشن, خيال علمي", mapped.genre)
        assertEquals(SAnime.ONGOING, mapped.status)
        assertEquals(SAnime.COMPLETED, "completed".toAnimeStatus())
        assertEquals(SAnime.COMPLETED, "movie".toAnimeStatus())
        assertEquals(SAnime.ONGOING, "coming_soon".toAnimeStatus())
        assertEquals(SAnime.CANCELLED, "cancelled".toAnimeStatus())
        assertEquals(SAnime.ON_HIATUS, "on_hiatus".toAnimeStatus())
        assertEquals(SAnime.UNKNOWN, "something-else".toAnimeStatus())
    }

    @Test
    fun `search planning fetches only the published catalog for empty text`() {
        val plan = planSearch("  %() ")

        val url = requireNotNull(plan.catalogUrl)
        assertNull(plan.titleUrl)
        assertNull(plan.genreUrl)
        assertNull(plan.yearUrl)
        assertEquals("anime", url.pathSegments.last())
        assertEquals("eq.true", url.queryParameter("is_published"))
        assertEquals("200", url.queryParameter("limit"))
        assertNull(url.queryParameter("or"))
        assertNull(url.queryParameter("genres"))
        assertNull(url.queryParameter("year"))
    }

    @Test
    fun `non empty search plans title and genre queries without a year query`() {
        val plan = planSearch("action")
        assertNull(plan.catalogUrl)
        assertNull(plan.yearUrl)

        val titleUrl = requireNotNull(plan.titleUrl)
        assertEquals("anime", titleUrl.pathSegments.last())
        assertEquals("eq.true", titleUrl.queryParameter("is_published"))
        assertEquals("200", titleUrl.queryParameter("limit"))
        assertTrue(titleUrl.queryParameter("or").orEmpty().contains("action"))

        val genreUrl = requireNotNull(plan.genreUrl)
        assertEquals("eq.true", genreUrl.queryParameter("is_published"))
        assertEquals("200", genreUrl.queryParameter("limit"))
        assertTrue(genreUrl.queryParameter("genres").orEmpty().contains("action"))
    }

    @Test
    fun `search escapes quotes and backslashes in the or filter`() {
        val plan = planSearch("""a"b\c""")

        val titleUrl = requireNotNull(plan.titleUrl)
        assertEquals(
            """(title.ilike."%a\"b\\c%",title_en.ilike."%a\"b\\c%",description.ilike."%a\"b\\c%")""",
            titleUrl.queryParameter("or"),
        )
    }

    @Test
    fun `year search adds a published year query`() {
        val plan = planSearch("2025")
        assertNull(plan.catalogUrl)
        assertNotNull(plan.titleUrl)
        assertNotNull(plan.genreUrl)

        val yearUrl = requireNotNull(plan.yearUrl)
        assertEquals("eq.true", yearUrl.queryParameter("is_published"))
        assertEquals("200", yearUrl.queryParameter("limit"))
        assertEquals("eq.2025", yearUrl.queryParameter("year"))
    }

    @Test
    fun `empty text catalog filters by status and genre and sorts by rating`() {
        val catalog = (1..15).map { index ->
            anime(
                id = "a$index",
                title = "أنمي $index",
                rating = index.toDouble(),
                status = if (index % 3 == 0) "completed" else "ongoing",
                genres = if (index % 2 == 0) listOf("أكشن") else listOf("دراما"),
            )
        }

        val filtered = filterAndSortAnime(catalog, "ongoing", "أكشن", "rating")
        assertEquals(listOf("a14", "a10", "a8", "a4", "a2"), filtered.map { it.id })
    }

    @Test
    fun `empty text catalog pagination ends when filtered results fit one page`() {
        val catalog = (1..15).map { index ->
            anime(
                id = "a$index",
                title = "أنمي $index",
                rating = index.toDouble(),
                status = if (index % 3 == 0) "completed" else "ongoing",
                genres = if (index % 2 == 0) listOf("أكشن") else listOf("دراما"),
            )
        }
        val filtered = filterAndSortAnime(catalog, "ongoing", "أكشن", "rating")

        val page = pageSlice(filtered, 1, 12)
        assertEquals(listOf("a14", "a10", "a8", "a4", "a2"), page.items.map { it.id })
        assertFalse(page.hasNext)
    }

    @Test
    fun `catalog pagination slices twelve entries and reports whether more remain`() {
        val catalog = (1..13).map { index -> anime("a$index", "أنمي $index", rating = index.toDouble()) }
        assertTrue(pageSlice(catalog, 1, 12).hasNext)

        val first = pageSlice(catalog, 1, 12)
        assertEquals(12, first.items.size)
        assertTrue(first.hasNext)
        assertEquals(listOf("a13"), pageSlice(catalog, 2, 12).items.map { it.id })
        assertFalse(pageSlice(catalog, 2, 12).hasNext)
    }

    @Test
    fun `search results merge first occurrence then filter and sort`() {
        val a = anime("a", "ب", rating = 8.5, status = "ongoing", genres = listOf("أكشن"), createdAt = "2026-01-01T00:00:00+00:00")
        val b = anime("b", "أ", rating = 9.0, status = "completed", genres = listOf("دراما"), createdAt = "2026-01-03T00:00:00+00:00")
        val c = anime("c", "ج", rating = 7.0, status = "movie", genres = listOf("أكشن", "دراما"), createdAt = "2026-01-02T00:00:00+00:00")
        val duplicate = a.copy(title = "مكرر")

        val merged = mergeAnimeResults(listOf(a, b), listOf(duplicate, c))
        assertEquals(listOf("a", "b", "c"), merged.map { it.id })
        assertEquals("ب", merged.first().title)

        assertEquals(listOf("b", "a", "c"), filterAndSortAnime(merged, "all", "", "rating").map { it.id })
        assertEquals(listOf("b", "c", "a"), filterAndSortAnime(merged, "all", "", "latest").map { it.id })
        assertEquals(listOf("b", "a", "c"), filterAndSortAnime(merged, "all", "", "title").map { it.id })
        assertEquals(listOf("a"), filterAndSortAnime(merged, "ongoing", "", "rating").map { it.id })
        assertEquals(listOf("a", "c"), filterAndSortAnime(merged, "all", "أكشن", "rating").map { it.id })
    }

    @Test
    fun `filters expose the site status genre and sort values`() {
        val filters = DonghuaArabicFilters.FILTER_LIST
        val status = filters.filterIsInstance<DonghuaArabicFilters.StatusFilter>().single()
        val genre = filters.filterIsInstance<DonghuaArabicFilters.GenreFilter>().single()
        val sort = filters.filterIsInstance<DonghuaArabicFilters.SortFilter>().single()
        status.state = 1
        genre.state = genre.values.indexOf("أكشن")
        sort.state = 2

        val parameters = DonghuaArabicFilters.searchParameters(filters)
        assertEquals("ongoing", parameters.status)
        assertEquals("أكشن", parameters.genre)
        assertEquals("title", parameters.sort)
        assertEquals("all", DonghuaArabicFilters.searchParameters(AnimeFilterList()).status)
        assertEquals("", DonghuaArabicFilters.searchParameters(AnimeFilterList()).genre)
        assertEquals("rating", DonghuaArabicFilters.searchParameters(AnimeFilterList()).sort)
    }

    @Test
    fun `pages slice twelve entries at a time`() {
        val items = (1..25).toList()
        val first = pageSlice(items, 1, 12)
        assertEquals((1..12).toList(), first.items)
        assertTrue(first.hasNext)
        val second = pageSlice(items, 2, 12)
        assertEquals((13..24).toList(), second.items)
        assertTrue(second.hasNext)
        val third = pageSlice(items, 3, 12)
        assertEquals(listOf(25), third.items)
        assertFalse(third.hasNext)
        assertTrue(pageSlice(items, 4, 12).items.isEmpty())
        assertFalse(pageSlice(items, 4, 12).hasNext)
        assertTrue(pageSlice(items, 0, 12).items.isEmpty())
    }

    @Test
    fun `latest updates keep each anime once in newest episode order`() {
        val a = anime("a", "أ")
        val b = anime("b", "ب")
        val c = anime("c", "ج")
        val episodes = listOf(
            episode(animeId = "c", created = "2026-05-08T14:00:00+00:00"),
            episode(animeId = "a", created = "2026-05-08T17:00:00+00:00"),
            episode(animeId = "b", created = "2026-05-08T18:00:00+00:00"),
            episode(animeId = "a", created = "2026-05-08T15:00:00+00:00"),
            episode(animeId = "b", created = "2026-05-08T16:00:00+00:00"),
            episode(animeId = "missing", created = "2026-05-08T19:00:00+00:00"),
        )

        val updates = latestUpdateAnimes(episodes, listOf(a, b, c).associateBy { it.id })

        assertEquals(listOf("b", "a", "c"), updates.map { it.id })
    }

    @Test
    fun `latest updates paginate unique animes and compute hasNext after deduplication`() {
        val animes = (1..13).associate { index ->
            val id = "a$index"
            id to anime(id, "أنمي $index")
        }
        val episodes = buildList {
            for (index in 1..13) {
                val id = "a$index"
                val created = "2026-05-08T%02d:00:00+00:00".format(Locale.ROOT, index)
                add(episode(animeId = id, created = created))
                add(episode(animeId = id, created = created))
            }
        }

        val ordered = latestUpdateAnimes(episodes, animes)
        assertEquals((13 downTo 1).map { "a$it" }, ordered.map { it.id })

        val first = pageSlice(ordered, 1, 12)
        assertEquals(12, first.items.size)
        assertTrue(first.hasNext)

        val second = pageSlice(ordered, 2, 12)
        assertEquals(listOf("a1"), second.items.map { it.id })
        assertFalse(second.hasNext)
    }

    @Test
    fun `watch routes parse slugs and episode segments`() {
        assertEquals(
            WatchRoute("ling-cage", "pv"),
            parseWatchRoute("/anime/ling-cage/episode-pv"),
        )
        assertEquals(
            WatchRoute("ling-cage", "12.5"),
            parseWatchRoute("https://www.donghuarabic.com/anime/ling-cage/episode-12.5?autoplay=1"),
        )
        assertNull(parseWatchRoute("/anime/ling-cage"))
        assertNull(parseWatchRoute("/anime/ling-cage/other-1"))
        assertNull(parseWatchRoute(""))
        assertEquals("ling-cage", animeSlug("/anime/ling-cage"))
        assertEquals("ling-cage", animeSlug("https://www.donghuarabic.com/anime/ling-cage/episode-1"))
        assertEquals("slug-only", animeSlug("slug-only"))
        assertTrue(isUuid("8ab4d050-560e-4830-8f65-0b4d5e94ce69"))
        assertFalse(isUuid("ling-cage"))
    }

    @Test
    fun `episode route pv resolves a published trailer`() {
        val pvUrl = requireNotNull(episodeRouteUrl("anime-1", "pv"))
        assertEquals("episodes", pvUrl.pathSegments.last())
        assertEquals("eq.anime-1", pvUrl.queryParameter("anime_id"))
        assertEquals("eq.trailer", pvUrl.queryParameter("content_type"))
        assertEquals("eq.true", pvUrl.queryParameter("is_published"))
        assertEquals("1", pvUrl.queryParameter("limit"))
        assertNull(pvUrl.queryParameter("episode_number"))
    }

    @Test
    fun `episode route numeric resolves a published episode excluding trailers`() {
        val numericUrl = requireNotNull(episodeRouteUrl("anime-1", "1"))
        assertEquals("eq.anime-1", numericUrl.queryParameter("anime_id"))
        assertEquals("eq.1", numericUrl.queryParameter("episode_number"))
        assertEquals("neq.trailer", numericUrl.queryParameter("content_type"))
        assertEquals("eq.true", numericUrl.queryParameter("is_published"))
        assertEquals("1", numericUrl.queryParameter("limit"))
        assertNull(numericUrl.queryParameter("id"))
    }

    @Test
    fun `episode route decimal resolves a published episode excluding trailers`() {
        val decimalUrl = requireNotNull(episodeRouteUrl("anime-1", "12.5"))
        assertEquals("eq.12.5", decimalUrl.queryParameter("episode_number"))
        assertEquals("neq.trailer", decimalUrl.queryParameter("content_type"))
        assertEquals("eq.true", decimalUrl.queryParameter("is_published"))
    }

    @Test
    fun `episode route uuid resolves a published episode by id`() {
        val uuid = "8ab4d050-560e-4830-8f65-0b4d5e94ce69"
        val uuidUrl = requireNotNull(episodeRouteUrl("anime-1", uuid))
        assertEquals("eq.$uuid", uuidUrl.queryParameter("id"))
        assertEquals("eq.true", uuidUrl.queryParameter("is_published"))
        assertEquals("1", uuidUrl.queryParameter("limit"))
        assertNull(uuidUrl.queryParameter("anime_id"))
        assertNull(uuidUrl.queryParameter("content_type"))
        assertNull(uuidUrl.queryParameter("episode_number"))
    }

    @Test
    fun `episode route rejects invalid segments`() {
        assertNull(episodeRouteUrl("anime-1", "invalid"))
        assertNull(episodeRouteUrl("anime-1", ""))
    }

    @Test
    fun `direct sources include iframe wrapped media and rumble cdn`() {
        assertEquals(
            "https://cdn.example.com/episode.mp4?token=1",
            directSourceUrl("https://cdn.example.com/episode.mp4?token=1"),
        )
        assertEquals(
            "https://cdn.example.com/live/index.m3u8",
            directSourceUrl("""<iframe src="https://cdn.example.com/live/index.m3u8"></iframe>"""),
        )
        assertEquals(
            "https://cdn.rumble.cloud/video/abc",
            directSourceUrl("https://cdn.rumble.cloud/video/abc"),
        )
        assertNull(directSourceUrl("https://www.dailymotion.com/video/x9abc1"))
        assertNull(directSourceUrl(""))
    }

    @Test
    fun `iframe players are not treated as direct sources`() {
        assertNull(directSourceUrl("""<iframe src="https://www.dailymotion.com/embed/video/x9abc1"></iframe>"""))
        assertNull(
            directSourceUrl(
                """<iframe src="https://www.dailymotion.com/embed/video/x9abc1"></iframe> https://cdn.example.com/video.mp4""",
            ),
        )
    }

    @Test
    fun `dailymotion and rumble urls normalize to embed players`() {
        val short = normalizeHoster("Dailymotion", "https://dai.ly/x9abc1")
        assertNotNull(short)
        assertEquals(HosterProvider.DAILYMOTION, short?.provider)
        assertEquals("https://geo.dailymotion.com/player/xhojl.html?video=x9abc1", short?.url)

        val embed = normalizeHoster(
            "Dailymotion",
            """<iframe src="https://www.dailymotion.com/embed/video/x9abc1"></iframe>""",
        )
        assertEquals("https://geo.dailymotion.com/player/xhojl.html?video=x9abc1", embed?.url)
        assertEquals(
            "https://geo.dailymotion.com/player/xhojl.html?video=x9abc1",
            normalizeHosterUrl("Dailymotion", "x9abc1"),
        )

        val rumble = normalizeHoster(
            "Rumble",
            """<script>Rumble("play", {"video":"v6abcd", "pub":"4m0zd9"});</script>""",
        )
        assertNotNull(rumble)
        assertEquals(HosterProvider.RUMBLE, rumble?.provider)
        assertEquals("https://rumble.com/embed/v6abcd/?pub=4m0zd9&rel=0", rumble?.url)
        assertEquals(
            "https://rumble.com/embed/v6abcd/?pub=4m0zd9&rel=0",
            normalizeHosterUrl("Dailymotion", "https://rumble.com/v6abcd-title.html"),
        )
    }

    @Test
    fun `video hosts normalize to their supported player endpoints`() {
        val okru = normalizeHoster("OK.ru", "https://ok.ru/profile/123/video/456789")
        assertEquals(HosterProvider.OKRU, okru?.provider)
        assertEquals("https://ok.ru/videoembed/456789", okru?.url)
        assertEquals(
            "https://ok.ru/videoembed/12345",
            normalizeHosterUrl("OK.ru", "12345"),
        )

        val odysee = normalizeHoster(
            "Odysee",
            """<iframe src="https://odysee.com/$/embed/%40Donghuatv%3A8%2FAmep6-%3A1"></iframe>""",
        )
        assertEquals(HosterProvider.ODYSEE, odysee?.provider)
        assertEquals(
            "https://odysee.com/$/embed/%40Donghuatv%3A8%2FAmep6-%3A1",
            odysee?.url,
        )
        assertEquals(
            "https://odysee.com/$/embed/@Channel:1/video-id",
            normalizeHosterUrl("Odysee", "https://odysee.com/@Channel:1/video-id"),
        )

        val streamtape = normalizeHoster(
            "Streamtape",
            "https://streamtape.com/v/OdAY0XVD8jsZP3x/VN20260919_195717.mp4",
        )
        assertEquals(HosterProvider.STREAMTAPE, streamtape?.provider)
        assertEquals("https://streamtape.com/e/OdAY0XVD8jsZP3x/", streamtape?.url)

        val dood = normalizeHoster("Doodstream", "https://playmogo.com/e/abc123XYZ")
        assertEquals(HosterProvider.DOOD, dood?.provider)
        assertEquals("https://playmogo.com/e/abc123XYZ", dood?.url)
        assertEquals(
            "https://my3cloud.com/e/xyz",
            normalizeHosterUrl("Dood", """<iframe src="https://my3cloud.com/d/xyz"></iframe>"""),
        )

        val bitchute = normalizeHoster("Server0 ", "https://www.bitchute.com/embed/rhVNnJF0F1Gg")
        assertEquals(HosterProvider.BITCHUTE, bitchute?.provider)
        assertEquals("https://www.bitchute.com/embed/rhVNnJF0F1Gg", bitchute?.url)

        val mux = normalizeHoster("Server0 ", "https://player.mux.com/abc123def?metadata-video-title=test")
        assertEquals(HosterProvider.MUX, mux?.provider)
        assertEquals("https://stream.mux.com/abc123def.m3u8", mux?.url)

        val videas = normalizeHoster(
            "Server0 ",
            "https://app.videas.com/embed/01a2ad52-85c6-70a8-b157-cff331f5befc/",
        )
        assertEquals(HosterProvider.VIDEAS, videas?.provider)
        assertEquals(
            "https://app.videas.com/embed/01a2ad52-85c6-70a8-b157-cff331f5befc/",
            videas?.url,
        )

        val direct = normalizeHoster(
            "Server1",
            """<iframe src="https://cdn.example.com/video.mp4"></iframe>""",
        )
        assertEquals(HosterProvider.DIRECT, direct?.provider)
        assertEquals("https://cdn.example.com/video.mp4", direct?.url)
    }

    @Test
    fun `rumble cdn urls resolve to rumble provider not direct`() {
        assertEquals(
            HosterProvider.RUMBLE,
            detectProvider("Server1", "https://cdn.rumble.cloud/video/abc"),
        )
        assertEquals(
            HosterProvider.RUMBLE,
            detectProvider("Server1", """<iframe src="https://cdn.rumble.cloud/video/abc"></iframe>"""),
        )
    }

    @Test
    fun `unresolved hosters are skipped`() {
        assertNull(normalizeHoster("YouTube", "https://www.youtube.com/embed/dQw4w9WgXcQ"))
        assertNull(normalizeHoster("Server1", "https://fembed.co/v/abc123"))
        assertNull(normalizeHoster("Server 1", """<iframe src="https://hgcloud.to/e/abc"></iframe>"""))
        assertNull(normalizeHoster("Sibnet", "https://video.sibnet.ru/shell.php?videoid=123"))
        assertNull(normalizeHoster("Server", "https://example.com/embed/abc"))
    }

    @Test
    fun `embedded players expose their direct media urls`() {
        val odyseeHtml = """{"video":{"contentUrl":"https:\/\/cdn.odysee.com\/stream\u0026x=1"}}"""
        assertEquals(
            "https://cdn.odysee.com/stream&x=1",
            extractOdyseeContentUrl(odyseeHtml),
        )
        val bitchuteHtml = """var media_url = 'https:\/\/seed163.bitchute.com\/abc\/video.mp4';"""
        assertEquals(
            "https://seed163.bitchute.com/abc/video.mp4",
            extractBitchuteMediaUrl(bitchuteHtml),
        )
        assertNull(extractOdyseeContentUrl("<html></html>"))
        assertNull(extractBitchuteMediaUrl("<html></html>"))
        assertEquals("https://a/b?c=1&d=2", unescapePlaybackUrl("https://a/b?c=1\\u0026d\\u003d2"))
    }

    @Test
    fun `supabase payloads deserialize into dto models`() {
        val anime: AnimeDto = """
            {
              "id": "a1",
              "title": "قفص الروح",
              "title_en": "Spirit Cage",
              "description": "وصف",
              "cover_image": "https://img.example/cover.jpg",
              "banner_image": "https://img.example/banner.jpg",
              "genres": ["أكشن", "خيال علمي"],
              "rating": 9.6,
              "status": "ongoing",
              "slug": "ling-cage",
              "created_at": "2026-05-08T17:11:19.944726+00:00",
              "extra_field": 1
            }
        """.trimIndent().parseAs()
        assertEquals("a1", anime.id)
        assertEquals("قفص الروح", anime.title)
        assertEquals("Spirit Cage", anime.titleEn)
        assertEquals(listOf("أكشن", "خيال علمي"), anime.genres)
        assertEquals(9.6, anime.rating ?: 0.0, 0.0)
        assertEquals("ling-cage", anime.slug)

        val episode: EpisodeDto = """
            {
              "anime_id": "a1",
              "episode_number": 1.0,
              "episode_end": 3.0,
              "title": "الحلقة الأولى",
              "created_at": "2026-05-08T17:11:19.944726+00:00",
              "content_type": "episode",
              "video_sources": [
                {"name": "Dailymotion", "url": "https://dai.ly/x9abc1"},
                {"name": "Rumble", "url": "https://rumble.com/embed/v6abcd/"}
              ],
              "extra_field": 1
            }
        """.trimIndent().parseAs()
        assertEquals("a1", episode.animeId)
        assertEquals(1.0, episode.episodeNumber ?: 0.0, 0.0)
        assertEquals(3.0, episode.episodeEnd ?: 0.0, 0.0)
        assertEquals("episode", episode.contentType)
        assertEquals(listOf("Dailymotion", "Rumble"), episode.videoSources?.map { it.name })
        assertEquals("https://dai.ly/x9abc1", episode.videoSources?.first()?.url)

        val embed: VideasEmbedDto = """
            {
              "uid": "embed-uid",
              "items": [{"asset": {"uid": "asset-1"}}],
              "playback_token": "token-1",
              "session_id": "session-1"
            }
        """.trimIndent().parseAs()
        assertEquals("asset-1", embed.items.first().asset.uid)
        assertEquals("token-1", embed.playbackToken)
        assertEquals("session-1", embed.sessionId)

        val playback: VideasPlaybackDto = """
            {"hls_url": {"url": "/assets/asset-1/stream.m3u8?token=x"}}
        """.trimIndent().parseAs()
        assertEquals("/assets/asset-1/stream.m3u8?token=x", playback.hlsUrl?.url)
    }
}
