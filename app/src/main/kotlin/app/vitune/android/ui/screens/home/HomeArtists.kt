package app.vitune.android.ui.screens.home

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.vitune.android.Database
import app.vitune.android.LocalPlayerAwareWindowInsets
import app.vitune.android.R
import app.vitune.android.models.Artist
import app.vitune.android.preferences.OrderPreferences
import app.vitune.android.ui.components.themed.FloatingActionsContainerWithScrollToTop
import androidx.compose.foundation.layout.navigationBarsPadding
import app.vitune.android.ui.components.themed.withFabClearanceClippedToNavBar
import app.vitune.android.ui.components.themed.Header
import app.vitune.android.ui.components.themed.HeaderIconButton
import app.vitune.android.ui.components.themed.HeaderIconButtonGroup
import app.vitune.android.ui.components.themed.segmentedHeaderIconShape
import app.vitune.android.ui.items.ArtistItem
import app.vitune.android.ui.screens.Route
import app.vitune.compose.persist.persistList
import app.vitune.core.data.enums.ArtistSortBy
import app.vitune.core.data.enums.SortOrder
import app.vitune.core.ui.Dimensions
import app.vitune.android.utils.center
import app.vitune.android.utils.secondary
import app.vitune.android.utils.semiBold
import app.vitune.core.ui.LocalAppearance
import kotlinx.collections.immutable.toImmutableList

@Route
@Composable
fun HomeArtistList(
    onArtistClick: (Artist) -> Unit,
    onSearchClick: () -> Unit
) = with(OrderPreferences) {
    val (colorPalette, typography) = LocalAppearance.current

    var items by persistList<Artist>("home/artists")

    LaunchedEffect(artistSortBy, artistSortOrder) {
        Database
            .artists(artistSortBy, artistSortOrder)
            .collect { items = it.toImmutableList() }
    }

    val sortOrderIconRotation by animateFloatAsState(
        targetValue = if (artistSortOrder == SortOrder.Ascending) 0f else 180f,
        animationSpec = tween(
            durationMillis = 400,
            easing = LinearEasing
        ),
        label = ""
    )

    val lazyGridState = rememberLazyGridState()

    val isSyncing by app.vitune.android.utils.YouTubeSync.isSyncing.collectAsState()
    LaunchedEffect(Unit) {
        app.vitune.android.utils.YouTubeSync.syncSectionAsync(null, "artists")
    }
    val context = androidx.compose.ui.platform.LocalContext.current

    app.vitune.android.ui.components.themed.PullToRefreshContainer(
        isRefreshing = isSyncing,
        onRefresh = {
            if (app.vitune.android.preferences.AccountPreferences.isLoggedIn) {
                app.vitune.android.utils.YouTubeSync.syncSectionAsync(context, "artists", showToast = true, force = true)
            }
        }
    ) {
        LazyVerticalGrid(
            state = lazyGridState,
            columns = GridCells.Adaptive(Dimensions.thumbnails.song * 2 + Dimensions.items.verticalPadding * 2),
            contentPadding = LocalPlayerAwareWindowInsets.current
                .only(WindowInsetsSides.Vertical + WindowInsetsSides.End)
                .asPaddingValues().withFabClearanceClippedToNavBar(),
            horizontalArrangement = Arrangement.Center,
            modifier = Modifier
                .background(colorPalette.background0)
                .fillMaxSize()
                .navigationBarsPadding()
        ) {
            item(
                key = "header",
                contentType = 0,
                span = { GridItemSpan(maxLineSpan) }
            ) {
                Header(title = stringResource(R.string.artists)) {
                    BasicText(
                        text = pluralStringResource(
                            R.plurals.artist_count_plural,
                            items.size,
                            items.size
                        ),
                        style = typography.xs.secondary.semiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )

                    Spacer(modifier = Modifier.weight(1f))

                    HeaderIconButtonGroup {
                        HeaderIconButton(
                            icon = R.drawable.text,
                            enabled = artistSortBy == ArtistSortBy.Name,
                            onClick = { artistSortBy = ArtistSortBy.Name },
                            tooltip = "Sort by name",
                            shape = segmentedHeaderIconShape(0, 2, checked = artistSortBy == ArtistSortBy.Name)
                        )

                        HeaderIconButton(
                            icon = R.drawable.time,
                            enabled = artistSortBy == ArtistSortBy.DateAdded,
                            onClick = { artistSortBy = ArtistSortBy.DateAdded },
                            tooltip = "Sort by date added",
                            shape = segmentedHeaderIconShape(1, 2, checked = artistSortBy == ArtistSortBy.DateAdded)
                        )
                    }

                    HeaderIconButton(
                        icon = R.drawable.arrow_up,
                        color = colorPalette.text,
                        tooltip = if (artistSortOrder == SortOrder.Ascending) "Ascending" else "Descending",
                        onClick = { artistSortOrder = !artistSortOrder },
                        iconModifier = Modifier.graphicsLayer { rotationZ = sortOrderIconRotation }
                    )
                }
            }

            if (items.isEmpty()) item(
                key = "empty",
                span = { GridItemSpan(maxLineSpan) }
            ) {
                BasicText(
                    text = stringResource(R.string.no_artists_saved),
                    style = typography.xs.secondary.center,
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 48.dp)
                )
            } else items(items = items, key = Artist::id) { artist ->
                ArtistItem(
                    artist = artist,
                    thumbnailSize = Dimensions.thumbnails.song * 2,
                    alternative = true,
                    modifier = Modifier
                        .clickable(enabled = artist.id.isNotBlank(), onClick = { onArtistClick(artist) })
                        .animateItem(fadeInSpec = null, fadeOutSpec = null)
                )
            }
        }

        FloatingActionsContainerWithScrollToTop(
            lazyGridState = lazyGridState,
            icon = R.drawable.search,
            onClick = onSearchClick
        )
    }
}
