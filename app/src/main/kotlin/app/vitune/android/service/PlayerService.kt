package app.vitune.android.service

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Color
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.media.MediaDescription
import android.media.MediaMetadata
import android.media.audiofx.BassBoost
import android.media.audiofx.LoudnessEnhancer
import android.media.audiofx.PresetReverb
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.Bundle
import android.os.SystemClock
import android.support.v4.media.session.MediaSessionCompat
import android.text.format.DateUtils
import androidx.annotation.OptIn
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.core.content.ContextCompat.startForegroundService
import androidx.core.content.getSystemService
import androidx.core.net.toUri
import androidx.media3.common.AudioAttributes
import androidx.media3.common.AuxEffectInfo
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.Timeline
import androidx.media3.common.audio.SonicAudioProcessor
import androidx.media3.common.util.UnstableApi
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.HttpDataSource.InvalidResponseCodeException
import androidx.media3.datasource.ResolvingDataSource
import androidx.media3.datasource.cache.Cache
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.NoOpCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.PlayerMessage
import androidx.media3.exoplayer.analytics.AnalyticsListener
import androidx.media3.exoplayer.analytics.PlaybackStats
import androidx.media3.exoplayer.analytics.PlaybackStatsListener
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioOffloadSupportProvider
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink.DefaultAudioProcessorChain
import androidx.media3.exoplayer.audio.SilenceSkippingAudioProcessor
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.upstream.DefaultLoadErrorHandlingPolicy
import androidx.media3.extractor.DefaultExtractorsFactory
import app.vitune.android.Database
import app.vitune.android.Dependencies
import app.vitune.android.MainActivity
import app.vitune.android.R
import app.vitune.android.models.Event
import app.vitune.android.models.Format
import app.vitune.android.models.QueuedMediaItem
import app.vitune.android.models.Song
import app.vitune.android.models.SongWithContentLength
import app.vitune.android.BuildConfig
import app.vitune.android.listentogether.ListenTogetherManager
import app.vitune.android.preferences.AccountPreferences
import app.vitune.android.preferences.AppearancePreferences
import app.vitune.android.preferences.DataPreferences
import app.vitune.android.preferences.PlayerPreferences
import com.metrolist.innertube.YouTube
import kotlinx.coroutines.SupervisorJob
import app.vitune.android.query
import app.vitune.android.transaction
import app.vitune.android.utils.ActionReceiver
import app.vitune.android.utils.ConditionalCacheDataSourceFactory
import app.vitune.android.utils.GlyphInterface
import app.vitune.android.utils.InvincibleService
import app.vitune.android.utils.TimerJob
import app.vitune.android.utils.YouTubeRadio
import app.vitune.android.utils.YouTubeSync
import app.vitune.android.utils.activityPendingIntent
import app.vitune.android.utils.asDataSource
import app.vitune.android.utils.broadcastPendingIntent
import app.vitune.android.utils.defaultDataSource
import app.vitune.android.utils.findCause
import app.vitune.android.utils.findNextMediaItemById
import app.vitune.android.utils.forcePlayFromBeginning
import app.vitune.android.utils.forceSeekToNext
import app.vitune.android.utils.forceSeekToPrevious
import app.vitune.android.utils.get
import app.vitune.android.utils.handleRangeErrors
import app.vitune.android.utils.handleUnknownErrors
import app.vitune.android.utils.intent
import app.vitune.android.utils.mediaItems
import app.vitune.android.utils.progress
import app.vitune.android.utils.readOnlyWhen
import app.vitune.android.utils.retryIf
import app.vitune.android.utils.setPlaybackPitch
import app.vitune.android.utils.shouldBePlaying
import app.vitune.android.utils.thumbnail
import app.vitune.android.utils.timer
import app.vitune.android.utils.toast
import app.vitune.compose.preferences.SharedPreferencesProperty
import app.vitune.core.data.enums.ExoPlayerDiskCacheSize
import app.vitune.core.data.utils.UriCache
import app.vitune.core.ui.utils.EqualizerIntentBundleAccessor
import app.vitune.core.ui.utils.isAtLeastAndroid10
import app.vitune.core.ui.utils.isAtLeastAndroid12
import app.vitune.core.ui.utils.isAtLeastAndroid13
import app.vitune.core.ui.utils.isAtLeastAndroid6
import app.vitune.core.ui.utils.isAtLeastAndroid8
import app.vitune.core.ui.utils.isAtLeastAndroid9
import app.vitune.core.ui.utils.songBundle
import app.vitune.core.ui.utils.streamVolumeFlow
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import app.vitune.android.lyrics.LyricsHelper
import app.vitune.android.preferences.LyricsPreferences
import app.vitune.android.utils.innertube.InnerTubeXPlayer
import timber.log.Timber
import app.vitune.providers.innertube.Innertube
import app.vitune.providers.innertube.models.NavigationEndpoint
import app.vitune.providers.innertube.models.bodies.PlayerBody
import app.vitune.providers.innertube.models.bodies.SearchBody
import app.vitune.providers.innertube.requests.player
import app.vitune.providers.innertube.requests.searchPage
import app.vitune.providers.innertube.utils.from
import app.vitune.providers.sponsorblock.SponsorBlock
import app.vitune.providers.sponsorblock.models.Action
import app.vitune.providers.sponsorblock.models.Category
import app.vitune.providers.sponsorblock.requests.segments
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.cancellable
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.flatMapMerge
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.takeWhile
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.yield
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.roundToInt
import kotlin.time.Duration.Companion.milliseconds
import android.os.Binder as AndroidBinder

const val LOCAL_KEY_PREFIX = "local:"
private const val TAG = "PlayerService"

@get:OptIn(UnstableApi::class)
val DataSpec.isLocal get() = key?.startsWith(LOCAL_KEY_PREFIX) == true

val MediaItem.isLocal get() = mediaId.startsWith(LOCAL_KEY_PREFIX)
val Song.isLocal get() = id.startsWith(LOCAL_KEY_PREFIX)

private const val LIKE_ACTION = "app.vitune.android.LIKE"
private const val LOOP_ACTION = "app.vitune.android.LOOP"

@kotlin.OptIn(ExperimentalCoroutinesApi::class)
@Suppress("LargeClass", "TooManyFunctions") // intended in this class: it is a service
/** How much already-played audio stays buffered so a loop can jump back without reloading. */
private const val LOOP_BACK_BUFFER_MS = 180_000
private const val LOOP_TARGET_BUFFER_BYTES = 24 * 1024 * 1024

@OptIn(UnstableApi::class)
class PlayerService : InvincibleService(), Player.Listener, PlaybackStatsListener.Callback {
    private lateinit var mediaSession: MediaSession
    private lateinit var cache: Cache
    private var activePlayer by mutableStateOf<ExoPlayer?>(null)
    private var player: ExoPlayer
        get() = activePlayer!!
        set(value) {
            activePlayer = value
        }

    private val defaultActions =
        PlaybackState.ACTION_PLAY or
            PlaybackState.ACTION_PAUSE or
            PlaybackState.ACTION_PLAY_PAUSE or
            PlaybackState.ACTION_STOP or
            PlaybackState.ACTION_SKIP_TO_PREVIOUS or
            PlaybackState.ACTION_SKIP_TO_NEXT or
            PlaybackState.ACTION_SKIP_TO_QUEUE_ITEM or
            PlaybackState.ACTION_SEEK_TO or
            PlaybackState.ACTION_REWIND or
            PlaybackState.ACTION_PLAY_FROM_SEARCH

    private val stateBuilder
        get() = PlaybackState.Builder().setActions(
            if (::listenTogetherManager.isInitialized && listenTogetherManager.isGuestPlaybackLocked) {
                0L
            } else {
                defaultActions.let {
                    if (isAtLeastAndroid12) it or PlaybackState.ACTION_SET_PLAYBACK_SPEED else it
                }
            }
        ).addCustomAction(
            PlaybackState.CustomAction.Builder(
                /* action = */
                LIKE_ACTION,
                /* name   = */
                getString(R.string.like),
                /* icon   = */
                app.vitune.android.utils.resolveAppIcon(
                    id = if (isLikedState.value) R.drawable.heart else R.drawable.heart_outline,
                    useMaterial = AppearancePreferences.useMaterialSymbols ||
                        AppearancePreferences.themeMode == AppearancePreferences.ThemeMode.Material3Expressive
                )
            ).build()
        ).addCustomAction(
            PlaybackState.CustomAction.Builder(
                /* action = */
                LOOP_ACTION,
                /* name   = */
                getString(R.string.queue_loop),
                /* icon   = */
                if (PlayerPreferences.trackLoopEnabled) R.drawable.repeat_on else R.drawable.repeat
            ).build()
        )

    private val playbackStateMutex = Mutex()
    private val metadataBuilder = MediaMetadata.Builder()
    private var lastMetadataTitle: String? = null
    private var lastMetadataArtist: String? = null
    private var lastMetadataAlbum: String? = null
    private var lastMetadataDuration: Long = -1L

    private var timerJob: TimerJob? by mutableStateOf(null)
    private var radio: YouTubeRadio? = null
    private var historyReporter: YouTubeHistoryReporter? = null
    private var historyScope: CoroutineScope? = null

    private lateinit var bitmapProvider: BitmapProvider

    private val coroutineScope = CoroutineScope(Dispatchers.IO + Job())
    private val mainScope = CoroutineScope(Dispatchers.Main.immediate + SupervisorJob())
    private lateinit var listenTogetherManager: ListenTogetherManager
    private lateinit var discordPresence: DiscordPresenceController
    private var preferenceUpdaterJob: Job? = null
    private var volumeNormalizationJob: Job? = null
    private var sponsorBlockJob: Job? = null

    private var crossfadePlayer: ExoPlayer? = null
    private var crossfadeMonitorJob: Job? = null
    private var crossfadeJob: Job? = null
    private var preloadedCrossfadeIndex: Int = C.INDEX_UNSET
    private var preloadedCrossfadeMediaId: String? = null
    private var isCrossfading: Boolean = false
    private var isApplyingCrossfadeHandoff: Boolean = false

    private var lyricsPreloadJob: Job? = null
    private var lyricsPreloadMonitorJob: Job? = null
    private var currentSongLyricsJob: Job? = null
    private var lastPreloadedForSongId: String? = null

    override var isInvincibilityEnabled by mutableStateOf(false)

    private var audioManager: AudioManager? = null
    private var audioDeviceCallback: AudioDeviceCallback? = null

    private var loudnessEnhancer: LoudnessEnhancer? = null
    private var bassBoost: BassBoost? = null
    private var reverb: PresetReverb? = null

    private val binder = Binder()

    private var isNotificationStarted = false
    override val notificationId get() = ServiceNotifications.default.notificationId!!
    private val notificationActionReceiver = NotificationActionReceiver()

    private val mediaItemState = MutableStateFlow<MediaItem?>(null)
    private val isLikedState = mediaItemState
        .flatMapMerge { item ->
            item?.mediaId?.let {
                Database
                    .likedAt(it)
                    .distinctUntilChanged()
                    .cancellable()
            } ?: flowOf(null)
        }
        .map { it != null }
        .onEach {
            updateNotification()
        }
        .stateIn(
            scope = coroutineScope,
            started = SharingStarted.Eagerly,
            initialValue = false
        )

    private val glyphInterface by lazy { GlyphInterface(applicationContext) }

    private var poiTimestamp: Long? by mutableStateOf(null)

    /** A section of the current song that repeats until cleared (lyric long-press "Loop"). */
    @Stable
    data class FavouriteLoop(val mediaId: String, val startMs: Long, val endMs: Long)

    private var favouriteLoop: FavouriteLoop? by mutableStateOf(null)
    private var favouriteLoopMessage: PlayerMessage? = null

    // --- Native gapless loop engine ------------------------------------------------------------
    // A single secondary ExoPlayer plays a clipped copy of [startMs, endMs] with REPEAT_MODE_ONE.
    // ExoPlayer handles the repeat on its internal playback thread (no Handler polling, no dual
    // voice drift, no crossfade stutter). The main player stays muted once the loop voice is ready
    // and drives the UI clock/timeline.
    private var loopAudioPlayer: ExoPlayer? = null
    private var loopAudioReady = false
    private var loopMainVolume = 1f
    private var favouriteLoopWrapCount = 0L
    private val retriedAfterCacheWipe = mutableSetOf<String>()
    private var loopSelfSeekUntil = 0L
    private var loopBassBoost: BassBoost? = null

