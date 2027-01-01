package app.vitune.android.ui.screens.player

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import android.graphics.Bitmap
import android.graphics.Canvas as AndroidCanvas
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Canvas as ComposeCanvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextPainter
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.ResolvedTextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.vitune.android.service.durationTextToMillis
import app.vitune.core.ui.utils.songBundle
import app.vitune.android.Database
import app.vitune.android.LocalPlayerServiceBinder
import app.vitune.android.lyrics.LyricsEntry
import app.vitune.android.lyrics.LyricsUtils
import app.vitune.android.models.Lyrics
import app.vitune.android.preferences.PlayerPreferences
import app.vitune.android.utils.BitmapBlur
import app.vitune.android.utils.semiBold
import app.vitune.core.ui.LocalAppearance
import com.mocharealm.accompanist.lyrics.ui.internal.rendering.CaptionBlurCache
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/** A word that is sung for at least this long gets the glow treatment in the full lyrics view. */
private const val LONG_WORD_MS = 1000L

/** How long after a line's last word we keep it on screen before treating it as a gap. */
private const val LINE_LINGER_MS = 2500L

private val BraccatoEase = CubicBezierEasing(0.25f, 0.1f, 0.25f, 1f)
private val BraccatoEaseInOut = CubicBezierEasing(0.42f, 0f, 0.58f, 1f)
private val BraccatoEaseOut = CubicBezierEasing(0f, 0f, 0.58f, 1f)

private enum class ResolvedActiveLineStyle {
    Apple,
    Accompanist,
    Braccato,
    Expressive,
    Simple,
    None,
}

private fun resolveActiveLineStyle(
    animationStyle: PlayerPreferences.LyricsAnimationStyle = PlayerPreferences.lyricsAnimationStyle
): ResolvedActiveLineStyle = when (animationStyle) {
    PlayerPreferences.LyricsAnimationStyle.Apple -> ResolvedActiveLineStyle.Apple
    PlayerPreferences.LyricsAnimationStyle.Accompanist -> ResolvedActiveLineStyle.Accompanist
    PlayerPreferences.LyricsAnimationStyle.Braccato -> ResolvedActiveLineStyle.Braccato
    PlayerPreferences.LyricsAnimationStyle.Expressive -> ResolvedActiveLineStyle.Expressive
    PlayerPreferences.LyricsAnimationStyle.Simple -> ResolvedActiveLineStyle.Simple
    PlayerPreferences.LyricsAnimationStyle.None -> ResolvedActiveLineStyle.None
}

private data class ActiveLineStyleSpec(
    val splitLongWords: Boolean,
    val supportsBlur: Boolean,
    val supportsZoomOut: Boolean,
    val supportsGlow: Boolean,
    val supportsBounce: Boolean,
    val glowBlurFactor: Float,
)

private fun ResolvedActiveLineStyle.toActiveSpec(): ActiveLineStyleSpec = when (this) {
    ResolvedActiveLineStyle.Apple -> ActiveLineStyleSpec(
        splitLongWords = true,
        supportsBlur = true,
        supportsZoomOut = true,
        supportsGlow = true,
        supportsBounce = true,
        glowBlurFactor = 0.30f,
    )
    ResolvedActiveLineStyle.Accompanist -> ActiveLineStyleSpec(
        splitLongWords = true,
        supportsBlur = true,
        supportsZoomOut = true,
        supportsGlow = true,
        supportsBounce = true,
        glowBlurFactor = 0.28f,
    )
    ResolvedActiveLineStyle.Braccato -> ActiveLineStyleSpec(
        splitLongWords = true,
        supportsBlur = true,
        supportsZoomOut = true,
        supportsGlow = true,
        supportsBounce = true,
        glowBlurFactor = 0.36f,
    )
    ResolvedActiveLineStyle.Expressive -> ActiveLineStyleSpec(
        splitLongWords = true,
        supportsBlur = true,
        supportsZoomOut = true,
        supportsGlow = true,
        supportsBounce = true,
        glowBlurFactor = 0.34f,
    )
    ResolvedActiveLineStyle.Simple -> ActiveLineStyleSpec(
        splitLongWords = true,
        supportsBlur = true,
        supportsZoomOut = true,
        supportsGlow = false,
        supportsBounce = false,
        glowBlurFactor = 0f,
    )
    ResolvedActiveLineStyle.None -> ActiveLineStyleSpec(
        splitLongWords = false,
        supportsBlur = false,
        supportsZoomOut = false,
        supportsGlow = false,
        supportsBounce = false,
        glowBlurFactor = 0f,
    )
}

private fun resolveStyleForText(text: String, style: TextStyle): TextStyle {
    var foundRtl = false
    var i = 0
    while (i < text.length) {
        val dir = Character.getDirectionality(text[i])
        if (dir == Character.DIRECTIONALITY_LEFT_TO_RIGHT) break
        if (dir == Character.DIRECTIONALITY_RIGHT_TO_LEFT || dir == Character.DIRECTIONALITY_RIGHT_TO_LEFT_ARABIC) {
            foundRtl = true
            break
        }
        i++
    }
    return if (foundRtl) {
        style.copy(textDirection = androidx.compose.ui.text.style.TextDirection.Rtl)
    } else {
        style
    }
}

private data class WordMotion(
    val scaleX: Float = 1f,
    val scaleY: Float = 1f,
    val liftY: Float = 0f,
)

private val NeutralWordMotion = WordMotion()

private fun appleEmphasisSpring(tSec: Float, responseSec: Float): Float {
    if (tSec <= 0f) return 0f
    val omega = 2f * PI.toFloat() * tSec / max(0.001f, responseSec)
    return 1f - (1f + omega) * exp(-omega)
}

private fun appleEmphasisGlowOpacity(fraction: Float): Float = when {
    fraction <= 0f || fraction >= 1f -> 0f
    fraction < 0.15f -> 0.8f * fraction / 0.15f
    fraction < 0.30f -> 0.8f + 0.2f * (fraction - 0.15f) / 0.15f
    fraction < 0.60f -> 1f - 0.7f * (fraction - 0.30f) / 0.30f
    else -> 0.3f * (1f - fraction) / 0.40f
}

private fun expressiveWordWobbleLocal(elapsedMs: Float): Float =
    if (elapsedMs in 0f..750f) {
        if (elapsedMs < 125f) elapsedMs / 125f
        else (1f - (elapsedMs - 125f) / 625f).coerceAtLeast(0f)
    } else {
        0f
    }

private fun softEdgePx(
    style: ResolvedActiveLineStyle,
    fontSizePx: Float,
    density: Density,
    wordW: Float
): Float = with(density) {
    when (style) {
        ResolvedActiveLineStyle.Apple -> min(fontSizePx * 1.0f, wordW * 0.65f).coerceAtLeast(4f)
        ResolvedActiveLineStyle.Accompanist,
        ResolvedActiveLineStyle.Simple -> min(14.dp.toPx(), wordW * 0.45f).coerceAtLeast(4f)
        ResolvedActiveLineStyle.Expressive -> min(10.dp.toPx(), wordW * 0.30f).coerceAtLeast(3f)
        ResolvedActiveLineStyle.Braccato -> min(10.dp.toPx(), wordW * 0.30f).coerceAtLeast(3f)
        ResolvedActiveLineStyle.None -> 0f
    }
}

private fun computeWordGlowAlpha(
    style: ResolvedActiveLineStyle,
    wordStartMs: Long,
    wordDurMs: Long,
    nowMs: Long,
    progress: Float,
    lightInk: Boolean,
): Float {
    val elapsed = (nowMs - wordStartMs).toFloat()
    if (elapsed < 0f) return 0f
    val dur = max(1f, wordDurMs.toFloat())
    val ramp = (progress / 0.25f).coerceIn(0f, 1f)
    val raw = when (style) {
        ResolvedActiveLineStyle.Apple -> {
            val spanMs = max(600f, dur * 2f)
            val fraction = (elapsed / spanMs).coerceIn(0f, 1f)
            0.60f * appleEmphasisGlowOpacity(fraction) * ramp
        }
        ResolvedActiveLineStyle.Accompanist -> {
            if (elapsed <= dur) {
                0.55f * sin(progress * PI.toFloat()).coerceIn(0f, 1f)
            } else {
                val tail = ((elapsed - dur) / 550f).coerceIn(0f, 1f)
                0.55f * 0.28f * (1f - tail) * (1f - tail)
            }
        }
        ResolvedActiveLineStyle.Braccato -> {
            val totalGlow = max(1200f, dur * 1.2f)
            val fadeInMs = min(330f, dur * 0.25f).coerceAtLeast(1f)
            val fadeOutStart = max(dur * 0.72f, totalGlow - 500f)
            val fadeOutDur = max(300f, totalGlow - fadeOutStart)
            when {
                elapsed < fadeInMs -> 0.55f * BraccatoEase.transform((elapsed / fadeInMs).coerceIn(0f, 1f))
                elapsed < fadeOutStart -> 0.55f
                elapsed < totalGlow -> {
                    val t = ((elapsed - fadeOutStart) / fadeOutDur).coerceIn(0f, 1f)
                    0.55f * (1f - BraccatoEaseOut.transform(t))
                }
                else -> 0f
            }
        }
        ResolvedActiveLineStyle.Expressive -> {
            // Match Expressive.kt's sharp attack/release impact glow during the word itself.
            if (elapsed > dur) {
                0f
            } else {
                val p = progress.coerceIn(0f, 1f)
                val fadeFactor = (p * 5f).coerceIn(0f, 1f) * ((1f - p) * 8f).coerceIn(0f, 1f)
                (fadeFactor * 0.62f).coerceIn(0f, 0.62f)
            }
        }
        ResolvedActiveLineStyle.Simple,
        ResolvedActiveLineStyle.None -> 0f
    }
    val themeFactor = if (lightInk) 0.42f else 1f
    return (raw * themeFactor).coerceIn(0f, 1f)
}

/** Braccato.kt WOBBLE_MODE = 1: subtle horizontal nudge + X-stretch (no vertical hop). */
private fun braccatoGroupWobble(elapsedMs: Float, fontSizePx: Float): Pair<Float, Float> {
    if (elapsedMs !in 0f..1000f) return 0f to 1f
    val p = BraccatoEase.transform((elapsedMs / 1000f).coerceIn(0f, 1f))
    return when {
        p < 0.125f -> {
            val u = p / 0.125f
            (0.05f * fontSizePx * u) to (1f + 0.025f * u)
        }
        p < 0.75f -> {
            val v = BraccatoEaseInOut.transform((p - 0.125f) / 0.625f)
            (0.05f * fontSizePx * (1f - v)) to (1.025f - 0.025f * v)
        }
        else -> 0f to 1f
    }
}

/** Expressive.kt damped spring crescendo used for sustained/long words. */
private fun expressiveCrescendo(
    isLong: Boolean,
    elapsedMs: Float,
    wDurEffMs: Float,
    progress: Float,
): Float {
    if (!isLong || elapsedMs < 0f) return 0f
    return if (elapsedMs <= wDurEffMs) {
        val p = progress.coerceIn(0f, 1f)
        0.06f * (1f - exp(-3.5f * p) * cos(5.0f * p * PI.toFloat()) * (1f - p))
    } else {
        val pOut = ((elapsedMs - wDurEffMs) / 600f).coerceIn(0f, 1f)
        if (pOut >= 1f) 0f
        else 0.06f * exp(-3.5f * pOut) * cos(5.0f * pOut * PI.toFloat()) * (1f - pOut)
    }
}

/** How long after word start a word should remain on the per-letter renderer so motion settles smoothly. */
private fun wordFxActiveMs(
    style: ResolvedActiveLineStyle,
    isLong: Boolean,
    wordLen: Int,
    wordDurMs: Long,
    bounceEnabled: Boolean,
): Float {
    if (!bounceEnabled) return 0f
    val dur = max(100f, wordDurMs.toFloat())
    return when (style) {
        ResolvedActiveLineStyle.Braccato -> {
            val wobbleMs = if (wordLen <= 20) 760f else 0f
            min(2400f, max(wobbleMs, dur * 0.9f + 900f))
        }
        ResolvedActiveLineStyle.Expressive -> {
            val holdMs = if (isLong) dur + 600f else dur
            min(2400f, max(750f, holdMs))
        }
        ResolvedActiveLineStyle.Apple -> {
            if (!isLong) 0f
            else {
                val responseSec = min(3f, max(0.001f, dur / 1000f))
                val holdSec = min(0.6f, responseSec * 0.5f)
                min(2400f, max(600f, holdSec * 1000f + responseSec * 2000f))
            }
        }
        ResolvedActiveLineStyle.Accompanist,
        ResolvedActiveLineStyle.Simple,
        ResolvedActiveLineStyle.None -> 0f
    }
}

private fun computeWordMotion(
    style: ResolvedActiveLineStyle,
    isLong: Boolean,
    bounceEnabled: Boolean,
    wordStartMs: Long,
    wordDurMs: Long,
    nowMs: Long,
    progress: Float,
    fontSizePx: Float,
): WordMotion {
    if (!bounceEnabled) return NeutralWordMotion
    val elapsed = (nowMs - wordStartMs).toFloat()
    if (elapsed < 0f) return NeutralWordMotion
    val dur = max(100f, wordDurMs.toFloat())
    return when (style) {
        ResolvedActiveLineStyle.Apple -> {
            if (!isLong) return NeutralWordMotion
            val responseSec = min(3f, max(0.001f, dur / 1000f))
            val holdSec = min(0.6f, responseSec * 0.5f)
            val tSec = elapsed / 1000f
            val sp = appleEmphasisSpring(tSec, responseSec)
            val pulse = sp * (1f - appleEmphasisSpring(tSec - holdSec, responseSec))
            val spanMs = max(600f, holdSec * 1000f + responseSec * 2000f)
            val settle = 1f - (((elapsed / spanMs).coerceIn(0f, 1f) - 0.7f) / 0.3f).coerceIn(0f, 1f)
            WordMotion(
                scaleX = 1f + 0.10f * pulse,
                scaleY = 1f + 0.10f * pulse,
                liftY = -0.05f * fontSizePx * sp * settle - 0.035f * fontSizePx * pulse
            )
        }
        ResolvedActiveLineStyle.Accompanist -> {
            if (!isLong) return NeutralWordMotion
            val arc = sin(progress * PI.toFloat()).coerceIn(0f, 1f)
            val s = 1f + 0.06f * arc
            val lift = -0.025f * fontSizePx * arc
            WordMotion(scaleX = s, scaleY = s, liftY = lift)
        }
        // Braccato fallback (RTL / joining scripts): horizontal stretch only, zero vertical hop.
        ResolvedActiveLineStyle.Braccato -> {
            val (_, sx) = braccatoGroupWobble(elapsed, fontSizePx)
            WordMotion(scaleX = sx, scaleY = 1f, liftY = 0f)
        }
        // Expressive fallback (RTL / joining scripts): baseline-anchored scale pop, zero vertical hop.
        ResolvedActiveLineStyle.Expressive -> {
            val wobble = expressiveWordWobbleLocal(elapsed)
            val cresc = expressiveCrescendo(isLong, elapsed, dur, progress)
            WordMotion(
                scaleX = 1f + wobble * 0.025f + cresc,
                scaleY = 1f + wobble * 0.015f + cresc,
                liftY = 0f
            )
        }
        ResolvedActiveLineStyle.Simple,
        ResolvedActiveLineStyle.None -> NeutralWordMotion
    }
}

