package app.vitune.android.ui.screens.searchresult

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.vitune.android.LocalPlayerServiceBinder
import app.vitune.android.R
import app.vitune.android.preferences.DataPreferences
import app.vitune.android.preferences.UIStatePreferences
import app.vitune.android.ui.components.LocalMenuState
import app.vitune.android.ui.components.themed.Header
import app.vitune.android.ui.components.themed.NonQueuedMediaItemMenu
import app.vitune.android.ui.components.themed.Scaffold
import app.vitune.android.ui.screens.LocalDismissToHome
import app.vitune.android.ui.items.AlbumItem
import app.vitune.android.ui.items.AlbumItemPlaceholder
import app.vitune.android.ui.items.ArtistItem
import app.vitune.android.ui.items.ArtistItemPlaceholder
import app.vitune.android.ui.items.PlaylistItem
import app.vitune.android.ui.items.PlaylistItemPlaceholder
import app.vitune.android.ui.items.SongItem
import app.vitune.android.ui.items.SongItemPlaceholder
import app.vitune.android.ui.items.VideoItem
import app.vitune.android.ui.items.VideoItemPlaceholder
import app.vitune.android.ui.screens.GlobalRoutes
import app.vitune.android.ui.screens.Route
import app.vitune.android.ui.screens.albumRoute
import app.vitune.android.ui.screens.artistRoute
import app.vitune.android.ui.screens.playlistRoute
import app.vitune.android.utils.asMediaItem
import app.vitune.android.utils.forcePlay
import app.vitune.android.utils.playOrSuggest
import app.vitune.android.utils.playingSong
import app.vitune.compose.persist.LocalPersistMap
import app.vitune.compose.persist.PersistMapCleanup
import app.vitune.compose.routing.RouteHandler
import app.vitune.core.ui.Dimensions
import app.vitune.providers.innertube.Innertube
import app.vitune.providers.innertube.models.bodies.ContinuationBody
import app.vitune.providers.innertube.models.bodies.SearchBody
import app.vitune.providers.innertube.requests.searchPage
import app.vitune.providers.innertube.utils.from

