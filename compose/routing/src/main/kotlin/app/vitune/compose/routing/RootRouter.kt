package app.vitune.compose.routing

import androidx.activity.BackEventCompat
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.SeekableTransitionState
import androidx.compose.animation.core.rememberTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.movableContentOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException

typealias TransitionScope<T> = AnimatedContentTransitionScope<T>
typealias TransitionSpec<T> = TransitionScope<T>.() -> ContentTransform

private val defaultTransitionSpec: TransitionSpec<Route?> = {
    when {
        isStacking -> defaultStacking
        isStill -> defaultStill
        else -> defaultUnstacking
    }
}

@Composable
fun RouteHandler(
    modifier: Modifier = Modifier,
    listenToGlobalEmitter: Boolean = true,
    transitionSpec: TransitionSpec<Route?> = defaultTransitionSpec,
    content: @Composable RouteHandlerScope.() -> Unit
) {
    var child: Route? by rememberSaveable { mutableStateOf(null) }

    RouteHandler(
        child = child,
        setChild = { child = it },
        listenToGlobalEmitter = listenToGlobalEmitter,
        transitionSpec = transitionSpec,
        modifier = modifier,
        content = content
    )
}

interface Router {
    operator fun Route0.invoke()
    operator fun <P0> Route1<P0>.invoke(p0: P0)
    operator fun <P0, P1> Route2<P0, P1>.invoke(p0: P0, p1: P1)
    operator fun <P0, P1, P2> Route3<P0, P1, P2>.invoke(p0: P0, p1: P1, p2: P2)
    operator fun <P0, P1, P2, P3> Route4<P0, P1, P2, P3>.invoke(p0: P0, p1: P1, p2: P2, p3: P3)

    val pop: () -> Unit
    val push: (Route?) -> Unit
}

@Stable
class RootRouter : Router {
    private inline fun route(block: RouteHandlerScope.() -> Unit?) = current?.block() ?: Unit

    var current: RouteHandlerScope? by mutableStateOf(null)

    override val pop = {
        route {
            pop()
        }
    }

    override val push = { route: Route? ->
        route {
            replace(route)
        }
    }

    override operator fun Route0.invoke() = push(this)

    override operator fun <P0> Route1<P0>.invoke(p0: P0) = route {
        args[0] = p0
        push(this@invoke)
    }

    override operator fun <P0, P1> Route2<P0, P1>.invoke(p0: P0, p1: P1) = route {
        args[0] = p0
        args[1] = p1
        push(this@invoke)
    }

    override operator fun <P0, P1, P2> Route3<P0, P1, P2>.invoke(p0: P0, p1: P1, p2: P2) = route {
        args[0] = p0
        args[1] = p1
        args[2] = p2
        push(this@invoke)
    }

    override operator fun <P0, P1, P2, P3> Route4<P0, P1, P2, P3>.invoke(
        p0: P0,
        p1: P1,
        p2: P2,
        p3: P3
    ) = route {
        args[0] = p0
        args[1] = p1
        args[2] = p2
        args[3] = p3
        push(this@invoke)
    }
}

@JvmInline
value class RootRouterOwner internal constructor(val router: RootRouter)

val LocalRouteHandler = compositionLocalOf<RootRouter?> { null }

@Composable
fun ProvideRootRouter(content: @Composable RootRouterOwner.() -> Unit) {
    val currentRouteHandler = LocalRouteHandler.current
    val content = remember { movableContentOf(content) }
    val handler by remember { derivedStateOf { currentRouteHandler ?: RootRouter() } }

    CompositionLocalProvider(LocalRouteHandler provides handler) {
        content(RootRouterOwner(handler))
    }
}

