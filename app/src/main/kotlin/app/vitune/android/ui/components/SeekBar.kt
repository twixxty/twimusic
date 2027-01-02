package app.vitune.android.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateDp
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.updateTransition
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicText
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import androidx.media3.common.C
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.ui.graphics.drawscope.clipRect
import app.vitune.android.models.ui.UiMedia
import app.vitune.android.preferences.PlayerPreferences
import app.vitune.android.service.PlayerService
import app.vitune.android.utils.formatAsDuration
import app.vitune.android.utils.semiBold
import app.vitune.core.ui.LocalAppearance
import app.vitune.core.ui.LocalIsTelevision
import app.vitune.core.ui.tvFocusHighlight
import app.vitune.core.ui.utils.roundedShape
import kotlin.math.PI
import kotlin.math.sin

/**
 * `true` while the user is dragging / tapping a seek bar. The player artwork listens to this to
 * shrink the cover while the position is being changed.
 */
object PlayerScrubState {
    var isScrubbing by mutableStateOf(false)
}

// TODO: de-couple from binder

@Composable
private fun rememberIsPlayerActive(player: androidx.media3.common.Player): Boolean {
    var active by remember(player) { mutableStateOf(player.isPlaying) }
    DisposableEffect(player) {
        active = player.isPlaying
        val listener = object : androidx.media3.common.Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                active = isPlaying
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                active = player.isPlaying
            }

            override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                active = player.isPlaying
            }
        }
        player.addListener(listener)
        onDispose { player.removeListener(listener) }
    }
    return active
}

