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

package app.vitune.android.ui.screens.player

import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import app.vitune.android.canvas.CanvasBleedSpec
import app.vitune.android.canvas.LocalCanvasBleedSpec
import app.vitune.android.utils.thumbnail
import coil3.compose.AsyncImage
import coil3.imageLoader
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.size.Scale
import coil3.toBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt

internal const val FULLSCREEN_TITLE_TRANSITION_OFFSET_FRACTION = 0.08f
internal const val FULLSCREEN_MIN_FADE_SPAN_FRACTION = 0.18f

private val FullscreenBackdropBlurRadius = 48.dp
private val FullscreenBottomBlurRadius = 24.dp
private const val BLURRED_ARTWORK_SCRIM_ALPHA = 0.12f

internal data class FullscreenTransitionBounds(
    val bottomTransitionStartFraction: Float,
    val bottomTransitionEndFraction: Float,
)

@Composable
internal fun FullscreenThumbnailBackground(
    artworkUri: Uri?,
    fallbackBackgroundColor: Color,
    // Lambdas so animating them only invalidates the draw phase, never a recomposition.
    alpha: () -> Float,
    transitionBounds: FullscreenTransitionBounds?,
    isLandscape: Boolean,
    canvasVideoUrl: String? = null,
    isVideoReady: Boolean = false,
    canvasTall: Boolean = false,
    isSpotifyCanvas: Boolean = false,
    isBlurredBackgroundStyle: Boolean = true,
    fallbackBackground: @Composable () -> Unit = {},
    // Landscape: lyrics hide the canvas (it fades out, the static cover stays behind it).
    canvasSuppressed: Boolean = false,
    canvasFade: () -> Float = { 1f },
    // Reports the height of the visible (zoomed) cover so the player can morph it elsewhere.
    onArtworkVisibleHeight: (Float) -> Unit = {},
    // Portrait: pushes the Bleed (cover + blur) down while fading out.
    contentOffsetY: () -> Float = { 0f },
    // Portrait: drawn ABOVE a Wide canvas; only the lower part (the blur behind the controls) is
    // visible and it melts into the canvas above it.
    overlayMode: Boolean = false,
    // Portrait: draw the Bleed cover art underneath while waiting for / crossfading into the canvas.
    showStaticBleed: Boolean = true,
    canvasContent: (@Composable (Modifier, ((ImageBitmap?) -> Unit)?) -> Unit)? = null,
    // Portrait Bleed: the cover / canvas lives in a hero layer that morphs cover rect -> full bleed
    // window -> lyrics header exactly like the Wide canvas (see PlayerHero.kt). `alpha` then only
    // drives the blurred backdrop behind it. All lambdas are read in the draw phase only.
    hero: CoverHeroState? = null,
    lyricsProgress: () -> Float = { 0f },
    heroProgress: () -> Float = { 1f },
    // Wide overlay: first frame of the canvas; the bottom blur is built from it instead of the cover.
    blurFrame: ImageBitmap? = null,
) {
    if (isLandscape) {
        LandscapeFullscreenThumbnailBackground(
            artworkUri = artworkUri,
            fallbackBackgroundColor = fallbackBackgroundColor,
            alpha = alpha,
            canvasVideoUrl = canvasVideoUrl,
            isVideoReady = isVideoReady,
            canvasTall = canvasTall,
            isSpotifyCanvas = isSpotifyCanvas,
            isBlurredBackgroundStyle = isBlurredBackgroundStyle,
            fallbackBackground = fallbackBackground,
            canvasSuppressed = canvasSuppressed,
            canvasFade = canvasFade,
            showStaticBleed = showStaticBleed,
            hero = hero,
            lyricsProgress = lyricsProgress,
            heroProgress = heroProgress,
            canvasContent = canvasContent,
        )
        return
    }

    val animatedVideoVisible by key(artworkUri, canvasVideoUrl) {
        animateFloatAsState(
            targetValue = if (isVideoReady) 1f else 0f,
            animationSpec = tween(CANVAS_CROSSFADE_DURATION_MS, easing = FastOutSlowInEasing),
            label = "fullscreenVideoVisible",
        )
    }
    val videoVisible = if (showStaticBleed) animatedVideoVisible else if (isVideoReady) 1f else 0f
    val hasVideo = !overlayMode && !canvasVideoUrl.isNullOrBlank() && canvasContent != null
    val heroMorph = hero != null && !overlayMode

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val density = LocalDensity.current
        val viewportWidthPx = with(density) { maxWidth.roundToPx().coerceAtLeast(1) }
        val viewportHeightPx = with(density) { maxHeight.roundToPx().coerceAtLeast(1) }
        val viewport = IntSize(viewportWidthPx, viewportHeightPx)

        // Only switch to a new song's artwork once its bitmap is ready, so the old Bleed stays until
        // the new one can cross-fade in (nothing blank / low-res flashes in between).
        val shownUri = rememberReadyArtworkUri(artworkUri, viewport)
        val shownBitmap = rememberFullscreenArtworkBitmap(shownUri, viewport)

        val visibleArtHeight = shownBitmap?.let {
            fullscreenArtworkVisibleHeight(viewport.width, viewport.height, it.width, it.height)
        } ?: 0f
        SideEffect {
            if (visibleArtHeight > 0f) onArtworkVisibleHeight(visibleArtHeight)
        }

        val bleedCanvasHeightPx = when {
            isSpotifyCanvas ->
                (viewport.width * 16f / 9f).coerceIn(viewportHeightPx * 0.58f, viewportHeightPx * 0.85f)
            visibleArtHeight > 0f ->
                visibleArtHeight.coerceIn(viewportHeightPx * 0.50f, viewportHeightPx * 0.62f)
            else ->
                viewportHeightPx * 0.60f
        }
        val seam = (bleedCanvasHeightPx / viewportHeightPx.toFloat()).coerceIn(
            0.48f,
            if (isSpotifyCanvas) 0.85f else 0.66f,
        )
        val coverToCanvasScale = if (hasVideo && visibleArtHeight > 0f) {
            (bleedCanvasHeightPx / visibleArtHeight).coerceIn(1f, 1.35f)
        } else {
            1f
        }
        val forcedAspect = if (isSpotifyCanvas) 9f / 16f else 0f
        val bleedSpecProvider: () -> CanvasBleedSpec = {
            CanvasBleedSpec(
                seamFraction = seam,
                blurStartFraction = 0.70f,
                toneStartFraction = 0.90f,
                grainAlpha = 0.0117f,
                forcedVideoAspect = forcedAspect,
            )
        }

        // Everything that is not the cover / canvas itself: fades with `alpha`.
        Box(
            modifier =
                Modifier
                    .fillMaxSize()
                    .clipToBounds()
                    .graphicsLayer {
                        this.alpha = alpha()
                        if (overlayMode) {
                            compositingStrategy = CompositingStrategy.Offscreen
                        } else if (heroMorph) {
                            // The backdrop is a stack of opaque layers: modulating each one avoids a
                            // full-screen offscreen pass on every frame of the morph.
                            compositingStrategy = CompositingStrategy.ModulateAlpha
                        }
                    }
                    .drawWithContent {
                        drawContent()
                        if (overlayMode) {
                            drawRect(
                                brush = Brush.verticalGradient(
                                    0.0f to Color.Transparent,
                                    0.35f to Color.Transparent,
                                    0.48f to Color.Black,
                                    1.0f to Color.Black,
                                ),
                                blendMode = BlendMode.DstIn,
                            )
                        }
                    }
                    .drawBehind {
                        if (hero?.bleedZoomWipe(lyricsProgress(), heroProgress()) == null) {
                            drawRect(fallbackBackgroundColor)
                        }
                    },
        ) {
        if (showStaticBleed && (hasVideo || !heroMorph)) {
            Box(
                Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        translationY = contentOffsetY()
                        this.alpha = if (!isSpotifyCanvas &&
                            hero?.bleedZoomWipe(lyricsProgress(), heroProgress()) != null
                        ) 0f else 1f
                    },
            ) {
                Crossfade(
                    targetState = shownUri,
                    modifier = Modifier.fillMaxSize(),
                    animationSpec = tween(CANVAS_CROSSFADE_DURATION_MS, easing = LinearEasing),
                    label = "fullscreenPortraitArtworkCrossfade",
                ) { currentUri ->
                    // Static cover bleed stands in only until the single stitched video reaches 100% visibility.
                    val showBleedCover = !hasVideo || videoVisible < 0.999f || currentUri != shownUri
                    if (showBleedCover) {
                        val artworkBitmap = if (currentUri == shownUri) {
                            shownBitmap ?: currentUri?.let { loadedArtworkCache[it] }
                        } else {
                            currentUri?.let { loadedArtworkCache[it] }
                        }
                        if (artworkBitmap != null) {
                            FullscreenArtworkBleed(
                                url = currentUri.toString(),
                                artwork = artworkBitmap,
                                viewport = viewport,
                            )
                        } else {
                            Box(Modifier.fillMaxSize().background(fallbackBackgroundColor)) {
                                AsyncImage(
                                    model = currentUri,
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize(),
                                )
                            }
                        }
                    }
                }
            }
        }

        if (overlayMode && blurFrame != null) {
            var frameShown by remember(overlayMode) { mutableStateOf(false) }
            LaunchedEffect(overlayMode) { frameShown = true }
            val frameAlpha by animateFloatAsState(
                targetValue = if (frameShown) 1f else 0f,
                animationSpec = tween(400, easing = LinearEasing),
                label = "wideOverlayFrameBlur",
            )
            Box(Modifier.fillMaxSize().graphicsLayer { this.alpha = frameAlpha }) {
                PreblurredCanvasBackdrop(
                    bitmap = blurFrame,
                    scrimAlpha = 0f,
                    grainStartFraction = 0.35f,
                )
            }
        }

        if (hasVideo && !isBlurredBackgroundStyle) {
            fallbackBackground()
        }
        } // backdrop

        val headerRadiusPx = with(density) { 12.dp.toPx() }
        if (hasVideo) {
            // Lives outside `backdrop` so fading out the blurred backdrop behind lyrics never hides
            // the live morphing canvas. Apple Music's entrance zoom+wipe stays intact; lyrics
            // open/close and miniplayer collapse/expand morph the live video directly via `hero`.
            Box(
                modifier =
                    Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            val wipe = if (!isSpotifyCanvas) {
                                hero?.bleedZoomWipe(lyricsProgress(), heroProgress())
                            } else null
                            if (wipe != null) {
                                val s = (wipe.width / size.width.coerceAtLeast(1f)).coerceAtLeast(0.001f)
                                transformOrigin = TransformOrigin(0f, 0f)
                                scaleX = s
                                scaleY = s
                                translationX = wipe.left
                                translationY = wipe.top
                                this.alpha = alpha().coerceIn(0f, 1f)
                                clip = true
                                shape = hero!!.cachedRoundedShape(wipe.radius / s)
                                compositingStrategy = CompositingStrategy.Offscreen
                            } else if (hero != null && heroMorph) {
                                val lp = lyricsProgress()
                                val restAlpha = if (lp <= 0.0005f && !hero.isMiniFlying()) alpha() else 1f
                                hero.applyBleedCanvasLayer(
                                    scope = this,
                                    lyricsProgress = lp,
                                    canvasProgress = heroProgress(),
                                    coverRadius = hero.lastCoverRadius,
                                    headerRadius = headerRadiusPx,
                                    baseAlpha = videoVisible * restAlpha,
                                )
                            } else {
                                transformOrigin = TransformOrigin(0.5f, 0.28f)
                                val v = videoVisible.coerceIn(0f, 1f)
                                val eased = v * v * (3f - 2f * v)
                                val s = if (isSpotifyCanvas) 0.94f + 0.06f * eased else 1f
                                scaleX = s
                                scaleY = s
                                translationX = 0f
                                translationY = 0f
                                clip = false
                                shape = RectangleShape
                                compositingStrategy = CompositingStrategy.Auto
                                this.alpha = v * alpha().coerceIn(0f, 1f)
                            }
                        }
                        .drawWithContent {
                            drawContent()
                            val wipe = if (!isSpotifyCanvas) {
                                hero?.bleedZoomWipe(lyricsProgress(), heroProgress())
                            } else null
                            if (wipe != null) {
                                val s = (wipe.width / size.width.coerceAtLeast(1f)).coerceAtLeast(0.001f)
                                val startY = (wipe.wipeScreenY - wipe.top) / s + wipe.featherPx / s
                                val endY = startY + wipe.featherPx / s
                                drawRect(
                                    brush = Brush.verticalGradient(
                                        0f to Color.Black,
                                        1f to Color.Transparent,
                                        startY = startY,
                                        endY = endY
                                    ),
                                    blendMode = BlendMode.DstIn
                                )
                            }
                        },
            ) {
                androidx.compose.runtime.CompositionLocalProvider(
                    LocalCanvasBleedSpec provides bleedSpecProvider,
                    LocalCanvasLiveSamplingEnabled provides false,
                ) {
                    canvasContent(Modifier.fillMaxSize(), null)
                }
            }
        } else if (showStaticBleed && hero != null && heroMorph) {
            Box(
                modifier =
                    Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            val wipe = if (!isSpotifyCanvas) {
                                hero.bleedZoomWipe(lyricsProgress(), heroProgress())
                            } else null
                            if (wipe != null) {
                                val s = (wipe.width / size.width.coerceAtLeast(1f)).coerceAtLeast(0.001f)
                                transformOrigin = TransformOrigin(0f, 0f)
                                scaleX = s
                                scaleY = s
                                translationX = wipe.left
                                translationY = wipe.top
                                this.alpha = alpha().coerceIn(0f, 1f)
                                clip = true
                                shape = hero.cachedRoundedShape(wipe.radius / s)
                                compositingStrategy = CompositingStrategy.Offscreen
                            } else {
                                val lp = lyricsProgress()
                                val restAlpha = if (lp <= 0.0005f && !hero.isMiniFlying()) alpha() else 1f
                                hero.applyBleedCanvasLayer(
                                    scope = this,
                                    lyricsProgress = lp,
                                    canvasProgress = heroProgress(),
                                    coverRadius = hero.lastCoverRadius,
                                    headerRadius = headerRadiusPx,
                                    baseAlpha = restAlpha,
                                )
                            }
                        }
                        .drawWithContent {
                            drawContent()
                            val wipe = if (!isSpotifyCanvas) {
                                hero?.bleedZoomWipe(lyricsProgress(), heroProgress())
                            } else null
                            if (wipe != null) {
                                val s = (wipe.width / size.width.coerceAtLeast(1f)).coerceAtLeast(0.001f)
                                val startY = (wipe.wipeScreenY - wipe.top) / s + wipe.featherPx / s
                                val endY = startY + wipe.featherPx / s
                                drawRect(
                                    brush = Brush.verticalGradient(
                                        0f to Color.Black,
                                        1f to Color.Transparent,
                                        startY = startY,
                                        endY = endY
                                    ),
                                    blendMode = BlendMode.DstIn
                                )
                            }
                        },
            ) {
                Crossfade(
                    targetState = shownUri,
                    modifier = Modifier.fillMaxSize(),
                    animationSpec = tween(CANVAS_CROSSFADE_DURATION_MS, easing = LinearEasing),
                    label = "fullscreenPortraitStaticBleedMorphCrossfade",
                ) { currentUri ->
                    val artworkBitmap = if (currentUri == shownUri) {
                        shownBitmap ?: currentUri?.let { loadedArtworkCache[it] }
                    } else {
                        currentUri?.let { loadedArtworkCache[it] }
                    }
                    if (artworkBitmap != null) {
                        FullscreenArtworkBleed(
                            url = currentUri.toString(),
                            artwork = artworkBitmap,
                            viewport = viewport,
                        )
                    } else {
                        Box(Modifier.fillMaxSize().background(fallbackBackgroundColor)) {
                            AsyncImage(
                                model = currentUri,
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                    }
                }
            }
        }

        if (hero != null && heroMorph) {
            val slotHeightPx = if (hasVideo) bleedCanvasHeightPx else visibleArtHeight
            val slotHeightDp = with(density) { slotHeightPx.toDp() }
            val artHeightDp = with(density) { visibleArtHeight.toDp() }
            // The slot never moves; only the layer inside it does, so the measured natural bounds stay
            // stable while the morph runs.
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(slotHeightDp)
                    .align(Alignment.TopCenter)
                    .heroCanvasSlot(hero),
            ) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            hero.applyCanvasLayer(
                                scope = this,
                                lyricsProgress = lyricsProgress(),
                                canvasProgress = heroProgress(),
                                coverRadius = 0f,
                                headerRadius = headerRadiusPx,
                                squareFlight = true,
                                isStaticCover = !hasVideo,
                            )
                        },
                ) {
                    Box(Modifier.fillMaxSize()) {
                        // Static cover / fake-cover stand-in for canvas-to-lyrics header flight:
                        // invisible at rest (alpha 0) while the single stitched GL video plays,
                        // fading in smoothly as the lyrics open and flying to the header square.
                        val cover = shownBitmap
                        if ((showStaticBleed || hasVideo) && !isSpotifyCanvas && cover != null && visibleArtHeight > 0f) {
                            val artSideDp = with(density) { max(viewport.width.toFloat(), visibleArtHeight).toDp() }
                            Box(
                                modifier =
                                    Modifier
                                        .fillMaxWidth()
                                        .height(artHeightDp)
                                        .wrapContentSize(Alignment.TopCenter, unbounded = true)
                                        .graphicsLayer {
                                            transformOrigin = TransformOrigin(0.5f, 0f)
                                            val progress = lyricsProgress()
                                            val k0 = 1f + (coverToCanvasScale - 1f) * videoVisible
                                            var k = k0
                                            var ty = 0f
                                            val side = hero.headerSidePx()
                                            if (side != null && progress > 0f && size.width > 0f) {
                                                // Morph the artwork inside the flying window so that it
                                                // lands as the exact, un-zoomed square cover of the lyrics
                                                // header (no swap pop, no zoomed-in crop).
                                                val eh = heroSquareEase(progress)
                                                // Layer is the full square art (side S >= viewport width).
                                                val slotW = viewport.width.toFloat()
                                                val slotH = slotHeightPx
                                                val artDisplaySide = size.width
                                                val kFit = slotW / artDisplaySide
                                                k = k0 + (kFit - k0) * eh
                                                ty = eh * (slotH / 2f - artDisplaySide * k / 2f)
                                            }
                                            scaleX = k
                                            scaleY = k
                                            translationY = ty
                                            this.alpha = run {
                                                val t = ((progress - 0.50f) / 0.42f).coerceIn(0f, 1f)
                                                t * t * (3f - 2f * t)
                                            }
                                        },
                            ) {
                                // The whole square art (not pre-cropped to the screen width) so the
                                // flight can shrink it to the exact header cover.
                                Image(
                                    bitmap = cover,
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    alignment = Alignment.TopCenter,
                                    modifier = Modifier.size(artSideDp),
                                )
                            }
                        }
                    }
                }
            }
        }

        if (!overlayMode) {
            // Protective bottom contrast gradient so title/controls stay readable on bright covers & canvases.
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { this.alpha = alpha() }
                    .background(
                        Brush.verticalGradient(
                            colorStops = arrayOf(
                                0.0f to Color.Transparent,
                                0.48f to Color.Transparent,
                                0.64f to Color.Black.copy(alpha = 0.18f),
                                0.78f to Color.Black.copy(alpha = 0.34f),
                                0.90f to Color.Black.copy(alpha = 0.48f),
                                1.0f to Color.Black.copy(alpha = 0.56f),
                            ),
                        ),
                    ),
            )
        }
    }
}

