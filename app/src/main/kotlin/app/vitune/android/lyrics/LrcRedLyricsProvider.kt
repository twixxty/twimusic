package app.vitune.android.lyrics

import android.content.Context
import app.vitune.android.betterlyrics.TTMLParser
import app.vitune.android.preferences.LyricsPreferences
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.plugins.defaultRequest
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.parameter
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpStatusCode
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlin.math.abs

/**
 * Ported from Metrolist's LrcredLyricsProvider (https://lrc.red/api/v1).
 */
object LrcRedLyricsProvider : LyricsProvider {
    override val name = "lrc.red"

    private const val LRCRED_BASE_URL = "https://lrc.red/api/v1"
    private const val LRCRED_ORIGIN = "https://lrc.red"
    private const val MAX_LYRICS_RESPONSE_BYTES = 1024 * 1024

    private val NON_ALPHANUMERIC_OR_SPACE = Regex("""[^\p{L}\p{N}\s]""")
    private val MULTIPLE_SPACES = Regex("""\s+""")
    private val BRACKETED_FEAT =
        Regex("""[\(\[](?:feat\.?|ft\.?|with|prod\.?|bonus track|remaster(?:ed)?)[^\)\]]*[\)\]]""", RegexOption.IGNORE_CASE)
    private val TRAILING_FEAT =
        Regex("""\b(?:feat\.?|ft\.?|with)\s+.*$""", RegexOption.IGNORE_CASE)
    private val BRACKETED_MEDIA_TAGS =
        Regex(
            """[\(\[](?:official|music video|video|audio|lyrics?|visualizer|album version|explicit)[^\)\]]*[\)\]]""",
            RegexOption.IGNORE_CASE,
        )
    private val ARTIST_DELIMITER =
        Regex("""[,&/]|(?:\b(?:feat\.?|ft\.?|with|x)\b)""", RegexOption.IGNORE_CASE)
    private val VIDEO_TAG_REMOVAL =
        Regex(
            """\s*[\(\[](?:Official\s*(?:Music\s*)?Video|Music\s*Video|Official\s*Audio|Audio|Lyric\s*Video|Official\s*Lyric\s*Video)[\)\]]""",
            RegexOption.IGNORE_CASE,
        )

    private val MODIFIER_KEYWORDS =
        listOf(
            "slowed",
            "reverb",
            "remix",
            "mixed",
            "dj mix",
            "mashup",
            "cover",
            "tribute",
            "karaoke",
            "instrumental",
            "acoustic",
            "sped up",
            "speed up",
            "live",
            "edit",
            "versión",
            "version",
            "bpm",
            "guitar",
            "piano",
            "lofi",
            "lo-fi",
            "nightcore",
            "club mix",
            "extended mix",
            "radio edit",
        )

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    private val client by lazy {
        app.vitune.android.utils.SharedHttp.ktorClient {
            install(ContentNegotiation) {
                json(json)
            }
            install(HttpTimeout) {
                requestTimeoutMillis = 15000
                connectTimeoutMillis = 10000
                socketTimeoutMillis = 15000
            }
            defaultRequest {
                header(
                    "User-Agent",
                    "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Mobile Safari/537.36"
                )
            }
            expectSuccess = false
        }
    }

    override fun isEnabled(context: Context): Boolean = LyricsPreferences.enableLrcRed

    @Serializable
    data class LrcredSearchResponse(
        val results: List<LrcredResult> = emptyList(),
        val source: String? = null,
        val total: Int? = null,
    )

    @Serializable
    data class LrcredResult(
        val id: String? = null,
        val isrc: String? = null,
        @SerialName("track_name")
        val trackName: String? = null,
        @SerialName("artist_name")
        val artistName: String? = null,
        @SerialName("album_name")
        val albumName: String? = null,
        val duration: Double? = null,
        val lyricsUrl: String? = null,
        @SerialName("timing_type")
        val timingType: String? = null,
    )

    override suspend fun getLyrics(
        context: Context,
        id: String,
        title: String,
        artist: String,
        duration: Int,
        album: String?
    ): Result<String> = runCatching {
        val durationSec = if (duration > 0) duration.toLong() else 0L
        val primary = fetchFromApi(title, artist, durationSec, album, isrc = null)
        if (!primary.isNullOrBlank()) return@runCatching primary

        val cleanTitle = cleanVideoTitle(title)
        if (cleanTitle != title || durationSec > 0L) {
            val fallback = fetchFromApi(cleanTitle, artist, durationSec = 0L, album = album, isrc = null)
            if (!fallback.isNullOrBlank()) return@runCatching fallback
        }

        throw IllegalStateException("No matching lyrics from lrc.red")
    }

