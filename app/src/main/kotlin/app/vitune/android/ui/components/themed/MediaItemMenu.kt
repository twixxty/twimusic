package app.vitune.android.ui.components.themed

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedContentTransitionScope.SlideDirection.Companion.Left
import androidx.compose.animation.AnimatedContentTransitionScope.SlideDirection.Companion.Right
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandIn
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import coil3.compose.AsyncImage
import app.vitune.android.ui.theme.LocalIsExpressiveCards
import app.vitune.android.utils.secondary
import app.vitune.android.utils.thumbnail
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.media3.common.MediaItem
import app.vitune.android.Database
import app.vitune.android.LocalPlayerServiceBinder
import app.vitune.android.R
import app.vitune.android.models.Info
import app.vitune.android.models.Playlist
import app.vitune.android.models.Song
import app.vitune.android.models.SongPlaylistMap
import app.vitune.android.preferences.PlayerPreferences
import app.vitune.android.query
import app.vitune.android.utils.getAppIcon
import android.widget.Toast
import app.vitune.android.service.PrecacheService
import app.vitune.android.service.isLocal
import app.vitune.android.service.toTrackInfo
import app.vitune.android.transaction
import app.vitune.android.ui.items.SongItem
import app.vitune.android.ui.screens.albumRoute
import app.vitune.android.ui.screens.artistRoute
import app.vitune.android.ui.screens.home.HideSongDialog
import app.vitune.android.utils.addNext
import app.vitune.android.utils.asMediaItem
import app.vitune.android.utils.enqueue
import app.vitune.android.utils.forcePlay
import app.vitune.android.utils.playOrSuggest
import app.vitune.android.utils.formatAsDuration
import app.vitune.android.utils.isCached
import app.vitune.android.utils.launchYouTubeMusic
import app.vitune.android.utils.medium
import app.vitune.android.utils.semiBold
import app.vitune.android.utils.toast
import app.vitune.android.utils.YouTubeSync
import app.vitune.core.data.enums.PlaylistSortBy
import app.vitune.core.data.enums.SortOrder
import app.vitune.core.ui.Dimensions
import app.vitune.core.ui.LocalAppearance
import app.vitune.core.ui.favoritesIcon
import app.vitune.core.ui.utils.px
import app.vitune.core.ui.utils.roundedShape
import app.vitune.core.ui.utils.songBundle
import app.vitune.providers.innertube.models.NavigationEndpoint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun InHistoryMediaItemMenu(
    onDismiss: () -> Unit,
    song: Song,
    modifier: Modifier = Modifier
) {
    var isHiding by rememberSaveable { mutableStateOf(false) }

    if (isHiding) HideSongDialog(
        song = song,
        onDismiss = { isHiding = false },
        onConfirm = onDismiss
    )

    InHistoryMediaItemMenu(
        onDismiss = onDismiss,
        song = song,
        onHideFromDatabase = { isHiding = true },
        modifier = modifier
    )
}

@Composable
fun InHistoryMediaItemMenu(
    onDismiss: () -> Unit,
    song: Song,
    onHideFromDatabase: () -> Unit,
    modifier: Modifier = Modifier
) = NonQueuedMediaItemMenu(
    mediaItem = song.asMediaItem,
    onDismiss = onDismiss,
    onHideFromDatabase = onHideFromDatabase,
    modifier = modifier
)

@Composable
fun InPlaylistMediaItemMenu(
    onDismiss: () -> Unit,
    playlistId: Long,
    positionInPlaylist: Int,
    song: Song,
    modifier: Modifier = Modifier,
    browseId: String? = null
) = NonQueuedMediaItemMenu(
    mediaItem = song.asMediaItem,
    onDismiss = onDismiss,
    onRemoveFromPlaylist = {
        transaction {
            Database.move(playlistId, positionInPlaylist, Int.MAX_VALUE)
            Database.delete(SongPlaylistMap(song.id, playlistId, Int.MAX_VALUE))
        }
        YouTubeSync.onPlaylistSongRemoved(playlistId, browseId, song.id, positionInPlaylist)
    },
    modifier = modifier
)

