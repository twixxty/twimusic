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

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.min

/**
 * Shared "hero" transition between the three places the artwork can live in the portrait player:
 *
 *  1. the cover slot (rounded square in the middle of the screen)
 *  2. the wide canvas (full-bleed block at the top of the screen)
 *  3. the lyrics header (small rounded square left of the title / artist)
 *
 * Nothing is re-composed or re-parented while animating. Every layer (static cover, canvas video)
 * stays exactly where it lives in the tree and is only moved / scaled / clipped in the graphics
 * layer towards an animated "window" rectangle, so the whole morph runs in the draw phase and
 * never triggers a layout or a recomposition per frame. The canvas video is never recreated, so it
 * keeps playing through the transition.
 *
 * The cover is always the opaque bottom layer of a crossfade, which avoids the see-through dip a
 * naive "fade A out, fade B in" produces.
 */

/** Emphasized decelerate: quick start, long soft landing. */
val HeroEasing = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1f)
const val HeroLyricsDurationMillis = 450
const val HeroCanvasDurationMillis = 850

/**
 * Once the window is this close to the lyrics header slot the real header cover takes over. Both
 * show the same image at the same place, so the swap is invisible, but it has to be a hard swap:
 * cross-fading two identical opaque images would briefly let the background shine through.
 */
private const val HandoffThreshold = 0.999f
private const val MiniSquareFadeEnd = 0.36f
private const val MiniCropFadeEnd = 0.38f
private const val MiniOverlayFadeStart = 0.34f
private const val MiniOverlayFadeEnd = 0.72f
private const val MiniCanvasHideThreshold = 0.74f
private const val LyricsCoverFadeStart = 0.50f
private const val LyricsCoverFadeEnd = 0.92f

@Stable
class CoverHeroState {
    var morphEnabled: Boolean = true

    /**
     * `true` when the canvas is just a video (Spotify) and not the animated cover itself (Apple
     * Music). The video then stays a full background that fades away while the still cover flies
     * to the lyrics header; an animated cover instead shrinks into the header as it is.
     */
    var canvasIsSeparateVideo: Boolean = false
    /** `true` when the active canvas slot is showing a static cover (no live video). */
    var canvasIsStaticCover: Boolean by mutableStateOf(false)
    private var root: LayoutCoordinates? = null
    private var cover: LayoutCoordinates? = null
    private var canvas: LayoutCoordinates? = null
    private var header: LayoutCoordinates? = null
    private var cachedHeader: Rect? = null
    private var lastCoverRect: Rect? = null
    private var lastCanvasRect: Rect? = null
    private var lastHeaderRect: Rect? = null
    private var lastRootWidth: Float = 0f
    private var lastRootHeight: Float = 0f
    /** Fallback viewport size (px) and density before `root` finishes its first layout pass. */
    var fallbackRootWidth: Float = 0f
    var fallbackRootHeight: Float = 0f
    var heroDensityPx: Float = 2.75f

    /** Bumped when any tracked node is re-positioned so draw-phase readers re-run. */
    private var layoutTick by mutableIntStateOf(0)
    /** Bumped when transition configuration / lambdas change so early-returning layers re-subscribe. */
    private var configVersion by mutableIntStateOf(0)

    fun notifyConfigChanged() {
        configVersion++
    }

    internal fun onRoot(coordinates: LayoutCoordinates) {
        val sizeChanged = root?.size != coordinates.size
        val replaced = root !== coordinates
        root = coordinates
        if (coordinates.size.width > 1 && coordinates.size.height > 1) {
            val newW = coordinates.size.width.toFloat()
            val newH = coordinates.size.height.toFloat()
            if (lastRootWidth > 1f && lastRootHeight > 1f && (lastRootWidth > lastRootHeight) != (newW > newH)) {
                lastCoverRect = null
                lastCanvasRect = null
                lastHeaderRect = null
                cachedHeader = null
            }
            lastRootWidth = newW
            lastRootHeight = newH
        }
        val newCover = boundsOf(cover)
        val newCanvas = boundsOf(canvas)
        val newHeader = boundsOf(header)
        val rectsChanged = (newCover != null && newCover != lastCoverRect) ||
            (newCanvas != null && newCanvas != lastCanvasRect) ||
            (newHeader != null && newHeader != lastHeaderRect)
        if (newCover != null) lastCoverRect = newCover
        if (newCanvas != null) lastCanvasRect = newCanvas
        if (newHeader != null) {
            lastHeaderRect = newHeader
            cachedHeader = newHeader
        }
        if (replaced || sizeChanged || rectsChanged) {
            layoutTick++
        }
    }

    internal fun onCover(coordinates: LayoutCoordinates) {
        cover = coordinates
        val r = boundsOf(coordinates)
        if (r != null && r != lastCoverRect) {
            lastCoverRect = r
            layoutTick++
        }
    }

    internal fun onCanvas(coordinates: LayoutCoordinates) {
        canvas = coordinates
        val r = boundsOf(coordinates)
        if (r != null && r != lastCanvasRect) {
            lastCanvasRect = r
            layoutTick++
        }
    }

    internal fun onHeader(coordinates: LayoutCoordinates) {
        header = coordinates
        val r = boundsOf(coordinates)
        if (r != null && r != lastHeaderRect) {
            lastHeaderRect = r
            cachedHeader = r
            layoutTick++
        }
    }

    /** Deterministic geometric fallback when no slot has been measured yet (e.g. after Activity recreate). */
    private fun fallbackStartRect(lyrics: Float, canvasProgress: Float): Rect? {
        val w = rootWidthPx()
        val h = rootHeightPx()
        if (w <= 1f || h <= 1f) return null
        val d = heroDensityPx.coerceAtLeast(1f)
        return when {
            lyrics > 0.5f -> {
                val side = 52f * d
                val left = 24f * d
                val top = (64f * d).coerceAtMost(h * 0.14f)
                Rect(left, top, left + side, top + side)
            }
            canvasProgress > 0.5f -> Rect(0f, 0f, w, h * 0.60f)
            else -> {
                val pad = 32f * d
                val side = min((w - pad * 2f).coerceAtLeast(1f), h * 0.52f)
                val left = (w - side) / 2f
                val top = ((h * 0.60f) - side) / 2f
                Rect(left, top.coerceAtLeast(0f), left + side, top.coerceAtLeast(0f) + side)
            }
        }
    }

    /** [miniProgress] clamped to 0..1 and never NaN / infinite. */
    private fun safeMini(): Float {
        val m = this.miniProgress.invoke()
        return if (m.isFinite()) m.coerceIn(0f, 1f) else 0f
    }

    /** Disables player <-> miniplayer morphs (e.g. landscape with an active Spotify Canvas). */
    var disableMiniMorph: Boolean by mutableStateOf(false)

    /** `true` strictly while the sheet is between open and collapsed (not settled at either end). */
    private fun isMiniInFlight(): Boolean {
        if (disableMiniMorph) return false
        val m = safeMini()
        return m > 0.002f && m < 0.998f
    }

