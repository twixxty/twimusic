@file:OptIn(UnstableApi::class)

package app.vitune.android.utils

import android.content.ContentUris
import android.net.Uri
import android.provider.MediaStore
import android.text.format.DateUtils
import android.util.LruCache
import androidx.annotation.OptIn
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import androidx.core.net.toUri
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.util.UnstableApi
import app.vitune.android.R
import app.vitune.android.models.Song
import app.vitune.android.preferences.AppearancePreferences
import app.vitune.android.service.LOCAL_KEY_PREFIX
import app.vitune.android.service.isLocal
import app.vitune.core.ui.utils.SongBundleAccessor
import app.vitune.providers.innertube.Innertube
import app.vitune.providers.innertube.models.bodies.ContinuationBody
import app.vitune.providers.innertube.requests.playlistPage
import app.vitune.providers.piped.models.Playlist
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.isActive
import kotlin.time.Duration

private val ARTIST_SEPARATOR_REGEX = Regex("""^(&|,|•|\||/|x|feat\.?|ft\.?|with|and)$""", RegexOption.IGNORE_CASE)

fun List<Innertube.Info<*>>?.toArtistTextOrNull(): String? {
    val items = this ?: return null
    val names = items.mapNotNull { it.name?.takeIf(String::isNotBlank) }
    if (names.isEmpty()) return null
    // Some InnerTube parsers preserve explicit separator runs (e.g. " & ", ", "), while
    // others (Quick Picks / responsive list items / oddElements) strip them to bare names.
    val hasSeparatorRuns = items.any {
        val text = it.name?.trim().orEmpty()
        it.endpoint == null && text.isNotEmpty() && ARTIST_SEPARATOR_REGEX.matches(text)
    }
    val text = if (hasSeparatorRuns) {
        items.joinToString("") { it.name.orEmpty() }
    } else {
        names.map { it.trim() }.filter { it.isNotEmpty() }.distinct().joinToString(", ")
    }
    return text.trim().takeIf { it.isNotEmpty() }
}

private fun List<Innertube.Info<app.vitune.providers.innertube.models.NavigationEndpoint.Endpoint.Browse>>?.toLinkedArtists(): List<Pair<String, String>> =
    this?.mapNotNull { author ->
        val name = author.name?.trim()?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
        val id = author.endpoint?.browseId?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
        name to id
    }.orEmpty()

val Innertube.SongItem.asMediaItem: MediaItem
    get() {
        val linkedArtists = authors.toLinkedArtists()
        return MediaItem.Builder()
            .setMediaId(key)
            .setUri(key)
            .setCustomCacheKey(key)
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(info?.name)
                    .setArtist(authors.toArtistTextOrNull())
                    .setAlbumTitle(album?.name)
                    .setArtworkUri(thumbnail?.url?.toUri())
                    .setExtras(
                        SongBundleAccessor.bundle {
                            albumId = album?.endpoint?.browseId
                            durationText = this@asMediaItem.durationText
                            artistNames = linkedArtists.map { it.first }.takeIf { it.isNotEmpty() }
                            artistIds = linkedArtists.map { it.second }.takeIf { it.isNotEmpty() }
                            explicit = this@asMediaItem.explicit
                        }
                    )
                    .build()
            )
            .build()
    }

val Innertube.VideoItem.asMediaItem: MediaItem
    get() {
        val linkedArtists = if (isOfficialMusicVideo) authors.toLinkedArtists() else emptyList()
        return MediaItem.Builder()
            .setMediaId(key)
            .setUri(key)
            .setCustomCacheKey(key)
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(info?.name)
                    .setArtist(authors.toArtistTextOrNull())
                    .setArtworkUri(thumbnail?.url?.toUri())
                    .setExtras(
                        SongBundleAccessor.bundle {
                            durationText = this@asMediaItem.durationText
                            artistNames = linkedArtists.map { it.first }.takeIf { it.isNotEmpty() }
                            artistIds = linkedArtists.map { it.second }.takeIf { it.isNotEmpty() }
                        }
                    )
                    .build()
            )
            .build()
    }

val Playlist.Video.asMediaItem: MediaItem?
    get() {
        val key = id ?: return null

        return MediaItem.Builder()
            .setMediaId(key)
            .setUri(key)
            .setCustomCacheKey(key)
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(title)
                    .setArtist(uploaderName)
                    .also {
                        runCatching { thumbnailUrl.toString().toUri() }.getOrNull()
                            ?.let { uri -> it.setArtworkUri(uri) }
                    }
                    .setExtras(
                        SongBundleAccessor.bundle {
                            durationText = duration.toComponents { minutes, seconds, _ ->
                                "$minutes:${seconds.toString().padStart(2, '0')}"
                            }
                            artistNames = listOf(uploaderName)
                            artistIds = uploaderId?.let { listOf(it) }
                        }
                    )
                    .build()
            )
            .build()
    }

val Song.asMediaItem: MediaItem
    get() = MediaItem.Builder()
        .setMediaMetadata(
            MediaMetadata.Builder()
                .setTitle(title)
                .setArtist(artistsText?.trim()?.takeIf { it.isNotEmpty() })
                .setArtworkUri(thumbnailUrl?.toUri())
                .setExtras(
                    SongBundleAccessor.bundle {
                        durationText = this@asMediaItem.durationText
                        explicit = this@asMediaItem.explicit
                    }
                )
                .build()
        )
        .setMediaId(id)
        .setUri(
            if (isLocal) ContentUris.withAppendedId(
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                id.substringAfter(LOCAL_KEY_PREFIX).toLong()
            ) else id.toUri()
        )
        .setCustomCacheKey(id)
        .build()

