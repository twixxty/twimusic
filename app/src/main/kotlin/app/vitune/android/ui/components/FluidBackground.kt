/*
 * Copyright (C) 2026 twixxty
 *
 * Includes BetterLyrics FluidBackgroundEffect shader adapted from CarpeLines
 * (Copyright (C) jayfunc and BetterLyrics contributors).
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

import android.animation.ValueAnimator
import android.graphics.Bitmap
import android.graphics.RuntimeShader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableFloatState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.IntSize
import androidx.core.graphics.ColorUtils
import androidx.palette.graphics.Palette
import app.vitune.core.ui.ColorPalette
import app.vitune.core.ui.LocalAppearance
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin

private const val FLUID_SAMPLE_LONG_SIDE = 128
private const val FLUID_SAMPLE_LONG_SIDE_LOW_RAM = 96
private const val FLUID_STILL_TIME_SECONDS = 9f
private val DEG_TO_RAD = (PI / 180.0).toFloat()
private val TILTED_COS = cos(-5f * DEG_TO_RAD)
private val TILTED_SIN = sin(-5f * DEG_TO_RAD)

private val DARK_FLUID_LIGHTNESS = floatArrayOf(0.18f, 0.25f, 0.34f, 0.22f)
private val LIGHT_FLUID_LIGHTNESS = floatArrayOf(0.93f, 0.87f, 0.81f, 0.90f)
private const val DARK_FLUID_MAX_SATURATION = 0.55f
private const val LIGHT_FLUID_MAX_SATURATION = 0.42f
private const val FLUID_HUE_SPREAD_DEGREES = 10f

private const val FLUID_AGSL_SHADER = """
uniform float2 iResolution;
uniform float iTime;
uniform half4 color0;
uniform half4 color1;
uniform half4 color2;
uniform half4 color3;

float hashComponent(float2 p, float xScale, float yScale) {
    return fract(sin(p.x * xScale + p.y * yScale) * 43758.5453);
}

float gradientDot(float2 base, float2 offset, float2 f) {
    float2 h = base + offset;
    float gx = -1.0 + 2.0 * hashComponent(h, 2127.1, 81.17);
    float gy = -1.0 + 2.0 * hashComponent(h, 1269.5, 283.37);
    return dot(float2(gx, gy), f - offset);
}

float fNoise(float2 p) {
    float2 base = floor(p);
    float2 f = p - base;
    float2 u = f * f * (3.0 - 2.0 * f);
    float n00 = gradientDot(base, float2(0.0, 0.0), f);
    float n10 = gradientDot(base, float2(1.0, 0.0), f);
    float n01 = gradientDot(base, float2(0.0, 1.0), f);
    float n11 = gradientDot(base, float2(1.0, 1.0), f);
    float lower = mix(n00, n10, u.x);
    float upper = mix(n01, n11, u.x);
    return 0.5 + 0.5 * mix(lower, upper, u.y);
}

half4 main(float2 fragCoord) {
    float2 uv = fragCoord / max(iResolution, float2(1.0));
    float x = uv.x - 0.5;
    float y = uv.y - 0.5;

    float degree = fNoise(float2(iTime * 0.1, x * y));
    float rotation = ((degree - 0.5) * 720.0 + 180.0) * 0.0174532925;
    float rc = cos(rotation);
    float rs = sin(rotation);
    float rx = x * rc - y * rs;
    float ry = x * rs + y * rc;
    x = rx;
    y = ry;

    float frequency = 5.0;
    float amplitude = 25.0;
    float speed = iTime * 0.75;

    x += sin(y * frequency + speed) / amplitude;
    y += sin(x * frequency * 1.5 + speed) / (amplitude * 0.5);

    float tc = cos(-5.0 * 0.0174532925);
    float ts = sin(-5.0 * 0.0174532925);
    float tiltedX = x * tc - y * ts;

    float sideBlend = smoothstep(-0.3, 0.2, tiltedX);
    float layerBlend = smoothstep(0.5, -0.3, y);

    half3 layer1 = mix(color0.rgb, color1.rgb, half(sideBlend));
    half3 layer2 = mix(color2.rgb, color3.rgb, half(sideBlend));
    half3 rgb = mix(layer1, layer2, half(layerBlend));
    return half4(rgb, 1.0);
}
"""

/**
 * BetterLyrics Fluid background shader (ported from CarpeLines' `FluidBackgroundEffect`).
 *
 * Uses an AGSL [RuntimeShader] on Android 13+ (API 33+) and falls back to the 128px (96px on
 * low-RAM devices) CPU [FluidGradientSurface] pass on Android 12 and below.
 */
