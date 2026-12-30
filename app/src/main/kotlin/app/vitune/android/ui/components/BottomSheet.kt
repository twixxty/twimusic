package app.vitune.android.ui.components

import app.vitune.android.utils.impactHaptic
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.TargetBasedAnimation
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Indication
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.MutatePriority
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.DragScope
import androidx.compose.foundation.gestures.DraggableState
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.SaverScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.input.pointer.util.addPointerInputChange
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.ui.unit.coerceAtMost
import androidx.compose.ui.unit.coerceIn
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.times
import app.vitune.compose.routing.CallbackPredictiveBackHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * Vertical drag handling for the sheet. A sliding sheet (portrait) only covers the screen where it
 * really is, so the handler sits on the whole sheet; a non sliding one (landscape) fills the screen
 * even when it is just a small bar, so there it is attached to the visible bar / opened sheet only.
 */
private fun sheetDragModifier(
    state: BottomSheetState,
    onDismissState: androidx.compose.runtime.State<(() -> Unit)?>
): Modifier =
    Modifier.pointerInput(state) {
        val velocityTracker = VelocityTracker()

        // A gesture killed by the app going to the background never reports its end, which used to
        // leave the sheet believing a finger was still on it (and its watchdog switched off).
        try {
            detectVerticalDragGestures(
                onDragStart = { state.isUserDragging = true },
                onVerticalDrag = { change, dragAmount ->
                    velocityTracker.addPointerInputChange(change)
                    state.dispatchRawDelta(dragAmount)
                },
                onDragCancel = {
                    state.isUserDragging = false
                    velocityTracker.resetTracking()
                    state.fling(0f, onDismiss = null)
                },
                onDragEnd = {
                    state.isUserDragging = false
                    val velocity = -velocityTracker.calculateVelocity().y
                    velocityTracker.resetTracking()
                    state.fling(velocity, onDismissState.value)
                }
            )
        } finally {
            state.isUserDragging = false
        }
    }

@Composable
fun BottomSheet(
    state: BottomSheetState,
    collapsedContent: @Composable BoxScope.(Modifier) -> Unit,
    modifier: Modifier = Modifier,
    onDismiss: (() -> Unit)? = null,
    indication: Indication? = LocalIndication.current,
    backHandlerEnabled: Boolean = true,
    verticalSlide: Boolean = true,
    settleHaptics: Boolean = false,
    collapsedInteractionEnabled: Boolean = true,
    contentModifier: Modifier = Modifier.fillMaxSize(),
    content: @Composable BoxScope.() -> Unit
) {
    val currentOnDismiss = androidx.compose.runtime.rememberUpdatedState(onDismiss)
    Box(
        modifier = modifier
            .let {
                if (verticalSlide) {
                    it.offset {
                        IntOffset(0, (state.expandedBound - state.value).coerceAtLeast(0.dp).roundToPx())
                    }
                } else it
            }
            .then(
                if (verticalSlide && (collapsedInteractionEnabled || state.value > state.collapsedBound)) {
                    sheetDragModifier(state, currentOnDismiss)
                } else Modifier
            )
    ) {
    // A small tick when the sheet settles open or closed (follows the phone's touch-feedback setting).
    // Only the player sheet vibrates: when it is fully open, and when the miniplayer starts to bounce.
    val sheetHaptics = androidx.compose.ui.platform.LocalView.current
    androidx.compose.runtime.SideEffect {
        state.impactView = if (settleHaptics) sheetHaptics else null
    }
    // Fires the moment the sheet first touches the top, not when its spring has finished settling.
    androidx.compose.runtime.LaunchedEffect(state, settleHaptics) {
        if (!settleHaptics) return@LaunchedEffect
        var atTop = (state.value - state.expandedBound) <= 1.dp
        androidx.compose.runtime.snapshotFlow { (state.value - state.expandedBound) <= 1.dp }
            .collect { nowAtTop ->
                if (nowAtTop && !atTop) sheetHaptics.impactHaptic()
                atTop = nowAtTop
            }
    }

    androidx.compose.runtime.LaunchedEffect(state) {
        while (true) {
            kotlinx.coroutines.delay(700L)
            state.watchdogTick()
        }
    }
    if (state.value > state.collapsedBound) {
        CallbackPredictiveBackHandler(
            enabled = !state.collapsing && backHandlerEnabled,
            onStart = { },
            onProgress = { state.collapse(progress = it) },
            onFinish = { state.collapseSoft() },
            onCancel = { state.expandSoft() }
        )
    }
    if (!state.dismissed) {
        Box(
            modifier = contentModifier
                .offset {
                    if (!verticalSlide && state.progress <= 0.001f) {
                        IntOffset(0, (state.expandedBound + 100.dp).roundToPx())
                    } else {
                        IntOffset.Zero
                    }
                }
                .graphicsLayer {
                    // Cross-fades with the collapsed bar (whose alpha is 1 - progress * 16).
                    alpha = (state.progress * 16f).coerceIn(0f, 1f)
                }
                .then(
                    if (verticalSlide || state.value <= state.collapsedBound || state.progress <= 0.001f) Modifier
                    else sheetDragModifier(state, currentOnDismiss)
                )
        ) {
            content()
        }
    }

    if (!state.expanded && (onDismiss == null || !state.dismissed)) {
        Box(
            modifier = Modifier
                .let { if (!verticalSlide) it.align(androidx.compose.ui.Alignment.BottomCenter) else it }
                .graphicsLayer {
                    alpha = 1f - (state.progress * 16).coerceAtMost(1f)
                }
                .fillMaxWidth()
                .height(state.collapsedBound)
                .then(if (verticalSlide || !collapsedInteractionEnabled) Modifier else sheetDragModifier(state, currentOnDismiss))
        ) {
            collapsedContent(
                Modifier.clickable(
                    enabled = collapsedInteractionEnabled,
                    onClick = {
                        // The player's own "fully open" haptic replaces the generic tap tick.
                        if (settleHaptics) app.vitune.android.utils.HapticGate.suppressTapFor(700L)
                        state.expandSoft()
                    },
                    indication = indication,
                    interactionSource = remember { MutableInteractionSource() }
                )
            )
            if (!collapsedInteractionEnabled) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = {}
                        )
                )
            }
        }
    }
}
}

