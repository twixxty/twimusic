package app.vitune.android.ui.screens.player.video

import android.content.Context
import android.graphics.SurfaceTexture
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.os.SystemClock
import android.view.Surface
import android.view.TextureView
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.widget.FrameLayout
import androidx.annotation.OptIn
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.currentStateAsState
import androidx.lifecycle.repeatOnLifecycle
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import app.vitune.android.utils.semiBold
import app.vitune.core.ui.LocalAppearance
import com.metrolist.innertube.YouTube
import com.metrolist.innertube.models.YouTubeClient
import com.metrolist.innertube.models.response.PlayerResponse
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import timber.log.Timber
import kotlin.math.abs

private const val HardSyncMs = 1_200L
private const val SettledMs = 40L
private const val CatchUpMs = 2_500f
private const val MaxNudge = 0.12f
private const val SyncIntervalMs = 250L

private const val MinBufferMs = 10_000
private const val MaxBufferMs = 30_000
private const val BufferToStartMs = 800
private const val BufferToResumeMs = 1_500

private object TwiVideoThread {
    val handler: Handler by lazy {
        Handler(HandlerThread("TwiVideo").apply { start() }.looper)
    }
}

data class ResolvedVideoStream(
    val videoId: String,
    val url: String,
    val aspectRatio: Float,
    val height: Int,
)

/** Global state shared between the full Player and the MiniPlayer so video keeps playing when minimized. */
object TwiVideoState {
    var showVideo by mutableStateOf(false)
    var currentVideoId by mutableStateOf<String?>(null)
    var resolvedStream by mutableStateOf<ResolvedVideoStream?>(null)
    var isResolving by mutableStateOf(false)
    var activeSession by mutableStateOf<TwiVideoSession?>(null)

    val isVideoAvailable: Boolean
        get() = resolvedStream != null && resolvedStream?.videoId == currentVideoId

    val isShowingVideoNow: Boolean
        get() = showVideo && isVideoAvailable && resolvedStream != null

    fun resetForMedia(mediaId: String?) {
        if (mediaId == currentVideoId) return
        currentVideoId = mediaId
        resolvedStream = null
        showVideo = false
        isResolving = false
        activeSession?.release()
        activeSession = null
    }
}

