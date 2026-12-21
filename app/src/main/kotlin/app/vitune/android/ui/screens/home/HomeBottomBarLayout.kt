package app.vitune.android.ui.screens.home

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedContentTransitionScope.SlideDirection.Companion.Left
import androidx.compose.animation.AnimatedContentTransitionScope.SlideDirection.Companion.Right
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import app.vitune.android.LocalPlayerAwareWindowInsets
import app.vitune.android.R
import app.vitune.android.models.toUiMood
import app.vitune.android.preferences.AppearancePreferences
import app.vitune.android.ui.screens.search.OnlineSearch
import app.vitune.android.ui.screens.searchresult.SearchResultScreen
import androidx.compose.foundation.layout.add
import app.vitune.android.utils.color
import app.vitune.android.utils.getAppIcon
import app.vitune.android.utils.medium
import app.vitune.android.utils.semiBold
import app.vitune.core.ui.LocalAppearance

private const val BOTTOM_TAB_HOME = 0
private const val BOTTOM_TAB_LIBRARY = 1
private const val BOTTOM_TAB_SEARCH = 2

private val BottomNavHeight = 56.dp
private val BottomNavClearance = 78.dp

@Composable
internal fun HomeBottomBarLayout(
    onAlbumClick: (String) -> Unit,
    onArtistClick: (String) -> Unit,
    onPlaylistClick: (browseId: String, isYouTubeMusic: Boolean) -> Unit,
    onLocalPlaylistClick: (Long) -> Unit,
    onBuiltInPlaylist: (app.vitune.core.data.enums.BuiltInPlaylist) -> Unit,
    onPipedPlaylistClick: (app.vitune.providers.piped.models.Session, app.vitune.providers.piped.models.PlaylistPreview) -> Unit,
    onMoodClick: (app.vitune.android.models.Mood) -> Unit,
    onMoreMoodsClick: () -> Unit,
    onMoreAlbumsClick: () -> Unit,
    onSettingsClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val (colorPalette, typography) = LocalAppearance.current
    val saveableStateHolder = rememberSaveableStateHolder()

    var activeTab by rememberSaveable { mutableIntStateOf(BOTTOM_TAB_HOME) }
    var librarySubTab by rememberSaveable { mutableIntStateOf(0) }
    var searchQuery by rememberSaveable(stateSaver = TextFieldValue.Saver) {
        mutableStateOf(TextFieldValue())
    }
    var submittedQuery by rememberSaveable { mutableStateOf<String?>(null) }

    val openSearchTabCleared: () -> Unit = {
        submittedQuery = null
        searchQuery = TextFieldValue()
        activeTab = BOTTOM_TAB_SEARCH
    }

    val onSearchButtonClick: () -> Unit = {
        if (activeTab == BOTTOM_TAB_SEARCH && submittedQuery != null) {
            // Re-tapping Search while viewing results opens the Search page with a cleared field.
            submittedQuery = null
            searchQuery = TextFieldValue()
        } else {
            // Switching back to Search preserves the last search/results if not backed out of.
            activeTab = BOTTOM_TAB_SEARCH
        }
    }

    BackHandler(enabled = activeTab == BOTTOM_TAB_SEARCH) {
        if (submittedQuery != null) {
            submittedQuery = null
        } else {
            activeTab = BOTTOM_TAB_HOME
        }
    }

    BackHandler(enabled = activeTab == BOTTOM_TAB_LIBRARY && AppearancePreferences.backToQuickPicks) {
        activeTab = BOTTOM_TAB_HOME
    }

    val baseInsets = LocalPlayerAwareWindowInsets.current
    val contentInsets = remember(baseInsets) {
        baseInsets.add(androidx.compose.foundation.layout.WindowInsets(bottom = BottomNavClearance))
    }
    val bottomInsetPadding = baseInsets
        .only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal)
        .asPaddingValues()

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(colorPalette.background0)
    ) {
        CompositionLocalProvider(LocalPlayerAwareWindowInsets provides contentInsets) {
            AnimatedContent(
                targetState = activeTab,
                transitionSpec = {
                    val direction = if (targetState > initialState) Left else Right
                    val spec = spring(
                        dampingRatio = 0.9f,
                        stiffness = Spring.StiffnessLow,
                        visibilityThreshold = IntOffset.VisibilityThreshold
                    )
                    ContentTransform(
                        targetContentEnter = slideIntoContainer(direction, spec),
                        initialContentExit = slideOutOfContainer(direction, spec),
                        sizeTransform = null
                    )
                },
                label = "homeBottomBarTab",
                modifier = Modifier.fillMaxSize()
            ) { tab ->
                saveableStateHolder.SaveableStateProvider(key = "bottom_tab_$tab") {
                    when (tab) {
                        BOTTOM_TAB_HOME -> {
                            Box(modifier = Modifier.fillMaxSize()) {
                                QuickPicks(
                                    onAlbumClick = { onAlbumClick(it.key) },
                                    onArtistClick = { onArtistClick(it.key) },
                                    onPlaylistClick = {
                                        onPlaylistClick(it.key, it.channel?.name == "YouTube Music")
                                    },
                                    onSearchClick = openSearchTabCleared,
                                    showSearchFab = false,
                                    bottomContent = {
                                        HomeDiscovery(
                                            onMoodClick = { mood -> onMoodClick(mood.toUiMood()) },
                                            onNewReleaseAlbumClick = onAlbumClick,
                                            onSearchClick = openSearchTabCleared,
                                            onMoreMoodsClick = onMoreMoodsClick,
                                            onMoreAlbumsClick = onMoreAlbumsClick,
                                            onPlaylistClick = { onPlaylistClick(it, true) },
                                            embedded = true
                                        )
                                    }
                                )

                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(
                                            top = baseInsets
                                                .only(WindowInsetsSides.Top)
                                                .asPaddingValues()
                                                .calculateTopPadding() + 10.dp,
                                            end = 16.dp
                                        )
                                        .size(40.dp)
                                        .clip(CircleShape)
                                        .background(colorPalette.background1.copy(alpha = 0.88f))
                                        .clickable(
                                            interactionSource = remember { MutableInteractionSource() },
                                            indication = ripple(),
                                            onClick = onSettingsClick
                                        )
                                ) {
                                    Image(
                                        painter = painterResource(getAppIcon(R.drawable.settings)),
                                        contentDescription = stringResource(R.string.settings),
                                        colorFilter = ColorFilter.tint(colorPalette.text),
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }

                        BOTTOM_TAB_LIBRARY -> {
                            Column(modifier = Modifier.fillMaxSize()) {
                                val topPad = baseInsets
                                    .only(WindowInsetsSides.Top)
                                    .asPaddingValues()
                                    .calculateTopPadding()

                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(top = topPad + 10.dp, start = 16.dp, end = 16.dp, bottom = 6.dp)
                                ) {
                                    BasicText(
                                        text = stringResource(R.string.library),
                                        style = typography.xl.semiBold,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier
                                            .size(38.dp)
                                            .clip(CircleShape)
                                            .background(colorPalette.background1)
                                            .clickable(
                                                interactionSource = remember { MutableInteractionSource() },
                                                indication = ripple(),
                                                onClick = onSettingsClick
                                            )
                                    ) {
                                        Image(
                                            painter = painterResource(getAppIcon(R.drawable.settings)),
                                            contentDescription = stringResource(R.string.settings),
                                            colorFilter = ColorFilter.tint(colorPalette.text),
                                            modifier = Modifier.size(19.dp)
                                        )
                                    }
                                }

                                val chips = remember {
                                    listOf(
                                        R.string.songs,
                                        R.string.playlists,
                                        R.string.artists,
                                        R.string.albums,
                                        R.string.local
                                    )
                                }
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState())
                                        .padding(horizontal = 16.dp, vertical = 6.dp)
                                ) {
                                    chips.forEachIndexed { index, labelRes ->
                                        val selected = librarySubTab == index
                                        val bg by animateColorAsState(
                                            targetValue = if (selected) colorPalette.accent else colorPalette.background1,
                                            label = "libChipBg"
                                        )
                                        val fg by animateColorAsState(
                                            targetValue = if (selected) colorPalette.onAccent else colorPalette.text,
                                            label = "libChipFg"
                                        )
                                        Box(
                                            modifier = Modifier
                                                .clip(CircleShape)
                                                .background(bg)
                                                .clickable { librarySubTab = index }
                                                .padding(horizontal = 14.dp, vertical = 8.dp)
                                        ) {
                                            BasicText(
                                                text = stringResource(labelRes),
                                                style = typography.xs.semiBold.color(fg),
                                                maxLines = 1
                                            )
                                        }
                                    }
                                }

                                Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                                    CompositionLocalProvider(LocalPlayerAwareWindowInsets provides contentInsets) {
                                        saveableStateHolder.SaveableStateProvider(key = "library_sub_$librarySubTab") {
                                            when (librarySubTab) {
                                                0 -> HomeSongs(onSearchClick = openSearchTabCleared)
                                                1 -> HomePlaylists(
                                                    onBuiltInPlaylist = onBuiltInPlaylist,
                                                    onPlaylistClick = { onLocalPlaylistClick(it.id) },
                                                    onPipedPlaylistClick = onPipedPlaylistClick,
                                                    onSearchClick = openSearchTabCleared
                                                )
                                                2 -> HomeArtistList(
                                                    onArtistClick = { onArtistClick(it.id) },
                                                    onSearchClick = openSearchTabCleared
                                                )
                                                3 -> HomeAlbums(
                                                    onAlbumClick = { onAlbumClick(it.id) },
                                                    onSearchClick = openSearchTabCleared
                                                )
                                                4 -> HomeLocalSongs(onSearchClick = openSearchTabCleared)
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        BOTTOM_TAB_SEARCH -> {
                            val activeQuery = submittedQuery
                            if (activeQuery != null) {
                                SearchResultScreen(
                                    query = activeQuery,
                                    onSearchAgain = {
                                        submittedQuery = null
                                        searchQuery = TextFieldValue()
                                    }
                                )
                            } else {
                                val decorationBox: @Composable (@Composable () -> Unit) -> Unit = { innerTextField ->
                                    Box {
                                        AnimatedVisibility(
                                            visible = searchQuery.text.isEmpty(),
                                            enter = fadeIn(tween(220)),
                                            exit = fadeOut(tween(180)),
                                            modifier = Modifier.align(Alignment.CenterStart)
                                        ) {
                                            BasicText(
                                                text = stringResource(R.string.search_placeholder),
                                                maxLines = 1,
                                                style = typography.xl.copy(color = colorPalette.textSecondary)
                                            )
                                        }
                                        innerTextField()
                                    }
                                }
                                OnlineSearch(
                                    textFieldValue = searchQuery,
                                    onTextFieldValueChange = { searchQuery = it },
                                    onSearch = { query ->
                                        if (query.isNotBlank()) {
                                            submittedQuery = query
                                        }
                                    },
                                    onViewPlaylist = { onPlaylistClick(it, true) },
                                    decorationBox = decorationBox,
                                    focused = true
                                )
                            }
                        }
                    }
                }
            }
        }

        // Bottom Metrolist-style navigation bar: two-tab pill bar (Home / Library) + morphing Search button.
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(bottomInsetPadding)
                .padding(horizontal = 16.dp, vertical = 10.dp)
                .zIndex(20f)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier
                    .weight(1f)
                    .height(BottomNavHeight)
                    .clip(CircleShape)
                    .background(colorPalette.background1.copy(alpha = 0.94f))
                    .padding(4.dp)
            ) {
                BottomNavPillItem(
                    label = stringResource(R.string.home),
                    iconRes = R.drawable.sparkles,
                    selected = activeTab == BOTTOM_TAB_HOME,
                    onClick = { activeTab = BOTTOM_TAB_HOME },
                    modifier = Modifier.weight(1f)
                )
                BottomNavPillItem(
                    label = stringResource(R.string.library),
                    iconRes = R.drawable.library,
                    selected = activeTab == BOTTOM_TAB_LIBRARY,
                    onClick = { activeTab = BOTTOM_TAB_LIBRARY },
                    modifier = Modifier.weight(1f)
                )
            }

            val searchActive = activeTab == BOTTOM_TAB_SEARCH
            val searchCorner by animateDpAsState(
                targetValue = if (searchActive) 16.dp else (BottomNavHeight / 2),
                animationSpec = spring(dampingRatio = 0.78f, stiffness = 380f),
                label = "bottomSearchShape"
            )
            val searchBg by animateColorAsState(
                targetValue = if (searchActive) colorPalette.accent else colorPalette.background1.copy(alpha = 0.94f),
                label = "bottomSearchBg"
            )
            val searchTint by animateColorAsState(
                targetValue = if (searchActive) colorPalette.onAccent else colorPalette.text,
                label = "bottomSearchTint"
            )

            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(BottomNavHeight)
                    .clip(RoundedCornerShape(searchCorner))
                    .background(searchBg)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = ripple(),
                        onClick = onSearchButtonClick
                    )
            ) {
                Image(
                    painter = painterResource(getAppIcon(R.drawable.search)),
                    contentDescription = stringResource(R.string.search),
                    colorFilter = ColorFilter.tint(searchTint),
                    modifier = Modifier.size(22.dp)
                )
            }
        }
    }
}

@Composable
private fun BottomNavPillItem(
    label: String,
    iconRes: Int,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val (colorPalette, typography) = LocalAppearance.current
    val pillBg by animateColorAsState(
        targetValue = if (selected) colorPalette.accent.copy(alpha = 0.20f) else Color.Transparent,
        label = "navPillBg"
    )
    val contentColor by animateColorAsState(
        targetValue = if (selected) colorPalette.accent else colorPalette.text.copy(alpha = 0.72f),
        label = "navPillFg"
    )

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
        modifier = modifier
            .fillMaxHeight()
            .clip(CircleShape)
            .background(pillBg)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = ripple(),
                onClick = onClick
            )
            .padding(horizontal = 12.dp)
    ) {
        Image(
            painter = painterResource(getAppIcon(iconRes)),
            contentDescription = label,
            colorFilter = ColorFilter.tint(contentColor),
            modifier = Modifier.size(19.dp)
        )
        Spacer(modifier = Modifier.width(8.dp))
        BasicText(
            text = label,
            style = if (selected) typography.xs.semiBold.color(contentColor)
            else typography.xs.medium.color(contentColor),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
