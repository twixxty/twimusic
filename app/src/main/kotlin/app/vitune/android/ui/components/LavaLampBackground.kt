/*
 * Copyright (C) 2026 twixxty
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program. If not, see <https://www.gnu.org/licenses/>.
 */

package app.vitune.android.ui.components

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Matrix
import android.graphics.Shader
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.IntSize
import app.vitune.core.ui.LocalAppearance
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlin.math.max
import kotlin.math.roundToInt

private const val ARTWORK_CROSSFADE_MS = 600
private const val BG_COMPOSITE_LONG_SIDE = 192
private const val LAVA_FRAME_DELAY_MS = 42L // ~24 fps: 22-44s turns move <0.4 deg per tick

/**
 * Animated lava lamp background (ported from Accord's BlendView): saturated quarters of the album
 * artwork slowly rotating inside a rotating frame, over a soft wash of the artwork.
 *
 * Every layer is blurred **once**, off the main thread, when the artwork changes (see
 * [ArtworkBlur]). At runtime the 4 blurry layers are composited into a single tiny reusable
 * offscreen bitmap (~192px long side) and blitted **once** full-screen with hardware bilinear
 * filtering, cutting GPU overdraw from ~10x down to 1x opaque fill-rate on all Android versions.
 *
 * @param overlayAlpha read during the draw phase only, so animating it never recomposes anything.
 */
