/*
 * Scrolling logic ported from Mochy Music (ui/player/LyricsScreen.kt + LyricsStagger.kt):
 * follow-playback state machine, fixed-duration eased recenter, far-jump staging and the
 * per-row cascade ("stagger") spring. Mochy has no bounce, so the user-facing knob is
 * `lyricsScrollSpeed`, which scales the recenter duration and the cascade lag.
 */
package app.vitune.android.ui.screens.player.lyricsview

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.pow
import androidx.compose.foundation.interaction.DragInteraction

internal const val RecenterDurationMs = 950
internal const val IdleRecenterDelayMs = 3500L
private const val StaggerLagPerRowMs = 55f
private const val StaggerMaxRows = 9
private const val FarJumpRows = 8
private const val StagingRows = 4

internal val LyricsSmoothRecenterEasing = CubicBezierEasing(0.42f, 0f, 0.16f, 1f)

/** Per-row cascade lag: critically damped in Smooth mode, coupled spring bounce in Accompanist mode. */
@Stable
internal class LyricsStagger {
    private var lag = FloatArray(0)
    private var vel = FloatArray(0)
    private val tick = mutableIntStateOf(0)
    var isAnyLagging by mutableStateOf(false)
        private set
    var anchorRow: Int = 0
    var perRowMs: Float = StaggerLagPerRowMs
    var bounce: Float = 0f
    var speed: Float = 1f
    var maxLagPx: Float = 1200f

    private fun ensure(row: Int) {
        if (row >= lag.size) {
            val nextSize = max(row + 1, max(16, lag.size * 2))
            lag = lag.copyOf(nextSize)
            vel = vel.copyOf(nextSize)
        }
    }

    fun clear() {
        var hadAny = isAnyLagging
        for (i in lag.indices) {
            if (lag[i] != 0f || vel[i] != 0f) {
                lag[i] = 0f
                vel[i] = 0f
                hadAny = true
            }
        }
        if (isAnyLagging) isAnyLagging = false
        if (hadAny) tick.intValue++
    }

    fun holdBack(row: Int, px: Float) {
        if (row < 0) return
        ensure(row)
        lag[row] = (lag[row] + px).coerceIn(-maxLagPx, maxLagPx)
        if (!isAnyLagging && abs(lag[row]) >= 0.3f) isAnyLagging = true
        tick.intValue++
    }

    /** Read from a draw/graphicsLayer lambda so only the layer invalidates. */
    fun lagOf(row: Int): Float {
        tick.intValue
        return if (row in lag.indices) lag[row] else 0f
    }

    suspend fun run() {
        while (true) {
            if (!isAnyLagging) {
                snapshotFlow { isAnyLagging }.first { it }
            }
            var last = 0L
            while (true) {
                val now = androidx.compose.runtime.withFrameNanos { it }
                val dt = if (last == 0L) 0.016f else ((now - last) / 1e9f).coerceIn(0.001f, 0.05f)
                last = now
                var changed = false
                var stillMoving = false
                val activeBounce = bounce.coerceIn(0f, 2f)
                if (activeBounce > 0.01f) {
                    val safeSpeed = speed.coerceIn(0.5f, 2f)
                    val baseStiffness = 100f * safeSpeed * safeSpeed
                    val baseDamping = (12f * (1.6f - 0.6f * activeBounce)).coerceIn(1f, 100f) * safeSpeed
                    val steps = ceil(dt / (1f / 240f)).toInt().coerceAtLeast(1)
                    val step = dt / steps
                    val limit = maxLagPx.coerceAtLeast(1f)
                    repeat(steps) {
                        for (i in lag.lastIndex downTo 0) {
                            val x = lag[i]
                            val v = vel[i]
                            val neighbour = if (i > anchorRow + 1) lag[i - 1] else 0f
                            val target = neighbour * 0.65f
                            if (x == 0f && v == 0f && target == 0f) continue
                            val distance = (i - anchorRow).coerceAtLeast(0)
                            val response = (1f - distance * 0.25f).coerceIn(0.35f, 1f)
                            val stiffness = baseStiffness * response
                            val damping = baseDamping * response.pow(0.3f)
                            val accel = -stiffness * (x - target) - damping * v
                            var nv = v + accel * step
                            var nx = x + nv * step
                            if (abs(nx) > limit) {
                                nx = nx.coerceIn(-limit, limit)
                                nv = 0f
                            }
                            lag[i] = nx
                            vel[i] = nv
                            changed = true
                        }
                    }
                    for (i in lag.indices) {
                        val nx = lag[i]
                        val nv = vel[i]
                        if (nx == 0f && nv == 0f) continue
                        if (abs(nx) < 0.2f && abs(nv) < 1.5f) {
                            lag[i] = 0f
                            vel[i] = 0f
                            changed = true
                        } else {
                            stillMoving = true
                        }
                    }
                } else {
                    for (i in lag.indices) {
                        val x = lag[i]
                        val v = vel[i]
                        if (x == 0f && v == 0f) continue
                        val k = (i - anchorRow).coerceIn(1, StaggerMaxRows)
                        val omega = 1000f / (perRowMs * k)
                        // exact critically damped step
                        val e = exp(-omega * dt)
                        val rawNx = (x + (v + omega * x) * dt) * e
                        val rawNv = (v - omega * (v + omega * x) * dt) * e
                        // Holdback is strictly downward (+px); never overshoot negative and lift a row above resting.
                        val nx = rawNx.coerceAtLeast(0f)
                        val nv = if (rawNx < 0f) 0f else rawNv
                        if (abs(nx) < 0.3f && abs(nv) < 2f) {
                            lag[i] = 0f
                            vel[i] = 0f
                        } else {
                            lag[i] = nx
                            vel[i] = nv
                            stillMoving = true
                        }
                        changed = true
                    }
                }
                if (isAnyLagging != stillMoving) isAnyLagging = stillMoving
                if (changed) tick.intValue++
                if (!stillMoving) break
            }
        }
    }
}

