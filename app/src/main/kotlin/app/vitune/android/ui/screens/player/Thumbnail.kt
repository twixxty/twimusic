package app.vitune.android.ui.screens.player

import android.net.Uri
import androidx.compose.animation.AnimatedContent
import androidx.media3.ui.AspectRatioFrameLayout
import app.vitune.android.canvas.BackgroundVideoView
import androidx.compose.animation.AnimatedContentTransitionScope.SlideDirection.Companion.Left
import androidx.compose.animation.AnimatedContentTransitionScope.SlideDirection.Companion.Right
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.SeekableTransitionState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.rememberTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.input.pointer.util.addPointerInputChange
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.common.Timeline
import app.vitune.android.Database
import app.vitune.android.LocalPlayerServiceBinder
import app.vitune.android.R
import app.vitune.android.preferences.AppearancePreferences
import app.vitune.android.utils.getAppIcon
import app.vitune.android.preferences.PlayerPreferences
import app.vitune.android.service.LoginRequiredException
import app.vitune.android.service.PlayableFormatNotFoundException
import app.vitune.android.service.PlayerService
import app.vitune.android.service.RestrictedVideoException
import app.vitune.android.service.UnplayableException
import app.vitune.android.service.VideoIdMismatchException
import app.vitune.android.service.isLocal
import app.vitune.android.ui.modifiers.onSwipe
import app.vitune.android.utils.forceSeekToNext
import app.vitune.android.utils.forceSeekToPrevious
import app.vitune.android.utils.isInPip
import app.vitune.android.utils.thumbnail
import app.vitune.android.utils.windowState
import app.vitune.android.BuildConfig
import app.vitune.android.utils.TrackRecomposition
import app.vitune.core.ui.Dimensions
import app.vitune.core.ui.LocalAppearance
import app.vitune.core.ui.utils.px
import app.vitune.core.ui.utils.songBundle
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.abs
import java.net.UnknownHostException
import java.nio.channels.UnresolvedAddressException

private val ARTWORK_SWIPE_PANE_SPACING = 32.dp
private const val ARTWORK_FLING_VELOCITY_THRESHOLD_PX_PER_SECOND = 500f
private const val ARTWORK_SWIPE_DEFAULT_SENSITIVITY = 50f
private const val ARTWORK_TRACK_CHANGE_TIMEOUT_MS = 3_000L
private const val ARTWORK_HANDOFF_SETTLE_FRAMES = 3

private fun artworkSwipeThresholdPx(travelPx: Float): Float =
    travelPx * (0.42f - ARTWORK_SWIPE_DEFAULT_SENSITIVITY.coerceIn(0f, 100f) * 0.0024f)

@Stable
class CoverSwipeState {
    var isSwiping: Boolean by mutableStateOf(false)
    var isDragging: Boolean by mutableStateOf(false)
    var dragOffsetPx: Float by mutableFloatStateOf(0f)
    val offset = Animatable(0f)
    val displayedOffsetPx: Float
        get() = if (isDragging) dragOffsetPx else offset.value

    // Holds the settled neighbor cover at center (-1 = left pane, 1 = right pane, 0 = none)
    // until playback reports the new window, preventing a flash of the old artwork.
    var holdSide: Int by mutableIntStateOf(0)
    var freezePanes: Boolean by mutableStateOf(false)
    var frozenPrevUri: Uri? by mutableStateOf(null)
    var frozenNextUri: Uri? by mutableStateOf(null)
    var suppressTransitionFromMediaId: String? by mutableStateOf(null)
    var paneWidthPx: Float by mutableFloatStateOf(0f)
    var settleGeneration: Int by mutableIntStateOf(0)
    var settleJob: Job? = null
    var navigationRequested: Boolean = false

    fun reset() {
        settleGeneration += 1
        settleJob?.cancel()
        settleJob = null
        isDragging = false
        isSwiping = false
        dragOffsetPx = 0f
        holdSide = 0
        freezePanes = false
        frozenPrevUri = null
        frozenNextUri = null
        suppressTransitionFromMediaId = null
        navigationRequested = false
    }
}

