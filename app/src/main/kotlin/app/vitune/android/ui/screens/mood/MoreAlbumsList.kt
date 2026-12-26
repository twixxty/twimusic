package app.vitune.android.ui.screens.mood

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import app.vitune.android.LocalPlayerAwareWindowInsets
import app.vitune.android.R
import app.vitune.android.ui.components.ShimmerHost
import app.vitune.android.ui.components.themed.Header
import app.vitune.android.ui.components.themed.HeaderPlaceholder
import app.vitune.android.ui.items.AlbumItem
import app.vitune.android.ui.items.AlbumItemPlaceholder
import app.vitune.compose.persist.persist
import app.vitune.core.ui.Dimensions
import app.vitune.android.utils.center
import app.vitune.android.utils.secondary
import app.vitune.core.ui.LocalAppearance
import app.vitune.providers.innertube.Innertube
import app.vitune.providers.innertube.models.bodies.BrowseBody
import app.vitune.providers.innertube.requests.BrowseResult
import app.vitune.providers.innertube.requests.browse
import com.valentinilk.shimmer.shimmer
import kotlinx.collections.immutable.toImmutableList
import androidx.compose.ui.unit.dp

private const val DEFAULT_BROWSE_ID = "FEmusic_new_releases_albums"

@Composable
fun MoreAlbumsList(
    onAlbumClick: (browseId: String) -> Unit,
    modifier: Modifier = Modifier
) {
    val (colorPalette, typography) = LocalAppearance.current
    val windowInsets = LocalPlayerAwareWindowInsets.current

    val endPaddingValues = windowInsets.only(WindowInsetsSides.End).asPaddingValues()

    var albumsPage by persist<BrowseResult>(tag = "more_albums/list")
    var refreshNonce by remember { mutableStateOf(0) }
    var isRefreshing by remember { mutableStateOf(false) }
    val data by remember {
        derivedStateOf {
            albumsPage
                ?.items
                ?.firstOrNull()
                ?.items
                ?.filterIsInstance<Innertube.AlbumItem>()
                ?.toImmutableList()
        }
    }

    LaunchedEffect(refreshNonce) {
        val forceRefresh = refreshNonce > 0
        if (!forceRefresh && albumsPage != null) return@LaunchedEffect
        if (forceRefresh) isRefreshing = true
        try {
            val fresh = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                Innertube
                    .browse(BrowseBody(browseId = DEFAULT_BROWSE_ID))
                    ?.also { it.exceptionOrNull()?.printStackTrace() }
                    ?.getOrNull()
            }
            if (fresh != null || albumsPage == null) {
                albumsPage = fresh
            }
        } finally {
            isRefreshing = false
        }
    }

    app.vitune.android.ui.components.themed.PullToRefreshContainer(
        isRefreshing = isRefreshing,
        onRefresh = { if (!isRefreshing) refreshNonce++ },
        modifier = modifier.fillMaxSize()
    ) {
        LazyVerticalGrid(
            columns = GridCells.Adaptive(Dimensions.thumbnails.album + Dimensions.items.horizontalPadding),
            contentPadding = windowInsets
                .only(WindowInsetsSides.Vertical + WindowInsetsSides.End)
                .asPaddingValues(),
            modifier = Modifier
                .background(colorPalette.background0)
                .fillMaxSize()
        ) {
        item(
            key = "header",
            contentType = 0,
            span = { GridItemSpan(maxLineSpan) }
        ) {
            if (albumsPage == null) HeaderPlaceholder(modifier = Modifier.shimmer())
            else Header(
                title = stringResource(R.string.new_released_albums),
                modifier = Modifier.padding(endPaddingValues)
            )
        }

        data?.let { page ->
            if (page.isEmpty()) item(
                key = "empty",
                span = { GridItemSpan(maxLineSpan) }
            ) {
                BasicText(
                    text = stringResource(R.string.no_new_release_albums),
                    style = typography.xs.secondary.center,
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 48.dp)
                )
            } else itemsIndexed(
                items = page,
                key = { i, item -> "item:$i,${item.key}" }
            ) { _, album ->
                BoxWithConstraints {
                    AlbumItem(
                        album = album,
                        thumbnailSize = maxWidth - Dimensions.items.horizontalPadding * 2,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                onAlbumClick(album.key)
                            },
                        alternative = true
                    )
                }
            }
        }

        if (albumsPage == null) item(
            key = "loading",
            contentType = 0,
            span = { GridItemSpan(maxLineSpan) }
        ) {
            ShimmerHost(modifier = Modifier.fillMaxWidth()) {
                repeat(16) {
                    AlbumItemPlaceholder(thumbnailSize = Dimensions.thumbnails.album)
                }
            }
        }
        }
    }
}
