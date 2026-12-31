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
import android.os.Build
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlin.math.max
import kotlin.math.roundToInt

private const val LIQUID_FRAME_DELAY_MS = 50L // ~20 fps: 70-130s turns move <0.25 deg per tick

/**
 * Ultra-optimized Liquid background ported from Metrolist.
 *
 * Saturated artwork is deeply blurred once off the main thread (see [ArtworkBlur.renderLiquid]).
 * At runtime all 4 blurry layers are composited into a single tiny reusable offscreen bitmap
 * (~192px long side) and blitted **once** full-screen with hardware bilinear filtering, cutting
 * GPU fill-rate from ~15x overdraw down to 1x opaque blit on all Android versions.
 */
@Composable
fun LiquidBackground(
    bitmap: Bitmap?,
    modifier: Modifier = Modifier,
    isPlaying: Boolean = true,
    isActive: Boolean = true,
    overlayAlpha: () -> Float = { 0.40f },
    fallbackColor: Color = Color(0xff121216)
) {
    val assets = rememberPrerendered(bitmap, ArtworkBlur.liquidCache, ArtworkBlur::renderLiquid)
    val view = LocalView.current
    val elapsedSeconds = remember { mutableFloatStateOf(0f) }
    val shouldTick = assets != null && isPlaying && isActive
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
            delay(LIQUID_FRAME_DELAY_MS)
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
        ArtworkTransition(target = assets, label = "liquidArtwork") { current ->
            LiquidLayers(
                assets = current,
                elapsedSeconds = { elapsedSeconds.floatValue }
            )
        }

        Scrim(
            overlayAlpha = overlayAlpha,
            gradientStart = 0.55f,
            gradientEndAlpha = 0.55f
        )
    }
}

@Composable
private fun LiquidLayers(
    assets: LiquidAssets,
    elapsedSeconds: () -> Float,
) {
    // The layers are already blurred when rendered; the extra live blur is skipped with "Optimised blur".
    val blurModifier = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
        !app.vitune.android.preferences.PlayerPreferences.lyricsOptimizedAndroid12
    ) {
        Modifier.blur(48.dp)
    } else {
        Modifier
    }

    val compositor = remember { OffscreenBgCompositor() }
    val lastKey = remember { FloatArray(3) { Float.NaN } }
    val baseBmp = remember(assets) { assets.base.asAndroidBitmap() }
    val blobBmp = remember(assets) { assets.blob.asAndroidBitmap() }

    Canvas(
        modifier = Modifier
            .fillMaxSize()
            .then(blurModifier)
    ) {
        val tw = max(1, size.width.roundToInt())
        val th = max(1, size.height.roundToInt())
        val (c, img, _) = compositor.ensure(tw, th) ?: return@Canvas
        val t = elapsedSeconds()
        val bw = compositor.width.toFloat()
        val bh = compositor.height.toFloat()

        if (lastKey[0] != t || lastKey[1] != bw || lastKey[2] != bh) {
            lastKey[0] = t
            lastKey[1] = bw
            lastKey[2] = bh

            // Metrolist timings: 130s CCW, 90s CW, 70s CW.
            val rotM = -((t * 360f / 130f) % 360f)
            val rotN = (t * 360f / 90f) % 360f
            val rotO = (t * 360f / 70f) % 360f
            val maxDim = max(bw, bh) * 1.6f

            compositor.drawCropScaled(c, baseBmp, 1.35f, 1f)
            compositor.drawSquareCentered(c, blobBmp, bw * 0.5f, bh * 0.5f, maxDim * 1.2f, rotM, 0.90f)
            compositor.drawSquareCentered(c, blobBmp, bw * 0.02f, bh * 0.15f, maxDim * 1.3f, rotN, 0.80f)
            compositor.drawSquareCentered(c, blobBmp, bw * 0.25f, bh * 0.85f, maxDim * 1.4f, rotO, 0.75f)
        }

        drawImage(
            image = img,
            dstSize = IntSize(tw, th),
            filterQuality = FilterQuality.Low
        )
    }
}
