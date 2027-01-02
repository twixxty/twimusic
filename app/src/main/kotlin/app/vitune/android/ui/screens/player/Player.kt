package app.vitune.android.ui.screens.player

import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.SeekableTransitionState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.rememberTransition
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.draw.blur
import androidx.compose.ui.zIndex
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.onSizeChanged
import androidx.core.view.WindowInsetsCompat
import app.vitune.android.ui.theme.LocalIsExpressiveTheme
import app.vitune.android.utils.FullScreenState
import app.vitune.android.ui.components.LavaLampBackground
import app.vitune.android.ui.components.BlurredArtworkBackground
import app.vitune.android.ui.components.FluidBackground
import app.vitune.android.ui.components.LiquidBackground
import app.vitune.android.utils.collectProvidedBitmapAsState
import app.vitune.android.BuildConfig
import app.vitune.android.utils.LagDiagnostics
import app.vitune.android.utils.TrackRecomposition
import app.vitune.android.canvas.BackgroundVideoView
import app.vitune.android.canvas.CanvasSource
import app.vitune.android.utils.innertube.InnerTubeXPlayer
import app.vitune.android.canvas.Motionartwork
import app.vitune.android.canvas.MotionartworkPlaybackCache
import app.vitune.android.canvas.AppleMusicMotionartworkProvider
import app.vitune.android.canvas.ViviMusicMotionartworkProvider
import app.vitune.android.canvas.TidalMotionartworkProvider
import app.vitune.android.canvas.SpotifyCanvasProvider
import app.vitune.android.canvas.validateMotionartworkMatch
import app.vitune.android.lyrics.LyricsUtils
import app.vitune.android.spotify.Spotify
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.UnknownHostException
import java.nio.channels.UnresolvedAddressException
import java.util.Locale
import androidx.compose.foundation.Image
import androidx.compose.ui.graphics.toArgb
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.luminance
import androidx.compose.runtime.produceState
import androidx.compose.ui.text.font.FontWeight
import app.vitune.android.preferences.AppearancePreferences
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.SnapshotMutationPolicy
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.neverEqualPolicy
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.layout
import kotlin.math.roundToInt
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.coerceAtMost
import androidx.compose.ui.unit.dp
import app.vitune.core.ui.favoritesIcon
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.common.Timeline
import androidx.media3.common.util.UnstableApi
import app.vitune.android.Database
import app.vitune.android.LocalPlayerServiceBinder
import app.vitune.android.R
import app.vitune.android.models.ui.toUiMedia
import app.vitune.android.preferences.PlayerPreferences
import app.vitune.android.query
import app.vitune.android.service.LoginRequiredException
import app.vitune.android.service.PlayableFormatNotFoundException
import app.vitune.android.service.PlayerService
import app.vitune.android.service.PrecacheService
import app.vitune.android.service.RestrictedVideoException
import app.vitune.android.service.UnplayableException
import app.vitune.android.service.VideoIdMismatchException
import app.vitune.android.service.isLocal
import app.vitune.android.transaction
import app.vitune.android.ui.components.BottomSheet
import app.vitune.android.ui.components.BottomSheetState
import app.vitune.android.ui.components.MaxSheetBounce
import app.vitune.android.ui.components.LocalMenuState
import app.vitune.android.ui.components.rememberBottomSheetState
import app.vitune.android.ui.components.themed.BaseMediaItemMenu
import app.vitune.android.ui.components.themed.IconButton
import app.vitune.android.ui.components.themed.SecondaryTextButton
import app.vitune.android.ui.components.themed.SleepTimerDialog
import app.vitune.android.ui.components.themed.SliderDialog
import app.vitune.android.ui.components.themed.SliderDialogBody
import app.vitune.android.ui.modifiers.PinchDirection
import app.vitune.android.ui.modifiers.onSwipe
import app.vitune.android.ui.modifiers.pinchToToggle
import app.vitune.android.utils.DisposableListener
import app.vitune.android.utils.Pip
import app.vitune.android.utils.forceSeekToNext
import app.vitune.android.utils.forceSeekToPrevious
import app.vitune.android.utils.impactHaptic
import app.vitune.android.utils.isInPip
import app.vitune.android.utils.positionAndDurationState
import app.vitune.android.utils.rememberEqualizerLauncher
import app.vitune.android.utils.rememberPipHandler
import app.vitune.android.utils.seamlessPlay
import app.vitune.android.utils.shuffleQueue
import app.vitune.android.utils.bold
import app.vitune.android.utils.getAppIcon
import app.vitune.android.utils.secondary
import app.vitune.android.utils.semiBold
import app.vitune.android.utils.shouldBePlaying
import app.vitune.android.ui.components.PlayerScrubState
import app.vitune.android.utils.thumbnail
import app.vitune.android.utils.windowState
import app.vitune.compose.persist.PersistMapCleanup
import app.vitune.compose.persist.findActivityNullable
import app.vitune.compose.routing.OnGlobalRoute
import app.vitune.core.ui.Dimensions
import app.vitune.core.ui.LocalAppearance
import app.vitune.core.ui.LocalIsTelevision
import app.vitune.core.ui.ThumbnailRoundness
import app.vitune.core.ui.collapsedPlayerProgressBar
import app.vitune.core.ui.utils.isLandscape
import app.vitune.core.ui.utils.px
import app.vitune.core.ui.utils.roundedShape
import app.vitune.core.ui.utils.songBundle
import app.vitune.providers.innertube.models.NavigationEndpoint
import coil3.compose.AsyncImage
import coil3.request.crossfade
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlin.math.absoluteValue
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.unit.IntSize

private fun Context.isMobileData(): Boolean {
    val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
    val net = cm.activeNetwork ?: return false
    val caps = cm.getNetworkCapabilities(net) ?: return false
    return caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)
}

