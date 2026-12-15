package app.vitune.android.service

import androidx.media3.common.MediaItem
import app.vitune.core.ui.utils.songBundle
import kotlin.math.nextDown

internal fun playbackCrossfadeProgress(
    startPositionMs: Long,
    endPositionMs: Long,
    currentPositionMs: Long,
    outgoingHasEnded: Boolean = false,
): Float {
    if (outgoingHasEnded || endPositionMs <= startPositionMs) return 1f
    return ((currentPositionMs - startPositionMs).toFloat() / (endPositionMs - startPositionMs)).coerceIn(0f, 1f)
}

internal fun playbackCrossfadeDurationMs(
    enabled: Boolean,
    preserveSameAlbumGapless: Boolean,
    sameAlbum: Boolean,
    configuredDurationMs: Long,
    outgoingDurationMs: Long,
    incomingDurationMs: Long,
): Long {
    if (!enabled || (preserveSameAlbumGapless && sameAlbum)) return 0L
    return minOf(
        configuredDurationMs.coerceIn(0L, 15_000L),
        outgoingDurationMs.coerceAtLeast(0L),
        incomingDurationMs.coerceAtLeast(0L)
    )
}

/**
 * Quintic smootherstep curve ported from Metrolist's `playbackCrossfadeGains`.
 */
internal fun playbackCrossfadeGains(progress: Float): Pair<Float, Float> {
    if (!progress.isFinite() || progress <= 0f) return 1f to 0f
    if (progress >= 1f) return 0f to 1f
    val t = progress.coerceIn(0f, 1f)
    val shaped = t * t * t * (t * (t * 6f - 15f) + 10f)
    return (1f - shaped).coerceAtLeast(0f) to shaped.coerceAtMost(1f.nextDown())
}

/**
 * Equal-power (constant-power) sin/cos crossfade curve so `outgoing^2 + incoming^2 == 1`
 * without a -3 dB volume dip in the middle of the loop seam.
 */
internal fun equalPowerCrossfadeGains(progress: Float): Pair<Float, Float> {
    if (!progress.isFinite() || progress <= 0f) return 1f to 0f
    if (progress >= 1f) return 0f to 1f
    val t = progress.coerceIn(0f, 1f)
    val angle = t * (kotlin.math.PI / 2.0)
    val outgoing = kotlin.math.cos(angle).toFloat().coerceIn(0f, 1f)
    val incoming = kotlin.math.sin(angle).toFloat().coerceIn(0f, 1f.nextDown())
    return outgoing to incoming
}

/**
 * Maximum allowed loop crossfade duration in ms: strictly less than half the loop length.
 */
internal fun maxLoopCrossfadeMs(loopLengthMs: Long): Long {
    if (loopLengthMs <= 200L) return 0L
    return (loopLengthMs / 2L - 1L).coerceAtLeast(0L)
}

internal fun clampLoopCrossfadeMs(requestedMs: Long, loopLengthMs: Long): Long {
    val maxAllowed = maxLoopCrossfadeMs(loopLengthMs)
    if (maxAllowed <= 0L) return 0L
    return requestedMs.coerceIn(0L, maxAllowed)
}

internal fun mediaItemsShareAlbum(
    first: MediaItem?,
    second: MediaItem?,
): Boolean {
    if (first == null || second == null) return false
    val firstAlbum = first.mediaMetadata.albumTitle?.toString()?.trim().orEmpty()
    val secondAlbum = second.mediaMetadata.albumTitle?.toString()?.trim().orEmpty()
    if (firstAlbum.isEmpty() || secondAlbum.isEmpty()) return false
    if (!firstAlbum.equals(secondAlbum, ignoreCase = true)) return false

    val firstArtist = (first.mediaMetadata.albumArtist ?: first.mediaMetadata.artist)
        ?.toString()?.trim().orEmpty()
    val secondArtist = (second.mediaMetadata.albumArtist ?: second.mediaMetadata.artist)
        ?.toString()?.trim().orEmpty()
    if (firstArtist.isNotEmpty() && secondArtist.isNotEmpty()) {
        return firstArtist.equals(secondArtist, ignoreCase = true)
    }

    val firstExtra = first.mediaMetadata.extras?.songBundle?.albumId
    val secondExtra = second.mediaMetadata.extras?.songBundle?.albumId
    if (!firstExtra.isNullOrBlank() && !secondExtra.isNullOrBlank()) {
        return firstExtra == secondExtra
    }
    return true
}
