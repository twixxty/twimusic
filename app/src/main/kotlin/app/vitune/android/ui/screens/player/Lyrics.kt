package app.vitune.android.ui.screens.player

import app.vitune.android.utils.longPressHaptic
import android.app.SearchManager
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.widget.ScrollView
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.foundation.layout.heightIn
import app.vitune.android.lyrics.LyricsProviderRegistry
import app.vitune.android.preferences.LyricsPreferences
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.togetherWith
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.sp
import kotlin.math.abs
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.unit.Velocity
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.withFrameMillis
import androidx.compose.runtime.derivedStateOf
import kotlinx.coroutines.isActive
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.material3.LocalTextStyle
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.flow.first
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import android.content.res.Configuration
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import app.vitune.android.lyrics.LyricsEntry
import app.vitune.android.lyrics.LyricsUtils
import app.vitune.android.lyrics.WordTimestamp
import app.vitune.android.lyrics.toSyncedLyrics
import androidx.media3.common.C
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import app.vitune.android.utils.shouldBePlaying
import app.vitune.android.Database
import app.vitune.android.LocalPlayerServiceBinder
import app.vitune.android.utils.getAppIcon
import app.vitune.android.R
import app.vitune.android.models.Lyrics
import app.vitune.android.preferences.PlayerPreferences
import app.vitune.android.query
import app.vitune.android.service.LOCAL_KEY_PREFIX
import app.vitune.android.transaction
import app.vitune.android.ui.components.LocalMenuState
import app.vitune.android.ui.components.themed.CircularProgressIndicator
import app.vitune.android.ui.components.themed.DefaultDialog
import app.vitune.android.ui.components.themed.Menu
import app.vitune.android.ui.components.themed.MenuEntry
import app.vitune.android.ui.components.themed.MenuSection
import app.vitune.android.ui.components.themed.TextField
import app.vitune.android.ui.components.themed.TextFieldDialog
import app.vitune.android.ui.components.themed.TextPlaceholder
import app.vitune.android.ui.components.themed.ValueSelectorDialogBody
import app.vitune.android.ui.modifiers.verticalFadingEdge
import app.vitune.android.utils.SynchronizedLyrics
import app.vitune.android.utils.SynchronizedLyricsState
import app.vitune.android.utils.center
import app.vitune.android.utils.color
import app.vitune.android.utils.isInPip
import app.vitune.android.utils.medium
import app.vitune.android.utils.semiBold
import app.vitune.android.utils.toast
import app.vitune.core.ui.LocalAppearance
import app.vitune.core.ui.onOverlay
import app.vitune.core.ui.onOverlayShimmer
import app.vitune.core.ui.overlay
import app.vitune.core.ui.utils.dp
import app.vitune.android.lyrics.LyricsHelper
import app.vitune.providers.lrclib.LrcLib
import app.vitune.providers.lrclib.LrcParser
import app.vitune.providers.lrclib.models.Track
import app.vitune.providers.lrclib.toLrcFile
import com.valentinilk.shimmer.shimmer
import kotlinx.collections.immutable.toImmutableList
import kotlinx.collections.immutable.toImmutableMap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.cancellable
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.withContext
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

private const val UPDATE_DELAY = 50L

