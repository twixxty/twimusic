package app.vitune.android

import android.app.Application
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.IBinder
import android.os.StrictMode
import android.os.StrictMode.VmPolicy
import android.provider.MediaStore
import android.util.Log
import app.vitune.android.utils.tapHaptics
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.add
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.material3.LocalRippleConfiguration
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.focus.focusRequester
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.vitune.core.ui.LocalIsTelevision
import app.vitune.core.ui.LocalTvMiniPlayerFocusRequester
import app.vitune.core.ui.isTelevisionDevice
import androidx.core.net.toUri
import androidx.core.view.WindowCompat
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModel
import androidx.lifecycle.lifecycleScope
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.work.Configuration
import androidx.work.WorkManager
import app.vitune.android.preferences.AppearancePreferences
import app.vitune.android.preferences.DataPreferences
import app.vitune.android.service.PlayerService
import app.vitune.android.service.ServiceNotifications
import app.vitune.android.service.downloadState
import app.vitune.android.ui.components.BottomSheetMenu
import app.vitune.android.ui.components.rememberBottomSheetState
import android.widget.Toast
import app.vitune.android.service.toTrackInfo
import app.vitune.android.ui.components.themed.ConfirmationDialog
import app.vitune.android.ui.components.themed.LinearProgressIndicator
import app.vitune.android.ui.components.themed.UpdateDialog
import app.vitune.android.utils.AppUpdater
import app.vitune.providers.github.models.Release
import app.vitune.android.ui.screens.albumRoute
import app.vitune.android.ui.screens.artistRoute
import app.vitune.android.ui.screens.home.HomeScreen
import app.vitune.android.ui.screens.player.Player
import app.vitune.android.ui.screens.player.rememberFloatingPlayerMargin
import app.vitune.android.ui.screens.player.MiniPlayerLyricsState
import app.vitune.android.ui.screens.player.PlayerLyricsLine
import app.vitune.android.ui.screens.player.Thumbnail
import app.vitune.android.ui.screens.playlistRoute
import app.vitune.android.ui.screens.searchResultRoute
import app.vitune.android.ui.screens.settingsRoute
import app.vitune.android.ui.screens.settings.DiscordLoginFlow
import app.vitune.android.utils.DisposableListener
import app.vitune.android.utils.KeyedCrossfade
import app.vitune.android.utils.LocalMonetCompat
import app.vitune.android.utils.asMediaItem
import app.vitune.android.utils.collectProvidedBitmapAsState
import app.vitune.android.utils.forcePlay
import app.vitune.android.utils.playOrSuggest
import app.vitune.android.utils.intent
import app.vitune.android.utils.invokeOnReady
import app.vitune.android.utils.isInPip
import app.vitune.android.utils.maybeEnterPip
import app.vitune.android.utils.maybeExitPip
import app.vitune.android.utils.setDefaultPalette
import app.vitune.android.utils.shouldBePlaying
import app.vitune.android.utils.toast
import app.vitune.compose.persist.LocalPersistMap
import app.vitune.compose.persist.PersistMap
import app.vitune.compose.preferences.PreferencesHolder
import app.vitune.core.ui.Darkness
import app.vitune.core.ui.Dimensions
import app.vitune.core.ui.LocalAppearance
import app.vitune.core.ui.SystemBarAppearance
import app.vitune.core.ui.amoled
import app.vitune.core.ui.appearance
import app.vitune.core.ui.rippleConfiguration
import app.vitune.core.ui.shimmerTheme
import app.vitune.core.ui.utils.activityIntentBundle
import app.vitune.core.ui.utils.isAtLeastAndroid12
import app.vitune.core.ui.utils.isAtLeastAndroid17
import app.vitune.core.ui.utils.songBundle
import app.vitune.providers.innertube.Innertube
import app.vitune.providers.innertube.models.bodies.BrowseBody
import app.vitune.providers.innertube.requests.playlistPage
import app.vitune.providers.innertube.requests.song
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.bitmapFactoryExifOrientationStrategy
import coil3.decode.ExifOrientationStrategy
import coil3.disk.DiskCache
import coil3.disk.directory
import coil3.memory.MemoryCache
import coil3.request.crossfade
import coil3.util.DebugLogger
import app.vitune.android.utils.innertube.InnerTubeXPlayer
import app.vitune.android.preferences.AccountPreferences
import app.vitune.android.utils.YouTubeSync
import com.metrolist.innertube.YouTube
import com.kieronquinn.monetcompat.core.MonetActivityAccessException
import com.kieronquinn.monetcompat.core.MonetCompat
import com.kieronquinn.monetcompat.interfaces.MonetColorsChangedListener
import com.valentinilk.shimmer.LocalShimmerTheme
import dev.kdrag0n.monet.theme.ColorScheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import timber.log.Timber
import java.io.File