private fun heroLandingMask(progress: Float): Brush {
    val p = progress.coerceIn(0f, 1f)
    // Wipe the lower portion of the bleed canvas up from bottom to top while the cover fades in.
    // Once near completion (p -> 1), restore full opacity on the landed square header.
    val wipeEdge = (1f - (p * 1.15f)).coerceIn(0.0f, 1.0f)
    val band = 0.22f
    val s1 = (wipeEdge - band).coerceIn(0f, 1f)
    val s2 = wipeEdge.coerceIn(s1, 1f)
    val bottomAlpha = if (p > 0.7f) ((p - 0.7f) / 0.3f).coerceIn(0f, 1f) else 0f
    return Brush.verticalGradient(
        colorStops =
            arrayOf(
                0.0f to Color.Black,
                s1 to Color.Black,
                s2 to Color.Black.copy(alpha = bottomAlpha),
                1.0f to Color.Black.copy(alpha = bottomAlpha),
            ),
    )
}

@Composable
private fun LandscapeFullscreenThumbnailBackground(
    artworkUri: Uri?,
    fallbackBackgroundColor: Color,
    alpha: () -> Float,
    canvasVideoUrl: String? = null,
    isVideoReady: Boolean = false,
    canvasTall: Boolean = false,
    isSpotifyCanvas: Boolean = false,
    isBlurredBackgroundStyle: Boolean = true,
    fallbackBackground: @Composable () -> Unit = {},
    canvasSuppressed: Boolean = false,
    canvasFade: () -> Float = { 1f },
    showStaticBleed: Boolean = true,
    hero: CoverHeroState? = null,
    lyricsProgress: () -> Float = { 0f },
    heroProgress: () -> Float = { 1f },
    canvasContent: (@Composable (Modifier, ((ImageBitmap?) -> Unit)?) -> Unit)? = null,
) {
    val animatedVideoVisible by key(artworkUri, canvasVideoUrl) {
        animateFloatAsState(
            targetValue = if (isVideoReady) 1f else 0f,
            animationSpec = tween(CANVAS_CROSSFADE_DURATION_MS, easing = FastOutSlowInEasing),
            label = "landscapeFullscreenVideoVisible",
        )
    }
    val videoVisible = if (showStaticBleed) animatedVideoVisible else if (isVideoReady) 1f else 0f
    val hasVideo = !canvasVideoUrl.isNullOrBlank() && canvasContent != null
    val heroMorph = hero != null

    BoxWithConstraints(
        modifier =
            Modifier
                .fillMaxSize()
                .clipToBounds(),
    ) {
        val density = LocalDensity.current
        val fullWidthPx = with(density) { maxWidth.roundToPx().coerceAtLeast(1) }
        val fullHeightPx = with(density) { maxHeight.roundToPx().coerceAtLeast(1) }
        val artworkSize = IntSize(fullWidthPx, fullHeightPx)
        val shownUri = rememberReadyArtworkUri(artworkUri, artworkSize)

        val layoutDirection = LocalLayoutDirection.current
        val cutoutStart = WindowInsets.displayCutout.asPaddingValues().calculateStartPadding(layoutDirection)
        val containerMaxHeight = maxHeight
        val artWidth = maxOf(containerMaxHeight * 1.25f, maxWidth * 0.62f).coerceAtMost(maxWidth * 0.70f)
        val artWidthPx = with(density) { artWidth.toPx() }
        val bleedCanvasWidthPx = when {
            isSpotifyCanvas ->
                (fullHeightPx * 0.92f).coerceIn(fullWidthPx * 0.34f, fullWidthPx * 0.52f)
            canvasTall ->
                (fullHeightPx * 1.05f).coerceIn(fullWidthPx * 0.42f, fullWidthPx * 0.60f)
            else ->
                artWidthPx.coerceIn(fullWidthPx * 0.50f, fullWidthPx * 0.66f)
        }
        val bleedWidthDp = with(density) { bleedCanvasWidthPx.toDp() }
        val seam = (bleedCanvasWidthPx / fullWidthPx.toFloat()).coerceIn(0.34f, 0.68f)
        val forcedAspect = if (isSpotifyCanvas) 9f / 16f else 0f
        val bleedSpecProvider: () -> CanvasBleedSpec = {
            CanvasBleedSpec(
                seamFraction = seam,
                blurStartFraction = 0.70f,
                toneStartFraction = 0.90f,
                grainAlpha = 0.0117f,
                forcedVideoAspect = forcedAspect,
                horizontal = true,
            )
        }

        // Backdrop lives inside its own fading layer so the live morphing canvas stays unhidden.
        Box(
            modifier =
                Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        this.alpha = alpha()
                        if (heroMorph) {
                            compositingStrategy = CompositingStrategy.ModulateAlpha
                        }
                    }
                    .drawBehind {
                        if (hero?.bleedZoomWipe(lyricsProgress(), heroProgress(), horizontal = true) == null) {
                            drawRect(fallbackBackgroundColor)
                        }
                    },
        ) {
        if (showStaticBleed) {
            Box(
                Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        this.alpha = if (!isSpotifyCanvas &&
                            hero?.bleedZoomWipe(lyricsProgress(), heroProgress(), horizontal = true) != null
                        ) 0f else 1f
                    },
            ) {
                Crossfade(
                    targetState = shownUri,
                    modifier = Modifier.fillMaxSize(),
                    animationSpec = tween(CANVAS_CROSSFADE_DURATION_MS, easing = LinearEasing),
                    label = "landscapeFullscreenBackdropCrossfade",
                ) { currentUri ->
                    val showBleedBackdrop = !hasVideo || (videoVisible * canvasFade()) < 0.999f || currentUri != shownUri
                    if (showBleedBackdrop) {
                        val artworkBitmap = rememberFullscreenArtworkBitmap(currentUri, artworkSize)
                        if (artworkBitmap != null) {
                            LandscapeBackdrop(artworkBitmap, fullWidthPx, fullHeightPx)
                        }
                    }
                }
            }
        }
        }

        val leftTransitionWidth = if (cutoutStart > 0.dp) maxOf(cutoutStart + 48.dp, artWidth * 0.18f) else 0.dp
        val leftProgressiveFraction =
            if (leftTransitionWidth > 0.dp) {
                (leftTransitionWidth / artWidth).coerceIn(0.15f, 0.25f)
            } else {
                0f
            }
        val leftFadeFraction = leftProgressiveFraction * 0.90f
        val fadeStartFraction = 0.85f
        val fadeEndFraction = 1.0f
        val artworkFadeMask =
            remember(leftFadeFraction, fadeStartFraction, fadeEndFraction) {
                if (leftFadeFraction > 0f) {
                    Brush.horizontalGradient(
                        colorStops =
                            arrayOf(
                                0.00f to Color.Transparent,
                                leftFadeFraction * 0.20f to Color.Black.copy(alpha = 0.25f),
                                leftFadeFraction * 0.40f to Color.Black.copy(alpha = 0.60f),
                                leftFadeFraction * 0.73f to Color.Black.copy(alpha = 0.90f),
                                leftFadeFraction to Color.Black,
                                fadeStartFraction to Color.Black,
                                0.89f to Color.Black.copy(alpha = 0.90f),
                                0.94f to Color.Black.copy(alpha = 0.60f),
                                0.97f to Color.Black.copy(alpha = 0.25f),
                                fadeEndFraction to Color.Transparent,
                            ),
                    )
                } else {
                    Brush.horizontalGradient(
                        colorStops =
                            arrayOf(
                                0.00f to Color.Black,
                                fadeStartFraction to Color.Black,
                                0.89f to Color.Black.copy(alpha = 0.90f),
                                0.94f to Color.Black.copy(alpha = 0.60f),
                                0.97f to Color.Black.copy(alpha = 0.25f),
                                fadeEndFraction to Color.Transparent,
                            ),
                    )
                }
            }

        Box(
            modifier =
                Modifier
                    .fillMaxHeight()
                    .width(if (hasVideo) bleedWidthDp else artWidth)
                    .align(Alignment.CenterStart)
                    .let { if (hero != null) it.heroCanvasSlot(hero) else it }
                    .artworkHorizontalProgressiveBlur(
                        leftStartFraction = if (leftProgressiveFraction > 0f) 0.02f else 0f,
                        leftEndFraction = leftProgressiveFraction,
                        rightStartFraction = 0.82f,
                        rightEndFraction = 0.98f,
                        maxRadius = 56.dp,
                    ),
        ) {
            if (showStaticBleed && (hasVideo || !heroMorph)) {
                Crossfade(
                    targetState = shownUri,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer { this.alpha = alpha().coerceIn(0f, 1f) },
                    animationSpec = tween(CANVAS_CROSSFADE_DURATION_MS, easing = LinearEasing),
                    label = "landscapeFullscreenArtCrossfade",
                ) { currentUri ->
                    val showBleedCover = !hasVideo || (videoVisible * canvasFade()) < 0.999f || currentUri != shownUri
                    if (showBleedCover) {
                        AsyncImage(
                            model = currentUri?.thumbnail(max(fullWidthPx, fullHeightPx).coerceAtLeast(1080)),
                            contentDescription = null,
                            modifier =
                                Modifier
                                    .fillMaxSize()
                                    .graphicsLayer {
                                        compositingStrategy = CompositingStrategy.Offscreen
                                    }
                                    .drawWithContent {
                                        drawContent()
                                        drawRect(brush = artworkFadeMask, blendMode = BlendMode.DstIn)
                                    },
                            contentScale = ContentScale.Crop,
                        )
                    }
                }
            }
        }

        val headerRadiusPx = with(density) { 12.dp.toPx() }
        if (hasVideo) {
            // Single stitched GPU video (left canvas + horizontal reflected progressive bleed right)
            // porting Portrait's bleedZoomWipe + applyBleedCanvasLayer morphing logic.
            Box(
                modifier =
                    Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            val wipe = if (!isSpotifyCanvas) {
                                hero?.bleedZoomWipe(lyricsProgress(), heroProgress(), horizontal = true)
                            } else null
                            if (wipe != null) {
                                val fullW = size.width.coerceAtLeast(1f)
                                val fullH = size.height.coerceAtLeast(1f)
                                val p = wipe.progress
                                // Expand the canvas cleanly across the full landscape viewport:
                                // scale starts matched to the cover height and lands exactly at 1f.
                                val s0 = (wipe.coverRect.height / fullH).coerceIn(0.2f, 1f)
                                val s = s0 + (1f - s0) * p
                                val scaledW = fullW * s
                                val scaledH = fullH * s
                                val winLeft = wipe.left
                                val winTop = wipe.top
                                val winRight = winLeft + wipe.width
                                val winBottom = winTop + wipe.height
                                val tx0 = wipe.coverRect.center.x - (wipe.canvasWidth / 2f) * s0
                                val ty0 = wipe.coverRect.top
                                val rawTx = tx0 + (0f - tx0) * p
                                val rawTy = ty0 + (0f - ty0) * p
                                val tx = rawTx.coerceIn((winRight - scaledW).coerceAtMost(winLeft), winLeft)
                                val ty = rawTy.coerceIn((winBottom - scaledH).coerceAtMost(winTop), winTop)
                                transformOrigin = TransformOrigin(0f, 0f)
                                scaleX = s
                                scaleY = s
                                translationX = tx
                                translationY = ty
                                this.alpha = alpha().coerceIn(0f, 1f)
                                clip = true
                                shape = hero!!.cachedWindowShape(
                                    left = (winLeft - tx) / s,
                                    top = (winTop - ty) / s,
                                    right = (winRight - tx) / s,
                                    bottom = (winBottom - ty) / s,
                                    radius = wipe.radius / s
                                )
                                compositingStrategy = CompositingStrategy.Auto
                            } else if (hero != null && heroMorph) {
                                val lp = lyricsProgress()
                                val restAlpha = if (lp <= 0.0005f && !hero.isMiniFlying()) alpha() else 1f
                                hero.applyBleedCanvasLayer(
                                    scope = this,
                                    lyricsProgress = lp,
                                    canvasProgress = heroProgress(),
                                    coverRadius = hero.lastCoverRadius,
                                    headerRadius = headerRadiusPx,
                                    baseAlpha = (videoVisible * canvasFade() * restAlpha).coerceIn(0f, 1f),
                                )
                            } else {
                                transformOrigin = TransformOrigin(0.5f, 0.5f)
                                val v = (videoVisible * canvasFade()).coerceIn(0f, 1f)
                                val eased = v * v * (3f - 2f * v)
                                val s = if (isSpotifyCanvas) 0.94f + 0.06f * eased else 1f
                                scaleX = s
                                scaleY = s
                                translationX = 0f
                                translationY = 0f
                                clip = false
                                shape = RectangleShape
                                compositingStrategy = CompositingStrategy.Auto
                                this.alpha = (v * alpha()).coerceIn(0f, 1f)
                            }
                        },
            ) {
                if (!isBlurredBackgroundStyle) {
                    fallbackBackground()
                }
                androidx.compose.runtime.CompositionLocalProvider(
                    LocalCanvasBleedSpec provides bleedSpecProvider,
                    LocalCanvasLiveSamplingEnabled provides false,
                ) {
                    canvasContent(Modifier.fillMaxSize(), null)
                }
            }
        } else if (showStaticBleed && hero != null && heroMorph) {
            Box(
                modifier =
                    Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            val wipe = if (!isSpotifyCanvas) {
                                hero.bleedZoomWipe(lyricsProgress(), heroProgress(), horizontal = true)
                            } else null
                            if (wipe != null) {
                                val fullW = size.width.coerceAtLeast(1f)
                                val fullH = size.height.coerceAtLeast(1f)
                                val p = wipe.progress
                                val s0 = (wipe.coverRect.height / fullH).coerceIn(0.2f, 1f)
                                val s = s0 + (1f - s0) * p
                                val scaledW = fullW * s
                                val scaledH = fullH * s
                                val winLeft = wipe.left
                                val winTop = wipe.top
                                val winRight = winLeft + wipe.width
                                val winBottom = winTop + wipe.height
                                val tx0 = wipe.coverRect.center.x - (wipe.canvasWidth / 2f) * s0
                                val ty0 = wipe.coverRect.top
                                val rawTx = tx0 + (0f - tx0) * p
                                val rawTy = ty0 + (0f - ty0) * p
                                val tx = rawTx.coerceIn((winRight - scaledW).coerceAtMost(winLeft), winLeft)
                                val ty = rawTy.coerceIn((winBottom - scaledH).coerceAtMost(winTop), winTop)
                                transformOrigin = TransformOrigin(0f, 0f)
                                scaleX = s
                                scaleY = s
                                translationX = tx
                                translationY = ty
                                this.alpha = alpha().coerceIn(0f, 1f)
                                clip = true
                                shape = hero.cachedWindowShape(
                                    left = (winLeft - tx) / s,
                                    top = (winTop - ty) / s,
                                    right = (winRight - tx) / s,
                                    bottom = (winBottom - ty) / s,
                                    radius = wipe.radius / s
                                )
                                compositingStrategy = CompositingStrategy.Auto
                            } else {
                                val lp = lyricsProgress()
                                val restAlpha = if (lp <= 0.0005f && !hero.isMiniFlying()) alpha() else 1f
                                hero.applyBleedCanvasLayer(
                                    scope = this,
                                    lyricsProgress = lp,
                                    canvasProgress = heroProgress(),
                                    coverRadius = hero.lastCoverRadius,
                                    headerRadius = headerRadiusPx,
                                    baseAlpha = restAlpha.coerceIn(0f, 1f),
                                )
                            }
                        },
            ) {
                Box(
                    modifier =
                        Modifier
                            .fillMaxHeight()
                            .width(artWidth)
                            .align(Alignment.CenterStart)
                            .artworkHorizontalProgressiveBlur(
                                leftStartFraction = if (leftProgressiveFraction > 0f) 0.02f else 0f,
                                leftEndFraction = leftProgressiveFraction,
                                rightStartFraction = 0.82f,
                                rightEndFraction = 0.98f,
                                maxRadius = 56.dp,
                            ),
                ) {
                    Crossfade(
                        targetState = shownUri,
                        modifier = Modifier.fillMaxSize(),
                        animationSpec = tween(CANVAS_CROSSFADE_DURATION_MS, easing = LinearEasing),
                        label = "landscapeFullscreenStaticBleedMorphCrossfade",
                    ) { currentUri ->
                        AsyncImage(
                            model = currentUri?.thumbnail(max(fullWidthPx, fullHeightPx).coerceAtLeast(1080)),
                            contentDescription = null,
                            modifier =
                                Modifier
                                    .fillMaxSize()
                                    .graphicsLayer {
                                        compositingStrategy = CompositingStrategy.Offscreen
                                    }
                                    .drawWithContent {
                                        drawContent()
                                        drawRect(brush = artworkFadeMask, blendMode = BlendMode.DstIn)
                                    },
                            contentScale = ContentScale.Crop,
                        )
                    }
                }
            }
        }

        Box(
            Modifier
                .fillMaxSize()
                .background(
                    Brush.horizontalGradient(
                        colorStops =
                            arrayOf(
                                0.0f to Color.Transparent,
                                0.44f to Color.Transparent,
                                0.64f to Color.Black.copy(alpha = 0.18f),
                                0.82f to Color.Black.copy(alpha = 0.34f),
                                1.0f to Color.Black.copy(alpha = 0.48f),
                            ),
                    ),
                ),
        )
    }
}