@Composable
fun Lyrics(
    mediaId: String,
    isDisplayed: Boolean,
    onDismiss: () -> Unit,
    mediaMetadataProvider: () -> MediaMetadata,
    durationProvider: () -> Long,
    ensureSongInserted: () -> Unit,
    modifier: Modifier = Modifier,
    onMenuLaunch: () -> Unit = { },
    onOpenDialog: (() -> Unit)? = null,
    shouldShowSynchronizedLyrics: Boolean = PlayerPreferences.isShowingSynchronizedLyrics,
    setShouldShowSynchronizedLyrics: (Boolean) -> Unit = {
        PlayerPreferences.isShowingSynchronizedLyrics = it
    },
    shouldKeepScreenAwake: Boolean = false,
    shouldUpdateLyrics: Boolean = true,
    showControls: Boolean = true,
    isFullscreen: Boolean = false,
    onToggleFullscreen: (() -> Unit)? = null,
    onSetFullscreen: ((Boolean) -> Unit)? = null,
    onMenuActionReady: (((() -> Unit)?) -> Unit)? = null,
    isActive: Boolean = isDisplayed
) = AnimatedVisibility(
    visible = isDisplayed,
    enter = fadeIn(),
    exit = fadeOut()
) {
    val currentEnsureSongInserted by rememberUpdatedState(ensureSongInserted)
    val currentMediaMetadataProvider by rememberUpdatedState(mediaMetadataProvider)
    val currentDurationProvider by rememberUpdatedState(durationProvider)

    val (colorPalette, typography) = LocalAppearance.current
    // The blurred artwork backdrop follows the theme lightness, so on a light theme the usual white
    // lyric text has no contrast: switch to dark ink there. Dark themes keep their original colours.
    val lightBackdrop = !colorPalette.isDark && colorPalette.background0.luminance() > 0.5f
    val lyricsInk = if (lightBackdrop) Color(0xFF1A1A1E) else colorPalette.text
    val lyricsInkOverlay = if (lightBackdrop) Color(0xFF1A1A1E) else colorPalette.onOverlay
    val context = LocalContext.current
    val menuState = LocalMenuState.current
    val binder = LocalPlayerServiceBinder.current
    val density = LocalDensity.current
    val view = LocalView.current

    val pip = isInPip()

    val isLandscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    val shouldAutoHideFullscreen = !isLandscape && PlayerPreferences.hideLyricsFullscreenButton
    val hideFullscreenToggleInLayout = isLandscape || shouldAutoHideFullscreen

    var lyrics by remember(mediaId) { mutableStateOf<Lyrics?>(null) }
    var lastFetchedTrackKey by remember { mutableStateOf<String?>(null) }
    var displayedTrackKey by remember { mutableStateOf<String?>(null) }
    var refetchTrigger by remember(mediaId) { mutableIntStateOf(0) }
    var isFetchingOnline by remember(mediaId, shouldShowSynchronizedLyrics) { mutableStateOf(false) }

    val showSynchronizedLyrics = remember(shouldShowSynchronizedLyrics, lyrics) {
        shouldShowSynchronizedLyrics && lyrics?.synced?.isBlank() != true
    }

    var editing by remember(mediaId, shouldShowSynchronizedLyrics) { mutableStateOf(false) }
    var picking by remember(mediaId, shouldShowSynchronizedLyrics) { mutableStateOf(false) }
    var error by remember(mediaId, shouldShowSynchronizedLyrics) { mutableStateOf(false) }

    val text = remember(lyrics, showSynchronizedLyrics, isFetchingOnline) {
        val candidate = if (showSynchronizedLyrics) lyrics?.synced
        else if (isFetchingOnline) null
        else lyrics?.fixed
        candidate?.takeUnless { LyricsUtils.isInstrumentalPlaceholder(it) }
    }
    var invalidLrc by remember(text) { mutableStateOf(false) }

    DisposableEffect(Unit) {
        onDispose {
            onSetFullscreen?.invoke(false)
        }
    }

    var isPlayerPlaying by remember(binder) { mutableStateOf(binder?.player?.isPlaying == true) }
    var shouldBePlaying by remember(binder) { mutableStateOf(binder?.player?.shouldBePlaying == true) }
    DisposableEffect(binder?.player) {
        val player = binder?.player ?: return@DisposableEffect onDispose { }
        isPlayerPlaying = player.isPlaying
        shouldBePlaying = player.shouldBePlaying
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                isPlayerPlaying = isPlaying
                shouldBePlaying = player.shouldBePlaying
            }
            override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                isPlayerPlaying = player.isPlaying
                shouldBePlaying = player.shouldBePlaying
            }
            override fun onPlaybackStateChanged(playbackState: Int) {
                isPlayerPlaying = player.isPlaying
                shouldBePlaying = player.shouldBePlaying
            }
        }
        player.addListener(listener)
        onDispose {
            player.removeListener(listener)
        }
    }

    LaunchedEffect(shouldBePlaying) {
        if (!shouldBePlaying && isFullscreen) {
            onSetFullscreen?.invoke(false)
        }
    }

    DisposableEffect(shouldKeepScreenAwake) {
        if (shouldKeepScreenAwake) view.keepScreenOn = true

        onDispose {
            if (shouldKeepScreenAwake) view.keepScreenOn = false
        }
    }

    LaunchedEffect(mediaId, shouldShowSynchronizedLyrics, refetchTrigger) {
        val meta = currentMediaMetadataProvider()
        val trackTitle = meta.title?.toString()?.trim().orEmpty()
        val trackArtist = meta.artist?.toString()?.trim().orEmpty()
        val trackAlbum = meta.albumTitle?.toString()?.trim().orEmpty()
        val trackKey = if (trackTitle.isNotBlank()) "$trackTitle|$trackArtist|$trackAlbum" else mediaId
        val isManualRefetch = refetchTrigger > 0
        if (!isManualRefetch && trackKey == lastFetchedTrackKey && trackKey == displayedTrackKey && lyrics != null) {
            return@LaunchedEffect
        }
        var needsRefetch = isManualRefetch
        lastFetchedTrackKey = trackKey
        if (!isManualRefetch) lyrics = null
        error = false
        isFetchingOnline = shouldShowSynchronizedLyrics || isManualRefetch
        runCatching {
            withContext(Dispatchers.IO) {
                Database
                    .lyrics(mediaId)
                    .distinctUntilChanged()
                    .cancellable()
                    .collect { rawCurrentLyrics ->
                        val currentLyrics = rawCurrentLyrics?.let { cur ->
                            val rawSynced = cur.synced
                            val rawFixed = cur.fixed
                            if (rawSynced != null && LyricsUtils.isRawTtml(rawSynced)) {
                                val parsed = app.vitune.android.betterlyrics.TTMLParser.parseTTML(rawSynced)
                                if (parsed.isNotEmpty()) {
                                    cur.copy(synced = app.vitune.android.betterlyrics.TTMLParser.toLRC(parsed))
                                } else {
                                    val plain = app.vitune.android.betterlyrics.TTMLParser.extractPlainText(rawSynced)
                                    cur.copy(
                                        synced = "",
                                        fixed = rawFixed?.takeUnless { LyricsUtils.isRawTtml(it) }?.ifBlank { null }
                                            ?: plain.orEmpty()
                                    )
                                }
                            } else if (rawFixed != null && LyricsUtils.isRawTtml(rawFixed)) {
                                cur.copy(
                                    fixed = app.vitune.android.betterlyrics.TTMLParser.extractPlainText(rawFixed).orEmpty()
                                )
                            } else {
                                cur
                            }
                        }
                        val hasSufficientLyrics = !needsRefetch && currentLyrics != null && (
                            (!shouldShowSynchronizedLyrics && currentLyrics.fixed?.isNotBlank() == true) ||
                            (shouldShowSynchronizedLyrics && currentLyrics.synced?.isNotBlank() == true)
                        )

                        if ((!shouldUpdateLyrics && !needsRefetch) || hasSufficientLyrics) {
                            if (lastFetchedTrackKey == trackKey) {
                                lyrics = currentLyrics
                                displayedTrackKey = trackKey
                            }
                            isFetchingOnline = false
                        } else {
                            val wasManualRefetch = needsRefetch
                            needsRefetch = false
                            isFetchingOnline = true
                            if (!wasManualRefetch) lyrics = null
                            error = false
                            val mediaMetadata = currentMediaMetadataProvider()
                            var duration =
                                withContext(Dispatchers.Main) { currentDurationProvider() }

                            while (duration == C.TIME_UNSET) {
                                delay(100.milliseconds)
                                duration =
                                    withContext(Dispatchers.Main) { currentDurationProvider() }
                            }

                            val album = mediaMetadata.albumTitle?.toString()
                            val artist = mediaMetadata.artist?.toString().orEmpty()
                            val title = mediaMetadata.title?.toString().orEmpty().let {
                                if (mediaId.startsWith(LOCAL_KEY_PREFIX)) it
                                    .substringBeforeLast('.')
                                    .trim()
                                else it
                            }

                            val fetched = LyricsHelper.getLyrics(
                                context = context,
                                videoId = mediaId,
                                title = title,
                                artist = artist,
                                durationSeconds = (duration / 1000).toInt(),
                                album = album
                            )

                            val rawLyrics = fetched.lyrics
                            val isSynced = rawLyrics.contains(Regex("\\[\\d+:\\d+"))
                            val plainBody = if (isSynced) {
                                LyricsUtils.stripMetadataTags(
                                    rawLyrics.lines()
                                        .map { it.replace(Regex("\\[\\d+:\\d+[^]]*\\]|<[^>]+>"), "").trim() }
                                        .filter { it.isNotBlank() }
                                        .joinToString("\n")
                                )
                            } else LyricsUtils.stripMetadataTags(rawLyrics)
                            val metaHeader = buildList {
                                LyricsUtils.extractMetadata(rawLyrics).provider?.let { add("[x-provider:${it.replace("]", ")")}]") }
                                LyricsUtils.extractMetadata(rawLyrics).writers?.let { add("[x-writers:${it.replace("]", ")")}]") }
                            }.joinToString("\n")
                            val plainLyrics = if (plainBody.isBlank()) "" else if (metaHeader.isNotEmpty()) "$metaHeader\n$plainBody" else plainBody

                            val fixed = currentLyrics?.fixed?.takeIf { LyricsUtils.stripMetadataTags(it).isNotBlank() }
                                ?: plainLyrics.ifBlank { null }
                            val synced = if (isSynced) rawLyrics else currentLyrics?.synced?.takeIf { it.isNotBlank() }

                            val updatedLyrics = Lyrics(
                                songId = mediaId,
                                fixed = fixed.orEmpty(),
                                synced = synced.orEmpty()
                            )
                            lyrics = updatedLyrics
                            isFetchingOnline = false
                            this@withContext.ensureActive()

                            if (!app.vitune.android.preferences.DataPreferences.incognitoMode) {
                                transaction {
                                    runCatching {
                                        currentEnsureSongInserted()
                                        Database.upsert(updatedLyrics)
                                    }
                                }
                            }
                        }

                        error =
                            (shouldShowSynchronizedLyrics && lyrics?.synced?.isBlank() == true) ||
                            (!shouldShowSynchronizedLyrics && LyricsUtils.stripMetadataTags(lyrics?.fixed.orEmpty()).isBlank())
                    }
            }
        }.exceptionOrNull()?.let {
            isFetchingOnline = false
            if (it is CancellationException) throw it
            else it.printStackTrace()
        }
    }

    if (editing) TextFieldDialog(
        hintText = stringResource(R.string.enter_lyrics),
        initialTextInput = LyricsUtils.stripMetadataTags(
            (if (shouldShowSynchronizedLyrics) lyrics?.synced else lyrics?.fixed).orEmpty()
        ),
        singleLine = false,
        maxLines = 10,
        isTextInputValid = { true },
        onDismiss = { editing = false },
        onAccept = {
            transaction {
                runCatching {
                    currentEnsureSongInserted()

                    Database.upsert(
                        if (shouldShowSynchronizedLyrics) Lyrics(
                            songId = mediaId,
                            fixed = lyrics?.fixed,
                            synced = it
                        ) else Lyrics(
                            songId = mediaId,
                            fixed = it,
                            synced = lyrics?.synced
                        )
                    )
                }
            }
        }
    )

    if (picking) {
        val meta = currentMediaMetadataProvider()
        val songTitle = meta.title?.toString().orEmpty().let {
            if (mediaId.startsWith(LOCAL_KEY_PREFIX)) it
                .substringBeforeLast('.')
                .trim()
            else it
        }
        val songArtist = meta.artist?.toString().orEmpty()
        val durationSecs = (currentDurationProvider() / 1000).toInt()

        MultiProviderSearchDialog(
            initialTitle = songTitle,
            initialArtist = songArtist,
            duration = durationSecs,
            mediaId = mediaId,
            onDismiss = { picking = false },
            onPick = { result ->
                val pickedLyrics = Lyrics(
                    songId = mediaId,
                    fixed = if (result.isSynced) lyrics?.fixed else result.lyrics,
                    synced = if (result.isSynced) result.lyrics else lyrics?.synced
                )
                lyrics = pickedLyrics
                if (!app.vitune.android.preferences.DataPreferences.incognitoMode) {
                    transaction {
                        runCatching {
                            currentEnsureSongInserted()
                            Database.upsert(pickedLyrics)
                        }.onFailure {
                            android.util.Log.w("Lyrics", "Failed to save picked lyrics for $mediaId", it)
                        }
                    }
                }
                if (result.isSynced) {
                    setShouldShowSynchronizedLyrics(true)
                }
                context.toast("Applied lyrics from ${result.provider}")
                picking = false
            }
        )
    }

    val interactionNonce = remember { mutableIntStateOf(0) }

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        if (event.changes.any { it.pressed && !it.previousPressed }) {
                            interactionNonce.intValue++
                        }
                    }
                }
            }
            .pointerInput(Unit) {
                detectTapGestures(onTap = {
                    onSetFullscreen?.invoke(false)
                    onDismiss()
                })
            }
            .fillMaxSize()
            .background(Color.Transparent)
    ) {

        AnimatedVisibility(
            visible = error,
            enter = slideInVertically { -it },
            exit = slideOutVertically { -it },
            modifier = Modifier.align(Alignment.TopCenter)
        ) {
            BasicText(
                text = stringResource(
                    if (shouldShowSynchronizedLyrics) R.string.synchronized_lyrics_not_available
                    else R.string.lyrics_not_available
                ),
                style = typography.xs.center.medium.color(colorPalette.onOverlay),
                modifier = Modifier
                    .background(Color.Black.copy(0.4f))
                    .padding(all = 8.dp)
                    .fillMaxWidth(),
                maxLines = if (pip) 1 else Int.MAX_VALUE,
                overflow = TextOverflow.Ellipsis
            )
        }

        AnimatedVisibility(
            visible = !text.isNullOrBlank() && !error && invalidLrc && shouldShowSynchronizedLyrics,
            enter = slideInVertically { -it },
            exit = slideOutVertically { -it },
            modifier = Modifier.align(Alignment.TopCenter)
        ) {
            BasicText(
                text = stringResource(R.string.invalid_synchronized_lyrics),
                style = typography.xs.center.medium.color(colorPalette.onOverlay),
                modifier = Modifier
                    .background(Color.Black.copy(0.4f))
                    .padding(all = 8.dp)
                    .fillMaxWidth(),
                maxLines = if (pip) 1 else Int.MAX_VALUE,
                overflow = TextOverflow.Ellipsis
            )
        }

        val parsedSyncState by androidx.compose.runtime.produceState<Pair<String?, List<LyricsEntry>>?>(
            initialValue = lyrics?.synced?.let { s ->
                SyncedLyricsParseCache.get(s)?.let { s to it }
            },
            key1 = lyrics?.synced
        ) {
            val synced = lyrics?.synced
            value = if (!synced.isNullOrBlank() && !LyricsUtils.isInstrumentalPlaceholder(synced)) {
                val cached = SyncedLyricsParseCache.get(synced)
                val parsed = cached ?: withContext(Dispatchers.Default) {
                    LyricsUtils.parseLyrics(synced)
                }.also { SyncedLyricsParseCache.put(synced, it) }
                synced to parsed
            } else {
                synced to emptyList()
            }
        }
        val isParsingSynced = !lyrics?.synced.isNullOrBlank() &&
            !LyricsUtils.isInstrumentalPlaceholder(lyrics?.synced.orEmpty()) &&
            (parsedSyncState == null || parsedSyncState?.first != lyrics?.synced)
        val baseEntries = parsedSyncState?.takeIf { it.first == lyrics?.synced }?.second.orEmpty()

        // While a favourite part loops (synced lyrics only) the page shows just the looped lines,
        // repeated as "ghost" copies after each other, so the lyrics keep moving forward with the
        // music instead of jumping back to the start of the loop every time it wraps.
        val ghostLoop = binder?.favouriteLoop
        val lyricsStartOffset = lyrics?.startTime ?: 0L
        val ghostBase = remember(baseEntries, ghostLoop, lyricsStartOffset) {
            if (ghostLoop == null || baseEntries.isEmpty()) emptyList()
            else baseEntries.filter {
                val t = it.time + lyricsStartOffset
                t >= ghostLoop.startMs - 40L && t < ghostLoop.endMs - 40L
            }
        }
        val ghostOn = ghostBase.isNotEmpty() && showSynchronizedLyrics
        val ghostRepeats = if (ghostOn) (150 / ghostBase.size).coerceIn(3, 40) else 1
        val ghostPeriodMs = if (ghostOn) (binder?.favouriteLoopPeriodMs ?: 0L) else 0L
        val loopCycle = remember(ghostLoop) { intArrayOf(0) }
        val parsedEntries = remember(baseEntries, ghostBase, ghostOn, ghostRepeats, ghostPeriodMs) {
            if (!ghostOn || ghostPeriodMs <= 0L) baseEntries
            else buildList {
                for (j in 0 until ghostRepeats) {
                    val shift = j * ghostPeriodMs
                    for (e in ghostBase) {
                        add(
                            if (j == 0) e else e.copy(
                                time = e.time + shift,
                                words = e.words?.map { w ->
                                    w.copy(
                                        startTime = w.startTime + shift / 1000.0,
                                        endTime = w.endTime + shift / 1000.0
                                    )
                                }
                            )
                        )
                    }
                }
            }
        }
        val usingGhost = ghostOn && ghostPeriodMs > 0L
        // Maps a (possibly ghost) lyric time back to the real song time and remembers which pass it was.
        val ghostToReal: (Long) -> Long = { t ->
            if (!usingGhost) t
            else {
                val first = ghostBase.first().time
                val j = ((t - first) / ghostPeriodMs).toInt().coerceIn(0, ghostRepeats - 1)
                loopCycle[0] = j
                t - j * ghostPeriodMs
            }
        }

        val isInListenTogether = binder?.listenTogether?.isInRoom?.collectAsState()?.value == true
        LaunchedEffect(isInListenTogether, binder) {
            if (isInListenTogether && binder?.favouriteLoop != null) binder.stopFavouriteLoop()
        }
        val loopSelection = remember(lyrics?.synced) { LyricLoopSelection() }
        var pendingShareText by remember(lyrics?.synced) { mutableStateOf<String?>(null) }
        val loopHaptics = androidx.compose.ui.platform.LocalView.current
        // Tap: while selecting it edits the selection; otherwise it seeks, and seeking outside an
        // active loop ends that loop (inside it, the loop keeps going).
        val onLyricLineTap: (Long, Long, () -> Unit) -> Unit = { startMs, endMs, seek ->
            if (binder?.listenTogether?.isGuestPlaybackLocked != true) {
                if (loopSelection.isActive) loopSelection.tap(startMs, endMs)
                else {
                    binder?.favouriteLoop?.let { loop ->
                        if (startMs !in loop.startMs..loop.endMs) binder?.stopFavouriteLoop()
                    }
                    seek()
                }
            }
        }
        val onLyricLineLongPress: (Long, Long) -> Unit = { startMs, endMs ->
            if (binder?.listenTogether?.isGuestPlaybackLocked != true && !loopSelection.isActive) {
                loopHaptics.longPressHaptic()
                loopSelection.begin(startMs, endMs)
            }
        }

        val creditsSource = if (showSynchronizedLyrics) lyrics?.synced ?: lyrics?.fixed else lyrics?.fixed ?: lyrics?.synced
        val lyricsCredits by androidx.compose.runtime.produceState(
            initialValue = creditsSource?.let { SyncedLyricsParseCache.getCredits(it) }
                ?: app.vitune.android.lyrics.LyricsCredits(),
            key1 = creditsSource
        ) {
            val src = creditsSource
            value = if (src.isNullOrBlank()) {
                app.vitune.android.lyrics.LyricsCredits()
            } else {
                SyncedLyricsParseCache.getCredits(src) ?: withContext(Dispatchers.Default) {
                    LyricsUtils.extractMetadata(src)
                }.also { SyncedLyricsParseCache.putCredits(src, it) }
            }
        }

        var metadataRevision by remember(parsedEntries) { mutableIntStateOf(0) }
        val showTranslationPref = PlayerPreferences.lyricsShowTranslation
        val autoTranslatePref = PlayerPreferences.lyricsAutoTranslate
        val showRomanizationPref = PlayerPreferences.lyricsShowRomanization
        val romanizedOnlyPref = PlayerPreferences.lyricsRomanizedOnly
        LaunchedEffect(baseEntries, showRomanizationPref, romanizedOnlyPref, showTranslationPref, autoTranslatePref, lastFetchedTrackKey) {
            if (baseEntries.isEmpty()) return@LaunchedEffect
            val expectedTrackKey = lastFetchedTrackKey
            try {
                if (showRomanizationPref || romanizedOnlyPref) {
                    val updated = withContext(Dispatchers.Default) {
                        ensureActive()
                        LyricsUtils.applyRomanization(baseEntries)
                    }
                    if (updated && lastFetchedTrackKey == expectedTrackKey) {
                        metadataRevision++
                    }
                }
                if (showTranslationPref && autoTranslatePref) {
                    val updated = withContext(Dispatchers.Default) {
                        ensureActive()
                        LyricsUtils.autoTranslateLyrics(baseEntries)
                    }
                    if (updated && lastFetchedTrackKey == expectedTrackKey) {
                        metadataRevision++
                    }
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (_: Throwable) {
            }
        }

        invalidLrc = showSynchronizedLyrics && !lyrics?.synced.isNullOrBlank() && !isParsingSynced && parsedEntries.isEmpty()

        var currentPositionMs by remember {
            mutableLongStateOf(
                ((binder?.player?.currentPosition ?: 0L) - (lyrics?.startTime ?: 0L)).coerceAtLeast(0L)
            )
        }
        LaunchedEffect(binder?.player, lyrics?.startTime, mediaId, isActive, loopCycle, usingGhost, ghostPeriodMs, ghostRepeats, view) {
            if (!isActive) return@LaunchedEffect
            val player = binder?.player ?: return@LaunchedEffect
            val lyricsStart = lyrics?.startTime ?: 0L
            var lastPlayerPos = player.currentPosition
            // Each pass over the loop moves the shown position one ghost repeat further.
            fun ghostShift() = if (usingGhost) loopCycle[0] * ghostPeriodMs else 0L
            var smoothPositionMs = (player.currentPosition - lyricsStart + ghostShift()).coerceAtLeast(0L).toDouble()
            currentPositionMs = smoothPositionMs.toLong()
            var lastFrameNanos = 0L
            var lastRawPos = smoothPositionMs.toLong()
            var wasPlaying = false

            while (coroutineContext[kotlinx.coroutines.Job]?.isActive != false) {
                if (!view.isShown) {
                    wasPlaying = false
                    lastFrameNanos = 0L
                    delay(250.milliseconds)
                    continue
                }
                val isPlaying = player.isPlaying
                if (!isPlaying) {
                    val playerPos = binder?.currentPlaybackPositionMs ?: player.currentPosition
                    if (usingGhost) {
                        val wrapCount = binder?.favouriteLoopWrapCount ?: 0L
                        val cycleSpan = (ghostRepeats - 1).coerceAtLeast(1)
                        loopCycle[0] = (wrapCount % cycleSpan).toInt()
                    }
                    lastPlayerPos = playerPos
                    val rawPos = (playerPos - lyricsStart + ghostShift()).coerceAtLeast(0L)
                    wasPlaying = false
                    smoothPositionMs = rawPos.toDouble()
                    lastRawPos = rawPos
                    lastFrameNanos = 0L
                    currentPositionMs = rawPos
                    delay(250.milliseconds)
                    continue
                }

                val nowNanos = androidx.compose.runtime.withFrameNanos { it }
                val playerPos = binder?.currentPlaybackPositionMs ?: player.currentPosition
                if (usingGhost) {
                    val wrapCount = binder?.favouriteLoopWrapCount ?: 0L
                    val cycleSpan = (ghostRepeats - 1).coerceAtLeast(1)
                    loopCycle[0] = (wrapCount % cycleSpan).toInt()
                }
                lastPlayerPos = playerPos
                val rawPos = (playerPos - lyricsStart + ghostShift()).coerceAtLeast(0L)
                if (!wasPlaying || lastFrameNanos == 0L) {
                    wasPlaying = true
                    smoothPositionMs = rawPos.toDouble()
                    lastRawPos = rawPos
                    lastFrameNanos = nowNanos
                    currentPositionMs = rawPos
                    continue
                }

                val dtMs = ((nowNanos - lastFrameNanos) / 1_000_000.0).coerceIn(0.0, 100.0)
                lastFrameNanos = nowNanos
                val speed = player.playbackParameters.speed.coerceAtLeast(0.1f).toDouble()
                val baseDelta = dtMs * speed
                val drift = rawPos.toDouble() - (smoothPositionMs + baseDelta)

                if (kotlin.math.abs(drift) > 300.0 || rawPos < lastRawPos - 100L) {
                    smoothPositionMs = rawPos.toDouble()
                } else {
                    // Gentle <= 8% proportional drift clamp eliminates the uneven speed-up/slow-down
                    // wobble on individual words while staying locked to ExoPlayer's audio clock.
                    val maxAdj = baseDelta * 0.08
                    val adj = if (kotlin.math.abs(drift) > 25.0) {
                        (drift * 0.05).coerceIn(-maxAdj, maxAdj)
                    } else 0.0
                    smoothPositionMs += (baseDelta + adj).coerceAtLeast(0.0)
                }
                lastRawPos = rawPos
                currentPositionMs = smoothPositionMs.toLong()
            }
        }

        AnimatedContent(
            targetState = showSynchronizedLyrics && parsedEntries.isNotEmpty(),
            transitionSpec = {
                androidx.compose.animation.ContentTransform(
                    targetContentEnter = fadeIn(),
                    initialContentExit = fadeOut(),
                    sizeTransform = null
                )
            },
            modifier = Modifier.fillMaxSize(),
            label = ""
        ) { synchronized ->
            val lyricsHandle = remember { app.vitune.android.ui.screens.player.lyricsview.LyricsViewHandle() }
            val coroutineScope = rememberCoroutineScope()
            var isAnimating by remember { mutableStateOf(false) }

            LaunchedEffect(synchronized, isActive, parsedEntries) {
                if (synchronized && isActive && parsedEntries.isNotEmpty()) {
                    currentPositionMs = ((binder?.currentPlaybackPositionMs ?: 0L) - (lyrics?.startTime ?: 0L) +
                        (if (usingGhost) loopCycle[0] * ghostPeriodMs else 0L)).coerceAtLeast(0L)
                }
            }

            if (synchronized) {
                val isDesynced = lyricsHandle.isManualScrolling

                val desyncedNow by rememberUpdatedState(isDesynced)

                LaunchedEffect(
                    isFullscreen,
                    isPlayerPlaying,
                    shouldBePlaying,
                    shouldAutoHideFullscreen,
                    isActive,
                    mediaId,
                    onSetFullscreen
                ) {
                    if (onSetFullscreen == null) return@LaunchedEffect

                    if (isFullscreen && !isActive) {
                        onSetFullscreen(false)
                    } else if (isActive && shouldAutoHideFullscreen && !isFullscreen && isPlayerPlaying) {
                        snapshotFlow { interactionNonce.intValue }.collectLatest {
                            delay(5000L)
                            // A brief desync (the user is previewing) only postpones it, it does not
                            // restart the 5 seconds from scratch every time it flickers.
                            snapshotFlow { desyncedNow }.first { !it }
                            if (isActive && isPlayerPlaying && !isFullscreen) {
                                onSetFullscreen(true)
                            }
                        }
                    }
                }

                LaunchedEffect(showSynchronizedLyrics) {
                    if (!showSynchronizedLyrics) {
                        onSetFullscreen?.invoke(false)
                    }
                }

                val isExpressiveSync = PlayerPreferences.playerLayout == PlayerPreferences.PlayerLayout.Expressive && !isLandscape
                Box(modifier = Modifier.fillMaxSize()) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .then(
                                if (isExpressiveSync && !PlayerPreferences.lyricsFade) {
                                    Modifier
                                        .graphicsLayer {
                                            compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen
                                        }
                                        .drawWithCache {
                                            val fadeH = minOf(88.dp.toPx(), size.height * 0.28f)
                                            val fadeTop = size.height - fadeH
                                            val fadeBrush = androidx.compose.ui.graphics.Brush.verticalGradient(
                                                0f to Color.Black,
                                                1f to Color.Transparent,
                                                startY = fadeTop,
                                                endY = size.height
                                            )
                                            val fadeOffset = Offset(0f, fadeTop)
                                            val fadeSize = androidx.compose.ui.geometry.Size(size.width, fadeH)
                                            onDrawWithContent {
                                                drawContent()
                                                drawRect(
                                                    brush = fadeBrush,
                                                    topLeft = fadeOffset,
                                                    size = fadeSize,
                                                    blendMode = androidx.compose.ui.graphics.BlendMode.DstIn
                                                )
                                            }
                                        }
                                } else Modifier
                            )
                    ) {
                    val lyricsFontFamily = typography.m.fontFamily
                    val hasCredits = lyricsCredits.writers != null || lyricsCredits.provider != null
                    val footerContent: (@Composable () -> Unit)? = if (hasCredits) {
                        {
                            LyricsCreditsFooter(
                                credits = lyricsCredits,
                                textAlign = TextAlign.Start,
                                color = lyricsInk.copy(alpha = 0.6f),
                                fontFamily = if (PlayerPreferences.lyricsUseAppFont) lyricsFontFamily else null,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 12.dp, bottom = 8.dp)
                            )
                        }
                    } else null
                    if (PlayerPreferences.lyricsAnimationStyle == PlayerPreferences.LyricsAnimationStyle.Accompanist) {
                        val accompanistListState = com.mocharealm.accompanist.lyrics.ui.composable.list.rememberLyricsLazyListState()
                        val textPosition = PlayerPreferences.lyricsTextPosition
                        val syncedLyrics = remember(parsedEntries, metadataRevision, textPosition) {
                            parsedEntries.toSyncedLyrics(textPosition = textPosition)
                        }
                        val accompanistAnchor = if (PlayerPreferences.lyricsLocation == PlayerPreferences.LyricsLocation.Center) {
                            com.mocharealm.accompanist.lyrics.ui.composable.lyrics.LyricsAnchor.Fraction(if (isLandscape) 0.32f else 0.34f)
                        } else {
                            com.mocharealm.accompanist.lyrics.ui.composable.lyrics.LyricsAnchor.Fixed(if (isLandscape) 36.dp else 64.dp)
                        }
                        val accompanistBlend = if (PlayerPreferences.lyricsShine && !lightBackdrop) {
                            androidx.compose.ui.graphics.BlendMode.Plus
                        } else {
                            androidx.compose.ui.graphics.BlendMode.SrcOver
                        }
                        val activeFont = if (PlayerPreferences.lyricsUseAppFont) lyricsFontFamily else null
                        val baseStyle = androidx.compose.material3.LocalTextStyle.current
                        val normalLineStyle = remember(baseStyle, activeFont) {
                            baseStyle.copy(
                                fontSize = 34.sp,
                                lineHeight = androidx.compose.ui.unit.TextUnit.Unspecified,
                                fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                                fontFamily = activeFont,
                                textMotion = androidx.compose.ui.text.style.TextMotion.Animated,
                            )
                        }
                        val translationStyle = remember(baseStyle, activeFont) {
                            baseStyle.copy(
                                fontSize = 18.sp,
                                lineHeight = androidx.compose.ui.unit.TextUnit.Unspecified,
                                fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                                fontFamily = activeFont,
                                textMotion = androidx.compose.ui.text.style.TextMotion.Static,
                            )
                        }
                        val accompanimentStyle = remember(baseStyle, activeFont) {
                            baseStyle.copy(
                                fontSize = 22.sp,
                                lineHeight = androidx.compose.ui.unit.TextUnit.Unspecified,
                                fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                                fontFamily = activeFont,
                                textMotion = androidx.compose.ui.text.style.TextMotion.Animated,
                            )
                        }
                        val phoneticStyle = remember(normalLineStyle) {
                            normalLineStyle.copy(
                                fontSize = 18.sp,
                                lineHeight = androidx.compose.ui.unit.TextUnit.Unspecified,
                                fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold,
                                textMotion = androidx.compose.ui.text.style.TextMotion.Static,
                            )
                        }
                        com.mocharealm.accompanist.lyrics.ui.composable.lyrics.KaraokeLyricsView(
                            listState = accompanistListState,
                            lyrics = syncedLyrics,
                            currentPosition = { currentPositionMs.toInt() },
                            onLineClicked = { line ->
                                val offset = lyrics?.startTime ?: 0L
                                val realStart = ghostToReal(line.start.toLong())
                                val startMs = realStart + offset
                                val nextStart = baseEntries.firstOrNull { it.time > realStart }?.time
                                val endMs = (nextStart?.plus(offset))
                                    ?: (line.end.toLong() - (line.start.toLong() - realStart) + offset)
                                onLyricLineTap(startMs, endMs) {
                                    binder?.player?.seekTo(startMs)
                                }
                            },
                            onLinePressed = { line ->
                                val offset = lyrics?.startTime ?: 0L
                                val realStart = ghostToReal(line.start.toLong())
                                val startMs = realStart + offset
                                val nextStart = baseEntries.firstOrNull { it.time > realStart }?.time
                                val endMs = (nextStart?.plus(offset))
                                    ?: (line.end.toLong() - (line.start.toLong() - realStart) + offset)
                                onLyricLineLongPress(startMs, endMs)
                            },
                            isLineHighlighted = { line ->
                                loopSelection.contains(line.start.toLong() + (lyrics?.startTime ?: 0L))
                            },
                            suppressBlur = loopSelection.isActive,
                            normalLineTextStyle = normalLineStyle,
                            translationTextStyle = translationStyle,
                            accompanimentLineTextStyle = accompanimentStyle,
                            phoneticTextStyle = phoneticStyle,
                            textColor = lyricsInk,
                            blendMode = accompanistBlend,
                            useBlurEffect = PlayerPreferences.lyricsLineBlur,
                            showTranslation = PlayerPreferences.lyricsShowTranslation,
                            showPhonetic = PlayerPreferences.lyricsShowRomanization && !PlayerPreferences.lyricsRomanizedOnly,
                            anchor = accompanistAnchor,
                            blurDelta = PlayerPreferences.accompanistBlurDelta * PlayerPreferences.lyricsBlurMultiplier,
                            itemSpacing = PlayerPreferences.accompanistItemSpacing.dp,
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
                            footer = footerContent,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        app.vitune.android.ui.screens.player.lyricsview.MetroLyricsView(
                            entries = parsedEntries,
                            entriesRevision = metadataRevision,
                            positionMs = { currentPositionMs },
                            isPlaying = isPlayerPlaying && isActive,
                            isLandscape = isLandscape,
                            textColor = lyricsInk,
                            lightBackdrop = lightBackdrop,
                            suppressBlur = loopSelection.isActive,
                            appFontFamily = if (PlayerPreferences.lyricsUseAppFont) lyricsFontFamily else null,
                            handle = lyricsHandle,
                            isLineSelected = { loopSelection.contains(it + (lyrics?.startTime ?: 0L)) },
                            onLineTap = { start, end ->
                                val offset = lyrics?.startTime ?: 0L
                                val realStart = ghostToReal(start)
                                val startMs = realStart + offset
                                val nextStart = baseEntries.firstOrNull { it.time > realStart }?.time
                                val endMs = (nextStart?.plus(offset))
                                    ?: (end - (start - realStart) + offset)
                                onLyricLineTap(startMs, endMs) {
                                    binder?.player?.seekTo(startMs)
                                }
                            },
                            onLineLongPress = { start, end ->
                                val offset = lyrics?.startTime ?: 0L
                                val realStart = ghostToReal(start)
                                val startMs = realStart + offset
                                val nextStart = baseEntries.firstOrNull { it.time > realStart }?.time
                                val endMs = (nextStart?.plus(offset))
                                    ?: (end - (start - realStart) + offset)
                                onLyricLineLongPress(startMs, endMs)
                            },
                            onUserScroll = {
                                interactionNonce.intValue++
                            },
                            onScrollDirection = if (shouldAutoHideFullscreen) { isScrollingDown ->
                                onSetFullscreen?.invoke(isScrollingDown)
                            } else null,
                            modifier = Modifier.fillMaxSize(),
                            footer = footerContent,
                        )
                    }

                    }

                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = 12.dp)
                    ) {
                        LyricLoopBar(
                            selection = loopSelection,
                            binder = binder,
                            disableLoop = isInListenTogether,
                            onShare = {
                                val shareOffset = lyrics?.startTime ?: 0L
                                val picked = baseEntries
                                    .filter { it.time + shareOffset >= loopSelection.startMs && it.time + shareOffset < loopSelection.endMs }
                                    .map { it.text.trim() }
                                    .filter { it.isNotEmpty() }
                                    .take(LyricsShareLineLimit)
                                    .joinToString("\n")
                                if (picked.isNotEmpty()) pendingShareText = picked
                            }
                        )

                        androidx.compose.animation.AnimatedVisibility(
                            visible = lyricsHandle.isManualScrolling,
                            enter = fadeIn() + slideInVertically { it },
                            exit = fadeOut() + slideOutVertically { it }
                        ) {
                            val syncBg = if (lightBackdrop) Color(0xFF1A1A1E).copy(alpha = 0.85f) else Color.White.copy(alpha = 0.22f)
                            val syncFg = Color.White
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(20.dp))
                                    .background(syncBg)
                                    .clickable {
                                        lyricsHandle.resume()
                                    }
                                    .padding(horizontal = 14.dp, vertical = 6.dp)
                            ) {
                                Image(
                                    painter = painterResource(getAppIcon(R.drawable.sync)),
                                    contentDescription = null,
                                    colorFilter = ColorFilter.tint(syncFg),
                                    modifier = Modifier.size(16.dp)
                                )
                                BasicText(
                                    text = "Sync",
                                    style = typography.xs.semiBold.color(syncFg)
                                )
                            }
                        }
                    }

                    pendingShareText?.let { sharedText ->
                        val shareItem = binder?.player?.currentMediaItem
                        LyricsShareDialog(
                            text = sharedText,
                            mediaId = shareItem?.mediaId.orEmpty(),
                            title = shareItem?.mediaMetadata?.title?.toString().orEmpty(),
                            artist = shareItem?.mediaMetadata?.artist?.toString().orEmpty(),
                            artworkUrl = shareItem?.mediaMetadata?.artworkUri?.toString(),
                            onDismiss = {
                                pendingShareText = null
                                loopSelection.clear()
                            }
                        )
                    }
                }
            } else {
                if (!isFetchingOnline && (!shouldShowSynchronizedLyrics || lyrics?.synced?.isBlank() == true)) {
                    val plainBody = remember(lyrics?.fixed) {
                        LyricsUtils.stripMetadataTags(lyrics?.fixed.orEmpty())
                    }
                    val plainAlign = when (PlayerPreferences.lyricsTextPosition) {
                        PlayerPreferences.LyricsTextPosition.Left -> TextAlign.Start
                        PlayerPreferences.LyricsTextPosition.Center -> TextAlign.Center
                        PlayerPreferences.LyricsTextPosition.Right -> TextAlign.End
                    }
                    BoxWithConstraints(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.fillMaxSize()
                    ) {
                        Column(
                            modifier = Modifier
                                .verticalFadingEdge()
                                .verticalScroll(rememberScrollState())
                                .fillMaxWidth()
                                .padding(vertical = maxHeight * 0.3f, horizontal = 24.dp)
                        ) {
                            BasicText(
                                text = plainBody,
                                style = TextStyle(
                                    fontSize = if (isLandscape) 17.sp else 20.sp,
                                    fontWeight = FontWeight.Bold,
                                    lineHeight = if (isLandscape) 24.sp else 28.sp,
                                    letterSpacing = (-0.5).sp,
                                    textAlign = plainAlign,
                                    color = colorPalette.onOverlay,
                                    fontFamily = typography.m.fontFamily
                                ),
                                modifier = Modifier.fillMaxWidth()
                            )
                            if (lyricsCredits.writers != null || lyricsCredits.provider != null) {
                                Spacer(modifier = Modifier.height(24.dp))
                                LyricsCreditsFooter(
                                    credits = lyricsCredits,
                                    textAlign = plainAlign,
                                    color = colorPalette.onOverlay.copy(alpha = 0.6f),
                                    fontFamily = typography.m.fontFamily,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                    }
                }
            }
        }

        if (text == null && !error) Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.shimmer()
        ) {
            repeat(4) {
                TextPlaceholder(
                    color = colorPalette.onOverlayShimmer,
                    modifier = Modifier.alpha(1f - it * 0.2f)
                )
            }
        }

        val isExpressive = PlayerPreferences.playerLayout == PlayerPreferences.PlayerLayout.Expressive
        val triggerLyricsMenu: () -> Unit = {
            onMenuLaunch()
            menuState.display {
                Menu {
                    MenuSection {
                        entry(
                            icon = R.drawable.time,
                            text = stringResource(
                                if (shouldShowSynchronizedLyrics) R.string.show_unsynchronized_lyrics
                                else R.string.show_synchronized_lyrics
                            ),
                            secondaryText = if (shouldShowSynchronizedLyrics) null
                            else stringResource(R.string.provided_lyrics_by),
                            onClick = {
                                menuState.hide()
                                setShouldShowSynchronizedLyrics(!shouldShowSynchronizedLyrics)
                            }
                        )

                        entry(
                            icon = R.drawable.search,
                            text = stringResource(R.string.search_lyrics_providers),
                            onClick = {
                                menuState.hide()
                                picking = true
                            }
                        )

                        entry(
                            icon = R.drawable.pencil,
                            text = stringResource(R.string.edit_lyrics),
                            onClick = {
                                menuState.hide()
                                editing = true
                            }
                        )

                        entry(
                            icon = R.drawable.copy,
                            text = stringResource(R.string.copy_lyrics),
                            enabled = !text.isNullOrBlank(),
                            onClick = {
                                menuState.hide()
                                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                val stripped = LyricsUtils.stripMetadataTags(text.orEmpty())
                                val plainText = if (showSynchronizedLyrics && text != null) {
                                    stripped.lines().map { line ->
                                        line.replace(Regex("""\[\d+:\d+(\.\d+)?\]|<[^>]+>"""), "").trim()
                                    }.filter { it.isNotBlank() }.joinToString("\n")
                                } else {
                                    stripped
                                }
                                clipboard.setPrimaryClip(ClipData.newPlainText("Lyrics", plainText))
                                context.toast(context.getString(R.string.lyrics_copied))
                            }
                        )

                        if (shouldShowSynchronizedLyrics) {
                            entry(
                                icon = R.drawable.play_skip_forward,
                                text = stringResource(R.string.set_lyrics_start_offset),
                                secondaryText = stringResource(
                                    R.string.set_lyrics_start_offset_description
                                ),
                                enabled = lyrics != null,
                                onClick = {
                                    menuState.hide()
                                    lyrics?.let {
                                        val startTime = binder?.player?.currentPosition
                                        query {
                                            Database.upsert(it.copy(startTime = startTime))
                                        }
                                    }
                                }
                            )
                        }
                    }

                    MenuSection {
                        val errorMsg = stringResource(R.string.no_browser_installed)
                        entry(
                            icon = R.drawable.globe,
                            text = stringResource(R.string.search_lyrics_online),
                            onClick = {
                                menuState.hide()
                                val mediaMetadata = currentMediaMetadataProvider()

                                try {
                                    context.startActivity(
                                        Intent(Intent.ACTION_WEB_SEARCH).apply {
                                            putExtra(
                                                SearchManager.QUERY,
                                                "${mediaMetadata.title} ${mediaMetadata.artist} lyrics"
                                            )
                                        }
                                    )
                                } catch (_: ActivityNotFoundException) {
                                    context.toast(errorMsg)
                                }
                            }
                        )

                        entry(
                            icon = R.drawable.sync,
                            text = stringResource(R.string.refetch_lyrics),
                            enabled = lyrics != null,
                            onClick = {
                                menuState.hide()
                                refetchTrigger++
                            }
                        )
                    }
                }
            }
        }

        val latestTriggerLyricsMenu by rememberUpdatedState(triggerLyricsMenu)
        DisposableEffect(Unit) {
            onMenuActionReady?.invoke { latestTriggerLyricsMenu() }
            onDispose {
                onMenuActionReady?.invoke(null)
            }
        }
    }
}