private fun splitGraphemes(text: String): List<String> = buildList {
    var index = 0
    while (index < text.length) {
        val start = index++
        if (text[start].isHighSurrogate() && index < text.length && text[index].isLowSurrogate()) {
            index++
        }
        while (
            index < text.length &&
            text[index].category in setOf(
                CharCategory.NON_SPACING_MARK,
                CharCategory.COMBINING_SPACING_MARK,
                CharCategory.ENCLOSING_MARK
            )
        ) {
            index++
        }
        add(text.substring(start, index))
    }
}

private fun canAnimatePerLetter(wordText: String, rtl: Boolean): Boolean {
    if (rtl || wordText.isEmpty() || wordText.length > 32) return false
    for (ch in wordText) {
        // Keep RTL and joining/shaping scripts (Arabic, Hebrew, Indic, Thai, etc.) intact.
        if (ch in '\u0590'..'\u0DFF' || ch in '\uFB1D'..'\uFEFF') return false
    }
    return true
}

private class WordGlyph(
    val layout: TextLayoutResult,
    val xOffsetInLine: Float,
    val width: Float,
    val height: Float,
    val baseline: Float,
    val normX: Float,
)

private class WordGlyphs(
    val glyphs: Array<WordGlyph>,
    val wordCenterX: Float,
)

private class WordGlyphsCache(
    private val measurer: TextMeasurer,
    private val style: TextStyle,
) {
    private val entries = LinkedHashMap<Long, WordGlyphs>(24, 0.75f, true)

    fun obtain(
        chunk: LineChunk,
        wordIndex: Int,
        chunkLayout: TextLayoutResult,
        rtl: Boolean,
    ): WordGlyphs? {
        if (wordIndex !in 0 until chunk.wordCount) return null
        val key = (chunk.key.toLong() shl 20) or wordIndex.toLong()
        entries[key]?.let { return it }

        val start = chunk.wordStart[wordIndex].coerceIn(0, chunk.text.length)
        val end = chunk.wordEnd[wordIndex].coerceIn(start, chunk.text.length)
        val wordText = chunk.text.substring(start, end)
        if (!canAnimatePerLetter(wordText, rtl)) return null

        val clusters = splitGraphemes(wordText)
        if (clusters.isEmpty()) return null

        val (wordL, wordR) = chunkLayout.wordSpan(chunk, wordIndex)
        val midX = (wordL + wordR) * 0.5f
        val halfW = max(1f, (wordR - wordL) * 0.5f)
        val resolvedStyle = resolveStyleForText(wordText, style)

        var charPos = start
        val glyphs = Array(clusters.size) { idx ->
            val cluster = clusters[idx]
            val gLayout = measurer.measure(
                text = cluster,
                style = resolvedStyle,
                overflow = TextOverflow.Visible,
                softWrap = false,
                maxLines = 1
            )
            val xInLine = chunkLayout.getHorizontalPosition(charPos.coerceIn(0, chunk.text.length), usePrimaryDirection = true)
            charPos += cluster.length
            val w = gLayout.size.width.toFloat()
            val h = gLayout.size.height.toFloat()
            val normX = if (clusters.size == 1) 0f else ((xInLine + w * 0.5f - midX) / halfW).coerceIn(-1f, 1f)
            WordGlyph(
                layout = gLayout,
                xOffsetInLine = xInLine,
                width = w,
                height = h,
                baseline = gLayout.firstBaseline,
                normX = normX
            )
        }
        val result = WordGlyphs(glyphs = glyphs, wordCenterX = midX)
        entries[key] = result
        if (entries.size > 24) {
            val eldest = entries.entries.iterator()
            if (eldest.hasNext()) {
                eldest.next()
                eldest.remove()
            }
        }
        return result
    }

    fun clear() {
        entries.clear()
    }
}

private fun DrawScope.drawPerLetterWord(
    style: ResolvedActiveLineStyle,
    glyphsData: WordGlyphs,
    lineX: Float,
    lineTop: Float,
    wordStartOffset: Float,
    wordWidth: Float,
    wordLen: Int,
    wordDurMs: Long,
    isLongWord: Boolean,
    bounceEnabled: Boolean,
    elapsedMs: Float,
    progress: Float,
    fontSizePx: Float,
    textColor: Color,
    dimmedColor: Color,
    useCleanStyle: Boolean,
) {
    val glyphs = glyphsData.glyphs
    val n = glyphs.size
    if (n == 0) return
    val wDurEff = max(100f, wordDurMs.toFloat())
    val unlitColor = if (useCleanStyle) dimmedColor else textColor.copy(alpha = 0f)

    when (style) {
        ResolvedActiveLineStyle.Braccato -> {
            val (wobbleTx, wobbleSx) = if (bounceEnabled && wordLen <= 20) {
                braccatoGroupWobble(elapsedMs, fontSizePx)
            } else {
                0f to 1f
            }
            val swipeDur = wDurEff * 1.6f
            val lead = wDurEff * 0.1f
            val edgeLen = 0.1f * n
            val elapsedForSwipe = if (progress >= 0.999f) swipeDur else elapsedMs * 1.15f
            val groupPivotX = lineX + glyphsData.wordCenterX

            translate(left = wobbleTx, top = 0f) {
                scale(scaleX = wobbleSx, scaleY = 1f, pivot = Offset(groupPivotX, lineTop)) {
                    for (i in 0 until n) {
                        val g = glyphs[i]
                        val begin = (swipeDur * ((i.toFloat() / n) - (-0.1f)) / 1.6f).coerceIn(0f, swipeDur)
                        val finish = (swipeDur * (((i + 1f) / n) - (-0.2f)) / 1.6f).coerceIn(0f, swipeDur)
                        val e0 = if (progress >= 0.999f) {
                            1.1f
                        } else {
                            val tt = (elapsedForSwipe + lead).coerceIn(begin, finish)
                            val start = -0.2f + 1.6f * tt / swipeDur
                            start * n - i
                        }

                        var waveTy = 0f
                        var waveScale = 1f
                        if (bounceEnabled) {
                            val windowDur = max(finish - begin, 1f)
                            val touched = begin - lead
                            val lit = touched + windowDur
                            val rise = 900f * 0.4f
                            val waveDelay = if (lit - rise > touched) touched else lit - rise
                            val waveDur = if (lit - rise > touched) (lit - touched) / 0.4f else 900f
                            val local = elapsedMs - waveDelay
                            if (local > 0f) {
                                val wp = local / waveDur
                                val peakScale = if (isLongWord) 1.11f else 1f
                                if (wp < 0.4f) {
                                    val v = BraccatoEaseInOut.transform(wp / 0.4f)
                                    waveTy = -0.05f * fontSizePx * v
                                    waveScale = 1f + (peakScale - 1f) * v
                                } else if (wp < 1f) {
                                    val v = BraccatoEaseOut.transform((wp - 0.4f) / 0.6f)
                                    // Settle smoothly to 0f so transitioning to the settled line pass never snaps.
                                    waveTy = -0.05f * fontSizePx * (1f - v)
                                    waveScale = peakScale + (1f - peakScale) * v
                                }
                            }
                        }

                        val gx = lineX + g.xOffsetInLine
                        translate(left = gx, top = lineTop + waveTy) {
                            scale(scaleX = waveScale, scaleY = waveScale, pivot = Offset(g.width * 0.5f, g.height * 0.5f)) {
                                if (e0 >= 1f) {
                                    drawText(g.layout, color = textColor, topLeft = Offset.Zero)
                                } else if (e0 + edgeLen <= 0f) {
                                    if (useCleanStyle) drawText(g.layout, color = dimmedColor, topLeft = Offset.Zero)
                                } else {
                                    val x0 = e0 * g.width
                                    val x1 = max(x0 + 0.5f, (e0 + edgeLen) * g.width)
                                    val brush = Brush.horizontalGradient(
                                        0f to textColor,
                                        1f to unlitColor,
                                        startX = x0,
                                        endX = x1
                                    )
                                    drawText(g.layout, brush = brush, topLeft = Offset.Zero)
                                }
                            }
                        }
                    }
                }
            }
        }
        ResolvedActiveLineStyle.Expressive -> {
            val wobble = if (bounceEnabled) expressiveWordWobbleLocal(elapsedMs) else 0f
            val cresc = if (bounceEnabled) expressiveCrescendo(isLongWord, elapsedMs, wDurEff, progress) else 0f
            val wProg = if (progress >= 0.999f) 2f else elapsedMs / wDurEff

            for (i in 0 until n) {
                val g = glyphs[i]
                val charLp = if (progress >= 0.999f) {
                    1f
                } else {
                    ((wProg - i.toFloat() / n) * n).coerceIn(0f, 1f)
                }
                val nudgeScale = if (bounceEnabled && charLp > 0f && charLp < 1f) {
                    0.055f * sin(charLp * PI.toFloat()) * exp(-3f * charLp)
                } else {
                    0f
                }
                val sx = 1f + wobble * 0.025f + cresc + nudgeScale * 0.3f
                val sy = 1f + wobble * 0.015f + cresc + nudgeScale
                val gx = lineX + g.xOffsetInLine

                translate(left = gx, top = lineTop) {
                    scale(scaleX = sx, scaleY = sy, pivot = Offset(g.width * 0.5f, g.baseline)) {
                        if (charLp >= 0.99f) {
                            drawText(g.layout, color = textColor, topLeft = Offset.Zero)
                        } else if (charLp <= 0f) {
                            if (useCleanStyle) drawText(g.layout, color = dimmedColor, topLeft = Offset.Zero)
                        } else {
                            val edgeWidth = max(1f, g.width * 0.18f)
                            val edgeStart = (g.width + edgeWidth) * charLp - edgeWidth
                            val brush = Brush.horizontalGradient(
                                0f to textColor,
                                1f to unlitColor,
                                startX = edgeStart,
                                endX = edgeStart + edgeWidth
                            )
                            drawText(g.layout, brush = brush, topLeft = Offset.Zero)
                        }
                    }
                }
            }
        }
        ResolvedActiveLineStyle.Apple -> {
            val gradientWidth = max(4f, fontSizePx * 1.0f)
            val wipeStartX = (wordStartOffset - gradientWidth) + (wordWidth + gradientWidth) * progress
            val wipeEndX = wipeStartX + gradientWidth

            val doEmphasis = bounceEnabled && isLongWord
            var sp = 0f
            var pulse = 0f
            var settle = 1f
            if (doEmphasis) {
                val responseSec = min(3f, max(0.001f, wDurEff / 1000f))
                val holdSec = min(0.6f, responseSec * 0.5f)
                val tSec = elapsedMs / 1000f
                sp = appleEmphasisSpring(tSec, responseSec)
                pulse = sp * (1f - appleEmphasisSpring(tSec - holdSec, responseSec))
                val spanMs = max(600f, holdSec * 1000f + responseSec * 2000f)
                settle = 1f - (((elapsedMs / spanMs).coerceIn(0f, 1f) - 0.7f) / 0.3f).coerceIn(0f, 1f)
            }

            for (i in 0 until n) {
                val g = glyphs[i]
                val gx = lineX + g.xOffsetInLine
                val shift = if (doEmphasis) g.normX * 0.05f * fontSizePx * pulse else 0f
                val lift = if (doEmphasis) -0.05f * fontSizePx * sp * settle else 0f
                val rise = if (doEmphasis) -0.035f * fontSizePx * pulse else 0f
                val sc = if (doEmphasis) 1f + 0.10f * pulse else 1f

                translate(left = gx + shift, top = lineTop + lift + rise) {
                    scale(scaleX = sc, scaleY = sc, pivot = Offset(g.width * 0.5f, g.height * 0.5f)) {
                        if (progress >= 0.999f || wipeStartX >= gx + g.width) {
                            drawText(g.layout, color = textColor, topLeft = Offset.Zero)
                        } else if (wipeEndX <= gx) {
                            if (useCleanStyle) drawText(g.layout, color = dimmedColor, topLeft = Offset.Zero)
                        } else {
                            val localStart = wipeStartX - gx
                            val brush = Brush.horizontalGradient(
                                0f to textColor,
                                1f to unlitColor,
                                startX = localStart,
                                endX = localStart + gradientWidth
                            )
                            drawText(g.layout, brush = brush, topLeft = Offset.Zero)
                        }
                    }
                }
            }
        }
        else -> Unit
    }
}

/**
 * Renders the halo glow for a SINGLE word into an isolated ARGB_8888 bitmap by rasterizing only
 * that word's own substring in opaque white and blurring it with [BitmapBlur.blurArgb]. Because
 * the full line's TextLayoutResult is never passed to Skia with a Shadow, it is impossible for a
 * long glowing word to bleed glow across the rest of the line, and works reliably across Android 8-16.
 */
