/*
 * Copyright (C) 2026 twixxty
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program. If not, see <https://www.gnu.org/licenses/>.
 */

package app.vitune.android.utils

import android.content.Context
import android.text.format.DateUtils
import androidx.core.net.toUri
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import app.vitune.android.Database
import app.vitune.android.inTransaction
import app.vitune.android.models.Album
import app.vitune.android.models.Artist
import app.vitune.android.models.Event
import app.vitune.android.models.Playlist
import app.vitune.android.models.SearchQuery
import app.vitune.android.models.SongPlaylistMap
import app.vitune.android.preferences.AccountPreferences
import app.vitune.core.ui.utils.SongBundleAccessor
import app.vitune.providers.innertube.Innertube
import app.vitune.providers.innertube.models.NavigationEndpoint
import app.vitune.providers.innertube.models.Thumbnail
import com.metrolist.innertube.YouTube
import com.metrolist.innertube.models.PlaylistItem
import com.metrolist.innertube.models.SongItem
import com.metrolist.innertube.utils.completed
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import timber.log.Timber
import java.net.ConnectException
import java.net.SocketException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.nio.channels.UnresolvedAddressException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

object YouTubeSync {
    private val _isSyncing = MutableStateFlow(false)
    val isSyncing: StateFlow<Boolean> = _isSyncing.asStateFlow()

    private val _syncStatus = MutableStateFlow("")
    val syncStatus: StateFlow<String> = _syncStatus.asStateFlow()

    private val _lastSyncTime = MutableStateFlow<Long?>(
        AccountPreferences.lastSyncTimestamp.takeIf { it > 0L }
    )
    val lastSyncTime: StateFlow<Long?> = _lastSyncTime.asStateFlow()

    // Cached home feed songs (account-personalized quick picks)
    private val _homeFeedSongs = MutableStateFlow<List<SongItem>>(emptyList())
    val homeFeedSongs: StateFlow<List<SongItem>> = _homeFeedSongs.asStateFlow()

    // Cached YouTube feedback tokens for removing songs/queries from server history
    private val historyRemoveTokens = ConcurrentHashMap<String, String>()
    @Volatile
    private var lastRemoteHistoryIds: List<String> = emptyList()
    private val removedRemoteHistoryIds: MutableSet<String> = ConcurrentHashMap.newKeySet()
    private val searchHistoryRemoveTokens = ConcurrentHashMap<String, String>()
    private val removedRemoteSearchQueries: MutableSet<String> = ConcurrentHashMap.newKeySet()
    // Cached playlist metadata from Metrolist playlist sync for remote remove/move operations
    private val playlistSetVideoIds = ConcurrentHashMap<String, MutableList<Pair<String, String>>>()
    private val playlistEditable = ConcurrentHashMap<String, Boolean>()

    private fun normalizePlaylistId(id: String): String = id.removePrefix("VL")