// Decoded artwork, so cross-fading children and returning to a song never start from nothing.
private val loadedArtworkCache = LinkedHashMap<Uri, ImageBitmap>()

private fun cacheArtwork(uri: Uri, bitmap: ImageBitmap) {
    loadedArtworkCache.remove(uri)
    loadedArtworkCache[uri] = bitmap
    while (loadedArtworkCache.size > 6) loadedArtworkCache.remove(loadedArtworkCache.keys.first())
}

/** The artwork uri, but only once its bitmap is decoded (or after a short timeout). */
@Composable
private fun rememberReadyArtworkUri(
    artworkUri: Uri?,
    targetSize: IntSize,
): Uri? {
    val bitmap = rememberFullscreenArtworkBitmap(artworkUri, targetSize)
    var ready by remember { mutableStateOf(artworkUri) }
    LaunchedEffect(artworkUri, bitmap) {
        if (artworkUri == null || bitmap != null) {
            ready = artworkUri
        } else {
            delay(1500)
            ready = artworkUri
        }
    }
    return ready
}

@Composable
private fun rememberFullscreenArtworkBitmap(
    artworkUri: Uri?,
    targetSize: IntSize,
): ImageBitmap? {
    val context = LocalContext.current
    var artwork by remember(artworkUri) { mutableStateOf(artworkUri?.let { loadedArtworkCache[it] }) }

    LaunchedEffect(artworkUri, targetSize) {
        if (artworkUri == null) {
            artwork = null
            return@LaunchedEffect
        }
        val reqWidth = targetSize.width.coerceAtLeast(1)
        val reqHeight = targetSize.height.coerceAtLeast(1)
        val highResUri = artworkUri.thumbnail(max(reqWidth, reqHeight).coerceAtLeast(1080))
        val loaded =
            withContext(Dispatchers.IO) {
                suspend fun execute(data: Uri): ImageBitmap? {
                    val request =
                        ImageRequest
                            .Builder(context)
                            .data(data)
                            .size(reqWidth, reqHeight)
                            .scale(Scale.FILL)
                            .allowHardware(false)
                            .build()
                    val result = runCatching { context.imageLoader.execute(request) }.getOrNull()
                    val bitmap = (result as? SuccessResult)?.image?.toBitmap() ?: return null
                    val safeBitmap =
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && bitmap.config == Bitmap.Config.HARDWARE) {
                            bitmap.copy(Bitmap.Config.ARGB_8888, false) ?: bitmap
                        } else {
                            bitmap
                        }
                    return safeBitmap.asImageBitmap()
                }
                execute(highResUri) ?: if (highResUri != artworkUri) execute(artworkUri) else null
            }
        if (loaded != null) {
            cacheArtwork(artworkUri, loaded)
            artwork = loaded
        }
    }

    return artwork
}