private class IsolatedWordGlowCache(
    private val measurer: TextMeasurer,
    private val style: TextStyle,
    private val blurRadiusPx: Float,
) {
    private class Entry(
        val layout: TextLayoutResult,
        val bitmap: ImageBitmap,
        val padPx: Float,
        val logicalWidthPx: Float,
        val logicalHeightPx: Float,
    )

    private val entries = LinkedHashMap<Long, Entry>(16, 0.75f, true)
    private var lastTintColor = Color.Unspecified
    private var cachedTintFilter: ColorFilter? = null

    private fun tintFilterFor(color: Color): ColorFilter {
        val opaque = color.copy(alpha = 1f)
        val cached = cachedTintFilter
        if (cached != null && opaque == lastTintColor) return cached
        return ColorFilter.tint(opaque).also {
            cachedTintFilter = it
            lastTintColor = opaque
        }
    }

    private fun obtain(chunk: LineChunk, wordIndex: Int): Entry? {
        if (blurRadiusPx <= 0.5f || wordIndex !in 0 until chunk.wordCount) return null
        val key = (chunk.key.toLong() shl 20) or wordIndex.toLong()
        entries[key]?.let { return it }

        val start = chunk.wordStart[wordIndex].coerceIn(0, chunk.text.length)
        val end = chunk.wordEnd[wordIndex].coerceIn(start, chunk.text.length)
        val wordText = chunk.text.substring(start, end)
        if (wordText.isBlank()) return null

        val wordStyle = resolveStyleForText(wordText, style).copy(color = Color.White)
        val wordLayout = measurer.measure(
            text = wordText,
            style = wordStyle,
            overflow = TextOverflow.Visible,
            softWrap = false,
            maxLines = 1
        )
        val sigma = max(1.5f, blurRadiusPx)
        val padPx = max(sigma * 2.5f, 16f)
        val logicalW = max(2f, wordLayout.size.width + padPx * 2f)
        val logicalH = max(2f, wordLayout.size.height + padPx * 2f)
        val downscale = max(1f, sigma / 3f)
        val scale = min(1f / downscale, 256f / max(logicalW, logicalH))
        val bmpW = ceil(logicalW * scale).toInt().coerceIn(2, 256)
        val bmpH = ceil(logicalH * scale).toInt().coerceIn(2, 256)
        val scaleX = bmpW.toFloat() / logicalW
        val scaleY = bmpH.toFloat() / logicalH

        val androidBmp = Bitmap.createBitmap(bmpW, bmpH, Bitmap.Config.ARGB_8888)
        val androidCanvas = AndroidCanvas(androidBmp)
        androidCanvas.scale(scaleX, scaleY)
        androidCanvas.translate(padPx, padPx)
        TextPainter.paint(ComposeCanvas(androidCanvas), wordLayout)

        val pixels = IntArray(bmpW * bmpH)
        androidBmp.getPixels(pixels, 0, bmpW, 0, 0, bmpW, bmpH)
        val sigmaScaled = max(1.0f, sigma * (scaleX + scaleY) * 0.5f)
        BitmapBlur.blurArgb(pixels, bmpW, bmpH, sigmaScaled)

        var maxAlpha = 0
        for (i in pixels.indices) {
            val a = pixels[i] ushr 24
            if (a > maxAlpha) maxAlpha = a
        }
        if (maxAlpha in 1..234) {
            val boost = (235f / maxAlpha.toFloat()).coerceIn(1f, 3.2f)
            for (i in pixels.indices) {
                val p = pixels[i]
                val a = p ushr 24
                if (a != 0) {
                    val boosted = (a * boost).roundToInt().coerceIn(0, 255)
                    pixels[i] = (boosted shl 24) or 0x00FFFFFF
                }
            }
        }
        androidBmp.setPixels(pixels, 0, bmpW, 0, 0, bmpW, bmpH)
        val bmp = androidBmp.asImageBitmap()
        bmp.prepareToDraw()

        val entry = Entry(
            layout = wordLayout,
            bitmap = bmp,
            padPx = padPx,
            logicalWidthPx = logicalW,
            logicalHeightPx = logicalH
        )
        entries[key] = entry
        if (entries.size > 16) {
            val eldest = entries.entries.iterator()
            if (eldest.hasNext()) {
                eldest.next()
                eldest.remove()
            }
        }
        return entry
    }

    fun DrawScope.drawWordGlow(
        chunk: LineChunk,
        wordIndex: Int,
        lineX: Float,
        lineTop: Float,
        wordLeft: Float,
        wordRight: Float,
        color: Color,
        alpha: Float,
    ) {
        if (alpha <= 0.01f) return
        val entry = obtain(chunk, wordIndex) ?: return
        val centeredLeft = lineX + (wordLeft + wordRight - entry.layout.size.width) * 0.5f
        drawImage(
            image = entry.bitmap,
            dstOffset = IntOffset(
                x = (centeredLeft - entry.padPx).roundToInt(),
                y = (lineTop - entry.padPx).roundToInt()
            ),
            dstSize = IntSize(
                width = entry.logicalWidthPx.roundToInt(),
                height = entry.logicalHeightPx.roundToInt()
            ),
            alpha = (color.alpha * alpha).coerceIn(0f, 1f),
            colorFilter = tintFilterFor(color),
            filterQuality = FilterQuality.Medium
        )
    }

    fun clear() {
        entries.clear()
    }
}

/**
 * One on-screen line: a run of words from a lyric line. Lines are split in front of every run of
 * long (glowing) words, so a held word starts a fresh line, and two long words in a row share
 * that single break.
 */
private class LineChunk(
    val key: Int,
    val text: String,
    val wordStart: IntArray,
    val wordEnd: IntArray,
    val wordTimeMs: LongArray,
    val wordDurMs: LongArray,
    val wordLong: BooleanArray,
    /** True for lines without word timing: shown whole, scrolled across the line if too long. */
    val lineSynced: Boolean
) {
    val wordCount get() = wordTimeMs.size

    /** When the next on-screen line (of this lane) starts; used to fit the fade-out in the gap. */
    var nextStartMs: Long = Long.MAX_VALUE

    val endMs get() = wordTimeMs[wordCount - 1] + wordDurMs[wordCount - 1]
}

private class ParsedLines(
    val starts: LongArray,
    val ends: LongArray,
    val chunks: List<List<LineChunk>>,
    /** Long pauses as [start, end] in ms, where the three-dot loader is shown. */
    val gaps: List<LongArray>
)

private data class LineCursor(val line: Int, val chunk: Int, val revealed: Int, val done: Boolean)

private class GhostLine(
    val chunk: LineChunk,
    val layout: TextLayoutResult,
    val fromX: Float,
    val toX: Float,
    val durMs: Int,
    val fromScale: Float = 0.98f,
    val slideDir: Float = 1f,
    val startAlpha: Float = 1f,
    val blurCache: CaptionBlurCache = CaptionBlurCache()
)

private class RetiringGhost(
    val ghost: GhostLine,
    val progressAnim: Animatable<Float, AnimationVector1D>,
    val fadeAnim: Animatable<Float, AnimationVector1D>,
    val blurProgressAnim: Animatable<Float, AnimationVector1D> = Animatable(0f),
    val blurReady: BooleanArray = BooleanArray(1)
)

private class RawWord(val text: String, val startMs: Long, val endMs: Long, val trailingSpace: Boolean)

private class ParsedPair(
    val main: ParsedLines,
    val secondary: ParsedLines?,
    val background: ParsedLines?
)

private fun splitOverlappingMainLines(source: List<LyricsEntry>): Pair<List<LyricsEntry>, List<LyricsEntry>> {
    val mainEntries = source.filter { !it.isBackground }.sortedBy { it.time }
    val primary = ArrayList<LyricsEntry>(mainEntries.size)
    val secondary = ArrayList<LyricsEntry>()

    var hasPrimary = false
    var primaryStart = 0L
    var primaryEnd = 0L
    var hasSecondary = false
    var secondaryEnd = 0L

    mainEntries.forEachIndexed { index, entry ->
        val nextTime = mainEntries.getOrNull(index + 1)?.time ?: (entry.time + 6000L)
        val start = entry.words?.firstOrNull()?.let { (it.startTime * 1000).toLong() } ?: entry.time
        val end = entry.words?.lastOrNull()?.let {
            maxOf((it.startTime * 1000).toLong(), (it.endTime * 1000).toLong())
        } ?: (start + (nextTime - start).coerceIn(600L, 8000L))

        val primaryRemaining = primaryEnd - start
        val primaryDuration = (primaryEnd - primaryStart).coerceAtLeast(1L)
        if (
            hasPrimary &&
            primaryRemaining > 600L &&
            primaryRemaining.toFloat() / primaryDuration > 0.30f &&
            (!hasSecondary || start >= secondaryEnd)
        ) {
            secondary.add(entry)
            secondaryEnd = end
            hasSecondary = true
        } else {
            primary.add(entry)
            primaryStart = start
            primaryEnd = end
            hasPrimary = true
        }
    }
    return primary to secondary
}

private fun buildLines(
    entries: List<LyricsEntry>,
    background: Boolean,
    gapsOverride: List<LongArray>? = null,
    splitLongWords: Boolean = true
): ParsedLines {
    var keyCounter = 0
    val starts = LongArray(entries.size)
    val ends = LongArray(entries.size)
    val chunks = ArrayList<List<LineChunk>>(entries.size)

    entries.forEachIndexed { index, entry ->
        val nextTime = entries.getOrNull(index + 1)?.time ?: (entry.time + 6000L)
        starts[index] = entry.time

        val hasRealTimings = !entry.words.isNullOrEmpty()
        // Background vocals come wrapped in brackets; Apple Music-style display drops them.
        fun clean(text: String) =
            if (background) text.replace("(", "").replace(")", "") else text

        val words: List<RawWord> = if (hasRealTimings) {
            entry.words!!.mapNotNull {
                val text = clean(it.text).trim()
                if (text.isEmpty()) null
                else RawWord(
                    text = text,
                    startMs = (it.startTime * 1000).toLong(),
                    endMs = maxOf((it.startTime * 1000).toLong(), (it.endTime * 1000).toLong()),
                    trailingSpace = it.hasTrailingSpace
                )
            }
        } else {
            // Line sync only: one "word" spanning the whole line (no made-up word timing).
            val text = clean(entry.text).trim()
            if (text.isEmpty()) emptyList()
            else listOf(
                RawWord(text, entry.time, entry.time + (nextTime - entry.time).coerceIn(600L, 8000L), false)
            )
        }

        if (words.isEmpty()) {
            ends[index] = nextTime
            chunks.add(emptyList())
            return@forEachIndexed
        }

        if (hasRealTimings) {
            starts[index] = words.first().startMs
        }
        ends[index] = maxOf(words.last().endMs, starts[index])

        val lineChunks = ArrayList<LineChunk>()
        var current = ArrayList<RawWord>()
        var previousLong = false

        fun flush() {
            if (current.isEmpty()) return
            val sb = StringBuilder()
            val wordStart = IntArray(current.size)
            val wordEnd = IntArray(current.size)
            val wordTime = LongArray(current.size)
            val wordDur = LongArray(current.size)
            val wordLong = BooleanArray(current.size)
            current.forEachIndexed { i, word ->
                wordStart[i] = sb.length
                sb.append(word.text)
                wordEnd[i] = sb.length
                wordTime[i] = word.startMs
                wordDur[i] = (word.endMs - word.startMs).coerceAtLeast(0L)
                wordLong[i] = hasRealTimings && wordDur[i] >= LONG_WORD_MS
                if (word.trailingSpace) sb.append(' ')
            }
            lineChunks.add(LineChunk(keyCounter++, sb.toString().trimEnd(), wordStart, wordEnd, wordTime, wordDur, wordLong, !hasRealTimings))
            current = ArrayList()
        }

        for (word in words) {
            val isLong = hasRealTimings && word.endMs - word.startMs >= LONG_WORD_MS
            // Break once in front of a run of long words (disabled in Clean style).
            if (splitLongWords && isLong && !previousLong) flush()
            current.add(word)
            previousLong = isLong
        }
        flush()
        chunks.add(lineChunks)
    }

    // Link every chunk to the one after it so a fade-out knows how much room it has.
    val flat = chunks.flatten()
    for (i in 0 until flat.size - 1) flat[i].nextStartMs = flat[i + 1].wordTimeMs[0]

    // Long pauses (instrumental breaks) for the loader dots: from a moment after a line ends (or
    // right after the start) until the next line begins.
    val gaps = gapsOverride ?: ArrayList<LongArray>().also { list ->
        if (!background) {
            var previousEnd = -1L
            for (i in entries.indices) {
                if (chunks[i].isEmpty()) continue
                val from = if (previousEnd < 0) 300L else previousEnd + 800L
                if (starts[i] - from >= 3500L) list.add(longArrayOf(from, starts[i]))
                previousEnd = ends[i]
            }
        }
    }

    return ParsedLines(starts, ends, chunks, gaps)
}

private fun ParsedLines.gapAt(position: Long): LongArray? =
    gaps.firstOrNull { position >= it[0] && position < it[1] }

private fun ParsedLines.cursorAt(position: Long): LineCursor? {
    var lo = 0
    var hi = starts.size - 1
    var index = -1
    while (lo <= hi) {
        val mid = (lo + hi) ushr 1
        if (starts[mid] <= position) {
            index = mid
            lo = mid + 1
        } else hi = mid - 1
    }
    if (index < 0) return null

    while (index >= 0) {
        val lineChunks = chunks[index]
        if (lineChunks.isNotEmpty() && position <= ends[index] + LINE_LINGER_MS) {
            var chunkIndex = 0
            for (i in lineChunks.indices) {
                if (lineChunks[i].wordTimeMs[0] <= position) chunkIndex = i else break
            }
            val chunk = lineChunks[chunkIndex]
            var revealed = 0
            for (time in chunk.wordTimeMs) if (time <= position) revealed++ else break
            if (revealed > 0) {
                val last = chunk.wordCount - 1
                val done = position >= chunk.wordTimeMs[last] + chunk.wordDurMs[last]
                return LineCursor(index, chunkIndex, revealed, done)
            }
        }
        index--
    }
    return null
}

// Compute visual horizontal bounds across every glyph in the word so RTL, Arabic ligatures, and
// diacritics stay accurate and left <= right always holds.
private fun TextLayoutResult.wordSpan(chunk: LineChunk, word: Int): Pair<Float, Float> {
    val length = layoutInput.text.length
    if (length == 0) return 0f to 0f
    val start = chunk.wordStart[word].coerceIn(0, length)
    val end = chunk.wordEnd[word].coerceIn(start, length)
    if (start >= end) {
        val x = getHorizontalPosition(start, usePrimaryDirection = true)
        return x to x
    }
    var minX = Float.POSITIVE_INFINITY
    var maxX = Float.NEGATIVE_INFINITY
    for (i in start until end) {
        val box = getBoundingBox(i)
        if (box.right > box.left) {
            if (box.left < minX) minX = box.left
            if (box.right > maxX) maxX = box.right
        }
    }
    if (!minX.isFinite() || !maxX.isFinite()) {
        val x = getHorizontalPosition(start, usePrimaryDirection = true)
        return x to x
    }
    return minX to maxX
}

