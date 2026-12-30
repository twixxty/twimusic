package app.vitune.android.ui.screens.player.metrolist

import android.graphics.Bitmap
import android.graphics.Canvas
import android.util.LruCache
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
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

private object LegacyMetroBlurCache {
    private val cache = LruCache<String, ImageBitmap>(48)

    fun get(key: String): ImageBitmap? = cache.get(key)
    fun put(key: String, bitmap: ImageBitmap) {
        cache.put(key, bitmap)
    }
}

private const val LEGACY_WORKING_SIGMA_PX = 2.5f
private const val LEGACY_MAX_DOWNSCALE = 5

/**
 * Software Gaussian-blurred text for MetroLyrics on Android 11 and below (where RenderEffect is
 * unavailable). Renders the exact Compose [TextLayoutResult] into a downscaled software bitmap,
 * blurs it once off the main thread with [BitmapBlur.blurArgb], and draws it as a cached GPU-textured quad.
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
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    val opaqueRgb = remember(baseColor) { baseColor.copy(alpha = 1f) }
    val quantizedSigma = ((blurPx / 2f).toInt().coerceAtLeast(1) * 2).toFloat()

    BoxWithConstraints(modifier = modifier) {
        val maxWidthPx = constraints.maxWidth.coerceAtLeast(1)
        val drawStyle = remember(style, alignment, opaqueRgb) {
            style.copy(textAlign = alignment, color = opaqueRgb)
        }
        val layoutResult = remember(text, drawStyle, maxWidthPx, textMeasurer) {
            textMeasurer.measure(
                text = text,
                style = drawStyle,
                constraints = Constraints(maxWidth = maxWidthPx)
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

        val blurredBitmap by produceState<ImageBitmap?>(
            initialValue = LegacyMetroBlurCache.get(cacheKey),
            key1 = cacheKey,
            key2 = layoutResult
        ) {
            val cached = LegacyMetroBlurCache.get(cacheKey)
            if (cached != null) {
                value = cached
                return@produceState
            }
            val downscale = (quantizedSigma / LEGACY_WORKING_SIGMA_PX).toInt().coerceIn(1, LEGACY_MAX_DOWNSCALE)
            val bw = ceil(srcW / downscale.toFloat()).toInt().coerceAtLeast(2)
            val bh = ceil(srcH / downscale.toFloat()).toInt().coerceAtLeast(2)
            val result = try {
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
            value = result
        }

        val widthDp = with(density) { (if (alignment == TextAlign.Start) textW else maxWidthPx).toDp() }
        val heightDp = with(density) { textH.toDp() }
        Spacer(
            modifier = Modifier
                .width(widthDp)
                .height(heightDp)
                .drawBehind {
                    val alpha = color().alpha.coerceIn(0f, 1f)
                    val bmp = blurredBitmap
                    if (bmp != null) {
                        val xOffset = when (alignment) {
                            TextAlign.Center -> ((size.width - textW) / 2f).toInt()
                            TextAlign.End -> (size.width - textW).toInt()
                            else -> 0
                        }
                        drawImage(
                            image = bmp,
                            dstOffset = IntOffset(xOffset - padPx, -padPx),
                            dstSize = IntSize(srcW, srcH),
                            alpha = alpha
                        )
                    } else {
                        TextPainter.paint(drawContext.canvas, layoutResult)
                    }
                }
        )
    }
}