@Composable
fun FluidBackground(
    bitmap: Bitmap?,
    modifier: Modifier = Modifier,
    isPlaying: Boolean = true,
    isActive: Boolean = true,
    overlayAlpha: () -> Float = { 0.40f },
    fallbackColor: Color = Color(0xff121216),
) {
    val (colorPalette) = LocalAppearance.current
    val context = LocalContext.current
    val isDark = colorPalette.isDark
    val motionEnabled = remember(isPlaying, isActive) {
        isPlaying && isActive && ValueAnimator.areAnimatorsEnabled()
    }
    val sampleLongSide = remember(context) {
        val am = context.getSystemService(android.app.ActivityManager::class.java)
        val memInfo = android.app.ActivityManager.MemoryInfo()
        am?.getMemoryInfo(memInfo)
        val lowRam = am?.isLowRamDevice == true || (memInfo.totalMem in 1L..3_800_000_000L)
        if (lowRam) FLUID_SAMPLE_LONG_SIDE_LOW_RAM else FLUID_SAMPLE_LONG_SIDE
    }

    var extractedColors by remember { mutableStateOf<Pair<Color, Color?>?>(null) }
    LaunchedEffect(bitmap) {
        extractedColors = if (bitmap == null) {
            null
        } else {
            withContext(Dispatchers.Default) {
                extractSeedAndPartner(bitmap)
            }
        }
    }

    val targetAccents = remember(extractedColors, colorPalette) {
        buildFluidAccents(
            seed = extractedColors?.first,
            partner = extractedColors?.second,
            isDark = isDark,
            fallback = fallbackAccents(colorPalette),
        )
    }

    val accentSpec = tween<Color>(durationMillis = 700)
    val accent0 by animateColorAsState(targetAccents[0], accentSpec, label = "fluidAccent0")
    val accent1 by animateColorAsState(targetAccents[1], accentSpec, label = "fluidAccent1")
    val accent2 by animateColorAsState(targetAccents[2], accentSpec, label = "fluidAccent2")
    val accent3 by animateColorAsState(targetAccents[3], accentSpec, label = "fluidAccent3")
    val accents = remember(accent0, accent1, accent2, accent3) {
        listOf(accent0, accent1, accent2, accent3)
    }

    val clock = rememberFluidClock(motionEnabled, FLUID_STILL_TIME_SECONDS)
    val gpuLayer = remember {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            runCatching { FluidRuntimeShaderLayer() }.getOrNull()
        } else {
            null
        }
    }
    val cpuSurface = remember(sampleLongSide) {
        if (gpuLayer == null) FluidGradientSurface(sampleLongSide) else null
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(fallbackColor)
            .clipToBounds()
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .drawWithCache {
                    val edge = fallbackColor.copy(alpha = 0.72f)
                    val radialBrush = Brush.radialGradient(
                        colors = listOf(edge.copy(alpha = 0f), edge.copy(alpha = 0f), edge),
                        center = Offset(size.width / 2f, size.height * 0.42f),
                        radius = max(size.width, size.height) * 0.95f,
                    )
                    val bottomBrush = Brush.verticalGradient(
                        colors = listOf(Color.Transparent, fallbackColor.copy(alpha = 0.45f)),
                        startY = size.height * 0.62f,
                        endY = size.height,
                    )
                    val fullSize = Size(size.width, size.height)
                    onDrawBehind {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && gpuLayer != null) {
                            gpuLayer.draw(
                                scope = this,
                                accents = accents,
                                time = clock.floatValue,
                            )
                        } else {
                            cpuSurface?.draw(
                                scope = this,
                                accents = accents,
                                time = clock.floatValue,
                                targetWidth = max(1, size.width.roundToInt()),
                                targetHeight = max(1, size.height.roundToInt()),
                            )
                        }
                        drawRect(brush = radialBrush, size = fullSize)
                        drawRect(brush = bottomBrush, size = fullSize)
                    }
                }
        )

        Scrim(
            overlayAlpha = overlayAlpha,
            gradientStart = 0.55f,
            gradientEndAlpha = 0.55f,
        )
    }
}