@Composable
fun LrcLibSearchDialog(
    query: String,
    setQuery: (String) -> Unit,
    onDismiss: () -> Unit,
    onPick: (Track) -> Unit,
    modifier: Modifier = Modifier
) = DefaultDialog(
    onDismiss = onDismiss,
    horizontalPadding = 0.dp,
    modifier = modifier
) {
    val [_, typography] = LocalAppearance.current

    val tracks = remember { mutableStateListOf<Track>() }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf(false) }

    LaunchedEffect(query) {
        loading = true
        error = false

        delay(1000.milliseconds)

        LrcLib.lyrics(
            query = query,
            synced = true
        )?.onSuccess { newTracks ->
            tracks.clear()
            tracks.addAll(newTracks.filter { !it.syncedLyrics.isNullOrBlank() })
            loading = false
            error = false
        }?.onFailure {
            loading = false
            error = true
            it.printStackTrace()
        } ?: run { loading = false }
    }

    TextField(
        value = query,
        onValueChange = setQuery,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp),
        maxLines = 1,
        singleLine = true
    )
    Spacer(modifier = Modifier.height(8.dp))

    when {
        loading -> CircularProgressIndicator(
            modifier = Modifier.align(Alignment.CenterHorizontally)
        )

        error || tracks.isEmpty() -> BasicText(
            text = stringResource(R.string.no_lyrics_found),
            style = typography.s.semiBold.center,
            modifier = Modifier
                .padding(all = 24.dp)
                .align(Alignment.CenterHorizontally)
        )

        else -> ValueSelectorDialogBody(
            onDismiss = onDismiss,
            title = stringResource(R.string.choose_lyric_track),
            selectedValue = null,
            values = tracks.toImmutableList(),
            onValueSelect = {
                transaction {
                    onPick(it)
                    onDismiss()
                }
            },
            valueText = {
                "${it.artistName} - ${it.trackName} (${
                    it.duration.seconds.toComponents { minutes, seconds, _ ->
                        "$minutes:${seconds.toString().padStart(2, '0')}"
                    }
                })"
            }
        )
    }
}

