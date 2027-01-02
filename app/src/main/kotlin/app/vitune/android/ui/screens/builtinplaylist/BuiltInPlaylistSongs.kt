package app.vitune.android.ui.screens.builtinplaylist

import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.vitune.android.Database
import app.vitune.android.LocalPlayerAwareWindowInsets
import app.vitune.android.LocalPlayerServiceBinder
import app.vitune.android.R
import app.vitune.android.models.Song
import app.vitune.android.preferences.DataPreferences
import app.vitune.android.ui.components.LocalMenuState
import app.vitune.android.ui.components.themed.FloatingActionsContainerWithScrollToTop
import androidx.compose.foundation.layout.navigationBarsPadding
import app.vitune.android.ui.components.themed.withFabClearanceClippedToNavBar
import app.vitune.android.ui.components.themed.Header
import app.vitune.android.ui.components.themed.HeaderIconButton
import app.vitune.android.ui.components.themed.LocalHeaderActionsWidth
import app.vitune.android.ui.components.themed.InHistoryMediaItemMenu
import app.vitune.android.ui.components.themed.NonQueuedMediaItemMenu
import app.vitune.android.ui.components.themed.RemoveFromHistoryDialog
import app.vitune.android.ui.components.themed.SecondaryTextButton
import app.vitune.android.ui.components.themed.ValueSelectorDialog
import app.vitune.android.ui.items.SongItem
import app.vitune.android.ui.screens.home.HeaderSongSortBy
import app.vitune.android.utils.PlaylistDownloadIcon
import app.vitune.android.utils.asMediaItem
import app.vitune.android.utils.center
import app.vitune.android.utils.enqueue
import app.vitune.android.utils.forcePlayAtIndex
import app.vitune.android.utils.forcePlayFromBeginning
import app.vitune.android.utils.playAtIndexOrSuggest
import app.vitune.android.utils.playFromBeginningOrSuggest
import app.vitune.android.utils.playingSong
import app.vitune.android.utils.secondary
import app.vitune.compose.persist.persistList
import app.vitune.core.data.enums.BuiltInPlaylist
import app.vitune.core.data.enums.SongSortBy
import app.vitune.core.data.enums.SortOrder
import app.vitune.core.ui.Dimensions
import app.vitune.core.ui.LocalAppearance
import app.vitune.core.ui.utils.enumSaver
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.cancellable
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map