@Composable
private fun rememberFluidClock(
    motionEnabled: Boolean,
    startSeconds: Float,
): MutableFloatState {
    val view = LocalView.current
    val clock = remember { mutableFloatStateOf(startSeconds) }
    LaunchedEffect(motionEnabled, view) {
        if (!motionEnabled) return@LaunchedEffect
        var previousFrame = withFrameNanos { it }
        var pendingSeconds = 0f
        while (true) {
            if (!view.isShown) {
                delay(150L)
                previousFrame = withFrameNanos { it }
                pendingSeconds = 0f
                continue
            }
            if (SheetMotionState.isPlayerSheetMoving) {
                snapshotFlow { !SheetMotionState.isPlayerSheetMoving }.first { it }
                previousFrame = withFrameNanos { it }
                pendingSeconds = 0f
                continue
            }
            val frame = withFrameNanos { it }
            pendingSeconds += (frame - previousFrame) / 1_000_000_000f
            previousFrame = frame
            if (pendingSeconds >= 1f / 30f) {
                clock.floatValue += pendingSeconds
                pendingSeconds = 0f
            }
        }
    }
    return clock
}

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
private class FluidRuntimeShaderLayer {
    private val shader = RuntimeShader(FLUID_AGSL_SHADER)
    private val brush = ShaderBrush(shader)

    fun draw(
        scope: DrawScope,
        accents: List<Color>,
        time: Float,
    ) {
        val width = scope.size.width.coerceAtLeast(1f)
        val height = scope.size.height.coerceAtLeast(1f)
        shader.setFloatUniform("iResolution", width, height)
        shader.setFloatUniform("iTime", time)
        shader.setFloatUniform("color0", accents[0].red, accents[0].green, accents[0].blue, accents[0].alpha)
        shader.setFloatUniform("color1", accents[1].red, accents[1].green, accents[1].blue, accents[1].alpha)
        shader.setFloatUniform("color2", accents[2].red, accents[2].green, accents[2].blue, accents[2].alpha)
        shader.setFloatUniform("color3", accents[3].red, accents[3].green, accents[3].blue, accents[3].alpha)
        scope.drawRect(brush = brush, size = scope.size)
    }
}

private fun extractSeedAndPartner(bitmap: Bitmap): Pair<Color, Color?>? {
    val palette = runCatching {
        Palette.from(bitmap)
            .maximumColorCount(16)
            .generate()
    }.getOrNull() ?: return null

    val seedSwatch = palette.vibrantSwatch
        ?: palette.darkVibrantSwatch
        ?: palette.dominantSwatch
        ?: palette.swatches.maxByOrNull { it.population }
        ?: return null

    val partnerSwatch = listOfNotNull(
        palette.lightVibrantSwatch,
        palette.mutedSwatch,
        palette.darkMutedSwatch,
        palette.lightMutedSwatch,
        palette.dominantSwatch,
    ).firstOrNull { it.rgb != seedSwatch.rgb }

    return Color(seedSwatch.rgb) to partnerSwatch?.let { Color(it.rgb) }
}