private const val TAG = "MainActivity"
private val coroutineScope = CoroutineScope(Dispatchers.IO)

// Viewmodel in order to avoid recreating the entire Player state (WORKAROUND)
class MainViewModel : ViewModel() {
    var binder: PlayerService.Binder? by mutableStateOf(null)
    var startupUpdateRelease: Release? by mutableStateOf(null)
    var hasCheckedForUpdates: Boolean = false

    suspend fun awaitBinder(): PlayerService.Binder =
        binder ?: snapshotFlow { binder }.filterNotNull().first()
}

class MainActivity : ComponentActivity(), MonetColorsChangedListener {
    override fun dispatchKeyEvent(event: android.view.KeyEvent): Boolean =
        if (app.vitune.core.ui.TvKeyGuard.consume(event)) true else super.dispatchKeyEvent(event)

    private val vm: MainViewModel by viewModels()

    private val serviceConnection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
            if (service is PlayerService.Binder) {
                vm.binder = service
                service.listenTogether.ensureConnected()
            }
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            vm.binder = null
            // Try to rebind, otherwise fail
            unbindService(this)
            bindService(intent<PlayerService>(), this, BIND_AUTO_CREATE)
        }
    }

    private var _monet: MonetCompat? by mutableStateOf(null)
    val monet get() = _monet ?: throw MonetActivityAccessException()

    override fun onStart() {
        super.onStart()
        vm.binder?.listenTogether?.ensureConnected()
        bindService(intent<PlayerService>(), serviceConnection, BIND_AUTO_CREATE)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Ensure MainActivity stays enabled and the selected launcher alias is active only when
        // the chosen icon or app version changed (avoids PackageManager IPC on every cold start).
        val targetAppLogo = AppearancePreferences.appLogo
        if (
            AppearancePreferences.lastSyncedAppLogo != targetAppLogo.name ||
            AppearancePreferences.lastSyncedAppVersion != BuildConfig.VERSION_CODE
        ) {
            val appCtx = applicationContext
            coroutineScope.launch {
                runCatching {
                    app.vitune.android.ui.screens.settings.updateAppIcon(appCtx, targetAppLogo)
                }
            }
        }

        if (BuildConfig.DEBUG) {
            app.vitune.android.utils.LagDiagnostics.attachWindow(window)
        }

        WindowCompat.setDecorFitsSystemWindows(window, false)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            window.decorView.isForceDarkAllowed = false
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            window.attributes = window.attributes.apply {
                layoutInDisplayCutoutMode = android.view.WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            }
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            window.attributes = window.attributes.apply {
                layoutInDisplayCutoutMode = android.view.WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }

        MonetCompat.setup(this)
        _monet = MonetCompat.getInstance()
        monet.setDefaultPalette()
        monet.addMonetColorsChangedListener(
            listener = this,
            notifySelf = false
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            setContent()
        } else {
            monet.updateMonetColors()
            monet.invokeOnReady {
                setContent()
            }
        }

        intent?.let { handleIntent(it) }
        addOnNewIntentListener(::handleIntent)
    }

    @Composable
    fun AppWrapper(
        modifier: Modifier = Modifier,
        content: @Composable BoxWithConstraintsScope.() -> Unit
    ) = with(AppearancePreferences) {
        val binder = vm.binder
        var hasActiveMedia by remember(binder) {
            mutableStateOf(binder?.player?.currentMediaItem != null)
        }
        DisposableEffect(binder?.player) {
            val player = binder?.player
            hasActiveMedia = player?.currentMediaItem != null
            if (player == null) return@DisposableEffect onDispose {}
            val listener = object : Player.Listener {
                override fun onMediaItemTransition(
                    mediaItem: androidx.media3.common.MediaItem?,
                    reason: Int
                ) {
                    hasActiveMedia = mediaItem != null
                }

                override fun onTimelineChanged(timeline: androidx.media3.common.Timeline, reason: Int) {
                    hasActiveMedia = player.currentMediaItem != null
                }
            }
            player.addListener(listener)
            onDispose { player.removeListener(listener) }
        }
        val sampleBitmap = binder.collectProvidedBitmapAsState()
        val isExpressiveMode = themeMode == AppearancePreferences.ThemeMode.Material3Expressive
        val effectiveColorSource = if (isExpressiveMode && !expressiveColorPalette && colorSource == app.vitune.core.ui.ColorSource.MaterialYou) {
            app.vitune.core.ui.ColorSource.Default
        } else {
            colorSource
        }
        val currentConfig = LocalConfiguration.current
        val isSystemMonochrome = remember(currentConfig) {
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
                runCatching {
                    val overlayJson = android.provider.Settings.Secure.getString(
                        contentResolver,
                        "theme_customization_overlay_packages"
                    ).orEmpty()
                    // Apps like ColorBlendr don't always flag the overlay as monochromatic, so also
                    // look at the actual accent tones: all of them (nearly) grey means monochrome.
                    val tonesAreGrey = listOf(
                        android.R.color.system_accent1_200,
                        android.R.color.system_accent1_400,
                        android.R.color.system_accent1_600,
                        android.R.color.system_accent1_800
                    ).all { id ->
                        val c = getColor(id)
                        val r = android.graphics.Color.red(c)
                        val g = android.graphics.Color.green(c)
                        val b = android.graphics.Color.blue(c)
                        (maxOf(r, g, b) - minOf(r, g, b)) / 255f < 0.06f
                    }
                    overlayJson.contains("MONOCHROMATIC", ignoreCase = true) || tonesAreGrey
                }.getOrDefault(false)
            } else {
                false
            }
        }
        val resolvedMaterialAccent = remember(currentConfig, colorSource, colorMode, darkness) {
            val chosen = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
                getColor(android.R.color.system_accent1_500)
            } else {
                monet.getAccentColor(this@MainActivity)
            }
            Color(chosen)
        }
        val effectiveSampleBitmap = if (hasActiveMedia) sampleBitmap else null
        val usesMaterialYou = effectiveColorSource == app.vitune.core.ui.ColorSource.MaterialYou ||
            (effectiveColorSource == app.vitune.core.ui.ColorSource.Dynamic && effectiveSampleBitmap == null)
        val isDarkTheme = colorMode == app.vitune.core.ui.ColorMode.Dark ||
            (colorMode == app.vitune.core.ui.ColorMode.System && androidx.compose.foundation.isSystemInDarkTheme())
        val systemMaterialYouPalette = remember(currentConfig, isDarkTheme, darkness) {
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
                val scheme = if (isDarkTheme) {
                    androidx.compose.material3.dynamicDarkColorScheme(this@MainActivity)
                } else {
                    androidx.compose.material3.dynamicLightColorScheme(this@MainActivity)
                }
                val pureBlack = isDarkTheme && darkness != app.vitune.core.ui.Darkness.Normal
                app.vitune.core.ui.ColorPalette(
                    background0 = if (pureBlack) Color.Black else scheme.background,
                    background1 = if (pureBlack) Color.Black else scheme.surfaceContainer,
                    background2 = if (pureBlack) Color.Black else scheme.surfaceContainerHigh,
                    text = scheme.onSurface,
                    textSecondary = scheme.onSurfaceVariant,
                    textDisabled = scheme.outline,
                    accent = scheme.primary,
                    onAccent = scheme.onPrimary,
                    isDefault = false,
                    isDark = isDarkTheme
                )
            } else {
                null
            }
        }
        val appearance = appearance(
            source = effectiveColorSource,
            mode = colorMode,
            darkness = darkness,
            fontFamily = fontFamily,
            materialAccentColor = resolvedMaterialAccent,
            sampleBitmap = effectiveSampleBitmap,
            applyFontPadding = applyFontPadding,
            thumbnailRoundness = thumbnailRoundness.dp,
            monochrome = (usesMaterialYou && isSystemMonochrome) ||
                (
                    app.vitune.android.preferences.DataPreferences.incognitoMode &&
                        app.vitune.android.preferences.DataPreferences.incognitoMonochromePalette &&
                        !app.vitune.android.preferences.DataPreferences.incognitoAutoActivated &&
                        !hasActiveMedia
                    ),
            colorStyle = AppearancePreferences.materialYouColorStyle,
            materialYouPalette = systemMaterialYouPalette
        )

        SystemBarAppearance(palette = appearance.colorPalette)

        BoxWithConstraints(
            modifier = Modifier.background(appearance.colorPalette.background0) then modifier.fillMaxSize()
        ) {
            val tvConfiguration = LocalConfiguration.current
            val isTelevision = remember(this@MainActivity, tvConfiguration.uiMode) {
                isTelevisionDevice()
            }
            val tvMiniPlayerFocusRequester = remember { FocusRequester() }

            CompositionLocalProvider(
                LocalAppearance provides appearance,
                LocalPlayerServiceBinder provides vm.binder,
                LocalCredentialManager provides Dependencies.credentialManager,
                LocalIndication provides ripple(),
                LocalRippleConfiguration provides rippleConfiguration(appearance = appearance),
                LocalShimmerTheme provides shimmerTheme(),
                LocalLayoutDirection provides LayoutDirection.Ltr,
                LocalPersistMap provides Dependencies.application.persistMap,
                LocalMonetCompat provides monet,
                LocalIsTelevision provides isTelevision,
                LocalTvMiniPlayerFocusRequester provides if (isTelevision) tvMiniPlayerFocusRequester else null
            ) {
                app.vitune.android.ui.theme.Material3ExpressiveTheme(
                    appearance = appearance,
                    isExpressive = isExpressiveMode,
                    expressiveNavRail = expressiveNavRail,
                    expressiveColorPalette = expressiveColorPalette,
                    expressiveCardBackgrounds = expressiveCardBackgrounds
                ) {
                    content()
                }
            }
            app.vitune.android.ui.components.GrainOverlay()
        }
    }

    @Suppress("CyclomaticComplexMethod")
    @OptIn(ExperimentalLayoutApi::class)
    fun setContent() = setContent {
        val windowInsets = WindowInsets.systemBars

        AppWrapper(
            modifier = Modifier.tapHaptics()
        ) {
            app.vitune.android.ui.components.themed.LocalOnlySyncDialog()
            androidx.compose.runtime.LaunchedEffect(app.vitune.android.preferences.DataPreferences.incognitoMode) {
                app.vitune.providers.innertube.Innertube.incognito =
                    app.vitune.android.preferences.DataPreferences.incognitoMode
            }
            val isTelevision = LocalIsTelevision.current
            val tvMiniPlayerFocusRequester = LocalTvMiniPlayerFocusRequester.current
            val density = LocalDensity.current
            val bottomDp = with(density) { windowInsets.getBottom(density).toDp() }

            val imeVisible = WindowInsets.isImeVisible
            val imeBottomDp = with(density) { WindowInsets.ime.getBottom(density).toDp() }
            val animatedBottomDp by animateDpAsState(
                targetValue = if (imeVisible) 0.dp else bottomDp,
                label = ""
            )

            // The mini player floats above the bottom edge and grows when it shows a lyric line.
            val miniLyricsExtra by animateDpAsState(
                targetValue = if (MiniPlayerLyricsState.shows) MiniPlayerLyricsState.extraHeight else 0.dp,
                animationSpec = spring(dampingRatio = 0.9f, stiffness = 420f),
                label = "miniLyricsExtra"
            )
            val playerBottomSheetState = rememberBottomSheetState(
                key = vm.binder,
                dismissedBound = 0.dp,
                collapsedBound = if (isTelevision) {
                    2.dp
                } else {
                    Dimensions.items.collapsedPlayerHeight + bottomDp +
                        rememberFloatingPlayerMargin() + miniLyricsExtra
                },
                expandedBound = maxHeight
            )

            val currentMediaItem = vm.binder?.player?.currentMediaItem
            LaunchedEffect(vm.binder, currentMediaItem, playerBottomSheetState.dismissed) {
                if (currentMediaItem != null && playerBottomSheetState.dismissed && !playerBottomSheetState.isExpanding) {
                    playerBottomSheetState.collapseSoft()
                }
            }

            val topMiniPlayerInset = if (isTelevision && !playerBottomSheetState.dismissed && !playerBottomSheetState.expanded) {
                Dimensions.items.tvCollapsedPlayerHeight + 18.dp
            } else 0.dp

            val clampedPlayerInsetBottom by remember(playerBottomSheetState, animatedBottomDp) {
                derivedStateOf {
                    playerBottomSheetState.stableValue.coerceIn(
                        animatedBottomDp..playerBottomSheetState.collapsedBound
                    )
                }
            }
            val playerAwareWindowInsets = remember(
                bottomDp,
                animatedBottomDp,
                clampedPlayerInsetBottom,
                imeVisible,
                imeBottomDp,
                isTelevision,
                topMiniPlayerInset
            ) {
                val bottom = when {
                    imeVisible -> imeBottomDp.coerceAtLeast(
                        if (isTelevision) animatedBottomDp else clampedPlayerInsetBottom
                    )
                    isTelevision -> animatedBottomDp
                    else -> clampedPlayerInsetBottom
                }

                windowInsets
                    .only(WindowInsetsSides.Horizontal + WindowInsetsSides.Top)
                    .add(WindowInsets(top = topMiniPlayerInset, bottom = bottom))
            }

            val pip = isInPip(
                onChange = {
                    if (!it || vm.binder?.player?.shouldBePlaying != true) return@isInPip
                    playerBottomSheetState.expandSoft()
                }
            )

            KeyedCrossfade(state = pip) { currentPip ->
                if (currentPip) Box(modifier = Modifier.fillMaxSize()) {
                    Thumbnail(
                        isShowingLyrics = false,
                        onShowLyrics = { },
                        isShowingStatsForNerds = false,
                        onShowStatsForNerds = { },
                        onOpenDialog = { },
                        likedAt = null,
                        setLikedAt = { },
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.FillBounds,
                        shouldShowSynchronizedLyrics = false,
                        setShouldShowSynchronizedLyrics = { },
                        showLyricsControls = false
                    )
                    currentMediaItem?.mediaId?.let { pipMediaId ->
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .fillMaxWidth()
                                .background(
                                    Brush.verticalGradient(
                                        0f to Color.Transparent,
                                        1f to Color.Black.copy(alpha = 0.72f)
                                    )
                                )
                                .padding(top = 18.dp, bottom = 6.dp)
                        ) {
                            PlayerLyricsLine(
                                mediaId = pipMediaId,
                                enabled = true,
                                ignorePreference = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                } else CompositionLocalProvider(
                    LocalPlayerAwareWindowInsets provides playerAwareWindowInsets
                ) {
                    val isDownloading by downloadState.collectAsState()

                    val homeFocus = remember { androidx.compose.ui.focus.FocusRequester() }
                    val playerFocus = remember { androidx.compose.ui.focus.FocusRequester() }
                    val menuStateForFocus = app.vitune.android.ui.components.LocalMenuState.current
                    androidx.compose.runtime.SideEffect {
                        menuStateForFocus.focusOwners.clear()
                        menuStateForFocus.focusOwners.add(playerFocus)
                        menuStateForFocus.focusOwners.add(homeFocus)
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(
                                WindowInsets
                                    .displayCutout
                                    .only(WindowInsetsSides.Horizontal)
                                    .asPaddingValues()
                            )
                            .focusRequester(homeFocus)
                            .focusGroup()
                    ) {
                        HomeScreen()
                    }

                    val eventBinder = vm.binder
                    LaunchedEffect(eventBinder) {
                        val lt = eventBinder?.listenTogether ?: return@LaunchedEffect
                        lt.events.collect { event ->
                            val message = when (event) {
                                is app.vitune.android.listentogether.ListenTogetherEvent.Notice -> when (event.key) {
                                    app.vitune.android.listentogether.ListenTogetherEvent.Notice.Key.RoomCreated -> R.string.lt_room_created
                                    app.vitune.android.listentogether.ListenTogetherEvent.Notice.Key.JoinedRoom -> R.string.lt_joined_room
                                    app.vitune.android.listentogether.ListenTogetherEvent.Notice.Key.Reconnected -> R.string.lt_reconnected
                                    app.vitune.android.listentogether.ListenTogetherEvent.Notice.Key.BecameHost -> R.string.lt_became_host
                                    app.vitune.android.listentogether.ListenTogetherEvent.Notice.Key.HostChanged -> R.string.lt_host_changed
                                    app.vitune.android.listentogether.ListenTogetherEvent.Notice.Key.SuggestionSubmitted -> R.string.lt_suggestion_submitted
                                    app.vitune.android.listentogether.ListenTogetherEvent.Notice.Key.SuggestionApproved -> R.string.lt_suggestion_approved
                                    app.vitune.android.listentogether.ListenTogetherEvent.Notice.Key.SuggestionRejected -> R.string.lt_suggestion_rejected
                                }
                                is app.vitune.android.listentogether.ListenTogetherEvent.Failure -> when (event.key) {
                                    app.vitune.android.listentogether.ListenTogetherEvent.Failure.Key.ConnectionFailed -> R.string.lt_connection_failed
                                    app.vitune.android.listentogether.ListenTogetherEvent.Failure.Key.JoinRejected -> R.string.lt_join_rejected
                                    app.vitune.android.listentogether.ListenTogetherEvent.Failure.Key.Kicked -> R.string.lt_kicked
                                    app.vitune.android.listentogether.ListenTogetherEvent.Failure.Key.ServerError -> R.string.lt_server_error
                                    app.vitune.android.listentogether.ListenTogetherEvent.Failure.Key.QueueTooLarge -> R.string.lt_queue_too_large
                                    app.vitune.android.listentogether.ListenTogetherEvent.Failure.Key.TrackLoadFailed -> R.string.lt_track_load_failed
                                }
                                is app.vitune.android.listentogether.ListenTogetherEvent.Reconnecting -> null
                                is app.vitune.android.listentogether.ListenTogetherEvent.SuggestionAutoApproved -> R.string.lt_suggestion_approved
                            }
                            if (message != null) {
                                val text = if (
                                    event is app.vitune.android.listentogether.ListenTogetherEvent.Failure &&
                                    !event.reason.isNullOrBlank()
                                ) {
                                    "${getString(message)}: ${event.reason}"
                                } else {
                                    getString(message)
                                }
                                Toast.makeText(this@MainActivity, text, Toast.LENGTH_SHORT).show()
                            }
                        }
                    }

                    val pendingSuggest = vm.binder?.pendingSuggestMediaItem
                    if (pendingSuggest != null) {
                        val trackTitle = pendingSuggest.mediaMetadata.title?.toString() ?: stringResource(R.string.unknown)
                        val trackArtist = pendingSuggest.mediaMetadata.artist?.toString() ?: stringResource(R.string.unknown)
                        ConfirmationDialog(
                            text = stringResource(R.string.lt_suggest_prompt, trackTitle, trackArtist),
                            confirmText = stringResource(R.string.lt_suggest_button),
                            cancelText = stringResource(R.string.cancel),
                            onDismiss = { vm.binder?.pendingSuggestMediaItem = null },
                            onConfirm = {
                                val binder = vm.binder
                                vm.binder?.pendingSuggestMediaItem = null
                                pendingSuggest.toTrackInfo()?.let { track ->
                                    binder?.listenTogether?.suggestTrack(track)
                                }
                            }
                        )
                    }

                    AnimatedVisibility(
                        visible = isDownloading,
                        modifier = Modifier.padding(playerAwareWindowInsets.asPaddingValues())
                    ) {
                        LinearProgressIndicator(
                            modifier = Modifier
                                .fillMaxWidth()
                                .align(Alignment.TopCenter)
                        )
                    }

                    CompositionLocalProvider(
                        LocalAppearance provides LocalAppearance.current.let {
                            if (it.colorPalette.isDark && AppearancePreferences.darkness == Darkness.AMOLED) {
                                it.copy(colorPalette = it.colorPalette.amoled())
                            } else it
                        }
                    ) {
                        Player(
                            layoutState = playerBottomSheetState,
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer {
                                    val follow = (1f - playerBottomSheetState.progress).coerceIn(0f, 1f)
                                    translationX = app.vitune.android.ui.components.themed.DrawerOverlayState.currentTranslationX() * follow
                                    val s = 1f + (app.vitune.android.ui.components.themed.DrawerOverlayState.currentScale() - 1f) * follow
                                    scaleX = s
                                    scaleY = s
                                }
                                .focusRequester(playerFocus)
                                .focusGroup()
                        )
                    }

                    BottomSheetMenu(
                        modifier = Modifier.align(Alignment.BottomCenter)
                    )
                }
            }

            vm.binder?.player.DisposableListener {
                object : Player.Listener {
                    override fun onMediaItemTransition(
                        mediaItem: MediaItem?,
                        reason: Int
                    ) = when {
                        mediaItem == null -> {
                            maybeExitPip()
                            playerBottomSheetState.dismissSoft()
                        }

                        reason == Player.MEDIA_ITEM_TRANSITION_REASON_PLAYLIST_CHANGED &&
                            mediaItem.mediaMetadata.extras?.songBundle?.isFromPersistentQueue != true -> {
                            if (AppearancePreferences.openPlayer) playerBottomSheetState.expandSoft()
                            else if (playerBottomSheetState.dismissed) playerBottomSheetState.collapseSoft()
                            else Unit
                        }

                        playerBottomSheetState.dismissed -> playerBottomSheetState.collapseSoft()

                        else -> Unit
                    }
                }
            }

            LaunchedEffect(Unit) {
                if (!vm.hasCheckedForUpdates) {
                    vm.hasCheckedForUpdates = true
                    if (DataPreferences.checkUpdatesOnStartup) {
                        withContext(Dispatchers.IO) {
                            AppUpdater.getNewerVersion()
                                .onSuccess { release ->
                                    if (release != null) {
                                        withContext(Dispatchers.Main) {
                                            vm.startupUpdateRelease = release
                                        }
                                    }
                                }
                                .onFailure { e ->
                                    Log.d(TAG, "Startup update check failed: ${e.message}")
                                }
                        }
                    }
                }
            }

            vm.startupUpdateRelease?.let { release ->
                UpdateDialog(
                    release = release,
                    onDismiss = { vm.startupUpdateRelease = null }
                )
            }
        }
    }

    @Suppress("CyclomaticComplexMethod")
    private fun handleIntent(intent: Intent) = lifecycleScope.launch(Dispatchers.IO) {
        if (DiscordLoginFlow.handleCallback(intent)) return@launch
        val extras = intent.extras?.activityIntentBundle

        when (intent.action) {
            Intent.ACTION_SEARCH -> {
                val query = extras?.query ?: return@launch
                extras.query = null

                searchResultRoute.ensureGlobal(query)
            }

            Intent.ACTION_APPLICATION_PREFERENCES -> settingsRoute.ensureGlobal()

            Intent.ACTION_VIEW, Intent.ACTION_SEND -> {
                val rawText = intent.data?.toString() ?: extras?.text
                val inviteCode = rawText?.let {
                    app.vitune.android.listentogether.ListenTogetherManager.parseInviteCode(it)
                }
                if (inviteCode != null) {
                    intent.data = null
                    extras?.text = null
                    app.vitune.android.ui.screens.listenTogetherRoute.ensureGlobal(inviteCode)
                    return@launch
                }
                val uri = intent.data
                    ?: runCatching { extras?.text?.toUri() }.getOrNull()
                    ?: return@launch

                intent.data = null
                extras?.text = null

                handleUrl(uri, vm.awaitBinder())
            }

            MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH -> {
                val query = when (extras?.mediaFocus) {
                    null, "vnd.android.cursor.item/*" -> extras?.query ?: extras?.text

                    MediaStore.Audio.Genres.ENTRY_CONTENT_TYPE -> extras.genre

                    MediaStore.Audio.Artists.ENTRY_CONTENT_TYPE -> extras.artist

                    MediaStore.Audio.Albums.ENTRY_CONTENT_TYPE -> extras.album

                    "vnd.android.cursor.item/audio" -> listOfNotNull(
                        extras.album,
                        extras.artist,
                        extras.genre,
                        extras.title
                    ).joinToString(separator = " ")

                    @Suppress("deprecation")
                    MediaStore.Audio.Playlists.ENTRY_CONTENT_TYPE -> extras.playlist

                    else -> null
                }

                if (!query.isNullOrBlank()) vm.awaitBinder().playFromSearch(query)
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        monet.removeMonetColorsChangedListener(this)
        _monet = null

        removeOnNewIntentListener(::handleIntent)
    }

    override fun onStop() {
        unbindService(serviceConnection)
        super.onStop()
    }

    override fun onMonetColorsChanged(
        monet: MonetCompat,
        monetColors: ColorScheme,
        isInitialChange: Boolean
    ) {
        if (!isInitialChange) recreate()
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()

        if (AppearancePreferences.autoPip && vm.binder?.player?.shouldBePlaying == true) maybeEnterPip()
    }
}

@Suppress("CyclomaticComplexMethod")
context(context: Context)
fun handleUrl(
    uri: Uri,
    binder: PlayerService.Binder?
) {
    val inviteCode = app.vitune.android.listentogether.ListenTogetherManager.parseInviteCode(uri.toString())
    if (inviteCode != null) {
        coroutineScope.launch {
            app.vitune.android.ui.screens.listenTogetherRoute.ensureGlobal(inviteCode)
        }
        return
    }
    val path = uri.pathSegments.firstOrNull()
    Log.d(TAG, "Opening url: $uri ($path)")

    coroutineScope.launch {
        when (path) {
            "search" -> uri.getQueryParameter("q")?.let { query ->
                searchResultRoute.ensureGlobal(query)
            }

            "playlist" -> uri.getQueryParameter("list")?.let { playlistId ->
                val browseId = "VL$playlistId"

                if (playlistId.startsWith("OLAK5uy_")) Innertube.playlistPage(
                    body = BrowseBody(browseId = browseId)
                )
                    ?.getOrNull()
                    ?.let { page ->
                        page.songsPage?.items?.firstOrNull()?.album?.endpoint?.browseId
                            ?.let { albumRoute.ensureGlobal(it) }
                    } ?: withContext(Dispatchers.Main) {
                    context.toast(context.getString(R.string.error_url, uri))
                }
                else playlistRoute.ensureGlobal(
                    p0 = browseId,
                    p1 = uri.getQueryParameter("params"),
                    p2 = null,
                    p3 = playlistId.startsWith("RDCLAK5uy_")
                )
            }

            "channel", "c" -> uri.lastPathSegment?.let { channelId ->
                artistRoute.ensureGlobal(channelId)
            }

            else -> when {
                path == "watch" -> uri.getQueryParameter("v")

                uri.host == "youtu.be" -> path

                else -> {
                    withContext(Dispatchers.Main) {
                        context.toast(context.getString(R.string.error_url, uri))
                    }
                    null
                }
            }?.let { videoId ->
                Innertube.song(videoId)?.getOrNull()?.let { song ->
                    withContext(Dispatchers.Main) {
                        binder?.playOrSuggest(song.asMediaItem)
                    }
                }
            }
        }
    }
}

val LocalPlayerServiceBinder = staticCompositionLocalOf<PlayerService.Binder?> { null }
val LocalPlayerAwareWindowInsets =
    compositionLocalOf<WindowInsets> { error("No player insets provided") }
val LocalCredentialManager = staticCompositionLocalOf { Dependencies.credentialManager }

class MainApplication : Application(), SingletonImageLoader.Factory, Configuration.Provider {
    override fun onCreate() {
        val defaultHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            try {
                val sw = java.io.StringWriter()
                throwable.printStackTrace(java.io.PrintWriter(sw))
                val crashText = "CRASH on thread ${thread.name}:\n$sw"
                java.io.File("/storage/emulated/0/Download/twimusic_crash.txt").writeText(crashText)
                java.io.File(filesDir, "twimusic_crash.txt").writeText(crashText)
            } catch (ignored: Throwable) {}
            defaultHandler?.uncaughtException(thread, throwable)
        }

        if (BuildConfig.DEBUG) {
            StrictMode.setVmPolicy(
                VmPolicy.Builder()
                    .let {
                        if (isAtLeastAndroid12) it.detectUnsafeIntentLaunch()
                        else it
                    }
                    .let {
                        if (isAtLeastAndroid17) it.detectImplicitUriPermissionGrant()
                        else it
                    }
                    .penaltyLog()
                    .build()
            )
        }
        if (Timber.treeCount == 0) {
            Timber.plant(
                if (BuildConfig.DEBUG) {
                    Timber.DebugTree()
                } else {
                    object : Timber.Tree() {
                        override fun log(priority: Int, tag: String?, message: String, t: Throwable?) {
                            if (priority >= android.util.Log.WARN) {
                                val body = if (t != null) "$message\n${android.util.Log.getStackTraceString(t)}" else message
                                android.util.Log.println(priority, tag ?: "TwiMusic", body)
                            }
                        }
                    }
                }
            )
        }
        Dependencies.init(this)
        app.vitune.providers.utils.ProviderHttp.useSharedEngine {
            app.vitune.android.utils.SharedHttp.ktorEngine
        }
        InnerTubeXPlayer.initialize(this)

        AccountPreferences.sanitizeStoredCredentials()
        if (AccountPreferences.innerTubeCookie.isNotBlank()) {
            YouTube.cookie = AccountPreferences.innerTubeCookie
            app.vitune.providers.innertube.Innertube.cookie = AccountPreferences.innerTubeCookie
        }
        if (AccountPreferences.visitorData.isNotBlank()) {
            YouTube.visitorData = AccountPreferences.visitorData
            app.vitune.providers.innertube.Innertube.visitorData = AccountPreferences.visitorData
        }
        if (AccountPreferences.dataSyncId.isNotBlank()) {
            YouTube.dataSyncId = AccountPreferences.dataSyncId
            app.vitune.providers.innertube.Innertube.dataSyncId = AccountPreferences.dataSyncId
        }
        YouTube.authUser = AccountPreferences.innerTubeAuthUser
        app.vitune.providers.innertube.Innertube.authUser = AccountPreferences.innerTubeAuthUser
        YouTube.useLoginForBrowse = AccountPreferences.useLoginForBrowse

        MonetCompat.debugLog = BuildConfig.DEBUG
        super.onCreate()

        if (BuildConfig.DEBUG) {
            app.vitune.android.utils.LagDiagnostics.init(this)
        }

        MonetCompat.enablePaletteCompat()
        ServiceNotifications.createAll()

        val appContext = this
        coroutineScope.launch {
            // Cancel legacy background version check worker once (avoids WorkManager/SQLite init on every cold start).
            if (!DataPreferences.legacyVersionCheckCancelled) {
                runCatching {
                    val wm = WorkManager.getInstance(appContext)
                    wm.cancelUniqueWork("version_check_worker")
                    wm.cancelAllWorkByTag("version_check_worker")
                    DataPreferences.legacyVersionCheckCancelled = true
                }
            }

            // Auto-sync library in background when logged in
            if (AccountPreferences.isLoggedIn) {
                YouTubeSync.schedulePeriodicSync(appContext)
                // Fires immediately when online and again whenever the network comes back
                YouTubeSync.registerNetworkCallback(appContext)
            }
        }
    }

    override fun newImageLoader(context: PlatformContext) = ImageLoader.Builder(this)
        .crossfade(true)
        .memoryCache {
            val am = getSystemService(android.app.ActivityManager::class.java)
            val memInfo = android.app.ActivityManager.MemoryInfo()
            am?.getMemoryInfo(memInfo)
            val lowRam = am?.isLowRamDevice == true || (memInfo.totalMem in 1L..3_800_000_000L)
            MemoryCache.Builder()
                .maxSizePercent(context, if (lowRam) 0.12 else 0.20)
                .build()
        }
        .diskCache {
            DiskCache.Builder()
                .directory(context.cacheDir.resolve("coil"))
                .maxSizeBytes(DataPreferences.coilDiskCacheMaxSize.bytes)
                .build()
        }
        .bitmapFactoryExifOrientationStrategy(ExifOrientationStrategy.IGNORE)
        .build()

    val persistMap = PersistMap()

    override val workManagerConfiguration = Configuration.Builder()
        .setMinimumLoggingLevel(if (BuildConfig.DEBUG) Log.DEBUG else Log.INFO)
        .build()
}

object Dependencies {
    lateinit var application: MainApplication
        private set

    val credentialManager by lazy { CredentialManager.create(application) }

    internal fun init(application: MainApplication) {
        this.application = application
    }
}

class AppIconUpdateReceiver : android.content.BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_MY_PACKAGE_REPLACED) {
            runCatching {
                app.vitune.android.ui.screens.settings.updateAppIcon(
                    context,
                    AppearancePreferences.appLogo
                )
            }
        }
    }
}

open class GlobalPreferencesHolder : PreferencesHolder(Dependencies.application, "preferences")