@Composable
fun LavaLampBackground(
    bitmap: Bitmap?,
    modifier: Modifier = Modifier,
    isActive: Boolean = true,
    overlayAlpha: () -> Float = { 0.40f },
    fallbackColor: Color = Color(0xff121216),
    isLyricsOpen: Boolean = false
) {
    val assets = rememberPrerendered(bitmap, ArtworkBlur.lavaCache, ArtworkBlur::renderLava)
    val optimizedBlur = app.vitune.android.preferences.PlayerPreferences.lyricsOptimizedAndroid12
    val disturbanceSoftness by animateFloatAsState(
        targetValue = if (isLyricsOpen) 1f else 0f,
        animationSpec = tween(durationMillis = 450),
        label = "backdropDisturbance",
    )

    val view = LocalView.current
    val elapsedSeconds = remember { mutableFloatStateOf(0f) }
    val shouldTick = assets != null && isActive
    LaunchedEffect(shouldTick, view) {
        if (!shouldTick) return@LaunchedEffect
        var lastNs = System.nanoTime()
        while (true) {
            if (!view.isShown) {
                delay(150L)
                lastNs = System.nanoTime()
                continue
            }
            if (SheetMotionState.isPlayerSheetMoving) {
                snapshotFlow { !SheetMotionState.isPlayerSheetMoving }.first { it }
                lastNs = System.nanoTime()
                continue
            }
            delay(LAVA_FRAME_DELAY_MS)
            val nowNs = System.nanoTime()
            if (view.isShown && !SheetMotionState.isPlayerSheetMoving) {
                val dt = ((nowNs - lastNs) / 1_000_000_000f).coerceIn(0f, 0.25f)
                elapsedSeconds.floatValue += dt
            }
            lastNs = nowNs
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(fallbackColor)
            .clipToBounds()
    ) {
        ArtworkTransition(target = assets, label = "lavaLampArtwork") { current ->
            LavaLampLayers(
                assets = current,
                elapsedSeconds = { elapsedSeconds.floatValue },
                softness = { disturbanceSoftness }
            )
        }

        if (!optimizedBlur) {
            SubtleTextureOverlay(alpha = { 0.045f + (1f - disturbanceSoftness) * 0.03f })
        }

        Scrim(
            overlayAlpha = overlayAlpha,
            gradientStart = 0.65f,
            gradientEndAlpha = 0.55f
        )
    }
}

private val grainShaderBitmap: Bitmap by lazy {
    val size = 64
    val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val pixels = IntArray(size * size)
    var seed = 0x5DEECE66DL
    for (i in pixels.indices) {
        seed = (seed * 0x5DEECE66DL + 0xBL) and ((1L shl 48) - 1)
        val v = ((seed ushr 40).toInt() and 0xFF)
        pixels[i] = (0xFF shl 24) or (v shl 16) or (v shl 8) or v
    }
    bmp.setPixels(pixels, 0, size, 0, 0, size, size)
    bmp
}

@Composable
private fun SubtleTextureOverlay(alpha: () -> Float) {
    val brush = remember {
        ShaderBrush(
            BitmapShader(
                grainShaderBitmap,
                Shader.TileMode.REPEAT,
                Shader.TileMode.REPEAT
            )
        )
    }
    Canvas(modifier = Modifier.fillMaxSize()) {
        drawRect(brush = brush, alpha = alpha().coerceIn(0f, 0.12f))
    }
}

internal class OffscreenBgCompositor(private val maxLongSide: Int = BG_COMPOSITE_LONG_SIDE) {
    private var buffer: Bitmap? = null
    private var image: ImageBitmap? = null
    private var canvas: android.graphics.Canvas? = null
    private var bufW = 0
    private var bufH = 0
    private val matrix = Matrix()
    private val paint = android.graphics.Paint(
        android.graphics.Paint.FILTER_BITMAP_FLAG or android.graphics.Paint.DITHER_FLAG
    )

    fun ensure(targetW: Int, targetH: Int): Triple<android.graphics.Canvas, ImageBitmap, Float>? {
        if (targetW <= 0 || targetH <= 0) return null
        val longSide = max(targetW, targetH)
        val bufScale = if (longSide > maxLongSide) maxLongSide.toFloat() / longSide else 1f
        val w = max(8, (targetW * bufScale).roundToInt())
        val h = max(8, (targetH * bufScale).roundToInt())
        if (buffer == null || w != bufW || h != bufH) {
            bufW = w
            bufH = h
            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            buffer = bmp
            canvas = android.graphics.Canvas(bmp)
            image = bmp.asImageBitmap()
        }
        val c = canvas ?: return null
        val img = image ?: return null
        return Triple(c, img, bufScale)
    }

    val width: Int get() = bufW
    val height: Int get() = bufH

    fun drawCropScaled(
        canvas: android.graphics.Canvas,
        bmp: Bitmap,
        scale: Float,
        alpha: Float,
    ) {
        if (bmp.isRecycled || bmp.width <= 0 || bmp.height <= 0) return
        val sw = bmp.width.toFloat()
        val sh = bmp.height.toFloat()
        val cropScale = max(bufW / sw, bufH / sh) * scale
        matrix.reset()
        matrix.postTranslate(-sw * 0.5f, -sh * 0.5f)
        matrix.postScale(cropScale, cropScale)
        matrix.postTranslate(bufW * 0.5f, bufH * 0.5f)
        paint.alpha = (alpha * 255f).toInt().coerceIn(0, 255)
        canvas.drawBitmap(bmp, matrix, paint)
    }

    fun drawSquareCentered(
        canvas: android.graphics.Canvas,
        bmp: Bitmap,
        cx: Float,
        cy: Float,
        side: Float,
        angleDeg: Float,
        alpha: Float,
    ) {
        if (bmp.isRecycled || bmp.width <= 0 || bmp.height <= 0) return
        matrix.reset()
        matrix.postTranslate(-bmp.width * 0.5f, -bmp.height * 0.5f)
        matrix.postScale(side / bmp.width, side / bmp.height)
        matrix.postRotate(angleDeg)
        matrix.postTranslate(cx, cy)
        paint.alpha = (alpha * 255f).toInt().coerceIn(0, 255)
        canvas.drawBitmap(bmp, matrix, paint)
    }
}

@Composable
private fun LavaLampLayers(
    assets: LavaLampAssets,
    elapsedSeconds: () -> Float,
    softness: () -> Float = { 0f }
) {
    val compositor = remember { OffscreenBgCompositor() }
    val lastKey = remember { FloatArray(5) { Float.NaN } }
    val baseBmp = remember(assets) { assets.base.asAndroidBitmap() }
    val washBmp = remember(assets) { assets.wash.asAndroidBitmap() }
    val topLeftBmp = remember(assets) { assets.topLeft.asAndroidBitmap() }
    val bottomRightBmp = remember(assets) { assets.bottomRight.asAndroidBitmap() }

    Canvas(modifier = Modifier.fillMaxSize()) {
        val tw = max(1, size.width.roundToInt())
        val th = max(1, size.height.roundToInt())
        val (c, img, bufScale) = compositor.ensure(tw, th) ?: return@Canvas
        val t = elapsedSeconds()
        val s = softness()
        val bw = compositor.width.toFloat()
        val bh = compositor.height.toFloat()

        if (lastKey[0] != t || lastKey[1] != s || lastKey[2] != bw || lastKey[3] != bh || lastKey[4] != density) {
            lastKey[0] = t
            lastKey[1] = s
            lastKey[2] = bw
            lastKey[3] = bh
            lastKey[4] = density

            val frameAngle = -((t * 360f / 44f) % 360f)
            val tlAngle = (t * 360f / 22f) % 360f
            val brAngle = (t * 360f / 34f) % 360f

            compositor.drawCropScaled(c, baseBmp, 1.35f + (1f - s) * 0.08f, 1f)
            compositor.drawCropScaled(c, washBmp, 1.3f * 1.2f, 0.55f)

            c.save()
            c.scale(1.3f, 1.3f, bw * 0.5f, bh * 0.5f)
            c.rotate(frameAngle, bw * 0.5f, bh * 0.5f)
            val baseQuarterPx = 320f * density * bufScale
            val quarterSizePx = baseQuarterPx * assets.quarterScale
            val quarterPadPx = (quarterSizePx - baseQuarterPx) * 0.5f
            val shift30Px = 30f * density * bufScale
            val drawSide = quarterSizePx * 2.2f
            compositor.drawSquareCentered(
                c,
                topLeftBmp,
                -shift30Px - quarterPadPx + quarterSizePx * 0.5f,
                -shift30Px - quarterPadPx + quarterSizePx * 0.5f,
                drawSide,
                tlAngle,
                1f
            )
            compositor.drawSquareCentered(
                c,
                bottomRightBmp,
                bw + shift30Px + quarterPadPx - quarterSizePx * 0.5f,
                bh + shift30Px + quarterPadPx - quarterSizePx * 0.5f,
                drawSide,
                brAngle,
                1f
            )
            c.restore()
        }

        drawImage(
            image = img,
            dstSize = IntSize(tw, th),
            filterQuality = FilterQuality.Low
        )
    }
}

/**
 * Blurred artwork background. The blur is rendered once per artwork (off the main thread) and just
 * drawn as an image - no live blur - so it is cheap, and works on every Android version.
 *
 * @param overlayAlpha read during the draw phase only, so animating it never recomposes anything.
 */
@Composable
fun BlurredArtworkBackground(
    bitmap: Bitmap?,
    modifier: Modifier = Modifier,
    overlayAlpha: () -> Float = { 0.35f },
    fallbackColor: Color = Color(0xff121216)
) {
    val blurred = rememberPrerendered(bitmap, ArtworkBlur.backgroundCache, ArtworkBlur::renderBackground)

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(fallbackColor)
            .clipToBounds()
    ) {
        ArtworkTransition(target = blurred, label = "blurredArtwork") { image ->
            Image(
                bitmap = image,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                filterQuality = FilterQuality.Low,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        scaleX = 1.30f
                        scaleY = 1.30f
                    }
            )
        }

        Scrim(
            overlayAlpha = overlayAlpha,
            gradientStart = 0.60f,
            gradientEndAlpha = 0.50f
        )
    }
}