private fun TextLayoutResult.isRtl() = getParagraphDirection(0) == ResolvedTextDirection.Rtl

private fun LyricsEntry.romanizedOrSelf(): LyricsEntry {
    val words = this.words
    val wordRoms = this.wordRomanizationsFlow.value
    if (!words.isNullOrEmpty() && wordRoms != null && wordRoms.size == words.size) {
        val newWords = words.mapIndexedNotNull { idx, w ->
            val rom = wordRoms[idx]?.trim() ?: w.text
            if (rom.isEmpty()) return@mapIndexedNotNull null
            w.copy(
                text = rom,
                hasTrailingSpace = idx < words.lastIndex && (w.hasTrailingSpace || rom != w.text)
            )
        }
        val rebuilt = buildString {
            newWords.forEachIndexed { idx, w ->
                append(w.text)
                if (w.hasTrailingSpace && idx < newWords.lastIndex) append(' ')
            }
        }
        return copy(text = rebuilt.ifBlank { text }, words = newWords.ifEmpty { null })
    }

    val romanizedLine = this.romanizedTextFlow.value?.trim()?.takeIf { it.isNotBlank() }
        ?: return this
    if (words.isNullOrEmpty()) {
        return copy(text = romanizedLine, words = null)
    }
    val romTokens = romanizedLine.split(Regex("\\s+")).filter { it.isNotEmpty() }
    if (romTokens.size == words.size) {
        val newWords = words.mapIndexed { idx, w ->
            w.copy(text = romTokens[idx], hasTrailingSpace = idx < words.lastIndex)
        }
        return copy(text = romTokens.joinToString(" "), words = newWords)
    }
    return copy(
        time = (words.first().startTime * 1000).toLong(),
        text = romanizedLine,
        words = listOf(
            app.vitune.android.lyrics.WordTimestamp(
                text = romanizedLine,
                startTime = words.first().startTime,
                endTime = words.last().endTime,
                hasTrailingSpace = false
            )
        )
    )
}

/**
 * The active lyric line shown above the song title while the full lyrics page is closed.
 *
 * Each word is wiped in smoothly in reading order (left-to-right or right-to-left for RTL scripts)
 * around the centre of the screen. Once the line reaches the edges it keeps scrolling so the newest
 * word stays in view. A finished line is blurred and dimmed straight away and tucked behind the
 * next one. Background vocals get their own smaller line above the main one.
 *
 * The blur is the same cached, off-thread blur as the lyrics view (no live GPU blur), and nothing
 * redraws between words except the short animations.
 *
 * Lyrics come from the local cache only (they are saved once fetched or preloaded), and the whole
 * thing is skipped when [enabled] is false or the setting is off.
 */
@Composable
fun PlayerLyricsLine(
    mediaId: String,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    ignorePreference: Boolean = false,
    /** A single small line for the mini player (no background vocals, no second lane). */
    compact: Boolean = false,
    allowBackground: Boolean = true,
    edgePadding: Dp = 24.dp
) {
    val active = enabled && (
        ignorePreference ||
            if (compact) PlayerPreferences.lyricsMiniPlayer else PlayerPreferences.lyricsPlayerLine
        )
    val (_, typography) = LocalAppearance.current
    val context = androidx.compose.ui.platform.LocalContext.current
    val binder = LocalPlayerServiceBinder.current

    val lyrics by produceState<Lyrics?>(initialValue = null, mediaId, active) {
        if (!active) {
            value = null
            return@produceState
        }
        withContext(Dispatchers.IO) {
            kotlinx.coroutines.flow.combine(
                Database.lyrics(mediaId),
                app.vitune.android.lyrics.LyricsHelper.sessionLyrics
            ) { dbLyrics, session ->
                dbLyrics ?: session[mediaId]
            }.distinctUntilChanged().collect { value = it }
        }
    }

    LaunchedEffect(mediaId, active) {
        if (!active || mediaId.isBlank()) return@LaunchedEffect
        val item = binder?.player?.currentMediaItem?.takeIf { it.mediaId == mediaId } ?: return@LaunchedEffect
        if (!lyrics?.synced.isNullOrBlank()) return@LaunchedEffect
        withContext(Dispatchers.IO) {
            val metadata = item.mediaMetadata
            val rawTitle = metadata.title?.toString().orEmpty()
            val title = if (mediaId.startsWith(app.vitune.android.service.LOCAL_KEY_PREFIX)) {
                rawTitle.substringBeforeLast('.').trim()
            } else {
                rawTitle
            }
            val artist = metadata.artist?.toString().orEmpty()
            val durationSeconds = (metadata.extras?.songBundle?.durationText.durationTextToMillis() / 1000L)
                .toInt()
                .coerceAtLeast(0)
            app.vitune.android.lyrics.LyricsHelper.fetchAndSaveLyricsIfMissing(
                context = context.applicationContext,
                videoId = mediaId,
                title = title,
                artist = artist,
                durationSeconds = durationSeconds,
                album = metadata.albumTitle?.toString(),
                mediaItem = item
            )
        }
    }

    val synced = lyrics?.synced
    val syncMode = PlayerPreferences.lyricsPlayerLineSync
    val useRomanized = PlayerPreferences.lyricsPlayerLineRomanized
    val isCleanLineStyle = PlayerPreferences.lyricsPlayerLineStyle == PlayerPreferences.LyricsLineStyle.Clean
    val lineStyle = resolveActiveLineStyle(PlayerPreferences.lyricsAnimationStyle)
    val styleSpec = lineStyle.toActiveSpec()
    val isNoneLineStyle = lineStyle == ResolvedActiveLineStyle.None
    val splitLong = !isCleanLineStyle && styleSpec.splitLongWords
    val staticMode = false
    val startTime = lyrics?.startTime ?: 0L
    val parsed by produceState<ParsedPair?>(initialValue = null, mediaId, synced, syncMode, useRomanized, splitLong, isNoneLineStyle) {
        value = withContext(Dispatchers.Default) {
            val rawEntries = synced
                ?.takeIf { it.isNotBlank() && !LyricsUtils.isInstrumentalPlaceholder(it) }
                ?.let { runCatching { LyricsUtils.parseLyrics(it) }.getOrNull() }
                ?: return@withContext null
            val romanizedEntries = if (useRomanized) {
                runCatching { LyricsUtils.applyRomanization(rawEntries) }
                rawEntries.map { it.romanizedOrSelf() }
            } else {
                rawEntries
            }
            val entries = if (syncMode == PlayerPreferences.LyricsLineSync.Word && !isNoneLineStyle) {
                romanizedEntries
            } else {
                // Line / None: drop the word timings so every line is shown whole.
                romanizedEntries.map { it.copy(words = null) }
            }
            val allMain = entries.filter { !it.isBackground }.sortedBy { it.time }
            val (primaryEntries, secondaryEntries) = splitOverlappingMainLines(entries)
            val allMainGaps = if (secondaryEntries.isNotEmpty()) {
                buildLines(allMain, background = false, splitLongWords = splitLong).gaps
            } else {
                null
            }
            val main = buildLines(primaryEntries, background = false, gapsOverride = allMainGaps, splitLongWords = splitLong)
                .takeIf { lines -> lines.chunks.any { it.isNotEmpty() } }
                ?: return@withContext null
            val secondary = secondaryEntries
                .takeIf { it.isNotEmpty() }
                ?.let { buildLines(it, background = false, splitLongWords = splitLong) }
                ?.takeIf { lines -> lines.chunks.any { it.isNotEmpty() } }
            val background = buildLines(entries.filter { it.isBackground }.sortedBy { it.time }, background = true, splitLongWords = splitLong)
                .takeIf { lines -> lines.chunks.any { it.isNotEmpty() } }
            ParsedPair(main, secondary, background)
        }
    }

    if (compact) {
        val hasLines = active && parsed != null
        DisposableEffect(hasLines, mediaId) {
            MiniPlayerLyricsState.available = hasLines
            onDispose { MiniPlayerLyricsState.available = false }
        }
    } else if (!ignorePreference) {
        val hasLines = active && parsed != null
        DisposableEffect(hasLines, mediaId) {
            PlayerLyricsLineState.available = hasLines
            onDispose { PlayerLyricsLineState.available = false }
        }
    }

    AnimatedVisibility(
        visible = active && parsed != null,
        enter = fadeIn(tween(200)) + expandVertically(tween(150, easing = FastOutSlowInEasing)),
        exit = fadeOut(tween(200)) + shrinkVertically(tween(200, easing = FastOutSlowInEasing)),
        modifier = modifier
    ) {
        parsed?.let { pair ->
            if (compact) {
                CompactLyrics(
                    pair = pair,
                    startTime = startTime,
                    active = active,
                    mediaId = mediaId,
                    style = typography.xs.semiBold,
                    staticMode = staticMode
                )
                return@let
            }
            Column(modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp)) {
                // The background-vocals row keeps its height for the whole song, so the player
                // layout never jumps when a background line starts or ends.
                val blur = PlayerPreferences.lyricsPlayerLineBlur && !staticMode && !isCleanLineStyle && styleSpec.supportsBlur
                val optimisedBlur = android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.S ||
                    PlayerPreferences.lyricsOptimizedAndroid12
                val glowEnabled = PlayerPreferences.lyricsGlow && styleSpec.supportsGlow && !staticMode
                val bounceEnabled = PlayerPreferences.lyricsBounce && styleSpec.supportsBounce && !staticMode
                val endAlpha = if (blur) 0.4f else 0f
                val laneStyle = if (isCleanLineStyle) {
                    typography.m.copy(
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-0.5).sp,
                        fontFeatureSettings = "liga 0",
                    )
                } else {
                    typography.m.semiBold
                }
                if (allowBackground && pair.background != null) LyricsLane(
                    lines = pair.background,
                    startTime = startTime,
                    active = active,
                    mediaId = mediaId,
                    style = typography.xs.semiBold,
                    laneHeight = 24.dp,
                    laneAlpha = 0.7f,
                    ghostEndAlpha = endAlpha,
                    ghostVanishMs = 350, // blurred and dimmed briefly, then fades away
                    doneHoldMs = 350, // wait briefly before blurring/deactivating
                    blurEnabled = blur,
                    optimisedBlur = optimisedBlur,
                    showGapLoader = false,
                    glowEnabled = false,
                    bounceEnabled = false,
                    edgePadding = edgePadding
                )
                var primaryVisible by remember(mediaId, pair.main) { mutableStateOf(false) }
                var secondaryVisible by remember(mediaId, pair.secondary) { mutableStateOf(false) }
                // "Shown" = the line is still being sung; unlike "visible" it ends the moment the
                // line starts blurring away, which is when two lines merge back into one.
                var primaryShown by remember(mediaId, pair.main) { mutableStateOf(false) }
                var secondaryShown by remember(mediaId, pair.secondary) { mutableStateOf(false) }
                val bothVisible = secondaryVisible && primaryVisible
                // Which lane holds the newer line. The older line sits on top; when it finishes
                // the newer one rises into its place and the next line enters from below, so two
                // overlapping lines read as one continuous upward swap.
                var lowerIsSecondary by remember(mediaId, pair.main) { mutableStateOf(true) }
                val primaryPos = remember(mediaId, pair.main) { Animatable(0f) }
                val secondaryPos = remember(mediaId, pair.main) { Animatable(0f) }
                LaunchedEffect(primaryShown, secondaryShown, lowerIsSecondary) {
                    val both = primaryShown && secondaryShown
                    val swapSpring = tween<Float>(SWAP_MS, easing = FastOutSlowInEasing)
                    val primaryTarget = if (!both) 0f else if (lowerIsSecondary) -1f else 1f
                    val secondaryTarget = if (!both) 0f else if (lowerIsSecondary) 1f else -1f
                    coroutineScope {
                        launch {
                            // A newcomer starts below its slot so it rises into place.
                            if (both && !lowerIsSecondary && primaryPos.value == 0f) primaryPos.snapTo(1.9f)
                            primaryPos.animateTo(primaryTarget, swapSpring)
                        }
                        launch {
                            if (both && lowerIsSecondary && secondaryPos.value == 0f) secondaryPos.snapTo(1.9f)
                            secondaryPos.animateTo(secondaryTarget, swapSpring)
                        }
                    }
                }
                val splitProgress by animateFloatAsState(
                    targetValue = if (primaryShown && secondaryShown) 1f else 0f,
                    animationSpec = tween(durationMillis = SWAP_MS, easing = FastOutSlowInEasing),
                    label = "dualLineSplit"
                )
                val dualContainerHeight by animateDpAsState(
                    targetValue = if (secondaryVisible) 58.dp else 38.dp,
                    animationSpec = tween(durationMillis = 400, easing = FastOutSlowInEasing),
                    label = "dualLineHeight"
                )
                val secondaryAlpha by animateFloatAsState(
                    targetValue = if (secondaryVisible) 1f else 0f,
                    animationSpec = tween(durationMillis = 200, easing = LinearEasing),
                    label = "secondaryAlpha"
                )
                val dualTextScale = if (isCleanLineStyle || isNoneLineStyle) 1f else 1f - 0.16f * splitProgress
                val splitOffsetPx = with(LocalDensity.current) { 13.dp.toPx() }

                Box(
                    contentAlignment = androidx.compose.ui.Alignment.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(dualContainerHeight)
                ) {
                    LyricsLane(
                        lines = pair.main,
                        startTime = startTime,
                        active = active,
                        mediaId = mediaId,
                        style = laneStyle,
                        laneHeight = 38.dp,
                        laneAlpha = 1f,
                        ghostEndAlpha = endAlpha,
                        ghostVanishMs = if (secondaryVisible) 0 else 1500,
                        doneHoldMs = 0,
                        blurEnabled = blur,
                        optimisedBlur = optimisedBlur,
                        showGapLoader = true,
                        glowEnabled = glowEnabled,
                        bounceEnabled = bounceEnabled,
                        fastVanish = secondaryVisible,
                        laneModifier = Modifier.graphicsLayer {
                            translationY = splitOffsetPx * primaryPos.value
                            scaleX = dualTextScale
                            scaleY = dualTextScale
                        },
                        onShownChanged = {
                            primaryShown = it
                            if (it && secondaryShown) lowerIsSecondary = false
                        },
                        instantLines = staticMode || isNoneLineStyle,
                        isLineAnimating = { primaryPos.isRunning },
                        edgePadding = edgePadding,
                        onActiveChanged = { primaryVisible = it }
                    )
                    if (pair.secondary != null) {
                        LyricsLane(
                            lines = pair.secondary,
                            startTime = startTime,
                            active = active,
                            mediaId = mediaId,
                            style = laneStyle,
                            laneHeight = 38.dp,
                            laneAlpha = 1f,
                            ghostEndAlpha = endAlpha,
                            ghostVanishMs = 0,
                            doneHoldMs = 0,
                            blurEnabled = blur,
                            optimisedBlur = optimisedBlur,
                            showGapLoader = false,
                            glowEnabled = glowEnabled,
                            bounceEnabled = bounceEnabled,
                            fastVanish = true,
                            laneModifier = Modifier.graphicsLayer {
                                translationY = splitOffsetPx * secondaryPos.value
                                scaleX = dualTextScale
                                scaleY = dualTextScale
                                alpha = secondaryAlpha
                            },
                            onShownChanged = {
                                secondaryShown = it
                                if (it && primaryShown) lowerIsSecondary = true
                            },
                            instantLines = staticMode || isNoneLineStyle,
                            isLineAnimating = { secondaryPos.isRunning },
                            edgePadding = edgePadding,
                            onActiveChanged = { secondaryVisible = it }
                        )
                    }
                }
            }
        }
    }
}