@Composable
fun Player(
    layoutState: BottomSheetState,
    modifier: Modifier = Modifier,
    shape: RoundedCornerShape = RoundedCornerShape(
        topStart = 12.dp,
        topEnd = 12.dp
    ),
    windowInsets: WindowInsets = WindowInsets.systemBars
) = with(PlayerPreferences) {
    val context = LocalContext.current
    val menuState = LocalMenuState.current
    val [colorPalette, typography, thumbnailCornerSize] = LocalAppearance.current
    val binder = LocalPlayerServiceBinder.current

    val pipHandler = rememberPipHandler()

    PersistMapCleanup(prefix = "queue/suggestions")

    var mediaItem by remember(binder) {
        mutableStateOf(
            value = binder?.player?.currentMediaItem,
            policy = neverEqualPolicy()
        )
    }
    var shouldBePlaying by remember(binder) { mutableStateOf(binder?.player?.shouldBePlaying == true) }
    var isPlayingState by remember(binder) { mutableStateOf(binder?.player?.isPlaying == true) }

    var canvasArtwork by remember(mediaItem?.mediaId) { mutableStateOf<Motionartwork?>(null) }
    var spotifyCanvasUrl by remember(mediaItem?.mediaId) { mutableStateOf<String?>(null) }


    LaunchedEffect(
        mediaItem?.mediaId,
        PlayerPreferences.enableCanvas,
        PlayerPreferences.canvasLoadOnlyWifi,
        PlayerPreferences.canvasSourceOrder,
        PlayerPreferences.canvasSourceAppleMusic,
        PlayerPreferences.canvasSourceSpotify
    ) {
        canvasArtwork = null
        spotifyCanvasUrl = null

        val item = mediaItem ?: return@LaunchedEffect
        if (!PlayerPreferences.enableCanvas) return@LaunchedEffect
        if (PlayerPreferences.canvasLoadOnlyWifi && context.isMobileData()) return@LaunchedEffect

        val currentId = item.mediaId
        val rawTitle = item.mediaMetadata.title?.toString() ?: ""
        val title = LyricsUtils.cleanTitleForSearch(rawTitle).ifBlank { rawTitle }
        val rawArtist = item.mediaMetadata.artist?.toString() ?: ""
        val artist = rawArtist.replace(Regex("(?i)\\s*-\\s*topic$"), "").trim()
        val rawAlbum = item.mediaMetadata.albumTitle?.toString()?.trim().orEmpty()

        // Sources are tried one after another in the user's priority order; the first that has
        // something wins, the rest are never asked.
        val sources = PlayerPreferences.canvasSourcePriority
            .filter { PlayerPreferences.isCanvasSourceEnabled(it) }

        withContext(Dispatchers.IO) {
            val album = rawAlbum.ifBlank {
                runCatching { Database.songAlbumTitle(currentId) }.getOrNull().orEmpty()
            }
            for (source in sources) {
                when (source) {
                    CanvasSource.AppleMusic -> {
                        val artwork = MotionartworkPlaybackCache.get(currentId) ?: run {
                            val storefront = Locale.getDefault().country.lowercase(Locale.ROOT)
                                .takeIf { it.length == 2 } ?: "us"

                            val apple = runCatching {
                                (AppleMusicMotionartworkProvider.getBySongArtist(title, artist, album, storefront)
                                    ?: if (storefront != "us") AppleMusicMotionartworkProvider.getBySongArtist(title, artist, album, "us") else null)
                                    ?.takeIf { !it.preferredAnimationUrl.isNullOrBlank() && validateMotionartworkMatch(it, title, artist, album) }
                            }.getOrNull()
                            val tidal = apple ?: runCatching {
                                TidalMotionartworkProvider.getBySongArtist(title, artist, album)
                                    ?.takeIf { !it.preferredAnimationUrl.isNullOrBlank() && validateMotionartworkMatch(it, title, artist, album) }
                            }.getOrNull()
                            val resolved = tidal ?: runCatching {
                                ViviMusicMotionartworkProvider.getBySongArtist(title, artist, album)
                                    ?.takeIf { !it.preferredAnimationUrl.isNullOrBlank() && validateMotionartworkMatch(it, title, artist, album) }
                            }.getOrNull()
                            resolved?.also { MotionartworkPlaybackCache.put(currentId, it) }
                        }
                        if (artwork != null) {
                            withContext(Dispatchers.Main) { canvasArtwork = artwork }
                            break
                        }
                    }

                    CanvasSource.Spotify -> {
                        val durationSeconds = item.mediaMetadata.extras?.songBundle?.durationText
                            ?.split(':')
                            ?.mapNotNull { it.trim().toIntOrNull() }
                            ?.fold(0) { acc, part -> acc * 60 + part }
                        val spCanvas = SpotifyCanvasProvider.getCanvasUrlFromApi(title, artist, album, durationSeconds)
                            ?: runCatching {
                                // Only when signed in to Spotify in the app: direct lookup.
                                val token = Spotify.getValidToken()
                                val spTrackId = if (token != null) Spotify.searchTrackRest("$title $artist") else null
                                if (token != null && spTrackId != null) {
                                    SpotifyCanvasProvider.getCanvasUrl(spTrackId, token).getOrNull()
                                } else null
                            }.getOrNull()
                        if (spCanvas != null) {
                            withContext(Dispatchers.Main) { spotifyCanvasUrl = spCanvas }
                            break
                        }
                    }

                }
            }
        }
    }

    var likedAt by remember(mediaItem) {
        mutableStateOf(
            value = null,
            policy = object : SnapshotMutationPolicy<Long?> {
                override fun equivalent(a: Long?, b: Long?): Boolean {
                    mediaItem?.mediaId?.let { videoId ->
                        query {
                            Database.like(videoId, b)
                        }
                        app.vitune.android.utils.YouTubeSync.pushLikeToYouTube(videoId, b != null)
                    }
                    return a == b
                }
            }
        )
    }

    LaunchedEffect(mediaItem) {
        mediaItem?.mediaId?.let { mediaId ->
            Database
                .likedAt(mediaId)
                .distinctUntilChanged()
                .collect { likedAt = it }
        }
    }

    binder?.player.DisposableListener {
        object : Player.Listener {
            override fun onMediaItemTransition(newMediaItem: MediaItem?, reason: Int) {
                mediaItem = newMediaItem
                shouldBePlaying = player.shouldBePlaying
                isPlayingState = player.isPlaying
            }

            override fun onMediaMetadataChanged(mediaMetadata: MediaMetadata) {
                mediaItem = player.currentMediaItem
            }

            override fun onTimelineChanged(timeline: Timeline, reason: Int) {
                mediaItem = player.currentMediaItem
            }

            override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                shouldBePlaying = player.shouldBePlaying
                isPlayingState = player.isPlaying
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                shouldBePlaying = player.shouldBePlaying
                isPlayingState = player.isPlaying
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                isPlayingState = isPlaying
                shouldBePlaying = player.shouldBePlaying
            }
        }
    }

    val (position, duration) = binder?.player.positionAndDurationState()
    val metadata = remember(mediaItem) { mediaItem?.mediaMetadata }
    val extras = remember(metadata) { metadata?.extras?.songBundle }

    val horizontalBottomPaddingValues = windowInsets
        .union(WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal))
        .only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom)
        .asPaddingValues()
    val isTelevision = LocalIsTelevision.current
    val screenWidthDp = androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp
    val isLandscapeMode = isLandscape
    val alignMiniPlayerRight = isLandscape || screenWidthDp >= 600
    val miniPlayerMaxWidth = if (alignMiniPlayerRight) {
        minOf(520.dp, maxOf(360.dp, (screenWidthDp * 0.62f).dp))
    } else {
        520.dp
    }
    val miniTransition = PlayerPreferences.miniPlayerTransition
    val floatingPlayerMargin = rememberFloatingPlayerMargin()
    val floatingPlayerCornerRadius = rememberFloatingPlayerCornerRadius()
    // Classic and Morph slide the sheet up from the bar; Reveal grows a window out of the bar.
    // Only Morph flies the cover between the miniplayer and the player.
    val sheetSlides = !isTelevision && miniTransition != PlayerPreferences.MiniPlayerTransition.Reveal
    val coverFlies = sheetSlides && miniTransition == PlayerPreferences.MiniPlayerTransition.Morph
    val hero = remember { CoverHeroState() }
    LaunchedEffect(miniTransition) {
        hero.resetForTransitionChange()
    }

    OnGlobalRoute { if (!layoutState.collapsed) layoutState.collapseSoft() }

    if (mediaItem != null) Box(modifier = modifier.fillMaxSize()) {
        val miniCoverScale = animateFloatAsState(
            targetValue = if (PlayerPreferences.coverPauseShrink && !shouldBePlaying) 0.86f else 1f,
            animationSpec = tween(durationMillis = 700, easing = FastOutSlowInEasing),
            label = "miniCoverScale"
        )
        BottomSheet(
        state = layoutState,
        modifier = Modifier
            .align(Alignment.BottomCenter)
            .fillMaxSize()
            .graphicsLayer {
                if (isTelevision && layoutState.collapsed) alpha = 0f
            },
        verticalSlide = sheetSlides,
        settleHaptics = true,
        collapsedInteractionEnabled = !app.vitune.android.ui.components.themed.DrawerOverlayState.isOpen(),
        // Landscape on a phone / tablet morphs by clipping to the bar (below), like portrait.
        contentModifier = if (isTelevision && layoutState.progress < 0.999f) {
            val p = layoutState.progress.coerceIn(0f, 1f)
            val morphCorner = if (isTelevision) {
                androidx.compose.ui.unit.lerp(16.dp, 0.dp, p)
            } else {
                androidx.compose.ui.unit.lerp(floatingPlayerCornerRadius, 0.dp, p)
            }
            Modifier
                .fillMaxSize()
                .graphicsLayer {
                    transformOrigin = if (isTelevision) {
                        androidx.compose.ui.graphics.TransformOrigin(0.5f, 0.04f)
                    } else {
                        androidx.compose.ui.graphics.TransformOrigin(0.5f, 0.94f)
                    }
                    scaleX = androidx.compose.ui.util.lerp(if (isTelevision) 0.28f else 0.45f, 1f, p)
                    scaleY = androidx.compose.ui.util.lerp(if (isTelevision) 0.08f else 0.14f, 1f, p)
                    alpha = (p * 3f).coerceIn(0f, 1f)
                    this.shape = RoundedCornerShape(morphCorner)
                    clip = true
                }
        } else {
            Modifier.fillMaxSize()
        },
        onDismiss = {
            binder?.let { onDismiss(it) }
            layoutState.dismissSoft()
        },
        backHandlerEnabled = !menuState.isDisplayed,
        collapsedContent = { innerModifier ->
            if (!isTelevision) {
            val layoutDirection = androidx.compose.ui.platform.LocalLayoutDirection.current
            val cardRadius = floatingPlayerCornerRadius
            val cardShape = RoundedCornerShape(cardRadius)
            // Concentric with the card: the cover sits 8dp inside it.
            val miniCoverRadius = if (PlayerPreferences.floatingMiniPlayer) {
                (cardRadius - 8.dp).coerceAtLeast(6.dp)
            } else {
                thumbnailCornerSize
            }
            // The bar floats: it keeps a margin from the screen edges (and the system bars) and is
            // rounded all the way round, so it never looks boxy on round-cornered devices.
            val isFloatingMiniPlayer = PlayerPreferences.floatingMiniPlayer
            val miniNavBottomPadding = horizontalBottomPaddingValues.calculateBottomPadding()
            Box(
                contentAlignment = if (alignMiniPlayerRight) Alignment.BottomEnd else Alignment.BottomCenter,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(
                        start = horizontalBottomPaddingValues.calculateStartPadding(layoutDirection) +
                            floatingPlayerMargin,
                        end = horizontalBottomPaddingValues.calculateEndPadding(layoutDirection) +
                            floatingPlayerMargin,
                        bottom = if (isFloatingMiniPlayer) miniNavBottomPadding + floatingPlayerMargin else 0.dp
                    )
            ) {
            val isGuest = binder?.listenTogether?.guestPlaybackLocked?.collectAsState()?.value == true
            val canSwipeToSkip = !horizontalSwipeToClose && PlayerPreferences.miniPlayerSwipeToSkip && !isGuest
            val miniSwipeScope = rememberCoroutineScope()
            var miniSwipeOffsetX by remember { mutableFloatStateOf(0f) }
            var miniSwipeReturnJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
            val miniSwipeThresholdPx = with(androidx.compose.ui.platform.LocalDensity.current) { 80.dp.toPx() }
            LaunchedEffect(canSwipeToSkip) {
                if (!canSwipeToSkip) {
                    miniSwipeReturnJob?.cancel()
                    miniSwipeOffsetX = 0f
                }
            }
            Box(
                modifier = Modifier
                    .then(if (alignMiniPlayerRight) Modifier.widthIn(max = miniPlayerMaxWidth) else Modifier)
                    .fillMaxSize()
                    .let { modifier ->
                        if (horizontalSwipeToClose) modifier.onSwipe(
                            animateOffset = true,
                            onSwipeOut = { animationJob ->
                                binder?.let { onDismiss(it) }
                                animationJob.join()
                                layoutState.dismissSoft()
                            }
                        ) else if (canSwipeToSkip) {
                            modifier
                                .graphicsLayer { translationX = miniSwipeOffsetX }
                                .pointerInput(binder?.player, layoutDirection, miniSwipeThresholdPx) {
                                    detectHorizontalDragGestures(
                                        onDragStart = {
                                            miniSwipeReturnJob?.cancel()
                                            miniSwipeOffsetX = 0f
                                        },
                                        onDragEnd = {
                                            val logicalOffset = if (layoutDirection == androidx.compose.ui.unit.LayoutDirection.Rtl) {
                                                -miniSwipeOffsetX
                                            } else {
                                                miniSwipeOffsetX
                                            }
                                            val p = binder?.player
                                            if (p != null && p.mediaItemCount > 1) {
                                                if (logicalOffset < -miniSwipeThresholdPx) {
                                                    p.forceSeekToNext()
                                                } else if (logicalOffset > miniSwipeThresholdPx) {
                                                    p.forceSeekToPrevious()
                                                }
                                            }
                                            miniSwipeReturnJob?.cancel()
                                            miniSwipeReturnJob = miniSwipeScope.launch {
                                                androidx.compose.animation.core.Animatable(miniSwipeOffsetX).animateTo(
                                                    targetValue = 0f,
                                                    animationSpec = spring(
                                                        dampingRatio = Spring.DampingRatioMediumBouncy,
                                                        stiffness = Spring.StiffnessLow
                                                    )
                                                ) {
                                                    miniSwipeOffsetX = value
                                                }
                                            }
                                        },
                                        onDragCancel = {
                                            miniSwipeReturnJob?.cancel()
                                            miniSwipeReturnJob = miniSwipeScope.launch {
                                                androidx.compose.animation.core.Animatable(miniSwipeOffsetX).animateTo(
                                                    targetValue = 0f,
                                                    animationSpec = spring()
                                                ) {
                                                    miniSwipeOffsetX = value
                                                }
                                            }
                                        },
                                        onHorizontalDrag = { change, dragAmount ->
                                            miniSwipeOffsetX += dragAmount
                                            change.consume()
                                        }
                                    )
                                }
                        } else modifier
                    }
                    .graphicsLayer {
                        // Dipping below the resting place (bounce / pulling down) squashes the bar
                        // a little, anchored to the bottom edge.
                        val maxBounce = if (PlayerPreferences.miniPlayerBounce) {
                            MaxSheetBounce * PlayerPreferences.miniPlayerBounceIntensity.coerceIn(0f, 2f)
                        } else 0.dp
                        if (maxBounce > 0.dp) {
                            val dip = (layoutState.collapsedBound - layoutState.value).toPx()
                                .coerceIn(0f, maxBounce.toPx())
                            val squash = 1f - 0.07f * (dip / maxBounce.toPx())
                            scaleX = 1f - 0.04f * (dip / maxBounce.toPx())
                            scaleY = squash
                            transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.5f, 1f)
                        }
                    }
                    .let {
                        if (PlayerPreferences.floatingMiniPlayer) {
                            it.shadow(elevation = 8.dp, shape = cardShape, clip = false)
                        } else it
                    }
                    .clip(cardShape)
                    .background(
                        if (colorPalette.isDark) {
                            androidx.compose.ui.graphics.lerp(colorPalette.background0, colorPalette.background1, 0.40f)
                        } else {
                            androidx.compose.ui.graphics.lerp(colorPalette.background0, colorPalette.background1, 0.60f)
                        }
                    )
                    .drawBehind {
                        drawRect(
                            color = colorPalette.collapsedPlayerProgressBar,
                            topLeft = Offset.Zero,
                            size = Size(
                                width = if (duration != 0L) {
                                    size.width * (position.toFloat() / duration.absoluteValue.toFloat()).coerceIn(0f, 1f)
                                } else {
                                    0f
                                },
                                height = size.height
                            )
                        )
                    }
                    .then(innerModifier)
            ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.Top,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(bottom = if (isFloatingMiniPlayer) 0.dp else miniNavBottomPadding)
                    .height(Dimensions.items.collapsedPlayerHeight)
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.height(Dimensions.items.collapsedPlayerHeight)
                ) {
                    val miniCoverContext = androidx.compose.ui.platform.LocalContext.current
                    val miniCoverSizePx = Dimensions.thumbnails.song.px
                    val miniCoverArtwork = metadata?.artworkUri
                    val miniCoverRequest = remember(miniCoverArtwork, miniCoverSizePx) {
                        coil3.request.ImageRequest.Builder(miniCoverContext)
                            .data(miniCoverArtwork?.thumbnail(miniCoverSizePx))
                            .size(miniCoverSizePx)
                            .crossfade(false)
                            .build()
                    }
                    LaunchedEffect(miniCoverRequest) {
                        coil3.SingletonImageLoader.get(miniCoverContext).enqueue(miniCoverRequest)
                    }
                    AsyncImage(
                        model = miniCoverRequest,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .padding(start = MiniCoverInset)
                            .graphicsLayer {
                                alpha = if (coverFlies) hero.miniCoverAlpha() else 1f
                                val s = miniCoverScale.value.let { if (it.isFinite()) it.coerceIn(0.5f, 1.5f) else 1f }
                                scaleX = s
                                scaleY = s
                            }
                            .clip(RoundedCornerShape(miniCoverRadius))
                            .background(colorPalette.background0)
                            .size(MiniCoverSize)
                    )
                }

                Column(
                    verticalArrangement = Arrangement.Center,
                    modifier = Modifier
                        .height(Dimensions.items.collapsedPlayerHeight)
                        .weight(1f)
                ) {
                    val miniArtist = metadata?.artist?.toString()?.trim()?.takeIf { it.isNotEmpty() }
                    val hasMiniArtist = miniArtist != null
                    val explicitOnTitle = AppearancePreferences.explicitBadgeOnTitle || !hasMiniArtist
                    AnimatedContent(
                        targetState = Triple(
                            metadata?.title?.toString().orEmpty(),
                            extras?.explicit == true,
                            explicitOnTitle
                        ),
                        label = "",
                        transitionSpec = { fadeIn() togetherWith fadeOut() }
                    ) { (text, explicit, onTitle) ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            BasicText(
                                text = text,
                                style = typography.xs.semiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )

                            if (explicit && onTitle) {
                                Image(
                                    painter = painterResource(getAppIcon(R.drawable.explicit)),
                                    contentDescription = "Explicit",
                                    colorFilter = ColorFilter.tint(colorPalette.text),
                                    modifier = Modifier.size(15.dp)
                                )
                            }
                        }
                    }

                    AnimatedVisibility(visible = hasMiniArtist) {
                        AnimatedContent(
                            targetState = miniArtist.orEmpty(),
                            label = "",
                            transitionSpec = { fadeIn() togetherWith fadeOut() }
                        ) { text ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                BasicText(
                                    text = text,
                                    style = typography.xs.semiBold.secondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false)
                                )

                                if (extras?.explicit == true && !explicitOnTitle) {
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

                val useExpressiveMiniButtons =
                    LocalIsExpressiveTheme.current && PlayerPreferences.expressiveMiniPlayerButtons
                if (useExpressiveMiniButtons) {
                    val miniSecondaryBg = colorPalette.text.copy(alpha = if (colorPalette.isDark) 0.12f else 0.08f)
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .height(Dimensions.items.collapsedPlayerHeight)
                            .padding(end = (Dimensions.items.collapsedPlayerHeight - 36.dp) / 2)
                    ) {
                        if (isGuest) {
                            var isMuted by remember(binder?.player) { mutableStateOf(binder?.player?.volume == 0f) }
                            val muteLabel = if (isMuted) "Unmute" else "Mute"
                            app.vitune.android.ui.components.themed.AccessibleTooltip(text = muteLabel) {
                                MiniPlayerButton(
                                    onClick = {
                                        if (binder?.player?.volume == 0f) {
                                            binder?.player?.volume = 1f
                                            isMuted = false
                                        } else {
                                            binder?.player?.volume = 0f
                                            isMuted = true
                                        }
                                    },
                                    containerColor = if (isMuted) colorPalette.accent else miniSecondaryBg,
                                    size = 38.dp,
                                    restCornerRadius = 19.dp,
                                    pressedCornerRadius = 10.dp
                                ) {
                                    Image(
                                        painter = painterResource(getAppIcon(if (isMuted) R.drawable.volume_mute else R.drawable.volume_up)),
                                        contentDescription = muteLabel,
                                        colorFilter = ColorFilter.tint(if (isMuted) colorPalette.onAccent else colorPalette.text),
                                        modifier = Modifier.size(19.dp)
                                    )
                                }
                            }
                        } else {
                            AnimatedVisibility(visible = isShowingPrevButtonCollapsed) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    app.vitune.android.ui.components.themed.AccessibleTooltip(text = "Previous") {
                                        MiniPlayerButton(
                                            onClick = { binder?.player?.forceSeekToPrevious() },
                                            containerColor = miniSecondaryBg,
                                            size = 36.dp,
                                            restCornerRadius = 18.dp,
                                            pressedCornerRadius = 10.dp
                                        ) {
                                            Image(
                                                painter = painterResource(getAppIcon(R.drawable.play_skip_back)),
                                                contentDescription = "Previous",
                                                colorFilter = ColorFilter.tint(colorPalette.text),
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                    Spacer(modifier = Modifier.width(8.dp))
                                }
                            }

                            val miniPlayLabel = if (shouldBePlaying) stringResource(R.string.pause) else stringResource(R.string.play)
                            app.vitune.android.ui.components.themed.AccessibleTooltip(text = miniPlayLabel) {
                                MiniPlayerButton(
                                    onClick = {
                                        if (shouldBePlaying) binder?.player?.pause()
                                        else {
                                            if (binder?.player?.playbackState == Player.STATE_IDLE) binder.player.prepare()
                                            binder?.player?.play()
                                        }
                                    },
                                    containerColor = colorPalette.accent,
                                    size = 40.dp,
                                    restCornerRadius = if (shouldBePlaying) 14.dp else 20.dp,
                                    pressedCornerRadius = 10.dp
                                ) {
                                    AnimatedPlayPauseButton(
                                        playing = shouldBePlaying,
                                        color = colorPalette.onAccent,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.width(8.dp))

                            app.vitune.android.ui.components.themed.AccessibleTooltip(text = "Next") {
                                MiniPlayerButton(
                                    onClick = { binder?.player?.forceSeekToNext() },
                                    containerColor = miniSecondaryBg,
                                    size = 36.dp,
                                    restCornerRadius = 18.dp,
                                    pressedCornerRadius = 10.dp
                                ) {
                                    Image(
                                        painter = painterResource(getAppIcon(R.drawable.play_skip_forward)),
                                        contentDescription = "Next",
                                        colorFilter = ColorFilter.tint(colorPalette.text),
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                } else {
                    Spacer(modifier = Modifier.width(2.dp))

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.height(Dimensions.items.collapsedPlayerHeight)
                    ) {
                        if (isGuest) {
                            var isMuted by remember(binder?.player) { mutableStateOf(binder?.player?.volume == 0f) }
                            val muteLabel = if (isMuted) "Unmute" else "Mute"
                            app.vitune.android.ui.components.themed.AccessibleTooltip(text = muteLabel) {
                                IconButton(
                                    icon = if (isMuted) R.drawable.volume_mute else R.drawable.volume_up,
                                    color = colorPalette.text,
                                    onClick = {
                                        if (binder?.player?.volume == 0f) {
                                            binder?.player?.volume = 1f
                                            isMuted = false
                                        } else {
                                            binder?.player?.volume = 0f
                                            isMuted = true
                                        }
                                    },
                                    modifier = Modifier
                                        .padding(horizontal = 4.dp, vertical = 8.dp)
                                        .size(23.dp)
                                )
                            }
                        } else {
                            AnimatedVisibility(visible = isShowingPrevButtonCollapsed) {
                                app.vitune.android.ui.components.themed.AccessibleTooltip(text = "Previous") {
                                    IconButton(
                                        icon = R.drawable.play_skip_back,
                                        color = colorPalette.text,
                                        onClick = { binder?.player?.forceSeekToPrevious() },
                                        modifier = Modifier
                                            .padding(horizontal = 4.dp, vertical = 8.dp)
                                            .size(20.dp)
                                    )
                                }
                            }

                            val miniPlayLabel = if (shouldBePlaying) stringResource(R.string.pause) else stringResource(R.string.play)
                            app.vitune.android.ui.components.themed.AccessibleTooltip(text = miniPlayLabel) {
                                Box(
                                    modifier = Modifier
                                        .clickable(
                                            onClick = {
                                                if (shouldBePlaying) binder?.player?.pause()
                                                else {
                                                    if (binder?.player?.playbackState == Player.STATE_IDLE) binder.player.prepare()
                                                    binder?.player?.play()
                                                }
                                            },
                                            indication = ripple(bounded = false),
                                            interactionSource = remember { MutableInteractionSource() }
                                        )
                                        .clip(CircleShape)
                                ) {
                                    AnimatedPlayPauseButton(
                                        playing = shouldBePlaying,
                                        color = colorPalette.text,
                                        modifier = Modifier
                                            .align(Alignment.Center)
                                            .padding(horizontal = 4.dp, vertical = 8.dp)
                                            .size(23.dp)
                                    )
                                }
                            }

                            app.vitune.android.ui.components.themed.AccessibleTooltip(text = "Next") {
                                IconButton(
                                    icon = R.drawable.play_skip_forward,
                                    color = colorPalette.text,
                                    onClick = { binder?.player?.forceSeekToNext() },
                                    modifier = Modifier
                                        .padding(horizontal = 4.dp, vertical = 8.dp)
                                        .size(20.dp)
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.width(2.dp))
                }
            }

            // The active lyric line lives in the extra height the bar grows by.
            val lyricsRoom = (
                layoutState.collapsedBound -
                    horizontalBottomPaddingValues.calculateBottomPadding() -
                    floatingPlayerMargin -
                    Dimensions.items.collapsedPlayerHeight
                ).coerceAtLeast(0.dp)
            mediaItem?.mediaId?.let { id ->
                Box(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .height(lyricsRoom)
                        .padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 2.dp)
                        .clipToBounds()
                ) {
                    PlayerLyricsLine(
                        mediaId = id,
                        enabled = true,
                        compact = true,
                        modifier = Modifier.wrapContentHeight(align = Alignment.CenterVertically, unbounded = true)
                    )
                }
            }
            }
            }
            }
        }
    ) {
        var isShowingStatsForNerds by rememberSaveable { mutableStateOf(false) }
        var isShowingLyricsDialog by rememberSaveable { mutableStateOf(false) }
        var isLyricsFullscreen by rememberSaveable { mutableStateOf(false) }
        var openLyricsMenu by remember { mutableStateOf<(() -> Unit)?>(null) }
        var audioDialogOpen by rememberSaveable { mutableStateOf(false) }
        var boostDialogOpen by rememberSaveable { mutableStateOf(false) }

        val activeLyricsShowing = if (isLandscape) isShowingLyricsInLandscape else isShowingLyrics
        var pendingLyricsTarget by remember { mutableStateOf<Boolean?>(null) }
        var pendingLyricsToken by remember { mutableIntStateOf(0) }
        val clearPendingLyrics: () -> Unit = {
            pendingLyricsTarget = null
            pendingLyricsToken++
        }
        val trackLyricsAvailable by produceState<Boolean?>(initialValue = null, mediaItem?.mediaId) {
            val id = mediaItem?.mediaId?.takeIf { it.isNotBlank() } ?: run {
                value = null
                return@produceState
            }
            withContext(Dispatchers.IO) {
                kotlinx.coroutines.flow.combine(
                    Database.lyrics(id),
                    app.vitune.android.lyrics.LyricsHelper.sessionLyrics,
                    app.vitune.android.lyrics.LyricsHelper.noLyricsIds
                ) { dbLyrics, session, noLyrics ->
                    val current = dbLyrics ?: session[id]
                    when {
                        current != null -> {
                            val synced = current.synced
                            val fixed = current.fixed
                            val hasSynced = !synced.isNullOrBlank() &&
                                !app.vitune.android.lyrics.LyricsUtils.isInstrumentalPlaceholder(synced)
                            val hasFixed = !fixed.isNullOrBlank() &&
                                !app.vitune.android.lyrics.LyricsUtils.isInstrumentalPlaceholder(fixed)
                            hasSynced || hasFixed
                        }
                        id in noLyrics -> false
                        else -> null
                    }
                }.distinctUntilChanged().collect { value = it }
            }
        }

        val toggleActiveLyrics: () -> Unit = {
            val current = pendingLyricsTarget ?: if (isLandscapeMode) isShowingLyricsInLandscape else isShowingLyrics
            if (current || trackLyricsAvailable != false) {
                pendingLyricsTarget = !current
                pendingLyricsToken++
            }
        }

        LaunchedEffect(pendingLyricsToken) {
            val target = pendingLyricsTarget ?: return@LaunchedEffect
            // Let the button commit and draw its new state before triggering the heavier
            // lyrics/controls/blur transition so taps feel immediate without stalling.
            androidx.compose.runtime.withFrameNanos { }
            androidx.compose.runtime.withFrameNanos { }
            if (pendingLyricsTarget != target) return@LaunchedEffect
            if (isLandscapeMode) {
                isShowingLyricsInLandscape = target
            } else {
                if (!target) isLyricsFullscreen = false
                isShowingLyrics = target
            }
            // SharedPreferences writes commit asynchronously on Dispatchers.IO; keep
            // pendingLyricsTarget until the Compose preference state actually reflects
            // `target` so the lyrics button doesn't flash back to the stale state.
            val currentShowing = if (isLandscapeMode) isShowingLyricsInLandscape else isShowingLyrics
            if (currentShowing == target) {
                pendingLyricsTarget = null
            }
        }

        LaunchedEffect(isShowingLyrics, isShowingLyricsInLandscape, isLandscapeMode) {
            val currentShowing = if (isLandscapeMode) isShowingLyricsInLandscape else isShowingLyrics
            if (pendingLyricsTarget == currentShowing) {
                pendingLyricsTarget = null
            }
        }

        LaunchedEffect(isLandscapeMode) {
            clearPendingLyrics()
        }

        var sleepTimerDialogOpen by rememberSaveable { mutableStateOf(false) }
        var sleepTimerMillisLeft by remember { mutableLongStateOf(0L) }

        LaunchedEffect(binder, binder?.sleepTimerMillisLeft) {
            binder?.sleepTimerMillisLeft?.collectLatest {
                sleepTimerMillisLeft = it ?: 0L
            } ?: run { sleepTimerMillisLeft = 0L }
        }

        val activeActions = remember(playerBottomBarActions) {
            parsePlayerBottomActions(playerBottomBarActions)
        }
        val launchEqualizer by rememberEqualizerLauncher(audioSessionId = { binder?.player?.audioSessionId ?: 0 })

        BackHandler(enabled = !isLandscapeMode && isShowingLyrics) {
            clearPendingLyrics()
            isLyricsFullscreen = false
            isShowingLyrics = false
        }

        LaunchedEffect(isShowingLyrics, isLandscapeMode) {
            if (!isShowingLyrics || isLandscapeMode) {
                isLyricsFullscreen = false
            }
        }

        LaunchedEffect(shouldBePlaying) {
            if (!shouldBePlaying && isLyricsFullscreen) {
                isLyricsFullscreen = false
            }
        }

        LaunchedEffect(layoutState.expanded) {
            if (!layoutState.expanded) {
                clearPendingLyrics()
                if (isLyricsFullscreen) isLyricsFullscreen = false
            }
        }

        LaunchedEffect(mediaItem?.mediaId) {
            isLyricsFullscreen = false
        }

        if (isShowingLyricsDialog) LyricsDialog(onDismiss = { isShowingLyricsDialog = false })

        val playerBottomSheetState = rememberBottomSheetState(
            dismissedBound = 80.dp + horizontalBottomPaddingValues.calculateBottomPadding(),
            expandedBound = layoutState.expandedBound
        )

        LaunchedEffect(layoutState.collapsed, layoutState.dismissed, playerBottomSheetState) {
            if ((layoutState.collapsed || layoutState.dismissed) && !playerBottomSheetState.collapsed) {
                playerBottomSheetState.resetToCollapsed()
            }
        }

        var pendingRepeatTarget by remember { mutableStateOf<Boolean?>(null) }
        var pendingLikeTarget by remember(mediaItem?.mediaId) { mutableStateOf<Boolean?>(null) }
        var pendingCanvasTarget by remember { mutableStateOf<Boolean?>(null) }

        val actualRepeatActive = trackLoopEnabled || binder?.favouriteLoop != null
        LaunchedEffect(actualRepeatActive, pendingRepeatTarget) {
            if (pendingRepeatTarget != null && actualRepeatActive == pendingRepeatTarget) {
                pendingRepeatTarget = null
            }
        }
        val actualLikeActive = likedAt != null
        LaunchedEffect(actualLikeActive, pendingLikeTarget) {
            if (pendingLikeTarget != null && actualLikeActive == pendingLikeTarget) {
                pendingLikeTarget = null
            }
        }
        LaunchedEffect(enableCanvas, pendingCanvasTarget) {
            if (pendingCanvasTarget != null && enableCanvas == pendingCanvasTarget) {
                pendingCanvasTarget = null
            }
        }

        val isGuestLocked by remember(binder) {
            binder?.listenTogether?.guestPlaybackLocked ?: kotlinx.coroutines.flow.MutableStateFlow(false)
        }.collectAsState()
        val repeatActive = pendingRepeatTarget ?: (trackLoopEnabled || binder?.favouriteLoop != null)
        val likeActive = pendingLikeTarget ?: (likedAt != null)
        val canvasActive = pendingCanvasTarget ?: enableCanvas
        val classicLeftActionsList = remember(classicLeftActions) {
            parsePlayerBottomActions(classicLeftActions)
        }
        val classicRightActionsList = remember(classicRightActions) {
            parsePlayerBottomActions(classicRightActions)
        }
        val headerActionsList = remember(playerHeaderActions) {
            parsePlayerBottomActions(playerHeaderActions)
        }

        val isPlayerActionActive: (PlayerPreferences.PlayerBottomAction) -> Boolean = { bottomAction ->
            when (bottomAction) {
                PlayerPreferences.PlayerBottomAction.Lyrics -> pendingLyricsTarget ?: activeLyricsShowing
                PlayerPreferences.PlayerBottomAction.Repeat -> repeatActive
                PlayerPreferences.PlayerBottomAction.Like -> likeActive
                PlayerPreferences.PlayerBottomAction.SleepTimer -> sleepTimerMillisLeft > 0L
                PlayerPreferences.PlayerBottomAction.StatsForNerds -> isShowingStatsForNerds
                PlayerPreferences.PlayerBottomAction.CanvasToggle -> canvasActive
                else -> false
            }
        }
        val isPlayerActionEnabled: (PlayerPreferences.PlayerBottomAction) -> Boolean = { bottomAction ->
            val lyricsUnavailable = bottomAction == PlayerPreferences.PlayerBottomAction.Lyrics &&
                trackLyricsAvailable == false && !isPlayerActionActive(bottomAction)
            val guestBlocked = isGuestLocked && (
                bottomAction == PlayerPreferences.PlayerBottomAction.Repeat ||
                    bottomAction == PlayerPreferences.PlayerBottomAction.Shuffle
                )
            !lyricsUnavailable && !guestBlocked
        }
        val performPlayerAction: (PlayerPreferences.PlayerBottomAction, () -> Unit) -> Unit = { bottomAction, onAfterAction ->
            val activeBinder = binder
            if (activeBinder != null) {
                val isActive = isPlayerActionActive(bottomAction)
                if (bottomAction == PlayerPreferences.PlayerBottomAction.Lyrics &&
                    trackLyricsAvailable == false && !isActive
                ) {
                    // No-op when track has confirmed no lyrics
                } else {
                    onAfterAction()
                    when (bottomAction) {
                        PlayerPreferences.PlayerBottomAction.Lyrics -> toggleActiveLyrics()
                        PlayerPreferences.PlayerBottomAction.Repeat -> {
                            if (!isGuestLocked) {
                                // Lit by a lyrics loop too; switching it off ends that loop.
                                if (activeBinder.favouriteLoop != null) {
                                    pendingRepeatTarget = false
                                    activeBinder.stopFavouriteLoop()
                                } else {
                                    val nextRepeat = !repeatActive
                                    pendingRepeatTarget = nextRepeat
                                    trackLoopEnabled = nextRepeat
                                }
                            }
                        }
                        PlayerPreferences.PlayerBottomAction.Queue ->
                            playerBottomSheetState.expandSoft()
                        PlayerPreferences.PlayerBottomAction.Shuffle ->
                            if (!isGuestLocked) activeBinder.player.shuffleQueue()
                        PlayerPreferences.PlayerBottomAction.Like -> {
                            val nextLike = !likeActive
                            pendingLikeTarget = nextLike
                            likedAt = if (nextLike) System.currentTimeMillis() else null
                        }
                        PlayerPreferences.PlayerBottomAction.SleepTimer ->
                            sleepTimerDialogOpen = true
                        PlayerPreferences.PlayerBottomAction.AudioSettings ->
                            audioDialogOpen = true
                        PlayerPreferences.PlayerBottomAction.Equalizer ->
                            launchEqualizer()
                        PlayerPreferences.PlayerBottomAction.Radio -> {
                            mediaItem?.let { item ->
                                if (isGuestLocked) {
                                    activeBinder.pendingSuggestMediaItem = item
                                } else {
                                    activeBinder.stopRadio()
                                    activeBinder.player.seamlessPlay(item)
                                    activeBinder.setupRadio(
                                        NavigationEndpoint.Endpoint.Watch(videoId = item.mediaId)
                                    )
                                }
                            }
                        }
                        PlayerPreferences.PlayerBottomAction.Share -> {
                            mediaItem?.let { item ->
                                val sendIntent = Intent().apply {
                                    this.action = Intent.ACTION_SEND
                                    type = "text/plain"
                                    putExtra(
                                        Intent.EXTRA_TEXT,
                                        "https://music.youtube.com/watch?v=${item.mediaId}"
                                    )
                                }
                                context.startActivity(Intent.createChooser(sendIntent, null))
                            }
                        }
                        PlayerPreferences.PlayerBottomAction.PreCache -> {
                            mediaItem?.let { item ->
                                runCatching {
                                    PrecacheService.scheduleCache(
                                        context = context.applicationContext,
                                        mediaItem = item
                                    )
                                }
                            }
                        }
                        PlayerPreferences.PlayerBottomAction.StatsForNerds -> {
                            if (!isLandscapeMode && (isShowingLyrics || pendingLyricsTarget == true) && !isShowingStatsForNerds) {
                                clearPendingLyrics()
                                isLyricsFullscreen = false
                                isShowingLyrics = false
                                isShowingStatsForNerds = true
                            } else {
                                isShowingStatsForNerds = !isShowingStatsForNerds
                            }
                        }
                        PlayerPreferences.PlayerBottomAction.VolumeBoost ->
                            boostDialogOpen = true
                        PlayerPreferences.PlayerBottomAction.CanvasToggle -> {
                            val nextCanvas = !canvasActive
                            pendingCanvasTarget = nextCanvas
                            enableCanvas = nextCanvas
                        }
                        PlayerPreferences.PlayerBottomAction.MoreOptions -> {
                            mediaItem?.let {
                                menuState.display {
                                    PlayerMenu(
                                        onDismiss = menuState::hide,
                                        mediaItem = it,
                                        binder = activeBinder,
                                        onShowSpeedDialog = { audioDialogOpen = true },
                                        onShowNormalizationDialog = {
                                            boostDialogOpen = true
                                        }.takeIf { volumeNormalization }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        val renderBottomActions: @Composable RowScope.(Color, Color, Boolean, () -> Unit) -> Unit = { baseTint, idleContainerColor, ensureQueue, onAfterAction ->
            val activeBinder = binder
            if (activeBinder != null) {
                val actionsToRender = if (ensureQueue && PlayerPreferences.PlayerBottomAction.Queue !in activeActions) {
                    activeActions + PlayerPreferences.PlayerBottomAction.Queue
                } else {
                    activeActions
                }
                actionsToRender.forEachIndexed { actionIndex, bottomAction ->
                    val isActive = isPlayerActionActive(bottomAction)
                    val activeColor = if (bottomAction == PlayerPreferences.PlayerBottomAction.Like)
                        colorPalette.favoritesIcon else colorPalette.accent
                    // Icon on the filled active pill needs >= 3:1 against the fill (matters on light themes).
                    val activeFillLum = activeColor.luminance()
                    val onActivePill = colorPalette.onAccent.let { c ->
                        val l = c.luminance()
                        val r = (maxOf(activeFillLum, l) + 0.05f) / (minOf(activeFillLum, l) + 0.05f)
                        if (r >= 3f) c
                        else if (activeFillLum > 0.18f) Color(0xFF16171D) else Color.White
                    }
                    val iconRes = when (bottomAction) {
                        PlayerPreferences.PlayerBottomAction.Like ->
                            if (likeActive) R.drawable.heart else R.drawable.heart_outline
                        else -> bottomAction.icon
                    }
                    val onActionClick: () -> Unit = {
                        performPlayerAction(bottomAction, onAfterAction)
                    }
                    val actionLabel = bottomAction.displayName()
                    val lyricsUnavailable = bottomAction == PlayerPreferences.PlayerBottomAction.Lyrics &&
                        trackLyricsAvailable == false && !isActive
                    val actionIdleContent = if (lyricsUnavailable) baseTint.copy(alpha = baseTint.alpha * 0.38f) else baseTint
                    val actionIdleContainer = if (lyricsUnavailable) idleContainerColor.copy(alpha = idleContainerColor.alpha * 0.55f) else idleContainerColor
                    if (LocalIsExpressiveTheme.current && expressiveBottomBar) {
                        ExpressiveActionButton(
                            icon = iconRes,
                            index = actionIndex,
                            count = actionsToRender.size,
                            active = isActive,
                            activeColor = activeColor,
                            onActiveColor = onActivePill,
                            idleContainer = actionIdleContainer,
                            idleContent = actionIdleContent,
                            onClick = onActionClick,
                            enabled = !lyricsUnavailable,
                            tooltip = actionLabel
                        )
                    } else {
                        app.vitune.android.ui.components.themed.AccessibleTooltip(text = actionLabel) {
                            IconButton(
                                icon = iconRes,
                                color = if (isActive) activeColor else actionIdleContent,
                                enabled = !lyricsUnavailable,
                                onClick = onActionClick,
                                modifier = app.vitune.core.ui.applyTvFocusHighlight(
                                    modifier = Modifier
                                        .padding(vertical = 8.dp)
                                        .size(22.dp),
                                    shape = CircleShape,
                                    scaleOnFocus = 1.15f
                                )
                            )
                        }
                    }
                }
            }
        }

        val allowCanvas = PlayerPreferences.enableCanvas
        val canvasWifiOnly = PlayerPreferences.canvasLoadOnlyWifi
        val isMobileBlocked = remember(context, canvasWifiOnly, mediaItem?.mediaId) {
            canvasWifiOnly && context.isMobileData()
        }
        val artworkSquareVideo = canvasArtwork?.animated ?: canvasArtwork?.videoUrl
        val artworkTallVideo = canvasArtwork?.animatedTall

        // Spotify canvases are vertical (9:16): they always use the fullscreen style, whatever the
        // user picked for the other sources.
        val spotifyActive = !spotifyCanvasUrl.isNullOrBlank() &&
            (canvasArtwork == null || (artworkSquareVideo.isNullOrBlank() && artworkTallVideo.isNullOrBlank()))
        val isFullscreenArtworkStyle = spotifyActive ||
            PlayerPreferences.canvasStyle == PlayerPreferences.CanvasStyle.FullscreenArtwork
        val preferCover = !spotifyActive && PlayerPreferences.canvasStyle == PlayerPreferences.CanvasStyle.Cover
        val preferSquareCanvas = preferCover

        val rawCanvasVideoUrl = if (isMobileBlocked || !allowCanvas) null else {
            if (preferSquareCanvas) {
                artworkSquareVideo ?: artworkTallVideo ?: spotifyCanvasUrl
            } else {
                artworkTallVideo ?: artworkSquareVideo ?: spotifyCanvasUrl
            }
        }

        var canvasFailed by remember(rawCanvasVideoUrl) { mutableStateOf(false) }
        var canvasBgRetries by remember(rawCanvasVideoUrl) { mutableIntStateOf(0) }
        val canvasVideoUrl = if (canvasFailed) null else rawCanvasVideoUrl

        val isCanvasActive = !canvasVideoUrl.isNullOrBlank()
        var isVideoReady by remember(canvasVideoUrl) { mutableStateOf(false) }

        // Wide / Bleed also show covers that have no canvas in their own style, unless the user
        // turned that off: then those covers use the normal cover box.
        val staticUsesCanvasStyle = PlayerPreferences.canvasStyleForStaticCovers && !spotifyActive
        val isWideStyle = !spotifyActive && PlayerPreferences.canvasStyle == PlayerPreferences.CanvasStyle.Wide

        // Wide / Bleed + "style for covers without canvas": every canvas (also square ones, e.g.
        // when a track only has a square loop) is shown in that style instead of inside the cover box.
        // In Bleed mode, active canvases always render in Bleed rather than staying trapped in the cover box.
        val showsEveryCanvas = (isWideStyle || isFullscreenArtworkStyle) && staticUsesCanvasStyle
        val shouldShowInCover = preferCover || (
            !isFullscreenArtworkStyle &&
                !showsEveryCanvas &&
                !artworkSquareVideo.isNullOrBlank() &&
                artworkTallVideo.isNullOrBlank() &&
                canvasVideoUrl == artworkSquareVideo
        )

        var isSquareCanvas by remember(canvasVideoUrl, shouldShowInCover, showsEveryCanvas, isFullscreenArtworkStyle, preferCover) {
            mutableStateOf(shouldShowInCover)
        }
        val isBleedActive = isFullscreenArtworkStyle && (staticUsesCanvasStyle || (isCanvasActive && !isSquareCanvas))
        // When static covers don't use Bleed style, keep the normal cover box visible until the
        // Bleed canvas video is actually ready, while keeping FullscreenThumbnailBackground composed.
        val isBleedVisible = isBleedActive && (staticUsesCanvasStyle || isVideoReady)
        var isTallCanvasVideo by remember(canvasVideoUrl, artworkTallVideo, spotifyCanvasUrl) {
            mutableStateOf(
                !canvasVideoUrl.isNullOrBlank() &&
                    (canvasVideoUrl == artworkTallVideo || canvasVideoUrl == spotifyCanvasUrl)
            )
        }

        // Shared artwork morph: cover <-> wide/bleed canvas <-> lyrics header (see PlayerHero.kt). Both
        // progress values are only ever read in the draw phase, so animating them is free of
        // recomposition and layout work. (Hoisted above collapsedContent so the miniplayer cover can
        // read the same visibility gate.)
        val wideBleedSync = rememberCachedCanvasBleedFrame(
            canvasVideoUrl = canvasVideoUrl,
            isVideoReady = isVideoReady,
            targetArtAspect = 1f,
            seamFraction = 0.48f
        )
        val wideCanvasFrame = wideBleedSync.currentFrame
        val onWideCanvasFrame = wideBleedSync.onFrame
        val onWidePositionUpdate = wideBleedSync.onPositionUpdate
        val isWideCanvasPresent = !isBleedActive && isCanvasActive && !isSquareCanvas
        val isWideCanvasActive = !isBleedActive && isCanvasActive && !isSquareCanvas && isVideoReady
        val isSquareCanvasActive = !isBleedActive && isCanvasActive && isSquareCanvas
        // Wide + "canvas style for covers without canvas": the wide layer also exists for static
        // covers (and sits under a canvas that is still loading, so nothing shrinks back and forth).
        val isWideStaticLayer = isWideStyle && staticUsesCanvasStyle && (!isCanvasActive || !isSquareCanvas)
        val isWideLayerPresent = isWideCanvasPresent || isWideStaticLayer
        val isPortraitWideLayerPresent = !isLandscape && isWideLayerPresent
        val isWideReady = if (isWideStaticLayer) true else isWideCanvasPresent && isVideoReady
        val wideCanvasFadeMillis = if (isWideStaticLayer) 400 else 0

        // The box cover shrinks whenever playback isn't actually running: paused, buffering /
        // loading, or while the position is being scrubbed.
        val isCoverPlaybackStalled = !isPlayingState || PlayerScrubState.isScrubbing
        val shouldShrinkStaticCover = PlayerPreferences.coverPauseShrink &&
            !isBleedVisible &&
            isCoverPlaybackStalled &&
            !activeLyricsShowing &&
            !isShowingStatsForNerds &&
            !isWideReady &&
            !isWideCanvasActive
        val staticCoverScale by animateFloatAsState(
            targetValue = if (shouldShrinkStaticCover) 0.9f else 1f,
            animationSpec = tween(durationMillis = 700, easing = FastOutSlowInEasing),
            label = "staticCoverScale"
        )
        val lyricsProgress = animateFloatAsState(
            targetValue = if (!isLandscape && isShowingLyrics) 1f else 0f,
            animationSpec = tween(HeroLyricsDurationMillis, easing = HeroEasing),
            label = "heroLyricsProgress"
        )
        // Grows the cover into the canvas once its first frame is ready. If the canvas goes away
        // (e.g. next track without one) there is nothing left to animate, so snap back.
        // Bleed uses the very same morph in portrait and landscape: the cover box grows into the Bleed window.
        val isBleedHero = isFullscreenArtworkStyle && (coverMorphTransitions || coverFlies)
        val canvasProgress = animateFloatAsState(
            targetValue = if (isWideReady || (isBleedHero && isBleedVisible)) 1f else 0f,
            animationSpec = when {
                !coverMorphTransitions -> snap()
                spotifyActive && isBleedHero ->
                    tween(HeroLyricsDurationMillis, easing = HeroEasing)
                isWideLayerPresent || (isBleedHero && isBleedActive) ->
                    tween(HeroCanvasDurationMillis, easing = FastOutSlowInEasing)
                else -> snap()
            },
            label = "heroCanvasProgress"
        )
        // Bleed and Wide share the translucent controls + white typography styling.
        val usesTranslucentUi = isBleedVisible || isWideReady
        val deviceCornerRadiusDp = app.vitune.android.ui.screens.settings.rememberDeviceCornerRadiusDp()
        val resolvedPlayerCornerRadius = when {
            PlayerPreferences.playerCornerRadius >= 0f -> PlayerPreferences.playerCornerRadius.dp
            deviceCornerRadiusDp != null -> deviceCornerRadiusDp.dp
            else -> 12.dp
        }
        val heroDensity = LocalDensity.current
        val heroLayoutDirection = androidx.compose.ui.platform.LocalLayoutDirection.current
        val blockLandscapeSpotifyMiniMorph = isLandscape && spotifyActive
        val effectiveCoverFlies = coverFlies && !blockLandscapeSpotifyMiniMorph
        val isPortraitWideStaticOnly = !isLandscapeMode && isWideStaticLayer && !isWideCanvasActive
        var lastHeroConfigKey by remember { mutableStateOf<List<Any>?>(null) }
        val currentHeroConfigKey = listOf(
            effectiveCoverFlies,
            sheetSlides,
            coverMorphTransitions,
            spotifyActive,
            blockLandscapeSpotifyMiniMorph,
            miniTransition
        )
        val heroConfigChanged = lastHeroConfigKey != currentHeroConfigKey
        SideEffect {
            hero.lyricsProgress = { lyricsProgress.value }
            hero.canvasProgress = { canvasProgress.value }
            hero.staticCoverScale = { staticCoverScale }
            hero.miniCoverScale = { miniCoverScale.value }
            hero.morphEnabled = coverMorphTransitions
            hero.canvasIsSeparateVideo = spotifyActive
            if (!isLandscapeMode) hero.canvasIsStaticCover = isPortraitWideStaticOnly
            hero.disableMiniMorph = blockLandscapeSpotifyMiniMorph
            hero.lastCoverRadius = with(heroDensity) { thumbnailCornerSize.toPx() }
            hero.lastHeaderRadius = with(heroDensity) { 12.dp.toPx() }
            hero.lastScreenCornerRadius = with(heroDensity) { resolvedPlayerCornerRadius.toPx() }
            hero.fallbackRootWidth = with(heroDensity) { screenWidthDp.dp.toPx() }
            hero.fallbackRootHeight = with(heroDensity) { layoutState.expandedBound.toPx() }
            hero.heroDensityPx = heroDensity.density
            // Skip player <-> miniplayer morph in landscape when a Spotify Canvas is active so the
            // normal cover art never spawns in on top of the canvas.
            val heroStart = horizontalBottomPaddingValues.calculateStartPadding(heroLayoutDirection) +
                floatingPlayerMargin + MiniCoverInset
            val heroBottomInset = horizontalBottomPaddingValues.calculateBottomPadding()
            // Computed from the sheet's live position (same source as the shift), never from the
            // cached progress, so after the app slept the cover can't think it's mid-flight while
            // the player is actually fully open.
            hero.miniProgress = if (!effectiveCoverFlies) ({ 0f }) else ({
                // expandedBound is the tall (open) height, collapsedBound the short (bar) one.
                val range = (layoutState.expandedBound - layoutState.collapsedBound).value
                if (range <= 0.5f) 0f
                else ((layoutState.expandedBound - layoutState.value).value / range).coerceIn(0f, 1f)
            })
            hero.miniRect = if (!effectiveCoverFlies) ({ null }) else ({
                val room = (
                    layoutState.collapsedBound - heroBottomInset - floatingPlayerMargin -
                        Dimensions.items.collapsedPlayerHeight
                    ).coerceAtLeast(0.dp)
                with(heroDensity) {
                    val side = MiniCoverSize.toPx()
                    val left = if (alignMiniPlayerRight) {
                        val startPad = (heroStart - MiniCoverInset).toPx()
                        val endPad = (
                            horizontalBottomPaddingValues.calculateEndPadding(heroLayoutDirection) +
                                floatingPlayerMargin
                            ).toPx()
                        val available = (hero.rootWidthPx() - startPad - endPad).coerceAtLeast(0f)
                        val cardWidth = minOf(available, miniPlayerMaxWidth.toPx())
                        if (heroLayoutDirection == androidx.compose.ui.unit.LayoutDirection.Rtl) {
                            val cardRight = endPad + cardWidth
                            cardRight - MiniCoverInset.toPx() - side
                        } else {
                            startPad + (available - cardWidth) + MiniCoverInset.toPx()
                        }
                    } else {
                        if (heroLayoutDirection == androidx.compose.ui.unit.LayoutDirection.Rtl) {
                            val startPad = (heroStart - MiniCoverInset).toPx()
                            hero.rootWidthPx() - startPad - MiniCoverInset.toPx() - side
                        } else {
                            heroStart.toPx()
                        }
                    }
                    // Screen coordinates of the miniplayer cover (the bar rests at the bottom).
                    val barTop = (layoutState.expandedBound - layoutState.collapsedBound).toPx()
                    val top = barTop + room.toPx() + (Dimensions.items.collapsedPlayerHeight.toPx() - side) / 2f
                    val s = hero.miniCoverScale().let { if (it.isFinite()) it.coerceIn(0.5f, 1.5f) else 1f }
                    val scaledSide = side * s
                    val cx = left + side / 2f
                    val cy = top + side / 2f
                    androidx.compose.ui.geometry.Rect(
                        left = cx - scaledSide / 2f,
                        top = cy - scaledSide / 2f,
                        right = cx + scaledSide / 2f,
                        bottom = cy + scaledSide / 2f
                    ).takeIf { hero.isPlausibleMiniRect(it) }
                }
            })
            val resolvedMiniRadiusPx = with(heroDensity) {
                if (PlayerPreferences.floatingMiniPlayer) {
                    (floatingPlayerCornerRadius - 8.dp).coerceAtLeast(6.dp).toPx()
                } else {
                    thumbnailCornerSize.toPx()
                }
            }
            hero.miniShift = if (!sheetSlides) ({ 0f }) else ({ with(heroDensity) { (layoutState.expandedBound - layoutState.value).toPx() } })
            hero.miniRadius = {
                val s = hero.miniCoverScale().let { if (it.isFinite()) it.coerceIn(0.5f, 1.5f) else 1f }
                resolvedMiniRadiusPx * s
            }
            if (heroConfigChanged) {
                lastHeroConfigKey = currentHeroConfigKey
                hero.notifyConfigChanged()
            }
        }
        // Safety net: after the app sat in the background every measured position and the sheet's
        // own state may be stale. Forget the cached bounds and let the sheet settle on an anchor.
        val heroLifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
        androidx.compose.runtime.DisposableEffect(heroLifecycleOwner, hero, layoutState, playerBottomSheetState, rawCanvasVideoUrl) {
            var wasStopped = false
            val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
                if (event == androidx.lifecycle.Lifecycle.Event.ON_STOP) {
                    wasStopped = true
                } else if (event == androidx.lifecycle.Lifecycle.Event.ON_START ||
                    event == androidx.lifecycle.Lifecycle.Event.ON_RESUME
                ) {
                    if (wasStopped) {
                        wasStopped = false
                        if (canvasFailed && !rawCanvasVideoUrl.isNullOrBlank() && canvasBgRetries < 3) {
                            canvasBgRetries++
                            canvasFailed = false
                        }
                        hero.resetAfterBackground()
                        layoutState.settleAfterResume()
                        playerBottomSheetState.settleAfterResume()
                    }
                }
            }
            heroLifecycleOwner.lifecycle.addObserver(observer)
            onDispose { heroLifecycleOwner.lifecycle.removeObserver(observer) }
        }
        val isCoverInteractive by remember(canvasProgress) { derivedStateOf { canvasProgress.value < 0.5f } }
        val heroCoverRadius = with(LocalDensity.current) { thumbnailCornerSize.toPx() }
        val heroHeaderRadius = with(LocalDensity.current) { 12.dp.toPx() }

        var playerRootCoordinates by remember { mutableStateOf<LayoutCoordinates?>(null) }
        var playerRootHeightPx by remember { mutableFloatStateOf(0f) }
        var songTitleTopPx by remember { mutableFloatStateOf(Float.NaN) }
        var artistBottomPx by remember { mutableFloatStateOf(Float.NaN) }
        val fullscreenTransitionBounds by remember {
            derivedStateOf {
                if (playerRootHeightPx > 0f && !songTitleTopPx.isNaN() && !artistBottomPx.isNaN()) {
                    val start =
                        ((songTitleTopPx - playerRootHeightPx * FULLSCREEN_TITLE_TRANSITION_OFFSET_FRACTION) / playerRootHeightPx)
                            .coerceIn(0f, 0.85f)
                    val end =
                        (artistBottomPx / playerRootHeightPx)
                            .coerceAtLeast(start + FULLSCREEN_MIN_FADE_SPAN_FRACTION)
                            .coerceIn(start, 1f)
                    FullscreenTransitionBounds(
                        bottomTransitionStartFraction = start,
                        bottomTransitionEndFraction = end
                    )
                } else {
                    null
                }
            }
        }

        if (BuildConfig.DEBUG) {
            TrackRecomposition("Player")
            SideEffect {
                LagDiagnostics.updateContext(
                    screen = if (layoutState.expanded) "Player(Expanded)" else "Player(Collapsed)",
                    isCanvasActive = isCanvasActive && !isSquareCanvas,
                    isLyricsVisible = isShowingLyrics,
                    isPlaying = isPlayingState
                )
            }
        }

        val containerModifier = Modifier
            .padding(
                windowInsets
                    .union(WindowInsets.displayCutout)
                    .only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)
                    .asPaddingValues()
            )
            .let {
                if (isLandscape) it
                else it.padding(bottom = playerBottomSheetState.collapsedBound)
            }

        val lyricsMorphRunning by remember(lyricsProgress) {
            derivedStateOf { lyricsProgress.value > 0.001f && lyricsProgress.value < 0.999f }
        }
        val isSheetNearExpanded by remember(layoutState) {
            derivedStateOf { layoutState.progress > 0.95f }
        }
        val coverSwipeState = remember { CoverSwipeState() }
        val isCoverSwiping = coverSwipeState.isSwiping
        val swipeCanvasRevealState = animateFloatAsState(
            targetValue = if (isCoverSwiping) 0f else 1f,
            animationSpec = tween(
                durationMillis = if (isCoverSwiping) 110 else 280,
                easing = FastOutSlowInEasing
            ),
            label = "swipeCanvasReveal"
        )
        val swipeCanvasVisible by remember(swipeCanvasRevealState) {
            derivedStateOf { swipeCanvasRevealState.value > 0.01f }
        }
        val canvasContent: @Composable (modifier: Modifier, onFrame: ((ImageBitmap?) -> Unit)?) -> Unit = { innerModifier, onFrame ->
            val videoUrl = canvasVideoUrl
            val isLandscapeInCanvas = isLandscape
            val isTvInCanvas = LocalIsTelevision.current
            val isMobileNow = remember { context.isMobileData() }
            if (!videoUrl.isNullOrBlank()) {
                Box(
                    modifier = innerModifier.fillMaxSize()
                ) {
                    BackgroundVideoView(
                        videoUrl = videoUrl,
                        isPlaying = !layoutState.collapsed && !layoutState.dismissed && !isCoverSwiping && (isLandscape || !isShowingLyrics || lyricsMorphRunning) && (!PlayerPreferences.pauseCanvasWithSong || isPlayingState),
                        // In portrait the cover -> canvas crossfade is driven by the hero morph / FullscreenThumbnailBackground,
                        // and in landscape it is driven by canvasProgress / FullscreenThumbnailBackground.
                        fadeInDurationMillis = wideCanvasFadeMillis,
                        useSurfaceView = isTvInCanvas,
                        surfaceVisible = !layoutState.collapsed && !layoutState.dismissed && isSheetNearExpanded && swipeCanvasVisible && (isLandscapeInCanvas || !isShowingLyrics || lyricsMorphRunning),
                        onVideoReady = { isVideoReady = it },
                        onVideoSizeChanged = { width, height ->
                            if (width > 0 && height > 0) {
                                val aspectRatio = width.toFloat() / height.toFloat()
                                // Cover style always keeps the canvas inside the cover square (it is cropped
                                // to fill it, whatever the video's proportions are).
                                isSquareCanvas = when {
                                    preferCover -> true
                                    isFullscreenArtworkStyle -> false
                                    showsEveryCanvas -> false
                                    isLandscapeInCanvas || isTvInCanvas -> !isWideStyle
                                    else -> aspectRatio in 0.82f..1.22f
                                }
                                isTallCanvasVideo = aspectRatio < 0.85f
                            }
                        },
                        onError = {
                            isVideoReady = false
                            canvasFailed = true
                        },
                        onFrame = onFrame,
                        onPositionUpdate = LocalCanvasPositionCallback.current,
                        frameSampleIntervalMs = if (PlayerPreferences.lyricsOptimizedAndroid12) 65L else 38L,
                        enableLiveFrameSampling = LocalCanvasLiveSamplingEnabled.current,
                        allowPixelCopyFallback = !isShowingLyrics && playerBottomSheetState.collapsed && layoutState.expanded,
                        maxVideoSide = PlayerPreferences.canvasQuality.resolve(isMobileNow).videoSide,
                        fadeOutPause = !isShowingLyrics,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
        }

        val landscapeAwareThumbnailContent: @Composable (modifier: Modifier, onCoverTap: (() -> Unit)?) -> Unit = { innerModifier, onCoverTap ->
            Pip(
                numerator = 1,
                denominator = 1,
                modifier = innerModifier
            ) {
                Thumbnail(
                    isShowingLyrics = if (isLandscape) false else isShowingLyrics,
                    onShowLyrics = {
                        if (it && trackLyricsAvailable == false) return@Thumbnail
                        clearPendingLyrics()
                        isShowingLyrics = it
                    },
                    isShowingStatsForNerds = isShowingStatsForNerds,
                    onShowStatsForNerds = { isShowingStatsForNerds = it },
                    onOpenDialog = { isShowingLyricsDialog = true },
                    likedAt = likedAt,
                    setLikedAt = { likedAt = it },
                    squareCanvasUrl = if (isCanvasActive && isSquareCanvas) canvasVideoUrl else null,
                    isPlaying = !layoutState.collapsed && !layoutState.dismissed && !isCoverSwiping && (isLandscape || !isShowingLyrics) && (!PlayerPreferences.pauseCanvasWithSong || isPlayingState),
                    squareCanvasAlpha = { hero.squareCanvasAlpha() * swipeCanvasRevealState.value },
                    coverScale = { staticCoverScale },
                    isCoverInteractive = isCoverInteractive,
                    allowLyricsTap = trackLyricsAvailable != false,
                    onCoverTap = onCoverTap,
                    coverSwipeState = coverSwipeState,
                    clipSwipeToBounds = isLandscape,
                    attachSwipeGesture = !(isBleedVisible || isWideReady),
                    modifier = Modifier
                        .nestedScroll(layoutState.preUpPostDownNestedScrollConnection)
                        .pinchToToggle(
                            key = isShowingLyricsDialog,
                            direction = PinchDirection.Out,
                            threshold = 1.05f,
                            onPinch = {
                                if (activeLyricsShowing) isShowingLyricsDialog = true
                            }
                        )
                        .pinchToToggle(
                            key = isShowingLyricsDialog,
                            direction = PinchDirection.In,
                            threshold = .95f,
                            onPinch = {
                                pipHandler.enterPictureInPictureMode()
                            }
                        )
                )
            }
        }
        val thumbnailContent: @Composable (modifier: Modifier) -> Unit = { innerModifier ->
            landscapeAwareThumbnailContent(innerModifier, null)
        }

        val sampleBitmap = binder.collectProvidedBitmapAsState(mediaItem?.mediaId ?: Unit)
        val appearance = LocalAppearance.current
        // On a light theme the translucent "white" controls would be white-on-pale, and because the
        // backdrop stays light when lyrics open we keep the normal light-mode button styling instead
        // of switching them to muddy dark-translucent pills. Dark themes and active canvases keep
        // the translucent white styling.
        val lightControlsBackdrop = appearance.colorPalette.background0.luminance() > 0.5f &&
            !(isCanvasActive && !activeLyricsShowing)
        val useWhiteFullscreenControls = (usesTranslucentUi || activeLyricsShowing) && !lightControlsBackdrop
        val whiteControlsProgress by animateFloatAsState(
            targetValue = if (useWhiteFullscreenControls) 1f else 0f,
            animationSpec = tween(260, easing = FastOutSlowInEasing),
            label = "whiteControlsProgress"
        )
        val controlsInk = if (lightControlsBackdrop) Color(0xFF1A1A1E) else Color.White
        val controlsInkSecondary = if (lightControlsBackdrop) Color(0xFF1A1A1E).copy(alpha = 0.78f) else Color.White.copy(alpha = 0.84f)
        val controlsInkDisabled = if (lightControlsBackdrop) Color(0xFF1A1A1E).copy(alpha = 0.40f) else Color.White.copy(alpha = 0.50f)
        val controlsContainer1 = if (lightControlsBackdrop) Color(0xFF1A1A1E).copy(alpha = 0.12f) else Color.White.copy(alpha = 0.16f)
        val controlsContainer2 = if (lightControlsBackdrop) Color(0xFF1A1A1E).copy(alpha = 0.18f) else Color.White.copy(alpha = 0.20f)
        val effectiveControlsAppearance = remember(appearance, whiteControlsProgress, lightControlsBackdrop) {
            val t = whiteControlsProgress
            if (t <= 0.001f) {
                appearance
            } else {
                val palette = appearance.colorPalette
                val useDarkModeColors = !lightControlsBackdrop && !palette.isDark
                val effectiveAccent = if (useDarkModeColors) {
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
                // Keep the accent-coloured buttons readable: pick the ink with >= 3:1 against effectiveAccent.
                val accentLum = effectiveAccent.luminance()
                fun ratio(l: Float) = (maxOf(accentLum, l) + 0.05f) / (minOf(accentLum, l) + 0.05f)
                val onAccentFixed = if (ratio(palette.onAccent.luminance()) < 3f) {
                    if (ratio(0f) >= ratio(1f)) Color(0xFF16171D) else Color.White
                } else palette.onAccent
                val effectiveRed = if (useDarkModeColors) Color(0xffff6b6b) else palette.red
                appearance.copy(
                    colorPalette = palette.copy(
                        background1 = lerpColor(palette.background1, controlsContainer1, t),
                        background2 = lerpColor(palette.background2, controlsContainer2, t),
                        accent = lerpColor(palette.accent, effectiveAccent, t),
                        red = lerpColor(palette.red, effectiveRed, t),
                        text = lerpColor(palette.text, controlsInk, t),
                        textSecondary = lerpColor(palette.textSecondary, controlsInkSecondary, t),
                        textDisabled = lerpColor(palette.textDisabled, controlsInkDisabled, t),
                        onAccent = lerpColor(palette.onAccent, onAccentFixed, t),
                        isDark = if (t > 0.5f) !lightControlsBackdrop else palette.isDark
                    ),
                    typography = appearance.typography.copy(
                        color = lerpColor(appearance.typography.s.color, controlsInk, t)
                    )
                )
            }
        }
        val mediaInfoBoundsModifier =
            if (isBleedVisible && !isLandscape && !isShowingLyrics) {
                Modifier.onGloballyPositioned { coordinates ->
                    val root = playerRootCoordinates
                    if (root != null && root.isAttached && coordinates.isAttached) {
                        val top = root.localPositionOf(coordinates, Offset.Zero).y
                        val bottom = top + coordinates.size.height
                        if (kotlin.math.abs(top - songTitleTopPx) >= 0.5f) songTitleTopPx = top
                        if (kotlin.math.abs(bottom - artistBottomPx) >= 0.5f) artistBottomPx = bottom
                    }
                }
            } else {
                Modifier
            }

        val controlsContent: @Composable (modifier: Modifier) -> Unit = { innerModifier ->
            CompositionLocalProvider(LocalAppearance provides effectiveControlsAppearance) {
                Controls(
                    media = mediaItem?.toUiMedia(duration),
                    binder = binder,
                    likedAt = likedAt,
                    setLikedAt = { likedAt = it },
                    shouldBePlaying = shouldBePlaying,
                    position = position,
                    isShowingLyrics = activeLyricsShowing,
                    isLyricsFullscreen = if (isLandscape) false else isLyricsFullscreen,
                    onToggleLyrics = toggleActiveLyrics,
                    onToggleLyricsFullscreen = if (isLandscape) null else {
                        { isLyricsFullscreen = !isLyricsFullscreen }
                    },
                    hero = hero,
                    onOpenLyricsMenu = openLyricsMenu,
                    mediaInfoModifier = mediaInfoBoundsModifier,
                    isBleedMode = usesTranslucentUi,
                    isSpotifyCanvas = spotifyActive && isVideoReady,
                    classicLeftActions = classicLeftActionsList,
                    classicRightActions = classicRightActionsList,
                    headerActions = headerActionsList,
                    isActionActive = isPlayerActionActive,
                    isActionEnabled = isPlayerActionEnabled,
                    onActionClick = { action -> performPlayerAction(action) {} },
                    // Draw above the cover so the lyric line, which sits just above the title and
                    // can overlap the cover area, is never hidden behind it.
                    modifier = innerModifier.zIndex(1f)
                )
            }
        }

        val lyricsContent: @Composable (modifier: Modifier) -> Unit = { innerModifier ->
            val currentMedia = mediaItem
            if (currentMedia != null) {
                Lyrics(
                    mediaId = currentMedia.mediaId,
                    isDisplayed = true,
                    onDismiss = {
                        clearPendingLyrics()
                        if (isLandscapeMode) {
                            isShowingLyricsInLandscape = false
                        } else {
                            isLyricsFullscreen = false
                            isShowingLyrics = false
                        }
                    },
                    ensureSongInserted = { Database.insert(currentMedia) },
                    mediaMetadataProvider = { currentMedia.mediaMetadata },
                    durationProvider = { duration },
                    onOpenDialog = { isShowingLyricsDialog = true },
                    modifier = innerModifier,
                    shouldShowSynchronizedLyrics = isShowingSynchronizedLyrics,
                    setShouldShowSynchronizedLyrics = { isShowingSynchronizedLyrics = it },
                    showControls = true,
                    isFullscreen = if (isLandscape) false else isLyricsFullscreen,
                    onToggleFullscreen = if (isLandscape) null else {
                        { isLyricsFullscreen = !isLyricsFullscreen }
                    },
                    onSetFullscreen = if (isLandscape) null else {
                        { isLyricsFullscreen = it }
                    },
                    onMenuActionReady = { openLyricsMenu = it },
                    isActive = activeLyricsShowing && layoutState.expanded
                )
            }
        }

        val morphDensity = LocalDensity.current
        val morphLayoutDirection = LocalLayoutDirection.current
        val morphStartPx = with(morphDensity) {
            (horizontalBottomPaddingValues.calculateStartPadding(morphLayoutDirection) + floatingPlayerMargin).toPx()
        }
        val morphEndPx = with(morphDensity) {
            (horizontalBottomPaddingValues.calculateEndPadding(morphLayoutDirection) + floatingPlayerMargin).toPx()
        }
        val morphBottomPx = with(morphDensity) {
            (horizontalBottomPaddingValues.calculateBottomPadding() + floatingPlayerMargin).toPx()
        }
        // Square corners once the player is fully open; device corners again as soon as it moves.
        // Only once it has actually stopped on the top (not merely close to it), so it reaches the
        // device corner radius at the end of the travel and then turns square.
        val sheetFullyOpen by remember(layoutState) {
            derivedStateOf { layoutState.expanded || layoutState.progress >= 0.9995f }
        }
        val effectivePlayerShape = RoundedCornerShape(
            topStart = resolvedPlayerCornerRadius,
            topEnd = resolvedPlayerCornerRadius
        )
        val morphCardRadiusPx = with(morphDensity) { floatingPlayerCornerRadius.toPx() }
        val morphTopRadiusPx = effectivePlayerShape.topStart.toPx(Size.Zero, morphDensity)
        val morphFromBottom = !sheetSlides
        val revealBlurWanted = miniTransition == PlayerPreferences.MiniPlayerTransition.Reveal &&
            PlayerPreferences.miniPlayerRevealBlur && !isTelevision
        val revealBlurLive = revealBlurWanted &&
            android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S &&
            !PlayerPreferences.lyricsOptimizedAndroid12
        val revealBlurFrost = revealBlurWanted && !revealBlurLive
        val revealBlurHostView = androidx.compose.ui.platform.LocalView.current
        val revealBlurCacheKey =
            "${mediaItem?.mediaId}|${PlayerPreferences.miniPlayerRevealBlurRadius.toInt()}|$isLandscape|$activeLyricsShowing|$usesTranslucentUi"
        var cachedRevealEntry by remember(revealBlurCacheKey) {
            mutableStateOf(RevealBlurSnapshotCache.get(revealBlurCacheKey))
        }
        var revealBlurCloseEntry by remember { mutableStateOf<RevealBlurEntry?>(null) }
        var revealBlurCloseCaptured by remember { mutableStateOf(false) }
        var revealWasExpanded by remember(isLandscape, miniTransition) { mutableStateOf(layoutState.expanded) }
        LaunchedEffect(miniTransition) {
            revealBlurCloseEntry = null
            revealBlurCloseCaptured = false
            revealWasExpanded = layoutState.expanded
            layoutState.settleAfterResume()
        }
        LaunchedEffect(layoutState) {
            snapshotFlow {
                when {
                    layoutState.collapsed || layoutState.dismissed -> 0
                    layoutState.expanded || layoutState.progress >= 0.985f -> 2
                    else -> 1
                }
            }.distinctUntilChanged().collect { phase ->
                if (phase == 0) {
                    revealBlurCloseEntry = null
                    revealBlurCloseCaptured = false
                    revealWasExpanded = false
                } else if (phase == 2) {
                    revealWasExpanded = true
                    revealBlurCloseEntry = null
                    revealBlurCloseCaptured = false
                }
            }
        }
        // Pre-capture 1 hardware compositor snapshot via PixelCopy once settled while expanded so
        // TextureView video canvases are captured cleanly (no black GraphicsLayer.record gaps).
        LaunchedEffect(revealBlurFrost, layoutState.expanded, revealBlurCacheKey, revealWasExpanded) {
            if (!revealBlurFrost || !layoutState.expanded) return@LaunchedEffect
            if (android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.S) return@LaunchedEffect
            kotlinx.coroutines.delay(350L)
            if (layoutState.expanded) {
                val maxR = PlayerPreferences.miniPlayerRevealBlurRadius.coerceAtLeast(1f)
                val entry = captureRevealBlurEntry(revealBlurHostView, playerRootCoordinates, maxR)
                if (entry != null) {
                    RevealBlurSnapshotCache.put(revealBlurCacheKey, entry)
                    cachedRevealEntry = entry
                }
            }
        }
        // On back-button / swipe close: capture 1 fresh PixelCopy snapshot right as closing starts
        // so both canvas video frames and UI reflect the live player and refresh the open cache.
        LaunchedEffect(revealBlurCloseCaptured, revealBlurCacheKey) {
            if (!revealBlurFrost || !revealBlurCloseCaptured || revealBlurCloseEntry != null) return@LaunchedEffect
            if (android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.S) return@LaunchedEffect
            val maxR = PlayerPreferences.miniPlayerRevealBlurRadius.coerceAtLeast(1f)
            val entry = captureRevealBlurEntry(revealBlurHostView, playerRootCoordinates, maxR)
            if (entry != null) {
                revealBlurCloseEntry = entry
                RevealBlurSnapshotCache.put(revealBlurCacheKey, entry)
                cachedRevealEntry = entry
            }
        }
        val revealFrostContext = androidx.compose.ui.platform.LocalContext.current
        val revealFrostPainter = coil3.compose.rememberAsyncImagePainter(
            model = remember(metadata?.artworkUri) {
                coil3.request.ImageRequest.Builder(revealFrostContext)
                    .data(metadata?.artworkUri?.thumbnail(48))
                    .size(48)
                    .build()
            }
        )
        val morphMaxCardWidthPx = if (alignMiniPlayerRight) with(morphDensity) { miniPlayerMaxWidth.toPx() } else Float.MAX_VALUE

        Box(
            modifier = Modifier
                .fillMaxSize()
                .let { base ->
                    if (isLandscape && isTelevision) {
                        base.clip(androidx.compose.ui.graphics.RectangleShape)
                    } else {
                        // The expanded player is clipped to a window that is the floating bar when
                        // collapsed and grows into the full sheet: the edges and the bottom lift away
                        // as it opens, so the morph from the bar never shows a square slab.
                        base.graphicsLayer {
                            val p = layoutState.progress.coerceIn(0f, 1f)
                            if (sheetFullyOpen || p >= 0.9995f) {
                                // Not transitioning (settled open): 0 corner radius and no clip overhead.
                                clip = false
                                this.shape = androidx.compose.ui.graphics.RectangleShape
                            } else {
                                clip = true
                                this.shape = FloatingMorphShape(
                                    progress = p,
                                    sheetHeightPx = layoutState.value.toPx(),
                                    startInsetPx = morphStartPx,
                                    endInsetPx = morphEndPx,
                                    bottomInsetPx = morphBottomPx,
                                    cardRadiusPx = morphCardRadiusPx,
                                    // Transition to the calibrated screen corner radius while moving.
                                    topRadiusPx = morphTopRadiusPx,
                                    // Landscape: the sheet does not slide, the window grows from the
                                    // bottom, and the bar sits on the right on wide/landscape screens.
                                    fromBottom = morphFromBottom,
                                    maxCardWidthPx = morphMaxCardWidthPx,
                                    alignToEnd = alignMiniPlayerRight
                                )
                            }
                        }
                    }
                }
                .let { base ->
                    // Reveal: the player opens blurred and sharpens as it grows out of the bar.
                    if (revealBlurLive) {
                        val revealBlurCache = remember {
                            HashMap<Int, androidx.compose.ui.graphics.BlurEffect>()
                        }
                        base.graphicsLayer {
                            val raw = (1f - layoutState.progress).coerceIn(0f, 1f)
                            val amount = raw * raw * (3f - 2f * raw)
                            val radius = PlayerPreferences.miniPlayerRevealBlurRadius * amount
                            renderEffect = if (radius >= 0.4f) {
                                val q = radius.toInt().coerceAtLeast(1)
                                revealBlurCache.getOrPut(q) {
                                    androidx.compose.ui.graphics.BlurEffect(
                                        q.toFloat(),
                                        q.toFloat(),
                                        androidx.compose.ui.graphics.TileMode.Clamp
                                    )
                                }
                            } else {
                                null
                            }
                        }
                    } else if (revealBlurFrost) {
                        val revealBackdropColor = colorPalette.background0
                        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
                            // Optimised blur on Android 12+ via 3 pre-baked PixelCopy blur levels:
                            // when no snapshot is ready yet (e.g. immediately after switching to Reveal
                            // or on a fresh track), fall back cleanly to live hardware BlurEffect instead
                            // of fading a stretched 48px album image over the player.
                            val revealFallbackBlurCache = remember {
                                HashMap<Int, androidx.compose.ui.graphics.BlurEffect>()
                            }
                            base.graphicsLayer {
                                val p = layoutState.progress.coerceIn(0f, 1f)
                                val closing = layoutState.collapsing || revealWasExpanded
                                val activeEntry = if (closing) revealBlurCloseEntry ?: cachedRevealEntry else cachedRevealEntry
                                renderEffect = if (p < 0.999f && activeEntry == null) {
                                    val raw = 1f - p
                                    val amount = raw * raw * (3f - 2f * raw)
                                    val radius = PlayerPreferences.miniPlayerRevealBlurRadius * amount
                                    if (radius >= 0.4f) {
                                        val q = radius.toInt().coerceAtLeast(1)
                                        revealFallbackBlurCache.getOrPut(q) {
                                            androidx.compose.ui.graphics.BlurEffect(
                                                q.toFloat(),
                                                q.toFloat(),
                                                androidx.compose.ui.graphics.TileMode.Clamp
                                            )
                                        }
                                    } else {
                                        null
                                    }
                                } else {
                                    null
                                }
                            }.drawWithContent {
                                val p = layoutState.progress.coerceIn(0f, 1f)
                                if (p >= 0.999f) {
                                    drawContent()
                                } else {
                                    val closing = layoutState.collapsing || revealWasExpanded
                                    val dst = IntSize(
                                        size.width.toInt().coerceAtLeast(1),
                                        size.height.toInt().coerceAtLeast(1)
                                    )
                                    if (closing) {
                                        if (!revealBlurCloseCaptured && p in 0.65f..0.995f) {
                                            revealBlurCloseCaptured = true
                                        }
                                        val entry = revealBlurCloseEntry ?: cachedRevealEntry
                                        if (entry != null) {
                                            when {
                                                p >= 0.80f -> {
                                                    val t = ((0.97f - p) / 0.17f).coerceIn(0f, 1f)
                                                    drawContent()
                                                    if (t > 0.01f) {
                                                        drawImage(
                                                            image = entry.light,
                                                            dstSize = dst,
                                                            alpha = t,
                                                            filterQuality = androidx.compose.ui.graphics.FilterQuality.High
                                                        )
                                                    }
                                                }
                                                p >= 0.54f -> {
                                                    val t = ((0.80f - p) / 0.26f).coerceIn(0f, 1f)
                                                    drawRect(revealBackdropColor)
                                                    drawImage(
                                                        image = entry.light,
                                                        dstSize = dst,
                                                        alpha = 1f,
                                                        filterQuality = androidx.compose.ui.graphics.FilterQuality.High
                                                    )
                                                    drawImage(
                                                        image = entry.med,
                                                        dstSize = dst,
                                                        alpha = t,
                                                        filterQuality = androidx.compose.ui.graphics.FilterQuality.High
                                                    )
                                                }
                                                p >= 0.28f -> {
                                                    val t = ((0.54f - p) / 0.26f).coerceIn(0f, 1f)
                                                    drawRect(revealBackdropColor)
                                                    drawImage(
                                                        image = entry.med,
                                                        dstSize = dst,
                                                        alpha = 1f,
                                                        filterQuality = androidx.compose.ui.graphics.FilterQuality.High
                                                    )
                                                    drawImage(
                                                        image = entry.heavy,
                                                        dstSize = dst,
                                                        alpha = t,
                                                        filterQuality = androidx.compose.ui.graphics.FilterQuality.High
                                                    )
                                                }
                                                else -> {
                                                    drawRect(revealBackdropColor)
                                                    drawImage(
                                                        image = entry.heavy,
                                                        dstSize = dst,
                                                        alpha = 1f,
                                                        filterQuality = androidx.compose.ui.graphics.FilterQuality.High
                                                    )
                                                }
                                            }
                                        } else {
                                            drawContent()
                                        }
                                    } else {
                                        val entry = cachedRevealEntry
                                        if (entry != null) {
                                            when {
                                                p < 0.25f -> {
                                                    drawRect(revealBackdropColor)
                                                    drawImage(
                                                        image = entry.heavy,
                                                        dstSize = dst,
                                                        alpha = 1f,
                                                        filterQuality = androidx.compose.ui.graphics.FilterQuality.High
                                                    )
                                                }
                                                p < 0.52f -> {
                                                    val t = ((p - 0.25f) / 0.27f).coerceIn(0f, 1f)
                                                    drawRect(revealBackdropColor)
                                                    drawImage(
                                                        image = entry.heavy,
                                                        dstSize = dst,
                                                        alpha = 1f,
                                                        filterQuality = androidx.compose.ui.graphics.FilterQuality.High
                                                    )
                                                    drawImage(
                                                        image = entry.med,
                                                        dstSize = dst,
                                                        alpha = t,
                                                        filterQuality = androidx.compose.ui.graphics.FilterQuality.High
                                                    )
                                                }
                                                p < 0.78f -> {
                                                    val t = ((p - 0.52f) / 0.26f).coerceIn(0f, 1f)
                                                    drawRect(revealBackdropColor)
                                                    drawImage(
                                                        image = entry.med,
                                                        dstSize = dst,
                                                        alpha = 1f,
                                                        filterQuality = androidx.compose.ui.graphics.FilterQuality.High
                                                    )
                                                    drawImage(
                                                        image = entry.light,
                                                        dstSize = dst,
                                                        alpha = t,
                                                        filterQuality = androidx.compose.ui.graphics.FilterQuality.High
                                                    )
                                                }
                                                else -> {
                                                    val t = ((p - 0.78f) / 0.22f).coerceIn(0f, 1f)
                                                    drawContent()
                                                    drawImage(
                                                        image = entry.light,
                                                        dstSize = dst,
                                                        alpha = 1f - t,
                                                        filterQuality = androidx.compose.ui.graphics.FilterQuality.High
                                                    )
                                                }
                                            }
                                        } else {
                                            drawContent()
                                        }
                                    }
                                }
                            }
                        } else {
                            // Android 11 and below: no RenderEffect; fade a soft artwork layer.
                            base.drawWithContent {
                                drawContent()
                                val p = layoutState.progress.coerceIn(0f, 1f)
                                val amount = (1f - ((p - 0.25f) / 0.75f)).coerceIn(0f, 1f)
                                if (amount > 0.01f) {
                                    with(revealFrostPainter) { draw(size, alpha = amount) }
                                }
                            }
                        }
                    } else base
                }
                .heroRoot(hero)
                .onPlaced { playerRootCoordinates = it }
                .onSizeChanged { playerRootHeightPx = it.height.toFloat() }
        ) {
            val darkOverlayAlpha = animateFloatAsState(
                targetValue = if (activeLyricsShowing) 0.55f else 0.35f,
                label = "coverArtOverlayAlpha"
            )

            // In portrait Bleed mode, opening lyrics cleanly fades the Bleed artwork/canvas layer out and pauses
            // the composed BackgroundVideoView; in landscape Bleed stays visible alongside the right-side lyrics.
            val bleedPresence = animateFloatAsState(
                targetValue = if (isBleedVisible && (isLandscape || !isShowingLyrics)) 1f else 0f,
                animationSpec = tween(durationMillis = 320, easing = FastOutSlowInEasing),
                label = "fullscreenThumbnailBgAlpha"
            )
            // Portrait Bleed: the blurred backdrop follows the hero morph and is gone before the
            // artwork has landed in the lyrics header. Landscape Bleed fades with canvasProgress.
            val isAppleBleedZoomWipe: () -> Boolean = {
                coverMorphTransitions && isBleedHero && !spotifyActive && ((isCanvasActive && isVideoReady) || staticUsesCanvasStyle) &&
                    !isLandscapeMode && !isShowingLyrics && lyricsProgress.value <= 0.001f
            }
            val fullscreenBgAlpha: () -> Float = {
                val base = if (isBleedHero) {
                    if (isLandscapeMode) {
                        canvasProgress.value
                    } else if (isAppleBleedZoomWipe()) {
                        if (canvasProgress.value > 0.0005f) 1f else 0f
                    } else {
                        val span = if (isShowingLyrics) 0.45f else if (isCanvasActive || staticUsesCanvasStyle) 0.35f else 0.03f
                        canvasProgress.value * (1f - (lyricsProgress.value / span).coerceIn(0f, 1f))
                    }
                } else {
                    bleedPresence.value
                }
                base * swipeCanvasRevealState.value
            }
            val canvasHiddenByLyrics by remember(isLandscapeMode) { derivedStateOf { !isLandscapeMode && isShowingLyrics } }

            // Solid opaque backing so crossfading the Bleed layer and shader background (e.g. 0.5 + 0.5
            // = 0.75 combined alpha) can never let the screen behind the player peek through.
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(colorPalette.background0)
            )

            // The Bleed background is fully opaque, so while it is shown the (animated, shader
            // based) player background underneath would only burn GPU time: hide it, but keep it
            // composed so there is no hitch when the lyrics open.
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val wiping = isAppleBleedZoomWipe() &&
                            canvasProgress.value > 0.0005f && canvasProgress.value < 0.9995f
                        // Fade the heavy shader background in smoothly as the Bleed canvas retreats instead
                        // of snapping 0f -> 1f on frame 1 when opening lyrics over an active canvas.
                        alpha = when {
                            layoutState.progress <= 0.001f -> 0f
                            !isBleedVisible || wiping -> 1f
                            else -> (1f - fullscreenBgAlpha()).coerceIn(0f, 1f)
                        }
                    }
            ) {
            val isBgVisible by remember(layoutState) {
                derivedStateOf {
                    val wiping = isAppleBleedZoomWipe() &&
                        canvasProgress.value > 0.0005f && canvasProgress.value < 0.9995f
                    layoutState.progress > 0.001f && (!isBleedVisible || wiping || fullscreenBgAlpha() < 0.999f)
                }
            }
            when (playerBackgroundStyle) {
                PlayerPreferences.PlayerBackgroundStyle.Liquid -> {
                    LiquidBackground(
                        bitmap = sampleBitmap,
                        isPlaying = isPlayingState,
                        isActive = isBgVisible,
                        overlayAlpha = { darkOverlayAlpha.value },
                        fallbackColor = colorPalette.background0,
                        modifier = Modifier.fillMaxSize()
                    )
                }
                PlayerPreferences.PlayerBackgroundStyle.Fluid -> {
                    FluidBackground(
                        bitmap = sampleBitmap,
                        isPlaying = isPlayingState,
                        isActive = isBgVisible,
                        overlayAlpha = { darkOverlayAlpha.value },
                        fallbackColor = colorPalette.background0,
                        modifier = Modifier.fillMaxSize()
                    )
                }
                PlayerPreferences.PlayerBackgroundStyle.Blur -> {
                    BlurredArtworkBackground(
                        bitmap = sampleBitmap,
                        overlayAlpha = { darkOverlayAlpha.value },
                        fallbackColor = colorPalette.background0,
                        modifier = Modifier.fillMaxSize()
                    )
                }
                PlayerPreferences.PlayerBackgroundStyle.LavaLamp -> {
                    LavaLampBackground(
                        bitmap = sampleBitmap,
                        isActive = isBgVisible,
                        overlayAlpha = { darkOverlayAlpha.value },
                        fallbackColor = colorPalette.background0,
                        isLyricsOpen = activeLyricsShowing,
                        modifier = Modifier.fillMaxSize()
                    )
                }
                PlayerPreferences.PlayerBackgroundStyle.Gradient -> {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    0.5f to colorPalette.background1,
                                    1f to colorPalette.background0
                                )
                            )
                    )
                }
                PlayerPreferences.PlayerBackgroundStyle.Solid -> {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(colorPalette.background1)
                    )
                }
            }
            }

            // Always keep FullscreenThumbnailBackground composed when bleed mode is active so the
            // ExoPlayer inside BackgroundVideoView is never released — it only pauses instead.
            // This prevents the "canvas unloads when opening lyrics / collapsing player" bug.
            if (isBleedActive && mediaItem != null) {
                val currentArtworkUri = mediaItem?.mediaMetadata?.artworkUri
                    ?: binder?.player?.currentMediaItem?.mediaMetadata?.artworkUri
                    ?: binder?.player?.mediaMetadata?.artworkUri
                FullscreenThumbnailBackground(
                    artworkUri = currentArtworkUri,
                    fallbackBackgroundColor = colorPalette.background0,
                    alpha = fullscreenBgAlpha,
                    transitionBounds = fullscreenTransitionBounds,
                    isLandscape = isLandscape,
                    canvasVideoUrl = canvasVideoUrl,
                    isVideoReady = isVideoReady,
                    canvasTall = isTallCanvasVideo,
                    isSpotifyCanvas = spotifyActive,
                    canvasSuppressed = canvasHiddenByLyrics || isCoverSwiping,
                    showStaticBleed = staticUsesCanvasStyle,
                    hero = if (isBleedHero) hero else null,
                    lyricsProgress = { lyricsProgress.value },
                    heroProgress = { canvasProgress.value },
                    isBlurredBackgroundStyle = playerBackgroundStyle == PlayerPreferences.PlayerBackgroundStyle.Blur,
                    canvasContent =
                        if (isCanvasActive) {
                            { videoModifier, onFrame -> canvasContent(videoModifier, onFrame) }
                        } else {
                            null
                        }
                )
            }

            if (isPortraitWideLayerPresent) {
                Box(modifier = Modifier.fillMaxSize()) {
                    // The slot itself never moves, only the layer inside it does: that keeps the
                    // measured "natural" bounds stable while the video or artwork is morphing.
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
                                        lyricsProgress = lyricsProgress.value,
                                        canvasProgress = canvasProgress.value,
                                        coverRadius = heroCoverRadius,
                                        headerRadius = heroHeaderRadius,
                                        squareFlight = true,
                                        isStaticCover = isWideStaticLayer && !isWideCanvasActive
                                    )
                                    alpha *= swipeCanvasRevealState.value
                                }
                        ) {
                            if (isWideStaticLayer) {
                                // Static cover in the wide/fullscreen style; a canvas fades in over it.
                                val wideArtworkUri = mediaItem?.mediaMetadata?.artworkUri
                                Crossfade(
                                    targetState = wideArtworkUri,
                                    animationSpec = tween(350),
                                    label = "wideStaticArtwork",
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
                            if (isCanvasActive) CompositionLocalProvider(
                                LocalCanvasPositionCallback provides onWidePositionUpdate,
                                LocalCanvasLiveSamplingEnabled provides !wideBleedSync.isCachedLoopReady
                            ) {
                                canvasContent(
                                    Modifier.fillMaxSize(),
                                    onWideCanvasFrame
                                )
                            }
                        }
                    }
                }

                val wideBgAlphaState = animateFloatAsState(
                    targetValue = if (!isShowingLyrics && !isLyricsFullscreen && isWideReady) 1f else 0f,
                    animationSpec = tween(350, easing = FastOutSlowInEasing),
                    label = "playerWideScrimAlpha"
                )
                val wideBgVisible by remember(wideBgAlphaState, swipeCanvasRevealState) {
                    derivedStateOf { wideBgAlphaState.value * swipeCanvasRevealState.value > 0.001f }
                }
                if (wideBgVisible) {
                    // Protective gradient so white controls remain crisp over bright fullscreen covers/canvases.
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer { alpha = wideBgAlphaState.value * swipeCanvasRevealState.value }
                            .background(
                                Brush.verticalGradient(
                                    0.0f to Color.Black.copy(alpha = 0.08f),
                                    0.50f to Color.Transparent,
                                    0.78f to Color.Black.copy(alpha = 0.32f),
                                    1.0f to Color.Black.copy(alpha = 0.58f)
                                )
                            )
                    )
                }
            }

            val systemBarsInScope = PlayerPreferences.isSystemBarsScopeActive(
                playerOpen = layoutState.expanded,
                lyricsOpen = activeLyricsShowing
            )
            if (systemBarsInScope && PlayerPreferences.hideStatusBar) {
                FullScreenState(
                    shown = false,
                    type = WindowInsetsCompat.Type.statusBars()
                )
            }
            if (systemBarsInScope && PlayerPreferences.hideNavigationBar) {
                FullScreenState(
                    shown = false,
                    type = WindowInsetsCompat.Type.navigationBars()
                )
            }
            val keepAwakeView = androidx.compose.ui.platform.LocalView.current
            val keepAwake = systemBarsInScope && PlayerPreferences.lyricsKeepScreenAwake && isPlayingState
            androidx.compose.runtime.DisposableEffect(keepAwake) {
                if (keepAwake) keepAwakeView.keepScreenOn = true
                onDispose { if (keepAwake) keepAwakeView.keepScreenOn = false }
            }

            if (isLandscape) {
                LandscapePlayerContent(
                    binder = binder,
                    mediaItem = mediaItem,
                    media = mediaItem?.toUiMedia(duration),
                    position = position,
                    duration = duration,
                    shouldBePlaying = shouldBePlaying,
                    likedAt = likedAt,
                    setLikedAt = { likedAt = it },
                    trackLoopEnabled = trackLoopEnabled,
                    onToggleTrackLoop = { trackLoopEnabled = !trackLoopEnabled },
                    isShowingLyricsInLandscape = isShowingLyricsInLandscape,
                    onToggleLyrics = toggleActiveLyrics,
                    isShowingStatsForNerds = isShowingStatsForNerds,
                    onShowStatsForNerds = { isShowingStatsForNerds = it },
                    isShowingLyricsDialog = isShowingLyricsDialog,
                    openLyricsMenu = openLyricsMenu,
                    onShowLyricsDialog = { isShowingLyricsDialog = true },
                    onOpenAudioDialog = { audioDialogOpen = true },
                    onOpenMoreMenu = {
                        val b = binder ?: return@LandscapePlayerContent
                        val item = mediaItem ?: return@LandscapePlayerContent
                        menuState.display {
                            PlayerMenu(
                                onDismiss = menuState::hide,
                                mediaItem = item,
                                binder = b,
                                onShowSpeedDialog = { audioDialogOpen = true },
                                onShowNormalizationDialog = {
                                    boostDialogOpen = true
                                }.takeIf { volumeNormalization }
                            )
                        }
                    },
                    onOpenQueue = { playerBottomSheetState.expandSoft() },
                    onEnterPip = { pipHandler.enterPictureInPictureMode() },
                    isExpanded = layoutState.expanded,
                    isQueueExpanded = !playerBottomSheetState.collapsed,
                    isBleedActive = isBleedActive,
                    isBleedVisible = isBleedVisible,
                    isWideStyle = isWideStyle,
                    isCanvasActive = isCanvasActive,
                    isSquareCanvas = isSquareCanvas,
                    isVideoReady = isVideoReady,
                    staticUsesCanvasStyle = staticUsesCanvasStyle,
                    usesTranslucentUi = usesTranslucentUi,
                    staticCoverScale = staticCoverScale,
                    isCoverInteractive = isCoverInteractive,
                    hero = hero,
                    canvasProgress = canvasProgress.value,
                    lyricsProgress = lyricsProgress.value,
                    isSpotifyCanvas = spotifyActive,
                    heroCoverRadius = heroCoverRadius,
                    heroHeaderRadius = heroHeaderRadius,
                    bottomCollapsedBound = playerBottomSheetState.collapsedBound,
                    windowInsets = windowInsets,
                    nestedScrollConnection = layoutState.preUpPostDownNestedScrollConnection,
                    thumbnailContent = landscapeAwareThumbnailContent,
                    canvasContent = canvasContent,
                    lyricsContent = lyricsContent,
                    bottomActionsContent = { onAfter ->
                        renderBottomActions(
                            colorPalette.text,
                            colorPalette.background2,
                            true,
                            onAfter
                        )
                    },
                    coverSwipeState = coverSwipeState,
                    isCoverSwiping = isCoverSwiping,
                    swipeCanvasReveal = swipeCanvasRevealState,
                    modifier = Modifier.fillMaxSize()
                )
            } else BoxWithConstraints(
                modifier = containerModifier.fillMaxSize()
            ) {
                val totalHeight = maxHeight
                val totalWidth = maxWidth
                val topPadding = 24.dp
                val availableHeight = (totalHeight - topPadding).coerceAtLeast(0.dp)
                val isExpressive = playerLayout == PlayerPreferences.PlayerLayout.Expressive
                val fullPlayerControlsHeight = if (isExpressive) {
                    (availableHeight * 0.35f).coerceIn(244.dp, 268.dp)
                } else {
                    availableHeight * (1f / 2.5f)
                }
                // Keep controls height completely steady across lyrics/normal modes so opening lyrics
                // never collapses the SeekBar or relayouts the Controls tree on frame 1.
                val restingControlsHeight = fullPlayerControlsHeight
                val isCompactScreen = androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp < 640
                val isClassicLayout = playerLayout == PlayerPreferences.PlayerLayout.Classic
                val classicButtonSize = if (isCompactScreen) {
                    PlayerPreferences.classicPlayButtonSize.dp.coerceAtMost(64.dp)
                } else {
                    PlayerPreferences.classicPlayButtonSize.dp
                }
                val targetLyricsBottomInset = when {
                    isShowingLyrics && isLyricsFullscreen && isExpressive -> 82.dp
                    isShowingLyrics && isLyricsFullscreen -> 0.dp
                    isExpressive -> if (isCompactScreen) 160.dp else 168.dp
                    isClassicLayout -> 8.dp + 8.dp + classicButtonSize + 12.dp + 52.dp + 12.dp
                    else -> if (isCompactScreen) 148.dp else 152.dp
                }
                val lyricsBottomInset by animateDpAsState(
                    targetValue = targetLyricsBottomInset,
                    animationSpec = tween(durationMillis = 280, easing = FastOutSlowInEasing),
                    label = "lyricsBottomInset"
                )
                val controlsVisible = !isShowingLyrics || !isLyricsFullscreen || isExpressive
                val fullscreenShiftDpState = animateFloatAsState(
                    targetValue = if (isShowingLyrics && isLyricsFullscreen) -8f else 0f,
                    animationSpec = tween(durationMillis = 260, easing = FastOutSlowInEasing),
                    label = "lyricsFullscreenShift"
                )
                val controlsAlphaState = animateFloatAsState(
                    targetValue = if (controlsVisible) 1f else 0f,
                    animationSpec = tween(durationMillis = 300, easing = FastOutSlowInEasing),
                    label = "playerControlsAlpha"
                )
                val controlsMounted by remember(controlsVisible, controlsAlphaState) {
                    derivedStateOf { controlsVisible || controlsAlphaState.value > 0.001f }
                }

                val showTopHandle = PlayerPreferences.showPlayerTopHandle
                if (showTopHandle) {
                    val handleVisible = !(isShowingLyrics && isLyricsFullscreen)
                    val handleAlphaState = animateFloatAsState(
                        targetValue = if (handleVisible) 1f else 0f,
                        animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
                        label = "playerTopHandleAlpha"
                    )
                    var handlePressed by remember { mutableStateOf(false) }
                    val handleView = androidx.compose.ui.platform.LocalView.current
                    LaunchedEffect(handlePressed) {
                        if (handlePressed) handleView.impactHaptic()
                    }
                    val handleSizeSpec = remember {
                        spring<Dp>(dampingRatio = 0.65f, stiffness = 500f)
                    }
                    val handleWidth by animateDpAsState(
                        targetValue = if (handlePressed) 38.dp else 48.dp,
                        animationSpec = handleSizeSpec,
                        label = "playerTopHandleWidth"
                    )
                    val handleHeight by animateDpAsState(
                        targetValue = if (handlePressed) 3.5.dp else 5.dp,
                        animationSpec = handleSizeSpec,
                        label = "playerTopHandleHeight"
                    )
                    val handleColor = controlsInk.copy(alpha = 0.22f)
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .zIndex(2f)
                            .semantics {
                                contentDescription = "Collapse player"
                            }
                            .graphicsLayer {
                                alpha = handleAlphaState.value * layoutState.progress.coerceIn(0f, 1f)
                            }
                            .pointerInput(handleVisible, layoutState) {
                                if (!handleVisible) {
                                    handlePressed = false
                                    return@pointerInput
                                }
                                try {
                                    awaitPointerEventScope {
                                        var wasPressed = false
                                        var downPosition: androidx.compose.ui.geometry.Offset? = null
                                        var downSheetValue = layoutState.value
                                        var hasDragged = false
                                        while (true) {
                                            val event = awaitPointerEvent(
                                                androidx.compose.ui.input.pointer.PointerEventPass.Initial
                                            )
                                            val activeChange = event.changes.firstOrNull { it.pressed }
                                            val isPressed = activeChange != null
                                            if (isPressed && !wasPressed) {
                                                downPosition = activeChange!!.position
                                                downSheetValue = layoutState.value
                                                hasDragged = false
                                            }
                                            if (isPressed) {
                                                val start = downPosition
                                                val movedLocally = start != null &&
                                                    (activeChange!!.position - start).getDistance() > viewConfiguration.touchSlop
                                                val movedSheet = kotlin.math.abs(layoutState.value.value - downSheetValue.value) > 4f
                                                if (movedLocally || movedSheet || layoutState.isUserDragging || activeChange!!.isConsumed) {
                                                    hasDragged = true
                                                }
                                            } else if (wasPressed) {
                                                val movedSheet = kotlin.math.abs(layoutState.value.value - downSheetValue.value) > 4f
                                                if (!hasDragged && !movedSheet && !layoutState.isUserDragging && layoutState.progress > 0.98f) {
                                                    layoutState.collapseSoft()
                                                }
                                                downPosition = null
                                                hasDragged = false
                                            }
                                            wasPressed = isPressed
                                            handlePressed = isPressed
                                        }
                                    }
                                } finally {
                                    handlePressed = false
                                }
                            }
                            .padding(start = 24.dp, end = 24.dp, top = 8.dp, bottom = 10.dp)
                            .size(width = 48.dp, height = 5.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(width = handleWidth, height = handleHeight)
                                .background(handleColor, CircleShape)
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(top = topPadding)
                ) {
                    val isAccompanistLyrics =
                        PlayerPreferences.lyricsAnimationStyle == PlayerPreferences.LyricsAnimationStyle.Accompanist
                    // Defer heavy MetroLyricsView inflation past the heaviest part of the 450ms cover
                    // morph and seekbar collapse so opening lyrics stays smooth like Accompanist.
                    var lyricsReadyToMount by remember { mutableStateOf(isShowingLyrics) }
                    LaunchedEffect(isShowingLyrics, isAccompanistLyrics) {
                        if (isShowingLyrics) {
                            if (!lyricsReadyToMount) {
                                kotlinx.coroutines.delay(if (isAccompanistLyrics) 16L else 220L)
                                lyricsReadyToMount = true
                            }
                        } else {
                            lyricsReadyToMount = false
                        }
                    }
                    val lyricsAlphaState = animateFloatAsState(
                        targetValue = if (isShowingLyrics && lyricsReadyToMount) 1f else 0f,
                        animationSpec = if (isShowingLyrics) {
                            tween(280, easing = FastOutSlowInEasing)
                        } else {
                            tween(200, easing = FastOutSlowInEasing)
                        },
                        label = "LyricsAlpha"
                    )
                    val lyricsMounted by remember(lyricsAlphaState) {
                        derivedStateOf { lyricsReadyToMount || lyricsAlphaState.value > 0.001f }
                    }
                    val isFullscreenOverlayVisible = isBleedVisible || isWideReady
                    val showSwipeCover by remember(isFullscreenOverlayVisible, isCoverSwiping, swipeCanvasRevealState) {
                        derivedStateOf {
                            isFullscreenOverlayVisible && (isCoverSwiping || swipeCanvasRevealState.value < 0.999f)
                        }
                    }
                    val showCoverSlot by remember(isBleedVisible, isBleedHero, canvasProgress, showSwipeCover) {
                        derivedStateOf { !isBleedVisible || (isBleedHero && canvasProgress.value < 0.999f) || showSwipeCover }
                    }

                    // Keep the cover slot anchored at its full-player height so opening/closing lyrics
                    // never relayouts the hero slot or bumps layoutTick every frame mid-morph.
                    val coverBoxHeight = (availableHeight - fullPlayerControlsHeight).coerceAtLeast(0.dp)
                    val maxCoverSide = (totalWidth - 64.dp).coerceAtLeast(0.dp)
                    val minCoverSide = minOf(maxCoverSide, 140.dp)
                    val coverSlack = (coverBoxHeight - maxCoverSide - 16.dp)
                        .coerceAtLeast(0.dp)
                    // Match Metrolist's vertical Arrangement.Center symmetry between the top handle
                    // and either the active lyrics line (~264.dp) or the title (~224.dp). Slide the
                    // cover up first; hide background vocals if unshrunk space only fits the main
                    // line; shrink the cover square only if sliding all the way up still falls short.
                    val activeLineShowing = PlayerPreferences.lyricsPlayerLine && PlayerLyricsLineState.available
                    val estimatedSpacer = if (isExpressive) {
                        (fullPlayerControlsHeight - 224.dp).coerceAtLeast(0.dp)
                    } else {
                        20.dp
                    }
                    val controlsSpacerDp = if (PlayerLyricsLineState.controlsSpacerMeasured) {
                        PlayerLyricsLineState.controlsSpacerHeight
                    } else {
                        estimatedSpacer
                    }
                    val controlsTopSpace = 8.dp + controlsSpacerDp
                    // 44.dp main lane (38.dp + 6.dp bottom pad), +24.dp bg lane, +8.dp breathing gap.
                    val mainLineNeeded = 52.dp
                    val bgLineNeeded = 76.dp
                    val maxNoShrinkGapBelowCover = (coverBoxHeight - maxCoverSide - 8.dp).coerceAtLeast(0.dp)
                    val allowBackgroundLines = (maxNoShrinkGapBelowCover + controlsTopSpace) >= bgLineNeeded
                    LaunchedEffect(allowBackgroundLines) {
                        PlayerLyricsLineState.allowBackground = allowBackgroundLines
                    }

                    val baseCoverTopPad: Dp
                    val baseCoverBottomPad: Dp
                    if (isExpressive) {
                        val maxExtraPad = coverSlack
                        baseCoverTopPad = if (activeLineShowing) {
                            8.dp
                        } else {
                            8.dp + (fullPlayerControlsHeight - 224.dp).coerceAtLeast(0.dp).coerceAtMost(maxExtraPad)
                        }
                        baseCoverBottomPad = if (activeLineShowing) {
                            8.dp + (264.dp - fullPlayerControlsHeight).coerceAtLeast(0.dp).coerceAtMost(maxExtraPad)
                        } else 8.dp
                    } else {
                        val handleOffset = if (showTopHandle) (coverSlack * 0.45f).coerceIn(0.dp, 24.dp) else 0.dp
                        baseCoverTopPad = if (activeLineShowing) {
                            if (coverSlack >= 40.dp) 8.dp + ((coverSlack - 40.dp) * 0.28f).coerceIn(0.dp, 20.dp) else 8.dp
                        } else {
                            8.dp + handleOffset
                        }
                        baseCoverBottomPad = if (activeLineShowing && coverSlack < 36.dp) {
                            8.dp + ((36.dp - coverSlack) * 0.5f).coerceIn(0.dp, 16.dp)
                        } else 8.dp
                    }

                    val targetCoverTopPad: Dp
                    val targetCoverBottomPad: Dp
                    val targetCoverSide: Dp
                    if (activeLineShowing) {
                        val neededLyricsSpace = if (allowBackgroundLines) bgLineNeeded else mainLineNeeded
                        val neededGapBelowCover = (neededLyricsSpace - controlsTopSpace).coerceAtLeast(8.dp)
                        if (neededGapBelowCover > maxNoShrinkGapBelowCover) {
                            targetCoverTopPad = 8.dp
                            val maxBottomPad = (coverBoxHeight - targetCoverTopPad - minCoverSide).coerceAtLeast(8.dp)
                            targetCoverBottomPad = neededGapBelowCover.coerceAtMost(maxBottomPad)
                            targetCoverSide = (coverBoxHeight - targetCoverTopPad - targetCoverBottomPad)
                                .coerceIn(minCoverSide, maxCoverSide)
                        } else {
                            val currentGap = (coverBoxHeight - maxCoverSide + baseCoverBottomPad - baseCoverTopPad) / 2f
                            if (currentGap < neededGapBelowCover) {
                                targetCoverTopPad = 8.dp
                                val requiredBottomPad = neededGapBelowCover * 2f - (coverBoxHeight - maxCoverSide) + 8.dp
                                targetCoverBottomPad = maxOf(baseCoverBottomPad, requiredBottomPad)
                                    .coerceAtMost(maxNoShrinkGapBelowCover)
                            } else {
                                targetCoverTopPad = baseCoverTopPad
                                targetCoverBottomPad = baseCoverBottomPad
                            }
                            targetCoverSide = maxCoverSide
                        }
                    } else {
                        targetCoverTopPad = baseCoverTopPad
                        targetCoverBottomPad = baseCoverBottomPad
                        targetCoverSide = minOf(maxCoverSide, (coverBoxHeight - 16.dp).coerceAtLeast(minCoverSide))
                    }
                    var lastCoverTopPad by remember { mutableStateOf(targetCoverTopPad) }
                    var lastCoverBottomPad by remember { mutableStateOf(targetCoverBottomPad) }
                    var lastCoverSide by remember { mutableStateOf(targetCoverSide) }
                    if (!isShowingLyrics) {
                        lastCoverTopPad = targetCoverTopPad
                        lastCoverBottomPad = targetCoverBottomPad
                        lastCoverSide = targetCoverSide
                    }
                    val coverPadSpec = remember {
                        tween<Dp>(durationMillis = 350, easing = FastOutSlowInEasing)
                    }
                    val coverTopPad by animateDpAsState(
                        targetValue = lastCoverTopPad,
                        animationSpec = coverPadSpec,
                        label = "coverTopPad"
                    )
                    val coverBottomPad by animateDpAsState(
                        targetValue = lastCoverBottomPad,
                        animationSpec = coverPadSpec,
                        label = "coverBottomPad"
                    )
                    val coverSide by animateDpAsState(
                        targetValue = lastCoverSide,
                        animationSpec = coverPadSpec,
                        label = "coverSide"
                    )
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .fillMaxSize()
                            .zIndex(if (lyricsProgress.value < 0.999f) 1f else -1f)
                            .padding(bottom = fullPlayerControlsHeight)
                    ) {
                        if (showCoverSlot) {
                            Box(
                                modifier = Modifier
                                    .padding(
                                        start = 32.dp,
                                        end = 32.dp,
                                        top = coverTopPad,
                                        bottom = coverBottomPad
                                    )
                                    .size(coverSide)
                                    .heroCoverSlot(hero)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .graphicsLayer {
                                            val wipe = if ((isBleedHero || (isWideStaticLayer && coverMorphTransitions)) && !spotifyActive && !showSwipeCover) {
                                                hero.bleedZoomWipe(
                                                    lyricsProgress = lyricsProgress.value,
                                                    canvasProgress = canvasProgress.value,
                                                    coverRadius = heroCoverRadius
                                                )
                                            } else null
                                            if (wipe != null) {
                                                val cScale = (wipe.width / wipe.coverRect.width.coerceAtLeast(1f)).coerceAtLeast(0.001f)
                                                transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0f, 0f)
                                                scaleX = cScale
                                                scaleY = cScale
                                                translationX = wipe.left - wipe.coverRect.left
                                                translationY = wipe.top - wipe.coverRect.top
                                                alpha = 1f
                                                clip = true
                                                this.shape = hero.cachedRoundedShape(wipe.radius / cScale)
                                                compositingStrategy = CompositingStrategy.Offscreen
                                            } else if (showSwipeCover) {
                                                transformOrigin = androidx.compose.ui.graphics.TransformOrigin.Center
                                                compositingStrategy = CompositingStrategy.Auto
                                                hero.applyCoverLayer(
                                                    scope = this,
                                                    lyricsProgress = lyricsProgress.value,
                                                    canvasProgress = 0f,
                                                    coverRadius = heroCoverRadius,
                                                    headerRadius = heroHeaderRadius
                                                )
                                                clip = false
                                                alpha = (1f - swipeCanvasRevealState.value).coerceIn(0f, 1f)
                                            } else {
                                                transformOrigin = androidx.compose.ui.graphics.TransformOrigin.Center
                                                compositingStrategy = CompositingStrategy.Auto
                                                hero.applyCoverLayer(
                                                    scope = this,
                                                    lyricsProgress = lyricsProgress.value,
                                                    canvasProgress = canvasProgress.value,
                                                    coverRadius = heroCoverRadius,
                                                    headerRadius = heroHeaderRadius
                                                )
                                            }
                                        }
                                        .drawWithContent {
                                            val wipe = if ((isBleedHero || (isWideStaticLayer && coverMorphTransitions)) && !spotifyActive && !showSwipeCover) {
                                                hero.bleedZoomWipe(
                                                    lyricsProgress = lyricsProgress.value,
                                                    canvasProgress = canvasProgress.value,
                                                    coverRadius = heroCoverRadius
                                                )
                                            } else null
                                            drawContent()
                                            if (wipe != null) {
                                                val cScale = (wipe.width / wipe.coverRect.width.coerceAtLeast(1f)).coerceAtLeast(0.001f)
                                                val cStartY = (wipe.wipeScreenY - wipe.top) / cScale
                                                val cEndY = cStartY + wipe.featherPx / cScale
                                                drawRect(
                                                    brush = Brush.verticalGradient(
                                                        0f to Color.Transparent,
                                                        1f to Color.Black,
                                                        startY = cStartY,
                                                        endY = cEndY
                                                    ),
                                                    blendMode = BlendMode.DstIn
                                                )
                                            }
                                        }
                                ) {
                                    thumbnailContent(Modifier)
                                }
                            }
                        }

                        if (isFullscreenOverlayVisible && !isShowingLyrics) {
                            FullscreenArtworkOverlay(
                                binder = binder,
                                isShowingLyrics = isShowingLyrics,
                                onShowLyrics = {
                                    if (it && trackLyricsAvailable == false) return@FullscreenArtworkOverlay
                                    clearPendingLyrics()
                                    isShowingLyrics = it
                                },
                                isShowingStatsForNerds = isShowingStatsForNerds,
                                onShowStatsForNerds = { isShowingStatsForNerds = it },
                                likedAt = likedAt,
                                setLikedAt = { likedAt = it },
                                nestedScrollConnection = layoutState.preUpPostDownNestedScrollConnection,
                                isShowingLyricsDialog = isShowingLyricsDialog,
                                onShowLyricsDialog = { isShowingLyricsDialog = true },
                                onEnterPip = { pipHandler.enterPictureInPictureMode() },
                                allowLyricsTap = trackLyricsAvailable != false,
                                coverSwipeState = coverSwipeState,
                                horizontalSwipeEdgePadding = 32.dp,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                    }

                    // Lyrics container keeps a steady height so toggling fullscreen never relayouts the LazyColumn.
                    if (lyricsMounted) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(bottom = lyricsBottomInset)
                                .clipToBounds()
                                .graphicsLayer {
                                    val slidePx = if (PlayerPreferences.lyricsOpenSlideUp) {
                                        (1f - lyricsAlphaState.value) * 44.dp.toPx()
                                    } else 0f
                                    alpha = lyricsAlphaState.value
                                    translationY = fullscreenShiftDpState.value * density + slidePx
                                }
                        ) {
                            lyricsContent(Modifier.fillMaxSize().padding(horizontal = 16.dp))
                        }
                    }

                    // Controls fade away cleanly without shrinking their height.
                    if (controlsMounted) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .fillMaxWidth()
                                .height(restingControlsHeight)
                                .zIndex(2f)
                                .graphicsLayer { alpha = controlsAlphaState.value }
                        ) {
                            controlsContent(
                                Modifier
                                    .padding(vertical = 8.dp)
                                    .fillMaxSize()
                            )
                        }
                    }
                }
            }

            if (PlayerPreferences.showStatusBarGradient) {
                val topInset = windowInsets.only(WindowInsetsSides.Top).asPaddingValues().calculateTopPadding()
                val scrimHeight = (topInset + 36.dp).coerceAtLeast(64.dp)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(scrimHeight)
                        .align(Alignment.TopCenter)
                        .background(
                            Brush.verticalGradient(
                                0.0f to Color.Black.copy(alpha = 0.60f),
                                0.40f to Color.Black.copy(alpha = 0.30f),
                                1.0f to Color.Transparent
                            )
                        )
                )
            }

            val statusBarView = androidx.compose.ui.platform.LocalView.current
            val playerOpenForStatusBar by remember(layoutState) {
                derivedStateOf { layoutState.expanded || layoutState.progress > 0.5f }
            }
            val queueCollapsedForStatusBar by remember(playerBottomSheetState) {
                derivedStateOf { playerBottomSheetState.collapsed }
            }
            val forceLightStatusBarIcons = playerOpenForStatusBar &&
                queueCollapsedForStatusBar &&
                !appearance.colorPalette.isDark && (
                    (isLandscape && usesTranslucentUi) ||
                        !lightControlsBackdrop ||
                        PlayerPreferences.showStatusBarGradient
                )
            val forceLightNavBarIcons = playerOpenForStatusBar &&
                queueCollapsedForStatusBar &&
                !appearance.colorPalette.isDark &&
                isLandscape &&
                usesTranslucentUi
            androidx.compose.runtime.DisposableEffect(
                statusBarView,
                forceLightStatusBarIcons,
                forceLightNavBarIcons,
                appearance.colorPalette.isDark
            ) {
                val window = statusBarView.context.findActivityNullable()?.window
                val controller = window?.let { androidx.core.view.WindowCompat.getInsetsController(it, statusBarView) }
                if (controller != null) {
                    if (forceLightStatusBarIcons) controller.isAppearanceLightStatusBars = false
                    if (forceLightNavBarIcons) controller.isAppearanceLightNavigationBars = false
                }
                onDispose {
                    if (controller != null) {
                        if (forceLightStatusBarIcons) {
                            controller.isAppearanceLightStatusBars = !appearance.colorPalette.isDark
                        }
                        if (forceLightNavBarIcons) {
                            controller.isAppearanceLightNavigationBars = !appearance.colorPalette.isDark
                        }
                    }
                }
            }

        }


        if (audioDialogOpen) PlaybackSettingsDialog(
            speed = speed,
            pitch = pitch,
            onSpeedChange = { speed = it },
            onPitchChange = { pitch = it },
            onDismiss = { audioDialogOpen = false }
        )

        if (boostDialogOpen) {
            fun submit(state: Float) = transaction {
                mediaItem?.mediaId?.let { mediaId ->
                    Database.setLoudnessBoost(
                        songId = mediaId,
                        loudnessBoost = state.takeUnless { it == 0f }
                    )
                }
            }

            SliderDialog(
                onDismiss = { boostDialogOpen = false },
                title = stringResource(R.string.volume_boost)
            ) {
                SliderDialogBody(
                    provideState = {
                        val state = remember { mutableFloatStateOf(0f) }

                        LaunchedEffect(mediaItem) {
                            mediaItem?.mediaId?.let { mediaId ->
                                Database
                                    .loudnessBoost(mediaId)
                                    .distinctUntilChanged()
                                    .collect { state.floatValue = it ?: 0f }
                            }
                        }

                        state
                    },
                    onSlideComplete = { submit(it) },
                    min = -20f,
                    max = 20f,
                    toDisplay = { stringResource(R.string.format_db, "%.2f".format(it)) }
                )
                Box(
                    modifier = Modifier.fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    SecondaryTextButton(
                        text = stringResource(R.string.reset),
                        onClick = { submit(0f) }
                    )
                }
            }
        }

        if (sleepTimerDialogOpen) {
            SleepTimerDialog(
                binder = binder,
                sleepTimerMillisLeft = sleepTimerMillisLeft,
                onDismiss = { sleepTimerDialogOpen = false }
            )
        }

        if (binder != null) {
            val playerContentVisible by remember(layoutState) {
                derivedStateOf { layoutState.progress > 0.001f }
            }
            val queueModifier = if (isLandscape) {
                Modifier
                    .padding(
                        windowInsets
                            .only(WindowInsetsSides.Horizontal)
                            .asPaddingValues()
                    )
                    .widthIn(max = 560.dp)
                    .fillMaxWidth()
                    .fillMaxHeight()
                    .align(Alignment.BottomCenter)
            } else {
                Modifier
                    .fillMaxSize()
                    .align(Alignment.BottomCenter)
            }

            if (playerContentVisible && !playerBottomSheetState.collapsed) {
                BackHandler {
                    playerBottomSheetState.collapseSoft()
                }
                Spacer(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(Unit) {
                            detectTapGestures(
                                onTap = { playerBottomSheetState.collapseSoft() }
                            )
                        }
                )
            }

            AnimatedVisibility(
                visible = (!isLandscapeMode && !isTelevision) || !playerBottomSheetState.collapsed,
                enter = if (isLandscapeMode) {
                    slideInVertically(
                        animationSpec = tween(durationMillis = 350, easing = FastOutSlowInEasing),
                        initialOffsetY = { it }
                    ) + fadeIn(animationSpec = tween(durationMillis = 250))
                } else {
                    expandHorizontally(animationSpec = tween(durationMillis = 350, easing = FastOutSlowInEasing)) +
                        fadeIn(animationSpec = tween(durationMillis = 350, easing = FastOutSlowInEasing))
                },
                exit = if (isLandscapeMode) {
                    slideOutVertically(
                        animationSpec = tween(durationMillis = 300, easing = FastOutSlowInEasing),
                        targetOffsetY = { it }
                    ) + fadeOut(animationSpec = tween(durationMillis = 200))
                } else {
                    shrinkHorizontally(animationSpec = tween(durationMillis = 300, easing = FastOutSlowInEasing)) +
                        fadeOut(animationSpec = tween(durationMillis = 300, easing = FastOutSlowInEasing))
                },
                modifier = queueModifier
                    .zIndex(10f)
                    .offset {
                        if (!playerContentVisible) {
                            IntOffset(0, (layoutState.expandedBound + 100.dp).roundToPx())
                        } else {
                            IntOffset.Zero
                        }
                    }
            ) {
                val isBleedBarTranslucent = usesTranslucentUi || activeLyricsShowing
                val barBaseColor = lerpColor(colorPalette.text, controlsInk, whiteControlsProgress)
                val barIdleContainerColor = lerpColor(colorPalette.background2, controlsContainer2, whiteControlsProgress)

                // Build a custom collapsed bar row from the user's configured action list
                val customActionsContent: @Composable RowScope.() -> Unit = {
                    renderBottomActions(barBaseColor, barIdleContainerColor, false) {}
                }

                val dimBottomBar = isShowingLyrics &&
                    isLyricsFullscreen &&
                    PlayerPreferences.dimBottomBarInFullscreen &&
                    playerBottomSheetState.collapsed
                val bottomBarAlpha by animateFloatAsState(
                    targetValue = if (dimBottomBar) 0.4f else 1f,
                    animationSpec = tween(durationMillis = 300, easing = FastOutSlowInEasing),
                    label = "fullscreenBottomBarAlpha"
                )

                Box(
                    modifier = Modifier.graphicsLayer {
                        val frostActive = revealBlurFrost &&
                            android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S
                        val revealQueueAlpha = if (!frostActive) {
                            1f
                        } else {
                            val p = layoutState.progress.coerceIn(0f, 1f)
                            if (p >= 0.999f) {
                                1f
                            } else {
                                val closing = layoutState.collapsing || revealWasExpanded
                                val entry = if (closing) revealBlurCloseEntry ?: cachedRevealEntry else cachedRevealEntry
                                if (entry == null) {
                                    1f
                                } else if (closing) {
                                    if (p >= 0.80f) 1f - ((0.97f - p) / 0.17f).coerceIn(0f, 1f) else 0f
                                } else {
                                    if (p >= 0.78f) ((p - 0.78f) / 0.22f).coerceIn(0f, 1f) else 0f
                                }
                            }
                        }
                        alpha = bottomBarAlpha * revealQueueAlpha
                    }
                ) {
                    Queue(
                        layoutState = playerBottomSheetState,
                        binder = binder,
                        beforeContent = {},
                        afterContent = {},
                        customActionsContent = customActionsContent,
                        isTranslucentBar = isBleedBarTranslucent,
                        collapsedBlurRadius = {
                            val closing = layoutState.collapsing || revealWasExpanded
                            val frostFallback = revealBlurFrost &&
                                android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S &&
                                (if (closing) revealBlurCloseEntry ?: cachedRevealEntry else cachedRevealEntry) == null
                            if ((revealBlurLive || frostFallback) && playerBottomSheetState.collapsed) {
                                val raw = (1f - layoutState.progress).coerceIn(0f, 1f)
                                val amount = raw * raw * (3f - 2f * raw)
                                PlayerPreferences.miniPlayerRevealBlurRadius * 0.9f * amount
                            } else {
                                0f
                            }
                        },
                        shape = if (isTelevision || sheetFullyOpen) RoundedCornerShape(0.dp) else effectivePlayerShape,
                        popupCornerRadius = if (isTelevision) 0.dp else resolvedPlayerCornerRadius,
                        windowInsets = if (isLandscape) windowInsets.only(WindowInsetsSides.Top + WindowInsetsSides.Bottom) else windowInsets
                    )
                }
            }
        }

    }

        // Drawn outside BottomSheet so BottomSheet's `progress * 16` crossfade never fades the
        // morph cover in gradually when opening the miniplayer — mini cover despawn and morph
        // cover spawn happen on the exact same frame at full opacity.
        if (coverFlies && !hero.disableMiniMorph && !layoutState.dismissed) {
            val overlayContext = androidx.compose.ui.platform.LocalContext.current
            val overlayBaseSideDp = Dimensions.thumbnails.player.song - 64.dp
            val overlaySizePx = overlayBaseSideDp.px
            val overlayArtwork = metadata?.artworkUri
            val overlayRequest = remember(overlayArtwork, overlaySizePx) {
                coil3.request.ImageRequest.Builder(overlayContext)
                    .data(overlayArtwork?.thumbnail(overlaySizePx))
                    .size(overlaySizePx)
                    .crossfade(false)
                    .build()
            }
            LaunchedEffect(overlayRequest) {
                val result = coil3.SingletonImageLoader.get(overlayContext).execute(overlayRequest)
                if (result is coil3.request.SuccessResult && hero.overlayExpectedUri == overlayArtwork) {
                    hero.overlayReadyUri = overlayArtwork
                }
            }
            val overlayBaseSidePx = overlaySizePx.toFloat()
            SideEffect {
                hero.overlayBaseSidePx = overlayBaseSidePx
                if (hero.overlayExpectedUri != overlayArtwork) {
                    hero.overlayExpectedUri = overlayArtwork
                    if (hero.overlayReadyUri != overlayArtwork) hero.overlayReadyUri = null
                }
            }
            androidx.compose.runtime.DisposableEffect(hero) {
                hero.overlayActive = true
                onDispose { hero.overlayActive = false }
            }
            // Fixed-size overlay at (0, 0): graphicsLayer maps it directly onto the target
            // screen-space rect with zero layout/placement feedback loop.
            Box(
                modifier = Modifier
                    .size(overlayBaseSideDp)
                    .graphicsLayer {
                        val coverMul = 1f + (hero.staticCoverScale() - 1f) * (1f - hero.miniProgress()).coerceIn(0f, 1f)
                        hero.applyOverlayLayer(
                            scope = this,
                            lyricsProgress = hero.lyricsProgress(),
                            canvasProgress = hero.canvasProgress(),
                            coverRadius = hero.lastCoverRadius,
                            headerRadius = hero.lastHeaderRadius,
                            coverScale = coverMul,
                            addMiniShift = true
                        )
                    }
            ) {
                AsyncImage(
                    model = overlayRequest,
                    onSuccess = {
                        if (hero.overlayReadyUri != overlayArtwork) hero.overlayReadyUri = overlayArtwork
                    },
                    onError = {
                        if (hero.overlayReadyUri == overlayArtwork) hero.overlayReadyUri = null
                    },
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }

        val currentItem = mediaItem
        if (isTelevision && binder != null && currentItem != null) {
            val topSystemInset = windowInsets
                .union(WindowInsets.displayCutout)
                .only(WindowInsetsSides.Top)
                .asPaddingValues()
                .calculateTopPadding()
            TvTopMiniPlayer(
                binder = binder,
                mediaItem = currentItem,
                position = position,
                duration = duration,
                shouldBePlaying = shouldBePlaying,
                likedAt = likedAt,
                onToggleLike = { likedAt = if (likedAt == null) System.currentTimeMillis() else null },
                progress = layoutState.progress,
                topInset = topSystemInset,
                onExpand = { layoutState.expandSoft() },
                modifier = Modifier.align(Alignment.TopCenter)
            )
        }
    }
}

@Composable
@OptIn(UnstableApi::class)
private fun PlayerMenu(
    binder: PlayerService.Binder,
    mediaItem: MediaItem,
    onDismiss: () -> Unit,
    onShowSpeedDialog: (() -> Unit)? = null,
    onShowNormalizationDialog: (() -> Unit)? = null
) {
    val launchEqualizer by rememberEqualizerLauncher(audioSessionId = { binder.player.audioSessionId })
    val isGuestLocked by binder.listenTogether.guestPlaybackLocked.collectAsState()

    BaseMediaItemMenu(
        mediaItem = mediaItem,
        onStartRadio = if (isGuestLocked) null else {
            {
                binder.stopRadio()
                binder.player.seamlessPlay(mediaItem)
                binder.setupRadio(NavigationEndpoint.Endpoint.Watch(videoId = mediaItem.mediaId))
            }
        },
        onGoToEqualizer = launchEqualizer,
        onShowSleepTimer = {},
        onDismiss = onDismiss,
        onShowSpeedDialog = onShowSpeedDialog,
        onShowNormalizationDialog = onShowNormalizationDialog
    )
}

private fun onDismiss(binder: PlayerService.Binder) {
    binder.stopRadio()
    binder.player.clearMediaItems()
}

@Composable
internal fun FullscreenArtworkOverlay(
    binder: PlayerService.Binder?,
    isShowingLyrics: Boolean,
    onShowLyrics: (Boolean) -> Unit,
    isShowingStatsForNerds: Boolean,
    onShowStatsForNerds: (Boolean) -> Unit,
    likedAt: Long?,
    setLikedAt: (Long?) -> Unit,
    nestedScrollConnection: NestedScrollConnection,
    isShowingLyricsDialog: Boolean,
    onShowLyricsDialog: () -> Unit,
    onEnterPip: () -> Unit,
    modifier: Modifier = Modifier,
    allowLyricsTap: Boolean = true,
    onOverlayTap: (() -> Unit)? = null,
    coverSwipeState: CoverSwipeState? = null,
    horizontalSwipeEdgePadding: Dp = 32.dp
) {
    val (colorPalette) = LocalAppearance.current
    val (window, error) = windowState()
    val coroutineScope = rememberCoroutineScope()
    val transitionState = remember { SeekableTransitionState(false) }
    val transition = rememberTransition(transitionState, label = "fullscreenHeart")
    val opacity by transition.animateFloat(label = "fullscreenHeartOpacity") { if (it) 1f else 0f }
    val scale by transition.animateFloat(
        label = "fullscreenHeartScale",
        transitionSpec = { spring(dampingRatio = Spring.DampingRatioLowBouncy) }
    ) { if (it) 1f else 0f }
    val isInPip = isInPip()

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .nestedScroll(nestedScrollConnection)
            .pinchToToggle(
                key = isShowingLyricsDialog,
                direction = PinchDirection.Out,
                threshold = 1.05f,
                onPinch = {
                    if (isShowingLyrics) onShowLyricsDialog()
                }
            )
            .pinchToToggle(
                key = isShowingLyricsDialog,
                direction = PinchDirection.In,
                threshold = 0.95f,
                onPinch = { onEnterPip() }
            )
            .then(
                if (coverSwipeState != null) {
                    Modifier.coverSwipeGesture(
                        state = coverSwipeState,
                        binder = binder,
                        currentWindow = window,
                        enabled = !isInPip && !isShowingStatsForNerds && !isShowingLyrics && error == null,
                        horizontalEdgePadding = horizontalSwipeEdgePadding
                    )
                } else {
                    Modifier.onSwipe(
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
                }
            )
            .pointerInput(isShowingLyrics, isShowingStatsForNerds, onOverlayTap, allowLyricsTap) {
                if (!isShowingLyrics || onOverlayTap != null) {
                    detectTapGestures(
                        onTap = if (onOverlayTap != null) {
                            { onOverlayTap() }
                        } else if (allowLyricsTap) {
                            { onShowLyrics(true) }
                        } else null,
                        onLongPress = { onShowStatsForNerds(!isShowingStatsForNerds) },
                        onDoubleTap = {
                            if (likedAt == null) setLikedAt(System.currentTimeMillis())
                            coroutineScope.launch {
                                val spec = tween<Float>(durationMillis = 500)
                                transitionState.animateTo(true, spec)
                                transitionState.animateTo(false, spec)
                            }
                        }
                    )
                }
            }
    ) {
        val currentWindow = window
        if (currentWindow != null) {
            StatsForNerds(
                mediaId = currentWindow.mediaItem.mediaId,
                isDisplayed = isShowingStatsForNerds && error == null,
                onDismiss = { onShowStatsForNerds(false) },
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 24.dp, vertical = 12.dp)
            )

            Image(
                painter = painterResource(getAppIcon(R.drawable.heart)),
                contentDescription = null,
                colorFilter = ColorFilter.tint(colorPalette.accent),
                modifier = Modifier
                    .fillMaxSize(0.38f)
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

/** Gap between the floating mini player and the screen edges / system bars, scaled to the screen corner radius. */
@Composable
internal fun rememberFloatingPlayerMargin(): Dp {
    if (!PlayerPreferences.floatingMiniPlayer) return 0.dp
    val deviceCornerDp = app.vitune.android.ui.screens.settings.rememberDeviceCornerRadiusDp()
    val screenRadius = when {
        PlayerPreferences.playerCornerRadius >= 0f -> PlayerPreferences.playerCornerRadius
        deviceCornerDp != null -> deviceCornerDp
        else -> return 10.dp
    }
    return (screenRadius * 0.32f).coerceIn(8f, 14f).dp
}

/** Floating miniplayer corner radius; adapts automatically from screen corners only when opted in. */
@Composable
internal fun rememberFloatingPlayerCornerRadius(): Dp {
    if (!PlayerPreferences.floatingMiniPlayer) return 0.dp
    if (!PlayerPreferences.miniPlayerMatchScreenCorners) {
        return PlayerPreferences.miniPlayerCornerRadius.dp
    }
    val deviceCornerDp = app.vitune.android.ui.screens.settings.rememberDeviceCornerRadiusDp()
    val screenRadius = when {
        PlayerPreferences.playerCornerRadius >= 0f -> PlayerPreferences.playerCornerRadius
        deviceCornerDp != null -> deviceCornerDp
        else -> return PlayerPreferences.miniPlayerCornerRadius.dp
    }
    val marginDp = (screenRadius * 0.32f).coerceIn(8f, 14f)
    return (screenRadius - marginDp).coerceIn(12f, 32f).dp
}

internal val MiniCoverSize = 48.dp
internal val MiniCoverInset = 8.dp

@OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun MiniPlayerButton(
    onClick: () -> Unit,
    containerColor: Color,
    size: Dp,
    restCornerRadius: Dp,
    pressedCornerRadius: Dp,
    modifier: Modifier = Modifier,
    content: @Composable androidx.compose.foundation.layout.BoxScope.() -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val motion = remember { androidx.compose.material3.MotionScheme.expressive() }
    val cornerSpec = remember(motion) { motion.fastSpatialSpec<Dp>() }
    val colorSpec = remember(motion) { motion.fastEffectsSpec<Color>() }
    val cornerRadius by animateDpAsState(
        targetValue = if (isPressed) pressedCornerRadius else restCornerRadius,
        animationSpec = cornerSpec,
        label = "miniPlayerButtonCorner"
    )
    val animatedBg by androidx.compose.animation.animateColorAsState(
        targetValue = containerColor,
        animationSpec = colorSpec,
        label = "miniPlayerButtonBg"
    )
    val shape = RoundedCornerShape(cornerRadius)
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(size)
            .clip(shape)
            .background(animatedBg)
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(bounded = true),
                onClick = onClick
            ),
        content = content
    )
}

/**
- Clip window for the expanded player while it morphs from / to the floating bar. At progress 0 it
- is exactly the bar (inset from the sides, lifted off the bottom, fully rounded); at 1 it is the
- whole sheet with the usual rounded top.
 */
private data class FloatingMorphShape(
    val progress: Float,
    val sheetHeightPx: Float,
    val startInsetPx: Float,
    val endInsetPx: Float,
    val bottomInsetPx: Float,
    val cardRadiusPx: Float,
    val topRadiusPx: Float,
    val fromBottom: Boolean = false,
    val maxCardWidthPx: Float = Float.MAX_VALUE,
    val alignToEnd: Boolean = false
) : androidx.compose.ui.graphics.Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: androidx.compose.ui.unit.LayoutDirection,
        density: androidx.compose.ui.unit.Density
    ): androidx.compose.ui.graphics.Outline {
        val inverse = 1f - progress
        // The bar: between the insets, no wider than maxCardWidthPx, aligned to the end on wide
        // screens or centred otherwise.
        val isRtl = layoutDirection == androidx.compose.ui.unit.LayoutDirection.Rtl
        val leftInset = if (isRtl) endInsetPx else startInsetPx
        val rightInset = if (isRtl) startInsetPx else endInsetPx
        val available = (size.width - leftInset - rightInset).coerceAtLeast(0f)
        val cardWidth = minOf(available, maxCardWidthPx)
        val cardLeft = leftInset + if (alignToEnd) {
            if (isRtl) 0f else (available - cardWidth)
        } else {
            (available - cardWidth) / 2f
        }
        val cardRight = cardLeft + cardWidth
        val left = cardLeft * inverse
        val right = size.width - (size.width - cardRight) * inverse
        val top = if (fromBottom) (size.height - sheetHeightPx).coerceIn(0f, size.height) else 0f
        val bottom = if (fromBottom) {
            (size.height - bottomInsetPx * inverse).coerceIn(top, size.height)
        } else {
            (sheetHeightPx - bottomInsetPx * inverse).coerceIn(top, size.height)
        }
        val topRadius = cardRadiusPx + (topRadiusPx - cardRadiusPx) * progress
        val bottomRadius = cardRadiusPx + (topRadiusPx - cardRadiusPx) * progress
        val maxRadius = ((bottom - top) / 2f).coerceAtLeast(0f)
        return androidx.compose.ui.graphics.Outline.Rounded(
            androidx.compose.ui.geometry.RoundRect(
                left = left,
                top = top,
                right = right.coerceAtLeast(left),
                bottom = bottom,
                topLeftCornerRadius = androidx.compose.ui.geometry.CornerRadius(minOf(topRadius, maxRadius)),
                topRightCornerRadius = androidx.compose.ui.geometry.CornerRadius(minOf(topRadius, maxRadius)),
                bottomRightCornerRadius = androidx.compose.ui.geometry.CornerRadius(minOf(bottomRadius, maxRadius)),
                bottomLeftCornerRadius = androidx.compose.ui.geometry.CornerRadius(minOf(bottomRadius, maxRadius))
            )
        )
    }
}

private class RevealBlurEntry(
    val heavy: ImageBitmap,
    val med: ImageBitmap,
    val light: ImageBitmap
)

private object RevealBlurSnapshotCache {
    private val cache = android.util.LruCache<String, RevealBlurEntry>(4)

    fun get(key: String): RevealBlurEntry? = cache.get(key)

    fun put(key: String, entry: RevealBlurEntry) {
        cache.put(key, entry)
    }
}

private tailrec fun Context.findActivityWindow(): android.view.Window? = when (this) {
    is android.app.Activity -> window
    is android.content.ContextWrapper -> baseContext.findActivityWindow()
    else -> null
}

private fun revealBlurSigma(maxRadiusPx: Float, scaledW: Int, fullWidthPx: Int): Int {
    val ratio = scaledW.toFloat() / fullWidthPx.coerceAtLeast(1).toFloat()
    return (maxRadiusPx * ratio * 0.72f).roundToInt().coerceIn(2, 24)
}

private fun revealBlurFromPixels(rawPixels: IntArray, width: Int, height: Int, sigma: Int): ImageBitmap {
    val copy = rawPixels.copyOf()
    blurArtworkPixels(copy, width, height, sigma)
    return android.graphics.Bitmap.createBitmap(
        copy,
        width,
        height,
        android.graphics.Bitmap.Config.ARGB_8888
    ).asImageBitmap()
}

private suspend fun captureRevealBlurEntry(
    view: android.view.View,
    coords: LayoutCoordinates?,
    maxRadiusPx: Float
): RevealBlurEntry? {
    if (android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.O) return null
    if (!view.isAttachedToWindow || view.width <= 0 || view.height <= 0) return null
    val window = view.context.findActivityWindow() ?: return null
    val decorW = window.decorView.width
    val decorH = window.decorView.height
    if (decorW <= 4 || decorH <= 4) return null

    val bounds = coords?.takeIf { it.isAttached }?.boundsInWindow()
    val loc = IntArray(2).also { view.getLocationInWindow(it) }
    val left = (bounds?.left?.toInt() ?: loc[0]).coerceIn(0, (decorW - 4).coerceAtLeast(0))
    val top = (bounds?.top?.toInt() ?: loc[1]).coerceIn(0, (decorH - 4).coerceAtLeast(0))
    val right = (bounds?.right?.toInt() ?: (loc[0] + view.width)).coerceIn(left + 4, decorW)
    val bottom = (bounds?.bottom?.toInt() ?: (loc[1] + view.height)).coerceIn(top + 4, decorH)
    val rw = right - left
    val rh = bottom - top
    if (rw < 8 || rh < 8) return null

    val scale = minOf(1f, 240f / maxOf(rw, rh).toFloat())
    val tw = (rw * scale).toInt().coerceAtLeast(2)
    val th = (rh * scale).toInt().coerceAtLeast(2)
    val dest = android.graphics.Bitmap.createBitmap(tw, th, android.graphics.Bitmap.Config.ARGB_8888)
    val srcRect = android.graphics.Rect(left, top, right, bottom)
    val captured = kotlinx.coroutines.withTimeoutOrNull(300L) {
        kotlinx.coroutines.suspendCancellableCoroutine<android.graphics.Bitmap?> { cont ->
            runCatching {
                android.view.PixelCopy.request(
                    window,
                    srcRect,
                    dest,
                    { result ->
                        if (cont.isActive) {
                            if (result == android.view.PixelCopy.SUCCESS) {
                                cont.resumeWith(kotlin.Result.success(dest))
                            } else {
                                dest.recycle()
                                cont.resumeWith(kotlin.Result.success(null))
                            }
                        } else {
                            dest.recycle()
                        }
                    },
                    android.os.Handler(android.os.Looper.getMainLooper())
                )
            }.onFailure {
                dest.recycle()
                if (cont.isActive) cont.resumeWith(kotlin.Result.success(null))
            }
        }
    } ?: return null

    return withContext(Dispatchers.Default) {
        val raw = IntArray(tw * th)
        captured.getPixels(raw, 0, tw, 0, 0, tw, th)
        captured.recycle()
        val sigma = revealBlurSigma(maxRadiusPx, tw, rw)
        val heavy = revealBlurFromPixels(raw, tw, th, sigma)
        val med = revealBlurFromPixels(raw, tw, th, (sigma * 0.55f).roundToInt().coerceAtLeast(1))
        val light = revealBlurFromPixels(raw, tw, th, (sigma * 0.24f).roundToInt().coerceAtLeast(1))
        RevealBlurEntry(heavy = heavy, med = med, light = light)
    }
}
