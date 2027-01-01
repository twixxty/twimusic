package app.vitune.android.ui.screens.player

import android.content.res.Configuration
import androidx.annotation.DrawableRes
import androidx.compose.runtime.collectAsState
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDp
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.updateTransition
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import coil3.compose.AsyncImage
import coil3.request.crossfade
import app.vitune.android.utils.thumbnail
import app.vitune.android.BuildConfig
import app.vitune.android.utils.TrackRecomposition
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.ripple
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.layout.layout
import kotlin.math.roundToInt
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.zIndex
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.fastForEachIndexed
import androidx.media3.common.Player
import app.vitune.android.Database
import app.vitune.android.LocalPlayerServiceBinder
import app.vitune.android.R
import app.vitune.android.models.Album
import app.vitune.android.models.Artist
import app.vitune.android.models.ui.UiMedia
import app.vitune.android.preferences.AppearancePreferences
import app.vitune.android.preferences.PlayerPreferences
import app.vitune.android.service.LOCAL_KEY_PREFIX
import app.vitune.android.service.PlayerService
import app.vitune.android.utils.getAppIcon
import app.vitune.android.ui.components.FadingRow
import app.vitune.android.ui.components.LocalMenuState
import app.vitune.android.ui.components.SeekBar
import app.vitune.android.ui.components.themed.BigIconButton
import app.vitune.android.ui.components.themed.IconButton
import app.vitune.android.ui.components.themed.Menu
import app.vitune.android.ui.screens.albumRoute
import app.vitune.android.ui.screens.artistRoute
import app.vitune.android.utils.bold
import app.vitune.android.utils.color
import app.vitune.android.utils.forceSeekToNext
import app.vitune.android.utils.forceSeekToPrevious
import app.vitune.android.utils.secondary
import app.vitune.android.utils.semiBold
import app.vitune.core.ui.LocalAppearance
import app.vitune.core.ui.favoritesIcon
import app.vitune.core.ui.utils.px
import app.vitune.core.ui.utils.roundedShape
import app.vitune.core.ui.utils.songBundle
import app.vitune.providers.innertube.Innertube
import app.vitune.providers.innertube.models.bodies.BrowseBody
import app.vitune.providers.innertube.requests.artistPage
import coil3.request.ImageRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private val DefaultOffset = 24.dp

@Composable
fun Controls(
    media: UiMedia?,
    binder: PlayerService.Binder?,
    likedAt: Long?,
    setLikedAt: (Long?) -> Unit,
    shouldBePlaying: Boolean,
    position: Long,
    modifier: Modifier = Modifier,
    isShowingLyrics: Boolean = false,
    isLyricsFullscreen: Boolean = false,
    onToggleLyrics: (() -> Unit)? = null,
    layout: PlayerPreferences.PlayerLayout = PlayerPreferences.playerLayout,
    hero: CoverHeroState? = null,
    onOpenLyricsMenu: (() -> Unit)? = null,
    mediaInfoModifier: Modifier = Modifier,
    isBleedMode: Boolean = false,
    isSpotifyCanvas: Boolean = false,
    classicLeftActions: List<PlayerPreferences.PlayerBottomAction> = emptyList(),
    classicRightActions: List<PlayerPreferences.PlayerBottomAction> = emptyList(),
    headerActions: List<PlayerPreferences.PlayerBottomAction> = emptyList(),
    isActionActive: (PlayerPreferences.PlayerBottomAction) -> Boolean = { false },
    isActionEnabled: (PlayerPreferences.PlayerBottomAction) -> Boolean = { true },
    onActionClick: (PlayerPreferences.PlayerBottomAction) -> Unit = {},
    onToggleLyricsFullscreen: (() -> Unit)? = null
) {
    if (BuildConfig.DEBUG) {
        TrackRecomposition("Controls")
    }

    val shouldBePlayingTransition = updateTransition(
        targetState = shouldBePlaying,
        label = "shouldBePlaying"
    )

    val playButtonRadius by shouldBePlayingTransition.animateDp(
        transitionSpec = { tween(durationMillis = 100, easing = LinearEasing) },
        label = "playPauseRoundness",
        targetValueByState = { if (it) 16.dp else 32.dp }
    )

    if (media != null && binder != null) when (layout) {
        PlayerPreferences.PlayerLayout.Classic -> ClassicControls(
            media = media,
            binder = binder,
            shouldBePlaying = shouldBePlaying,
            position = position,
            likedAt = likedAt,
            setLikedAt = setLikedAt,
            isShowingLyrics = isShowingLyrics,
            isLyricsFullscreen = isLyricsFullscreen,
            onToggleLyrics = onToggleLyrics,
            hero = hero,
            onOpenLyricsMenu = onOpenLyricsMenu,
            mediaInfoModifier = mediaInfoModifier,
            isSpotifyCanvas = isSpotifyCanvas,
            leftActions = classicLeftActions,
            rightActions = classicRightActions,
            headerActions = headerActions,
            isActionActive = isActionActive,
            isActionEnabled = isActionEnabled,
            onActionClick = onActionClick,
            modifier = modifier
        )

        PlayerPreferences.PlayerLayout.Modern -> ModernControls(
            media = media,
            binder = binder,
            shouldBePlaying = shouldBePlaying,
            position = position,
            likedAt = likedAt,
            setLikedAt = setLikedAt,
            playButtonRadius = playButtonRadius,
            isShowingLyrics = isShowingLyrics,
            isLyricsFullscreen = isLyricsFullscreen,
            onToggleLyrics = onToggleLyrics,
            hero = hero,
            onOpenLyricsMenu = onOpenLyricsMenu,
            mediaInfoModifier = mediaInfoModifier,
            isSpotifyCanvas = isSpotifyCanvas,
            headerActions = headerActions,
            isActionActive = isActionActive,
            isActionEnabled = isActionEnabled,
            onActionClick = onActionClick,
            modifier = modifier
        )

        PlayerPreferences.PlayerLayout.Expressive -> ExpressiveControls(
            media = media,
            binder = binder,
            shouldBePlaying = shouldBePlaying,
            position = position,
            likedAt = likedAt,
            setLikedAt = setLikedAt,
            playButtonRadius = playButtonRadius,
            isShowingLyrics = isShowingLyrics,
            isLyricsFullscreen = isLyricsFullscreen,
            onToggleLyrics = onToggleLyrics,
            hero = hero,
            onOpenLyricsMenu = onOpenLyricsMenu,
            mediaInfoModifier = mediaInfoModifier,
            isSpotifyCanvas = isSpotifyCanvas,
            headerActions = headerActions,
            isActionActive = isActionActive,
            isActionEnabled = isActionEnabled,
            onActionClick = onActionClick,
            modifier = modifier
        )
    }
}


private object VerticalBoundsClipShape : Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: androidx.compose.ui.unit.Density
    ): Outline {
        val bleedX = with(density) { 24.dp.toPx() }
        return Outline.Rectangle(Rect(-bleedX, 0f, size.width + bleedX, size.height))
    }
}

@Composable
private fun LyricsHeaderArtworkSlot(
    binder: PlayerService.Binder,
    hero: CoverHeroState?,
    visible: Boolean,
    revealProgress: Float,
    onToggleLyrics: (() -> Unit)?,
    interactive: Boolean = visible,
    modifier: Modifier = Modifier
) {
    val headerContext = androidx.compose.ui.platform.LocalContext.current
    val headerSidePx = 140.dp.px
    val headerArtworkUri = binder.player.currentMediaItem?.mediaMetadata?.artworkUri
        ?: binder.player.mediaMetadata.artworkUri
    val headerRequest = remember(headerArtworkUri, headerSidePx) {
        headerArtworkUri?.let {
            coil3.request.ImageRequest.Builder(headerContext)
                .data(it.thumbnail(headerSidePx))
                .size(headerSidePx)
                .crossfade(false)
                .build()
        }
    }
    LaunchedEffect(headerRequest) {
        headerRequest?.let { coil3.SingletonImageLoader.get(headerContext).enqueue(it) }
    }
    if (!visible) return
    val appLogoErrorPainter = painterResource(id = AppearancePreferences.appLogo.iconDrawableRes)
    // Placed at its exact final 52dp position from frame 0 (never inside expandHorizontally) so
    // hero.onHeader measures once instead of bumping layoutTick on every animation frame.
    Box(
        modifier = modifier
            .size(52.dp)
            .let { if (hero != null) it.heroHeaderSlot(hero) else it }
            .clip(RoundedCornerShape(12.dp))
            .clickable(
                enabled = interactive,
                indication = null,
                interactionSource = remember { MutableInteractionSource() }
            ) {
                onToggleLyrics?.invoke()
            }
    ) {
        if (hero != null) SideEffect {
            if (hero.headerExpectedUri != headerArtworkUri) hero.headerExpectedUri = headerArtworkUri
        }
        AsyncImage(
            model = headerRequest,
            // No placeholder: while this loads the flying cover stays on screen.
            onSuccess = {
                if (hero != null && hero.headerReadyUri != headerArtworkUri) hero.headerReadyUri = headerArtworkUri
            },
            error = appLogoErrorPainter,
            onError = {
                if (hero != null && hero.headerReadyUri != headerArtworkUri) hero.headerReadyUri = headerArtworkUri
            },
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxSize()
                // Single-source-of-truth visibility gate for both lyrics and Spotify Canvas
                // corner covers: hidden immediately whenever the morph clone is in flight or
                // the sheet is collapsing so two covers never render simultaneously.
                .graphicsLayer {
                    alpha = if (hero != null) hero.headerArtAlpha() else revealProgress.coerceIn(0f, 1f)
                }
        )
    }
}