    override suspend fun getAllLyrics(
        context: Context,
        id: String,
        title: String,
        artist: String,
        duration: Int,
        album: String?,
        callback: (String) -> Unit
    ) {
        val query = "$title $artist".trim()
        if (query.isEmpty()) return

        val results = searchApi(query)
        val ranked = results
            .sortedByDescending { item ->
                scoreCandidate(
                    item = item,
                    title = title,
                    artist = artist,
                    durationSec = if (duration > 0) duration.toLong() else 0L,
                    album = album
                ) ?: Double.NEGATIVE_INFINITY
            }
            .take(8)

        for (item in ranked) {
            val parsed = fetchAndParse(item)
            if (!parsed.isNullOrBlank()) {
                callback(parsed)
            }
        }
    }

    private suspend fun fetchFromApi(
        title: String,
        artist: String,
        durationSec: Long,
        album: String?,
        isrc: String?,
    ): String? {
        val query = "$title $artist".trim()
        if (query.isEmpty()) return null

        val results = searchApi(query)
        if (results.isEmpty()) return null

        val match = findBestMatch(
            results = results,
            title = title,
            artist = artist,
            durationSec = durationSec,
            album = album,
            isrc = isrc
        ) ?: return null

        return fetchAndParse(match)
    }

    private suspend fun searchApi(query: String): List<LrcredResult> {
        return try {
            val response = client.get(LRCRED_BASE_URL) {
                parameter("q", query)
            }
            if (response.status != HttpStatusCode.OK) return emptyList()
            val body = response.bodyAsText()
            if (body.isBlank() || body.length > MAX_LYRICS_RESPONSE_BYTES) return emptyList()
            json.decodeFromString<LrcredSearchResponse>(body).results
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
            emptyList()
        }
    }

    private suspend fun fetchAndParse(match: LrcredResult): String? {
        val lyricsUrl = match.lyricsUrl?.takeIf { it.isNotBlank() } ?: return null
        val fullLyricsUrl = if (lyricsUrl.startsWith("/")) "$LRCRED_ORIGIN$lyricsUrl" else lyricsUrl

        val rawText = try {
            val response = client.get(fullLyricsUrl)
            if (response.status != HttpStatusCode.OK) return null
            val body = response.bodyAsText()
            if (body.isBlank() || body.length > MAX_LYRICS_RESPONSE_BYTES) return null
            body
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
            return null
        }

        val trimmed = rawText.trimStart()
        if (trimmed.startsWith("<!doctype", ignoreCase = true) || trimmed.startsWith("<html", ignoreCase = true)) {
            return null
        }

        return if (trimmed.startsWith("<")) {
            val parsedLines = runCatching { TTMLParser.parseTTML(rawText) }.getOrNull()
            if (!parsedLines.isNullOrEmpty()) {
                val lrc = TTMLParser.toLRC(parsedLines)
                if (lrc.isNotBlank()) lrc else null
            } else {
                TTMLParser.extractPlainText(rawText)?.takeIf { it.isNotBlank() }
            }
        } else {
            rawText.takeIf { it.isNotBlank() }
        }
    }

    private fun cleanVideoTitle(title: String): String = title.replace(VIDEO_TAG_REMOVAL, "").trim()

    internal fun normalize(str: String?): String {
        if (str.isNullOrBlank()) return ""
        return str
            .lowercase()
            .replace(NON_ALPHANUMERIC_OR_SPACE, " ")
            .replace(MULTIPLE_SPACES, " ")
            .trim()
    }

    internal fun cleanBaseTitle(str: String?): String {
        if (str.isNullOrBlank()) return ""
        var s = str.lowercase()
        s = s.replace(BRACKETED_FEAT, "")
        s = s.replace(TRAILING_FEAT, "")
        s = s.replace(BRACKETED_MEDIA_TAGS, "")
        return normalize(s)
    }

    internal fun extractArtists(str: String?): List<String> {
        if (str.isNullOrBlank()) return emptyList()
        return str
            .split(ARTIST_DELIMITER)
            .map { normalize(it) }
            .filter { it.isNotEmpty() }
    }

