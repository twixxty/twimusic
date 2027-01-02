package app.vitune.android.ui.screens.player

import android.text.format.Formatter
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.runtime.collectAsState
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import app.vitune.android.Database
import app.vitune.android.R
import app.vitune.android.models.Format
import app.vitune.android.models.Info
import app.vitune.android.models.ui.UiMedia
import app.vitune.android.preferences.PlayerPreferences
import app.vitune.android.service.PlayerService
import app.vitune.android.ui.components.FadingRow
import app.vitune.android.ui.components.LocalMenuState
import app.vitune.android.ui.components.PlayerScrubState
import app.vitune.android.ui.components.SeekBar
import app.vitune.android.ui.components.themed.SecondaryTextButton
import app.vitune.android.ui.screens.albumRoute
import app.vitune.android.ui.screens.artistRoute
import app.vitune.android.utils.bold
import app.vitune.android.utils.color
import app.vitune.android.utils.forceSeekToNext
import app.vitune.android.utils.forceSeekToPrevious
import app.vitune.android.utils.formatAsDuration
import app.vitune.android.utils.getAppIcon
import app.vitune.android.utils.medium
import app.vitune.android.utils.secondary
import app.vitune.android.utils.semiBold
import app.vitune.android.utils.shuffleQueue
import app.vitune.android.utils.thumbnail
import app.vitune.android.ui.theme.LocalIsExpressiveTheme
import app.vitune.core.ui.Dimensions
import app.vitune.core.ui.LocalAppearance
import app.vitune.core.ui.LocalIsTelevision
import app.vitune.core.ui.LocalTvMiniPlayerFocusRequester
import app.vitune.core.ui.applyTvFocusHighlight
import app.vitune.core.ui.collapsedPlayerProgressBar
import app.vitune.core.ui.favoritesIcon
import app.vitune.core.ui.utils.px
import app.vitune.core.ui.utils.roundedShape
import coil3.compose.AsyncImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.withContext
import kotlinx.coroutines.yield
import kotlin.math.absoluteValue
import kotlin.math.roundToInt