    /** `true` strictly while the sheet is mid-drag between open and collapsed. */
    fun isMiniFlying(): Boolean = isMiniInFlight()

    /** `true` strictly while the above-everything flying cover overlay owns the artwork. */
    fun isOverlayFlying(): Boolean =
        overlayTakesOver(lyricsProgress(), canvasProgress(), lastCoverRadius, lastHeaderRadius)

    /**
     * Safety net for returning from the background: every cached rectangle and the measured sheet
     * position may be stale, so forget them and let the next layout pass re-measure.
     */
    fun resetAfterBackground() {
        // Re-query attached coordinates and preserve last valid rects across transient detaches
        // (e.g. screen off/on or long background) so morphs never drop into a limbo state.
        val freshCover = boundsOf(cover)
        val freshCanvas = boundsOf(canvas)
        val freshHeader = boundsOf(header)
        if (freshCover != null) lastCoverRect = freshCover
        if (freshCanvas != null) lastCanvasRect = freshCanvas
        if (freshHeader != null) {
            lastHeaderRect = freshHeader
            cachedHeader = freshHeader
        }
        layoutTick++
    }

    /** Clears detached cached rects when switching miniplayer transition modes (e.g. Classic/Reveal -> Morph). */
    fun resetForTransitionChange() {
        val freshCover = boundsOf(cover)
        val freshCanvas = boundsOf(canvas)
        val freshHeader = boundsOf(header)
        lastCoverRect = freshCover
        lastCanvasRect = freshCanvas
        lastHeaderRect = freshHeader
        cachedHeader = freshHeader
        layoutTick++
        configVersion++
    }

    /** The header slot is going away for good (e.g. the player layout changed). */
    fun clearHeader() {
        header = null
        cachedHeader = null
        lastHeaderRect = null
        layoutTick++
    }

    private fun observeLayout() {
        @Suppress("UNUSED_VARIABLE")
        val ignored = layoutTick
    }

    private fun observeState() {
        @Suppress("UNUSED_VARIABLE")
        val ignoredLayout = layoutTick
        @Suppress("UNUSED_VARIABLE")
        val ignoredConfig = configVersion
    }

    private fun boundsOf(target: LayoutCoordinates?): Rect? {
        val rootCoordinates = root ?: return null
        if (target == null || !rootCoordinates.isAttached || !target.isAttached) return null

        val bounds = rootCoordinates.localBoundingBoxOf(target, clipBounds = false)
        return bounds.takeIf { it.width > 1f && it.height > 1f }
    }

    private fun coverRect(): Rect? {
        observeLayout()
        // Keep the last good bounds if root or cover is briefly detached / 0-sized (screen off / on).
        return boundsOf(cover) ?: lastCoverRect
    }

    private fun canvasRect(): Rect? {
        observeLayout()
        return boundsOf(canvas) ?: lastCanvasRect
    }

    /**
     * The header slot lives inside an AnimatedVisibility that is still alive while the reverse
     * animation runs, but remember the last known position anyway so a late detach can't make
     * the artwork jump.
     */
    private fun headerRect(): Rect? {
        observeLayout()
        val live = boundsOf(header)
        if (live != null) cachedHeader = live
        return live ?: cachedHeader
    }

    /**
     * Animated lyrics progress (0 = cover, 1 = lyrics). Set by the player; must only be called from
     * the draw phase so reading the underlying animation doesn't recompose anything.
     */
    var lyricsProgress: () -> Float = { 0f }

    /** Animated canvas progress (0 = cover, 1 = canvas). Draw phase only. */
    var canvasProgress: () -> Float = { 0f }

    /** Closing the player: 0 = open, 1 = collapsed into the miniplayer. Draw phase only. */
    var miniProgress: () -> Float = { 0f }

    /** Where the cover lands in the miniplayer (root coordinates), or null when unknown. */
    var miniRect: () -> Rect? = { null }
    var miniRadius: () -> Float = { 0f }

    /** How far the sheet's content is pushed down the screen right now (px). */
    var miniShift: () -> Float = { 0f }

    /** Pause/scrub shrink multiplier for the static cover (1f when playing or canvas active). */
    var staticCoverScale: () -> Float = { 1f }

    /** Pause shrink multiplier for the miniplayer cover (1f when playing). */
    var miniCoverScale: () -> Float = { 1f }

    /** Width of the node every tracked position is measured against (px), 0 when unknown. */
    fun rootWidthPx(): Float {
        observeLayout()
        return root?.size?.width?.takeIf { it > 1 }?.toFloat()
            ?: lastRootWidth.takeIf { it > 1f }
            ?: fallbackRootWidth
    }

    fun rootHeightPx(): Float {
        observeLayout()
        return root?.size?.height?.takeIf { it > 1 }?.toFloat()
            ?: lastRootHeight.takeIf { it > 1f }
            ?: fallbackRootHeight
    }

    /**
     * `true` when [rect] can really be the miniplayer cover. After a long time in the background the
     * sheet bounds / root size can still be 0 (not re-measured yet), which used to put the target in
     * the top-left corner and made the cover fly there. The miniplayer always rests in the lower
     * part of the screen, fully inside the root, so anything else is treated as "unknown".
     */
    fun isPlausibleMiniRect(rect: Rect): Boolean {
        val w = rootWidthPx()
        val h = max(rootHeightPx(), fallbackRootHeight)
        if (w <= 1f || h <= 1f) return false
        if (rect.width <= 1f || rect.height <= 1f) return false
        return rect.left >= -1f && rect.right <= w + 2f &&
            rect.top >= h * 0.35f && rect.bottom <= h + 2f
    }

    /** Side of the (square) lyrics header cover in px, or null when there is none. */
    fun headerSidePx(): Float? = headerRect()?.let { min(it.width, it.height) }

    /**
     * The header cover is a separately loaded image. Until it has really loaded the flying layer
     * must stay on screen, otherwise its placeholder flashes right after the flight lands.
     */
    var headerExpectedUri: Any? by mutableStateOf(null)
    var headerReadyUri: Any? by mutableStateOf(null)
    private fun headerImageReady() = headerReadyUri == headerExpectedUri

    var overlayExpectedUri: Any? by mutableStateOf(null)
    var overlayReadyUri: Any? by mutableStateOf(null)
    var overlayBaseSidePx: Float = 0f
    private fun overlayImageReady() = overlayExpectedUri != null && overlayReadyUri == overlayExpectedUri

    /** `true` when there is a lyrics header cover to fly to. */
    fun hasHeader() = headerRect() != null

    private fun hasSourceSlot() = coverRect() != null || canvasRect() != null

