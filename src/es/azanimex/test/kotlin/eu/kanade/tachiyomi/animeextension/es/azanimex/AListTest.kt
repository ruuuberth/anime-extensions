package eu.kanade.tachiyomi.animeextension.es.azanimex

import okhttp3.HttpUrl.Companion.toHttpUrl
import org.jsoup.Jsoup
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

class AListTest {

    private val sourceUrl = "https://dire.az-animex.com/es/Anime/Example%20Title/"

    private fun listBody(content: String) = """
        {
            "code": 200,
            "message": "success",
            "data": {
                "content": [
                    $content
                ],
                "total": 1
            }
        }
    """.trimIndent()

    @Test
    fun `episode list parses videos, cleans names and sorts by episode number`() {
        val body = listBody(
            """{"name":"[Group] Example - 2 [720p].mp4","is_dir":false,"virtual_path":"/Anime/Example Title/[Group] Example - 2 [720p].mp4","sign":"sign-2"},
            {"name":"[Group] Example - 10 [1080p].mkv","is_dir":false,"virtual_path":"/Anime/Example Title/[Group] Example - 10 [1080p].mkv","sign":"sign-10"},
            {"name":"[Group] Example - 1.5 [480p].webm","is_dir":false,"virtual_path":"/Anime/Example Title/[Group] Example - 1.5 [480p].webm","sign":"sign-1-5"},
            {"name":"cover.jpg","is_dir":false,"virtual_path":"/Anime/Example Title/cover.jpg","sign":"image"}""",
        )

        val episodes = AList.episodes(sourceUrl, body)

        assertEquals(listOf(10f, 2f, 1.5f), episodes.map { it.number })
        assertEquals(listOf("Example - 10", "Example - 2", "Example - 1.5"), episodes.map { it.name })
        assertTrue(episodes[0].url.contains("Example%20Title"))
        assertEquals("sign-10", episodes[0].url.toHttpUrl().queryParameter("sign"))
    }

    @Test
    fun `episode list ignores malformed entries and directories`() {
        val body = listBody(
            """{"name":"[Group] Example - 01 [1080p].mp4","is_dir":false,"virtual_path":"/Anime/Example Title/[Group] Example - 01 [1080p].mp4","sign":"valid"},
            {"name":123,"is_dir":false,"virtual_path":"/bad","sign":"bad"},
            {"name":"folder","is_dir":true,"virtual_path":"/Anime/Example Title/folder","sign":"folder"},
            {"name":"missing sign.mp4","is_dir":false,"virtual_path":"/Anime/Example Title/missing sign.mp4"}""",
        )

        val episodes = AList.episodes(sourceUrl, body)

        assertEquals(listOf("Example - 01"), episodes.map { it.name })
        assertEquals(listOf("valid"), episodes.map { it.url.toHttpUrl().queryParameter("sign") })
    }

    @Test
    fun `episode list reports an alist error with its status code`() {
        val error = assertThrows(IOException::class.java) {
            AList.episodes(sourceUrl, """{"code":403,"message":"password is incorrect","data":null}""")
        }

        assertTrue(error.message.orEmpty().contains("403"))
        assertTrue(error.message.orEmpty().contains("password is incorrect"))
    }

    @Test
    fun `source path removes only the leading es prefix`() {
        assertEquals("/Anime/Example Title/", AList.sourcePath("https://dire.az-animex.com/es/Anime/Example%20Title/"))
        assertEquals("/Anime/Example Title/", AList.sourcePath("https://dire.az-animex.com/Anime/Example%20Title/"))
        assertEquals("/Anime/Example Title/", AList.sourcePath("https://dire.az-animex.com/es/Anime/Example%20Title"))
        assertEquals("/Anime/example/es/", AList.sourcePath("https://dire.az-animex.com/Anime/example/es"))
    }

    @Test
    fun `api url replaces the web page with the alist api endpoint`() {
        assertEquals(
            "https://dire.az-animex.com/api/fs/list",
            AList.apiUrl("https://dire.az-animex.com/es/Anime/Example%20Title/"),
        )
    }

    @Test
    fun `episode number allows optional space and decimals`() {
        assertEquals(1f, AList.episodeNumber("Example - 01 [1080p].mp4"))
        assertEquals(12.5f, AList.episodeNumber("Example -12.5 [1080p].mp4"))
        assertEquals(0f, AList.episodeNumber("Example [1080p].mp4"))
    }

    @Test
    fun `request body lists the source directory anonymously`() {
        assertEquals(
            """{"path":"/Anime/Example Title/","password":"","page":1,"per_page":100,"refresh":false}""",
            AList.requestBody(sourceUrl),
        )
        assertEquals(
            """{"path":"/Anime/Example Title/","password":"","page":2,"per_page":100,"refresh":false}""",
            AList.requestBody(sourceUrl, 2),
        )
    }

