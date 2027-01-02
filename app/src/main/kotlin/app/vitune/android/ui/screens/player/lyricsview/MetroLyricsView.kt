/*
 * Lyrics list: Metrolist's per-line UI (InlineLyricsLine, IntervalIndicator, word animations)
 * driven by Mochy's scrolling (see MochyScroll.kt).
 */
package app.vitune.android.ui.screens.player.lyricsview

import android.os.Build
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.vitune.android.lyrics.LyricsEntry
import app.vitune.android.preferences.PlayerPreferences
import app.vitune.android.ui.screens.player.metrolist.HIGHLIGHT_LOOK_AHEAD_MS
import app.vitune.android.ui.screens.player.metrolist.InlineLyricsLine
import app.vitune.android.ui.screens.player.metrolist.LyricsListItem
import app.vitune.android.ui.screens.player.metrolist.buildLyricsListItems
import app.vitune.android.ui.screens.player.metrolist.buildLyricsTimelineItems
import app.vitune.android.ui.screens.player.metrolist.mergeBackgroundLyricsEntries
import app.vitune.android.ui.screens.player.metrolist.compat.Settings
import com.mocharealm.accompanist.lyrics.core.model.karaoke.KaraokeAlignment
import com.mocharealm.accompanist.lyrics.ui.composable.lyrics.KaraokeBreathingDots
import com.mocharealm.accompanist.lyrics.ui.composable.lyrics.KaraokeBreathingDotsDefaults
import com.mocharealm.accompanist.lyrics.ui.composable.lyrics.LyricsFade
import com.mocharealm.accompanist.lyrics.ui.internal.effects.lyricsEdgeFade
import android.util.LruCache
import androidx.compose.foundation.shape.RoundedCornerShape
import app.vitune.android.ui.screens.player.metrolist.LyricsTimelineItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

private data class ActiveState(val anchorRow: Int, val activeRows: List<Int>)

private val DefaultSelectionShape = RoundedCornerShape(12.dp)

private class MetroPreparedLyrics(
    val merged: List<app.vitune.android.ui.screens.player.metrolist.model.LyricsEntry>,
    val hasMultipleSingers: Boolean,
    val primaryAgent: String?,
    val items: List<LyricsListItem>,
    val timeline: List<LyricsTimelineItem>,
    val timelineByRow: HashMap<Int, LyricsTimelineItem>,
    val isTimelineSorted: Boolean,
    val singleRowLists: Array<List<Int>>,
)

private object MetroLyricsPrepCache {
    private val cache = LruCache<String, MetroPreparedLyrics>(4)

    fun key(entries: List<LyricsEntry>, romanizedOnly: Boolean): String {
        var metaHash = 17
        var romanCount = 0
        var wordRomanCount = 0
        var transCount = 0
        for (e in entries) {
            val r = e.romanizedTextFlow.value
            val w = e.wordRomanizationsFlow.value
            val t = e.translatedTextFlow.value
            if (!r.isNullOrBlank()) {
                romanCount++
                metaHash = 31 * metaHash + r.hashCode()
            }
            if (w != null) {
                wordRomanCount++
                metaHash = 31 * metaHash + w.hashCode()
            }
            if (!t.isNullOrBlank()) {
                transCount++
                metaHash = 31 * metaHash + t.hashCode()
            }
        }
        return "${entries.size}|${entries.firstOrNull()?.time}|${entries.lastOrNull()?.text?.hashCode()}|$romanCount:$wordRomanCount:$transCount:$metaHash|$romanizedOnly"
    }

    fun get(key: String): MetroPreparedLyrics? = cache.get(key)
    fun put(key: String, value: MetroPreparedLyrics) { cache.put(key, value) }
}