internal fun resolveSwipeNeighborArtworkUris(
    player: Player?,
    hideExplicit: Boolean = AppearancePreferences.hideExplicit
): Pair<Uri?, Uri?> {
    if (player == null) return null to null
    val mediaItemCount = player.mediaItemCount
    val currentIndex = player.currentMediaItemIndex
    if (mediaItemCount <= 1 || currentIndex !in 0 until mediaItemCount) {
        return null to null
    }
    val prevIndex = if (hideExplicit) {
        var i = currentIndex - 1
        var steps = 0
        while (
            steps < mediaItemCount &&
            (i !in 0 until mediaItemCount ||
                runCatching { player.getMediaItemAt(i).mediaMetadata.extras?.songBundle?.explicit == true }
                    .getOrDefault(false))
        ) {
            i = if (i <= 0) mediaItemCount - 1 else i - 1
            steps++
        }
        i.takeIf { it in 0 until mediaItemCount && it != currentIndex }
    } else {
        if (player.hasPreviousMediaItem()) {
            player.previousMediaItemIndex.takeIf { it != C.INDEX_UNSET }
        } else {
            mediaItemCount - 1
        }
    }
    val nextIndex = if (player.hasNextMediaItem()) {
        player.nextMediaItemIndex.takeIf { it != C.INDEX_UNSET }
    } else {
        0
    }
    val prevUri = prevIndex?.takeIf { it != currentIndex }?.let {
        runCatching { player.getMediaItemAt(it).mediaMetadata.artworkUri }.getOrNull()
    }
    val nextUri = nextIndex?.takeIf { it != currentIndex }?.let {
        runCatching { player.getMediaItemAt(it).mediaMetadata.artworkUri }.getOrNull()
    }
    return prevUri to nextUri
}

