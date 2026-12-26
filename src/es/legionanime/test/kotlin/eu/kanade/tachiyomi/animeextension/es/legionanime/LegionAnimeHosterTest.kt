package eu.kanade.tachiyomi.animeextension.es.legionanime

import org.junit.Assert.assertEquals
import org.junit.Test

class LegionAnimeHosterTest {
    @Test
    fun `maps each supported provider url to its hoster`() {
        assertEquals(Hoster.STREAM_WISH, LegionAnimeParsing.hoster("https://streamwish.to/e/abc"))
        assertEquals(Hoster.MEDIA_FIRE, LegionAnimeParsing.hoster("https://www.mediafire.com/file/x"))
        assertEquals(Hoster.STREAM_TAPE, LegionAnimeParsing.hoster("https://streamtape.com/e/x"))
        assertEquals(Hoster.JKANIME, LegionAnimeParsing.hoster("https://jkanime.net/abc"))
        assertEquals(Hoster.AMAZON, LegionAnimeParsing.hoster("https://example.test/stream/amz.php?file=x"))
        assertEquals(Hoster.YOUR_UPLOAD, LegionAnimeParsing.hoster("https://yourupload.com/x"))
        assertEquals(Hoster.MP4_UPLOAD, LegionAnimeParsing.hoster("https://www.mp4upload.com/x"))
        assertEquals(Hoster.DOOD, LegionAnimeParsing.hoster("https://dood.to/e/x"))
        assertEquals(Hoster.OKRU, LegionAnimeParsing.hoster("https://ok.ru/video/x"))
        assertEquals(Hoster.UQLOAD, LegionAnimeParsing.hoster("https://uqload.co/embed-x"))
    }

    @Test
    fun `maps direct video hosts only with supported http suffixes`() {
        assertEquals(Hoster.FLV_VIDEO, LegionAnimeParsing.hoster("https://flvvideo.example/master.m3u8"))
        assertEquals(Hoster.FLV_VIDEO, LegionAnimeParsing.hoster("http://flvvideo.example/video.mp4"))
        assertEquals(Hoster.ANIME_CEN, LegionAnimeParsing.hoster("https://cdnlat4animecen.example/video.class"))
        assertEquals(Hoster.ANIME_CEN, LegionAnimeParsing.hoster("https://cdnlat4animecen.example/master.m3u8"))
        assertEquals(Hoster.ANIME_CEN, LegionAnimeParsing.hoster("https://cdnlat4animecen.example/video.mp4"))
        assertEquals(Hoster.UNKNOWN, LegionAnimeParsing.hoster("https://flvvideo.example/video.avi"))
        assertEquals(Hoster.UNKNOWN, LegionAnimeParsing.hoster("https://cdnlat4animecen.example/video.mp4?token=1"))
        assertEquals(Hoster.UNKNOWN, LegionAnimeParsing.hoster("ftp://flvvideo.example/master.m3u8"))
        assertEquals(Hoster.UNKNOWN, LegionAnimeParsing.hoster("ftp://cdnlat4animecen.example/video.class"))
    }

    @Test
    fun `preserves dispatch precedence`() {
        assertEquals(Hoster.STREAM_WISH, LegionAnimeParsing.hoster("https://jkanime.net/streamwish"))
        assertEquals(Hoster.MEDIA_FIRE, LegionAnimeParsing.hoster("https://streamtape.com/mediafire"))
        assertEquals(Hoster.JKANIME, LegionAnimeParsing.hoster("https://jkanime.net/stream/amz.php?file=x"))
        assertEquals(Hoster.AMAZON, LegionAnimeParsing.hoster("https://example.test/stream/amz.php?file=x"))
    }

    @Test
    fun `returns unknown for unsupported or empty urls`() {
        assertEquals(Hoster.UNKNOWN, LegionAnimeParsing.hoster("https://unknown.example/video"))
        assertEquals(Hoster.UNKNOWN, LegionAnimeParsing.hoster(""))
    }
}
