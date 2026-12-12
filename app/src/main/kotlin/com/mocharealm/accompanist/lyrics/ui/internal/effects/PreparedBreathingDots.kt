package com.mocharealm.accompanist.lyrics.ui.internal.effects

import com.mocharealm.accompanist.lyrics.ui.composable.lyrics.KaraokeBreathingDotsDefaults

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt

private val GapEase = CubicBezierEasing(0.25f, 0.1f, 0.25f, 1f)

/** How big the dots get at the top of the last-beat jump. */
private const val JumpScale = 1.35f

/**
 * The jump: quick off the mark, then slowing towards the top but never stopping dead (it still
 * moves at a quarter of the average speed when it gets there).
 */
private fun jumpEase(t: Float) = 0.75f * (1f - (1f - t) * (1f - t) * (1f - t)) + 0.25f * t

/** The final shrink: lingers at first, then drops away very fast. */
private fun shrinkEase(t: Float) = t * t * t

/** Static phase boundaries ported from feature-text-engine renderer/draw.rs. */
internal class PreparedBreathingDots(
    startMs: Int,
    endMs: Int,
    defaults: KaraokeBreathingDotsDefaults,
) {
    val number = defaults.number.coerceIn(1, 8)
    val duration = (endMs.toLong() - startMs).coerceAtLeast(1).toFloat()
    private val start = startMs
    private val valid = endMs > startMs
    private val enter = defaults.enterDurationMs.coerceAtLeast(1).toFloat()
    private val dip = defaults.preExitDipAndRiseDuration.coerceAtLeast(1).toFloat()
    private val still = defaults.preExitStillDuration.coerceAtLeast(0).toFloat()
    private val exit = defaults.exitDurationMs.coerceAtLeast(1).toFloat()
    private val factor = (duration / (enter + dip + still + exit)).coerceAtMost(1f)
    val enterEnd = enter * factor
    val exitStart = duration - exit * factor
    val stillStart = exitStart - still * factor
    val dipStart = stillStart - dip * factor
    private val breathingDuration = (dipStart - enterEnd).coerceAtLeast(0f)
    private val hasBreathing = breathingDuration > 16f
    private val halfCycles =
        (breathingDuration / 1500f).roundToInt().coerceAtLeast(1).let {
            if (it % 2 == 0) it + 1 else it
        }
    private val period = 2f * breathingDuration / halfCycles
    private val dotSpan = (exitStart - enterEnd).coerceAtLeast(1f) / number

    fun elapsed(timeMs: Int) = (timeMs.toLong() - start).toFloat()

    fun scale(time: Float): Float =
        when {
            !valid -> 0f
            time < enterEnd -> smooth(time / enterEnd) * if (hasBreathing) 0.72f else 0.85f
            hasBreathing && time < dipStart ->
                0.80f - 0.08f * cos((time - enterEnd) / period * 2f * PI.toFloat())
            time < dipStart -> 0.85f
            time < stillStart -> {
                val t = ((time - dipStart) / (stillStart - dipStart).coerceAtLeast(0.000001f)).coerceIn(0f, 1f)
                0.80f + (JumpScale - 0.80f) * jumpEase(t)
            }
            time < exitStart -> JumpScale
            else -> {
                val t = ((time - exitStart) / (duration - exitStart).coerceAtLeast(0.000001f)).coerceIn(0f, 1f)
                JumpScale * (1f - shrinkEase(t))
            }
        }

    fun alpha(time: Float): Float =
        when {
            !valid -> 0f
            time < enterEnd -> smooth(time / enterEnd)
            time < exitStart -> 1f
            else -> 1f - shrinkEase(((time - exitStart) / (duration - exitStart).coerceAtLeast(0.000001f)).coerceIn(0f, 1f))
        }

    fun dotAlpha(index: Int, time: Float) =
        0.2f + 0.8f * ((time - enterEnd - dotSpan * index) / dotSpan).coerceIn(0f, 1f)

    fun visibility(time: Float): Float =
        when {
            !valid || time < 0f || time >= duration -> 0f
            time < exitStart -> smooth(time / 220f)
            else -> 1f - shrinkEase(((time - exitStart) / (duration - exitStart).coerceAtLeast(0.000001f)).coerceIn(0f, 1f))
        }

    private fun smooth(value: Float): Float {
        val t = value.coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }
}