private fun prepareMetroLyrics(
    entries: List<LyricsEntry>,
    romanizedOnly: Boolean
): MetroPreparedLyrics {
    val merged = mergeBackgroundLyricsEntries(entries.toMetroEntries(romanizedOnly = romanizedOnly))
    val distinctAgents = merged.mapNotNull { it.agent?.trim()?.lowercase()?.takeIf { a -> a.isNotEmpty() } }.distinct()
    val hasMultipleSingers = distinctAgents.size > 1 || distinctAgents.any { it != "v1" }
    val primaryAgent = merged.firstOrNull { !it.agent.isNullOrBlank() }?.agent?.trim()?.lowercase()
    val items = buildLyricsListItems(merged)
    val timeline = buildLyricsTimelineItems(items, merged)
    val timelineByRow = HashMap<Int, LyricsTimelineItem>(timeline.size * 2)
    var sorted = true
    var prevStart = Long.MIN_VALUE
    for (t in timeline) {
        timelineByRow[t.listIndex] = t
        if (t.startTimeMs < prevStart) sorted = false
        prevStart = t.startTimeMs
    }
    val singleRowLists = Array(items.size) { listOf(it) }
    return MetroPreparedLyrics(
        merged,
        hasMultipleSingers,
        primaryAgent,
        items,
        timeline,
        timelineByRow,
        sorted,
        singleRowLists
    )
}

/** Hands the scroller to the caller so it can drive the "Sync" button / desync state. */
internal class LyricsViewHandle {
    internal var scroller by mutableStateOf<MochyScroller?>(null)
    val isManualScrolling: Boolean get() = scroller?.isManualScrolling == true
    fun resume() { scroller?.resume() }
}