    /** Alpha of the real cover in the lyrics / corner header: hard swap right before the flight lands. */
    fun headerArtAlpha(): Float {
        observeState()
        if (!morphEnabled && !isMiniInFlight()) {
            if (safeMini() > 0.02f) return 0f
            val l = lyricsProgress().coerceIn(0f, 1f)
            val c = canvasProgress().coerceIn(0f, 1f)
            return if (canvasIsSeparateVideo) maxOf(l, c) else l
        }
        // Hide the resting header cover immediately whenever the flying overlay owns the artwork,
        // even if the source cover/canvas slots are temporarily null after Activity recreation.
        if (overlayTakesOver(lyricsProgress(), canvasProgress(), lastCoverRadius, lastHeaderRadius)) return 0f
        if (!hasSourceSlot()) return 1f
        // Never draw the resting corner/lyrics cover while the sheet is collapsing or collapsed.
        if (safeMini() > 0.02f) return 0f
        val c = canvasProgress()
        val l = lyricsProgress()
        val useSeparate = canvasIsSeparateVideo && c > 0f && canvasRect() != null
        val progress = if (useSeparate) maxOf(l, c) else l
        return if (progress >= HandoffThreshold && headerImageReady()) 1f else 0f
    }

    /**
     * `true` when an album cover is visible (either the main square slot or the lyrics-header
     * cover when a canvas/bleed background is active) so the miniplayer cover morph can run.
     */
    /** After the app sat in the background the layout can report a zero/unknown spot (top-left). */
    private fun isUsableMiniRect(r: Rect): Boolean =
        r.width > 1f && r.height > 1f && r.left >= 0f && r.top >= 0f && rootWidthPx() > 1f

    /**
     * The miniplayer cover spot, but only when everything the flight depends on is believable:
     * finite numbers, a plausible rectangle and a sheet that really is where it claims to be.
     * Anything else means "unknown", and the cover then simply stays in its own slot.
     */
    private fun validMiniTarget(): Rect? {
        if (safeMini() <= 0f) return null
        val target = miniRect() ?: return null
        if (!target.isFiniteRect() || !isUsableMiniRect(target)) return null
        val shift = miniShift()
        if (!shift.isFinite() || shift < 0f) return null
        return target
    }

    /** `true` when [window] is somewhere near the root, i.e. not a stale / garbage position. */
    private fun isNearRoot(window: Rect): Boolean {
        val w = rootWidthPx()
        val h = rootHeightPx()
        if (w <= 1f || h <= 1f) return true
        val c = window.center
        return c.x >= -w * 0.5f && c.x <= w * 1.5f && c.y >= -h * 0.5f && c.y <= h * 1.5f
    }

    /**
     * Whether the overlay cover (drawn above the controls) is the one showing the artwork right
     * now. The real cover and the overlay BOTH ask this exact question, so they can never
     * disagree: either the overlay is really drawn, or the real cover stays visible.
     */
    var lastCoverRadius: Float = 0f
    var lastHeaderRadius: Float = 0f
    /** Calibrated screen corner radius (px) used while cover/miniplayer <-> canvas morphs are running. */
    var lastScreenCornerRadius: Float = 0f

    private var cachedWindowShape: WindowClipShape? = null
    private var cachedRoundedRadiusKey: Int = -1
    private var cachedRoundedShape: androidx.compose.foundation.shape.RoundedCornerShape =
        androidx.compose.foundation.shape.RoundedCornerShape(0f)

    /** Returns a cached [WindowClipShape] quantized to 0.5px to cut per-frame allocations during morphs. */
    fun cachedWindowShape(
        left: Float,
        top: Float,
        right: Float,
        bottom: Float,
        radius: Float
    ): Shape {
        val ql = (left * 2f).toInt() / 2f
        val qt = (top * 2f).toInt() / 2f
        val qr = (right * 2f).toInt() / 2f
        val qb = (bottom * 2f).toInt() / 2f
        val qrad = (radius.coerceAtLeast(0f) * 2f).toInt() / 2f
        val prev = cachedWindowShape
        if (prev != null &&
            prev.rect.left == ql && prev.rect.top == qt &&
            prev.rect.right == qr && prev.rect.bottom == qb &&
            prev.radius == qrad
        ) {
            return prev
        }
        val next = WindowClipShape(
            rect = Rect(left = ql, top = qt, right = max(ql, qr), bottom = max(qt, qb)),
            radius = qrad
        )
        cachedWindowShape = next
        return next
    }

    /** Returns a cached RoundedCornerShape quantized to 0.5px to avoid per-frame allocations in wipe layers. */
    fun cachedRoundedShape(radiusPx: Float): Shape {
        val safe = if (radiusPx.isFinite()) radiusPx.coerceAtLeast(0f) else 0f
        if (safe < 0.25f) return RectangleShape
        val key = (safe * 2f).toInt()
        if (key == cachedRoundedRadiusKey) return cachedRoundedShape
        val next = androidx.compose.foundation.shape.RoundedCornerShape(key / 2f)
        cachedRoundedRadiusKey = key
        cachedRoundedShape = next
        return next
    }

    /** Alpha of the real miniplayer cover: hidden strictly while the flying overlay owns it. */
    fun miniCoverAlpha(): Float {
        observeState()
        return if (overlayTakesOver(lyricsProgress(), canvasProgress(), lastCoverRadius, lastHeaderRadius)) 0f else 1f
    }

    private fun overlayTakesOver(
        lyrics: Float,
        canvas: Float,
        coverRadius: Float,
        headerRadius: Float
    ): Boolean {
        if (!overlayActive || !overlayImageReady() || !isMiniInFlight()) return false
        val target = validMiniTarget() ?: return false
        val frame = frameOf(lyrics, canvas, coverRadius, headerRadius, squareFlight = true) ?: return false
        if (!frame.overlayAlpha.isFinite() || frame.overlayAlpha <= 0.01f) return false
        val shift = miniShift().takeIf { it.isFinite() && it > 0f } ?: 0f
        val targetWindow = if (shift != 0f) frame.window.translate(0f, shift) else frame.window
        if (!targetWindow.isFiniteRect() || targetWindow.width <= 0f || targetWindow.height <= 0f) return false
        if (overlayBaseSidePx > 1f) {
            val s = max(targetWindow.width / overlayBaseSidePx, targetWindow.height / overlayBaseSidePx)
            if (!s.isFinite() || s <= 0f || s > MaxHeroScale) return false
        }
        return isNearRoot(targetWindow) && target.isFiniteRect()
    }

    private fun hasMiniMorphCover(
        lyrics: Float,
        canvasWeight: Float,
        headerBounds: Rect?
    ): Boolean =
        // Static covers, Spotify corner/center covers, and Apple Music animated covers all morph
        // directly between the player and the miniplayer.
        canvasWeight <= 0.0005f || canvasIsSeparateVideo || canvasRect() != null || coverRect() != null || headerBounds != null

    /** Alpha of a canvas video that lives *inside* the cover (square canvas). It fades to the
     * static art while the cover flies to the header. Without a header the cover itself fades.
     */
    fun squareCanvasAlpha() =
        if (hasHeader()) (1f - lyricsProgress()).coerceIn(0f, 1f) else 1f

