package app.vitune.android.canvas

import app.vitune.android.utils.SharedHttp
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.readBytes
import io.ktor.http.HttpStatusCode
import io.ktor.client.request.get
import io.ktor.client.request.parameter
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

object SpotifyCanvasProvider {
    private val ARTIST_SPLIT_REGEX = Regex("(?i)\\b(?:feat\\.?|ft\\.?|with|and|x)\\b")
    private val PRIMARY_ARTIST_SUFFIX_REGEX = Regex("(?i)\\s+(?:feat\\.?|ft\\.?|with)\\b.*")
    private val APOSTROPHE_REGEX = Regex("[’‘'`]")
    private val BRACKETED_CONTENT_REGEX = Regex("\\s*[(\\[].*?[)\\]]")
    private val NON_MATCH_CHAR_REGEX = Regex("[^\\p{L}\\p{N}\\s']")
    private val MULTI_SPACE_REGEX = Regex("\\s+")

    private val client by lazy {
        SharedHttp.ktorClient {
            expectSuccess = false
        }
    }

    private val json = Json { ignoreUnknownKeys = true }

    private data class CachedCanvasUrl(val url: String?)
    private val apiCache = android.util.LruCache<String, CachedCanvasUrl>(64)

    /**
     * Spotify canvas through artwork.boidu.dev: no Spotify login needed. [durationSeconds] helps
     * the server pick the right version of the track. When album metadata is missing (or multi-artist
     * credits prevent an exact match), falls back to resolving canonical album/artist metadata via iTunes.
     */
    suspend fun getCanvasUrlFromApi(
        title: String,
        artist: String,
        album: String?,
        durationSeconds: Int?
    ): String? {
        val cleanTitle = title.trim()
        val cleanArtist = artist.trim()
        val cleanAlbum = album?.trim()?.takeIf { it.isNotEmpty() }
        val cacheKey = "${cleanTitle.lowercase()}|${cleanArtist.lowercase()}|${cleanAlbum.orEmpty().lowercase()}|${durationSeconds ?: -1}"
        apiCache.get(cacheKey)?.let { return it.url }

        val direct = fetchFromBoidu(cleanTitle, cleanArtist, cleanAlbum, durationSeconds)
        if (direct != null) {
            apiCache.put(cacheKey, CachedCanvasUrl(direct))
            return direct
        }

        // Tracks on soundtracks / multi-artist compilations often require the album parameter on boidu.dev.
        val itunesMatch = lookupItunesTrack(cleanTitle, cleanArtist)
        val resolvedTitle = itunesMatch?.first ?: cleanTitle
        val resolvedArtist = itunesMatch?.second ?: cleanArtist
        val resolvedAlbum = itunesMatch?.third ?: cleanAlbum

        var found: String? = null
        if (!resolvedAlbum.isNullOrBlank() && !resolvedAlbum.equals(cleanAlbum, ignoreCase = true)) {
            found = fetchFromBoidu(cleanTitle, cleanArtist, resolvedAlbum, durationSeconds)
                ?: fetchFromBoidu(resolvedTitle, resolvedArtist, resolvedAlbum, durationSeconds)
        } else if (itunesMatch != null && !resolvedArtist.equals(cleanArtist, ignoreCase = true)) {
            found = fetchFromBoidu(resolvedTitle, resolvedArtist, resolvedAlbum, durationSeconds)
        }

        if (found == null && durationSeconds != null && durationSeconds > 0) {
            found = fetchFromBoidu(resolvedTitle, resolvedArtist, resolvedAlbum, null)
        }

        if (found == null) {
            val primaryArtist = extractPrimaryArtist(cleanArtist)
            if (primaryArtist.isNotEmpty() && !primaryArtist.equals(cleanArtist, ignoreCase = true)) {
                found = fetchFromBoidu(cleanTitle, primaryArtist, resolvedAlbum, durationSeconds)
                    ?: if (durationSeconds != null && durationSeconds > 0) {
                        fetchFromBoidu(cleanTitle, primaryArtist, resolvedAlbum, null)
                    } else null
            }
        }

        apiCache.put(cacheKey, CachedCanvasUrl(found))
        return found
    }

    private suspend fun fetchFromBoidu(
        title: String,
        artist: String,
        album: String?,
        durationSeconds: Int?
    ): String? = runCatching {
        if (title.isBlank() || artist.isBlank()) return@runCatching null
        val response = client.get("https://artwork.boidu.dev/canvas") {
            parameter("s", title)
            parameter("a", artist)
            if (!album.isNullOrBlank()) parameter("al", album)
            if (durationSeconds != null && durationSeconds > 0) parameter("d", durationSeconds)
        }
        if (response.status != HttpStatusCode.OK) return@runCatching null
        val root = json.parseToJsonElement(String(response.readBytes(), Charsets.UTF_8)).jsonObject
        if (root["error"]?.jsonPrimitive?.contentOrNull != null) return@runCatching null
        root["videoUrl"]?.jsonPrimitive?.contentOrNull?.takeIf { it.startsWith("http") }
    }.getOrNull()