@Stable
internal class MochyScroller(val listState: LazyListState, val stagger: LyricsStagger) {
    var followPlayback by mutableStateOf(true)
        private set
    internal var autoScrolls = 0
        set(value) {
            field = value
            val active = value > 0
            if (isAutoScrolling != active) isAutoScrolling = active
        }
    var isAutoScrolling by mutableStateOf(false)
        private set

    /** True while the user has taken over the list. */
    val isManualScrolling: Boolean get() = !followPlayback

    fun resume() {
        followPlayback = true
    }

    internal fun release() {
        followPlayback = false
    }
}

/**
 * @param targetRow list index that should rest at [restingOffsetPx] (-1 before the first line).
 */
@Composable
internal fun rememberMochyScroller(
    listState: LazyListState,
    targetRow: Int,
    restingOffsetPx: Float,
    speed: Float,
    resetKey: Any?,
    onUserScroll: () -> Unit,
    pauseAutoRecenter: Boolean = false,
    scrollAnimation: app.vitune.android.preferences.PlayerPreferences.LyricsScrollAnimation =
        app.vitune.android.preferences.PlayerPreferences.LyricsScrollAnimation.Smooth,
    accompanistBounce: Float = 1f,
    viewportHeightPx: Float = 1200f,
): MochyScroller {
    val stagger = remember { LyricsStagger() }
    val scroller = remember(listState) { MochyScroller(listState, stagger) }
    val onUser by rememberUpdatedState(onUserScroll)
    val safeSpeed = speed.coerceIn(0.25f, 4f)
    val activeBounce = if (scrollAnimation == app.vitune.android.preferences.PlayerPreferences.LyricsScrollAnimation.Accompanist) {
        accompanistBounce.coerceIn(0f, 2f)
    } else 0f
    stagger.perRowMs = StaggerLagPerRowMs / safeSpeed
    stagger.speed = safeSpeed
    stagger.bounce = activeBounce
    stagger.anchorRow = targetRow.coerceAtLeast(0)
    stagger.maxLagPx = viewportHeightPx.takeIf { it > 0f } ?: 1200f

    LaunchedEffect(scrollAnimation, activeBounce) {
        if (scrollAnimation == app.vitune.android.preferences.PlayerPreferences.LyricsScrollAnimation.Precise ||
            (scrollAnimation == app.vitune.android.preferences.PlayerPreferences.LyricsScrollAnimation.Accompanist && activeBounce <= 0.01f)
        ) {
            stagger.clear()
        }
    }

    LaunchedEffect(stagger) { stagger.run() }

    // User touch/drag immediately hands control to the user from frame 1 (even during startup auto-scroll).
    LaunchedEffect(listState) {
        listState.interactionSource.interactions.collect { interaction ->
            if (interaction is DragInteraction.Start) {
                if (scroller.followPlayback) scroller.release()
                onUser()
            }
        }
    }
    // User drag / fling takes over; our own animated scrolls are reference counted and ignored.
    LaunchedEffect(listState) {
        snapshotFlow { listState.isScrollInProgress }.collect { scrolling ->
            if (scrolling && scroller.autoScrolls == 0) {
                if (scroller.followPlayback) scroller.release()
                onUser()
            }
        }
    }

    // After the user stops touching the list for a while, go back to following playback
    // unless paused (e.g. while selecting lyrics for looping).
    LaunchedEffect(scroller.followPlayback, pauseAutoRecenter) {
        if (!scroller.followPlayback && !pauseAutoRecenter) {
            snapshotFlow { listState.isScrollInProgress }.collectLatest { scrolling ->
                if (!scrolling) {
                    delay(IdleRecenterDelayMs)
                    scroller.resume()
                }
            }
        }
    }

    val latestTargetRow by rememberUpdatedState(targetRow)
    // New song / new lyrics: jump straight to the active line so opening lyrics mid-song never
    // inflates row 0 and then runs a far-jump staging animation while fading in.
    LaunchedEffect(resetKey) {
        stagger.clear()
        scroller.resume()
        scroller.autoScrolls++
        try {
            listState.scrollToItem(latestTargetRow.coerceAtLeast(0), 0)
        } finally {
            scroller.autoScrolls--
        }
    }

    LaunchedEffect(targetRow, scroller.followPlayback, pauseAutoRecenter, restingOffsetPx, safeSpeed, scrollAnimation, activeBounce, resetKey) {
        if (!scroller.followPlayback || pauseAutoRecenter) return@LaunchedEffect
        scroller.autoScrolls++
        try {
            when (scrollAnimation) {
                app.vitune.android.preferences.PlayerPreferences.LyricsScrollAnimation.Precise ->
                    recenterPrecise(listState, targetRow, restingOffsetPx, safeSpeed)
                app.vitune.android.preferences.PlayerPreferences.LyricsScrollAnimation.Accompanist ->
                    recenterAccompanist(listState, stagger, targetRow, restingOffsetPx, safeSpeed, activeBounce)
                app.vitune.android.preferences.PlayerPreferences.LyricsScrollAnimation.Smooth ->
                    recenter(listState, stagger, targetRow, restingOffsetPx, safeSpeed)
            }
        } finally {
            scroller.autoScrolls--
        }
    }
    return scroller
}