object TwiVideoStreamResolver {
    private const val TAG = "TwiVideo"
    private val cache = object : LinkedHashMap<String, ResolvedVideoStream?>(32, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, ResolvedVideoStream?>?): Boolean = size > 40
    }

    suspend fun resolve(videoId: String): ResolvedVideoStream? = withContext(Dispatchers.IO) {
        synchronized(cache) {
            if (cache.containsKey(videoId)) return@withContext cache[videoId]
        }
        val clients = listOf(YouTubeClient.WEB_REMIX, YouTubeClient.WEB)
        var resolved: ResolvedVideoStream? = null
        for (client in clients) {
            val result = try {
                YouTube.player(videoId = videoId, client = client)
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                android.util.Log.w(TAG, "player() threw for $videoId with $client", t)
                Result.failure(t)
            }
            val response = result.getOrNull()
            if (response == null) {
                android.util.Log.w(TAG, "player() failed for $videoId client=$client err=${result.exceptionOrNull()?.message}")
                continue
            }
            val streaming = response.streamingData
            val prog = streaming?.formats.orEmpty()
            val adap = streaming?.adaptiveFormats.orEmpty().filter { it.mimeType.startsWith("video/", ignoreCase = true) }
            android.util.Log.d(
                TAG,
                "videoId=$videoId client=$client type=${response.videoDetails?.musicVideoType} " +
                    "prog=${prog.size}(url=${prog.count { !it.url.isNullOrBlank() }},cipher=${prog.count { !it.signatureCipher.isNullOrBlank() || !it.cipher.isNullOrBlank() }}) " +
                    "adapVideo=${adap.size}(url=${adap.count { !it.url.isNullOrBlank() }},cipher=${adap.count { !it.signatureCipher.isNullOrBlank() || !it.cipher.isNullOrBlank() }})"
            )
            resolved = pickBestVideoStream(videoId, response)
            if (resolved != null) {
                android.util.Log.d(TAG, "Resolved video stream for $videoId height=${resolved.height} ratio=${resolved.aspectRatio}")
                break
            }
        }
        synchronized(cache) {
            cache[videoId] = resolved
        }
        resolved
    }

    private fun pickBestVideoStream(videoId: String, response: PlayerResponse): ResolvedVideoStream? {
        val streaming = response.streamingData ?: return null
        val videoType = response.videoDetails?.musicVideoType
        val isAtv = videoType.equals("MUSIC_VIDEO_TYPE_ATV", ignoreCase = true)

        val candidates = mutableListOf<PlayerResponse.StreamingData.Format>()
        streaming.formats.orEmpty().forEach { fmt ->
            if (!fmt.url.isNullOrBlank() && (fmt.width ?: 0) > 0 && (fmt.height ?: 0) > 0) {
                candidates.add(fmt)
            }
        }
        if (candidates.isEmpty() && !isAtv) {
            streaming.adaptiveFormats.forEach { fmt ->
                if (
                    !fmt.url.isNullOrBlank() &&
                    fmt.mimeType.startsWith("video/", ignoreCase = true) &&
                    (fmt.width ?: 0) > 0 &&
                    (fmt.height ?: 0) > 0
                ) {
                    candidates.add(fmt)
                }
            }
        }
        if (candidates.isEmpty() || isAtv) return null

        // Prefer H.264 MP4 up to 720p for fast startup and universal hardware decoding.
        val best = candidates.sortedWith(
            compareByDescending<PlayerResponse.StreamingData.Format> { fmt ->
                fmt.mimeType.contains("mp4", ignoreCase = true) && fmt.mimeType.contains("avc1", ignoreCase = true)
            }.thenByDescending { fmt ->
                fmt.mimeType.contains("mp4", ignoreCase = true)
            }.thenByDescending { fmt ->
                val h = fmt.height ?: 0
                when {
                    h in 480..720 -> 3
                    h in 360..479 -> 2
                    h > 720 -> 1
                    else -> 0
                }
            }.thenBy { fmt ->
                abs((fmt.height ?: 720) - 720)
            }
        ).firstOrNull() ?: return null

        val url = best.url ?: return null
        val w = (best.width ?: 16).coerceAtLeast(1)
        val h = (best.height ?: 9).coerceAtLeast(1)
        val ratio = (w.toFloat() / h.toFloat()).coerceIn(0.4f, 3.0f)
        return ResolvedVideoStream(
            videoId = videoId,
            url = url,
            aspectRatio = ratio,
            height = h
        )
    }
}

/**
 * Lightweight muted ExoPlayer running on a dedicated HandlerThread, kept in sync with the main audio player.
 * Supports multiple attached SurfaceTextures (full player + miniplayer) so the video keeps playing seamlessly
 * when minimizing the player.
 */
@Stable
class TwiVideoSession(context: Context, val videoId: String) {
    var hasFrame by mutableStateOf(false)
        private set
    var isBuffering by mutableStateOf(false)
        private set
    var aspectRatio by mutableFloatStateOf(16f / 9f)
        private set

    private val appContext = context.applicationContext
    private val handler = TwiVideoThread.handler
    private val main = Handler(Looper.getMainLooper())

    private var player: ExoPlayer? = null
    private var loadedUrl: String? = null
    private val textures = ArrayList<SurfaceTexture>()
    private val surfaces = HashMap<SurfaceTexture, Surface>()
    private var owner: SurfaceTexture? = null
    private var currentSpeed = 1f
    private var released = false

