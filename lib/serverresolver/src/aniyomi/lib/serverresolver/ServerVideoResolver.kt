package aniyomi.lib.serverresolver

import aniyomi.lib.burstcloudextractor.BurstCloudExtractor
import aniyomi.lib.doodextractor.DoodExtractor
import aniyomi.lib.fastreamextractor.FastreamExtractor
import aniyomi.lib.filemoonextractor.FilemoonExtractor
import aniyomi.lib.mp4uploadextractor.Mp4uploadExtractor
import aniyomi.lib.okruextractor.OkruExtractor
import aniyomi.lib.streamlareextractor.StreamlareExtractor
import aniyomi.lib.streamsilkextractor.StreamSilkExtractor
import aniyomi.lib.streamtapeextractor.StreamTapeExtractor
import aniyomi.lib.streamwishextractor.StreamWishExtractor
import aniyomi.lib.upstreamextractor.UpstreamExtractor
import aniyomi.lib.uqloadextractor.UqloadExtractor
import aniyomi.lib.vidguardextractor.VidGuardExtractor
import aniyomi.lib.vidhideextractor.VidHideExtractor
import aniyomi.lib.voeextractor.VoeExtractor
import aniyomi.lib.youruploadextractor.YourUploadExtractor
import eu.kanade.tachiyomi.animesource.model.Video
import eu.kanade.tachiyomi.network.GET
import eu.kanade.tachiyomi.network.awaitSuccess
import keiyoushi.utils.useAsJsoup
import okhttp3.Headers
import okhttp3.OkHttpClient
import org.jsoup.nodes.Document
import java.net.URLEncoder