@Suppress("TooManyFunctions")
@Stable
class BottomSheetState
@Suppress("LongParameterList")
internal constructor(
    private val density: Density,
    initialValue: Dp,
    private val coroutineScope: CoroutineScope,
    private val onAnchorChanged: (Anchor) -> Unit,
    val dismissedBound: Dp,
    initialCollapsedBound: Dp,
    val expandedBound: Dp
) : DraggableState {
    /** Can change while the sheet is collapsed (e.g. the mini player grows to fit a lyric line). */
    var collapsedBound by mutableStateOf(initialCollapsedBound)
        private set

    private val animatable = Animatable(
        initialValue = initialValue,
        typeConverter = Dp.VectorConverter
    )
    private val rawValue by animatable.asState()

    // The impact bounce lives on its own offset, added on top of the sheet position. The sheet
    // itself is already at rest on the bar, so it keeps following the bar while it bounces
    // (the mini player can grow or shrink) and never gets left behind in a dipped state.
    internal var impactView: android.view.View? = null
    private val bounce = Animatable(0.dp, Dp.VectorConverter)
    private val rawBounce by bounce.asState()

    /**
     * The sheet position. While it settles back to its collapsed (or expanded) anchor the spring
     * may dip below the collapsed bound, but never by more than [MaxSheetBounce].
     */
    val value: Dp
        get() {
            val v = rawValue
            val maxBounce = if (app.vitune.android.preferences.PlayerPreferences.miniPlayerBounce) {
                MaxSheetBounce * app.vitune.android.preferences.PlayerPreferences.miniPlayerBounceIntensity.coerceIn(0f, 4f)
            } else 0.dp
            val base = if (animatable.isRunning && animatable.targetValue >= collapsedBound) {
                v.coerceAtLeast(collapsedBound - maxBounce)
            } else v
            return base + rawBounce.coerceIn(-maxBounce, 0.dp)
        }

    /** Sheet position without the settle-bounce dip, so layout insets never bounce down on close. */
    val stableValue: Dp
        get() = if (rawBounce < 0.dp || settlingTo == collapsedBound || (animatable.isRunning && animatable.targetValue >= collapsedBound)) {
            rawValue.coerceAtLeast(collapsedBound)
        } else rawValue

    private val draggableState = DraggableState { delta ->
        coroutineScope.launch {
            val current = value
            if (bounce.value != 0.dp) bounce.snapTo(0.dp)
            animatable.snapTo(current - with(density) { delta.toDp() })
        }
    }

    override suspend fun drag(dragPriority: MutatePriority, block: suspend DragScope.() -> Unit) =
        draggableState.drag(dragPriority, block)

    override fun dispatchRawDelta(delta: Float) = draggableState.dispatchRawDelta(delta)

    val dismissed by derivedStateOf { value <= dismissedBound + 0.1.dp }
    // A little tolerance: the collapsed bound may move a frame ahead of the sheet.
    val collapsed by derivedStateOf { (value - collapsedBound).value.let { it < 16f && it > -16f } }
    val expanded by derivedStateOf { (value - expandedBound).value.let { it > -0.5f && it < 0.5f } }
    val isExpanding: Boolean get() = settlingTo == expandedBound || animatable.targetValue == expandedBound
    val collapsing by derivedStateOf {
        animatable.targetValue == collapsedBound || animatable.targetValue == dismissedBound
    }
    val progress by derivedStateOf {
        val range = (expandedBound - collapsedBound).value
        // collapsed == expanded used to divide by zero, which made the sheet alpha NaN (invisible).
        if (range <= 0f) (if (value == expandedBound) 1f else 0f) else (1f - (expandedBound - value).value / range).coerceAtLeast(0f)
    }

    /** Moves the collapsed bound; a collapsed sheet follows it so the mini player can resize. */
    fun updateCollapsedBound(newBound: Dp) {
        val old = collapsedBound
        if (old == newBound) return
        collapsedBound = newBound
        if (animatable.targetValue == old && !animatable.isRunning) coroutineScope.launch { animatable.snapTo(newBound) }
        else if (animatable.targetValue == old) deferAnimateTo(newBound, spring())
    }

    // Physics: a slightly under-damped spring that inherits the speed of the finger, so letting go
    // of the player carries it (momentum) down to the bar instead of easing to a stop. Damping is
    // high enough that the bar only settles, it does not visibly bounce.
    private fun sheetSpring(distance: Dp = 0.dp, speed: Float = 0f): androidx.compose.animation.core.SpringSpec<Dp> {
        // A harder fling settles faster: the spring gets stiffer with the release speed (px/s)
        // instead of every release taking the same fixed time.
        // Capped low on purpose: a stiff spring makes the bounce so quick (under 100 ms) that it
        // cannot be seen at all. The release speed already enters as the initial velocity.
        val stiffness = 180f + 110f * (speed / 4500f).coerceIn(0f, 1f)
        // Pick the damping so the settle always overshoots by about the same few dp, whatever the
        // travel: from a short pull a fixed damping gave an invisible bounce, from a long one a
        // huge one, which is why only some closes seemed to bounce.
        if (distance <= 0.dp) return spring(dampingRatio = 0.85f, stiffness = stiffness, visibilityThreshold = 0.1.dp)
        val wanted = 6f
        val travel = distance.value.coerceAtLeast(40f)
        val ratio = (wanted / travel).coerceIn(0.01f, 0.22f)
        val ln = kotlin.math.ln(ratio)
        val damping = (-ln / kotlin.math.sqrt(Math.PI.toFloat() * Math.PI.toFloat() + ln * ln))
            .coerceIn(0.6f, 0.9f)
        return spring(dampingRatio = damping, stiffness = stiffness, visibilityThreshold = 0.1.dp)
    }

    private fun deferAnimateTo(
        newValue: Dp,
        spec: AnimationSpec<Dp> = spring(),
        velocity: Float = 0f
    ): kotlinx.coroutines.Job? {
        // One gesture / back press can reach this twice (the sheet's own drag end and the nested
        // scroll fling, or the back handler and the route listener). The second call used to
        // restart the spring from the current spot with no velocity, which wiped out the bounce
        // some of the time. The first call, which has the real velocity, now wins.
        if (!claimSettle(newValue)) return null
        return coroutineScope.launch {
            try {
                if (bounce.value != 0.dp) {
                    val current = value
                    bounce.snapTo(0.dp)
                    animatable.snapTo(current)
                }
                // Velocity comes in px/s (up is positive), the animation runs in dp.
                // A tiny swipe leaves almost no speed, which made the sheet crawl away at an even
                // pace. Always start with a little momentum towards the target so it tumbles:
                // slow at first, then faster as it falls.
                val distance = newValue - animatable.value
                val launch = when {
                    distance < (-20).dp -> velocity.coerceAtMost(-MinSettleSpeed)
                    distance > 20.dp -> velocity.coerceAtLeast(MinSettleSpeed)
                    else -> velocity
                }
                val dpPerSecond = (launch / density.density).dp
                val followsBar = newValue == collapsedBound
                animatable.animateTo(newValue, spec, initialVelocity = dpPerSecond)
                if (followsBar && collapsedBound != newValue) {
                    animatable.animateTo(collapsedBound, spring())
                }
            } finally {
                if (settlingTo == newValue) settlingTo = null
            }
        }
    }

    private var settlingTo: Dp? = null
    private var settlingSince = 0L

    /**
     * For sheets whose open/closed state is owned by someone else (the menu): when nothing is
     * moving the sheet, push it to the anchor that owner wants. The generic watchdog only picks the
     * nearest anchor, which re-opened a half-closed menu that was meant to be gone.
     */
    fun enforce(expandedWanted: Boolean) {
        if (isUserDragging || animatable.isRunning || bounce.isRunning) return
        val target = if (expandedWanted) expandedBound else dismissedBound
        onAnchorChanged(if (expandedWanted) Anchor.Expanded else Anchor.Dismissed)
        if (animatable.value == target) return
        settlingTo = null
        deferAnimateTo(target)
    }

    /** `true` while a finger is on the sheet (set by [sheetDragModifier]). */
    @Volatile
    internal var isUserDragging = false
    private var lastIdleValue: Dp? = null

    private fun isSettleStale() = settlingTo != null &&
        !animatable.isRunning && !bounce.isRunning &&
        android.os.SystemClock.uptimeMillis() - settlingSince > 2_500L

    /**
     * Marks [target] as being settled to. Returns `false` when that is already underway. A claim
     * whose animation is long gone (the coroutine was cancelled before it could clear it) is
     * stale and is taken over: otherwise every later move to [target] was ignored for good and
     * the sheet stayed stuck wherever it was, invisible but still catching touches.
     */
    private fun claimSettle(target: Dp): Boolean {
        if (settlingTo == target && !isSettleStale()) return false
        settlingTo = target
        settlingSince = android.os.SystemClock.uptimeMillis()
        return true
    }

    /**
     * Safety net, called every so often. A sheet that rests between its anchors with nothing
     * moving it (interrupted spring, gesture cancelled mid-way, app resumed after a long pause)
     * is stuck: it is half transparent and eats touches meant for the screen behind it. When it
     * has stayed on the same spot for two checks it is sent to the nearest sensible anchor.
     */
    internal fun watchdogTick() {
        val v = animatable.value
        val busy = isUserDragging || animatable.isRunning || bounce.isRunning ||
            (settlingTo != null && !isSettleStale())
        val atAnchor = v == dismissedBound || v == expandedBound ||
            (v - collapsedBound).value.let { it > -0.5f && it < 0.5f }
        if (busy || atAnchor) {
            lastIdleValue = null
            return
        }
        if (lastIdleValue != v) {
            lastIdleValue = v
            return
        }
        lastIdleValue = null
        deferAnimateTo(nearestAnchor(v))
    }

    private fun nearestAnchor(v: Dp): Dp = when {
        v < collapsedBound -> collapsedBound
        v > expandedBound -> expandedBound
        v > collapsedBound + (expandedBound - collapsedBound) / 2 -> expandedBound
        else -> collapsedBound
    }

    /**
     * Safety net for coming back from the background: no finger from before the pause can still be
     * on the sheet, a half-finished impact bounce is dropped, and a sheet that rests between its
     * anchors is sent to the nearest one right away instead of waiting for the watchdog.
     */
    fun settleAfterResume() {
        isUserDragging = false
        if (animatable.isRunning && !isSettleStale()) return
        settlingTo = null
        lastIdleValue = null
        if (!bounce.isRunning && bounce.value != 0.dp) coroutineScope.launch { bounce.snapTo(0.dp) }
        val v = animatable.value
        val atAnchor = v == dismissedBound || v == expandedBound ||
            (v - collapsedBound).value.let { it > -0.5f && it < 0.5f }
        if (!atAnchor) deferAnimateTo(nearestAnchor(v))
    }

    /**
     * Collapse that never eases out into the bar: the first spring aims below the bar so the sheet
     * is still speeding up when it reaches it, then a loose spring takes over with that speed and
     * bounces. Short drops use the plain spring.
     */
    private fun fall(velocity: Float): kotlinx.coroutines.Job? {
        val target = collapsedBound
        val distance = animatable.value - target
        val bounceEnabled = app.vitune.android.preferences.PlayerPreferences.miniPlayerBounce
        val bounceIntensity = app.vitune.android.preferences.PlayerPreferences.miniPlayerBounceIntensity.coerceIn(0f, 4f)
        if (!bounceEnabled || bounceIntensity <= 0f) {
            return deferAnimateTo(
                target,
                sheetSpring(distance.coerceAtLeast(0.dp), kotlin.math.abs(velocity)),
                velocity
            )
        }
        if (!claimSettle(target)) return null
        return coroutineScope.launch {
            try {
                if (bounce.value != 0.dp) {
                    val current = value
                    bounce.snapTo(0.dp)
                    animatable.snapTo(current)
                }
                val launch = velocity.coerceAtMost(-MinSettleSpeed)
                val fallAnim = TargetBasedAnimation(
                    animationSpec = spring(dampingRatio = 1f, stiffness = 145f, visibilityThreshold = 0.1.dp),
                    typeConverter = Dp.VectorConverter,
                    initialValue = animatable.value,
                    targetValue = target - 36.dp,
                    initialVelocity = (launch / density.density).dp
                )
                val startNanos = withFrameNanos { it }
                var hitVelocity = -120f
                while (true) {
                    val playNanos = withFrameNanos { it - startNanos }
                    val current = fallAnim.getValueFromNanos(playNanos)
                    hitVelocity = fallAnim.getVelocityVectorFromNanos(playNanos).value
                    if (current <= collapsedBound || fallAnim.isFinishedFromNanos(playNanos)) {
                        animatable.snapTo(current.coerceAtMost(collapsedBound))
                        break
                    }
                    animatable.snapTo(current)
                }
                val v = hitVelocity.coerceIn(-150f * bounceIntensity, -40f * bounceIntensity)
                val dip = (animatable.value - collapsedBound).coerceAtMost(0.dp)
                // Park the sheet on the live bar and hand the impact to the bounce offset.
                animatable.snapTo(collapsedBound)
                impactView?.impactHaptic()
                bounce.snapTo(dip)
                bounce.animateTo(
                    0.dp,
                    spring(dampingRatio = 0.65f, stiffness = 340f, visibilityThreshold = 0.1.dp),
                    initialVelocity = v.dp
                )
            } finally {
                if (settlingTo == target) settlingTo = null
            }
        }
    }

    private fun collapse(
        velocity: Float = 0f,
        spec: AnimationSpec<Dp> = sheetSpring(
            distance = (animatable.value - collapsedBound).coerceAtLeast(0.dp),
            speed = kotlin.math.abs(velocity)
        )
    ) {
        onAnchorChanged(Anchor.Collapsed)
        fall(velocity)
    }

    private fun expand(velocity: Float = 0f, spec: AnimationSpec<Dp> = sheetSpring(speed = kotlin.math.abs(velocity))) {
        app.vitune.core.ui.TvKeyGuard.focusMovedWhileHeld()
        onAnchorChanged(Anchor.Expanded)
        deferAnimateTo(expandedBound, spec, velocity)
    }

    private fun dismiss(velocity: Float = 0f, spec: AnimationSpec<Dp> = sheetSpring(speed = kotlin.math.abs(velocity))) {
        onAnchorChanged(Anchor.Dismissed)
        deferAnimateTo(dismissedBound, spec, velocity)
    }

    fun collapse(progress: Float) {
        snapTo(expandedBound - progress * (expandedBound - collapsedBound))
    }

    /**
     * Collapse without a finger (back, taps): a short downward kick makes the settle bounce the
     * same way a release does, even when the sheet has only a little distance left to travel.
     */
    fun collapseSoft() = collapse(
        velocity = if (animatable.value - collapsedBound < 150.dp) -650f else 0f
    )
    fun expandSoft() = expand()
    fun dismissSoft() = dismiss()

    /** Immediately parks a sheet on [collapsedBound] and updates its saved anchor. */
    fun resetToCollapsed() {
        isUserDragging = false
        settlingTo = null
        lastIdleValue = null
        onAnchorChanged(Anchor.Collapsed)
        coroutineScope.launch {
            if (bounce.value != 0.dp) bounce.snapTo(0.dp)
            animatable.snapTo(collapsedBound)
        }
    }

    fun snapTo(value: Dp) = coroutineScope.launch {
        if (bounce.value != 0.dp) bounce.snapTo(0.dp)
        animatable.snapTo(value)
    }

    fun fling(velocity: Float, onDismiss: (() -> Unit)?) = when {
        velocity > 250 -> expand(velocity = velocity)

        velocity < -250 -> {
            // Only a real pull below the bar dismisses. Judging by `value` also counted the impact
            // bounce of a close that just finished, so opening and closing the player in quick
            // succession could dismiss it and wipe the queue.
            if (animatable.value < collapsedBound && !animatable.isRunning && onDismiss != null) {
                dismiss(velocity = velocity)
                onDismiss()
            } else {
                collapse(velocity = velocity)
            }
        }

        else -> {
            val l1 = (collapsedBound - dismissedBound) / 2
            val l2 = (expandedBound - collapsedBound) / 2

            when (value) {
                in dismissedBound..l1 -> {
                    if (onDismiss != null) {
                        dismiss(velocity = velocity)
                        onDismiss()
                    } else {
                        collapse(velocity = velocity)
                    }
                }

                in l1..l2 -> collapse(velocity = velocity)

                in l2..expandedBound -> expand(velocity = velocity)

                // Outside every range (e.g. just above the top or below the bottom after an
                // overshoot) this used to do nothing and leave the sheet stuck mid-way.
                else -> if (value > expandedBound) expand(velocity = velocity) else collapse(velocity = velocity)
            }
        }
    }

    val preUpPostDownNestedScrollConnection
        get() = object : NestedScrollConnection {
            var isTopReached = false

            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (expanded && available.y < 0) isTopReached = false

                return if (isTopReached && available.y < 0 && source == NestedScrollSource.UserInput) {
                    dispatchRawDelta(available.y)
                    available
                } else {
                    Offset.Zero
                }
            }

            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource
            ): Offset {
                if (!isTopReached) isTopReached = consumed.y == 0f && available.y > 0

                return if (isTopReached && source == NestedScrollSource.UserInput) {
                    dispatchRawDelta(available.y)
                    available
                } else {
                    Offset.Zero
                }
            }

            override suspend fun onPreFling(available: Velocity) = if (isTopReached) {
                val velocity = -available.y
                fling(velocity, null)

                available
            } else {
                Velocity.Zero
            }

            override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
                isTopReached = false
                return Velocity.Zero
            }
        }

    @JvmInline
    value class Anchor private constructor(internal val value: Int) {
        companion object {
            val Dismissed = Anchor(value = 0)
            val Collapsed = Anchor(value = 1)
            val Expanded = Anchor(value = 2)
        }

        object Saver : androidx.compose.runtime.saveable.Saver<Anchor, Int> {
            override fun restore(value: Int) = when (value) {
                0 -> Dismissed
                1 -> Collapsed
                2 -> Expanded
                else -> error("Anchor $value does not exist!")
            }

            override fun SaverScope.save(value: Anchor) = value.value
        }
    }
}