@Composable
fun NonQueuedMediaItemMenu(
    onDismiss: () -> Unit,
    mediaItem: MediaItem,
    modifier: Modifier = Modifier,
    onRemoveFromPlaylist: (() -> Unit)? = null,
    onHideFromDatabase: (() -> Unit)? = null,
    onRemoveFromQuickPicks: (() -> Unit)? = null,
    onRemoveFromHistory: (() -> Unit)? = null
) {
    val binder = LocalPlayerServiceBinder.current
    val isGuest = binder?.listenTogether?.guestPlaybackLocked?.collectAsState()?.value == true

    BaseMediaItemMenu(
        mediaItem = mediaItem,
        onDismiss = onDismiss,
        onStartRadio = {
            binder?.playOrSuggest(mediaItem) {
                binder?.stopRadio()
                binder?.player?.forcePlay(mediaItem)
                binder?.setupRadio(
                    NavigationEndpoint.Endpoint.Watch(
                        videoId = mediaItem.mediaId,
                        playlistId = mediaItem.mediaMetadata.extras?.getString("playlistId")
                    )
                )
            }
        },
        onPlayNext = if (isGuest) null else { { binder?.player?.addNext(mediaItem) } },
        onEnqueue = if (isGuest) null else { { binder?.player?.enqueue(mediaItem) } },
        onRemoveFromPlaylist = onRemoveFromPlaylist,
        onHideFromDatabase = onHideFromDatabase,
        onRemoveFromQuickPicks = onRemoveFromQuickPicks,
        onRemoveFromHistory = onRemoveFromHistory,
        modifier = modifier
    )
}

@Composable
fun QueuedMediaItemMenu(
    onDismiss: () -> Unit,
    mediaItem: MediaItem,
    indexInQueue: Int?,
    modifier: Modifier = Modifier
) {
    val binder = LocalPlayerServiceBinder.current

    BaseMediaItemMenu(
        mediaItem = mediaItem,
        onDismiss = onDismiss,
        onRemoveFromQueue = indexInQueue?.let { index -> { binder?.player?.removeMediaItem(index) } },
        modifier = modifier
    )
}

@Composable
fun BaseMediaItemMenu(
    onDismiss: () -> Unit,
    mediaItem: MediaItem,
    modifier: Modifier = Modifier,
    onGoToEqualizer: (() -> Unit)? = null,
    onShowSleepTimer: (() -> Unit)? = null,
    onStartRadio: (() -> Unit)? = null,
    onPlayNext: (() -> Unit)? = null,
    onEnqueue: (() -> Unit)? = null,
    onRemoveFromQueue: (() -> Unit)? = null,
    onRemoveFromPlaylist: (() -> Unit)? = null,
    onHideFromDatabase: (() -> Unit)? = null,
    onRemoveFromQuickPicks: (() -> Unit)? = null,
    onRemoveFromHistory: (() -> Unit)? = null,
    onShowSpeedDialog: (() -> Unit)? = null,
    onShowNormalizationDialog: (() -> Unit)? = null
) {
    val context = LocalContext.current

    MediaItemMenu(
        mediaItem = mediaItem,
        onDismiss = onDismiss,
        onGoToEqualizer = onGoToEqualizer,
        onShowSleepTimer = onShowSleepTimer,
        onStartRadio = onStartRadio,
        onPlayNext = onPlayNext,
        onEnqueue = onEnqueue,
        onAddToPlaylist = { playlist, position ->
            transaction {
                Database.insert(mediaItem)
                val targetId = Database.insert(playlist).takeIf { it != -1L } ?: playlist.id
                Database.insert(
                    SongPlaylistMap(
                        songId = mediaItem.mediaId,
                        playlistId = targetId,
                        position = position
                    )
                )
                app.vitune.android.utils.YouTubeSync.onPlaylistSongsAdded(targetId, listOf(mediaItem.mediaId))
            }
        },
        onHideFromDatabase = onHideFromDatabase,
        onRemoveFromPlaylist = onRemoveFromPlaylist,
        onRemoveFromQueue = onRemoveFromQueue,
        onGoToAlbum = albumRoute::global,
        onGoToArtist = artistRoute::global,
        onShare = {
            val sendIntent = Intent().apply {
                action = Intent.ACTION_SEND
                type = "text/plain"
                putExtra(
                    Intent.EXTRA_TEXT,
                    "https://music.youtube.com/watch?v=${mediaItem.mediaId}"
                )
            }

            context.startActivity(Intent.createChooser(sendIntent, null))
        },
        onRemoveFromQuickPicks = onRemoveFromQuickPicks,
        onRemoveFromHistory = onRemoveFromHistory,
        onShowSpeedDialog = onShowSpeedDialog,
        onShowNormalizationDialog = onShowNormalizationDialog,
        modifier = modifier
    )
}

