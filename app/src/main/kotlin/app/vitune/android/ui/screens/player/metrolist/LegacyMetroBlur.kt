package app.vitune.android.ui.screens.player.metrolist

import android.graphics.Bitmap
import android.graphics.Canvas
import android.util.LruCache
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.withSaveLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextPainter
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import app.vitune.android.utils.BitmapBlur
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.ceil

private class LegacyBlurEntry(
    val bitmap: ImageBitmap,
    val padPx: Int,
    val srcW: Int,
    val srcH: Int,
)

private object LegacyMetroBlurCache {
    private val cache = object : LruCache<String, ImageBitmap>(4 * 1024) {
        override fun sizeOf(key: String, value: ImageBitmap): Int =
            (value.width * value.height * 4 / 1024).coerceAtLeast(1)
    }

    fun get(key: String): ImageBitmap? = cache.get(key)
    fun put(key: String, bitmap: ImageBitmap) {
        cache.put(key, bitmap)
    }
}

private const val LEGACY_WORKING_SIGMA_PX = 2.5f
private const val LEGACY_MAX_DOWNSCALE = 5
private const val LEGACY_BLUR_FADE_MS = 320

/**
 * Software Gaussian-blurred text for MetroLyrics on Android 11 and below (where RenderEffect is
 * unavailable) and when Optimised blur is enabled. Renders the exact Compose [TextLayoutResult]
 * into a downscaled software bitmap, blurs it once off the main thread with [BitmapBlur.blurArgb],
 * and crossfades between cached blur levels purely on the GPU (zero CPU re-blur during fades).
 */