@Composable
internal fun TvTopMiniPlayer(
    binder: PlayerService.Binder,
    mediaItem: MediaItem,
    position: Long,
    duration: Long,
    shouldBePlaying: Boolean,
    likedAt: Long?,
    onToggleLike: () -> Unit,
    progress: Float,
    topInset: Dp,
    onExpand: () -> Unit,
    modifier: Modifier = Modifier
) {
    val (colorPalette, typography) = LocalAppearance.current
    val tvFocusRequester = LocalTvMiniPlayerFocusRequester.current
    val barAlpha = (1f - progress * 3.5f).coerceIn(0f, 1f)
    if (barAlpha <= 0.001f) return

    val metadata = mediaItem.mediaMetadata
    val isGuest by binder.listenTogether.guestPlaybackLocked.collectAsState()
    val pillShape = RoundedCornerShape(16.dp)
    val cardColor = if (colorPalette.isDark) {
        lerpColor(colorPalette.background1, colorPalette.background2, 0.45f)
    } else {
        lerpColor(colorPalette.background0, colorPalette.background1, 0.72f)
    }
    var rawHasFocus by remember { mutableStateOf(false) }
    var isMiniPlayerFocused by remember { mutableStateOf(false) }
    LaunchedEffect(rawHasFocus) {
        if (rawHasFocus) {
            isMiniPlayerFocused = true
        } else {
            delay(80L)
            isMiniPlayerFocused = false
        }
    }
    val animatedMaxWidth by animateDpAsState(
        targetValue = if (isMiniPlayerFocused && !isGuest) 480.dp else 340.dp,
        animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
        label = "tvMiniPlayerMaxWidth"
    )

    androidx.compose.runtime.DisposableEffect(Unit) {
        app.vitune.core.ui.TvMiniPlayerState.attached = true
        onDispose { app.vitune.core.ui.TvMiniPlayerState.attached = false }
    }

    // The side buttons stay composed (just collapsed to nothing) so left / right from the title
    // can always reach them; when they only existed while focused the first press missed them
    // and the focus jumped to the navigation rail instead.
    val sideButtonsOpen = isMiniPlayerFocused && !isGuest
    val sideWidth by animateDpAsState(
        targetValue = if (sideButtonsOpen) 74.dp else 0.dp,
        animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
        label = "tvMiniPlayerSideWidth"
    )
    val prevRequester = remember { androidx.compose.ui.focus.FocusRequester() }
    val likeRequester = remember { androidx.compose.ui.focus.FocusRequester() }
    val playRequester = remember { androidx.compose.ui.focus.FocusRequester() }
    val nextRequester = remember { androidx.compose.ui.focus.FocusRequester() }

    Box(
        contentAlignment = Alignment.TopCenter,
        modifier = modifier
            .fillMaxWidth()
            .padding(
                start = if (app.vitune.android.preferences.AppearancePreferences.navRailOnRight) 24.dp
                else Dimensions.navigationRail.widthLandscape + 16.dp,
                end = if (app.vitune.android.preferences.AppearancePreferences.navRailOnRight)
                    Dimensions.navigationRail.widthLandscape + 16.dp
                else 24.dp,
                top = topInset + 10.dp
            )
            .graphicsLayer { alpha = barAlpha }
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .onFocusChanged { rawHasFocus = it.hasFocus }
                .widthIn(min = 240.dp, max = animatedMaxWidth)
                .height(Dimensions.items.tvCollapsedPlayerHeight)
                .clip(pillShape)
                .background(cardColor)
                .border(1.dp, colorPalette.textDisabled.copy(alpha = 0.25f), pillShape)
                .drawBehind {
                    val fraction = if (duration > 0L) (position.toFloat() / duration.absoluteValue).coerceIn(0f, 1f) else 0f
                    drawRect(
                        color = colorPalette.collapsedPlayerProgressBar,
                        topLeft = Offset(0f, size.height - 3.dp.toPx()),
                        size = Size(width = size.width * fraction, height = 3.dp.toPx())
                    )
                    drawRect(
                        color = colorPalette.accent.copy(alpha = 0.75f),
                        topLeft = Offset(0f, size.height - 3.dp.toPx()),
                        size = Size(width = size.width * fraction, height = 3.dp.toPx())
                    )
                }
                .padding(horizontal = 8.dp)
        ) {
            Box(
                modifier = Modifier
                    .width(sideWidth)
                    .clipToBounds()
                    .graphicsLayer { alpha = (sideWidth.value / 74f).coerceIn(0f, 1f) }
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier
                        .wrapContentWidth(Alignment.End, unbounded = true)
                        .padding(end = 8.dp)
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = applyTvFocusHighlight(
                            modifier = Modifier
                                .size(30.dp)
                                .focusProperties { canFocus = sideButtonsOpen }
                                .focusRequester(prevRequester),
                            shape = CircleShape,
                            scaleOnFocus = 1.12f
                        )
                            .clip(CircleShape)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = ripple(bounded = false),
                                onClick = { binder.player.forceSeekToPrevious() }
                            )
                    ) {
                        Image(
                            painter = painterResource(getAppIcon(R.drawable.play_skip_back)),
                            contentDescription = null,
                            colorFilter = ColorFilter.tint(colorPalette.text),
                            modifier = Modifier.size(15.dp)
                        )
                    }

                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = applyTvFocusHighlight(
                            modifier = Modifier
                                .size(30.dp)
                                .focusProperties { canFocus = sideButtonsOpen }
                                .focusRequester(likeRequester),
                            shape = CircleShape,
                            scaleOnFocus = 1.12f
                        )
                            .clip(CircleShape)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = ripple(bounded = false),
                                onClick = onToggleLike
                            )
                    ) {
                        Image(
                            painter = painterResource(getAppIcon(if (likedAt != null) R.drawable.heart else R.drawable.heart_outline)),
                            contentDescription = null,
                            colorFilter = ColorFilter.tint(if (likedAt != null) colorPalette.favoritesIcon else colorPalette.text),
                            modifier = Modifier.size(15.dp)
                        )
                    }
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = applyTvFocusHighlight(
                    modifier = Modifier
                        .weight(1f)
                        .focusProperties {
                            if (sideButtonsOpen) {
                                left = likeRequester
                                right = playRequester
                            }
                        }
                        .let { if (tvFocusRequester != null) it.focusRequester(tvFocusRequester) else it },
                    shape = RoundedCornerShape(10.dp),
                    scaleOnFocus = 1.02f
                )
                    .clip(RoundedCornerShape(10.dp))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = ripple(),
                        onClick = onExpand
                    )
                    .padding(horizontal = 4.dp, vertical = 2.dp)
            ) {
                val miniThumbContext = LocalContext.current
                val miniThumbPx = with(androidx.compose.ui.platform.LocalDensity.current) { 34.dp.roundToPx() }
                val miniThumbUri = metadata.artworkUri?.thumbnail(Dimensions.thumbnails.song.px)
                val miniThumbRequest = remember(miniThumbContext, miniThumbUri, miniThumbPx) {
                    coil3.request.ImageRequest.Builder(miniThumbContext)
                        .data(miniThumbUri)
                        .size(miniThumbPx)
                        .build()
                }
                AsyncImage(
                    model = miniThumbRequest,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(9.dp))
                        .background(colorPalette.background0)
                )

                Column(
                    verticalArrangement = Arrangement.Center,
                    modifier = Modifier.weight(1f)
                ) {
                    BasicText(
                        text = metadata.title?.toString().orEmpty(),
                        style = typography.xs.semiBold.color(colorPalette.text),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val artistText = metadata.artist?.toString().orEmpty()
                    if (artistText.isNotEmpty()) {
                        BasicText(
                            text = artistText,
                            style = typography.xxs.secondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            Box(
                modifier = Modifier
                    .width(sideWidth)
                    .clipToBounds()
                    .graphicsLayer { alpha = (sideWidth.value / 74f).coerceIn(0f, 1f) }
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier
                        .wrapContentWidth(Alignment.Start, unbounded = true)
                        .padding(start = 8.dp)
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = applyTvFocusHighlight(
                            modifier = Modifier
                                .size(30.dp)
                                .focusProperties { canFocus = sideButtonsOpen }
                                .focusRequester(playRequester),
                            shape = CircleShape,
                            scaleOnFocus = 1.12f
                        )
                            .clip(CircleShape)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = ripple(bounded = false),
                                onClick = {
                                    if (shouldBePlaying) binder.player.pause()
                                    else {
                                        if (binder.player.playbackState == Player.STATE_IDLE) binder.player.prepare()
                                        binder.player.play()
                                    }
                                }
                            )
                    ) {
                        AnimatedPlayPauseButton(
                            playing = shouldBePlaying,
                            color = colorPalette.text,
                            modifier = Modifier.size(18.dp)
                        )
                    }

                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = applyTvFocusHighlight(
                            modifier = Modifier
                                .size(30.dp)
                                .focusProperties { canFocus = sideButtonsOpen }
                                .focusRequester(nextRequester),
                            shape = CircleShape,
                            scaleOnFocus = 1.12f
                        )
                            .clip(CircleShape)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = ripple(bounded = false),
                                onClick = { binder.player.forceSeekToNext() }
                            )
                    ) {
                        Image(
                            painter = painterResource(getAppIcon(R.drawable.play_skip_forward)),
                            contentDescription = null,
                            colorFilter = ColorFilter.tint(colorPalette.text),
                            modifier = Modifier.size(15.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun LandscapePlayerContent(
    binder: PlayerService.Binder?,
    mediaItem: MediaItem?,
    media: UiMedia?,
    position: Long,
    duration: Long,
    shouldBePlaying: Boolean,
    likedAt: Long?,
    setLikedAt: (Long?) -> Unit,
    trackLoopEnabled: Boolean,
    onToggleTrackLoop: () -> Unit,
    isShowingLyricsInLandscape: Boolean,
    onToggleLyrics: () -> Unit,
    isShowingStatsForNerds: Boolean,
    onShowStatsForNerds: (Boolean) -> Unit,
    isShowingLyricsDialog: Boolean,
    openLyricsMenu: (() -> Unit)?,
    onShowLyricsDialog: () -> Unit,
    onOpenAudioDialog: () -> Unit,
    onOpenMoreMenu: () -> Unit,
    onOpenQueue: () -> Unit,
    onEnterPip: () -> Unit,
    isExpanded: Boolean,
    isQueueExpanded: Boolean,
    isBleedActive: Boolean,
    isBleedVisible: Boolean,
    isWideStyle: Boolean,
    isCanvasActive: Boolean,
    isSquareCanvas: Boolean,
    isVideoReady: Boolean,
    staticUsesCanvasStyle: Boolean,
    usesTranslucentUi: Boolean,
    staticCoverScale: Float,
    isCoverInteractive: Boolean,
    hero: CoverHeroState,
    canvasProgress: Float,
    lyricsProgress: Float = 0f,
    isSpotifyCanvas: Boolean = false,
    heroCoverRadius: Float,
    heroHeaderRadius: Float,
    bottomCollapsedBound: Dp,
    windowInsets: WindowInsets,
    nestedScrollConnection: NestedScrollConnection,
    thumbnailContent: @Composable (Modifier, (() -> Unit)?) -> Unit,
    canvasContent: @Composable (Modifier, ((ImageBitmap?) -> Unit)?) -> Unit,
    lyricsContent: @Composable (Modifier) -> Unit,
    bottomActionsContent: (@Composable RowScope.(() -> Unit) -> Unit)? = null,
    coverSwipeState: CoverSwipeState? = null,
    isCoverSwiping: Boolean = false,
    swipeCanvasReveal: State<Float> = remember { mutableFloatStateOf(1f) },
    modifier: Modifier = Modifier
) {
    val (colorPalette, typography) = LocalAppearance.current
    val baseAppearance = LocalAppearance.current
    val isTelevision = LocalIsTelevision.current
    val menuState = LocalMenuState.current

    var controlsVisible by rememberSaveable { mutableStateOf(false) }
    var interactionNonce by remember { mutableIntStateOf(0) }
    var requestPlayFocus by remember { mutableStateOf(false) }
    val surfaceFocusRequester = remember { FocusRequester() }
    val playButtonFocusRequester = remember { FocusRequester() }

    var seekFeedbackText by remember { mutableStateOf<String?>(null) }
    var seekFeedbackNonce by remember { mutableIntStateOf(0) }

    val toggleControls: () -> Unit = {
        val next = !controlsVisible
        controlsVisible = next
        if (next) interactionNonce++
    }
    val bumpInteraction: () -> Unit = { interactionNonce++ }

    LaunchedEffect(isExpanded) {
        if (!isExpanded) {
            controlsVisible = false
            seekFeedbackText = null
        }
    }

    LaunchedEffect(seekFeedbackNonce) {
        if (seekFeedbackNonce > 0) {
            delay(950L)
            seekFeedbackText = null
        }
    }

    LaunchedEffect(
        controlsVisible,
        interactionNonce,
        shouldBePlaying,
        PlayerScrubState.isScrubbing,
        menuState.isDisplayed
    ) {
        if (controlsVisible && shouldBePlaying && !PlayerScrubState.isScrubbing && !menuState.isDisplayed) {
            delay(5000L)
            controlsVisible = false
        }
    }

    LaunchedEffect(isExpanded, controlsVisible, isQueueExpanded, menuState.isDisplayed, isTelevision) {
        if (isTelevision && isExpanded && !isQueueExpanded && !menuState.isDisplayed) {
            delay(80L)
            if (!controlsVisible) {
                runCatching { surfaceFocusRequester.requestFocus() }
            } else {
                runCatching { playButtonFocusRequester.requestFocus() }
                requestPlayFocus = false
            }
        }
    }

    BackHandler(enabled = controlsVisible && isExpanded && !isQueueExpanded) {
        controlsVisible = false
    }

    val translucentAppearance = remember(baseAppearance, usesTranslucentUi) {
        if (!usesTranslucentUi) {
            baseAppearance
        } else {
            val palette = baseAppearance.colorPalette
            val effectiveAccent = if (!palette.isDark) {
                val accentHsl = FloatArray(3)
                androidx.core.graphics.ColorUtils.colorToHSL(palette.accent.toArgb(), accentHsl)
                if (accentHsl[2] < 0.72f) {
                    Color.hsl(
                        hue = accentHsl[0],
                        saturation = accentHsl[1].coerceIn(0.35f, 0.70f),
                        lightness = 0.78f
                    )
                } else palette.accent
            } else palette.accent
            val effectiveRed = if (!palette.isDark) Color(0xffff6b6b) else palette.red
            baseAppearance.copy(
                colorPalette = palette.copy(
                    background1 = Color.White.copy(alpha = 0.16f),
                    background2 = Color.White.copy(alpha = 0.22f),
                    accent = effectiveAccent,
                    red = effectiveRed,
                    text = Color.White,
                    textSecondary = Color.White.copy(alpha = 0.82f),
                    textDisabled = Color.White.copy(alpha = 0.48f),
                    isDark = true
                ),
                typography = baseAppearance.typography.copy(color = Color.White)
            )
        }
    }

    val systemPadding = windowInsets
        .union(WindowInsets.displayCutout)
        .only(WindowInsetsSides.Horizontal + WindowInsetsSides.Top + WindowInsetsSides.Bottom)
        .asPaddingValues()

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .then(
                if (isTelevision) {
                    Modifier
                        .focusRequester(surfaceFocusRequester)
                        .focusable()
                        .onPreviewKeyEvent { keyEvent ->
                            if (!isExpanded || isQueueExpanded || menuState.isDisplayed) return@onPreviewKeyEvent false
                            if (keyEvent.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                            if (!controlsVisible) {
                                when (keyEvent.key) {
                                    Key.DirectionLeft, Key.MediaRewind -> {
                                        if (binder != null && binder.listenTogether.isGuestPlaybackLocked != true) {
                                            val target = (binder.player.currentPosition - 10_000L).coerceAtLeast(0L)
                                            binder.player.seekTo(target)
                                            seekFeedbackText = "-10s"
                                            seekFeedbackNonce++
                                        }
                                        true
                                    }

                                    Key.DirectionRight, Key.MediaFastForward -> {
                                        if (binder != null && binder.listenTogether.isGuestPlaybackLocked != true) {
                                            val maxPos = if (duration != C.TIME_UNSET && duration > 0L) duration else Long.MAX_VALUE
                                            val target = (binder.player.currentPosition + 10_000L).coerceAtMost(maxPos)
                                            binder.player.seekTo(target)
                                            seekFeedbackText = "+10s"
                                            seekFeedbackNonce++
                                        }
                                        true
                                    }

                                    Key.DirectionUp,
                                    Key.DirectionDown,
                                    Key.DirectionCenter,
                                    Key.Enter,
                                    Key.Menu -> {
                                        requestPlayFocus = true
                                        controlsVisible = true
                                        interactionNonce++
                                        true
                                    }

                                    Key.MediaPlayPause, Key.Spacebar -> {
                                        if (binder != null && binder.listenTogether.isGuestPlaybackLocked != true) {
                                            if (shouldBePlaying) binder.player.pause()
                                            else {
                                                if (binder.player.playbackState == Player.STATE_IDLE) binder.player.prepare()
                                                binder.player.play()
                                            }
                                        }
                                        true
                                    }

                                    else -> false
                                }
                            } else {
                                interactionNonce++
                                when (keyEvent.key) {
                                    Key.Back, Key.Escape -> {
                                        controlsVisible = false
                                        true
                                    }

                                    Key.MediaPlayPause, Key.Spacebar -> {
                                        if (binder != null && binder.listenTogether.isGuestPlaybackLocked != true) {
                                            if (shouldBePlaying) binder.player.pause()
                                            else {
                                                if (binder.player.playbackState == Player.STATE_IDLE) binder.player.prepare()
                                                binder.player.play()
                                            }
                                        }
                                        true
                                    }

                                    else -> false
                                }
                            }
                        }
                } else {
                    Modifier
                }
            )
    ) {
        val layoutDirection = androidx.compose.ui.platform.LocalLayoutDirection.current
        val topPadding = systemPadding.calculateTopPadding() + if (isTelevision) 20.dp else 14.dp
        val bottomPadding = systemPadding.calculateBottomPadding() + if (isTelevision) 20.dp else 14.dp
        val sideHorizontalPadding = if (isTelevision) 24.dp else 12.dp
        val coverHorizontalPadding = 24.dp
        val coverVerticalPadding = 12.dp
        val availableRowWidth = (
            maxWidth -
                systemPadding.calculateStartPadding(layoutDirection) -
                systemPadding.calculateEndPadding(layoutDirection) -
                sideHorizontalPadding * 2
            ).coerceAtLeast(200.dp)
        val maxCoverArtHeight = (maxHeight - topPadding - bottomPadding - coverVerticalPadding * 2)
            .coerceAtLeast(120.dp)
        val maxCoverArtWidth = (availableRowWidth * 0.475f - coverHorizontalPadding * 2)
            .coerceAtLeast(120.dp)
        val coverArtTargetSize = remember(maxCoverArtWidth, maxCoverArtHeight) {
            minOf(maxCoverArtWidth, maxCoverArtHeight).coerceAtLeast(120.dp)
        }

        val isWideLandscapeLayer = isWideStyle && !isBleedActive && staticUsesCanvasStyle
        val isWideCanvasActive = !isBleedActive && isCanvasActive && !isSquareCanvas
        val isWideLandscapeStaticOnly = isWideLandscapeLayer && !(isWideCanvasActive && isVideoReady)
        androidx.compose.runtime.SideEffect {
            hero.canvasIsStaticCover = isWideLandscapeStaticOnly
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxSize()
                .padding(
                    windowInsets
                        .union(WindowInsets.displayCutout)
                        .only(WindowInsetsSides.Horizontal)
                        .asPaddingValues()
                )
                .padding(horizontal = sideHorizontalPadding)
        ) {
            // Left Pane: Cover Art / Wide Canvas / Bleed Gesture Surface
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .weight(0.95f)
                    .fillMaxHeight()
                    .clipToBounds()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = toggleControls
                    )
            ) {
                val isWideOverlayActive = isBleedVisible || isWideLandscapeLayer || (isWideCanvasActive && isVideoReady)
                val showSwipeCover by remember(isCoverSwiping, swipeCanvasReveal, isWideOverlayActive) {
                    derivedStateOf {
                        isWideOverlayActive && (isCoverSwiping || swipeCanvasReveal.value < 0.999f)
                    }
                }
                if (!isBleedActive) {
                    if (isWideLandscapeLayer || isWideCanvasActive) {
                        Box(
                            modifier = Modifier
                                .fitSquare()
                                .heroCanvasSlot(hero)
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .graphicsLayer {
                                        hero.applyCanvasLayer(
                                            scope = this,
                                            lyricsProgress = lyricsProgress,
                                            canvasProgress = canvasProgress,
                                            coverRadius = heroCoverRadius,
                                            headerRadius = heroHeaderRadius,
                                            isStaticCover = isWideLandscapeStaticOnly
                                        )
                                        alpha *= swipeCanvasReveal.value
                                        compositingStrategy = CompositingStrategy.Offscreen
                                    }
                                    .let {
                                        it.then(
                                            Modifier.drawWithCache {
                                                val fadeBrush = Brush.horizontalGradient(
                                                    0.0f to Color.Black,
                                                    0.84f to Color.Black,
                                                    1.0f to Color.Transparent
                                                )
                                                onDrawWithContent {
                                                    drawContent()
                                                    drawRect(
                                                        brush = fadeBrush,
                                                        blendMode = BlendMode.DstIn
                                                    )
                                                }
                                            }
                                        )
                                    }
                            ) {
                                if (isWideLandscapeLayer) {
                                    Crossfade(
                                        targetState = mediaItem?.mediaMetadata?.artworkUri,
                                        animationSpec = tween(350),
                                        label = "wideLandscapeStaticArtwork",
                                        modifier = Modifier.fillMaxSize()
                                    ) { uri ->
                                        AsyncImage(
                                            model = uri?.thumbnail(1280),
                                            contentDescription = null,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    }
                                }
                                if (isWideCanvasActive) {
                                    canvasContent(Modifier.fillMaxSize(), null)
                                }
                            }
                        }
                    }

                    if (!isWideLandscapeLayer || showSwipeCover) {
                        Box(
                            modifier = Modifier
                                .padding(
                                start = coverHorizontalPadding,
                                end = coverHorizontalPadding,
                                top = topPadding + coverVerticalPadding,
                                bottom = bottomPadding + coverVerticalPadding
                            )
                                .heroCoverSlot(hero)
                        ) {
                            Box(
                                modifier = Modifier.graphicsLayer {
                                    if (showSwipeCover) {
                                        transformOrigin = androidx.compose.ui.graphics.TransformOrigin.Center
                                        compositingStrategy = CompositingStrategy.Auto
                                        hero.applyCoverLayer(
                                            scope = this,
                                            lyricsProgress = lyricsProgress,
                                            canvasProgress = 0f,
                                            coverRadius = heroCoverRadius,
                                            headerRadius = heroHeaderRadius
                                        )
                                        clip = false
                                        alpha = (1f - swipeCanvasReveal.value).coerceIn(0f, 1f)
                                    } else {
                                        hero.applyCoverLayer(
                                            scope = this,
                                            lyricsProgress = lyricsProgress,
                                            canvasProgress = canvasProgress,
                                            coverRadius = heroCoverRadius,
                                            headerRadius = heroHeaderRadius
                                        )
                                    }
                                }
                            ) {
                                thumbnailContent(Modifier.size(coverArtTargetSize), toggleControls)
                            }
                        }
                    }
                } else if (!staticUsesCanvasStyle) {
                    // Bleed with "style for covers without canvas" OFF: cover morphs into the Bleed slot when video loads.
                    Box(
                        modifier = Modifier
                            .padding(
                                start = coverHorizontalPadding,
                                end = coverHorizontalPadding,
                                top = topPadding + coverVerticalPadding,
                                bottom = bottomPadding + coverVerticalPadding
                            )
                            .heroCoverSlot(hero)
                    ) {
                        Box(
                            modifier = Modifier
                                .graphicsLayer {
                                    val wipe = if (!isSpotifyCanvas && !showSwipeCover) {
                                        hero.bleedZoomWipe(
                                            lyricsProgress = lyricsProgress,
                                            canvasProgress = canvasProgress,
                                            coverRadius = heroCoverRadius,
                                            horizontal = true
                                        )
                                    } else null
                                    if (wipe != null) {
                                        // Scale gently in sync with the expanding full-screen canvas underneath
                                        // and dissolve out cleanly before crossing the left pane boundary.
                                        val p = wipe.progress
                                        val fullH = wipe.rootHeight.coerceAtLeast(1f)
                                        val s0 = (wipe.coverRect.height / fullH).coerceIn(0.2f, 1f)
                                        val cScale = ((s0 + (1f - s0) * p) / s0).coerceAtLeast(1f)
                                        val fadeT = ((p - 0.04f) / 0.44f).coerceIn(0f, 1f)
                                        transformOrigin = androidx.compose.ui.graphics.TransformOrigin.Center
                                        scaleX = cScale
                                        scaleY = cScale
                                        translationX = 0f
                                        translationY = 0f
                                        alpha = 1f - fadeT * fadeT * (3f - 2f * fadeT)
                                        clip = true
                                        this.shape = hero.cachedRoundedShape(wipe.radius / cScale)
                                        compositingStrategy = CompositingStrategy.Auto
                                    } else if (showSwipeCover) {
                                        transformOrigin = androidx.compose.ui.graphics.TransformOrigin.Center
                                        compositingStrategy = CompositingStrategy.Auto
                                        hero.applyCoverLayer(
                                            scope = this,
                                            lyricsProgress = lyricsProgress,
                                            canvasProgress = 0f,
                                            coverRadius = heroCoverRadius,
                                            headerRadius = heroHeaderRadius
                                        )
                                        clip = false
                                        alpha = (1f - swipeCanvasReveal.value).coerceIn(0f, 1f)
                                    } else {
                                        transformOrigin = androidx.compose.ui.graphics.TransformOrigin.Center
                                        compositingStrategy = CompositingStrategy.Auto
                                        hero.applyCoverLayer(
                                            scope = this,
                                            lyricsProgress = lyricsProgress,
                                            canvasProgress = canvasProgress,
                                            coverRadius = heroCoverRadius,
                                            headerRadius = heroHeaderRadius
                                        )
                                    }
                                }
                        ) {
                            thumbnailContent(Modifier.size(coverArtTargetSize), toggleControls)
                        }
                    }
                } else if (showSwipeCover) {
                    Box(
                        modifier = Modifier
                            .padding(
                                start = coverHorizontalPadding,
                                end = coverHorizontalPadding,
                                top = topPadding + coverVerticalPadding,
                                bottom = bottomPadding + coverVerticalPadding
                            )
                            .heroCoverSlot(hero)
                    ) {
                        Box(
                            modifier = Modifier.graphicsLayer {
                                transformOrigin = androidx.compose.ui.graphics.TransformOrigin.Center
                                compositingStrategy = CompositingStrategy.Auto
                                hero.applyCoverLayer(
                                    scope = this,
                                    lyricsProgress = lyricsProgress,
                                    canvasProgress = 0f,
                                    coverRadius = heroCoverRadius,
                                    headerRadius = heroHeaderRadius
                                )
                                clip = false
                                alpha = (1f - swipeCanvasReveal.value).coerceIn(0f, 1f)
                            }
                        ) {
                            thumbnailContent(Modifier.size(coverArtTargetSize), toggleControls)
                        }
                    }
                }

                if (isWideOverlayActive) {
                    FullscreenArtworkOverlay(
                        binder = binder,
                        isShowingLyrics = false,
                        onShowLyrics = { toggleControls() },
                        isShowingStatsForNerds = isShowingStatsForNerds,
                        onShowStatsForNerds = onShowStatsForNerds,
                        likedAt = likedAt,
                        setLikedAt = setLikedAt,
                        nestedScrollConnection = nestedScrollConnection,
                        isShowingLyricsDialog = isShowingLyricsDialog,
                        onShowLyricsDialog = onShowLyricsDialog,
                        onEnterPip = onEnterPip,
                        onOverlayTap = toggleControls,
                        coverSwipeState = coverSwipeState,
                        horizontalSwipeEdgePadding = 24.dp,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }

            // Right Pane: Top Title + Artist & Lyrics, OR Song Info when Lyrics disabled
            Box(
                modifier = Modifier
                    .weight(1.05f)
                    .fillMaxHeight()
                    .padding(
                        top = topPadding,
                        bottom = systemPadding.calculateBottomPadding() + 12.dp,
                        start = 12.dp,
                        end = 12.dp
                    )
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = toggleControls
                    )
            ) {
                CompositionLocalProvider(LocalAppearance provides translucentAppearance) {
                    AnimatedContent(
                        targetState = isShowingLyricsInLandscape,
                        transitionSpec = {
                            fadeIn(tween(260, easing = FastOutSlowInEasing)) togetherWith
                                fadeOut(tween(200, easing = FastOutSlowInEasing))
                        },
                        label = "landscapeRightPaneMode"
                    ) { showingLyrics ->
                        if (showingLyrics) {
                            Column(modifier = Modifier.fillMaxSize()) {
                                if (media != null) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 16.dp, vertical = 4.dp)
                                    ) {
                                        MediaInfo(
                                            media = media,
                                            horizontalAlignment = Alignment.Start,
                                            modifier = Modifier.weight(1f)
                                        )

                                        if (!isTelevision) {
                                            val hasLyricsMenu = openLyricsMenu != null
                                            val likeRightRadius = if (hasLyricsMenu) 6.dp else 16.dp
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Box(
                                                    contentAlignment = Alignment.Center,
                                                    modifier = Modifier
                                                        .size(46.dp)
                                                        .clip(
                                                            RoundedCornerShape(
                                                                topStart = 16.dp,
                                                                bottomStart = 16.dp,
                                                                topEnd = likeRightRadius,
                                                                bottomEnd = likeRightRadius
                                                            )
                                                        )
                                                        .background(translucentAppearance.colorPalette.background2)
                                                        .clickable(
                                                            interactionSource = remember { MutableInteractionSource() },
                                                            indication = ripple(),
                                                            onClick = {
                                                                setLikedAt(if (likedAt == null) System.currentTimeMillis() else null)
                                                            }
                                                        )
                                                ) {
                                                    Image(
                                                        painter = painterResource(
                                                            getAppIcon(if (likedAt != null) R.drawable.heart else R.drawable.heart_outline)
                                                        ),
                                                        contentDescription = null,
                                                        colorFilter = ColorFilter.tint(
                                                            if (likedAt != null) translucentAppearance.colorPalette.favoritesIcon
                                                            else translucentAppearance.colorPalette.textSecondary
                                                        ),
                                                        modifier = Modifier.size(22.dp)
                                                    )
                                                }
                                                if (hasLyricsMenu) {
                                                    Spacer(Modifier.width(3.dp))
                                                    Box(
                                                        contentAlignment = Alignment.Center,
                                                        modifier = Modifier
                                                            .size(46.dp)
                                                            .clip(
                                                                RoundedCornerShape(
                                                                    topStart = 6.dp,
                                                                    bottomStart = 6.dp,
                                                                    topEnd = 16.dp,
                                                                    bottomEnd = 16.dp
                                                                )
                                                            )
                                                            .background(translucentAppearance.colorPalette.background2)
                                                            .clickable(
                                                                interactionSource = remember { MutableInteractionSource() },
                                                                indication = ripple(),
                                                                onClick = openLyricsMenu!!
                                                            )
                                                    ) {
                                                        Image(
                                                            painter = painterResource(getAppIcon(R.drawable.ellipsis_horizontal)),
                                                            contentDescription = "Lyrics options",
                                                            colorFilter = ColorFilter.tint(translucentAppearance.colorPalette.textSecondary),
                                                            modifier = Modifier.size(22.dp)
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                    Spacer(Modifier.height(6.dp))
                                }

                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxWidth()
                                ) {
                                    lyricsContent(
                                        Modifier
                                            .fillMaxSize()
                                            .padding(horizontal = 8.dp)
                                    )
                                }
                            }
                        } else if (media != null) {
                            LandscapeSongInfoPane(
                                media = media,
                                mediaItem = mediaItem,
                                onToggleControls = toggleControls,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                    }
                }
            }
        }

        // Brief TV Seek Feedback Pill when seeking with controls hidden
        AnimatedVisibility(
            visible = seekFeedbackText != null && !controlsVisible,
            enter = fadeIn(tween(150)),
            exit = fadeOut(tween(250)),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 36.dp)
                .zIndex(4f)
        ) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(20.dp))
                    .background(Color.Black.copy(alpha = 0.72f))
                    .border(1.dp, Color.White.copy(alpha = 0.18f), RoundedCornerShape(20.dp))
                    .padding(horizontal = 20.dp, vertical = 10.dp)
            ) {
                BasicText(
                    text = seekFeedbackText.orEmpty(),
                    style = typography.m.bold.color(Color.White)
                )
            }
        }

        // Separate Pop-Up Bottom Controls Overlay (SeekBar at bottom, Controls above)
        AnimatedVisibility(
            visible = controlsVisible && binder != null && media != null,
            enter = fadeIn(tween(220, easing = FastOutSlowInEasing)) +
                slideInVertically(
                    animationSpec = tween(260, easing = FastOutSlowInEasing),
                    initialOffsetY = { it / 2 }
                ),
            exit = fadeOut(tween(180, easing = FastOutSlowInEasing)) +
                slideOutVertically(
                    animationSpec = tween(200, easing = FastOutSlowInEasing),
                    targetOffsetY = { it / 2 }
                ),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(
                    windowInsets
                        .union(WindowInsets.displayCutout)
                        .only(WindowInsetsSides.Horizontal)
                        .asPaddingValues()
                )
                .padding(
                    start = sideHorizontalPadding + 16.dp,
                    end = sideHorizontalPadding + 16.dp,
                    bottom = systemPadding.calculateBottomPadding() + 12.dp
                )
                .zIndex(5f)
        ) {
            if (binder != null && media != null) {
                CompositionLocalProvider(LocalAppearance provides baseAppearance) {
                    LandscapeControlsPopupCard(
                        binder = binder,
                        media = media,
                        position = position,
                        shouldBePlaying = shouldBePlaying,
                        bottomActionsContent = bottomActionsContent,
                        onOpenLyricsMenu = if (isTelevision && isShowingLyricsInLandscape) openLyricsMenu else null,
                        isTelevision = isTelevision,
                        playButtonFocusRequester = playButtonFocusRequester,
                        onInteraction = bumpInteraction,
                        onDismissControls = { controlsVisible = false },
                        onOpenQueue = {
                            controlsVisible = false
                            onOpenQueue()
                        }
                    )
                }
            }
        }
    }
}

@kotlin.OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun LandscapeControlsPopupCard(
    binder: PlayerService.Binder,
    media: UiMedia,
    position: Long,
    shouldBePlaying: Boolean,
    bottomActionsContent: (@Composable RowScope.(() -> Unit) -> Unit)?,
    onOpenLyricsMenu: (() -> Unit)?,
    isTelevision: Boolean,
    playButtonFocusRequester: FocusRequester,
    onInteraction: () -> Unit,
    onDismissControls: () -> Unit,
    onOpenQueue: () -> Unit,
    modifier: Modifier = Modifier
) {
    val (colorPalette) = LocalAppearance.current
    val isExpressive = LocalIsExpressiveTheme.current
    val seekBarOnTop = PlayerPreferences.showSeekBarOnTop
    val isGuest by binder.listenTogether.guestPlaybackLocked.collectAsState()
    val cardShape = RoundedCornerShape(if (isExpressive) 28.dp else 20.dp)
    val cardBg = if (colorPalette.isDark) {
        lerpColor(colorPalette.background0, colorPalette.background1, 0.9f)
    } else {
        colorPalette.background1
    }

    val prevInteractionSource = remember { MutableInteractionSource() }
    val playInteractionSource = remember { MutableInteractionSource() }
    val nextInteractionSource = remember { MutableInteractionSource() }
    val muteInteractionSource = remember { MutableInteractionSource() }
    val prevPressed by prevInteractionSource.collectIsPressedAsState()
    val playPressed by playInteractionSource.collectIsPressedAsState()
    val nextPressed by nextInteractionSource.collectIsPressedAsState()
    val mutePressed by muteInteractionSource.collectIsPressedAsState()

    val motion = remember { MotionScheme.expressive() }
    val bounceSpec = remember { spring<Float>(dampingRatio = 0.6f, stiffness = 500f) }
    val radiusSpec = remember(motion) { motion.fastSpatialSpec<Dp>() }

    val prevRadius by animateDpAsState(
        targetValue = if (prevPressed) 8.dp else 27.dp,
        animationSpec = radiusSpec,
        label = "landscapePrevRadius"
    )
    val playRadius by animateDpAsState(
        targetValue = when {
            playPressed -> 8.dp
            shouldBePlaying -> 14.dp
            else -> 27.dp
        },
        animationSpec = radiusSpec,
        label = "landscapePlayRadius"
    )
    val nextRadius by animateDpAsState(
        targetValue = if (nextPressed) 8.dp else 27.dp,
        animationSpec = radiusSpec,
        label = "landscapeNextRadius"
    )
    val muteRadius by animateDpAsState(
        targetValue = if (mutePressed) 8.dp else 27.dp,
        animationSpec = radiusSpec,
        label = "landscapeMuteRadius"
    )
    val prevWeight by animateFloatAsState(
        targetValue = when {
            prevPressed -> 0.42f
            playPressed || nextPressed -> 0.25f
            else -> 0.30f
        },
        animationSpec = bounceSpec,
        label = "landscapePrevWeight"
    )
    val playWeight by animateFloatAsState(
        targetValue = when {
            playPressed -> 0.56f
            prevPressed || nextPressed -> 0.36f
            else -> 0.40f
        },
        animationSpec = bounceSpec,
        label = "landscapePlayWeight"
    )
    val nextWeight by animateFloatAsState(
        targetValue = when {
            nextPressed -> 0.42f
            playPressed || prevPressed -> 0.25f
            else -> 0.30f
        },
        animationSpec = bounceSpec,
        label = "landscapeNextWeight"
    )

    val topEdgeKeyModifier = Modifier.onPreviewKeyEvent { keyEvent ->
        if (keyEvent.type == KeyEventType.KeyDown && keyEvent.key == Key.DirectionUp) {
            onDismissControls()
            true
        } else false
    }
    val bottomEdgeKeyModifier = Modifier.onPreviewKeyEvent { keyEvent ->
        if (keyEvent.type == KeyEventType.KeyDown && keyEvent.key == Key.DirectionDown) {
            onOpenQueue()
            true
        } else false
    }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .widthIn(max = if (isTelevision) 760.dp else 640.dp)
            .fillMaxWidth()
            .clip(cardShape)
            .background(cardBg)
            .border(1.dp, colorPalette.textDisabled.copy(alpha = 0.22f), cardShape)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onInteraction
            )
            .padding(horizontal = 20.dp, vertical = 14.dp)
    ) {
        if (seekBarOnTop) {
            SeekBar(
                binder = binder,
                position = position,
                media = media,
                color = colorPalette.text,
                backgroundColor = colorPalette.background2,
                style = PlayerPreferences.seekBarStyle,
                modifier = Modifier
                    .fillMaxWidth()
                    .then(topEdgeKeyModifier)
            )
            Spacer(Modifier.height(10.dp))
        }

        // Material 3 Expressive transport row (SkipBack / Play-Pause / SkipForward)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp)
                .then(if (!seekBarOnTop) topEdgeKeyModifier else Modifier)
                .then(if (seekBarOnTop && bottomActionsContent == null) bottomEdgeKeyModifier else Modifier)
        ) {
            if (!isGuest) {
                SkipButton(
                    iconId = R.drawable.play_skip_back,
                    onClick = {
                        onInteraction()
                        binder.player.forceSeekToPrevious()
                    },
                    enabled = !isGuest,
                    interactionSource = prevInteractionSource,
                    shape = prevRadius.roundedShape,
                    offsetOnPress = (-4).dp,
                    modifier = applyTvFocusHighlight(
                        modifier = Modifier
                            .weight(prevWeight)
                            .fillMaxHeight(),
                        shape = prevRadius.roundedShape,
                        scaleOnFocus = 1.04f
                    )
                )

                ExpressivePlayButton(
                    radius = playRadius,
                    shouldBePlaying = shouldBePlaying,
                    interactionSource = playInteractionSource,
                    modifier = applyTvFocusHighlight(
                        modifier = Modifier
                            .weight(playWeight)
                            .fillMaxHeight()
                            .focusRequester(playButtonFocusRequester),
                        shape = playRadius.roundedShape,
                        focusedBorderColor = colorPalette.onAccent,
                        scaleOnFocus = 1.04f
                    )
                )

                SkipButton(
                    iconId = R.drawable.play_skip_forward,
                    onClick = {
                        onInteraction()
                        binder.player.forceSeekToNext()
                    },
                    enabled = !isGuest,
                    interactionSource = nextInteractionSource,
                    shape = nextRadius.roundedShape,
                    offsetOnPress = 4.dp,
                    modifier = applyTvFocusHighlight(
                        modifier = Modifier
                            .weight(nextWeight)
                            .fillMaxHeight(),
                        shape = nextRadius.roundedShape,
                        scaleOnFocus = 1.04f
                    )
                )
            } else {
                var isMuted by remember(binder.player) { mutableStateOf(binder.player.volume == 0f) }
                val muteWeight by animateFloatAsState(
                    targetValue = if (mutePressed) 1.05f else 1f,
                    animationSpec = bounceSpec,
                    label = "landscapeMuteWeight"
                )
                ExpressiveMuteButton(
                    radius = muteRadius,
                    isMuted = isMuted,
                    onClick = {
                        onInteraction()
                        if (binder.player.volume == 0f) {
                            binder.player.volume = 1f
                            isMuted = false
                        } else {
                            binder.player.volume = 0f
                            isMuted = true
                        }
                    },
                    interactionSource = muteInteractionSource,
                    scale = muteWeight,
                    modifier = applyTvFocusHighlight(
                        modifier = Modifier
                            .fillMaxWidth()
                            .fillMaxHeight()
                            .focusRequester(playButtonFocusRequester),
                        shape = muteRadius.roundedShape,
                        focusedBorderColor = colorPalette.onAccent,
                        scaleOnFocus = 1.03f
                    )
                )
            }
        }

        if (bottomActionsContent != null || onOpenLyricsMenu != null) {
            Spacer(Modifier.height(10.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .then(if (seekBarOnTop) bottomEdgeKeyModifier else Modifier)
            ) {
                bottomActionsContent?.invoke(this, onInteraction)
                if (onOpenLyricsMenu != null) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = applyTvFocusHighlight(
                            modifier = Modifier
                                .fillMaxHeight()
                                .width(48.dp),
                            shape = RoundedCornerShape(20.dp),
                            scaleOnFocus = 1.06f
                        )
                            .clip(RoundedCornerShape(20.dp))
                            .background(colorPalette.text.copy(alpha = 0.12f))
                            .clickable {
                                onInteraction()
                                onOpenLyricsMenu()
                            }
                    ) {
                        Image(
                            painter = painterResource(getAppIcon(R.drawable.ellipsis_horizontal)),
                            contentDescription = null,
                            colorFilter = ColorFilter.tint(colorPalette.text),
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            }
        }

        if (!seekBarOnTop) {
            Spacer(Modifier.height(10.dp))

            // SeekBar AT THE BOTTOM of the controls overlay
            SeekBar(
                binder = binder,
                position = position,
                media = media,
                color = colorPalette.text,
                backgroundColor = colorPalette.background2,
                style = PlayerPreferences.seekBarStyle,
                modifier = Modifier
                    .fillMaxWidth()
                    .then(bottomEdgeKeyModifier)
            )
        }
    }
}

@Composable
private fun LandscapeSongInfoPane(
    media: UiMedia,
    mediaItem: MediaItem?,
    onToggleControls: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.Start,
        modifier = modifier
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onToggleControls
            )
            .padding(horizontal = 24.dp, vertical = 20.dp)
    ) {
        MediaInfo(
            media = media,
            horizontalAlignment = Alignment.Start,
            modifier = Modifier.fillMaxWidth()
        )

        if (mediaItem != null) {
            Spacer(Modifier.height(16.dp))
            PlayerLyricsLine(
                mediaId = mediaItem.mediaId,
                enabled = PlayerPreferences.lyricsPlayerLine,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}
