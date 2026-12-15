package app.vitune.android.ui.screens.player

import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.media3.common.MediaItem
import app.vitune.android.Database
import app.vitune.android.R
import app.vitune.android.audio.WaveformCache
import app.vitune.android.audio.WaveformData
import app.vitune.android.lyrics.LyricsEntry
import app.vitune.android.lyrics.LyricsUtils
import app.vitune.android.models.FavouritePartLoop
import app.vitune.android.models.Lyrics
import app.vitune.android.preferences.PlayerPreferences
import app.vitune.android.query
import app.vitune.android.service.PlayerService
import app.vitune.android.service.clampLoopCrossfadeMs
import app.vitune.android.service.maxLoopCrossfadeMs
import app.vitune.android.ui.components.themed.Slider
import app.vitune.android.ui.components.themed.Switch
import app.vitune.android.utils.getAppIcon
import app.vitune.core.ui.LocalAppearance
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToLong

private enum class LoopHandle { Start, End }
private enum class LoopSnapMode(val label: String) {
    Off("Free"),
    Lyrics("Lyrics"),
    Beats("Beats")
}

private data class LoopSnapshot(
    val startMs: Long,
    val endMs: Long,
    val crossfadeEnabled: Boolean,
    val crossfadeSec: Float
)

private fun contrastRatio(fg: Color, bg: Color): Float {
    val l1 = fg.luminance() + 0.05f
    val l2 = bg.luminance() + 0.05f
    return max(l1, l2) / min(l1, l2)
}

private fun bestContrastContent(bg: Color): Color {
    val dark = Color(0xFF0E0E12)
    val light = Color(0xFFFFFFFF)
    return if (contrastRatio(dark, bg) >= contrastRatio(light, bg)) dark else light
}

private fun formatLoopSummaryMs(ms: Long): String {
    val totalSec = (ms / 1_000L).coerceAtLeast(0L)
    return "%d:%02d".format(totalSec / 60L, totalSec % 60L)
}

private fun formatLoopEditorMs(ms: Long): String {
    val clamped = ms.coerceAtLeast(0L)
    val totalTenths = (clamped + 50L) / 100L
    val tenths = totalTenths % 10L
    val totalSec = totalTenths / 10L
    return "%d:%02d.%d".format(totalSec / 60L, totalSec % 60L, tenths)
}

