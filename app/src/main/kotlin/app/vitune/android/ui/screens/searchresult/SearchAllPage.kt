package app.vitune.android.ui.screens.searchresult

import android.text.format.DateUtils
import android.util.Log
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.vitune.android.LocalPlayerAwareWindowInsets
import app.vitune.android.LocalPlayerServiceBinder
import app.vitune.android.R
import app.vitune.android.ui.components.LocalMenuState
import app.vitune.android.ui.components.ShimmerHost
import app.vitune.android.ui.components.themed.FloatingActionsContainerWithScrollToTop
import app.vitune.android.ui.components.themed.NonQueuedMediaItemMenu
import app.vitune.android.ui.components.themed.TextPlaceholder
import app.vitune.android.ui.components.themed.withFabClearanceClippedToNavBar
import app.vitune.android.ui.items.AlbumItem
import app.vitune.android.ui.items.ArtistItem
import app.vitune.android.ui.items.PlaylistItem
import app.vitune.android.ui.items.SongItem
import app.vitune.android.ui.items.SongItemPlaceholder
import app.vitune.android.ui.items.VideoItem
import app.vitune.android.utils.asMediaItem
import app.vitune.android.utils.center
import app.vitune.android.utils.color
import app.vitune.android.utils.forcePlay
import app.vitune.android.utils.formatArtistEntries
import app.vitune.android.utils.getAppIcon
import app.vitune.android.utils.normalizeDurationText
import app.vitune.android.utils.playOrSuggest
import app.vitune.android.utils.playingSong
import app.vitune.android.utils.secondary
import app.vitune.android.utils.semiBold
import app.vitune.core.ui.Dimensions
import app.vitune.core.ui.LocalAppearance
import app.vitune.core.ui.shimmer
import app.vitune.providers.innertube.Innertube
import app.vitune.providers.innertube.models.NavigationEndpoint
import app.vitune.providers.innertube.models.Thumbnail
import app.vitune.providers.innertube.models.bodies.SearchBody
import app.vitune.providers.innertube.requests.searchPage
import app.vitune.providers.innertube.utils.from
import coil3.compose.AsyncImage
import com.metrolist.innertube.YouTube
import com.metrolist.innertube.models.Album as MetroAlbum
import com.metrolist.innertube.models.AlbumItem as MetroAlbumItem
import com.metrolist.innertube.models.Artist as MetroArtist
import com.metrolist.innertube.models.ArtistItem as MetroArtistItem
import com.metrolist.innertube.models.PlaylistItem as MetroPlaylistItem
import com.metrolist.innertube.models.SongItem as MetroSongItem
import com.metrolist.innertube.models.YTItem as MetroYTItem
import com.metrolist.innertube.pages.SearchSummary
import com.metrolist.innertube.pages.SearchSummaryPage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext

/** Tab indices in [SearchResultScreen]. */
internal const val SEARCH_TAB_ALL = 0
internal const val SEARCH_TAB_SONGS = 1
internal const val SEARCH_TAB_ALBUMS = 2
internal const val SEARCH_TAB_ARTISTS = 3
internal const val SEARCH_TAB_VIDEOS = 4
internal const val SEARCH_TAB_PLAYLISTS = 5

