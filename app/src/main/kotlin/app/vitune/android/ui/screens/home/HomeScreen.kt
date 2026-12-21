package app.vitune.android.ui.screens.home

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import app.vitune.android.R
import app.vitune.android.models.toUiMood
import app.vitune.android.preferences.UIStatePreferences
import app.vitune.android.ui.components.themed.Scaffold
import app.vitune.android.ui.screens.GlobalRoutes
import app.vitune.android.ui.screens.LocalDismissToHome
import app.vitune.android.ui.screens.Route
import app.vitune.android.ui.screens.albumRoute
import app.vitune.android.ui.screens.artistRoute
import app.vitune.android.ui.screens.builtInPlaylistRoute
import app.vitune.android.ui.screens.builtinplaylist.BuiltInPlaylistScreen
import app.vitune.android.ui.screens.localPlaylistRoute
import app.vitune.android.ui.screens.localplaylist.LocalPlaylistScreen
import app.vitune.android.ui.screens.mood.MoodScreen
import app.vitune.android.ui.screens.mood.MoreAlbumsScreen
import app.vitune.android.ui.screens.mood.MoreMoodsScreen
import app.vitune.android.ui.screens.moodRoute
import app.vitune.android.ui.screens.pipedPlaylistRoute
import app.vitune.android.ui.screens.playlistRoute
import app.vitune.android.ui.screens.searchRoute
import app.vitune.android.ui.screens.settingsRoute
import app.vitune.compose.persist.PersistMapCleanup
import app.vitune.compose.routing.Route0
import app.vitune.compose.routing.RouteHandler

private var didResetLaunchSearchTab = false

private val moreMoodsRoute = Route0("moreMoodsRoute")
private val moreAlbumsRoute = Route0("moreAlbumsRoute")