internal val LyPlusScrollEasing = CubicBezierEasing(0.41f, 0f, 0.12f, 0.99f)
private const val PreciseScrollDurationMs = 500

internal fun lyricsScrollAnimationSpec(
    speed: Float,
    style: app.vitune.android.preferences.PlayerPreferences.LyricsScrollAnimation,
): androidx.compose.animation.core.AnimationSpec<Float> {
    val safeSpeed = speed.coerceIn(0.5f, 2f)
    return when (style) {
        app.vitune.android.preferences.PlayerPreferences.LyricsScrollAnimation.Smooth ->
            tween((RecenterDurationMs / safeSpeed).toInt(), easing = LyricsSmoothRecenterEasing)
        app.vitune.android.preferences.PlayerPreferences.LyricsScrollAnimation.Precise ->
            tween((PreciseScrollDurationMs / safeSpeed).toInt(), easing = LyPlusScrollEasing)
        app.vitune.android.preferences.PlayerPreferences.LyricsScrollAnimation.Accompanist ->
            tween((RecenterDurationMs / safeSpeed).toInt(), easing = androidx.compose.animation.core.FastOutSlowInEasing)
    }
}

internal fun accompanistScrollChain(
    bounce: Float,
    speed: Float,
): com.mocharealm.accompanist.lyrics.ui.composable.list.LyricsScrollChain? {
    val safeBounce = bounce.coerceIn(0f, 2f)
    if (safeBounce <= 0.01f) return null
    val safeSpeed = speed.coerceIn(0.5f, 2f)
    val baseDamping = (12f * (1.6f - 0.6f * safeBounce)).coerceIn(1f, 100f)
    return com.mocharealm.accompanist.lyrics.ui.composable.list.LyricsScrollChain(
        stiffness = (100f * safeSpeed * safeSpeed).coerceIn(1f, 1000f),
        damping = (baseDamping * safeSpeed).coerceIn(1f, 100f),
    )
}

private suspend fun recenterAccompanist(
    listState: LazyListState,
    stagger: LyricsStagger,
    targetRow: Int,
    restingPx: Float,
    speed: Float,
    bounce: Float,
) {
    val durationMs = (RecenterDurationMs / speed).toInt().coerceIn(150, 4000)
    if (targetRow < 0) {
        if (listState.firstVisibleItemIndex != 0 || listState.firstVisibleItemScrollOffset != 0) {
            listState.animateScrollToItem(0)
        }
        return
    }
    val count = listState.layoutInfo.totalItemsCount
    if (count == 0) return
    val clampedTarget = targetRow.coerceIn(0, count - 1)
    fun visibleTarget() = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.index == clampedTarget }
    if (visibleTarget() == null) {
        listState.animateScrollToItem(clampedTarget, 0)
        return
    }
    val info = listState.layoutInfo
    val item = visibleTarget() ?: return
    val targetOffset = if (info.beforeContentPadding > 0) info.beforeContentPadding.toFloat() else restingPx
    val distance = (item.offset - info.viewportStartOffset) - targetOffset
    if (abs(distance) < 1f) return
    listState.scroll {
        var done = 0f
        animate(
            0f,
            distance,
            animationSpec = tween(durationMs, easing = androidx.compose.animation.core.FastOutSlowInEasing)
        ) { value, _ ->
            val delta = value - done
            done = value
            val consumed = scrollBy(delta)
            if (consumed != 0f && bounce > 0.01f) {
                for (vi in listState.layoutInfo.visibleItemsInfo) {
                    if (vi.index > clampedTarget) stagger.holdBack(vi.index, consumed)
                }
            }
        }
    }
}

