package app.vitune.android.ui.screens.home

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.vitune.android.Database
import app.vitune.android.LocalPlayerAwareWindowInsets
import app.vitune.android.R
import app.vitune.android.models.PipedSession
import app.vitune.android.models.Playlist
import app.vitune.android.models.PlaylistPreview
import app.vitune.android.preferences.AccountPreferences
import app.vitune.android.preferences.DataPreferences
import app.vitune.android.preferences.OrderPreferences
import app.vitune.android.preferences.UIStatePreferences
import app.vitune.android.query
import app.vitune.android.utils.YouTubeSync
import app.vitune.android.utils.center
import app.vitune.android.utils.secondary
import app.vitune.android.ui.components.themed.FloatingActionsContainerWithScrollToTop
import androidx.compose.foundation.layout.navigationBarsPadding
import app.vitune.android.ui.components.themed.withFabClearanceClippedToNavBar
import app.vitune.android.ui.components.themed.Header
import app.vitune.android.ui.components.themed.LocalHeaderActionsWidth
import app.vitune.android.ui.components.themed.HeaderIconButton
import app.vitune.android.ui.components.themed.HeaderIconButtonGroup
import app.vitune.android.ui.components.themed.segmentedHeaderIconShape
import app.vitune.android.ui.components.themed.SecondaryTextButton
import app.vitune.android.ui.components.themed.TextFieldDialog
import app.vitune.android.ui.items.PlaylistItem
import app.vitune.android.ui.screens.Route
import app.vitune.android.ui.screens.builtinplaylist.BuiltInPlaylistScreen
import app.vitune.android.ui.screens.settings.SettingsEntryGroupText
import app.vitune.android.ui.screens.settings.SettingsGroupSpacer
import app.vitune.compose.persist.persist
import app.vitune.compose.persist.persistList
import app.vitune.core.data.enums.BuiltInPlaylist
import app.vitune.core.data.enums.PlaylistSortBy
import app.vitune.core.data.enums.SortOrder
import app.vitune.core.ui.Dimensions
import app.vitune.core.ui.LocalAppearance
import app.vitune.providers.piped.Piped
import app.vitune.providers.piped.models.Session
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.async
import app.vitune.providers.piped.models.PlaylistPreview as PipedPlaylistPreview

