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
import android.graphics.Canvas as AndroidCanvas
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build
import android.util.LruCache
import androidx.annotation.RequiresApi
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import app.vitune.core.ui.LocalAppearance
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin

private const val ARTWORK_CROSSFADE_MS = 600
private const val SWATCH_SIZE = 32
private const val SWATCH_PIXELS = SWATCH_SIZE * SWATCH_SIZE
private const val SWATCH_BLUR_PASSES = 2
private const val MIN_DIM = 0.4f
private const val TARGET_CONTRAST = 2.4f
private const val DEFAULT_VOLUME = 0f

/**
 * AGSL fragment shader for the animated mesh gradient backdrop.
 * - Off-centre UV rotation pivot (0.2, 0.2) so colors sweep across the frame.
 * - Raised-cosine `foldUv` to avoid mirror creases.
 * - Adaptive `u_dim` multiplier for control contrast.
 * - Radial vignette and interleaved gradient noise dithering to prevent 8-bit banding.
 */
private const val MESH_GRADIENT_AGSL = """
    uniform shader u_swatch;
    uniform float2 u_resolution;
    uniform float u_swatchSize;
    uniform float u_sinAngle;
    uniform float u_cosAngle;
    uniform float u_volume;
    uniform float u_dim;
    uniform float u_softness;

    float gradientNoise(float2 xy) {
        return fract(52.9829189 * fract(dot(xy, float2(0.06711056, 0.00583715))));
    }

    float2 foldUv(float2 uv) {
        float2 p = fract(uv * 0.5);
        float2 hard = 1.0 - abs(p * 2.0 - 1.0);
        float2 soft = 0.5 - 0.5 * cos(3.14159265 * uv);
        return mix(hard, soft, u_softness);
    }

    half4 main(float2 fragCoord) {
        float2 uv = fragCoord / max(u_resolution, float2(1.0));
        float aspect = u_resolution.x / max(u_resolution.y, 1.0);
        float2 centered = uv - float2(0.2);
        if (aspect > 1.0) {
            centered.y /= aspect;
        } else {
            centered.x *= aspect;
        }
        float2 rotated = float2(
            u_cosAngle * centered.x - u_sinAngle * centered.y,
            u_sinAngle * centered.x + u_cosAngle * centered.y
        );
        float2 finalUv = rotated * max(0.001, 1.0 - u_volume * 2.0) + float2(0.5);
        float2 folded = foldUv(finalUv);
        half4 color = u_swatch.eval(folded * u_swatchSize);
        color *= max(0.5, 1.0 - u_volume * 0.5);
        color.rgb *= u_dim;
        float dither = gradientNoise(fragCoord) / 255.0 - 0.5 / 255.0;
        color.rgb += half3(dither);
        float vignette = smoothstep(0.8, 0.3, distance(uv, float2(0.5)));
        color.rgb *= half(0.6 + vignette * 0.4);
        return half4(clamp(color.rgb, half3(0.0), half3(1.0)), half(1.0));
    }
"""

private class MeshSwatch(
    val bitmap: Bitmap,
    val dim: Float,
    val quadrantColors: List<Color>,
    val averageColor: Color,
)

private val meshSwatchCache = LruCache<Int, MeshSwatch>(12)

private fun swatchCacheKey(bitmap: Bitmap): Int =
    31 * bitmap.generationId + bitmap.width * 17 + bitmap.height

private fun toLinear(c: Float): Float =
    if (c <= 0.04045f) c / 12.92f else ((c + 0.055f) / 1.055f).pow(2.4f)

private fun blurAxis32(src: IntArray, dst: IntArray, horizontal: Boolean) {
    for (outer in 0 until SWATCH_SIZE) {
        for (inner in 0 until SWATCH_SIZE) {
            var rSum = 0
            var gSum = 0
            var bSum = 0
            var count = 0
            for (k in -2..2) {
                val sample = (inner + k).coerceIn(0, SWATCH_SIZE - 1)
                val idx = if (horizontal) outer * SWATCH_SIZE + sample else sample * SWATCH_SIZE + outer
                val px = src[idx]
                rSum += (px shr 16) and 0xFF
                gSum += (px shr 8) and 0xFF
                bSum += px and 0xFF
                count++
            }
            val outIdx = if (horizontal) outer * SWATCH_SIZE + inner else inner * SWATCH_SIZE + outer
            dst[outIdx] = (0xFF shl 24) or ((rSum / count) shl 16) or ((gSum / count) shl 8) or (bSum / count)
        }
    }
}