@Composable
fun rememberBottomSheetState(
    dismissedBound: Dp,
    expandedBound: Dp,
    key: Any? = Unit,
    collapsedBound: Dp = dismissedBound,
    initialAnchor: BottomSheetState.Anchor = BottomSheetState.Anchor.Dismissed
): BottomSheetState {
    val density = LocalDensity.current
    val coroutineScope = rememberCoroutineScope()

    var previousAnchor by rememberSaveable(stateSaver = BottomSheetState.Anchor.Saver) {
        mutableStateOf(initialAnchor)
    }

    val state = remember(key, dismissedBound, expandedBound, coroutineScope) {
        BottomSheetState(
            density = density,
            onAnchorChanged = { previousAnchor = it },
            coroutineScope = coroutineScope,
            dismissedBound = dismissedBound.coerceAtMost(expandedBound),
            initialCollapsedBound = collapsedBound,
            expandedBound = expandedBound,
            initialValue = when (previousAnchor) {
                BottomSheetState.Anchor.Dismissed -> dismissedBound
                BottomSheetState.Anchor.Collapsed -> collapsedBound
                BottomSheetState.Anchor.Expanded -> expandedBound
                else -> error("Unknown BottomSheet anchor")
            }
        )
    }

    // The collapsed bound can change without rebuilding the sheet (and losing its animation).
    androidx.compose.runtime.SideEffect { state.updateCollapsedBound(collapsedBound) }

    return state
}

/** Furthest the mini player may dip below its resting place while bouncing back. */
internal val MaxSheetBounce = 10.dp

/** Minimum launch speed (px/s) of a settle towards a distant anchor. */
private const val MinSettleSpeed = 450f
