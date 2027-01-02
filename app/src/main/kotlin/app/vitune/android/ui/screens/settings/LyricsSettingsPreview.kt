package app.vitune.android.ui.screens.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextMotion
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import app.vitune.android.Database
import app.vitune.android.LocalPlayerServiceBinder
import app.vitune.android.lyrics.LyricsEntry
import app.vitune.android.lyrics.LyricsHelper
import app.vitune.android.lyrics.LyricsUtils
import app.vitune.android.lyrics.WordTimestamp
import app.vitune.android.lyrics.toSyncedLyrics
import app.vitune.android.models.Lyrics
import app.vitune.android.preferences.PlayerPreferences
import app.vitune.android.ui.screens.player.lyricsview.LyricsViewHandle
import app.vitune.android.ui.screens.player.lyricsview.MetroLyricsView
import app.vitune.android.utils.secondary
import app.vitune.android.utils.semiBold
import app.vitune.core.ui.LocalAppearance
import com.mocharealm.accompanist.lyrics.ui.composable.list.rememberLyricsLazyListState
import com.mocharealm.accompanist.lyrics.ui.composable.lyrics.KaraokeLyricsView
import com.mocharealm.accompanist.lyrics.ui.composable.lyrics.LyricsAnchor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext

private const val PREVIEW_VIDEO_ID = "twimusic_lyrics_preview_bad"
private const val PREVIEW_TITLE = "Bad"
private const val PREVIEW_ARTIST = "Michael Jackson"
private const val PREVIEW_ALBUM = "Bad"
private const val PREVIEW_DURATION_SECONDS = 247

private const val SAMPLE_CYCLE_DURATION_MS = 16_000L
private const val SAMPLE_CYCLE_COUNT = 24
private const val SAMPLE_TOTAL_DURATION_MS = SAMPLE_CYCLE_DURATION_MS * SAMPLE_CYCLE_COUNT

private object PreviewLyricsCache {
    @Volatile
    var entries: List<LyricsEntry>? = null
}

private fun buildSamplePreviewLyrics(): List<LyricsEntry> {
    fun line(
        offsetMs: Long,
        startMs: Long,
        words: List<Triple<String, Double, Double>>,
        translation: String? = null,
        romanized: String? = null,
        isBackground: Boolean = false,
        attachToNext: Boolean = false,
    ): LyricsEntry {
        val offsetSec = offsetMs / 1000.0
        val timestamps = words.mapIndexed { idx, (text, s, e) ->
            WordTimestamp(
                text = text,
                startTime = offsetSec + s,
                endTime = offsetSec + e,
                hasTrailingSpace = idx < words.lastIndex
            )
        }
        return LyricsEntry(
            time = offsetMs + startMs,
            text = words.joinToString(" ") { it.first },
            words = timestamps,
            isBackground = isBackground,
            attachToNext = attachToNext
        ).also { entry ->
            translation?.let { entry.translatedTextFlow.value = it }
            romanized?.let { entry.romanizedTextFlow.value = it }
        }
    }

    val result = ArrayList<LyricsEntry>(SAMPLE_CYCLE_COUNT * 5)
    for (cycle in 0 until SAMPLE_CYCLE_COUNT) {
        val offsetMs = cycle * SAMPLE_CYCLE_DURATION_MS
        result += line(
            offsetMs = offsetMs,
            startMs = 0L,
            words = listOf(
                Triple("You", 0.0, 0.45),
                Triple("know", 0.45, 0.90),
                Triple("I'm", 0.90, 1.35),
                Triple("bad", 1.35, 3.30),
            ),
            translation = "Michael Jackson · Bad (1987)"
        )
        result += line(
            offsetMs = offsetMs,
            startMs = 3_600L,
            words = listOf(
                Triple("(Shamone,", 3.6, 4.25),
                Triple("yeah)", 4.25, 4.95),
            ),
            isBackground = true,
            attachToNext = true
        )
        result += line(
            offsetMs = offsetMs,
            startMs = 3_950L,
            words = listOf(
                Triple("Who's", 3.95, 4.55),
                Triple("bad?", 4.55, 5.45),
                Triple("Right", 5.45, 6.20),
                Triple("here", 6.20, 7.65),
            ),
            romanized = "Who's bad? Right here",
            translation = "Word sync, glow, and blur preview"
        )
        result += line(
            offsetMs = offsetMs,
            startMs = 8_100L,
            words = listOf(
                Triple("Feel", 8.1, 8.75),
                Triple("the", 8.75, 9.10),
                Triple("rhythm", 9.10, 10.10),
                Triple("tonight", 10.10, 11.75),
            ),
            translation = "Changes apply live as you toggle options"
        )
        result += line(
            offsetMs = offsetMs,
            startMs = 12_200L,
            words = listOf(
                Triple("Step", 12.2, 12.80),
                Triple("into", 12.80, 13.45),
                Triple("the", 13.45, 13.80),
                Triple("spotlight", 13.80, 15.50),
            )
        )
    }
    return result
}

