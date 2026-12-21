package aniyomi.lib.gdriveplayerextractor

import eu.kanade.tachiyomi.animesource.model.Track
import eu.kanade.tachiyomi.animesource.model.Video
import keiyoushi.lib.cryptoaes.CryptoAES.decryptWithSalt
import keiyoushi.lib.unpacker.Unpacker
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import okhttp3.Headers
import okhttp3.OkHttpClient
import okhttp3.Request
import org.jsoup.Jsoup

class GdrivePlayerExtractor internal constructor(
    private val client: OkHttpClient,
    private val decrypt: (ciphertext: String, salt: String, password: String) -> String?,
) {
    constructor(client: OkHttpClient) : this(
        client,
        { ciphertext, salt, password ->
            decryptWithSalt(ciphertext, salt, password).takeIf { it.isNotEmpty() }
        },
    )

    fun videosFromUrl(url: String, name: String, headers: Headers): List<Video> {
        val newUrl = url.replace(".us", ".to").replace(".me", ".to")
        val request = Request.Builder().url(newUrl).headers(headers).build()
        val body = client.newCall(request).execute().body.string()

        val subtitleList = Jsoup.parse(body).selectFirst("div:contains(\\.srt)")
            ?.let { element ->
                val subUrl = "https://gdriveplayer.to/?subtitle=" + element.text()
                listOf(Track(subUrl, "Subtitles"))
            } ?: emptyList()

        val eval = Unpacker.unpack(body).replace("\\", "")
        val json = REGEX_DATAJSON.getFirst(eval)
            ?.let { runCatching { Json.decodeFromString<JsonObject>(it) }.getOrNull() }
            ?: return emptyList()
        val sojson = REGEX_SOJSON.getFirst(eval)
            ?.let { encoded ->
                runCatching {
                    encoded.split(Regex("\\D+"))
                        .filter(String::isNotEmpty)
                        .joinToString("") { Char(it.toInt()).toString() }
                }.getOrNull()
            }
            ?: return emptyList()
        val password = REGEX_PASSWORD.getFirst(sojson) ?: return emptyList()
        val decrypted = decryptAES(password, json) ?: return emptyList()

        val secondEval = Unpacker.unpack(decrypted).replace("\\", "")
        return REGEX_VIDEOURL.findAll(secondEval)
            .distinctBy { it.groupValues[2] } // remove duplicates by quality
            .map {
                val qualityStr = it.groupValues[2]
                val quality = "$PLAYER_NAME ${qualityStr}p - $name"
                val videoUrl = "https:" + it.groupValues[1] + "&res=$qualityStr"
                Video(videoUrl, quality, videoUrl, subtitleTracks = subtitleList)
            }.toList()
    }

    private fun decryptAES(password: String, json: JsonObject): String? {
        val salt = (json["s"] as? JsonPrimitive)?.contentOrNull ?: return null
        val ciphertext = (json["ct"] as? JsonPrimitive)?.contentOrNull ?: return null
        return decrypt(ciphertext, salt, password)
    }

    private fun Regex.getFirst(item: String): String? = find(item)?.groupValues?.getOrNull(1)

    companion object {
        private const val PLAYER_NAME = "GDRIVE"

        private val REGEX_DATAJSON = Regex("data=\"(\\S+?)\";")
        private val REGEX_PASSWORD = Regex("var pass = \"(\\S+?)\"")
        private val REGEX_SOJSON = Regex("null,['|\"](\\w+)['|\"]")
        private val REGEX_VIDEOURL = Regex("file\":\"(\\S+?)\".*?res=(\\d+)")
    }
}