    private fun frameOf(
        lyrics: Float,
        canvasProgress: Float,
        coverRadius: Float,
        headerRadius: Float,
        squareFlight: Boolean = false
    ): Frame? {
        val canvasSlot = canvasRect()
        val headerBounds = headerRect()
        val coverBounds = if (!canvasIsSeparateVideo && canvasProgress >= 0.99f && canvasSlot != null && isMiniInFlight()) {
            canvasSlot
        } else {
            coverRect() ?: canvasSlot ?: headerBounds
        } ?: fallbackStartRect(lyrics, canvasProgress)
            ?: return null
        val canvasBounds = if (canvasProgress > 0f) canvasSlot else null
        val morph = headerBounds != null
        val canvasWeight = if (canvasBounds != null) canvasProgress else 0f

        if (canvasIsSeparateVideo && canvasBounds != null) {
            return separateVideoFrame(
                lyrics = lyrics,
                canvasWeight = canvasWeight,
                coverBounds = coverBounds,
                canvasBounds = canvasBounds,
                headerBounds = headerBounds,
                coverRadius = coverRadius,
                headerRadius = headerRadius,
                squareFlight = squareFlight
            )
        }

        val canvasCorner = if (canvasWeight < 0.9995f || isMiniInFlight()) lastScreenCornerRadius else 0f
        var window = if (canvasBounds != null) lerp(coverBounds, canvasBounds, canvasWeight) else coverBounds
        var radius = lerp(coverRadius, canvasCorner, canvasWeight)

        if (headerBounds != null) {
            window = lerp(window, headerBounds, lyrics)
            if (squareFlight) {
                // Turn the tall bleed window into a square early, so the art never has to be
                // zoomed/cropped to fill a portrait window while it flies.
                val eh = heroSquareEase(lyrics)
                val h = window.height + (window.width - window.height) * eh
                val c = window.center
                window = Rect(c.x - window.width / 2f, c.y - h / 2f, c.x + window.width / 2f, c.y + h / 2f)
            }
            radius = lerp(radius, headerRadius, lyrics)
        }

        // Closing the player: the cover (from the cover slot or the lyrics header) flies on
        // into the miniplayer's cover.
        val mini = safeMini()
        val canMiniMorph = hasMiniMorphCover(lyrics, maxOf(canvasProgress, canvasWeight), headerBounds)
        val miniTarget = if (mini > 0f && canMiniMorph) validMiniTarget() else null
        if (miniTarget != null) {
            // Follows the finger, just a touch behind it, so it stays inside the moving player.
            val ease = mini.pow(0.85f)
            // Point A is where the cover sits on the open player, point B the miniplayer cover,
            // both fixed spots on the screen: fly between them, then remove the sheet's own
            // downward slide, which this node is carried along by.
            val shift = miniShift()
            val flown = lerp(window, miniTarget, ease).translate(0f, -shift)
            // The cover only ever flies down towards the miniplayer. A spot above its own slot on
            // the screen means stale sheet numbers (after the app slept): don't morph then.
            if (flown.top + shift >= window.top - 8f) {
                // Ease a tall bleed window down to a 1:1 square early so the cover overlay and
                // miniplayer handoff are perfectly square with zero aspect-ratio zoom.
                window = if (flown.width > 1f && flown.height > flown.width) {
                    val sq = miniSquareEase(mini)
                    val h = lerp(flown.height, flown.width, sq)
                    val cy = flown.center.y
                    Rect(flown.left, cy - h / 2f, flown.right, cy + h / 2f)
                } else {
                    flown
                }
                radius = lerp(radius, miniRadius(), ease)
            }
        }

        val lyricsHandedOff = morph && lyrics >= HandoffThreshold && headerImageReady()
        val handedOff = lyricsHandedOff && mini <= 0.0005f
        val lyricsCoverAlpha = if (morph && !handedOff) lyricsCoverCrossfade(lyrics) else 0f
        val miniCrossfade = if (miniTarget != null) {
            lerp(1f, miniOverlayCrossfade(mini), canvasWeight)
        } else 0f
        val canvasMiniHidden = miniTarget != null && mini >= MiniCanvasHideThreshold

        return Frame(
            zoom = false,
            window = window,
            radius = radius,
            coverAlpha = when {
                handedOff -> 0f
                miniTarget != null -> maxOf(miniCrossfade, lyricsCoverAlpha)
                morph && canvasWeight > 0.0005f -> maxOf(1f - canvasWeight, lyricsCoverAlpha)
                morph -> 1f
                else -> (1f - canvasWeight) * (1f - lyrics)
            },
            canvasAlpha = when {
                canvasWeight <= 0.0005f -> 0f
                lyricsHandedOff -> 0f
                canvasMiniHidden -> 0f
                else -> 1f
            },
            overlayAlpha = when {
                !isMiniInFlight() -> 0f
                lyricsHandedOff || lyrics >= 0.99f -> 1f
                canvasWeight <= 0.0005f -> 1f
                else -> maxOf(miniCrossfade, lyricsCoverAlpha)
            },
            atRest = lyrics <= 0.0005f && canvasWeight <= 0.0005f && mini <= 0.0005f,
            cover = coverBounds,
            canvas = canvasBounds
        )
    }