@Composable
internal fun LegacyBlurredText(
    text: String,
    style: TextStyle,
    baseColor: Color,
    color: () -> Color,
    alignment: TextAlign,
    blurPx: Float,
    textMeasurer: TextMeasurer,
    fadeFromSharp: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    val opaqueRgb = remember(baseColor) { baseColor.copy(alpha = 1f) }
    val quantizedSigma = ((blurPx / 2f).toInt().coerceAtLeast(1) * 2).toFloat()
    val fallbackPaint = remember { Paint() }
    val currentFadeFromSharp by rememberUpdatedState(fadeFromSharp)

    BoxWithConstraints(modifier = modifier) {
        val maxWidthPx = constraints.maxWidth.coerceAtLeast(1)
        val drawStyle = remember(style, alignment, opaqueRgb) {
            style.copy(textAlign = alignment, color = opaqueRgb)
        }
        val layoutResult = remember(text, drawStyle, maxWidthPx, alignment, textMeasurer) {
            textMeasurer.measure(
                text = text,
                style = drawStyle,
                constraints = if (alignment == TextAlign.Start) {
                    Constraints(maxWidth = maxWidthPx)
                } else {
                    Constraints(minWidth = maxWidthPx, maxWidth = maxWidthPx)
                }
            )
        }
        val textW = layoutResult.size.width.coerceAtLeast(1)
        val textH = layoutResult.size.height.coerceAtLeast(1)
        val padPx = ceil(quantizedSigma * 2.2f).toInt().coerceIn(2, 24)
        val srcW = textW + padPx * 2
        val srcH = textH + padPx * 2

        val cacheKey = remember(
            text,
            drawStyle.fontSize,
            drawStyle.fontWeight,
            drawStyle.fontFamily,
            drawStyle.letterSpacing,
            alignment,
            opaqueRgb.toArgb(),
            maxWidthPx,
            quantizedSigma
        ) {
            "${text.hashCode()}|${drawStyle.fontSize.value}|${drawStyle.fontWeight?.weight}|" +
                "${drawStyle.fontFamily.hashCode()}|${drawStyle.letterSpacing.value}|" +
                "${alignment.hashCode()}|${opaqueRgb.toArgb()}|$maxWidthPx|$quantizedSigma"
        }

        // Unread in composition so blur arrivals and GPU crossfades never recompose the row.
        val currentEntry = remember(text, maxWidthPx, alignment) {
            mutableStateOf(
                if (fadeFromSharp) null
                else LegacyMetroBlurCache.get(cacheKey)?.let {
                    LegacyBlurEntry(it, padPx, srcW, srcH)
                }
            )
        }
        val prevEntry = remember(text, maxWidthPx, alignment) { mutableStateOf<LegacyBlurEntry?>(null) }
        val sharpDrawn = remember(text, maxWidthPx, alignment) { BooleanArray(1) }
        val fadeAnim = remember(text, maxWidthPx, alignment) { Animatable(1f) }

        LaunchedEffect(cacheKey, layoutResult) {
            val cached = LegacyMetroBlurCache.get(cacheKey)
            val result = if (cached != null) {
                cached
            } else {
                val downscale = (quantizedSigma / LEGACY_WORKING_SIGMA_PX).toInt().coerceIn(1, LEGACY_MAX_DOWNSCALE)
                val bw = ceil(srcW / downscale.toFloat()).toInt().coerceAtLeast(2)
                val bh = ceil(srcH / downscale.toFloat()).toInt().coerceAtLeast(2)
                try {
                    // Keep TextPainter.paint on the main thread and run only pure-CPU blurArgb off-thread.
                    val small = Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888)
                    val androidCanvas = Canvas(small)
                    val scaleX = bw.toFloat() / srcW
                    val scaleY = bh.toFloat() / srcH
                    androidCanvas.scale(scaleX, scaleY)
                    androidCanvas.translate(padPx.toFloat(), padPx.toFloat())
                    val composeCanvas = androidx.compose.ui.graphics.Canvas(androidCanvas)
                    TextPainter.paint(composeCanvas, layoutResult)
                    val pixels = IntArray(bw * bh)
                    small.getPixels(pixels, 0, bw, 0, 0, bw, bh)
                    val sigmaScaled = quantizedSigma * scaleX
                    withContext(Dispatchers.Default) {
                        BitmapBlur.blurArgb(pixels, bw, bh, sigmaScaled)
                        small.setPixels(pixels, 0, bw, 0, 0, bw, bh)
                        small.asImageBitmap()
                    }.also { LegacyMetroBlurCache.put(cacheKey, it) }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Throwable) {
                    null
                }
            }
            if (result != null && currentEntry.value?.bitmap !== result) {
                val previous = currentEntry.value
                prevEntry.value = previous
                currentEntry.value = LegacyBlurEntry(result, padPx, srcW, srcH)
                if (previous != null || currentFadeFromSharp || sharpDrawn[0]) {
                    fadeAnim.snapTo(0f)
                    fadeAnim.animateTo(1f, tween(LEGACY_BLUR_FADE_MS, easing = FastOutSlowInEasing))
                }
            }
        }

        val widthDp = with(density) { (if (alignment == TextAlign.Start) textW else maxWidthPx).toDp() }
        val heightDp = with(density) { textH.toDp() }
        Spacer(
            modifier = Modifier
                .width(widthDp)
                .height(heightDp)
                .drawBehind {
                    val lineAlpha = color().alpha.coerceIn(0f, 1f)
                    val t = fadeAnim.value.coerceIn(0f, 1f)
                    val active = currentEntry.value
                    val previous = prevEntry.value
                    val xOffset = when (alignment) {
                        TextAlign.Center -> ((size.width - textW) / 2f).toInt()
                        TextAlign.End -> (size.width - textW).toInt()
                        else -> 0
                    }
                    if (active != null) {
                        if (t < 0.999f) {
                            // Constant-coverage SrcOver alpha pair: top + bot * (1 - top) == lineAlpha.
                            val topA = lineAlpha * t
                            val botA = ((lineAlpha - topA) / (1f - topA).coerceAtLeast(0.01f)).coerceIn(0f, 1f)
                            if (previous != null && previous.bitmap !== active.bitmap) {
                                drawImage(
                                    image = previous.bitmap,
                                    dstOffset = IntOffset(xOffset - previous.padPx, -previous.padPx),
                                    dstSize = IntSize(previous.srcW, previous.srcH),
                                    alpha = botA
                                )
                                drawImage(
                                    image = active.bitmap,
                                    dstOffset = IntOffset(xOffset - active.padPx, -active.padPx),
                                    dstSize = IntSize(active.srcW, active.srcH),
                                    alpha = topA
                                )
                            } else if (currentFadeFromSharp || sharpDrawn[0]) {
                                fallbackPaint.alpha = botA
                                drawContext.canvas.withSaveLayer(
                                    Rect(0f, 0f, size.width, size.height),
                                    fallbackPaint
                                ) {
                                    TextPainter.paint(drawContext.canvas, layoutResult)
                                }
                                drawImage(
                                    image = active.bitmap,
                                    dstOffset = IntOffset(xOffset - active.padPx, -active.padPx),
                                    dstSize = IntSize(active.srcW, active.srcH),
                                    alpha = topA
                                )
                            } else {
                                drawImage(
                                    image = active.bitmap,
                                    dstOffset = IntOffset(xOffset - active.padPx, -active.padPx),
                                    dstSize = IntSize(active.srcW, active.srcH),
                                    alpha = lineAlpha
                                )
                            }
                        } else {
                            drawImage(
                                image = active.bitmap,
                                dstOffset = IntOffset(xOffset - active.padPx, -active.padPx),
                                dstSize = IntSize(active.srcW, active.srcH),
                                alpha = lineAlpha
                            )
                        }
                    } else if (previous != null) {
                        drawImage(
                            image = previous.bitmap,
                            dstOffset = IntOffset(xOffset - previous.padPx, -previous.padPx),
                            dstSize = IntSize(previous.srcW, previous.srcH),
                            alpha = lineAlpha
                        )
                    } else {
                        sharpDrawn[0] = true
                        // Draw uncached fallback at the live line alpha instead of opaque 100% white.
                        fallbackPaint.alpha = lineAlpha
                        drawContext.canvas.withSaveLayer(
                            Rect(0f, 0f, size.width, size.height),
                            fallbackPaint
                        ) {
                            TextPainter.paint(drawContext.canvas, layoutResult)
                        }
                    }
                }
        )
    }
}