@Route
@Composable
fun SearchResultScreen(query: String, onSearchAgain: () -> Unit) {
    val persistMap = LocalPersistMap.current
    val binder = LocalPlayerServiceBinder.current
    val menuState = LocalMenuState.current

    val saveableStateHolder = rememberSaveableStateHolder()

    PersistMapCleanup(prefix = "searchResults/$query/")

    val [currentMediaId, playing] = playingSong(binder)

    val dismissToHome = LocalDismissToHome.current
    val backToHome = DataPreferences.searchBackToHome
    val hiddenSearchTabs by UIStatePreferences.mutableTabStateOf("searchresult")
    val allTabHidden = SEARCH_TAB_ALL.toString() in hiddenSearchTabs
    val openAllOnSearch = DataPreferences.openAllTabOnSearch && !allTabHidden
    val firstVisibleTab = listOf(
        SEARCH_TAB_ALL,
        SEARCH_TAB_SONGS,
        SEARCH_TAB_ALBUMS,
        SEARCH_TAB_ARTISTS,
        SEARCH_TAB_VIDEOS,
        SEARCH_TAB_PLAYLISTS
    ).firstOrNull { it.toString() !in hiddenSearchTabs } ?: SEARCH_TAB_ALL
    var currentTabIndex by rememberSaveable(query) {
        val savedTab = UIStatePreferences.searchResultScreenTabIndex
        val initialTab = when {
            openAllOnSearch -> SEARCH_TAB_ALL
            savedTab.toString() !in hiddenSearchTabs -> savedTab
            else -> firstVisibleTab
        }
        mutableIntStateOf(initialTab)
    }

    RouteHandler {
        GlobalRoutes()

        BackHandler(enabled = openAllOnSearch && child == null && currentTabIndex != SEARCH_TAB_ALL) {
            currentTabIndex = SEARCH_TAB_ALL
        }

        BackHandler(
            enabled = backToHome && child == null &&
                (!openAllOnSearch || currentTabIndex == SEARCH_TAB_ALL) && dismissToHome != null
        ) {
            dismissToHome?.invoke()
        }

        Content {
            val headerContent: @Composable (textButton: (@Composable () -> Unit)?) -> Unit = {
                Header(
                    title = query,
                    onTitleClick = {
                        persistMap?.clean("searchResults/$query/")
                        onSearchAgain()
                    },
                    modifier = Modifier.pointerInput(Unit) {
                        detectTapGestures {
                            persistMap?.clean("searchResults/$query/")
                            onSearchAgain()
                        }
                    }
                )
            }

            Scaffold(
                backToFirstTab = !openAllOnSearch,
                key = "searchresult",
                topIconButtonId = R.drawable.chevron_back,
                onTopIconButtonClick = {
                    if (openAllOnSearch && currentTabIndex != SEARCH_TAB_ALL) {
                        currentTabIndex = SEARCH_TAB_ALL
                    } else if (backToHome && dismissToHome != null) {
                        dismissToHome()
                    } else {
                        pop()
                    }
                },
                tabIndex = currentTabIndex,
                onTabChange = {
                    currentTabIndex = it
                    UIStatePreferences.searchResultScreenTabIndex = it
                },
                tabColumnContent = {
                    tab(SEARCH_TAB_ALL, R.string.all, R.drawable.sparkles)
                    tab(SEARCH_TAB_SONGS, R.string.songs, R.drawable.musical_notes)
                    tab(SEARCH_TAB_ALBUMS, R.string.albums, R.drawable.disc)
                    tab(SEARCH_TAB_ARTISTS, R.string.artists, R.drawable.person)
                    tab(SEARCH_TAB_VIDEOS, R.string.videos, R.drawable.film)
                    tab(SEARCH_TAB_PLAYLISTS, R.string.playlists, R.drawable.playlist)
                }
            ) { tabIndex ->
                saveableStateHolder.SaveableStateProvider(tabIndex) {
                    when (tabIndex) {
                        SEARCH_TAB_ALL -> SearchAllPage(
                            query = query,
                            header = headerContent,
                            onOpenTab = { currentTabIndex = it },
                            onAlbumClick = { albumRoute(it) },
                            onArtistClick = { artistRoute(it) },
                            onPlaylistClick = { playlistRoute(it, null, null, false) }
                        )

                        SEARCH_TAB_SONGS -> ItemsPage(
                            tag = "searchResults/$query/songs",
                            provider = { continuation ->
                                if (continuation == null) Innertube.searchPage(
                                    body = SearchBody(
                                        query = query,
                                        params = Innertube.SearchFilter.Song.value
                                    ),
                                    fromMusicShelfRendererContent = Innertube.SongItem.Companion::from
                                ) else Innertube.searchPage(
                                    body = ContinuationBody(continuation = continuation),
                                    fromMusicShelfRendererContent = Innertube.SongItem.Companion::from
                                )
                            },
                            emptyItemsText = stringResource(R.string.no_search_results),
                            header = headerContent,
                            itemContent = { song ->
                                SongItem(
                                    song = song,
                                    thumbnailSize = Dimensions.thumbnails.song,
                                    horizontalPadding = 16.dp,
                                    modifier = Modifier.combinedClickable(
                                        onLongClick = {
                                            menuState.display {
                                                NonQueuedMediaItemMenu(
                                                    onDismiss = menuState::hide,
                                                    mediaItem = song.asMediaItem
                                                )
                                            }
                                        },
                                        onClick = {
                                            val mediaItem = song.asMediaItem
                                            binder?.playOrSuggest(mediaItem) {
                                                binder?.stopRadio()
                                                binder?.player?.forcePlay(mediaItem)
                                                binder?.setupRadio(song.info?.endpoint)
                                            }
                                        }
                                    ),
                                    isPlaying = playing && currentMediaId == song.key
                                )
                            },
                            itemPlaceholderContent = {
                                SongItemPlaceholder(
                                    thumbnailSize = Dimensions.thumbnails.song,
                                    horizontalPadding = 16.dp
                                )
                            }
                        )

                        SEARCH_TAB_ALBUMS -> ItemsPage(
                            tag = "searchResults/$query/albums",
                            provider = { continuation ->
                                if (continuation == null) {
                                    Innertube.searchPage(
                                        body = SearchBody(
                                            query = query,
                                            params = Innertube.SearchFilter.Album.value
                                        ),
                                        fromMusicShelfRendererContent = Innertube.AlbumItem::from
                                    )
                                } else {
                                    Innertube.searchPage(
                                        body = ContinuationBody(continuation = continuation),
                                        fromMusicShelfRendererContent = Innertube.AlbumItem::from
                                    )
                                }
                            },
                            emptyItemsText = stringResource(R.string.no_search_results),
                            header = headerContent,
                            itemContent = { album ->
                                AlbumItem(
                                    album = album,
                                    thumbnailSize = Dimensions.thumbnails.album,
                                    modifier = Modifier
                                        .padding(horizontal = 8.dp)
                                        .clickable(onClick = { albumRoute(album.key) })
                                )
                            },
                            itemPlaceholderContent = {
                                AlbumItemPlaceholder(
                                    thumbnailSize = Dimensions.thumbnails.album,
                                    modifier = Modifier.padding(horizontal = 8.dp)
                                )
                            }
                        )

                        SEARCH_TAB_ARTISTS -> ItemsPage(
                            tag = "searchResults/$query/artists",
                            provider = { continuation ->
                                if (continuation == null) {
                                    Innertube.searchPage(
                                        body = SearchBody(
                                            query = query,
                                            params = Innertube.SearchFilter.Artist.value
                                        ),
                                        fromMusicShelfRendererContent = Innertube.ArtistItem::from
                                    )
                                } else {
                                    Innertube.searchPage(
                                        body = ContinuationBody(continuation = continuation),
                                        fromMusicShelfRendererContent = Innertube.ArtistItem::from
                                    )
                                }
                            },
                            emptyItemsText = stringResource(R.string.no_search_results),
                            header = headerContent,
                            itemContent = { artist ->
                                ArtistItem(
                                    artist = artist,
                                    thumbnailSize = 64.dp,
                                    modifier = Modifier
                                        .padding(horizontal = 8.dp)
                                        .clickable(onClick = { artistRoute(artist.key) })
                                )
                            },
                            itemPlaceholderContent = {
                                ArtistItemPlaceholder(
                                    thumbnailSize = 64.dp,
                                    modifier = Modifier.padding(horizontal = 8.dp)
                                )
                            }
                        )

                        SEARCH_TAB_VIDEOS -> ItemsPage(
                            tag = "searchResults/$query/videos",
                            provider = { continuation ->
                                if (continuation == null) Innertube.searchPage(
                                    body = SearchBody(
                                        query = query,
                                        params = Innertube.SearchFilter.Video.value
                                    ),
                                    fromMusicShelfRendererContent = Innertube.VideoItem::from
                                ) else Innertube.searchPage(
                                    body = ContinuationBody(continuation = continuation),
                                    fromMusicShelfRendererContent = Innertube.VideoItem::from
                                )
                            },
                            emptyItemsText = stringResource(R.string.no_search_results),
                            header = headerContent,
                            itemContent = { video ->
                                VideoItem(
                                    video = video,
                                    thumbnailWidth = 128.dp,
                                    thumbnailHeight = 72.dp,
                                    modifier = Modifier
                                        .padding(horizontal = 8.dp)
                                        .combinedClickable(
                                            onLongClick = {
                                                menuState.display {
                                                    NonQueuedMediaItemMenu(
                                                        mediaItem = video.asMediaItem,
                                                        onDismiss = menuState::hide
                                                    )
                                                }
                                            },
                                            onClick = {
                                                val mediaItem = video.asMediaItem
                                                binder?.playOrSuggest(mediaItem) {
                                                    binder?.stopRadio()
                                                    binder?.player?.forcePlay(mediaItem)
                                                    binder?.setupRadio(video.info?.endpoint)
                                                }
                                            }
                                        )
                                )
                            },
                            itemPlaceholderContent = {
                                VideoItemPlaceholder(
                                    thumbnailWidth = 128.dp,
                                    thumbnailHeight = 72.dp,
                                    modifier = Modifier.padding(horizontal = 8.dp)
                                )
                            }
                        )

                        SEARCH_TAB_PLAYLISTS -> ItemsPage(
                            tag = "searchResults/$query/playlists",
                            provider = { continuation ->
                                if (continuation == null) Innertube.searchPage(
                                    body = SearchBody(
                                        query = query,
                                        params = Innertube.SearchFilter.CommunityPlaylist.value
                                    ),
                                    fromMusicShelfRendererContent = Innertube.PlaylistItem::from
                                ) else Innertube.searchPage(
                                    body = ContinuationBody(continuation = continuation),
                                    fromMusicShelfRendererContent = Innertube.PlaylistItem::from
                                )
                            },
                            emptyItemsText = stringResource(R.string.no_search_results),
                            header = headerContent,
                            itemContent = { playlist ->
                                PlaylistItem(
                                    playlist = playlist,
                                    thumbnailSize = Dimensions.thumbnails.playlist,
                                    modifier = Modifier
                                        .padding(horizontal = 8.dp)
                                        .clickable {
                                            playlistRoute(playlist.key, null, null, false)
                                        }
                                )
                            },
                            itemPlaceholderContent = {
                                PlaylistItemPlaceholder(
                                    thumbnailSize = Dimensions.thumbnails.playlist,
                                    modifier = Modifier.padding(horizontal = 8.dp)
                                )
                            }
                        )
                    }
                }
            }
        }
    }
}