class ServerVideoResolver(
    private val client: OkHttpClient,
    private val headers: Headers,
) {
    private val voeExtractor by lazy { VoeExtractor(client, headers) }
    private val okruExtractor by lazy { OkruExtractor(client) }
    private val filemoonExtractor by lazy { FilemoonExtractor(client) }
    private val uqloadExtractor by lazy { UqloadExtractor(client) }
    private val mp4uploadExtractor by lazy { Mp4uploadExtractor(client) }
    private val streamWishExtractor by lazy { StreamWishExtractor(client, headers) }
    private val doodExtractor by lazy { DoodExtractor(client) }
    private val streamlareExtractor by lazy { StreamlareExtractor(client) }
    private val yourUploadExtractor by lazy { YourUploadExtractor(client) }
    private val burstCloudExtractor by lazy { BurstCloudExtractor(client) }
    private val fastreamExtractor by lazy { FastreamExtractor(client, headers) }
    private val upstreamExtractor by lazy { UpstreamExtractor(client) }
    private val streamTapeExtractor by lazy { StreamTapeExtractor(client) }
    private val vidHideExtractor by lazy { VidHideExtractor(client, headers) }
    private val streamSilkExtractor by lazy { StreamSilkExtractor(client) }
    private val vidGuardExtractor by lazy { VidGuardExtractor(client) }

    internal fun match(url: String, serverName: String? = null): String? {
        val source = (serverName?.ifEmpty { url } ?: url).lowercase()
        return conventions.firstOrNull { (_, names) -> names.any { it.lowercase() in source } }?.first
    }

    suspend fun resolve(url: String, prefix: String = "", serverName: String? = null): List<Video>? = when (match(url, serverName)) {
        "voe" -> voeExtractor.videosFromUrl(url, "$prefix ")
        "okru" -> okruExtractor.videosFromUrl(url, prefix)
        "filemoon" -> filemoonExtractor.videosFromUrl(url, prefix = "$prefix Filemoon:")
        "amazon" -> extractAmazonVideo(url, prefix)
        "uqload" -> uqloadExtractor.videosFromUrl(url, "$prefix ")
        "mp4upload" -> mp4uploadExtractor.videosFromUrl(url, headers, prefix = "$prefix ")
        "streamwish" -> streamWishExtractor.videosFromUrl(url, videoNameGen = { "$prefix StreamWish:$it" })
        "doodstream" -> doodExtractor.videosFromUrl(url, "$prefix DoodStream")
        "streamlare" -> streamlareExtractor.videosFromUrl(url, prefix)
        "yourupload" -> yourUploadExtractor.videoFromUrl(url, headers = headers, prefix = "$prefix ")
        "burstcloud" -> burstCloudExtractor.videoFromUrl(url, headers = headers, prefix = "$prefix ")
        "fastream" -> fastreamExtractor.videosFromUrl(url, prefix = "$prefix Fastream:")
        "upstream" -> upstreamExtractor.videosFromUrl(url, prefix = "$prefix ")
        "streamsilk" -> streamSilkExtractor.videosFromUrl(url, videoNameGen = { "$prefix StreamSilk:$it" })
        "streamtape" -> streamTapeExtractor.videosFromUrl(url, quality = "$prefix StreamTape")
        "vidhide" -> vidHideExtractor.videosFromUrl(url, videoNameGen = { "$prefix - VidHide:$it" })
        "vidguard" -> vidGuardExtractor.videosFromUrl(url, prefix = "$prefix ")
        else -> null
    }

    private suspend fun extractAmazonVideo(url: String, prefix: String): List<Video> {
        val body = client.newCall(GET(url)).awaitSuccess().useAsJsoup()
        val shareId = parseAmazonShareId(body) ?: return emptyList()

        val amazonApiJson = client.newCall(GET(amazonSharesUrl(shareId))).awaitSuccess().useAsJsoup()
        val epId = parseAmazonEpId(amazonApiJson.toString()) ?: return emptyList()

        val amazonApi = client.newCall(GET(amazonChildrenUrl(epId, shareId))).awaitSuccess().useAsJsoup()
        val videoUrl = parseAmazonVideoUrl(amazonApi.toString()) ?: return emptyList()
        return listOf(Video(videoUrl, "$prefix Amazon", videoUrl))
    }

    internal fun amazonSharesUrl(shareId: String): String = "https://www.amazon.com/drive/v1/shares/${encodeAmazonId(shareId)}?resourceVersion=V2&ContentType=JSON&asset=ALL"

    internal fun amazonChildrenUrl(epId: String, shareId: String): String = "https://www.amazon.com/drive/v1/nodes/${encodeAmazonId(epId)}/children?resourceVersion=V2&ContentType=JSON&limit=200&sort=%5B%22kind+DESC%22%2C%22modifiedDate+DESC%22%5D&asset=ALL&tempLink=true&shareId=${encodeAmazonId(shareId)}"

    private fun encodeAmazonId(id: String): String = URLEncoder.encode(id, Charsets.UTF_8.name())

    internal fun parseAmazonShareId(document: Document): String? {
        val script = document.selectFirst("script:containsData(var shareId)")?.data() ?: return null
        return extractQuotedValue(script, "shareId = \"")
    }

    internal fun parseAmazonEpId(json: String): String? = extractQuotedValue(json, "\"id\":\"")

    internal fun parseAmazonVideoUrl(json: String): String? {
        val folder = json.substringAfter("\"FOLDER\":", missingDelimiterValue = "")
        if (folder.isEmpty()) return null
        return extractQuotedValue(folder, "tempLink\":\"")
    }

    private fun extractQuotedValue(text: String, marker: String): String? {
        val markerIndex = text.indexOf(marker)
        if (markerIndex < 0) return null
        val valueStart = markerIndex + marker.length
        val valueEnd = text.indexOf('"', valueStart)
        if (valueEnd < 0) return null
        return text.substring(valueStart, valueEnd).takeIf { it.isNotBlank() }
    }

    companion object {
        internal val conventions = listOf(
            "voe" to listOf("voe", "tubelessceliolymph", "simpulumlamerop", "urochsunloath", "nathanfromsubject", "yip.", "metagnathtuggers", "donaldlineelse"),
            "okru" to listOf("ok.ru", "okru"),
            "filemoon" to listOf("filemoon", "moonplayer", "moviesm4u", "files.im", "bysezoxexe"),
            "amazon" to listOf("amazon", "amz"),
            "uqload" to listOf("uqload"),
            "mp4upload" to listOf("mp4upload"),
            "streamwish" to listOf("wishembed", "streamwish", "strwish", "wish", "Kswplayer", "Swhoi", "Multimovies", "Uqloads", "neko-stream", "swdyu", "iplayerhls", "streamgg", "streamw"),
            "doodstream" to listOf("doodstream", "dood.", "ds2play", "doods.", "ds2video", "dooood", "d000d", "d0000d"),
            "streamlare" to listOf("streamlare", "slmaxed"),
            "yourupload" to listOf("yourupload", "upload"),
            "burstcloud" to listOf("burstcloud", "burst"),
            "fastream" to listOf("fastream"),
            "upstream" to listOf("upstream"),
            "streamsilk" to listOf("streamsilk"),
            "streamtape" to listOf("streamtape", "stp", "stape", "shavetape", "streamadblock"),
            "vidhide" to listOf("ahvsh", "streamhide", "guccihide", "streamvid", "vidhide", "kinoger", "smoothpre", "dhtpre", "peytonepre", "earnvids", "ryderjet", "hgcloud", "hglink", "minochinos", "movearnpre", "dintezuvio"),
            "vidguard" to listOf("vembed", "guard", "listeamed", "bembed", "vgfplay"),
        )
    }
}