    /**
     * Separate-video canvas (Spotify):
     *  - On activation (`lyrics == 0`, `mini == 0`), the still cover slides to the title/artist
     *    corner while the video fades in behind it.
     *  - On miniplayer collapse/expand, the Spotify Canvas stays stationary (does NOT morph to
     *    the miniplayer); the corner cover next to the title morphs directly to/from the miniplayer.
     *  - On lyrics open/close (sheet open), the canvas morphs to/from the lyrics header.
     */
    private fun separateVideoFrame(
        lyrics: Float,
        canvasWeight: Float,
        coverBounds: Rect,
        canvasBounds: Rect,
        headerBounds: Rect?,
        coverRadius: Float,
        headerRadius: Float,
        squareFlight: Boolean = false
    ): Frame {
        val t = maxOf(canvasWeight, lyrics).coerceIn(0f, 1f)
        val morph = headerBounds != null
        val mini = safeMini()
        val miniTarget = if (mini > 0f && hasMiniMorphCover(lyrics, canvasWeight, headerBounds)) validMiniTarget() else null

        if (lyrics <= 0.0005f && miniTarget == null) {
            val window = if (headerBounds != null) lerp(coverBounds, headerBounds, t) else coverBounds
            val radius = if (headerBounds != null) lerp(coverRadius, headerRadius, t) else coverRadius
            val handedOff = morph && t >= HandoffThreshold && headerImageReady()
            return Frame(
                window = window,
                radius = radius,
                coverAlpha = when {
                    handedOff -> 0f
                    morph -> 1f
                    else -> (1f - canvasWeight)
                },
                canvasAlpha = canvasWeight.coerceIn(0f, 1f),
                overlayAlpha = 0f,
                atRest = canvasWeight <= 0.0005f,
                cover = coverBounds,
                canvas = canvasBounds,
                canvasWindow = canvasBounds,
                canvasRadius = if (canvasWeight > 0.0005f && canvasWeight < 0.9995f) {
                    lerp(coverRadius, lastScreenCornerRadius, canvasWeight)
                } else 0f
            )
        }

        val lyricsHandedOff = morph && lyrics >= HandoffThreshold && headerImageReady()
        if (miniTarget != null) {
            // Spotify Canvas never morphs to the miniplayer: the cover next to the title does.
            val startWindow = when {
                headerBounds != null && (canvasWeight > 0.0005f || lyrics > 0.0005f) ->
                    lerp(coverBounds, headerBounds, maxOf(canvasWeight, lyrics).coerceIn(0f, 1f))
                else -> coverBounds
            }
            val startRadius = when {
                headerBounds != null && (canvasWeight > 0.0005f || lyrics > 0.0005f) ->
                    lerp(coverRadius, headerRadius, maxOf(canvasWeight, lyrics).coerceIn(0f, 1f))
                else -> coverRadius
            }
            var flyWindow = startWindow
            var flyRadius = startRadius
            val ease = mini.pow(0.85f)
            val shift = miniShift()
            val flown = lerp(flyWindow, miniTarget, ease).translate(0f, -shift)
            if (flown.top + shift >= flyWindow.top - 8f) {
                flyWindow = if (flown.width > 1f && flown.height > flown.width) {
                    val sq = miniSquareEase(mini)
                    val h = lerp(flown.height, flown.width, sq)
                    val cy = flown.center.y
                    Rect(flown.left, cy - h / 2f, flown.right, cy + h / 2f)
                } else {
                    flown
                }
                flyRadius = lerp(flyRadius, miniRadius(), ease)
            }
            return Frame(
                window = flyWindow,
                radius = flyRadius,
                coverAlpha = if (lyricsHandedOff) 0f else 1f,
                canvasAlpha = if (lyricsHandedOff) 0f else (canvasWeight * (1f - lyrics)).coerceIn(0f, 1f),
                overlayAlpha = if (isMiniInFlight()) 1f else 0f,
                atRest = false,
                cover = coverBounds,
                canvas = canvasBounds,
                canvasWindow = canvasBounds,
                canvasRadius = if (isMiniInFlight()) lastScreenCornerRadius else 0f
            )
        }
 
        val flyWindow = when {
            lyricsHandedOff && headerBounds != null -> headerBounds
            headerBounds != null && lyrics > 0.0005f -> {
                val base = lerp(canvasBounds, headerBounds, lyrics)
                if (squareFlight) {
                    val eh = heroSquareEase(lyrics)
                    val h = base.height + (base.width - base.height) * eh
                    val c = base.center
                    Rect(c.x - base.width / 2f, c.y - h / 2f, c.x + base.width / 2f, c.y + h / 2f)
                } else base
            }
            else -> canvasBounds
        }
        val flyRadius = when {
            lyricsHandedOff && headerBounds != null -> headerRadius
            headerBounds != null && lyrics > 0.0005f -> lerp(0f, headerRadius, lyrics)
            else -> 0f
        }
        return Frame(
            window = flyWindow,
            radius = flyRadius,
            coverAlpha = if (lyricsHandedOff) 0f else (1f - canvasWeight).coerceIn(0f, 1f),
            canvasAlpha = when {
                lyricsHandedOff -> 0f
                lyrics > 0.0005f -> 1f
                else -> canvasWeight.coerceIn(0f, 1f)
            },
            overlayAlpha = 0f,
            atRest = false,
            cover = coverBounds,
            canvas = canvasBounds,
            canvasWindow = flyWindow,
            canvasRadius = flyRadius
        )
    }

    /** Graphics layer block for the static cover (the Thumbnail). */
    fun isZoomMorphing(lyricsProgress: Float, canvasProgress: Float): Boolean =
        morphEnabled && !canvasIsSeparateVideo && lyricsProgress <= 0.001f && safeMini() <= 0.001f &&
            canvasProgress > 0.002f && canvasProgress < 0.998f

    fun applyCoverLayer(
        scope: GraphicsLayerScope,
        lyricsProgress: Float,
        canvasProgress: Float,
        coverRadius: Float,
        headerRadius: Float
    ) {
        observeState()
        if (!morphEnabled && safeMini() <= 0.002f) {
            scope.resetTransform()
            val c = canvasProgress.coerceIn(0f, 1f)
            val l = lyricsProgress.coerceIn(0f, 1f)
            scope.alpha = if (safeMini() >= 0.998f) 0f else ((1f - c) * (1f - l)).coerceIn(0f, 1f)
            return
        }
        if (safeMini() >= 0.998f) {
            // Settled collapsed in the miniplayer: the real miniplayer cover owns the artwork.
            scope.alpha = 0f
            return
        }
        if (lyricsProgress <= 0.002f && canvasProgress <= 0.002f && safeMini() <= 0.002f) {
            // At rest the cover is exactly in its slot. Not depending on any measured rectangle
            // here keeps stale coordinates (after the app was in the background) from leaving
            // the cover stuck in a corner.
            scope.resetTransform()
            scope.alpha = 1f
            return
        }
        val frame = frameOf(lyricsProgress, canvasProgress, coverRadius, headerRadius)
        if (frame == null) {
            // While transitioning to/from the miniplayer, never flash the cover at its full-open slot.
            scope.alpha = if (safeMini() > 0.0005f) 0f else (1f - lyricsProgress).coerceIn(0f, 1f)
            return
        }
        if (overlayTakesOver(lyricsProgress, canvasProgress, coverRadius, headerRadius)) {
            // The overlay (drawn above all controls) takes over while the player closes.
            scope.alpha = 0f
            return
        }

        if (!scope.applyWindow(natural = frame.cover, frame = frame, alpha = frame.coverAlpha, zoomCover = true)) {
            // During miniplayer transitions hide instead of snapping back to the full-open slot.
            scope.resetTransform()
            scope.alpha = if (safeMini() > 0.0005f) 0f else ((1f - canvasProgress) * (1f - lyricsProgress)).coerceIn(0f, 1f)
        }
    }

    /** `true` while the above-everything cover overlay is composed. */
    var overlayActive: Boolean by mutableStateOf(false)

    /** Un-transformed cover slot in root coordinates (for the overlay's layout). */
    fun coverBounds(): Rect? = when {
        canvasIsSeparateVideo -> headerRect() ?: coverRect() ?: canvasRect()
        else -> coverRect() ?: canvasRect() ?: headerRect()
    }

