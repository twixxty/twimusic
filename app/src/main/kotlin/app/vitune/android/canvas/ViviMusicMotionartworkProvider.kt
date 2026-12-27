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
import io.ktor.http.HttpStatusCode
import io.ktor.serialization.kotlinx.json.json
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
data class ViviMusicMotionartworkManifest(
    val items: List<ViviMusicMotionartworkItem> = emptyList()
)

@Serializable
data class ViviMusicMotionartworkItem(
    val song: String,
    val artist: String,
    val url: String,
    val album: String = "",
)

object ViviMusicMotionartworkProvider {
    private const val BASE_URL = "https://vivimusicanvas.mkmdevilmi.workers.dev/canvas.json" //new link

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        explicitNulls = false
    }

    private val client by lazy {
        app.vitune.android.utils.SharedHttp.ktorClient {
            install(ContentNegotiation) { json(json) }
            install(HttpTimeout) {
                connectTimeoutMillis = 12_000
                requestTimeoutMillis = 18_000
                socketTimeoutMillis = 18_000
            }
            install(ContentEncoding) {
                gzip()
                deflate()
            }
            install(HttpCache)
            expectSuccess = false
        }
    }

    private data class CacheEntry(
        val value: ViviMusicMotionartworkManifest?,
        val expiresAtMs: Long,
    )

    @Volatile
    private var manifestCache: CacheEntry? = null
    // Cache TTL 1 minute (re-fetches json index every minute max for instant updates)
    private val ttlMs = 60_000L

    private suspend fun fetchManifest(): ViviMusicMotionartworkManifest? {
        val currentCache = manifestCache
        if (currentCache != null && currentCache.expiresAtMs > System.currentTimeMillis()) {
            return currentCache.value
        }

        return try {
            val response = client.get(BASE_URL)
            if (response.status != HttpStatusCode.OK) {
                return currentCache?.value
            }
            val manifest: ViviMusicMotionartworkManifest = response.body()
            manifestCache = CacheEntry(
                value = manifest,
                expiresAtMs = System.currentTimeMillis() + ttlMs
            )
            manifest
        } catch (e: Exception) {
            currentCache?.value
        }
    }

    suspend fun getBySongArtist(
        song: String,
        artist: String,
        album: String,
    ): Motionartwork? {
        if (song.isBlank() || artist.isBlank()) return null

        val manifest = fetchManifest() ?: return null

        val normSong = song.normalizeForComparison()
        val normArtist = artist.normalizeForComparison()
        val normAlbum = album.normalizeForComparison()
        if (normSong.isBlank() || normArtist.isBlank()) return null

        val requestedArtists = splitAndNormalizeArtists(artist)

        val target = manifest.items.mapNotNull { item ->
            val itemSong = item.song.normalizeForComparison()
            val itemArtist = item.artist.normalizeForComparison()
            val itemAlbum = item.album.normalizeForComparison()
            if (itemSong.isBlank() || itemArtist.isBlank()) return@mapNotNull null

            val itemArtists = splitAndNormalizeArtists(item.artist)
            val exactArtist = requestedArtists.isNotEmpty() &&
                itemArtists.isNotEmpty() &&
                requestedArtists.any { req -> itemArtists.any { res -> res == req } }
            val substringArtist = normArtist.contains(itemArtist) || itemArtist.contains(normArtist)
            if (!exactArtist && !substringArtist) return@mapNotNull null

            val exactAlbum = normAlbum.isNotBlank() && itemAlbum.isNotBlank() && normAlbum == itemAlbum
            val partialAlbum = !exactAlbum && normAlbum.isNotBlank() && itemAlbum.isNotBlank() &&
                (normAlbum.contains(itemAlbum) || itemAlbum.contains(normAlbum))

            val songScore = when {
                normSong == itemSong -> 100
                containsWholeTitle(normSong, itemSong) || containsWholeTitle(itemSong, normSong) -> 45
                exactAlbum && (normSong.contains(itemSong) || itemSong.contains(normSong)) -> 35
                else -> return@mapNotNull null
            }

            val albumScore = when {
                exactAlbum -> 50
                partialAlbum -> 25
                else -> 0
            }
            val artistScore = if (exactArtist) 15 else 0

            (songScore + albumScore + artistScore) to item
        }.maxByOrNull { it.first }?.second

        return if (target != null) {
            Motionartwork(
                name = target.song,
                artist = target.artist,
                albumName = target.album.takeIf { it.isNotBlank() },
                videoUrl = target.url,
                animated = target.url
            )
        } else {
            null
        }
    }

    private fun containsWholeTitle(haystack: String, needle: String): Boolean {
        if (needle.isBlank() || haystack.length <= needle.length) return false
        return Regex("""(?<!\p{Alnum})${Regex.escape(needle)}(?!\p{Alnum})""").containsMatchIn(haystack)
    }
}