@OptIn(ExperimentalCoroutinesApi::class)
@Composable
fun BuiltInPlaylistSongs(
    builtInPlaylist: BuiltInPlaylist,
    modifier: Modifier = Modifier
) = with(DataPreferences) {
    val (colorPalette, typography) = LocalAppearance.current
    val binder = LocalPlayerServiceBinder.current
    val menuState = LocalMenuState.current

    var songs by persistList<Song>("${builtInPlaylist.name}/songs")

    var sortBy by rememberSaveable(stateSaver = enumSaver()) { mutableStateOf(SongSortBy.DateAdded) }
    var sortOrder by rememberSaveable(stateSaver = enumSaver()) { mutableStateOf(SortOrder.Descending) }
    var songPendingHistoryRemoval by remember { mutableStateOf<Song?>(null) }

    LaunchedEffect(binder, sortBy, sortOrder) {
        when (builtInPlaylist) {
            BuiltInPlaylist.Favorites -> Database.favorites(
                sortBy = sortBy,
                sortOrder = sortOrder
            )

            BuiltInPlaylist.Offline ->
                Database
                    .songsWithContentLength(
                        sortBy = sortBy,
                        sortOrder = sortOrder
                    )
                    .map { songs ->
                        songs.filter { binder?.isCached(it) ?: false }.map { it.song }
                    }

            BuiltInPlaylist.Top -> combine(
                flow = topListPeriodProperty.stateFlow,
                flow2 = topListLengthProperty.stateFlow
            ) { period, length -> period to length }.flatMapLatest { [period, length] ->
                if (period.duration == null) Database
                    .songsByPlayTimeDesc(limit = length)
                    .distinctUntilChanged()
                    .cancellable()
                else Database
                    .trending(
                        limit = length,
                        period = period.duration.inWholeMilliseconds
                    )
                    .distinctUntilChanged()
                    .cancellable()
            }

            BuiltInPlaylist.History -> {
                launch { app.vitune.android.utils.YouTubeSync.syncHistory() }
                Database.history()
            }
        }.collect { songs = it.toImmutableList() }
    }

    val lazyListState = rememberLazyListState()

    val [currentMediaId, playing] = playingSong(binder)

    val isSyncing by app.vitune.android.utils.YouTubeSync.isSyncing.collectAsState()
    val context = androidx.compose.ui.platform.LocalContext.current
    val supportsSync = builtInPlaylist == BuiltInPlaylist.History || builtInPlaylist == BuiltInPlaylist.Favorites
    LaunchedEffect(builtInPlaylist) {
        if (builtInPlaylist == BuiltInPlaylist.Favorites) {
            app.vitune.android.utils.YouTubeSync.syncSectionAsync(null, "liked")
        }
    }

    val bodyContent: @Composable androidx.compose.foundation.layout.BoxScope.() -> Unit = {
        LazyColumn(
            state = lazyListState,
            contentPadding = LocalPlayerAwareWindowInsets.current
                .only(WindowInsetsSides.Vertical + WindowInsetsSides.End)
                .asPaddingValues().withFabClearanceClippedToNavBar(),
            modifier = Modifier
                .background(colorPalette.background0)
                .fillMaxSize()
                .navigationBarsPadding()
        ) {
            item(
                key = "header",
                contentType = 0
            ) {
                Header(
                    title = when (builtInPlaylist) {
                        BuiltInPlaylist.Favorites -> stringResource(R.string.favorites)

                        BuiltInPlaylist.Offline -> stringResource(R.string.offline)

                        BuiltInPlaylist.Top -> stringResource(
                            R.string.format_my_top_playlist,
                            topListLength
                        )

                        BuiltInPlaylist.History -> stringResource(R.string.history)
                    },
                    modifier = Modifier.padding(bottom = 8.dp)
                ) {
                    val compactEnqueueThreshold = if (builtInPlaylist == BuiltInPlaylist.Top) 380.dp else 300.dp
                    if (LocalHeaderActionsWidth.current < compactEnqueueThreshold) {
                        HeaderIconButton(
                            icon = R.drawable.enqueue,
                            color = if (songs.isNotEmpty()) colorPalette.accent else colorPalette.textDisabled,
                            enabled = songs.isNotEmpty(),
                            active = songs.isNotEmpty(),
                            tooltip = stringResource(R.string.enqueue),
                            onClick = {
                                binder?.player?.enqueue(songs.map(Song::asMediaItem))
                            }
                        )
                    } else {
                        SecondaryTextButton(
                            text = stringResource(R.string.enqueue),
                            enabled = songs.isNotEmpty(),
                            onClick = {
                                binder?.player?.enqueue(songs.map(Song::asMediaItem))
                            }
                        )
                    }

                    Spacer(modifier = Modifier.weight(1f))

                    if (builtInPlaylist != BuiltInPlaylist.Offline) {
                        val downloadItems = remember(songs) {
                            songs.map(Song::asMediaItem).toImmutableList()
                        }
                        PlaylistDownloadIcon(songs = downloadItems)
                    }

                    if (builtInPlaylist.sortable) HeaderSongSortBy(
                        sortBy = sortBy,
                        setSortBy = { sortBy = it },
                        sortOrder = sortOrder,
                        setSortOrder = { sortOrder = it }
                    )

                    if (builtInPlaylist == BuiltInPlaylist.Top) {
                        var dialogShowing by rememberSaveable { mutableStateOf(false) }

                        SecondaryTextButton(
                            text = topListPeriod.displayName(),
                            onClick = { dialogShowing = true }
                        )

                        if (dialogShowing) ValueSelectorDialog(
                            onDismiss = { dialogShowing = false },
                            title = stringResource(
                                R.string.format_view_top_of_header,
                                topListLength
                            ),
                            selectedValue = topListPeriod,
                            values = DataPreferences.TopListPeriod.entries.toImmutableList(),
                            onValueSelect = { topListPeriod = it },
                            valueText = { it.displayName() }
                        )
                    }
                }
            }

            if (songs.isEmpty()) item(key = "empty") {
                BasicText(
                    text = stringResource(
                        when (builtInPlaylist) {
                            BuiltInPlaylist.Favorites -> R.string.no_favorites_yet
                            BuiltInPlaylist.Offline -> R.string.no_offline_songs
                            BuiltInPlaylist.Top -> R.string.no_top_songs
                            BuiltInPlaylist.History -> R.string.empty_history
                        }
                    ),
                    style = typography.xs.secondary.center,
                    modifier = Modifier
                        .fillParentMaxWidth()
                        .padding(horizontal = 24.dp, vertical = 48.dp)
                )
            } else itemsIndexed(
                items = songs,
                key = { _, song -> song.id },
                contentType = { _, _ -> "song" }
            ) { index, song ->
                SongItem(
                    modifier = Modifier
                        .combinedClickable(
                            onLongClick = {
                                menuState.display {
                                    when (builtInPlaylist) {
                                        BuiltInPlaylist.Offline -> InHistoryMediaItemMenu(
                                            song = song,
                                            onDismiss = menuState::hide
                                        )

                                        BuiltInPlaylist.History -> NonQueuedMediaItemMenu(
                                            mediaItem = song.asMediaItem,
                                            onDismiss = menuState::hide,
                                            onRemoveFromHistory = {
                                                songPendingHistoryRemoval = song
                                            }
                                        )

                                        BuiltInPlaylist.Favorites,
                                        BuiltInPlaylist.Top -> NonQueuedMediaItemMenu(
                                            mediaItem = song.asMediaItem,
                                            onDismiss = menuState::hide
                                        )
                                    }
                                }
                            },
                            onClick = {
                                val mediaItems = songs.map(Song::asMediaItem)
                                binder?.playAtIndexOrSuggest(mediaItems, index) {
                                    binder?.stopRadio()
                                    binder?.player?.forcePlayAtIndex(
                                        items = mediaItems,
                                        index = index
                                    )
                                }
                            }
                        )
                        .animateItem(),
                    song = song,
                    index = if (builtInPlaylist == BuiltInPlaylist.Top) index else null,
                    thumbnailSize = Dimensions.thumbnails.song,
                    isPlaying = playing && currentMediaId == song.id
                )
            }
        }

        FloatingActionsContainerWithScrollToTop(
            lazyListState = lazyListState,
            icon = R.drawable.shuffle,
            onClick = {
                if (songs.isEmpty()) return@FloatingActionsContainerWithScrollToTop
                val mediaItems = songs.shuffled().map(Song::asMediaItem)
                binder?.playFromBeginningOrSuggest(mediaItems) {
                    binder?.stopRadio()
                    binder?.player?.forcePlayFromBeginning(mediaItems)
                }
            }
        )
    }

    if (supportsSync) {
        app.vitune.android.ui.components.themed.PullToRefreshContainer(
            isRefreshing = isSyncing,
            onRefresh = {
                if (app.vitune.android.preferences.AccountPreferences.isLoggedIn) {
                    app.vitune.android.utils.YouTubeSync.syncSectionAsync(
                        context,
                        if (builtInPlaylist == BuiltInPlaylist.History) "history" else "liked",
                        showToast = true,
                        force = true
                    )
                }
            },
            modifier = modifier,
            content = bodyContent
        )
    } else {
        Box(modifier = modifier, content = bodyContent)
    }

    songPendingHistoryRemoval?.let { pending ->
        RemoveFromHistoryDialog(
            title = "Remove from history?",
            message = "\"${pending.title}\" will be removed from your local playback history.",
            showYouTubeOption = app.vitune.android.preferences.AccountPreferences.isLoggedIn && !incognitoMode,
            youtubeSubtitle = "Deletes this song from your YouTube Music watch history too",
            onDismiss = { songPendingHistoryRemoval = null },
            onConfirm = { removeFromYouTube ->
                app.vitune.android.utils.YouTubeSync.removeFromHistory(
                    songId = pending.id,
                    removeFromYouTube = removeFromYouTube,
                    onDone = { remoteRemoved ->
                        if (removeFromYouTube && !remoteRemoved) {
                            android.widget.Toast.makeText(
                                context,
                                "Removed locally (couldn't remove from YouTube Music)",
                                android.widget.Toast.LENGTH_SHORT
                            ).show()
                        }
                    }
                )
            }
        )
    }
}