    private val listener = object : Player.Listener {
        override fun onPlaybackStateChanged(playbackState: Int) {
            val buffering = playbackState == Player.STATE_BUFFERING
            main.post { isBuffering = buffering }
        }

        override fun onRenderedFirstFrame() {
            main.post { hasFrame = true }
        }

        override fun onVideoSizeChanged(videoSize: VideoSize) {
            if (videoSize.width <= 0 || videoSize.height <= 0) return
            val ratio = (videoSize.width * videoSize.pixelWidthHeightRatio / videoSize.height)
                .coerceIn(0.4f, 3.0f)
            main.post { aspectRatio = ratio }
        }

        override fun onPlayerError(error: PlaybackException) {
            android.util.Log.e(
                "TwiVideo",
                "Video playback error for $videoId code=${error.errorCodeName} msg=${error.message}",
                error
            )
            main.post {
                isBuffering = false
                hasFrame = false
            }
        }
    }

    @OptIn(UnstableApi::class)
    private fun buildPlayer(): ExoPlayer {
        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(MinBufferMs, MaxBufferMs, BufferToStartMs, BufferToResumeMs)
            .build()
        val renderers = DefaultRenderersFactory(appContext)
            .setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_OFF)
        val okHttp = okhttp3.OkHttpClient.Builder().build()
        val dataSourceFactory = androidx.media3.datasource.okhttp.OkHttpDataSource.Factory(okHttp)
            .setUserAgent("Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Mobile Safari/537.36")
            .setDefaultRequestProperties(
                mapOf(
                    "Origin" to "https://www.youtube.com",
                    "Referer" to "https://www.youtube.com/"
                )
            )
        val mediaSourceFactory = androidx.media3.exoplayer.source.DefaultMediaSourceFactory(dataSourceFactory)
        return ExoPlayer.Builder(appContext, renderers)
            .setMediaSourceFactory(mediaSourceFactory)
            .setLoadControl(loadControl)
            .setLooper(handler.looper)
            .build()
            .apply {
                volume = 0f
                videoScalingMode = C.VIDEO_SCALING_MODE_SCALE_TO_FIT
                repeatMode = Player.REPEAT_MODE_OFF
                addListener(listener)
                owner?.let { tex -> surfaces[tex]?.let { setVideoSurface(it) } }
            }
    }

    fun load(stream: ResolvedVideoStream, startMs: Long) {
        if (loadedUrl == stream.url) return
        loadedUrl = stream.url
        aspectRatio = stream.aspectRatio
        handler.post {
            if (released) return@post
            val p = player ?: buildPlayer().also { player = it }
            p.setMediaItem(MediaItem.fromUri(stream.url), startMs.coerceAtLeast(0L))
            p.prepare()
        }
    }

    fun sync(targetMs: Long?, songSpeed: Float, playing: Boolean) {
        val sampledAt = SystemClock.elapsedRealtime()
        handler.post {
            if (released) return@post
            val p = player ?: return@post
            if (!playing) {
                if (p.playWhenReady) p.playWhenReady = false
                return@post
            }
            if (targetMs != null) {
                val elapsed = (SystemClock.elapsedRealtime() - sampledAt).coerceIn(0L, 1000L)
                val expected = targetMs + (elapsed * songSpeed).toLong()
                val drift = expected - p.currentPosition
                val desiredSpeed = when {
                    abs(drift) > HardSyncMs -> {
                        p.seekTo(expected.coerceAtLeast(0L))
                        songSpeed
                    }
                    abs(drift) <= SettledMs -> songSpeed
                    else -> {
                        val nudge = (drift / CatchUpMs).coerceIn(-MaxNudge, MaxNudge)
                        (songSpeed * (1f + nudge)).coerceIn(0.5f, 2f)
                    }
                }
                if (abs(desiredSpeed - currentSpeed) > 0.01f) {
                    currentSpeed = desiredSpeed
                    p.setPlaybackSpeed(desiredSpeed)
                }
            }
            if (!p.playWhenReady) p.playWhenReady = true
        }
    }

    fun attach(texture: SurfaceTexture) = handler.post {
        if (released || texture in textures) return@post
        textures.add(texture)
        surfaces[texture] = Surface(texture)
        showOn(texture)
    }

    fun detach(texture: SurfaceTexture, onFreed: () -> Unit) = handler.post {
        textures.remove(texture)
        val surface = surfaces.remove(texture)
        if (owner === texture) {
            val next = textures.lastOrNull()
            if (next != null) {
                showOn(next)
            } else {
                surface?.let { player?.clearVideoSurface(it) }
                owner = null
            }
        }
        surface?.release()
        main.post(onFreed)
    }

    private fun showOn(texture: SurfaceTexture) {
        val surface = surfaces[texture] ?: return
        owner = texture
        player?.setVideoSurface(surface)
    }

    fun release() = handler.post {
        if (released) return@post
        released = true
        player?.removeListener(listener)
        player?.release()
        player = null
        surfaces.values.forEach { it.release() }
        surfaces.clear()
        textures.clear()
        owner = null
    }
}