@Composable
internal fun Modifier.coverSwipeGesture(
    state: CoverSwipeState,
    binder: PlayerService.Binder?,
    currentWindow: Timeline.Window?,
    enabled: Boolean,
    horizontalEdgePadding: Dp = 0.dp
): Modifier {
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val spacingPx = with(density) { ARTWORK_SWIPE_PANE_SPACING.toPx() }
    val edgePaddingPx = with(density) { horizontalEdgePadding.toPx() }
    val settleSpec = remember {
        spring<Float>(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMedium
        )
    }
    val currentBinder by rememberUpdatedState(binder)
    val currentTrackKey by rememberUpdatedState(currentWindow?.mediaItem?.mediaId)

    fun launchCancelSettle(
        offsetAtCancel: Float,
        generation: Int
    ) {
        state.settleJob = scope.launch {
            try {
                state.offset.snapTo(offsetAtCancel)
                if (state.settleGeneration == generation) state.isDragging = false
                state.offset.animateTo(0f, settleSpec)
            } finally {
                if (state.settleGeneration == generation) {
                    withContext(NonCancellable) {
                        if (state.settleGeneration == generation) {
                            state.offset.snapTo(0f)
                        }
                    }
                    state.isDragging = false
                    state.dragOffsetPx = 0f
                    state.isSwiping = false
                }
            }
        }
    }

    fun launchSettle(
        settleDirection: Int,
        keyAtDragStart: String?,
        activeBinder: PlayerService.Binder,
        prevUriAtRelease: Uri?,
        nextUriAtRelease: Uri?,
        leftUriAtRelease: Uri?,
        rightUriAtRelease: Uri?,
        paneWidth: Float,
        travelPx: Float,
        velocityX: Float,
        gestureOffsetPx: Float
    ) {
        state.navigationRequested = settleDirection != 0
        val generation = ++state.settleGeneration
        state.settleJob = scope.launch {
            try {
                state.offset.snapTo(gestureOffsetPx)
                if (state.settleGeneration == generation) state.isDragging = false
                if (
                    settleDirection == 0 ||
                    currentTrackKey != keyAtDragStart ||
                    activeBinder.listenTogether.isGuestPlaybackLocked == true
                ) {
                    val returnVelocity = velocityX.coerceIn(-paneWidth * 1.5f, paneWidth * 1.5f)
                    state.offset.animateTo(0f, settleSpec, initialVelocity = returnVelocity)
                    return@launch
                }

                val isFromLeft = settleDirection > 0
                val shouldGoPrev = if (isRtl) !isFromLeft else isFromLeft
                val previewUri = if (isFromLeft) leftUriAtRelease else rightUriAtRelease

                state.frozenPrevUri = prevUriAtRelease
                state.frozenNextUri = nextUriAtRelease
                state.freezePanes = true

                if (previewUri == null) {
                    if (
                        currentTrackKey == keyAtDragStart &&
                        activeBinder.listenTogether.isGuestPlaybackLocked != true
                    ) {
                        if (shouldGoPrev) activeBinder.player.forceSeekToPrevious(seekToStart = false)
                        else activeBinder.player.forceSeekToNext()
                    }
                    state.offset.animateTo(0f, settleSpec)
                    return@launch
                }

                val targetVelocity = if (isFromLeft) {
                    velocityX.coerceIn(0f, paneWidth * 1.5f)
                } else {
                    velocityX.coerceIn(-paneWidth * 1.5f, 0f)
                }
                state.offset.animateTo(
                    targetValue = settleDirection * travelPx,
                    animationSpec = settleSpec,
                    initialVelocity = targetVelocity
                )
                if (
                    currentTrackKey == keyAtDragStart &&
                    activeBinder.listenTogether.isGuestPlaybackLocked != true
                ) {
                    state.suppressTransitionFromMediaId = keyAtDragStart
                    state.holdSide = -settleDirection
                    state.offset.snapTo(0f)
                    if (shouldGoPrev) activeBinder.player.forceSeekToPrevious(seekToStart = false)
                    else activeBinder.player.forceSeekToNext()
                    withTimeoutOrNull(ARTWORK_TRACK_CHANGE_TIMEOUT_MS) {
                        snapshotFlow { currentTrackKey }
                            .first { it != keyAtDragStart }
                    }
                    repeat(ARTWORK_HANDOFF_SETTLE_FRAMES) { withFrameNanos { } }
                } else {
                    state.offset.snapTo(0f)
                }
            } finally {
                if (state.settleGeneration == generation) {
                    withContext(NonCancellable) {
                        if (state.settleGeneration == generation) {
                            state.offset.snapTo(0f)
                        }
                    }
                    state.isDragging = false
                    state.dragOffsetPx = 0f
                    state.navigationRequested = false
                    state.holdSide = 0
                    state.freezePanes = false
                    state.frozenPrevUri = null
                    state.frozenNextUri = null
                    state.suppressTransitionFromMediaId = null
                    state.isSwiping = false
                }
            }
        }
    }

    return this.pointerInput(state, enabled, isRtl, spacingPx, edgePaddingPx) {
        if (!enabled) return@pointerInput
        val velocityTracker = VelocityTracker()

        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            val keyAtDragStart = currentTrackKey
            velocityTracker.resetTracking()
            velocityTracker.addPointerInputChange(down)
            var overSlop = 0f
            val drag = awaitHorizontalTouchSlopOrCancellation(down.id) { change, amount ->
                overSlop = amount
                velocityTracker.addPointerInputChange(change)
                change.consume()
            }
            if (drag == null) {
                velocityTracker.resetTracking()
                return@awaitEachGesture
            }
            val activeBinder = currentBinder
            val player = activeBinder?.player
            if (
                player == null ||
                player.mediaItemCount <= 1 ||
                activeBinder.listenTogether.isGuestPlaybackLocked == true ||
                state.navigationRequested
            ) {
                velocityTracker.resetTracking()
                return@awaitEachGesture
            }

            val paneWidth = if (state.paneWidthPx > 1f) {
                state.paneWidthPx
            } else {
                (size.width.toFloat() - 2f * edgePaddingPx).coerceAtLeast(1f)
            }
            val travelPx = paneWidth + spacingPx
            val startOffset = if (state.holdSide != 0) 0f else state.displayedOffsetPx

            state.settleGeneration += 1
            state.settleJob?.cancel()
            state.settleJob = null
            state.navigationRequested = false
            state.holdSide = 0
            state.freezePanes = false
            state.suppressTransitionFromMediaId = null
            state.isSwiping = true
            state.isDragging = true

            var gestureOffsetPx = (startOffset + overSlop).coerceIn(-travelPx, travelPx)
            state.dragOffsetPx = gestureOffsetPx

            val completed = horizontalDrag(drag.id) { change ->
                velocityTracker.addPointerInputChange(change)
                gestureOffsetPx = (gestureOffsetPx + change.positionChange().x)
                    .coerceIn(-travelPx, travelPx)
                state.dragOffsetPx = gestureOffsetPx
                change.consume()
            }

            if (!completed) {
                velocityTracker.resetTracking()
                launchCancelSettle(
                    offsetAtCancel = gestureOffsetPx,
                    generation = state.settleGeneration
                )
                return@awaitEachGesture
            }

            currentEvent.changes.firstOrNull { it.changedToUpIgnoreConsumed() }?.let { release ->
                velocityTracker.addPointerInputChange(release)
            }
            val velocityX = velocityTracker.calculateVelocity().x
            velocityTracker.resetTracking()

            val threshold = artworkSwipeThresholdPx(travelPx)
            val isFling = abs(velocityX) >= ARTWORK_FLING_VELOCITY_THRESHOLD_PX_PER_SECOND
            val settleFromLeft = if (isFling) velocityX > 0f else gestureOffsetPx >= threshold
            val settleFromRight = if (isFling) velocityX < 0f else gestureOffsetPx <= -threshold
            val settleDirection = when {
                settleFromLeft -> 1
                settleFromRight -> -1
                else -> 0
            }

            val (prevUriAtRelease, nextUriAtRelease) = resolveSwipeNeighborArtworkUris(player)
            val leftUriAtRelease = if (isRtl) nextUriAtRelease else prevUriAtRelease
            val rightUriAtRelease = if (isRtl) prevUriAtRelease else nextUriAtRelease

            launchSettle(
                settleDirection = settleDirection,
                keyAtDragStart = keyAtDragStart,
                activeBinder = activeBinder,
                prevUriAtRelease = prevUriAtRelease,
                nextUriAtRelease = nextUriAtRelease,
                leftUriAtRelease = leftUriAtRelease,
                rightUriAtRelease = rightUriAtRelease,
                paneWidth = paneWidth,
                travelPx = travelPx,
                velocityX = velocityX,
                gestureOffsetPx = gestureOffsetPx
            )
        }
    }
}

