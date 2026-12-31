package app.vitune.android.ui.components

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Shader
import android.util.LruCache
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import app.vitune.android.preferences.AppearancePreferences
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

private const val GRAIN_TILE_SIZE = 192

private object GrainBitmapCache {
    private val cache = LruCache<Int, Bitmap>(6)

    fun key(densityBucket: Int, monochrome: Boolean, usesNeutralBase: Boolean): Int {
        var result = densityBucket
        result = 31 * result + if (monochrome) 1 else 0
        result = 31 * result + if (usesNeutralBase) 2 else 0
        return result
    }

    fun get(key: Int): Bitmap? = cache.get(key)
    fun put(key: Int, bitmap: Bitmap) {
        cache.put(key, bitmap)
    }
}

private fun nextRand(state: Int): Int {
    var x = state
    x = x xor (x shl 13)
    x = x xor (x ushr 17)
    x = x xor (x shl 5)
    return x
}

private fun generateGrainBitmap(
    density: Float,
    monochrome: Boolean,
    usesNeutralBase: Boolean
): Bitmap {
    val pixels = IntArray(GRAIN_TILE_SIZE * GRAIN_TILE_SIZE)
    val clampedDensity = density.coerceIn(0.1f, 1f)
    val threshold = (clampedDensity * 255f).roundToInt().coerceIn(1, 255)
    var rng = 0x6D2B79F5.toInt() xor (threshold shl 8) xor (if (monochrome) 1 else 0)

    for (i in pixels.indices) {
        rng = nextRand(rng)
        val chance = (rng ushr 16) and 0xFF
        if (usesNeutralBase) {
            // Overlay/SoftLight pivot around mid-grey (128): only push pixels above density threshold.
            if (chance > threshold) {
                pixels[i] = 0xFF808080.toInt()
                continue
            }
            if (monochrome) {
                rng = nextRand(rng)
                val shade = rng and 0xFF
                pixels[i] = (0xFF shl 24) or (shade shl 16) or (shade shl 8) or shade
            } else {
                rng = nextRand(rng)
                val r = rng and 0xFF
                val g = (rng ushr 8) and 0xFF
                val b = (rng ushr 16) and 0xFF
                pixels[i] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
            }
        } else {
            // SrcOver/Screen: alpha-modulated specks so grain stays visible even on pure black AMOLED.
            if (chance > threshold) {
                pixels[i] = 0
                continue
            }
            rng = nextRand(rng)
            val alpha = ((rng ushr 24) and 0xFF).coerceIn(32, 255)
            if (monochrome) {
                val shade = if ((rng and 1) == 0) 255 else 0
                pixels[i] = (alpha shl 24) or (shade shl 16) or (shade shl 8) or shade
            } else {
                val r = rng and 0xFF
                val g = (rng ushr 8) and 0xFF
                val b = (rng ushr 16) and 0xFF
                pixels[i] = (alpha shl 24) or (r shl 16) or (g shl 8) or b
            }
        }
    }

    return Bitmap.createBitmap(GRAIN_TILE_SIZE, GRAIN_TILE_SIZE, Bitmap.Config.ARGB_8888).apply {
        setPixels(pixels, 0, GRAIN_TILE_SIZE, 0, 0, GRAIN_TILE_SIZE, GRAIN_TILE_SIZE)
    }
}

private fun grainOffset(tick: Int, salt: Int): Float {
    var h = tick * 0x45D9F3B xor salt
    h = (h ushr 16) xor h
    h *= 0x45D9F3B
    h = (h ushr 16) xor h
    return ((h and 0x7FFFFFFF) % GRAIN_TILE_SIZE).toFloat()
}

@Composable
fun GrainOverlay(modifier: Modifier = Modifier) {
    if (!AppearancePreferences.grainEnabled) return

    val intensity = AppearancePreferences.grainIntensity.coerceIn(0.01f, 0.5f)
    val grainScale = AppearancePreferences.grainScale.coerceIn(0.5f, 3.5f)
    val density = AppearancePreferences.grainDensity.coerceIn(0.15f, 1.0f)
    val monochrome = AppearancePreferences.grainMonochrome
    val blendModePref = AppearancePreferences.grainBlendMode
    val animate = AppearancePreferences.grainAnimate
    val fps = AppearancePreferences.grainFps.coerceIn(4, 30)

    val usesNeutralBase = blendModePref == AppearancePreferences.GrainBlendMode.Overlay ||
        blendModePref == AppearancePreferences.GrainBlendMode.SoftLight
    val composeBlendMode = when (blendModePref) {
        AppearancePreferences.GrainBlendMode.Normal -> BlendMode.SrcOver
        AppearancePreferences.GrainBlendMode.Overlay -> BlendMode.Overlay
        AppearancePreferences.GrainBlendMode.SoftLight -> BlendMode.Softlight
        AppearancePreferences.GrainBlendMode.Screen -> BlendMode.Screen
    }

    val densityBucket = (density * 20f).roundToInt()
    val cacheKey = GrainBitmapCache.key(densityBucket, monochrome, usesNeutralBase)
    val tileBitmap by produceState(
        initialValue = GrainBitmapCache.get(cacheKey),
        key1 = cacheKey
    ) {
        val existing = GrainBitmapCache.get(cacheKey)
        if (existing != null) {
            value = existing
        } else {
            val generated = withContext(Dispatchers.Default) {
                generateGrainBitmap(
                    density = densityBucket / 20f,
                    monochrome = monochrome,
                    usesNeutralBase = usesNeutralBase
                )
            }
            GrainBitmapCache.put(cacheKey, generated)
            value = generated
        }
    }

    val bitmap = tileBitmap ?: return
    val shaderBrush = remember(bitmap) {
        ShaderBrush(BitmapShader(bitmap, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT))
    }

    val view = androidx.compose.ui.platform.LocalView.current
    // Stored in a State read strictly inside the Canvas draw lambda so animation never recomposes.
    val frameTick = remember { mutableIntStateOf(0) }
    LaunchedEffect(animate, fps, view) {
        if (!animate) return@LaunchedEffect
        val frameDelayMs = (1000L / fps).coerceAtLeast(16L)
        while (true) {
            if (!view.isShown) {
                delay(150L)
                continue
            }
            if (SheetMotionState.isPlayerSheetMoving) {
                delay(40L)
                continue
            }
            delay(frameDelayMs)
            if (view.isShown && !SheetMotionState.isPlayerSheetMoving) {
                frameTick.intValue++
            }
        }
    }

    Canvas(modifier = modifier.fillMaxSize()) {
        val tick = if (animate) frameTick.intValue else 0
        val ox = if (animate) grainOffset(tick, 0x9E3779B9.toInt()) else 0f
        val oy = if (animate) grainOffset(tick, 0x7F4A7C15) else 0f
        scale(scaleX = grainScale, scaleY = grainScale, pivot = Offset.Zero) {
            translate(left = -ox, top = -oy) {
                drawRect(
                    brush = shaderBrush,
                    topLeft = Offset.Zero,
                    size = Size(
                        width = size.width / grainScale + ox,
                        height = size.height / grainScale + oy
                    ),
                    alpha = intensity,
                    blendMode = composeBlendMode
                )
            }
        }
    }
}