private fun extractMeshSwatch(source: Bitmap): MeshSwatch {
    val swatch = Bitmap.createBitmap(SWATCH_SIZE, SWATCH_SIZE, Bitmap.Config.ARGB_8888)
    val canvas = AndroidCanvas(swatch)
    canvas.drawBitmap(
        source,
        Rect(0, 0, source.width, source.height),
        Rect(0, 0, SWATCH_SIZE, SWATCH_SIZE),
        Paint(Paint.FILTER_BITMAP_FLAG)
    )

    val pixels = IntArray(SWATCH_PIXELS)
    swatch.getPixels(pixels, 0, SWATCH_SIZE, 0, 0, SWATCH_SIZE, SWATCH_SIZE)

    for (i in 0 until SWATCH_PIXELS) {
        val px = pixels[i]
        val r0 = 128f + (((px shr 16) and 0xFF) - 128f) * 0.4f
        val g0 = 128f + (((px shr 8) and 0xFF) - 128f) * 0.4f
        val b0 = 128f + ((px and 0xFF) - 128f) * 0.4f
        val lumOffset = (0.30f * r0 + 0.59f * g0 + 0.11f * b0) * -2.0f
        val r = ((128f + (((r0 * 3.0f) + lumOffset) - 128f) * 1.7f) * 0.75f).toInt().coerceIn(0, 255)
        val g = ((128f + (((g0 * 3.0f) + lumOffset) - 128f) * 1.7f) * 0.75f).toInt().coerceIn(0, 255)
        val b = ((128f + (((b0 * 3.0f) + lumOffset) - 128f) * 1.7f) * 0.75f).toInt().coerceIn(0, 255)
        pixels[i] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
    }

    val scratch = IntArray(SWATCH_PIXELS)
    repeat(SWATCH_BLUR_PASSES) {
        blurAxis32(pixels, scratch, horizontal = true)
        blurAxis32(scratch, pixels, horizontal = false)
    }
    swatch.setPixels(pixels, 0, SWATCH_SIZE, 0, 0, SWATCH_SIZE, SWATCH_SIZE)

    var rTotal = 0f
    var gTotal = 0f
    var bTotal = 0f
    for (i in 0 until SWATCH_PIXELS) {
        val px = pixels[i]
        rTotal += (px shr 16) and 0xFF
        gTotal += (px shr 8) and 0xFF
        bTotal += px and 0xFF
    }
    val avgR = rTotal / (SWATCH_PIXELS * 255f)
    val avgG = gTotal / (SWATCH_PIXELS * 255f)
    val avgB = bTotal / (SWATCH_PIXELS * 255f)

    var dim = 1.0f
    while (dim > MIN_DIM) {
        val bgLum = 0.2126f * toLinear(avgR * dim) +
            0.7152f * toLinear(avgG * dim) +
            0.0722f * toLinear(avgB * dim)
        val fgLum = 0.2126f * toLinear(avgR * dim * 0.65f + 0.35f) +
            0.7152f * toLinear(avgG * dim * 0.65f + 0.35f) +
            0.0722f * toLinear(avgB * dim * 0.65f + 0.35f)
        val contrast = (max(fgLum, bgLum) + 0.05f) / (min(fgLum, bgLum) + 0.05f)
        if (contrast >= TARGET_CONTRAST) break
        dim -= 0.02f
    }
    val finalDim = dim.coerceAtLeast(MIN_DIM)

    fun quadrantAvg(xRange: IntRange, yRange: IntRange): Color {
        var qr = 0L
        var qg = 0L
        var qb = 0L
        var n = 0
        for (y in yRange) {
            for (x in xRange) {
                val px = pixels[y * SWATCH_SIZE + x]
                qr += (px shr 16) and 0xFF
                qg += (px shr 8) and 0xFF
                qb += px and 0xFF
                n++
            }
        }
        return Color(
            red = ((qr / n) * finalDim).toInt().coerceIn(0, 255),
            green = ((qg / n) * finalDim).toInt().coerceIn(0, 255),
            blue = ((qb / n) * finalDim).toInt().coerceIn(0, 255),
        )
    }

    val half = SWATCH_SIZE / 2
    val quadrants = listOf(
        quadrantAvg(0 until half, 0 until half),
        quadrantAvg(half until SWATCH_SIZE, 0 until half),
        quadrantAvg(0 until half, half until SWATCH_SIZE),
        quadrantAvg(half until SWATCH_SIZE, half until SWATCH_SIZE),
    )
    val avgColor = Color(
        red = (avgR * finalDim * 255f).toInt().coerceIn(0, 255),
        green = (avgG * finalDim * 255f).toInt().coerceIn(0, 255),
        blue = (avgB * finalDim * 255f).toInt().coerceIn(0, 255),
    )
    return MeshSwatch(swatch, finalDim, quadrants, avgColor)
}