/**
 * Resolves whether the given [mediaId] has a playable YouTube video stream and keeps
 * [TwiVideoState.activeSession] synced with the audio player when Video mode is enabled.
 */
@Composable
fun TwiVideoController(
    mediaId: String?,
    positionMs: () -> Long,
    isPlaying: Boolean,
    playbackSpeed: Float,
) {
    val context = LocalContext.current
    val lifecycle by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    val lifecycleOwner = LocalLifecycleOwner.current
    val latestPosition by rememberUpdatedState(positionMs)
    val latestPlaying by rememberUpdatedState(isPlaying)
    val latestSpeed by rememberUpdatedState(playbackSpeed)

    LaunchedEffect(mediaId) {
        TwiVideoState.resetForMedia(mediaId)
        if (mediaId.isNullOrBlank()) return@LaunchedEffect
        TwiVideoState.isResolving = true
        val stream = TwiVideoStreamResolver.resolve(mediaId)
        if (TwiVideoState.currentVideoId == mediaId) {
            TwiVideoState.resolvedStream = stream
            TwiVideoState.isResolving = false
        }
    }

    val activeStream = TwiVideoState.resolvedStream
    val shouldRun = TwiVideoState.showVideo && activeStream != null && activeStream.videoId == mediaId

    LaunchedEffect(shouldRun, activeStream?.url) {
        if (!shouldRun || activeStream == null) {
            TwiVideoState.activeSession?.sync(null, 1f, false)
            return@LaunchedEffect
        }
        val session = TwiVideoState.activeSession?.takeIf { it.videoId == activeStream.videoId }
            ?: TwiVideoSession(context, activeStream.videoId).also {
                TwiVideoState.activeSession?.release()
                TwiVideoState.activeSession = it
            }
        session.load(activeStream, latestPosition())
    }

    val running = shouldRun && latestPlaying && lifecycle.isAtLeast(Lifecycle.State.STARTED)

    LaunchedEffect(TwiVideoState.activeSession, running) {
        if (!running) TwiVideoState.activeSession?.sync(null, 1f, false)
    }

    LaunchedEffect(TwiVideoState.activeSession, lifecycleOwner, shouldRun) {
        if (!shouldRun) return@LaunchedEffect
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (isActive) {
                val session = TwiVideoState.activeSession
                val active = TwiVideoState.showVideo && latestPlaying &&
                    lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)
                if (session != null) {
                    session.sync(latestPosition(), latestSpeed, active)
                }
                if (!active) {
                    snapshotFlow { TwiVideoState.showVideo && latestPlaying }.first { it }
                    continue
                }
                delay(SyncIntervalMs)
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            // Keep session alive across config/composition churn unless media changes.
        }
    }
}