@Composable
private fun FullscreenBlurredBackdropCanvas(
    artwork: ImageBitmap,
    blurRadius: Dp = FullscreenBackdropBlurRadius,
    scrimAlpha: Float = 0f,
    cropOverride: FloatArray? = null,
) {
    MetrolistBlurredArtworkBackground(
        artwork = artwork,
        modifier = Modifier.fillMaxSize(),
        blurRadiusPx = with(LocalDensity.current) { blurRadius.toPx() },
        scrimAlpha = if (supportsNativeBlur()) scrimAlpha else max(scrimAlpha, 0.34f),
        cropOverride = cropOverride,
    )
}

@Composable
private fun LandscapeBackdrop(
    bitmap: ImageBitmap,
    fullWidthPx: Int,
    fullHeightPx: Int,
) {
    val bw = bitmap.width.toFloat()
    val bh = bitmap.height.toFloat()
    val cropOverride =
        if (bw > 0f && bh > 0f) {
            val scale = maxOf(fullWidthPx.toFloat() / bw, fullHeightPx.toFloat() / bh)
            val imgW = bw * scale
            val imgH = bh * scale
            floatArrayOf(
                (fullWidthPx.toFloat() - imgW) / 2f,
                (fullHeightPx.toFloat() - imgH) / 2f,
                imgW,
                imgH,
            )
        } else {
            null
        }
    FullscreenBlurredBackdropCanvas(
        artwork = bitmap,
        blurRadius = FullscreenBackdropBlurRadius,
        scrimAlpha = 0.10f,
        cropOverride = cropOverride,
    )
}