    internal fun findBestMatch(
        results: List<LrcredResult>,
        title: String,
        artist: String,
        durationSec: Long,
        album: String?,
        isrc: String?,
    ): LrcredResult? {
        if (results.isEmpty()) return null

        if (!isrc.isNullOrBlank()) {
            val targetIsrc = isrc.trim().uppercase()
            val isrcMatch = results.firstOrNull { it.isrc?.trim()?.uppercase() == targetIsrc }
            if (isrcMatch != null) return isrcMatch
        }

        var bestItem: LrcredResult? = null
        var maxScore = Double.NEGATIVE_INFINITY

        for (item in results) {
            val score = scoreCandidate(item, title, artist, durationSec, album) ?: continue
            if (score > maxScore) {
                maxScore = score
                bestItem = item
            }
        }

        return if (bestItem != null && maxScore > 0.0) bestItem else null
    }

    private fun scoreCandidate(
        item: LrcredResult,
        title: String,
        artist: String,
        durationSec: Long,
        album: String?,
    ): Double? {
        val targetDuration = durationSec.toDouble()
        val itemDuration = item.duration ?: 0.0
        if (targetDuration > 0 && itemDuration > 0 && abs(itemDuration - targetDuration) > 2.0) {
            return null
        }

        val targetFullTitle = normalize(title)
        val targetBaseTitle = cleanBaseTitle(title)
        val targetArtist = normalize(artist)
        val targetAlbum = normalize(album)

        val targetTitleLower = title.lowercase()
        val targetAlbumLower = album?.lowercase().orEmpty()
        val targetModifiers = MODIFIER_KEYWORDS.filter { kw ->
            targetTitleLower.contains(kw) || targetAlbumLower.contains(kw)
        }

        val itemFullTitle = normalize(item.trackName)
        val itemBaseTitle = cleanBaseTitle(item.trackName)
        val itemArtist = normalize(item.artistName)
        val itemAlbum = normalize(item.albumName)

        var score = 0.0

        if (targetFullTitle.isNotEmpty() && itemFullTitle.isNotEmpty() && targetFullTitle == itemFullTitle) {
            score += 50.0
        } else if (targetBaseTitle.isNotEmpty() && itemBaseTitle.isNotEmpty()) {
            if (targetBaseTitle == itemBaseTitle) {
                score += 35.0
            } else if (itemBaseTitle.contains(targetBaseTitle) || targetBaseTitle.contains(itemBaseTitle)) {
                score += 15.0
            } else {
                score -= 40.0
            }
        }

        if (targetArtist.isNotEmpty() && itemArtist.isNotEmpty()) {
            if (targetArtist == itemArtist) {
                score += 30.0
            } else if (itemArtist.contains(targetArtist) || targetArtist.contains(itemArtist)) {
                score += 15.0
            } else {
                val targetArtists = extractArtists(artist)
                val itemArtists = extractArtists(item.artistName)
                val hasOverlap = targetArtists.any { ta ->
                    itemArtists.any { ia -> ia == ta || ia.contains(ta) || ta.contains(ia) }
                }
                if (hasOverlap) {
                    score += 10.0
                } else {
                    return null
                }
            }
        }

        if (targetAlbum.isNotEmpty() && itemAlbum.isNotEmpty()) {
            if (targetAlbum == itemAlbum) {
                score += 35.0
            } else if (itemAlbum.contains(targetAlbum) || targetAlbum.contains(itemAlbum)) {
                score += 20.0
            }

            val targetIsSingle = targetAlbum.contains("single")
            val itemIsSingle = itemAlbum.contains("single")
            if (!targetIsSingle && itemIsSingle) {
                score -= 15.0
            } else if (targetIsSingle && itemIsSingle) {
                score += 10.0
            }
        }

        if (targetDuration > 0 && itemDuration > 0) {
            val diff = abs(itemDuration - targetDuration)
            when {
                diff == 0.0 -> score += 25.0
                diff <= 1.0 -> score += 20.0
                diff <= 2.0 -> score += 15.0
            }
        }

        when (item.timingType?.lowercase()) {
            "word" -> score += 15.0
            "line" -> score += 8.0
            else -> score -= 10.0
        }

        val itemTrackLower = item.trackName?.lowercase().orEmpty()
        val itemAlbumLower = item.albumName?.lowercase().orEmpty()
        val itemModifiers = MODIFIER_KEYWORDS.filter { kw ->
            itemTrackLower.contains(kw) || itemAlbumLower.contains(kw)
        }
        for (kw in itemModifiers) {
            if (kw !in targetModifiers) {
                score -= 30.0
            }
        }

        return score
    }
}