@Composable
fun Thumbnail(
    isShowingLyrics: Boolean,
    onShowLyrics: (Boolean) -> Unit,
    isShowingStatsForNerds: Boolean,
    onShowStatsForNerds: (Boolean) -> Unit,
    onOpenDialog: () -> Unit,
    likedAt: Long?,
    setLikedAt: (Long?) -> Unit,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop,
    shouldShowSynchronizedLyrics: Boolean = PlayerPreferences.isShowingSynchronizedLyrics,
    setShouldShowSynchronizedLyrics: (Boolean) -> Unit = {
        PlayerPreferences.isShowingSynchronizedLyrics = it
    },
    showLyricsControls: Boolean = true,
    squareCanvasUrl: String? = null,
    isPlaying: Boolean = true,
    // Read in the draw phase only; lets the player fade a square canvas back into the static art
    // while the cover is flying to the lyrics header.
    squareCanvasAlpha: () -> Float = { 1f },
    // Read in the draw phase only; smoothly scales static cover art on pause/loading/seeking.
    coverScale: () -> Float = { 1f },
    // While a wide canvas is covering the screen this cover is only a hidden gesture surface:
    // tapping still opens the lyrics but long press / double tap are left alone.
    isCoverInteractive: Boolean = true,
    allowLyricsTap: Boolean = true,
    onCoverTap: (() -> Unit)? = null,
    coverSwipeState: CoverSwipeState? = null,
    clipSwipeToBounds: Boolean = false,
    attachSwipeGesture: Boolean = true
) {
    if (BuildConfig.DEBUG) {
        TrackRecomposition("Thumbnail")
    }

    val binder = LocalPlayerServiceBinder.current
    val (colorPalette, _, _, thumbnailShape) = LocalAppearance.current
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val density = LocalDensity.current
    val paneSpacingPx = with(density) { ARTWORK_SWIPE_PANE_SPACING.toPx() }
    val artworkSizePx = (Dimensions.thumbnails.player.song - 64.dp).px
    val artworkContext = LocalContext.current

    val (window, error) = windowState()

    val coroutineScope = rememberCoroutineScope()
    val transitionState = remember { SeekableTransitionState(false) }
    val transition = rememberTransition(transitionState)
    val opacity by transition.animateFloat(label = "") { if (it) 1f else 0f }
    val scale by transition.animateFloat(
        label = "",
        transitionSpec = {
            spring(dampingRatio = Spring.DampingRatioLowBouncy)
        }
    ) { if (it) 1f else 0f }
    val isInPip = isInPip()
    val swipeEnabled = coverSwipeState != null && !isInPip && !isShowingStatsForNerds && error == null
    var shuffleModeEnabled by remember(binder?.player) {
        mutableStateOf(binder?.player?.shuffleModeEnabled == true)
    }
    DisposableEffect(binder?.player) {
        val player = binder?.player ?: return@DisposableEffect onDispose { }
        shuffleModeEnabled = player.shuffleModeEnabled
        val listener = object : Player.Listener {
            override fun onShuffleModeEnabledChanged(shuffleModeEnabledValue: Boolean) {
                shuffleModeEnabled = shuffleModeEnabledValue
            }
        }
        player.addListener(listener)
        onDispose { player.removeListener(listener) }
    }
    val hideExplicit = AppearancePreferences.hideExplicit
    val isSwipingNow = coverSwipeState?.isSwiping == true
    val (livePrevUri, liveNextUri) = remember(
        window,
        binder?.player,
        swipeEnabled,
        shuffleModeEnabled,
        hideExplicit,
        isSwipingNow
    ) {
        if (!swipeEnabled) null to null
        else resolveSwipeNeighborArtworkUris(binder?.player, hideExplicit)
    }
    val shownPrevUri = if (coverSwipeState?.freezePanes == true) coverSwipeState.frozenPrevUri else livePrevUri
    val shownNextUri = if (coverSwipeState?.freezePanes == true) coverSwipeState.frozenNextUri else liveNextUri
    val leftPaneUri = if (isRtl) shownNextUri else shownPrevUri
    val rightPaneUri = if (isRtl) shownPrevUri else shownNextUri
    val fallbackLogoRes = AppearancePreferences.appLogo.iconDrawableRes

    val containerModifier = modifier
        .then(if (clipSwipeToBounds) Modifier.clipToBounds() else Modifier)
        .then(
            if (coverSwipeState != null) {
                Modifier.onSizeChanged { coverSwipeState.paneWidthPx = it.width.toFloat() }
            } else Modifier
        )
        .then(
            when {
                coverSwipeState != null && attachSwipeGesture -> Modifier.coverSwipeGesture(
                    state = coverSwipeState,
                    binder = binder,
                    currentWindow = window,
                    enabled = swipeEnabled
                )
                coverSwipeState == null && !isInPip -> Modifier.onSwipe(
                    onSwipeLeft = {
                        if (binder?.listenTogether?.isGuestPlaybackLocked != true) {
                            binder?.player?.forceSeekToNext()
                        }
                    },
                    onSwipeRight = {
                        if (binder?.listenTogether?.isGuestPlaybackLocked != true) {
                            binder?.player?.forceSeekToPrevious(seekToStart = false)
                        }
                    }
                )
                else -> Modifier
            }
        )

    @Composable
    fun NeighborArtworkPane(
        uri: Uri?,
        side: Int
    ) {
        if (coverSwipeState == null || uri == null) return
        val request = remember(uri, artworkSizePx) {
            ImageRequest.Builder(artworkContext)
                .data(uri.thumbnail(artworkSizePx))
                .size(artworkSizePx)
                .build()
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .graphicsLayer {
                    val s = if (isInPip) 1f else coverScale()
                    scaleX = s
                    scaleY = s
                    val displayed = coverSwipeState.displayedOffsetPx
                    val held = coverSwipeState.holdSide == side
                    val paneWidth = if (coverSwipeState.paneWidthPx > 1f) {
                        coverSwipeState.paneWidthPx
                    } else {
                        size.width.coerceAtLeast(1f)
                    }
                    val travelPx = paneWidth + paneSpacingPx
                    translationX = if (held) 0f else displayed + side * travelPx
                    val visible = held || abs(displayed) > 0.5f
                    alpha = if (visible) 1f else 0f
                }
                .clip(thumbnailShape)
                .background(colorPalette.background0)
                .shadow(
                    elevation = 8.dp,
                    shape = thumbnailShape,
                    clip = false
                )
        ) {
            AsyncImage(
                model = request,
                placeholder = painterResource(id = fallbackLogoRes),
                error = painterResource(id = fallbackLogoRes),
                contentDescription = null,
                contentScale = contentScale,
                modifier = Modifier
                    .fillMaxSize()
                    .background(colorPalette.background0)
            )
        }
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = containerModifier
    ) {
        AnimatedContent(
            targetState = window,
            transitionSpec = {
                val duration = 500
                val initial = initialState
                val target = targetState

                if (
                    coverSwipeState != null &&
                    initial != null &&
                    target != null &&
                    (coverSwipeState.holdSide != 0 ||
                        coverSwipeState.suppressTransitionFromMediaId == initial.mediaItem.mediaId)
                ) {
                    return@AnimatedContent ContentTransform(
                        targetContentEnter = EnterTransition.None,
                        initialContentExit = ExitTransition.None,
                        sizeTransform = null
                    )
                }

                if (initial == null || target == null) return@AnimatedContent ContentTransform(
                    targetContentEnter = fadeIn(tween(duration)),
                    initialContentExit = fadeOut(tween(duration)),
                    sizeTransform = null
                )

                val sizeTransform = SizeTransform(clip = false) { _, _ ->
                    tween(durationMillis = duration, delayMillis = duration)
                }

                val direction = if (target.firstPeriodIndex < initial.firstPeriodIndex) Right else Left

                ContentTransform(
                    targetContentEnter = slideIntoContainer(direction, tween(duration)) +
                        fadeIn(tween(duration)) +
                        scaleIn(tween(duration), 0.85f),
                    initialContentExit = slideOutOfContainer(direction, tween(duration)) +
                        fadeOut(tween(duration)) +
                        scaleOut(tween(duration), 0.85f),
                    sizeTransform = sizeTransform
                )
            },
            modifier = (if (isInPip) Modifier.fillMaxSize() else Modifier.fillMaxWidth())
                .graphicsLayer {
                    translationX = coverSwipeState?.displayedOffsetPx ?: 0f
                },
            contentAlignment = Alignment.Center,
            label = ""
        ) { currentWindow ->
            val shadowElevation by animateDpAsState(
                targetValue = if (window == currentWindow) 8.dp else 0.dp,
                animationSpec = tween(
                    durationMillis = 500,
                    easing = LinearEasing
                ),
                label = ""
            )
            if (currentWindow != null) {
                val artworkUri = currentWindow.mediaItem.mediaMetadata.artworkUri
                    ?: binder?.player?.currentMediaItem?.mediaMetadata?.artworkUri
                    ?: binder?.player?.mediaMetadata?.artworkUri

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(1f)
                        .graphicsLayer {
                            val s = if (isInPip || error != null) 1f else coverScale()
                            scaleX = s
                            scaleY = s
                        }
                        .clip(if (isInPip) RectangleShape else thumbnailShape)
                        .background(colorPalette.background0)
                        .shadow(
                            elevation = shadowElevation,
                            shape = thumbnailShape,
                            clip = false
                        )
                ) {
                    androidx.compose.animation.AnimatedVisibility(
                        visible = !isShowingStatsForNerds && error == null,
                        enter = fadeIn(tween(300)),
                        exit = fadeOut(tween(300))
                    ) {
                        Box(modifier = Modifier.fillMaxSize()) {
                            // A fixed request size: with the layout-derived default the size changes while
                            // the cover flies to the lyrics header, which asked Coil for the artwork
                            // again (placeholder flash) the first time, until that size was cached.
                            val artworkRequest = remember(artworkUri, artworkSizePx) {
                                ImageRequest.Builder(artworkContext)
                                    .data(artworkUri?.thumbnail(artworkSizePx))
                                    .size(artworkSizePx)
                                    .build()
                            }
                            AsyncImage(
                                model = artworkRequest,
                                placeholder = painterResource(id = fallbackLogoRes),
                                error = painterResource(id = fallbackLogoRes),
                                contentDescription = null,
                                contentScale = contentScale,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(colorPalette.background0)
                            )

                            if (!squareCanvasUrl.isNullOrBlank()) {
                                val isTv = app.vitune.core.ui.LocalIsTelevision.current
                                BackgroundVideoView(
                                    videoUrl = squareCanvasUrl,
                                    isPlaying = isPlaying,
                                    resizeMode = AspectRatioFrameLayout.RESIZE_MODE_ZOOM,
                                    useSurfaceView = isTv,
                                    surfaceVisible = squareCanvasAlpha() > 0.01f,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .graphicsLayer { alpha = squareCanvasAlpha() }
                                )
                            }

                            if (!isShowingLyrics || onCoverTap != null) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .pointerInput(isCoverInteractive, onCoverTap, allowLyricsTap) {
                                            detectTapGestures(
                                                onTap = if (onCoverTap != null) {
                                                    { onCoverTap() }
                                                } else if (allowLyricsTap) {
                                                    { onShowLyrics(true) }
                                                } else null,
                                                onLongPress = if (isCoverInteractive) {
                                                    { onShowStatsForNerds(true) }
                                                } else null,
                                                onDoubleTap = if (isCoverInteractive) {
                                                    {
                                                        if (likedAt == null) setLikedAt(System.currentTimeMillis())

                                                        coroutineScope.launch {
                                                            val spec = tween<Float>(durationMillis = 500)
                                                            transitionState.animateTo(true, spec)
                                                            transitionState.animateTo(false, spec)
                                                        }
                                                    }
                                                } else null
                                            )
                                        }
                                )
                            }
                        }
                    }

                    StatsForNerds(
                        mediaId = currentWindow.mediaItem.mediaId,
                        isDisplayed = isShowingStatsForNerds && error == null,
                        onDismiss = { onShowStatsForNerds(false) },
                        modifier = Modifier.fillMaxSize()
                    )

                    Image(
                        painter = painterResource(getAppIcon(R.drawable.heart)),
                        contentDescription = null,
                        colorFilter = ColorFilter.tint(colorPalette.accent),
                        modifier = Modifier
                            .fillMaxSize(0.5f)
                            .aspectRatio(1f)
                            .align(Alignment.Center)
                            .graphicsLayer(
                                scaleX = scale,
                                scaleY = scale,
                                alpha = opacity,
                                shadowElevation = 8.dp.px.toFloat()
                            )
                    )

                    PlaybackError(
                        isDisplayed = error != null,
                        messageProvider = {
                            if (currentWindow.mediaItem.isLocal) stringResource(R.string.error_local_music_deleted)
                            else playbackErrorMessage(error)
                        },
                        onDismiss = { binder?.player?.prepare() },
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
        }

        if (swipeEnabled) {
            NeighborArtworkPane(uri = leftPaneUri, side = -1)
            NeighborArtworkPane(uri = rightPaneUri, side = 1)
        }
    }
}