    private val SongItem.asMediaItem: MediaItem
        get() = MediaItem.Builder()
            .setMediaId(id)
            .setUri(id)
            .setCustomCacheKey(id)
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(title)
                    .setArtist(
                        artists
                            .mapNotNull { it.name.trim().takeIf(String::isNotEmpty) }
                            .joinToString(", ")
                            .takeIf(String::isNotEmpty)
                    )
                    .setAlbumTitle(album?.name)
                    .setArtworkUri(thumbnail.toUri())
                    .setExtras(
                        SongBundleAccessor.bundle {
                            albumId = album?.id
                            durationText = duration?.let { DateUtils.formatElapsedTime(it.toLong()) }
                            val linkedArtists = artists.mapNotNull { artist ->
                                val name = artist.name.trim().takeIf(String::isNotEmpty) ?: return@mapNotNull null
                                val id = artist.id?.takeIf(String::isNotBlank) ?: return@mapNotNull null
                                name to id
                            }
                            artistNames = linkedArtists.map { it.first }.takeIf { it.isNotEmpty() }
                            artistIds = linkedArtists.map { it.second }.takeIf { it.isNotEmpty() }
                            explicit = this@asMediaItem.explicit
                        }
                    )
                    .build()
            )
            .build()

    /** Ensure both Metrolist YouTube client and Innertube have auth credentials from preferences. */
    fun ensureAuth() {
        AccountPreferences.sanitizeStoredCredentials()
        if (AccountPreferences.innerTubeCookie.isNotBlank()) {
            YouTube.cookie = AccountPreferences.innerTubeCookie
            Innertube.cookie = AccountPreferences.innerTubeCookie
        }
        if (AccountPreferences.visitorData.isNotBlank()) {
            YouTube.visitorData = AccountPreferences.visitorData
            Innertube.visitorData = AccountPreferences.visitorData
        }
        if (AccountPreferences.dataSyncId.isNotBlank()) {
            YouTube.dataSyncId = AccountPreferences.dataSyncId
            Innertube.dataSyncId = AccountPreferences.dataSyncId
        }
        YouTube.authUser = AccountPreferences.innerTubeAuthUser
        Innertube.authUser = AccountPreferences.innerTubeAuthUser
        YouTube.useLoginForBrowse = AccountPreferences.useLoginForBrowse
    }

    private val syncScope = CoroutineScope(Dispatchers.IO)

    /** Logged in and not incognito: incognito cuts every kind of YouTube syncing. */
    internal val syncAllowed get() =
        AccountPreferences.isLoggedIn && !app.vitune.android.preferences.DataPreferences.incognitoMode
    private val syncMutex = kotlinx.coroutines.sync.Mutex()

    /** Something in the local library that YouTube Music doesn't have. */
    data class LocalOnlyItem(val kind: String, val id: String, val title: String) {
        val key get() = "$kind:$id"
    }

    private val localOnlyByKey = ConcurrentHashMap<String, LocalOnlyItem>()
    private val snoozedLocalOnly: MutableSet<String> = ConcurrentHashMap.newKeySet()
    private val _localOnly = MutableStateFlow<List<LocalOnlyItem>>(emptyList())
    val localOnly: StateFlow<List<LocalOnlyItem>> = _localOnly.asStateFlow()

    private fun publishLocalOnly() {
        _localOnly.value = localOnlyByKey.values
            .filter { it.key !in snoozedLocalOnly }
            .sortedWith(compareBy({ it.kind }, { it.title.lowercase() }))
    }

    private fun setLocalOnly(kind: String, items: List<LocalOnlyItem>) {
        localOnlyByKey.keys.removeAll { it.startsWith("$kind:") }
        items.forEach { localOnlyByKey[it.key] = it }
        publishLocalOnly()
    }

    /** "Later": don't ask again about these until the app restarts. */
    fun snoozeLocalOnly() {
        snoozedLocalOnly += _localOnly.value.map { it.key }
        publishLocalOnly()
    }

    /** upload = true adds them to YouTube Music, false removes them from the local library. */
    suspend fun resolveLocalOnly(items: List<LocalOnlyItem>, upload: Boolean) = withContext(Dispatchers.IO) {
        ensureAuth()
        items.forEach { item ->
            runCatching {
                when (item.kind) {
                    "album" ->
                        if (upload) addPending("album\t${item.id}\t1")
                        else Database.album(item.id).first()
                            ?.let { Database.upsert(it.copy(bookmarkedAt = null), emptyList()) }
                    "artist" ->
                        if (upload) addPending("artist\t${item.id}\t1")
                        else Database.artist(item.id).first()
                            ?.let { Database.upsert(it.copy(bookmarkedAt = null)) }
                    "playlist" -> {
                        val cleanId = normalizePlaylistId(item.id)
                        if (upload) {
                            addPending("psave\t$cleanId\t1")
                        } else {
                            Database.allPlaylists().first()
                                .firstOrNull { it.browseId?.let(::normalizePlaylistId) == cleanId }
                                ?.let { removed ->
                                    inTransaction {
                                        Database.clearPlaylist(removed.id)
                                        Database.delete(removed)
                                    }
                                }
                        }
                    }
                    "song" ->
                        if (upload) YouTube.likeVideo(item.id, true)
                        else Database.like(item.id, null)
                }
            }
            localOnlyByKey.remove(item.key)
        }
        if (upload) flushPending()
        publishLocalOnly()
    }

    private val ALL_SECTIONS = setOf("playlists", "albums", "artists", "liked", "history", "home")
    private val lastSectionSync = ConcurrentHashMap<String, Long>()

    /**
     * Syncs only one part of the library (e.g. "albums") - used by tab open and pull-to-refresh
     * so refreshing one tab doesn't re-download everything. Sections: playlists, albums,
     * artists, liked, history, home.
     */
    fun syncSectionAsync(
        context: Context? = null,
        section: String,
        showToast: Boolean = false,
        force: Boolean = false
    ) {
        if (!syncAllowed) return
        val now = System.currentTimeMillis()
        if (!force && now - (lastSectionSync[section] ?: 0L) < 30_000L) return
        lastSectionSync[section] = now
        if (force) {
            // an explicit refresh asks again about things the user postponed
            snoozedLocalOnly.clear()
            publishLocalOnly()
        }
        syncScope.launch { syncAll(context, showToast = showToast, sections = setOf(section)) }
    }

    /**
     * Push a like/unlike action to YouTube Music immediately in background.
     * Called when the user taps the heart button in player, menu, or notifications.
     * [liked] = true means the song is now liked; false means unliked.
     */
    fun pushLikeToYouTube(videoId: String, liked: Boolean) {
        if (!syncAllowed) return
        val op = "like\t$videoId\t${if (liked) 1 else 0}"
        addPending(op)
        syncScope.launch {
            ensureAuth()
            runCatching {
                YouTube.likeVideo(videoId, liked)
            }.onSuccess { result ->
                if (result.isSuccess) removePending(op)
                else Timber.w(result.exceptionOrNull(), "Failed to push like/unlike: $videoId liked=$liked")
            }.onFailure { e ->
                if (e is CancellationException) throw e
                Timber.w(e, "Failed to push like/unlike to YouTube: $videoId liked=$liked")
            }
        }
    }

    internal fun formatSyncError(e: Throwable?): String {
        if (e == null) return "unknown error"
        val chain = generateSequence(e) { it.cause }.take(8).toList()
        if (chain.any {
                it is UnknownHostException || it is UnresolvedAddressException ||
                    it is SocketTimeoutException || it is SocketException || it is ConnectException
            }
        ) return "Network/DNS unavailable"
        val msg = chain.firstNotNullOfOrNull { it.message?.takeIf(String::isNotBlank) }.orEmpty()
        return when {
            "401" in msg || "UNAUTHENTICATED" in msg -> "Session expired (sign in again)"
            "403" in msg -> "Access denied by YouTube (403)"
            "429" in msg -> "Rate limited by YouTube (429)"
            msg.isNotBlank() -> "${e.javaClass.simpleName}: $msg"
            else -> e.javaClass.simpleName
        }
    }

    // ---- Offline queue: changes made while offline / failed are replayed later ----
    private val pendingLock = Any()

    private fun pendingOps(): MutableList<String> =
        AccountPreferences.pendingSync.split('\n').filter { it.isNotBlank() }.toMutableList()

    private fun addPending(op: String) = synchronized(pendingLock) {
        val ops = pendingOps()
        // a newer op for the same target replaces the older one
        val target = op.split('\t').take(2)
        val kind = target.getOrNull(0)
        val id = target.getOrNull(1)
        if (kind == "padd" && id != null) {
            ops.removeAll { it.startsWith("prem\t$id\t") }
        } else if (kind == "prem" && id != null && ops.removeAll { it.startsWith("padd\t$id\t") }) {
            AccountPreferences.pendingSync = ops.joinToString("\n")
            return@synchronized
        }
        ops.removeAll { it.split('\t').take(2) == target }
        ops += op.split('\t').take(3).joinToString("\t") + "\t" + System.currentTimeMillis()
        AccountPreferences.pendingSync = ops.joinToString("\n")
    }

    private fun removePending(op: String) = synchronized(pendingLock) {
        val key = op.split('\t').take(3)
        AccountPreferences.pendingSync =
            pendingOps().filter { it.split('\t').take(3) != key }.joinToString("\n")
    }

    /** Targets changed in the last few minutes and probably still on their way to YouTube. */
    private fun pendingTargets(kind: String): Set<String> = synchronized(pendingLock) {
        val recent = System.currentTimeMillis() - 3 * 60 * 1000L
        pendingOps().mapNotNull {
            val p = it.split('\t')
            val at = p.getOrNull(3)?.toLongOrNull() ?: 0L
            if (p.size >= 3 && p[0] == kind && at >= recent) p[1] else null
        }.toSet()
    }

    private fun keySet(raw: String) = raw.split('\n').filter { it.isNotBlank() }.toSet()

    /**
     * Same rule Metrolist uses (LibraryViewModel.synchronizeRemote): only items that were
     * previously seen on YouTube and are missing in two consecutive complete refreshes get
     * unbookmarked locally. Items that only ever existed locally are never removed, and
     * choices still waiting to be pushed win over the remote state.
     */
    private suspend fun reconcileLibrary(
        kind: String,
        remoteIds: Set<String>,
        local: Map<String, String>,
        pendingChoices: Set<String>,
        unbookmark: suspend (String) -> Unit
    ) {
        val prefix = "$kind:"
        val allRemote = keySet(AccountPreferences.lastRemoteKeys)
        val allPending = keySet(AccountPreferences.pendingRemovalKeys)
        val previousRemote = allRemote.filter { it.startsWith(prefix) }.toSet()
        val previousPending = allPending.filter { it.startsWith(prefix) }.toSet()
        val current = remoteIds.map { prefix + it }.toSet()
        val absent = previousRemote - current
        // Metrolist rule: require two consecutive completed refreshes before unbookmarking locally
        val confirmed = absent.intersect(previousPending)
        local.keys.forEach { id ->
            if ((prefix + id) in confirmed && id !in remoteIds && id !in pendingChoices) unbookmark(id)
        }
        AccountPreferences.lastRemoteKeys =
            (allRemote.filterNot { it.startsWith(prefix) } + (previousRemote - confirmed) + current).joinToString("\n")
        AccountPreferences.pendingRemovalKeys =
            (allPending.filterNot { it.startsWith(prefix) } + (absent - confirmed)).joinToString("\n")

        // Whatever is still only local (never seen on YouTube) is offered for upload / removal
        val awaiting = absent - confirmed
        setLocalOnly(
            kind,
            local.filter { (id, _) ->
                id !in remoteIds && id !in pendingChoices &&
                    (prefix + id) !in awaiting && (prefix + id) !in confirmed
            }.map { (id, title) -> LocalOnlyItem(kind, id, title) }
        )
    }

    private suspend fun pushArtist(channelId: String, bookmarked: Boolean): Boolean =
        YouTube.subscribeChannel(channelId, bookmarked).isSuccess

    private suspend fun pushAlbum(albumBrowseId: String, bookmarked: Boolean): Boolean {
        val playlistId = if (albumBrowseId.startsWith("OLAK5uy_")) albumBrowseId
        else YouTube.album(albumBrowseId).getOrNull()?.album?.playlistId
        if (playlistId.isNullOrBlank()) return false
        return YouTube.likePlaylist(playlistId, bookmarked).isSuccess
    }

    /** Replays queued artist/album bookmark changes. Safe to call anytime. */
    suspend fun flushPending() = withContext(Dispatchers.IO) {
        if (!syncAllowed) return@withContext
        val ops = synchronized(pendingLock) { pendingOps() }
        if (ops.isEmpty()) return@withContext
        ensureAuth()
        ops.forEach { op ->
            val p = op.split('\t')
            if (p.size < 3) { removePending(op); return@forEach }
            val on = p[2] == "1"
            val ok = when (p[0]) {
                "artist" -> runCatching { pushArtist(p[1], on) }.getOrDefault(false)
                "album" -> runCatching { pushAlbum(p[1], on) }.getOrDefault(false)
                "like" -> runCatching { YouTube.likeVideo(p[1], on).isSuccess }.getOrDefault(false)
                "pcreate", "padd" -> runCatching { flushPlaylistOp(p[0], p[1]) }.getOrDefault(false)
                "prename" -> runCatching { flushPlaylistRename(p[1], p[2]) }.getOrDefault(false)
                "psave" -> runCatching {
                    val cleanId = normalizePlaylistId(p[1])
                    val saved = YouTube.likePlaylist(cleanId, on).isSuccess
                    if (saved && on) {
                        val key = "playlist:$cleanId"
                        AccountPreferences.lastRemoteKeys = (keySet(AccountPreferences.lastRemoteKeys) + key).joinToString("\n")
                        AccountPreferences.pendingRemovalKeys = (keySet(AccountPreferences.pendingRemovalKeys) - key).joinToString("\n")
                    }
                    saved
                }.getOrDefault(false)
                "pdel" -> runCatching { YouTube.deletePlaylist(normalizePlaylistId(p[1])).isSuccess }.getOrDefault(false)
                "prem" -> runCatching { flushPlaylistRemove(p[1]) }.getOrDefault(false)
                "pmove" -> runCatching { flushPlaylistMove(p[1], p[2].toIntOrNull() ?: -1) }.getOrDefault(false)
                else -> true // searches are handled by syncSearchHistory
            }
            if (ok && p[0] != "search") removePending(op)
        }
    }

    // ---- Local playlists -> YouTube Music ----
    private val localOnlyNames: MutableSet<String> = ConcurrentHashMap.newKeySet()

    /** The playlist about to be created with this name stays on this device only. */
    fun markNextPlaylistLocalOnly(name: String) {
        localOnlyNames += name
    }

    fun isPlaylistLocalOnly(id: Long) =
        AccountPreferences.localOnlyPlaylists.split(',').contains(id.toString())

    private fun setPlaylistLocalOnly(id: Long, on: Boolean) = synchronized(pendingLock) {
        val ids = AccountPreferences.localOnlyPlaylists.split(',').filter { it.isNotBlank() }.toMutableSet()
        if (on) ids += id.toString() else ids -= id.toString()
        AccountPreferences.localOnlyPlaylists = ids.joinToString(",")
    }

    /** Call after songs were added to a local playlist (or after creating one, with no songs). */
    fun onPlaylistSongsAdded(playlistId: Long, videoIds: List<String>) {
        if (!syncAllowed) return
        syncScope.launch { runCatching { pushPlaylistSongs(playlistId, videoIds) } }
    }

    /** Turns syncing on for a playlist that was kept local: creates it on YouTube Music and uploads it. */
    fun syncPlaylistToYouTube(playlistId: Long) {
        setPlaylistLocalOnly(playlistId, false)
        onPlaylistSongsAdded(playlistId, emptyList())
    }

    /** Sync playlist rename to YouTube Music; queued when offline. */
    fun onPlaylistRenamed(playlistId: Long, browseId: String?, newName: String) {
        if (!syncAllowed || isPlaylistLocalOnly(playlistId)) return
        val cleanName = newName.replace('\t', ' ').replace('\n', ' ').trim()
        if (cleanName.isBlank()) return
        val op = "prename\t$playlistId\t$cleanName"
        addPending(op)
        syncScope.launch {
            ensureAuth()
            if (flushPlaylistRename(playlistId.toString(), cleanName, browseId)) removePending(op)
        }
    }

    /** Sync playlist deletion to YouTube Music; queued when offline. */
    fun onPlaylistDeleted(playlistId: Long, browseId: String?) {
        if (!syncAllowed || isPlaylistLocalOnly(playlistId) || browseId.isNullOrBlank()) return
        val cleanId = normalizePlaylistId(browseId)
        playlistSetVideoIds.remove(cleanId)
        playlistEditable.remove(cleanId)
        val op = "pdel\t$cleanId\t1"
        addPending(op)
        syncScope.launch {
            ensureAuth()
            if (runCatching { YouTube.deletePlaylist(cleanId).isSuccess }.getOrDefault(false)) removePending(op)
        }
    }

    /** Sync song removal from an editable YouTube Music playlist; queued when offline. */
    fun onPlaylistSongRemoved(playlistId: Long, browseId: String?, videoId: String, position: Int) {
        if (!syncAllowed || isPlaylistLocalOnly(playlistId)) return
        val op = "prem\t$playlistId|$videoId\t$position"
        addPending(op)
        syncScope.launch {
            ensureAuth()
            if (flushPlaylistRemove("$playlistId|$videoId", browseId)) removePending(op)
        }
    }

    /** Sync song reorder in an editable YouTube Music playlist; queued when offline. */
    fun onPlaylistSongMoved(playlistId: Long, browseId: String?, fromPosition: Int, toPosition: Int) {
        if (!syncAllowed || isPlaylistLocalOnly(playlistId) || fromPosition == toPosition) return
        val target = "$playlistId|$fromPosition"
        val op = "pmove\t$target\t$toPosition"
        addPending(op)
        syncScope.launch {
            ensureAuth()
            if (flushPlaylistMove(target, toPosition, browseId)) removePending(op)
        }
    }

    private suspend fun flushPlaylistRename(
        playlistIdStr: String,
        newName: String,
        knownBrowseId: String? = null
    ): Boolean {
        val playlistId = playlistIdStr.toLongOrNull() ?: return true
        val playlist = Database.allPlaylists().first().firstOrNull { it.id == playlistId } ?: return true
        val browseId = knownBrowseId ?: playlist.browseId ?: return false
        return YouTube.renamePlaylist(normalizePlaylistId(browseId), newName).isSuccess
    }

    private suspend fun flushPlaylistRemove(target: String, knownBrowseId: String? = null): Boolean {
        val playlistId = target.substringBefore('|').toLongOrNull() ?: return true
        val videoId = target.substringAfter('|', "")
        if (videoId.isBlank()) return true
        val playlist = Database.allPlaylists().first().firstOrNull { it.id == playlistId } ?: return true
        val browseId = knownBrowseId ?: playlist.browseId ?: return false
        val cleanId = normalizePlaylistId(browseId)
        if (playlistEditable[cleanId] == false) return true
        var entries = playlistSetVideoIds[cleanId]
        if (entries.isNullOrEmpty()) {
            syncPlaylistInternal(playlistId, browseId).getOrElse { return false }
            entries = playlistSetVideoIds[cleanId]
        }
        val match = entries?.firstOrNull { it.first == videoId } ?: return true
        val ok = YouTube.removeFromPlaylist(cleanId, videoId, match.second).isSuccess
        if (ok) entries.remove(match)
        return ok
    }

    private suspend fun flushPlaylistMove(
        target: String,
        toPosition: Int,
        knownBrowseId: String? = null
    ): Boolean {
        if (toPosition < 0) return true
        val playlistId = target.substringBefore('|').toLongOrNull() ?: return true
        val fromPosition = target.substringAfter('|', "").toIntOrNull() ?: return true
        val playlist = Database.allPlaylists().first().firstOrNull { it.id == playlistId } ?: return true
        val browseId = knownBrowseId ?: playlist.browseId ?: return false
        val cleanId = normalizePlaylistId(browseId)
        if (playlistEditable[cleanId] == false) return true
        var entries = playlistSetVideoIds[cleanId]
        if (entries.isNullOrEmpty()) {
            syncPlaylistInternal(playlistId, browseId).getOrElse { return false }
            entries = playlistSetVideoIds[cleanId] ?: return false
        }
        if (fromPosition !in entries.indices) return true
        val moved = entries.removeAt(fromPosition)
        val insertAt = toPosition.coerceIn(0, entries.size)
        val successor = entries.getOrNull(insertAt)?.second
        val ok = YouTube.moveSongPlaylist(cleanId, moved.second, successor).isSuccess
        if (ok) entries.add(insertAt, moved) else entries.add(fromPosition, moved)
        return ok
    }

    private suspend fun pushPlaylistSongs(playlistId: Long, videoIds: List<String>) {
        ensureAuth()
        val playlist = Database.allPlaylists().first().firstOrNull { it.id == playlistId } ?: return
        if (localOnlyNames.remove(playlist.name)) setPlaylistLocalOnly(playlistId, true)
        if (isPlaylistLocalOnly(playlistId)) return

        val browseId = playlist.browseId
        if (browseId == null) {
            val remoteId = runCatching { YouTube.createPlaylist(playlist.name) }.getOrNull()
            if (remoteId.isNullOrBlank()) {
                addPending("pcreate\t$playlistId\t1")
                videoIds.forEach { addPending("padd\t$playlistId|$it\t1") }
                return
            }
            Database.update(playlist.copy(browseId = "VL$remoteId"))
            // upload everything that is already in it (includes videoIds)
            Database.playlistSongs(playlistId).first().forEach { song ->
                if (!runCatching { YouTube.addToPlaylist(remoteId, song.id).isSuccess }.getOrDefault(false)) {
                    addPending("padd\t$playlistId|${song.id}\t1")
                }
            }
            return
        }

        val rawId = normalizePlaylistId(browseId)
        videoIds.forEach { id ->
            if (!runCatching { YouTube.addToPlaylist(rawId, id).isSuccess }.getOrDefault(false)) {
                addPending("padd\t$playlistId|$id\t1")
            }
        }
    }

    private suspend fun flushPlaylistOp(kind: String, target: String): Boolean {
        val playlistId = target.substringBefore('|').toLongOrNull() ?: return true
        val playlist = Database.allPlaylists().first().firstOrNull { it.id == playlistId } ?: return true
        if (isPlaylistLocalOnly(playlistId)) return true
        if (kind == "pcreate" || playlist.browseId == null) {
            pushPlaylistSongs(playlistId, emptyList())
            return Database.allPlaylists().first().firstOrNull { it.id == playlistId }?.browseId != null
        }
        val videoId = target.substringAfter('|', "")
        if (videoId.isBlank()) return true
        return runCatching { YouTube.addToPlaylist(normalizePlaylistId(playlist.browseId), videoId).isSuccess }
            .getOrDefault(false)
    }

    /** Subscribe/unsubscribe on YouTube Music; queued for later when offline. */
    fun pushArtistBookmark(channelId: String, bookmarked: Boolean) {
        if (!syncAllowed) return
        val op = "artist\t$channelId\t${if (bookmarked) 1 else 0}"
        addPending(op)
        syncScope.launch {
            ensureAuth()
            if (runCatching { pushArtist(channelId, bookmarked) }.getOrDefault(false)) removePending(op)
        }
    }

    /** Save/unsave an album on YouTube Music; queued for later when offline. */
    fun pushAlbumBookmark(albumBrowseId: String, bookmarked: Boolean) {
        if (!syncAllowed) return
        val op = "album\t$albumBrowseId\t${if (bookmarked) 1 else 0}"
        addPending(op)
        syncScope.launch {
            ensureAuth()
            if (runCatching { pushAlbum(albumBrowseId, bookmarked) }.getOrDefault(false)) removePending(op)
        }
    }

    /** Called when a search is made locally so it can reach YouTube even if made offline. */
    fun recordSearch(query: String) {
        if (!syncAllowed) return
        addPending("search\t${query.replace('\n', ' ').replace('\t', ' ')}\t1")
    }

    private var lastNetworkSync = 0L

    /** Syncs now (if online) and again every time connectivity returns. */
    fun registerNetworkCallback(context: Context) {
        val app = context.applicationContext
        // history reporting / requests need the cookie even when the first sync is offline
        runCatching { ensureAuth() }
        runCatching {
            val cm = app.getSystemService(android.net.ConnectivityManager::class.java)
            cm.registerDefaultNetworkCallback(object : android.net.ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: android.net.Network) {
                    val now = System.currentTimeMillis()
                    if (!syncAllowed || now - lastNetworkSync < 60_000L) return
                    lastNetworkSync = now
                    syncScope.launch {
                        flushPending()
                        syncAll(app, showToast = false)
                    }
                }
            })
        }.onFailure { syncAllAsync(app, showToast = false) }
    }

    /**
     * Non-suspending async full sync that launches on the persistent [syncScope].
     * Survives screen dismissals and navigation transitions safely.
     */
    fun syncAllAsync(context: Context? = null, showToast: Boolean = false) {
        if (!syncAllowed) return
        syncScope.launch {
            syncAll(context, showToast = showToast)
        }
    }

    /**
     * Automatically triggers a sync if library is empty or last sync was > 15 minutes ago.
     */
    fun syncPlaylistsIfNeeded(context: Context? = null) {
        if (!syncAllowed) return
        syncScope.launch {
            val lastSync = _lastSyncTime.value ?: AccountPreferences.lastSyncTimestamp
            val existing = runCatching { Database.allPlaylists().first() }.getOrElse { emptyList() }
            if (existing.isEmpty() || System.currentTimeMillis() - lastSync > 15 * 60 * 1000L) {
                syncAll(context, showToast = false)
            }
        }
    }

    /**
     * Sync a single playlist by ID and browseId (e.g. from LocalPlaylistSongs).
     * Works with both clean playlist ID ("PL...") and browseId ("VLPL...").
     */
    suspend fun syncPlaylist(playlistId: Long, browseId: String): Boolean =
        syncPlaylistDetailed(playlistId, browseId).isSuccess

    internal suspend fun syncPlaylistDetailed(playlistId: Long, browseId: String): Result<Int> =
        withContext(Dispatchers.IO) {
            ensureAuth()
            syncPlaylistInternal(playlistId, browseId)
        }

    private suspend fun syncPlaylistInternal(
        playlistId: Long,
        browseId: String,
        remoteMeta: PlaylistItem? = null
    ): Result<Int> = runCatching {
        ensureAuth()
        val cleanId = normalizePlaylistId(browseId)
        val playlistPage = YouTube.playlist(cleanId).completed().getOrThrow()
        val songs = playlistPage.songs
        playlistEditable[cleanId] = playlistPage.playlist.isEditable
        playlistSetVideoIds[cleanId] = songs.mapNotNull { song ->
            song.setVideoId?.takeIf(String::isNotBlank)?.let { song.id to it }
        }.toMutableList()

        // Keep local playlist name/thumbnail in sync unless a local rename is still queued
        val hasPendingRename = playlistId.toString() in pendingTargets("prename")
        val currentPlaylist = Database.allPlaylists().first().firstOrNull { it.id == playlistId }
        if (currentPlaylist != null) {
            val remoteTitle = (remoteMeta?.title ?: playlistPage.playlist.title).takeIf { it.isNotBlank() }
            val remoteThumb = (remoteMeta?.thumbnail ?: playlistPage.playlist.thumbnail)?.takeIf { it.isNotBlank() }
            val updatedName = if (!hasPendingRename && remoteTitle != null) remoteTitle else currentPlaylist.name
            val updatedThumb = remoteThumb ?: currentPlaylist.thumbnail
            val normalizedBrowseId = "VL$cleanId"
            if (updatedName != currentPlaylist.name || updatedThumb != currentPlaylist.thumbnail || currentPlaylist.browseId != normalizedBrowseId) {
                Database.update(
                    currentPlaylist.copy(
                        name = updatedName,
                        thumbnail = updatedThumb,
                        browseId = normalizedBrowseId
                    )
                )
            }
        }

        val hasPendingAdds = synchronized(pendingLock) {
            pendingOps().any { it.startsWith("padd\t$playlistId|") || it.startsWith("pcreate\t$playlistId\t") }
        }
        if (songs.isEmpty() && hasPendingAdds) {
            return@runCatching 0
        }
        val existingIds = Database.playlistSongs(playlistId).first().map { it.id }
        val remoteIds = songs.map { it.id }
        if (existingIds != remoteIds) {
            inTransaction {
                Database.clearPlaylist(playlistId)
                val mediaItems = songs.map { it.asMediaItem }
                mediaItems.forEach { Database.insert(it) }
                Database.insertSongPlaylistMaps(
                    mediaItems.mapIndexed { idx, item ->
                        SongPlaylistMap(songId = item.mediaId, playlistId = playlistId, position = idx)
                    }
                )
            }
        }
        songs.size
    }.onFailure { e ->
        if (e is CancellationException) throw e
        Timber.w(e, "Failed to sync playlist $browseId")
    }

    /**
     * Fetch personalized home feed from the account and convert to Innertube.RelatedPage.
     * Contains user's Quick Picks, Listen Again, Mixes, Recommended Albums, Similar Artists.
     */
    suspend fun fetchAccountHomeFeed(): Innertube.RelatedPage? = withContext(Dispatchers.IO) {
        if (!AccountPreferences.isLoggedIn) return@withContext null
        ensureAuth()
        runCatching {
            val homePage = YouTube.home().getOrNull() ?: return@runCatching null
            val songs = mutableListOf<Innertube.SongItem>()
            val albums = mutableListOf<Innertube.AlbumItem>()
            val playlists = mutableListOf<Innertube.PlaylistItem>()
            val artists = mutableListOf<Innertube.ArtistItem>()

            homePage.sections.forEach { section ->
                section.items.forEach { ytItem ->
                    when (ytItem) {
                        is SongItem -> {
                            songs.add(
                                Innertube.SongItem(
                                    info = Innertube.Info(
                                        name = ytItem.title,
                                        endpoint = NavigationEndpoint.Endpoint.Watch(videoId = ytItem.id)
                                    ),
                                    authors = ytItem.artists
                                        .filter { it.name.isNotBlank() }
                                        .map { artist ->
                                            Innertube.Info(
                                                name = artist.name.trim(),
                                                endpoint = artist.id?.let { NavigationEndpoint.Endpoint.Browse(browseId = it) }
                                            )
                                        }
                                        .takeIf { it.isNotEmpty() },
                                    album = ytItem.album?.let { alb ->
                                        Innertube.Info(
                                            name = alb.name,
                                            endpoint = NavigationEndpoint.Endpoint.Browse(browseId = alb.id)
                                        )
                                    },
                                    durationText = ytItem.duration?.let { DateUtils.formatElapsedTime(it.toLong()) },
                                    explicit = ytItem.explicit,
                                    thumbnail = Thumbnail(url = ytItem.thumbnail, height = null, width = null)
                                )
                            )
                        }
                        is com.metrolist.innertube.models.AlbumItem -> {
                            albums.add(
                                Innertube.AlbumItem(
                                    info = Innertube.Info(
                                        name = ytItem.title,
                                        endpoint = NavigationEndpoint.Endpoint.Browse(browseId = ytItem.browseId)
                                    ),
                                    authors = ytItem.artists?.map { artist ->
                                        Innertube.Info(
                                            name = artist.name,
                                            endpoint = artist.id?.let { NavigationEndpoint.Endpoint.Browse(browseId = it) }
                                        )
                                    },
                                    year = ytItem.year?.toString(),
                                    thumbnail = Thumbnail(url = ytItem.thumbnail, height = null, width = null)
                                )
                            )
                        }
                        is com.metrolist.innertube.models.PlaylistItem -> {
                            val browseId = if (ytItem.id.startsWith("VL")) ytItem.id else "VL${ytItem.id}"
                            playlists.add(
                                Innertube.PlaylistItem(
                                    info = Innertube.Info(
                                        name = ytItem.title,
                                        endpoint = NavigationEndpoint.Endpoint.Browse(browseId = browseId)
                                    ),
                                    channel = ytItem.author?.let { artist ->
                                        Innertube.Info(
                                            name = artist.name,
                                            endpoint = artist.id?.let { NavigationEndpoint.Endpoint.Browse(browseId = it) }
                                        )
                                    },
                                    songCount = null,
                                    thumbnail = ytItem.thumbnail?.let { Thumbnail(url = it, height = null, width = null) }
                                )
                            )
                        }
                        is com.metrolist.innertube.models.ArtistItem -> {
                            artists.add(
                                Innertube.ArtistItem(
                                    info = Innertube.Info(
                                        name = ytItem.title,
                                        endpoint = NavigationEndpoint.Endpoint.Browse(browseId = ytItem.id)
                                    ),
                                    subscribersCountText = null,
                                    thumbnail = ytItem.thumbnail?.let { Thumbnail(url = it, height = null, width = null) }
                                )
                            )
                        }
                        else -> Unit
                    }
                }
            }

            Innertube.RelatedPage(
                songs = songs.distinctBy { it.key }.take(40).ifEmpty { null },
                albums = albums.distinctBy { it.key }.take(20).ifEmpty { null },
                playlists = playlists.distinctBy { it.key }.take(20).ifEmpty { null },
                artists = artists.distinctBy { it.key }.take(20).ifEmpty { null }
            )
        }.getOrNull()
    }

    /**
     * Fetch personalized home feed songs from the account.
     * Returns the flat list of SongItem from all home sections (quick picks, etc.)
     */
    suspend fun fetchHomeFeedSongs(): List<SongItem> = withContext(Dispatchers.IO) {
        if (!AccountPreferences.isLoggedIn) return@withContext emptyList()
        ensureAuth()
        runCatching {
            val homePage = YouTube.home().getOrNull() ?: return@runCatching emptyList()
            homePage.sections
                .flatMap { it.items }
                .filterIsInstance<SongItem>()
                .distinctBy { it.id }
                .take(40)
        }.getOrElse { e ->
            Timber.w(e, "Failed to fetch home feed songs")
            emptyList()
        }.also { songs ->
            _homeFeedSongs.value = songs
        }
    }

    /**
     * Full sync: playlists + liked songs pull from YTM account.
     * Also pushes local likes to account and pre-fetches home feed.
     */
    suspend fun syncAll(
        context: Context? = null,
        showToast: Boolean = false,
        sections: Set<String> = ALL_SECTIONS
    ): Result<String> = withContext(Dispatchers.IO) {
        if (!syncAllowed) {
            return@withContext Result.failure(IllegalStateException("Not logged in to YouTube Music"))
        }
        // Wait for a running sync instead of dropping this one (a tab's playlist sync used to
        // swallow the startup sync, so albums/artists never refreshed).
        syncMutex.lock()
        _isSyncing.value = true
        _syncStatus.value = "Fetching library..."

        try {
            runCatching { ensureAuth() }
            runCatching { flushPending() }
            var playlistCount = 0
            var albumCount = 0
            var artistCount = 0
            var songCount = 0
            val sectionErrors = mutableListOf<String>()
            var playlistsFetchOk = false

            // 1. Fetch user's YouTube Music playlists (both liked and created/library playlists)
            if ("playlists" in sections) {
                val likedRes = runCatching {
                    YouTube.library("FEmusic_liked_playlists").completed().getOrThrow().items.filterIsInstance<PlaylistItem>()
                }.onFailure { Timber.w(it, "Failed to fetch FEmusic_liked_playlists") }
                val likedPlaylists = likedRes.getOrElse { emptyList() }

                val fallbackRes = if (likedPlaylists.isEmpty()) {
                    runCatching {
                        YouTube.library("FEmusic_library_corpus_playlists").completed().getOrThrow().items.filterIsInstance<PlaylistItem>()
                    }.recoverCatching {
                        YouTube.library("FEmusic_library_landing").completed().getOrThrow().items.filterIsInstance<PlaylistItem>()
                    }.onFailure { Timber.w(it, "Failed to fetch fallback library playlists") }
                } else null
                val corpusPlaylists = fallbackRes?.getOrElse { emptyList() }.orEmpty()

                playlistsFetchOk = likedRes.isSuccess || (fallbackRes?.isSuccess == true)
                if (!playlistsFetchOk) {
                    val cause = likedRes.exceptionOrNull() ?: fallbackRes?.exceptionOrNull()
                    sectionErrors += "playlists (${formatSyncError(cause)})"
                } else {
                    val playlistItems = (likedPlaylists + corpusPlaylists)
                        .distinctBy { normalizePlaylistId(it.id) }
                        .filterNot { normalizePlaylistId(it.id).equals("LM", ignoreCase = true) }
                    val existingPlaylists = Database.allPlaylists().first().toMutableList()
                    val duplicateLiked = existingPlaylists.filter {
                        it.browseId.equals("VLLM", ignoreCase = true) ||
                            it.browseId.equals("LM", ignoreCase = true)
                    }
                    if (duplicateLiked.isNotEmpty()) {
                        inTransaction {
                            duplicateLiked.forEach { dup ->
                                Database.clearPlaylist(dup.id)
                                Database.delete(dup)
                            }
                        }
                        existingPlaylists.removeAll(duplicateLiked.toSet())
                    }

                    val remoteCleanIds = mutableSetOf<String>()
                    playlistItems.forEachIndexed { index, playlistItem ->
                        try {
                            _syncStatus.value = "Syncing playlist ${index + 1}/${playlistItems.size}..."
                            val cleanId = normalizePlaylistId(playlistItem.id)
                            val browseId = "VL$cleanId"
                            remoteCleanIds += cleanId
                            // Match strictly by normalized browseId first; only adopt an unlinked non-local-only playlist by title
                            val localPlaylist = existingPlaylists.find {
                                it.browseId?.let(::normalizePlaylistId) == cleanId
                            } ?: existingPlaylists.find {
                                it.browseId.isNullOrBlank() &&
                                    !isPlaylistLocalOnly(it.id) &&
                                    it.name.trim().equals(playlistItem.title.trim(), ignoreCase = true)
                            }?.let { unlinked ->
                                val linked = unlinked.copy(
                                    browseId = browseId,
                                    thumbnail = unlinked.thumbnail ?: playlistItem.thumbnail
                                )
                                runCatching { Database.update(linked) }
                                val idx = existingPlaylists.indexOfFirst { it.id == unlinked.id }
                                if (idx >= 0) existingPlaylists[idx] = linked
                                linked
                            } ?: run {
                                val newId = Database.insert(
                                    Playlist(
                                        name = playlistItem.title,
                                        browseId = browseId,
                                        thumbnail = playlistItem.thumbnail
                                    )
                                ).takeIf { it > 0 } ?: (Database.playlistByBrowseId(browseId).first()?.id ?: 0L)
                                val created = Playlist(id = newId, name = playlistItem.title, browseId = browseId, thumbnail = playlistItem.thumbnail)
                                existingPlaylists.add(created)
                                created
                            }

                            if (localPlaylist.id > 0L) {
                                syncPlaylistInternal(localPlaylist.id, browseId, playlistItem)
                                    .onSuccess { count ->
                                        playlistCount++
                                        songCount += count
                                    }
                                    .onFailure { e ->
                                        Timber.w(e, "Failed to sync playlist: ${playlistItem.title}")
                                    }
                            }
                        } catch (e: Exception) {
                            if (e is CancellationException) throw e
                            Timber.w(e, "Failed to sync playlist: ${playlistItem.title}")
                        }
                    }

                    // Two-strike reconcile deleted remote playlists (never removes local-only or pending-create playlists)
                    val pendingCreateOrAdd = synchronized(pendingLock) {
                        pendingOps().mapNotNull { op ->
                            val p = op.split('\t')
                            if (p.size >= 2 && (p[0] == "pcreate" || p[0] == "padd")) p[1].substringBefore('|').toLongOrNull()
                            else null
                        }.toSet()
                    }
                    val linkedLocal = existingPlaylists.filter {
                        it.browseId != null && !isPlaylistLocalOnly(it.id) && it.id !in pendingCreateOrAdd
                    }
                    val pendingSaves = synchronized(pendingLock) {
                        pendingOps().mapNotNull { op ->
                            val p = op.split('\t')
                            if (p.size >= 2 && p[0] == "psave") normalizePlaylistId(p[1]) else null
                        }.toSet()
                    }
                    reconcileLibrary(
                        kind = "playlist",
                        remoteIds = remoteCleanIds,
                        local = linkedLocal.associate { normalizePlaylistId(it.browseId!!) to it.name },
                        pendingChoices = pendingSaves
                    ) { removedCleanId ->
                        linkedLocal.firstOrNull { normalizePlaylistId(it.browseId!!) == removedCleanId }?.let { removed ->
                            inTransaction {
                                Database.clearPlaylist(removed.id)
                                Database.delete(removed)
                            }
                        }
                    }
                }
            }

            var libraryFetchFailed = false
            var lastLibraryError: Throwable? = null
            suspend fun fetchLibraryItems(browseId: String): List<com.metrolist.innertube.models.YTItem> {
                val pageResult = YouTube.library(browseId)
                val page = pageResult.getOrElse { e ->
                    if (e is CancellationException) throw e
                    libraryFetchFailed = true
                    lastLibraryError = e
                    return emptyList()
                }
                val collected = page.items.toMutableList()
                var continuation = page.continuation
                val seen = mutableSetOf<String>()
                var count = 0
                while (continuation != null && count++ < 50 && seen.add(continuation)) {
                    val next = YouTube.libraryContinuation(continuation, isUploaded = page.isUploaded).getOrElse { e ->
                        if (e is CancellationException) throw e
                        libraryFetchFailed = true
                        lastLibraryError = e
                        break
                    }
                    collected += next.items
                    continuation = next.continuation
                }
                return collected
            }

            // 1b. Fetch and bookmark saved albums from YouTube Music library
            if ("albums" in sections) try {
                _syncStatus.value = "Syncing albums..."
                libraryFetchFailed = false
                lastLibraryError = null
                val libraryAlbums = fetchLibraryItems("FEmusic_liked_albums")
                    .filterIsInstance<com.metrolist.innertube.models.AlbumItem>()
                    .distinctBy { it.browseId }

                if (libraryAlbums.isNotEmpty()) {
                    val syncTime = System.currentTimeMillis()
                    val existingMap = libraryAlbums.associate { item ->
                        item.browseId to runCatching { Database.album(item.browseId).first() }.getOrNull()
                    }
                    inTransaction {
                        libraryAlbums.forEach { albumItem ->
                            val existing = existingMap[albumItem.browseId]
                            val album = Album(
                                id = albumItem.browseId,
                                title = albumItem.title.ifBlank { existing?.title },
                                description = existing?.description,
                                thumbnailUrl = albumItem.thumbnail.takeIf { it.isNotBlank() } ?: existing?.thumbnailUrl,
                                year = albumItem.year?.toString() ?: existing?.year,
                                authorsText = albumItem.artists?.joinToString(", ") { it.name }?.takeIf { it.isNotBlank() }
                                    ?: existing?.authorsText,
                                shareUrl = existing?.shareUrl,
                                timestamp = existing?.timestamp ?: syncTime,
                                bookmarkedAt = existing?.bookmarkedAt ?: syncTime,
                                otherInfo = existing?.otherInfo
                            )
                            Database.upsert(album, emptyList())
                            albumCount++
                        }
                    }
                }

                if (!libraryFetchFailed) {
                    reconcileLibrary(
                        kind = "album",
                        remoteIds = libraryAlbums.map { it.browseId }.toSet(),
                        local = Database.albumsByRowIdAsc().first().associate { it.id to (it.title ?: it.id) },
                        pendingChoices = pendingTargets("album")
                    ) { id ->
                        Database.albumsByRowIdAsc().first().firstOrNull { it.id == id }
                            ?.let { Database.upsert(it.copy(bookmarkedAt = null), emptyList()) }
                    }
                } else {
                    sectionErrors += "albums (${formatSyncError(lastLibraryError)})"
                }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                Timber.w(e, "Failed to sync albums")
                sectionErrors += "albums (${formatSyncError(e)})"
            }

            // 1c. Fetch and bookmark only subscribed artists from YouTube Music library
            if ("artists" in sections) try {
                _syncStatus.value = "Syncing artists..."
                libraryFetchFailed = false
                lastLibraryError = null
                val rawArtists = fetchLibraryItems("FEmusic_library_corpus_artists")
                    .filterIsInstance<com.metrolist.innertube.models.ArtistItem>()
                val libraryArtists = rawArtists
                    .map { item -> item.copy(id = item.id.removePrefix("MPLA")) }
                    .filter { it.id.startsWith("UC") && it.title.isNotBlank() }
                    .distinctBy { it.id }

                if (!libraryFetchFailed) {
                    if (libraryArtists.isNotEmpty()) {
                        val syncTime = System.currentTimeMillis()
                        val existingMap = libraryArtists.associate { item ->
                            item.id to runCatching { Database.artist(item.id).first() }.getOrNull()
                        }
                        inTransaction {
                            libraryArtists.forEach { artistItem ->
                                val existing = existingMap[artistItem.id]
                                val artist = Artist(
                                    id = artistItem.id,
                                    name = artistItem.title.ifBlank { existing?.name },
                                    thumbnailUrl = artistItem.thumbnail?.takeIf { it.isNotBlank() } ?: existing?.thumbnailUrl,
                                    timestamp = existing?.timestamp ?: syncTime,
                                    bookmarkedAt = existing?.bookmarkedAt ?: syncTime
                                )
                                Database.upsert(artist)
                                artistCount++
                            }
                        }
                    }

                    // Remove legacy library-track MPLA* entries that are not real artist channel IDs
                    val localArtists = Database.artistsByRowIdAsc().first()
                    val invalidLocal = localArtists.filter { it.id.startsWith("MPLA") || !it.id.startsWith("UC") }
                    if (invalidLocal.isNotEmpty()) {
                        inTransaction {
                            invalidLocal.forEach { Database.upsert(it.copy(bookmarkedAt = null)) }
                        }
                    }

                    val validLocal = localArtists.filter { it.id.startsWith("UC") }
                    reconcileLibrary(
                        kind = "artist",
                        remoteIds = libraryArtists.map { it.id }.toSet(),
                        local = validLocal.associate { it.id to (it.name ?: it.id) },
                        pendingChoices = pendingTargets("artist")
                    ) { id ->
                        validLocal.firstOrNull { it.id == id }
                            ?.let { Database.upsert(it.copy(bookmarkedAt = null)) }
                    }
                } else {
                    Timber.w(lastLibraryError, "Failed to fetch subscribed artists from FEmusic_library_corpus_artists")
                    sectionErrors += "artists (${formatSyncError(lastLibraryError)})"
                }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                Timber.w(e, "Failed to sync artists")
                sectionErrors += "artists (${formatSyncError(e)})"
            }

            flushPending()

            // 2. Single fetch of Liked Music ("LM"): pull, two-strike unlike, and offer local-only likes
            if ("liked" in sections) try {
                _syncStatus.value = "Syncing liked songs..."
                val likedResult = YouTube.playlist("LM").completed().recoverCatching {
                    YouTube.playlist("VLLM").completed().getOrThrow()
                }
                likedResult.onSuccess { likedPage ->
                    val likedSongs = likedPage.songs
                    val pendingLikeIds = pendingTargets("like")
                    val syncTime = System.currentTimeMillis()
                    if (likedSongs.isNotEmpty()) {
                        inTransaction {
                            likedSongs.forEachIndexed { idx, songItem ->
                                if (songItem.id !in pendingLikeIds) {
                                    Database.insert(songItem.asMediaItem)
                                    Database.like(songItem.id, syncTime - idx)
                                }
                            }
                        }
                        songCount += likedSongs.size
                    }
                    val localLiked = Database.favoritesByLikedAtDesc().first()
                    val remoteIds = likedSongs.map { it.id }.toSet()
                    reconcileLibrary(
                        kind = "song",
                        remoteIds = remoteIds,
                        local = localLiked.associate { it.id to it.title },
                        pendingChoices = pendingLikeIds
                    ) { id ->
                        Database.like(id, null)
                    }
                }.onFailure { e ->
                    if (e is CancellationException) throw e
                    Timber.w(e, "Failed to sync liked songs")
                    sectionErrors += "liked (${formatSyncError(e)})"
                }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                Timber.w(e, "Failed to sync liked songs")
                sectionErrors += "liked (${formatSyncError(e)})"
            }

            // 3. Sync playback & search history
            if ("history" in sections) try {
                _syncStatus.value = "Syncing history..."
                syncHistory()
                syncSearchHistory()
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                Timber.w(e, "Failed to sync history")
                sectionErrors += "history (${formatSyncError(e)})"
            }

            // 4. Fetch personalized home feed for quick picks
            if ("home" in sections) try {
                _syncStatus.value = "Fetching home feed..."
                fetchHomeFeedSongs()
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                Timber.w(e, "Failed to fetch home feed")
                sectionErrors += "home (${formatSyncError(e)})"
            }

            val now = System.currentTimeMillis()
            if ("playlists" in sections && playlistsFetchOk) {
                _lastSyncTime.value = now
                AccountPreferences.lastSyncTimestamp = now
            }
            val summary = buildString {
                append("Synced $playlistCount playlists, $albumCount albums, $artistCount artists ($songCount songs)")
                if (sectionErrors.isNotEmpty()) append(" • Failed: ${sectionErrors.joinToString(", ")}")
            }
            if (sectionErrors.size >= sections.size) {
                if (showToast) {
                    context?.let { ctx -> withContext(Dispatchers.Main) { ctx.toast("YouTube sync failed: ${sectionErrors.joinToString(", ")}") } }
                }
                Result.failure(IllegalStateException(sectionErrors.joinToString(", ")))
            } else {
                if (showToast) {
                    context?.let { ctx -> withContext(Dispatchers.Main) { ctx.toast(summary) } }
                }
                Result.success(summary)
            }
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            Timber.e(e, "YouTube sync failed")
            val message = formatSyncError(e)
            if (showToast) {
                context?.let { ctx ->
                    withContext(Dispatchers.Main) {
                        ctx.toast("YouTube sync failed: $message")
                    }
                }
            }
            Result.failure(IllegalStateException(message, e))
        } finally {
            _isSyncing.value = false
            _syncStatus.value = ""
            syncMutex.unlock()
        }
    }

    /**
     * Pull YouTube Music watch history (FEmusic_history) into local Event history
     * and cache feedback tokens so items can be deleted from YouTube servers too.
     */
    suspend fun syncHistory(): Int = withContext(Dispatchers.IO) {
        if (!syncAllowed) return@withContext 0
        ensureAuth()
        val historyPage = YouTube.musicHistory().getOrElse { e ->
            if (e is CancellationException) throw e
            Timber.w(e, "Failed to sync watch history")
            return@withContext 0
        }
        val remoteSongs = historyPage.sections.orEmpty().flatMap { it.songs }
        if (remoteSongs.isEmpty()) return@withContext 0
        val remoteUnique = remoteSongs.distinctBy { it.id }

        val localOrdered = runCatching {
            Database.history(200).first()
        }.getOrElse { emptyList() }
        val localIds = localOrdered.map { it.id }.toSet()
        val latestLocalTs = runCatching {
            Database.events().first().maxOfOrNull { it.event.timestamp } ?: 0L
        }.getOrElse { 0L }

        val remoteIds = remoteUnique.map { it.id }.toSet()
        removedRemoteHistoryIds.retainAll(remoteIds)
        removedRemoteHistoryIds.removeAll(localIds)

        val prevRemote = lastRemoteHistoryIds
        val idsToPromote = buildSet {
            // Always insert songs missing from local history unless locally dismissed.
            remoteUnique.forEach { if (it.id !in localIds && it.id !in removedRemoteHistoryIds) add(it.id) }
            if (prevRemote.isEmpty()) {
                // First sync after launch: promote remote entries that moved ahead of local order.
                val localPos = localOrdered.withIndex().associate { (i, song) -> song.id to i }
                for (i in 0 until minOf(remoteUnique.size, 25)) {
                    val id = remoteUnique[i].id
                    if (id in removedRemoteHistoryIds) continue
                    val li = localPos[id]
                    if (li == null || li > i) add(id) else break
                }
            } else {
                // Subsequent syncs: promote any track that jumped closer to the top of remote history.
                val prevPos = prevRemote.withIndex().associate { (i, id) -> id to i }
                for (i in 0 until minOf(remoteUnique.size, 25)) {
                    val id = remoteUnique[i].id
                    if (id in removedRemoteHistoryIds) continue
                    val pi = prevPos[id]
                    if (pi == null || (i < pi && i < 10)) add(id)
                }
            }
        }

        var inserted = 0
        val baseTime = maxOf(System.currentTimeMillis(), latestLocalTs + remoteUnique.size * 1000L)
        inTransaction {
            remoteUnique.forEachIndexed { index, songItem ->
                songItem.historyRemoveToken?.takeIf { it.isNotBlank() }?.let { token ->
                    historyRemoveTokens[songItem.id] = token
                }
                Database.insert(songItem.asMediaItem)
                if (songItem.id in idsToPromote) {
                    Database.insert(
                        Event(
                            songId = songItem.id,
                            timestamp = baseTime - (index * 1000L),
                            playTime = 0L
                        )
                    )
                    inserted++
                }
            }
        }
        lastRemoteHistoryIds = remoteUnique.map { it.id }
        inserted
    }

    /**
     * Remove a song from local TwiMusic history and optionally from YouTube Music server history.
     */
    fun removeFromHistory(
        songId: String,
        removeFromYouTube: Boolean = false,
        onDone: ((Boolean) -> Unit)? = null
    ) {
        syncScope.launch {
            runCatching { Database.clearEventsFor(songId) }
            var remoteRemoved = false
            if (syncAllowed) {
                if (removeFromYouTube) {
                    ensureAuth()
                    var token = historyRemoveTokens[songId]
                    if (token.isNullOrBlank()) {
                        // Refresh history once to grab the latest feedback token
                        syncHistory()
                        token = historyRemoveTokens[songId]
                    }
                    if (!token.isNullOrBlank()) {
                        remoteRemoved = YouTube.feedback(listOf(token)).getOrDefault(false)
                        if (remoteRemoved) {
                            historyRemoveTokens.remove(songId)
                            removedRemoteHistoryIds.remove(songId)
                        }
                    }
                    if (!remoteRemoved) removedRemoteHistoryIds.add(songId)
                } else {
                    removedRemoteHistoryIds.add(songId)
                }
            }
            onDone?.let { cb ->
                withContext(Dispatchers.Main) { cb(remoteRemoved) }
            }
        }
    }

    /**
     * Pull YouTube Music account search history into local SearchQuery table
     * and cache feedback tokens so queries can be removed from YouTube servers too.
     */
    suspend fun syncSearchHistory(): Int = withContext(Dispatchers.IO) {
        if (!syncAllowed) return@withContext 0
        ensureAuth()
        // Offline / failed: keep whatever is cached locally
        val remote = YouTube.searchHistory().getOrElse { e ->
            if (e is CancellationException) throw e
            Timber.w(e, "Failed to sync search history")
            return@withContext 0
        }
        val remoteKeys = remote.map { it.first.lowercase() }.toSet()

        remote.forEach { (queryText, token) ->
            token?.takeIf { it.isNotBlank() }?.let { searchHistoryRemoveTokens[queryText.lowercase()] = token }
        }

        // Searches made here (e.g. offline) that YouTube doesn't have yet: record them there
        synchronized(pendingLock) { pendingOps() }
            .filter { it.startsWith("search\t") }
            .forEach { op ->
                val q = op.split('\t').getOrNull(1).orEmpty()
                if (q.isBlank() || q.lowercase() in remoteKeys) {
                    removePending(op)
                } else {
                    val ok = runCatching {
                        YouTube.search(q, YouTube.SearchFilter.FILTER_SONG, recordSearchHistory = true).isSuccess
                    }.getOrDefault(false)
                    if (ok) removePending(op)
                }
            }

        // Metrolist: shown history = remote (YouTube order) first, then local-only entries.
        // Entries deleted here whose remote delete failed stay hidden until YouTube drops them.
        removedRemoteSearchQueries.retainAll(remoteKeys)
        val visibleRemote = remote.map { it.first }.filter { it.lowercase() !in removedRemoteSearchQueries }
        val local = runCatching { Database.queries("%").first() }.getOrElse { emptyList() }
        val visibleKeys = visibleRemote.map { it.lowercase() }.toSet()
        inTransaction {
            local.filter { it.query.lowercase() in visibleKeys }.forEach { Database.delete(it) }
            visibleRemote.asReversed().forEach { runCatching { Database.insert(SearchQuery(query = it)) } }
        }
        remote.size
    }

    /**
     * Remove a search query from local TwiMusic DB and optionally from YouTube Music server history.
     */
    fun removeFromSearchHistory(
        searchQuery: SearchQuery,
        removeFromYouTube: Boolean = false,
        onDone: ((Boolean) -> Unit)? = null
    ) {
        syncScope.launch {
            runCatching { Database.delete(searchQuery) }
            var remoteRemoved = false
            if (syncAllowed) {
                val key = searchQuery.query.lowercase()
                if (removeFromYouTube) {
                    ensureAuth()
                    var token = searchHistoryRemoveTokens[key]
                    if (token.isNullOrBlank()) {
                        syncSearchHistory()
                        token = searchHistoryRemoveTokens[key]
                    }
                    if (!token.isNullOrBlank()) {
                        remoteRemoved = YouTube.feedback(listOf(token)).getOrDefault(false)
                        if (remoteRemoved) {
                            searchHistoryRemoveTokens.remove(key)
                            removedRemoteSearchQueries.remove(key)
                        }
                    }
                    if (!remoteRemoved) removedRemoteSearchQueries.add(key)
                } else {
                    removedRemoteSearchQueries.add(key)
                }
            }
            onDone?.let { cb ->
                withContext(Dispatchers.Main) { cb(remoteRemoved) }
            }
        }
    }

    /** Schedule periodic background sync (every 6 hours) using WorkManager. */
    fun schedulePeriodicSync(context: Context) {
        val appContext = context.applicationContext
        syncScope.launch {
            val request = PeriodicWorkRequestBuilder<YTMSyncWorker>(6, TimeUnit.HOURS)
                .build()
            WorkManager.getInstance(appContext).enqueueUniquePeriodicWork(
                YTMSyncWorker.WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                request
            )
        }
    }

    /** Cancel periodic background sync on logout. */
    fun cancelPeriodicSync(context: Context) {
        val appContext = context.applicationContext
        syncScope.launch {
            WorkManager.getInstance(appContext).cancelUniqueWork(YTMSyncWorker.WORK_NAME)
        }
    }
}

/** WorkManager worker that runs YouTubeSync.syncAll() periodically. */
class YTMSyncWorker(
    context: Context,
    params: WorkerParameters
) : CoroutineWorker(context, params) {

    companion object {
        const val WORK_NAME = "ytm_account_sync"
    }

    override suspend fun doWork(): Result {
        if (!YouTubeSync.syncAllowed) return Result.success()
        return YouTubeSync.syncAll(applicationContext, showToast = false)
            .fold(
                onSuccess = { Result.success() },
                onFailure = { Result.retry() }
            )
    }
}