    private val loopAudioListener = object : Player.Listener {
        override fun onPlaybackStateChanged(playbackState: Int) {
            val lp = loopAudioPlayer ?: return
            val loop = favouriteLoop ?: return
            if (playbackState == Player.STATE_READY && !loopAudioReady) {
                loopAudioReady = true
                // Start cleanly at the main player's current position if it's already inside the loop.
                val mainPos = player.currentPosition
                val offsetMs = if (mainPos in loop.startMs until loop.endMs) {
                    (mainPos - loop.startMs).coerceAtLeast(0L)
                } else {
                    0L
                }
                if (offsetMs > 0L) lp.seekTo(offsetMs)
                loopMainVolume = if (player.volume > 0f) player.volume else loopMainVolume
                lp.volume = loopMainVolume
                lp.playWhenReady = player.playWhenReady
                player.volume = 0f
                updateLoopBassBoost()
                reverb?.id?.let { id -> lp.setAuxEffectInfo(AuxEffectInfo(id, 1f)) }
            }
        }

        override fun onPositionDiscontinuity(
            oldPosition: Player.PositionInfo,
            newPosition: Player.PositionInfo,
            reason: Int
        ) {
            // Sync the muted main player clock to the exact moment REPEAT_MODE_ONE wraps.
            val loop = favouriteLoop ?: return
            if (reason == Player.DISCONTINUITY_REASON_AUTO_TRANSITION && loopAudioReady) {
                favouriteLoopWrapCount++
                loopSelfSeekUntil = SystemClock.uptimeMillis() + 400L
                player.seekTo(loop.startMs)
            }
        }

        override fun onPlayerError(error: PlaybackException) {
            // Fall back cleanly to the main player's direct seek loop.
            android.util.Log.e("TwiLoop", "loop voice failed, falling back to seek loop", error)
            stopLoopAudioPlayer()
        }
    }

    private inline fun forEachLoopVoice(block: (ExoPlayer) -> Unit) {
        loopAudioPlayer?.let(block)
    }