/** Lets the mini player know whether there is a lyric line to make room for. */
object MiniPlayerLyricsState {
    var available by androidx.compose.runtime.mutableStateOf(false)
    val shows get() = available && PlayerPreferences.lyricsMiniPlayer
    val extraHeight = 42.dp
}

/** Lets the player know whether the active lyrics line has synced lyrics to display and whether background vocals fit. */
object PlayerLyricsLineState {
    var available by androidx.compose.runtime.mutableStateOf(false)
    var allowBackground by androidx.compose.runtime.mutableStateOf(true)
    var controlsSpacerHeight by androidx.compose.runtime.mutableStateOf(0.dp)
    var controlsSpacerMeasured by androidx.compose.runtime.mutableStateOf(false)
}

/** One duration for the slide, the merge and the dim-out, so they move as one. */
private const val SWAP_MS = 520
private const val CLEAN_SLIDE_MS = 280

@Composable
private fun CompactLyrics(
    pair: ParsedPair,
    startTime: Long,
    active: Boolean,
    mediaId: String,
    style: TextStyle,
    staticMode: Boolean
) {
    val isCleanStyle = PlayerPreferences.lyricsPlayerLineStyle == PlayerPreferences.LyricsLineStyle.Clean
    val lineStyle = resolveActiveLineStyle(PlayerPreferences.lyricsAnimationStyle)
    val styleSpec = lineStyle.toActiveSpec()
    val isNoneStyle = lineStyle == ResolvedActiveLineStyle.None
    val blur = PlayerPreferences.lyricsPlayerLineBlur && !staticMode && !isCleanStyle && styleSpec.supportsBlur
    val glowEnabled = PlayerPreferences.lyricsGlow && styleSpec.supportsGlow && !staticMode
    val bounceEnabled = PlayerPreferences.lyricsBounce && styleSpec.supportsBounce && !staticMode
    val resolvedStyle = if (isCleanStyle) {
        style.copy(
            fontWeight = FontWeight.Bold,
            letterSpacing = (-0.5).sp,
            fontFeatureSettings = "liga 0",
        )
    } else {
        style
    }
    val optimisedBlur = android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.S ||
        PlayerPreferences.lyricsOptimizedAndroid12
    Box(
        contentAlignment = androidx.compose.ui.Alignment.Center,
        modifier = Modifier.fillMaxWidth().height(26.dp)
    ) {
        LyricsLane(
            lines = pair.main,
            startTime = startTime,
            active = active,
            mediaId = mediaId,
            style = resolvedStyle,
            laneHeight = 26.dp,
            laneAlpha = 0.9f,
            ghostEndAlpha = if (blur) 0.4f else 0f,
            ghostVanishMs = 600,
            doneHoldMs = 0,
            blurEnabled = blur,
            optimisedBlur = optimisedBlur,
            showGapLoader = true,
            glowEnabled = glowEnabled,
            bounceEnabled = bounceEnabled,
            instantLines = staticMode || isNoneStyle
        )
    }
}