@Composable
private fun rememberMeshSwatch(bitmap: Bitmap?): MeshSwatch? {
    var swatch by remember { mutableStateOf<MeshSwatch?>(null) }
    LaunchedEffect(bitmap) {
        if (bitmap == null || bitmap.isRecycled) {
            swatch = null
            return@LaunchedEffect
        }
        val key = swatchCacheKey(bitmap)
        meshSwatchCache.get(key)?.let { cached ->
            swatch = cached
            return@LaunchedEffect
        }
        val extracted = withContext(Dispatchers.Default) {
            if (bitmap.isRecycled) null else extractMeshSwatch(bitmap)
        }
        if (extracted != null) {
            meshSwatchCache.put(key, extracted)
        }
        swatch = extracted
    }
    return swatch
}

private fun cosineEase(t: Float): Float {
    val clamped = t.coerceIn(0f, 1f)
    return (-(cos(clamped * PI) - 1.0) / 2.0).toFloat()
}

@Composable
private fun rememberIsResumed(): Boolean {
    val lifecycleOwner = LocalLifecycleOwner.current
    var resumed by remember(lifecycleOwner) {
        mutableStateOf(lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED))
    }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, _ ->
            resumed = lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    return resumed
}

/**
 * Animated lava lamp / mesh gradient background.
 *
 * - Extracts a 32x32 saturated, 4-pass blurred swatch off the main thread (`Dispatchers.Default`)
 *   and solves an adaptive dim multiplier for >= 2.4:1 contrast against white controls.
 * - Uses Android 13+ AGSL `RuntimeShader` (`ShaderBrush`) with off-centre rotation, raised-cosine
 *   UV folding, vignette, and gradient-noise dithering.
 * - Falls back to lightweight orbiting `Canvas` radial gradients on Android 12 and below.
 * - Reads frame time strictly inside the draw phase and pauses when the lifecycle leaves RESUMED.
 *
 * @param overlayAlpha read during the draw phase only, so animating it never recomposes anything.
 */