    private suspend fun lookupItunesTrack(
        title: String,
        artist: String
    ): Triple<String, String, String>? = runCatching {
        val primary = extractPrimaryArtist(artist)
        val term = "$title $primary".trim()
        val response = client.get("https://itunes.apple.com/search") {
            parameter("term", term)
            parameter("entity", "song")
            parameter("limit", 8)
        }
        if (response.status != HttpStatusCode.OK) return@runCatching null
        val root = json.parseToJsonElement(String(response.readBytes(), Charsets.UTF_8)).jsonObject
        val results = root["results"] as? kotlinx.serialization.json.JsonArray ?: return@runCatching null
        val wantTitle = normalizeForMatch(title)
        val artistTokens = artist.split(',', '&', '•', '/')
            .flatMap { it.split(ARTIST_SPLIT_REGEX) }
            .map { normalizeForMatch(it) }
            .filter { it.length >= 2 }
        val allowCoverOrKaraoke = title.contains("karaoke", ignoreCase = true) ||
            title.contains("instrumental", ignoreCase = true)

        for (element in results) {
            val obj = element as? kotlinx.serialization.json.JsonObject ?: continue
            val trackName = obj["trackName"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
            val artistName = obj["artistName"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
            val collectionName = obj["collectionName"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
            if (trackName.isEmpty() || artistName.isEmpty() || collectionName.isEmpty()) continue
            if (!allowCoverOrKaraoke && (
                    trackName.contains("karaoke", ignoreCase = true) ||
                        trackName.contains("instrumental", ignoreCase = true) ||
                        collectionName.contains("karaoke", ignoreCase = true)
                    )
            ) continue
            val normTrack = normalizeForMatch(trackName)
            val titleMatches = normTrack == wantTitle ||
                normTrack.startsWith(wantTitle) ||
                wantTitle.startsWith(normTrack)
            if (!titleMatches) continue
            val normArtist = normalizeForMatch(artistName)
            val artistMatches = artistTokens.isEmpty() || artistTokens.any { token ->
                normArtist.contains(token) || token.contains(normArtist)
            }
            if (artistMatches) {
                return@runCatching Triple(trackName, artistName, collectionName)
            }
        }
        null
    }.getOrNull()

    private fun extractPrimaryArtist(artist: String): String =
        artist.split(',', '&', '•', '/')
            .firstOrNull()
            ?.replace(PRIMARY_ARTIST_SUFFIX_REGEX, "")
            ?.trim()
            .orEmpty()

    private fun normalizeForMatch(value: String): String =
        value.lowercase()
            .replace(APOSTROPHE_REGEX, "'")
            .replace(BRACKETED_CONTENT_REGEX, "")
            .replace(NON_MATCH_CHAR_REGEX, " ")
            .replace(MULTI_SPACE_REGEX, " ")
            .trim()

    suspend fun getCanvasUrl(trackId: String, accessToken: String): Result<String> = runCatching {
        val trackUri = "spotify:track:$trackId"
        
        val uriBytes = trackUri.toByteArray(Charsets.UTF_8)
        val innerMessage = ByteArray(2 + uriBytes.size)
        innerMessage[0] = 0x0A
        innerMessage[1] = uriBytes.size.toByte()
        uriBytes.copyInto(innerMessage, 2)
        
        val payload = ByteArray(2 + innerMessage.size)
        payload[0] = 0x0A
        payload[1] = innerMessage.size.toByte()
        innerMessage.copyInto(payload, 2)

        val response = client.post("https://spclient.wg.spotify.com/canvaz-cache/v0/canvases") {
            header("Authorization", "Bearer $accessToken")
            header("Content-Type", "application/x-protobuf")
            header("Accept", "application/x-protobuf")
            setBody(payload)
        }

        if (response.status != HttpStatusCode.OK) {
            error("Canvas API error: ${response.status}")
        }

        val resBytes = response.readBytes()
        val text = String(resBytes, Charsets.UTF_8)
        
        val regex = Regex("https://[a-zA-Z0-9./_\\-?=&#]+")
        val urls = regex.findAll(text).map { it.value }.toList()
        
        val canvasUrl = urls.find { it.contains("canvaz") || it.contains("video") }
            ?: error("Canvas URL not found in response")
        canvasUrl
    }
}