@Composable
fun TwiVideoSurface(
    session: TwiVideoSession,
    modifier: Modifier = Modifier,
    cropToFill: Boolean = false,
    showLoader: Boolean = true,
) {
    val context = LocalContext.current
    val alpha by animateFloatAsState(
        targetValue = if (session.hasFrame) 1f else 0f,
        animationSpec = tween(durationMillis = 280, easing = FastOutSlowInEasing),
        label = "twiVideoFade"
    )
    val surfaceModifier = if (cropToFill) {
        modifier.fillMaxSize()
    } else {
        modifier.aspectRatio(session.aspectRatio.coerceIn(0.4f, 3.0f))
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = surfaceModifier.background(Color.Black)
    ) {
        AndroidView(
            factory = { ctx ->
                TextureView(ctx).apply {
                    layoutParams = FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT)
                    surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                        override fun onSurfaceTextureAvailable(surface: SurfaceTexture, width: Int, height: Int) {
                            session.attach(surface)
                        }

                        override fun onSurfaceTextureSizeChanged(surface: SurfaceTexture, width: Int, height: Int) = Unit

                        override fun onSurfaceTextureDestroyed(surface: SurfaceTexture): Boolean {
                            session.detach(surface) {
                                runCatching { surface.release() }
                            }
                            return false
                        }

                        override fun onSurfaceTextureUpdated(surface: SurfaceTexture) = Unit
                    }
                }
            },
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { this.alpha = alpha }
        )

        if (showLoader && (!session.hasFrame || session.isBuffering)) {
            CircularProgressIndicator(
                color = Color.White.copy(alpha = 0.85f),
                strokeWidth = 2.dp,
                modifier = Modifier.padding(8.dp)
            )
        }
    }
}

@Composable
fun SongVideoToggle(
    showVideo: Boolean,
    onSelectVideo: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    useLightInk: Boolean = false,
) {
    val (colorPalette, typography) = LocalAppearance.current
    val containerColor = if (useLightInk) Color.White.copy(alpha = 0.16f) else colorPalette.background2.copy(alpha = 0.85f)
    val activePillColor = if (useLightInk) Color.White else colorPalette.accent
    val activeTextColor = if (useLightInk) Color(0xFF141418) else colorPalette.onAccent
    val inactiveTextColor = if (useLightInk) Color.White.copy(alpha = 0.85f) else colorPalette.textSecondary

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        modifier = modifier
            .clip(CircleShape)
            .background(containerColor)
            .padding(3.dp)
    ) {
        val songBg by animateColorAsState(
            targetValue = if (!showVideo) activePillColor else Color.Transparent,
            animationSpec = tween(220, easing = FastOutSlowInEasing),
            label = "songToggleBg"
        )
        val songFg by animateColorAsState(
            targetValue = if (!showVideo) activeTextColor else inactiveTextColor,
            animationSpec = tween(220, easing = FastOutSlowInEasing),
            label = "songToggleFg"
        )
        val videoBg by animateColorAsState(
            targetValue = if (showVideo) activePillColor else Color.Transparent,
            animationSpec = tween(220, easing = FastOutSlowInEasing),
            label = "videoToggleBg"
        )
        val videoFg by animateColorAsState(
            targetValue = if (showVideo) activeTextColor else inactiveTextColor,
            animationSpec = tween(220, easing = FastOutSlowInEasing),
            label = "videoToggleFg"
        )

        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .clip(CircleShape)
                .background(songBg)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = { onSelectVideo(false) }
                )
                .padding(horizontal = 16.dp, vertical = 6.dp)
        ) {
            BasicText(
                text = "Song",
                style = typography.xs.semiBold.copy(color = songFg)
            )
        }

        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .clip(CircleShape)
                .background(videoBg)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = { onSelectVideo(true) }
                )
                .padding(horizontal = 16.dp, vertical = 6.dp)
        ) {
            BasicText(
                text = "Video",
                style = typography.xs.semiBold.copy(color = videoFg)
            )
        }
    }
}