/**
 * Fades new artwork in *over* the old one, which stays fully opaque until the new one has finished
 * fading in. (A plain cross-fade would fade both at once and dip to the fallback colour halfway.)
 */
@Composable
internal fun <T : Any> ArtworkTransition(
    target: T?,
    label: String,
    content: @Composable (T) -> Unit
) {
    var shown by remember { mutableStateOf(target) }
    var previous by remember { mutableStateOf<T?>(null) }
    val alpha = remember { Animatable(if (target != null) 1f else 0f) }

    LaunchedEffect(target) {
        if (target === shown) return@LaunchedEffect
        if (target == null) {
            previous = null
            alpha.animateTo(0f, tween(ARTWORK_CROSSFADE_MS))
            shown = null
        } else {
            previous = if (alpha.value >= 0.85f || previous == null) {
                if (alpha.value > 0.01f) shown else null
            } else {
                previous
            }
            alpha.snapTo(0f)
            shown = target
            alpha.animateTo(1f, tween(ARTWORK_CROSSFADE_MS))
            previous = null
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        previous?.let { prev ->
            key(prev) {
                Box(modifier = Modifier.fillMaxSize()) {
                    content(prev)
                }
            }
        }
        shown?.let { curr ->
            key(curr) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer { this.alpha = alpha.value }
                ) {
                    content(curr)
                }
            }
        }
    }
}

/** A flat tint plus a bottom gradient mathematically merged into a single full-screen draw pass. */
@Composable
internal fun Scrim(
    overlayAlpha: () -> Float,
    gradientStart: Float,
    gradientEndAlpha: Float
) {
    val (colorPalette) = LocalAppearance.current
    val isLightTheme = colorPalette.background0.luminance() >= 0.5f
    val cachedAlpha = remember { floatArrayOf(Float.NaN) }
    val cachedBrush = remember { arrayOfNulls<Brush>(1) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .drawBehind {
                val baseAlpha = if (isLightTheme) 0.45f else overlayAlpha().coerceIn(0f, 1f)
                val q = (baseAlpha * 200f).roundToInt() / 200f
                val brush = if (cachedBrush[0] != null && cachedAlpha[0] == q) {
                    cachedBrush[0]!!
                } else {
                    val baseColor = if (isLightTheme) Color.White else Color.Black
                    val endAlpha = (q + gradientEndAlpha * (1f - q)).coerceIn(0f, 1f)
                    Brush.verticalGradient(
                        0.0f to baseColor.copy(alpha = q),
                        gradientStart to baseColor.copy(alpha = q),
                        1.0f to baseColor.copy(alpha = endAlpha)
                    ).also {
                        cachedAlpha[0] = q
                        cachedBrush[0] = it
                    }
                }
                drawRect(brush)
            }
    )
}