@Composable
internal fun LyricsSettingsPreview(modifier: Modifier = Modifier) {
    val (colorPalette, typography) = LocalAppearance.current
    val binder = LocalPlayerServiceBinder.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val lifecycleState by lifecycleOwner.lifecycle.currentStateFlow.collectAsState()
    var mediaId by remember(binder?.player) { mutableStateOf(binder?.player?.currentMediaItem?.mediaId) }
    var isPlayerPlaying by remember(binder?.player) { mutableStateOf(binder?.player?.isPlaying == true) }
    androidx.compose.runtime.DisposableEffect(binder?.player) {
        val player = binder?.player
        mediaId = player?.currentMediaItem?.mediaId
        isPlayerPlaying = player?.isPlaying == true
        if (player == null) return@DisposableEffect onDispose {}
        val listener = object : androidx.media3.common.Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                isPlayerPlaying = isPlaying
            }

            override fun onMediaItemTransition(mediaItem: androidx.media3.common.MediaItem?, reason: Int) {
                mediaId = mediaItem?.mediaId
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                isPlayerPlaying = player.isPlaying
            }
        }
        player.addListener(listener)
        onDispose { player.removeListener(listener) }
    }

    val liveLyrics by produceState<Lyrics?>(initialValue = null, mediaId) {
        val currentMediaId = mediaId
        if (currentMediaId.isNullOrBlank()) {
            value = null
            return@produceState
        }
        withContext(Dispatchers.IO) {
            combine(
                Database.lyrics(currentMediaId),
                LyricsHelper.sessionLyrics
            ) { dbLyrics, session ->
                dbLyrics ?: session[currentMediaId]
            }.distinctUntilChanged().collect { value = it }
        }
    }

    val liveEntries by produceState<List<LyricsEntry>>(initialValue = emptyList(), liveLyrics?.synced) {
        val synced = liveLyrics?.synced
        value = if (synced.isNullOrBlank() || LyricsUtils.isInstrumentalPlaceholder(synced)) {
            emptyList()
        } else {
            withContext(Dispatchers.Default) {
                runCatching { LyricsUtils.parseLyrics(synced) }.getOrNull().orEmpty()
                    .filter { it.text.isNotBlank() }
            }
        }
    }

    val context = LocalContext.current
    val useCurrentLyrics = isPlayerPlaying && !mediaId.isNullOrBlank() && liveEntries.isNotEmpty()
    var fetchLoading by remember { mutableStateOf(PreviewLyricsCache.entries.isNullOrEmpty()) }
    var fetchFailed by remember { mutableStateOf(false) }
    var fetchAttempt by remember { mutableIntStateOf(0) }
    val fetchedPreviewEntries by produceState<List<LyricsEntry>>(
        initialValue = PreviewLyricsCache.entries.orEmpty(),
        useCurrentLyrics,
        fetchAttempt
    ) {
        if (useCurrentLyrics) return@produceState
        val cached = PreviewLyricsCache.entries
        if (!cached.isNullOrEmpty()) {
            fetchLoading = false
            fetchFailed = false
            value = cached
            return@produceState
        }
        fetchLoading = true
        fetchFailed = false
        try {
            val fetched = withContext(Dispatchers.IO) {
                runCatching {
                    LyricsHelper.getLyrics(
                        context = context,
                        videoId = PREVIEW_VIDEO_ID,
                        title = PREVIEW_TITLE,
                        artist = PREVIEW_ARTIST,
                        durationSeconds = PREVIEW_DURATION_SECONDS,
                        album = PREVIEW_ALBUM
                    )
                }.getOrNull()
            }
            val raw = fetched?.lyrics
            if (!raw.isNullOrBlank() && !LyricsUtils.isInstrumentalPlaceholder(raw)) {
                val parsed = withContext(Dispatchers.Default) {
                    runCatching { LyricsUtils.parseLyrics(raw) }.getOrNull().orEmpty()
                        .filter { it.text.isNotBlank() }
                }
                if (parsed.size >= 2 && parsed.any { it.time > 0L }) {
                    PreviewLyricsCache.entries = parsed
                    value = parsed
                } else {
                    fetchFailed = true
                }
            } else {
                fetchFailed = true
            }
        } finally {
            fetchLoading = false
        }
    }

    val sampleEntries = remember { buildSamplePreviewLyrics() }
    val usingFetchedPreview = !useCurrentLyrics && fetchedPreviewEntries.isNotEmpty()
    val entries = when {
        useCurrentLyrics -> liveEntries
        usingFetchedPreview -> fetchedPreviewEntries
        else -> sampleEntries
    }
    val startOffset = if (useCurrentLyrics) (liveLyrics?.startTime ?: 0L) else 0L
    val previewStartMs = if (usingFetchedPreview) (fetchedPreviewEntries.firstOrNull()?.time ?: 0L) else 0L
    val previewLoopDurationMs = if (usingFetchedPreview) {
        val last = fetchedPreviewEntries.lastOrNull()
        val lastEnd = maxOf(
            (last?.time ?: 0L) + 5_000L,
            last?.words?.lastOrNull()?.let { (it.endTime * 1000.0).toLong() + 1_500L } ?: 0L
        )
        lastEnd.coerceAtLeast(previewStartMs + 10_000L)
    } else {
        SAMPLE_TOTAL_DURATION_MS
    }

    var sampleSeekBaseMs by remember(usingFetchedPreview) { mutableLongStateOf(previewStartMs) }
    var sampleSeekVersion by remember(usingFetchedPreview) { mutableIntStateOf(0) }
    var currentPositionMs by remember { mutableLongStateOf(previewStartMs) }
    var isPreviewVisible by remember { mutableStateOf(true) }

    androidx.compose.runtime.LaunchedEffect(
        useCurrentLyrics,
        usingFetchedPreview,
        lifecycleState,
        sampleSeekBaseMs,
        sampleSeekVersion,
        startOffset,
        previewStartMs,
        previewLoopDurationMs,
        binder
    ) {
        if (lifecycleState != Lifecycle.State.RESUMED) return@LaunchedEffect
        if (useCurrentLyrics) {
            val player = binder?.player ?: return@LaunchedEffect
            var anchored = false
            var smoothPosMs = 0.0
            var lastFrameNanos = 0L
            var lastRawPos = 0L
            while (isActive) {
                if (!isPreviewVisible) {
                    anchored = false
                    androidx.compose.runtime.snapshotFlow { isPreviewVisible }.first { it }
                    continue
                }
                val nowNanos = withFrameNanos { it }
                val rawPos = (binder.currentPlaybackPositionMs - startOffset).coerceAtLeast(0L)
                if (!player.isPlaying) {
                    anchored = false
                    smoothPosMs = rawPos.toDouble()
                    lastRawPos = rawPos
                    currentPositionMs = rawPos
                    delay(80L)
                    continue
                }
                val speed = player.playbackParameters.speed.coerceAtLeast(0.1f).toDouble()
                if (!anchored ||
                    rawPos < lastRawPos - 100L ||
                    kotlin.math.abs(rawPos.toDouble() - smoothPosMs) > 300.0
                ) {
                    anchored = true
                    lastFrameNanos = nowNanos
                    lastRawPos = rawPos
                    smoothPosMs = rawPos.toDouble()
                    currentPositionMs = rawPos
                } else {
                    val dtMs = ((nowNanos - lastFrameNanos) / 1_000_000.0).coerceIn(0.0, 100.0)
                    lastFrameNanos = nowNanos
                    lastRawPos = rawPos
                    val baseDelta = dtMs * speed
                    val drift = rawPos.toDouble() - (smoothPosMs + baseDelta)
                    // Gentle <= 8% correction keeps wipes at a steady, even speed like Metrolist.
                    val maxAdj = baseDelta * 0.08
                    val adj = if (kotlin.math.abs(drift) > 25.0) {
                        (drift * 0.05).coerceIn(-maxAdj, maxAdj)
                    } else 0.0
                    smoothPosMs += (baseDelta + adj).coerceAtLeast(0.0)
                    currentPositionMs = smoothPosMs.toLong()
                }
            }
        } else {
            val initialBase = if (sampleSeekVersion > 0) sampleSeekBaseMs else previewStartMs
            var baseMs = initialBase.coerceIn(0L, (previewLoopDurationMs - 1_000L).coerceAtLeast(0L))
            var startNanos = withFrameNanos { it }
            currentPositionMs = baseMs
            while (isActive) {
                if (!isPreviewVisible) {
                    val pausedAtMs = currentPositionMs
                    androidx.compose.runtime.snapshotFlow { isPreviewVisible }.first { it }
                    baseMs = pausedAtMs
                    startNanos = withFrameNanos { it }
                    continue
                }
                val nowNanos = withFrameNanos { it }
                val elapsedMs = ((nowNanos - startNanos) / 1_000_000L).coerceAtLeast(0L)
                val next = baseMs + elapsedMs
                if (next >= previewLoopDurationMs) {
                    baseMs = previewStartMs
                    startNanos = nowNanos
                    currentPositionMs = previewStartMs
                } else {
                    currentPositionMs = next
                }
            }
        }
    }

    val lightBackdrop = colorPalette.background1.luminance() > 0.5f
    val appFont = if (PlayerPreferences.lyricsUseAppFont) typography.xs.fontFamily else null
    val handle = remember { LyricsViewHandle() }

    Column(
        modifier = modifier
            .onGloballyPositioned { coords ->
                isPreviewVisible = coords.isAttached && !coords.boundsInWindow().isEmpty
            }
            .clip(RoundedCornerShape(20.dp))
            .background(colorPalette.background1)
    ) {
        BasicText(
            text = "Preview",
            style = typography.xs.semiBold.secondary,
            modifier = Modifier.padding(start = 16.dp, top = 10.dp, bottom = 2.dp)
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 8.dp, vertical = 4.dp)
                .clipToBounds()
        ) {
            when {
                !useCurrentLyrics && fetchLoading -> {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(20.dp, Alignment.CenterVertically),
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 16.dp, vertical = 12.dp)
                            .semantics { contentDescription = "Loading preview lyrics" }
                    ) {
                        repeat(3) { index ->
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(if (index == 1) 0.6f else 0.85f)
                                    .height(22.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(colorPalette.background2)
                            )
                        }
                    }
                }

                !useCurrentLyrics && fetchFailed && fetchedPreviewEntries.isEmpty() -> {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                        modifier = Modifier.fillMaxSize()
                    ) {
                        BasicText(
                            text = "Lyrics not found",
                            style = typography.xs.semiBold.secondary
                        )
                        TextButton(onClick = { fetchAttempt++ }) {
                            BasicText(
                                text = "Retry",
                                style = typography.xs.semiBold.copy(color = colorPalette.accent)
                            )
                        }
                    }
                }

                else -> {
                    key(
                        PlayerPreferences.lyricsAnimationStyle,
                        PlayerPreferences.lyricsLocation,
                        PlayerPreferences.lyricsTextPosition,
                        PlayerPreferences.lyricsUseAppFont,
                        PlayerPreferences.lyricsRomanizedOnly,
                        PlayerPreferences.lyricsShowTranslation,
                        PlayerPreferences.lyricsShowRomanization,
                        when {
                            useCurrentLyrics -> mediaId
                            usingFetchedPreview -> "preview_bad"
                            else -> "sample"
                        }
                    ) {
                        if (PlayerPreferences.lyricsAnimationStyle == PlayerPreferences.LyricsAnimationStyle.Accompanist) {
                            val accompanistListState = rememberLyricsLazyListState()
                            val textPosition = PlayerPreferences.lyricsTextPosition
                            val syncedLyrics = remember(entries, textPosition) {
                                entries.toSyncedLyrics(textPosition = textPosition)
                            }
                            val accompanistAnchor = if (PlayerPreferences.lyricsLocation == PlayerPreferences.LyricsLocation.Center) {
                                LyricsAnchor.Fraction(0.38f)
                            } else {
                                LyricsAnchor.Fixed(20.dp)
                            }
                            val accompanistBlend = if (PlayerPreferences.lyricsShine && !lightBackdrop) {
                                BlendMode.Plus
                            } else {
                                BlendMode.SrcOver
                            }
                            val baseStyle = LocalTextStyle.current
                            val normalLineStyle = remember(baseStyle, appFont) {
                                baseStyle.copy(
                                    fontSize = 19.sp,
                                    lineHeight = TextUnit.Unspecified,
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = appFont,
                                    textMotion = TextMotion.Animated,
                                )
                            }
                            val translationStyle = remember(baseStyle, appFont) {
                                baseStyle.copy(
                                    fontSize = 12.sp,
                                    lineHeight = TextUnit.Unspecified,
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = appFont,
                                    textMotion = TextMotion.Animated,
                                )
                            }
                            val accompanimentStyle = remember(baseStyle, appFont) {
                                baseStyle.copy(
                                    fontSize = 13.sp,
                                    lineHeight = TextUnit.Unspecified,
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = appFont,
                                    textMotion = TextMotion.Animated,
                                )
                            }
                            val phoneticStyle = remember(normalLineStyle) {
                                normalLineStyle.copy(
                                    fontSize = 12.sp,
                                    lineHeight = TextUnit.Unspecified,
                                    fontWeight = FontWeight.SemiBold,
                                    textMotion = TextMotion.Static,
                                )
                            }
                            KaraokeLyricsView(
                                listState = accompanistListState,
                                lyrics = syncedLyrics,
                                currentPosition = { currentPositionMs.toInt() },
                                onLineClicked = { line ->
                                    if (useCurrentLyrics) {
                                        binder?.player?.seekTo(line.start.toLong() + startOffset)
                                    } else {
                                        sampleSeekBaseMs = line.start.toLong().coerceIn(0L, (previewLoopDurationMs - 1_000L).coerceAtLeast(0L))
                                        sampleSeekVersion++
                                    }
                                },
                                onLinePressed = {},
                                isLineHighlighted = { false },
                                suppressBlur = false,
                                normalLineTextStyle = normalLineStyle,
                                translationTextStyle = translationStyle,
                                accompanimentLineTextStyle = accompanimentStyle,
                                phoneticTextStyle = phoneticStyle,
                                textColor = colorPalette.text,
                                blendMode = accompanistBlend,
                                useBlurEffect = PlayerPreferences.lyricsLineBlur,
                                showTranslation = PlayerPreferences.lyricsShowTranslation,
                                showPhonetic = PlayerPreferences.lyricsShowRomanization && !PlayerPreferences.lyricsRomanizedOnly,
                                anchor = accompanistAnchor,
                                blurDelta = PlayerPreferences.accompanistBlurDelta * PlayerPreferences.lyricsBlurMultiplier,
                                itemSpacing = PlayerPreferences.accompanistItemSpacing.coerceAtLeast(14).dp,
                                scrollAnimationSpec = app.vitune.android.ui.screens.player.lyricsview.lyricsScrollAnimationSpec(
                                    speed = PlayerPreferences.lyricsScrollSpeed,
                                    style = PlayerPreferences.lyricsScrollAnimation
                                ),
                                scrollChain = if (PlayerPreferences.lyricsScrollAnimation == PlayerPreferences.LyricsScrollAnimation.Accompanist) {
                                    app.vitune.android.ui.screens.player.lyricsview.accompanistScrollChain(
                                        bounce = PlayerPreferences.lyricsAccompanistBounce,
                                        speed = PlayerPreferences.lyricsScrollSpeed
                                    )
                                } else null,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            MetroLyricsView(
                                entries = entries,
                                entriesRevision = when {
                                    useCurrentLyrics -> mediaId
                                    usingFetchedPreview -> "preview_bad"
                                    else -> "sample"
                                },
                                positionMs = { currentPositionMs },
                                isPlaying = if (useCurrentLyrics) isPlayerPlaying else lifecycleState == Lifecycle.State.RESUMED,
                                isLandscape = false,
                                textColor = colorPalette.text,
                                lightBackdrop = lightBackdrop,
                                suppressBlur = false,
                                appFontFamily = appFont,
                                handle = handle,
                                isLineSelected = { false },
                                onLineTap = { startMs, _ ->
                                    if (useCurrentLyrics) {
                                        binder?.player?.seekTo(startMs + startOffset)
                                    } else {
                                        sampleSeekBaseMs = startMs.coerceIn(0L, (previewLoopDurationMs - 1_000L).coerceAtLeast(0L))
                                        sampleSeekVersion++
                                    }
                                    handle.resume()
                                },
                                onLineLongPress = { _, _ -> },
                                onUserScroll = {},
                                textSizeScale = 0.60f,
                                restingTopDp = 24.dp,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                    }
                }
            }
        }
    }
}