@Composable
fun MediaItemMenu(
    mediaItem: MediaItem,
    onDismiss: () -> Unit,
    onShare: () -> Unit,
    modifier: Modifier = Modifier,
    onGoToEqualizer: (() -> Unit)? = null,
    onShowSleepTimer: (() -> Unit)? = null,
    onStartRadio: (() -> Unit)? = null,
    onPlayNext: (() -> Unit)? = null,
    onEnqueue: (() -> Unit)? = null,
    onHideFromDatabase: (() -> Unit)? = null,
    onRemoveFromQueue: (() -> Unit)? = null,
    onRemoveFromPlaylist: (() -> Unit)? = null,
    onAddToPlaylist: ((Playlist, Int) -> Unit)? = null,
    onGoToAlbum: ((String) -> Unit)? = null,
    onGoToArtist: ((String) -> Unit)? = null,
    onRemoveFromQuickPicks: (() -> Unit)? = null,
    onRemoveFromHistory: (() -> Unit)? = null,
    onShowSpeedDialog: (() -> Unit)? = null,
    onShowNormalizationDialog: (() -> Unit)? = null
) {
    val (colorPalette, typography) = LocalAppearance.current
    val density = LocalDensity.current
    val uriHandler = LocalUriHandler.current
    val binder = LocalPlayerServiceBinder.current
    val context = LocalContext.current

    val isLocal by remember { derivedStateOf { mediaItem.isLocal } }

    var isViewingPlaylists by remember { mutableStateOf(false) }
    var height by remember { mutableStateOf(0.dp) }
    var likedAt by remember { mutableStateOf<Long?>(null) }
    var isBlacklisted by remember { mutableStateOf(false) }

    val extras = remember(mediaItem) { mediaItem.mediaMetadata.extras?.songBundle }

    var albumInfo by remember {
        mutableStateOf(
            extras?.albumId?.let {
                Info(id = it, name = null)
            }
        )
    }

    var artistsInfo by remember {
        mutableStateOf(
            extras?.artistNames?.let { names ->
                extras.artistIds?.let { ids ->
                    names.zip(ids) { name, id -> Info(id, name) }
                }
            }
        )
    }

    LaunchedEffect(Unit) {
        withContext(Dispatchers.IO) {
            if (albumInfo == null) albumInfo = Database.songAlbumInfo(mediaItem.mediaId)
            if (artistsInfo == null) artistsInfo = Database.songArtistInfo(mediaItem.mediaId)

            launch {
                Database
                    .likedAt(mediaItem.mediaId)
                    .collect { likedAt = it }
            }
            launch {
                Database
                    .blacklisted(mediaItem.mediaId)
                    .collect { isBlacklisted = it }
            }
        }
    }

    AnimatedContent(
        targetState = isViewingPlaylists,
        transitionSpec = {
            val animationSpec = tween<IntOffset>(400)
            val slideDirection = if (targetState) Left else Right

            slideIntoContainer(slideDirection, animationSpec) togetherWith
                slideOutOfContainer(slideDirection, animationSpec)
        },
        label = ""
    ) { currentIsViewingPlaylists ->
        if (currentIsViewingPlaylists) {
            val playlistPreviews by remember {
                Database.playlistPreviews(
                    sortBy = PlaylistSortBy.DateAdded,
                    sortOrder = SortOrder.Descending
                )
            }.collectAsState(initial = emptyList(), context = Dispatchers.IO)

            var isCreatingNewPlaylist by rememberSaveable { mutableStateOf(false) }

            if (isCreatingNewPlaylist && onAddToPlaylist != null) NewPlaylistDialog(
                hintText = stringResource(R.string.enter_playlist_name_prompt),
                onDismiss = { isCreatingNewPlaylist = false },
                onAccept = { text, localOnly ->
                    onDismiss()
                    if (localOnly) app.vitune.android.utils.YouTubeSync.markNextPlaylistLocalOnly(text)
                    onAddToPlaylist(Playlist(name = text), 0)
                }
            )

            BackHandler { isViewingPlaylists = false }

            Menu(modifier = modifier.requiredHeight(height)) {
                Row(
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                        .fillMaxWidth()
                ) {
                    IconButton(
                        onClick = { isViewingPlaylists = false },
                        icon = R.drawable.chevron_back,
                        color = colorPalette.textSecondary,
                        modifier = Modifier
                            .padding(all = 4.dp)
                            .size(20.dp)
                    )

                    if (onAddToPlaylist != null) SecondaryTextButton(
                        text = stringResource(R.string.new_playlist),
                        onClick = { isCreatingNewPlaylist = true },
                        alternative = true
                    )
                }

                onAddToPlaylist?.let { onAddToPlaylist ->
                    playlistPreviews.forEachIndexed { index, playlistPreview ->
                        val position = when {
                            playlistPreviews.size == 1 -> MenuEntryPosition.Single
                            index == 0 -> MenuEntryPosition.Top
                            index == playlistPreviews.size - 1 -> MenuEntryPosition.Bottom
                            else -> MenuEntryPosition.Middle
                        }
                        MenuEntry(
                            icon = R.drawable.playlist,
                            text = playlistPreview.playlist.name,
                            secondaryText = pluralStringResource(
                                id = R.plurals.song_count_plural,
                                count = playlistPreview.songCount,
                                playlistPreview.songCount
                            ),
                            onClick = {
                                onDismiss()
                                onAddToPlaylist(playlistPreview.playlist, playlistPreview.songCount)
                            },
                            position = position
                        )
                    }
                }
            }
        } else Menu(
            modifier = modifier.onPlaced {
                height = it.size.height.px.dp(density)
            }
        ) {
            val isExpressive = LocalIsExpressiveCards.current

            if (isExpressive) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp)
                        .clip(RoundedCornerShape(24.dp))
                        .background(colorPalette.background2)
                        .padding(horizontal = 18.dp, vertical = 14.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(56.dp)
                            .clip(RoundedCornerShape(16.dp))
                    ) {
                        val menuContext = androidx.compose.ui.platform.LocalContext.current
                        val menuThumbPx = with(androidx.compose.ui.platform.LocalDensity.current) { 56.dp.roundToPx() }
                        val menuThumbUri = mediaItem.mediaMetadata.artworkUri?.thumbnail(Dimensions.thumbnails.song.px)
                        val menuThumbRequest = remember(menuContext, menuThumbUri, menuThumbPx) {
                            coil3.request.ImageRequest.Builder(menuContext)
                                .data(menuThumbUri)
                                .size(menuThumbPx)
                                .build()
                        }
                        AsyncImage(
                            model = menuThumbRequest,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    }

                    Spacer(Modifier.width(16.dp))

                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        BasicText(
                            text = mediaItem.mediaMetadata.title?.toString().orEmpty(),
                            style = typography.xs.semiBold.copy(color = colorPalette.text),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        BasicText(
                            text = mediaItem.mediaMetadata.artist?.toString().orEmpty(),
                            style = typography.xs.secondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        IconButton(
                            icon = if (likedAt == null) R.drawable.heart_outline else R.drawable.heart,
                            color = colorPalette.favoritesIcon,
                            onClick = {
                                val shouldBeLiked = likedAt == null
                                query {
                                    if (
                                        Database.like(
                                            songId = mediaItem.mediaId,
                                            likedAt = if (shouldBeLiked) System.currentTimeMillis() else null
                                        ) != 0
                                    ) return@query

                                    Database.insert(mediaItem, Song::toggleLike)
                                }
                                YouTubeSync.pushLikeToYouTube(mediaItem.mediaId, shouldBeLiked)
                            },
                            modifier = Modifier
                                .padding(all = 4.dp)
                                .size(22.dp)
                        )

                        if (!isLocal) IconButton(
                            icon = R.drawable.share_social,
                            color = colorPalette.text,
                            onClick = {
                                onDismiss()
                                onShare()
                            },
                            modifier = Modifier
                                .padding(all = 4.dp)
                                .size(22.dp)
                        )
                    }
                }
            } else {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(end = 12.dp)
                ) {
                    SongItem(
                        song = mediaItem,
                        thumbnailSize = Dimensions.thumbnails.song,
                        modifier = Modifier.weight(1f),
                        showDuration = false
                    )

                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        IconButton(
                            icon = if (likedAt == null) R.drawable.heart_outline else R.drawable.heart,
                            color = colorPalette.favoritesIcon,
                            onClick = {
                                val shouldBeLiked = likedAt == null
                                query {
                                    if (
                                        Database.like(
                                            songId = mediaItem.mediaId,
                                            likedAt = if (shouldBeLiked) System.currentTimeMillis() else null
                                        ) != 0
                                    ) return@query

                                    Database.insert(mediaItem, Song::toggleLike)
                                }
                                YouTubeSync.pushLikeToYouTube(mediaItem.mediaId, shouldBeLiked)
                            },
                            modifier = Modifier
                                .padding(all = 4.dp)
                                .size(18.dp)
                        )

                        if (!isLocal) IconButton(
                            icon = R.drawable.share_social,
                            color = colorPalette.text,
                            onClick = {
                                onDismiss()
                                onShare()
                            },
                            modifier = Modifier
                                .padding(all = 4.dp)
                                .size(17.dp)
                        )
                    }
                }
            }

            if (!isExpressive) {
                HorizontalDivider(
                    modifier = Modifier
                        .alpha(0.5f)
                        .padding(vertical = 8.dp)
                )
            } else {
                Spacer(Modifier.height(4.dp))
            }

            val isGuest = binder?.listenTogether?.guestPlaybackLocked?.collectAsState()?.value == true

            var isShowingSleepTimerDialog by remember { mutableStateOf(false) }
            var sleepTimerMillisLeft by remember { mutableLongStateOf(0L) }

            if (onShowSleepTimer != null) {
                LaunchedEffect(binder, binder?.sleepTimerMillisLeft) {
                    binder?.sleepTimerMillisLeft?.collectLatest {
                        sleepTimerMillisLeft = it ?: 0L
                    } ?: run { sleepTimerMillisLeft = 0L }
                }
            }

            if (isShowingSleepTimerDialog) {
                SleepTimerDialog(
                    binder = binder,
                    sleepTimerMillisLeft = sleepTimerMillisLeft,
                    onDismiss = { isShowingSleepTimerDialog = false }
                )
            }

            MenuSection {
                if (isGuest && !isLocal) entry(
                    icon = R.drawable.enqueue,
                    text = stringResource(R.string.lt_suggest_to_host),
                    onClick = {
                        onDismiss()
                        mediaItem.toTrackInfo()?.let { track ->
                            binder.listenTogether.suggestTrack(track)
                            Toast.makeText(context, R.string.lt_suggestion_submitted, Toast.LENGTH_SHORT).show()
                        }
                    }
                )

                onPlayNext?.let {
                    entry(
                        icon = R.drawable.play_skip_forward,
                        text = stringResource(R.string.play_next),
                        onClick = {
                            onDismiss()
                            onPlayNext()
                        }
                    )
                }

                onEnqueue?.let {
                    entry(
                        icon = R.drawable.enqueue,
                        text = stringResource(R.string.enqueue),
                        onClick = {
                            onDismiss()
                            onEnqueue()
                        }
                    )
                }

                if (!isLocal) onStartRadio?.let {
                    entry(
                        icon = R.drawable.radio,
                        text = stringResource(R.string.start_radio),
                        onClick = {
                            onDismiss()
                            onStartRadio()
                        }
                    )
                }

                onAddToPlaylist?.let {
                    entry(
                        icon = R.drawable.playlist,
                        text = stringResource(R.string.add_to_playlist),
                        onClick = { isViewingPlaylists = true },
                        trailingContent = {
                            Image(
                                painter = painterResource(getAppIcon(R.drawable.chevron_forward)),
                                contentDescription = null,
                                colorFilter = ColorFilter.tint(colorPalette.textSecondary),
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    )
                }
            }

            MenuSection {
                val sectionChevron: @Composable () -> Unit = {
                    Image(
                        painter = painterResource(getAppIcon(R.drawable.chevron_forward)),
                        contentDescription = null,
                        colorFilter = ColorFilter.tint(colorPalette.textSecondary),
                        modifier = Modifier.size(16.dp)
                    )
                }

                onGoToEqualizer?.let {
                    entry(
                        icon = R.drawable.equalizer,
                        text = stringResource(R.string.equalizer),
                        onClick = {
                            onDismiss()
                            onGoToEqualizer()
                        },
                        trailingContent = sectionChevron
                    )
                }

                onShowSpeedDialog?.let {
                    entry(
                        icon = R.drawable.speed,
                        text = stringResource(R.string.playback_settings),
                        onClick = {
                            onDismiss()
                            onShowSpeedDialog()
                        },
                        trailingContent = sectionChevron
                    )
                }

                onShowNormalizationDialog?.let {
                    entry(
                        icon = R.drawable.volume_up,
                        text = stringResource(R.string.volume_boost),
                        onClick = {
                            onDismiss()
                            onShowNormalizationDialog()
                        },
                        trailingContent = sectionChevron
                    )
                }

                if (onShowSpeedDialog != null) {
                    entry(
                        icon = R.drawable.film,
                        text = if (PlayerPreferences.enableCanvas) "Disable canvas" else "Enable canvas",
                        onClick = {
                            PlayerPreferences.enableCanvas = !PlayerPreferences.enableCanvas
                            onDismiss()
                        }
                    )
                }
            }

            MenuSection {
                val sectionChevron: @Composable () -> Unit = {
                    Image(
                        painter = painterResource(getAppIcon(R.drawable.chevron_forward)),
                        contentDescription = null,
                        colorFilter = ColorFilter.tint(colorPalette.textSecondary),
                        modifier = Modifier.size(16.dp)
                    )
                }

                onShowSleepTimer?.let {
                    entry(
                        icon = R.drawable.alarm,
                        text = stringResource(R.string.sleep_timer),
                        onClick = { isShowingSleepTimerDialog = true },
                        onLongClick = {
                            runCatching {
                                binder?.startSleepTimer(
                                    binder.player.duration - binder.player.contentPosition
                                )
                            }
                        },
                        trailingContent = {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                AnimatedVisibility(
                                    visible = sleepTimerMillisLeft != 0L,
                                    label = "",
                                    enter = fadeIn() + expandIn(),
                                    exit = fadeOut() + shrinkOut()
                                ) {
                                    BasicText(
                                        text = stringResource(
                                            R.string.format_time_left,
                                            formatAsDuration(sleepTimerMillisLeft)
                                        ),
                                        style = typography.xxs.medium,
                                        modifier = Modifier
                                            .background(
                                                color = colorPalette.background0,
                                                shape = 16.dp.roundedShape
                                            )
                                            .padding(horizontal = 16.dp, vertical = 8.dp)
                                            .animateContentSize()
                                    )
                                }
                                sectionChevron()
                            }
                        }
                    )
                }

                if (!isLocal) onGoToAlbum?.let {
                    albumInfo?.let { [id] ->
                        entry(
                            icon = R.drawable.disc,
                            text = stringResource(R.string.go_to_album),
                            onClick = {
                                onDismiss()
                                onGoToAlbum(id)
                            },
                            trailingContent = sectionChevron
                        )
                    }
                }

                if (!isLocal) onGoToArtist?.let {
                    artistsInfo?.forEach { (id, name) ->
                        name?.let {
                            entry(
                                icon = R.drawable.person,
                                text = stringResource(R.string.format_go_to_artist, name),
                                onClick = {
                                    onDismiss()
                                    onGoToArtist(id)
                                },
                                trailingContent = sectionChevron
                            )
                        }
                    }
                }

                if (!isLocal) entry(
                    icon = R.drawable.play,
                    text = stringResource(R.string.watch_on_youtube),
                    onClick = {
                        onDismiss()
                        binder?.player?.pause()
                        uriHandler.openUri("https://youtube.com/watch?v=${mediaItem.mediaId}")
                    }
                )

                val errorMsg = stringResource(R.string.youtube_music_not_installed)
                if (!isLocal) entry(
                    icon = R.drawable.musical_notes,
                    text = stringResource(R.string.open_in_youtube_music),
                    onClick = {
                        onDismiss()
                        binder?.player?.pause()
                        if (!launchYouTubeMusic(context, "watch?v=${mediaItem.mediaId}")) {
                            context.toast(errorMsg)
                        }
                    }
                )

                if (!isLocal && !isCached(mediaItem.mediaId)) entry(
                    icon = R.drawable.download,
                    text = stringResource(R.string.pre_cache),
                    onClick = {
                        onDismiss()
                        runCatching {
                            PrecacheService.scheduleCache(
                                context = context.applicationContext,
                                mediaItem = mediaItem
                            )
                        }.exceptionOrNull()?.printStackTrace()
                    }
                )
            }

            MenuSection {
                if (!mediaItem.isLocal) {
                    entry(
                        icon = R.drawable.remove_circle_outline,
                        text = if (isBlacklisted) stringResource(R.string.remove_from_blacklist)
                        else stringResource(R.string.add_to_blacklist),
                        onClick = {
                            transaction {
                                Database.insert(mediaItem)
                                Database.toggleBlacklist(mediaItem.mediaId)
                            }
                        }
                    )
                }

                onRemoveFromQueue?.let {
                    entry(
                        icon = R.drawable.trash,
                        text = stringResource(R.string.remove_from_queue),
                        onClick = {
                            onDismiss()
                            onRemoveFromQueue()
                        }
                    )
                }

                onRemoveFromPlaylist?.let {
                    entry(
                        icon = R.drawable.trash,
                        text = stringResource(R.string.remove_from_playlist),
                        onClick = {
                            onDismiss()
                            onRemoveFromPlaylist()
                        }
                    )
                }

                onHideFromDatabase?.let {
                    entry(
                        icon = R.drawable.trash,
                        text = stringResource(R.string.hide),
                        onClick = onHideFromDatabase
                    )
                }

                if (!isLocal) onRemoveFromQuickPicks?.let {
                    entry(
                        icon = R.drawable.trash,
                        text = stringResource(R.string.hide_from_quick_picks),
                        onClick = {
                            onDismiss()
                            onRemoveFromQuickPicks()
                        }
                    )
                }

                onRemoveFromHistory?.let {
                    entry(
                        icon = R.drawable.trash,
                        text = "Remove from history",
                        onClick = {
                            onDismiss()
                            onRemoveFromHistory()
                        }
                    )
                }
            }
        }
    }
}

