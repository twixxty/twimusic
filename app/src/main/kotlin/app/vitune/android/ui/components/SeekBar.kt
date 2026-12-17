package app.vitune.android.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateDp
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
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

    val loop = binder.favouriteLoop?.takeIf {
        it.mediaId == media.id && media.duration != C.TIME_UNSET && media.duration > 0L
    }

    if (loop != null) {
        LoopSeekBarBody(
            position = scrubbingPosition ?: position,
            duration = media.duration,
            loopStart = loop.startMs,
            loopEnd = loop.endMs,
            isPlaying = isActive,
            enabled = !isGuestLocked,
            color = color,
            showDuration = alwaysShowDuration || scrubbingPosition != null,
            onSeek = { targetMs -> binder.player.seekTo(targetMs) },
            modifier = modifier.then(tvSeekModifier).then(tvThumbScaleModifier)
        )
    } else when (style) {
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

// Dark ink over a translucent dark tint (light-theme translucent player): a 35% copy of that faint
// tint would vanish, so fall back to a soft copy of the ink. Every other case is unchanged.
private fun inactiveTrackColor(ink: Color, container: Color): Color =
    if (container.alpha < 0.5f && ink.luminance() < 0.4f) ink.copy(alpha = 0.22f)
    else container.copy(alpha = 0.35f)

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
    showDuration: Boolean,
    onSeek: (Long) -> Unit,
    modifier: Modifier = Modifier
) = Column {
    var dragMs by remember { mutableStateOf<Long?>(null) }
    val isDragging = dragMs != null

    DisposableEffect(isDragging) {
        if (isDragging) PlayerScrubState.isScrubbing = true
        onDispose { if (isDragging) PlayerScrubState.isScrubbing = false }
    }

    // One monotonic phase, advanced by real frame time. It is independent of the playback position,
    // so the loop jump (endMs -> startMs) can't make the wave snap or restart.
    var phase by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(isPlaying) {
        if (!isPlaying) return@LaunchedEffect
        var last = 0L
        while (true) {
            withFrameNanos { now ->
                if (last != 0L) phase = (phase + LoopWaveSpeed * (now - last) / 1_000_000_000f) % LoopTau
                last = now
            }
        }
    }

    val amplitudeFraction by animateFloatAsState(
        targetValue = if (isPlaying && !isDragging) 1f else 0f,
        label = "loopAmplitude"
    )
    val thumbHeight by animateDpAsState(if (isDragging) 34.dp else 26.dp, label = "loopThumbHeight")
    val thumbWidth by animateDpAsState(if (isDragging) 4.dp else 6.dp, label = "loopThumbWidth")

    val shownMs = (dragMs ?: position).coerceIn(loopStart, loopEnd)
    val path = remember { Path() }

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(36.dp)
            .then(
                if (!enabled) Modifier else Modifier
                    .pointerInput(duration, loopStart, loopEnd) {
                        val slop = 12.dp.toPx()
                        fun segments() = loopSegments(size.width.toFloat(), 8.dp.toPx(), duration, loopStart, loopEnd).loop
                        fun toMs(x: Float): Long {
                            val seg = segments()
                            val f = ((x - seg.start) / (seg.endInclusive - seg.start)).coerceIn(0f, 1f)
                            return loopStart + ((loopEnd - loopStart) * f).toLong()
                        }
                        detectTapGestures { offset ->
                            val seg = segments()
                            if (offset.x in (seg.start - slop)..(seg.endInclusive + slop)) onSeek(toMs(offset.x))
                        }
                    }
                    .pointerInput(duration, loopStart, loopEnd) {
                        val slop = 12.dp.toPx()
                        fun segments() = loopSegments(size.width.toFloat(), 8.dp.toPx(), duration, loopStart, loopEnd).loop
                        fun toMs(x: Float): Long {
                            val seg = segments()
                            val f = ((x - seg.start) / (seg.endInclusive - seg.start)).coerceIn(0f, 1f)
                            return loopStart + ((loopEnd - loopStart) * f).toLong()
                        }
                        detectHorizontalDragGestures(
                            onDragStart = { offset ->
                                val seg = segments()
                                // Dragging only starts on the loop; the greyed parts stay inert.
                                if (offset.x in (seg.start - slop)..(seg.endInclusive + slop)) dragMs = toMs(offset.x)
                            },
                            onHorizontalDrag = { change, _ ->
                                if (dragMs != null) {
                                    change.consume()
                                    dragMs = toMs(change.position.x)
                                }
                            },
                            onDragEnd = {
                                dragMs?.let(onSeek)
                                dragMs = null
                            },
                            onDragCancel = { dragMs = null }
                        )
                    }
            )
    ) {
        val strokeWidth = PlayerPreferences.seekBarThickness.dp.toPx()
        val cap = strokeWidth / 2f
        val centerY = size.height / 2f
        val segments = loopSegments(size.width, 8.dp.toPx(), duration, loopStart, loopEnd)
        val greyed = color.copy(alpha = 0.16f)

        // Before / after: completely static and greyed out.
        listOfNotNull(segments.before, segments.after).forEach { span ->
            val from = span.start + cap
            val to = (span.endInclusive - cap).coerceAtLeast(from)
            drawLine(greyed, Offset(from, centerY), Offset(to, centerY), strokeWidth, StrokeCap.Round)
        }

        // Inside the loop: flowing wave, bright up to the thumb and dimmer after it.
        val loopFrom = segments.loop.start + cap
        val loopTo = (segments.loop.endInclusive - cap).coerceAtLeast(loopFrom)
        val fraction = (shownMs - loopStart).toFloat() / (loopEnd - loopStart).toFloat()
        val thumbX = segments.loop.start + (segments.loop.endInclusive - segments.loop.start) * fraction

        val amplitude = 4.dp.toPx() * amplitudeFraction
        val taper = 12.dp.toPx()
        val k = 2f * PI.toFloat() / 28.dp.toPx()
        path.reset()
        var x = loopFrom
        val step = 3.dp.toPx()
        while (true) {
            val edge = minOf(x - loopFrom, loopTo - x)
            val t = (edge / taper).coerceIn(0f, 1f)
            val envelope = t * t * (3f - 2f * t)
            val y = centerY + sin(x * k - phase) * amplitude * envelope
            if (x == loopFrom) path.moveTo(x, y) else path.lineTo(x, y)
            if (x >= loopTo) break
            x = minOf(x + step, loopTo)
        }

        val thumbGap = thumbWidth.toPx() / 2f + 5.dp.toPx() // breathing room around the pill
        val stroke = Stroke(width = strokeWidth, cap = StrokeCap.Round)
        clipRect(left = 0f, right = (thumbX - thumbGap).coerceAtLeast(0f)) {
            drawPath(path, color, style = stroke)
        }
        clipRect(left = (thumbX + thumbGap).coerceAtMost(size.width), right = size.width) {
            drawPath(path, color.copy(alpha = 0.38f), style = stroke)
        }

        // Expressive vertical pill thumb.
        val pillW = thumbWidth.toPx()
        val pillH = thumbHeight.toPx()
        drawRoundRect(
            color = color,
            topLeft = Offset(thumbX - pillW / 2f, centerY - pillH / 2f),
            size = Size(pillW, pillH),
            cornerRadius = CornerRadius(pillW / 2f)
        )
    }

    Duration(
        position = shownMs,
        duration = duration,
        show = showDuration
    )
}

// endregion