private object CanvasBleedFrameCache {
    private val cache = android.util.LruCache<String, List<Pair<Long, ImageBitmap>>>(3)
    fun get(url: String): List<Pair<Long, ImageBitmap>>? = cache.get(url)
    fun put(url: String, frames: List<Pair<Long, ImageBitmap>>) {
        if (frames.isNotEmpty()) cache.put(url, frames)
    }
}

internal val LocalCanvasPositionCallback = androidx.compose.runtime.compositionLocalOf<((Long, Long) -> Unit)?> { null }
internal val LocalCanvasLiveSamplingEnabled = androidx.compose.runtime.compositionLocalOf { true }

internal class CanvasBleedSync(
    val currentFrame: ImageBitmap?,
    val rawFirstFrame: ImageBitmap? = null,
    val isCachedLoopReady: Boolean = false,
    val onFrame: (ImageBitmap?) -> Unit,
    val onPositionUpdate: (Long, Long) -> Unit
)

@Composable
internal fun PreblurredCanvasBackdrop(
    bitmap: ImageBitmap,
    scrimAlpha: Float = BLURRED_ARTWORK_SCRIM_ALPHA,
    mirrorSeamFraction: Float = 0f,
    cropOverride: FloatArray? = null,
    grainStartFraction: Float = -1f,
) {
    androidx.compose.foundation.Canvas(modifier = Modifier.fillMaxSize()) {
        if (mirrorSeamFraction > 0f) {
            val style = ArtworkBackdropStyle(
                blurRadiusPx = 0f,
                scrimAlpha = scrimAlpha,
                mirrorSeam = mirrorSeamFraction,
                cropOverride = cropOverride,
            )
            val crop = artworkCrop(
                size.width,
                size.height,
                bitmap.width.toFloat() / bitmap.height.coerceAtLeast(1),
                style,
            )
            val dstOffset = androidx.compose.ui.unit.IntOffset(crop[0].toInt(), crop[1].toInt())
            val dstSize = IntSize(crop[2].toInt().coerceAtLeast(1), crop[3].toInt().coerceAtLeast(1))
            val seamY = size.height * mirrorSeamFraction
            clipRect(top = seamY) {
                withTransform({
                    scale(1f, -1f, androidx.compose.ui.geometry.Offset(size.width / 2f, seamY))
                }) {
                    drawImage(
                        image = bitmap,
                        dstOffset = dstOffset,
                        dstSize = dstSize,
                        filterQuality = androidx.compose.ui.graphics.FilterQuality.High,
                    )
                }
            }
        } else if (cropOverride != null) {
            val dstOffset = androidx.compose.ui.unit.IntOffset(cropOverride[0].toInt(), cropOverride[1].toInt())
            val dstSize = IntSize(cropOverride[2].toInt().coerceAtLeast(1), cropOverride[3].toInt().coerceAtLeast(1))
            drawImage(
                image = bitmap,
                dstOffset = dstOffset,
                dstSize = dstSize,
                filterQuality = androidx.compose.ui.graphics.FilterQuality.High,
            )
        } else {
            // Exact 1:1 viewport alignment with the cropped canvas slot above (`0..seamFraction`).
            drawImage(
                image = bitmap,
                dstOffset = androidx.compose.ui.unit.IntOffset.Zero,
                dstSize = IntSize(
                    size.width.roundToInt().coerceAtLeast(1),
                    size.height.roundToInt().coerceAtLeast(1),
                ),
                filterQuality = androidx.compose.ui.graphics.FilterQuality.High,
            )
        }
        if (grainStartFraction in 0f..0.99f) {
            val topY = size.height * grainStartFraction
            drawRect(
                brush = bleedGrainBrush,
                topLeft = androidx.compose.ui.geometry.Offset(0f, topY),
                size = androidx.compose.ui.geometry.Size(size.width, (size.height - topY).coerceAtLeast(0f)),
            )
        }
        if (scrimAlpha > 0f) {
            drawRect(Color.Black.copy(alpha = scrimAlpha))
        }
    }
}