@Composable
private fun LyricsLane(
    lines: ParsedLines,
    startTime: Long,
    active: Boolean,
    mediaId: String,
    style: TextStyle,
    laneHeight: Dp,
    laneAlpha: Float,
    ghostEndAlpha: Float,
    ghostVanishMs: Int,
    doneHoldMs: Int,
    blurEnabled: Boolean,
    optimisedBlur: Boolean,
    showGapLoader: Boolean,
    glowEnabled: Boolean,
    bounceEnabled: Boolean,
    fastVanish: Boolean = false,
    instantLines: Boolean = false,
    isLineAnimating: () -> Boolean = { false },
    edgePadding: Dp = 24.dp,
    laneModifier: Modifier = Modifier,
    onShownChanged: ((Boolean) -> Unit)? = null,
    onActiveChanged: ((Boolean) -> Unit)? = null
) {
    val binder = LocalPlayerServiceBinder.current
    val view = LocalView.current
    val density = LocalDensity.current
    val edgePad = with(density) { edgePadding.toPx() }
    val (colorPalette, _) = LocalAppearance.current

    var cursor by remember(mediaId, lines) { mutableStateOf<LineCursor?>(null) }
    var gap by remember(mediaId, lines) { mutableStateOf<LongArray?>(null) }
    var isPlaying by remember(binder?.player, active) { mutableStateOf(binder?.player?.isPlaying == true) }
    val playbackClockMs = remember(mediaId, lines) { mutableLongStateOf(0L) }

    // Frame-synced playback clock matching the full lyrics view: smooth linear progression
    // anchored to ExoPlayer's position with gentle drift correction (zero polling jitter).
    LaunchedEffect(binder?.player, lines, active, startTime) {
        val player = binder?.player
        if (!active || player == null) {
            cursor = null
            gap = null
            isPlaying = false
            return@LaunchedEffect
        }
        var anchored = false
        var smoothPosMs = 0.0
        var lastFrameNanos = 0L
        var lastRawPos = 0L
        while (isActive) {
            val visible = view.isShown
            val playing = player.isPlaying
            if (isPlaying != playing) {
                isPlaying = playing
                anchored = false
            }
            if (!visible) {
                anchored = false
                delay(150L)
                continue
            }
            if (playing) {
                val nowNanos = withFrameNanos { it }
                val rawPos = binder?.currentPlaybackPositionMs ?: player.currentPosition
                val real = (rawPos - startTime).toDouble()
                val speed = player.playbackParameters.speed.coerceAtLeast(0.1f).toDouble()
                if (!anchored ||
                    kotlin.math.abs(rawPos - lastRawPos) > 450L ||
                    kotlin.math.abs(real - smoothPosMs) > 450.0
                ) {
                    anchored = true
                    lastFrameNanos = nowNanos
                    lastRawPos = rawPos
                    smoothPosMs = real
                } else {
                    val dtMs = ((nowNanos - lastFrameNanos) / 1_000_000.0).coerceIn(0.0, 100.0)
                    lastFrameNanos = nowNanos
                    lastRawPos = rawPos
                    val baseDelta = dtMs * speed
                    val drift = real - (smoothPosMs + baseDelta)
                    // Keep progression strictly monotonic during playback so ExoPlayer polling lag
                    // never pulls words backwards; gently slow or speed up only when drift > 25ms.
                    val maxAdj = (baseDelta * 0.45).coerceAtLeast(0.0)
                    val adj = if (kotlin.math.abs(drift) > 25.0) {
                        (drift / 10.0).coerceIn(-maxAdj, maxAdj)
                    } else 0.0
                    smoothPosMs += (baseDelta + adj).coerceAtLeast(0.0)
                }
                val position = smoothPosMs.toLong()
                playbackClockMs.longValue = position
                val next = lines.cursorAt(position)
                if (next != cursor) cursor = next
                val currentGap = if (showGapLoader) lines.gapAt(position) else null
                if (currentGap !== gap) gap = currentGap
            } else {
                anchored = false
                val rawPos = binder?.currentPlaybackPositionMs ?: player.currentPosition
                val position = rawPos - startTime
                lastRawPos = rawPos
                smoothPosMs = position.toDouble()
                playbackClockMs.longValue = position
                val next = lines.cursorAt(position)
                if (next != cursor) cursor = next
                val currentGap = if (showGapLoader) lines.gapAt(position) else null
                if (currentGap !== gap) gap = currentGap
                delay(80L)
            }
        }
    }

    val measurer = rememberTextMeasurer()
    val textColor = colorPalette.text.copy(alpha = laneAlpha)
    val dotColor = colorPalette.text
    val useCleanStyle = PlayerPreferences.lyricsPlayerLineStyle == PlayerPreferences.LyricsLineStyle.Clean
    val lineStyle = resolveActiveLineStyle(PlayerPreferences.lyricsAnimationStyle)
    val styleSpec = lineStyle.toActiveSpec()
    val useNoneStyle = lineStyle == ResolvedActiveLineStyle.None
    val effectiveBlurEnabled = blurEnabled && !useCleanStyle && styleSpec.supportsBlur
    val fontSizePx = with(density) { style.fontSize.toPx() }
    val glowBlurPx = if (glowEnabled && styleSpec.glowBlurFactor > 0f) {
        (fontSizePx * styleSpec.glowBlurFactor).coerceIn(3f, 20f)
    } else {
        0f
    }
    val glowCache = remember(mediaId, lines, style, glowBlurPx) {
        if (glowBlurPx > 0.5f) IsolatedWordGlowCache(measurer, style, glowBlurPx) else null
    }
    val usePerLetterStyle = lineStyle == ResolvedActiveLineStyle.Apple ||
        lineStyle == ResolvedActiveLineStyle.Braccato ||
        lineStyle == ResolvedActiveLineStyle.Expressive
    val glyphsCache = remember(mediaId, lines, style, usePerLetterStyle) {
        if (usePerLetterStyle) WordGlyphsCache(measurer, style) else null
    }
    DisposableEffect(glowCache, glyphsCache) {
        onDispose {
            glowCache?.clear()
            glyphsCache?.clear()
        }
    }

    val measureChunk = remember(style, measurer) {
        { chunk: LineChunk ->
            measurer.measure(
                text = chunk.text,
                style = resolveStyleForText(chunk.text, style),
                overflow = TextOverflow.Visible,
                softWrap = false,
                maxLines = 1
            )
        }
    }

    var shown by remember(mediaId, lines) { mutableStateOf<LineChunk?>(null) }
    var ghost by remember(mediaId, lines) { mutableStateOf<GhostLine?>(null) }
    val fadingGhosts = remember(mediaId, lines) { mutableStateListOf<RetiringGhost>() }
    var revealed by remember(mediaId, lines) { mutableIntStateOf(0) }
    var widthPx by remember { mutableIntStateOf(0) }

    val offsetX = remember { Animatable(0f) }
    val zoomOutEnabled = PlayerPreferences.lyricsPlayerLineZoomOut && !useCleanStyle && styleSpec.supportsZoomOut
    val activeScale = remember { Animatable(if (zoomOutEnabled) 1.04f else 1f) }
    val lineEnterFade = remember { Animatable(1f) }
    val lineSlideY = remember { Animatable(0f) }
    var slideDirection by remember(mediaId, lines) { mutableStateOf(1f) }
    val reveal = remember { Animatable(1f) }
    val ghostProgress = remember { Animatable(1f) }
    val ghostFade = remember { Animatable(1f) }
    val ghostBlurProgress = remember { Animatable(0f) }
    // Set by the draw pass once the CPU-blurred copy of the finished line is ready to show.
    val blurReady = remember(mediaId, lines) { BooleanArray(1) }
    var ghostAnimFor by remember(mediaId, lines) { mutableStateOf<GhostLine?>(null) }
    val glow = remember { Animatable(0f) }
    var glowWord by remember(mediaId, lines) { mutableIntStateOf(-1) }
    // A long word keeps glowing (fading out slowly) after the next word has started.
    val glowOld = remember { Animatable(0f) }
    var glowOldWord by remember(mediaId, lines) { mutableIntStateOf(-1) }
    var glowOldTick by remember(mediaId, lines) { mutableIntStateOf(0) }
    val dots = remember { Animatable(0f) }
    var exitingGap by remember(mediaId, lines) { mutableStateOf<LongArray?>(null) }
    val dotsExit = remember { Animatable(1f) }
    val lastDotScale = remember(mediaId, lines) { floatArrayOf(0f) }
    val lastDotAlpha = remember(mediaId, lines) { floatArrayOf(0f) }
    val layerPaint = remember { Paint() }
    var animId by remember(mediaId, lines) { mutableIntStateOf(-1) }
    var positionedKey by remember(mediaId, lines) { mutableIntStateOf(-1) }
    var retired by remember(mediaId, lines) { mutableIntStateOf(-1) }
    val lastKey = remember(mediaId, lines) { intArrayOf(-1) }

    val blurPx = with(density) { 5.dp.toPx() }
    val fadeWidthPx = with(density) { 20.dp.toPx() }
    val fadeFraction = if (widthPx > 0) (fadeWidthPx / widthPx.toFloat()).coerceIn(0.03f, 0.10f) else 0.06f
    val actualFadePx = if (widthPx > 0) widthPx * fadeFraction else fadeWidthPx
    val trailingGapPx = with(density) { 6.dp.toPx() }
    // Keep the trailing end of scrolling lines past the fade zone so the edge fade never needs
    // to be toggled off mid-word or when scrolling finishes.
    val trailingPad = if (widthPx > 0) {
        max(edgePad, min(actualFadePx + trailingGapPx, widthPx * 0.4f))
    } else {
        edgePad
    }

    // Where the line sits: by the chosen alignment while it fits, and with its newest word kept
    // inside the trailing padding (clear of the fading edge) once it scrolls. `shownEdge` is the
    // active frontier inside `layout` (right edge of the newest word in LTR, left edge in RTL).
    val alignment = if (useCleanStyle) PlayerPreferences.LyricsLineAlignment.Left else PlayerPreferences.lyricsPlayerLineAlignment
    fun alignedOffset(shownEdge: Float, fullWidth: Float, rtl: Boolean): Float {
        val usable = widthPx - 2 * edgePad
        if (rtl) {
            val litSpan = (fullWidth - shownEdge).coerceAtLeast(0f)
            return when {
                fullWidth > usable && alignment == PlayerPreferences.LyricsLineAlignment.Center &&
                    litSpan > widthPx - 2 * trailingPad -> trailingPad - shownEdge
                fullWidth > usable && litSpan > widthPx - edgePad - trailingPad -> trailingPad - shownEdge
                fullWidth > usable -> widthPx - edgePad - fullWidth
                alignment == PlayerPreferences.LyricsLineAlignment.Left -> edgePad
                alignment == PlayerPreferences.LyricsLineAlignment.Right -> widthPx - edgePad - fullWidth
                else -> widthPx / 2f - (shownEdge + fullWidth) / 2f
            }
        }
        return when {
            fullWidth > usable && alignment == PlayerPreferences.LyricsLineAlignment.Center &&
                shownEdge > widthPx - 2 * trailingPad -> widthPx - trailingPad - shownEdge
            fullWidth > usable && shownEdge > widthPx - edgePad - trailingPad -> widthPx - trailingPad - shownEdge
            alignment == PlayerPreferences.LyricsLineAlignment.Left -> edgePad
            alignment == PlayerPreferences.LyricsLineAlignment.Right ->
                if (fullWidth <= usable) widthPx - edgePad - fullWidth else edgePad
            else -> edgePad + (usable - shownEdge) / 2f // grows from the centre
        }
    }

    // Where a finished line comes to rest: by the alignment if it fits, otherwise showing its end.
    fun restingOffset(chunk: LineChunk, layout: TextLayoutResult): Float {
        if (widthPx <= 0) return offsetX.value
        val fullWidth = layout.size.width.toFloat()
        val rtl = layout.isRtl()
        return alignedOffset(if (rtl) 0f else fullWidth, fullWidth, rtl)
    }

    fun retireCurrentGhost() {
        val old = ghost ?: return
        val own = ghostAnimFor === old
        val oldP = if (own) ghostProgress.value else 0f
        val oldFade = if (own) ghostFade.value else 1f
        val oldBlur = if (own) ghostBlurProgress.value else 0f
        if (oldFade > 0.01f) {
            fadingGhosts.add(
                RetiringGhost(
                    ghost = old,
                    progressAnim = Animatable(oldP),
                    fadeAnim = Animatable(oldFade),
                    blurProgressAnim = Animatable(oldBlur),
                    blurReady = booleanArrayOf(blurReady[0]),
                )
            )
        }
    }

    val finishedDim = remember(mediaId, lines) { Animatable(1f) }

    fun retireShownAsGhost(it: LineChunk, slideDir: Float = 1f, durationOverride: Int? = null) {
        retireCurrentGhost()
        val layout = measureChunk(it)
        val ghostDur = durationOverride ?: if (useCleanStyle) CLEAN_SLIDE_MS else 320
        ghost = GhostLine(
            it, layout, offsetX.value, restingOffset(it, layout), ghostDur,
            if (useCleanStyle) 1f else activeScale.value, slideDir,
            startAlpha = finishedDim.value
        )
    }

    LaunchedEffect(cursor) {
        val c = cursor
        val chunk = c?.let { lines.chunks.getOrNull(it.line)?.getOrNull(it.chunk) }

        if (chunk != null && c != null && chunk.key == retired && c.done) {
            // Already handed over to the finished-line layer; wait for the next line.
            return@LaunchedEffect
        }
        if (chunk?.key != retired) retired = -1

        // Keep the finished main line dimmed in place between lines until the next line activates
        // or an interlude gap starts (instead of sliding away immediately after its last word).
        val holdDuringShortPause = chunk == null && shown != null && gap == null &&
            !fastVanish && doneHoldMs == 0 &&
            playbackClockMs.longValue >= (shown?.endMs ?: 0L) - 500L
        if (holdDuringShortPause) {
            if (finishedDim.value > 0.36f) {
                finishedDim.animateTo(0.35f, tween(280, easing = FastOutSlowInEasing))
            }
            return@LaunchedEffect
        }

        if (chunk?.key != shown?.key) {
            val prev = shown
            slideDirection = if (prev != null && chunk != null && chunk.wordTimeMs[0] < prev.wordTimeMs[0]) {
                -1f
            } else {
                1f
            }
            // Pushed out by the next line (or by a gap): slide/fade the old one out now.
            prev?.let { retireShownAsGhost(it, slideDirection) }
            finishedDim.snapTo(1f)
            shown = chunk
        }
        revealed = c?.revealed ?: 0

        if (chunk != null && c != null && c.done && shown?.key == chunk.key) {
            if (!fastVanish && doneHoldMs == 0) {
                // Main single-line display: dim gently in place and wait for the next line or interlude.
                finishedDim.animateTo(0.35f, tween(280, easing = FastOutSlowInEasing))
            } else {
                // Background / overlapping secondary lines still retire promptly so dual-line height collapses.
                var room = chunk.nextStartMs - chunk.endMs
                if (doneHoldMs > 0 && room > 0) {
                    val hold = minOf(doneHoldMs.toLong(), room)
                    delay(hold)
                    room -= hold
                }
                val duration = when {
                    useCleanStyle -> CLEAN_SLIDE_MS
                    fastVanish -> SWAP_MS
                    chunk.nextStartMs == Long.MAX_VALUE -> 850
                    else -> room.coerceIn(240L, 850L).toInt()
                }
                retireShownAsGhost(chunk, 1f, duration)
                retired = chunk.key
                shown = null
            }
        }
    }

    val currentLayout = remember(mediaId, lines, shown?.key, style) { shown?.let(measureChunk) }
    val ghostLayout = ghost?.layout

    LaunchedEffect(mediaId, lines, shown?.key, isPlaying, zoomOutEnabled) {
        val chunk = shown ?: return@LaunchedEffect
        if (!zoomOutEnabled) {
            activeScale.snapTo(1f)
            return@LaunchedEffect
        }
        val startMs = chunk.wordTimeMs[0]
        val endMs = chunk.endMs
        val totalMs = (endMs - startMs).coerceAtLeast(300L)
        val player = binder?.player
        val now = if (player != null) player.currentPosition - startTime else startMs
        val progress = ((now - startMs).toFloat() / totalMs).coerceIn(0f, 1f)
        val startScale = 1.04f - 0.06f * progress
        activeScale.snapTo(startScale)
        if (isPlaying) {
            val remainingMs = ((1f - progress) * totalMs).toInt().coerceAtLeast(1)
            activeScale.animateTo(0.98f, tween(remainingMs, easing = LinearEasing))
        }
    }

    LaunchedEffect(mediaId, lines, shown?.key) {
        if (shown == null) return@LaunchedEffect
        if (instantLines) {
            lineEnterFade.snapTo(1f)
            lineSlideY.snapTo(0f)
        } else if (useCleanStyle) {
            lineSlideY.snapTo(slideDirection)
            lineEnterFade.snapTo(0f)
            coroutineScope {
                launch {
                    lineSlideY.animateTo(0f, tween(CLEAN_SLIDE_MS, easing = FastOutSlowInEasing))
                }
                launch {
                    lineEnterFade.animateTo(1f, tween(220, easing = FastOutSlowInEasing))
                }
            }
        } else {
            lineSlideY.snapTo(0f)
            lineEnterFade.snapTo(0f)
            lineEnterFade.animateTo(1f, tween(220, easing = FastOutSlowInEasing))
        }
    }

    // Scroll / re-centre as words arrive and wipe the newest word in.
    LaunchedEffect(mediaId, lines, shown?.key, revealed, widthPx, currentLayout, edgePad, trailingPad, isPlaying, alignment) {
        val chunk = shown ?: return@LaunchedEffect
        val layout = currentLayout ?: return@LaunchedEffect
        if (widthPx <= 0) return@LaunchedEffect

        val rtl = layout.isRtl()
        val count = revealed.coerceIn(1, chunk.wordCount)
        val (wordL, wordR) = layout.wordSpan(chunk, count - 1)
        val fullWidth = layout.size.width.toFloat()
        val usable = widthPx - 2 * edgePad
        val shownEdge = if (rtl) wordL else wordR
        val target = alignedOffset(shownEdge, fullWidth, rtl)
        val isNewLine = lastKey[0] != chunk.key
        lastKey[0] = chunk.key

        val player = binder?.player
        val now = if (player != null) playbackClockMs.longValue else chunk.wordTimeMs[0]

        if (chunk.lineSynced) {
            // Line-synced lyrics: the whole line is shown at once; long lines are scrolled
            // across over the length of the line in reading order instead.
            val lineMs = chunk.wordDurMs[0].coerceAtLeast(600L)
            val elapsed = (now - chunk.wordTimeMs[0]).coerceAtLeast(0L)
            coroutineScope {
                launch {
                    val lineFadeProgress = (elapsed.toFloat() / 250f).coerceIn(0f, 1f)
                    reveal.snapTo(if (isPlaying && !instantLines) 0f else if (instantLines) 1f else lineFadeProgress)
                    animId = chunk.key * 4096
                    if (isPlaying && !instantLines) reveal.animateTo(1f, tween(250, easing = LinearEasing))
                }
                launch {
                    if (fullWidth <= usable) {
                        offsetX.snapTo(target)
                        positionedKey = chunk.key
                    } else {
                        val startX = if (rtl) widthPx - edgePad - fullWidth else edgePad
                        val endX = if (rtl) trailingPad else widthPx - trailingPad - fullWidth
                        val scrollStart = (lineMs * 0.12f).toLong()
                        val scrollMs = (lineMs * 0.76f).toLong().coerceAtLeast(300L)
                        val done = ((elapsed - scrollStart).toFloat() / scrollMs).coerceIn(0f, 1f)
                        offsetX.snapTo(startX + (endX - startX) * done)
                        positionedKey = chunk.key
                        if (isPlaying) {
                            if (elapsed < scrollStart) delay(scrollStart - elapsed)
                            offsetX.animateTo(
                                endX,
                                tween(((1f - done) * scrollMs).toInt().coerceAtLeast(1), easing = LinearEasing)
                            )
                        }
                    }
                }
            }
            return@LaunchedEffect
        }

        if (glyphsCache != null) {
            glyphsCache.obtain(chunk, count - 1, layout, rtl)
            if (count < chunk.wordCount) glyphsCache.obtain(chunk, count, layout, rtl)
        }

        val isLongWord = glowEnabled && chunk.wordLong[count - 1]
        val wordMs = chunk.wordDurMs[count - 1].coerceAtLeast(1L)
        val lag = (now - chunk.wordTimeMs[count - 1]).coerceAtLeast(0L)
        val startProgress = (lag.toFloat() / wordMs).coerceIn(0f, 1f)
        val remaining = (wordMs * (1f - startProgress)).toInt().coerceAtLeast(1)

        coroutineScope {
            launch {
                if (isNewLine || !isPlaying) {
                    offsetX.snapTo(target)
                    positionedKey = chunk.key
                } else {
                    positionedKey = chunk.key
                    offsetX.animateTo(
                        target,
                        spring(
                            dampingRatio = androidx.compose.animation.core.Spring.DampingRatioNoBouncy,
                            // Calm constant stiffness so rapid words glide smoothly without horizontal jitter.
                            stiffness = 180f
                        )
                    )
                }
            }
            launch {
                // Keep animId updated; word-synced wipe progress is read straight from playbackClockMs
                // in the draw pass for frame-perfect linear timing matching the full lyrics view.
                animId = chunk.key * 4096 + (count - 1)
                reveal.snapTo(startProgress)
            }
            launch {
                if (isNewLine) {
                    glow.snapTo(0f)
                    glowOld.snapTo(0f)
                    glowWord = -1
                    glowOldWord = -1
                }
                if (glowWord != count - 1) {
                    // Hand the previous word's glow to the slow fade-out layer.
                    if (glowWord >= 0 && glow.value > 0.01f) {
                        glowOldWord = glowWord
                        glowOld.snapTo(glow.value)
                        glowOldTick++
                    }
                    glow.snapTo(0f)
                    glowWord = if (isLongWord) count - 1 else -1
                }
                if (isLongWord && isPlaying) glow.animateTo(1f, tween(remaining, easing = FastOutSlowInEasing))
            }
        }
    }

    LaunchedEffect(glowOldTick) {
        if (glowOldTick > 0) glowOld.animateTo(0f, tween(1400, easing = FastOutSlowInEasing))
    }

    var ghostVisible by remember(mediaId, lines) { mutableStateOf(false) }

    LaunchedEffect(shown, ghostVisible, fadingGhosts.size) {
        onActiveChanged?.invoke(shown != null || ghostVisible || fadingGhosts.isNotEmpty())
    }
    LaunchedEffect(mediaId, lines, shown?.key) { onShownChanged?.invoke(shown != null) }

    fadingGhosts.forEach { entry ->
        key(entry) {
            LaunchedEffect(entry) {
                coroutineScope {
                    val progressJob = launch {
                        if (entry.progressAnim.value < 1f) {
                            val remMs = ((1f - entry.progressAnim.value) * entry.ghost.durMs).toInt().coerceAtLeast(1)
                            entry.progressAnim.animateTo(1f, tween(remMs, easing = LinearEasing))
                        }
                    }
                    val fadeMs = (320 * entry.fadeAnim.value).toInt().coerceAtLeast(16)
                    entry.fadeAnim.animateTo(0f, tween(fadeMs, easing = LinearEasing))
                    progressJob.cancel()
                }
                fadingGhosts.remove(entry)
            }
        }
    }

    LaunchedEffect(ghost) {
        val g = ghost
        if (g == null) {
            ghostVisible = false
            return@LaunchedEffect
        }
        ghostVisible = true
        ghostFade.snapTo(1f)
        ghostProgress.snapTo(0f)
        ghostBlurProgress.snapTo(0f)
        ghostAnimFor = g
        blurReady[0] = false
        if (effectiveBlurEnabled) {
            // Give the upward slide/swap animation a moment to launch, then wait until completely still.
            delay(32)
            var animWait = 0
            val maxAnimWait = SWAP_MS + 180
            while (isLineAnimating() && animWait < maxAnimWait) {
                delay(16)
                animWait += 16
            }
        }
        // Finish sliding, shifting, and scaling down completely sharp before blurring.
        ghostProgress.animateTo(1f, tween(g.durMs, easing = LinearEasing))
        if (effectiveBlurEnabled && !fastVanish) {
            if (optimisedBlur) {
                var waited = 0
                while (!blurReady[0] && waited < 600) {
                    delay(16)
                    waited += 16
                }
            }
            ghostBlurProgress.animateTo(1f, tween(260, easing = FastOutSlowInEasing))
        }
        // Fade away cleanly (immediately for fastVanish, or after ghostVanishMs).
        if (fastVanish || ghostVanishMs > 0) {
            if (!fastVanish && ghostVanishMs > 0) delay(ghostVanishMs.toLong())
            ghostFade.animateTo(
                0f,
                tween(if (fastVanish) 300 else 550, easing = LinearEasing)
            )
            ghostVisible = false
            ghost = null
        }
    }

    // Long pause: show the three-dot loader that fills up until the next line starts (paused with playback).
    LaunchedEffect(gap, isPlaying) {
        val g = gap
        if (g == null) {
            if (exitingGap != null && lastDotScale[0] > 0.05f && lastDotAlpha[0] > 0.05f) {
                dotsExit.animateTo(0f, tween(250, easing = FastOutSlowInEasing))
            }
            exitingGap = null
            lastDotScale[0] = 0f
            lastDotAlpha[0] = 0f
            dots.snapTo(0f)
            return@LaunchedEffect
        }
        exitingGap = g
        dotsExit.snapTo(1f)
        val retiring = shown
        if (retiring != null) {
            retireShownAsGhost(retiring, 1f, if (useCleanStyle) CLEAN_SLIDE_MS else 320)
            retired = retiring.key
            shown = null
        }
        val oldGhost = ghost
        if (oldGhost != null) {
            val own = ghostAnimFor === oldGhost
            fadingGhosts.add(
                RetiringGhost(
                    ghost = oldGhost,
                    progressAnim = Animatable(if (own) ghostProgress.value else 0f),
                    fadeAnim = Animatable(if (own) ghostFade.value else 1f),
                    blurProgressAnim = Animatable(if (own) ghostBlurProgress.value else 0f),
                    blurReady = booleanArrayOf(blurReady[0]),
                )
            )
            ghost = null
            ghostVisible = false
        }
        val player = binder?.player
        val total = (g[1] - g[0]).coerceAtLeast(1L)
        val elapsed = (if (player != null) player.currentPosition - startTime - g[0] else 0L).coerceIn(0L, total)
        val start = (elapsed.toFloat() / total).coerceIn(0f, 1f)
        dots.snapTo(start)
        if (isPlaying) {
            dots.animateTo(1f, tween(((1f - start) * total).toInt().coerceAtLeast(1), easing = LinearEasing))
        }
    }

    val leftEdgeFade = remember(fadeFraction) {
        Brush.horizontalGradient(
            0f to Color.Transparent,
            fadeFraction to Color.Black,
            1f to Color.Black
        )
    }
    val rightEdgeFade = remember(fadeFraction) {
        Brush.horizontalGradient(
            0f to Color.Black,
            (1f - fadeFraction) to Color.Black,
            1f to Color.Transparent
        )
    }
    val bothEdgeFade = remember(fadeFraction) {
        Brush.horizontalGradient(
            0f to Color.Transparent,
            fadeFraction to Color.Black,
            (1f - fadeFraction) to Color.Black,
            1f to Color.Transparent
        )
    }

    Box(
        modifier = laneModifier
            .fillMaxWidth()
            .height(laneHeight)
            .onSizeChanged { widthPx = it.width }
    ) {
        fadingGhosts.forEach { entry ->
            key(entry) {
                GhostLineCanvas(
                    ghost = entry.ghost,
                    layout = entry.ghost.layout,
                    progressProvider = { entry.progressAnim.value },
                    fadeProvider = { entry.fadeAnim.value },
                    blurProgressProvider = { entry.blurProgressAnim.value },
                    blurReady = entry.blurReady,
                    blurEnabled = effectiveBlurEnabled,
                    optimisedBlur = optimisedBlur,
                    ghostEndAlpha = if (useCleanStyle) 0f else ghostEndAlpha,
                    blurPx = blurPx,
                    textColor = textColor,
                    edgePad = edgePad,
                    fadeFraction = fadeFraction,
                    actualFadePx = actualFadePx,
                    leftEdgeFade = leftEdgeFade,
                    rightEdgeFade = rightEdgeFade,
                    bothEdgeFade = bothEdgeFade,
                    layerPaint = layerPaint,
                    disableScale = useCleanStyle || useNoneStyle,
                    slideDistancePx = if (useCleanStyle) with(density) { (laneHeight * 0.75f).toPx() } else 0f,
                    modifier = Modifier.matchParentSize().graphicsLayer { clip = useCleanStyle },
                )
            }
        }

        // Finished line: scales down a little and dims; halfway through, the sharp text is
        // swapped for the cached CPU blur (computed off-thread from the start, so it is ready).
        val activeGhost = ghost
        val activeGhostLayout = ghostLayout
        if (activeGhost != null && activeGhostLayout != null) {
            GhostLineCanvas(
                ghost = activeGhost,
                layout = activeGhostLayout,
                progressProvider = { if (ghostAnimFor === activeGhost) ghostProgress.value else 0f },
                fadeProvider = { if (ghostAnimFor === activeGhost) ghostFade.value else 1f },
                blurProgressProvider = { if (ghostAnimFor === activeGhost) ghostBlurProgress.value else 0f },
                blurReady = blurReady,
                blurEnabled = effectiveBlurEnabled,
                optimisedBlur = optimisedBlur,
                ghostEndAlpha = if (useCleanStyle) 0f else ghostEndAlpha,
                blurPx = blurPx,
                textColor = textColor,
                edgePad = edgePad,
                fadeFraction = fadeFraction,
                actualFadePx = actualFadePx,
                leftEdgeFade = leftEdgeFade,
                rightEdgeFade = rightEdgeFade,
                bothEdgeFade = bothEdgeFade,
                layerPaint = layerPaint,
                disableScale = useCleanStyle || useNoneStyle,
                slideDistancePx = if (useCleanStyle) with(density) { (laneHeight * 0.75f).toPx() } else 0f,
                modifier = Modifier.matchParentSize().graphicsLayer { clip = useCleanStyle },
            )
        }

        // Current line: finished words are lit; the newest one is animated according to the
        // selected style. Glow halos are drawn strictly from IsolatedWordGlowCache bitmaps so a
        // long glowing word can never bleed glow across the rest of the line. Clip vertically only
        // during Clean slide-in so word bounces and glow halos are never chopped off at rest.
        Box(
            modifier = Modifier
                .matchParentSize()
                .graphicsLayer { clip = useCleanStyle && kotlin.math.abs(lineSlideY.value) > 0.01f }
        ) {
            Canvas(
                modifier = Modifier
                    .matchParentSize()
                    .graphicsLayer {
                        val s = if (useCleanStyle || useNoneStyle) 1f else activeScale.value
                        scaleX = s
                        scaleY = s
                        translationY = if (useCleanStyle) (laneHeight.toPx() * 0.75f) * lineSlideY.value else 0f
                        alpha = lineEnterFade.value * finishedDim.value
                    }
            ) {
                val chunk = shown ?: return@Canvas
                val layout = currentLayout ?: return@Canvas
                if (widthPx <= 0 || positionedKey != chunk.key) return@Canvas
                val x = offsetX.value
                val top = (size.height - layout.size.height) / 2f
                val rtl = layout.isRtl()
                val nowClock = playbackClockMs.longValue
                var liveRevealed = 0
                if (!chunk.lineSynced) {
                    for (time in chunk.wordTimeMs) if (time <= nowClock) liveRevealed++ else break
                }
                val count = if (!chunk.lineSynced && chunk.wordCount > 0) {
                    if (liveRevealed > 0) liveRevealed.coerceIn(1, chunk.wordCount) else revealed.coerceIn(1, chunk.wordCount)
                } else 1
                val newest = count - 1
                // Constant per line: keep saveLayer and trailing fade on for the entire scrolling
                // line (trailingPad stops the end clear of the fade), while ramping the leading
                // fade smoothly as text scrolls past the start edge.
                val overflows = size.width > 0f && layout.size.width > (size.width - 2f * edgePad)
                val activeFadeBrush = if (overflows) {
                    val leftAlpha = if (rtl) 1f else (-x / max(1f, actualFadePx)).coerceIn(0f, 1f)
                    val rightAlpha = if (rtl) ((x + layout.size.width - size.width) / max(1f, actualFadePx)).coerceIn(0f, 1f) else 1f
                    edgeFadeBrush(leftAlpha, rightAlpha, fadeFraction, leftEdgeFade, rightEdgeFade, bothEdgeFade)
                } else {
                    null
                }
                val fadePadV = if (glowCache != null) glowBlurPx * 2.5f + 24f else 24f
                val fadeBounds = Rect(0f, -fadePadV, size.width, size.height + fadePadV)
                val clipTop = -24f
                val clipBottom = size.height + 24f
                val clipLeft = minOf(0f, x) - 16f
                val clipRight = maxOf(size.width, x + layout.size.width) + 16f

                if (chunk.lineSynced) {
                    val fade = if (useNoneStyle) 1f else if (animId == chunk.key * 4096) reveal.value else 0f
                    if (fade > 0f) {
                        if (activeFadeBrush != null) {
                            drawIntoCanvas { it.saveLayer(fadeBounds, layerPaint) }
                            drawText(layout, color = textColor, topLeft = Offset(x, top), alpha = fade)
                            drawRect(
                                brush = activeFadeBrush,
                                topLeft = Offset(0f, -fadePadV),
                                size = Size(size.width, size.height + fadePadV * 2f),
                                blendMode = BlendMode.DstIn
                            )
                            drawIntoCanvas { it.restore() }
                        } else {
                            drawText(layout, color = textColor, topLeft = Offset(x, top), alpha = fade)
                        }
                    }
                    return@Canvas
                }

                if (activeFadeBrush != null) {
                    drawIntoCanvas { it.saveLayer(fadeBounds, layerPaint) }
                }

                val lightInk = textColor.luminance() < 0.35f
                val dimmedColor = textColor.copy(alpha = textColor.alpha * 0.35f)
                val (wordL, wordR) = layout.wordSpan(chunk, newest)
                val newLeft = x + wordL
                val newRight = x + wordR
                // Linear real-time sweep locked to exact word timestamps (matching the full lyrics view).
                val wStart = chunk.wordTimeMs[newest]
                val wDur = chunk.wordDurMs[newest]
                val p = if (wDur <= 0L) {
                    if (nowClock >= wStart) 1f else 0f
                } else {
                    ((nowClock - wStart).toFloat() / wDur.toFloat()).coerceIn(0f, 1f)
                }
                val hasActiveWord = p > 0f && newRight > newLeft

                // In Clean layout, keep only the unstarted words in the static dimmed pass; the
                // active word's dimmed remainder moves and scales inside its transform block below.
                if (useCleanStyle) {
                    if (hasActiveWord) {
                        if (rtl) {
                            if (newLeft > clipLeft) {
                                clipRect(left = clipLeft, top = clipTop, right = newLeft, bottom = clipBottom) {
                                    drawText(layout, color = dimmedColor, topLeft = Offset(x, top))
                                }
                            }
                        } else {
                            if (newRight < clipRight) {
                                clipRect(left = newRight, top = clipTop, right = clipRight, bottom = clipBottom) {
                                    drawText(layout, color = dimmedColor, topLeft = Offset(x, top))
                                }
                            }
                        }
                    } else {
                        if (rtl) {
                            if (newRight > clipLeft) {
                                clipRect(left = clipLeft, top = clipTop, right = newRight, bottom = clipBottom) {
                                    drawText(layout, color = dimmedColor, topLeft = Offset(x, top))
                                }
                            }
                        } else {
                            if (newLeft < clipRight) {
                                clipRect(left = newLeft, top = clipTop, right = clipRight, bottom = clipBottom) {
                                    drawText(layout, color = dimmedColor, topLeft = Offset(x, top))
                                }
                            }
                        }
                    }
                }

                // Already-lit words: draw any lingering single-word glow halo strictly from its
                // isolated bitmap first, then draw settled words in batched clipRect runs while
                // keeping any still-settling Braccato/Expressive/Apple word on the per-letter pass.
                if (count > 1) {
                    if (glowCache != null) {
                        for (w in 0 until newest) {
                            if (!chunk.wordLong[w]) continue
                            val gAlpha = computeWordGlowAlpha(
                                style = lineStyle,
                                wordStartMs = chunk.wordTimeMs[w],
                                wordDurMs = chunk.wordDurMs[w],
                                nowMs = nowClock,
                                progress = 1f,
                                lightInk = lightInk
                            )
                            if (gAlpha > 0.01f) {
                                val (wl, wr) = layout.wordSpan(chunk, w)
                                with(glowCache) {
                                    drawWordGlow(
                                        chunk = chunk,
                                        wordIndex = w,
                                        lineX = x,
                                        lineTop = top,
                                        wordLeft = wl,
                                        wordRight = wr,
                                        color = textColor,
                                        alpha = gAlpha
                                    )
                                }
                            }
                        }
                    }
                    if (rtl) {
                        clipRect(left = newRight, top = clipTop, right = clipRight, bottom = clipBottom) {
                            drawText(layout, color = textColor, topLeft = Offset(x, top))
                        }
                    } else if (glyphsCache != null && bounceEnabled) {
                        var runStartX = clipLeft
                        for (w in 0 until newest) {
                            val wStartPrev = chunk.wordTimeMs[w]
                            val wDurPrev = chunk.wordDurMs[w]
                            val wElapsedPrev = (nowClock - wStartPrev).toFloat()
                            val wLenPrev = (chunk.wordEnd[w] - chunk.wordStart[w]).coerceAtLeast(0)
                            val fxDurPrev = wordFxActiveMs(lineStyle, chunk.wordLong[w], wLenPrev, wDurPrev, bounceEnabled)
                            if (fxDurPrev > 0f && wElapsedPrev in 0f..fxDurPrev) {
                                val prevGlyphs = glyphsCache.obtain(chunk, w, layout, rtl)
                                if (prevGlyphs != null) {
                                    val (wl, wr) = layout.wordSpan(chunk, w)
                                    val wxLeft = x + wl
                                    if (wxLeft > runStartX) {
                                        clipRect(left = runStartX, top = clipTop, right = wxLeft, bottom = clipBottom) {
                                            drawText(layout, color = textColor, topLeft = Offset(x, top))
                                        }
                                    }
                                    drawPerLetterWord(
                                        style = lineStyle,
                                        glyphsData = prevGlyphs,
                                        lineX = x,
                                        lineTop = top,
                                        wordStartOffset = wxLeft,
                                        wordWidth = wr - wl,
                                        wordLen = wLenPrev,
                                        wordDurMs = wDurPrev,
                                        isLongWord = chunk.wordLong[w],
                                        bounceEnabled = bounceEnabled,
                                        elapsedMs = wElapsedPrev,
                                        progress = 1f,
                                        fontSizePx = fontSizePx,
                                        textColor = textColor,
                                        dimmedColor = dimmedColor,
                                        useCleanStyle = useCleanStyle
                                    )
                                    runStartX = x + wr
                                }
                            }
                        }
                        if (newLeft > runStartX) {
                            clipRect(left = runStartX, top = clipTop, right = newLeft, bottom = clipBottom) {
                                drawText(layout, color = textColor, topLeft = Offset(x, top))
                            }
                        }
                    } else {
                        clipRect(left = clipLeft, top = clipTop, right = newLeft, bottom = clipBottom) {
                            drawText(layout, color = textColor, topLeft = Offset(x, top))
                        }
                    }
                }

                if (hasActiveWord) {
                    val isLongWord = chunk.wordLong[newest]
                    val wordLen = (chunk.wordEnd[newest] - chunk.wordStart[newest]).coerceAtLeast(0)
                    val wElapsed = (nowClock - wStart).toFloat()
                    val activeGlowAlpha = if (glowCache != null && isLongWord) {
                        computeWordGlowAlpha(
                            style = lineStyle,
                            wordStartMs = wStart,
                            wordDurMs = wDur,
                            nowMs = nowClock,
                            progress = p,
                            lightInk = lightInk
                        )
                    } else {
                        0f
                    }
                    val wordW = newRight - newLeft
                    val activeGlyphs = glyphsCache?.obtain(chunk, newest, layout, rtl)
                    if (activeGlyphs != null) {
                        if (glowCache != null && activeGlowAlpha > 0.01f) {
                            with(glowCache) {
                                drawWordGlow(
                                    chunk = chunk,
                                    wordIndex = newest,
                                    lineX = x,
                                    lineTop = top,
                                    wordLeft = wordL,
                                    wordRight = wordR,
                                    color = textColor,
                                    alpha = activeGlowAlpha
                                )
                            }
                        }
                        drawPerLetterWord(
                            style = lineStyle,
                            glyphsData = activeGlyphs,
                            lineX = x,
                            lineTop = top,
                            wordStartOffset = newLeft,
                            wordWidth = wordW,
                            wordLen = wordLen,
                            wordDurMs = wDur,
                            isLongWord = isLongWord,
                            bounceEnabled = bounceEnabled,
                            elapsedMs = wElapsed,
                            progress = p,
                            fontSizePx = fontSizePx,
                            textColor = textColor,
                            dimmedColor = dimmedColor,
                            useCleanStyle = useCleanStyle
                        )
                    } else {
                        val motion = computeWordMotion(
                            style = lineStyle,
                            isLong = isLongWord,
                            bounceEnabled = bounceEnabled,
                            wordStartMs = wStart,
                            wordDurMs = wDur,
                            nowMs = nowClock,
                            progress = p,
                            fontSizePx = fontSizePx
                        )
                        val pivotY = if (lineStyle == ResolvedActiveLineStyle.Expressive) {
                            top + layout.firstBaseline
                        } else {
                            size.height * 0.5f
                        }
                        val pivot = Offset((newLeft + newRight) * 0.5f, pivotY)
                        translate(left = 0f, top = motion.liftY) {
                            scale(scaleX = motion.scaleX, scaleY = motion.scaleY, pivot = pivot) {
                                if (glowCache != null && activeGlowAlpha > 0.01f) {
                                    with(glowCache) {
                                        drawWordGlow(
                                            chunk = chunk,
                                            wordIndex = newest,
                                            lineX = x,
                                            lineTop = top,
                                            wordLeft = wordL,
                                            wordRight = wordR,
                                            color = textColor,
                                            alpha = activeGlowAlpha
                                        )
                                    }
                                }
                                if (p >= 0.999f) {
                                    clipRect(
                                        left = newLeft - 4f,
                                        top = clipTop,
                                        right = newRight + 4f,
                                        bottom = clipBottom
                                    ) {
                                        drawText(
                                            layout,
                                            color = textColor,
                                            topLeft = Offset(x, top)
                                        )
                                    }
                                } else {
                                    val soft = softEdgePx(lineStyle, fontSizePx, density, wordW)
                                    val unlitColor = if (useCleanStyle) dimmedColor else textColor.copy(alpha = 0f)
                                    // Layout-local coordinates inside translate(x, top) avoid nested
                                    // saveLayer/DstIn inside the outer edge-fade saveLayer, preventing
                                    // HWUI single-frame mask drops when scrolling begins and cutting GPU cost.
                                    val wipeStartLocal = if (rtl) {
                                        wordR - (wordW + soft) * p
                                    } else {
                                        (wordL - soft) + (wordW + soft) * p
                                    }
                                    val wipeBrush = if (rtl) {
                                        Brush.horizontalGradient(
                                            0f to unlitColor,
                                            1f to textColor,
                                            startX = wipeStartLocal,
                                            endX = wipeStartLocal + soft
                                        )
                                    } else {
                                        Brush.horizontalGradient(
                                            0f to textColor,
                                            1f to unlitColor,
                                            startX = wipeStartLocal,
                                            endX = wipeStartLocal + soft
                                        )
                                    }

                                    clipRect(
                                        left = newLeft - 4f,
                                        top = clipTop,
                                        right = newRight + 4f,
                                        bottom = clipBottom
                                    ) {
                                        translate(left = x, top = top) {
                                            drawText(
                                                layout,
                                                brush = wipeBrush,
                                                topLeft = Offset.Zero
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                if (activeFadeBrush != null) {
                    drawRect(
                        brush = activeFadeBrush,
                        topLeft = Offset(0f, -fadePadV),
                        size = Size(size.width, size.height + fadePadV * 2f),
                        blendMode = BlendMode.DstIn
                    )
                    drawIntoCanvas { it.restore() }
                }
            }
        }

        // Interlude loader: matches the full lyrics KaraokeBreathingDots breathing style and animation.
        val renderGap = gap ?: exitingGap
        if (renderGap != null) {
            val gStartMs = renderGap[0].toInt()
            val gEndMs = renderGap[1].toInt()
            val defaults = remember(dotColor) {
                com.mocharealm.accompanist.lyrics.ui.composable.lyrics.KaraokeBreathingDotsDefaults(
                    size = 9.dp,
                    margin = 7.dp,
                    breathingDotsColor = dotColor
                )
            }
            val timeline = remember(gStartMs, gEndMs, defaults) {
                com.mocharealm.accompanist.lyrics.ui.internal.effects.PreparedBreathingDots(
                    startMs = gStartMs,
                    endMs = gEndMs,
                    defaults = defaults
                )
            }
            Canvas(modifier = Modifier.matchParentSize()) {
            val isExiting = gap == null
            val time = (dots.value * timeline.duration).coerceIn(0f, timeline.duration)
            val exitFactor = dotsExit.value
            val rawScale = if (isExiting) lastDotScale[0] else timeline.scale(time).also { lastDotScale[0] = it }
            val rawAlpha = if (isExiting) lastDotAlpha[0] else timeline.alpha(time).also { lastDotAlpha[0] = it }
            val scale = rawScale * exitFactor
            val alpha = rawAlpha * exitFactor
            if (scale > 0.01f && alpha > 0.01f) {
                val diameterPx = defaults.size.toPx()
                val marginPx = defaults.margin.toPx()
                val totalWidth = diameterPx * timeline.number + marginPx * (timeline.number - 1)
                val dotAlignment = if (useCleanStyle) {
                    PlayerPreferences.LyricsLineAlignment.Left
                } else {
                    PlayerPreferences.lyricsPlayerLineAlignment
                }
                val origin = when (dotAlignment) {
                    PlayerPreferences.LyricsLineAlignment.Left -> edgePad
                    PlayerPreferences.LyricsLineAlignment.Center -> (size.width - totalWidth) / 2f
                    PlayerPreferences.LyricsLineAlignment.Right -> size.width - edgePad - totalWidth
                }
                val center = when (dotAlignment) {
                    PlayerPreferences.LyricsLineAlignment.Left -> origin
                    PlayerPreferences.LyricsLineAlignment.Right -> origin + totalWidth
                    PlayerPreferences.LyricsLineAlignment.Center -> origin + totalWidth * 0.5f
                }
                val radius = diameterPx * 0.5f * scale
                for (i in 0 until timeline.number) {
                    val baseX = origin + diameterPx * 0.5f + (diameterPx + marginPx) * i
                    drawCircle(
                        color = dotColor,
                        radius = radius,
                        center = Offset(center + (baseX - center) * scale, size.height * 0.5f),
                        alpha = dotColor.alpha * alpha * if (isExiting) 1f else timeline.dotAlpha(i, time)
                    )
                }
            }
            }
        }
    }
}

private fun edgeFadeBrush(
    leftAlpha: Float,
    rightAlpha: Float,
    fadeFraction: Float,
    leftEdgeFade: Brush,
    rightEdgeFade: Brush,
    bothEdgeFade: Brush,
): Brush = when {
    leftAlpha <= 0.001f && rightAlpha >= 0.999f -> rightEdgeFade
    rightAlpha <= 0.001f && leftAlpha >= 0.999f -> leftEdgeFade
    leftAlpha >= 0.999f && rightAlpha >= 0.999f -> bothEdgeFade
    else -> Brush.horizontalGradient(
        0f to Color.Black.copy(alpha = 1f - leftAlpha),
        fadeFraction to Color.Black,
        (1f - fadeFraction) to Color.Black,
        1f to Color.Black.copy(alpha = 1f - rightAlpha)
    )
}

@Composable
private fun GhostLineCanvas(
    ghost: GhostLine,
    layout: TextLayoutResult,
    progressProvider: () -> Float,
    fadeProvider: () -> Float,
    blurProgressProvider: () -> Float,
    blurReady: BooleanArray,
    blurEnabled: Boolean,
    optimisedBlur: Boolean,
    ghostEndAlpha: Float,
    blurPx: Float,
    textColor: Color,
    edgePad: Float,
    fadeFraction: Float,
    actualFadePx: Float,
    leftEdgeFade: Brush,
    rightEdgeFade: Brush,
    bothEdgeFade: Brush,
    layerPaint: Paint,
    disableScale: Boolean = false,
    slideDistancePx: Float = 0f,
    modifier: Modifier = Modifier,
) {
    Canvas(
        modifier = modifier
            .graphicsLayer {
                val p = progressProvider()
                val eased = FastOutSlowInEasing.transform(p)
                val s = if (disableScale) 1f else ghost.fromScale + (0.94f - ghost.fromScale) * eased
                scaleX = s
                scaleY = s
                translationY = if (slideDistancePx > 0f) -ghost.slideDir * slideDistancePx * eased else 0f
                val dimCurve = if (blurEnabled) {
                    FastOutSlowInEasing.transform((p / 0.4f).coerceIn(0f, 1f))
                } else {
                    eased
                }
                val targetEndAlpha = minOf(ghost.startAlpha, ghostEndAlpha)
                alpha = (ghost.startAlpha + (targetEndAlpha - ghost.startAlpha) * dimCurve) * fadeProvider()
            }
            .let { mod ->
                if (blurEnabled && !optimisedBlur) {
                    val blurMix = blurProgressProvider().coerceIn(0f, 1f)
                    val radius = (3.5f * blurMix).dp
                    if (radius > 0.dp) mod.blur(radius, BlurredEdgeTreatment.Unbounded) else mod
                } else mod
            }
    ) {
        val p = progressProvider()
        val top = (size.height - layout.size.height) / 2f
        val shift = FastOutSlowInEasing.transform((p / 0.6f).coerceIn(0f, 1f))
        val left = ghost.fromX + (ghost.toX - ghost.fromX) * shift
        val rtl = layout.isRtl()
        val overflows = size.width > 0f && layout.size.width > (size.width - 2f * edgePad)
        val fadeBrush = if (overflows) {
            val leftAlpha = if (rtl) 1f else (-left / max(1f, actualFadePx)).coerceIn(0f, 1f)
            val rightAlpha = if (rtl) ((left + layout.size.width - size.width) / max(1f, actualFadePx)).coerceIn(0f, 1f) else 1f
            edgeFadeBrush(leftAlpha, rightAlpha, fadeFraction, leftEdgeFade, rightEdgeFade, bothEdgeFade)
        } else {
            null
        }
        val bounds = Rect(0f, 0f, size.width, size.height)

        if (fadeBrush != null) drawIntoCanvas { it.saveLayer(bounds, layerPaint) }
        translate(left = left, top = top) {
            if (blurEnabled && optimisedBlur) {
                val mix = blurProgressProvider().coerceIn(0f, 1f)
                val ready = with(ghost.blurCache) { drawBlurred(layout, textColor, blurPx, mix) }
                if (ready) blurReady[0] = true
                if (!ready || mix < 1f) {
                    drawText(layout, color = textColor, alpha = if (ready) 1f - mix else 1f)
                }
            } else {
                drawText(layout, color = textColor)
            }
        }
        if (fadeBrush != null) {
            drawRect(brush = fadeBrush, blendMode = BlendMode.DstIn)
            drawIntoCanvas { it.restore() }
        }
    }
}

private fun easeOut(t: Float): Float {
    val inv = 1f - t
    return 1f - inv * inv * inv
}