@Composable
private fun SmoothSeekBarSlot(
    visible: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val progress by animateFloatAsState(
        targetValue = if (visible) 1f else 0f,
        animationSpec = tween(durationMillis = 320, easing = FastOutSlowInEasing),
        label = "smoothSeekBarSlot"
    )
    // Measure at natural height and smoothly collapse only the reported layout height so the
    // player info and controls glide down to fill the freed space without jumping to 0 on frame 1.
    Box(
        modifier = modifier
            .fillMaxWidth()
            .graphicsLayer {
                if (progress < 0.999f) {
                    clip = true
                    shape = VerticalBoundsClipShape
                } else {
                    clip = false
                }
            }
            .layout { measurable, constraints ->
                val placeable = measurable.measure(constraints.copy(minHeight = 0))
                val p = progress
                val h = (placeable.height * p).roundToInt().coerceAtLeast(0)
                layout(placeable.width, h) {
                    placeable.placeWithLayer(0, 0) {
                        alpha = ((p - 0.15f) / 0.85f).coerceIn(0f, 1f)
                        translationY = (1f - p) * -6.dp.toPx()
                    }
                }
            }
    ) {
        if (visible || progress > 0.001f) {
            content()
        }
    }
}

@Composable
private fun rememberIsBuffering(binder: PlayerService.Binder): Boolean {
    var isBuffering by remember(binder.player) {
        mutableStateOf(binder.player.playbackState == Player.STATE_BUFFERING)
    }
    DisposableEffect(binder.player) {
        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                isBuffering = playbackState == Player.STATE_BUFFERING
            }
        }
        binder.player.addListener(listener)
        onDispose { binder.player.removeListener(listener) }
    }
    return isBuffering
}

