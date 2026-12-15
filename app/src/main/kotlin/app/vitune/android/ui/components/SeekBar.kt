package app.vitune.android.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateDp
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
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
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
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
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.media3.common.C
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
fun SeekBar(
    binder: PlayerService.Binder,
    position: Long,
    media: UiMedia,
    modifier: Modifier = Modifier,
    color: Color = LocalAppearance.current.colorPalette.text,
    backgroundColor: Color = LocalAppearance.current.colorPalette.background2,
    shape: Shape = 8.dp.roundedShape,
    isActive: Boolean = binder.player.isPlaying,
    alwaysShowDuration: Boolean = false,
    scrubberRadius: Dp = 6.dp,
    style: PlayerPreferences.SeekBarStyle = PlayerPreferences.seekBarStyle,
    range: ClosedRange<Long> = 0L..media.duration
) {
    var scrubbingPosition by remember(media) { mutableStateOf<Long?>(null) }
    var isDragging by remember { mutableStateOf(false) }

    val onSeekStart: (Long) -> Unit = { scrubbingPosition = it }
    val onSeek: (Long) -> Unit = { delta ->
        scrubbingPosition = if (media.duration == C.TIME_UNSET) null
        else scrubbingPosition?.let { (it + delta).coerceIn(range) }
    }
    val onSeekEnd = {
        scrubbingPosition?.let(binder.player::seekTo)
        scrubbingPosition = null
    }

    val isScrubbing = scrubbingPosition != null || isDragging
    DisposableEffect(isScrubbing) {
        if (isScrubbing) PlayerScrubState.isScrubbing = true
        onDispose { if (isScrubbing) PlayerScrubState.isScrubbing = false }
    }

    val isGuestLocked = binder.listenTogether.isGuestPlaybackLocked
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

    val activeLoop = binder.favouritePartLoop.takeIf {
        it.enabled &&
            it.mediaId == media.id &&
            media.duration > 0L &&
            media.duration != C.TIME_UNSET
    }

    if (activeLoop != null) {
        LoopFavouritePartSeekBarBody(
            position = scrubbingPosition ?: position,
            duration = media.duration,
            loop = activeLoop,
            isDragging = isDragging,
            isActive = isActive,
            color = color,
            backgroundColor = backgroundColor,
            showDuration = alwaysShowDuration || scrubbingPosition != null,
            modifier = innerModifier
        )
        return
    }

    when (style) {
        PlayerPreferences.SeekBarStyle.Static -> {
            ClassicSeekBarBody(
                position = scrubbingPosition ?: position,
                duration = media.duration,
                poiTimestamp = binder.poiTimestamp,
                isDragging = isDragging,
                color = color,
                backgroundColor = backgroundColor,
                showDuration = alwaysShowDuration || scrubbingPosition != null,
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
                showDuration = alwaysShowDuration || scrubbingPosition != null,
                isActive = isActive
            )
        }

        PlayerPreferences.SeekBarStyle.Squiggly -> {
            SquigglySeekBarBody(
                position = scrubbingPosition ?: position,
                duration = media.duration,
                isPlaying = isActive,
                enabled = !isGuestLocked,
                color = color,
                backgroundColor = backgroundColor,
                showDuration = alwaysShowDuration || scrubbingPosition != null,
                onSeek = { targetMs ->
                    if (!isGuestLocked) binder.player.seekTo(targetMs)
                },
                modifier = modifier.then(tvSeekModifier).then(tvThumbScaleModifier)
            )
        }

        PlayerPreferences.SeekBarStyle.TaperedWave -> {
            TaperedWaveSeekBarBody(
                position = scrubbingPosition ?: position,
                duration = media.duration,
                isPlaying = isActive,
                enabled = !isGuestLocked,
                color = color,
                backgroundColor = backgroundColor,
                showDuration = alwaysShowDuration || scrubbingPosition != null,
                onSeek = { targetMs ->
                    if (!isGuestLocked) binder.player.seekTo(targetMs)
                },
                modifier = modifier.then(tvSeekModifier).then(tvThumbScaleModifier)
            )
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
            PlayerScrubState.isScrubbing = true
        },
        onValueChangeFinished = {
            PlayerScrubState.isScrubbing = false
            dragValue?.let { onSeek(it.toLong()) }
            dragValue = null
        },
        enabled = enabled,
        valueRange = 0f..duration.toFloat().coerceAtLeast(1f),
        activeColor = color,
        inactiveColor = backgroundColor.copy(alpha = 0.35f),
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
            PlayerScrubState.isScrubbing = true
        },
        onValueChangeFinished = {
            PlayerScrubState.isScrubbing = false
            dragValue?.let { onSeek(it.toLong()) }
            dragValue = null
        },
        enabled = enabled,
        valueRange = 0f..duration.toFloat().coerceAtLeast(1f),
        activeColor = color,
        inactiveColor = backgroundColor.copy(alpha = 0.35f),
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

    val currentAmplitude by transition.animateDp(label = "") { if (it || !isActive) 0.dp else 2.dp }
    val currentScrubberHeight by transition.animateDp(label = "") { if (it) 20.dp else 15.dp }

    val fraction = (position - range.start) / (range.endInclusive - range.start).toFloat()
    val progress = rememberInfiniteTransition(label = "").animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(2000, easing = LinearEasing)),
        label = ""
    )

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
                .height((PlayerPreferences.seekBarThickness * 2f).coerceAtLeast(6f).dp)
        ) {
            Spacer(
                modifier = Modifier
                    .height(PlayerPreferences.seekBarThickness.dp)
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
                    .height(currentAmplitude)
                    .align(Alignment.CenterStart)
            ) {
                drawPath(
                    path = wavePath(
                        size = size,
                        progress = progress.value
                    ),
                    color = color,
                    style = Stroke(
                        width = PlayerPreferences.seekBarThickness.dp.toPx(),
                        cap = StrokeCap.Round
                    )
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
private fun Duration(
    position: Long,
    duration: Long,
    show: Boolean
) = AnimatedVisibility(
    visible = show,
    enter = fadeIn() + expandVertically { -it },
    exit = fadeOut() + shrinkVertically { -it }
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

private fun Density.wavePath(
    size: Size,
    progress: Float,
    quality: Float = PlayerPreferences.wavySeekBarQuality.quality
) = Path().apply {
    val (width, height) = size
    if (width <= 0f || height <= 0f) return@apply

    val progressTau = progress * 2 * PI.toFloat()
    val scale = 7.dp.toPx()
    val taperDistance = 24.dp.toPx()
    val midY = height / 2f
    val maxAmplitude = (height - 3.dp.toPx()).coerceAtLeast(0f) / 2f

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

@Composable
private fun LoopFavouritePartSeekBarBody(
    position: Long,
    duration: Long,
    loop: PlayerService.FavouritePartLoopState,
    isDragging: Boolean,
    isActive: Boolean,
    color: Color,
    backgroundColor: Color,
    showDuration: Boolean,
    modifier: Modifier = Modifier
) = Column {
    val context = androidx.compose.ui.platform.LocalContext.current
    val reducedMotion = remember(context) {
        runCatching {
            android.provider.Settings.Global.getFloat(
                context.contentResolver,
                android.provider.Settings.Global.ANIMATOR_DURATION_SCALE,
                1f
            ) == 0f
        }.getOrDefault(false)
    }

    // Continuous monotonic phase so the wave never resets or jumps when the thumb loops back to startMs.
    var phase by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(isActive, reducedMotion) {
        if (!isActive || reducedMotion) return@LaunchedEffect
        var lastNanos = withFrameNanos { it }
        while (true) {
            val now = withFrameNanos { it }
            val dtSec = ((now - lastNanos) / 1_000_000_000f).coerceIn(0f, 0.05f)
            lastNanos = now
            phase = (phase + dtSec * 1.15f) % 1000f
        }
    }

    val waveAmplitude by animateDpAsState(
        targetValue = if (isDragging || !isActive || reducedMotion) 0.dp else 3.dp,
        label = "loopWaveAmplitude"
    )
    val thumbHeight by animateDpAsState(
        targetValue = if (isDragging) 22.dp else 16.dp,
        label = "loopThumbHeight"
    )

    androidx.compose.runtime.CompositionLocalProvider(
        androidx.compose.ui.platform.LocalLayoutDirection provides androidx.compose.ui.unit.LayoutDirection.Ltr
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = modifier
                .fillMaxWidth()
                .height(28.dp)
        ) {
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(24.dp)
            ) {
                val w = size.width
                val h = size.height
                if (w <= 0f || h <= 0f) return@Canvas

                val midY = h / 2f
                val durationF = duration.toFloat().coerceAtLeast(1f)
                val startFrac = (loop.startMs / durationF).coerceIn(0f, 1f)
                val endFrac = (loop.endMs / durationF).coerceIn(startFrac, 1f)
                val posFrac = (position / durationF).coerceIn(0f, 1f)

                val gapPx = 6.dp.toPx()
                val strokePx = PlayerPreferences.seekBarThickness.dp.toPx()
                val mutedColor = backgroundColor.copy(alpha = 0.50f)

                val startX = startFrac * w
                val endX = endFrac * w
                val thumbX = posFrac * w

                val beforeEnd = (startX - gapPx).coerceAtLeast(0f)
                val loopLeft = if (startX > gapPx) (startX + gapPx).coerceAtMost(w) else 0f
                val loopRight = if (w - endX > gapPx) (endX - gapPx).coerceAtLeast(loopLeft) else w
                val afterStart = (endX + gapPx).coerceAtMost(w)

                // 1. Part before the loop (completely static and greyed out)
                if (beforeEnd > 2f) {
                    drawLine(
                        color = mutedColor,
                        start = Offset(0f, midY),
                        end = Offset(beforeEnd, midY),
                        strokeWidth = strokePx,
                        cap = StrokeCap.Round
                    )
                }

                // 2. Part inside the loop (continuous non-resetting wave)
                if (loopRight - loopLeft > 2f) {
                    val ampPx = waveAmplitude.toPx()
                    val wavelengthPx = 22.dp.toPx()
                    val phaseTau = phase * 2f * PI.toFloat()
                    val taperPx = 12.dp.toPx().coerceAtMost((loopRight - loopLeft) * 0.25f)

                    val wavePath = Path().apply {
                        var x = loopLeft
                        moveTo(x, midY)
                        while (x <= loopRight) {
                            val edgeIn = ((x - loopLeft) / taperPx.coerceAtLeast(1f)).coerceIn(0f, 1f)
                            val edgeOut = ((loopRight - x) / taperPx.coerceAtLeast(1f)).coerceIn(0f, 1f)
                            val env = minOf(edgeIn, edgeOut)
                            val smoothEnv = env * env * (3f - 2f * env)
                            val y = midY + sin(((x - loopLeft) / wavelengthPx) * 2f * PI.toFloat() - phaseTau) * ampPx * smoothEnv
                            lineTo(x, y)
                            x += 3f
                        }
                        lineTo(loopRight, midY)
                    }

                    val splitX = thumbX.coerceIn(loopLeft, loopRight)
                    if (splitX > loopLeft) {
                        clipRect(left = loopLeft - strokePx, top = 0f, right = splitX, bottom = h) {
                            drawPath(
                                path = wavePath,
                                color = color,
                                style = Stroke(width = strokePx, cap = StrokeCap.Round)
                            )
                        }
                    }
                    if (loopRight > splitX) {
                        clipRect(left = splitX, top = 0f, right = loopRight + strokePx, bottom = h) {
                            drawPath(
                                path = wavePath,
                                color = backgroundColor,
                                style = Stroke(width = strokePx, cap = StrokeCap.Round)
                            )
                        }
                    }
                }

                // 3. Part after the loop (completely static and greyed out)
                if (w - afterStart > 2f) {
                    drawLine(
                        color = mutedColor,
                        start = Offset(afterStart, midY),
                        end = Offset(w, midY),
                        strokeWidth = strokePx,
                        cap = StrokeCap.Round
                    )
                }

                // Loop boundary tick markers on the progress bar
                val markerW = 2.5.dp.toPx()
                val markerH = 11.dp.toPx()
                if (startX > 1f) {
                    drawRoundRect(
                        color = color.copy(alpha = 0.9f),
                        topLeft = Offset((startX - markerW / 2f).coerceIn(0f, w - markerW), midY - markerH / 2f),
                        size = Size(markerW, markerH),
                        cornerRadius = CornerRadius(markerW / 2f)
                    )
                }
                if (endX < w - 1f) {
                    drawRoundRect(
                        color = color.copy(alpha = 0.9f),
                        topLeft = Offset((endX - markerW / 2f).coerceIn(0f, w - markerW), midY - markerH / 2f),
                        size = Size(markerW, markerH),
                        cornerRadius = CornerRadius(markerW / 2f)
                    )
                }

                // Expressive vertical pill thumb
                val thumbW = 5.dp.toPx()
                val thumbH = thumbHeight.toPx()
                drawRoundRect(
                    color = color,
                    topLeft = Offset((thumbX - thumbW / 2f).coerceIn(0f, (w - thumbW).coerceAtLeast(0f)), midY - thumbH / 2f),
                    size = Size(thumbW, thumbH),
                    cornerRadius = CornerRadius(thumbW / 2f)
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