private suspend fun recenterPrecise(
    listState: LazyListState,
    targetRow: Int,
    restingPx: Float,
    speed: Float,
) {
    val durationMs = (PreciseScrollDurationMs / speed).toInt().coerceIn(150, 2000)
    if (targetRow < 0) {
        if (listState.firstVisibleItemIndex != 0 || listState.firstVisibleItemScrollOffset != 0) {
            listState.animateScrollToItem(0)
        }
        return
    }
    val count = listState.layoutInfo.totalItemsCount
    if (count == 0) return
    val clampedTarget = targetRow.coerceIn(0, count - 1)
    fun visibleTarget() = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.index == clampedTarget }
    if (visibleTarget() == null) {
        val first = listState.firstVisibleItemIndex
        val direction = if (clampedTarget >= first) 1f else -1f
        val leadPx = direction * (listState.layoutInfo.viewportSize.height * 0.35f)
        listState.scrollToItem(clampedTarget, 0)
        val infoAfter = listState.layoutInfo
        val itemAfter = visibleTarget() ?: return
        val targetOffset = if (infoAfter.beforeContentPadding > 0) infoAfter.beforeContentPadding.toFloat() else restingPx
        val centerOffset = (itemAfter.offset - infoAfter.viewportStartOffset) - targetOffset
        listState.scroll {
            scrollBy(centerOffset - leadPx)
            var done = 0f
            animate(0f, leadPx, animationSpec = tween(durationMs, easing = LyPlusScrollEasing)) { value, _ ->
                val delta = value - done
                done = value
                scrollBy(delta)
            }
        }
        return
    }
    val info = listState.layoutInfo
    val item = visibleTarget() ?: return
    val targetOffset = if (info.beforeContentPadding > 0) info.beforeContentPadding.toFloat() else restingPx
    val distance = (item.offset - info.viewportStartOffset) - targetOffset
    if (abs(distance) < 1f) return
    listState.scroll {
        var done = 0f
        animate(0f, distance, animationSpec = tween(durationMs, easing = LyPlusScrollEasing)) { value, _ ->
            val delta = value - done
            done = value
            scrollBy(delta)
        }
    }
}

private suspend fun recenter(
    listState: LazyListState,
    stagger: LyricsStagger,
    targetRow: Int,
    restingPx: Float,
    speed: Float,
) {
    val durationMs = (RecenterDurationMs / speed).toInt().coerceIn(150, 4000)
    if (targetRow < 0) {
        if (listState.firstVisibleItemIndex != 0 || listState.firstVisibleItemScrollOffset != 0) {
            listState.animateScrollToItem(0)
        }
        return
    }
    fun visibleTarget() = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.index == targetRow }
    if (visibleTarget() == null) {
        val count = listState.layoutInfo.totalItemsCount
        if (count == 0) return
        val first = listState.firstVisibleItemIndex
        if (abs(targetRow - first) > FarJumpRows) {
            val staging = if (targetRow > first) targetRow - StagingRows else targetRow + StagingRows
            listState.scrollToItem(staging.coerceIn(0, count - 1), 0)
        }
        if (visibleTarget() == null) {
            listState.animateScrollToItem(targetRow.coerceIn(0, count - 1), 0)
            return
        }
    }
    val info = listState.layoutInfo
    val item = visibleTarget() ?: return
    val targetOffset = if (info.beforeContentPadding > 0) info.beforeContentPadding.toFloat() else restingPx
    val distance = (item.offset - info.viewportStartOffset) - targetOffset
    if (abs(distance) < 1f) return
    listState.scroll {
        var done = 0f
        animate(0f, distance, animationSpec = tween(durationMs, easing = LyricsSmoothRecenterEasing)) { value, _ ->
            val delta = value - done
            done = value
            val consumed = scrollBy(delta)
            if (consumed > 0f) {
                for (vi in listState.layoutInfo.visibleItemsInfo) {
                    if (vi.index > targetRow) stagger.holdBack(vi.index, consumed)
                }
            }
        }
    }
}
