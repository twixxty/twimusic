package app.vitune.android.canvas

import android.graphics.SurfaceTexture
import android.os.SystemClock
import android.view.Gravity
import android.view.TextureView
import android.view.ViewGroup
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.widget.FrameLayout
import androidx.annotation.OptIn
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.Player
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import app.vitune.android.BuildConfig
import app.vitune.android.utils.TrackRecomposition
import kotlinx.coroutines.delay
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import androidx.media3.ui.AspectRatioFrameLayout

private class CanvasFrameSampler(
    private val intervalMs: Long = 60L,
    private val maxSide: Int = 88
) {
    private var lastSampleMs: Long? = null

    fun reset() {
        lastSampleMs = null
    }

    fun sampleSize(nowMs: Long, width: Int, height: Int): Pair<Int, Int>? {
        if (width <= 0 || height <= 0) return null
        if (lastSampleMs?.let { nowMs - it < intervalMs } == true) return null
        lastSampleMs = nowMs
        val longestSide = maxOf(width, height)
        val sampleSide = minOf(maxSide, longestSide).toLong()
        return (sampleSide * width / longestSide).toInt().coerceAtLeast(1) to
            (sampleSide * height / longestSide).toInt().coerceAtLeast(1)
    }
}

internal data class CanvasBleedSpec(
    val seamFraction: Float = 1f,
    val blurStartFraction: Float = 0.70f,
    val toneStartFraction: Float = 0.90f,
    val grainAlpha: Float = 0.0117f,
    val forcedVideoAspect: Float = 0f,
    val horizontal: Boolean = false,
)

internal val LocalCanvasBleedSpec = androidx.compose.runtime.compositionLocalOf<(() -> CanvasBleedSpec)?> { null }