@Composable
fun SearchAllPage(
    query: String,
    header: @Composable (textButton: (@Composable () -> Unit)?) -> Unit,
    onOpenTab: (Int) -> Unit,
    onAlbumClick: (String) -> Unit,
    onArtistClick: (String) -> Unit,
    onPlaylistClick: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val (colorPalette, typography) = LocalAppearance.current
    val binder = LocalPlayerServiceBinder.current
    val menuState = LocalMenuState.current
    val (currentMediaId, playing) = playingSong(binder)
    val lazyListState = rememberLazyListState()

    var summaryPage by remember(query) { mutableStateOf<SearchSummaryPage?>(null) }
    var isLoading by remember(query) { mutableStateOf(true) }
    var failed by remember(query) { mutableStateOf(false) }

    LaunchedEffect(query) {
        isLoading = true
        failed = false
        val page = withContext(Dispatchers.IO) {
            val primary = YouTube.searchSummary(query = query, recordSearchHistory = false)
            val primaryPage = primary.onFailure {
                Log.w("TwiSearch", "YouTube.searchSummary failed for '$query': ${it.message}", it)
            }.getOrNull()

            if (primaryPage != null && primaryPage.summaries.isNotEmpty()) {
                primaryPage
            } else {
                Log.w("TwiSearch", "YouTube.searchSummary empty for '$query'; falling back to Innertube.searchPage")
                fetchFallbackSearchSummary(query)
            }
        }
        summaryPage = page
        failed = page.summaries.isEmpty()
        isLoading = false
    }

    val playSong: (Innertube.SongItem) -> Unit = { song ->
        val mediaItem = song.asMediaItem
        binder?.playOrSuggest(mediaItem) {
            binder?.stopRadio()
            binder?.player?.forcePlay(mediaItem)
            binder?.setupRadio(song.info?.endpoint)
        }
    }

    val playVideo: (Innertube.VideoItem) -> Unit = { video ->
        val mediaItem = video.asMediaItem
        binder?.playOrSuggest(mediaItem) {
            binder?.stopRadio()
            binder?.player?.forcePlay(mediaItem)
            binder?.setupRadio(video.info?.endpoint)
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(colorPalette.background0)
    ) {
        LazyColumn(
            state = lazyListState,
            contentPadding = LocalPlayerAwareWindowInsets.current
                .only(WindowInsetsSides.Vertical + WindowInsetsSides.End)
                .asPaddingValues()
                .withFabClearanceClippedToNavBar(),
            modifier = Modifier
                .fillMaxSize()
                .navigationBarsPadding()
        ) {
            item(key = "header") {
                header(null)
            }

            if (isLoading && summaryPage == null) {
                item(key = "loading") {
                    ShimmerHost(modifier = Modifier.padding(horizontal = 16.dp)) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(104.dp)
                                .padding(vertical = 8.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .background(colorPalette.shimmer)
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        TextPlaceholder()
                        repeat(5) {
                            SongItemPlaceholder(thumbnailSize = Dimensions.thumbnails.song)
                        }
                    }
                }
            } else {
                val summaries = summaryPage?.summaries.orEmpty()
                if (summaries.isEmpty()) {
                    item(key = "empty") {
                        BasicText(
                            text = stringResource(R.string.no_search_results),
                            style = typography.xs.secondary.center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 32.dp)
                        )
                    }
                } else {
                    val firstSummary = summaries.first()
                    val hasTopResult = firstSummary.isTopResultSection()
                    val otherSummaries = if (hasTopResult) summaries.drop(1) else summaries

                    if (hasTopResult && firstSummary.items.isNotEmpty()) {
                        val topItem = firstSummary.items.first()
                        val relatedItems = firstSummary.items.drop(1)

                        item(key = "top_result_header") {
                            SectionHeader(
                                title = firstSummary.title.ifBlank { stringResource(R.string.best_match) },
                                onViewMore = null
                            )
                        }

                        item(key = "top_result_card_${topItem.id}") {
                            BestMatchCard(
                                item = topItem,
                                onPlaySong = playSong,
                                onPlayVideo = playVideo,
                                onAlbumClick = onAlbumClick,
                                onArtistClick = onArtistClick,
                                onPlaylistClick = onPlaylistClick,
                                onShowMenu = { mediaItem ->
                                    menuState.display {
                                        NonQueuedMediaItemMenu(
                                            onDismiss = menuState::hide,
                                            mediaItem = mediaItem
                                        )
                                    }
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 4.dp)
                            )
                        }

                        if (relatedItems.isNotEmpty()) {
                            items(
                                items = relatedItems,
                                key = { "top_rel_${it.id}_${it::class.simpleName}" },
                                contentType = { it::class }
                            ) { ytItem ->
                                SummaryItemRow(
                                    item = ytItem,
                                    currentMediaId = currentMediaId,
                                    playing = playing,
                                    onPlaySong = playSong,
                                    onPlayVideo = playVideo,
                                    onAlbumClick = onAlbumClick,
                                    onArtistClick = onArtistClick,
                                    onPlaylistClick = onPlaylistClick,
                                    onShowMenu = { mediaItem ->
                                        menuState.display {
                                            NonQueuedMediaItemMenu(
                                                onDismiss = menuState::hide,
                                                mediaItem = mediaItem
                                            )
                                        }
                                    }
                                )
                            }
                        }
                    }

                    otherSummaries.forEachIndexed { sectionIndex, summary ->
                        val targetTab = summary.targetTabIndex()
                        item(key = "section_header_${sectionIndex}_${summary.title}") {
                            SectionHeader(
                                title = summary.title,
                                onViewMore = targetTab?.let { tab -> { onOpenTab(tab) } }
                            )
                        }

                        items(
                            items = summary.items,
                            key = { "sec_${sectionIndex}_${it.id}_${it::class.simpleName}" },
                            contentType = { it::class }
                        ) { ytItem ->
                            SummaryItemRow(
                                item = ytItem,
                                currentMediaId = currentMediaId,
                                playing = playing,
                                onPlaySong = playSong,
                                onPlayVideo = playVideo,
                                onAlbumClick = onAlbumClick,
                                onArtistClick = onArtistClick,
                                onPlaylistClick = onPlaylistClick,
                                onShowMenu = { mediaItem ->
                                    menuState.display {
                                        NonQueuedMediaItemMenu(
                                            onDismiss = menuState::hide,
                                            mediaItem = mediaItem
                                        )
                                    }
                                }
                            )
                        }
                    }
                }
            }
        }

        FloatingActionsContainerWithScrollToTop(lazyListState = lazyListState)
    }
}