private fun scaledMinLoopMs(songDurationMs: Long): Long =
    (songDurationMs / 5L).coerceIn(250L, 1_000L)

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun LoopFavouritePartSheet(
    binder: PlayerService.Binder?,
    mediaItem: MediaItem?,
    position: Long,
    duration: Long,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val (colorPalette, typography) = LocalAppearance.current
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    val activeItem = mediaItem ?: return
    val openedMediaId = remember { activeItem.mediaId }

    // Close cleanly if song changes while sheet is open.
    LaunchedEffect(activeItem.mediaId) {
        if (activeItem.mediaId != openedMediaId) {
            onDismiss()
        }
    }

    val reducedMotion = remember(context) {
        runCatching {
            Settings.Global.getFloat(
                context.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f
            ) == 0f
        }.getOrDefault(false)
    }

    val songDurationMs = duration.takeIf { it > 500L } ?: 180_000L
    val minLoopMs = remember(songDurationMs) { scaledMinLoopMs(songDurationMs) }

    val existingActive = binder?.favouritePartLoop?.takeIf {
        it.enabled && it.mediaId == activeItem.mediaId
    }
    val savedForSong by remember(activeItem.mediaId) {
        Database.favouritePartLoop(activeItem.mediaId).distinctUntilChanged()
    }.collectAsState(initial = null)
    val allSavedLoops by remember {
        Database.favouritePartLoops().distinctUntilChanged()
    }.collectAsState(initial = emptyList())

    val initialStart = (existingActive?.startMs ?: savedForSong?.startMs ?: 0L)
        .coerceIn(0L, (songDurationMs - minLoopMs).coerceAtLeast(0L))
    val initialEnd = (existingActive?.endMs ?: savedForSong?.endMs ?: songDurationMs)
        .coerceIn((initialStart + minLoopMs).coerceAtMost(songDurationMs), songDurationMs)

    var startMs by rememberSaveable(openedMediaId) { mutableLongStateOf(initialStart) }
    var endMs by rememberSaveable(openedMediaId) { mutableLongStateOf(initialEnd) }
    var loopCrossfade by rememberSaveable(openedMediaId) {
        mutableStateOf(existingActive?.crossfadeEnabled ?: savedForSong?.crossfadeEnabled ?: true)
    }
    var loopCrossfadeSec by rememberSaveable(openedMediaId) {
        mutableFloatStateOf(existingActive?.crossfadeDurationSec ?: savedForSong?.crossfadeDurationSec ?: 2f)
    }
    var activeHandleName by rememberSaveable(openedMediaId) { mutableStateOf(LoopHandle.Start.name) }
    var snapModeName by rememberSaveable(openedMediaId) { mutableStateOf(LoopSnapMode.Lyrics.name) }
    var zoomLevel by rememberSaveable(openedMediaId) { mutableFloatStateOf(3.0f) }
    var panCenterMs by rememberSaveable(openedMediaId) { mutableLongStateOf((initialStart + initialEnd) / 2L) }
    var hasUserEdited by rememberSaveable(openedMediaId) { mutableStateOf(false) }
    var hasTappedStartOnce by rememberSaveable(openedMediaId) { mutableStateOf(false) }
    var showSavedLoopsTab by rememberSaveable(openedMediaId) { mutableStateOf(false) }

    val activeHandle = LoopHandle.valueOf(activeHandleName)
    val snapMode = LoopSnapMode.valueOf(snapModeName)

    var previewTimeMs by remember(openedMediaId) {
        mutableLongStateOf(existingActive?.startMs ?: position.coerceIn(0L, songDurationMs))
    }
    var previewLabel by remember(openedMediaId) {
        mutableStateOf(if (existingActive != null) "Start" else "Current")
    }
    var isPreviewPlaying by remember { mutableStateOf(false) }
    var inlineError by remember { mutableStateOf<String?>(null) }
    var donePressed by remember { mutableStateOf(false) }
    var clearedExplicitly by remember { mutableStateOf(false) }
    var adjustmentCount by remember { mutableIntStateOf(0) }
    val openedAtMs = remember { System.currentTimeMillis() }

    // Undo / Redo stacks
    val undoStack = remember { mutableStateListOf<LoopSnapshot>() }
    val redoStack = remember { mutableStateListOf<LoopSnapshot>() }

    fun pushUndoSnapshot() {
        undoStack.add(LoopSnapshot(startMs, endMs, loopCrossfade, loopCrossfadeSec))
        if (undoStack.size > 40) undoStack.removeAt(0)
        redoStack.clear()
    }

    fun applySnapshot(s: LoopSnapshot) {
        startMs = s.startMs.coerceIn(0L, (songDurationMs - minLoopMs).coerceAtLeast(0L))
        endMs = s.endMs.coerceIn((startMs + minLoopMs).coerceAtMost(songDurationMs), songDurationMs)
        loopCrossfade = s.crossfadeEnabled
        loopCrossfadeSec = s.crossfadeSec
        hasUserEdited = true
    }

    // Telemetry: opened / abandoned
    LaunchedEffect(openedMediaId) {
        PlayerPreferences.loopSheetOpenedCount += 1
    }

    // Persist changes on dismiss (swipe down / back) unless Clear was used
    fun commitAndPersist(showToast: Boolean) {
        val clampedFadeSec = (clampLoopCrossfadeMs(
            (loopCrossfadeSec * 1_000f).toLong(),
            (endMs - startMs).coerceAtLeast(minLoopMs)
        ) / 1_000f)
        binder?.setFavouritePartLoop(
            startMs = startMs,
            endMs = endMs,
            crossfadeEnabled = loopCrossfade && clampedFadeSec > 0f,
            crossfadeDurationSec = clampedFadeSec,
            enabled = true
        )
        val title = activeItem.mediaMetadata.title?.toString().orEmpty()
        val artist = activeItem.mediaMetadata.artist?.toString().orEmpty()
        query {
            Database.upsert(
                FavouritePartLoop(
                    mediaId = activeItem.mediaId,
                    title = title,
                    artist = artist,
                    startMs = startMs,
                    endMs = endMs,
                    crossfadeEnabled = loopCrossfade && clampedFadeSec > 0f,
                    crossfadeDurationSec = clampedFadeSec,
                    updatedAt = System.currentTimeMillis()
                )
            )
        }
        if (showToast) {
            Toast.makeText(
                context,
                "Looping ${formatLoopSummaryMs(startMs)}–${formatLoopSummaryMs(endMs)}",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    fun dismissKeepingChanges() {
        if (!clearedExplicitly && (hasUserEdited || existingActive != null)) {
            commitAndPersist(showToast = false)
        }
        if (!donePressed && !clearedExplicitly) {
            PlayerPreferences.loopSheetAbandonedCount += 1
        }
        onDismiss()
    }

    BackHandler { dismissKeepingChanges() }

    // Lyrics loading (synced or unsynced fallback)
    val lyricsEntity by produceState<Lyrics?>(
        initialValue = null,
        activeItem.mediaId
    ) {
        withContext(Dispatchers.IO) {
            Database.lyrics(activeItem.mediaId).distinctUntilChanged().collect { value = it }
        }
    }

    val formatEntity by produceState<app.vitune.android.models.Format?>(
        initialValue = null,
        activeItem.mediaId
    ) {
        withContext(Dispatchers.IO) {
            Database.format(activeItem.mediaId).distinctUntilChanged().collect { value = it }
        }
    }

    val isTrackCached = remember(activeItem.mediaId, formatEntity?.contentLength, binder) {
        binder?.isTrackCached(activeItem.mediaId, formatEntity?.contentLength)
            ?: activeItem.localConfiguration?.uri?.scheme.let { it == "file" || it == "content" }
    }

    val waveformData by produceState<WaveformData?>(
        initialValue = WaveformCache.getMemoryCached(activeItem.mediaId),
        activeItem.mediaId,
        isTrackCached,
        formatEntity?.contentLength,
        songDurationMs
    ) {
        if (!isTrackCached) {
            value = null
            return@produceState
        }
        val localUri = activeItem.localConfiguration?.uri?.takeIf {
            it.scheme == "file" || it.scheme == "content"
        }
        value = WaveformCache.getOrCompute(
            context = context,
            cache = binder?.cache,
            mediaId = activeItem.mediaId,
            localUri = localUri,
            contentLength = formatEntity?.contentLength,
            durationMs = songDurationMs
        )
    }

    val parsedLyrics by produceState<List<LyricsEntry>>(
        initialValue = emptyList(),
        lyricsEntity?.synced,
        lyricsEntity?.fixed,
        songDurationMs
    ) {
        val synced = lyricsEntity?.synced?.takeIf { it.isNotBlank() }
        val fixed = lyricsEntity?.fixed?.takeIf { it.isNotBlank() }
        value = withContext(Dispatchers.Default) {
            if (synced != null) {
                runCatching { LyricsUtils.parseLyrics(synced) }
                    .getOrDefault(emptyList())
                    .filter { !it.isBackground }
                    .sortedBy { it.time }
            } else if (fixed != null) {
                val lines = fixed.lines().map { it.trim() }.filter { it.isNotEmpty() }
                val count = lines.size.coerceAtLeast(1)
                lines.mapIndexed { idx, line ->
                    val t = (idx.toLong() * songDurationMs) / count
                    LyricsEntry(time = t, text = line)
                }
            } else {
                emptyList()
            }
        }
    }

    // Debounced actual player seek while scrubbing (60fps UI, debounced seek)
    var pendingSeekMs by remember { mutableStateOf<Long?>(null) }
    LaunchedEffect(Unit) {
        snapshotFlow { pendingSeekMs }
            .collectLatest { target ->
                if (target != null) {
                    delay(85L)
                    binder?.player?.seekTo(target)
                }
            }
    }

    LaunchedEffect(isPreviewPlaying, position) {
        if (isPreviewPlaying) {
            previewTimeMs = position.coerceIn(0L, songDurationMs)
            previewLabel = "Previewing"
        }
    }

    fun snapTimestamp(rawMs: Long): Long {
        var result = rawMs.coerceIn(0L, songDurationMs)
        var didSnap = false
        when (snapMode) {
            LoopSnapMode.Lyrics -> {
                val offset = lyricsEntity?.startTime ?: 0L
                val nearest = parsedLyrics.minByOrNull { abs((it.time + offset) - result) }
                if (nearest != null && abs((nearest.time + offset) - result) <= 650L) {
                    result = (nearest.time + offset).coerceIn(0L, songDurationMs)
                    didSnap = true
                }
            }
            LoopSnapMode.Beats -> {
                val beat = waveformData?.snapToBeat(result, 180L)
                if (beat != null && beat != result) {
                    result = beat.coerceIn(0L, songDurationMs)
                    didSnap = true
                }
            }
            LoopSnapMode.Off -> Unit
        }
        // Always micro-snap to nearest PCM zero-crossing when available so the seam doesn't click.
        val zc = waveformData?.snapToZeroCrossing(result, 25L)
        if (zc != null && zc != result) {
            result = zc.coerceIn(0L, songDurationMs)
            didSnap = true
        }
        if (didSnap) {
            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
        return result
    }

    fun updateStart(rawStart: Long, recordUndo: Boolean = false, doSnap: Boolean = true) {
        if (recordUndo) pushUndoSnapshot()
        val snapped = if (doSnap) snapTimestamp(rawStart) else rawStart
        val maxStart = (endMs - minLoopMs).coerceAtLeast(0L)
        if (snapped > maxStart) {
            inlineError = "Minimum ${"%.1f".format(minLoopMs / 1000f)} s loop"
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        } else if (snapped < 0L) {
            inlineError = "Reached start of track"
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        } else {
            inlineError = null
        }
        startMs = snapped.coerceIn(0L, maxStart)
        previewTimeMs = startMs
        previewLabel = "Start"
        isPreviewPlaying = false
        hasUserEdited = true
        adjustmentCount++
        PlayerPreferences.loopHandleAdjustmentsCount += 1
        pendingSeekMs = startMs
    }

    fun updateEnd(rawEnd: Long, recordUndo: Boolean = false, doSnap: Boolean = true) {
        if (recordUndo) pushUndoSnapshot()
        val snapped = if (doSnap) snapTimestamp(rawEnd) else rawEnd
        val minEnd = (startMs + minLoopMs).coerceAtMost(songDurationMs)
        if (snapped < minEnd) {
            inlineError = "Minimum ${"%.1f".format(minLoopMs / 1000f)} s loop"
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        } else if (snapped > songDurationMs) {
            inlineError = "Reached end of track"
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        } else {
            inlineError = null
        }
        endMs = snapped.coerceIn(minEnd, songDurationMs)
        previewTimeMs = endMs
        previewLabel = "End"
        isPreviewPlaying = false
        hasUserEdited = true
        adjustmentCount++
        PlayerPreferences.loopHandleAdjustmentsCount += 1
        pendingSeekMs = endMs
    }

    fun nudgeActive(deltaMs: Long, recordUndo: Boolean) {
        if (activeHandle == LoopHandle.Start) {
            updateStart(startMs + deltaMs, recordUndo = recordUndo, doSnap = false)
        } else {
            updateEnd(endMs + deltaMs, recordUndo = recordUndo, doSnap = false)
        }
    }

    val loopLenMs = (endMs - startMs).coerceAtLeast(minLoopMs)
    val maxCrossfadeMs = maxLoopCrossfadeMs(loopLenMs)
    val maxCrossfadeSec = (maxCrossfadeMs / 1000f).coerceAtLeast(0.1f)
    val effectiveCrossfadeSec = loopCrossfadeSec.coerceIn(0.1f, maxCrossfadeSec)
    val crossfadeWasClamped = loopCrossfade && loopCrossfadeSec > maxCrossfadeSec + 0.05f

    val accent = colorPalette.accent
    val onAccent = bestContrastContent(accent)

    // Non-modal bottom sheet container (song stays visible and playing behind it)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .pointerInput(Unit) {
                var totalDragY = 0f
                detectVerticalDragGestures(
                    onDragStart = { totalDragY = 0f },
                    onVerticalDrag = { _, dragAmount ->
                        totalDragY += dragAmount
                    },
                    onDragEnd = {
                        if (totalDragY > with(density) { 88.dp.toPx() }) {
                            dismissKeepingChanges()
                        }
                    }
                )
            }
            .focusable()
            .onKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown) return@onKeyEvent false
                val step = if (event.isShiftPressed) 1_000L else 100L
                when (event.key) {
                    Key.DirectionLeft -> {
                        nudgeActive(-step, recordUndo = true)
                        true
                    }
                    Key.DirectionRight -> {
                        nudgeActive(step, recordUndo = true)
                        true
                    }
                    Key.DirectionUp, Key.DirectionDown -> {
                        activeHandleName = if (activeHandle == LoopHandle.Start) LoopHandle.End.name else LoopHandle.Start.name
                        true
                    }
                    else -> false
                }
            }
    ) {
        Surface(
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
            color = colorPalette.background1,
            tonalElevation = 6.dp,
            shadowElevation = 16.dp,
            border = BorderStroke(1.dp, colorPalette.textDisabled.copy(alpha = 0.18f)),
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 640.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 12.dp)
            ) {
                // Drag handle
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Box(
                        modifier = Modifier
                            .width(40.dp)
                            .height(4.dp)
                            .clip(CircleShape)
                            .background(colorPalette.textSecondary.copy(alpha = 0.45f))
                    )
                }

                // Header + m:ss summary chip + Saved Loops toggle
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (showSavedLoopsTab) "Saved loops" else "Loop favourite part",
                            style = typography.m,
                            fontWeight = FontWeight.SemiBold,
                            color = colorPalette.text,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = colorPalette.background2,
                            modifier = Modifier
                                .defaultMinSize(minHeight = 36.dp)
                                .clip(CircleShape)
                                .clickable { showSavedLoopsTab = !showSavedLoopsTab }
                        ) {
                            Text(
                                text = if (showSavedLoopsTab) "Editor" else "Saved (${allSavedLoops.size})",
                                style = typography.xs,
                                fontWeight = FontWeight.SemiBold,
                                color = colorPalette.text,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                            )
                        }
                        Surface(
                            shape = CircleShape,
                            color = colorPalette.background2
                        ) {
                            Text(
                                text = "${formatLoopSummaryMs(startMs)} – ${formatLoopSummaryMs(endMs)}",
                                style = typography.xs,
                                fontWeight = FontWeight.SemiBold,
                                color = colorPalette.text,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                            )
                        }
                    }
                }

                if (showSavedLoopsTab) {
                    if (allSavedLoops.isEmpty()) {
                        Text(
                            text = "No saved loops yet. Create a loop and tap Done to save it.",
                            style = typography.xs,
                            color = colorPalette.textSecondary,
                            modifier = Modifier.padding(vertical = 16.dp)
                        )
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            allSavedLoops.forEach { saved ->
                                val isCurrentSong = saved.mediaId == activeItem.mediaId
                                Surface(
                                    shape = RoundedCornerShape(16.dp),
                                    color = colorPalette.background2,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(16.dp))
                                        .clickable(enabled = isCurrentSong) {
                                            pushUndoSnapshot()
                                            startMs = saved.startMs.coerceIn(0L, (songDurationMs - minLoopMs).coerceAtLeast(0L))
                                            endMs = saved.endMs.coerceIn((startMs + minLoopMs).coerceAtMost(songDurationMs), songDurationMs)
                                            loopCrossfade = saved.crossfadeEnabled
                                            loopCrossfadeSec = saved.crossfadeDurationSec
                                            hasUserEdited = true
                                            showSavedLoopsTab = false
                                        }
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .defaultMinSize(minHeight = 52.dp)
                                            .padding(horizontal = 14.dp, vertical = 10.dp)
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = saved.title.ifBlank { saved.mediaId },
                                                style = typography.xs,
                                                fontWeight = FontWeight.SemiBold,
                                                color = if (isCurrentSong) accent else colorPalette.text,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = "${formatLoopSummaryMs(saved.startMs)} – ${formatLoopSummaryMs(saved.endMs)}" +
                                                    if (saved.artist.isNotBlank()) " · ${saved.artist}" else "",
                                                style = typography.xxs,
                                                color = colorPalette.textSecondary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        Text(
                                            text = "Delete",
                                            style = typography.xxs,
                                            fontWeight = FontWeight.SemiBold,
                                            color = colorPalette.textSecondary,
                                            maxLines = 1,
                                            softWrap = false,
                                            modifier = Modifier
                                                .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                                                .clickable {
                                                    query { Database.deleteFavouritePartLoop(saved.mediaId) }
                                                }
                                                .padding(horizontal = 8.dp, vertical = 14.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                } else {
                    // One-tap shortcuts row (<= 3 taps, < 5s)
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                    ) {
                        if (savedForSong != null && existingActive == null) {
                            ShortcutChip(
                                label = "Resume loop",
                                accent = accent,
                                containerColor = colorPalette.background2,
                                contentColor = colorPalette.text
                            ) {
                                pushUndoSnapshot()
                                startMs = savedForSong!!.startMs.coerceIn(0L, (songDurationMs - minLoopMs).coerceAtLeast(0L))
                                endMs = savedForSong!!.endMs.coerceIn((startMs + minLoopMs).coerceAtMost(songDurationMs), songDurationMs)
                                loopCrossfade = savedForSong!!.crossfadeEnabled
                                loopCrossfadeSec = savedForSong!!.crossfadeDurationSec
                                hasUserEdited = true
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                        }
                        if (parsedLyrics.isNotEmpty()) {
                            val offset = lyricsEntity?.startTime ?: 0L
                            val curAdj = (position - offset).coerceAtLeast(0L)
                            val curIdx = parsedLyrics.indexOfLast { it.time <= curAdj }.coerceAtLeast(0)
                            ShortcutChip(
                                label = "Loop this line",
                                accent = accent,
                                containerColor = colorPalette.background2,
                                contentColor = colorPalette.text
                            ) {
                                pushUndoSnapshot()
                                val lineStart = (parsedLyrics[curIdx].time + offset).coerceIn(0L, songDurationMs - minLoopMs)
                                val nextLine = parsedLyrics.getOrNull(curIdx + 1)?.let { it.time + offset }
                                    ?: (lineStart + 4_000L)
                                startMs = lineStart
                                endMs = nextLine.coerceIn(lineStart + minLoopMs, songDurationMs)
                                panCenterMs = (startMs + endMs) / 2L
                                hasUserEdited = true
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                            ShortcutChip(
                                label = "Loop this verse",
                                accent = accent,
                                containerColor = colorPalette.background2,
                                contentColor = colorPalette.text
                            ) {
                                pushUndoSnapshot()
                                var sIdx = curIdx
                                while (sIdx > 0) {
                                    val gap = parsedLyrics[sIdx].time - parsedLyrics[sIdx - 1].time
                                    if (parsedLyrics[sIdx - 1].text.isBlank() || gap > 3_500L || curIdx - sIdx >= 4) break
                                    sIdx--
                                }
                                var eIdx = curIdx
                                while (eIdx < parsedLyrics.lastIndex) {
                                    val gap = parsedLyrics[eIdx + 1].time - parsedLyrics[eIdx].time
                                    if (parsedLyrics[eIdx + 1].text.isBlank() || gap > 3_500L || eIdx - curIdx >= 4) break
                                    eIdx++
                                }
                                val vStart = (parsedLyrics[sIdx].time + offset).coerceIn(0L, songDurationMs - minLoopMs)
                                val vEnd = (parsedLyrics.getOrNull(eIdx + 1)?.let { it.time + offset }
                                    ?: (parsedLyrics[eIdx].time + offset + 4_000L))
                                    .coerceIn(vStart + minLoopMs, songDurationMs)
                                startMs = vStart
                                endMs = vEnd
                                panCenterMs = (startMs + endMs) / 2L
                                hasUserEdited = true
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                        }
                        ShortcutChip(
                            label = "Loop last 10s",
                            accent = accent,
                            containerColor = colorPalette.background2,
                            contentColor = colorPalette.text
                        ) {
                            pushUndoSnapshot()
                            val anchor = if (position >= 2_000L) position.coerceAtMost(songDurationMs) else songDurationMs
                            val s = (anchor - 10_000L).coerceAtLeast(0L)
                            val e = anchor.coerceIn(s + minLoopMs, songDurationMs)
                            startMs = s
                            endMs = e
                            panCenterMs = (startMs + endMs) / 2L
                            hasUserEdited = true
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
                    }

                    // First-time hint when lyrics are available
                    AnimatedVisibility(
                        visible = parsedLyrics.isNotEmpty() && !PlayerPreferences.hasSeenLoopLyricsHint,
                        enter = fadeIn(),
                        exit = fadeOut()
                    ) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = accent.copy(alpha = 0.14f),
                            border = BorderStroke(1.dp, accent.copy(alpha = 0.35f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { PlayerPreferences.hasSeenLoopLyricsHint = true }
                        ) {
                            Text(
                                text = "Tap two lyrics to loop them.",
                                style = typography.xs,
                                fontWeight = FontWeight.Medium,
                                color = colorPalette.text,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                            )
                        }
                    }

                    // Active-line lyrics preview + tappable lyric list (hidden if no lyrics)
                    if (parsedLyrics.isNotEmpty()) {
                        val offset = lyricsEntity?.startTime ?: 0L
                        val adjustedTimeMs = (previewTimeMs - offset).coerceAtLeast(0L)
                        val activeIdx = parsedLyrics.indexOfLast { it.time <= adjustedTimeMs }
                        val activeEntry = parsedLyrics.getOrNull(activeIdx)
                        val nextEntry = parsedLyrics.getOrNull(activeIdx + 1)

                        Column(
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(18.dp))
                                .background(colorPalette.background2)
                                .padding(horizontal = 14.dp, vertical = 12.dp)
                        ) {
                            Text(
                                text = "$previewLabel · ${formatLoopEditorMs(previewTimeMs)}",
                                style = typography.xxs,
                                fontWeight = FontWeight.SemiBold,
                                color = accent
                            )
                            if (activeEntry == null) {
                                Text(
                                    text = "♪",
                                    style = typography.s,
                                    color = colorPalette.textSecondary
                                )
                            } else {
                                val words = activeEntry.words
                                if (!words.isNullOrEmpty()) {
                                    val annotated = buildAnnotatedString {
                                        words.forEach { w ->
                                            val wStartMs = (w.startTime * 1000.0).toLong()
                                            val sung = adjustedTimeMs >= wStartMs
                                            pushStyle(
                                                SpanStyle(
                                                    color = if (sung) colorPalette.text else colorPalette.textSecondary,
                                                    fontWeight = if (sung) FontWeight.Bold else FontWeight.Medium
                                                )
                                            )
                                            append(w.text)
                                            if (w.hasTrailingSpace) append(" ")
                                            pop()
                                        }
                                    }
                                    Text(text = annotated, style = typography.s)
                                } else {
                                    Text(
                                        text = activeEntry.text,
                                        style = typography.s,
                                        fontWeight = FontWeight.SemiBold,
                                        color = colorPalette.text
                                    )
                                }
                                if (nextEntry != null && nextEntry.text.isNotBlank()) {
                                    // High-contrast second lyric line (>= 4.5:1)
                                    Text(
                                        text = nextEntry.text,
                                        style = typography.xs,
                                        color = colorPalette.textSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }

                            // Tappable lyric lines (tap moves active handle; 2 taps create a loop)
                            val listState = rememberLazyListState()
                            LaunchedEffect(activeIdx) {
                                if (activeIdx >= 0) {
                                    runCatching { listState.animateScrollToItem(activeIdx) }
                                }
                            }
                            LazyColumn(
                                state = listState,
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(max = 112.dp)
                            ) {
                                itemsIndexed(parsedLyrics) { idx, entry ->
                                    if (entry.text.isNotBlank()) {
                                        val lineTimeMs = (entry.time + offset).coerceIn(0L, songDurationMs)
                                        val inLoop = lineTimeMs in startMs..endMs
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .defaultMinSize(minHeight = 40.dp)
                                                .clip(RoundedCornerShape(10.dp))
                                                .background(
                                                    if (inLoop) accent.copy(alpha = 0.14f) else Color.Transparent
                                                )
                                                .clickable {
                                                    PlayerPreferences.hasSeenLoopLyricsHint = true
                                                    if (activeHandle == LoopHandle.Start) {
                                                        updateStart(lineTimeMs, recordUndo = true, doSnap = false)
                                                        if (!hasTappedStartOnce) {
                                                            hasTappedStartOnce = true
                                                            activeHandleName = LoopHandle.End.name
                                                        }
                                                    } else {
                                                        updateEnd(lineTimeMs, recordUndo = true, doSnap = false)
                                                    }
                                                }
                                                .padding(horizontal = 8.dp, vertical = 6.dp)
                                        ) {
                                            Text(
                                                text = formatLoopSummaryMs(lineTimeMs),
                                                style = typography.xxs,
                                                color = if (idx == activeIdx) accent else colorPalette.textSecondary,
                                                maxLines = 1
                                            )
                                            Text(
                                                text = entry.text,
                                                style = typography.xs,
                                                fontWeight = if (idx == activeIdx) FontWeight.SemiBold else FontWeight.Normal,
                                                color = colorPalette.text,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Active Handle selector + Undo / Redo + Snap toggle
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                    ) {
                        HandleChip(
                            label = "Start · ${formatLoopEditorMs(startMs)}",
                            selected = activeHandle == LoopHandle.Start,
                            accent = accent,
                            onAccent = onAccent,
                            neutralBg = colorPalette.background2,
                            neutralText = colorPalette.text,
                            roleDescription = "Loop start, ${formatLoopSummaryMs(startMs)}",
                            onAdjust = { delta -> updateStart(startMs + delta, recordUndo = true, doSnap = false) },
                            onClick = { activeHandleName = LoopHandle.Start.name }
                        )
                        HandleChip(
                            label = "End · ${formatLoopEditorMs(endMs)}",
                            selected = activeHandle == LoopHandle.End,
                            accent = accent,
                            onAccent = onAccent,
                            neutralBg = colorPalette.background2,
                            neutralText = colorPalette.text,
                            roleDescription = "Loop end, ${formatLoopSummaryMs(endMs)}",
                            onAdjust = { delta -> updateEnd(endMs + delta, recordUndo = true, doSnap = false) },
                            onClick = { activeHandleName = LoopHandle.End.name }
                        )
                        Surface(
                            shape = CircleShape,
                            color = colorPalette.background2,
                            modifier = Modifier
                                .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                                .clip(CircleShape)
                                .clickable {
                                    val next = when (snapMode) {
                                        LoopSnapMode.Off -> LoopSnapMode.Lyrics
                                        LoopSnapMode.Lyrics -> LoopSnapMode.Beats
                                        LoopSnapMode.Beats -> LoopSnapMode.Off
                                    }
                                    snapModeName = next.name
                                }
                        ) {
                            Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 12.dp)) {
                                Text(
                                    text = "Snap: ${snapMode.label}",
                                    style = typography.xxs,
                                    fontWeight = FontWeight.SemiBold,
                                    color = colorPalette.text,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }

                    // Zoomed Waveform (88.dp tall, always LTR)
                    val windowSpanMs = (songDurationMs / zoomLevel.coerceIn(1f, 20f)).toLong()
                        .coerceIn(minOf(4_000L, songDurationMs), songDurationMs)
                    val viewStartMs = (panCenterMs - windowSpanMs / 2L)
                        .coerceIn(0L, (songDurationMs - windowSpanMs).coerceAtLeast(0L))
                    val viewEndMs = (viewStartMs + windowSpanMs).coerceAtMost(songDurationMs)

                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                        var dragMode by remember { mutableStateOf<String?>(null) } // "start", "end", "middle"
                        var dragOriginY by remember { mutableFloatStateOf(0f) }

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(88.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .background(colorPalette.background2)
                                .pointerInput(viewStartMs, viewEndMs) {
                                    detectTapGestures(
                                        onDoubleTap = {
                                            zoomLevel = 1f
                                            panCenterMs = songDurationMs / 2L
                                        },
                                        onTap = { offset ->
                                            val frac = (offset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                                            val tappedMs = viewStartMs + (frac * (viewEndMs - viewStartMs)).roundToLong()
                                            if (activeHandle == LoopHandle.Start) {
                                                updateStart(tappedMs, recordUndo = true)
                                            } else {
                                                updateEnd(tappedMs, recordUndo = true)
                                            }
                                        }
                                    )
                                }
                                .pointerInput(songDurationMs) {
                                    detectTransformGestures { _, pan, zoom, _ ->
                                        if (zoom != 1f) {
                                            zoomLevel = (zoomLevel * zoom).coerceIn(1f, 20f)
                                        }
                                        if (pan.x != 0f && zoomLevel > 1.05f) {
                                            val span = (songDurationMs / zoomLevel).toLong().coerceAtLeast(2_000L)
                                            val deltaMs = ((-pan.x / size.width.coerceAtLeast(1)) * span).roundToLong()
                                            panCenterMs = (panCenterMs + deltaMs).coerceIn(0L, songDurationMs)
                                        }
                                    }
                                }
                                .pointerInput(viewStartMs, viewEndMs, startMs, endMs) {
                                    detectDragGestures(
                                        onDragStart = { offset ->
                                            pushUndoSnapshot()
                                            dragOriginY = offset.y
                                            val w = size.width.toFloat().coerceAtLeast(1f)
                                            val span = (viewEndMs - viewStartMs).coerceAtLeast(1L).toFloat()
                                            val sx = ((startMs - viewStartMs) / span) * w
                                            val ex = ((endMs - viewStartMs) / span) * w
                                            val dStart = abs(offset.x - sx)
                                            val dEnd = abs(offset.x - ex)
                                            dragMode = when {
                                                dStart <= 44f && dStart <= dEnd -> {
                                                    activeHandleName = LoopHandle.Start.name
                                                    "start"
                                                }
                                                dEnd <= 44f -> {
                                                    activeHandleName = LoopHandle.End.name
                                                    "end"
                                                }
                                                offset.x in sx..ex -> "middle"
                                                activeHandle == LoopHandle.Start -> "start"
                                                else -> "end"
                                            }
                                        },
                                        onDrag = { change, dragAmount ->
                                            change.consume()
                                            val w = size.width.toFloat().coerceAtLeast(1f)
                                            val span = (viewEndMs - viewStartMs).coerceAtLeast(1L).toFloat()
                                            // Distance-dependent drag speed: slow fine control near handle, faster further away
                                            val distRatio = (abs(change.position.y - dragOriginY) / 160f).coerceIn(0f, 1f)
                                            val speedFactor = 0.35f + 0.90f * distRatio
                                            val deltaMs = ((dragAmount.x / w) * span * speedFactor).roundToLong()
                                            when (dragMode) {
                                                "start" -> updateStart(startMs + deltaMs, recordUndo = false)
                                                "end" -> updateEnd(endMs + deltaMs, recordUndo = false)
                                                "middle" -> {
                                                    val len = endMs - startMs
                                                    val newStart = (startMs + deltaMs).coerceIn(0L, (songDurationMs - len).coerceAtLeast(0L))
                                                    startMs = newStart
                                                    endMs = newStart + len
                                                    previewTimeMs = newStart
                                                    previewLabel = "Selection"
                                                    hasUserEdited = true
                                                }
                                            }
                                        },
                                        onDragEnd = { dragMode = null },
                                        onDragCancel = { dragMode = null }
                                    )
                                }
                        ) {
                            Canvas(modifier = Modifier.matchParentSize()) {
                                val w = size.width
                                val h = size.height
                                if (w <= 0f || h <= 0f) return@Canvas
                                val span = (viewEndMs - viewStartMs).coerceAtLeast(1L).toFloat()

                                val startX = (((startMs - viewStartMs) / span) * w).coerceIn(0f, w)
                                val endX = (((endMs - viewStartMs) / span) * w).coerceIn(startX, w)
                                val playheadX = (((position - viewStartMs) / span) * w).coerceIn(0f, w)

                                // Shaded selection + diagonal hatch + border (accessible without colour alone)
                                if (endX > startX) {
                                    drawRect(
                                        color = accent.copy(alpha = 0.18f),
                                        topLeft = Offset(startX, 0f),
                                        size = Size(endX - startX, h)
                                    )
                                    clipRect(left = startX, top = 0f, right = endX, bottom = h) {
                                        val step = 14.dp.toPx()
                                        var x = startX - h
                                        while (x < endX) {
                                            drawLine(
                                                color = accent.copy(alpha = 0.14f),
                                                start = Offset(x, h),
                                                end = Offset(x + h, 0f),
                                                strokeWidth = 1.dp.toPx()
                                            )
                                            x += step
                                        }
                                    }
                                    drawRect(
                                        color = accent.copy(alpha = 0.65f),
                                        topLeft = Offset(startX, 1.dp.toPx()),
                                        size = Size(endX - startX, h - 2.dp.toPx()),
                                        style = Stroke(
                                            width = 1.5.dp.toPx(),
                                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 6f), 0f)
                                        )
                                    )
                                }

                                // Beat grid ticks in viewport
                                waveformData?.beatTimesMs?.forEach { beatMs ->
                                    if (beatMs in viewStartMs..viewEndMs) {
                                        val bx = ((beatMs - viewStartMs) / span) * w
                                        drawLine(
                                            color = colorPalette.textSecondary.copy(alpha = 0.28f),
                                            start = Offset(bx, 0f),
                                            end = Offset(bx, h * 0.22f),
                                            strokeWidth = 1.dp.toPx()
                                        )
                                    }
                                }

                                // Waveform peaks at viewport resolution
                                val barStepPx = 4.dp.toPx()
                                val barW = 2.dp.toPx()
                                val barCount = (w / barStepPx).toInt().coerceIn(8, 240)
                                val peaks = waveformData?.sampleViewport(viewStartMs, viewEndMs, barCount)
                                val midY = h / 2f
                                for (i in 0 until barCount) {
                                    val x = i * barStepPx + barStepPx / 2f
                                    val amp = if (peaks != null && i < peaks.size) {
                                        peaks[i]
                                    } else {
                                        // Subtle deterministic placeholder when streaming/un-cached
                                        0.25f + 0.15f * ((i * 7) % 5) / 4f
                                    }
                                    val barH = (amp * h * 0.72f).coerceAtLeast(4.dp.toPx())
                                    val inSelection = x in startX..endX
                                    drawLine(
                                        color = if (inSelection) accent else colorPalette.textSecondary.copy(alpha = 0.48f),
                                        start = Offset(x, midY - barH / 2f),
                                        end = Offset(x, midY + barH / 2f),
                                        strokeWidth = barW,
                                        cap = StrokeCap.Round
                                    )
                                }

                                // Start & End handles (active handle highlighted)
                                val sActive = activeHandle == LoopHandle.Start
                                val eActive = activeHandle == LoopHandle.End
                                drawLine(
                                    color = if (sActive) accent else colorPalette.text,
                                    start = Offset(startX, 0f),
                                    end = Offset(startX, h),
                                    strokeWidth = if (sActive) 3.dp.toPx() else 2.dp.toPx()
                                )
                                drawCircle(
                                    color = if (sActive) accent else colorPalette.text,
                                    radius = if (sActive) 6.dp.toPx() else 4.dp.toPx(),
                                    center = Offset(startX, 10.dp.toPx())
                                )
                                drawLine(
                                    color = if (eActive) accent else colorPalette.text,
                                    start = Offset(endX, 0f),
                                    end = Offset(endX, h),
                                    strokeWidth = if (eActive) 3.dp.toPx() else 2.dp.toPx()
                                )
                                drawCircle(
                                    color = if (eActive) accent else colorPalette.text,
                                    radius = if (eActive) 6.dp.toPx() else 4.dp.toPx(),
                                    center = Offset(endX, h - 10.dp.toPx())
                                )

                                // Clear playhead
                                if (position in viewStartMs..viewEndMs) {
                                    drawLine(
                                        color = accent,
                                        start = Offset(playheadX, 0f),
                                        end = Offset(playheadX, h),
                                        strokeWidth = 2.dp.toPx()
                                    )
                                }
                            }
                        }
                    }

                    // ±0.1s Nudge buttons (with repeating + accelerating long-press) + Undo/Redo
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            RepeatingNudgeButton(
                                label = "−0.1s",
                                containerColor = colorPalette.background2,
                                contentColor = colorPalette.text,
                                onStep = { first -> nudgeActive(-100L, recordUndo = first) }
                            )
                            RepeatingNudgeButton(
                                label = "+0.1s",
                                containerColor = colorPalette.background2,
                                contentColor = colorPalette.text,
                                onStep = { first -> nudgeActive(100L, recordUndo = first) }
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Surface(
                                shape = CircleShape,
                                color = colorPalette.background2,
                                modifier = Modifier
                                    .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                                    .clip(CircleShape)
                                    .clickable(enabled = undoStack.isNotEmpty()) {
                                        val prev = undoStack.removeAt(undoStack.lastIndex)
                                        redoStack.add(LoopSnapshot(startMs, endMs, loopCrossfade, loopCrossfadeSec))
                                        applySnapshot(prev)
                                    }
                            ) {
                                Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 12.dp)) {
                                    Text(
                                        text = "Undo",
                                        style = typography.xs,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (undoStack.isNotEmpty()) colorPalette.text else colorPalette.textDisabled,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                            }
                            Surface(
                                shape = CircleShape,
                                color = colorPalette.background2,
                                modifier = Modifier
                                    .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                                    .clip(CircleShape)
                                    .clickable(enabled = redoStack.isNotEmpty()) {
                                        val next = redoStack.removeAt(redoStack.lastIndex)
                                        undoStack.add(LoopSnapshot(startMs, endMs, loopCrossfade, loopCrossfadeSec))
                                        applySnapshot(next)
                                    }
                            ) {
                                Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 12.dp)) {
                                    Text(
                                        text = "Redo",
                                        style = typography.xs,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (redoStack.isNotEmpty()) colorPalette.text else colorPalette.textDisabled,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                            }
                        }
                    }

                    // Inline notices / errors
                    if (!isTrackCached) {
                        Text(
                            text = "Streaming track — fine waveform seeking disabled until cached",
                            style = typography.xxs,
                            color = colorPalette.textSecondary
                        )
                    }
                    inlineError?.let { err ->
                        Text(
                            text = err,
                            style = typography.xxs,
                            fontWeight = FontWeight.SemiBold,
                            color = colorPalette.red
                        )
                    }

                    // Crossfade tonal container (no cards inside cards)
                    Column(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(18.dp))
                            .background(colorPalette.background2)
                            .padding(horizontal = 14.dp, vertical = 12.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 48.dp)
                                .clickable {
                                    pushUndoSnapshot()
                                    loopCrossfade = !loopCrossfade
                                    hasUserEdited = true
                                }
                        ) {
                            Text(
                                text = "Crossfade end to start",
                                style = typography.s,
                                fontWeight = FontWeight.Medium,
                                color = colorPalette.text
                            )
                            Switch(isChecked = loopCrossfade)
                        }

                        if (loopCrossfade) {
                            Text(
                                text = "Equal-power crossfade: ${"%.1f".format(effectiveCrossfadeSec)} s",
                                style = typography.xs,
                                color = colorPalette.textSecondary
                            )
                            if (crossfadeWasClamped) {
                                Text(
                                    text = "Clamped to < half loop length (${"%.1f".format(maxCrossfadeSec)} s max)",
                                    style = typography.xxs,
                                    color = colorPalette.red
                                )
                            }
                            Slider(
                                state = effectiveCrossfadeSec,
                                setState = {
                                    loopCrossfadeSec = it.coerceIn(0.1f, maxCrossfadeSec)
                                    hasUserEdited = true
                                },
                                onSlideComplete = {},
                                range = 0.1f..maxCrossfadeSec.coerceAtLeast(0.2f),
                                steps = 0,
                                showTicks = false
                            )
                        }
                    }

                    // Bottom action bar: Preview + Clear (with Snackbar Undo) + Done
                    Row(
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        FilledTonalButton(
                            onClick = {
                                commitAndPersist(showToast = false)
                                val leadMs = (if (loopCrossfade) (effectiveCrossfadeSec * 1_000f).toLong() else 0L) + 1_500L
                                val seekTarget = (endMs - leadMs).coerceAtLeast(startMs)
                                binder?.player?.seekTo(seekTarget)
                                binder?.player?.play()
                                isPreviewPlaying = true
                            },
                            shape = CircleShape,
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = colorPalette.background2,
                                contentColor = colorPalette.text
                            ),
                            modifier = Modifier.defaultMinSize(minWidth = 88.dp, minHeight = 48.dp)
                        ) {
                            Image(
                                painter = painterResource(getAppIcon(R.drawable.play)),
                                contentDescription = null,
                                colorFilter = ColorFilter.tint(colorPalette.text),
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Preview",
                                style = typography.xs,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                softWrap = false
                            )
                        }

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedButton(
                                onClick = {
                                    val prevSnapshot = LoopSnapshot(startMs, endMs, loopCrossfade, loopCrossfadeSec)
                                    clearedExplicitly = true
                                    binder?.clearFavouritePartLoop()
                                    query { Database.deleteFavouritePartLoop(activeItem.mediaId) }
                                    scope.launch {
                                        val res = snackbarHostState.showSnackbar(
                                            message = "Loop cleared",
                                            actionLabel = "Undo",
                                            duration = SnackbarDuration.Short
                                        )
                                        if (res == SnackbarResult.ActionPerformed) {
                                            clearedExplicitly = false
                                            applySnapshot(prevSnapshot)
                                            commitAndPersist(showToast = false)
                                        } else {
                                            onDismiss()
                                        }
                                    }
                                },
                                shape = CircleShape,
                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                                border = BorderStroke(1.dp, colorPalette.textDisabled),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    contentColor = colorPalette.text
                                ),
                                modifier = Modifier.defaultMinSize(minWidth = 76.dp, minHeight = 48.dp)
                            ) {
                                Text(
                                    text = "Clear",
                                    style = typography.xs,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }

                            Button(
                                onClick = {
                                    donePressed = true
                                    clearedExplicitly = false
                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                    PlayerPreferences.loopDoneCount += 1
                                    if (existingActive == null) {
                                        PlayerPreferences.loopFirstCreatedCount += 1
                                        PlayerPreferences.loopTotalTimeToFirstMs += (System.currentTimeMillis() - openedAtMs)
                                    }
                                    commitAndPersist(showToast = true)
                                    val cur = binder?.player?.currentPosition ?: 0L
                                    if (cur !in startMs..endMs) {
                                        binder?.player?.seekTo(startMs)
                                    }
                                    onDismiss()
                                },
                                shape = CircleShape,
                                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = accent,
                                    contentColor = onAccent
                                ),
                                modifier = Modifier.defaultMinSize(minWidth = 84.dp, minHeight = 48.dp)
                            ) {
                                Text(
                                    text = "Done",
                                    style = typography.xs,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }
                }
            }
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(16.dp)
        )
    }
}

@Composable
private fun ShortcutChip(
    label: String,
    accent: Color,
    containerColor: Color,
    contentColor: Color,
    onClick: () -> Unit
) {
    val typography = LocalAppearance.current.typography
    Surface(
        shape = CircleShape,
        color = containerColor,
        border = BorderStroke(1.dp, accent.copy(alpha = 0.25f)),
        modifier = Modifier
            .defaultMinSize(minHeight = 48.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
        ) {
            Text(
                text = label,
                style = typography.xs,
                fontWeight = FontWeight.SemiBold,
                color = contentColor,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}

@Composable
private fun HandleChip(
    label: String,
    selected: Boolean,
    accent: Color,
    onAccent: Color,
    neutralBg: Color,
    neutralText: Color,
    roleDescription: String,
    onAdjust: (Long) -> Unit,
    onClick: () -> Unit
) {
    val typography = LocalAppearance.current.typography
    Surface(
        shape = CircleShape,
        color = if (selected) accent else neutralBg,
        modifier = Modifier
            .defaultMinSize(minHeight = 48.dp)
            .semantics {
                role = Role.Button
                stateDescription = if (selected) "Selected" else "Not selected"
                contentDescription = roleDescription
                customActions = listOf(
                    CustomAccessibilityAction("+0.1 s") { onAdjust(100L); true },
                    CustomAccessibilityAction("-0.1 s") { onAdjust(-100L); true },
                    CustomAccessibilityAction("+1 s") { onAdjust(1_000L); true },
                    CustomAccessibilityAction("-1 s") { onAdjust(-1_000L); true }
                )
            }
            .clip(CircleShape)
            .clickable(onClick = onClick)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
        ) {
            Text(
                text = label,
                style = typography.xs,
                fontWeight = FontWeight.Bold,
                color = if (selected) onAccent else neutralText,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}

@Composable
private fun RepeatingNudgeButton(
    label: String,
    containerColor: Color,
    contentColor: Color,
    onStep: (isFirst: Boolean) -> Unit
) {
    val typography = LocalAppearance.current.typography
    Surface(
        shape = CircleShape,
        color = containerColor,
        modifier = Modifier
            .sizeIn(minWidth = 64.dp, minHeight = 48.dp)
            .clip(CircleShape)
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        val down = awaitPointerEvent()
                        if (down.changes.any { it.pressed }) {
                            onStep(true)
                            var delayMs = 200L
                            var elapsed = 0L
                            while (true) {
                                val stepDelay = delayMs
                                val stillDown = withTimeoutOrNull(stepDelay) {
                                    while (true) {
                                        val ev = awaitPointerEvent()
                                        if (ev.changes.none { it.pressed }) return@withTimeoutOrNull false
                                    }
                                }
                                if (stillDown == false) break
                                onStep(false)
                                elapsed += stepDelay
                                delayMs = (200L - (elapsed / 12L)).coerceAtLeast(45L)
                            }
                        }
                    }
                }
            }
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
        ) {
            Text(
                text = label,
                style = typography.xs,
                fontWeight = FontWeight.SemiBold,
                color = contentColor,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}
