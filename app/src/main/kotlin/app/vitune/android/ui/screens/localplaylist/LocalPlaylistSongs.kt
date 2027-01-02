package app.vitune.android.ui.screens.localplaylist

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.LookaheadScope
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.vitune.android.Database
import app.vitune.android.LocalPlayerAwareWindowInsets
import app.vitune.android.LocalPlayerServiceBinder
import app.vitune.android.R
import app.vitune.android.models.Playlist
import app.vitune.android.models.Song
import app.vitune.android.models.SongPlaylistMap
import app.vitune.android.preferences.DataPreferences
import app.vitune.android.query
import app.vitune.android.transaction
import app.vitune.android.ui.components.LocalMenuState
import app.vitune.android.ui.components.themed.CircularProgressIndicator
import app.vitune.android.ui.components.themed.ConfirmationDialog
import app.vitune.android.ui.components.themed.FloatingActionsContainerWithScrollToTop
import androidx.compose.foundation.layout.navigationBarsPadding
import app.vitune.android.ui.components.themed.withFabClearanceClippedToNavBar
import app.vitune.android.ui.components.themed.Header
import app.vitune.android.ui.components.themed.LocalHeaderActionsWidth
import app.vitune.android.ui.components.themed.HeaderIconButton
import app.vitune.android.ui.components.themed.InPlaylistMediaItemMenu
import app.vitune.android.ui.components.themed.LayoutWithAdaptiveThumbnail
import app.vitune.android.ui.components.themed.Menu
import app.vitune.android.ui.components.themed.MenuEntry
import app.vitune.android.ui.components.themed.MenuSection
import app.vitune.android.ui.components.themed.ReorderHandle
import app.vitune.android.ui.components.themed.SecondaryTextButton
import app.vitune.android.ui.components.themed.TextFieldDialog
import app.vitune.android.ui.items.SongItem
import app.vitune.android.utils.PlaylistDownloadIcon
import app.vitune.android.utils.asMediaItem
import app.vitune.android.utils.center
import app.vitune.android.utils.completed
import app.vitune.android.utils.enqueue
import app.vitune.android.utils.forcePlayAtIndex
import app.vitune.android.utils.forcePlayFromBeginning
import app.vitune.android.utils.playAtIndexOrSuggest
import app.vitune.android.utils.playFromBeginningOrSuggest
import app.vitune.android.utils.launchYouTubeMusic
import app.vitune.android.utils.playingSong
import app.vitune.android.utils.secondary
import app.vitune.android.utils.toast
import app.vitune.android.utils.YouTubeSync
import app.vitune.compose.reordering.animateItemPlacement
import app.vitune.compose.reordering.draggedItem
import app.vitune.compose.reordering.rememberReorderingState
import app.vitune.core.ui.Dimensions
import app.vitune.core.ui.LocalAppearance
import app.vitune.core.ui.utils.isLandscape
import app.vitune.providers.innertube.Innertube
import app.vitune.providers.innertube.models.bodies.BrowseBody
import app.vitune.providers.innertube.requests.playlistPage
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@Composable
fun LocalPlaylistSongs(
    playlist: Playlist,
    songs: ImmutableList<Song>,
    onDelete: () -> Unit,
    thumbnailContent: @Composable () -> Unit,
    modifier: Modifier = Modifier
) = LayoutWithAdaptiveThumbnail(
    thumbnailContent = thumbnailContent,
    modifier = modifier
) {
    val (colorPalette, typography) = LocalAppearance.current
    val binder = LocalPlayerServiceBinder.current
    val menuState = LocalMenuState.current
    val uriHandler = LocalUriHandler.current
    val context = LocalContext.current

    val coroutineScope = rememberCoroutineScope()
    val lazyListState = rememberLazyListState()

    var loading by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        if (DataPreferences.autoSyncPlaylists) playlist.browseId?.let { browseId ->
            loading = true
            sync(playlist, browseId)
            loading = false
        }
    }

    val reorderingState = rememberReorderingState(
        lazyListState = lazyListState,
        key = songs,
        onDragEnd = { fromIndex, toIndex ->
            transaction {
                Database.move(playlist.id, fromIndex, toIndex)
            }
            YouTubeSync.onPlaylistSongMoved(playlist.id, playlist.browseId, fromIndex, toIndex)
        },
        extraItemCount = 1
    )

    var isRenaming by rememberSaveable { mutableStateOf(false) }

    if (isRenaming) TextFieldDialog(
        hintText = stringResource(R.string.enter_playlist_name_prompt),
        initialTextInput = playlist.name,
        onDismiss = { isRenaming = false },
        onAccept = { text ->
            query {
                Database.update(playlist.copy(name = text))
            }
            YouTubeSync.onPlaylistRenamed(playlist.id, playlist.browseId, text)
        }
    )

    var isDeleting by rememberSaveable { mutableStateOf(false) }

    if (isDeleting) ConfirmationDialog(
        text = stringResource(R.string.confirm_delete_playlist),
        onDismiss = { isDeleting = false },
        onConfirm = {
            query {
                Database.delete(playlist)
            }
            YouTubeSync.onPlaylistDeleted(playlist.id, playlist.browseId)
            onDelete()
        }
    )

    val [currentMediaId, playing] = playingSong(binder)

    app.vitune.android.ui.components.themed.PullToRefreshContainer(
        isRefreshing = loading,
        onRefresh = {
            val browseId = playlist.browseId
            if (browseId != null && !loading) coroutineScope.launch {
                loading = true
                sync(playlist, browseId) { err -> context.toast("Playlist sync failed: $err") }
                loading = false
            }
        }
    ) {
        LookaheadScope {
            LazyColumn(
                state = reorderingState.lazyListState,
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
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Header(
                            title = playlist.name,
                            modifier = Modifier.padding(bottom = 8.dp)
                        ) {
                            if (LocalHeaderActionsWidth.current < 260.dp) {
                                HeaderIconButton(
                                    icon = R.drawable.enqueue,
                                    color = if (songs.isNotEmpty()) colorPalette.accent else colorPalette.textDisabled,
                                    enabled = songs.isNotEmpty(),
                                    active = songs.isNotEmpty(),
                                    tooltip = stringResource(R.string.enqueue),
                                    onClick = {
                                        binder?.player?.enqueue(songs.map { it.asMediaItem })
                                    }
                                )
                            } else {
                                SecondaryTextButton(
                                    text = stringResource(R.string.enqueue),
                                    enabled = songs.isNotEmpty(),
                                    onClick = {
                                        binder?.player?.enqueue(songs.map { it.asMediaItem })
                                    }
                                )
                            }

                            Spacer(modifier = Modifier.weight(1f))

                            AnimatedVisibility(loading) {
                                CircularProgressIndicator(modifier = Modifier.size(18.dp))
                            }

                            val downloadItems = remember(songs) {
                                songs.map { it.asMediaItem }.toImmutableList()
                            }
                            PlaylistDownloadIcon(songs = downloadItems)

                            HeaderIconButton(
                                icon = R.drawable.ellipsis_horizontal,
                                color = colorPalette.text,
                                tooltip = "More options",
                                onClick = {
                                    menuState.display {
                                        Menu {
                                            playlist.browseId?.let { browseId ->
                                                MenuSection {
                                                    entry(
                                                        icon = R.drawable.sync,
                                                        text = stringResource(R.string.sync),
                                                        enabled = !loading,
                                                        onClick = {
                                                            menuState.hide()
                                                            coroutineScope.launch {
                                                                loading = true
                                                                sync(playlist, browseId) { err -> context.toast("Playlist sync failed: $err") }
                                                                loading = false
                                                            }
                                                        }
                                                    )

                                                    songs.firstOrNull()?.id?.let { firstSongId ->
                                                        entry(
                                                            icon = R.drawable.play,
                                                            text = stringResource(R.string.watch_playlist_on_youtube),
                                                            onClick = {
                                                                menuState.hide()
                                                                binder?.player?.pause()
                                                                uriHandler.openUri(
                                                                    "https://youtube.com/watch?v=$firstSongId&list=${
                                                                        playlist.browseId.drop(2)
                                                                    }"
                                                                )
                                                            }
                                                        )

                                                        val errorMessage =
                                                            stringResource(R.string.youtube_music_not_installed)
                                                        entry(
                                                            icon = R.drawable.musical_notes,
                                                            text = stringResource(R.string.open_in_youtube_music),
                                                            onClick = {
                                                                menuState.hide()
                                                                binder?.player?.pause()
                                                                if (
                                                                    !launchYouTubeMusic(
                                                                        context = context,
                                                                        endpoint = "watch?v=$firstSongId&list=${
                                                                            playlist.browseId.drop(2)
                                                                        }"
                                                                    )
                                                                ) {
                                                                    context.toast(errorMessage)
                                                                }
                                                            }
                                                        )
                                                    }
                                                }
                                            }

                                            if (playlist.browseId == null && app.vitune.android.preferences.AccountPreferences.isLoggedIn) {
                                                MenuSection {
                                                    entry(
                                                        icon = R.drawable.sync,
                                                        text = "Sync to YouTube Music",
                                                        onClick = {
                                                            menuState.hide()
                                                            YouTubeSync.syncPlaylistToYouTube(playlist.id)
                                                            context.toast("Uploading playlist to YouTube Music")
                                                        }
                                                    )
                                                }
                                            }

                                            MenuSection {
                                                entry(
                                                    icon = R.drawable.pencil,
                                                    text = stringResource(R.string.rename),
                                                    onClick = {
                                                        menuState.hide()
                                                        isRenaming = true
                                                    }
                                                )

                                                entry(
                                                    icon = R.drawable.trash,
                                                    text = stringResource(R.string.delete),
                                                    onClick = {
                                                        menuState.hide()
                                                        isDeleting = true
                                                    }
                                                )
                                            }
                                        }
                                    }
                                }
                            )
                        }

                        if (!isLandscape) thumbnailContent()
                    }
                }

                if (songs.isEmpty()) item(key = "empty") {
                    BasicText(
                        text = stringResource(R.string.empty_playlist),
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
                                        InPlaylistMediaItemMenu(
                                            playlistId = playlist.id,
                                            positionInPlaylist = index,
                                            song = song,
                                            onDismiss = menuState::hide,
                                            browseId = playlist.browseId
                                        )
                                    }
                                },
                                onClick = {
                                    val mediaItems = songs.map { it.asMediaItem }
                                    binder?.playAtIndexOrSuggest(mediaItems, index) {
                                        binder?.stopRadio()
                                        binder?.player?.forcePlayAtIndex(
                                            items = mediaItems,
                                            index = index
                                        )
                                    }
                                }
                            )
                            .animateItemPlacement(reorderingState)
                            .draggedItem(
                                reorderingState = reorderingState,
                                index = index
                            )
                            .background(colorPalette.background0),
                        song = song,
                        thumbnailSize = Dimensions.thumbnails.song,
                        trailingContent = {
                            ReorderHandle(
                                reorderingState = reorderingState,
                                index = index
                            )
                        },
                        clip = !reorderingState.isDragging,
                        isPlaying = playing && currentMediaId == song.id
                    )
                }
            }
        }

        FloatingActionsContainerWithScrollToTop(
            lazyListState = lazyListState,
            icon = R.drawable.shuffle,
            visible = !reorderingState.isDragging,
            onClick = {
                if (songs.isEmpty()) return@FloatingActionsContainerWithScrollToTop

                val mediaItems = songs.shuffled().map { it.asMediaItem }
                binder?.playFromBeginningOrSuggest(mediaItems) {
                    binder?.stopRadio()
                    binder?.player?.forcePlayFromBeginning(mediaItems)
                }
            }
        )
    }
}

private suspend fun sync(
    playlist: Playlist,
    browseId: String,
    onError: ((String) -> Unit)? = null
) = runCatching {
    val primary = YouTubeSync.syncPlaylistDetailed(playlist.id, browseId)
    if (primary.isSuccess) {
        return@runCatching
    }
    Innertube.playlistPage(
        BrowseBody(browseId = browseId)
    )?.completed()?.getOrNull()?.let { remotePlaylist ->
        transaction {
            Database.clearPlaylist(playlist.id)

            remotePlaylist.songsPage
                ?.items
                ?.map { it.asMediaItem }
                ?.onEach { Database.insert(it) }
                ?.mapIndexed { position, mediaItem ->
                    SongPlaylistMap(
                        songId = mediaItem.mediaId,
                        playlistId = playlist.id,
                        position = position
                    )
                }
                ?.let(Database::insertSongPlaylistMaps)
        }
    } ?: primary.exceptionOrNull()?.let { err ->
        onError?.invoke(YouTubeSync.formatSyncError(err))
    }
}.onFailure {
    if (it is CancellationException) throw it
    it.printStackTrace()
    onError?.invoke(YouTubeSync.formatSyncError(it))
}
