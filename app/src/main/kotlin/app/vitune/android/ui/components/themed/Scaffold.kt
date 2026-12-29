@file:OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)

package app.vitune.android.ui.components.themed

import android.content.res.Configuration
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.AnimatedContentTransitionScope.SlideDirection.Companion.Down
import androidx.compose.animation.AnimatedContentTransitionScope.SlideDirection.Companion.Up
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemGestures
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import app.vitune.android.R
import app.vitune.android.preferences.AppearancePreferences
import app.vitune.android.preferences.PlayerPreferences
import app.vitune.android.preferences.UIStatePreferences
import app.vitune.android.ui.screens.settings.rememberDeviceCornerRadiusDp
import app.vitune.compose.routing.CallbackPredictiveBackHandler
import app.vitune.core.ui.LocalAppearance
import app.vitune.core.ui.LocalIsTelevision
import app.vitune.core.ui.LocalTvMiniPlayerFocusRequester
import app.vitune.core.ui.TvMiniPlayerState
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Shared drawer offset so the collapsed miniplayer and overlay FABs move alongside the main content. */
object DrawerOverlayState {
    private var owner: Any? = null
    private var progressProvider by androidx.compose.runtime.mutableStateOf<(() -> Float)?>(null)
    private var drawerWidthPx by mutableFloatStateOf(0f)
    var translationX by mutableFloatStateOf(0f)
    var scale by mutableFloatStateOf(1f)
    var progress by mutableFloatStateOf(0f)

    fun bind(owner: Any, widthPx: Float, provider: () -> Float) {
        this.owner = owner
        this.drawerWidthPx = widthPx
        this.progressProvider = provider
        val p = provider().coerceIn(0f, 1f)
        this.progress = p
        this.translationX = p * widthPx
        this.scale = 1f - 0.06f * p
    }

    fun update(owner: Any, progress: Float, translationX: Float, scale: Float) {
        this.owner = owner
        this.progress = progress
        this.translationX = translationX
        this.scale = scale
    }

    fun currentProgress(): Float = (progressProvider?.invoke() ?: progress).coerceIn(0f, 1f)

    fun isOpen(): Boolean = currentProgress() > 0.01f

    fun currentTranslationX(): Float {
        val p = currentProgress()
        return if (progressProvider != null) p * drawerWidthPx else translationX
    }

    fun currentScale(): Float = 1f - 0.06f * currentProgress()

    fun reset(owner: Any? = null) {
        if (owner != null && this.owner !== owner) return
        this.owner = null
        this.progressProvider = null
        this.drawerWidthPx = 0f
        translationX = 0f
        scale = 1f
        progress = 0f
    }
}

/** Provided by [Scaffold] when drawer mode is active so [Header] can display a left-aligned menu button. */
val LocalOpenDrawer = compositionLocalOf<(() -> Unit)?> { null }

/** Provided by [Scaffold] in drawer mode on sub-pages (e.g. Settings) so [Header] shows a back button instead of the menu button. */
val LocalDrawerBackAction = compositionLocalOf<(() -> Unit)?> { null }

private val DrawerWidth = 260.dp
private val DrawerSpringSpec = spring<Float>(
    dampingRatio = 0.85f,
    stiffness = Spring.StiffnessMediumLow
)