private fun fallbackAccents(colorPalette: ColorPalette): List<Color> = listOf(
    colorPalette.accent,
    colorPalette.background2,
    colorPalette.background1,
    colorPalette.background0,
)

private fun buildFluidAccents(
    seed: Color?,
    partner: Color?,
    isDark: Boolean,
    fallback: List<Color>,
): List<Color> {
    if (seed == null) return fallback
    val seedHsl = FloatArray(3)
    ColorUtils.colorToHSL(seed.toArgb(), seedHsl)
    val partnerHsl = FloatArray(3)
    if (partner != null) {
        ColorUtils.colorToHSL(partner.toArgb(), partnerHsl)
    } else {
        seedHsl.copyInto(partnerHsl)
    }

    val lightness = if (isDark) DARK_FLUID_LIGHTNESS else LIGHT_FLUID_LIGHTNESS
    val maxSat = if (isDark) DARK_FLUID_MAX_SATURATION else LIGHT_FLUID_MAX_SATURATION
    val seedSat = seedHsl[1].coerceAtMost(maxSat)
    val partnerSat = partnerHsl[1].coerceAtMost(maxSat)

    return listOf(
        hslColor(seedHsl[0], seedSat * 0.85f, lightness[0]),
        hslColor(partnerHsl[0], partnerSat, lightness[1]),
        hslColor(seedHsl[0] + FLUID_HUE_SPREAD_DEGREES, seedSat * 0.75f, lightness[2]),
        hslColor(partnerHsl[0] - FLUID_HUE_SPREAD_DEGREES, partnerSat * 0.9f, lightness[3]),
    )
}

private fun hslColor(hue: Float, saturation: Float, lightness: Float): Color {
    val wrappedHue = ((hue % 360f) + 360f) % 360f
    val hsl = floatArrayOf(
        wrappedHue,
        saturation.coerceIn(0f, 1f),
        lightness.coerceIn(0f, 1f),
    )
    return Color(ColorUtils.HSLToColor(hsl))
}

/** CPU fallback for Android 12 and below (identical arithmetic to the AGSL shader). */
private class FluidGradientSurface(
    private val maxLongSide: Int = FLUID_SAMPLE_LONG_SIDE,
) {
    private var bitmap: Bitmap? = null
    private var imageBitmap: ImageBitmap? = null
    private var pixels = IntArray(0)
    private var sampleWidth = 0
    private var sampleHeight = 0

    private val colors = FloatArray(12)
    private val rgb = FloatArray(3)

    fun draw(
        scope: DrawScope,
        accents: List<Color>,
        time: Float,
        targetWidth: Int,
        targetHeight: Int,
    ) {
        val longSide = max(targetWidth, targetHeight)
        val scale = if (longSide > maxLongSide) {
            maxLongSide.toFloat() / longSide
        } else {
            1f
        }
        val width = max(8, (targetWidth * scale).roundToInt())
        val height = max(8, (targetHeight * scale).roundToInt())
        ensureBuffers(width, height)

        for (index in 0 until 4) {
            val color = accents[index]
            colors[index * 3] = color.red
            colors[index * 3 + 1] = color.green
            colors[index * 3 + 2] = color.blue
        }

        var index = 0
        for (y in 0 until height) {
            val uvY = (y + 0.5f) / height
            for (x in 0 until width) {
                pixels[index++] = fluidPixel(
                    uvX = (x + 0.5f) / width,
                    uvY = uvY,
                    time = time,
                    colors = colors,
                    rgb = rgb,
                )
            }
        }

        val target = bitmap ?: return
        val cachedImage = imageBitmap ?: return
        target.setPixels(pixels, 0, width, 0, 0, width, height)
        scope.drawImage(
            image = cachedImage,
            dstSize = IntSize(targetWidth, targetHeight),
            filterQuality = FilterQuality.Low,
        )
    }

    private fun ensureBuffers(width: Int, height: Int) {
        if (bitmap != null && width == sampleWidth && height == sampleHeight) return
        sampleWidth = width
        sampleHeight = height
        pixels = IntArray(width * height)
        val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        bitmap = bmp
        imageBitmap = bmp.asImageBitmap()
    }
}