val Duration.formatted
    @Composable get() = toComponents { hours, minutes, _, _ ->
        when {
            hours == 0L -> stringResource(id = R.string.format_minutes, minutes)
            hours < 24L -> stringResource(id = R.string.format_hours, hours)
            else -> stringResource(id = R.string.format_days, hours / 24)
        }
    }

private val GoogleArtworkSizeSuffix = Regex("=(?:s(\\d+)|w(\\d+)(?:-[^-?#=]+)*-h\\d+)([^?#]*)")
private val YouTubeVideoArtworkPath =
    Regex("(/vi(?:_webp)?/[^/?#]+/)(mqdefault|hqdefault|sddefault|hq720|maxresdefault)(\\.(?:jpg|webp))(?=[?#]|$)")

private val thumbnailUrlCache = LruCache<String, String>(256)

fun String.thumbnail(
    size: Int,
    maxSize: Int = AppearancePreferences.maxThumbnailSize
): String {
    val actualSize = size.coerceIn(48, maxSize.coerceAtMost(1024))
    val cacheKey = "$actualSize|$this"
    synchronized(thumbnailUrlCache) {
        thumbnailUrlCache.get(cacheKey)?.let { return it }
    }

    val host = substringAfter("://", missingDelimiterValue = "")
        .substringBefore('/')
        .substringBefore(':')
        .lowercase()

    val isGoogleArtworkHost = host.endsWith(".googleusercontent.com") || host.endsWith(".ggpht.com")
    val isYouTubeArtworkHost = host == "i.ytimg.com" || host.endsWith(".ytimg.com")

    val result = when {
        isYouTubeArtworkHost -> {
            val sourcePath = substringBefore('#').substringBefore('?')
            val videoPath = YouTubeVideoArtworkPath.find(sourcePath)
            if (videoPath != null) {
                val fragment = substringAfter('#', missingDelimiterValue = "")
                val source = sourcePath + fragment.takeIf { it.isNotEmpty() }?.let { "#$it" }.orEmpty()
                if (videoPath.groupValues[2] == "mqdefault" && actualSize > 320) {
                    source.replaceRange(videoPath.range, "${videoPath.groupValues[1]}maxresdefault${videoPath.groupValues[3]}")
                } else {
                    source
                }
            } else {
                this
            }
        }

        isGoogleArtworkHost -> {
            val match = GoogleArtworkSizeSuffix.find(this)
            if (match != null) {
                val suffix = match.groupValues[3]
                val hasCropFlag = suffix.split('-').contains("s")
                val sizeStr = if (hasCropFlag) "w$actualSize-h$actualSize" else "s$actualSize"
                replaceRange(match.range, "=$sizeStr$suffix")
            } else {
                val suffixIndex = indexOfAny(charArrayOf('?', '#')).takeIf { it >= 0 } ?: length
                substring(0, suffixIndex) + "=s$actualSize" + substring(suffixIndex)
            }
        }

        else -> this
    }

    synchronized(thumbnailUrlCache) {
        thumbnailUrlCache.put(cacheKey, result)
    }
    return result
}

fun Uri.thumbnail(size: Int) = toString().thumbnail(size).toUri()

fun formatAsDuration(millis: Long) = DateUtils.formatElapsedTime(millis / 1000).removePrefix("0")

private val leadingZeroDurationRegex = Regex("^0([0-9]:[0-5][0-9](?::[0-5][0-9])?)$")

fun normalizeDurationText(duration: String): String {
    val trimmed = duration.trim()
    return leadingZeroDurationRegex.matchEntire(trimmed)?.groupValues?.get(1) ?: trimmed
}

@Suppress("LoopWithTooManyJumpStatements")
suspend fun Result<Innertube.PlaylistOrAlbumPage>.completed(
    maxDepth: Int = Int.MAX_VALUE,
    shouldDedup: Boolean = false
) = runCatching {
    val page = getOrThrow()
    val songs = page.songsPage?.items.orEmpty().toMutableList()

    if (songs.isEmpty()) return@runCatching page

    var continuation = page.songsPage?.continuation
    var depth = 0

    val context = currentCoroutineContext()

    while (continuation != null && depth++ < maxDepth && context.isActive) {
        val newSongs = Innertube
            .playlistPage(
                body = ContinuationBody(continuation = continuation)
            )
            ?.getOrNull()
            ?.takeUnless { it.items.isNullOrEmpty() } ?: break

        if (shouldDedup && newSongs.items?.any { it in songs } != false) break

        newSongs.items?.let { songs += it }
        continuation = newSongs.continuation
    }

    page.copy(
        songsPage = Innertube.ItemsPage(
            items = songs,
            continuation = null
        )
    )
}.also { it.exceptionOrNull()?.printStackTrace() }

fun <T> Flow<T>.onFirst(block: suspend (T) -> Unit): Flow<T> {
    var isFirst = true

    return onEach {
        if (!isFirst) return@onEach

        block(it)
        isFirst = false
    }
}

inline fun <reified T : Throwable> Throwable.findCause(): T? {
    if (this is T) return this

    var th = cause
    while (th != null) {
        if (th is T) return th
        th = th.cause
    }

    return null
}