@Composable
fun Scaffold(
    key: String,
    topIconButtonId: Int,
    onTopIconButtonClick: () -> Unit,
    tabIndex: Int,
    onTabChange: (Int) -> Unit,
    tabColumnContent: TabsBuilder.() -> Unit,
    modifier: Modifier = Modifier,
    tabsEditingTitle: String = stringResource(R.string.tabs),
    focusRailOnBack: Boolean = false,
    overlayContent: (@Composable BoxScope.() -> Unit)? = null,
    backToFirstTab: Boolean = true,
    content: @Composable AnimatedVisibilityScope.(Int) -> Unit
) {
    val (colorPalette) = LocalAppearance.current
    var hiddenTabs by UIStatePreferences.mutableTabStateOf(key)
    var tabOrder by UIStatePreferences.mutableTabOrderStateOf(key)
    val tabs = TabsBuilder.rememberTabs(tabColumnContent)
    val orderedIndices = remember(tabs, tabOrder) { orderedTabIndices(tabs, tabOrder) }
    val firstVisibleTabIndex = orderedIndices.firstOrNull { tabs[it].key !in hiddenTabs }
        ?: orderedIndices.firstOrNull()
        ?: 0
    // Universal back behaviour for every page with tabs: any tab but the first visible goes back
    // to the first visible one, which then does the usual back. (Content only composes for the top route.)
    BackHandler(
        enabled = backToFirstTab && AppearancePreferences.backToQuickPicks &&
            !LocalIsTelevision.current && tabIndex != firstVisibleTabIndex
    ) {
        onTabChange(firstVisibleTabIndex)
    }
    val isLandscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    val drawerMode = AppearancePreferences.drawerMode && !isLandscape
    val railOnRight = AppearancePreferences.navRailOnRight
    val isTelevision = LocalIsTelevision.current
    val tvMini = LocalTvMiniPlayerFocusRequester.current

    if (!drawerMode) {
        SideEffect { DrawerOverlayState.reset() }
        Row(
            modifier = modifier
                .background(colorPalette.background0)
                .fillMaxSize()
        ) {
            if (!railOnRight) NavigationRail(
                topIconButtonId = topIconButtonId,
                onTopIconButtonClick = onTopIconButtonClick,
                tabIndex = tabIndex,
                onTabIndexChange = onTabChange,
                hiddenTabs = hiddenTabs,
                setHiddenTabs = { hiddenTabs = it.toImmutableList() },
                tabOrder = tabOrder,
                setTabOrder = { tabOrder = it.toImmutableList() },
                tabsEditingTitle = tabsEditingTitle,
                focusRailOnBack = focusRailOnBack,
                content = tabColumnContent
            )

            Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                AnimatedContent(
                    modifier = Modifier
                        .fillMaxSize()
                        // Up from the top of any page goes straight to the TV mini player instead of
                        // needing a second press.
                        .focusProperties {
                            exit = { direction ->
                                if (
                                    isTelevision &&
                                    tvMini != null &&
                                    TvMiniPlayerState.attached &&
                                    direction == FocusDirection.Up
                                ) tvMini else FocusRequester.Default
                            }
                        }
                        .focusGroup(),
                    targetState = tabIndex,
                    transitionSpec = { tabSlideTransform() },
                    content = content,
                    label = ""
                )

                overlayContent?.invoke(this)
            }

            if (railOnRight) NavigationRail(
                topIconButtonId = topIconButtonId,
                onTopIconButtonClick = onTopIconButtonClick,
                tabIndex = tabIndex,
                onTabIndexChange = onTabChange,
                hiddenTabs = hiddenTabs,
                setHiddenTabs = { hiddenTabs = it.toImmutableList() },
                tabOrder = tabOrder,
                setTabOrder = { tabOrder = it.toImmutableList() },
                tabsEditingTitle = tabsEditingTitle,
                focusRailOnBack = focusRailOnBack,
                content = tabColumnContent
            )
        }
        return
    }

    val density = LocalDensity.current
    val drawerOnRight = AppearancePreferences.navRailOnRight
    val directionSign = if (drawerOnRight) -1f else 1f
    val drawerWidthPx = with(density) { DrawerWidth.toPx() }
    val parallaxOffsetPx = with(density) { 28.dp.toPx() }
    val scope = rememberCoroutineScope()
    val drawerProgress = remember(key) { Animatable(if (key == "settings") 1f else 0f) }

    val deviceAutoCornerDp = rememberDeviceCornerRadiusDp()
    val targetCornerRadiusDp = when {
        PlayerPreferences.playerCornerRadius >= 0f -> PlayerPreferences.playerCornerRadius
        deviceAutoCornerDp != null -> deviceAutoCornerDp
        else -> 28f
    }

    fun settleDrawer(velocityX: Float = 0f) {
        val dirVelocity = velocityX * directionSign
        val open = when {
            dirVelocity > 600f -> true
            dirVelocity < -600f -> false
            else -> drawerProgress.value > 0.35f
        }
        scope.launch {
            drawerProgress.animateTo(
                targetValue = if (open) 1f else 0f,
                animationSpec = DrawerSpringSpec,
                initialVelocity = dirVelocity / drawerWidthPx
            )
        }
    }

    fun openDrawer() {
        scope.launch {
            drawerProgress.animateTo(1f, DrawerSpringSpec)
        }
    }

    fun closeDrawer() {
        scope.launch {
            drawerProgress.animateTo(0f, DrawerSpringSpec)
        }
    }

    val systemGestures = WindowInsets.systemGestures
    val layoutDirection = LocalLayoutDirection.current
    val fallbackEdgePx = with(density) { 24.dp.toPx() }
    val leftEdgePx = maxOf(systemGestures.getLeft(density, layoutDirection).toFloat(), fallbackEdgePx)
    val rightEdgePx = maxOf(systemGestures.getRight(density, layoutDirection).toFloat(), fallbackEdgePx)
    var dragStartedInSystemGestureEdge by remember { mutableStateOf(false) }
    var pointerReleaseToken by remember { mutableIntStateOf(0) }
    var isPredictiveClosingDrawer by remember { mutableStateOf(false) }
    var drawerBackStartProgress by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(pointerReleaseToken) {
        if (pointerReleaseToken == 0) return@LaunchedEffect
        delay(50L)
        if (!drawerProgress.isRunning &&
            !isPredictiveClosingDrawer &&
            drawerProgress.value > 0.001f &&
            drawerProgress.value < 0.999f
        ) {
            settleDrawer(0f)
        }
    }

    val nestedScrollConnection = remember(drawerWidthPx, directionSign) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                val signedX = available.x * directionSign
                // While drawer is open, dragging toward the drawer edge closes it before passing scroll to children.
                if (source == NestedScrollSource.UserInput && signedX < 0f && drawerProgress.value > 0f) {
                    val delta = signedX / drawerWidthPx
                    val next = (drawerProgress.value + delta).coerceIn(0f, 1f)
                    val consumed = (next - drawerProgress.value) * drawerWidthPx * directionSign
                    scope.launch { drawerProgress.snapTo(next) }
                    return Offset(consumed, 0f)
                }
                return Offset.Zero
            }

            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource
            ): Offset {
                val signedX = available.x * directionSign
                // Only open when the user swipes away from the drawer edge, didn't start in the
                // system back gesture edge, and the content didn't consume the drag.
                if (source == NestedScrollSource.UserInput && signedX > 0f && !dragStartedInSystemGestureEdge) {
                    val delta = signedX / drawerWidthPx
                    val next = (drawerProgress.value + delta).coerceIn(0f, 1f)
                    val used = (next - drawerProgress.value) * drawerWidthPx * directionSign
                    if (used != 0f) {
                        scope.launch { drawerProgress.snapTo(next) }
                        return Offset(used, 0f)
                    }
                }
                return Offset.Zero
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                if (drawerProgress.value > 0f && drawerProgress.value < 1f) {
                    settleDrawer(available.x)
                    return available
                }
                return Velocity.Zero
            }

            override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
                if (drawerProgress.value > 0f && drawerProgress.value < 1f) {
                    settleDrawer(available.x)
                }
                return Velocity.Zero
            }
        }
    }

    val draggableState = rememberDraggableState { delta ->
        if (dragStartedInSystemGestureEdge) return@rememberDraggableState
        val next = (drawerProgress.value + (delta * directionSign) / drawerWidthPx).coerceIn(0f, 1f)
        scope.launch { drawerProgress.snapTo(next) }
    }

    CallbackPredictiveBackHandler(
        enabled = drawerProgress.value > 0.05f || isPredictiveClosingDrawer,
        onStart = {
            drawerBackStartProgress = drawerProgress.value.coerceIn(0f, 1f)
            isPredictiveClosingDrawer = true
        },
        onProgress = { progress ->
            scope.launch {
                drawerProgress.snapTo((drawerBackStartProgress * (1f - progress)).coerceIn(0f, 1f))
            }
        },
        onFinish = {
            isPredictiveClosingDrawer = false
            closeDrawer()
        },
        onCancel = {
            isPredictiveClosingDrawer = false
            scope.launch {
                drawerProgress.animateTo(drawerBackStartProgress.coerceIn(0f, 1f), DrawerSpringSpec)
            }
        }
    )

    val rawProgress = drawerProgress.value.coerceIn(0f, 1f)
    val contentCornerDp = if (rawProgress > 0.001f) targetCornerRadiusDp.dp else 0.dp
    val contentTranslationX = rawProgress * drawerWidthPx * directionSign
    val contentScale = 1f - 0.06f * rawProgress

    val drawerOwner = remember(key) { Any() }
    SideEffect {
        DrawerOverlayState.bind(
            owner = drawerOwner,
            widthPx = drawerWidthPx * directionSign,
            provider = { drawerProgress.value }
        )
    }
    DisposableEffect(drawerOwner) {
        onDispose { DrawerOverlayState.reset(drawerOwner) }
    }

    val backAction = if (topIconButtonId == R.drawable.chevron_back) onTopIconButtonClick else null

    CompositionLocalProvider(
        LocalOpenDrawer provides ::openDrawer,
        LocalDrawerBackAction provides backAction
    ) {
        Box(
            modifier = modifier
                .background(colorPalette.background1)
                .fillMaxSize()
                .pointerInput(leftEdgePx, rightEdgePx) {
                    awaitEachGesture {
                        val down = awaitFirstDown(
                            requireUnconsumed = false,
                            pass = PointerEventPass.Initial
                        )
                        dragStartedInSystemGestureEdge = drawerProgress.value <= 0.01f && (
                            down.position.x <= leftEdgePx ||
                                down.position.x >= size.width - rightEdgePx
                            )
                        try {
                            do {
                                val event = awaitPointerEvent(pass = PointerEventPass.Initial)
                            } while (event.changes.any { it.pressed })
                        } finally {
                            dragStartedInSystemGestureEdge = false
                            pointerReleaseToken++
                        }
                    }
                }
                .nestedScroll(nestedScrollConnection)
                .draggable(
                    orientation = Orientation.Horizontal,
                    state = draggableState,
                    onDragStopped = { velocity ->
                        if (drawerProgress.value > 0.001f && drawerProgress.value < 0.999f) {
                            settleDrawer(velocity)
                        }
                    }
                )
        ) {
            // Drawer options behind the main screen — fade in with subtle parallax as screen slides out.
            if (rawProgress > 0.001f) {
                Box(
                    modifier = Modifier
                        .align(
                            if (drawerOnRight) androidx.compose.ui.Alignment.CenterEnd
                            else androidx.compose.ui.Alignment.CenterStart
                        )
                        .width(DrawerWidth)
                        .fillMaxHeight()
                        .padding(
                            start = if (drawerOnRight) 0.dp else 12.dp,
                            end = if (drawerOnRight) 12.dp else 0.dp
                        )
                        .graphicsLayer {
                            alpha = (rawProgress * 1.25f).coerceIn(0f, 1f)
                            translationX = -parallaxOffsetPx * (1f - rawProgress) * directionSign
                            val s = 0.96f + 0.04f * rawProgress
                            scaleX = s
                            scaleY = s
                        }
                ) {
                    NavigationRail(
                        topIconButtonId = topIconButtonId,
                        onTopIconButtonClick = {
                            if (topIconButtonId != R.drawable.settings) {
                                closeDrawer()
                            }
                            onTopIconButtonClick()
                        },
                        tabIndex = tabIndex,
                        onTabIndexChange = { index ->
                            onTabChange(index)
                            if (AppearancePreferences.drawerCloseAfterChange) {
                                closeDrawer()
                            }
                        },
                        hiddenTabs = hiddenTabs,
                        setHiddenTabs = { hiddenTabs = it.toImmutableList() },
                        tabOrder = tabOrder,
                        setTabOrder = { tabOrder = it.toImmutableList() },
                        tabsEditingTitle = tabsEditingTitle,
                        focusRailOnBack = focusRailOnBack,
                        forceHorizontalLayout = true,
                        content = tabColumnContent
                    )
                }
            }

            // Main screen slides right, rounds to the calibrated screen corner radius, and slightly scales down.
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        translationX = contentTranslationX
                        scaleX = contentScale
                        scaleY = contentScale
                        shape = RoundedCornerShape(contentCornerDp)
                        clip = rawProgress > 0.001f
                        shadowElevation = if (rawProgress > 0.001f) 16.dp.toPx() * rawProgress else 0f
                    }
                    .background(colorPalette.background0)
            ) {
                AnimatedContent(
                    modifier = Modifier
                        .fillMaxSize()
                        .focusProperties {
                            exit = { direction ->
                                if (
                                    isTelevision &&
                                    tvMini != null &&
                                    TvMiniPlayerState.attached &&
                                    direction == FocusDirection.Up
                                ) tvMini else FocusRequester.Default
                            }
                        }
                        .focusGroup(),
                    targetState = tabIndex,
                    transitionSpec = {
                        if (drawerProgress.value > 0.01f) {
                            fadeIn() togetherWith fadeOut()
                        } else {
                            tabSlideTransform()
                        }
                    },
                    content = content,
                    label = ""
                )

                overlayContent?.invoke(this)

                // Subtle dim overlay + tap-to-close while the drawer is open.
                if (rawProgress > 0.01f) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = 0.16f * rawProgress))
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = ::closeDrawer
                            )
                    )
                }
            }
        }
    }
}

private fun AnimatedContentTransitionScope<Int>.tabSlideTransform(): ContentTransform {
    val bottomUp = AppearancePreferences.navVerticalAlignment ==
        AppearancePreferences.NavVerticalAlignment.BottomUp
    val slideDirection = if ((targetState > initialState) != bottomUp) Up else Down
    val animationSpec = spring(
        dampingRatio = 0.9f,
        stiffness = Spring.StiffnessLow,
        visibilityThreshold = IntOffset.VisibilityThreshold
    )

    return ContentTransform(
        targetContentEnter = slideIntoContainer(slideDirection, animationSpec),
        initialContentExit = slideOutOfContainer(slideDirection, animationSpec),
        sizeTransform = null
    )
}