@Route
@Composable
fun HomeScreen() {
    val saveableStateHolder = rememberSaveableStateHolder()

    PersistMapCleanup("home/")

    RouteHandler {
        CompositionLocalProvider(LocalDismissToHome provides { replace(null) }) {
            GlobalRoutes()

            localPlaylistRoute { playlistId ->
                LocalPlaylistScreen(playlistId = playlistId)
            }

            builtInPlaylistRoute { builtInPlaylist ->
                BuiltInPlaylistScreen(builtInPlaylist = builtInPlaylist)
            }

            moodRoute { mood ->
                MoodScreen(mood = mood)
            }

            moreMoodsRoute {
                MoreMoodsScreen()
            }

            moreAlbumsRoute {
                MoreAlbumsScreen()
            }

            Content {
            if (!didResetLaunchSearchTab) {
                didResetLaunchSearchTab = true
                if (UIStatePreferences.homeScreenTabIndex == 7) {
                    UIStatePreferences.homeScreenTabIndex = 0
                }
            }
            val isTelevision = app.vitune.core.ui.LocalIsTelevision.current
            if (app.vitune.android.preferences.AppearancePreferences.bottomBarMode && !isTelevision) {
                HomeBottomBarLayout(
                    onAlbumClick = { albumRoute(it) },
                    onArtistClick = { artistRoute(it) },
                    onPlaylistClick = { browseId, isYtm ->
                        playlistRoute(p0 = browseId, p1 = null, p2 = null, p3 = isYtm)
                    },
                    onLocalPlaylistClick = { localPlaylistRoute(it) },
                    onBuiltInPlaylist = { builtInPlaylistRoute(it) },
                    onPipedPlaylistClick = { session, playlist ->
                        pipedPlaylistRoute(
                            p0 = session.apiBaseUrl.toString(),
                            p1 = session.token,
                            p2 = playlist.id.toString()
                        )
                    },
                    onMoodClick = { mood -> moodRoute(mood) },
                    onMoreMoodsClick = { moreMoodsRoute() },
                    onMoreAlbumsClick = { moreAlbumsRoute() },
                    onSettingsClick = { settingsRoute() }
                )
                return@Content
            }
            val activeTabIndex = if (!isTelevision && UIStatePreferences.homeScreenTabIndex == 7) {
                0
            } else {
                UIStatePreferences.homeScreenTabIndex
            }
            androidx.activity.compose.BackHandler(
                enabled = app.vitune.android.preferences.AppearancePreferences.backToQuickPicks &&
                    child == null &&
                    !isTelevision &&
                    activeTabIndex != 0
            ) {
                UIStatePreferences.homeScreenTabIndex = 0
            }
            val railTabIndex = if (isTelevision) {
                if (activeTabIndex == 7) 0 else activeTabIndex + 1
            } else {
                activeTabIndex
            }
            var tvSearchQuery by androidx.compose.runtime.saveable.rememberSaveable(
                stateSaver = androidx.compose.ui.text.input.TextFieldValue.Saver
            ) {
                androidx.compose.runtime.mutableStateOf(androidx.compose.ui.text.input.TextFieldValue())
            }

            Scaffold(
                key = "home",
                topIconButtonId = R.drawable.settings,
                onTopIconButtonClick = { settingsRoute() },
                tabIndex = railTabIndex,
                focusRailOnBack = true,
                onTabChange = { pos ->
                    UIStatePreferences.homeScreenTabIndex = if (isTelevision) {
                        if (pos == 0) 7 else pos - 1
                    } else {
                        pos
                    }
                },
                tabColumnContent = {
                    if (isTelevision) {
                        tab(7, R.string.search, R.drawable.search)
                    }
                    tab(0, R.string.quick_picks, R.drawable.sparkles)
                    tab(1, R.string.discover, R.drawable.globe)
                    tab(2, R.string.songs, R.drawable.musical_notes)
                    tab(3, R.string.playlists, R.drawable.playlist)
                    tab(4, R.string.artists, R.drawable.person)
                    tab(5, R.string.albums, R.drawable.disc)
                    tab(6, R.string.local, R.drawable.download)
                }
            ) { currentTabPos ->
                val currentTabIndex = if (isTelevision) {
                    if (currentTabPos == 0) 7 else currentTabPos - 1
                } else {
                    currentTabPos
                }
                saveableStateHolder.SaveableStateProvider(key = currentTabIndex) {
                    val onSearchClick = { searchRoute("") }
                    when (currentTabIndex) {
                        7 -> {
                            val decorationBox: @Composable (@Composable () -> Unit) -> Unit = { innerTextField ->
                                androidx.compose.foundation.layout.Box {
                                    androidx.compose.animation.AnimatedVisibility(
                                        visible = tvSearchQuery.text.isEmpty(),
                                        enter = androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(300)),
                                        exit = androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(300)),
                                        modifier = androidx.compose.ui.Modifier.align(androidx.compose.ui.Alignment.CenterEnd)
                                    ) {
                                        androidx.compose.foundation.text.BasicText(
                                            text = androidx.compose.ui.res.stringResource(R.string.search_placeholder),
                                            maxLines = 1,
                                            style = app.vitune.core.ui.LocalAppearance.current.typography.xxl.let {
                                                it.copy(color = app.vitune.core.ui.LocalAppearance.current.colorPalette.textSecondary)
                                            }
                                        )
                                    }
                                    innerTextField()
                                }
                            }
                            app.vitune.android.ui.screens.search.OnlineSearch(
                                textFieldValue = tvSearchQuery,
                                onTextFieldValueChange = { tvSearchQuery = it },
                                onSearch = { app.vitune.android.ui.screens.searchResultRoute(it) },
                                onViewPlaylist = { playlistRoute(it, null, null, true) },
                                decorationBox = decorationBox,
                                focused = false
                            )
                        }

                        0 -> QuickPicks(
                            onAlbumClick = { albumRoute(it.key) },
                            onArtistClick = { artistRoute(it.key) },
                            onPlaylistClick = {
                                playlistRoute(
                                    p0 = it.key,
                                    p1 = null,
                                    p2 = null,
                                    p3 = it.channel?.name == "YouTube Music"
                                )
                            },
                            onSearchClick = onSearchClick
                        )

                        1 -> HomeDiscovery(
                            onMoodClick = { mood -> moodRoute(mood.toUiMood()) },
                            onNewReleaseAlbumClick = { albumRoute(it) },
                            onSearchClick = onSearchClick,
                            onMoreMoodsClick = { moreMoodsRoute() },
                            onMoreAlbumsClick = { moreAlbumsRoute() },
                            onPlaylistClick = { playlistRoute(it, null, null, true) }
                        )

                        2 -> HomeSongs(
                            onSearchClick = onSearchClick
                        )

                        3 -> HomePlaylists(
                            onBuiltInPlaylist = { builtInPlaylistRoute(it) },
                            onPlaylistClick = { localPlaylistRoute(it.id) },
                            onPipedPlaylistClick = { session, playlist ->
                                pipedPlaylistRoute(
                                    p0 = session.apiBaseUrl.toString(),
                                    p1 = session.token,
                                    p2 = playlist.id.toString()
                                )
                            },
                            onSearchClick = onSearchClick
                        )

                        4 -> HomeArtistList(
                            onArtistClick = { artistRoute(it.id) },
                            onSearchClick = onSearchClick
                        )

                        5 -> HomeAlbums(
                            onAlbumClick = { albumRoute(it.id) },
                            onSearchClick = onSearchClick
                        )

                        6 -> HomeLocalSongs(
                            onSearchClick = onSearchClick
                        )
                    }
                }
            }
        }
    }
}
}

