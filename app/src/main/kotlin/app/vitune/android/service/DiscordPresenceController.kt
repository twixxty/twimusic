package app.vitune.android.service

import android.content.Context
import androidx.compose.runtime.snapshotFlow
import androidx.media3.common.C
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import app.vitune.android.Database
import app.vitune.android.R
import app.vitune.android.discord.DiscordActivityBuilder
import app.vitune.android.discord.DiscordDefaults
import app.vitune.android.discord.DiscordHttp
import app.vitune.android.discord.DiscordRpcManager
import app.vitune.android.discord.DiscordSocialSdkBridge
import app.vitune.android.discord.PlaybackNetworkStateStore
import app.vitune.android.discord.PresenceStatus
import app.vitune.android.discord.discordPlaybackTimestamps
import app.vitune.android.discord.resolveDiscordButtonLabel
import app.vitune.android.preferences.DiscordPreferences
import app.vitune.android.utils.shouldBePlaying
import app.vitune.core.ui.utils.songBundle
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Mirrors the player's current song to Discord Rich Presence. Main thread only. */
internal class DiscordPresenceController(
    private val context: Context,
    private var player: ExoPlayer,
    private val scope: CoroutineScope
) : Player.Listener {
    private var syncJob: Job? = null
    private var loopJob: Job? = null

    fun rebindPlayer(newPlayer: ExoPlayer) {
        if (player === newPlayer) return
        player.removeListener(this)
        player = newPlayer
        player.addListener(this)
        schedule()
    }

    fun start() {
        PlaybackNetworkStateStore.init(context)
        (context.applicationContext as? android.app.Application)?.registerActivityLifecycleCallbacks(foregroundTracker)
        player.addListener(this)
        scope.launch {
            snapshotFlow {
                DiscordPreferences.enabled &&
                    !(app.vitune.android.preferences.DataPreferences.incognitoMode &&
                        app.vitune.android.preferences.DataPreferences.incognitoDisableRpc)
            }.collect { enabled ->
                if (enabled) {
                    tryInit()
                } else {
                    loopJob?.cancel()
                    DiscordRpcManager.clear()
                }
            }
        }
        scope.launch { DiscordRpcManager.settingsRevision.collect { schedule() } }
    }

    // Metrolist's manager only keeps the "browsing" presence while the app is in the foreground.
    private val foregroundTracker = object : android.app.Application.ActivityLifecycleCallbacks {
        private var started = 0
        override fun onActivityStarted(activity: android.app.Activity) {
            if (++started == 1) DiscordRpcManager.setForeground(true)
        }
        override fun onActivityStopped(activity: android.app.Activity) {
            if (--started <= 0) {
                started = 0
                DiscordRpcManager.setForeground(false)
            }
        }
        override fun onActivityCreated(activity: android.app.Activity, savedInstanceState: android.os.Bundle?) {
            DiscordSocialSdkBridge.attachActivity(activity)
            if (
                DiscordPreferences.enabled &&
                !(app.vitune.android.preferences.DataPreferences.incognitoMode &&
                    app.vitune.android.preferences.DataPreferences.incognitoDisableRpc)
            ) {
                tryInit()
            }
        }
        override fun onActivityResumed(activity: android.app.Activity) = Unit
        override fun onActivityPaused(activity: android.app.Activity) = Unit
        override fun onActivitySaveInstanceState(activity: android.app.Activity, outState: android.os.Bundle) = Unit
        override fun onActivityDestroyed(activity: android.app.Activity) = Unit
    }

    private fun tryInit() {
        // The Social SDK needs an Activity context first; init again once an Activity exists.
        
        DiscordRpcManager.init(DiscordHttp.client)
        schedule()
    }

    fun release() {
        (context.applicationContext as? android.app.Application)?.unregisterActivityLifecycleCallbacks(foregroundTracker)
        player.removeListener(this)
        syncJob?.cancel()
        loopJob?.cancel()
        DiscordRpcManager.clear()
    }

    /** Cheap to call repeatedly; updates are coalesced. */
    fun schedule() {
        syncJob?.cancel()
        syncJob = scope.launch {
            delay(300)
            sync()
        }
    }

    override fun onIsPlayingChanged(isPlaying: Boolean) = schedule()
    override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) = schedule()
    override fun onPlaybackStateChanged(playbackState: Int) = schedule()
    override fun onPlaybackParametersChanged(playbackParameters: PlaybackParameters) = schedule()
    override fun onMediaItemTransition(mediaItem: androidx.media3.common.MediaItem?, reason: Int) =
        schedule()

    override fun onPositionDiscontinuity(
        oldPosition: Player.PositionInfo,
        newPosition: Player.PositionInfo,
        reason: Int
    ) = schedule()

    private suspend fun sync() {
        val rpcAllowed = DiscordPreferences.enabled &&
            !(app.vitune.android.preferences.DataPreferences.incognitoMode &&
                app.vitune.android.preferences.DataPreferences.incognitoDisableRpc)
        if (!rpcAllowed) {
            loopJob?.cancel()
            DiscordRpcManager.clear()
            return
        }
        val item = player.currentMediaItem
        if (item == null || item.isLocal) {
            DiscordRpcManager.clear()
            return
        }

        // Keep the activity fresh; Discord drops presence that stops updating.
        if (loopJob?.isActive != true) {
            loopJob = scope.launch {
                while (true) {
                    delay(30_000)
                    schedule()
                }
            }
        }

        val metadata = item.mediaMetadata
        val extras = metadata.extras?.songBundle
        val artistName = metadata.artist?.toString().orEmpty()
            .ifEmpty { context.getString(R.string.unknown) }
        val title = metadata.title?.toString().orEmpty()
        val artistId = extras?.artistIds?.firstOrNull().orEmpty()
        val artistIcon = if (DiscordPreferences.showArtistIcon && artistId.isNotEmpty()) {
            withContext(Dispatchers.IO) {
                runCatching { Database.artist(artistId).first()?.thumbnailUrl }.getOrNull()
            }
        } else {
            null
        }
        // Songs played from the library often carry no album in their media metadata (only the
        // database knows it), which left the album out of the presence. Fall back to the database.
        val metadataAlbum = metadata.albumTitle?.toString()?.trim().orEmpty()
        val metadataAlbumId = extras?.albumId.orEmpty()
        val (albumTitle, albumId) = if (metadataAlbum.isNotEmpty() && metadataAlbumId.isNotEmpty()) {
            metadataAlbum to metadataAlbumId
        } else {
            withContext(Dispatchers.IO) {
                runCatching {
                    val title = metadataAlbum.ifEmpty { Database.songAlbumTitle(item.mediaId).orEmpty() }
                    val id = metadataAlbumId.ifEmpty { Database.songAlbumInfo(item.mediaId)?.id.orEmpty() }
                    title to id
                }.getOrDefault(metadataAlbum to metadataAlbumId)
            }
        }
        // The player may have moved on while the database was queried.
        if (player.currentMediaItem?.mediaId != item.mediaId) return

        val duration = player.duration.takeIf { it != C.TIME_UNSET } ?: 0L
        val timestamps = discordPlaybackTimestamps(
            now = System.currentTimeMillis(),
            positionMs = player.currentPosition,
            durationMs = duration,
            speed = player.playbackParameters.speed,
            playing = true
        )

        val activity = DiscordActivityBuilder.build(
            songId = item.mediaId,
            thumbnail = metadata.artworkUri?.toString(),
            artistId = artistId,
            albumId = albumId,
            artistName = artistName,
            albumName = albumTitle.ifEmpty { null },
            artistThumbnail = artistIcon,
            songTitle = title,
            startTimestamp = timestamps.start,
            endTimestamp = timestamps.end,
            advancedMode = DiscordPreferences.advancedMode,
            activityType = DiscordPreferences.activityType.toIntOrNull() ?: 2,
            activityName = DiscordPreferences.activityName,
            stateTemplate = DiscordPreferences.stateTemplate,
            detailsTemplate = DiscordPreferences.detailsTemplate,
            btn1Enabled = DiscordPreferences.button1Enabled,
            btn1Label = resolveDiscordButtonLabel(
                DiscordPreferences.button1Text,
                DiscordDefaults.BUTTON1_LABEL,
                context.getString(R.string.discord_button1_text_default)
            ),
            btn1Url = DiscordPreferences.button1Url,
            btn2Enabled = DiscordPreferences.button2Enabled,
            btn2Label = resolveDiscordButtonLabel(
                DiscordPreferences.button2Text,
                DiscordDefaults.BUTTON2_LABEL,
                context.getString(R.string.discord_button2_text_default)
            ),
            btn2Url = DiscordPreferences.button2Url,
            basicBtn1Label = context.getString(R.string.discord_button1_text_default),
            basicBtn2Label = context.getString(R.string.discord_button2_text_default),
            unknownAlbum = context.getString(R.string.discord_unknown_album)
        )

        DiscordRpcManager.setActivity(
            activity = activity,
            songId = item.mediaId,
            isPlaying = player.shouldBePlaying,
            status = PresenceStatus.Online,
            isLoading = player.playWhenReady && player.playbackState == Player.STATE_BUFFERING
        )
    }
}
