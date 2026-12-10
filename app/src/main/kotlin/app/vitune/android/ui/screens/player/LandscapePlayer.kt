package app.vitune.android.ui.screens.player

import android.text.format.Formatter
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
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
import app.vitune.core.ui.Dimensions
import app.vitune.core.ui.LocalAppearance
import app.vitune.core.ui.LocalIsTelevision
import app.vitune.core.ui.LocalTvMiniPlayerFocusRequester
import app.vitune.core.ui.applyTvFocusHighlight
import app.vitune.core.ui.collapsedPlayerProgressBar
import app.vitune.core.ui.favoritesIcon
import app.vitune.core.ui.utils.px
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
    val isGuest = binder.listenTogether.isGuestPlaybackLocked
    val pillShape = RoundedCornerShape(16.dp)
    val cardColor = if (colorPalette.isDark) {
        lerpColor(colorPalette.background1, colorPalette.background2, 0.45f)
    } else {
        lerpColor(colorPalette.background0, colorPalette.background1, 0.72f)
    }

    Box(
        contentAlignment = Alignment.TopCenter,
        modifier = modifier
            .fillMaxWidth()
            .padding(
                start = Dimensions.navigationRail.widthLandscape + 16.dp,
                end = 24.dp,
                top = topInset + 10.dp
            )
            .graphicsLayer { alpha = barAlpha }
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = applyTvFocusHighlight(
                modifier = Modifier
                    .widthIn(min = 240.dp, max = 360.dp)
                    .height(Dimensions.items.tvCollapsedPlayerHeight)
                    .let { if (tvFocusRequester != null) it.focusRequester(tvFocusRequester) else it },
                shape = pillShape,
                scaleOnFocus = 1.03f
            )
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
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = ripple(),
                    onClick = onExpand
                )
                .padding(horizontal = 8.dp)
        ) {
            AsyncImage(
                model = metadata.artworkUri?.thumbnail(Dimensions.thumbnails.song.px),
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

            if (!isGuest) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = applyTvFocusHighlight(
                        modifier = Modifier.size(30.dp),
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
                        modifier = Modifier.size(30.dp),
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
    heroCoverRadius: Float,
    heroHeaderRadius: Float,
    bottomCollapsedBound: Dp,
    windowInsets: WindowInsets,
    nestedScrollConnection: NestedScrollConnection,
    thumbnailContent: @Composable (Modifier, (() -> Unit)?) -> Unit,
    canvasContent: @Composable (Modifier, ((ImageBitmap?) -> Unit)?) -> Unit,
    lyricsContent: @Composable (Modifier) -> Unit,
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
            if (!controlsVisible) {
                yield()
                runCatching { surfaceFocusRequester.requestFocus() }
            } else if (requestPlayFocus) {
                yield()
                delay(40L)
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
            baseAppearance.copy(
                colorPalette = palette.copy(
                    background1 = Color.White.copy(alpha = 0.16f),
                    background2 = Color.White.copy(alpha = 0.22f),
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
        val topPadding = systemPadding.calculateTopPadding() + if (isTelevision) 20.dp else 14.dp
        val sideHorizontalPadding = if (isTelevision) 24.dp else 12.dp
        val maxCoverArtHeight = (maxHeight - topPadding - if (isTelevision) 48.dp else bottomCollapsedBound).coerceAtLeast(120.dp)
        val coverArtTargetSize = remember(maxWidth, maxCoverArtHeight) {
            val fromWidth = (maxWidth * 0.44f) - 48.dp
            minOf(fromWidth, maxCoverArtHeight).coerceAtLeast(120.dp)
        }

        val isWideLandscapeLayer = isWideStyle && !isBleedActive && staticUsesCanvasStyle
        val isWideCanvasActive = !isBleedActive && isCanvasActive && !isSquareCanvas

        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxSize()
                .padding(windowInsets.only(WindowInsetsSides.Horizontal).asPaddingValues())
                .padding(horizontal = sideHorizontalPadding)
        ) {
            // Left Pane: Cover Art / Wide Canvas / Bleed Gesture Surface
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .weight(0.95f)
                    .fillMaxHeight()
                    .padding(bottom = if (isTelevision) 16.dp else 64.dp)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = toggleControls
                    )
            ) {
                if (!isBleedActive) {
                    if (isWideLandscapeLayer || isWideCanvasActive) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .heroCanvasSlot(hero)
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .graphicsLayer {
                                        hero.applyCanvasLayer(
                                            scope = this,
                                            lyricsProgress = 0f,
                                            canvasProgress = canvasProgress,
                                            coverRadius = heroCoverRadius,
                                            headerRadius = heroHeaderRadius
                                        )
                                        compositingStrategy = CompositingStrategy.Offscreen
                                    }
                                    .drawWithContent {
                                        drawContent()
                                        drawRect(
                                            brush = Brush.horizontalGradient(
                                                0.0f to Color.Black,
                                                0.62f to Color.Black,
                                                1.0f to Color.Transparent
                                            ),
                                            blendMode = BlendMode.DstIn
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

                    if (!isWideLandscapeLayer) {
                        Box(
                            modifier = Modifier
                                .padding(horizontal = 24.dp, vertical = 12.dp)
                                .heroCoverSlot(hero)
                        ) {
                            Box(
                                modifier = Modifier.graphicsLayer {
                                    hero.applyCoverLayer(
                                        scope = this,
                                        lyricsProgress = 0f,
                                        canvasProgress = canvasProgress,
                                        coverRadius = heroCoverRadius,
                                        headerRadius = heroHeaderRadius
                                    )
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
                            .padding(horizontal = 24.dp, vertical = 12.dp)
                            .heroCoverSlot(hero)
                    ) {
                        Box(
                            modifier = Modifier.graphicsLayer {
                                hero.applyCoverLayer(
                                    scope = this,
                                    lyricsProgress = 0f,
                                    canvasProgress = canvasProgress,
                                    coverRadius = heroCoverRadius,
                                    headerRadius = heroHeaderRadius
                                )
                            }
                        ) {
                            thumbnailContent(Modifier.size(coverArtTargetSize), toggleControls)
                        }
                    }
                }

                if (isBleedVisible || isWideLandscapeLayer || (isWideCanvasActive && isVideoReady)) {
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
                        bottom = if (isTelevision) 20.dp else bottomCollapsedBound.coerceAtLeast(72.dp),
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

                                        if (openLyricsMenu != null) {
                                            Box(
                                                contentAlignment = Alignment.Center,
                                                modifier = applyTvFocusHighlight(
                                                    modifier = Modifier.size(38.dp),
                                                    shape = CircleShape
                                                )
                                                    .clip(CircleShape)
                                                    .background(translucentAppearance.colorPalette.background1)
                                                    .clickable(
                                                        interactionSource = remember { MutableInteractionSource() },
                                                        indication = ripple(),
                                                        onClick = openLyricsMenu
                                                    )
                                            ) {
                                                Image(
                                                    painter = painterResource(getAppIcon(R.drawable.ellipsis_horizontal)),
                                                    contentDescription = null,
                                                    colorFilter = ColorFilter.tint(translucentAppearance.colorPalette.text),
                                                    modifier = Modifier.size(18.dp)
                                                )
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
                                binder = binder,
                                media = media,
                                duration = duration,
                                onShowLyrics = onToggleLyrics,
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
                    start = sideHorizontalPadding + 16.dp,
                    end = sideHorizontalPadding + 16.dp,
                    bottom = if (isTelevision) {
                        systemPadding.calculateBottomPadding() + 20.dp
                    } else {
                        bottomCollapsedBound.coerceAtLeast(64.dp) + 8.dp
                    }
                )
                .zIndex(5f)
        ) {
            if (binder != null && media != null) {
                CompositionLocalProvider(LocalAppearance provides translucentAppearance) {
                    LandscapeControlsPopupCard(
                        binder = binder,
                        media = media,
                        position = position,
                        shouldBePlaying = shouldBePlaying,
                        likedAt = likedAt,
                        setLikedAt = setLikedAt,
                        trackLoopEnabled = trackLoopEnabled,
                        onToggleTrackLoop = onToggleTrackLoop,
                        isShowingLyricsInLandscape = isShowingLyricsInLandscape,
                        onToggleLyrics = onToggleLyrics,
                        onOpenQueue = onOpenQueue,
                        onOpenMoreMenu = onOpenMoreMenu,
                        isTelevision = isTelevision,
                        playButtonFocusRequester = playButtonFocusRequester,
                        onInteraction = bumpInteraction
                    )
                }
            }
        }
    }
}

@Composable
private fun LandscapeControlsPopupCard(
    binder: PlayerService.Binder,
    media: UiMedia,
    position: Long,
    shouldBePlaying: Boolean,
    likedAt: Long?,
    setLikedAt: (Long?) -> Unit,
    trackLoopEnabled: Boolean,
    onToggleTrackLoop: () -> Unit,
    isShowingLyricsInLandscape: Boolean,
    onToggleLyrics: () -> Unit,
    onOpenQueue: () -> Unit,
    onOpenMoreMenu: () -> Unit,
    isTelevision: Boolean,
    playButtonFocusRequester: FocusRequester,
    onInteraction: () -> Unit,
    modifier: Modifier = Modifier
) {
    val (colorPalette) = LocalAppearance.current
    val isGuest = binder.listenTogether.isGuestPlaybackLocked
    val cardShape = RoundedCornerShape(24.dp)
    val cardBg = if (colorPalette.isDark) {
        Color.Black.copy(alpha = 0.78f)
    } else {
        colorPalette.background1.copy(alpha = 0.94f)
    }
    val playCornerRadius by animateDpAsState(
        targetValue = if (shouldBePlaying) 18.dp else 28.dp,
        animationSpec = tween(durationMillis = 150),
        label = "landscapePlayRadius"
    )

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .widthIn(max = if (isTelevision) 760.dp else 640.dp)
            .fillMaxWidth()
            .clip(cardShape)
            .background(cardBg)
            .border(1.dp, colorPalette.text.copy(alpha = 0.14f), cardShape)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onInteraction
            )
            .padding(horizontal = 24.dp, vertical = 16.dp)
    ) {
        // Controls row ABOVE the SeekBar
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(if (isTelevision) 12.dp else 10.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            if (isTelevision) {
                LandscapeControlActionIcon(
                    iconRes = if (likedAt != null) R.drawable.heart else R.drawable.heart_outline,
                    tint = if (likedAt != null) colorPalette.favoritesIcon else colorPalette.text,
                    onClick = {
                        onInteraction()
                        setLikedAt(if (likedAt == null) System.currentTimeMillis() else null)
                    }
                )
                LandscapeControlActionIcon(
                    iconRes = R.drawable.repeat,
                    tint = if (trackLoopEnabled) colorPalette.accent else colorPalette.textSecondary,
                    onClick = {
                        onInteraction()
                        onToggleTrackLoop()
                    }
                )
            } else {
                LandscapeControlActionIcon(
                    iconRes = if (likedAt != null) R.drawable.heart else R.drawable.heart_outline,
                    tint = if (likedAt != null) colorPalette.favoritesIcon else colorPalette.text,
                    onClick = {
                        onInteraction()
                        setLikedAt(if (likedAt == null) System.currentTimeMillis() else null)
                    }
                )
            }

            Spacer(Modifier.weight(1f))

            if (!isGuest) {
                LandscapeControlActionIcon(
                    iconRes = R.drawable.play_skip_back,
                    tint = colorPalette.text,
                    size = 44.dp,
                    iconSize = 22.dp,
                    onClick = {
                        onInteraction()
                        binder.player.forceSeekToPrevious()
                    }
                )

                Box(
                    contentAlignment = Alignment.Center,
                    modifier = applyTvFocusHighlight(
                        modifier = Modifier
                            .size(width = 76.dp, height = 50.dp)
                            .focusRequester(playButtonFocusRequester),
                        shape = RoundedCornerShape(playCornerRadius),
                        focusedBorderColor = colorPalette.onAccent,
                        scaleOnFocus = 1.08f
                    )
                        .clip(RoundedCornerShape(playCornerRadius))
                        .background(colorPalette.accent)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = ripple(),
                            onClick = {
                                onInteraction()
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
                        color = colorPalette.onAccent,
                        modifier = Modifier.size(26.dp)
                    )
                }

                LandscapeControlActionIcon(
                    iconRes = R.drawable.play_skip_forward,
                    tint = colorPalette.text,
                    size = 44.dp,
                    iconSize = 22.dp,
                    onClick = {
                        onInteraction()
                        binder.player.forceSeekToNext()
                    }
                )
            } else {
                var isMuted by remember { mutableStateOf(binder.player.volume == 0f) }
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = applyTvFocusHighlight(
                        modifier = Modifier
                            .size(width = 76.dp, height = 50.dp)
                            .focusRequester(playButtonFocusRequester),
                        shape = CircleShape,
                        focusedBorderColor = colorPalette.onAccent,
                        scaleOnFocus = 1.08f
                    )
                        .clip(CircleShape)
                        .background(colorPalette.accent)
                        .clickable {
                            onInteraction()
                            if (binder.player.volume == 0f) {
                                binder.player.volume = 1f
                                isMuted = false
                            } else {
                                binder.player.volume = 0f
                                isMuted = true
                            }
                        }
                ) {
                    Image(
                        painter = painterResource(getAppIcon(if (isMuted) R.drawable.volume_mute else R.drawable.volume_up)),
                        contentDescription = null,
                        colorFilter = ColorFilter.tint(colorPalette.onAccent),
                        modifier = Modifier.size(24.dp)
                    )
                }
            }

            Spacer(Modifier.weight(1f))

            LandscapeControlActionIcon(
                iconRes = R.drawable.text,
                tint = if (isShowingLyricsInLandscape) colorPalette.accent else colorPalette.textSecondary,
                onClick = {
                    onInteraction()
                    onToggleLyrics()
                }
            )

            if (isTelevision) {
                LandscapeControlActionIcon(
                    iconRes = R.drawable.shuffle,
                    tint = colorPalette.textSecondary,
                    onClick = {
                        onInteraction()
                        binder.player.shuffleQueue()
                    }
                )
                LandscapeControlActionIcon(
                    iconRes = R.drawable.playlist,
                    tint = colorPalette.text,
                    onClick = {
                        onInteraction()
                        onOpenQueue()
                    }
                )
                LandscapeControlActionIcon(
                    iconRes = R.drawable.ellipsis_horizontal,
                    tint = colorPalette.text,
                    onClick = {
                        onInteraction()
                        onOpenMoreMenu()
                    }
                )
            }
        }

        Spacer(Modifier.height(14.dp))

        // SeekBar AT THE BOTTOM of the controls overlay
        SeekBar(
            binder = binder,
            position = position,
            media = media,
            alwaysShowDuration = true,
            color = colorPalette.text,
            backgroundColor = colorPalette.background2,
            style = PlayerPreferences.seekBarStyle,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
private fun LandscapeControlActionIcon(
    iconRes: Int,
    tint: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 40.dp,
    iconSize: Dp = 20.dp
) {
    val (colorPalette) = LocalAppearance.current
    Box(
        contentAlignment = Alignment.Center,
        modifier = applyTvFocusHighlight(
            modifier = modifier.size(size),
            shape = CircleShape,
            scaleOnFocus = 1.1f
        )
            .clip(CircleShape)
            .background(colorPalette.background1)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = ripple(),
                onClick = onClick
            )
    ) {
        Image(
            painter = painterResource(getAppIcon(iconRes)),
            contentDescription = null,
            colorFilter = ColorFilter.tint(tint),
            modifier = Modifier.size(iconSize)
        )
    }
}

@OptIn(UnstableApi::class, ExperimentalLayoutApi::class)
@Composable
private fun LandscapeSongInfoPane(
    binder: PlayerService.Binder?,
    media: UiMedia,
    duration: Long,
    onShowLyrics: () -> Unit,
    onToggleControls: () -> Unit,
    modifier: Modifier = Modifier
) {
    val (colorPalette, typography) = LocalAppearance.current
    val context = LocalContext.current

    var albumInfo by remember(media.id) { mutableStateOf<Info?>(null) }
    var format by remember(media.id) { mutableStateOf<Format?>(null) }
    var cachedBytes by remember(binder, media.id) {
        mutableLongStateOf(binder?.cache?.getCachedBytes(media.id, 0, -1) ?: 0L)
    }

    LaunchedEffect(media.id) {
        albumInfo = withContext(Dispatchers.IO) {
            Database.songAlbumInfo(media.id)
        }
    }

    LaunchedEffect(media.id) {
        Database.format(media.id).distinctUntilChanged().collectLatest { current ->
            if (current != null) format = current
        }
    }

    Column(
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.Start,
        modifier = modifier
            .verticalScroll(rememberScrollState())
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

        val resolvedAlbum = albumInfo?.name?.takeIf { it.isNotBlank() }
        if (resolvedAlbum != null) {
            Spacer(Modifier.height(10.dp))
            FadingRow(modifier = Modifier.fillMaxWidth()) {
                BasicText(
                    text = resolvedAlbum,
                    style = typography.s.medium.color(colorPalette.textSecondary),
                    maxLines = 1,
                    modifier = applyTvFocusHighlight(
                        modifier = Modifier,
                        shape = RoundedCornerShape(8.dp)
                    ).clickable(enabled = albumInfo?.id != null) {
                        albumInfo?.id?.let { albumRoute.global(it) }
                    }
                )
            }
        }

        Spacer(Modifier.height(20.dp))

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (duration != C.TIME_UNSET && duration > 0L) {
                InfoStatChip(
                    label = stringResource(R.string.duration),
                    value = formatAsDuration(duration)
                )
            }
            format?.bitrate?.takeIf { it > 0L }?.let { rate ->
                InfoStatChip(
                    label = stringResource(R.string.bitrate),
                    value = stringResource(R.string.format_kbps, rate / 1000)
                )
            }
            format?.contentLength?.takeIf { it > 0L }?.let { sizeBytes ->
                InfoStatChip(
                    label = stringResource(R.string.size),
                    value = Formatter.formatShortFileSize(context, sizeBytes)
                )
            }
            if (cachedBytes > 0L) {
                val pct = format?.contentLength?.takeIf { it > 0L }?.let {
                    " (${(cachedBytes.toFloat() / it * 100).roundToInt()}%)"
                }.orEmpty()
                InfoStatChip(
                    label = stringResource(R.string.cached),
                    value = Formatter.formatShortFileSize(context, cachedBytes) + pct
                )
            }
            format?.loudnessDb?.let { db ->
                InfoStatChip(
                    label = stringResource(R.string.loudness),
                    value = stringResource(R.string.format_db, "%.2f".format(db))
                )
            }
        }

        Spacer(Modifier.height(24.dp))

        SecondaryTextButton(
            text = stringResource(R.string.lyrics),
            onClick = onShowLyrics,
            modifier = applyTvFocusHighlight(
                modifier = Modifier,
                shape = RoundedCornerShape(16.dp)
            )
        )
    }
}

@Composable
private fun InfoStatChip(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    val (colorPalette, typography) = LocalAppearance.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(colorPalette.background1)
            .border(1.dp, colorPalette.textDisabled.copy(alpha = 0.18f), RoundedCornerShape(12.dp))
            .padding(horizontal = 12.dp, vertical = 6.dp)
    ) {
        BasicText(
            text = label,
            style = typography.xxs.semiBold.color(colorPalette.textSecondary)
        )
        BasicText(
            text = value,
            style = typography.xs.bold.color(colorPalette.text)
        )
    }
}