private fun contrastOn(background: Color, preferred: Color): Color {
    val bgLum = background.luminance()
    val prefLum = preferred.luminance()
    val ratio = (maxOf(bgLum, prefLum) + 0.05f) / (minOf(bgLum, prefLum) + 0.05f)
    return if (ratio >= 3f) preferred else if (bgLum > 0.18f) Color(0xFF16171D) else Color.White
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun PlayerHeaderRow(
    media: UiMedia,
    binder: PlayerService.Binder,
    hero: CoverHeroState?,
    isShowingLyrics: Boolean,
    isLyricsFullscreen: Boolean,
    isSpotifyCanvas: Boolean,
    isLandscape: Boolean,
    onToggleLyrics: (() -> Unit)?,
    onOpenLyricsMenu: (() -> Unit)?,
    mediaInfoModifier: Modifier,
    headerActions: List<PlayerPreferences.PlayerBottomAction>,
    isActionActive: (PlayerPreferences.PlayerBottomAction) -> Boolean,
    isActionEnabled: (PlayerPreferences.PlayerBottomAction) -> Boolean,
    onActionClick: (PlayerPreferences.PlayerBottomAction) -> Unit,
    revealLabel: String,
    modifier: Modifier = Modifier
) {
    val (colorPalette) = LocalAppearance.current
    val showHeaderThumb = (isShowingLyrics || isSpotifyCanvas) && !isLandscape
    val headerReveal by animateFloatAsState(
        targetValue = if (showHeaderThumb) 1f else 0f,
        animationSpec = tween(durationMillis = HeroLyricsDurationMillis, easing = HeroEasing),
        label = revealLabel
    )
    val keepHeaderOffset = showHeaderThumb || headerReveal > 0.001f

    val headerMotion = remember { MotionScheme.expressive() }
    val headerRadiusSpec = remember(headerMotion) { headerMotion.fastSpatialSpec<Dp>() }
    val headerColorSpec = remember(headerMotion) { headerMotion.fastEffectsSpec<Color>() }
    val lyricsMenuVisible = isShowingLyrics && !isLyricsFullscreen

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier.fillMaxWidth()
    ) {
        Box(
            contentAlignment = Alignment.CenterStart,
            modifier = Modifier.weight(1f)
        ) {
            LyricsHeaderArtworkSlot(
                binder = binder,
                hero = hero,
                visible = keepHeaderOffset,
                interactive = showHeaderThumb,
                revealProgress = headerReveal,
                onToggleLyrics = onToggleLyrics,
                modifier = Modifier.align(Alignment.CenterStart)
            )
            MediaInfo(
                media = media,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = (66f * headerReveal).dp)
                    .then(mediaInfoModifier),
                horizontalAlignment = Alignment.Start
            )
        }

        if (headerActions.isNotEmpty() || lyricsMenuVisible) {
            Spacer(Modifier.width(12.dp))
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            headerActions.forEachIndexed { index, action ->
                if (index > 0) Spacer(Modifier.width(3.dp))
                val active = isActionActive(action)
                val enabled = isActionEnabled(action)
                val isLike = action == PlayerPreferences.PlayerBottomAction.Like
                val interactionSource = remember(action) { MutableInteractionSource() }
                val isPressed by interactionSource.collectIsPressedAsState()
                val hasLeftSibling = index > 0
                val hasRightSibling = index < headerActions.lastIndex || lyricsMenuVisible
                val leftRadius by animateDpAsState(
                    targetValue = when {
                        isPressed && (!hasRightSibling || hasLeftSibling) -> 8.dp
                        hasLeftSibling -> 6.dp
                        else -> 16.dp
                    },
                    animationSpec = headerRadiusSpec,
                    label = "headerLeftRadius_${action.name}"
                )
                val rightRadius by animateDpAsState(
                    targetValue = when {
                        isPressed && (!hasLeftSibling || hasRightSibling) -> 8.dp
                        hasRightSibling -> 6.dp
                        else -> 16.dp
                    },
                    animationSpec = headerRadiusSpec,
                    label = "headerRightRadius_${action.name}"
                )
                val containerTarget = when {
                    isLike -> colorPalette.background2
                    active -> colorPalette.accent
                    else -> colorPalette.background2
                }
                val iconTarget = when {
                    isLike -> if (active) colorPalette.favoritesIcon else colorPalette.textSecondary
                    active -> contrastOn(colorPalette.accent, colorPalette.onAccent)
                    else -> colorPalette.textSecondary
                }
                val containerColor by animateColorAsState(
                    targetValue = if (enabled) containerTarget else containerTarget.copy(alpha = containerTarget.alpha * 0.55f),
                    animationSpec = headerColorSpec,
                    label = "headerContainer_${action.name}"
                )
                val iconColor by animateColorAsState(
                    targetValue = if (enabled) iconTarget else iconTarget.copy(alpha = iconTarget.alpha * 0.38f),
                    animationSpec = headerColorSpec,
                    label = "headerIcon_${action.name}"
                )
                val iconRes = when (action) {
                    PlayerPreferences.PlayerBottomAction.Like ->
                        if (active) R.drawable.heart else R.drawable.heart_outline
                    PlayerPreferences.PlayerBottomAction.Repeat ->
                        if (active) R.drawable.repeat_on else R.drawable.repeat
                    else -> action.icon
                }
                val label = if (isLike) {
                    if (active) "Remove from favorites" else stringResource(R.string.like)
                } else {
                    action.displayName()
                }
                app.vitune.android.ui.components.themed.AccessibleTooltip(text = label) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(46.dp)
                            .clip(
                                RoundedCornerShape(
                                    topStart = leftRadius,
                                    bottomStart = leftRadius,
                                    topEnd = rightRadius,
                                    bottomEnd = rightRadius
                                )
                            )
                            .background(containerColor)
                            .clickable(
                                enabled = enabled,
                                interactionSource = interactionSource,
                                indication = ripple()
                            ) {
                                onActionClick(action)
                            }
                    ) {
                        Image(
                            painter = painterResource(getAppIcon(iconRes)),
                            contentDescription = label,
                            colorFilter = ColorFilter.tint(iconColor),
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            }

            AnimatedVisibility(
                visible = lyricsMenuVisible,
                enter = expandHorizontally(
                    animationSpec = tween(300, easing = FastOutSlowInEasing),
                    expandFrom = Alignment.Start
                ) + fadeIn(tween(250)),
                exit = shrinkHorizontally(
                    animationSpec = tween(250, easing = FastOutSlowInEasing),
                    shrinkTowards = Alignment.Start
                ) + fadeOut(tween(200))
            ) {
                val lyricsMenuInteractionSource = remember { MutableInteractionSource() }
                val isLyricsMenuPressed by lyricsMenuInteractionSource.collectIsPressedAsState()
                val lyricsLeftRadius by animateDpAsState(
                    targetValue = when {
                        isLyricsMenuPressed -> 8.dp
                        headerActions.isNotEmpty() -> 6.dp
                        else -> 16.dp
                    },
                    animationSpec = headerRadiusSpec,
                    label = "lyricsMenuLeftRadius"
                )
                val lyricsRightRadius by animateDpAsState(
                    targetValue = if (isLyricsMenuPressed && headerActions.isEmpty()) 8.dp else 16.dp,
                    animationSpec = headerRadiusSpec,
                    label = "lyricsMenuRightRadius"
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (headerActions.isNotEmpty()) Spacer(Modifier.width(3.dp))
                    app.vitune.android.ui.components.themed.AccessibleTooltip(text = "Lyrics options") {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(46.dp)
                                .clip(
                                    RoundedCornerShape(
                                        topStart = lyricsLeftRadius,
                                        bottomStart = lyricsLeftRadius,
                                        topEnd = lyricsRightRadius,
                                        bottomEnd = lyricsRightRadius
                                    )
                                )
                                .background(colorPalette.background2)
                                .clickable(
                                    interactionSource = lyricsMenuInteractionSource,
                                    indication = ripple()
                                ) {
                                    onOpenLyricsMenu?.invoke()
                                }
                        ) {
                            Image(
                                painter = painterResource(getAppIcon(R.drawable.ellipsis_horizontal)),
                                contentDescription = "Lyrics options",
                                colorFilter = ColorFilter.tint(colorPalette.textSecondary),
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Modifier.reportLyricsSpacerHeight(enabled: Boolean): Modifier {
    if (!enabled) return this
    val density = LocalDensity.current
    return onSizeChanged { size ->
        val dp = with(density) { size.height.toDp() }
        if (!PlayerLyricsLineState.controlsSpacerMeasured ||
            kotlin.math.abs(PlayerLyricsLineState.controlsSpacerHeight.value - dp.value) > 0.5f
        ) {
            PlayerLyricsLineState.controlsSpacerHeight = dp
            PlayerLyricsLineState.controlsSpacerMeasured = true
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ClassicControls(
    media: UiMedia,
    binder: PlayerService.Binder,
    shouldBePlaying: Boolean,
    position: Long,
    likedAt: Long?,
    setLikedAt: (Long?) -> Unit,
    modifier: Modifier = Modifier,
    isShowingLyrics: Boolean = false,
    isLyricsFullscreen: Boolean = false,
    onToggleLyrics: (() -> Unit)? = null,
    hero: CoverHeroState? = null,
    onOpenLyricsMenu: (() -> Unit)? = null,
    mediaInfoModifier: Modifier = Modifier,
    isSpotifyCanvas: Boolean = false,
    leftActions: List<PlayerPreferences.PlayerBottomAction> = emptyList(),
    rightActions: List<PlayerPreferences.PlayerBottomAction> = emptyList(),
    headerActions: List<PlayerPreferences.PlayerBottomAction> = emptyList(),
    isActionActive: (PlayerPreferences.PlayerBottomAction) -> Boolean = { false },
    isActionEnabled: (PlayerPreferences.PlayerBottomAction) -> Boolean = { true },
    onActionClick: (PlayerPreferences.PlayerBottomAction) -> Unit = {}
) = with(PlayerPreferences) {
    val (colorPalette) = LocalAppearance.current
    val isLandscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    val isCompactScreen = !isLandscape && LocalConfiguration.current.screenHeightDp < 640
    if (hero != null) DisposableEffect(hero) {
        onDispose { hero.clearHeader() }
    }

    val isGuest by binder.listenTogether.guestPlaybackLocked.collectAsState()
    var isMuted by remember(binder.player) { mutableStateOf(binder.player.volume == 0f) }
    val isBuffering = rememberIsBuffering(binder)

    val totalSideCount = leftActions.size + rightActions.size
    val sideButtonSize = if (totalSideCount > 3) 40.dp else 48.dp
    val sideIconSize = if (totalSideCount > 3) 20.dp else 24.dp
    val skipButtonSize = if (totalSideCount >= 5) 40.dp else 48.dp
    val skipIconSize = if (totalSideCount >= 5) 28.dp else 32.dp
    val centerGap = if (totalSideCount >= 5) 4.dp else 8.dp
    val baseButtonSize = if (isCompactScreen) {
        classicPlayButtonSize.dp.coerceAtMost(64.dp)
    } else {
        classicPlayButtonSize.dp
    }
    val buttonSize = if (totalSideCount >= 5) baseButtonSize.coerceAtMost(60.dp) else baseButtonSize

    val accentColor = colorPalette.accent
    val onAccentColor = contrastOn(accentColor, colorPalette.onAccent)

    val playPauseRoundness by animateDpAsState(
        targetValue = if (shouldBePlaying) buttonSize / 3 else buttonSize / 2,
        animationSpec = tween(durationMillis = 90, easing = LinearEasing),
        label = "classicPlayPauseRoundness"
    )

    val seekBarSection: @Composable () -> Unit = {
        SmoothSeekBarSlot(visible = isLandscape || !isShowingLyrics) {
            Column(modifier = Modifier.fillMaxWidth()) {
                if (!showSeekBarOnTop) {
                    Spacer(modifier = Modifier.height(12.dp))
                }
                SeekBar(
                    binder = binder,
                    position = position,
                    media = media,
                    color = colorPalette.accent
                )
                if (showSeekBarOnTop) {
                    Spacer(modifier = Modifier.height(12.dp))
                }
            }
        }
    }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = if (isLandscape) 16.dp else 24.dp)
    ) {
        // The lyric line lives inside the top spacer, so it never takes space from the controls.
        Box(
            contentAlignment = Alignment.BottomCenter,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .reportLyricsSpacerHeight(!isLandscape && !isShowingLyrics)
        ) {
            PlayerLyricsLine(
                mediaId = media.id,
                enabled = !isShowingLyrics,
                allowBackground = isLandscape || PlayerLyricsLineState.allowBackground,
                edgePadding = 0.dp,
                modifier = Modifier.wrapContentHeight(align = Alignment.Bottom, unbounded = true)
            )
        }

        if (showSeekBarOnTop) {
            seekBarSection()
        }

        // 1. Unified Expressive header row.
        PlayerHeaderRow(
            media = media,
            binder = binder,
            hero = hero,
            isShowingLyrics = isShowingLyrics,
            isLyricsFullscreen = isLyricsFullscreen,
            isSpotifyCanvas = isSpotifyCanvas,
            isLandscape = isLandscape,
            onToggleLyrics = onToggleLyrics,
            onOpenLyricsMenu = onOpenLyricsMenu,
            mediaInfoModifier = mediaInfoModifier,
            headerActions = headerActions,
            isActionActive = isActionActive,
            isActionEnabled = isActionEnabled,
            onActionClick = onActionClick,
            revealLabel = "classicHeaderReveal"
        )

        Spacer(modifier = Modifier.height(if (!isLandscape && isShowingLyrics) 12.dp else 16.dp))

        // 2. Metrolist VintageClassicControls transport row with customizable left/right slots.
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth()
        ) {
            leftActions.forEach { action ->
                ClassicSideActionButton(
                    action = action,
                    active = isActionActive(action),
                    enabled = isActionEnabled(action),
                    buttonSize = sideButtonSize,
                    iconSize = sideIconSize,
                    inactiveColor = colorPalette.text,
                    activeColor = if (action == PlayerPreferences.PlayerBottomAction.Like) {
                        colorPalette.favoritesIcon
                    } else {
                        colorPalette.accent
                    },
                    onClick = { onActionClick(action) },
                    modifier = Modifier.weight(1f)
                )
            }

            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.weight(1f)
            ) {
                app.vitune.android.ui.components.themed.AccessibleTooltip(text = "Previous") {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(skipButtonSize)
                            .clip(CircleShape)
                            .clickable(
                                enabled = !isGuest,
                                role = Role.Button,
                                interactionSource = remember { MutableInteractionSource() },
                                indication = ripple(bounded = true),
                                onClick = { if (!isGuest) binder.player.forceSeekToPrevious() }
                            )
                    ) {
                        Image(
                            painter = painterResource(getAppIcon(R.drawable.play_skip_back)),
                            contentDescription = "Previous",
                            colorFilter = ColorFilter.tint(
                                if (isGuest) colorPalette.text.copy(alpha = 0.38f) else colorPalette.text
                            ),
                            modifier = Modifier.size(skipIconSize)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.width(centerGap))

            val playDescription = when {
                isGuest -> if (isMuted) "Unmute" else "Mute"
                shouldBePlaying -> stringResource(R.string.pause)
                else -> stringResource(R.string.play)
            }
            val playIconSize = (buttonSize * 0.5f).coerceAtMost(38.dp)
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(buttonSize)
                    .clip(RoundedCornerShape(playPauseRoundness))
                    .background(accentColor)
                    .semantics { contentDescription = playDescription }
                    .clickable(
                        role = Role.Button,
                        interactionSource = remember { MutableInteractionSource() },
                        indication = ripple(bounded = true, color = onAccentColor),
                        onClick = {
                            if (isGuest) {
                                if (binder.player.volume == 0f) {
                                    binder.player.volume = 1f
                                    isMuted = false
                                } else {
                                    binder.player.volume = 0f
                                    isMuted = true
                                }
                            } else {
                                if (shouldBePlaying) binder.player.pause()
                                else {
                                    if (binder.player.playbackState == Player.STATE_IDLE) binder.player.prepare()
                                    binder.player.play()
                                }
                            }
                        }
                    )
            ) {
                when {
                    isGuest -> Image(
                        painter = painterResource(getAppIcon(if (isMuted) R.drawable.volume_mute else R.drawable.volume_up)),
                        contentDescription = null,
                        colorFilter = ColorFilter.tint(onAccentColor),
                        modifier = Modifier.size((buttonSize * 0.45f).coerceAtMost(34.dp))
                    )
                    classicShowLoadingIndicator && isBuffering -> LoadingIndicator(
                        color = onAccentColor,
                        modifier = Modifier.size((buttonSize * 0.5f).coerceAtMost(36.dp))
                    )
                    else -> AnimatedPlayPauseButton(
                        playing = shouldBePlaying,
                        color = onAccentColor,
                        modifier = Modifier.size(playIconSize)
                    )
                }
            }

            Spacer(modifier = Modifier.width(centerGap))

            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.weight(1f)
            ) {
                app.vitune.android.ui.components.themed.AccessibleTooltip(text = "Next") {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(skipButtonSize)
                            .clip(CircleShape)
                            .clickable(
                                enabled = !isGuest,
                                role = Role.Button,
                                interactionSource = remember { MutableInteractionSource() },
                                indication = ripple(bounded = true),
                                onClick = { if (!isGuest) binder.player.forceSeekToNext() }
                            )
                    ) {
                        Image(
                            painter = painterResource(getAppIcon(R.drawable.play_skip_forward)),
                            contentDescription = "Next",
                            colorFilter = ColorFilter.tint(
                                if (isGuest) colorPalette.text.copy(alpha = 0.38f) else colorPalette.text
                            ),
                            modifier = Modifier.size(skipIconSize)
                        )
                    }
                }
            }

            rightActions.forEach { action ->
                ClassicSideActionButton(
                    action = action,
                    active = isActionActive(action),
                    enabled = isActionEnabled(action),
                    buttonSize = sideButtonSize,
                    iconSize = sideIconSize,
                    inactiveColor = colorPalette.text,
                    activeColor = if (action == PlayerPreferences.PlayerBottomAction.Like) {
                        colorPalette.favoritesIcon
                    } else {
                        colorPalette.accent
                    },
                    onClick = { onActionClick(action) },
                    modifier = Modifier.weight(1f)
                )
            }
        }

        if (!showSeekBarOnTop) {
            seekBarSection()
        }

        Spacer(modifier = Modifier.height(8.dp))
    }
}

@Composable
private fun ClassicSideActionButton(
    action: PlayerPreferences.PlayerBottomAction,
    active: Boolean,
    enabled: Boolean,
    buttonSize: Dp,
    iconSize: Dp,
    inactiveColor: Color,
    activeColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val label = action.displayName()
    val iconRes = when (action) {
        PlayerPreferences.PlayerBottomAction.Like ->
            if (active) R.drawable.heart else R.drawable.heart_outline
        PlayerPreferences.PlayerBottomAction.Repeat ->
            if (active) R.drawable.repeat_on else R.drawable.repeat
        else -> action.icon
    }
    val tint = when {
        !enabled -> inactiveColor.copy(alpha = 0.38f)
        active -> activeColor
        action == PlayerPreferences.PlayerBottomAction.Repeat -> inactiveColor.copy(alpha = 0.5f)
        else -> inactiveColor
    }
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
    ) {
        app.vitune.android.ui.components.themed.AccessibleTooltip(text = label) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(buttonSize)
                    .clip(CircleShape)
                    .semantics { contentDescription = label }
                    .clickable(
                        enabled = enabled,
                        role = Role.Button,
                        interactionSource = remember { MutableInteractionSource() },
                        indication = ripple(bounded = true, color = inactiveColor),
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
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ModernControls(
    media: UiMedia,
    binder: PlayerService.Binder,
    shouldBePlaying: Boolean,
    position: Long,
    likedAt: Long?,
    setLikedAt: (Long?) -> Unit,
    playButtonRadius: Dp,
    modifier: Modifier = Modifier,
    isShowingLyrics: Boolean = false,
    isLyricsFullscreen: Boolean = false,
    onToggleLyrics: (() -> Unit)? = null,
    controlHeight: Dp = 64.dp,
    hero: CoverHeroState? = null,
    onOpenLyricsMenu: (() -> Unit)? = null,
    mediaInfoModifier: Modifier = Modifier,
    isSpotifyCanvas: Boolean = false,
    headerActions: List<PlayerPreferences.PlayerBottomAction> = emptyList(),
    isActionActive: (PlayerPreferences.PlayerBottomAction) -> Boolean = { false },
    isActionEnabled: (PlayerPreferences.PlayerBottomAction) -> Boolean = { true },
    onActionClick: (PlayerPreferences.PlayerBottomAction) -> Unit = {}
) {
    if (BuildConfig.DEBUG) {
        TrackRecomposition("ModernControls")
    }
    if (hero != null) DisposableEffect(hero) {
        onDispose { hero.clearHeader() }
    }

    val previousButtonContent: @Composable RowScope.() -> Unit = {
        SkipButton(
            iconId = R.drawable.play_skip_back,
            onClick = binder.player::forceSeekToPrevious,
            modifier = Modifier
                .weight(1f)
                .height(64.dp),
            offsetOnPress = -DefaultOffset
        )
    }

    val likeButtonContent: @Composable RowScope.() -> Unit = {
        BigIconButton(
            iconId = if (likedAt == null) R.drawable.heart_outline else R.drawable.heart,
            onClick = {
                setLikedAt(if (likedAt == null) System.currentTimeMillis() else null)
            },
            modifier = Modifier.weight(1f)
        )
    }

    val isLandscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = if (isLandscape) 16.dp else 32.dp)
    ) {
        // The lyric line lives inside the top spacer, so it never takes space from the controls.
        Box(
            contentAlignment = Alignment.BottomCenter,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .reportLyricsSpacerHeight(!isLandscape && !isShowingLyrics)
        ) {
            // Measured without the (often tiny) height limit of the spacer, then bottom-aligned,
            // so it overflows upwards instead of being squeezed flat.
            PlayerLyricsLine(
                mediaId = media.id,
                enabled = !isShowingLyrics,
                allowBackground = isLandscape || PlayerLyricsLineState.allowBackground,
                edgePadding = 0.dp,
                modifier = Modifier.wrapContentHeight(align = Alignment.Bottom, unbounded = true)
            )
        }
        PlayerHeaderRow(
            media = media,
            binder = binder,
            hero = hero,
            isShowingLyrics = isShowingLyrics,
            isLyricsFullscreen = isLyricsFullscreen,
            isSpotifyCanvas = isSpotifyCanvas,
            isLandscape = isLandscape,
            onToggleLyrics = onToggleLyrics,
            onOpenLyricsMenu = onOpenLyricsMenu,
            mediaInfoModifier = mediaInfoModifier,
            headerActions = headerActions,
            isActionActive = isActionActive,
            isActionEnabled = isActionEnabled,
            onActionClick = onActionClick,
            revealLabel = "modernHeaderReveal"
        )
        val modernSpaceWeight by animateFloatAsState(
            targetValue = if (isLandscape || !isShowingLyrics) 1f else 0.0001f,
            animationSpec = tween(durationMillis = 320, easing = FastOutSlowInEasing),
            label = "modernSpaceWeight"
        )
        Spacer(modifier = Modifier.height(10.dp))
        Spacer(modifier = Modifier.weight(modernSpaceWeight))

        val playInteractionSource = remember { MutableInteractionSource() }
        val isPlayPressed by playInteractionSource.collectIsPressedAsState()

        val nextInteractionSource = remember { MutableInteractionSource() }
        val isNextPressed by nextInteractionSource.collectIsPressedAsState()

        val topPrevInteractionSource = remember { MutableInteractionSource() }
        val isTopPrevPressed by topPrevInteractionSource.collectIsPressedAsState()

        val motion = remember { MotionScheme.expressive() }
        val expressiveSpring = remember {
            spring<Float>(
                dampingRatio = 0.6f,
                stiffness = 500f
            )
        }
        val expressiveSpringDp = remember(motion) { motion.fastSpatialSpec<Dp>() }

        val hasTopPrev = PlayerPreferences.showLike

        val targetPlayWeight = when {
            isPlayPressed -> if (hasTopPrev) 2.2f else 2.6f
            isNextPressed || isTopPrevPressed -> if (hasTopPrev) 1.3f else 1.8f
            else -> if (hasTopPrev) 1.9f else 2.4f
        }

        val targetNextWeight = when {
            isNextPressed -> 0.9f
            isPlayPressed -> 0.4f
            isTopPrevPressed -> 0.5f
            else -> 0.6f
        }

        val targetPrevWeight = when {
            isTopPrevPressed -> 0.9f
            isPlayPressed -> 0.4f
            isNextPressed -> 0.5f
            else -> 0.6f
        }

        val playWeight by animateFloatAsState(targetPlayWeight, expressiveSpring, label = "playWeight")
        val nextWeight by animateFloatAsState(targetNextWeight, expressiveSpring, label = "nextWeight")
        val prevWeight by animateFloatAsState(targetPrevWeight, expressiveSpring, label = "prevWeight")

        val playScale by animateFloatAsState(
            targetValue = when {
                isPlayPressed -> 0.96f
                isNextPressed || isTopPrevPressed -> 0.98f
                else -> 1f
            },
            animationSpec = expressiveSpring,
            label = "playScale"
        )

        val nextScale by animateFloatAsState(
            targetValue = when {
                isNextPressed -> 0.96f
                isPlayPressed -> 0.98f
                else -> 1f
            },
            animationSpec = expressiveSpring,
            label = "nextScale"
        )

        val prevScale by animateFloatAsState(
            targetValue = when {
                isTopPrevPressed -> 0.96f
                isPlayPressed -> 0.98f
                else -> 1f
            },
            animationSpec = expressiveSpring,
            label = "prevScale"
        )

        val isCompactControl = controlHeight < 52.dp
        val currentPlayRadius by animateDpAsState(
            targetValue = when {
                isPlayPressed -> 8.dp
                isCompactControl -> if (shouldBePlaying) 14.dp else (controlHeight / 2)
                else -> if (shouldBePlaying) 20.dp else (controlHeight / 2)
            },
            animationSpec = expressiveSpringDp,
            label = "playRadius"
        )
        val currentNextRadius by animateDpAsState(
            targetValue = if (isNextPressed) 8.dp else (controlHeight / 2),
            animationSpec = expressiveSpringDp,
            label = "nextRadius"
        )
        val currentPrevRadius by animateDpAsState(
            targetValue = if (isTopPrevPressed) 8.dp else (controlHeight / 2),
            animationSpec = expressiveSpringDp,
            label = "prevRadius"
        )

        val isGuest by binder.listenTogether.guestPlaybackLocked.collectAsState()
        var isMuted by remember(binder.player) { mutableStateOf(binder.player.volume == 0f) }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(if (hasTopPrev) 4.dp else 8.dp)
        ) {
            if (hasTopPrev) {
                SkipButton(
                    iconId = R.drawable.play_skip_back,
                    enabled = !isGuest,
                    onClick = { if (!isGuest) binder.player.forceSeekToPrevious() },
                    modifier = Modifier
                        .height(controlHeight)
                        .weight(prevWeight),
                    interactionSource = topPrevInteractionSource,
                    scale = prevScale,
                    shape = currentPrevRadius.roundedShape
                )
            }
            if (isGuest) {
                MuteButton(
                    radius = currentPlayRadius,
                    isMuted = isMuted,
                    onClick = {
                        if (binder.player.volume == 0f) {
                            binder.player.volume = 1f
                            isMuted = false
                        } else {
                            binder.player.volume = 0f
                            isMuted = true
                        }
                    },
                    modifier = Modifier
                        .height(controlHeight)
                        .weight(playWeight),
                    interactionSource = playInteractionSource,
                    scale = playScale
                )
            } else {
                PlayButton(
                    radius = currentPlayRadius,
                    shouldBePlaying = shouldBePlaying,
                    modifier = Modifier
                        .height(controlHeight)
                        .weight(playWeight),
                    interactionSource = playInteractionSource,
                    scale = playScale
                )
            }
            SkipButton(
                iconId = R.drawable.play_skip_forward,
                enabled = !isGuest,
                onClick = { if (!isGuest) binder.player.forceSeekToNext() },
                modifier = Modifier
                    .height(controlHeight)
                    .weight(nextWeight),
                interactionSource = nextInteractionSource,
                scale = nextScale,
                shape = currentNextRadius.roundedShape
            )
        }
        val isLandscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
        SmoothSeekBarSlot(visible = isLandscape || !isShowingLyrics) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (PlayerPreferences.showLike || isGuest) likeButtonContent() else previousButtonContent()

                    Column(modifier = Modifier.weight(4f)) {
                        SeekBar(
                            binder = binder,
                            position = position,
                            media = media,
                            color = LocalAppearance.current.colorPalette.accent
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))
        Spacer(modifier = Modifier.weight(modernSpaceWeight))
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ExpressiveControls(
    media: UiMedia,
    binder: PlayerService.Binder,
    shouldBePlaying: Boolean,
    position: Long,
    likedAt: Long?,
    setLikedAt: (Long?) -> Unit,
    playButtonRadius: Dp,
    modifier: Modifier = Modifier,
    isShowingLyrics: Boolean = false,
    isLyricsFullscreen: Boolean = false,
    onToggleLyrics: (() -> Unit)? = null,
    controlHeight: Dp = 72.dp,
    hero: CoverHeroState? = null,
    onOpenLyricsMenu: (() -> Unit)? = null,
    mediaInfoModifier: Modifier = Modifier,
    isSpotifyCanvas: Boolean = false,
    headerActions: List<PlayerPreferences.PlayerBottomAction> = emptyList(),
    isActionActive: (PlayerPreferences.PlayerBottomAction) -> Boolean = { false },
    isActionEnabled: (PlayerPreferences.PlayerBottomAction) -> Boolean = { true },
    onActionClick: (PlayerPreferences.PlayerBottomAction) -> Unit = {}
) {
    val (colorPalette, typography) = LocalAppearance.current
    val isLandscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    val isBuffering = rememberIsBuffering(binder)

    if (BuildConfig.DEBUG) {
        TrackRecomposition("ExpressiveControls")
    }

    // The header slot is only meaningful for as long as this layout is on screen.
    if (hero != null) DisposableEffect(hero) {
        onDispose { hero.clearHeader() }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = if (isLandscape) 16.dp else 24.dp)
    ) {
        // The lyric line lives inside the top spacer, so it never takes space from the controls.
        Box(
            contentAlignment = Alignment.BottomCenter,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .reportLyricsSpacerHeight(!isLandscape && !isShowingLyrics)
        ) {
            // Measured without the (often tiny) height limit of the spacer, then bottom-aligned,
            // so it overflows upwards instead of being squeezed flat.
            PlayerLyricsLine(
                mediaId = media.id,
                enabled = !isShowingLyrics,
                allowBackground = isLandscape || PlayerLyricsLineState.allowBackground,
                edgePadding = 0.dp,
                modifier = Modifier.wrapContentHeight(align = Alignment.Bottom, unbounded = true)
            )
        }

        val showPlaybackControls = !isLyricsFullscreen || !isShowingLyrics
        val controlsProgress by animateFloatAsState(
            targetValue = if (showPlaybackControls) 1f else 0f,
            animationSpec = tween(durationMillis = 260, easing = FastOutSlowInEasing),
            label = "expressiveControlsProgress"
        )
        var controlsBlockHeightPx by remember { mutableIntStateOf(0) }

        // 1. Unified Expressive header row with customizable actions.
        PlayerHeaderRow(
            media = media,
            binder = binder,
            hero = hero,
            isShowingLyrics = isShowingLyrics,
            isLyricsFullscreen = isLyricsFullscreen,
            isSpotifyCanvas = isSpotifyCanvas,
            isLandscape = isLandscape,
            onToggleLyrics = onToggleLyrics,
            onOpenLyricsMenu = onOpenLyricsMenu,
            mediaInfoModifier = mediaInfoModifier,
            headerActions = headerActions,
            isActionActive = isActionActive,
            isActionEnabled = isActionEnabled,
            onActionClick = onActionClick,
            revealLabel = "expressiveHeaderReveal",
            modifier = Modifier
                .zIndex(1f)
                .graphicsLayer {
                    translationY = if (isShowingLyrics) {
                        (1f - controlsProgress) * controlsBlockHeightPx
                    } else 0f
                }
        )

        // 2. Playback Controls & Seekbar: always laid out at full height, animated purely on the GPU.
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .onSizeChanged { controlsBlockHeightPx = it.height }
                .graphicsLayer {
                    alpha = controlsProgress
                    translationY = (1f - controlsProgress) * 16.dp.toPx()
                }
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                // Generous breathing room between Title/Artist and Controls in lyrics page
                Spacer(modifier = Modifier.height(16.dp))

                // Primary Controls Row (Skip Prev, Center Play/Pause with text, Skip Next)
                val playInteractionSource = remember { MutableInteractionSource() }
                val isPlayPressed by playInteractionSource.collectIsPressedAsState()

                val nextInteractionSource = remember { MutableInteractionSource() }
                val isNextPressed by nextInteractionSource.collectIsPressedAsState()

                val topPrevInteractionSource = remember { MutableInteractionSource() }
                val isTopPrevPressed by topPrevInteractionSource.collectIsPressedAsState()

                val motion = remember { MotionScheme.expressive() }
                val expressiveSpring = remember {
                    spring<Float>(
                        dampingRatio = 0.6f,
                        stiffness = 500f
                    )
                }
                val expressiveSpringDp = remember(motion) { motion.fastSpatialSpec<Dp>() }

                val targetPlayWeight = when {
                    isPlayPressed -> 2.2f
                    isNextPressed || isTopPrevPressed -> 1.3f
                    else -> 1.9f
                }

                val targetNextWeight = when {
                    isNextPressed -> 0.9f
                    isPlayPressed -> 0.4f
                    isTopPrevPressed -> 0.5f
                    else -> 0.6f
                }

                val targetPrevWeight = when {
                    isTopPrevPressed -> 0.9f
                    isPlayPressed -> 0.4f
                    isNextPressed -> 0.5f
                    else -> 0.6f
                }

                val playWeight by animateFloatAsState(targetPlayWeight, expressiveSpring, label = "playWeight")
                val nextWeight by animateFloatAsState(targetNextWeight, expressiveSpring, label = "nextWeight")
                val prevWeight by animateFloatAsState(targetPrevWeight, expressiveSpring, label = "prevWeight")

                val playScale by animateFloatAsState(
                    targetValue = when {
                        isPlayPressed -> 0.96f
                        isNextPressed || isTopPrevPressed -> 0.98f
                        else -> 1f
                    },
                    animationSpec = expressiveSpring,
                    label = "playScale"
                )

                val nextScale by animateFloatAsState(
                    targetValue = when {
                        isNextPressed -> 0.96f
                        isPlayPressed -> 0.98f
                        else -> 1f
                    },
                    animationSpec = expressiveSpring,
                    label = "nextScale"
                )

                val prevScale by animateFloatAsState(
                    targetValue = when {
                        isTopPrevPressed -> 0.96f
                        isPlayPressed -> 0.98f
                        else -> 1f
                    },
                    animationSpec = expressiveSpring,
                    label = "prevScale"
                )

                val effectiveControlHeight = if (!isLandscape && LocalConfiguration.current.screenHeightDp < 640) {
                    64.dp
                } else controlHeight
                val isCompactControl = effectiveControlHeight < 52.dp
                val sideShape = androidx.compose.foundation.shape.RoundedCornerShape(effectiveControlHeight / 2)
                val sideButtonShapes = androidx.compose.material3.ButtonDefaults.shapes(shape = sideShape)
                val sideButtonColors = androidx.compose.material3.ButtonDefaults.filledTonalButtonColors(
                    containerColor = colorPalette.background2,
                    contentColor = colorPalette.text,
                    disabledContainerColor = colorPalette.background2.copy(alpha = 0.38f),
                    disabledContentColor = colorPalette.text.copy(alpha = 0.38f)
                )
                val currentPlayRadius by animateDpAsState(
                    targetValue = when {
                        isPlayPressed -> 8.dp
                        isCompactControl -> if (shouldBePlaying) 14.dp else (effectiveControlHeight / 2)
                        else -> if (shouldBePlaying) 20.dp else (effectiveControlHeight / 2)
                    },
                    animationSpec = expressiveSpringDp,
                    label = "playRadius"
                )

                val seekBarContent = @Composable {
                    SmoothSeekBarSlot(visible = isLandscape || !isShowingLyrics) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            if (!PlayerPreferences.showSeekBarOnTop) {
                                Spacer(modifier = Modifier.height(14.dp))
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                SeekBar(
                                    binder = binder,
                                    position = position,
                                    media = media,
                                    color = colorPalette.accent
                                )
                            }
                            if (PlayerPreferences.showSeekBarOnTop) {
                                Spacer(modifier = Modifier.height(14.dp))
                            }
                        }
                    }
                }

                if (PlayerPreferences.showSeekBarOnTop) {
                    seekBarContent()
                }

                val isGuest by binder.listenTogether.guestPlaybackLocked.collectAsState()
                var isMuted by remember(binder.player) { mutableStateOf(binder.player.volume == 0f) }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    app.vitune.android.ui.components.themed.AccessibleTooltip(
                        text = "Previous",
                        modifier = Modifier
                            .height(effectiveControlHeight)
                            .weight(prevWeight)
                    ) {
                        androidx.compose.material3.FilledTonalButton(
                            onClick = { if (!isGuest) binder.player.forceSeekToPrevious() },
                            enabled = !isGuest,
                            shapes = sideButtonShapes,
                            interactionSource = topPrevInteractionSource,
                            colors = sideButtonColors,
                            contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            Image(
                                painter = painterResource(getAppIcon(R.drawable.play_skip_back)),
                                contentDescription = "Previous",
                                modifier = Modifier.size(24.dp),
                                colorFilter = ColorFilter.tint(
                                    if (!isGuest) colorPalette.text else colorPalette.text.copy(alpha = 0.38f)
                                )
                            )
                        }
                    }
                    if (isGuest) {
                        val muteLabel = if (isMuted) "Unmute" else "Mute"
                        app.vitune.android.ui.components.themed.AccessibleTooltip(
                            text = muteLabel,
                            modifier = Modifier
                                .height(effectiveControlHeight)
                                .weight(playWeight)
                        ) {
                            ExpressiveMuteButton(
                                radius = currentPlayRadius,
                                isMuted = isMuted,
                                onClick = {
                                    if (binder.player.volume == 0f) {
                                        binder.player.volume = 1f
                                        isMuted = false
                                    } else {
                                        binder.player.volume = 0f
                                        isMuted = true
                                    }
                                },
                                modifier = Modifier.fillMaxSize(),
                                interactionSource = playInteractionSource,
                                scale = playScale
                            )
                        }
                    } else {
                        val playLabel = if (shouldBePlaying) stringResource(R.string.pause) else stringResource(R.string.play)
                        app.vitune.android.ui.components.themed.AccessibleTooltip(
                            text = playLabel,
                            modifier = Modifier
                                .height(effectiveControlHeight)
                                .weight(playWeight)
                        ) {
                            ExpressivePlayButton(
                                radius = currentPlayRadius,
                                shouldBePlaying = shouldBePlaying,
                                showBuffering = PlayerPreferences.classicShowLoadingIndicator && isBuffering,
                                modifier = Modifier.fillMaxSize(),
                                interactionSource = playInteractionSource,
                                scale = playScale
                            )
                        }
                    }
                    app.vitune.android.ui.components.themed.AccessibleTooltip(
                        text = "Next",
                        modifier = Modifier
                            .height(effectiveControlHeight)
                            .weight(nextWeight)
                    ) {
                        androidx.compose.material3.FilledTonalButton(
                            onClick = { if (!isGuest) binder.player.forceSeekToNext() },
                            enabled = !isGuest,
                            shapes = sideButtonShapes,
                            interactionSource = nextInteractionSource,
                            colors = sideButtonColors,
                            contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            Image(
                                painter = painterResource(getAppIcon(R.drawable.play_skip_forward)),
                                contentDescription = "Next",
                                modifier = Modifier.size(24.dp),
                                colorFilter = ColorFilter.tint(
                                    if (!isGuest) colorPalette.text else colorPalette.text.copy(alpha = 0.38f)
                                )
                            )
                        }
                    }
                }

                if (!PlayerPreferences.showSeekBarOnTop) {
                    seekBarContent()
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))
    }
}

@Composable
internal fun ExpressiveMuteButton(
    radius: Dp,
    isMuted: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    interactionSource: MutableInteractionSource = remember { MutableInteractionSource() },
    scale: Float = 1f
) {
    val (colorPalette, typography) = LocalAppearance.current

    Box(
        modifier = modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = 1f
            }
            .clip(radius.roundedShape)
            .background(colorPalette.accent)
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(bounded = true, color = colorPalette.onAccent),
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
            modifier = Modifier.padding(horizontal = 16.dp)
        ) {
            Image(
                painter = painterResource(getAppIcon(if (isMuted) R.drawable.volume_mute else R.drawable.volume_up)),
                contentDescription = null,
                colorFilter = ColorFilter.tint(colorPalette.onAccent),
                modifier = Modifier.size(24.dp)
            )
            Spacer(Modifier.width(8.dp))
            BasicText(
                text = if (isMuted) "Unmute" else "Mute",
                style = typography.m.bold.copy(color = colorPalette.onAccent)
            )
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun ExpressivePlayButton(
    radius: Dp,
    shouldBePlaying: Boolean,
    modifier: Modifier = Modifier,
    interactionSource: MutableInteractionSource = remember { MutableInteractionSource() },
    scale: Float = 1f,
    showBuffering: Boolean = false
) {
    val (colorPalette, typography) = LocalAppearance.current
    val binder = LocalPlayerServiceBinder.current

    Box(
        modifier = modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = 1f
            }
            .clip(radius.roundedShape)
            .background(colorPalette.accent)
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(bounded = true, color = colorPalette.onAccent),
                onClick = {
                    if (shouldBePlaying) binder?.player?.pause() else {
                        if (binder?.player?.playbackState == Player.STATE_IDLE) binder.player.prepare()
                        binder?.player?.play()
                    }
                }
            ),
        contentAlignment = Alignment.Center
    ) {
        AnimatedContent(
            targetState = when {
                showBuffering -> -1
                shouldBePlaying -> 1
                else -> 0
            },
            transitionSpec = {
                (fadeIn(tween(220)) + scaleIn(initialScale = 0.88f, animationSpec = tween(220)))
                    .togetherWith(fadeOut(tween(180)) + scaleOut(targetScale = 0.88f, animationSpec = tween(180)))
            },
            contentAlignment = Alignment.Center,
            label = "expressivePlayPauseWithText"
        ) { state ->
            if (state == -1) {
                LoadingIndicator(
                    color = contrastOn(colorPalette.accent, colorPalette.onAccent),
                    modifier = Modifier.size(34.dp)
                )
            } else {
                val isPlaying = state == 1
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                    modifier = Modifier.padding(horizontal = 16.dp)
                ) {
                    Image(
                        painter = painterResource(if (isPlaying) R.drawable.ms_pause else R.drawable.ms_play),
                        contentDescription = null,
                        colorFilter = ColorFilter.tint(colorPalette.onAccent),
                        modifier = Modifier.size(24.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    BasicText(
                        text = if (isPlaying) "Pause" else "Play",
                        style = typography.m.bold.copy(color = colorPalette.onAccent)
                    )
                }
            }
        }
    }
}

@Composable
internal fun SkipButton(
    @DrawableRes iconId: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    interactionSource: MutableInteractionSource = remember { MutableInteractionSource() },
    scale: Float = 1f,
    shape: Shape = 32.dp.roundedShape,
    offsetOnPress: Dp = 0.dp
) {
    val (colorPalette) = LocalAppearance.current
    val pressed by interactionSource.collectIsPressedAsState()
    val offset by animateDpAsState(
        targetValue = if (pressed && enabled) offsetOnPress else 0.dp,
        label = "skipOffset"
    )

    Box(
        modifier = modifier
            .graphicsLayer {
                scaleX = if (enabled) scale else 1f
                scaleY = 1f
                alpha = if (enabled) 1f else 0.38f
            }
            .let {
                if (offsetOnPress != 0.dp) {
                    it.offset { IntOffset(x = offset.roundToPx(), y = 0) }
                } else it
            }
            .clip(shape)
            .background(colorPalette.background2)
            .clickable(
                enabled = enabled,
                interactionSource = interactionSource,
                indication = ripple(bounded = true, color = colorPalette.text),
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        Image(
            painter = painterResource(getAppIcon(iconId)),
            contentDescription = null,
            modifier = Modifier.size(24.dp),
            colorFilter = ColorFilter.tint(colorPalette.text)
        )
    }
}

@Composable
private fun MuteButton(
    radius: Dp,
    isMuted: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    interactionSource: MutableInteractionSource = remember { MutableInteractionSource() },
    scale: Float = 1f
) {
    val (colorPalette) = LocalAppearance.current

    Box(
        modifier = modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = 1f
            }
            .clip(radius.roundedShape)
            .background(colorPalette.accent)
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(bounded = true, color = colorPalette.onAccent),
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        Image(
            painter = painterResource(getAppIcon(if (isMuted) R.drawable.volume_mute else R.drawable.volume_up)),
            contentDescription = null,
            colorFilter = ColorFilter.tint(colorPalette.onAccent),
            modifier = Modifier.size(32.dp)
        )
    }
}

@Composable
private fun PlayButton(
    radius: Dp,
    shouldBePlaying: Boolean,
    modifier: Modifier = Modifier,
    interactionSource: MutableInteractionSource = remember { MutableInteractionSource() },
    scale: Float = 1f
) {
    val (colorPalette) = LocalAppearance.current
    val binder = LocalPlayerServiceBinder.current

    Box(
        modifier = modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = 1f
            }
            .clip(radius.roundedShape)
            .background(colorPalette.accent)
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(bounded = true, color = colorPalette.onAccent),
                onClick = {
                    if (shouldBePlaying) binder?.player?.pause() else {
                        if (binder?.player?.playbackState == Player.STATE_IDLE) binder.player.prepare()
                        binder?.player?.play()
                    }
                }
            ),
        contentAlignment = Alignment.Center
    ) {
        AnimatedPlayPauseButton(
            playing = shouldBePlaying,
            color = colorPalette.onAccent,
            modifier = Modifier.size(32.dp)
        )
    }
}