private class RecordedBleedSample(
    val posMs: Long,
    val pixels: IntArray,
    val width: Int,
    val height: Int
)

/**
 * Samples, builds exact cover-style progressive bleed, and pre-bakes 30fps crossfade frames on [Dispatchers.Default].
 * - MP4 canvases record 1 synced loop tagged with exact [ExoPlayer.currentPosition] values, pre-bake
 *   intermediate fade frames between keyframes, cache in [CanvasBleedFrameCache], and stop live
 *   `TextureView.getBitmap()` sampling completely for zero-load O(log N) synced playback.
 * - HLS streams (`.m3u8`) stay continuously synced to live frames, smoothly pre-blending transitional
 *   steps off-thread so only 1 lightweight bitmap ever draws per frame.
 */
@Composable
internal fun rememberCachedCanvasBleedFrame(
    canvasVideoUrl: String?,
    isVideoReady: Boolean = true,
    liveEnabled: Boolean = app.vitune.android.preferences.PlayerPreferences.liveCanvasBleed,
    targetArtAspect: Float = 0.75f,
    seamFraction: Float = 0.60f,
): CanvasBleedSync {
    val highDetail = !app.vitune.android.preferences.PlayerPreferences.lyricsOptimizedAndroid12
    val safeAspect = targetArtAspect.coerceIn(0.45f, 1.5f)
    val safeSeam = seamFraction.coerceIn(0.45f, 0.70f)
    val aspectKey = (safeAspect * 20f).roundToInt()
    val seamKey = (safeSeam * 25f).roundToInt()
    val cacheKey = canvasVideoUrl?.let { "$it:$highDetail:$aspectKey:$seamKey" }
    val isHls = canvasVideoUrl?.contains("m3u8", ignoreCase = true) == true
    val cachedInitial = remember(cacheKey) { if (isHls) null else cacheKey?.let { CanvasBleedFrameCache.get(it) } }
    var cachedFrames by remember(cacheKey) { mutableStateOf(cachedInitial) }
    var currentFrame by remember(cacheKey) { mutableStateOf(cachedInitial?.firstOrNull()?.second) }
    var rawFirstFrame by remember(cacheKey) { mutableStateOf<ImageBitmap?>(null) }

    val latestPos = remember(cacheKey) { longArrayOf(0L, 0L) }
    val liveFrameChannel = remember(cacheKey) {
        kotlinx.coroutines.channels.Channel<Pair<Long, ImageBitmap>>(
            capacity = 3,
            onBufferOverflow = kotlinx.coroutines.channels.BufferOverflow.DROP_OLDEST
        )
    }

    LaunchedEffect(cacheKey) {
        val url = canvasVideoUrl
        if (!url.isNullOrBlank() && (rawFirstFrame == null || currentFrame == null)) {
            val bitmap = app.vitune.android.canvas.fetchCanvasFirstFrame(url)
            if (bitmap != null) {
                val rawLifted = withContext(Dispatchers.Default) {
                    bitmap.asImageBitmap().liftedForBlur()
                }
                if (rawFirstFrame == null) rawFirstFrame = rawLifted
                if (currentFrame == null) {
                    currentFrame = withContext(Dispatchers.Default) {
                        bitmap.toPreblurredBleedData(safeAspect, safeSeam).toImageBitmap()
                    }
                }
            }
        }
    }

    LaunchedEffect(cacheKey, isVideoReady, liveEnabled) {
        val url = canvasVideoUrl
        val key = cacheKey
        if (!liveEnabled || !isVideoReady || url.isNullOrBlank() || isHls || key == null || cachedFrames != null) {
            return@LaunchedEffect
        }
        val timed = app.vitune.android.canvas.fetchCanvasTimedSampleFrames(
            url = url,
            maxFrames = if (highDetail) 30 else 24,
            maxSide = 88
        ) ?: return@LaunchedEffect
        val (durationMs, rawKeyframes) = timed
        if (cachedFrames != null || rawKeyframes.isEmpty()) return@LaunchedEffect
        val baked = withContext(Dispatchers.Default) {
            val recorded = rawKeyframes.map { (posMs, bmp) ->
                val data = bmp.toPreblurredBleedData(safeAspect, safeSeam)
                RecordedBleedSample(posMs, data.pixels, data.width, data.height)
            }
            val targetTotal = ((durationMs / 1000f) * 30f).roundToInt().coerceIn(recorded.size * 2, 240)
            val dynamicSteps = ((targetTotal - recorded.size) / recorded.size.coerceAtLeast(1)).coerceIn(2, 12)
            prebakeCrossfadeFrames(
                samples = recorded,
                loopDurationMs = durationMs,
                stepsPerGap = dynamicSteps
            )
        }
        if (baked.isNotEmpty() && cachedFrames == null) {
            CanvasBleedFrameCache.put(key, baked)
            cachedFrames = baked
            currentFrame = lookupNearestPrebakedFrame(baked, latestPos[0])
        }
    }

    LaunchedEffect(cacheKey, liveEnabled) {
        val recorded = mutableListOf<RecordedBleedSample>()
        var maxRecordedPos = -1L
        var wrapObserved = false
        var prevPixels: IntArray? = null
        var prevW = 0
        var prevH = 0
        val stepsPerLiveGap = if (highDetail) 1 else 0

        for ((samplePosMs, rawFrame) in liveFrameChannel) {
            if (!liveEnabled && currentFrame != null) continue
            val blurred = withContext(Dispatchers.Default) {
                rawFrame.asAndroidBitmap().toPreblurredBleedData(safeAspect, safeSeam)
            }
            if (!isHls && cachedFrames == null && liveEnabled) {
                if (maxRecordedPos > 600L && samplePosMs + 350L < maxRecordedPos) {
                    wrapObserved = true
                }
                if (samplePosMs > maxRecordedPos) maxRecordedPos = samplePosMs
                if (recorded.isEmpty() || kotlin.math.abs(samplePosMs - recorded.last().posMs) >= 24L) {
                    recorded.add(RecordedBleedSample(samplePosMs, blurred.pixels, blurred.width, blurred.height))
                }
                val dur = latestPos[1]
                val readyByWrap = wrapObserved && recorded.size >= 10
                val readyBySpan = dur > 0L && recorded.size >= 24 && maxRecordedPos >= (dur * 0.85f).toLong()
                if (readyByWrap || readyBySpan || recorded.size >= 56) {
                    val baked = withContext(Dispatchers.Default) {
                        val effectiveDur = dur.takeIf { it > 0L } ?: 5000L
                        val targetTotal = ((effectiveDur / 1000f) * 30f).roundToInt().coerceIn(recorded.size * 2, 240)
                        val dynamicSteps = ((targetTotal - recorded.size) / recorded.size.coerceAtLeast(1)).coerceIn(2, 10)
                        prebakeCrossfadeFrames(
                            samples = recorded,
                            loopDurationMs = dur,
                            stepsPerGap = dynamicSteps
                        )
                    }
                    if (baked.isNotEmpty()) {
                        cacheKey?.let { CanvasBleedFrameCache.put(it, baked) }
                        cachedFrames = baked
                        currentFrame = lookupNearestPrebakedFrame(baked, latestPos[0])
                        continue
                    }
                }
            }

            val pPixels = prevPixels
            if (liveEnabled && stepsPerLiveGap > 0 && pPixels != null && prevW == blurred.width && prevH == blurred.height) {
                for (step in 1..stepsPerLiveGap) {
                    if (!liveFrameChannel.isEmpty) break
                    val t = step.toFloat() / (stepsPerLiveGap + 1).toFloat()
                    currentFrame = withContext(Dispatchers.Default) {
                        blendBleedPixels(pPixels, blurred.pixels, blurred.width, blurred.height, t)
                    }
                    delay(16L)
                }
            }
            currentFrame = withContext(Dispatchers.Default) { blurred.toImageBitmap() }
            prevPixels = blurred.pixels
            prevW = blurred.width
            prevH = blurred.height
        }
    }

    val onPositionUpdate: (Long, Long) -> Unit = { positionMs, durationMs ->
        latestPos[0] = positionMs
        if (durationMs > 0L) latestPos[1] = durationMs
        val frames = cachedFrames
        if (!isHls && frames != null && frames.isNotEmpty()) {
            val target = if (!liveEnabled || frames.size == 1) {
                frames.first().second
            } else {
                lookupNearestPrebakedFrame(frames, positionMs)
            }
            if (currentFrame !== target) currentFrame = target
        }
    }

    val onFrame: (ImageBitmap?) -> Unit = { frame ->
        if (frame != null) {
            if (rawFirstFrame == null) {
                rawFirstFrame = frame
            }
            if (currentFrame == null || (liveEnabled && (isHls || cachedFrames == null))) {
                liveFrameChannel.trySend(latestPos[0] to frame)
            }
        }
    }
    return CanvasBleedSync(
        currentFrame = currentFrame,
        rawFirstFrame = rawFirstFrame,
        isCachedLoopReady = !isHls && cachedFrames != null,
        onFrame = onFrame,
        onPositionUpdate = onPositionUpdate
    )
}

