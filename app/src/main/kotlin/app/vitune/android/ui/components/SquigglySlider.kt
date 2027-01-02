/*
 * Copyright (C) 2026 twixxty
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program. If not, see <https://www.gnu.org/licenses/>.
 */

package app.vitune.android.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import app.vitune.android.preferences.PlayerPreferences

@Composable
fun SquigglySlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    valueRange: ClosedFloatingPointRange<Float> = 0f..1f,
    onValueChangeFinished: (() -> Unit)? = null,
    activeColor: Color = Color.White,
    inactiveColor: Color = Color.White.copy(alpha = 0.35f),
    isPlaying: Boolean = true,
) {
    var isDragging by remember { mutableStateOf(false) }
    var dragPosition by remember { mutableFloatStateOf(value) }

    val currentValue = if (isDragging) dragPosition else value
    val duration = (valueRange.endInclusive - valueRange.start).coerceAtLeast(1f)
    val position = (currentValue - valueRange.start).coerceIn(0f, duration)

    val waveLength = 70f
    val lineAmplitude = 5f
    val phaseSpeed = 24f

    val phaseOffset = remember { mutableFloatStateOf(0f) }
    val heightFraction by animateFloatAsState(
        targetValue = if (!isPlaying || isDragging) 0f else 1f,
        animationSpec = tween(durationMillis = 200, easing = LinearEasing),
        label = "heightFraction"
    )
    val view = androidx.compose.ui.platform.LocalView.current
    LaunchedEffect(isPlaying, isDragging, view) {
        if (!isPlaying || isDragging) return@LaunchedEffect
        val speedPxPerNs = phaseSpeed / 1_000_000_000f
        var lastFrameNanos = System.nanoTime()
        while (true) {
            if (!view.isShown || SheetMotionState.isPlayerSheetMoving) {
                kotlinx.coroutines.delay(150L)
                lastFrameNanos = System.nanoTime()
                continue
            }
            val nowNanos = withFrameNanos { it }
            val dt = (nowNanos - lastFrameNanos).coerceIn(0L, 100_000_000L)
            lastFrameNanos = nowNanos
            phaseOffset.floatValue = (phaseOffset.floatValue + dt * speedPxPerNs) % waveLength
        }
    }

    val cachedPath = remember { Path() }
    val density = androidx.compose.ui.platform.LocalDensity.current
    val strokeWidthDp = PlayerPreferences.seekBarThickness
    val strokeWidthPx = with(density) { strokeWidthDp.dp.toPx() }
    val cachedStroke = remember(strokeWidthPx) { Stroke(width = strokeWidthPx, cap = StrokeCap.Round) }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(36.dp)
            .then(
                if (enabled) {
                    Modifier
                        .pointerInput(valueRange) {
                            detectTapGestures { offset ->
                                val newPosition = (offset.x / size.width) * duration
                                val mappedValue = valueRange.start + newPosition.coerceIn(0f, duration)
                                onValueChange(mappedValue)
                                onValueChangeFinished?.invoke()
                            }
                        }
                        .pointerInput(valueRange) {
                            detectDragGestures(
                                onDragStart = { offset ->
                                    isDragging = true
                                    val newPosition = (offset.x / size.width) * duration
                                    dragPosition = valueRange.start + newPosition.coerceIn(0f, duration)
                                    onValueChange(dragPosition)
                                },
                                onDragEnd = {
                                    isDragging = false
                                    onValueChangeFinished?.invoke()
                                },
                                onDragCancel = {
                                    isDragging = false
                                },
                                onDrag = { change, _ ->
                                    change.consume()
                                    val newPosition = (change.position.x / size.width) * duration
                                    dragPosition = valueRange.start + newPosition.coerceIn(0f, duration)
                                    onValueChange(dragPosition)
                                }
                            )
                        }
                } else Modifier
            ),
        contentAlignment = Alignment.Center
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(36.dp)
        ) {
            val strokeWidth = strokeWidthPx
            val progress = (position / duration).coerceIn(0f, 1f)
            val totalWidth = size.width
            val totalProgressPx = totalWidth * progress
            val centerY = size.height / 2f

            fun computeAmplitude(sign: Float): Float {
                return sign * heightFraction * lineAmplitude
            }

            // Build wavy path for the played segment
            cachedPath.reset()
            val waveStart = -phaseOffset.value - waveLength / 2f
            val waveEnd = totalProgressPx

            cachedPath.moveTo(waveStart, centerY)

            var currentX = waveStart
            var waveSign = 1f
            var currentAmp = computeAmplitude(waveSign)
            val dist = waveLength / 2f

            while (currentX < waveEnd + dist) {
                waveSign = -waveSign
                val nextX = currentX + dist
                val midX = currentX + dist / 2f
                val nextAmp = computeAmplitude(waveSign)

                cachedPath.cubicTo(
                    midX,
                    centerY + currentAmp,
                    midX,
                    centerY + nextAmp,
                    nextX,
                    centerY + nextAmp,
                )

                currentAmp = nextAmp
                currentX = nextX
            }

            val clipTop = lineAmplitude + strokeWidth + 2.dp.toPx()

            // 1. Draw played squiggly segment (clipped up to totalProgressPx)
            if (totalProgressPx > 0f) {
                clipRect(
                    left = 0f,
                    top = centerY - clipTop,
                    right = totalProgressPx,
                    bottom = centerY + clipTop,
                ) {
                    drawPath(
                        path = cachedPath,
                        color = activeColor,
                        style = cachedStroke,
                    )
                }
            }

            // 2. Draw unplayed straight line segment with its rounded end cap fully inside bounds.
            val capInset = strokeWidth / 2f
            val lineEndX = (totalWidth - capInset).coerceAtLeast(0f)
            if (totalProgressPx < lineEndX) {
                drawLine(
                    color = inactiveColor,
                    start = Offset(totalProgressPx, centerY),
                    end = Offset(lineEndX, centerY),
                    strokeWidth = strokeWidth,
                    cap = StrokeCap.Round
                )
            }

            // 3. Vertical Bar Thumb `|` matching Metrolist and screenshot
            val barHalfHeight = (lineAmplitude + strokeWidth + 4.dp.toPx())
            val barWidth = 4.dp.toPx()
            val thumbHalf = barWidth / 2f
            val thumbX = totalProgressPx.coerceIn(thumbHalf, (totalWidth - thumbHalf).coerceAtLeast(thumbHalf))

            drawLine(
                color = activeColor,
                start = Offset(thumbX, centerY - barHalfHeight),
                end = Offset(thumbX, centerY + barHalfHeight),
                strokeWidth = barWidth,
                cap = StrokeCap.Round,
            )
        }
    }
}

