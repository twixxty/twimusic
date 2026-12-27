/**
 * vivimusic Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */
package app.vitune.android.canvas



import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.cache.HttpCache
import io.ktor.client.plugins.compression.ContentEncoding
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.parameter
import io.ktor.http.HttpStatusCode
import io.ktor.serialization.kotlinx.json.json
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

/**
 * A canvas provider that fetches Tidal video covers directly from api.tidal.com
 * using the public embed player token.
 */
object TidalMotionartworkProvider {
    private const val BASE_URL = "https://api.tidal.com/v1/"
    private const val TIDAL_TOKEN = "vNVdglQOjFJJGG2U"

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        explicitNulls = false
    }

    private val ARTIST_SPLIT_REGEX = Regex("(?:\\s*,\\s*|\\s*&\\s*|\\s+×\\s+|\\s+x\\s+|\\bfeat\\.?\\b|\\bft\\.?\\b|\\bfeaturing\\b|\\bwith\\b)", RegexOption.IGNORE_CASE)
    private const val TAG = "TidalMotionartwork"
    private const val NEGATIVE_CACHE_TTL_MS = 1000L * 60 * 60 // 1 hour
    private const val AUTH_FAILURE_BACKOFF_MS = 1000L * 60 * 60 * 6 // 6 hours

    @Volatile
    private var authBlockedUntilMs: Long = 0L

    private val client by lazy {
        app.vitune.android.utils.SharedHttp.ktorClient {
            install(ContentNegotiation) { json(json) }
            install(HttpTimeout) {
                connectTimeoutMillis = 15_000
                requestTimeoutMillis = 30_000
                socketTimeoutMillis = 30_000
            }
            install(ContentEncoding) {
                gzip()
                deflate()
            }
            install(HttpCache)
            expectSuccess = false
        }
    }

    private val cache = ConcurrentHashMap<String, CacheEntry>()

    private data class CacheEntry(
        val value: Motionartwork?,
        val expiresAtMs: Long
    )

    private const val CACHE_TTL_MS = 1000L * 60 * 60 * 24 // 24 hours

    private val countryCode by lazy {
        val country = Locale.getDefault().country
        if (country.length == 2) country.uppercase(Locale.ROOT) else "US"
    }

    suspend fun getBySongArtist(
        song: String,
        artist: String,
        album: String? = null
    ): Motionartwork? {
        val now = System.currentTimeMillis()
        if (now < authBlockedUntilMs) return null
        val key = cacheKey("search_song", song, artist, album ?: "")
        cache[key]?.takeIf { it.expiresAtMs > now }?.let { return it.value }

        val query = if (!album.isNullOrBlank()) "$album $artist $song" else "$artist $song"

        val result = searchOnTidal(
            query = query,
            types = "TRACKS",
            songValidation = song,
            artistValidation = artist
        )
        val ttl = if (result != null) CACHE_TTL_MS else NEGATIVE_CACHE_TTL_MS
        cache[key] = CacheEntry(result, System.currentTimeMillis() + ttl)
        return result
    }

    suspend fun getByAlbumArtist(
        album: String,
        artist: String
    ): Motionartwork? {
        val now = System.currentTimeMillis()
        if (now < authBlockedUntilMs) return null
        val key = cacheKey("search_album", album, artist)
        cache[key]?.takeIf { it.expiresAtMs > now }?.let { return it.value }

        val result = searchOnTidal(
            query = "$album $artist",
            types = "ALBUMS",
            songValidation = null,
            artistValidation = artist,
            albumValidation = album
        )
        val ttl = if (result != null) CACHE_TTL_MS else NEGATIVE_CACHE_TTL_MS
        cache[key] = CacheEntry(result, System.currentTimeMillis() + ttl)
        return result
    }

    private suspend fun searchOnTidal(
        query: String,
        types: String,
        songValidation: String? = null,
        artistValidation: String? = null,
        albumValidation: String? = null
    ): Motionartwork? {
        try {
            timber.log.Timber.tag(TAG).d("searching query='%s', types=%s", query, types)
            val response = client.get("${BASE_URL}search") {
                header("X-Tidal-Token", TIDAL_TOKEN)
                parameter("query", query)
                parameter("limit", "10")
                parameter("types", types)
                parameter("countryCode", countryCode)
            }
            if (response.status != HttpStatusCode.OK) {
                if (response.status == HttpStatusCode.Unauthorized || response.status == HttpStatusCode.Forbidden) {
                    authBlockedUntilMs = System.currentTimeMillis() + AUTH_FAILURE_BACKOFF_MS
                    timber.log.Timber.tag(TAG).w("API auth failed (%s); backing off for 6h", response.status)
                } else {
                    timber.log.Timber.tag(TAG).d("API returned status %s", response.status)
                }
                return null
            }

            val root = response.body<JsonObject>()
            val key = types.lowercase(Locale.ROOT) // "tracks" or "albums"
            val section = findSearchSection(root, key) ?: return null
            val items = section.jsonObject["items"]?.jsonArray ?: return null

            for (item in items) {
                val obj = item.jsonObject

                // Get result title
                val resultTitle = obj["title"]?.jsonPrimitive?.contentOrNull

                // Collect ALL artist names from the artists array
                val artistsArray = obj["artists"]?.jsonArray
                val allArtistNames = artistsArray?.mapNotNull {
                    it.jsonObject["name"]?.jsonPrimitive?.contentOrNull
                } ?: emptyList()
                // Build a combined artist string (e.g. "Drake, 21 Savage")
                val combinedArtistStr = if (allArtistNames.isNotEmpty()) {
                    allArtistNames.joinToString(", ")
                } else {
                    obj["artist"]?.jsonObject?.get("name")?.jsonPrimitive?.contentOrNull ?: ""
                }

                // Validate track title if searching tracks (strict exact match)
                if (songValidation != null && resultTitle != null) {
                    if (resultTitle.normalizeForComparison() != songValidation.normalizeForComparison()) {
                        continue
                    }
                }

                // Validate album title if searching albums (strict exact match)
                if (albumValidation != null && resultTitle != null) {
                    if (resultTitle.normalizeForComparison() != albumValidation.normalizeForComparison()) {
                        continue
                    }
                }

                // Validate artist - strict exact match using all artists from result
                if (artistValidation != null && combinedArtistStr.isNotBlank()) {
                    val requestedList = artistValidation.split(ARTIST_SPLIT_REGEX)
                        .map { it.normalizeForComparison() }
                        .filter { it.isNotBlank() }
                    // For Tidal, artists are already separate objects, so use allArtistNames directly
                    val returnedList = allArtistNames.map { it.normalizeForComparison() }
                    val artistMatches = requestedList.isNotEmpty() && returnedList.isNotEmpty() &&
                        requestedList.all { req -> returnedList.any { res -> res == req } }
                    if (!artistMatches) {
                        continue
                    }
                }

                // Retrieve videoCover
                val albumObj = if (types == "TRACKS") obj["album"]?.jsonObject else obj
                val videoCover = albumObj?.get("videoCover")?.jsonPrimitive?.contentOrNull
                val albumTitle = if (types == "TRACKS") albumObj?.get("title")?.jsonPrimitive?.contentOrNull else resultTitle

                if (!videoCover.isNullOrBlank()) {
                    val videoUrl = formatVideoUrl(videoCover)
                    if (videoUrl != null) {
                        return Motionartwork(
                            name = resultTitle ?: songValidation ?: albumValidation ?: "",
                            artist = combinedArtistStr.ifBlank { artistValidation ?: "" },
                            videoUrl = videoUrl,
                            animated = videoUrl,
                            albumName = albumTitle
                        )
                    }
                }
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            timber.log.Timber.tag(TAG).w(e, "Exception during Tidal search")
        }
        return null
    }

    private fun findSearchSection(source: JsonElement, key: String): JsonElement? {
        if (source is JsonObject) {
            if (source.containsKey("items") && source["items"] is JsonArray) return source
            if (source.containsKey(key)) {
                val found = findSearchSection(source[key]!!, key)
                if (found != null) return found
            }
            for (value in source.values) {
                val found = findSearchSection(value, key)
                if (found != null) return found
            }
        } else if (source is JsonArray) {
            for (element in source) {
                val found = findSearchSection(element, key)
                if (found != null) return found
            }
        }
        return null
    }

    internal fun formatVideoUrl(id: String): String? {
        val parts = id.split("-")
        if (parts.size != 5) return null
        return "https://resources.tidal.com/videos/${parts[0]}/${parts[1]}/${parts[2]}/${parts[3]}/${parts[4]}/1280x1280.mp4"
    }

    private fun cacheKey(prefix: String, vararg parts: String): String {
        return "$prefix|" + parts.joinToString("|") { it.trim().lowercase(Locale.ROOT) }
    }
}
