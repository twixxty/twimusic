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
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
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
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.SnapshotMutationPolicy
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.neverEqualPolicy
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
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

    OnGlobalRoute { if (!layoutState.collapsed) layoutState.collapseSoft() }

    if (mediaItem != null) Box(modifier = modifier.fillMaxSize()) {
        BottomSheet(
        state = layoutState,
        modifier = Modifier
            .align(Alignment.BottomCenter)
            .fillMaxSize()
            .graphicsLayer {
                if (isTelevision && layoutState.collapsed) alpha = 0f
            },
        verticalSlide = sheetSlides,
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
            Box(
                contentAlignment = if (alignMiniPlayerRight) Alignment.BottomEnd else Alignment.BottomCenter,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(
                        start = horizontalBottomPaddingValues.calculateStartPadding(layoutDirection) +
                            floatingPlayerMargin,
                        end = horizontalBottomPaddingValues.calculateEndPadding(layoutDirection) +
                            floatingPlayerMargin,
                        bottom = horizontalBottomPaddingValues.calculateBottomPadding() + floatingPlayerMargin
                    )
            ) {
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
                        ) else modifier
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
                                width = runCatching {
                                    size.width * (position.toFloat() / duration.absoluteValue)
                                }.getOrElse { 0f },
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
                    .height(Dimensions.items.collapsedPlayerHeight)
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.height(Dimensions.items.collapsedPlayerHeight)
                ) {
                    AsyncImage(
                        model = metadata?.artworkUri?.thumbnail(Dimensions.thumbnails.song.px),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .padding(start = MiniCoverInset)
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
                    AnimatedContent(
                        targetState = metadata?.title?.toString().orEmpty(),
                        label = "",
                        transitionSpec = { fadeIn() togetherWith fadeOut() }
                    ) { text ->
                        BasicText(
                            text = text,
                            style = typography.xs.semiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    AnimatedVisibility(visible = metadata?.artist != null) {
                        AnimatedContent(
                            targetState = metadata?.artist?.toString().orEmpty(),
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
                                    overflow = TextOverflow.Ellipsis
                                )

                                AnimatedVisibility(visible = extras?.explicit == true) {
                                    Image(
                                        painter = painterResource(R.drawable.explicit),
                                        contentDescription = null,
                                        colorFilter = ColorFilter.tint(colorPalette.text),
                                        modifier = Modifier.size(15.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.width(2.dp))

                Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.height(Dimensions.items.collapsedPlayerHeight)
                ) {
                val isGuest = binder?.listenTogether?.isGuestPlaybackLocked == true
                if (isGuest) {
                    var isMuted by remember { mutableStateOf(binder?.player?.volume == 0f) }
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
                } else {
                    AnimatedVisibility(visible = isShowingPrevButtonCollapsed) {
                        IconButton(
                            icon = R.drawable.play_skip_back,
                            color = colorPalette.text,
                            onClick = { binder?.player?.forceSeekToPrevious() },
                            modifier = Modifier
                                .padding(horizontal = 4.dp, vertical = 8.dp)
                                .size(20.dp)
                        )
                    }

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

                Spacer(modifier = Modifier.width(2.dp))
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
        var loopDialogOpen by rememberSaveable { mutableStateOf(false) }

        val activeLyricsShowing = if (isLandscape) isShowingLyricsInLandscape else isShowingLyrics
        val toggleActiveLyrics: () -> Unit = {
            if (isLandscapeMode) {
                isShowingLyricsInLandscape = !isShowingLyricsInLandscape
            } else {
                if (isShowingLyrics) {
                    isLyricsFullscreen = false
                    isShowingLyrics = false
                } else {
                    isShowingLyrics = true
                }
            }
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
            if (!layoutState.expanded && isLyricsFullscreen) {
                isLyricsFullscreen = false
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

        val renderBottomActions: @Composable RowScope.(Color, Color, Boolean, () -> Unit) -> Unit = { baseTint, idleContainerColor, ensureQueue, onAfterAction ->
            val activeBinder = binder
            if (activeBinder != null) {
                val actionsToRender = if (ensureQueue && PlayerPreferences.PlayerBottomAction.Queue !in activeActions) {
                    activeActions + PlayerPreferences.PlayerBottomAction.Queue
                } else {
                    activeActions
                }
                actionsToRender.forEachIndexed { actionIndex, bottomAction ->
                    val isActive = when (bottomAction) {
                        PlayerPreferences.PlayerBottomAction.Lyrics -> activeLyricsShowing
                        PlayerPreferences.PlayerBottomAction.Repeat -> trackLoopEnabled
                        PlayerPreferences.PlayerBottomAction.Like -> likedAt != null
                        PlayerPreferences.PlayerBottomAction.SleepTimer -> sleepTimerMillisLeft > 0L
                        PlayerPreferences.PlayerBottomAction.StatsForNerds -> isShowingStatsForNerds
                        PlayerPreferences.PlayerBottomAction.CanvasToggle -> enableCanvas
                        else -> false
                    }
                    val activeColor = if (bottomAction == PlayerPreferences.PlayerBottomAction.Like)
                        colorPalette.favoritesIcon else colorPalette.accent
                    val iconRes = when (bottomAction) {
                        PlayerPreferences.PlayerBottomAction.Like ->
                            if (likedAt != null) R.drawable.heart else R.drawable.heart_outline
                        else -> bottomAction.icon
                    }
                    val onActionClick: () -> Unit = {
                        onAfterAction()
                        when (bottomAction) {
                            PlayerPreferences.PlayerBottomAction.Lyrics -> toggleActiveLyrics()
                            PlayerPreferences.PlayerBottomAction.Repeat ->
                                trackLoopEnabled = !trackLoopEnabled
                            PlayerPreferences.PlayerBottomAction.Queue ->
                                playerBottomSheetState.expandSoft()
                            PlayerPreferences.PlayerBottomAction.Shuffle ->
                                activeBinder.player.shuffleQueue()
                            PlayerPreferences.PlayerBottomAction.Like ->
                                likedAt = if (likedAt == null) System.currentTimeMillis() else null
                            PlayerPreferences.PlayerBottomAction.SleepTimer ->
                                sleepTimerDialogOpen = true
                            PlayerPreferences.PlayerBottomAction.AudioSettings ->
                                audioDialogOpen = true
                            PlayerPreferences.PlayerBottomAction.Equalizer ->
                                launchEqualizer()
                            PlayerPreferences.PlayerBottomAction.Radio -> {
                                mediaItem?.let { item ->
                                    activeBinder.stopRadio()
                                    activeBinder.player.seamlessPlay(item)
                                    activeBinder.setupRadio(
                                        NavigationEndpoint.Endpoint.Watch(videoId = item.mediaId)
                                    )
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
                                if (!isLandscapeMode && isShowingLyrics && !isShowingStatsForNerds) {
                                    isLyricsFullscreen = false
                                    isShowingLyrics = false
                                    isShowingStatsForNerds = true
                                } else {
                                    isShowingStatsForNerds = !isShowingStatsForNerds
                                }
                            }
                            PlayerPreferences.PlayerBottomAction.VolumeBoost ->
                                boostDialogOpen = true
                            PlayerPreferences.PlayerBottomAction.CanvasToggle ->
                                enableCanvas = !enableCanvas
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
                                            }.takeIf { volumeNormalization },
                                            onShowLoopDialog = { loopDialogOpen = true }
                                        )
                                    }
                                }
                            }
                        }
                    }
                    if (LocalIsExpressiveTheme.current && expressiveBottomBar) {
                        ExpressiveActionButton(
                            icon = iconRes,
                            index = actionIndex,
                            count = actionsToRender.size,
                            active = isActive,
                            activeColor = activeColor,
                            onActiveColor = colorPalette.onAccent,
                            idleContainer = idleContainerColor,
                            idleContent = baseTint,
                            onClick = onActionClick
                        )
                    } else {
                        IconButton(
                            icon = iconRes,
                            color = if (isActive) activeColor else baseTint,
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

        val allowCanvas = PlayerPreferences.enableCanvas
        val isMobileBlocked = PlayerPreferences.canvasLoadOnlyWifi && context.isMobileData()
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
        // recomposition and layout work.
        val hero = remember { CoverHeroState() }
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
        val shouldShrinkStaticCover = !isBleedVisible &&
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
        val isBleedHero = isFullscreenArtworkStyle && coverMorphTransitions
        val canvasProgress = animateFloatAsState(
            targetValue = if (isWideReady || (isBleedHero && isBleedVisible)) 1f else 0f,
            animationSpec = if (isWideLayerPresent || (isBleedHero && isBleedActive)) {
                tween(HeroCanvasDurationMillis, easing = HeroEasing)
            } else {
                snap()
            },
            label = "heroCanvasProgress"
        )
        // Bleed and Wide share the translucent controls + white typography styling.
        val usesTranslucentUi = isBleedVisible || isWideReady
        val heroDensity = LocalDensity.current
        val heroLayoutDirection = androidx.compose.ui.platform.LocalLayoutDirection.current
        SideEffect {
            hero.lyricsProgress = { lyricsProgress.value }
            hero.canvasProgress = { canvasProgress.value }
            hero.morphEnabled = coverMorphTransitions
            hero.canvasIsSeparateVideo = spotifyActive
            // Disable miniplayer-to-player cover morph completely in landscape.
            val heroStart = horizontalBottomPaddingValues.calculateStartPadding(heroLayoutDirection) +
                floatingPlayerMargin + MiniCoverInset
            val heroBottomInset = horizontalBottomPaddingValues.calculateBottomPadding()
            hero.miniProgress = if (!coverFlies) ({ 0f }) else ({ (1f - layoutState.progress).coerceIn(0f, 1f) })
            hero.miniRect = if (!coverFlies) ({ null }) else ({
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
                    androidx.compose.ui.geometry.Rect(left, top, left + side, top + side)
                }
            })
            hero.miniShift = if (!sheetSlides) ({ 0f }) else ({ with(heroDensity) { (layoutState.expandedBound - layoutState.value).toPx() } })
            hero.miniRadius = {
                with(heroDensity) {
                    if (PlayerPreferences.floatingMiniPlayer) {
                        (floatingPlayerCornerRadius - 8.dp).coerceAtLeast(6.dp).toPx()
                    } else {
                        thumbnailCornerSize.toPx()
                    }
                }
            }
        }
        val isCoverInteractive by remember { derivedStateOf { canvasProgress.value < 0.5f } }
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
                        isPlaying = !layoutState.collapsed && !layoutState.dismissed && (isLandscape || !isShowingLyrics) && (!PlayerPreferences.pauseCanvasWithSong || isPlayingState),
                        // In portrait the cover -> canvas crossfade is driven by the hero morph / FullscreenThumbnailBackground,
                        // and in landscape it is driven by canvasProgress / FullscreenThumbnailBackground.
                        fadeInDurationMillis = wideCanvasFadeMillis,
                        useSurfaceView = isTvInCanvas,
                        surfaceVisible = !layoutState.collapsed && !layoutState.dismissed && layoutState.progress > 0.95f && (isLandscapeInCanvas || !isShowingLyrics),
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
                    onShowLyrics = { isShowingLyrics = it },
                    isShowingStatsForNerds = isShowingStatsForNerds,
                    onShowStatsForNerds = { isShowingStatsForNerds = it },
                    onOpenDialog = { isShowingLyricsDialog = true },
                    likedAt = likedAt,
                    setLikedAt = { likedAt = it },
                    squareCanvasUrl = if (isCanvasActive && isSquareCanvas) canvasVideoUrl else null,
                    isPlaying = !layoutState.collapsed && !layoutState.dismissed && (isLandscape || !isShowingLyrics) && (!PlayerPreferences.pauseCanvasWithSong || isPlayingState),
                    squareCanvasAlpha = { hero.squareCanvasAlpha() },
                    coverScale = { staticCoverScale },
                    isCoverInteractive = isCoverInteractive,
                    onCoverTap = onCoverTap,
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
        // Bleed and Wide use translucent white controls / text styling.
        val useWhiteFullscreenControls = usesTranslucentUi || activeLyricsShowing
        val whiteControlsProgress by animateFloatAsState(
            targetValue = if (useWhiteFullscreenControls) 1f else 0f,
            animationSpec = tween(350, easing = FastOutSlowInEasing),
            label = "whiteControlsProgress"
        )
        val effectiveControlsAppearance = remember(appearance, whiteControlsProgress) {
            val t = whiteControlsProgress
            if (t <= 0.001f) {
                appearance
            } else {
                val palette = appearance.colorPalette
                appearance.copy(
                    colorPalette = palette.copy(
                        background1 = lerpColor(palette.background1, Color.White.copy(alpha = 0.16f), t),
                        background2 = lerpColor(palette.background2, Color.White.copy(alpha = 0.20f), t),
                        text = lerpColor(palette.text, Color.White, t),
                        textSecondary = lerpColor(palette.textSecondary, Color.White.copy(alpha = 0.84f), t),
                        textDisabled = lerpColor(palette.textDisabled, Color.White.copy(alpha = 0.50f), t),
                        isDark = if (t > 0.5f) true else palette.isDark
                    ),
                    typography = appearance.typography.copy(
                        color = lerpColor(appearance.typography.s.color, Color.White, t)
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
                        songTitleTopPx = top
                        artistBottomPx = top + coordinates.size.height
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
                    hero = hero,
                    onOpenLyricsMenu = openLyricsMenu,
                    mediaInfoModifier = mediaInfoBoundsModifier,
                    isBleedMode = usesTranslucentUi,
                    isSpotifyCanvas = spotifyActive && isVideoReady,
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
        val morphProgress = layoutState.progress.coerceIn(0f, 1f)
        val morphSheetHeightPx = with(morphDensity) { layoutState.value.toPx() }
        val morphStartPx = with(morphDensity) {
            (horizontalBottomPaddingValues.calculateStartPadding(morphLayoutDirection) + floatingPlayerMargin).toPx()
        }
        val morphEndPx = with(morphDensity) {
            (horizontalBottomPaddingValues.calculateEndPadding(morphLayoutDirection) + floatingPlayerMargin).toPx()
        }
        val morphBottomPx = with(morphDensity) {
            (horizontalBottomPaddingValues.calculateBottomPadding() + floatingPlayerMargin).toPx()
        }
        val deviceCornerRadiusDp = app.vitune.android.ui.screens.settings.rememberDeviceCornerRadiusDp()
        val resolvedPlayerCornerRadius = when {
            PlayerPreferences.playerCornerRadius >= 0f -> PlayerPreferences.playerCornerRadius.dp
            deviceCornerRadiusDp != null -> deviceCornerRadiusDp.dp
            else -> 12.dp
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
        var revealWasExpanded by remember(isLandscape) { mutableStateOf(layoutState.expanded) }
        LaunchedEffect(layoutState.collapsed, layoutState.dismissed, layoutState.expanded, layoutState.progress) {
            if (layoutState.collapsed || layoutState.dismissed) {
                revealBlurCloseEntry = null
                revealBlurCloseCaptured = false
                revealWasExpanded = false
            } else if (layoutState.expanded || layoutState.progress >= 0.985f) {
                revealWasExpanded = true
                revealBlurCloseEntry = null
                revealBlurCloseCaptured = false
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
                            clip = true
                            this.shape = FloatingMorphShape(
                                progress = morphProgress,
                                sheetHeightPx = morphSheetHeightPx,
                                startInsetPx = morphStartPx,
                                endInsetPx = morphEndPx,
                                bottomInsetPx = morphBottomPx,
                                cardRadiusPx = morphCardRadiusPx,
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
                .let { base ->
                    // Reveal: the player opens blurred and sharpens as it grows out of the bar.
                    if (revealBlurLive) {
                        base.graphicsLayer {
                            val raw = (1f - layoutState.progress).coerceIn(0f, 1f)
                            val amount = raw * raw * (3f - 2f * raw)
                            val radius = PlayerPreferences.miniPlayerRevealBlurRadius * amount
                            if (radius >= 0.4f) {
                                renderEffect = androidx.compose.ui.graphics.BlurEffect(
                                    radius,
                                    radius,
                                    androidx.compose.ui.graphics.TileMode.Clamp
                                )
                            }
                        }
                    } else if (revealBlurFrost) {
                        val revealBackdropColor = colorPalette.background0
                        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
                            // Optimised blur on Android 12+ via 3 pre-baked PixelCopy blur levels:
                            // sharp drawContent() is skipped below 0.80 progress so high-contrast bottom bar
                            // buttons never peek sharply through partially transparent blur.
                            base.drawWithContent {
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
                                            val amount = ((0.95f - p) / 0.65f).coerceIn(0f, 1f)
                                            if (amount > 0.01f) {
                                                with(revealFrostPainter) { draw(size, alpha = amount) }
                                            }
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
                                            val amount = (1f - ((p - 0.25f) / 0.75f)).coerceIn(0f, 1f)
                                            drawContent()
                                            if (amount > 0.01f) {
                                                with(revealFrostPainter) { draw(size, alpha = amount) }
                                            }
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
            val darkOverlayAlpha by animateFloatAsState(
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
            val fullscreenBgAlpha: () -> Float = {
                if (isBleedHero) {
                    if (isLandscapeMode) {
                        canvasProgress.value
                    } else {
                        val span = if (isShowingLyrics) 0.45f else if (isCanvasActive) 0.35f else 0.03f
                        canvasProgress.value * (1f - (lyricsProgress.value / span).coerceIn(0f, 1f))
                    }
                } else {
                    bleedPresence.value
                }
            }
            val canvasHiddenByLyrics by remember { derivedStateOf { !isLandscapeMode && isShowingLyrics } }

            // The Bleed background is fully opaque, so while it is shown the (animated, shader
            // based) player background underneath would only burn GPU time: hide it, but keep it
            // composed so there is no hitch when the lyrics open.
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        // Alpha 0 layers are skipped by the renderer, so this costs no GPU time at all.
                        alpha = if (layoutState.progress <= 0.001f || (isBleedVisible && fullscreenBgAlpha() >= 0.999f)) 0f else 1f
                    }
            ) {
            when (playerBackgroundStyle) {
                PlayerPreferences.PlayerBackgroundStyle.Liquid -> {
                    LiquidBackground(
                        bitmap = sampleBitmap,
                        isPlaying = isPlayingState,
                        overlayAlpha = { darkOverlayAlpha },
                        fallbackColor = colorPalette.background0,
                        modifier = Modifier.fillMaxSize()
                    )
                }
                PlayerPreferences.PlayerBackgroundStyle.Fluid -> {
                    FluidBackground(
                        bitmap = sampleBitmap,
                        isPlaying = isPlayingState,
                        overlayAlpha = { darkOverlayAlpha },
                        fallbackColor = colorPalette.background0,
                        modifier = Modifier.fillMaxSize()
                    )
                }
                PlayerPreferences.PlayerBackgroundStyle.Blur -> {
                    BlurredArtworkBackground(
                        bitmap = sampleBitmap,
                        overlayAlpha = { darkOverlayAlpha },
                        fallbackColor = colorPalette.background0,
                        modifier = Modifier.fillMaxSize()
                    )
                }
                PlayerPreferences.PlayerBackgroundStyle.LavaLamp -> {
                    LavaLampBackground(
                        bitmap = sampleBitmap,
                        overlayAlpha = { darkOverlayAlpha },
                        fallbackColor = colorPalette.background0,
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
                            .background(colorPalette.background0)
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
                    canvasSuppressed = canvasHiddenByLyrics,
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
                    // measured "natural" bounds stable while the video is morphing.
                    // A square, like the cover: the video is cropped to it instead of filling a tall
                    // box, and its lower edge melts into the background below.
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(1f)
                            .align(Alignment.TopCenter)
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
                                        headerRadius = heroHeaderRadius
                                    )
                                    compositingStrategy = CompositingStrategy.Offscreen
                                }
                                .drawWithContent {
                                    drawContent()
                                    drawRect(
                                        brush = Brush.verticalGradient(
                                            0.0f to Color.Black,
                                            0.82f to Color.Black,
                                            1.0f to Color.Transparent
                                        ),
                                        blendMode = BlendMode.DstIn
                                    )
                                }
                        ) {
                            if (isWideStaticLayer) {
                                // Static cover in the wide style; a canvas fades in over it.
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

                // Bleed background behind the controls: the cover's blurred extension fills the lower
                // part of the screen, and the canvas melts into it. Nothing is pushed under the canvas.
                val wideBgAlpha by animateFloatAsState(
                    targetValue = if (!isShowingLyrics && !isLyricsFullscreen && isWideReady) 1f else 0f,
                    animationSpec = tween(350, easing = FastOutSlowInEasing),
                    label = "playerWideBleedAlpha"
                )
                if (wideBgAlpha > 0.001f && mediaItem != null) {
                    FullscreenThumbnailBackground(
                        artworkUri = mediaItem?.mediaMetadata?.artworkUri,
                        fallbackBackgroundColor = colorPalette.background0,
                        alpha = { wideBgAlpha },
                        transitionBounds = null,
                        isLandscape = false,
                        isBlurredBackgroundStyle = true,
                        overlayMode = true,
                        blurFrame = wideCanvasFrame
                    )
                }
                if (wideBgAlpha > 0.001f) {
                    // Protective dark gradient so white controls remain crisp over bright Wide covers/canvases.
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .fillMaxHeight(0.62f)
                            .align(Alignment.BottomCenter)
                            .graphicsLayer { alpha = wideBgAlpha }
                            .background(
                                Brush.verticalGradient(
                                    0.0f to Color.Transparent,
                                    0.22f to Color.Black.copy(alpha = 0.08f),
                                    0.42f to Color.Black.copy(alpha = 0.22f),
                                    0.64f to Color.Black.copy(alpha = 0.40f),
                                    0.84f to Color.Black.copy(alpha = 0.54f),
                                    1.0f to Color.Black.copy(alpha = 0.64f)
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
                                }.takeIf { volumeNormalization },
                                onShowLoopDialog = { loopDialogOpen = true }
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
                            lerpColor(colorPalette.text, Color.White, whiteControlsProgress),
                            lerpColor(colorPalette.background2, Color.White.copy(alpha = 0.20f), whiteControlsProgress),
                            true,
                            onAfter
                        )
                    },
                    modifier = Modifier.fillMaxSize()
                )
            } else BoxWithConstraints(
                modifier = containerModifier.fillMaxSize()
            ) {
                val totalHeight = maxHeight
                val totalWidth = maxWidth
                val topPadding by animateDpAsState(
                    targetValue = if (isShowingLyrics && isLyricsFullscreen) 16.dp else 24.dp,
                    animationSpec = tween(durationMillis = 350, easing = FastOutSlowInEasing),
                    label = "playerTopPadding"
                )
                val availableHeight = (totalHeight - topPadding).coerceAtLeast(0.dp)
                val isExpressive = playerLayout == PlayerPreferences.PlayerLayout.Expressive
                val controlsTargetHeight = remember(availableHeight, isShowingLyrics, isLyricsFullscreen, isExpressive) {
                    when {
                        isLyricsFullscreen && isExpressive -> 96.dp
                        isLyricsFullscreen -> 0.dp
                        isShowingLyrics && isExpressive -> 180.dp
                        isShowingLyrics -> availableHeight * (1f / 2.7f)
                        else -> availableHeight * (1f / 2.5f)
                    }
                }
                val animatedControlsHeight by animateDpAsState(
                    targetValue = controlsTargetHeight,
                    animationSpec = tween(durationMillis = 350, easing = FastOutSlowInEasing),
                    label = "playerControlsHeight"
                )

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(top = topPadding)
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                    ) {
                        // Lyrics wait for the artwork to clear the way before fading in; they are
                        // composed right away though, so the (heavy) first composition happens
                        // before the morph starts to move instead of in the middle of it.
                        val lyricsAlpha by animateFloatAsState(
                            targetValue = if (isShowingLyrics) 1f else 0f,
                            animationSpec = if (isShowingLyrics) {
                                tween(300, delayMillis = 140, easing = FastOutSlowInEasing)
                            } else {
                                tween(200, easing = FastOutSlowInEasing)
                            },
                            label = "LyricsAlpha"
                        )

                        // The cover box stays composed in Bleed too (unless static covers already use the
                        // Bleed style): it is what grows into the Bleed window and what flies to the
                        // lyrics header, exactly like in Wide.
                        if (!isBleedVisible || (isBleedHero && !staticUsesCanvasStyle)) {
                            // The cover is always composed (so its image, swipe handling and square
                            // canvas stay alive) and is moved / faded purely in the graphics layer.
                            // This slot is measured un-transformed, the layer inside it is the
                            // thing that morphs towards the canvas or the lyrics header.
                            Box(
                                modifier = Modifier
                                    .padding(horizontal = 32.dp, vertical = 8.dp)
                                    .heroCoverSlot(hero)
                            ) {
                                Box(
                                    modifier = Modifier.graphicsLayer {
                                        hero.applyCoverLayer(
                                            scope = this,
                                            lyricsProgress = lyricsProgress.value,
                                            canvasProgress = canvasProgress.value,
                                            coverRadius = heroCoverRadius,
                                            headerRadius = heroHeaderRadius
                                        )
                                    }
                                ) {
                                    thumbnailContent(Modifier)
                                }
                            }
                        }

                        if ((isBleedVisible || isWideReady) && !isShowingLyrics) {
                            // Gesture surface above the (now invisible) cover box.
                            FullscreenArtworkOverlay(
                                binder = binder,
                                isShowingLyrics = isShowingLyrics,
                                onShowLyrics = { isShowingLyrics = it },
                                isShowingStatsForNerds = isShowingStatsForNerds,
                                onShowStatsForNerds = { isShowingStatsForNerds = it },
                                likedAt = likedAt,
                                setLikedAt = { likedAt = it },
                                nestedScrollConnection = layoutState.preUpPostDownNestedScrollConnection,
                                isShowingLyricsDialog = isShowingLyricsDialog,
                                onShowLyricsDialog = { isShowingLyricsDialog = true },
                                onEnterPip = { pipHandler.enterPictureInPictureMode() },
                                modifier = Modifier.fillMaxSize()
                            )
                        }

                        if (isShowingLyrics || lyricsAlpha > 0f) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .graphicsLayer { alpha = lyricsAlpha }
                            ) {
                                lyricsContent(Modifier.fillMaxSize().padding(horizontal = 16.dp))
                            }
                        }
                    }

                    AnimatedVisibility(
                        visible = !isShowingLyrics || !isLyricsFullscreen || isExpressive,
                        enter = expandVertically(animationSpec = tween(durationMillis = 350, easing = FastOutSlowInEasing)) +
                                fadeIn(animationSpec = tween(durationMillis = 350, easing = FastOutSlowInEasing)),
                        exit = shrinkVertically(animationSpec = tween(durationMillis = 300, easing = FastOutSlowInEasing)) +
                               fadeOut(animationSpec = tween(durationMillis = 300, easing = FastOutSlowInEasing))
                    ) {
                        controlsContent(
                            Modifier
                                .padding(vertical = 8.dp)
                                .fillMaxWidth()
                                .height(animatedControlsHeight)
                        )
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

        }

            if (coverFlies) {
                // Closing the player: the flying cover is drawn here, outside the clipped player window and
                // above every control, so it travels straight across the screen to the miniplayer.
                val overlayContext = androidx.compose.ui.platform.LocalContext.current
                val overlaySizePx = (Dimensions.thumbnails.player.song - 64.dp).px
                val overlayArtwork = metadata?.artworkUri
                val overlayRequest = remember(overlayArtwork, overlaySizePx) {
                    coil3.request.ImageRequest.Builder(overlayContext)
                        .data(overlayArtwork?.thumbnail(overlaySizePx))
                        .size(overlaySizePx)
                        .build()
                }
                androidx.compose.runtime.DisposableEffect(hero) {
                    hero.overlayActive = true
                    onDispose { hero.overlayActive = false }
                }
                Box(
                    modifier = Modifier
                        .layout { measurable, _ ->
                            val bounds = hero.coverBounds()
                            val w = bounds?.width?.roundToInt() ?: 0
                            val h = bounds?.height?.roundToInt() ?: 0
                            val placeable = measurable.measure(androidx.compose.ui.unit.Constraints.fixed(w, h))
                            layout(w, h) {
                                placeable.place(
                                    bounds?.left?.roundToInt() ?: 0,
                                    bounds?.top?.roundToInt() ?: 0
                                )
                            }
                        }
                        .graphicsLayer {
                            hero.applyOverlayLayer(
                                scope = this,
                                lyricsProgress = lyricsProgress.value,
                                canvasProgress = canvasProgress.value,
                                coverRadius = heroCoverRadius,
                                headerRadius = heroHeaderRadius
                            )
                        }
                ) {
                    AsyncImage(
                        model = overlayRequest,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                // Same shrunk-on-pause size the real cover has, easing back to full as
                                // the cover leaves, so it never pops bigger when the drag begins.
                                val s = 1f + (staticCoverScale - 1f) * (1f - hero.miniProgress()).coerceIn(0f, 1f)
                                scaleX = s
                                scaleY = s
                            }
                            .clip(RoundedCornerShape(thumbnailCornerSize))
                    )
                }
            }

        if (audioDialogOpen) SliderDialog(
            onDismiss = { audioDialogOpen = false },
            title = stringResource(R.string.playback_settings)
        ) {
            SliderDialogBody(
                provideState = { remember(speed) { mutableFloatStateOf(speed) } },
                onSlideComplete = { speed = it },
                min = 0f,
                max = 2f,
                toDisplay = {
                    if (it <= 0.01f) stringResource(R.string.minimum_speed_value)
                    else stringResource(R.string.format_multiplier, "%.2f".format(it))
                },
                steps = 39,
                label = stringResource(R.string.playback_speed)
            )
            SliderDialogBody(
                provideState = { remember(pitch) { mutableFloatStateOf(pitch) } },
                onSlideComplete = { pitch = it },
                min = 0f,
                max = 2f,
                toDisplay = {
                    if (it <= 0.01f) stringResource(R.string.minimum_speed_value)
                    else stringResource(R.string.format_multiplier, "%.2f".format(it))
                },
                steps = 39,
                label = stringResource(R.string.playback_pitch)
            )
            Box(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                SecondaryTextButton(
                    text = stringResource(R.string.reset),
                    onClick = {
                        speed = 1f
                        pitch = 1f
                    }
                )
            }
        }

        if (loopDialogOpen) {
            val activeBinder = binder
            val activeItem = mediaItem
            val songDurationMs = duration.takeIf { it > 1_000L } ?: 180_000L
            val existing = activeBinder?.favouritePartLoop?.takeIf {
                it.enabled && it.mediaId == activeItem?.mediaId
            }
            var startMs by remember(activeItem?.mediaId, existing) {
                mutableStateOf(existing?.startMs?.coerceIn(0L, songDurationMs - 1_000L) ?: 0L)
            }
            var endMs by remember(activeItem?.mediaId, existing) {
                mutableStateOf(existing?.endMs?.coerceIn(startMs + 1_000L, songDurationMs) ?: songDurationMs)
            }
            var loopCrossfade by remember(activeItem?.mediaId, existing) {
                mutableStateOf(existing?.crossfadeEnabled ?: true)
            }
            var loopCrossfadeSec by remember(activeItem?.mediaId, existing) {
                mutableFloatStateOf(existing?.crossfadeDurationSec ?: 2f)
            }
            var previewTimeMs by remember(activeItem?.mediaId) {
                mutableStateOf(existing?.startMs ?: position.coerceIn(0L, songDurationMs))
            }
            var previewLabel by remember(activeItem?.mediaId) {
                mutableStateOf(if (existing != null) "Start" else "Current")
            }
            var isPreviewPlaying by remember { mutableStateOf(false) }

            val lyricsEntity by produceState<app.vitune.android.models.Lyrics?>(
                initialValue = null,
                activeItem?.mediaId
            ) {
                val id = activeItem?.mediaId ?: return@produceState
                withContext(Dispatchers.IO) {
                    Database.lyrics(id).distinctUntilChanged().collect { value = it }
                }
            }

            val parsedLyrics by produceState<List<app.vitune.android.lyrics.LyricsEntry>>(
                initialValue = emptyList(),
                lyricsEntity?.synced,
                PlayerPreferences.lyricsPlayerLineRomanized
            ) {
                val synced = lyricsEntity?.synced?.takeIf { it.isNotBlank() } ?: run {
                    value = emptyList()
                    return@produceState
                }
                value = withContext(Dispatchers.Default) {
                    val raw = runCatching {
                        app.vitune.android.lyrics.LyricsUtils.parseLyrics(synced)
                    }.getOrDefault(emptyList())
                    raw.filter { !it.isBackground }.sortedBy { it.time }
                }
            }

            LaunchedEffect(isPreviewPlaying, position) {
                if (isPreviewPlaying) {
                    previewTimeMs = position.coerceIn(0L, songDurationMs)
                    previewLabel = "Previewing"
                }
            }

            fun formatMs(ms: Long): String {
                val totalSec = (ms / 1_000L).coerceAtLeast(0L)
                return "%d:%02d".format(totalSec / 60L, totalSec % 60L)
            }

            val accentContrast = if (colorPalette.accent.luminance() > 0.45f) Color(0xFF111116) else Color.White

            app.vitune.android.ui.components.themed.DefaultDialog(onDismiss = { loopDialogOpen = false }) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    // Header + selected range pill
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        androidx.compose.material3.Text(
                            text = "Loop favourite part",
                            style = typography.m,
                            fontWeight = FontWeight.SemiBold,
                            color = colorPalette.text
                        )
                        androidx.compose.material3.Surface(
                            shape = CircleShape,
                            color = colorPalette.background2
                        ) {
                            androidx.compose.material3.Text(
                                text = "${formatMs(startMs)} – ${formatMs(endMs)}",
                                style = typography.xs,
                                fontWeight = FontWeight.SemiBold,
                                color = colorPalette.text,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                            )
                        }
                    }

                    // Active-line lyrics preview card (no blur)
                    androidx.compose.material3.Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = colorPalette.background2.copy(alpha = 0.72f),
                        tonalElevation = 2.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)
                        ) {
                            androidx.compose.material3.Text(
                                text = "$previewLabel · ${formatMs(previewTimeMs)}",
                                style = typography.xxs,
                                fontWeight = FontWeight.SemiBold,
                                color = colorPalette.accent
                            )

                            val adjustedTimeMs = (previewTimeMs - (lyricsEntity?.startTime ?: 0L)).coerceAtLeast(0L)
                            val activeIdx = parsedLyrics.indexOfLast { it.time <= adjustedTimeMs }
                            val activeEntry = parsedLyrics.getOrNull(activeIdx)
                            val nextEntry = parsedLyrics.getOrNull(activeIdx + 1)

                            if (activeEntry == null) {
                                androidx.compose.material3.Text(
                                    text = if (parsedLyrics.isEmpty()) "No synced lyrics available" else "♪",
                                    style = typography.s,
                                    color = colorPalette.textSecondary
                                )
                            } else {
                                val words = activeEntry.words
                                if (!words.isNullOrEmpty()) {
                                    val annotated = androidx.compose.ui.text.buildAnnotatedString {
                                        words.forEach { w ->
                                            val wStartMs = (w.startTime * 1000.0).toLong()
                                            val sung = adjustedTimeMs >= wStartMs
                                            pushStyle(
                                                androidx.compose.ui.text.SpanStyle(
                                                    color = if (sung) colorPalette.text else colorPalette.textSecondary.copy(alpha = 0.45f),
                                                    fontWeight = if (sung) FontWeight.Bold else FontWeight.Medium
                                                )
                                            )
                                            append(w.text)
                                            if (w.hasTrailingSpace) append(" ")
                                            pop()
                                        }
                                    }
                                    androidx.compose.material3.Text(
                                        text = annotated,
                                        style = typography.s
                                    )
                                } else {
                                    androidx.compose.material3.Text(
                                        text = activeEntry.text,
                                        style = typography.s,
                                        fontWeight = FontWeight.SemiBold,
                                        color = colorPalette.text
                                    )
                                }
                                if (nextEntry != null && nextEntry.text.isNotBlank()) {
                                    androidx.compose.material3.Text(
                                        text = nextEntry.text,
                                        style = typography.xs,
                                        color = colorPalette.textSecondary.copy(alpha = 0.45f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }

                    // RangeSlider + Set Start / End pills
                    androidx.compose.material3.RangeSlider(
                        value = startMs.toFloat()..endMs.toFloat(),
                        onValueChange = { range ->
                            val newStart = range.start.toLong().coerceIn(0L, songDurationMs - 1_000L)
                            val newEnd = range.endInclusive.toLong().coerceIn(newStart + 1_000L, songDurationMs)
                            isPreviewPlaying = false
                            if (kotlin.math.abs(newStart - startMs) >= kotlin.math.abs(newEnd - endMs)) {
                                previewTimeMs = newStart
                                previewLabel = "Start"
                            } else {
                                previewTimeMs = newEnd
                                previewLabel = "End"
                            }
                            startMs = newStart
                            endMs = newEnd
                        },
                        valueRange = 0f..songDurationMs.toFloat(),
                        colors = androidx.compose.material3.SliderDefaults.colors(
                            thumbColor = colorPalette.accent,
                            activeTrackColor = colorPalette.accent,
                            inactiveTrackColor = colorPalette.background2
                        )
                    )

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        androidx.compose.material3.FilledTonalButton(
                            onClick = {
                                val now = (activeBinder?.player?.currentPosition ?: 0L)
                                    .coerceIn(0L, endMs - 1_000L)
                                startMs = now
                                previewTimeMs = now
                                previewLabel = "Start"
                                isPreviewPlaying = false
                            },
                            shape = CircleShape,
                            colors = androidx.compose.material3.ButtonDefaults.filledTonalButtonColors(
                                containerColor = colorPalette.background2,
                                contentColor = colorPalette.text
                            ),
                            modifier = Modifier.weight(1f)
                        ) {
                            androidx.compose.material3.Text(
                                text = "Set Start",
                                style = typography.xs,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        androidx.compose.material3.FilledTonalButton(
                            onClick = {
                                val now = (activeBinder?.player?.currentPosition ?: songDurationMs)
                                    .coerceIn(startMs + 1_000L, songDurationMs)
                                endMs = now
                                previewTimeMs = now
                                previewLabel = "End"
                                isPreviewPlaying = false
                            },
                            shape = CircleShape,
                            colors = androidx.compose.material3.ButtonDefaults.filledTonalButtonColors(
                                containerColor = colorPalette.background2,
                                contentColor = colorPalette.text
                            ),
                            modifier = Modifier.weight(1f)
                        ) {
                            androidx.compose.material3.Text(
                                text = "Set End",
                                style = typography.xs,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }

                    // Crossfade card
                    androidx.compose.material3.Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = colorPalette.background2.copy(alpha = 0.55f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { loopCrossfade = !loopCrossfade }
                            ) {
                                androidx.compose.material3.Text(
                                    text = "Crossfade end to start",
                                    style = typography.s,
                                    fontWeight = FontWeight.Medium,
                                    color = colorPalette.text
                                )
                                app.vitune.android.ui.components.themed.Switch(isChecked = loopCrossfade)
                            }

                            if (loopCrossfade) {
                                androidx.compose.material3.Text(
                                    text = "Crossfade duration: ${"%.1f".format(loopCrossfadeSec)}s",
                                    style = typography.xs,
                                    color = colorPalette.textSecondary
                                )
                                app.vitune.android.ui.components.themed.Slider(
                                    state = loopCrossfadeSec,
                                    setState = { loopCrossfadeSec = it },
                                    onSlideComplete = {},
                                    range = 0.5f..10f,
                                    steps = 18,
                                    showTicks = false
                                )
                            }
                        }
                    }

                    // Preview Play + Clear + Done
                    Row(
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        androidx.compose.material3.FilledTonalButton(
                            onClick = {
                                activeBinder?.setFavouritePartLoop(
                                    startMs = startMs,
                                    endMs = endMs,
                                    crossfadeEnabled = loopCrossfade,
                                    crossfadeDurationSec = loopCrossfadeSec,
                                    enabled = true
                                )
                                val leadMs = (if (loopCrossfade) (loopCrossfadeSec * 1_000f).toLong() else 0L) + 1_500L
                                val seekTarget = (endMs - leadMs).coerceAtLeast(startMs)
                                activeBinder?.player?.seekTo(seekTarget)
                                activeBinder?.player?.play()
                                isPreviewPlaying = true
                            },
                            shape = CircleShape,
                            colors = androidx.compose.material3.ButtonDefaults.filledTonalButtonColors(
                                containerColor = colorPalette.background2,
                                contentColor = colorPalette.text
                            )
                        ) {
                            Image(
                                painter = painterResource(getAppIcon(R.drawable.play)),
                                contentDescription = null,
                                colorFilter = ColorFilter.tint(colorPalette.text),
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            androidx.compose.material3.Text(
                                text = "Preview",
                                style = typography.xs,
                                fontWeight = FontWeight.SemiBold
                            )
                        }

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (existing != null || isPreviewPlaying) {
                                androidx.compose.material3.OutlinedButton(
                                    onClick = {
                                        activeBinder?.clearFavouritePartLoop()
                                        loopDialogOpen = false
                                    },
                                    shape = CircleShape,
                                    border = androidx.compose.foundation.BorderStroke(1.dp, colorPalette.textDisabled),
                                    colors = androidx.compose.material3.ButtonDefaults.outlinedButtonColors(
                                        contentColor = colorPalette.text
                                    )
                                ) {
                                    androidx.compose.material3.Text(
                                        text = "Clear",
                                        style = typography.xs,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                            androidx.compose.material3.Button(
                                onClick = {
                                    activeBinder?.setFavouritePartLoop(
                                        startMs = startMs,
                                        endMs = endMs,
                                        crossfadeEnabled = loopCrossfade,
                                        crossfadeDurationSec = loopCrossfadeSec,
                                        enabled = true
                                    )
                                    val cur = activeBinder?.player?.currentPosition ?: 0L
                                    if (cur !in startMs..endMs) {
                                        activeBinder?.player?.seekTo(startMs)
                                    }
                                    loopDialogOpen = false
                                },
                                shape = CircleShape,
                                colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                                    containerColor = colorPalette.accent,
                                    contentColor = accentContrast
                                )
                            ) {
                                androidx.compose.material3.Text(
                                    text = "Done",
                                    style = typography.xs,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }
            }
        }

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

            if (!playerBottomSheetState.collapsed) {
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
                modifier = queueModifier.zIndex(10f)
            ) {
                val isBleedBarTranslucent = usesTranslucentUi || activeLyricsShowing
                val barBaseColor = lerpColor(colorPalette.text, Color.White, whiteControlsProgress)
                val barIdleContainerColor = lerpColor(colorPalette.background2, Color.White.copy(alpha = 0.20f), whiteControlsProgress)

                // Build a custom collapsed bar row from the user's configured action list
                val customActionsContent: @Composable RowScope.() -> Unit = {
                    renderBottomActions(barBaseColor, barIdleContainerColor, false) {}
                }

                Queue(
                    layoutState = playerBottomSheetState,
                    binder = binder,
                    beforeContent = {},
                    afterContent = {},
                    customActionsContent = customActionsContent,
                    isTranslucentBar = isBleedBarTranslucent,
                    collapsedBlurRadius = {
                        if (revealBlurLive && playerBottomSheetState.collapsed) {
                            val raw = (1f - layoutState.progress).coerceIn(0f, 1f)
                            val amount = raw * raw * (3f - 2f * raw)
                            PlayerPreferences.miniPlayerRevealBlurRadius * 0.9f * amount
                        } else {
                            0f
                        }
                    },
                    shape = if (isTelevision) RoundedCornerShape(0.dp) else effectivePlayerShape,
                    windowInsets = if (isLandscape) windowInsets.only(WindowInsetsSides.Top + WindowInsetsSides.Bottom) else windowInsets
                )
            }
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
    onShowNormalizationDialog: (() -> Unit)? = null,
    onShowLoopDialog: (() -> Unit)? = null
) {
    val launchEqualizer by rememberEqualizerLauncher(audioSessionId = { binder.player.audioSessionId })

    BaseMediaItemMenu(
        mediaItem = mediaItem,
        onStartRadio = {
            binder.stopRadio()
            binder.player.seamlessPlay(mediaItem)
            binder.setupRadio(NavigationEndpoint.Endpoint.Watch(videoId = mediaItem.mediaId))
        },
        onGoToEqualizer = launchEqualizer,
        onShowSleepTimer = {},
        onDismiss = onDismiss,
        onShowSpeedDialog = onShowSpeedDialog,
        onShowNormalizationDialog = onShowNormalizationDialog,
        onShowLoopDialog = onShowLoopDialog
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
    onOverlayTap: (() -> Unit)? = null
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
            .onSwipe(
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
            .pointerInput(isShowingLyrics, isShowingStatsForNerds, onOverlayTap) {
                if (!isShowingLyrics || onOverlayTap != null) {
                    detectTapGestures(
                        onTap = { onOverlayTap?.invoke() ?: onShowLyrics(true) },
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
                    else when (error?.cause?.cause) {
                        is UnresolvedAddressException, is UnknownHostException ->
                            stringResource(R.string.error_network)

                        is PlayableFormatNotFoundException -> stringResource(R.string.error_unplayable)

                        is UnplayableException -> stringResource(R.string.error_source_deleted)

                        is LoginRequiredException, is RestrictedVideoException ->
                            stringResource(R.string.error_server_restrictions)

                        is VideoIdMismatchException -> stringResource(R.string.error_id_mismatch)

                        else -> stringResource(R.string.error_unknown_playback)
                    }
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

/** Concentric floating miniplayer corner radius (outer screen radius minus margin) unless manually customized. */
@Composable
internal fun rememberFloatingPlayerCornerRadius(): Dp {
    if (!PlayerPreferences.floatingMiniPlayer) return 0.dp
    if (PlayerPreferences.miniPlayerCornerRadiusCustomized) {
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

/**
 * Clip window for the expanded player while it morphs from / to the floating bar. At progress 0 it
 * is exactly the bar (inset from the sides, lifted off the bottom, fully rounded); at 1 it is the
 * whole sheet with the usual rounded top.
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