@Composable
fun LavaLampBackground(
    bitmap: Bitmap?,
    modifier: Modifier = Modifier,
    overlayAlpha: () -> Float = { 0.40f },
    fallbackColor: Color = Color(0xff121216),
    isLyricsOpen: Boolean = false,
) {
    val optimizedBlur = app.vitune.android.preferences.PlayerPreferences.lyricsOptimizedAndroid12
    val disturbanceSoftness by androidx.compose.animation.core.animateFloatAsState(
        targetValue = if (isLyricsOpen) 1f else 0f,
        animationSpec = tween(durationMillis = 450),
        label = "backdropDisturbance",
    )

    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
        val assets = rememberPrerendered(bitmap, ArtworkBlur.lavaCache, ArtworkBlur::renderLava)
        Box(
            modifier = modifier
                .fillMaxSize()
                .background(fallbackColor)
                .clipToBounds()
        ) {
            ArtworkTransition(target = assets, label = "lavaLampArtwork") { current ->
                LavaLampLayers(
                    assets = current,
                    optimized = optimizedBlur,
                    softness = { disturbanceSoftness },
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
        return
    }

    val currentSwatch = rememberMeshSwatch(bitmap)
    var previousSwatch by remember { mutableStateOf<MeshSwatch?>(null) }
    var transitionProgress by remember { mutableFloatStateOf(1f) }
    val elapsedMsState = remember { mutableFloatStateOf(0f) }
    val isResumed = rememberIsResumed()

    LaunchedEffect(currentSwatch) {
        val old = previousSwatch
        if (currentSwatch == null) {
            previousSwatch = null
            transitionProgress = 1f
            return@LaunchedEffect
        }
        if (old == null || old === currentSwatch) {
            previousSwatch = currentSwatch
            transitionProgress = 1f
            return@LaunchedEffect
        }
        val startNanos = withFrameNanos { it }
        transitionProgress = 0f
        while (true) {
            val now = withFrameNanos { it }
            val raw = ((now - startNanos) / 1_000_000f) / ARTWORK_CROSSFADE_MS.toFloat()
            if (raw >= 1f) {
                transitionProgress = 1f
                previousSwatch = currentSwatch
                break
            }
            transitionProgress = cosineEase(raw)
        }
    }

    LaunchedEffect(isResumed, currentSwatch != null) {
        if (!isResumed || currentSwatch == null) return@LaunchedEffect
        var lastNanos = withFrameNanos { it }
        while (true) {
            withFrameNanos { now ->
                val dtMs = ((now - lastNanos) / 1_000_000f).coerceIn(0f, 100f)
                lastNanos = now
                elapsedMsState.floatValue += dtMs
            }
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(fallbackColor)
            .clipToBounds()
    ) {
        val active = currentSwatch
        if (active != null) {
            AgslMeshLayer(
                current = active,
                previous = previousSwatch,
                crossfadeAlpha = { transitionProgress },
                elapsedMs = { elapsedMsState.floatValue },
                volume = DEFAULT_VOLUME,
                softness = { disturbanceSoftness },
            )
        }
        if (!optimizedBlur) {
            SubtleTextureOverlay(alpha = { 0.04f + (1f - disturbanceSoftness) * 0.025f })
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

@Composable
private fun LavaLampLayers(
    assets: LavaLampAssets,
    optimized: Boolean,
    softness: () -> Float,
) {
    val transition = rememberInfiniteTransition(label = "lavaLamp")
    val speedScale = if (optimized) 1.35f else 1.0f
    val frameRotation = transition.animateFloat(
        initialValue = 0f,
        targetValue = -360f,
        animationSpec = infiniteRepeatable(tween((36000 * speedScale).toInt(), easing = LinearEasing), RepeatMode.Restart),
        label = "lavaLampFrameRotation"
    )
    val topLeftRotation = transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween((20000 * speedScale).toInt(), easing = LinearEasing), RepeatMode.Restart),
        label = "lavaLampTopLeftRotation"
    )
    val bottomRightRotation = transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween((28000 * speedScale).toInt(), easing = LinearEasing), RepeatMode.Restart),
        label = "lavaLampBottomRightRotation"
    )

    val quarterBox = QUARTER_SIZE * assets.quarterScale
    val quarterPadding = (quarterBox - QUARTER_SIZE) / 2

    Box(modifier = Modifier.fillMaxSize()) {
        Image(
            bitmap = assets.base,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            filterQuality = FilterQuality.Low,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val s = 1.35f + (1f - softness()) * 0.08f
                    scaleX = s
                    scaleY = s
                }
        )

        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val soft = softness()
                    val disturbance = sin(soft * PI).toFloat() * 0.06f
                    val s = 1.3f + disturbance
                    scaleX = s
                    scaleY = s
                    rotationZ = (1f - soft) * 14f
                }
        ) {
            Image(
                bitmap = assets.wash,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                filterQuality = FilterQuality.Low,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        scaleX = 1.2f
                        scaleY = 1.2f
                        alpha = 0.55f
                    }
            )

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { rotationZ = frameRotation.value }
            ) {
                Image(
                    bitmap = assets.topLeft,
                    contentDescription = null,
                    contentScale = ContentScale.FillBounds,
                    filterQuality = FilterQuality.Low,
                    modifier = Modifier
                        .size(quarterBox)
                        .align(Alignment.TopStart)
                        .offset(x = (-30).dp - quarterPadding, y = (-30).dp - quarterPadding)
                        .graphicsLayer {
                            rotationZ = topLeftRotation.value
                            scaleX = 2.2f
                            scaleY = 2.2f
                        }
                )

                Image(
                    bitmap = assets.bottomRight,
                    contentDescription = null,
                    contentScale = ContentScale.FillBounds,
                    filterQuality = FilterQuality.Low,
                    modifier = Modifier
                        .size(quarterBox)
                        .align(Alignment.BottomEnd)
                        .offset(x = 30.dp + quarterPadding, y = 30.dp + quarterPadding)
                        .graphicsLayer {
                            rotationZ = bottomRightRotation.value
                            scaleX = 2.2f
                            scaleY = 2.2f
                        }
                )
            }
        }
    }
}