@Composable
internal fun MetroLyricsView(
    entries: List<LyricsEntry>,
    entriesRevision: Any?,
    positionMs: () -> Long,
    isPlaying: Boolean,
    isLandscape: Boolean,
    textColor: Color,
    lightBackdrop: Boolean,
    suppressBlur: Boolean,
    appFontFamily: FontFamily?,
    handle: LyricsViewHandle,
    isLineSelected: (Long) -> Boolean,
    onLineTap: (startMs: Long, endMs: Long) -> Unit,
    onLineLongPress: (startMs: Long, endMs: Long) -> Unit,
    onUserScroll: () -> Unit,
    onScrollDirection: ((isScrollingDown: Boolean) -> Unit)? = null,
    modifier: Modifier = Modifier,
    textSizeScale: Float = 1f,
    restingTopDp: Dp? = null,
    footer: (@Composable () -> Unit)? = null,
) {
    val density = LocalDensity.current
    val position by rememberUpdatedState(positionMs)

    val romanizedOnly = PlayerPreferences.lyricsRomanizedOnly
    val prepKey = remember(entries, entriesRevision, romanizedOnly) {
        MetroLyricsPrepCache.key(entries, romanizedOnly)
    }
    val prepared by produceState(
        initialValue = MetroLyricsPrepCache.get(prepKey),
        key1 = prepKey
    ) {
        val cached = MetroLyricsPrepCache.get(prepKey)
        if (cached != null) {
            value = cached
        } else {
            val built = withContext(Dispatchers.Default) {
                prepareMetroLyrics(entries, romanizedOnly)
            }
            MetroLyricsPrepCache.put(prepKey, built)
            value = built
        }
    }
    val ready = prepared ?: return
    val merged = ready.merged
    val hasMultipleSingers = ready.hasMultipleSingers
    val primaryAgent = ready.primaryAgent
    val items = ready.items
    val timeline = ready.timeline
    val timelineByRow = ready.timelineByRow
    val footerRow = items.size

    val center = PlayerPreferences.lyricsLocation == PlayerPreferences.LyricsLocation.Center
    val restingDp: Dp = when {
        restingTopDp != null && !center -> restingTopDp
        isLandscape && center -> 0.dp
        isLandscape -> 36.dp
        center -> 0.dp
        else -> 64.dp
    }
    val restingFraction = when {
        isLandscape && center -> 0.32f
        center -> 0.34f
        else -> 0f
    }

    val isTimelineSorted = ready.isTimelineSorted
    val singleRowLists = ready.singleRowLists
    val active by remember(timeline, timelineByRow, isTimelineSorted, singleRowLists) {
        derivedStateOf {
            val p = position() + HIGHLIGHT_LOOK_AHEAD_MS
            var lastStarted = -1
            var firstActive = -1
            var extraRows: ArrayList<Int>? = null
            if (isTimelineSorted && timeline.isNotEmpty()) {
                var lo = 0
                var hi = timeline.size - 1
                var endIdx = -1
                while (lo <= hi) {
                    val mid = (lo + hi) ushr 1
                    if (timeline[mid].startTimeMs <= p) {
                        endIdx = mid
                        lo = mid + 1
                    } else {
                        hi = mid - 1
                    }
                }
                if (endIdx >= 0) {
                    var i = endIdx
                    while (i >= 0) {
                        if (!timeline[i].isGap) {
                            lastStarted = timeline[i].listIndex
                            break
                        }
                        i--
                    }
                    // Scan a bounded window backward to capture overlapping main/background lines.
                    val windowStart = (endIdx - 12).coerceAtLeast(0)
                    for (j in windowStart..endIdx) {
                        val t = timeline[j]
                        if (t.isGap) continue
                        if (p < t.sourceEndTimeMs) {
                            if (firstActive < 0) {
                                firstActive = t.listIndex
                            } else {
                                val list = extraRows
                                if (list == null) {
                                    extraRows = ArrayList<Int>(4).apply {
                                        add(firstActive)
                                        add(t.listIndex)
                                    }
                                } else {
                                    list.add(t.listIndex)
                                }
                            }
                        }
                    }
                }
            } else {
                for (i in timeline.indices) {
                    val t = timeline[i]
                    if (t.isGap) continue
                    if (t.startTimeMs <= p) {
                        lastStarted = t.listIndex
                        if (p < t.sourceEndTimeMs) {
                            if (firstActive < 0) {
                                firstActive = t.listIndex
                            } else {
                                val list = extraRows
                                if (list == null) {
                                    extraRows = ArrayList<Int>(4).apply {
                                        add(firstActive)
                                        add(t.listIndex)
                                    }
                                } else {
                                    list.add(t.listIndex)
                                }
                            }
                        }
                    }
                }
            }
            val rows: List<Int> = extraRows
                ?: if (firstActive in singleRowLists.indices) singleRowLists[firstActive]
                else if (firstActive >= 0) listOf(firstActive)
                else emptyList()
            // Keep an earlier active line anchored only while it still has meaningful singing time left;
            // once a newer overlapping line starts during its trailing tail, advance the anchor so
            // chained overlaps never fall behind and ride up into the top fade.
            val anchor = if (rows.size <= 1) {
                if (firstActive >= 0) firstActive else lastStarted
            } else {
                val newestIdx = rows.last()
                var picked = -1
                for (i in rows.indices) {
                    val rowIdx = rows[i]
                    val item = timelineByRow[rowIdx] ?: continue
                    val dur = (item.sourceEndTimeMs - item.startTimeMs).coerceAtLeast(1L)
                    val rem = item.sourceEndTimeMs - p
                    if (rem > 650L && rem.toFloat() / dur > 0.30f) {
                        picked = rowIdx
                        break
                    }
                }
                if (picked >= 0) picked else newestIdx
            }
            ActiveState(anchor, rows)
        }
    }
    // A running gap (interlude) is the scroll target while it is showing.
    val targetRow by remember(timeline, isTimelineSorted) {
        derivedStateOf {
            val p = position()
            var gapIdx = -1
            if (isTimelineSorted && timeline.isNotEmpty()) {
                var lo = 0
                var hi = timeline.size - 1
                var endIdx = -1
                while (lo <= hi) {
                    val mid = (lo + hi) ushr 1
                    if (timeline[mid].startTimeMs <= p) {
                        endIdx = mid
                        lo = mid + 1
                    } else {
                        hi = mid - 1
                    }
                }
                if (endIdx >= 0) {
                    val windowStart = (endIdx - 4).coerceAtLeast(0)
                    for (j in endIdx downTo windowStart) {
                        val t = timeline[j]
                        if (t.isGap && p >= t.startTimeMs && p < t.endTimeMs) {
                            gapIdx = t.listIndex
                            break
                        }
                    }
                }
            } else {
                for (i in timeline.indices) {
                    val t = timeline[i]
                    if (t.isGap && p >= t.startTimeMs && p < t.endTimeMs) {
                        gapIdx = t.listIndex
                        break
                    }
                }
            }
            if (gapIdx >= 0) gapIdx else active.anchorRow
        }
    }

    val listState = rememberLazyListState()
    var restingPx = 0f
    val speed = PlayerPreferences.lyricsScrollSpeed
    val scrollAnimation = PlayerPreferences.lyricsScrollAnimation

    Box(modifier = modifier.fillMaxSize()) {
        androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxSize()) {
            val heightPx = with(density) { maxHeight.toPx() }
            restingPx = with(density) { restingDp.toPx() } + heightPx * restingFraction
            val scroller = rememberMochyScroller(
                listState = listState,
                targetRow = targetRow,
                restingOffsetPx = restingPx,
                speed = speed,
                resetKey = merged,
                onUserScroll = onUserScroll,
                pauseAutoRecenter = suppressBlur,
                scrollAnimation = scrollAnimation,
                accompanistBounce = PlayerPreferences.lyricsAccompanistBounce,
            )
            SideEffect { handle.scroller = scroller }

            val textMeasurer = rememberTextMeasurer()
            val shine = PlayerPreferences.lyricsShine && !lightBackdrop
            val fadeEdges = PlayerPreferences.lyricsFade
            val blurEnabled = PlayerPreferences.lyricsLineBlur
            val isLegacyBlur = Build.VERSION.SDK_INT < Build.VERSION_CODES.S
            val optimizedBlur = isLegacyBlur || PlayerPreferences.lyricsOptimizedAndroid12
            // Pre-baked quantized BlurEffect cache (avoids allocating new RenderEffects every frame).
            val blurEffectCache = remember { HashMap<Int, BlurEffect>() }
            val align = when (PlayerPreferences.lyricsTextPosition) {
                PlayerPreferences.LyricsTextPosition.Left -> TextAlign.Start
                PlayerPreferences.LyricsTextPosition.Center -> TextAlign.Center
                PlayerPreferences.LyricsTextPosition.Right -> TextAlign.End
            }
            val dotsAlign = when (PlayerPreferences.lyricsTextPosition) {
                PlayerPreferences.LyricsTextPosition.Left -> KaraokeAlignment.Start
                PlayerPreferences.LyricsTextPosition.Center -> KaraokeAlignment.Center
                PlayerPreferences.LyricsTextPosition.Right -> KaraokeAlignment.End
            }
            val multiplier = ((if (isLandscape) 28f else 34f) * textSizeScale) / Settings.shared.lyricsTextSize
            val baseTypography = MaterialTheme.typography
            val bodyLarge = baseTypography.bodyLarge
            val typography = remember(baseTypography, bodyLarge, appFontFamily) {
                baseTypography.copy(
                    bodyLarge = bodyLarge.copy(fontFamily = appFontFamily ?: FontFamily.Default)
                )
            }
            val anchorDp = restingDp + maxHeight * restingFraction
            val topFade = if (!fadeEdges) LyricsFade.Fixed(0.dp) else if (center) LyricsFade.Fraction(0.3f) else LyricsFade.ToAnchor(16.dp)
            val bottomFade = if (!fadeEdges) LyricsFade.Fixed(0.dp) else LyricsFade.Fraction(if (isLandscape) 0.18f else 0.5f)
            val dotsDefaults = remember(textColor) {
                KaraokeBreathingDotsDefaults(breathingDotsColor = textColor)
            }

            val scrollDirectionCallback by rememberUpdatedState(onScrollDirection)
            val userScrollCallback by rememberUpdatedState(onUserScroll)
            val scrollDirectionConnection = remember(scroller) {
                object : NestedScrollConnection {
                    override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                        if (source == NestedScrollSource.UserInput && kotlin.math.abs(available.y) > 0.5f) {
                            if (scroller.followPlayback) {
                                scroller.release()
                                userScrollCallback()
                            }
                            when {
                                available.y < -18f -> scrollDirectionCallback?.invoke(true)
                                available.y > 18f -> scrollDirectionCallback?.invoke(false)
                            }
                        }
                        return Offset.Zero
                    }
                }
            }
            // Gate blur allocation and rendering strictly to visible rows.
            val visibleBlurRange by remember(listState) {
                derivedStateOf {
                    val info = listState.layoutInfo.visibleItemsInfo
                    if (info.isEmpty()) IntRange.EMPTY
                    else info.first().index..info.last().index
                }
            }
            val needsOffscreen = shine || fadeEdges
            MaterialTheme(colorScheme = MaterialTheme.colorScheme, typography = typography) {
                LazyColumn(
                    state = listState,
                    contentPadding = PaddingValues(
                        top = with(density) { restingPx.toDp() },
                        bottom = maxHeight * 0.55f,
                    ),
                    modifier = Modifier
                        .fillMaxSize()
                        .nestedScroll(scrollDirectionConnection)
                        .graphicsLayer {
                            compositingStrategy = if (needsOffscreen) CompositingStrategy.Offscreen else CompositingStrategy.Auto
                            this.blendMode = if (shine) BlendMode.Plus else BlendMode.SrcOver
                        }
                        .then(if (fadeEdges) Modifier.lyricsEdgeFade(topFade, bottomFade, anchorDp) else Modifier),
                ) {
                    items(
                        count = items.size + if (footer != null) 1 else 0,
                        key = { it },
                        contentType = { row ->
                            when {
                                row == footerRow -> 2
                                items[row] is LyricsListItem.Indicator -> 1
                                else -> 0
                            }
                        }
                    ) { row ->
                        if (row == footerRow) {
                            footer?.invoke()
                            return@items
                        }
                        val st = active
                        when (val item = items[row]) {
                            is LyricsListItem.Line -> {
                                val t = timelineByRow[row]
                                val isActive = row in st.activeRows
                                val signed = if (st.anchorRow < 0) row else row - st.anchorRow
                                val distance = kotlin.math.abs(signed)
                                var lineSettled by remember(item.entry) { mutableStateOf(true) }
                                var wasActive by remember(item.entry) { mutableStateOf(isActive) }
                                var colorSettled by remember(item.entry) { mutableStateOf(true) }
                                val justDeactivated = wasActive && !isActive
                                if (isActive || wasActive) {
                                    LaunchedEffect(isActive) {
                                        if (isActive) {
                                            wasActive = true
                                            colorSettled = false
                                        } else if (wasActive) {
                                            colorSettled = false
                                            // Wait for any long trailing word's remaining span plus the
                                            // 1000ms release/elevation & line color settle animations
                                            // before starting blur or freezing the row.
                                            val lastWordEndMs = maxOf(
                                                t?.sourceEndTimeMs ?: item.entry.time,
                                                item.entry.words?.lastOrNull()?.let { (it.endTime * 1000).toLong() } ?: 0L
                                            )
                                            val tailRemainingMs = (lastWordEndMs - position()).coerceIn(0L, 1_500L)
                                            delay(tailRemainingMs + 1_150L)
                                            wasActive = false
                                            colorSettled = true
                                        }
                                    }
                                }
                                val maxBlurDist = if (optimizedBlur) 2 else 4
                                val cappedDistance = distance.coerceAtMost(maxBlurDist)
                                var displayBlurDist by remember(item.entry) { mutableIntStateOf(cappedDistance) }
                                LaunchedEffect(cappedDistance, optimizedBlur, scroller.followPlayback) {
                                    if (optimizedBlur && scroller.followPlayback && cappedDistance != displayBlurDist) {
                                        // Update blur state while scrolling instead of snapping before movement begins.
                                        delay(180L)
                                    }
                                    displayBlurDist = cappedDistance
                                }
                                val effectiveBlurDist = if (optimizedBlur) displayBlurDist else cappedDistance
                                val isRowSettled = !isActive &&
                                    !justDeactivated &&
                                    lineSettled &&
                                    colorSettled
                                val blurTarget = if (
                                    blurEnabled &&
                                    !suppressBlur &&
                                    scroller.followPlayback &&
                                    if (optimizedBlur) isRowSettled else !isActive
                                ) {
                                    with(density) {
                                        (effectiveBlurDist * 1.5f * PlayerPreferences.lyricsBlurMultiplier).dp.toPx()
                                    }
                                } else 0f
                                // Keep animated blur State unread in composition so RenderEffect transitions
                                // never recompose InlineLyricsLine at 60-120fps.
                                val rawBlurState = if (!optimizedBlur) {
                                    animateFloatAsState(
                                        targetValue = blurTarget,
                                        animationSpec = tween(durationMillis = 360, easing = FastOutSlowInEasing),
                                        label = "lyricBlur"
                                    )
                                } else null
                                // Freeze settled inactive rows both when pre-blurred and during manual scroll
                                // so scrolling renders lightweight Text instead of mounting WordLevelLyrics.
                                val shouldFreezeRow =
                                    isRowSettled && (!scroller.followPlayback || (optimizedBlur && blurTarget > 0.5f))
                                val frozenPosition = remember(item.entry.time) { { item.entry.time } }
                                val usesStagger = scrollAnimation != PlayerPreferences.LyricsScrollAnimation.Precise
                                val isSelected = isLineSelected(item.entry.time)
                                val resolveLineAlign: (String?) -> TextAlign = { agent ->
                                    val normalized = agent?.trim()?.lowercase()
                                    if (!hasMultipleSingers || align == TextAlign.Center || normalized.isNullOrEmpty()) {
                                        align
                                    } else {
                                        when {
                                            normalized == "v1" -> TextAlign.Start
                                            normalized == "v2" || normalized == "v1000" -> TextAlign.End
                                            normalized.startsWith("v") && normalized.removePrefix("v").toIntOrNull()?.rem(2) == 0 -> TextAlign.End
                                            normalized != primaryAgent -> TextAlign.End
                                            else -> align
                                        }
                                    }
                                }
                                val lineAlign = remember(item.entry.agent, hasMultipleSingers, align, primaryAgent) {
                                    resolveLineAlign(item.entry.agent)
                                }
                                InlineLyricsLine(
                                    entry = item.entry,
                                    isActive = isActive,
                                    signedDistance = signed,
                                    distance = distance,
                                    currentPosition = if (shouldFreezeRow) frozenPosition else position,
                                    adjustedEndTimeMs = t?.sourceEndTimeMs,
                                    isAutoScrollEnabled = scroller.followPlayback,
                                    isLrcSynced = true,
                                    onSeek = {
                                        onLineTap(item.entry.time, t?.sourceEndTimeMs ?: (item.entry.time + 5_000L))
                                    },
                                    onLongClick = {
                                        onLineLongPress(item.entry.time, t?.sourceEndTimeMs ?: (item.entry.time + 5_000L))
                                    },
                                    alignment = lineAlign,
                                    hasMultipleSingers = hasMultipleSingers,
                                    isSelected = isSelected,
                                    selectionShape = if (!isSelected) {
                                        DefaultSelectionShape
                                    } else {
                                        val prevSelected = (items.getOrNull(row - 1) as? LyricsListItem.Line)
                                            ?.let { isLineSelected(it.entry.time) } == true
                                        val nextSelected = (items.getOrNull(row + 1) as? LyricsListItem.Line)
                                            ?.let { isLineSelected(it.entry.time) } == true
                                        if (!prevSelected && !nextSelected) DefaultSelectionShape else RoundedCornerShape(
                                            topStart = if (prevSelected) 0.dp else 12.dp,
                                            topEnd = if (prevSelected) 0.dp else 12.dp,
                                            bottomStart = if (nextSelected) 0.dp else 12.dp,
                                            bottomEnd = if (nextSelected) 0.dp else 12.dp,
                                        )
                                    },
                                    isSelectionMode = false,
                                    textSizeMultiplier = multiplier,
                                    textColor = textColor,
                                    textMeasurer = textMeasurer,
                                    isInteractive = true,
                                    isPlaying = if (shouldFreezeRow) false else isPlaying,
                                    isFrozen = shouldFreezeRow,
                                    isPlusLighter = shine,
                                    // Use constant blurTarget on Android 11- so each line blurs once instead of re-blurring per fade frame.
                                    legacyBlurPx = if (optimizedBlur && isRowSettled && blurTarget > 0.5f) blurTarget else 0f,
                                    onSettledChanged = { lineSettled = it },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .graphicsLayer {
                                            if (usesStagger) {
                                                translationY = scroller.stagger.lagOf(row)
                                            }
                                            renderEffect = if (!optimizedBlur && (row in visibleBlurRange)) {
                                                val currentBlur = rawBlurState?.value ?: 0f
                                                if (currentBlur > 0.5f) {
                                                    val quantized = (currentBlur * 4f).toInt().coerceAtLeast(1)
                                                    val radius = quantized / 4f
                                                    val cacheKey = quantized * 2
                                                    blurEffectCache.getOrPut(cacheKey) {
                                                        BlurEffect(radius, radius, TileMode.Decal)
                                                    }
                                                } else null
                                            } else null
                                        },
                                )
                            }
                            is LyricsListItem.Indicator -> {
                                val indicatorAlign = remember(items, row, hasMultipleSingers, align, primaryAgent, dotsAlign) {
                                    var nextRow = row + 1
                                    var nextAgent: String? = null
                                    var foundNextLine = false
                                    while (nextRow < items.size) {
                                        val candidate = items[nextRow]
                                        if (candidate is LyricsListItem.Line) {
                                            nextAgent = candidate.entry.agent
                                            foundNextLine = true
                                            break
                                        }
                                        nextRow++
                                    }
                                    val normalized = nextAgent?.trim()?.lowercase()
                                    val nextTextAlign = if (!foundNextLine || !hasMultipleSingers || align == TextAlign.Center || normalized.isNullOrEmpty()) {
                                        align
                                    } else {
                                        when {
                                            normalized == "v1" -> TextAlign.Start
                                            normalized == "v2" || normalized == "v1000" -> TextAlign.End
                                            normalized.startsWith("v") && normalized.removePrefix("v").toIntOrNull()?.rem(2) == 0 -> TextAlign.End
                                            normalized != primaryAgent -> TextAlign.End
                                            else -> align
                                        }
                                    }
                                    when (nextTextAlign) {
                                        TextAlign.End -> KaraokeAlignment.End
                                        TextAlign.Center -> KaraokeAlignment.Center
                                        else -> KaraokeAlignment.Start
                                    }
                                }
                                val rowModifier = Modifier
                                    .fillMaxWidth()
                                    .graphicsLayer { translationY = scroller.stagger.lagOf(row) }
                                KaraokeBreathingDots(
                                    alignment = indicatorAlign,
                                    startTimeMs = item.gapStartMs.toInt(),
                                    endTimeMs = item.gapEndMs.toInt(),
                                    currentTimeProvider = { position().toInt().coerceAtLeast(0) },
                                    defaults = dotsDefaults,
                                    modifier = rowModifier,
                                )
                            }
                            is LyricsListItem.Provider -> Unit
                        }
                    }
                }
            }
        }
    }
}