@Composable
fun SeekBar(
    binder: PlayerService.Binder,
    position: Long,
    media: UiMedia,
    modifier: Modifier = Modifier,
    color: Color = LocalAppearance.current.colorPalette.text,
    backgroundColor: Color = LocalAppearance.current.colorPalette.background2,
    shape: Shape = 8.dp.roundedShape,
    isActive: Boolean? = null,
    scrubberRadius: Dp = 6.dp,
    style: PlayerPreferences.SeekBarStyle = PlayerPreferences.seekBarStyle,
    range: ClosedRange<Long> = 0L..media.duration
) {
    val effectiveIsActive = isActive ?: rememberIsPlayerActive(binder.player)
    var scrubbingPosition by remember(media) { mutableStateOf<Long?>(null) }
    var activeDragPosition by remember(media) { mutableStateOf<Long?>(null) }
    var isDragging by remember { mutableStateOf(false) }
    var timingsHeightPx by remember { mutableIntStateOf(0) }

    val onSeekStart: (Long) -> Unit = { scrubbingPosition = it }
    val onSeek: (Long) -> Unit = { delta ->
        scrubbingPosition = if (media.duration == C.TIME_UNSET) null
        else scrubbingPosition?.let { (it + delta).coerceIn(range) }
    }
    val onSeekEnd = {
        scrubbingPosition?.let(binder.player::seekTo)
        scrubbingPosition = null
    }

    val isScrubbing = scrubbingPosition != null || activeDragPosition != null || isDragging
    DisposableEffect(isScrubbing) {
        if (isScrubbing) PlayerScrubState.isScrubbing = true
        onDispose { if (isScrubbing) PlayerScrubState.isScrubbing = false }
    }

    val timingsMode = PlayerPreferences.seekBarTimingsDisplay
    val collapseTimings = timingsMode == PlayerPreferences.SeekBarTimingsDisplay.WhileSeeking
    var revealTimings by remember(timingsMode) {
        mutableStateOf(timingsMode == PlayerPreferences.SeekBarTimingsDisplay.Always)
    }
    LaunchedEffect(isScrubbing, timingsMode) {
        when (timingsMode) {
            PlayerPreferences.SeekBarTimingsDisplay.Always -> revealTimings = true
            PlayerPreferences.SeekBarTimingsDisplay.Never -> revealTimings = false
            PlayerPreferences.SeekBarTimingsDisplay.WhileSeeking -> {
                if (isScrubbing) {
                    revealTimings = true
                } else {
                    delay(450L)
                    revealTimings = false
                }
            }
        }
    }
    val revealProgress by animateFloatAsState(
        targetValue = if (revealTimings) 1f else 0f,
        animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
        label = "seekTimingsReveal"
    )

    val isGuestLocked by binder.listenTogether.guestPlaybackLocked.collectAsState()
    val isTelevision = LocalIsTelevision.current
    var isTvFocused by remember { mutableStateOf(false) }

    val tvSeekModifier = if (isTelevision && !isGuestLocked) {
        Modifier
            .onFocusChanged { isTvFocused = it.isFocused || it.hasFocus }
            .focusable()
            .onKeyEvent { keyEvent ->
                if (keyEvent.type != KeyEventType.KeyDown) return@onKeyEvent false
                val delta = when (keyEvent.key) {
                    Key.DirectionLeft, Key.MediaRewind -> -5_000L
                    Key.DirectionRight, Key.MediaFastForward -> 5_000L
                    else -> return@onKeyEvent false
                }
                if (media.duration != C.TIME_UNSET) {
                    val target = (binder.player.currentPosition + delta).coerceIn(range)
                    binder.player.seekTo(target)
                }
                true
            }
    } else Modifier

    val effectiveScrubberRadius = if (isTelevision && isTvFocused) scrubberRadius * 1.75f else scrubberRadius
    val tvThumbScaleModifier = if (isTelevision && isTvFocused) {
        Modifier.graphicsLayer { scaleY = 1.2f }
    } else Modifier

    val innerModifier = (if (isGuestLocked) modifier else modifier
        .pointerInput(range) {
            if (range.endInclusive < range.start) return@pointerInput

            detectDrags(
                setIsDragging = { isDragging = it },
                range = range,
                onSeekStart = onSeekStart,
                onSeek = onSeek,
                onSeekEnd = onSeekEnd
            )
        }
        .pointerInput(range) {
            detectTaps(
                range = range,
                onSeekStart = onSeekStart,
                onSeekEnd = onSeekEnd
            )
        }).then(tvSeekModifier)

    val loop = binder.favouriteLoop?.takeIf {
        it.mediaId == media.id && media.duration != C.TIME_UNSET && media.duration > 0L
    }

    val shownPosition = (activeDragPosition ?: scrubbingPosition ?: position)
        .coerceIn(0L, if (media.duration != C.TIME_UNSET && media.duration > 0L) media.duration else Long.MAX_VALUE)

    Column(modifier = Modifier.fillMaxWidth()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .graphicsLayer {
                    translationY = if (collapseTimings) timingsHeightPx * 0.5f * (1f - revealProgress) else 0f
                }
        ) {
            if (loop != null) {
                LoopSeekBarBody(
                    position = scrubbingPosition ?: position,
                    duration = media.duration,
                    loopStart = loop.startMs,
                    loopEnd = loop.endMs,
                    isPlaying = effectiveIsActive,
                    enabled = !isGuestLocked,
                    color = color,
                    backgroundColor = backgroundColor,
                    squiggly = style == PlayerPreferences.SeekBarStyle.Squiggly,
                    showDuration = false,
                    onSeek = { targetMs -> binder.player.seekTo(targetMs) },
                    onDragPositionChange = { activeDragPosition = it },
                    modifier = modifier.then(tvSeekModifier).then(tvThumbScaleModifier)
                )
            } else when (style) {
                PlayerPreferences.SeekBarStyle.Standard -> {
                    StandardSeekBarBody(
                        position = scrubbingPosition ?: position,
                        duration = media.duration,
                        enabled = !isGuestLocked,
                        color = color,
                        backgroundColor = backgroundColor,
                        showDuration = false,
                        onSeek = { targetMs ->
                            if (!isGuestLocked) binder.player.seekTo(targetMs)
                        },
                        onDragPositionChange = { activeDragPosition = it },
                        modifier = modifier.then(tvSeekModifier).then(tvThumbScaleModifier)
                    )
                }

                PlayerPreferences.SeekBarStyle.Static -> {
                    ClassicSeekBarBody(
                        position = scrubbingPosition ?: position,
                        duration = media.duration,
                        poiTimestamp = binder.poiTimestamp,
                        isDragging = isDragging,
                        color = color,
                        backgroundColor = backgroundColor,
                        showDuration = false,
                        modifier = innerModifier,
                        scrubberRadius = effectiveScrubberRadius,
                        shape = shape
                    )
                }

                PlayerPreferences.SeekBarStyle.Wavy -> {
                    WavySeekBarBody(
                        position = scrubbingPosition ?: position,
                        duration = media.duration,
                        poiTimestamp = binder.poiTimestamp,
                        isDragging = isDragging,
                        color = color,
                        backgroundColor = backgroundColor,
                        modifier = innerModifier,
                        scrubberRadius = effectiveScrubberRadius,
                        shape = shape,
                        showDuration = false,
                        isActive = effectiveIsActive
                    )
                }

                PlayerPreferences.SeekBarStyle.Squiggly -> {
                    SquigglySeekBarBody(
                        position = scrubbingPosition ?: position,
                        duration = media.duration,
                        isPlaying = effectiveIsActive,
                        enabled = !isGuestLocked,
                        color = color,
                        backgroundColor = backgroundColor,
                        showDuration = false,
                        onSeek = { targetMs ->
                            if (!isGuestLocked) binder.player.seekTo(targetMs)
                        },
                        onDragPositionChange = { activeDragPosition = it },
                        modifier = modifier.then(tvSeekModifier).then(tvThumbScaleModifier)
                    )
                }

                PlayerPreferences.SeekBarStyle.TaperedWave -> {
                    TaperedWaveSeekBarBody(
                        position = scrubbingPosition ?: position,
                        duration = media.duration,
                        isPlaying = effectiveIsActive,
                        enabled = !isGuestLocked,
                        color = color,
                        backgroundColor = backgroundColor,
                        showDuration = false,
                        onSeek = { targetMs ->
                            if (!isGuestLocked) binder.player.seekTo(targetMs)
                        },
                        onDragPositionChange = { activeDragPosition = it },
                        modifier = modifier.then(tvSeekModifier).then(tvThumbScaleModifier)
                    )
                }
            }
        }

        if (timingsMode != PlayerPreferences.SeekBarTimingsDisplay.Never) {
            // Always laid out in Always/WhileSeeking so toggling seek timings never jumps controls or cover artwork.
            SeekBarTimingsRow(
                position = shownPosition,
                duration = media.duration,
                alpha = if (collapseTimings) revealProgress else 1f,
                interactive = !collapseTimings || revealProgress > 0.5f,
                modifier = Modifier.onSizeChanged { timingsHeightPx = it.height }
            )
        }
    }
}