private val QUARTER_SIZE = 320.dp

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
@Composable
private fun AgslMeshLayer(
    current: MeshSwatch,
    previous: MeshSwatch?,
    crossfadeAlpha: () -> Float,
    elapsedMs: () -> Float,
    volume: Float,
    softness: () -> Float,
) {
    val shader = remember { RuntimeShader(MESH_GRADIENT_AGSL) }
    val brush = remember(shader) { ShaderBrush(shader) }
    val currentBitmapShader = remember(current) {
        BitmapShader(current.bitmap, Shader.TileMode.MIRROR, Shader.TileMode.MIRROR)
    }
    val previousBitmapShader = remember(previous) {
        previous?.let { BitmapShader(it.bitmap, Shader.TileMode.MIRROR, Shader.TileMode.MIRROR) }
    }

    Canvas(modifier = Modifier.fillMaxSize()) {
        val angle = ((elapsedMs() / 10000.0) + volume) * 2.0
        val sinA = sin(angle).toFloat()
        val cosA = cos(angle).toFloat()
        val alpha = crossfadeAlpha().coerceIn(0f, 1f)

        shader.setFloatUniform("u_resolution", size.width, size.height)
        shader.setFloatUniform("u_swatchSize", SWATCH_SIZE.toFloat())
        shader.setFloatUniform("u_sinAngle", sinA)
        shader.setFloatUniform("u_cosAngle", cosA)
        shader.setFloatUniform("u_volume", volume)
        shader.setFloatUniform("u_softness", softness().coerceIn(0f, 1f))

        if (previous != null && previous !== current && previousBitmapShader != null && alpha < 1f) {
            shader.setInputShader("u_swatch", previousBitmapShader)
            shader.setFloatUniform("u_dim", previous.dim)
            drawRect(brush = brush, alpha = 1f)

            shader.setInputShader("u_swatch", currentBitmapShader)
            shader.setFloatUniform("u_dim", current.dim)
            drawRect(brush = brush, alpha = alpha)
        } else {
            shader.setInputShader("u_swatch", currentBitmapShader)
            shader.setFloatUniform("u_dim", current.dim)
            drawRect(brush = brush, alpha = 1f)
        }
    }
}

@Composable
private fun RadialFallbackMeshLayer(
    current: MeshSwatch,
    previous: MeshSwatch?,
    crossfadeAlpha: () -> Float,
    elapsedMs: () -> Float,
) {
    Canvas(modifier = Modifier.fillMaxSize()) {
        val angle = (elapsedMs() / 10000.0) * 2.0
        val sinA = sin(angle).toFloat()
        val cosA = cos(angle).toFloat()
        val alpha = crossfadeAlpha().coerceIn(0f, 1f)
        val w = size.width
        val h = size.height
        val radius = max(w, h) * 0.78f

        fun drawSwatchBlobs(swatch: MeshSwatch, layerAlpha: Float) {
            drawRect(color = swatch.averageColor, alpha = layerAlpha)
            val offsets = arrayOf(
                Pair(-0.28f, -0.28f),
                Pair(0.28f, -0.26f),
                Pair(-0.26f, 0.28f),
                Pair(0.28f, 0.28f),
            )
            swatch.quadrantColors.forEachIndexed { idx, color ->
                val (ox, oy) = offsets[idx]
                val rx = ox * cosA - oy * sinA
                val ry = ox * sinA + oy * cosA
                val center = Offset((0.5f + rx) * w, (0.5f + ry) * h)
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(color.copy(alpha = layerAlpha), Color.Transparent),
                        center = center,
                        radius = radius,
                    ),
                    radius = radius,
                    center = center,
                )
            }
        }

        if (previous != null && previous !== current && alpha < 1f) {
            drawSwatchBlobs(previous, 1f)
            drawSwatchBlobs(current, alpha)
        } else {
            drawSwatchBlobs(current, 1f)
        }

        drawRect(
            brush = Brush.radialGradient(
                colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.40f)),
                center = Offset(w * 0.5f, h * 0.5f),
                radius = max(w, h) * 0.85f,
            )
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
    AnimatedContent(
        targetState = target,
        modifier = Modifier.fillMaxSize(),
        transitionSpec = {
            fadeIn(tween(ARTWORK_CROSSFADE_MS)) togetherWith
                fadeOut(tween(durationMillis = 1, delayMillis = ARTWORK_CROSSFADE_MS))
        },
        label = label
    ) { value ->
        if (value != null) content(value)
    }
}

/** A flat dark tint plus a bottom gradient, drawn in a single pass. */
@Composable
internal fun Scrim(
    overlayAlpha: () -> Float,
    gradientStart: Float,
    gradientEndAlpha: Float
) {
    val (colorPalette) = LocalAppearance.current
    val isLightTheme = colorPalette.background0.luminance() >= 0.5f

    val gradient = remember(gradientStart, gradientEndAlpha, isLightTheme) {
        if (isLightTheme) {
            Brush.verticalGradient(
                0.0f to Color.Transparent,
                gradientStart to Color.Transparent,
                1.0f to Color.White.copy(alpha = gradientEndAlpha)
            )
        } else {
            Brush.verticalGradient(
                0.0f to Color.Transparent,
                gradientStart to Color.Transparent,
                1.0f to Color.Black.copy(alpha = gradientEndAlpha)
            )
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .drawBehind {
                if (isLightTheme) {
                    drawRect(Color.White.copy(alpha = 0.45f))
                } else {
                    drawRect(Color.Black.copy(alpha = overlayAlpha().coerceIn(0f, 1f)))
                }
                drawRect(gradient)
            }
    )
}