@Composable
internal fun MediaInfo(
    media: UiMedia,
    modifier: Modifier = Modifier,
    horizontalAlignment: Alignment.Horizontal = Alignment.CenterHorizontally
) {
    val (colorPalette, typography) = LocalAppearance.current
    val menuState = LocalMenuState.current
    val binder = LocalPlayerServiceBinder.current

    var artistsInfo: List<Artist>? by remember { mutableStateOf(null) }
    var albumInfo: Album? by remember { mutableStateOf(null) }
    var maxHeight by rememberSaveable { mutableIntStateOf(0) }

    LaunchedEffect(media.id) {
        val currentMeta = binder?.player?.currentMediaItem
            ?.takeIf { it.mediaId == media.id }
            ?.mediaMetadata
        val extraAlbumId = currentMeta?.extras?.songBundle?.albumId?.takeIf { it.isNotBlank() }
        val metaAlbumTitle = currentMeta?.albumTitle?.toString()?.takeIf { it.isNotBlank() }
        val metaArtworkUrl = currentMeta?.artworkUri?.toString()?.takeIf { it.isNotBlank() }

        val (loadedArtists, loadedAlbum) = withContext(Dispatchers.IO) {
            val artists = Database
                .songArtists(media.id)
                .filter { !it.name.isNullOrBlank() }
                .distinctBy { it.id }
                .takeIf { it.isNotEmpty() }
            val dbAlbum = Database.songAlbum(media.id)
                ?: extraAlbumId?.let {
                    Album(id = it, title = metaAlbumTitle, thumbnailUrl = metaArtworkUrl)
                }
            val resolvedAlbum = dbAlbum?.copy(
                title = dbAlbum.title?.takeIf { it.isNotBlank() } ?: metaAlbumTitle,
                thumbnailUrl = dbAlbum.thumbnailUrl?.takeIf { it.isNotBlank() } ?: metaArtworkUrl
            )
            artists to resolvedAlbum
        }
        artistsInfo = loadedArtists
        albumInfo = loadedAlbum
    }

    val isLeftAligned = horizontalAlignment == Alignment.Start
    val rowModifier = if (isLeftAligned) Modifier.fillMaxWidth() else Modifier.fillMaxWidth(0.75f)
    val arrangement = if (isLeftAligned) Arrangement.Start else Arrangement.Center
    val contentAlignment = if (isLeftAligned) Alignment.CenterStart else Alignment.Center

    val isLocalMedia = media.id.startsWith(LOCAL_KEY_PREFIX)
    val hasArtistRow = artistsInfo != null || media.artist.isNotBlank()
    val explicitOnTitle = AppearancePreferences.explicitBadgeOnTitle || !hasArtistRow
    val autoScrollText = PlayerPreferences.playerTextMarquee

    val openArtistOrAlbum: (clickedArtistId: String?) -> Unit = { clickedArtistId ->
        val artists = artistsInfo.orEmpty()
        val album = albumInfo
        val showSheet = artists.size > 1 || (artists.isNotEmpty() && album != null)
        if (showSheet) {
            menuState.display {
                ArtistAlbumSheet(
                    artists = artists,
                    album = album,
                    isLocal = isLocalMedia,
                    onArtistClick = { artistId ->
                        menuState.hide()
                        artistRoute.global(artistId)
                    },
                    onAlbumClick = { albumId ->
                        menuState.hide()
                        albumRoute.global(albumId)
                    }
                )
            }
        } else if (clickedArtistId != null) {
            artistRoute.global(clickedArtistId)
        } else if (artists.size == 1) {
            artistRoute.global(artists.first().id)
        } else if (album != null) {
            albumRoute.global(album.id)
        }
    }

    Column(
        horizontalAlignment = horizontalAlignment,
        modifier = modifier
    ) {
        AnimatedContent(
            targetState = Triple(media.title, media.explicit, explicitOnTitle),
            transitionSpec = { fadeIn() togetherWith fadeOut() },
            contentAlignment = contentAlignment,
            label = "mediaTitle"
        ) { (title, explicit, onTitle) ->
            FadingRow(
                modifier = rowModifier,
                horizontalArrangement = arrangement,
                verticalAlignment = Alignment.CenterVertically,
                autoScroll = autoScrollText
            ) {
                BasicText(
                    text = title,
                    style = typography.xl.bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                if (explicit && onTitle) {
                    Spacer(Modifier.width(4.dp))

                    Image(
                        painter = painterResource(getAppIcon(R.drawable.explicit)),
                        contentDescription = "Explicit",
                        colorFilter = ColorFilter.tint(colorPalette.text),
                        modifier = Modifier.size(15.dp)
                    )
                }
            }
        }

        AnimatedContent(
            targetState = Triple(media, artistsInfo, explicitOnTitle),
            transitionSpec = { fadeIn() togetherWith fadeOut() },
            contentAlignment = contentAlignment,
            label = "mediaArtist"
        ) { (media, state, onTitle) ->
            val fallbackArtist = media.artist.trim().takeIf { it.isNotEmpty() }
            if (state != null) {
                FadingRow(
                    modifier = if (maxHeight > 0) rowModifier.heightIn(maxHeight.px.dp) else rowModifier,
                    horizontalArrangement = arrangement,
                    verticalAlignment = Alignment.CenterVertically,
                    autoScroll = autoScrollText
                ) {
                    state.fastForEachIndexed { i, artist ->
                        if (i == state.lastIndex && state.size > 1) BasicText(
                            text = " & ",
                            style = typography.s.semiBold.secondary
                        )

                        BasicText(
                            text = artist.name.orEmpty(),
                            style = typography.s.bold.secondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.clickable {
                                openArtistOrAlbum(artist.id)
                            }
                        )

                        if (i != state.lastIndex && i + 1 != state.lastIndex) BasicText(
                            text = ", ",
                            style = typography.s.semiBold.secondary
                        )
                    }

                    if (media.explicit && !onTitle) {
                        Spacer(Modifier.width(4.dp))

                        Image(
                            painter = painterResource(getAppIcon(R.drawable.explicit)),
                            contentDescription = "Explicit",
                            colorFilter = ColorFilter.tint(colorPalette.text),
                            modifier = Modifier.size(15.dp)
                        )
                    }
                }
            } else if (fallbackArtist != null) {
                val canOpenAlbum = albumInfo != null
                FadingRow(
                    modifier = rowModifier,
                    horizontalArrangement = arrangement,
                    verticalAlignment = Alignment.CenterVertically,
                    autoScroll = autoScrollText
                ) {
                    BasicText(
                        text = fallbackArtist,
                        style = typography.s.semiBold.secondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .onGloballyPositioned {
                                maxHeight = it.size.height
                            }
                            .let { mod ->
                                if (canOpenAlbum) mod.clickable { openArtistOrAlbum(null) } else mod
                            }
                    )

                    if (media.explicit && !onTitle) {
                        Spacer(Modifier.width(4.dp))

                        Image(
                            painter = painterResource(getAppIcon(R.drawable.explicit)),
                            contentDescription = "Explicit",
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
private fun ArtistAlbumSheet(
    artists: List<Artist>,
    album: Album?,
    isLocal: Boolean,
    onArtistClick: (String) -> Unit,
    onAlbumClick: (String) -> Unit
) {
    val (colorPalette, typography) = LocalAppearance.current
    val context = LocalContext.current
    val thumbSizePx = 48.dp.px
    val fetchedThumbs = remember(artists) { mutableStateMapOf<String, String>() }

    LaunchedEffect(artists, isLocal) {
        if (isLocal) return@LaunchedEffect
        artists.forEach { artist ->
            if (!artist.thumbnailUrl.isNullOrBlank() || artist.id.startsWith(LOCAL_KEY_PREFIX)) return@forEach
            val url = withContext(Dispatchers.IO) {
                runCatching {
                    Innertube.artistPage(BrowseBody(browseId = artist.id))
                        ?.getOrNull()
                        ?.thumbnail
                        ?.url
                        ?.takeIf { it.isNotBlank() }
                        ?.also { resolvedUrl ->
                            if (!app.vitune.android.preferences.DataPreferences.incognitoMode) {
                                Database.upsert(artist.copy(thumbnailUrl = resolvedUrl))
                            }
                        }
                }.getOrNull()
            }
            if (url != null) {
                fetchedThumbs[artist.id] = url
            }
        }
    }

    Menu {
        artists.forEach { artist ->
            val thumbUrl = artist.thumbnailUrl?.takeIf { it.isNotBlank() } ?: fetchedThumbs[artist.id]
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = { onArtistClick(artist.id) })
                    .padding(horizontal = 20.dp, vertical = 12.dp)
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(colorPalette.background2)
                ) {
                    if (thumbUrl != null) {
                        AsyncImage(
                            model = ImageRequest.Builder(context)
                                .data(thumbUrl.thumbnail(thumbSizePx))
                                .size(thumbSizePx)
                                .crossfade(true)
                                .build(),
                            contentDescription = artist.name,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Image(
                            painter = painterResource(getAppIcon(R.drawable.person)),
                            contentDescription = null,
                            colorFilter = ColorFilter.tint(colorPalette.textSecondary),
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }

                Spacer(Modifier.width(16.dp))

                Column(modifier = Modifier.weight(1f)) {
                    BasicText(
                        text = stringResource(R.string.go_to_artist),
                        style = typography.m.semiBold.color(colorPalette.text),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    artist.name?.takeIf { it.isNotBlank() }?.let { name ->
                        BasicText(
                            text = name,
                            style = typography.s.secondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        if (album != null) {
            val albumThumb = album.thumbnailUrl?.takeIf { it.isNotBlank() }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = { onAlbumClick(album.id) })
                    .padding(horizontal = 20.dp, vertical = 12.dp)
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(colorPalette.background2)
                ) {
                    if (albumThumb != null) {
                        AsyncImage(
                            model = ImageRequest.Builder(context)
                                .data(albumThumb.thumbnail(thumbSizePx))
                                .size(thumbSizePx)
                                .crossfade(true)
                                .build(),
                            contentDescription = album.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Image(
                            painter = painterResource(getAppIcon(R.drawable.disc)),
                            contentDescription = null,
                            colorFilter = ColorFilter.tint(colorPalette.textSecondary),
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }

                Spacer(Modifier.width(16.dp))

                Column(modifier = Modifier.weight(1f)) {
                    BasicText(
                        text = stringResource(R.string.player_go_to_album),
                        style = typography.m.semiBold.color(colorPalette.text),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    album.title?.takeIf { it.isNotBlank() }?.let { title ->
                        BasicText(
                            text = title,
                            style = typography.s.secondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}