@Route
@Composable
fun HomePlaylists(
    onBuiltInPlaylist: (BuiltInPlaylist) -> Unit,
    onPlaylistClick: (Playlist) -> Unit,
    onPipedPlaylistClick: (Session, PipedPlaylistPreview) -> Unit,
    onSearchClick: () -> Unit
) = with(OrderPreferences) {
    val (colorPalette, typography) = LocalAppearance.current

    var isCreatingANewPlaylist by rememberSaveable { mutableStateOf(false) }

    if (isCreatingANewPlaylist) app.vitune.android.ui.components.themed.NewPlaylistDialog(
        hintText = stringResource(R.string.enter_playlist_name_prompt),
        onDismiss = { isCreatingANewPlaylist = false },
        onAccept = { text, localOnly ->
            isCreatingANewPlaylist = false
            if (localOnly) YouTubeSync.markNextPlaylistLocalOnly(text)
            query {
                val id = Database.insert(Playlist(name = text))
                if (id > 0) YouTubeSync.onPlaylistSongsAdded(id, emptyList())
            }
        }
    )
    var items by persistList<PlaylistPreview>("home/playlists")
    var pipedSessions by persist<Map<PipedSession, List<PipedPlaylistPreview>?>>("home/piped")

    LaunchedEffect(playlistSortBy, playlistSortOrder) {
        Database
            .playlistPreviews(playlistSortBy, playlistSortOrder)
            .collect { items = it.toImmutableList() }
    }

    LaunchedEffect(Unit) {
        Database.pipedSessions().collect { sessions ->
            pipedSessions = sessions.associateWith { session ->
                this@LaunchedEffect.async {
                    Piped.playlist.list(session = session.toApiSession())?.getOrNull()
                }
            }.mapValues { (_, value) -> value.await() }
        }
    }

    LaunchedEffect(AccountPreferences.isLoggedIn) {
        if (AccountPreferences.isLoggedIn) {
            YouTubeSync.syncSectionAsync(null, "playlists")
        }
    }

    val sortOrderIconRotation by animateFloatAsState(
        targetValue = if (playlistSortOrder == SortOrder.Ascending) 0f else 180f,
        animationSpec = tween(durationMillis = 400, easing = LinearEasing),
        label = ""
    )

    val lazyGridState = rememberLazyGridState()

    val builtInPlaylists by BuiltInPlaylistScreen.shownPlaylistsAsState()
    val isSyncing by YouTubeSync.isSyncing.collectAsState()
    val context = androidx.compose.ui.platform.LocalContext.current
    val layoutDirection = LocalLayoutDirection.current
    val baseContentPadding = LocalPlayerAwareWindowInsets.current
        .only(WindowInsetsSides.Vertical + WindowInsetsSides.End)
        .asPaddingValues()
        .withFabClearanceClippedToNavBar()
    val gridSidePadding = if (UIStatePreferences.playlistsAsGrid) 12.dp else 0.dp
    val gridContentPadding = PaddingValues(
        start = baseContentPadding.calculateStartPadding(layoutDirection) + gridSidePadding,
        end = baseContentPadding.calculateEndPadding(layoutDirection) + gridSidePadding,
        top = baseContentPadding.calculateTopPadding(),
        bottom = baseContentPadding.calculateBottomPadding()
    )

    app.vitune.android.ui.components.themed.PullToRefreshContainer(
        isRefreshing = isSyncing,
        onRefresh = {
            if (AccountPreferences.isLoggedIn) {
                YouTubeSync.syncSectionAsync(context, "playlists", showToast = true, force = true)
            }
        }
    ) {
        LazyVerticalGrid(
            state = lazyGridState,
            columns = if (UIStatePreferences.playlistsAsGrid)
                GridCells.Adaptive(Dimensions.thumbnails.playlist + 16.dp)
            else GridCells.Fixed(1),
            contentPadding = gridContentPadding,
            horizontalArrangement = Arrangement.Start,
            verticalArrangement = Arrangement.Top,
            modifier = Modifier
                .fillMaxSize()
                .background(colorPalette.background0)
                .navigationBarsPadding()
        ) {
            item(key = "header", contentType = 0, span = { GridItemSpan(maxLineSpan) }) {
                Header(
                    title = stringResource(R.string.playlists),
                    horizontalPadding = if (UIStatePreferences.playlistsAsGrid) 4.dp else 16.dp
                ) {
                    if (LocalHeaderActionsWidth.current < 360.dp) {
                        HeaderIconButton(
                            icon = R.drawable.add,
                            color = colorPalette.accent,
                            active = true,
                            tooltip = stringResource(R.string.new_playlist),
                            onClick = { isCreatingANewPlaylist = true }
                        )
                    } else {
                        SecondaryTextButton(
                            text = stringResource(R.string.new_playlist),
                            onClick = { isCreatingANewPlaylist = true }
                        )
                    }

                    Spacer(modifier = Modifier.weight(1f))

                    HeaderIconButton(
                        icon = if (UIStatePreferences.playlistsAsGrid) R.drawable.grid else R.drawable.list,
                        color = colorPalette.text,
                        tooltip = if (UIStatePreferences.playlistsAsGrid) "List view" else "Grid view",
                        onClick = {
                            UIStatePreferences.playlistsAsGrid = !UIStatePreferences.playlistsAsGrid
                        }
                    )

                    HeaderIconButtonGroup {
                        HeaderIconButton(
                            icon = R.drawable.medical,
                            enabled = playlistSortBy == PlaylistSortBy.SongCount,
                            onClick = { playlistSortBy = PlaylistSortBy.SongCount },
                            tooltip = "Sort by song count",
                            shape = segmentedHeaderIconShape(0, 3, checked = playlistSortBy == PlaylistSortBy.SongCount)
                        )

                        HeaderIconButton(
                            icon = R.drawable.text,
                            enabled = playlistSortBy == PlaylistSortBy.Name,
                            onClick = { playlistSortBy = PlaylistSortBy.Name },
                            tooltip = "Sort by name",
                            shape = segmentedHeaderIconShape(1, 3, checked = playlistSortBy == PlaylistSortBy.Name)
                        )

                        HeaderIconButton(
                            icon = R.drawable.time,
                            enabled = playlistSortBy == PlaylistSortBy.DateAdded,
                            onClick = { playlistSortBy = PlaylistSortBy.DateAdded },
                            tooltip = "Sort by date added",
                            shape = segmentedHeaderIconShape(2, 3, checked = playlistSortBy == PlaylistSortBy.DateAdded)
                        )
                    }

                    HeaderIconButton(
                        icon = R.drawable.arrow_up,
                        color = colorPalette.text,
                        tooltip = if (playlistSortOrder == SortOrder.Ascending) "Ascending" else "Descending",
                        onClick = { playlistSortOrder = !playlistSortOrder },
                        iconModifier = Modifier.graphicsLayer { rotationZ = sortOrderIconRotation }
                    )
                }
            }

            // TODO: clean up (also in BuiltInPlaylistScreen): icon etc. could live in BuiltInPlaylist (cleans up duplicate code mess)

            if (BuiltInPlaylist.Favorites in builtInPlaylists) item(key = "favorites") {
                PlaylistItem(
                    icon = R.drawable.heart,
                    colorTint = colorPalette.red,
                    name = stringResource(R.string.favorites),
                    songCount = null,
                    thumbnailSize = Dimensions.thumbnails.playlist,
                    alternative = UIStatePreferences.playlistsAsGrid,
                    alternativePadding = 8.dp,
                    modifier = Modifier
                        .animateItem()
                        .clickable { onBuiltInPlaylist(BuiltInPlaylist.Favorites) }
                )
            }

            if (BuiltInPlaylist.Offline in builtInPlaylists) item(key = "offline") {
                PlaylistItem(
                    icon = R.drawable.airplane,
                    colorTint = colorPalette.blue,
                    name = stringResource(R.string.offline),
                    songCount = null,
                    thumbnailSize = Dimensions.thumbnails.playlist,
                    alternative = UIStatePreferences.playlistsAsGrid,
                    alternativePadding = 8.dp,
                    modifier = Modifier
                        .animateItem()
                        .clickable { onBuiltInPlaylist(BuiltInPlaylist.Offline) }
                )
            }

            if (BuiltInPlaylist.Top in builtInPlaylists) item(key = "top") {
                PlaylistItem(
                    icon = R.drawable.trending,
                    colorTint = colorPalette.red,
                    name = stringResource(
                        R.string.format_my_top_playlist,
                        DataPreferences.topListLength
                    ),
                    songCount = null,
                    thumbnailSize = Dimensions.thumbnails.playlist,
                    alternative = UIStatePreferences.playlistsAsGrid,
                    alternativePadding = 8.dp,
                    modifier = Modifier
                        .animateItem()
                        .clickable { onBuiltInPlaylist(BuiltInPlaylist.Top) }
                )
            }

            if (BuiltInPlaylist.History in builtInPlaylists) item(key = "history") {
                PlaylistItem(
                    icon = R.drawable.history,
                    colorTint = colorPalette.textDisabled,
                    name = stringResource(R.string.history),
                    songCount = null,
                    thumbnailSize = Dimensions.thumbnails.playlist,
                    alternative = UIStatePreferences.playlistsAsGrid,
                    alternativePadding = 8.dp,
                    modifier = Modifier
                        .animateItem()
                        .clickable { onBuiltInPlaylist(BuiltInPlaylist.History) }
                )
            }

            val hasPipedPlaylists = pipedSessions?.values?.any { !it.isNullOrEmpty() } == true
            if (builtInPlaylists.isEmpty() && items.isEmpty() && !hasPipedPlaylists) item(
                key = "empty",
                span = { GridItemSpan(maxLineSpan) }
            ) {
                BasicText(
                    text = stringResource(R.string.no_playlists_yet),
                    style = typography.xs.secondary.center,
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 48.dp)
                )
            }

            items(
                items = items,
                key = { it.playlist.id }
            ) { playlistPreview ->
                PlaylistItem(
                    playlist = playlistPreview,
                    thumbnailSize = Dimensions.thumbnails.playlist,
                    alternative = UIStatePreferences.playlistsAsGrid,
                    alternativePadding = 8.dp,
                    modifier = Modifier
                        .clickable(onClick = { onPlaylistClick(playlistPreview.playlist) })
                        .animateItem(fadeInSpec = null, fadeOutSpec = null)
                )
            }

            pipedSessions
                ?.ifEmpty { null }
                ?.filter { it.value?.isNotEmpty() == true }
                ?.forEach { [session, playlists] ->
                    item(
                        key = "piped-header-${session.username}",
                        contentType = 0,
                        span = { GridItemSpan(maxLineSpan) }
                    ) {
                        SettingsGroupSpacer()
                        SettingsEntryGroupText(title = session.username)
                    }

                    playlists?.let {
                        items(
                            items = playlists,
                            key = { "piped-${session.username}-${it.id}" }
                        ) { playlist ->
                            PlaylistItem(
                                name = playlist.name,
                                songCount = playlist.videoCount,
                                channelName = null,
                                thumbnailUrl = playlist.thumbnailUrl.toString(),
                                thumbnailSize = Dimensions.thumbnails.playlist,
                                alternative = UIStatePreferences.playlistsAsGrid,
                    alternativePadding = 8.dp,
                                modifier = Modifier
                                    .clickable(onClick = {
                                        onPipedPlaylistClick(
                                            session.toApiSession(),
                                            playlist
                                        )
                                    })
                                    .animateItem(fadeInSpec = null, fadeOutSpec = null)
                            )
                        }
                    }
                }
        }

        FloatingActionsContainerWithScrollToTop(
            lazyGridState = lazyGridState,
            icon = R.drawable.search,
            onClick = onSearchClick
        )
    }
}