@OptIn(UnstableApi::class)
@Composable
fun BackgroundVideoView(
    videoUrl: String,
    isPlaying: Boolean,
    modifier: Modifier = Modifier,
    resizeMode: Int = AspectRatioFrameLayout.RESIZE_MODE_ZOOM,
    fadeInDurationMillis: Int = 800,
    useSurfaceView: Boolean = false,
    surfaceVisible: Boolean = true,
    onVideoSizeChanged: (width: Int, height: Int) -> Unit = { _, _ -> },
    onVideoReady: (Boolean) -> Unit = {},
    onError: () -> Unit = {},
    onFrame: ((ImageBitmap?) -> Unit)? = null,
    onPositionUpdate: ((positionMs: Long, durationMs: Long) -> Unit)? = null,
    frameSampleIntervalMs: Long = 33L,
    enableLiveFrameSampling: Boolean = true,
    allowPixelCopyFallback: Boolean = true,
    // Longest side the player may decode (caps the variant picked from an adaptive stream).
    maxVideoSide: Int = 1920,
    fadeOutPause: Boolean = true
) {
    if (videoUrl.isBlank()) return

    if (BuildConfig.DEBUG) {
        TrackRecomposition("BackgroundVideoView")
    }

    val bleedSpecProvider = LocalCanvasBleedSpec.current
    val useGlBleed = !useSurfaceView && bleedSpecProvider != null

    val context = LocalContext.current
    var isVideoReady by remember(videoUrl) { mutableStateOf(false) }
    var videoAspectRatio by remember(videoUrl) { mutableFloatStateOf(1f) }
    var resumeSurfaceKey by remember(videoUrl) { mutableIntStateOf(0) }
    var surfaceLostRetries by remember(videoUrl) { mutableIntStateOf(0) }
    val latestOnFrame by rememberUpdatedState(onFrame)
    val latestOnPositionUpdate by rememberUpdatedState(onPositionUpdate)
    val latestIsVideoReady by rememberUpdatedState(isVideoReady)
    val latestSampleEnabled by rememberUpdatedState(enableLiveFrameSampling)
    val frameSampler = remember(frameSampleIntervalMs) {
        CanvasFrameSampler(intervalMs = frameSampleIntervalMs)
    }
    var textureRef by remember { mutableStateOf<TextureView?>(null) }
    var canvasCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }
    val textureFingerprintState = remember(videoUrl) { longArrayOf(0L, 0L) }
    val pixelCopyThread = remember(useGlBleed) {
        if (useGlBleed) null else android.os.HandlerThread("CanvasBleedCopy").apply { start() }
    }
    val pixelCopyHandler = remember(pixelCopyThread) {
        pixelCopyThread?.let { android.os.Handler(it.looper) }
    }
    DisposableEffect(pixelCopyThread) {
        onDispose { pixelCopyThread?.quitSafely() }
    }

    val trackSelector = remember {
        DefaultTrackSelector(context).apply {
            parameters = buildUponParameters()
                .setMaxVideoSize(maxVideoSide, maxVideoSide)
                .setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, true)
                .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
                .build()
        }
    }

    LaunchedEffect(maxVideoSide) {
        trackSelector.parameters = trackSelector.buildUponParameters()
            .setMaxVideoSize(maxVideoSide, maxVideoSide)
            .build()
    }

    val isHls = remember(videoUrl) { videoUrl.contains("m3u8", ignoreCase = true) }

    val exoPlayer = remember(isHls) {
        val httpDataSourceFactory = DefaultHttpDataSource.Factory()
            .setUserAgent("Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36")
            .setAllowCrossProtocolRedirects(true)
            .setConnectTimeoutMs(8000)
            .setReadTimeoutMs(8000)
        val dataSourceFactory = if (isHls) {
            DefaultDataSource.Factory(context.applicationContext, httpDataSourceFactory)
        } else {
            CanvasVideoCache.dataSourceFactory(context, httpDataSourceFactory)
        }
        val mediaSourceFactory = DefaultMediaSourceFactory(context.applicationContext)
            .setDataSourceFactory(dataSourceFactory)

        ExoPlayer.Builder(context.applicationContext)
            .setMediaSourceFactory(mediaSourceFactory)
            .setTrackSelector(trackSelector)
            .setLoadControl(
                DefaultLoadControl.Builder()
                    .setTargetBufferBytes(8 * 1024 * 1024)
                    .build()
            )
            .build().apply {
                repeatMode = Player.REPEAT_MODE_ONE
                volume = 0f
                videoScalingMode = C.VIDEO_SCALING_MODE_SCALE_TO_FIT
                playWhenReady = isPlaying
            }
    }

    LaunchedEffect(exoPlayer, isPlaying, isVideoReady, useGlBleed) {
        if (useGlBleed || !isVideoReady) return@LaunchedEffect
        val dur = exoPlayer.duration.takeIf { it > 0L } ?: 5000L
        latestOnPositionUpdate?.invoke(exoPlayer.currentPosition, dur)
        while (isPlaying) {
            delay(16L)
            val liveDur = exoPlayer.duration.takeIf { it > 0L } ?: 5000L
            latestOnPositionUpdate?.invoke(exoPlayer.currentPosition, liveDur)
        }
    }

    // Fallback for devices (e.g. MediaTek/ColorOS) or HLS streams where TextureView.getBitmap()
    // delivers only frame 0 while SurfaceFlinger renders hardware frames directly to the Window.
    LaunchedEffect(
        videoUrl,
        isVideoReady,
        isPlaying,
        enableLiveFrameSampling,
        allowPixelCopyFallback,
        useSurfaceView,
        useGlBleed,
        frameSampleIntervalMs
    ) {
        if (useGlBleed || android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.O) return@LaunchedEffect
        if (useSurfaceView || !isVideoReady || !isPlaying || !enableLiveFrameSampling || !allowPixelCopyFallback) {
            return@LaunchedEffect
        }
        val handler = pixelCopyHandler ?: return@LaunchedEffect
        if (latestOnFrame == null) return@LaunchedEffect
        delay(350L)
        val window = context.findHostWindow() ?: return@LaunchedEffect
        val stepMs = frameSampleIntervalMs.coerceAtLeast(33L)
        while (isPlaying && isVideoReady && latestSampleEnabled) {
            val cb = latestOnFrame
            if (cb != null && SystemClock.uptimeMillis() - textureFingerprintState[1] >= 350L) {
                val bmp = captureVideoBandPixelCopy(
                    window = window,
                    coords = canvasCoords,
                    handler = handler
                )
                if (bmp != null && bmp.hasVisiblePixels()) {
                    val liveDur = exoPlayer.duration.takeIf { it > 0L } ?: 5000L
                    latestOnPositionUpdate?.invoke(exoPlayer.currentPosition, liveDur)
                    cb(bmp.asImageBitmap())
                }
            }
            delay(stepMs)
        }
    }

    DisposableEffect(exoPlayer) {
        val listener = object : Player.Listener {
            override fun onVideoSizeChanged(videoSize: VideoSize) {
                if (videoSize.width > 0 && videoSize.height > 0) {
                    videoAspectRatio =
                        (videoSize.width * videoSize.pixelWidthHeightRatio) / videoSize.height.toFloat()
                    onVideoSizeChanged(videoSize.width, videoSize.height)
                }
            }
            override fun onRenderedFirstFrame() {
                surfaceLostRetries = 0
                isVideoReady = true
                onVideoReady(true)
            }
            override fun onPlayerError(error: PlaybackException) {
                isVideoReady = false
                frameSampler.reset()
                latestOnFrame?.invoke(null)
                onVideoReady(false)
                onError()
            }
        }
        exoPlayer.addListener(listener)
        onDispose {
            exoPlayer.removeListener(listener)
        }
    }

    LaunchedEffect(videoUrl) {
        isVideoReady = false
        frameSampler.reset()
        latestOnFrame?.invoke(null)
        onVideoReady(false)
        val mediaItem = MediaItem.Builder()
            .setUri(videoUrl)
            .setMimeType(if (isHls) MimeTypes.APPLICATION_M3U8 else MimeTypes.VIDEO_MP4)
            .build()
        exoPlayer.setMediaItem(mediaItem)
        exoPlayer.prepare()
    }

    // The first frame is rendered before the ready flag flips, and a paused player draws nothing
    // after it, so the texture callback alone can miss it. Grab it explicitly once ready.
    LaunchedEffect(videoUrl, isVideoReady, textureRef, useGlBleed) {
        if (useGlBleed || !isVideoReady || latestOnFrame == null) return@LaunchedEffect
        val view = textureRef ?: return@LaunchedEffect
        repeat(16) {
            delay(150L)
            val w = view.width
            val h = view.height
            if (w > 0 && h > 0) {
                val side = 256
                val longest = maxOf(w, h)
                val bitmap = runCatching {
                    view.getBitmap(
                        (side * w / longest).coerceAtLeast(1),
                        (side * h / longest).coerceAtLeast(1)
                    )
                }.getOrNull()
                if (bitmap != null && bitmap.hasVisiblePixels()) {
                    latestOnFrame?.invoke(bitmap.asImageBitmap())
                    return@LaunchedEffect
                }
            }
        }
    }

    LaunchedEffect(isPlaying, fadeOutPause) {
        if (isPlaying) {
            exoPlayer.playbackParameters = PlaybackParameters(1f)
            exoPlayer.playWhenReady = true
        } else if (!fadeOutPause) {
            exoPlayer.playWhenReady = false
            exoPlayer.playbackParameters = PlaybackParameters(1f)
        } else {
            val steps = 8
            val durationMs = 250L
            val stepDelay = durationMs / steps
            for (i in 1..steps) {
                delay(stepDelay)
                val factor = 1f - (i.toFloat() / steps)
                if (factor > 0.05f) {
                    exoPlayer.playbackParameters = PlaybackParameters(factor)
                }
            }
            exoPlayer.playWhenReady = false
            exoPlayer.playbackParameters = PlaybackParameters(1f)
        }
    }

    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, exoPlayer, videoUrl) {
        var wasStopped = false
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            when (event) {
                androidx.lifecycle.Lifecycle.Event.ON_STOP -> {
                    wasStopped = true
                }
                androidx.lifecycle.Lifecycle.Event.ON_START,
                androidx.lifecycle.Lifecycle.Event.ON_RESUME -> {
                    if (wasStopped) {
                        wasStopped = false
                        // After ON_STOP destroys the Activity's HardwareRenderer layers, Android may reuse
                        // the existing TextureView SurfaceTexture (createNewSurface:false) with a blank
                        // layer while paused. Show the static cover immediately and rebuild the TextureView
                        // surface (keeping ExoPlayer alive) until a real new frame renders.
                        isVideoReady = false
                        frameSampler.reset()
                        latestOnFrame?.invoke(null)
                        onVideoReady(false)
                        val needsPrepare =
                            exoPlayer.playbackState == Player.STATE_IDLE || exoPlayer.playerError != null
                        if (needsPrepare && videoUrl.isNotBlank()) {
                            val resumePos = exoPlayer.currentPosition.coerceAtLeast(0L)
                            val mediaItem = MediaItem.Builder()
                                .setUri(videoUrl)
                                .setMimeType(if (isHls) MimeTypes.APPLICATION_M3U8 else MimeTypes.VIDEO_MP4)
                                .build()
                            exoPlayer.setMediaItem(mediaItem)
                            if (resumePos > 0L) exoPlayer.seekTo(resumePos)
                            exoPlayer.prepare()
                        }
                        if (!useSurfaceView) {
                            resumeSurfaceKey++
                        } else {
                            exoPlayer.kickPausedFrame()
                        }
                    }
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    DisposableEffect(exoPlayer) {
        onDispose {
            latestOnFrame?.invoke(null)
            exoPlayer.release()
        }
    }

    val alpha by animateFloatAsState(
        targetValue = if (isVideoReady) 1f else 0f,
        animationSpec = if (fadeInDurationMillis > 0) tween(fadeInDurationMillis) else snap(),
        label = "canvasVideoAlpha"
    )

    if (useSurfaceView) {
        val showSurface = surfaceVisible && isVideoReady
        key(exoPlayer) {
            AndroidView(
                factory = { viewContext ->
                    AspectRatioFrameLayout(viewContext).apply {
                        this.resizeMode = resizeMode
                        setBackgroundColor(android.graphics.Color.TRANSPARENT)
                        isEnabled = false
                        isClickable = false
                        isFocusable = false

                        val surfaceView = android.view.SurfaceView(viewContext).apply {
                            visibility = if (showSurface) android.view.View.VISIBLE else android.view.View.INVISIBLE
                        }
                        addView(
                            surfaceView,
                            FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT, Gravity.CENTER)
                        )
                        exoPlayer.setVideoSurfaceView(surfaceView)
                    }
                },
                update = { layout ->
                    if (layout.resizeMode != resizeMode) {
                        layout.resizeMode = resizeMode
                    }
                    layout.setAspectRatio(videoAspectRatio)
                    val child = layout.getChildAt(0)
                    if (child != null) {
                        val targetVis = if (showSurface) android.view.View.VISIBLE else android.view.View.INVISIBLE
                        if (child.visibility != targetVis) {
                            child.visibility = targetVis
                        }
                    }
                },
                modifier = modifier.clipToBounds()
            )
        }
    } else if (useGlBleed) {
        key(exoPlayer, resumeSurfaceKey) {
            val glRenderer = remember(exoPlayer, resumeSurfaceKey) {
                CanvasBleedGlRenderer(
                    onVideoSurfaceReady = { surface ->
                        runCatching {
                            exoPlayer.setVideoSurface(surface)
                            exoPlayer.kickPausedFrame()
                        }
                    },
                    onVideoSurfaceDestroyed = { surface -> runCatching { exoPlayer.clearVideoSurface(surface) } },
                    onSurfaceLost = {
                        if (surfaceLostRetries < 3) {
                            surfaceLostRetries++
                            isVideoReady = false
                            onVideoReady(false)
                            resumeSurfaceKey++
                        }
                    },
                )
            }
            AndroidView(
                factory = { viewContext ->
                    TextureView(viewContext).apply {
                        isOpaque = false
                        isEnabled = false
                        isClickable = false
                        isFocusable = false
                        surfaceTextureListener = glRenderer
                    }
                },
                modifier = modifier
                    .drawWithContent {
                        val spec = bleedSpecProvider?.invoke()
                        if (spec != null) {
                            glRenderer.updateParams(
                                videoAspectRatio = if (spec.forcedVideoAspect > 0f) spec.forcedVideoAspect else videoAspectRatio,
                                seam = spec.seamFraction,
                                blurStart = spec.blurStartFraction,
                                toneStart = spec.toneStartFraction,
                                grain = spec.grainAlpha,
                                horizontal = spec.horizontal,
                            )
                        }
                        drawContent()
                    }
                    .clipToBounds()
                    .graphicsLayer { this.alpha = alpha }
            )
        }
    } else {
        key(exoPlayer, resumeSurfaceKey) {
            AndroidView(
                factory = { viewContext ->
                    AspectRatioFrameLayout(viewContext).apply {
                        this.resizeMode = resizeMode
                        setBackgroundColor(android.graphics.Color.TRANSPARENT)
                        isEnabled = false
                        isClickable = false
                        isFocusable = false

                        val textureView = TextureView(viewContext).apply {
                            isOpaque = false
                            surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                                override fun onSurfaceTextureAvailable(surface: SurfaceTexture, width: Int, height: Int) {
                                    exoPlayer.setVideoTextureView(this@apply)
                                    exoPlayer.kickPausedFrame()
                                }
                                override fun onSurfaceTextureSizeChanged(surface: SurfaceTexture, width: Int, height: Int) {}
                                override fun onSurfaceTextureDestroyed(surface: SurfaceTexture): Boolean {
                                    frameSampler.reset()
                                    latestOnFrame?.invoke(null)
                                    exoPlayer.clearVideoTextureView(this@apply)
                                    return true
                                }
                                override fun onSurfaceTextureUpdated(surface: SurfaceTexture) {
                                    if (!latestSampleEnabled) return
                                    val callback = latestOnFrame ?: return
                                    if (!latestIsVideoReady) return
                                    val sample = frameSampler.sampleSize(
                                        nowMs = SystemClock.uptimeMillis(),
                                        width = this@apply.width,
                                        height = this@apply.height
                                    ) ?: return
                                    val sampledBitmap = runCatching {
                                        this@apply.getBitmap(sample.first, sample.second)
                                    }.getOrNull()
                                    if (sampledBitmap != null && sampledBitmap.hasVisiblePixels()) {
                                        val fp = sampledBitmap.frameFingerprint()
                                        if (fp != textureFingerprintState[0]) {
                                            textureFingerprintState[0] = fp
                                            textureFingerprintState[1] = SystemClock.uptimeMillis()
                                        }
                                        val liveDur = exoPlayer.duration.takeIf { it > 0L } ?: 5000L
                                        latestOnPositionUpdate?.invoke(exoPlayer.currentPosition, liveDur)
                                        callback(sampledBitmap.asImageBitmap())
                                    }
                                }
                            }
                        }
                        addView(
                            textureView,
                            FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT, Gravity.CENTER)
                        )
                        exoPlayer.setVideoTextureView(textureView)
                        textureRef = textureView
                    }
                },
                update = { layout ->
                    if (layout.resizeMode != resizeMode) {
                        layout.resizeMode = resizeMode
                    }
                    layout.setAspectRatio(videoAspectRatio)
                },
                modifier = modifier
                    .onGloballyPositioned { canvasCoords = it }
                    .clipToBounds()
                    .graphicsLayer { this.alpha = alpha }
            )
        }
    }
}