    @Test
    fun `source url only accepts https az animex subdomains`() {
        val page = Jsoup.parse(
            """<a href="https://www.az-animex.com/other">same host</a>
            <a href="http://dire.az-animex.com/es/Anime/Example/">insecure</a>
            <a href="https://evilaz-animex.com/es/Anime/Example/">lookalike</a>
            <a href="https://dire.az-animex.com/es/Anime/Example/">valid</a>""",
        )

        assertEquals(
            "https://dire.az-animex.com/es/Anime/Example/",
            AList.sourceUrl(page, "www.az-animex.com"),
        )
        val insecure = Jsoup.parse("""<a href="http://dire.az-animex.com/es/Anime/Example/">insecure</a>""")
        assertThrows(Exception::class.java) { AList.sourceUrl(insecure, "www.az-animex.com") }
        val lookalike = Jsoup.parse("""<a href="https://evilaz-animex.com/es/Anime/Example/">lookalike</a>""")
        assertThrows(IllegalStateException::class.java) { AList.sourceUrl(lookalike, "www.az-animex.com") }
    }

    @Test
    fun `episode list drops traversal segments from virtual paths`() {
        val body = listBody(
            """{"name":"Example - 1.mp4","is_dir":false,"virtual_path":"/Anime/Example/../../etc/Example - 1.mp4","sign":"s"}""",
        )

        val episodes = AList.episodes(sourceUrl, body)

        val url = episodes[0].url.toHttpUrl()
        assertEquals(listOf("d", "Anime", "Example", "etc", "Example - 1.mp4"), url.pathSegments)
    }

    @Test
    fun `listing reports more pages from has_more and pages_total`() {
        assertTrue(
            AList.listing(
                sourceUrl,
                """{"code":200,"data":{"content":[],"page":1,"per_page":100,"has_more":true,"pages_total":2}}""",
            ).hasMore,
        )
        assertTrue(
            AList.listing(
                sourceUrl,
                """{"code":200,"data":{"content":[],"page":1,"pages_total":3}}""",
            ).hasMore,
        )
        assertFalse(
            AList.listing(
                sourceUrl,
                """{"code":200,"data":{"content":[],"page":3,"pages_total":3}}""",
            ).hasMore,
        )
    }

    @Test
    fun `episode list parses a live alist response shape`() {
        val body = """
            {
                "code": 200,
                "message": "success",
                "data": {
                    "content": [
                        {
                            "id": "",
                            "path": "/Look Back BD/[Az-Animex] Look Back [BD][Kite].mp4",
                            "virtual_path": "/Anime/Look Back BD/[Az-Animex] Look Back [BD][Kite].mp4",
                            "name": "[Az-Animex] Look Back [BD][Kite].mp4",
                            "size": 396109277,
                            "is_dir": false,
                            "modified": "2026-12-25T00:02:44Z",
                            "created": "2026-12-25T00:02:44Z",
                            "sign": "test-sign",
                            "thumb": "https://www.mediafire.com/convkey/acaa/qv0xm3l1317zg6b3g.jpg",
                            "type": 2,
                            "hashinfo": "null",
                            "hash_info": null,
                            "label_list": null
                        }
                    ],
                    "total": 1,
                    "filtered_total": 1,
                    "page": 1,
                    "per_page": 10,
                    "has_more": false,
                    "pages_total": 1,
                    "readme": "",
                    "header": "",
                    "write": false,
                    "provider": "Alias"
                }
            }
        """.trimIndent()

        val episodes = AList.episodes("https://dire.az-animex.com/Anime/Look%20Back%20BD/", body)

        assertEquals(listOf("Look Back"), episodes.map { it.name })
        assertEquals(listOf(0f), episodes.map { it.number })
        val url = episodes[0].url.toHttpUrl()
        assertEquals(listOf("d", "Anime", "Look Back BD", "[Az-Animex] Look Back [BD][Kite].mp4"), url.pathSegments)
        assertEquals("test-sign", url.queryParameter("sign"))
    }

    @Test
    fun `error excerpts redact signed urls`() {
        val coded = assertThrows(IOException::class.java) {
            AList.episodes(sourceUrl, """{"code":403,"message":"sign=abc123 expired","data":null}""")
        }

        assertTrue(coded.message.orEmpty().contains("sign=<redacted>"))
        assertFalse(coded.message.orEmpty().contains("abc123"))

        val uncoded = assertThrows(IOException::class.java) {
            AList.episodes(sourceUrl, """{"error":"sign=abc123 expired"}""")
        }

        assertTrue(uncoded.message.orEmpty().contains("sign=<redacted>"))
        assertFalse(uncoded.message.orEmpty().contains("abc123"))
    }

    @Test
    fun `episode list tolerates malformed protocol fields`() {
        assertEquals(emptyList<AList.Episode>(), AList.episodes(sourceUrl, """{"code":200,"data":null}"""))
        assertEquals(emptyList<AList.Episode>(), AList.episodes(sourceUrl, """{"code":200,"data":"oops"}"""))
        assertEquals(emptyList<AList.Episode>(), AList.episodes(sourceUrl, """{"code":200,"data":{"content":"not-an-array"}}"""))
    }

    @Test
    fun `invalid source url reports an IO error`() {
        val error = assertThrows(IOException::class.java) {
            AList.episodes("not-a-url", """{"code":200,"data":{"content":[]}}""")
        }

        assertTrue(error.message.orEmpty().contains("not-a-url"))
    }
}