@Composable
private fun StandardSeekBarBody(
    position: Long,
    duration: Long,
    color: Color,
    backgroundColor: Color,
    showDuration: Boolean,
    onSeek: (Long) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onDragPositionChange: ((Long?) -> Unit)? = null,
) = Column {
    var dragValue by remember { mutableStateOf<Float?>(null) }
    val safeDuration = duration.coerceAtLeast(1L).toFloat()
    val localPosition = (dragValue ?: position.toFloat()).coerceIn(0f, safeDuration)
    val inactive = inactiveTrackColor(color, backgroundColor)
    val sliderColors = SliderDefaults.colors(
        thumbColor = color,
        activeTrackColor = color,
        inactiveTrackColor = inactive,
        disabledThumbColor = color,
        disabledActiveTrackColor = color,
        disabledInactiveTrackColor = inactive
    )

    // Match Metrolist: playback progress runs left-to-right even in RTL locales.
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Slider(
            value = localPosition,
            onValueChange = {
                dragValue = it
                onDragPositionChange?.invoke(it.toLong())
                PlayerScrubState.isScrubbing = true
            },
            onValueChangeFinished = {
                PlayerScrubState.isScrubbing = false
                dragValue?.let { onSeek(it.toLong()) }
                dragValue = null
                onDragPositionChange?.invoke(null)
            },
            enabled = enabled,
            valueRange = 0f..safeDuration,
            colors = sliderColors,
            modifier = modifier.fillMaxWidth()
        )
    }

    Duration(
        position = localPosition.toLong(),
        duration = duration,
        show = showDuration
    )
}