/** Forces a paused READY ExoPlayer (notably MediaTek decoders) to render a frame onto a newly attached surface. */
private fun ExoPlayer.kickPausedFrame() {
    if (playbackState == Player.STATE_IDLE || playerError != null) {
        prepare()
    } else if (playbackState == Player.STATE_READY && !isPlaying) {
        val pos = currentPosition.coerceAtLeast(0L)
        val dur = duration
        val nudge = when {
            pos > 0L -> pos - 1L
            dur > 1L -> 1L
            else -> 0L
        }
        seekTo(nudge)
    }
}

private tailrec fun android.content.Context.findHostWindow(): android.view.Window? = when (this) {
    is android.app.Activity -> window
    is android.content.ContextWrapper -> baseContext.findHostWindow()
    else -> null
}

private suspend fun captureVideoBandPixelCopy(
    window: android.view.Window,
    coords: LayoutCoordinates?,
    handler: android.os.Handler
): android.graphics.Bitmap? {
    if (android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.O) return null
    val c = coords?.takeIf { it.isAttached } ?: return null
    val decorW = window.decorView.width
    val decorH = window.decorView.height
    if (decorW <= 8 || decorH <= 8) return null
    val b = c.boundsInWindow()
    val fullW = (b.right - b.left).toInt()
    val fullH = (b.bottom - b.top).toInt()
    if (fullW < 40 || fullH < 40) return null

    val left = b.left.toInt().coerceIn(0, (decorW - 4).coerceAtLeast(0))
    val right = b.right.toInt().coerceIn(left + 4, decorW)
    // Sample middle band so top status icons and bottom fade overlays never enter the bleed.
    val bandTop = (b.top + fullH * 0.14f).toInt().coerceIn(0, (decorH - 4).coerceAtLeast(0))
    val bandBottom = (b.top + fullH * 0.78f).toInt().coerceIn(bandTop + 4, decorH)
    val rw = right - left
    val rh = bandBottom - bandTop
    if (rw < 8 || rh < 8) return null

    val scale = minOf(1f, 88f / maxOf(rw, rh).toFloat())
    val tw = (rw * scale).toInt().coerceAtLeast(2)
    val th = (rh * scale).toInt().coerceAtLeast(2)
    val dest = android.graphics.Bitmap.createBitmap(tw, th, android.graphics.Bitmap.Config.ARGB_8888)
    val srcRect = android.graphics.Rect(left, bandTop, right, bandBottom)
    return kotlinx.coroutines.withTimeoutOrNull(250L) {
        kotlinx.coroutines.suspendCancellableCoroutine { cont ->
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
                    handler
                )
            }.onFailure {
                dest.recycle()
                if (cont.isActive) cont.resumeWith(kotlin.Result.success(null))
            }
        }
    }
}

private fun android.graphics.Bitmap.frameFingerprint(): Long {
    if (width < 2 || height < 2) return 0L
    val p1 = getPixel(width / 4, height / 4).toLong()
    val p2 = getPixel(width * 3 / 4, height / 4).toLong()
    val p3 = getPixel(width / 2, height / 2).toLong()
    val p4 = getPixel(width / 4, height * 3 / 4).toLong()
    val p5 = getPixel(width * 3 / 4, height * 3 / 4).toLong()
    return p1 xor (p2 shl 7) xor (p3 shl 13) xor (p4 shl 19) xor (p5 shl 23)
}

/** False for an empty / fully transparent capture (a texture that has not drawn anything yet). */
private fun android.graphics.Bitmap.hasVisiblePixels(): Boolean {
    if (width < 1 || height < 1) return false
    var visible = 0
    val stepX = (width / 6).coerceAtLeast(1)
    val stepY = (height / 6).coerceAtLeast(1)
    var y = stepY / 2
    while (y < height) {
        var x = stepX / 2
        while (x < width) {
            if (android.graphics.Color.alpha(getPixel(x, y)) > 8) visible++
            x += stepX
        }
        y += stepY
    }
    return visible >= 4
}
