/*
 * Adapted from Metrolist (GPL-3.0): ui/components/lyrics/LyricsScrollAnimation.kt
 * (spring curve only; Metrolist's scroll animation itself is replaced by the Mochy scroller).
 * Some UI stuff inside of this file are using YouLyPlus code under MIT code
 */

package app.vitune.android.ui.screens.player.metrolist

import androidx.compose.animation.core.CubicBezierEasing
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

internal val LyPlusScrollEasing = CubicBezierEasing(0.41f, 0f, 0.12f, 0.99f)

private val springCache = LinkedHashMap<Long, LyPlusSpring>(64)

internal fun lyPlusSpringFor(
    durationMs: Long,
    zeta: Float = SPRING_ZETA_DEFAULT,
): LyPlusSpring {
    val durKey = ((durationMs.coerceAtLeast(1L) + 5L) / 10L * 10L).toInt().coerceAtLeast(10)
    val clampedZeta = (kotlin.math.round(zeta.coerceIn(0.3f, 0.97f) * 50f) / 50f)
    val zetaKey = (clampedZeta * 100f).roundToInt()
    val cacheKey = (durKey.toLong() shl 16) or (zetaKey.toLong() and 0xFFFFL)
    springCache.remove(cacheKey)?.let {
        springCache[cacheKey] = it
        return it
    }
    if (springCache.size >= 64) {
        val eldest = springCache.keys.iterator()
        if (eldest.hasNext()) {
            eldest.next()
            eldest.remove()
        }
    }
    return LyPlusSpring(durKey.toFloat(), clampedZeta).also { springCache[cacheKey] = it }
}

internal class LyPlusSpring(
    private val peakMs: Float,
    zeta: Float = SPRING_ZETA_DEFAULT,
    settleRatio: Float = 1.5f,
) {
    private val tailMs = peakMs * settleRatio
    private val peakValue: Float
    val totalMs: Float = peakMs + tailMs

    init {
        val peakS = peakMs / 1000.0
        val omegaD = PI / peakS
        val omega0 = omegaD / sqrt(1.0 - zeta * zeta)
        val decayRate = zeta * omega0
        val dt = 1.0 / 120.0
        var pv = 1.0
        var t = 0.0
        while (t <= peakS) {
            pv = 1.0 - exp(-decayRate * t) * (cos(omegaD * t) + (decayRate / omegaD) * sin(omegaD * t))
            t += dt
        }
        peakValue = pv.toFloat()
    }

    fun value(tMs: Float): Float =
        when {
            tMs <= 0f -> 0f
            tMs >= totalMs -> 1f
            tMs < peakMs -> peakValue * LyPlusScrollEasing.transform(tMs / peakMs)
            else -> {
                val u = (tMs - peakMs) / tailMs
                1f + (peakValue - 1f) * 0.5f * (1f + cos(PI.toFloat() * u))
            }
        }
}
