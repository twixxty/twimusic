package app.vitune.android.ui.screens.player

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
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
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.ResolvedTextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.vitune.android.Database
import app.vitune.android.LocalPlayerServiceBinder
import app.vitune.android.lyrics.LyricsEntry
import app.vitune.android.lyrics.LyricsUtils
import app.vitune.android.models.Lyrics
import app.vitune.android.preferences.PlayerPreferences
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
import kotlin.math.min

/** A word that is sung for at least this long gets the glow treatment in the full lyrics view. */
private const val LONG_WORD_MS = 1000L

/** How long after a line's last word we keep it on screen before treating it as a gap. */
private const val LINE_LINGER_MS = 2500L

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
    val hideTrailingFade: Boolean = false,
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
    edgePadding: Dp = 24.dp
) {
    val active = enabled && (
        ignorePreference ||
            if (compact) PlayerPreferences.lyricsMiniPlayer else PlayerPreferences.lyricsPlayerLine
        )
    val (_, typography) = LocalAppearance.current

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

    val synced = lyrics?.synced
    val syncMode = PlayerPreferences.lyricsPlayerLineSync
    val useRomanized = PlayerPreferences.lyricsPlayerLineRomanized
    val isCleanLineStyle = PlayerPreferences.lyricsPlayerLineStyle == PlayerPreferences.LyricsLineStyle.Clean
    val staticMode = false
    val startTime = lyrics?.startTime ?: 0L
    val parsed by produceState<ParsedPair?>(initialValue = null, mediaId, synced, syncMode, useRomanized, isCleanLineStyle) {
        value = withContext(Dispatchers.Default) {
            val rawEntries = synced
                ?.takeIf { it.isNotBlank() }
                ?.let { runCatching { LyricsUtils.parseLyrics(it) }.getOrNull() }
                ?: return@withContext null
            val romanizedEntries = if (useRomanized) {
                runCatching { LyricsUtils.applyRomanization(rawEntries) }
                rawEntries.map { it.romanizedOrSelf() }
            } else {
                rawEntries
            }
            val entries = if (syncMode == PlayerPreferences.LyricsLineSync.Word) {
                romanizedEntries
            } else {
                // Line / not synced: drop the word timings so every line is shown whole.
                romanizedEntries.map { it.copy(words = null) }
            }
            val allMain = entries.filter { !it.isBackground }.sortedBy { it.time }
            val (primaryEntries, secondaryEntries) = splitOverlappingMainLines(entries)
            val splitLong = !isCleanLineStyle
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
                val isCleanStyle = PlayerPreferences.lyricsPlayerLineStyle == PlayerPreferences.LyricsLineStyle.Clean
                val activeAnimStyle = PlayerPreferences.lyricsAnimationStyle
                val usesAnimatedStyle = activeAnimStyle != PlayerPreferences.LyricsAnimationStyle.Simple &&
                    activeAnimStyle != PlayerPreferences.LyricsAnimationStyle.None
                val blur = PlayerPreferences.lyricsPlayerLineBlur && !staticMode && !isCleanStyle
                val optimisedBlur = android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.S ||
                    PlayerPreferences.lyricsOptimizedAndroid12
                val glowEnabled = PlayerPreferences.lyricsGlow && usesAnimatedStyle
                val bounceEnabled = PlayerPreferences.lyricsBounce && usesAnimatedStyle
                val endAlpha = if (blur) 0.4f else 0f
                val laneStyle = if (isCleanStyle) {
                    typography.m.copy(
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-0.5).sp,
                        fontFeatureSettings = "liga 0",
                    )
                } else {
                    typography.m.semiBold
                }
                if (pair.background != null) LyricsLane(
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
                val dualTextScale = if (isCleanStyle) 1f else 1f - 0.16f * splitProgress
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
                        instantLines = staticMode,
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
                            instantLines = staticMode,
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

/** Lets the player know whether the active lyrics line has synced lyrics to display. */
object PlayerLyricsLineState {
    var available by androidx.compose.runtime.mutableStateOf(false)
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
    val blur = PlayerPreferences.lyricsPlayerLineBlur && !staticMode && !isCleanStyle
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
            glowEnabled = false,
            bounceEnabled = false,
            instantLines = staticMode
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
    val effectiveBlurEnabled = blurEnabled && !useCleanStyle

    val measureChunk = remember(style, measurer) {
        { chunk: LineChunk ->
            val resolvedStyle = if (with(chunk.text) {
                    var foundRtl = false
                    var i = 0
                    while (i < length) {
                        val dir = Character.getDirectionality(this[i])
                        if (dir == Character.DIRECTIONALITY_LEFT_TO_RIGHT) break
                        if (dir == Character.DIRECTIONALITY_RIGHT_TO_LEFT || dir == Character.DIRECTIONALITY_RIGHT_TO_LEFT_ARABIC) {
                            foundRtl = true
                            break
                        }
                        i++
                    }
                    foundRtl
                }) {
                style.copy(textDirection = androidx.compose.ui.text.style.TextDirection.Rtl)
            } else {
                style
            }
            measurer.measure(
                text = chunk.text,
                style = resolvedStyle,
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
    val zoomOutEnabled = PlayerPreferences.lyricsPlayerLineZoomOut && !useCleanStyle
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
    val lastHideTrailingKey = remember(mediaId, lines) { intArrayOf(-1) }
    val layerPaint = remember { Paint() }
    var animId by remember(mediaId, lines) { mutableIntStateOf(-1) }
    var positionedKey by remember(mediaId, lines) { mutableIntStateOf(-1) }
    var retired by remember(mediaId, lines) { mutableIntStateOf(-1) }
    val lastKey = remember(mediaId, lines) { intArrayOf(-1) }

    // Where the line sits: by the chosen alignment while it fits, and with its newest word kept
    // in view once it is wider than the lane. `shownEdge` is the active frontier inside `layout`
    // (the right edge of the newest word in LTR, or its left edge in RTL).
    val alignment = if (useCleanStyle) PlayerPreferences.LyricsLineAlignment.Left else PlayerPreferences.lyricsPlayerLineAlignment
    fun alignedOffset(shownEdge: Float, fullWidth: Float, rtl: Boolean): Float {
        val usable = widthPx - 2 * edgePad
        if (rtl) {
            val litSpan = (fullWidth - shownEdge).coerceAtLeast(0f)
            return when {
                litSpan > usable -> edgePad - shownEdge
                fullWidth > usable -> widthPx - edgePad - fullWidth
                alignment == PlayerPreferences.LyricsLineAlignment.Left -> edgePad
                alignment == PlayerPreferences.LyricsLineAlignment.Right -> widthPx - edgePad - fullWidth
                else -> widthPx / 2f - (shownEdge + fullWidth) / 2f
            }
        }
        return when {
            shownEdge > usable -> widthPx - edgePad - shownEdge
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

    LaunchedEffect(cursor) {
        val c = cursor
        val chunk = c?.let { lines.chunks.getOrNull(it.line)?.getOrNull(it.chunk) }

        if (chunk != null && c != null && chunk.key == retired && c.done) {
            // Already handed over to the finished-line layer; wait for the next line.
            return@LaunchedEffect
        }
        if (chunk?.key != retired) retired = -1

        if (chunk?.key != shown?.key) {
            val prev = shown
            slideDirection = if (prev != null && chunk != null && chunk.wordTimeMs[0] < prev.wordTimeMs[0]) {
                -1f
            } else {
                1f
            }
            // Pushed out by the next line (or by a gap): slide/fade the old one out quickly.
            prev?.let {
                retireCurrentGhost()
                val layout = measureChunk(it)
                val prevRtl = layout.isRtl()
                val nowClock = playbackClockMs.longValue
                var livePrevCount = 0
                if (!it.lineSynced) {
                    for (time in it.wordTimeMs) if (time <= nowClock) livePrevCount++ else break
                }
                val prevHideTrailing = it.key == lastHideTrailingKey[0] ||
                    (!it.lineSynced && it.wordCount > 0 && (revealed >= it.wordCount || livePrevCount >= it.wordCount)) ||
                    (if (prevRtl) offsetX.value >= edgePad - 1.5f else offsetX.value + layout.size.width <= widthPx + 1.5f)
                val ghostDur = if (useCleanStyle) CLEAN_SLIDE_MS else 320
                ghost = GhostLine(
                    it, layout, offsetX.value, restingOffset(it, layout), ghostDur,
                    if (useCleanStyle) 1f else activeScale.value, slideDirection,
                    hideTrailingFade = prevHideTrailing
                )
            }
            shown = chunk
        }
        revealed = c?.revealed ?: 0

        // As soon as the last word has been sung the line starts deactivating (blur + dim),
        // sized to fit in the gap before the next line instead of waiting for it. It also glides
        // to where a finished line rests, so long lines get to shift before they are blurred.
        if (chunk != null && c != null && c.done && shown?.key == chunk.key) {
            var room = chunk.nextStartMs - chunk.endMs
            // Background lines stay lit for doneHoldMs before blurring/deactivating.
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
            retireCurrentGhost()
            val layout = measureChunk(chunk)
            ghost = GhostLine(
                chunk, layout, offsetX.value, restingOffset(chunk, layout), duration,
                if (useCleanStyle) 1f else activeScale.value, 1f,
                hideTrailingFade = true
            )
            retired = chunk.key
            shown = null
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
    LaunchedEffect(mediaId, lines, shown?.key, revealed, widthPx, currentLayout, edgePad, isPlaying, alignment) {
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
                        val endX = if (rtl) edgePad else widthPx - edgePad - fullWidth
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
        if (ghost != null) {
            ghostFade.animateTo(0f, tween(350, easing = LinearEasing))
            ghost = null
            ghostVisible = false
        }
        val player = binder?.player
        val total = (g[1] - g[0]).coerceAtLeast(1L)
        val elapsed = (if (player != null) player.currentPosition - startTime - g[0] else 0L).coerceIn(0L, total)
        val start = (elapsed.toFloat() / total).coerceIn(0f, 1f)
        coroutineScope {
            // The previous line's blurred ghost makes way for the dots.
            launch { ghostFade.animateTo(0f, tween(350, easing = LinearEasing)) }
            launch {
                dots.snapTo(start)
                if (isPlaying) {
                    dots.animateTo(1f, tween(((1f - start) * total).toInt().coerceAtLeast(1), easing = LinearEasing))
                }
            }
        }
    }

    val blurPx = with(density) { 5.dp.toPx() }
    val fadeWidthPx = with(density) { 20.dp.toPx() }
    val fadeFraction = if (widthPx > 0) (fadeWidthPx / widthPx.toFloat()).coerceIn(0.03f, 0.10f) else 0.06f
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
            .graphicsLayer {
                // Clip vertically in Clean style so sliding lines emerge and exit cleanly inside the lane.
                clip = useCleanStyle
            }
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
                    leftEdgeFade = leftEdgeFade,
                    rightEdgeFade = rightEdgeFade,
                    bothEdgeFade = bothEdgeFade,
                    layerPaint = layerPaint,
                    disableScale = useCleanStyle,
                    slideDistancePx = if (useCleanStyle) with(density) { (laneHeight * 0.75f).toPx() } else 0f,
                    modifier = Modifier.matchParentSize(),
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
                leftEdgeFade = leftEdgeFade,
                rightEdgeFade = rightEdgeFade,
                bothEdgeFade = bothEdgeFade,
                layerPaint = layerPaint,
                disableScale = useCleanStyle,
                slideDistancePx = if (useCleanStyle) with(density) { (laneHeight * 0.75f).toPx() } else 0f,
                modifier = Modifier.matchParentSize(),
            )
        }

        // Current line: finished words are lit; the newest one is wiped in along the line's
        // reading direction with a soft edge and nothing of the following word is ever drawn.
        Canvas(
            modifier = Modifier
                .matchParentSize()
                .graphicsLayer {
                    val s = if (useCleanStyle) 1f else activeScale.value
                    scaleX = s
                    scaleY = s
                    translationY = if (useCleanStyle) (laneHeight.toPx() * 0.75f) * lineSlideY.value else 0f
                    alpha = lineEnterFade.value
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
            val isLastWord = !chunk.lineSynced && chunk.wordCount > 0 && newest == chunk.wordCount - 1
            val trailingEdgeVisible = if (rtl) x >= edgePad - 1.5f else x + layout.size.width <= size.width + 1.5f
            val hideTrailing = isLastWord || trailingEdgeVisible || (chunk.lineSynced && lastHideTrailingKey[0] == chunk.key)
            if (isLastWord || trailingEdgeVisible) lastHideTrailingKey[0] = chunk.key
            val overflowLeft = x < -1.5f && !(rtl && hideTrailing)
            val overflowRight = (x + layout.size.width > size.width + 1.5f) && !(!rtl && hideTrailing)
            val activeFadeBrush = when {
                overflowLeft && overflowRight -> bothEdgeFade
                overflowLeft -> leftEdgeFade
                overflowRight -> rightEdgeFade
                else -> null
            }

            if (chunk.lineSynced) {
                val fade = if (animId == chunk.key * 4096) reveal.value else 0f
                if (fade > 0f) {
                    if (activeFadeBrush != null) {
                        val fadeBounds = Rect(0f, 0f, size.width, size.height)
                        drawIntoCanvas { it.saveLayer(fadeBounds, layerPaint) }
                        drawText(layout, color = textColor, topLeft = Offset(x, top), alpha = fade)
                        drawRect(brush = activeFadeBrush, blendMode = BlendMode.DstIn)
                        drawIntoCanvas { it.restore() }
                    } else {
                        drawText(layout, color = textColor, topLeft = Offset(x, top), alpha = fade)
                    }
                }
                return@Canvas
            }

            if (activeFadeBrush != null) {
                val fadeBounds = Rect(0f, 0f, size.width, size.height)
                drawIntoCanvas { it.saveLayer(fadeBounds, layerPaint) }
            }

            if (useCleanStyle) {
                drawText(
                    layout,
                    color = textColor.copy(alpha = textColor.alpha * 0.35f),
                    topLeft = Offset(x, top)
                )
            }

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

            // Words that are already lit (to the left in LTR, to the right in RTL).
            if (count > 1) {
                if (rtl) {
                    val clipRight = maxOf(size.width, x + layout.size.width) + 16f
                    clipRect(left = newRight, top = 0f, right = clipRight, bottom = size.height) {
                        drawText(layout, color = textColor, topLeft = Offset(x, top))
                    }
                } else {
                    val clipLeft = minOf(0f, x) - 16f
                    clipRect(left = clipLeft, top = 0f, right = newLeft, bottom = size.height) {
                        drawText(layout, color = textColor, topLeft = Offset(x, top))
                    }
                }
            }

            // A long word that was just left behind keeps its glow while it fades out slowly.
            val gw = glowOldWord
            if (glowEnabled && gw in 0 until newest && glowOld.value > 0.01f) {
                val (gwL, gwR) = layout.wordSpan(chunk, gw)
                val gl = x + gwL
                val gr = x + gwR
                val k = glowOld.value
                clipRect(left = gl - 12f, top = -24f, right = gr + 12f, bottom = size.height + 24f) {
                    drawText(
                        layout,
                        color = textColor,
                        topLeft = Offset(x, top),
                        shadow = Shadow(textColor.copy(alpha = 0.45f * k), Offset.Zero, 16f * k)
                    )
                }
            }

            if (p > 0f && newRight > newLeft) {
                val activeAnimStyle = PlayerPreferences.lyricsAnimationStyle
                val isLongWord = chunk.wordLong[newest]
                val isGlowing = glowEnabled && isLongWord
                val wordW = newRight - newLeft
                val bounceArc = 4f * p * (1f - p)
                val wordBounce = if (bounceEnabled) {
                    when (activeAnimStyle) {
                        PlayerPreferences.LyricsAnimationStyle.Apple ->
                            if (isLongWord) 1f + 0.06f * bounceArc else 1f
                        PlayerPreferences.LyricsAnimationStyle.Braccato ->
                            1f + (if (isLongWord) 0.10f else 0.05f) * bounceArc
                        PlayerPreferences.LyricsAnimationStyle.Expressive ->
                            1f + (if (isLongWord) 0.12f else 0.06f) * bounceArc
                        PlayerPreferences.LyricsAnimationStyle.Accompanist ->
                            if (isLongWord) 1f + 0.08f * bounceArc else 1f
                        PlayerPreferences.LyricsAnimationStyle.Simple,
                        PlayerPreferences.LyricsAnimationStyle.None -> 1f
                    }
                } else 1f
                if (p >= 0.999f) {
                    val clipPad = if (isGlowing) 16f else 4f
                    scale(
                        scaleX = wordBounce,
                        scaleY = wordBounce,
                        pivot = Offset((newLeft + newRight) * 0.5f, size.height * 0.5f)
                    ) {
                        clipRect(
                            left = newLeft - clipPad,
                            top = -24f,
                            right = newRight + clipPad,
                            bottom = size.height + 24f
                        ) {
                            drawText(
                                layout,
                                color = textColor,
                                topLeft = Offset(x, top),
                                shadow = if (isGlowing) {
                                    Shadow(textColor.copy(alpha = 0.45f * glow.value), Offset.Zero, 16f * glow.value)
                                } else null
                            )
                        }
                    }
                } else {
                    val edge = if (isGlowing) 12f else 2f
                    val soft = if (useCleanStyle) {
                        min(18.dp.toPx(), wordW * 0.55f).coerceAtLeast(4f)
                    } else {
                        min(10.dp.toPx(), wordW * 0.35f).coerceAtLeast(3f)
                    }
                    val boundsLeft = newLeft - edge
                    val boundsRight = newRight + edge
                    val wipeTop = -24f
                    val wipeHeight = size.height + 48f
                    // Build an immutable gradient per draw frame so HWUI never mutates a shared
                    // shader matrix between display-list frames (which caused wipe stutter/ghosting).
                    val wipeStartX = if (rtl) {
                        newRight - (wordW + soft) * p
                    } else {
                        (newLeft - soft) + (wordW + soft) * p
                    }
                    val wipeBrush = if (rtl) {
                        Brush.horizontalGradient(
                            0f to Color.Transparent,
                            1f to Color.Black,
                            startX = wipeStartX,
                            endX = wipeStartX + soft
                        )
                    } else {
                        Brush.horizontalGradient(
                            0f to Color.Black,
                            1f to Color.Transparent,
                            startX = wipeStartX,
                            endX = wipeStartX + soft
                        )
                    }

                    scale(
                        scaleX = wordBounce,
                        scaleY = wordBounce,
                        pivot = Offset((newLeft + newRight) * 0.5f, size.height * 0.5f)
                    ) {
                        if (isGlowing && glow.value > 0.01f) {
                            // Isolate the glow pass strictly to the active word before the wipe layer
                            // so HWUI cannot bleed the shadow across adjacent words on the line.
                            clipRect(left = boundsLeft, top = wipeTop, right = boundsRight, bottom = size.height + 24f) {
                                drawText(
                                    layout,
                                    color = Color.Transparent,
                                    topLeft = Offset(x, top),
                                    shadow = Shadow(textColor.copy(alpha = 0.45f * glow.value * p), Offset.Zero, 16f * glow.value)
                                )
                            }
                        }
                        drawIntoCanvas { it.saveLayer(Rect(boundsLeft, wipeTop, boundsRight, size.height + 24f), layerPaint) }
                        clipRect(left = boundsLeft, top = wipeTop, right = boundsRight, bottom = size.height + 24f) {
                            drawText(
                                layout,
                                color = textColor,
                                topLeft = Offset(x, top)
                            )
                        }
                        drawRect(
                            brush = wipeBrush,
                            topLeft = Offset(boundsLeft, wipeTop),
                            size = Size(boundsRight - boundsLeft, wipeHeight),
                            blendMode = BlendMode.DstIn
                        )
                        drawIntoCanvas { it.restore() }
                    }
                }
            }

            if (activeFadeBrush != null) {
                drawRect(brush = activeFadeBrush, blendMode = BlendMode.DstIn)
                drawIntoCanvas { it.restore() }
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
                alpha = (1f - (1f - ghostEndAlpha) * dimCurve) * fadeProvider()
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
        val trailingEdgeVisible = if (rtl) left >= -1.5f else left + layout.size.width <= size.width + 1.5f
        val hideTrailing = ghost.hideTrailingFade || trailingEdgeVisible
        val overflowLeft = left < -1.5f && !(rtl && hideTrailing)
        val overflowRight = (left + layout.size.width > size.width + 1.5f) && !(!rtl && hideTrailing)
        val fadeBrush = when {
            overflowLeft && overflowRight -> bothEdgeFade
            overflowLeft -> leftEdgeFade
            overflowRight -> rightEdgeFade
            else -> null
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
