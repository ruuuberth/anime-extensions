package eu.kanade.tachiyomi.animeextension.all.javgg

import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import org.junit.Assert.assertEquals
import org.junit.Test
import java.text.SimpleDateFormat
import java.util.Locale

class JavggParsingTest {

    private val url = "https://javgg.net/jav/dldss-596/"

    private fun document(html: String): Document = Jsoup.parse(html, url)

    private fun pageDate(date: String) = """<html><body><span class='date' itemprop='dateCreated'>$date</span></body></html>"""

    private fun playerOption() = """<div class="dooplay_player_option"></div>"""

    // The site dates are read in the device's local timezone, so the expected value
    // must be built the same way or the assertion breaks on other machines.
    private fun epoch(date: String): Long =
        SimpleDateFormat("MMM. dd, yyyy", Locale.ENGLISH).parse(date)?.time ?: error("Fixture date should parse")

    @Test
    fun `date reads the published date from the page`() {
        val episodes = JavggParsing.episodes(document(pageDate("Dec. 08, 2026") + playerOption()))

        assertEquals(1, episodes.size)
        assertEquals(epoch("Dec. 08, 2026"), episodes.single().dateUpload)
        assertEquals(url, episodes.single().url)
    }

    @Test
    fun `date parses a single digit day and an old date`() {
        val single = JavggParsing.episodes(document(pageDate("Sep. 25, 2017") + playerOption()))
        val old = JavggParsing.episodes(document(pageDate("Jan. 01, 2020") + playerOption()))

        assertEquals(1, single.size)
        assertEquals(epoch("Sep. 25, 2017"), single.single().dateUpload)
        assertEquals(1, old.size)
        assertEquals(epoch("Jan. 01, 2020"), old.single().dateUpload)
    }

    @Test
    fun `a page without a date leaves the upload date unknown`() {
        val episodes = JavggParsing.episodes(document(playerOption()))

        assertEquals(1, episodes.size)
        assertEquals(0L, episodes.single().dateUpload)
    }

    @Test
    fun `a date in an unexpected shape leaves the upload date unknown`() {
        val episodes = JavggParsing.episodes(document(pageDate("8 de diciembre de 2026") + playerOption()))

        assertEquals(1, episodes.size)
        assertEquals(0L, episodes.single().dateUpload)
    }

    @Test
    fun `a page without a player yields no episodes`() {
        assertEquals(emptyList<JavggParsing.EpisodeInfo>(), JavggParsing.episodes(document(pageDate("Dec. 08, 2026"))))
    }
}