@Composable
fun TaperedWaveSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    valueRange: ClosedFloatingPointRange<Float> = 0f..1f,
    onValueChangeFinished: (() -> Unit)? = null,
    activeColor: Color = Color.White,
    inactiveColor: Color = Color.White.copy(alpha = 0.35f),
    isPlaying: Boolean = true,
) {
    var isDragging by remember { mutableStateOf(false) }
    var dragPosition by remember { mutableFloatStateOf(value) }

    val currentValue = if (isDragging) dragPosition else value
    val duration = (valueRange.endInclusive - valueRange.start).coerceAtLeast(1f)
    val position = (currentValue - valueRange.start).coerceIn(0f, duration)

    val waveLength = 64f
    val maxAmplitude = 9.dp
    val phaseSpeed = 22f

    val twoPi = (2f * Math.PI).toFloat()
    val phaseOffset = remember { mutableFloatStateOf(0f) }
    val heightFraction by animateFloatAsState(
        targetValue = if (!isPlaying || isDragging) 0f else 1f,
        animationSpec = tween(durationMillis = 200, easing = LinearEasing),
        label = "taperedHeightFraction"
    )
    val view = androidx.compose.ui.platform.LocalView.current
    LaunchedEffect(isPlaying, isDragging, view) {
        if (!isPlaying || isDragging) return@LaunchedEffect
        val speedRadPerNs = twoPi / 2_400_000_000f
        var lastFrameNanos = System.nanoTime()
        while (true) {
            if (!view.isShown || SheetMotionState.isPlayerSheetMoving) {
                kotlinx.coroutines.delay(150L)
                lastFrameNanos = System.nanoTime()
                continue
            }
            val nowNanos = withFrameNanos { it }
            val dt = (nowNanos - lastFrameNanos).coerceIn(0L, 100_000_000L)
            lastFrameNanos = nowNanos
            phaseOffset.floatValue = (phaseOffset.floatValue + dt * speedRadPerNs) % twoPi
        }
    }

    val cachedPath = remember { Path() }
    val density = androidx.compose.ui.platform.LocalDensity.current
    val strokeWidthDp = PlayerPreferences.seekBarThickness
    val strokeWidthPx = with(density) { strokeWidthDp.dp.toPx() }
    val cachedStroke = remember(strokeWidthPx) { Stroke(width = strokeWidthPx, cap = StrokeCap.Round) }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(36.dp)
            .then(
                if (enabled) {
                    Modifier
                        .pointerInput(valueRange) {
                            detectTapGestures { offset ->
                                val newPosition = (offset.x / size.width) * duration
                                val mappedValue = valueRange.start + newPosition.coerceIn(0f, duration)
                                onValueChange(mappedValue)
                                onValueChangeFinished?.invoke()
                            }
                        }
                        .pointerInput(valueRange) {
                            detectDragGestures(
                                onDragStart = { offset ->
                                    isDragging = true
                                    val newPosition = (offset.x / size.width) * duration
                                    dragPosition = valueRange.start + newPosition.coerceIn(0f, duration)
                                    onValueChange(dragPosition)
                                },
                                onDragEnd = {
                                    isDragging = false
                                    onValueChangeFinished?.invoke()
                                },
                                onDragCancel = {
                                    isDragging = false
                                },
                                onDrag = { change, _ ->
                                    change.consume()
                                    val newPosition = (change.position.x / size.width) * duration
                                    dragPosition = valueRange.start + newPosition.coerceIn(0f, duration)
                                    onValueChange(dragPosition)
                                }
                            )
                        }
                } else Modifier
            ),
        contentAlignment = Alignment.Center
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(36.dp)
        ) {
            val strokeWidth = strokeWidthPx
            val progress = (position / duration).coerceIn(0f, 1f)
            val totalWidth = size.width
            val totalProgressPx = totalWidth * progress
            val centerY = size.height / 2f
            val maxAmpPx = maxAmplitude.toPx()

            // 1. Draw played tapered wave segment
            if (totalProgressPx > 0f) {
                cachedPath.reset()

                val freqMultiplier = PlayerPreferences.taperedWaveFrequency.multiplier
                val wavelengthPx = (32.dp.toPx() / (freqMultiplier / 2.5f)).coerceAtLeast(14.dp.toPx())
                val waveLengthPref = PlayerPreferences.taperedWaveLength
                val waveReach = if (waveLengthPref.cycles.isInfinite()) {
                    totalProgressPx.coerceAtLeast(1f)
                } else {
                    (wavelengthPx * waveLengthPref.cycles).coerceAtLeast(waveLengthPref.minDp.dp.toPx())
                }

                // Gentle ramp-in right at 0:00 so very small progress never spikes vertically
                val progressScale = (totalProgressPx / 24.dp.toPx()).coerceIn(0f, 1f)
                val smoothScale = progressScale * progressScale * (3f - 2f * progressScale)

                val step = PlayerPreferences.wavySeekBarQuality.quality.coerceAtLeast(0.5f)
                val pi = Math.PI.toFloat()
                val k = (2f * pi) / wavelengthPx
                val minEnvelope = 0.08f
                val envSpan = 1f - minEnvelope
                val baseAmp = maxAmpPx * smoothScale * heightFraction
                val phase = phaseOffset.value
                val invWaveReach = 1f / waveReach

                val t0 = (totalProgressPx * invWaveReach).coerceIn(0f, 1f)
                val env0 = minEnvelope + envSpan * (0.5f * (1f + kotlin.math.cos(t0 * pi)))
                cachedPath.moveTo(0f, centerY + kotlin.math.sin((-totalProgressPx * k) - phase) * (baseAmp * env0))

                var x = step
                while (x < totalProgressPx) {
                    val dist = totalProgressPx - x
                    val taper = (dist * invWaveReach).coerceIn(0f, 1f)
                    val env = minEnvelope + envSpan * (0.5f * (1f + kotlin.math.cos(taper * pi)))
                    val angle = ((x - totalProgressPx) * k) - phase
                    cachedPath.lineTo(x, centerY + kotlin.math.sin(angle) * (baseAmp * env))
                    x += step
                }
                cachedPath.lineTo(totalProgressPx, centerY + kotlin.math.sin(-phase) * baseAmp)

                drawPath(
                    path = cachedPath,
                    color = activeColor,
                    style = cachedStroke
                )
            }

            // 2. Draw unplayed straight line segment with rounded cap and terminal dot kept inside bounds.
            val capInset = strokeWidth / 2f
            val dotRadius = strokeWidth * 0.9f
            val lineEndX = (totalWidth - capInset).coerceAtLeast(0f)
            if (totalProgressPx < lineEndX) {
                drawLine(
                    color = inactiveColor,
                    start = Offset(totalProgressPx, centerY),
                    end = Offset(lineEndX, centerY),
                    strokeWidth = strokeWidth,
                    cap = StrokeCap.Round
                )
                // Terminal subtle dot at the end matching screenshot
                drawCircle(
                    color = inactiveColor,
                    radius = dotRadius,
                    center = Offset((totalWidth - dotRadius).coerceAtLeast(capInset), centerY)
                )
            }

            // 3. Vertical Bar Thumb `|` matching Metrolist and screenshot
            val barHalfHeight = 11.dp.toPx()
            val barWidth = 4.dp.toPx()
            val thumbHalf = barWidth / 2f
            val thumbX = totalProgressPx.coerceIn(thumbHalf, (totalWidth - thumbHalf).coerceAtLeast(thumbHalf))

            drawLine(
                color = activeColor,
                start = Offset(thumbX, centerY - barHalfHeight),
                end = Offset(thumbX, centerY + barHalfHeight),
                strokeWidth = barWidth,
                cap = StrokeCap.Round,
            )
        }
    }
}