@Composable
private fun RouteHandler(
    child: Route?,
    setChild: (Route?) -> Unit,
    modifier: Modifier = Modifier,
    listenToGlobalEmitter: Boolean = true,
    transitionSpec: TransitionSpec<Route?> = defaultTransitionSpec,
    content: @Composable RouteHandlerScope.() -> Unit
) = ProvideRootRouter {
    val backDispatcher = LocalOnBackPressedDispatcherOwner.current?.onBackPressedDispatcher
    val parameters = rememberSaveable { arrayOfNulls<Any?>(4) }

    if (listenToGlobalEmitter && child == null) {
        OnGlobalRoute { (route, args) ->
            args.forEachIndexed(parameters::set)
            setChild(route)
        }
    }

    var isPredictiveBackActive by remember { mutableStateOf(false) }
    var hasPredictiveSwipe by remember { mutableStateOf(false) }
    var committedFromPredictive by remember { mutableStateOf(false) }
    var predictiveBackProgress by remember { mutableFloatStateOf(0f) }
    var swipeEdgeDirection by remember { mutableFloatStateOf(1f) }

    PredictiveBackHandler(enabled = child != null || isPredictiveBackActive) { progress ->
        isPredictiveBackActive = true
        hasPredictiveSwipe = false
        committedFromPredictive = false
        predictiveBackProgress = 0f

        // CancellationException signals a cancelled predictive back gesture.
        @Suppress("SwallowedException")
        try {
            progress.collect { event ->
                if (!hasPredictiveSwipe) {
                    hasPredictiveSwipe = true
                    swipeEdgeDirection = if (event.swipeEdge == BackEventCompat.EDGE_RIGHT) -1f else 1f
                }
                predictiveBackProgress = event.progress.coerceIn(0f, 1f)
            }
            // Do NOT reset predictiveBackProgress here: resetting it to 0f can emit into
            // snapshotFlow before cancellation and snap the page back to 0%, causing the
            // entire exit animation to replay after release.
            committedFromPredictive = hasPredictiveSwipe
            isPredictiveBackActive = false
            setChild(null)
        } catch (e: CancellationException) {
            committedFromPredictive = false
            isPredictiveBackActive = false
        }
    }

    fun Route?.scope() = RouteHandlerScope(
        child = this,
        args = parameters,
        replace = setChild,
        pop = { backDispatcher?.onBackPressed() },
        root = router
    )

    val transitionState = remember { SeekableTransitionState(child) }

    LaunchedEffect(transitionState, child, isPredictiveBackActive) {
        if (isPredictiveBackActive) {
            snapshotFlow { predictiveBackProgress }
                .collect { fraction ->
                    if (isPredictiveBackActive && transitionState.currentState != null) {
                        transitionState.seekTo(
                            fraction = fraction.coerceIn(0f, 1f),
                            targetState = null
                        )
                    }
                }
        } else if (
            transitionState.currentState != child ||
            transitionState.targetState != child ||
            transitionState.fraction != 0f
        ) {
            if (child == null && committedFromPredictive && transitionState.currentState != null) {
                val currentFraction = if (transitionState.targetState == null) {
                    transitionState.fraction.coerceIn(0f, 1f)
                } else {
                    predictiveBackProgress.coerceIn(0f, 1f)
                }
                if (currentFraction >= 0.98f) {
                    transitionState.snapTo(null)
                } else {
                    val remainingMs = ((1f - currentFraction) * 200f).toInt().coerceIn(50, 200)
                    if (transitionState.targetState != null) {
                        transitionState.seekTo(currentFraction, null)
                    }
                    transitionState.animateTo(
                        targetState = null,
                        animationSpec = tween(
                            durationMillis = remainingMs,
                            easing = FastOutSlowInEasing
                        )
                    )
                }
            } else if (
                child != null &&
                transitionState.currentState == child &&
                transitionState.targetState == null
            ) {
                val startFraction = transitionState.fraction.coerceIn(0f, 1f)
                if (startFraction <= 0.01f) {
                    transitionState.snapTo(child)
                } else {
                    val rewindMs = (startFraction * 180f).toInt().coerceIn(50, 180)
                    val rewindAnim = androidx.compose.animation.core.TargetBasedAnimation(
                        animationSpec = tween(durationMillis = rewindMs, easing = FastOutSlowInEasing),
                        typeConverter = androidx.compose.animation.core.TwoWayConverter(
                            convertToVector = { androidx.compose.animation.core.AnimationVector1D(it) },
                            convertFromVector = { it.value }
                        ),
                        initialValue = startFraction,
                        targetValue = 0f
                    )
                    val startTime = androidx.compose.runtime.withFrameNanos { it }
                    var finished = false
                    while (!finished) {
                        val elapsed = androidx.compose.runtime.withFrameNanos { it } - startTime
                        val value = rewindAnim.getValueFromNanos(elapsed).coerceIn(0f, 1f)
                        transitionState.seekTo(fraction = value, targetState = null)
                        finished = rewindAnim.isFinishedFromNanos(elapsed)
                    }
                    transitionState.snapTo(child)
                }
            } else {
                transitionState.animateTo(child)
            }
        }
    }

    LaunchedEffect(transitionState.currentState, transitionState.targetState, isPredictiveBackActive) {
        if (!isPredictiveBackActive && transitionState.currentState == transitionState.targetState) {
            hasPredictiveSwipe = false
            committedFromPredictive = false
            predictiveBackProgress = 0f
        }
    }

    rememberTransition(
        transitionState = transitionState,
        label = null
    ).AnimatedContent(
        transitionSpec = transitionSpec,
        modifier = modifier
    ) {
        val scope = remember(it) { it.scope() }

        val currentIsPredictive by androidx.compose.runtime.rememberUpdatedState(isPredictiveBackActive)
        androidx.compose.runtime.DisposableEffect(scope) {
            val previous = router.current
            if (scope.child == null && !currentIsPredictive) {
                router.current = scope
            }
            onDispose {
                if (router.current === scope) {
                    router.current = previous
                }
            }
        }
        LaunchedEffect(isPredictiveBackActive, scope) {
            if (!isPredictiveBackActive && scope.child == null) router.current = scope
        }

        if (it != null) {
            Box(
                propagateMinConstraints = true,
                modifier = Modifier.graphicsLayer {
                    val isUnstackingGesture = hasPredictiveSwipe &&
                        transitionState.currentState == it &&
                        transitionState.targetState == null
                    if (isUnstackingGesture) {
                        val p = transitionState.fraction.coerceIn(0f, 1f)
                        if (p > 0.001f) {
                            translationX = swipeEdgeDirection * p * 20.dp.toPx()
                            shape = RoundedCornerShape((p * 28f).dp)
                            clip = true
                        }
                    }
                }
            ) {
                scope.content()
            }
        } else {
            scope.content()
        }
    }
}