data class LyricsSearchResult(
    val provider: String,
    val title: String,
    val artist: String,
    val durationSeconds: Int = -1,
    val lyrics: String,
    val syncType: LyricsUtils.SyncType
) {
    val isSynced: Boolean get() = syncType != LyricsUtils.SyncType.NONE
}

@Composable
fun MultiProviderSearchDialog(
    initialTitle: String,
    initialArtist: String,
    duration: Int,
    mediaId: String,
    onDismiss: () -> Unit,
    onPick: (LyricsSearchResult) -> Unit,
    modifier: Modifier = Modifier
) = DefaultDialog(
    onDismiss = onDismiss,
    horizontalPadding = 0.dp,
    modifier = modifier
) {
    val (colorPalette, typography) = LocalAppearance.current
    val context = LocalContext.current

    var query by rememberSaveable {
        mutableStateOf(if (initialArtist.isNotBlank()) "$initialTitle $initialArtist" else initialTitle)
    }
    val results = remember { mutableStateListOf<LyricsSearchResult>() }
    var loading by remember { mutableStateOf(false) }

    LaunchedEffect(query) {
        val q = query.trim()
        if (q.isBlank()) {
            results.clear()
            loading = false
            return@LaunchedEffect
        }

        loading = true
        results.clear()
        delay(500.milliseconds)

        val parts = q.split(" - ", limit = 2)
        val (rawTitle, parsedArtist) = if (parts.size == 2) {
            parts[0].trim() to parts[1].trim()
        } else {
            q to initialArtist
        }
        val cleanTitle = LyricsUtils.cleanTitleForSearch(rawTitle)
        val parsedTitle = cleanTitle.ifBlank { rawTitle }

        val allProviders = LyricsProviderRegistry.providerNames
            .mapNotNull { LyricsProviderRegistry.getProviderByName(it) }
            .distinctBy { it.name }

        withContext(Dispatchers.IO) {
            coroutineScope {
                // 1. Search LrcLib for tracks (both synced and plain)
                launch {
                    runCatching {
                        withTimeoutOrNull(8000L) {
                            val searchQuery = if (parsedArtist.isNotBlank()) "$parsedTitle $parsedArtist" else parsedTitle
                            val syncedTracks = (if (parsedArtist.isNotBlank()) {
                                runCatching { LrcLib.lyrics(artist = parsedArtist, title = parsedTitle, synced = true)?.getOrNull() }.getOrNull()
                            } else null) ?: runCatching {
                                LrcLib.lyrics(query = searchQuery, synced = true)?.getOrNull()
                                    ?: LrcLib.lyrics(query = q, synced = true)?.getOrNull()
                            }.getOrNull().orEmpty()

                            val plainTracks = (if (parsedArtist.isNotBlank()) {
                                runCatching { LrcLib.lyrics(artist = parsedArtist, title = parsedTitle, synced = false)?.getOrNull() }.getOrNull()
                            } else null) ?: runCatching {
                                LrcLib.lyrics(query = searchQuery, synced = false)?.getOrNull()
                                    ?: LrcLib.lyrics(query = q, synced = false)?.getOrNull()
                            }.getOrNull().orEmpty()

                            val allTracks = (syncedTracks + plainTracks).distinctBy { it.id }

                            val lrclibResults = allTracks.mapNotNull { track ->
                                val synced = track.syncedLyrics
                                val plain = track.plainLyrics
                                val text = if (!synced.isNullOrBlank()) synced else plain
                                if (!text.isNullOrBlank()) {
                                    val syncType = LyricsUtils.getSyncType(text)
                                    LyricsSearchResult(
                                        provider = "LrcLib",
                                        title = track.trackName,
                                        artist = track.artistName,
                                        durationSeconds = track.duration.toInt(),
                                        lyrics = text,
                                        syncType = syncType
                                    )
                                } else null
                            }
                            withContext(Dispatchers.Main) {
                                results.addAll(lrclibResults)
                            }
                        }
                    }
                }

                // 2. Query ALL registered providers concurrently
                allProviders.filter { it.name != "LrcLib" }.forEach { provider ->
                    launch {
                        runCatching {
                            withTimeoutOrNull(8000L) {
                                val foundLyrics = mutableListOf<String>()
                                provider.getAllLyrics(
                                    context = context,
                                    id = mediaId,
                                    title = parsedTitle,
                                    artist = parsedArtist,
                                    duration = duration,
                                    album = null
                                ) { lyricText ->
                                    if (lyricText.isNotBlank()) {
                                        synchronized(foundLyrics) {
                                            foundLyrics.add(lyricText)
                                        }
                                    }
                                }

                                if (foundLyrics.isEmpty()) {
                                    val single = provider.getLyrics(
                                        context = context,
                                        id = mediaId,
                                        title = parsedTitle,
                                        artist = parsedArtist,
                                        duration = duration,
                                        album = null
                                    ).getOrNull()
                                    if (!single.isNullOrBlank()) {
                                        foundLyrics.add(single)
                                    }
                                }

                                val mapped = synchronized(foundLyrics) {
                                    foundLyrics.distinct().map { lyricText ->
                                        LyricsSearchResult(
                                            provider = provider.name,
                                            title = parsedTitle,
                                            artist = if (parsedArtist.isNotBlank()) parsedArtist else provider.name,
                                            durationSeconds = duration,
                                            lyrics = lyricText,
                                            syncType = LyricsUtils.getSyncType(lyricText)
                                        )
                                    }
                                }

                                if (mapped.isNotEmpty()) {
                                    withContext(Dispatchers.Main) {
                                        mapped.forEach { item ->
                                            if (results.none { it.provider == item.provider && it.lyrics == item.lyrics }) {
                                                results.add(item)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        loading = false
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 16.dp)
    ) {
        BasicText(
            text = stringResource(R.string.search_lyrics_providers),
            style = typography.m.semiBold.color(colorPalette.text),
            modifier = Modifier.padding(horizontal = 24.dp, vertical = 12.dp)
        )

        TextField(
            value = query,
            onValueChange = { query = it },
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp),
            maxLines = 1,
            singleLine = true
        )

        Spacer(modifier = Modifier.height(12.dp))

        if (loading && results.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 24.dp),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator()
            }
        } else if (!loading && results.isEmpty()) {
            BasicText(
                text = stringResource(R.string.no_lyrics_found),
                style = typography.s.semiBold.center.color(colorPalette.textSecondary),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(all = 24.dp)
            )
        } else {
            val sortedResults = remember(results.toList()) {
                results.sortedWith(
                    compareBy<LyricsSearchResult> {
                        when (it.syncType) {
                            LyricsUtils.SyncType.WORD -> 0
                            LyricsUtils.SyncType.LINE -> 1
                            LyricsUtils.SyncType.NONE -> 2
                        }
                    }.thenBy { it.provider }
                )
            }

            val lrcTimestampRegex = remember { Regex("""\[\d+:\d+(\.\d+)?\]""") }
            val htmlTagRegex = remember { Regex("""<[^>]+>""") }

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 350.dp)
            ) {
                items(
                    count = sortedResults.size,
                    key = { i ->
                        val item = sortedResults[i]
                        "${item.provider}|${item.artist}|${item.title}|$i"
                    },
                    contentType = { "lyrics_result" }
                ) { i ->
                    val item = sortedResults[i]
                    val previewLines = remember(item.lyrics) {
                        item.lyrics
                            .lines()
                            .map { it.replace(lrcTimestampRegex, "").replace(htmlTagRegex, "").trim() }
                            .filter { it.isNotBlank() }
                            .take(2)
                            .joinToString(" • ")
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(
                                indication = ripple(bounded = true),
                                interactionSource = remember { MutableInteractionSource() },
                                onClick = { onPick(item) }
                            )
                            .padding(horizontal = 24.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                BasicText(
                                    text = item.provider,
                                    style = typography.xxs.semiBold.color(colorPalette.text),
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(colorPalette.background2)
                                        .padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                                when (item.syncType) {
                                    LyricsUtils.SyncType.WORD -> {
                                        BasicText(
                                            text = "WORD SYNCED",
                                            style = typography.xxs.semiBold.color(colorPalette.onAccent),
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(6.dp))
                                                .background(colorPalette.accent)
                                                .padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                    LyricsUtils.SyncType.LINE -> {
                                        BasicText(
                                            text = "SYNCED",
                                            style = typography.xxs.semiBold.color(colorPalette.accent),
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(6.dp))
                                                .background(colorPalette.accent.copy(alpha = 0.15f))
                                                .padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                    LyricsUtils.SyncType.NONE -> {
                                        BasicText(
                                            text = "PLAIN",
                                            style = typography.xxs.semiBold.color(colorPalette.textSecondary),
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(6.dp))
                                                .background(colorPalette.textSecondary.copy(alpha = 0.12f))
                                                .padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                                if (item.durationSeconds > 0) {
                                    val mins = item.durationSeconds / 60
                                    val secs = item.durationSeconds % 60
                                    BasicText(
                                        text = "%d:%02d".format(mins, secs),
                                        style = typography.xxs.color(colorPalette.textSecondary)
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(4.dp))

                            BasicText(
                                text = "${item.artist} - ${item.title}",
                                style = typography.s.semiBold.color(colorPalette.text),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )

                            if (previewLines.isNotBlank()) {
                                BasicText(
                                    text = previewLines,
                                    style = typography.xs.color(colorPalette.textSecondary),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LyricsCreditsFooter(
    credits: app.vitune.android.lyrics.LyricsCredits,
    textAlign: TextAlign,
    color: Color,
    fontFamily: androidx.compose.ui.text.font.FontFamily?,
    modifier: Modifier = Modifier
) {
    val alignment = when (textAlign) {
        TextAlign.Center -> Alignment.CenterHorizontally
        TextAlign.End -> Alignment.End
        else -> Alignment.Start
    }
    Column(
        horizontalAlignment = alignment,
        verticalArrangement = Arrangement.spacedBy(4.dp),
        modifier = modifier
    ) {
        credits.writers?.takeIf { it.isNotBlank() }?.let { writers ->
            BasicText(
                text = stringResource(R.string.lyrics_written_by, writers),
                style = TextStyle(
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    color = color,
                    textAlign = textAlign,
                    fontFamily = fontFamily
                ),
                modifier = Modifier.fillMaxWidth()
            )
        }
        credits.provider?.takeIf { it.isNotBlank() }?.let { provider ->
            BasicText(
                text = stringResource(R.string.lyrics_provided_by, provider),
                style = TextStyle(
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Normal,
                    color = color.copy(alpha = (color.alpha * 0.85f).coerceIn(0f, 1f)),
                    textAlign = textAlign,
                    fontFamily = fontFamily
                ),
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}


private object SyncedLyricsParseCache {
    private val entriesCache = android.util.LruCache<String, List<LyricsEntry>>(4)
    private val creditsCache = android.util.LruCache<String, app.vitune.android.lyrics.LyricsCredits>(4)

    fun get(raw: String): List<LyricsEntry>? = entriesCache.get(raw)
    fun put(raw: String, entries: List<LyricsEntry>) { entriesCache.put(raw, entries) }

    fun getCredits(raw: String): app.vitune.android.lyrics.LyricsCredits? = creditsCache.get(raw)
    fun putCredits(raw: String, credits: app.vitune.android.lyrics.LyricsCredits) { creditsCache.put(raw, credits) }
}
