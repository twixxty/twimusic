package com.mocharealm.accompanist.lyrics.ui.internal.effects

import com.mocharealm.accompanist.lyrics.ui.composable.lyrics.KaraokeBreathingDotsDefaults

import androidx.compose.animation.core.CubicBezierEasing
import kotlin.math.PI
import kotlin.math.cos

private val DotsEaseInOut = CubicBezierEasing(0.75f, 0f, 0.25f, 1f)
private const val ENTER_FRACTION = 0.15f
private const val MAX_ENTER_MS = 800f
private const val PRE_EXIT_OFFSET_MS = 650f
private const val RISE_DURATION_MS = 400f
private const val EXIT_DURATION_MS = 250f
private const val BREATHING_PERIOD_MS = 2800f
private const val BREATHING_RAMP_MS = 1500f
private const val PULSE_DEPTH = 0.1f
private const val RISE_BASE_SCALE = 0.8f
private const val RISE_PEAK_SCALE = 1.1f
private const val DOT_MIN_ALPHA = 0.4f
private const val DOT_ALPHA_SPAN = 0.6f

/** Precomputed interlude dots timeline matching the exact phase, pulse, rise, and exit curves. */
class PreparedBreathingDots(
    startMs: Int,
    endMs: Int,
    defaults: KaraokeBreathingDotsDefaults,
) {
    val number = defaults.number.coerceIn(1, 8)
    val duration = (endMs.toLong() - startMs).coerceAtLeast(0L).toFloat()
    private val start = startMs
    private val valid = duration > 0f
    private val enterDuration = (duration * ENTER_FRACTION).coerceAtMost(MAX_ENTER_MS).coerceAtLeast(1f)
    val enterEnd = enterDuration
    val dipStart = (duration - PRE_EXIT_OFFSET_MS).coerceAtLeast(enterEnd)
    val stillStart = dipStart + RISE_DURATION_MS
    val exitStart = stillStart
    private val exitEnd = exitStart + EXIT_DURATION_MS
    private val pulseDuration = (dipStart - enterEnd).coerceAtLeast(0f)
    private val dotSpan = if (pulseDuration > 0f) pulseDuration / number else 0f
    private val initialPhase = PI.toFloat() - (pulseDuration / BREATHING_PERIOD_MS) * 2f * PI.toFloat()

    fun elapsed(timeMs: Int) = (timeMs.toLong() - start).toFloat()

    fun scale(time: Float): Float =
        when {
            !valid || time < 0f -> 0f
            time < enterEnd -> smooth(time / enterDuration)
            time < dipStart -> {
                val dt = time - enterEnd
                val phase = (dt / BREATHING_PERIOD_MS) * 2f * PI.toFloat() + initialPhase
                val ramp = (dt / BREATHING_RAMP_MS).coerceAtMost(1f)
                1f - (1f - cos(phase)) * (ramp * PULSE_DEPTH)
            }
            time < exitStart -> {
                val p = DotsEaseInOut.transform(((time - dipStart) / RISE_DURATION_MS).coerceIn(0f, 1f))
                RISE_BASE_SCALE + p * (RISE_PEAK_SCALE - RISE_BASE_SCALE)
            }
            time < exitEnd -> {
                val p = 1f - DotsEaseInOut.transform(((time - exitStart) / EXIT_DURATION_MS).coerceIn(0f, 1f))
                RISE_PEAK_SCALE * p
            }
            else -> 0f
        }

    fun alpha(time: Float): Float =
        when {
            !valid || time < 0f -> 0f
            time < enterEnd -> smooth(time / enterDuration)
            time < exitStart -> 1f
            time < exitEnd -> 1f - DotsEaseInOut.transform(((time - exitStart) / EXIT_DURATION_MS).coerceIn(0f, 1f))
            else -> 0f
        }

    fun dotAlpha(index: Int, time: Float): Float =
        when {
            !valid || time < 0f -> DOT_MIN_ALPHA
            pulseDuration > 0f && time >= enterEnd && time < dipStart -> {
                val p = ((time - (enterEnd + index * dotSpan)) / dotSpan).coerceIn(0f, 1f)
                DOT_MIN_ALPHA + DOT_ALPHA_SPAN * p
            }
            pulseDuration <= 0f && time < exitStart -> {
                val span = (duration / number).coerceAtLeast(1f)
                val p = ((time - index * span) / span).coerceIn(0f, 1f)
                DOT_MIN_ALPHA + DOT_ALPHA_SPAN * p
            }
            time >= dipStart -> 1f
            else -> DOT_MIN_ALPHA
        }

    fun visibility(time: Float): Float =
        when {
            !valid || time < 0f || time >= exitEnd -> 0f
            time < enterEnd -> smooth(time / enterDuration)
            time < exitStart -> 1f
            else -> 1f - DotsEaseInOut.transform(((time - exitStart) / EXIT_DURATION_MS).coerceIn(0f, 1f))
        }

    private fun smooth(value: Float): Float {
        val t = value.coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }
}