@Composable
fun SeekBarStylePreview(
    style: PlayerPreferences.SeekBarStyle,
    modifier: Modifier = Modifier.width(72.dp),
    activeColor: Color = LocalAppearance.current.colorPalette.accent,
    backgroundColor: Color = LocalAppearance.current.colorPalette.background2,
    isPlaying: Boolean = true,
    interactive: Boolean = false,
) {
    val previewRange = 0L..10_000L
    var previewFraction by remember { mutableFloatStateOf(0.6f) }
    var previewDragging by remember { mutableStateOf(false) }
    val previewPos = (previewFraction * 10_000f).toLong().coerceIn(0L, 10_000L)

    val boxModifier = if (interactive) modifier else modifier.clearAndSetSemantics {}
    val barGestureModifier = if (interactive) {
        Modifier
            .fillMaxWidth()
            .pointerInput(Unit) {
                detectDrags(
                    setIsDragging = { previewDragging = it },
                    range = previewRange,
                    onSeekStart = { previewFraction = (it / 10_000f).coerceIn(0f, 1f) },
                    onSeek = { delta ->
                        previewFraction = (previewFraction + delta / 10_000f).coerceIn(0f, 1f)
                    },
                    onSeekEnd = { previewDragging = false }
                )
            }
            .pointerInput(Unit) {
                detectTaps(
                    range = previewRange,
                    onSeekStart = { previewFraction = (it / 10_000f).coerceIn(0f, 1f) },
                    onSeekEnd = {}
                )
            }
    } else {
        Modifier.fillMaxWidth()
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = boxModifier.height(36.dp)
    ) {
        when (style) {
            PlayerPreferences.SeekBarStyle.Standard -> {
                val inactive = inactiveTrackColor(activeColor, backgroundColor)
                val colors = SliderDefaults.colors(
                    thumbColor = activeColor,
                    activeTrackColor = activeColor,
                    inactiveTrackColor = inactive,
                    disabledThumbColor = activeColor,
                    disabledActiveTrackColor = activeColor,
                    disabledInactiveTrackColor = inactive
                )
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    Slider(
                        value = previewFraction,
                        onValueChange = { if (interactive) previewFraction = it.coerceIn(0f, 1f) },
                        enabled = interactive,
                        valueRange = 0f..1f,
                        colors = colors,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            PlayerPreferences.SeekBarStyle.Static -> {
                ClassicSeekBarBody(
                    position = previewPos,
                    duration = 10_000L,
                    poiTimestamp = null,
                    isDragging = previewDragging,
                    color = activeColor,
                    backgroundColor = backgroundColor,
                    scrubberRadius = 5.dp,
                    shape = 8.dp.roundedShape,
                    showDuration = false,
                    barHeight = PlayerPreferences.seekBarThickness.dp.coerceIn(1.dp, 6.dp),
                    modifier = barGestureModifier
                )
            }

            PlayerPreferences.SeekBarStyle.Wavy -> {
                WavySeekBarBody(
                    position = previewPos,
                    duration = 10_000L,
                    poiTimestamp = null,
                    isDragging = previewDragging,
                    color = activeColor,
                    backgroundColor = backgroundColor,
                    shape = 8.dp.roundedShape,
                    showDuration = false,
                    isActive = isPlaying,
                    scrubberRadius = 5.dp,
                    modifier = barGestureModifier
                )
            }

            PlayerPreferences.SeekBarStyle.Squiggly -> {
                SquigglySlider(
                    value = previewFraction,
                    onValueChange = { if (interactive) previewFraction = it.coerceIn(0f, 1f) },
                    enabled = interactive,
                    activeColor = activeColor,
                    inactiveColor = inactiveTrackColor(activeColor, backgroundColor),
                    isPlaying = isPlaying,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            PlayerPreferences.SeekBarStyle.TaperedWave -> {
                TaperedWaveSlider(
                    value = previewFraction,
                    onValueChange = { if (interactive) previewFraction = it.coerceIn(0f, 1f) },
                    enabled = interactive,
                    activeColor = activeColor,
                    inactiveColor = inactiveTrackColor(activeColor, backgroundColor),
                    isPlaying = isPlaying,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

@Composable
private fun SquigglySeekBarBody(
    position: Long,
    duration: Long,
    isPlaying: Boolean,
    color: Color,
    backgroundColor: Color,
    showDuration: Boolean,
    onSeek: (Long) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onDragPositionChange: ((Long?) -> Unit)? = null,
) = Column {
    // The player position ticks every 500 ms. Keying the dragged value on it (as this used to)
    // reset the thumb to live playback mid-drag, so releasing "seeked" to where the song already
    // was. The drag value is now separate and only wins while the finger is down.
    var dragValue by remember { mutableStateOf<Float?>(null) }
    val localPosition = dragValue ?: position.toFloat()

    SquigglySlider(
        value = localPosition,
        onValueChange = {
            dragValue = it
            onDragPositionChange?.invoke(it.toLong())
            PlayerScrubState.isScrubbing = true
        },
        onValueChangeFinished = {
            PlayerScrubState.isScrubbing = false
            dragValue?.let { onSeek(it.toLong()) }
            dragValue = null
            onDragPositionChange?.invoke(null)
        },
        enabled = enabled,
        valueRange = 0f..duration.toFloat().coerceAtLeast(1f),
        activeColor = color,
        inactiveColor = inactiveTrackColor(color, backgroundColor),
        isPlaying = isPlaying,
        modifier = modifier
    )

    Duration(
        position = localPosition.toLong(),
        duration = duration,
        show = showDuration
    )
}

@Composable
private fun TaperedWaveSeekBarBody(
    position: Long,
    duration: Long,
    isPlaying: Boolean,
    color: Color,
    backgroundColor: Color,
    showDuration: Boolean,
    onSeek: (Long) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onDragPositionChange: ((Long?) -> Unit)? = null,
) = Column {
    // The player position ticks every 500 ms. Keying the dragged value on it (as this used to)
    // reset the thumb to live playback mid-drag, so releasing "seeked" to where the song already
    // was. The drag value is now separate and only wins while the finger is down.
    var dragValue by remember { mutableStateOf<Float?>(null) }
    val localPosition = dragValue ?: position.toFloat()

    TaperedWaveSlider(
        value = localPosition,
        onValueChange = {
            dragValue = it
            onDragPositionChange?.invoke(it.toLong())
            PlayerScrubState.isScrubbing = true
        },
        onValueChangeFinished = {
            PlayerScrubState.isScrubbing = false
            dragValue?.let { onSeek(it.toLong()) }
            dragValue = null
            onDragPositionChange?.invoke(null)
        },
        enabled = enabled,
        valueRange = 0f..duration.toFloat().coerceAtLeast(1f),
        activeColor = color,
        inactiveColor = inactiveTrackColor(color, backgroundColor),
        isPlaying = isPlaying,
        modifier = modifier
    )

    Duration(
        position = localPosition.toLong(),
        duration = duration,
        show = showDuration
    )
}

@Composable
private fun ClassicSeekBarBody(
    position: Long,
    duration: Long,
    poiTimestamp: Long?,
    isDragging: Boolean,
    color: Color,
    backgroundColor: Color,
    scrubberRadius: Dp,
    shape: Shape,
    showDuration: Boolean,
    modifier: Modifier = Modifier,
    range: ClosedRange<Long> = 0L..duration,
    barHeight: Dp = PlayerPreferences.seekBarThickness.dp,
    scrubberColor: Color = color,
    drawSteps: Boolean = false
) = Column {
    val transition = updateTransition(
        targetState = isDragging,
        label = null
    )

    val currentBarHeight by transition.animateDp(label = "") { if (it) scrubberRadius else barHeight }
    val currentScrubberRadius by transition.animateDp(label = "") { if (it) 0.dp else scrubberRadius }

    Box(
        modifier = modifier
            .padding(horizontal = scrubberRadius)
            .drawWithContent {
                drawContent()

                val scrubberPosition =
                    if (range.endInclusive < range.start) 0f
                    else (position.toFloat() - range.start) / (range.endInclusive - range.start) * size.width

                drawCircle(
                    color = scrubberColor,
                    radius = currentScrubberRadius.toPx(),
                    center = center.copy(x = scrubberPosition)
                )

                if (poiTimestamp != null && position < poiTimestamp) drawPoi(
                    range = range,
                    position = poiTimestamp,
                    color = color
                )

                if (drawSteps) for (i in position + 1..range.endInclusive) {
                    val stepPosition =
                        (i.toFloat() - range.start) / (range.endInclusive - range.start) * size.width

                    drawCircle(
                        color = scrubberColor,
                        radius = scrubberRadius.toPx() / 2,
                        center = center.copy(x = stepPosition)
                    )
                }
            }
            .height(scrubberRadius)
    ) {
        Spacer(
            modifier = Modifier
                .height(currentBarHeight)
                .fillMaxWidth()
                .background(color = backgroundColor, shape = shape)
                .align(Alignment.Center)
        )

        Spacer(
            modifier = Modifier
                .height(currentBarHeight)
                .fillMaxWidth((position.toFloat() - range.start) / (range.endInclusive - range.start).toFloat())
                .background(color = color, shape = shape)
                .align(Alignment.CenterStart)
        )
    }

    Duration(
        position = position,
        duration = duration,
        show = showDuration
    )
}

@Composable
private fun WavySeekBarBody(
    position: Long,
    duration: Long,
    poiTimestamp: Long?,
    isDragging: Boolean,
    color: Color,
    backgroundColor: Color,
    shape: Shape,
    showDuration: Boolean,
    modifier: Modifier = Modifier,
    range: ClosedRange<Long> = 0L..duration,
    isActive: Boolean = true,
    scrubberRadius: Dp = 6.dp
) = Column {
    val transition = updateTransition(
        targetState = isDragging,
        label = null
    )

    val currentScrubberHeight by transition.animateDp(label = "") { if (it) 20.dp else 15.dp }
    val amplitudeFraction by animateFloatAsState(
        targetValue = if (isDragging || !isActive) 0f else 1f,
        animationSpec = tween(durationMillis = 200, easing = LinearEasing),
        label = "wavyAmplitude"
    )

    val rangeSpan = (range.endInclusive - range.start).coerceAtLeast(1L)
    val fraction = ((position - range.start).toFloat() / rangeSpan).coerceIn(0f, 1f)
    val phase = remember { mutableFloatStateOf(0f) }
    val view = androidx.compose.ui.platform.LocalView.current
    val density = androidx.compose.ui.platform.LocalDensity.current
    val cachedPath = remember { Path() }
    val thicknessDp = PlayerPreferences.seekBarThickness.dp
    val waveStroke = remember(density, thicknessDp) {
        Stroke(
            width = with(density) { thicknessDp.toPx() },
            cap = StrokeCap.Round
        )
    }
    LaunchedEffect(isActive, isDragging, view) {
        if (!isActive || isDragging) return@LaunchedEffect
        var lastNanos = System.nanoTime()
        while (true) {
            if (!view.isShown || SheetMotionState.isPlayerSheetMoving) {
                delay(150L)
                lastNanos = System.nanoTime()
                continue
            }
            val now = withFrameNanos { it }
            val deltaNanos = (now - lastNanos).coerceAtLeast(0L)
            lastNanos = now
            phase.floatValue = (phase.floatValue + deltaNanos / 2_000_000_000f) % 1f
        }
    }
    val waveCanvasHeight = (thicknessDp + 10.dp).coerceAtLeast(14.dp)

    Box(
        modifier = modifier
            .padding(horizontal = scrubberRadius)
            .drawWithContent {
                drawContent()

                if (poiTimestamp != null && position <= poiTimestamp) drawPoi(
                    range = range,
                    position = poiTimestamp,
                    color = color
                )

                drawScrubber(
                    range = range,
                    position = position,
                    color = color,
                    height = currentScrubberHeight
                )
            }
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(waveCanvasHeight)
        ) {
            Spacer(
                modifier = Modifier
                    .height(thicknessDp)
                    .fillMaxWidth(1f - fraction)
                    .background(
                        color = backgroundColor,
                        shape = shape
                    )
                    .align(Alignment.CenterEnd)
            )

            Canvas(
                modifier = Modifier
                    .fillMaxWidth(fraction)
                    .height(waveCanvasHeight)
                    .align(Alignment.CenterStart)
            ) {
                drawPath(
                    path = wavePath(
                        size = size,
                        progress = phase.floatValue,
                        amplitudeFraction = amplitudeFraction,
                        target = cachedPath
                    ),
                    color = color,
                    style = waveStroke
                )
            }
        }
    }

    Duration(
        position = position,
        duration = duration,
        show = showDuration
    )
}

private suspend fun PointerInputScope.detectDrags(
    setIsDragging: (Boolean) -> Unit,
    range: ClosedRange<Long>,
    onSeekStart: (updated: Long) -> Unit,
    onSeek: (delta: Long) -> Unit,
    onSeekEnd: () -> Unit
) {
    var acc = 0f

    detectHorizontalDragGestures(
        onDragStart = { offset ->
            setIsDragging(true)
            onSeekStart((offset.x / size.width * (range.endInclusive - range.start).toFloat() + range.start).toLong())
        },
        onHorizontalDrag = { _, delta ->
            acc += delta / size.width * (range.endInclusive - range.start).toFloat()

            if (acc !in -1f..1f) {
                onSeek(acc.toLong())
                acc -= acc.toLong()
            }
        },
        onDragEnd = {
            setIsDragging(false)
            acc = 0f
            onSeekEnd()
        },
        onDragCancel = {
            setIsDragging(false)
            acc = 0f

            onSeekEnd()
        }
    )
}

private suspend fun PointerInputScope.detectTaps(
    range: ClosedRange<Long>,
    onSeekStart: (updated: Long) -> Unit,
    onSeekEnd: () -> Unit
) {
    if (range.endInclusive < range.start) return

    detectTapGestures(
        onTap = { offset ->
            onSeekStart(
                (offset.x / size.width * (range.endInclusive - range.start).toFloat() + range.start).toLong()
            )
            onSeekEnd()
        }
    )
}

private fun ContentDrawScope.drawScrubber(
    range: ClosedRange<Long>,
    position: Long,
    color: Color,
    height: Dp
) {
    val scrubberPosition = if (range.endInclusive < range.start) 0f
    else (position - range.start) / (range.endInclusive - range.start).toFloat() * size.width

    val widthPx = 5.dp.toPx()
    val heightPx = height.toPx()

    drawRoundRect(
        color = color,
        topLeft = Offset(
            x = scrubberPosition - widthPx / 2,
            y = (size.height - heightPx) / 2f
        ),
        size = Size(
            width = widthPx,
            height = heightPx
        ),
        cornerRadius = CornerRadius(widthPx / 2)
    )
}

private fun ContentDrawScope.drawPoi(
    range: ClosedRange<Long>,
    position: Long,
    color: Color,
    width: Dp = 4.dp
) {
    val poiPosition = if (range.endInclusive < range.start) 0f
    else (position - range.start) / (range.endInclusive - range.start).toFloat() * size.width

    val widthPx = width.toPx()
    drawRoundRect(
        color = color,
        topLeft = Offset(x = poiPosition - widthPx / 2, y = 0f),
        size = Size(width = widthPx, height = size.height),
        cornerRadius = CornerRadius((width / 2).toPx())
    )
}

@Composable
private fun SeekBarTimingsRow(
    position: Long,
    duration: Long,
    alpha: Float,
    interactive: Boolean,
    modifier: Modifier = Modifier
) {
    val typography = LocalAppearance.current.typography

    Column(
        modifier = modifier.graphicsLayer { this.alpha = alpha }
    ) {
        Spacer(Modifier.height(8.dp))
        Row(
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth()
        ) {
            BasicText(
                text = if (PlayerPreferences.showRemaining && duration != C.TIME_UNSET) {
                    "-${formatAsDuration((duration - position).coerceAtLeast(0L))}"
                } else {
                    formatAsDuration(position)
                },
                style = typography.xxs.semiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = if (interactive) {
                    Modifier.clickable {
                        PlayerPreferences.showRemaining = !PlayerPreferences.showRemaining
                    }
                } else {
                    Modifier
                }
            )

            if (duration != C.TIME_UNSET) BasicText(
                text = formatAsDuration(duration),
                style = typography.xxs.semiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun Duration(
    position: Long,
    duration: Long,
    show: Boolean
) {
    val enterTransition = remember { fadeIn() + expandVertically { -it } }
    val exitTransition = remember { fadeOut() + shrinkVertically { -it } }
    AnimatedVisibility(
        visible = show,
        enter = enterTransition,
        exit = exitTransition
    ) {
    val typography = LocalAppearance.current.typography

    Column {
        Spacer(Modifier.height(8.dp))
        Row(
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth()
        ) {
            BasicText(
                text = if (PlayerPreferences.showRemaining) "-${formatAsDuration(duration - position)}"
                else formatAsDuration(position),
                style = typography.xxs.semiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.clickable {
                    PlayerPreferences.showRemaining = !PlayerPreferences.showRemaining
                }
            )

            if (duration != C.TIME_UNSET) BasicText(
                text = formatAsDuration(duration),
                style = typography.xxs.semiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
}

// Dark ink over a translucent dark tint (light-theme translucent player): a 35% copy of that faint
// tint would vanish, so fall back to a soft copy of the ink. Every other case is unchanged.
private fun inactiveTrackColor(ink: Color, container: Color): Color =
    if (container.alpha < 0.5f && ink.luminance() < 0.4f) ink.copy(alpha = 0.22f)
    else container.copy(alpha = 0.35f)

private fun Density.wavePath(
    size: Size,
    progress: Float,
    amplitudeFraction: Float = 1f,
    quality: Float = PlayerPreferences.wavySeekBarQuality.quality,
    target: Path = Path()
): Path = target.apply {
    rewind()
    val (width, height) = size
    if (width <= 0f || height <= 0f) return@apply

    val midY = height / 2f
    val strokePx = PlayerPreferences.seekBarThickness.dp.toPx()
    val maxAmplitude = ((height - strokePx) * 0.5f).coerceAtLeast(0f) * amplitudeFraction

    if (maxAmplitude <= 0.05f) {
        moveTo(0f, midY)
        lineTo(width, midY)
        return@apply
    }

    val progressTau = progress * 2 * PI.toFloat()
    val scale = 7.dp.toPx()
    val taperDistance = 20.dp.toPx()

    // When the whole bar is narrow (relative left), scale the entire wave amplitude proportionally
    val globalScale = (width / (taperDistance * 1.5f)).coerceIn(0f, 1f)

    fun f(x: Float): Float {
        val leftTaper = (x / taperDistance).coerceIn(0f, 1f)
        val smoothTaper = leftTaper * leftTaper * (3f - 2f * leftTaper) // Smoothstep
        val wave = sin(x / scale + progressTau) * maxAmplitude * smoothTaper * globalScale
        return midY + wave
    }

    moveTo(0f, midY)

    var x = 0f
    while (x < width) {
        lineTo(x, f(x))
        x += quality
    }
    lineTo(width, f(width))
}


// region Loop seek bar

private const val LoopWaveSpeed = 5.2f // rad / s, how fast the wave flows
private const val LoopTau = (2.0 * PI).toFloat()

/** Pixel spans of the three segments (`null` when that part of the song is not there). */
private class LoopSegments(
    val before: ClosedFloatingPointRange<Float>?,
    val loop: ClosedFloatingPointRange<Float>,
    val after: ClosedFloatingPointRange<Float>?
)

private fun loopSegments(
    width: Float,
    gap: Float,
    duration: Long,
    start: Long,
    end: Long
): LoopSegments {
    val hasBefore = start > 0L
    val hasAfter = end < duration
    val gaps = (if (hasBefore) 1 else 0) + (if (hasAfter) 1 else 0)
    val available = (width - gaps * gap).coerceAtLeast(1f)

    // Proportional, but never thinner than a third of the bar so a short loop stays easy to scrub.
    val proportional = available * (end - start).toFloat() / duration.toFloat()
    val loopWidth = if (gaps == 0) available else proportional.coerceIn(available * 0.34f, available)
    val rest = available - loopWidth

    val beforeSpan = if (hasBefore) start.toFloat() else 0f
    val afterSpan = if (hasAfter) (duration - end).toFloat() else 0f
    val spans = beforeSpan + afterSpan
    val beforeWidth = if (spans > 0f) rest * beforeSpan / spans else 0f
    val afterWidth = if (spans > 0f) rest - beforeWidth else 0f

    val loopStartX = beforeWidth + if (hasBefore) gap else 0f
    val loopEndX = loopStartX + loopWidth
    val afterStartX = loopEndX + if (hasAfter) gap else 0f
    return LoopSegments(
        before = if (hasBefore) 0f..beforeWidth else null,
        loop = loopStartX..loopEndX,
        after = if (hasAfter) afterStartX..(afterStartX + afterWidth) else null
    )
}

/**
 * Seek bar shown while a favourite-part loop is active: three spaced segments. Before and after
 * the loop are static and greyed out, the loop itself is a wave that flows without ever resetting
 * (even when playback jumps from the loop end back to its start) with a vertical pill thumb.
 */
@Composable
private fun LoopSeekBarBody(
    position: Long,
    duration: Long,
    loopStart: Long,
    loopEnd: Long,
    isPlaying: Boolean,
    enabled: Boolean,
    color: Color,
    backgroundColor: Color,
    squiggly: Boolean,
    showDuration: Boolean,
    onSeek: (Long) -> Unit,
    modifier: Modifier = Modifier,
    onDragPositionChange: ((Long?) -> Unit)? = null
) = Column {
    var dragValue by remember { mutableStateOf<Float?>(null) }
    val loopLength = (loopEnd - loopStart).coerceAtLeast(1L)
    val inLoop = (position - loopStart).coerceIn(0L, loopLength).toFloat()
    val shown = dragValue ?: inLoop
    val density = androidx.compose.ui.platform.LocalDensity.current

    // The loop itself is the very same slider as the normal seek bar (same wave, thumb and
    // dragging); the rest of the song sits before/after it as plain greyed lines.
    androidx.compose.foundation.layout.BoxWithConstraints(modifier.fillMaxWidth()) {
        val widthPx = with(density) { maxWidth.toPx() }
        val gapPx = with(density) { 8.dp.toPx() }
        val seg = loopSegments(widthPx, gapPx, duration, loopStart, loopEnd)
        val greyed = color.copy(alpha = 0.16f)
        val strokePx = with(density) { PlayerPreferences.seekBarThickness.dp.toPx() }

        Canvas(Modifier.matchParentSize()) {
            listOfNotNull(seg.before, seg.after).forEach { span ->
                val from = span.start + strokePx / 2f
                val to = (span.endInclusive - strokePx / 2f).coerceAtLeast(from)
                drawLine(greyed, Offset(from, size.height / 2f), Offset(to, size.height / 2f), strokePx, StrokeCap.Round)
            }
        }

        val sliderModifier = Modifier
            .padding(start = with(density) { seg.loop.start.toDp() })
            .width(with(density) { (seg.loop.endInclusive - seg.loop.start).toDp() })

        val onChange: (Float) -> Unit = {
            dragValue = it
            onDragPositionChange?.invoke(loopStart + it.toLong())
            PlayerScrubState.isScrubbing = true
        }
        val onFinished: () -> Unit = {
            PlayerScrubState.isScrubbing = false
            dragValue?.let { v -> onSeek(loopStart + v.toLong()) }
            dragValue = null
            onDragPositionChange?.invoke(null)
        }
        if (squiggly) {
            SquigglySlider(
                value = shown,
                onValueChange = onChange,
                onValueChangeFinished = onFinished,
                enabled = enabled,
                valueRange = 0f..loopLength.toFloat(),
                activeColor = color,
                inactiveColor = inactiveTrackColor(color, backgroundColor),
                isPlaying = isPlaying,
                modifier = sliderModifier
            )
        } else {
            TaperedWaveSlider(
                value = shown,
                onValueChange = onChange,
                onValueChangeFinished = onFinished,
                enabled = enabled,
                valueRange = 0f..loopLength.toFloat(),
                activeColor = color,
                inactiveColor = inactiveTrackColor(color, backgroundColor),
                isPlaying = isPlaying,
                modifier = sliderModifier
            )
        }
    }

    Duration(
        position = loopStart + shown.toLong(),
        duration = duration,
        show = showDuration
    )
}

// endregion