private fun fluidPixel(
    uvX: Float,
    uvY: Float,
    time: Float,
    colors: FloatArray,
    rgb: FloatArray,
): Int {
    var x = uvX - 0.5f
    var y = uvY - 0.5f

    val degree = fNoise(time * 0.1f, x * y)
    val rotation = ((degree - 0.5f) * 720f + 180f) * DEG_TO_RAD
    val rotationCos = cos(rotation)
    val rotationSin = sin(rotation)
    val rotatedX0 = x * rotationCos - y * rotationSin
    val rotatedY0 = x * rotationSin + y * rotationCos
    x = rotatedX0
    y = rotatedY0

    val frequency = 5f
    val amplitude = 25f
    val speed = time * 0.75f

    x += sin(y * frequency + speed) / amplitude
    y += sin(x * frequency * 1.5f + speed) / (amplitude * 0.5f)

    val tiltedX = x * TILTED_COS - y * TILTED_SIN

    val sideBlend = smoothStep(-0.3f, 0.2f, tiltedX)
    val layerBlend = smoothStep(0.5f, -0.3f, y)

    for (channel in 0 until 3) {
        val layer1 = lerp(colors[channel], colors[3 + channel], sideBlend)
        val layer2 = lerp(colors[6 + channel], colors[9 + channel], sideBlend)
        rgb[channel] = lerp(layer1, layer2, layerBlend)
    }

    return packColor(rgb[0], rgb[1], rgb[2])
}

private fun fNoise(px: Float, py: Float): Float {
    val baseX = floor(px)
    val baseY = floor(py)
    val fx = px - baseX
    val fy = py - baseY
    val ux = fx * fx * (3f - 2f * fx)
    val uy = fy * fy * (3f - 2f * fy)

    val n00 = gradientDot(baseX, baseY, 0f, 0f, fx, fy)
    val n10 = gradientDot(baseX, baseY, 1f, 0f, fx, fy)
    val n01 = gradientDot(baseX, baseY, 0f, 1f, fx, fy)
    val n11 = gradientDot(baseX, baseY, 1f, 1f, fx, fy)

    val lower = lerp(n00, n10, ux)
    val upper = lerp(n01, n11, ux)
    return 0.5f + 0.5f * lerp(lower, upper, uy)
}

private fun gradientDot(
    baseX: Float,
    baseY: Float,
    offsetX: Float,
    offsetY: Float,
    fx: Float,
    fy: Float,
): Float {
    val hashX = baseX + offsetX
    val hashY = baseY + offsetY
    val gradientX = -1f + 2f * hashComponent(hashX, hashY, 2127.1f, 81.17f)
    val gradientY = -1f + 2f * hashComponent(hashX, hashY, 1269.5f, 283.37f)
    return gradientX * (fx - offsetX) + gradientY * (fy - offsetY)
}

private fun hashComponent(x: Float, y: Float, xScale: Float, yScale: Float): Float =
    frac(sin(x * xScale + y * yScale) * 43758.5453f)

private fun packColor(r: Float, g: Float, b: Float): Int =
    (0xFF shl 24) or (toColorByte(r) shl 16) or (toColorByte(g) shl 8) or toColorByte(b)

private fun toColorByte(value: Float): Int = (value * 255f + 0.5f).toInt().coerceIn(0, 255)

private fun smoothStep(edge0: Float, edge1: Float, value: Float): Float {
    val t = saturate((value - edge0) / (edge1 - edge0))
    return t * t * (3f - 2f * t)
}

private fun lerp(from: Float, to: Float, amount: Float): Float = from + (to - from) * amount

private fun saturate(value: Float): Float = value.coerceIn(0f, 1f)

private fun frac(value: Float): Float = value - floor(value)