private class PreblurredBleedData(
    val pixels: IntArray,
    val width: Int,
    val height: Int
) {
    fun toImageBitmap(): ImageBitmap =
        android.graphics.Bitmap.createBitmap(pixels, width, height, android.graphics.Bitmap.Config.ARGB_8888).asImageBitmap()
}

private fun android.graphics.Bitmap.toPreblurredBleedData(
    targetArtAspect: Float = 0.75f,
    seamFraction: Float = 0.60f,
): PreblurredBleedData {
    // Center-crop video to slot aspect ratio -> bleedCanvas (0..artH + mirrored bottom-18%) ->
    // 0px blur above 0.50*artH -> progressive 0..52px blur across bottom half of canvas ->
    // 250px equiv bleed + bleedTone starting at 0.94*artH so bottom edge blurs vividly with zero haze.
    val w = 72
    val h = 144
    val artH = (h * seamFraction.coerceIn(0.45f, 0.70f)).roundToInt().coerceIn(60, 100)
    val safeSrc = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && config == android.graphics.Bitmap.Config.HARDWARE) {
        copy(android.graphics.Bitmap.Config.ARGB_8888, false) ?: this
    } else {
        this
    }
    val srcW = safeSrc.width.toFloat().coerceAtLeast(1f)
    val srcH = safeSrc.height.toFloat().coerceAtLeast(1f)
    val srcAspect = srcW / srcH
    val cropRectW: Int
    val cropRectH: Int
    val cropX: Int
    val cropY: Int
    if (srcAspect > targetArtAspect) {
        cropRectH = safeSrc.height
        cropRectW = (srcH * targetArtAspect).roundToInt().coerceIn(1, safeSrc.width)
        cropX = ((safeSrc.width - cropRectW) / 2).coerceIn(0, (safeSrc.width - cropRectW).coerceAtLeast(0))
        cropY = 0
    } else {
        cropRectW = safeSrc.width
        cropRectH = (srcW / targetArtAspect).roundToInt().coerceIn(1, safeSrc.height)
        cropX = 0
        cropY = ((safeSrc.height - cropRectH) / 2).coerceIn(0, (safeSrc.height - cropRectH).coerceAtLeast(0))
    }
    val scaled = android.graphics.Bitmap.createBitmap(w, artH, android.graphics.Bitmap.Config.ARGB_8888)
    val canvas = android.graphics.Canvas(scaled)
    val paint = android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG)
    canvas.drawBitmap(
        safeSrc,
        android.graphics.Rect(cropX, cropY, cropX + cropRectW, cropY + cropRectH),
        android.graphics.Rect(0, 0, w, artH),
        paint,
    )
    val artPixels = IntArray(w * artH)
    scaled.getPixels(artPixels, 0, w, 0, 0, w, artH)
    scaled.recycle()
    if (safeSrc !== this) safeSrc.recycle()

    for (idx in artPixels.indices) {
        artPixels[idx] = (0xFF shl 24) or (artPixels[idx] and 0xFFFFFF)
    }

    val tone = bleedTone(artPixels)
    val toneR = (tone shr 16) and 0xFF
    val toneG = (tone shr 8) and 0xFF
    val toneB = tone and 0xFF

    val l0 = bleedCanvas(artPixels, w, artH, h)
    val l1 = l0.copyOf().also { blurArtworkPixels(it, w, h, 1) }
    val l2 = l0.copyOf().also { blurArtworkPixels(it, w, h, 2) }
    val l3 = l0.copyOf().also { blurArtworkPixels(it, w, h, 5) }
    val l4 = l0.copyOf().also { blurArtworkPixels(it, w, h, 9) }
    val sigmas = floatArrayOf(0f, 1f, 2f, 5f, 9f)
    val levels = arrayOf(l0, l1, l2, l3, l4)

    val out = l0.copyOf()
    val startRow = (artH * 0.50f).toInt().coerceIn(0, h - 1)
    for (y in startRow until h) {
        val normArt = y.toFloat() / artH.toFloat()
        val uBlur = ((normArt - 0.50f) / 1.15f).coerceIn(0f, 1f)
        val sigma72 = (9.0f * uBlur.pow(1.55f)).coerceIn(0f, 9f)
        var hiIdx = 1
        while (hiIdx < sigmas.lastIndex && sigmas[hiIdx] < sigma72) hiIdx++
        val loIdx = hiIdx - 1
        val span = (sigmas[hiIdx] - sigmas[loIdx]).coerceAtLeast(0.001f)
        val mix = ((sigma72 - sigmas[loIdx]) / span).coerceIn(0f, 1f)
        val loArr = levels[loIdx]
        val hiArr = levels[hiIdx]

        val uTone = ((normArt - 0.94f) / 0.90f).coerceIn(0f, 1f)
        val smoothTone = uTone * uTone * uTone * (uTone * (uTone * 6f - 15f) + 10f)
        val toneMix = 0.90f * smoothTone

        val row = y * w
        for (x in 0 until w) {
            val a = loArr[row + x]
            val b = hiArr[row + x]
            var r = ((a shr 16) and 0xFF) + (((b shr 16) and 0xFF) - ((a shr 16) and 0xFF)) * mix
            var g = ((a shr 8) and 0xFF) + (((b shr 8) and 0xFF) - ((a shr 8) and 0xFF)) * mix
            var bl = (a and 0xFF) + ((b and 0xFF) - (a and 0xFF)) * mix
            if (toneMix > 0f) {
                r += (toneR - r) * toneMix
                g += (toneG - g) * toneMix
                bl += (toneB - bl) * toneMix
            }
            out[row + x] = (0xFF shl 24) or
                (r.roundToInt().coerceIn(0, 255) shl 16) or
                (g.roundToInt().coerceIn(0, 255) shl 8) or
                bl.roundToInt().coerceIn(0, 255)
        }
    }
    return PreblurredBleedData(out, w, h)
}