@Composable
private fun SectionHeader(
    title: String,
    onViewMore: (() -> Unit)?,
    modifier: Modifier = Modifier
) {
    val (colorPalette, typography) = LocalAppearance.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 8.dp, top = 16.dp, bottom = 6.dp)
    ) {
        BasicText(
            text = title,
            style = typography.m.semiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        if (onViewMore != null) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .clip(RoundedCornerShape(16.dp))
                    .clickable(onClick = onViewMore)
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            ) {
                BasicText(
                    text = stringResource(R.string.view_more),
                    style = typography.xs.semiBold.color(colorPalette.accent)
                )
                Spacer(modifier = Modifier.width(2.dp))
                Image(
                    painter = painterResource(getAppIcon(R.drawable.chevron_forward)),
                    contentDescription = null,
                    colorFilter = ColorFilter.tint(colorPalette.accent),
                    modifier = Modifier.size(14.dp)
                )
            }
        }
    }
}

@Composable
private fun BestMatchCard(
    item: MetroYTItem,
    onPlaySong: (Innertube.SongItem) -> Unit,
    onPlayVideo: (Innertube.VideoItem) -> Unit,
    onAlbumClick: (String) -> Unit,
    onArtistClick: (String) -> Unit,
    onPlaylistClick: (String) -> Unit,
    onShowMenu: (androidx.media3.common.MediaItem) -> Unit,
    modifier: Modifier = Modifier
) {
    val (colorPalette, typography) = LocalAppearance.current
    val isArtist = item is MetroArtistItem
    val isVideo = item is MetroSongItem && item.isVideoSong

    val subtitle = remember(item) {
        buildList {
            when (item) {
                is MetroArtistItem -> add("Artist")
                is MetroSongItem -> {
                    add(if (item.isVideoSong) "Video" else "Song")
                    formatArtistEntries(item.artists.map { it.name to !it.id.isNullOrBlank() })
                        ?.let(::add)
                    item.duration?.let { add(normalizeDurationText(DateUtils.formatElapsedTime(it.toLong()))) }
                }
                is MetroAlbumItem -> {
                    add("Album")
                    item.artists
                        ?.let { list -> formatArtistEntries(list.map { it.name to !it.id.isNullOrBlank() }) }
                        ?.let(::add)
                    item.year?.let { add(it.toString()) }
                }
                is MetroPlaylistItem -> {
                    add("Playlist")
                    item.author?.name?.takeIf { it.isNotBlank() }?.let(::add)
                }
                else -> Unit
            }
        }.joinToString(" • ")
    }

    val onClick: () -> Unit = {
        when (item) {
            is MetroSongItem -> {
                if (item.isVideoSong) onPlayVideo(item.toInnertubeVideo())
                else onPlaySong(item.toInnertubeSong())
            }
            is MetroAlbumItem -> onAlbumClick(item.browseId)
            is MetroArtistItem -> onArtistClick(item.id)
            is MetroPlaylistItem -> {
                val browseId = if (item.id.startsWith("VL")) item.id else "VL${item.id}"
                onPlaylistClick(browseId)
            }
            else -> Unit
        }
    }

    val onLongClick: (() -> Unit)? = when (item) {
        is MetroSongItem -> {
            {
                val mediaItem = if (item.isVideoSong) item.toInnertubeVideo().asMediaItem
                else item.toInnertubeSong().asMediaItem
                onShowMenu(mediaItem)
            }
        }
        else -> null
    }

    val cardPadding = 12.dp
    val thumbnailCorner = if (isVideo) 10.dp else 12.dp
    val cardCorner = if (isArtist) 24.dp else thumbnailCorner + cardPadding

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .clip(RoundedCornerShape(cardCorner))
            .background(colorPalette.background1)
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            )
            .padding(cardPadding)
    ) {
        val context = androidx.compose.ui.platform.LocalContext.current
        val density = androidx.compose.ui.platform.LocalDensity.current
        val thumbWidthPx = with(density) { (if (isVideo) 112.dp else 72.dp).roundToPx() }
        val thumbHeightPx = with(density) { (if (isVideo) 63.dp else 72.dp).roundToPx() }
        val thumbRequest = remember(context, item.thumbnail, thumbWidthPx, thumbHeightPx) {
            coil3.request.ImageRequest.Builder(context)
                .data(item.thumbnail)
                .size(thumbWidthPx, thumbHeightPx)
                .build()
        }
        AsyncImage(
            model = thumbRequest,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = when {
                isArtist -> Modifier
                    .size(72.dp)
                    .clip(CircleShape)
                isVideo -> Modifier
                    .width(112.dp)
                    .height(63.dp)
                    .clip(RoundedCornerShape(thumbnailCorner))
                else -> Modifier
                    .size(72.dp)
                    .clip(RoundedCornerShape(thumbnailCorner))
            }
        )

        Spacer(modifier = Modifier.width(14.dp))

        Column(modifier = Modifier.weight(1f)) {
            BasicText(
                text = item.title,
                style = typography.m.semiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            if (subtitle.isNotBlank()) {
                Spacer(modifier = Modifier.height(4.dp))
                BasicText(
                    text = subtitle,
                    style = typography.xs.secondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Spacer(modifier = Modifier.width(12.dp))

        if (item is MetroSongItem) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(colorPalette.accent)
                    .clickable(onClick = onClick)
            ) {
                Image(
                    painter = painterResource(getAppIcon(R.drawable.play)),
                    contentDescription = null,
                    colorFilter = ColorFilter.tint(colorPalette.onAccent),
                    modifier = Modifier.size(20.dp)
                )
            }
        } else {
            Image(
                painter = painterResource(getAppIcon(R.drawable.chevron_forward)),
                contentDescription = null,
                colorFilter = ColorFilter.tint(colorPalette.textSecondary),
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
private fun SummaryItemRow(
    item: MetroYTItem,
    currentMediaId: String?,
    playing: Boolean,
    onPlaySong: (Innertube.SongItem) -> Unit,
    onPlayVideo: (Innertube.VideoItem) -> Unit,
    onAlbumClick: (String) -> Unit,
    onArtistClick: (String) -> Unit,
    onPlaylistClick: (String) -> Unit,
    onShowMenu: (androidx.media3.common.MediaItem) -> Unit
) {
    when (item) {
        is MetroSongItem -> {
            if (item.isVideoSong) {
                val video = remember(item) { item.toInnertubeVideo() }
                VideoItem(
                    video = video,
                    thumbnailWidth = 128.dp,
                    thumbnailHeight = 72.dp,
                    modifier = Modifier
                        .padding(horizontal = 8.dp)
                        .combinedClickable(
                            onClick = { onPlayVideo(video) },
                            onLongClick = { onShowMenu(video.asMediaItem) }
                        )
                )
            } else {
                val song = remember(item) { item.toInnertubeSong() }
                SongItem(
                    song = song,
                    thumbnailSize = Dimensions.thumbnails.song,
                    isPlaying = playing && currentMediaId == song.key,
                    horizontalPadding = 16.dp,
                    modifier = Modifier.combinedClickable(
                        onClick = { onPlaySong(song) },
                        onLongClick = { onShowMenu(song.asMediaItem) }
                    )
                )
            }
        }

        is MetroAlbumItem -> {
            val album = remember(item) { item.toInnertubeAlbum() }
            AlbumItem(
                album = album,
                thumbnailSize = Dimensions.thumbnails.album,
                modifier = Modifier
                    .padding(horizontal = 8.dp)
                    .clickable { onAlbumClick(album.key) }
            )
        }

        is MetroArtistItem -> {
            val artist = remember(item) { item.toInnertubeArtist() }
            ArtistItem(
                artist = artist,
                thumbnailSize = 64.dp,
                modifier = Modifier
                    .padding(horizontal = 8.dp)
                    .clickable { onArtistClick(artist.key) }
            )
        }

        is MetroPlaylistItem -> {
            val playlist = remember(item) { item.toInnertubePlaylist() }
            PlaylistItem(
                playlist = playlist,
                thumbnailSize = Dimensions.thumbnails.playlist,
                modifier = Modifier
                    .padding(horizontal = 8.dp)
                    .clickable { onPlaylistClick(playlist.key) }
            )
        }

        else -> Unit
    }
}

private fun SearchSummary.isTopResultSection(): Boolean {
    val normalized = title.trim().lowercase()
    return normalized == "top result" || normalized == "best match" || normalized == "top results"
}

private fun SearchSummary.targetTabIndex(): Int? {
    val normalized = title.trim().lowercase()
    return when {
        normalized.contains("song") -> SEARCH_TAB_SONGS
        normalized.contains("video") -> SEARCH_TAB_VIDEOS
        normalized.contains("album") -> SEARCH_TAB_ALBUMS
        normalized.contains("artist") -> SEARCH_TAB_ARTISTS
        normalized.contains("playlist") -> SEARCH_TAB_PLAYLISTS
        items.all { it is MetroSongItem && it.isVideoSong } -> SEARCH_TAB_VIDEOS
        items.all { it is MetroSongItem } -> SEARCH_TAB_SONGS
        items.all { it is MetroAlbumItem } -> SEARCH_TAB_ALBUMS
        items.all { it is MetroArtistItem } -> SEARCH_TAB_ARTISTS
        items.all { it is MetroPlaylistItem } -> SEARCH_TAB_PLAYLISTS
        else -> null
    }
}

private fun MetroSongItem.toInnertubeSong() = Innertube.SongItem(
    info = Innertube.Info(
        name = title,
        endpoint = NavigationEndpoint.Endpoint.Watch(videoId = id)
    ),
    authors = artists
        .filter { it.name.isNotBlank() }
        .map { artist ->
            Innertube.Info(
                name = artist.name,
                endpoint = artist.id?.let { NavigationEndpoint.Endpoint.Browse(browseId = it) }
            )
        }
        .takeIf { it.isNotEmpty() },
    album = album?.let { alb ->
        Innertube.Info(
            name = alb.name,
            endpoint = NavigationEndpoint.Endpoint.Browse(browseId = alb.id)
        )
    },
    durationText = duration?.let { normalizeDurationText(DateUtils.formatElapsedTime(it.toLong())) },
    explicit = explicit,
    thumbnail = Thumbnail(url = thumbnail, height = null, width = null)
)

private fun MetroSongItem.toInnertubeVideo() = Innertube.VideoItem(
    info = Innertube.Info(
        name = title,
        endpoint = NavigationEndpoint.Endpoint.Watch(videoId = id)
    ),
    authors = artists
        .filter { it.name.isNotBlank() }
        .map { artist ->
            Innertube.Info(
                name = artist.name,
                endpoint = artist.id?.let { NavigationEndpoint.Endpoint.Browse(browseId = it) }
            )
        }
        .takeIf { it.isNotEmpty() },
    viewsText = null,
    durationText = duration?.let { normalizeDurationText(DateUtils.formatElapsedTime(it.toLong())) },
    thumbnail = Thumbnail(url = thumbnail, height = null, width = null)
)

private fun MetroAlbumItem.toInnertubeAlbum() = Innertube.AlbumItem(
    info = Innertube.Info(
        name = title,
        endpoint = NavigationEndpoint.Endpoint.Browse(browseId = browseId)
    ),
    authors = artists?.map { artist ->
        Innertube.Info(
            name = artist.name,
            endpoint = artist.id?.let { NavigationEndpoint.Endpoint.Browse(browseId = it) }
        )
    },
    year = year?.toString(),
    thumbnail = Thumbnail(url = thumbnail, height = null, width = null)
)

private fun MetroArtistItem.toInnertubeArtist() = Innertube.ArtistItem(
    info = Innertube.Info(
        name = title,
        endpoint = NavigationEndpoint.Endpoint.Browse(browseId = id)
    ),
    subscribersCountText = null,
    thumbnail = thumbnail?.let { Thumbnail(url = it, height = null, width = null) }
)

private fun MetroPlaylistItem.toInnertubePlaylist(): Innertube.PlaylistItem {
    val browseId = if (id.startsWith("VL")) id else "VL$id"
    return Innertube.PlaylistItem(
        info = Innertube.Info(
            name = title,
            endpoint = NavigationEndpoint.Endpoint.Browse(browseId = browseId)
        ),
        channel = author?.let { artist ->
            Innertube.Info(
                name = artist.name,
                endpoint = artist.id?.let { NavigationEndpoint.Endpoint.Browse(browseId = it) }
            )
        },
        songCount = null,
        thumbnail = thumbnail?.let { Thumbnail(url = it, height = null, width = null) }
    )
}

private suspend fun fetchFallbackSearchSummary(query: String): SearchSummaryPage = coroutineScope {
    val songsDeferred = async {
        Innertube.searchPage(
            body = SearchBody(query = query, params = Innertube.SearchFilter.Song.value),
            fromMusicShelfRendererContent = Innertube.SongItem.Companion::from
        )?.getOrNull()?.items.orEmpty().take(5)
    }
    val videosDeferred = async {
        Innertube.searchPage(
            body = SearchBody(query = query, params = Innertube.SearchFilter.Video.value),
            fromMusicShelfRendererContent = Innertube.VideoItem::from
        )?.getOrNull()?.items.orEmpty().take(4)
    }
    val albumsDeferred = async {
        Innertube.searchPage(
            body = SearchBody(query = query, params = Innertube.SearchFilter.Album.value),
            fromMusicShelfRendererContent = Innertube.AlbumItem::from
        )?.getOrNull()?.items.orEmpty().take(4)
    }
    val artistsDeferred = async {
        Innertube.searchPage(
            body = SearchBody(query = query, params = Innertube.SearchFilter.Artist.value),
            fromMusicShelfRendererContent = Innertube.ArtistItem::from
        )?.getOrNull()?.items.orEmpty().take(4)
    }
    val playlistsDeferred = async {
        Innertube.searchPage(
            body = SearchBody(query = query, params = Innertube.SearchFilter.CommunityPlaylist.value),
            fromMusicShelfRendererContent = Innertube.PlaylistItem::from
        )?.getOrNull()?.items.orEmpty().take(4)
    }

    val songs = songsDeferred.await().mapNotNull { it.toMetroSongOrNull() }
    val videos = videosDeferred.await().mapNotNull { it.toMetroVideoOrNull() }
    val albums = albumsDeferred.await().mapNotNull { it.toMetroAlbumOrNull() }
    val artists = artistsDeferred.await().mapNotNull { it.toMetroArtistOrNull() }
    val playlists = playlistsDeferred.await().mapNotNull { it.toMetroPlaylistOrNull() }

    val summaries = buildList {
        val top = songs.firstOrNull() ?: artists.firstOrNull() ?: albums.firstOrNull() ?: videos.firstOrNull() ?: playlists.firstOrNull()
        if (top != null) {
            add(SearchSummary(title = "Top result", items = listOf(top)))
        }
        if (songs.isNotEmpty()) add(SearchSummary(title = "Songs", items = songs))
        if (videos.isNotEmpty()) add(SearchSummary(title = "Videos", items = videos))
        if (albums.isNotEmpty()) add(SearchSummary(title = "Albums", items = albums))
        if (artists.isNotEmpty()) add(SearchSummary(title = "Artists", items = artists))
        if (playlists.isNotEmpty()) add(SearchSummary(title = "Playlists", items = playlists))
    }

    SearchSummaryPage(summaries = summaries)
}

private fun String?.parseDurationSeconds(): Int? {
    if (this.isNullOrBlank()) return null
    val parts = trim().split(":").map { it.toIntOrNull() ?: return null }
    return when (parts.size) {
        2 -> parts[0] * 60 + parts[1]
        3 -> parts[0] * 3600 + parts[1] * 60 + parts[2]
        else -> null
    }
}

private fun Innertube.SongItem.toMetroSongOrNull(): MetroSongItem? {
    val videoId = info?.endpoint?.videoId ?: return null
    val title = info?.name ?: return null
    val thumb = thumbnail?.url ?: return null
    return MetroSongItem(
        id = videoId,
        title = title,
        artists = authors.orEmpty().mapNotNull { author ->
            author.name?.let { MetroArtist(name = it, id = author.endpoint?.browseId) }
        },
        album = album?.let { alb ->
            val albName = alb.name
            val albId = alb.endpoint?.browseId
            if (albName != null && albId != null) MetroAlbum(name = albName, id = albId) else null
        },
        duration = durationText.parseDurationSeconds(),
        thumbnail = thumb,
        explicit = explicit
    )
}

private fun Innertube.VideoItem.toMetroVideoOrNull(): MetroSongItem? {
    val videoId = info?.endpoint?.videoId ?: return null
    val title = info?.name ?: return null
    val thumb = thumbnail?.url ?: return null
    return MetroSongItem(
        id = videoId,
        title = title,
        artists = authors.orEmpty().mapNotNull { author ->
            author.name?.let { MetroArtist(name = it, id = author.endpoint?.browseId) }
        },
        duration = durationText.parseDurationSeconds(),
        musicVideoType = "MUSIC_VIDEO_TYPE_OMV",
        thumbnail = thumb
    )
}

private fun Innertube.AlbumItem.toMetroAlbumOrNull(): MetroAlbumItem? {
    val browseId = info?.endpoint?.browseId ?: return null
    val title = info?.name ?: return null
    val thumb = thumbnail?.url ?: return null
    return MetroAlbumItem(
        browseId = browseId,
        playlistId = "",
        title = title,
        artists = authors?.mapNotNull { author ->
            author.name?.let { MetroArtist(name = it, id = author.endpoint?.browseId) }
        },
        year = year?.toIntOrNull(),
        thumbnail = thumb
    )
}

private fun Innertube.ArtistItem.toMetroArtistOrNull(): MetroArtistItem? {
    val browseId = info?.endpoint?.browseId ?: return null
    val title = info?.name ?: return null
    return MetroArtistItem(
        id = browseId,
        title = title,
        thumbnail = thumbnail?.url,
        shuffleEndpoint = null,
        radioEndpoint = null
    )
}

private fun Innertube.PlaylistItem.toMetroPlaylistOrNull(): MetroPlaylistItem? {
    val browseId = info?.endpoint?.browseId ?: return null
    val title = info?.name ?: return null
    return MetroPlaylistItem(
        id = browseId,
        title = title,
        author = channel?.name?.let { MetroArtist(name = it, id = channel?.endpoint?.browseId) },
        songCountText = songCount?.toString(),
        thumbnail = thumbnail?.url,
        playEndpoint = null,
        shuffleEndpoint = null,
        radioEndpoint = null
    )
}