@Composable
fun SleepTimerDialog(
    binder: app.vitune.android.service.PlayerService.Binder?,
    sleepTimerMillisLeft: Long,
    onDismiss: () -> Unit,
) {
    val (colorPalette, typography) = LocalAppearance.current

    if (sleepTimerMillisLeft == 0L) DefaultDialog(onDismiss = onDismiss) {
        var amount by remember { mutableIntStateOf(1) }

        BasicText(
            text = stringResource(R.string.set_sleep_timer),
            style = typography.s.semiBold,
            modifier = Modifier.padding(vertical = 8.dp, horizontal = 24.dp)
        )

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(
                space = 16.dp,
                alignment = Alignment.CenterHorizontally
            ),
            modifier = Modifier.padding(vertical = 16.dp)
        ) {
            if (app.vitune.android.ui.theme.LocalIsExpressiveCards.current) {
                androidx.compose.material3.FilledTonalButton(
                    onClick = { amount-- },
                    enabled = amount > 1,
                    shape = CircleShape,
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp),
                    colors = androidx.compose.material3.ButtonDefaults.filledTonalButtonColors(
                        containerColor = colorPalette.background2,
                        contentColor = colorPalette.text,
                        disabledContainerColor = colorPalette.background2.copy(alpha = 0.5f),
                        disabledContentColor = colorPalette.textDisabled
                    ),
                    modifier = Modifier.size(48.dp)
                ) {
                    androidx.compose.material3.Text(
                        text = "-",
                        style = typography.s.semiBold,
                        color = if (amount > 1) colorPalette.text else colorPalette.textDisabled
                    )
                }
            } else {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .alpha(if (amount <= 1) 0.5f else 1f)
                        .clip(CircleShape)
                        .clickable(enabled = amount > 1) { amount-- }
                        .size(48.dp)
                        .background(colorPalette.background0)
                ) {
                    BasicText(
                        text = "-",
                        style = typography.xs.semiBold
                    )
                }
            }

            Box(contentAlignment = Alignment.Center) {
                BasicText(
                    text = "88h 88m",
                    style = typography.s.semiBold,
                    modifier = Modifier.alpha(0f)
                )
                BasicText(
                    text = "${stringResource(R.string.format_hours, amount / 6)} ${
                        stringResource(
                            R.string.format_minutes,
                            (amount % 6) * 10
                        )
                    }",
                    style = typography.s.semiBold
                )
            }

            if (app.vitune.android.ui.theme.LocalIsExpressiveCards.current) {
                androidx.compose.material3.FilledTonalButton(
                    onClick = { amount++ },
                    enabled = amount < 60,
                    shape = CircleShape,
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp),
                    colors = androidx.compose.material3.ButtonDefaults.filledTonalButtonColors(
                        containerColor = colorPalette.background2,
                        contentColor = colorPalette.text,
                        disabledContainerColor = colorPalette.background2.copy(alpha = 0.5f),
                        disabledContentColor = colorPalette.textDisabled
                    ),
                    modifier = Modifier.size(48.dp)
                ) {
                    androidx.compose.material3.Text(
                        text = "+",
                        style = typography.s.semiBold,
                        color = if (amount < 60) colorPalette.text else colorPalette.textDisabled
                    )
                }
            } else {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .alpha(if (amount >= 60) 0.5f else 1f)
                        .clip(CircleShape)
                        .clickable(enabled = amount < 60) { amount++ }
                        .size(48.dp)
                        .background(colorPalette.background0)
                ) {
                    BasicText(
                        text = "+",
                        style = typography.xs.semiBold
                    )
                }
            }
        }

        SecondaryTextButton(
            text = stringResource(R.string.sleep_timer_until_song_end),
            onClick = {
                runCatching {
                    binder?.startSleepTimer(
                        binder.player.duration - binder.player.contentPosition
                    )
                }
                onDismiss()
            },
            modifier = Modifier.padding(vertical = 12.dp)
        )

        Row(
            horizontalArrangement = Arrangement.SpaceEvenly,
            modifier = Modifier.fillMaxWidth()
        ) {
            DialogTextButton(
                text = stringResource(R.string.cancel),
                onClick = onDismiss
            )

            DialogTextButton(
                text = stringResource(R.string.set),
                enabled = amount > 0,
                primary = true,
                onClick = {
                    binder?.startSleepTimer(amount * 10 * 60 * 1000L)
                    onDismiss()
                }
            )
        }
    } else ConfirmationDialog(
        text = stringResource(R.string.stop_sleep_timer_prompt),
        cancelText = stringResource(R.string.no),
        confirmText = stringResource(R.string.stop),
        onDismiss = onDismiss,
        onConfirm = { binder?.cancelSleepTimer() }
    )
}