private fun blendBleedPixels(
    a: IntArray,
    b: IntArray,
    width: Int,
    height: Int,
    t: Float
): ImageBitmap {
    val inv = 1f - t
    val out = IntArray(width * height)
    for (i in out.indices) {
        val ca = a[i]
        val cb = b[i]
        val aa = ca ushr 24
        val ab = cb ushr 24
        val alpha = (aa * inv + ab * t).toInt().coerceIn(0, 255)
        val r = (((ca ushr 16) and 0xFF) * inv + ((cb ushr 16) and 0xFF) * t).toInt().coerceIn(0, 255)
        val g = (((ca ushr 8) and 0xFF) * inv + ((cb ushr 8) and 0xFF) * t).toInt().coerceIn(0, 255)
        val bl = ((ca and 0xFF) * inv + (cb and 0xFF) * t).toInt().coerceIn(0, 255)
        out[i] = (alpha shl 24) or (r shl 16) or (g shl 8) or bl
    }
    return android.graphics.Bitmap.createBitmap(out, width, height, android.graphics.Bitmap.Config.ARGB_8888).asImageBitmap()
}

private fun prebakeCrossfadeFrames(
    samples: List<RecordedBleedSample>,
    loopDurationMs: Long,
    stepsPerGap: Int
): List<Pair<Long, ImageBitmap>> {
    if (samples.isEmpty()) return emptyList()
    val sorted = samples.sortedBy { it.posMs }
    val out = ArrayList<Pair<Long, ImageBitmap>>(sorted.size * (stepsPerGap + 1))
    val w = sorted.first().width
    val h = sorted.first().height
    for (i in sorted.indices) {
        val cur = sorted[i]
        if (cur.width != w || cur.height != h) continue
        out.add(cur.posMs to PreblurredBleedData(cur.pixels, w, h).toImageBitmap())
        val next = if (i + 1 < sorted.size) sorted[i + 1] else sorted.first()
        if (next.width != w || next.height != h) continue
        val nextPos = if (i + 1 < sorted.size) next.posMs else maxOf(loopDurationMs, cur.posMs + 80L)
        val span = (nextPos - cur.posMs).coerceAtLeast(1L)
        for (s in 1..stepsPerGap) {
            val frac = s.toFloat() / (stepsPerGap + 1).toFloat()
            val tMs = cur.posMs + (span * frac).toLong()
            out.add(tMs to blendBleedPixels(cur.pixels, next.pixels, w, h, frac))
        }
    }
    return out
}

private fun lookupNearestPrebakedFrame(
    frames: List<Pair<Long, ImageBitmap>>,
    posMs: Long
): ImageBitmap {
    if (frames.size == 1) return frames[0].second
    var lo = 0
    var hi = frames.lastIndex
    while (lo < hi) {
        val mid = (lo + hi + 1) ushr 1
        if (frames[mid].first <= posMs) lo = mid else hi = mid - 1
    }
    if (lo + 1 < frames.size) {
        val d0 = kotlin.math.abs(posMs - frames[lo].first)
        val d1 = kotlin.math.abs(frames[lo + 1].first - posMs)
        if (d1 < d0) return frames[lo + 1].second
    }
    return frames[lo].second
}

/**
 * Frames of dark scenes make a very dark blur. Downscales to a tiny thumbnail (max 72px) so
 * cached bleed frames use minimal RAM, and lifts dark scenes towards a mid brightness.
 */
internal fun ImageBitmap.liftedForBlur(): ImageBitmap = runCatching {
    val raw = asAndroidBitmap()
    val maxSide = maxOf(raw.width, raw.height)
    val src = if (maxSide > 72) {
        val scale = 72f / maxSide
        android.graphics.Bitmap.createScaledBitmap(
            raw,
            (raw.width * scale).toInt().coerceAtLeast(1),
            (raw.height * scale).toInt().coerceAtLeast(1),
            true
        )
    } else raw
    var sum = 0f
    var count = 0
    val stepX = (src.width / 8).coerceAtLeast(1)
    val stepY = (src.height / 8).coerceAtLeast(1)
    var y = stepY / 2
    while (y < src.height) {
        var x = stepX / 2
        while (x < src.width) {
            val c = src.getPixel(x, y)
            sum += (0.299f * android.graphics.Color.red(c) + 0.587f * android.graphics.Color.green(c) +
                0.114f * android.graphics.Color.blue(c)) / 255f
            count++
            x += stepX
        }
        y += stepY
    }
    val luma = if (count > 0) sum / count else 1f
    val gain = (0.58f / luma.coerceAtLeast(0.1f)).coerceIn(1f, 2.6f)
    if (gain < 1.05f) return@runCatching src.asImageBitmap()
    val out = android.graphics.Bitmap.createBitmap(src.width, src.height, android.graphics.Bitmap.Config.ARGB_8888)
    val paint = android.graphics.Paint().apply {
        colorFilter = android.graphics.ColorMatrixColorFilter(
            android.graphics.ColorMatrix().apply { setScale(gain, gain, gain, 1f) }
        )
    }
    android.graphics.Canvas(out).drawBitmap(src, 0f, 0f, paint)
    out.asImageBitmap()
}.getOrDefault(this)