    /**
     * Layer block of the fixed-size overlay cover sitting at (0, 0) outside BottomSheet.
     * Because it never depends on a separate layout/placement feedback loop, it maps directly onto
     * screen-space coordinates on every frame with zero limbo or stale-measurement failure modes.
     */
    fun applyOverlayLayer(
        scope: GraphicsLayerScope,
        lyricsProgress: Float,
        canvasProgress: Float,
        coverRadius: Float,
        headerRadius: Float,
        coverScale: Float = 1f,
        addMiniShift: Boolean = false
    ) {
        observeState()
        if (!overlayTakesOver(lyricsProgress, canvasProgress, coverRadius, headerRadius)) {
            scope.alpha = 0f
            return
        }
        val frame = frameOf(lyricsProgress, canvasProgress, coverRadius, headerRadius, squareFlight = true)
        if (frame == null) {
            scope.alpha = 0f
            return
        }
        val shift = if (addMiniShift) miniShift().takeIf { it.isFinite() && it > 0f } ?: 0f else 0f
        val baseWindow = if (shift != 0f) frame.window.translate(0f, shift) else frame.window
        val safeScale = if (coverScale.isFinite()) coverScale.coerceIn(0.5f, 1.5f) else 1f
        val targetWindow = if (abs(safeScale - 1f) > 0.0005f) {
            val w = baseWindow.width * safeScale
            val h = baseWindow.height * safeScale
            Rect(
                left = baseWindow.center.x - w / 2f,
                top = baseWindow.center.y - h / 2f,
                right = baseWindow.center.x + w / 2f,
                bottom = baseWindow.center.y + h / 2f
            )
        } else baseWindow
        val baseW = scope.size.width
        val baseH = scope.size.height
        if (baseW <= 1f || baseH <= 1f || !baseW.isFinite() || !baseH.isFinite()) {
            scope.alpha = 0f
            return
        }
        val s = max(targetWindow.width / baseW, targetWindow.height / baseH)
        if (!s.isFinite() || s <= 0f || s > MaxHeroScale) {
            scope.alpha = 0f
            return
        }
        val tx = targetWindow.center.x - (baseW * s) / 2f
        val ty = targetWindow.center.y - (baseH * s) / 2f
        if (!tx.isFinite() || !ty.isFinite()) {
            scope.alpha = 0f
            return
        }
        val safeRadius = if (frame.radius.isFinite()) frame.radius.coerceAtLeast(0f) else 0f
        val localLeft = (targetWindow.left - tx) / s
        val localTop = (targetWindow.top - ty) / s
        val localRight = (targetWindow.right - tx) / s
        val localBottom = (targetWindow.bottom - ty) / s
        scope.alpha = if (frame.overlayAlpha.isFinite()) frame.overlayAlpha.coerceIn(0f, 1f) else 0f
        scope.transformOrigin = TransformOrigin(0f, 0f)
        scope.scaleX = s
        scope.scaleY = s
        scope.translationX = tx
        scope.translationY = ty
        scope.clip = true
        scope.shape = cachedWindowShape(
            left = min(localLeft, localRight),
            top = min(localTop, localBottom),
            right = max(localLeft, localRight),
            bottom = max(localTop, localBottom),
            radius = (safeRadius * safeScale) / s
        )
    }

    /** Scale and vertical translation of a layer inside a (cover -> canvas) zoom frame. */
    private fun zoomScaleDy(window: Rect, natural: Rect, forCover: Boolean): Pair<Float, Float> {
        val scale = if (forCover) {
            window.width / natural.width
        } else {
            max(window.width / natural.width, window.height / natural.height)
        }
        // Top aligned: the scaled layer's top edge sits exactly on the window's top edge.
        val dy = window.top - natural.center.y + natural.height * scale / 2f
        return scale to dy
    }

    /**
     * Cover -> canvas morph: one container (same left / top / width for cover and canvas, height
     * growing from the cover's to the canvas') in which the cover zooms in while the canvas is
     * revealed by a soft wipe travelling top to bottom across the WHOLE container height. Returns a
     * DstIn mask for the canvas layer (layer-local coordinates), or `null` when not needed. The
     * cover stays opaque underneath (no see-through dip), so it needs no mask.
     */
    fun zoomFadeBrush(
        size: Size,
        lyricsProgress: Float,
        canvasProgress: Float,
        forCover: Boolean
    ): Brush? = null

    /** Graphics layer block for the wide canvas video. */
    /**
     * Geometry for the Apple Music Bleed entrance: the cover zooms while its top, left, and right
     * edges stay locked to the expanding canvas, and the canvas wipes downward with a soft feather
     * until the full Bleed canvas is visible. Returns `null` for Spotify Canvas, lyrics, collapse,
     * or at rest.
     */
    class BleedZoomWipe(
        val coverRect: Rect,
        val left: Float,
        val top: Float,
        val width: Float,
        val height: Float,
        val radius: Float,
        val wipeScreenY: Float,
        val featherPx: Float,
        val canvasWidth: Float,
        val rootWidth: Float,
        val rootHeight: Float,
        val progress: Float
    )

    fun bleedZoomWipe(
        lyricsProgress: Float,
        canvasProgress: Float,
        coverRadius: Float = lastCoverRadius,
        horizontal: Boolean = false
    ): BleedZoomWipe? {
        if (!morphEnabled || canvasIsSeparateVideo) return null
        if (lyricsProgress > 0.001f || safeMini() > 0.0005f) return null
        val p = canvasProgress.coerceIn(0f, 1f)
        if (p <= 0.0005f || p >= 0.9995f) return null
        val cover = coverRect() ?: return null
        val canvas = canvasRect() ?: return null
        if (!cover.isFiniteRect() || !canvas.isFiniteRect()) return null
        val w = rootWidthPx()
        val h = rootHeightPx()
        if (w <= 1f || h <= 1f) return null

        val radius = lerp(coverRadius, lastScreenCornerRadius, p).coerceAtLeast(0f)
        if (horizontal) {
            // In landscape the full bleed canvas spans the entire viewport (left video + right blur),
            // so expand the morph window from the cover square all the way to (0, 0, w, h) instead
            // of stalling inside the left artwork slot width.
            val cL = lerp(cover.left, 0f, p)
            val cT = lerp(cover.top, 0f, p)
            val cR = lerp(cover.right, w, p)
            val cB = lerp(cover.bottom, h, p)
            return BleedZoomWipe(
                coverRect = cover,
                left = cL,
                top = cT,
                width = (cR - cL).coerceAtLeast(1f),
                height = (cB - cT).coerceAtLeast(1f),
                radius = radius,
                wipeScreenY = 0f,
                featherPx = max(48f, w * 0.08f),
                canvasWidth = canvas.width,
                rootWidth = w,
                rootHeight = h,
                progress = p
            )
        }

        val cL = lerp(cover.left, canvas.left, p)
        val cR = lerp(cover.right, canvas.right, p)
        val cW = (cR - cL).coerceAtLeast(1f)
        val cT = lerp(cover.top, canvas.top, p)
        val cB = lerp(cover.bottom, canvas.bottom, p)
        val featherPx = max(48f, h * 0.10f)
        val wipeE = (p / 0.88f).coerceIn(0f, 1f)
        val wipeScreenY = lerp(cT - featherPx, h + featherPx, wipeE)
        return BleedZoomWipe(
            coverRect = cover,
            left = cL,
            top = cT,
            width = cW,
            height = (cB - cT).coerceAtLeast(1f),
            radius = radius,
            wipeScreenY = wipeScreenY,
            featherPx = featherPx,
            canvasWidth = canvas.width,
            rootWidth = w,
            rootHeight = h,
            progress = p
        )
    }