    private fun startLoopAudioPlayer(loop: FavouriteLoop) {
        stopLoopAudioPlayer()
        val item = player.currentMediaItem ?: return
        runCatching {
            val clip = item.buildUpon()
                .setClippingConfiguration(
                    MediaItem.ClippingConfiguration.Builder()
                        .setStartPositionMs(loop.startMs)
                        .setEndPositionMs(loop.endMs)
                        .setStartsAtKeyFrame(false)
                        .build()
                )
                .build()
            loopMainVolume = if (player.volume > 0f) player.volume else 1f
            loopAudioReady = false
            val lp = ExoPlayer.Builder(this, createRendersFactory(), createMediaSourceFactory())
                .setWakeMode(C.WAKE_MODE_LOCAL)
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(C.USAGE_MEDIA)
                        .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                        .build(),
                    /* handleAudioFocus = */ false
                )
                .setUsePlatformDiagnostics(false)
                .build()
                .also {
                    it.repeatMode = Player.REPEAT_MODE_ONE
                    it.playbackParameters = player.playbackParameters
                    it.addListener(loopAudioListener)
                    it.setMediaItem(clip)
                    it.volume = 0f
                    it.prepare()
                }
            loopAudioPlayer = lp
        }.onFailure { stopLoopAudioPlayer() }
    }

    private fun updateLoopBassBoost() {
        runCatching { loopBassBoost?.release() }
        loopBassBoost = null
        val voice = loopAudioPlayer ?: return
        if (!PlayerPreferences.bassBoost) return
        loopBassBoost = runCatching {
            BassBoost(1, voice.audioSessionId).apply {
                enabled = true
                if (strengthSupported) {
                    setStrength(PlayerPreferences.bassBoostLevel.coerceIn(0, 1000).toShort())
                }
            }
        }.getOrNull()
    }

    private fun stopLoopAudioPlayer() {
        val lp = loopAudioPlayer ?: return
        val activeLoop = favouriteLoop
        val resumePos = if (loopAudioReady && activeLoop != null) {
            (activeLoop.startMs + lp.currentPosition.coerceAtLeast(0L))
                .coerceIn(activeLoop.startMs, activeLoop.endMs)
        } else {
            null
        }
        loopAudioPlayer = null
        loopAudioReady = false
        runCatching { loopBassBoost?.release() }
        loopBassBoost = null
        runCatching {
            lp.removeListener(loopAudioListener)
            lp.release()
        }
        if (resumePos != null) {
            loopSelfSeekUntil = SystemClock.uptimeMillis() + 400L
            player.seekTo(resumePos)
        }
        player.volume = loopMainVolume
    }

    private fun clearFavouriteLoop() {
        stopLoopAudioPlayer()
        favouriteLoopMessage?.cancel()
        favouriteLoopMessage = null
        favouriteLoop = null
        favouriteLoopWrapCount = 0L
    }

    private fun setFavouriteLoop(startMs: Long, endMs: Long) {
        if (listenTogetherManager.isInRoom.value) return
        val mediaId = player.currentMediaItem?.mediaId ?: return
        val duration = player.duration.takeIf { it != C.TIME_UNSET && it > 0L }
        // Stay clear of the very end so the clip boundary is always reachable.
        val end = if (duration != null) endMs.coerceAtMost(duration - 50L) else endMs
        val start = startMs.coerceAtLeast(0L)
        if (end - start < 200L) return

        favouriteLoopMessage?.cancel()
        favouriteLoopWrapCount = 0L
        val loop = FavouriteLoop(mediaId, start, end)
        favouriteLoop = loop
        // Fallback direct seek on the main player if the loop voice is unavailable/not yet ready.
        favouriteLoopMessage = player
            .createMessage { _, _ ->
                if (!loopAudioReady) {
                    favouriteLoopWrapCount++
                    player.seekTo(loop.startMs)
                }
            }
            .setLooper(player.applicationLooper)
            .setPosition(player.currentMediaItemIndex, loop.endMs)
            .setDeleteAfterDelivery(false)
            .send()

        if (player.currentPosition !in start until end) player.seekTo(start)
        startLoopAudioPlayer(loop)
    }

    override fun onBind(intent: Intent?): AndroidBinder {
        super.onBind(intent)
        return binder
    }

    @Suppress("CyclomaticComplexMethod")
    override fun onCreate() {
        super.onCreate()

        coroutineScope.launch {
            runCatching { InnerTubeXPlayer.prewarm() }
                .onFailure { Timber.w(it, "InnerTubeXPlayer prewarm failed") }
        }

        glyphInterface.tryInit()
        notificationActionReceiver.register(flags = ContextCompat.RECEIVER_EXPORTED)

        bitmapProvider = BitmapProvider(
            getBitmapSize = {
                (512 * resources.displayMetrics.density)
                    .roundToInt()
                    .coerceAtMost(AppearancePreferences.maxThumbnailSize)
            },
            getColor = { isSystemInDarkMode ->
                if (isSystemInDarkMode) Color.BLACK else Color.WHITE
            },
            context = this
        )

        cache = createCache(this)
        player = ExoPlayer.Builder(this, createRendersFactory(), createMediaSourceFactory())
            // The default keeps no back buffer: when a favourite-part loop jumps back to its start,
            // that audio is already gone, so the player had to reload and re-parse it (the stutter
            // between loops). Keeping the already-played audio makes the jump a seek inside memory.
            .setLoadControl(
                DefaultLoadControl.Builder()
                    .setBackBuffer(LOOP_BACK_BUFFER_MS, true)
                    .setTargetBufferBytes(LOOP_TARGET_BUFFER_BYTES)
                    .setPrioritizeTimeOverSizeThresholds(true)
                    .build()
            )
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_LOCAL)
            .setAudioAttributes(
                /* audioAttributes = */
                AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                    .build(),
                /* handleAudioFocus = */
                PlayerPreferences.handleAudioFocus
            )
            .setUsePlatformDiagnostics(false)
            .build()
            .apply {
                skipSilenceEnabled = PlayerPreferences.skipSilence
                addListener(this@PlayerService)
            }

        val historyScope = CoroutineScope(Dispatchers.Main + SupervisorJob())
        this.historyScope = historyScope
        val historyReporter = YouTubeHistoryReporter(
            player = player,
            scope = historyScope,
            thresholdMs = { 5_000L },
            isEnabled = {
                AccountPreferences.reportHistory &&
                    !DataPreferences.incognitoMode &&
                    AccountPreferences.isLoggedIn &&
                    AccountPreferences.innerTubeCookie.isNotBlank()
            },
            createReport = { videoId ->
                suspend {
                    withContext(Dispatchers.IO) {
                        if (videoId.isBlank() || videoId.startsWith("content://") || videoId.startsWith("/")) {
                            return@withContext false
                        }
                        YouTubeSync.ensureAuth()
                        val cookie = YouTube.cookie
                        if (cookie.isNullOrBlank()) return@withContext false
                        val account = Triple(cookie, YouTube.dataSyncId, YouTube.authUser)
                        val nonce = com.metrolist.innertubex.extraction.generateClientPlaybackNonce()
                        YouTube.registerPlayback(videoId, nonce) {
                            AccountPreferences.reportHistory &&
                                !DataPreferences.incognitoMode &&
                                account == Triple(YouTube.cookie, YouTube.dataSyncId, YouTube.authUser)
                        }.onFailure { e ->
                            if (e is kotlinx.coroutines.CancellationException) throw e
                            Timber.w(e, "Failed to register YouTube playback history for $videoId")
                        }.getOrDefault(false)
                    }
                }
            },
            onStatsReady = this@PlayerService,
        )
        this.historyReporter = historyReporter
        player.addAnalyticsListener(historyReporter.statsListener)
        player.addAnalyticsListener(historyReporter.listener)

        updateRepeatMode()
        maybeRestorePlayerQueue()

        listenTogetherManager = ListenTogetherManager(
            playback = ListenTogetherPlaybackAdapter { player },
            scope = mainScope,
            appVersion = BuildConfig.VERSION_NAME
        )
        discordPresence = DiscordPresenceController(this, player, mainScope).also { it.start() }

        mediaSession = MediaSession(baseContext, TAG).apply {
            setCallback(SessionCallback())
            setPlaybackState(stateBuilder.build())
            setSessionActivity(activityPendingIntent<MainActivity>())
            isActive = true
        }

        mainScope.launch {
            listenTogetherManager.isInRoom.collectLatest { inRoom ->
                if (inRoom) clearFavouriteLoop()
                updateNotification()
            }
        }

        registerListenTogetherNetworkCallback()

        coroutineScope.launch {
            var first = true
            combine(mediaItemState, isLikedState) { mediaItem, _ ->
                // work around NPE in other processes
                if (first) {
                    first = false
                    return@combine
                }

                if (mediaItem == null) return@combine
                withContext(Dispatchers.Main) {
                    updatePlaybackState()
                    updateNotification()
                }
            }.collect()
        }

        maybeResumePlaybackWhenDeviceConnected()

        preferenceUpdaterJob = coroutineScope.launch {
            fun <T : Any> subscribe(
                prop: SharedPreferencesProperty<T>,
                callback: (T) -> Unit
            ) = launch { prop.stateFlow.collectLatest { handler.post { callback(it) } } }

            subscribe(AppearancePreferences.isShowingThumbnailInLockscreenProperty) {
                maybeShowSongCoverInLockScreen()
            }

            subscribe(PlayerPreferences.bassBoostLevelProperty) { maybeBassBoost() }
            subscribe(PlayerPreferences.bassBoostProperty) { maybeBassBoost() }
            subscribe(PlayerPreferences.reverbProperty) { maybeReverb() }
            subscribe(PlayerPreferences.isInvincibilityEnabledProperty) {
                this@PlayerService.isInvincibilityEnabled = it
            }
            subscribe(PlayerPreferences.pitchProperty) {
                player.setPlaybackPitch(it.coerceAtLeast(0.01f))
            }
            subscribe(PlayerPreferences.queueLoopEnabledProperty) { updateRepeatMode() }
            subscribe(PlayerPreferences.resumePlaybackWhenDeviceConnectedProperty) {
                maybeResumePlaybackWhenDeviceConnected()
            }
            subscribe(PlayerPreferences.skipSilenceProperty) {
                player.skipSilenceEnabled = it
                crossfadePlayer?.skipSilenceEnabled = it
            }
            subscribe(PlayerPreferences.speedProperty) {
                player.setPlaybackSpeed(it.coerceAtLeast(0.01f))
            }
            subscribe(PlayerPreferences.trackLoopEnabledProperty) {
                updateRepeatMode()
                updateNotification()
            }
            subscribe(PlayerPreferences.volumeNormalizationBaseGainProperty) { maybeNormalizeVolume() }
            subscribe(PlayerPreferences.volumeNormalizationProperty) { maybeNormalizeVolume() }
            subscribe(PlayerPreferences.sponsorBlockEnabledProperty) { maybeSponsorBlock() }
            subscribe(PlayerPreferences.crossfadeEnabledProperty) { enabled ->
                if (enabled) startCrossfadeMonitor() else cancelCrossfade(releasePlayer = true)
            }
            subscribe(PlayerPreferences.crossfadeGaplessProperty) {
                if (isCrossfading) cancelCrossfade()
            }

            withContext(Dispatchers.Main) {
                if (PlayerPreferences.crossfadeEnabled) startCrossfadeMonitor()
                startLyricsPreloadMonitor()
            }

            launch {
                val audioManager = getSystemService<AudioManager>()
                val stream = AudioManager.STREAM_MUSIC

                val min = when {
                    audioManager == null -> 0
                    isAtLeastAndroid9 -> audioManager.getStreamMinVolume(stream)
                    else -> 0
                }

                streamVolumeFlow(stream).collectLatest {
                    if (PlayerPreferences.stopOnMinimumVolume && it == min) handler.post(player::pause)
                }
            }
        }
    }

    private var listenTogetherNetworkCallback: android.net.ConnectivityManager.NetworkCallback? = null

    private fun registerListenTogetherNetworkCallback() {
        val connectivityManager = getSystemService<android.net.ConnectivityManager>() ?: return
        val callback = object : android.net.ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: android.net.Network) {
                mainScope.launch {
                    listenTogetherManager.onNetworkAvailable()
                }
            }
        }
        runCatching {
            connectivityManager.registerDefaultNetworkCallback(callback)
            listenTogetherNetworkCallback = callback
        }
    }

    private fun updateRepeatMode() {
        player.repeatMode = when {
            PlayerPreferences.trackLoopEnabled -> Player.REPEAT_MODE_ONE
            PlayerPreferences.queueLoopEnabled -> Player.REPEAT_MODE_ALL
            else -> Player.REPEAT_MODE_OFF
        }
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        if (PlayerPreferences.stopWhenClosed) {
            broadcastPendingIntent<NotificationDismissReceiver>().send()
        } else {
            // Keep the notification and MediaSession in the control center even when paused
            // and swiped away (matching Metrolist's behavior), so playback can be resumed directly.
            maybeSavePlayerQueue()
            if (player.currentMediaItem != null) {
                updateNotification()
            }
        }
        super.onTaskRemoved(rootIntent)
    }

    override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
        if (loopAudioReady) loopAudioPlayer?.playWhenReady = playWhenReady
        maybeSavePlayerQueue()
    }

    override fun onVolumeChanged(volume: Float) {
        val lp = loopAudioPlayer ?: return
        if (!loopAudioReady) return
        if (volume > 0f) {
            loopMainVolume = volume
            lp.volume = volume
            player.volume = 0f // keep the main player silent while the loop player is heard
        }
    }

    override fun onDestroy() {
        runCatching {
            maybeSavePlayerQueue()

            listenTogetherNetworkCallback?.let { cb ->
                runCatching {
                    getSystemService<android.net.ConnectivityManager>()?.unregisterNetworkCallback(cb)
                }
                listenTogetherNetworkCallback = null
            }

            discordPresence.release()
            listenTogetherManager.close()
            mainScope.cancel()

            crossfadeMonitorJob?.cancel()
            crossfadeJob?.cancel()
            crossfadePlayer?.release()
            crossfadePlayer = null
            stopLoopAudioPlayer()
            lyricsPreloadMonitorJob?.cancel()
            lyricsPreloadJob?.cancel()
            currentSongLyricsJob?.cancel()

            player.removeListener(this)
            player.stop()
            player.release()
            historyReporter?.close()
            historyScope?.cancel()
            historyScope = null

            unregisterReceiver(notificationActionReceiver)

            mediaSession.isActive = false
            mediaSession.release()
            cache.release()

            loudnessEnhancer?.release()
            preferenceUpdaterJob?.cancel()

            coroutineScope.cancel()
            glyphInterface.close()
        }

        super.onDestroy()
    }

    override fun shouldBeInvincible() = !player.shouldBePlaying && !listenTogetherManager.isInRoom.value

    override fun onConfigurationChanged(newConfig: Configuration) {
        handler.post {
            if (!bitmapProvider.setDefaultBitmap() || player.currentMediaItem == null) return@post
            updateNotification()
        }

        super.onConfigurationChanged(newConfig)
    }

    override fun onAudioSessionIdChanged(audioSessionId: Int) {
        runCatching { bassBoost?.release() }
        bassBoost = null
        runCatching { reverb?.release() }
        reverb = null
        runCatching { loudnessEnhancer?.release() }
        loudnessEnhancer = null
        maybeBassBoost()
        maybeReverb()
        maybeNormalizeVolume()
    }

    override fun onPlaybackParametersChanged(playbackParameters: PlaybackParameters) {
        if (isApplyingCrossfadeHandoff) return
        crossfadePlayer?.playbackParameters = playbackParameters
        forEachLoopVoice { it.playbackParameters = playbackParameters }
    }

    override fun onPlaybackStatsReady(
        eventTime: AnalyticsListener.EventTime,
        playbackStats: PlaybackStats
    ) {
        val totalPlayTimeMs = playbackStats.totalPlayTimeMs
        if (totalPlayTimeMs < 5000) return

        val mediaItem = eventTime.timeline[eventTime.windowIndex].mediaItem

        if (!DataPreferences.pausePlaytime && !DataPreferences.incognitoMode) {
            query {
                runCatching {
                    Database.incrementTotalPlayTimeMs(mediaItem.mediaId, totalPlayTimeMs)
                }
            }
        }

        if (!DataPreferences.pauseHistory && !DataPreferences.incognitoMode) {
            query {
                runCatching {
                    Database.insert(
                        Event(
                            songId = mediaItem.mediaId,
                            timestamp = System.currentTimeMillis(),
                            playTime = totalPlayTimeMs
                        )
                    )
                }
            }
        }
    }

    override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
        // A loop belongs to one song: leaving it (skip, queue change, track end) ends the loop.
        if (favouriteLoop?.mediaId != mediaItem?.mediaId) clearFavouriteLoop()
        if (
            AppearancePreferences.hideExplicit &&
            mediaItem?.mediaMetadata?.extras?.songBundle?.explicit == true
        ) {
            player.forceSeekToNext()
            return
        }

        if (!isApplyingCrossfadeHandoff && isCrossfading) {
            if (
                reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO &&
                mediaItem?.mediaId == preloadedCrossfadeMediaId
            ) {
                // Outgoing track reached its end slightly before the crossfade loop finished:
                // keep main player muted while cfPlayer finishes the crossfade and hands off.
                player.volume = 0f
            } else {
                cancelCrossfade()
            }
        }

        mediaItemState.update { mediaItem }

        maybeRecoverPlaybackError()
        maybeNormalizeVolume()
        maybeProcessRadio()
        lastPreloadedForSongId = null
        currentSongLyricsJob?.cancel()
        if (mediaItem != null && (PlayerPreferences.lyricsPlayerLine || PlayerPreferences.lyricsMiniPlayer)) {
            currentSongLyricsJob = coroutineScope.launch {
                val metadata = mediaItem.mediaMetadata
                val rawTitle = metadata.title?.toString().orEmpty()
                val title = if (mediaItem.mediaId.startsWith(LOCAL_KEY_PREFIX)) {
                    rawTitle.substringBeforeLast('.').trim()
                } else {
                    rawTitle
                }
                val artist = metadata.artist?.toString().orEmpty()
                val durationSeconds = (metadata.extras?.songBundle?.durationText.durationTextToMillis() / 1000L)
                    .toInt()
                    .coerceAtLeast(0)
                LyricsHelper.fetchAndSaveLyricsIfMissing(
                    context = this@PlayerService,
                    videoId = mediaItem.mediaId,
                    title = title,
                    artist = artist,
                    durationSeconds = durationSeconds,
                    album = metadata.albumTitle?.toString(),
                    mediaItem = mediaItem
                )
            }
        }
        if (LyricsPreferences.lyricsPreloadCount > 1 || !LyricsPreferences.lyricsPreloadAt75Percent) {
            scheduleLyricsPreload()
        }

        if (mediaItem == null) {
            bitmapProvider.clear()
            maybeShowSongCoverInLockScreen()
            updateNotification()
        } else {
            val artworkUri = mediaItem.mediaMetadata.artworkUri ?: player.mediaMetadata.artworkUri
            if (artworkUri != null) {
                bitmapProvider.load(artworkUri) {
                    maybeShowSongCoverInLockScreen()
                    updateNotification()
                }
            } else {
                bitmapProvider.clear()
                maybeShowSongCoverInLockScreen()
                updateNotification()
            }
            val nextIdx = player.nextMediaItemIndex
            if (nextIdx != C.INDEX_UNSET && nextIdx < player.mediaItemCount) {
                bitmapProvider.preload(player.getMediaItemAt(nextIdx).mediaMetadata.artworkUri)
            }
        }

        if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO || reason == Player.MEDIA_ITEM_TRANSITION_REASON_SEEK) {
            updateMediaSessionQueue(player.currentTimeline)
        }
    }

    override fun onPositionDiscontinuity(
        oldPosition: Player.PositionInfo,
        newPosition: Player.PositionInfo,
        reason: Int
    ) {
        val activeLoop = favouriteLoop
        val lp = loopAudioPlayer
        if (lp != null && loopAudioReady && activeLoop != null && reason == Player.DISCONTINUITY_REASON_SEEK) {
            val pos = newPosition.positionMs
            // User scrubbed inside the loop: move the audible clip there. Our own wrap sync
            // seeks are suppressed by loopSelfSeekUntil.
            if (SystemClock.uptimeMillis() > loopSelfSeekUntil &&
                pos in activeLoop.startMs until activeLoop.endMs &&
                pos != activeLoop.startMs
            ) {
                lp.seekTo(pos - activeLoop.startMs)
            }
        }
        if (
            !isApplyingCrossfadeHandoff &&
            (reason == Player.DISCONTINUITY_REASON_SEEK ||
                reason == Player.DISCONTINUITY_REASON_SEEK_ADJUSTMENT ||
                reason == Player.DISCONTINUITY_REASON_SKIP)
        ) {
            cancelCrossfade()
        }
    }

    override fun onPlaybackStateChanged(playbackState: Int) {
        if (playbackState == Player.STATE_IDLE && !isApplyingCrossfadeHandoff) {
            cancelCrossfade()
        }
    }

    override fun onMediaMetadataChanged(mediaMetadata: androidx.media3.common.MediaMetadata) {
        mediaItemState.update { player.currentMediaItem }
        val artworkUri = player.currentMediaItem?.mediaMetadata?.artworkUri ?: mediaMetadata.artworkUri
        if (artworkUri != null && artworkUri != bitmapProvider.lastUri) {
            bitmapProvider.load(artworkUri) {
                maybeShowSongCoverInLockScreen()
                updateNotification()
            }
        }
    }

    override fun onTimelineChanged(timeline: Timeline, reason: Int) {
        if (reason == Player.TIMELINE_CHANGE_REASON_SOURCE_UPDATE) {
            mediaItemState.update { player.currentMediaItem }
            val artworkUri = player.currentMediaItem?.mediaMetadata?.artworkUri ?: player.mediaMetadata.artworkUri
            if (artworkUri != null && artworkUri != bitmapProvider.lastUri) {
                bitmapProvider.load(artworkUri) {
                    maybeShowSongCoverInLockScreen()
                    updateNotification()
                }
            }
        }
        if (reason != Player.TIMELINE_CHANGE_REASON_PLAYLIST_CHANGED) return
        updateMediaSessionQueue(timeline)
        maybeSavePlayerQueue()
        val nextIdx = player.nextMediaItemIndex
        if (nextIdx != C.INDEX_UNSET && nextIdx < player.mediaItemCount) {
            bitmapProvider.preload(player.getMediaItemAt(nextIdx).mediaMetadata.artworkUri)
        }
        if (LyricsPreferences.lyricsPreloadCount > 1 || !LyricsPreferences.lyricsPreloadAt75Percent) {
            scheduleLyricsPreload()
        }
    }

    override fun onPlayerError(error: PlaybackException) {
        super.onPlayerError(error)

        if (isApplyingCrossfadeHandoff || isCrossfading) {
            player.prepare()
            player.play()
            return
        }

        val responseCode = error.findCause<InvalidResponseCodeException>()?.responseCode
        if (responseCode == 416) {
            player.pause()
            player.prepare()
            player.play()
            return
        }

        if (responseCode == 403) {
            coroutineScope.launch {
                try {
                    InnerTubeXPlayer.refreshAfterStreamRejection()
                } catch (e: Exception) {
                    Timber.w(e, "Failed to refresh cipher after 403")
                }
            }
            player.pause()
            player.prepare()
            player.play()
            return
        }

        // A song that fails to open mid-way every time is usually a damaged cache entry or a
        // stale stream URL: drop both and try once more before giving up.
        player.currentMediaItem?.mediaId?.let { id ->
            if (retriedAfterCacheWipe.add(id)) {
                sharedUriCache.clear()
                // The cache key is the plain media id for most paths and the watch URL for others.
                runCatching { cache.removeResource(id) }
                runCatching { cache.removeResource("https://youtube.com/watch?v=$id") }
                val resumeAt = if (player.playbackState == Player.STATE_READY) player.currentPosition.coerceAtLeast(0L) else 0L
                player.prepare()
                if (resumeAt > 0L) player.seekTo(resumeAt)
                player.play()
                return
            }
        }

        if (!PlayerPreferences.skipOnError || !player.hasNextMediaItem()) return

        val prev = player.currentMediaItem ?: return
        player.seekToNextMediaItem()

        ServiceNotifications.autoSkip.sendNotification(this) {
            this
                .setSmallIcon(AppearancePreferences.appLogo.monochromeIconDrawableRes)
                .setCategory(NotificationCompat.CATEGORY_ERROR)
                .setOnlyAlertOnce(false)
                .setContentIntent(activityPendingIntent<MainActivity>())
                .setContentText(
                    prev.mediaMetadata.title?.let {
                        getString(R.string.skip_on_error_notification, it)
                    } ?: getString(R.string.skip_on_error_notification_unknown_song)
                )
                .setContentTitle(getString(R.string.skip_on_error))
        }
    }

    private fun updateMediaSessionQueue(timeline: Timeline) = mediaSession.setQueue(
        List(timeline.windowCount) { index ->
            val mediaItem = timeline.getWindow(index, Timeline.Window()).mediaItem
            MediaSession.QueueItem(
                MediaDescription.Builder()
                    .setMediaId(mediaItem.mediaId)
                    .setTitle(mediaItem.mediaMetadata.title)
                    .setSubtitle(mediaItem.mediaMetadata.artist)
                    .setIconUri(mediaItem.mediaMetadata.artworkUri)
                    .build(),
                index.toLong()
            )
        }
    )

    private fun maybeRecoverPlaybackError() {
        if (player.playerError != null) player.prepare()
    }

    private fun maybeProcessRadio() {
        if (player.mediaItemCount - player.currentMediaItemIndex > 3) return

        radio?.let { radio ->
            coroutineScope.launch(Dispatchers.Main) {
                player.addMediaItems(radio.process())
            }
        }
    }

    @Volatile
    private var isRestoringQueue = false

    @Volatile
    private var hasAttemptedQueueRestore = false

    private fun maybeSavePlayerQueue() {
        if (!PlayerPreferences.persistentQueue || DataPreferences.incognitoMode || isRestoringQueue) return

        val mediaItems = player.currentTimeline.mediaItems
        if (mediaItems.isEmpty() && !hasAttemptedQueueRestore) return
        val mediaItemIndex = player.currentMediaItemIndex
        val mediaItemPosition = player.currentPosition

        transaction {
            runCatching {
                Database.clearQueue()
                Database.insert(
                    mediaItems.mapIndexed { index, mediaItem ->
                        QueuedMediaItem(
                            mediaItem = mediaItem,
                            position = if (index == mediaItemIndex) mediaItemPosition else null
                        )
                    }
                )
            }
        }
    }

    private fun maybeRestorePlayerQueue() {
        if (!PlayerPreferences.persistentQueue || DataPreferences.incognitoMode) {
            hasAttemptedQueueRestore = true
            return
        }

        transaction {
            val queue = Database.queue()
            if (queue.isEmpty()) {
                hasAttemptedQueueRestore = true
                return@transaction
            }

            val index = queue
                .indexOfFirst { it.position != null }
                .coerceAtLeast(0)

            handler.post {
                if (player.mediaItemCount > 0) {
                    hasAttemptedQueueRestore = true
                    return@post
                }
                isRestoringQueue = true
                try {
                    runCatching {
                        player.setMediaItems(
                            /* mediaItems = */
                            queue.map { item ->
                                item.mediaItem.buildUpon()
                                    .setUri(item.mediaItem.mediaId)
                                    .setCustomCacheKey(item.mediaItem.mediaId)
                                    .build()
                                    .apply {
                                        mediaMetadata.extras?.songBundle?.apply {
                                            isFromPersistentQueue = true
                                        }
                                    }
                            },
                            /* startIndex = */
                            index,
                            /* startPositionMs = */
                            queue[index].position ?: C.TIME_UNSET
                        )
                        player.prepare()

                        isNotificationStarted = true
                        startForegroundService(this@PlayerService, intent<PlayerService>())
                        startForeground()
                    }
                } finally {
                    isRestoringQueue = false
                    hasAttemptedQueueRestore = true
                }
            }
        }
    }

    private fun musicAudioAttributes(): AudioAttributes = AudioAttributes.Builder()
        .setUsage(C.USAGE_MEDIA)
        .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
        .build()

    private fun ensureCrossfadePlayer(): ExoPlayer {
        crossfadePlayer?.let { return it }
        return ExoPlayer.Builder(this, createRendersFactory(), createMediaSourceFactory())
            .setLoadControl(
                DefaultLoadControl.Builder()
                    .setBackBuffer(LOOP_BACK_BUFFER_MS, true)
                    .setTargetBufferBytes(LOOP_TARGET_BUFFER_BYTES)
                    .setPrioritizeTimeOverSizeThresholds(true)
                    .build()
            )
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_LOCAL)
            .setAudioAttributes(
                musicAudioAttributes(),
                /* handleAudioFocus = */ false
            )
            .setUsePlatformDiagnostics(false)
            .build()
            .apply {
                skipSilenceEnabled = PlayerPreferences.skipSilence
                playbackParameters = player.playbackParameters
                volume = 0f
            }
            .also { crossfadePlayer = it }
    }

    private fun startCrossfadeMonitor() {
        if (crossfadeMonitorJob?.isActive == true) return
        crossfadeMonitorJob = mainScope.launch {
            var pollDelayMs = 200L
            while (isActive && PlayerPreferences.crossfadeEnabled) {
                delay(pollDelayMs)
                if (isCrossfading || isApplyingCrossfadeHandoff) {
                    pollDelayMs = 200L
                    continue
                }
                if (!player.isPlaying) {
                    pollDelayMs = 1000L
                    continue
                }
                if (player.repeatMode == Player.REPEAT_MODE_ONE) {
                    pollDelayMs = 1000L
                    continue
                }
                if (listenTogetherManager.isGuestPlaybackLocked) {
                    pollDelayMs = 1000L
                    continue
                }

                val nextIndex = player.nextMediaItemIndex
                if (nextIndex == C.INDEX_UNSET) {
                    if (preloadedCrossfadeIndex != C.INDEX_UNSET) cancelCrossfade()
                    pollDelayMs = 200L
                    continue
                }
                val currentItem = player.currentMediaItem ?: continue
                val nextItem = player.getMediaItemAt(nextIndex)
                val durationMs = player.duration
                if (durationMs <= 0L || durationMs == C.TIME_UNSET) continue
                val positionMs = player.currentPosition.coerceAtLeast(0L)

                val sameAlbum = mediaItemsShareAlbum(currentItem, nextItem)
                val incomingDurationMs = nextItem.mediaMetadata.extras?.songBundle?.durationText
                    .durationTextToMillis()
                    .takeIf { it > 0L }
                    ?: durationMs
                val fadeDurationMs = playbackCrossfadeDurationMs(
                    enabled = PlayerPreferences.crossfadeEnabled,
                    preserveSameAlbumGapless = PlayerPreferences.crossfadeGapless,
                    sameAlbum = sameAlbum,
                    configuredDurationMs = (PlayerPreferences.crossfadeDuration * 1_000f).toLong().coerceAtLeast(1_000L),
                    outgoingDurationMs = durationMs,
                    incomingDurationMs = incomingDurationMs
                )
                if (fadeDurationMs <= 0L) {
                    if (preloadedCrossfadeIndex != C.INDEX_UNSET) cancelCrossfade()
                    pollDelayMs = 200L
                    continue
                }

                val speed = player.playbackParameters.speed.coerceAtLeast(0.25f)
                val remainingContentMs = durationMs - positionMs
                val remainingRealMs = (remainingContentMs / speed).toLong()
                pollDelayMs = if (remainingRealMs in 1L..(fadeDurationMs + 2_500L)) 50L else 200L

                if (remainingRealMs in 1L..(fadeDurationMs + 8_000L)) {
                    if (preloadedCrossfadeIndex != nextIndex || preloadedCrossfadeMediaId != nextItem.mediaId) {
                        val cfPlayer = ensureCrossfadePlayer()
                        cfPlayer.stop()
                        cfPlayer.clearMediaItems()
                        cfPlayer.volume = 0f
                        cfPlayer.skipSilenceEnabled = PlayerPreferences.skipSilence
                        cfPlayer.playbackParameters = player.playbackParameters
                        cfPlayer.repeatMode = Player.REPEAT_MODE_OFF
                        cfPlayer.shuffleModeEnabled = false
                        cfPlayer.playWhenReady = false
                        cfPlayer.setMediaItem(nextItem)
                        cfPlayer.prepare()
                        bitmapProvider.preload(nextItem.mediaMetadata.artworkUri)
                        preloadedCrossfadeIndex = nextIndex
                        preloadedCrossfadeMediaId = nextItem.mediaId
                    }
                } else if (preloadedCrossfadeIndex != C.INDEX_UNSET && remainingRealMs > fadeDurationMs + 12_000L) {
                    cancelCrossfade()
                }

                if (
                    remainingRealMs in 1L..fadeDurationMs &&
                    preloadedCrossfadeIndex == nextIndex &&
                    preloadedCrossfadeMediaId == nextItem.mediaId
                ) {
                    startCrossfade(nextIndex, nextItem.mediaId, durationMs)
                }
            }
        }
    }

    private fun startCrossfade(nextIndex: Int, nextMediaId: String, endPositionMs: Long) {
        if (isCrossfading) return
        val cfPlayer = crossfadePlayer ?: return
        val outgoingIndex = player.currentMediaItemIndex
        isCrossfading = true
        crossfadeJob?.cancel()
        crossfadeJob = mainScope.launch {
            try {
                cfPlayer.playbackParameters = player.playbackParameters
                cfPlayer.volume = 0f
                cfPlayer.playWhenReady = true
                var waitElapsed = 0L
                while (
                    isActive &&
                    isCrossfading &&
                    PlayerPreferences.crossfadeEnabled &&
                    cfPlayer.playbackState != Player.STATE_READY &&
                    waitElapsed < 2_500L
                ) {
                    if (player.currentMediaItemIndex != outgoingIndex || preloadedCrossfadeMediaId != nextMediaId) {
                        cancelCrossfade()
                        return@launch
                    }
                    delay(16L)
                    waitElapsed += 16L
                }
                if (!isActive || !isCrossfading || cfPlayer.playbackState != Player.STATE_READY) {
                    cancelCrossfade()
                    return@launch
                }

                val startPositionMs = player.currentPosition.coerceAtLeast(0L)
                val speed = player.playbackParameters.speed.coerceAtLeast(0.25f)
                val expectedFadeRealMs = ((endPositionMs - startPositionMs).coerceAtLeast(500L) / speed).toLong()
                val fadeStartRealMs = android.os.SystemClock.elapsedRealtime()
                var progress = 0f
                while (isActive && isCrossfading && PlayerPreferences.crossfadeEnabled) {
                    if (!player.playWhenReady || player.playbackState == Player.STATE_IDLE) {
                        if (cfPlayer.isPlaying) cfPlayer.pause()
                        while (isActive && isCrossfading && !player.playWhenReady) {
                            delay(50L)
                        }
                        if (!isActive || !isCrossfading || player.playbackState == Player.STATE_IDLE) return@launch
                        cfPlayer.playbackParameters = player.playbackParameters
                        cfPlayer.play()
                    }
                    val autoAdvancedToIncoming =
                        player.currentMediaItemIndex == nextIndex &&
                            player.currentMediaItem?.mediaId == nextMediaId
                    val outgoingProgress = if (autoAdvancedToIncoming) {
                        val elapsedReal = (android.os.SystemClock.elapsedRealtime() - fadeStartRealMs).coerceAtLeast(0L)
                        (elapsedReal.toFloat() / expectedFadeRealMs.coerceAtLeast(1L).toFloat()).coerceIn(0f, 1f)
                    } else {
                        val outgoingEnded =
                            player.currentMediaItemIndex != outgoingIndex ||
                                player.playbackState == Player.STATE_ENDED
                        playbackCrossfadeProgress(
                            startPositionMs = startPositionMs,
                            endPositionMs = endPositionMs,
                            currentPositionMs = player.currentPosition.coerceAtLeast(0L),
                            outgoingHasEnded = outgoingEnded
                        )
                    }
                    progress = maxOf(progress, outgoingProgress)
                    val (outgoingGain, incomingGain) = playbackCrossfadeGains(progress)
                    player.volume = if (autoAdvancedToIncoming) 0f else outgoingGain
                    cfPlayer.volume = incomingGain
                    if (progress >= 1f) break
                    delay(16L)
                }

                if (!isActive || !isCrossfading) return@launch

                // Promote the already-playing incoming player directly (Metrolist-style A/B swap)
                // instead of seeking the old main player into the middle of the track.
                val promoted = promoteCrossfadePlayer(cfPlayer, nextIndex, nextMediaId)
                if (!promoted) {
                    cfPlayer.volume = 0f
                    cfPlayer.pause()
                    cfPlayer.clearMediaItems()
                }
            } finally {
                isApplyingCrossfadeHandoff = false
                isCrossfading = false
                preloadedCrossfadeIndex = C.INDEX_UNSET
                preloadedCrossfadeMediaId = null
                if (player.volume < 1f) player.volume = 1f
                crossfadeJob = null
            }
        }
    }

    private fun promoteCrossfadePlayer(
        incoming: ExoPlayer,
        nextIndex: Int,
        nextMediaId: String
    ): Boolean {
        if (incoming.playbackState == Player.STATE_IDLE || incoming.currentMediaItem?.mediaId != nextMediaId) {
            return false
        }
        val oldPlayer = player
        if (oldPlayer === incoming) return true

        isApplyingCrossfadeHandoff = true
        val oldSessionId = oldPlayer.audioSessionId
        val oldRepeatMode = oldPlayer.repeatMode
        val oldShuffleMode = oldPlayer.shuffleModeEnabled
        val oldParams = oldPlayer.playbackParameters
        val allItems = oldPlayer.currentTimeline.mediaItems
        val resolvedNextIndex = when {
            nextIndex in allItems.indices && allItems[nextIndex].mediaId == nextMediaId -> nextIndex
            else -> allItems.indexOfFirst { it.mediaId == nextMediaId }
        }

        // Expand the queue around the active incoming track without touching its decoder/AudioTrack.
        incoming.repeatMode = oldRepeatMode
        incoming.shuffleModeEnabled = false
        incoming.skipSilenceEnabled = PlayerPreferences.skipSilence
        incoming.playbackParameters = oldParams
        incoming.volume = 1f
        if (resolvedNextIndex in allItems.indices && incoming.mediaItemCount == 1) {
            val beforeItems = allItems.subList(0, resolvedNextIndex)
            val afterItems = allItems.subList(resolvedNextIndex + 1, allItems.size)
            if (afterItems.isNotEmpty()) incoming.addMediaItems(afterItems)
            if (beforeItems.isNotEmpty()) incoming.addMediaItems(0, beforeItems)
        }
        if (oldShuffleMode) incoming.shuffleModeEnabled = true

        // Hand off audio focus before pausing the retired player so it never steals focus back.
        val attrs = musicAudioAttributes()
        oldPlayer.setAudioAttributes(attrs, /* handleAudioFocus = */ false)
        incoming.setAudioAttributes(attrs, /* handleAudioFocus = */ PlayerPreferences.handleAudioFocus)

        oldPlayer.removeListener(this@PlayerService)
        oldPlayer.volume = 0f
        oldPlayer.playWhenReady = false
        oldPlayer.pause()

        incoming.addListener(this@PlayerService)
        crossfadePlayer = oldPlayer
        player = incoming

        // Defer stop/clear until Compose detaches DisposableListeners from oldPlayer;
        // clearing synchronously fires onMediaItemTransition(null) and collapses the player sheet.
        handler.postDelayed({
            if (
                crossfadePlayer === oldPlayer &&
                !isCrossfading &&
                preloadedCrossfadeIndex == C.INDEX_UNSET &&
                !oldPlayer.playWhenReady
            ) {
                oldPlayer.stop()
                oldPlayer.clearMediaItems()
            }
        }, 250L)

        historyReporter?.rebindPlayer(incoming)
        discordPresence.rebindPlayer(incoming)

        if (incoming.audioSessionId != oldSessionId) {
            runCatching {
                loudnessEnhancer?.enabled = false
                loudnessEnhancer?.release()
            }
            loudnessEnhancer = null
            runCatching {
                bassBoost?.enabled = false
                bassBoost?.release()
            }
            bassBoost = null
            maybeBassBoost()
            maybeReverb()
        } else if (reverb != null) {
            reverb?.id?.let { incoming.setAuxEffectInfo(AuxEffectInfo(it, 1f)) }
        }

        onMediaItemTransition(incoming.currentMediaItem, Player.MEDIA_ITEM_TRANSITION_REASON_AUTO)
        updateMediaSessionQueue(incoming.currentTimeline)
        maybeSavePlayerQueue()
        maybeShowSongCoverInLockScreen()
        updatePlaybackState()
        updateNotification()
        return true
    }

    private fun cancelCrossfade(releasePlayer: Boolean = false) {
        crossfadeJob?.cancel()
        crossfadeJob = null
        isCrossfading = false
        isApplyingCrossfadeHandoff = false
        preloadedCrossfadeIndex = C.INDEX_UNSET
        preloadedCrossfadeMediaId = null
        player.volume = 1f
        crossfadePlayer?.let { cf ->
            cf.volume = 0f
            cf.pause()
            cf.clearMediaItems()
            if (releasePlayer) {
                cf.release()
                crossfadePlayer = null
            }
        }
        if (releasePlayer) {
            crossfadeMonitorJob?.cancel()
            crossfadeMonitorJob = null
        }
    }

    private fun isWifiConnected(): Boolean {
        val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
        val net = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(net) ?: return false
        return caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
    }

    private fun startLyricsPreloadMonitor() {
        if (lyricsPreloadMonitorJob?.isActive == true) return
        lyricsPreloadMonitorJob = mainScope.launch {
            var pollDelayMs = 1_000L
            while (isActive) {
                delay(pollDelayMs)
                val count = LyricsPreferences.lyricsPreloadCount.coerceIn(0, 10)
                if (count != 1 || !LyricsPreferences.lyricsPreloadAt75Percent || !player.isPlaying) {
                    pollDelayMs = 3_000L
                    continue
                }
                pollDelayMs = 1_000L
                val currentItem = player.currentMediaItem ?: continue
                if (lastPreloadedForSongId == currentItem.mediaId) continue
                val durationMs = player.duration
                if (durationMs <= 0L || durationMs == C.TIME_UNSET) continue
                val positionMs = player.currentPosition.coerceAtLeast(0L)
                if (positionMs >= (durationMs * 3L) / 4L) {
                    lastPreloadedForSongId = currentItem.mediaId
                    scheduleLyricsPreload()
                }
            }
        }
    }

    private fun scheduleLyricsPreload() {
        if (DataPreferences.incognitoMode) return
        val count = LyricsPreferences.lyricsPreloadCount.coerceIn(0, 10)
        if (count <= 0) return
        if (LyricsPreferences.lyricsPreloadWifiOnly && !isWifiConnected()) return

        val timeline = player.currentTimeline
        if (timeline.isEmpty) return
        val currentIndex = player.currentMediaItemIndex
        val repeatMode = player.repeatMode
        val shuffleEnabled = player.shuffleModeEnabled

        val upcoming = ArrayList<MediaItem>(count)
        var cursor = currentIndex
        repeat(count) {
            val nextIdx = timeline.getNextWindowIndex(cursor, repeatMode, shuffleEnabled)
            if (nextIdx == C.INDEX_UNSET || nextIdx == currentIndex) return@repeat
            val item = player.getMediaItemAt(nextIdx)
            if (upcoming.none { it.mediaId == item.mediaId }) {
                upcoming.add(item)
            }
            cursor = nextIdx
        }
        if (upcoming.isEmpty()) return

        lyricsPreloadJob?.cancel()
        lyricsPreloadJob = coroutineScope.launch {
            for (item in upcoming) {
                if (!isActive) break
                if (LyricsPreferences.lyricsPreloadWifiOnly && !isWifiConnected()) break
                val videoId = item.mediaId
                if (videoId.isBlank() || LyricsHelper.isCached(videoId)) continue
                val existingDb = runCatching { Database.lyrics(videoId).firstOrNull() }.getOrNull()
                if (existingDb != null && (!existingDb.synced.isNullOrBlank() || !existingDb.fixed.isNullOrBlank())) {
                    continue
                }
                val metadata = item.mediaMetadata
                val rawTitle = metadata.title?.toString().orEmpty()
                val title = if (videoId.startsWith(LOCAL_KEY_PREFIX)) {
                    rawTitle.substringBeforeLast('.').trim()
                } else {
                    rawTitle
                }
                val artist = metadata.artist?.toString().orEmpty()
                if (title.isBlank()) continue
                val durationSeconds = (metadata.extras?.songBundle?.durationText.durationTextToMillis() / 1000L)
                    .toInt()
                    .coerceAtLeast(0)
                val album = metadata.albumTitle?.toString()
                LyricsHelper.preloadLyrics(
                    context = this@PlayerService,
                    videoId = videoId,
                    title = title,
                    artist = artist,
                    durationSeconds = durationSeconds,
                    album = album
                )
            }
        }
    }

    private fun maybeNormalizeVolume() {
        if (!PlayerPreferences.volumeNormalization) {
            loudnessEnhancer?.enabled = false
            loudnessEnhancer?.release()
            loudnessEnhancer = null
            volumeNormalizationJob?.cancel()
            volumeNormalizationJob?.invokeOnCompletion { volumeNormalizationJob = null }
            if (!isCrossfading) player.volume = 1f
            return
        }

        runCatching {
            if (loudnessEnhancer == null) loudnessEnhancer = LoudnessEnhancer(player.audioSessionId)
        }.onFailure { return }

        val songId = player.currentMediaItem?.mediaId ?: return
        volumeNormalizationJob?.cancel()
        volumeNormalizationJob = coroutineScope.launch {
            runCatching {
                fun Float?.toMb() = ((this ?: 0f) * 100).toInt()

                Database.loudnessDb(songId).cancellable().collectLatest { loudness ->
                    val loudnessMb = loudness.toMb().let {
                        if (it !in -2000..2000) {
                            withContext(Dispatchers.Main) {
                                toast(
                                    getString(
                                        R.string.loudness_normalization_extreme,
                                        getString(R.string.format_db, (it / 100f).toString())
                                    )
                                )
                            }

                            0
                        } else {
                            it
                        }
                    }

                    Database.loudnessBoost(songId).cancellable().collectLatest { boost ->
                        withContext(Dispatchers.Main) {
                            loudnessEnhancer?.setTargetGain(
                                PlayerPreferences.volumeNormalizationBaseGain.toMb() + boost.toMb() - loudnessMb
                            )
                            loudnessEnhancer?.enabled = true
                        }
                    }
                }
            }
        }
    }

    @Suppress("CyclomaticComplexMethod") // TODO: evaluate CyclomaticComplexMethod threshold
    private fun maybeSponsorBlock() {
        poiTimestamp = null

        if (!PlayerPreferences.sponsorBlockEnabled) {
            sponsorBlockJob?.cancel()
            sponsorBlockJob?.invokeOnCompletion { sponsorBlockJob = null }
            return
        }

        sponsorBlockJob?.cancel()
        sponsorBlockJob = coroutineScope.launch {
            mediaItemState.onStart { emit(mediaItemState.value) }.collectLatest { mediaItem ->
                poiTimestamp = null
                val videoId = mediaItem?.mediaId
                    ?.removePrefix("https://youtube.com/watch?v=")
                    ?.takeIf { it.isNotBlank() } ?: return@collectLatest

                SponsorBlock
                    .segments(videoId)
                    ?.onSuccess { segments ->
                        poiTimestamp =
                            segments.find { it.category == Category.PoiHighlight }?.start?.inWholeMilliseconds
                    }
                    ?.map { segments ->
                        segments
                            .sortedBy { it.start.inWholeMilliseconds }
                            .filter { it.action == Action.Skip }
                    }
                    ?.mapCatching { segments ->
                        suspend fun posMillis() =
                            withContext(Dispatchers.Main) { player.currentPosition }

                        suspend fun speed() =
                            withContext(Dispatchers.Main) { player.playbackParameters.speed }

                        suspend fun seek(millis: Long) =
                            withContext(Dispatchers.Main) { player.seekTo(millis) }

                        val ctx = currentCoroutineContext()
                        val lastSegmentEnd =
                            segments.lastOrNull()?.end?.inWholeMilliseconds ?: return@mapCatching

                        @Suppress("LoopWithTooManyJumpStatements")
                        do {
                            val now = posMillis()
                            if (lastSegmentEnd < now) {
                                delay(500.milliseconds)
                                continue
                            }

                            val nextSegment =
                                segments.firstOrNull { now < it.end.inWholeMilliseconds }
                            if (nextSegment == null) {
                                delay(500.milliseconds)
                                continue
                            }

                            // Wait for next segment
                            if (nextSegment.start.inWholeMilliseconds > now) {
                                val timeNextSegment =
                                    nextSegment.start.inWholeMilliseconds - now
                                val speed = speed().toDouble().coerceAtLeast(0.1)
                                delay((timeNextSegment / speed).milliseconds.coerceAtLeast(50.milliseconds))
                            }

                            val checkPos = posMillis()
                            if (checkPos.milliseconds !in nextSegment.start..nextSegment.end) {
                                // Player is not in the segment (e.g. paused or seeked away)
                                delay(250.milliseconds)
                                continue
                            }

                            seek(nextSegment.end.inWholeMilliseconds)
                        } while (ctx.isActive)
                    }?.onFailure {
                        it.printStackTrace()
                    }
            }
        }
    }

    private fun maybeBassBoost() {
        updateLoopBassBoost()
        if (!PlayerPreferences.bassBoost) {
            runCatching {
                bassBoost?.enabled = false
                bassBoost?.release()
            }
            bassBoost = null
            maybeNormalizeVolume()
            return
        }

        runCatching {
            if (bassBoost == null) bassBoost = BassBoost(1, player.audioSessionId)
            bassBoost?.let { effect ->
                // Effect must be enabled before strength is applied on many OEM builds.
                effect.enabled = true
                if (effect.strengthSupported) {
                    effect.setStrength(PlayerPreferences.bassBoostLevel.coerceIn(0, 1000).toShort())
                }
            }
        }.onFailure {
            runCatching { bassBoost?.release() }
            bassBoost = null
            toast(getString(R.string.error_bassboost_init))
        }
    }

    private fun maybeReverb() {
        if (PlayerPreferences.reverb == PlayerPreferences.Reverb.None) {
            runCatching {
                reverb?.enabled = false
                player.clearAuxEffectInfo()
                forEachLoopVoice { it.clearAuxEffectInfo() }
                reverb?.release()
            }
            reverb = null
            return
        }

        runCatching {
            // An auxiliary (send) effect lives on the global mix, session 0. Attaching it to the
            // player's own session made it an insert effect as well, which muted the audio.
            if (reverb == null) reverb = PresetReverb(1, 0)
            reverb?.preset = PlayerPreferences.reverb.preset
            reverb?.enabled = true
            reverb?.id?.let {
                player.setAuxEffectInfo(AuxEffectInfo(it, 1f))
                forEachLoopVoice { v -> v.setAuxEffectInfo(AuxEffectInfo(it, 1f)) }
            }
        }
    }

    private fun currentMetadataArtworkBitmap(): android.graphics.Bitmap? {
        val currentUri = (player.currentMediaItem?.mediaMetadata ?: player.mediaMetadata).artworkUri ?: return null
        if (!(isAtLeastAndroid13 || AppearancePreferences.isShowingThumbnailInLockscreen)) return null
        return if (bitmapProvider.lastLoadedUri == currentUri) bitmapProvider.bitmap else null
    }

    private fun maybeShowSongCoverInLockScreen() = handler.post {
        val meta = player.currentMediaItem?.mediaMetadata ?: player.mediaMetadata
        val bitmap = currentMetadataArtworkBitmap()
        val uri = meta.artworkUri?.toString()?.thumbnail(512)

        metadataBuilder.putBitmap(MediaMetadata.METADATA_KEY_ART, bitmap)
        metadataBuilder.putString(MediaMetadata.METADATA_KEY_ART_URI, uri)

        metadataBuilder.putBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART, bitmap)
        metadataBuilder.putString(MediaMetadata.METADATA_KEY_ALBUM_ART_URI, uri)

        val rawTitle = meta.title?.toString().orEmpty()
        val title = if (isAtLeastAndroid13 && player.currentMediaItemIndex == 0) {
            "$rawTitle "
        } else {
            rawTitle
        }
        val artist = meta.artist?.toString().orEmpty()
        val album = meta.albumTitle?.toString().orEmpty()
        val duration = player.duration

        lastMetadataTitle = title
        lastMetadataArtist = artist
        lastMetadataAlbum = album
        lastMetadataDuration = duration

        metadataBuilder
            .putText(MediaMetadata.METADATA_KEY_TITLE, title)
            .putText(MediaMetadata.METADATA_KEY_ARTIST, artist)
            .putText(MediaMetadata.METADATA_KEY_ALBUM, album)
        if (duration != C.TIME_UNSET) {
            metadataBuilder.putLong(MediaMetadata.METADATA_KEY_DURATION, duration)
        }

        mediaSession.setMetadata(metadataBuilder.build())
    }

    private fun maybeResumePlaybackWhenDeviceConnected() {
        if (!isAtLeastAndroid6) return

        if (!PlayerPreferences.resumePlaybackWhenDeviceConnected) {
            audioManager?.unregisterAudioDeviceCallback(audioDeviceCallback)
            audioDeviceCallback = null
            return
        }
        if (audioManager == null) audioManager = getSystemService<AudioManager>()

        audioDeviceCallback = object : AudioDeviceCallback() {
            private fun canPlayMusic(audioDeviceInfo: AudioDeviceInfo) =
                audioDeviceInfo.isSink && (
                    audioDeviceInfo.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP ||
                        audioDeviceInfo.type == AudioDeviceInfo.TYPE_WIRED_HEADSET ||
                        audioDeviceInfo.type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES
                    )
                    .let {
                        if (!isAtLeastAndroid8) {
                            it
                        } else {
                            it || audioDeviceInfo.type == AudioDeviceInfo.TYPE_USB_HEADSET
                        }
                    }

            override fun onAudioDevicesAdded(addedDevices: Array<AudioDeviceInfo>) {
                if (!player.isPlaying && addedDevices.any(::canPlayMusic)) player.play()
            }

            override fun onAudioDevicesRemoved(removedDevices: Array<AudioDeviceInfo>) = Unit
        }

        audioManager?.registerAudioDeviceCallback(audioDeviceCallback, handler)
    }

    private fun openEqualizer() =
        EqualizerIntentBundleAccessor.sendOpenEqualizer(player.audioSessionId)

    private fun closeEqualizer() =
        EqualizerIntentBundleAccessor.sendCloseEqualizer(player.audioSessionId)

    private fun updatePlaybackState() = coroutineScope.launch {
        playbackStateMutex.withLock {
            withContext(Dispatchers.Main) {
                mediaSession.setPlaybackState(
                    stateBuilder
                        .setActiveQueueItemId(player.currentMediaItemIndex.toLong())
                        .setState(
                            player.androidPlaybackState,
                            player.currentPosition,
                            player.playbackParameters.speed,
                            SystemClock.elapsedRealtime()
                        )
                        .setBufferedPosition(player.bufferedPosition)
                        .build()
                )
            }
        }
    }

    private val Player.androidPlaybackState
        get() = when (playbackState) {
            Player.STATE_BUFFERING -> if (playWhenReady) PlaybackState.STATE_BUFFERING else PlaybackState.STATE_PAUSED
            Player.STATE_READY -> if (playWhenReady) PlaybackState.STATE_PLAYING else PlaybackState.STATE_PAUSED
            Player.STATE_ENDED -> PlaybackState.STATE_STOPPED
            Player.STATE_IDLE -> PlaybackState.STATE_NONE
            else -> PlaybackState.STATE_NONE
        }

    // legacy behavior may cause inconsistencies, but not available on sdk 24 or lower
    @Suppress("DEPRECATION")
    override fun onEvents(player: Player, events: Player.Events) {
        listenTogetherManager.onLocalPlaybackChanged()
        val meta = player.currentMediaItem?.mediaMetadata ?: player.mediaMetadata
        val title = meta.title?.toString().orEmpty()
        val artist = meta.artist?.toString().orEmpty()
        val album = meta.albumTitle?.toString().orEmpty()
        val duration = player.duration

        if (duration != C.TIME_UNSET && (
                title != lastMetadataTitle ||
                artist != lastMetadataArtist ||
                album != lastMetadataAlbum ||
                duration != lastMetadataDuration
            )
        ) {
            lastMetadataTitle = title
            lastMetadataArtist = artist
            lastMetadataAlbum = album
            lastMetadataDuration = duration
            val bitmap = currentMetadataArtworkBitmap()
            val artUri = meta.artworkUri?.toString()?.thumbnail(512)
            mediaSession.setMetadata(
                metadataBuilder
                    .putBitmap(MediaMetadata.METADATA_KEY_ART, bitmap)
                    .putString(MediaMetadata.METADATA_KEY_ART_URI, artUri)
                    .putBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART, bitmap)
                    .putString(MediaMetadata.METADATA_KEY_ALBUM_ART_URI, artUri)
                    .putText(
                        MediaMetadata.METADATA_KEY_TITLE,
                        title
                    )
                    .putText(
                        MediaMetadata.METADATA_KEY_ARTIST,
                        artist
                    )
                    .putText(
                        MediaMetadata.METADATA_KEY_ALBUM,
                        album
                    )
                    .putLong(MediaMetadata.METADATA_KEY_DURATION, duration)
                    .build()
            )
        }

        updatePlaybackState()

        if (
            !events.containsAny(
                Player.EVENT_PLAYBACK_STATE_CHANGED,
                Player.EVENT_PLAY_WHEN_READY_CHANGED,
                Player.EVENT_IS_PLAYING_CHANGED,
                Player.EVENT_POSITION_DISCONTINUITY,
                Player.EVENT_IS_LOADING_CHANGED,
                Player.EVENT_MEDIA_METADATA_CHANGED
            )
        ) {
            return
        }

        val notification = notification()

        if (notification == null) {
            isNotificationStarted = false
            makeInvincible(false)
            stopForeground(false)
            closeEqualizer()
            ServiceNotifications.default.cancel(this)
            return
        }

        val keepForeground = player.shouldBePlaying || listenTogetherManager.isInRoom.value
        if (keepForeground && !isNotificationStarted) {
            isNotificationStarted = true
            startForegroundService(this@PlayerService, intent<PlayerService>())
            startForeground()
            makeInvincible(false)
            if (player.shouldBePlaying) openEqualizer()
        } else {
            if (!keepForeground) {
                isNotificationStarted = false
                stopForeground(false)
                makeInvincible(true)
                closeEqualizer()
            } else if (player.shouldBePlaying) {
                openEqualizer()
            } else {
                closeEqualizer()
            }
            updateNotification()
        }
    }

    private fun notification(): (NotificationCompat.Builder.() -> NotificationCompat.Builder)? {
        if (player.currentMediaItem == null) return null

        val mediaMetadata = player.currentMediaItem?.mediaMetadata ?: player.mediaMetadata

        if (bitmapProvider.lastUri != mediaMetadata.artworkUri) {
            bitmapProvider.load(mediaMetadata.artworkUri) {
                maybeShowSongCoverInLockScreen()
                updateNotification()
            }
        }

        return {
            @Suppress("DEPRECATION")
            this
                .setContentTitle(mediaMetadata.title?.toString().orEmpty())
                .setContentText(mediaMetadata.artist?.toString().orEmpty())
                .setSubText(player.playerError?.message)
                .setLargeIcon(bitmapProvider.bitmap)
                .setAutoCancel(false)
                .setOnlyAlertOnce(true)
                .setShowWhen(false)
                .setSmallIcon(
                    player.playerError?.let { R.drawable.alert_circle } ?: AppearancePreferences.appLogo.monochromeIconDrawableRes
                )
                .setOngoing(false)
                .setContentIntent(
                    activityPendingIntent<MainActivity>(flags = PendingIntent.FLAG_UPDATE_CURRENT)
                )
                .setDeleteIntent(broadcastPendingIntent<NotificationDismissReceiver>())
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                .setCategory(NotificationCompat.CATEGORY_TRANSPORT)
                .let { builder ->
                    if (listenTogetherManager.isGuestPlaybackLocked) {
                        val isMuted = player.volume == 0f
                        builder
                            .addAction(
                                if (isMuted) R.drawable.volume_mute else R.drawable.volume_up,
                                if (isMuted) "Unmute" else "Mute",
                                notificationActionReceiver.mute.pendingIntent
                            )
                            .addAction(
                                app.vitune.android.utils.resolveAppIcon(
                                    id = if (isLikedState.value) R.drawable.heart else R.drawable.heart_outline,
                                    useMaterial = AppearancePreferences.useMaterialSymbols ||
                                        AppearancePreferences.themeMode == AppearancePreferences.ThemeMode.Material3Expressive
                                ),
                                getString(R.string.like),
                                notificationActionReceiver.like.pendingIntent
                            )
                            .setStyle(
                                androidx.media.app.NotificationCompat.MediaStyle()
                                    .setShowActionsInCompactView(0, 1)
                                    .setMediaSession(MediaSessionCompat.Token.fromToken(mediaSession.sessionToken))
                            )
                    } else {
                        builder
                            .addAction(
                                R.drawable.play_skip_back,
                                getString(R.string.skip_back),
                                notificationActionReceiver.previous.pendingIntent
                            )
                            .let {
                                if (player.shouldBePlaying) {
                                    it.addAction(
                                        R.drawable.pause,
                                        getString(R.string.pause),
                                        notificationActionReceiver.pause.pendingIntent
                                    )
                                } else {
                                    it.addAction(
                                        R.drawable.play,
                                        getString(R.string.play),
                                        notificationActionReceiver.play.pendingIntent
                                    )
                                }
                            }
                            .addAction(
                                R.drawable.play_skip_forward,
                                getString(R.string.skip_forward),
                                notificationActionReceiver.next.pendingIntent
                            )
                            .addAction(
                                app.vitune.android.utils.resolveAppIcon(
                                    id = if (isLikedState.value) R.drawable.heart else R.drawable.heart_outline,
                                    useMaterial = AppearancePreferences.useMaterialSymbols ||
                                        AppearancePreferences.themeMode == AppearancePreferences.ThemeMode.Material3Expressive
                                ),
                                getString(R.string.like),
                                notificationActionReceiver.like.pendingIntent
                            )
                            .addAction(
                                if (PlayerPreferences.trackLoopEnabled) R.drawable.repeat_on else R.drawable.repeat,
                                getString(R.string.queue_loop),
                                notificationActionReceiver.loop.pendingIntent
                            )
                            .setStyle(
                                androidx.media.app.NotificationCompat.MediaStyle()
                                    .setShowActionsInCompactView(0, 1, 2)
                                    .setMediaSession(MediaSessionCompat.Token.fromToken(mediaSession.sessionToken))
                            )
                    }
                }
        }
    }

    private fun updateNotification() = runCatching {
        handler.post {
            notification()?.let { ServiceNotifications.default.sendNotification(this, it) }
        }
    }

    override fun startForeground() {
        notification()
            ?.let { ServiceNotifications.default.startForeground(this, it) }
    }

    // One resolved-URL cache for the main, crossfade and loop players: they used to resolve the same
    // song separately, so the player taking over after a crossfade asked for a fresh stream mid-song.
    private val sharedUriCache = UriCache<String, Long?>()

    private fun createMediaSourceFactory(readOnlyCache: Boolean = false) = DefaultMediaSourceFactory(
        /* dataSourceFactory = */
        createYouTubeDataSourceResolverFactory(
            findMediaItem = { videoId ->
                mediaItemState.value?.takeIf { it.mediaId == videoId }
                    ?: withContext(Dispatchers.Main) {
                        player.findNextMediaItemById(videoId)
                    }
            },
            context = applicationContext,
            cache = cache,
            uriCache = sharedUriCache,
            readOnlyCache = readOnlyCache
        ),
        /* extractorsFactory = */
        DefaultExtractorsFactory()
    ).setLoadErrorHandlingPolicy(
        object : DefaultLoadErrorHandlingPolicy() {
            override fun isEligibleForFallback(exception: IOException) = true
        }
    )

    private fun createRendersFactory() = object : DefaultRenderersFactory(this) {
        override fun buildAudioSink(
            context: Context,
            enableFloatOutput: Boolean,
            enableAudioTrackPlaybackParams: Boolean
        ): AudioSink {
            val minimumSilenceDuration =
                PlayerPreferences.minimumSilence.coerceIn(1000L..2_000_000L)

            @Suppress("DEPRECATION")
            return DefaultAudioSink.Builder(applicationContext)
                .setEnableFloatOutput(enableFloatOutput)
                .setEnableAudioOutputPlaybackParameters(enableAudioTrackPlaybackParams)
                .setAudioOffloadSupportProvider(
                    DefaultAudioOffloadSupportProvider(applicationContext)
                )
                .setAudioProcessorChain(
                    DefaultAudioProcessorChain(
                        arrayOf(),
                        SilenceSkippingAudioProcessor(
                            /* minimumSilenceDurationUs = */
                            minimumSilenceDuration,
                            /* silenceRetentionRatio = */
                            0.01f,
                            /* maxSilenceToKeepDurationUs = */
                            minimumSilenceDuration,
                            /* minVolumeToKeepPercentageWhenMuting = */
                            0,
                            /* silenceThresholdLevel = */
                            256
                        ),
                        SonicAudioProcessor()
                    )
                )
                .build()
                .apply {
                    if (isAtLeastAndroid10) setOffloadMode(AudioSink.OFFLOAD_MODE_DISABLED)
                }
        }
    }

    @Stable
    inner class Binder : AndroidBinder() {
        val listenTogether: ListenTogetherManager
            get() = listenTogetherManager

        val player: ExoPlayer
            get() = this@PlayerService.player

        val cache: Cache
            get() = this@PlayerService.cache

        val mediaSession
            get() = this@PlayerService.mediaSession

        val sleepTimerMillisLeft: StateFlow<Long?>?
            get() = timerJob?.millisLeft

        private var radioJob: Job? = null

        var isLoadingRadio by mutableStateOf(false)
            private set

        var pendingSuggestMediaItem by mutableStateOf<MediaItem?>(null)

        var invincible
            get() = isInvincibilityEnabled
            set(value) {
                isInvincibilityEnabled = value
            }

        val poiTimestamp get() = this@PlayerService.poiTimestamp

        /** Active loop of the current song, or `null`. Observable (Compose state). */
        val favouriteLoop get() = this@PlayerService.favouriteLoop

        /** Exact number of times the active loop has wrapped since it started. */
        val favouriteLoopWrapCount get() = this@PlayerService.favouriteLoopWrapCount

        /**
         * Position in the current song that is actually being heard right now. While a lyrics
         * loop is active this reads directly from the loop voice so lyrics never drift from audio.
         */
        val currentPlaybackPositionMs: Long
            get() {
                val loop = this@PlayerService.favouriteLoop
                val lp = this@PlayerService.loopAudioPlayer
                return if (loop != null && lp != null && loopAudioReady) {
                    (loop.startMs + lp.currentPosition.coerceAtLeast(0L))
                        .coerceIn(loop.startMs, loop.endMs)
                } else {
                    player.currentPosition
                }
            }

        /** Exact duration of one pass over the active loop (no crossfade overlap). */
        val favouriteLoopPeriodMs: Long
            get() {
                val loop = this@PlayerService.favouriteLoop ?: return 0L
                return (loop.endMs - loop.startMs).coerceAtLeast(0L)
            }

        fun startFavouriteLoop(startMs: Long, endMs: Long) = setFavouriteLoop(startMs, endMs)

        fun stopFavouriteLoop() = clearFavouriteLoop()

        val bitmapState get() = bitmapProvider.bitmapState
        fun setBitmapListener(listener: ((Bitmap?) -> Unit)?) = bitmapProvider.setListener(listener)

        @kotlin.OptIn(FlowPreview::class)
        fun startSleepTimer(delayMillis: Long) {
            timerJob?.cancel()

            timerJob = coroutineScope.timer(delayMillis) {
                ServiceNotifications.sleepTimer.sendNotification(this@PlayerService) {
                    this
                        .setContentTitle(getString(R.string.sleep_timer_ended))
                        .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                        .setAutoCancel(true)
                        .setOnlyAlertOnce(true)
                        .setShowWhen(true)
                        .setSmallIcon(AppearancePreferences.appLogo.monochromeIconDrawableRes)
                }

                handler.post {
                    player.pause()
                    player.stop()

                    glyphInterface.glyph {
                        turnOff()
                    }
                }
            }.also { job ->
                glyphInterface.progress(
                    job
                        .millisLeft
                        .takeWhile { it != null }
                        .debounce(500.milliseconds)
                        .map { ((it ?: 0L) / delayMillis.toFloat() * 100).toInt() }
                )
            }
        }

        fun cancelSleepTimer() {
            timerJob?.cancel()
            timerJob = null
        }

        fun setupRadio(endpoint: NavigationEndpoint.Endpoint.Watch?) =
            startRadio(endpoint = endpoint, justAdd = true)

        fun playRadio(endpoint: NavigationEndpoint.Endpoint.Watch?) =
            startRadio(endpoint = endpoint, justAdd = false)

        private fun startRadio(endpoint: NavigationEndpoint.Endpoint.Watch?, justAdd: Boolean) {
            radioJob?.cancel()
            radio = null

            YouTubeRadio(
                endpoint?.videoId,
                endpoint?.playlistId,
                endpoint?.playlistSetVideoId,
                endpoint?.params
            ).let { radioData ->
                isLoadingRadio = true
                radioJob = coroutineScope.launch {
                    val items = radioData.process().let { Database.filterBlacklistedSongs(it) }

                    withContext(Dispatchers.Main) {
                        if (justAdd) {
                            player.addMediaItems(items.drop(1))
                        } else {
                            player.forcePlayFromBeginning(items)
                        }
                    }

                    radio = radioData
                    isLoadingRadio = false
                }
            }
        }

        fun stopRadio() {
            isLoadingRadio = false
            radioJob?.cancel()
            radio = null
        }

        /**
         * This method should ONLY be called when the application (sc. activity) is in the foreground!
         */
        fun restartForegroundOrStop() {
            player.pause()
            isInvincibilityEnabled = false
            stopSelf()
        }

        fun isCached(song: SongWithContentLength) =
            song.contentLength?.let { cache.isCached(song.song.id, 0L, it) } ?: false

        fun playFromSearch(query: String) {
            coroutineScope.launch {
                Innertube.searchPage(
                    body = SearchBody(
                        query = query,
                        params = Innertube.SearchFilter.Song.value
                    ),
                    fromMusicShelfRendererContent = Innertube.SongItem.Companion::from
                )
                    ?.getOrNull()
                    ?.items
                    ?.firstOrNull()
                    ?.info
                    ?.endpoint
                    ?.let { playRadio(it) }
            }
        }
    }

    private fun likeAction() {
        val mediaItem = mediaItemState.value ?: player.currentMediaItem ?: return
        val newLiked = !isLikedState.value
        val likedAt = if (newLiked) System.currentTimeMillis() else null
        query {
            runCatching {
                val updated = Database.like(
                    songId = mediaItem.mediaId,
                    likedAt = likedAt
                )
                if (updated == 0) {
                    Database.insert(mediaItem) { song -> song.copy(likedAt = likedAt) }
                }
            }
        }
        YouTubeSync.pushLikeToYouTube(mediaItem.mediaId, newLiked)
    }

    private fun loopAction() {
        PlayerPreferences.trackLoopEnabled = !PlayerPreferences.trackLoopEnabled
    }

    private inner class SessionCallback : MediaSession.Callback() {
        private val locked get() = listenTogetherManager.isGuestPlaybackLocked

        override fun onPlay() = if (locked) Unit else player.play()
        override fun onPause() = if (locked) Unit else player.pause()
        override fun onSkipToPrevious() =
            if (locked) Unit else runCatching(player::forceSeekToPrevious).let { }

        override fun onSkipToNext() =
            if (locked) Unit else runCatching(player::forceSeekToNext).let { }

        override fun onSeekTo(pos: Long) = if (locked) Unit else player.seekTo(pos)
        override fun onStop() = if (locked) Unit else player.pause()
        override fun onRewind() = if (locked) Unit else player.seekToDefaultPosition()
        override fun onSkipToQueueItem(id: Long) =
            if (locked) Unit else runCatching { player.seekToDefaultPosition(id.toInt()) }.let { }

        override fun onSetPlaybackSpeed(speed: Float) {
            if (locked) return
            PlayerPreferences.speed = speed.coerceIn(0.01f..2f)
        }

        override fun onPlayFromSearch(query: String?, extras: Bundle?) {
            if (locked || query.isNullOrBlank()) return
            binder.playFromSearch(query)
        }

        override fun onCustomAction(action: String, extras: Bundle?) {
            super.onCustomAction(action, extras)
            when (action) {
                LIKE_ACTION -> likeAction()
                LOOP_ACTION -> if (!locked) loopAction()
            }
        }
    }

    inner class NotificationActionReceiver internal constructor() :
        ActionReceiver("app.vitune.android") {
        val pause by action { _, _ ->
            if (!listenTogetherManager.isGuestPlaybackLocked) player.pause()
        }
        val play by action { _, _ ->
            if (!listenTogetherManager.isGuestPlaybackLocked) player.play()
        }
        val next by action { _, _ ->
            if (!listenTogetherManager.isGuestPlaybackLocked) player.forceSeekToNext()
        }
        val previous by action { _, _ ->
            if (!listenTogetherManager.isGuestPlaybackLocked) player.forceSeekToPrevious()
        }
        val mute by action { _, _ ->
            player.volume = if (player.volume == 0f) 1f else 0f
            updateNotification()
        }
        val like by action { _, _ ->
            likeAction()
        }
        val loop by action { _, _ ->
            if (!listenTogetherManager.isGuestPlaybackLocked) loopAction()
        }
    }

    class NotificationDismissReceiver : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) = with(context) {
            stopService(intent<PlayerService>())
            Unit
        }
    }

    companion object {
        private const val DEFAULT_CACHE_DIRECTORY = "exoplayer"
        private const val DEFAULT_CHUNK_LENGTH = 512 * 1024L

        fun createDatabaseProvider(context: Context) = StandaloneDatabaseProvider(context)
        fun createCache(
            context: Context,
            directoryName: String = DEFAULT_CACHE_DIRECTORY,
            size: ExoPlayerDiskCacheSize = DataPreferences.exoPlayerDiskCacheMaxSize
        ) = with(context) {
            val cacheEvictor = when (size) {
                ExoPlayerDiskCacheSize.Unlimited -> NoOpCacheEvictor()
                else -> LeastRecentlyUsedCacheEvictor(size.bytes)
            }

            val directory = cacheDir.resolve(directoryName).apply {
                if (!exists()) mkdir()
            }

            SimpleCache(directory, cacheEvictor, createDatabaseProvider(context))
        }

        @Suppress("CyclomaticComplexMethod")
        fun createYouTubeDataSourceResolverFactory(
            context: Context,
            cache: Cache,
            chunkLength: Long? = DEFAULT_CHUNK_LENGTH,
            findMediaItem: suspend (videoId: String) -> MediaItem? = { null },
            uriCache: UriCache<String, Long?> = UriCache(),
            readOnlyCache: Boolean = false
        ): DataSource.Factory {
            val lastStreamHeaders = ConcurrentHashMap<String, Map<String, String>>()
            val lastChunkLength = ConcurrentHashMap<String, Long>()
            val lastResolvedClient = AtomicReference<Pair<String, String>?>(null)

            fun DataSpec.ranged(contentLength: Long?, preferredChunkLength: Long? = chunkLength) = contentLength?.let {
                val effectiveChunk = preferredChunkLength ?: chunkLength ?: return@let null

                val start = uriPositionOffset
                if (contentLength <= 0L || start >= contentLength) return@let null
                val length = (contentLength - start).coerceAtMost(effectiveChunk)
                if (length <= 0L) return@let null
                this.subrange(start, length)
            } ?: this

            fun resolveRemoteDataSpec(dataSpec: DataSpec): DataSpec {
                val mediaId = dataSpec.key?.removePrefix("https://youtube.com/watch?v=")
                    ?: error("A key must be set")

                return uriCache[mediaId]?.let { cachedUri ->
                    dataSpec
                        .withUri(cachedUri.uri)
                        .withAdditionalHeaders(lastStreamHeaders[mediaId].orEmpty())
                        .ranged(cachedUri.meta, lastChunkLength[mediaId])
                } ?: run {
                    val connectivityManager = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
                    val playbackData = runBlocking(Dispatchers.IO) {
                        val initialResult = try {
                            InnerTubeXPlayer.playerResponseForPlayback(
                                videoId = mediaId,
                                audioQuality = PlayerPreferences.audioQuality,
                                connectivityManager = connectivityManager
                            )
                        } catch (e: Exception) {
                            Result.failure(e)
                        }

                        if (initialResult.isSuccess) {
                            initialResult.getOrThrow()
                        } else {
                            val initialThrowable = initialResult.exceptionOrNull()
                            Timber.w(initialThrowable, "Initial stream resolution failed for $mediaId, attempting refresh and fallback")
                            val refreshed = try {
                                InnerTubeXPlayer.refreshAfterStreamRejection()
                            } catch (e: Exception) {
                                Timber.w(e, "Error refreshing extractor after stream rejection")
                                false
                            }
                            if (!refreshed) {
                                Timber.e(initialThrowable, "Failed to resolve stream for $mediaId (cipher refresh unavailable)")
                                throw PlayableFormatNotFoundException(initialThrowable)
                            }
                            InnerTubeXPlayer.playerResponseForPlayback(
                                videoId = mediaId,
                                audioQuality = app.vitune.core.data.enums.AudioQuality.LOW,
                                connectivityManager = connectivityManager
                            ).getOrElse { fallbackThrowable ->
                                Timber.e(fallbackThrowable, "Failed to resolve stream for $mediaId after fallback")
                                throw PlayableFormatNotFoundException(fallbackThrowable)
                            }
                        }
                    }

                    val format = playbackData.format
                    val uri = playbackData.streamUrl.toUri()
                    val loudnessDb = playbackData.audioConfig?.loudnessDb
                    val contentLength = format.contentLength
                    val effectiveChunk = when {
                        playbackData.requireBoundedRange && playbackData.rangeChunkSizeBytes > 0L ->
                            playbackData.rangeChunkSizeBytes
                        playbackData.useRangeChunks && playbackData.rangeChunkSizeBytes > 0L ->
                            playbackData.rangeChunkSizeBytes
                        else -> chunkLength
                    }

                    val mediaItem = runCatching {
                        runBlocking(Dispatchers.IO) { findMediaItem(mediaId) }
                    }.getOrNull()

                    if (!DataPreferences.incognitoMode) {
                        val extras = mediaItem?.mediaMetadata?.extras?.songBundle
                        if (extras?.durationText == null) {
                            format.approxDurationMs
                                ?.toLongOrNull()
                                ?.div(1000)
                                ?.let(DateUtils::formatElapsedTime)
                                ?.removePrefix("0")
                                ?.let { durationText ->
                                    extras?.durationText = durationText
                                    Database.updateDurationText(mediaId, durationText)
                                }
                        }

                        transaction {
                            runCatching {
                                mediaItem?.let(Database::insert)
                                Database.insert(
                                    Format(
                                        songId = mediaId,
                                        itag = format.itag,
                                        mimeType = format.mimeType,
                                        bitrate = format.bitrate.toLong(),
                                        loudnessDb = loudnessDb?.toFloat(),
                                        contentLength = contentLength,
                                        lastModified = format.lastModified
                                    )
                                )
                            }
                        }
                    }

                    val sanitizedStreamHeaders = playbackData.streamHeaders.filterNot {
                        it.key.equals("Range", ignoreCase = true)
                    }
                    lastStreamHeaders[mediaId] = sanitizedStreamHeaders
                    if (effectiveChunk != null) lastChunkLength[mediaId] = effectiveChunk
                    lastResolvedClient.set(mediaId to playbackData.streamClient)

                    uriCache.push(
                        key = mediaId,
                        meta = contentLength,
                        uri = uri
                    )

                    dataSpec
                        .withUri(uri)
                        .withAdditionalHeaders(sanitizedStreamHeaders)
                        .ranged(contentLength, effectiveChunk)
                }
            }

            return ResolvingDataSource.Factory(
                ConditionalCacheDataSourceFactory(
                    cacheDataSourceFactory = cache.readOnlyWhen { readOnlyCache || PlayerPreferences.pauseCache || DataPreferences.incognitoMode }.asDataSource,
                    upstreamDataSourceFactory = ResolvingDataSource.Factory(context.defaultDataSource) { upstreamSpec ->
                        if (!upstreamSpec.isLocal && upstreamSpec.uri.scheme.isNullOrEmpty()) {
                            resolveRemoteDataSpec(upstreamSpec)
                        } else {
                            upstreamSpec
                        }
                    },
                    shouldCache = { !readOnlyCache && !PlayerPreferences.pauseCache && !DataPreferences.incognitoMode && !it.isLocal }
                )
            ) { dataSpec ->
                val mediaId = dataSpec.key?.removePrefix("https://youtube.com/watch?v=")
                    ?: error("A key must be set")

                if (
                    dataSpec.isLocal || (
                        chunkLength != null && cache.isCached(
                            /* key = */
                            mediaId,
                            /* position = */
                            dataSpec.position,
                            /* length = */
                            chunkLength
                        )
                        )
                ) {
                    dataSpec
                } else {
                    resolveRemoteDataSpec(dataSpec)
                }
            }.handleRangeErrors().handleUnknownErrors { error ->
                val responseCode = error.findCause<InvalidResponseCodeException>()?.responseCode
                val isFormatNotFound = error.findCause<PlayableFormatNotFoundException>() != null
                if (responseCode != 416 && !isFormatNotFound) {
                    lastResolvedClient.getAndSet(null)?.let { (mediaId, clientName) ->
                        InnerTubeXPlayer.markStreamClientFailed(mediaId, clientName)
                        lastStreamHeaders.remove(mediaId)
                        lastChunkLength.remove(mediaId)
                    }
                }
                uriCache.clear()
                runBlocking(Dispatchers.IO) {
                    try {
                        InnerTubeXPlayer.refreshAfterStreamRejection()
                    } catch (e: Exception) {
                        Timber.w(e, "Failed to refresh cipher after unknown error")
                    }
                }
            }.retryIf<Throwable>(maxRetries = 2)
        }
    }
}
