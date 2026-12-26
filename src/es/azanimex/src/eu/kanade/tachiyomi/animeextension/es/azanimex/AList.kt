package eu.kanade.tachiyomi.animeextension.es.azanimex

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import org.jsoup.nodes.Document
import java.io.IOException

internal object AList {
    const val MAX_PAGES = 100

    data class Episode(
        val url: String,
        val name: String,
        val number: Float,
    )

    data class Listing(
        val episodes: List<Episode>,
        val hasMore: Boolean,
    )

    @Serializable
    private data class FileItem(
        val name: String = "",
        @SerialName("is_dir") val isDirectory: Boolean = false,
        @SerialName("virtual_path") val virtualPath: String? = null,
        val sign: String = "",
    )

    private val json = Json { ignoreUnknownKeys = true }
    private val videoExtensions = setOf("mp4", "mkv", "webm", "avi", "mov", "m4v", "ts")
    private val episodeNumber = Regex("""-\s*(\d+(?:\.\d+)?)(?=\s*(?:\[|$|\s|-))""")
    private val leadingGroup = Regex("""^\s*\[[^]]+]\s*""")
    private val trailingTags = Regex("""(\s*\[[^]]+])+\s*$""")
    private val repeatedWhitespace = Regex("""\s+""")

    fun apiUrl(sourceUrl: String): String = sourceUrl.toHttpUrl().newBuilder()
        .encodedPath("/api/fs/list")
        .encodedQuery(null)
        .fragment(null)
        .build()
        .toString()

    fun sourceUrl(document: Document, siteHost: String): String = document.select("a[href]").mapNotNull { anchor ->
        anchor.absUrl("href").takeIf { url ->
            url.toHttpUrlOrNull()?.let { link ->
                link.scheme == "https" &&
                    (link.host == "az-animex.com" || link.host.endsWith(".az-animex.com")) &&
                    link.host != siteHost
            } == true
        }
    }.firstOrNull() ?: throw IllegalStateException("No se encontró la URL de los episodios")

    fun requestBody(sourceUrl: String, page: Int = 1): String = buildJsonObject {
        put("path", sourcePath(sourceUrl))
        put("password", "")
        put("page", page)
        put("per_page", 100)
        put("refresh", false)
    }.toString()

    fun sourcePath(sourceUrl: String): String {
        val segments = sourceUrl.toHttpUrl().pathSegments.filter(String::isNotEmpty)
        val relativeSegments = if (segments.firstOrNull() == "es") segments.drop(1) else segments
        return "/${relativeSegments.joinToString("/")}/"
    }

    fun episodes(sourceUrl: String, body: String): List<Episode> = listing(sourceUrl, body).episodes

    fun listing(sourceUrl: String, body: String): Listing {
        val source = runCatching { sourceUrl.toHttpUrl() }
            .getOrElse { throw IOException("Invalid AList source URL: $sourceUrl", it) }
        val root = runCatching { json.parseToJsonElement(body).jsonObject }
            .getOrElse { throw IOException("AList response was not valid JSON: ${sanitize(body)}", it) }
        val code = (root["code"] as? JsonPrimitive)?.intOrNull
            ?: throw IOException("AList response did not include a status code: ${sanitize(body)}")
        if (code != 200) {
            val message = (root["message"] as? JsonPrimitive)?.content?.takeIf(String::isNotBlank)
            throw IOException("AList request failed with code $code: ${message?.let(::sanitize) ?: sanitize(body)}")
        }

        val data = root["data"] as? JsonObject ?: return Listing(emptyList(), false)
        val content = data["content"]?.let { element -> runCatching { element.jsonArray }.getOrNull() }
            ?: return Listing(emptyList(), false)
        val sourcePath = sourcePath(sourceUrl)

        val episodes = content.mapNotNull { element ->
            val item = runCatching { json.decodeFromJsonElement<FileItem>(element) }.getOrNull()
                ?: return@mapNotNull null
            if (item.isDirectory || !item.name.hasVideoExtension() || item.sign.isBlank()) {
                return@mapNotNull null
            }
            val virtualPath = item.virtualPath?.takeIf { it.startsWith("/") } ?: sourcePath + item.name
            Episode(
                url = rawUrl(source, virtualPath, item.sign),
                name = cleanName(item.name),
                number = episodeNumber(item.name),
            )
        }.sortedByDescending { it.number }
        return Listing(episodes, hasMore(data))
    }

    private fun hasMore(data: JsonObject): Boolean {
        val explicit = (data["has_more"] as? JsonPrimitive)?.booleanOrNull
        if (explicit != null) return explicit
        val page = (data["page"] as? JsonPrimitive)?.intOrNull ?: 1
        val pagesTotal = (data["pages_total"] as? JsonPrimitive)?.intOrNull ?: return false
        return page < pagesTotal
    }

    fun episodeNumber(filename: String): Float = episodeNumber.findAll(filename)
        .lastOrNull()
        ?.groupValues
        ?.get(1)
        ?.toFloatOrNull()
        ?: 0f

    fun cleanName(filename: String): String {
        val withoutExtension = filename.substringBeforeLast('.', filename)
        val withoutGroup = leadingGroup.replace(withoutExtension, "")
        val withoutTrailingTags = trailingTags.replace(withoutGroup, "")
        return repeatedWhitespace.replace(withoutTrailingTags, " ").trim()
    }

    private fun String.hasVideoExtension(): Boolean = substringAfterLast('.', "").lowercase() in videoExtensions

    private fun rawUrl(origin: HttpUrl, virtualPath: String, sign: String): String {
        val builder = origin.newBuilder()
            .encodedPath("/")
            .encodedQuery(null)
            .fragment(null)
            .build()
            .newBuilder()
            .addPathSegment("d")

        virtualPath.trim('/').split('/')
            .filter { it.isNotEmpty() && it != "." && it != ".." }
            .forEach(builder::addPathSegment)

        return builder.addQueryParameter("sign", sign).build().toString()
    }

    private fun sanitize(body: String): String = body
        .replace(Regex(""""sign"\s*:\s*"[^"]*""""), "\"sign\":\"<redacted>\"")
        .replace(Regex("""sign=[^&\s,"]+"""), "sign=<redacted>")
        .take(300)
}