    fun applyCanvasLayer(
        scope: GraphicsLayerScope,
        lyricsProgress: Float,
        canvasProgress: Float,
        coverRadius: Float,
        headerRadius: Float,
        squareFlight: Boolean = false,
        isStaticCover: Boolean = false
    ) {
        observeState()
        if (!morphEnabled && safeMini() <= 0.002f) {
            scope.resetTransform()
            val c = canvasProgress.coerceIn(0f, 1f)
            val l = lyricsProgress.coerceIn(0f, 1f)
            scope.alpha = if (safeMini() >= 0.998f) 0f else if (c > 0f) (c * (1f - l)).coerceIn(0f, 1f) else 0f
            return
        }
        if (safeMini() >= 0.998f) {
            scope.alpha = 0f
            return
        }
        val frame = frameOf(lyricsProgress, canvasProgress, coverRadius, headerRadius, squareFlight)
        val natural = frame?.canvas
        if (frame == null || natural == null) {
            scope.alpha = if (safeMini() > 0.0005f) 0f else if (canvasProgress > 0f) (1f - lyricsProgress).coerceIn(0f, 1f) else 0f
            return
        }
        val applied = scope.applyWindow(
            natural = natural,
            frame = frame,
            alpha = frame.canvasAlpha,
            window = frame.canvasWindow ?: frame.window,
            radius = frame.canvasWindow?.let { frame.canvasRadius } ?: frame.radius
        )
        if (!applied) {
            scope.resetTransform()
            scope.alpha = if (safeMini() > 0.0005f) 0f else if (canvasProgress > 0f) (1f - lyricsProgress).coerceIn(0f, 1f) else 0f
        }
    }

    /**
     * Layer block for the full-screen Bleed canvas video (whose GL surface draws the live video
     * inside `heroCanvasSlot` at the top and its blurred reflection below). At rest it stays
     * unclipped so the full bleed shows; while morphing to the lyrics header or miniplayer it
     * transforms and clips strictly to the live video region so the video itself morphs cleanly.
     */
    fun applyBleedCanvasLayer(
        scope: GraphicsLayerScope,
        lyricsProgress: Float,
        canvasProgress: Float,
        coverRadius: Float,
        headerRadius: Float,
        baseAlpha: Float
    ) {
        observeState()
        val mini = safeMini()
        val safeBase = if (baseAlpha.isFinite()) baseAlpha.coerceIn(0f, 1f) else 0f
        if (mini >= 0.9995f) {
            scope.alpha = 0f
            return
        }
        if ((!morphEnabled && mini <= 0.0005f) || (lyricsProgress <= 0.0005f && (mini <= 0.0005f || canvasIsSeparateVideo))) {
            val c = canvasProgress.coerceIn(0f, 1f)
            val eased = c * c * (3f - 2f * c)
            val s = if (morphEnabled && canvasIsSeparateVideo) 0.94f + 0.06f * eased else 1f
            scope.transformOrigin = TransformOrigin.Center
            scope.scaleX = s
            scope.scaleY = s
            scope.translationX = 0f
            scope.translationY = 0f
            scope.clip = false
            scope.shape = RectangleShape
            scope.compositingStrategy = CompositingStrategy.Auto
            scope.alpha = if (!morphEnabled) (safeBase * (1f - lyricsProgress)).coerceIn(0f, 1f) else safeBase
            return
        }
        val frame = frameOf(
            lyrics = lyricsProgress,
            canvasProgress = canvasProgress,
            coverRadius = coverRadius,
            headerRadius = headerRadius,
            squareFlight = true
        )
        val natural = frame?.canvas
        if (frame == null || natural == null) {
            scope.transformOrigin = TransformOrigin.Center
            scope.resetTransform()
            scope.compositingStrategy = CompositingStrategy.Auto
            scope.alpha = if (mini >= MiniCanvasHideThreshold) 0f else (safeBase * (1f - lyricsProgress)).coerceIn(0f, 1f)
            return
        }
        val targetWindow = frame.canvasWindow ?: frame.window
        val targetRadius = if (frame.canvasWindow != null) frame.canvasRadius else frame.radius
        // Smoothly transition the clip from the full visible canvas + bleed (0..size) to the
        // target cover rect instead of chopping off the bleed region on frame 1.
        val cropProgress = maxOf(
            smoothstep(lyricsProgress, 0f, LyricsCoverFadeStart),
            smoothstep(mini, 0f, MiniCropFadeEnd)
        )
        val applied = scope.applyFullBleedWindow(
            videoRect = natural,
            alpha = frame.canvasAlpha,
            window = targetWindow,
            radius = targetRadius,
            cropProgress = cropProgress
        )
        if (!applied) {
            scope.transformOrigin = TransformOrigin.Center
            scope.resetTransform()
            scope.compositingStrategy = CompositingStrategy.Auto
            scope.alpha = if (mini >= MiniCanvasHideThreshold) 0f else (safeBase * (1f - lyricsProgress)).coerceIn(0f, 1f)
        }
    }

    private fun GraphicsLayerScope.applyFullBleedWindow(
        videoRect: Rect,
        alpha: Float,
        window: Rect,
        radius: Float,
        cropProgress: Float = 1f
    ): Boolean {
        if (!videoRect.isFiniteRect() || !window.isFiniteRect()) return false
        if (videoRect.width <= 1f || videoRect.height <= 1f) return false
        if (window.width <= 0f || window.height <= 0f) return false
        if (!isNearRoot(window)) return false

        val scale = max(window.width / videoRect.width, window.height / videoRect.height)
        if (!scale.isFinite() || scale <= 0f || scale > MaxHeroScale) return false

        val tx = window.center.x - videoRect.center.x * scale
        val ty = window.center.y - videoRect.center.y * scale
        if (!tx.isFinite() || !ty.isFinite()) return false

        val safeRadius = if (radius.isFinite()) radius.coerceAtLeast(0f) else 0f
        val windowLocalLeft = (window.left - tx) / scale
        val windowLocalTop = (window.top - ty) / scale
        val windowLocalRight = (window.right - tx) / scale
        val windowLocalBottom = (window.bottom - ty) / scale
        val ct = cropProgress.coerceIn(0f, 1f)
        val hasFullSize = size.width > 1f && size.height > 1f && size.width.isFinite() && size.height.isFinite()
        val localLeft = if (hasFullSize) lerp(0f, windowLocalLeft, ct) else windowLocalLeft
        val localTop = if (hasFullSize) lerp(0f, windowLocalTop, ct) else windowLocalTop
        val localRight = if (hasFullSize) lerp(size.width, windowLocalRight, ct) else windowLocalRight
        val localBottom = if (hasFullSize) lerp(size.height, windowLocalBottom, ct) else windowLocalBottom

        this.alpha = if (alpha.isFinite()) alpha.coerceIn(0f, 1f) else 0f
        transformOrigin = TransformOrigin(0f, 0f)
        scaleX = scale
        scaleY = scale
        translationX = tx
        translationY = ty
        compositingStrategy = CompositingStrategy.Auto
        clip = true
        shape = cachedWindowShape(
            left = min(localLeft, localRight),
            top = min(localTop, localBottom),
            right = max(localLeft, localRight),
            bottom = max(localTop, localBottom),
            radius = safeRadius / scale
        )
        return true
    }

