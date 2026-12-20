/*
 * Compatibility layer for small Metrolist (Kotlin Multiplatform) helpers the ported
 * lyrics renderers rely on. TwiMusic is Android-only, so these are the Android actuals.
 */

package app.vitune.android.ui.screens.player.metrolist.compat

import android.graphics.BitmapShader
import android.graphics.Shader.TileMode
import android.os.Build
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shader
import androidx.compose.ui.graphics.asAndroidBitmap
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlin.time.TimeSource

internal const val isDesktop: Boolean = false
internal const val pacesLyricsFrames: Boolean = false

private val alwaysVisible: StateFlow<Boolean> = MutableStateFlow(true)

internal val LocalVisualWorkActive = compositionLocalOf { alwaysVisible }

/** Metrolist's "compact player lyrics" mode (lyrics inside a small player). Never compact here. */
internal val LocalCompactPlayerLyrics = compositionLocalOf { false }

internal val playbackAnimationOrigin = TimeSource.Monotonic.markNow()

internal fun playbackAnimationDelayMillis(
    nowMillis: Long,
    intervalMillis: Long,
): Long = if (intervalMillis > 0L) intervalMillis - nowMillis.mod(intervalMillis) else 0L

@Composable
internal fun rememberReducedMotion(): Boolean = false

@Composable
internal fun WavyCircularProgressIndicator(
    progress: () -> Float,
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.primary,
    trackColor: Color = MaterialTheme.colorScheme.surfaceVariant,
    animate: Boolean = true,
) {
    // Metrolist uses Material 3 Expressive's wavy indicator (experimental API); a plain
    // circular indicator keeps the same progress semantics without the experimental dependency.
    CircularProgressIndicator(
        progress = progress,
        modifier = modifier,
        color = color,
        trackColor = trackColor,
    )
}

internal fun ImageBitmap.markPixelsImmutable() = Unit

// From API 31, ComposeShader rebuilds a default-mode child BitmapShader without the paint's filter flag, so the
// mask is point-sampled. API 33 can force linear sampling; API 31 and 32 cannot. Older versions filter through the paint.
internal fun ImageBitmap.filteredImageShader(): Shader? =
    when {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU -> {
            BitmapShader(asAndroidBitmap(), TileMode.CLAMP, TileMode.CLAMP).apply {
                filterMode = BitmapShader.FILTER_MODE_LINEAR
            }
        }

        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> null

        else -> BitmapShader(asAndroidBitmap(), TileMode.CLAMP, TileMode.CLAMP)
    }