    private fun GraphicsLayerScope.resetTransform() {
        scaleX = 1f
        scaleY = 1f
        translationX = 0f
        translationY = 0f
        clip = false
        shape = RectangleShape
    }

    private class Transform(val scale: Float, val dx: Float, val dy: Float)

    /**
     * Scale / translation that carries [natural] onto [window], or `null` when any number is not
     * finite or the result would land nowhere near the screen. Callers then fall back to a safe,
     * untransformed layer instead of drawing the artwork at a garbage position.
     */
    private fun transformFor(
        natural: Rect,
        frame: Frame,
        window: Rect,
        zoomCover: Boolean
    ): Transform? {
        if (!natural.isFiniteRect() || !window.isFiniteRect()) return null
        if (natural.width <= 1f || natural.height <= 1f) return null
        if (window.width <= 0f || window.height <= 0f) return null
        if (!isNearRoot(window)) return null

        // "Cover fill": the layer always covers the whole window, extra content is cropped. This is
        // what keeps a square canvas / cover undistorted while the window changes aspect ratio.
        // In a zoom frame both layers are instead top and width aligned to the same window.
        val scale: Float
        val dy: Float
        if (frame.zoom) {
            val m = zoomScaleDy(window, natural, zoomCover)
            scale = m.first
            dy = m.second
        } else {
            scale = max(window.width / natural.width, window.height / natural.height)
            dy = window.center.y - natural.center.y
        }
        val dx = window.center.x - natural.center.x
        if (!scale.isFinite() || scale <= 0f || scale > MaxHeroScale) return null
        if (!dx.isFinite() || !dy.isFinite()) return null
        return Transform(scale, dx, dy)
    }

    /** Returns `false` (and leaves the layer untouched) when the numbers can't be trusted. */
    private fun GraphicsLayerScope.applyWindow(
        natural: Rect,
        frame: Frame,
        alpha: Float,
        window: Rect = frame.window,
        radius: Float = frame.radius,
        zoomCover: Boolean = false
    ): Boolean {
        val t = transformFor(natural, frame, window, zoomCover) ?: return false
        val scale = t.scale
        val dx = t.dx
        val dy = t.dy
        val safeRadius = if (radius.isFinite()) radius.coerceAtLeast(0f) else 0f

        this.alpha = if (alpha.isFinite()) alpha.coerceIn(0f, 1f) else 0f
        scaleX = scale
        scaleY = scale
        translationX = dx
        translationY = dy

        val isIdentity = abs(scale - 1f) < 0.001f && abs(dx) < 0.5f && abs(dy) < 0.5f
        val needsClip = !(frame.atRest || (isIdentity && safeRadius < 0.5f))

        clip = needsClip
        shape = if (needsClip) {
            // The clip lives in the layer's own (un-scaled) space, so bring the window back into it.
            val centerX = size.width / 2f
            val centerY = size.height / 2f
            val halfWidth = window.width / (2f * scale)
            val localTop = centerY + (window.top - (natural.center.y + dy)) / scale
            val localBottom = centerY + (window.bottom - (natural.center.y + dy)) / scale

            cachedWindowShape(
                left = centerX - halfWidth,
                top = localTop,
                right = centerX + halfWidth,
                bottom = localBottom,
                radius = safeRadius / scale
            )
        } else RectangleShape
        return true
    }

    private class Frame(
        val window: Rect,
        val radius: Float,
        val coverAlpha: Float,
        val canvasAlpha: Float,
        val atRest: Boolean,
        val cover: Rect,
        val canvas: Rect?,
        val canvasWindow: Rect? = null,
        val canvasRadius: Float = 0f,
        val overlayAlpha: Float = 1f,
        val zoom: Boolean = false
    )
}

private fun smoothstep(value: Float, edge0: Float, edge1: Float): Float {
    val t = ((value - edge0) / (edge1 - edge0)).coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}

private fun miniSquareEase(mini: Float): Float =
    smoothstep(mini, 0f, MiniSquareFadeEnd)

private fun miniOverlayCrossfade(mini: Float): Float =
    smoothstep(mini, MiniOverlayFadeStart, MiniOverlayFadeEnd)

private fun lyricsCoverCrossfade(lyrics: Float): Float =
    smoothstep(lyrics, LyricsCoverFadeStart, LyricsCoverFadeEnd)

/** 0 -> 1 over the first ~40% of the lyrics flight (window becomes square / art fits). */
fun heroSquareEase(lyrics: Float): Float {
    val t = (lyrics / 0.4f).coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}

private data class WindowClipShape(
    val rect: Rect,
    val radius: Float
) : Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density
    ) = Outline.Rounded(
        RoundRect(
            rect = rect,
            cornerRadius = CornerRadius(radius.coerceIn(0f, min(rect.width, rect.height) / 2f))
        )
    )
}

private fun lerp(start: Float, stop: Float, fraction: Float) = start + (stop - start) * fraction

private fun Rect.isFiniteRect() =
    left.isFinite() && top.isFinite() && right.isFinite() && bottom.isFinite()

/** No legitimate hero flight scales a layer by more than this. */
private const val MaxHeroScale = 64f

private fun lerp(start: Rect, stop: Rect, fraction: Float) = Rect(
    left = lerp(start.left, stop.left, fraction),
    top = lerp(start.top, stop.top, fraction),
    right = lerp(start.right, stop.right, fraction),
    bottom = lerp(start.bottom, stop.bottom, fraction)
)

/** Marks the node every tracked position is measured against. */
fun Modifier.heroRoot(hero: CoverHeroState) = onGloballyPositioned { hero.onRoot(it) }

/** Marks the (un-transformed) slot the static cover normally lives in. */
fun Modifier.heroCoverSlot(hero: CoverHeroState) = onGloballyPositioned { hero.onCover(it) }

/** Marks the (un-transformed) block the wide canvas normally fills. */
fun Modifier.heroCanvasSlot(hero: CoverHeroState) = onGloballyPositioned { hero.onCanvas(it) }

/** Marks the cover slot to the left of the title / artist while lyrics are open. */
fun Modifier.heroHeaderSlot(hero: CoverHeroState) = onGloballyPositioned { hero.onHeader(it) }

/**
 * The biggest square that fits the available space. A canvas shown in the wide style is cropped
 * (the video zooms to fill) to this square instead of stretching across the whole pane.
 */
internal fun Modifier.fitSquare(): Modifier = layout { measurable, constraints ->
    val side = minOf(constraints.maxWidth, constraints.maxHeight)
    val placeable = measurable.measure(androidx.compose.ui.unit.Constraints.fixed(side, side))
    layout(side, side) { placeable.place(0, 0) }
}
