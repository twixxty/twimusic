package com.metrolist.innertube

import com.metrolist.innertube.models.MediaInfo
import com.metrolist.innertube.models.ReturnYouTubeDislikeResponse
import com.metrolist.innertube.models.YouTubeClient
import com.metrolist.innertube.models.YouTubeLocale
import com.metrolist.innertube.models.response.NextResponse
import com.metrolist.innertubex.InnerTube as InnerTubeX
import com.metrolist.innertubex.InnerTubeHttpException
import com.metrolist.innertubex.models.response.PlayerResponse
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.compression.ContentEncoding
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.plugins.defaultRequest
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.url
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsChannel
import com.metrolist.innertube.utils.sha1
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.URLProtocol
import io.ktor.http.Url
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import kotlinx.coroutines.CancellationException
import io.ktor.serialization.kotlinx.json.json
import io.ktor.utils.io.jvm.javaio.toByteReadChannel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.json.Json
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.net.Proxy
import java.util.Locale
import java.util.concurrent.TimeUnit

/**
 * Compatibility facade that keeps Metrolist's parsed response models while InnerTubeX owns
 * YouTube request construction, session handling, retries, and authenticated mutations.
 */
class InnerTube(
    client: HttpClient? = null,
) {
    private var configuredProxy: Proxy? = null
    private var configuredProxyAuth: String? = null
    private var httpClient = client ?: createClient()
    private var innerTubeX = InnerTubeX(httpClient)
    private var transportGeneration = 0L

    class ExtractionTransport internal constructor(
        val innerTube: InnerTubeX,
        val httpClient: HttpClient,
        val generation: Long,
    )

    var locale: YouTubeLocale
        get() = innerTubeX.locale
        set(value) {
            innerTubeX.locale = value
        }

    var visitorData: String?
        get() = innerTubeX.visitorData
        set(value) {
            innerTubeX.visitorData = value
        }

    var dataSyncId: String?
        get() = innerTubeX.dataSyncId
        set(value) {
            innerTubeX.dataSyncId = value
        }

    var authUser: String
        get() = innerTubeX.authUser
        set(value) {
            innerTubeX.authUser = value
        }

    var cookie: String?
        get() = innerTubeX.cookie
        set(value) {
            innerTubeX.cookie = value
        }

    var proxy: Proxy?
        get() = configuredProxy
        set(value) {
            if (configuredProxy == value) return
            configuredProxy = value
            recreateTransport()
        }

    var proxyAuth: String?
        get() = configuredProxyAuth
        set(value) {
            if (configuredProxyAuth == value) return
            configuredProxyAuth = value
            if (configuredProxy != null) recreateTransport()
        }

    var useLoginForBrowse: Boolean
        get() = innerTubeX.useLoginForBrowse
        set(value) {
            innerTubeX.useLoginForBrowse = value
        }

    @Synchronized
    private fun recreateTransport() {
        val session = innerTubeX.sessionSnapshot()
        innerTubeX.close()
        httpClient.close()
        httpClient = createClient()
        innerTubeX =
            InnerTubeX(httpClient).also { replacement ->
                replacement.locale = session.locale
                replacement.replaceSession(
                    cookie = session.cookie,
                    visitorData = session.visitorData,
                    dataSyncId = session.dataSyncId,
                    authUser = session.authUser,
                    useLoginForBrowse = session.useLoginForBrowse,
                )
                replacement.regionOverrideActive = session.regionOverrideActive
            }
        transportGeneration++
    }

    @Synchronized
    fun extractionTransport(): ExtractionTransport =
        ExtractionTransport(
            innerTube = innerTubeX,
            httpClient = httpClient,
            generation = transportGeneration,
        )

    @OptIn(ExperimentalSerializationApi::class)
    private fun createClient() =
        HttpClient(OkHttp) {
            // InnerTubeX handles endpoint-specific status validation and transient retries.
            expectSuccess = false

            install(ContentNegotiation) {
                json(
                    Json {
                        ignoreUnknownKeys = true
                        explicitNulls = false
                        encodeDefaults = true
                    },
                )
            }

            install(ContentEncoding) {
                gzip(0.9F)
                deflate(0.8F)
            }

            engine {
                config {
                    connectionPool(okhttp3.ConnectionPool(10, 5, TimeUnit.MINUTES))
                    connectTimeout(30, TimeUnit.SECONDS)
                    readTimeout(60, TimeUnit.SECONDS)
                    writeTimeout(60, TimeUnit.SECONDS)
                    protocols(listOf(okhttp3.Protocol.HTTP_2, okhttp3.Protocol.HTTP_1_1))
                    retryOnConnectionFailure(true)
                    cache(okhttp3.Cache(File(System.getProperty("java.io.tmpdir"), "http_cache"), 50L * 1024L * 1024L))
                    configuredProxy?.let(::proxy)
                    configuredProxyAuth?.let { auth ->
                        proxyAuthenticator { _, response ->
                            response.request
                                .newBuilder()
                                .header("Proxy-Authorization", auth)
                                .build()
                        }
                    }
                }
            }

            install(HttpTimeout) {
                requestTimeoutMillis = 60_000
                connectTimeoutMillis = 30_000
                socketTimeoutMillis = 60_000
            }

            defaultRequest {
                url("https://music.youtube.com/youtubei/v1/")
                header("Accept", "application/json")
                header("Cache-Control", "no-cache")
            }
        }

    suspend fun search(
        client: YouTubeClient,
        query: String? = null,
        params: String? = null,
        continuation: String? = null,
        setLogin: Boolean = false,
    ) = innerTubeX.search(client, query, params, continuation, setLogin = setLogin)

    suspend fun player(
        client: YouTubeClient,
        videoId: String,
        playlistId: String?,
        signatureTimestamp: Int?,
        poToken: String? = null,
    ) = innerTubeX.player(client, videoId, playlistId, signatureTimestamp, poToken)

    suspend fun registerPlayback(
        videoId: String,
        cpn: String,
        isHistoryEnabled: () -> Boolean = { true },
    ): Boolean {
        val transport = innerTubeX
        val session = transport.sessionSnapshot()
        if (session.cookie.isNullOrBlank() || !isHistoryEnabled()) return false

        // Try WEB_REMIX first (with visitorData when available), falling back to WEB when
        // WEB_REMIX omits playbackTracking for a track.
        var trackingClient = YouTubeClient.WEB_REMIX
        var response = transport.playerWithSessionBound(
            client = trackingClient,
            videoId = videoId,
            playlistId = null,
            signatureTimestamp = null,
            poToken = null,
            requestVisitorData = session.visitorData,
            requestSession = session,
        ).requireSuccess("playbackTracking").body<PlayerResponse>()

        if (response.playbackTracking?.videostatsPlaybackUrl?.baseUrl.isNullOrBlank()) {
            if (transport !== innerTubeX || transport.sessionSnapshot() != session || !isHistoryEnabled()) return false
            trackingClient = YouTubeClient.WEB
            response = transport.playerWithSessionBound(
                client = trackingClient,
                videoId = videoId,
                playlistId = null,
                signatureTimestamp = null,
                poToken = null,
                requestVisitorData = session.visitorData,
                requestSession = session,
            ).requireSuccess("playbackTracking").body<PlayerResponse>()
        }

        val trackingUrl = requireNotNull(response.playbackTracking?.videostatsPlaybackUrl?.baseUrl?.takeIf { it.isNotBlank() }) {
            "No playback tracking URL returned"
        }
        require(isTrustedTrackingUrl(trackingUrl, "/api/stats/playback")) { "Invalid playback tracking URL" }
        if (transport !== innerTubeX || transport.sessionSnapshot() != session || !isHistoryEnabled()) return false

        transport.registerPlaybackWithSession(
            client = trackingClient,
            url = trackingUrl,
            cpn = cpn,
            playlistId = null,
            requestSession = session,
        ).requireSuccess("registerPlayback")

        // When YouTube supplies a watchtime URL, send an authenticated watchtime ping so plays
        // reliably appear in YouTube Music history across clients.
        val watchtimeUrl = response.playbackTracking?.videostatsWatchtimeUrl?.baseUrl?.takeIf { it.isNotBlank() }
        if (watchtimeUrl != null && isTrustedTrackingUrl(watchtimeUrl, "/api/stats/watchtime")) {
            val cookieHeader = session.cookie.orEmpty()
            val origin = "https://music.youtube.com"
            val authHeader = buildSapisidHash(cookieHeader, origin)
            val pageId = session.dataSyncId?.substringBefore("||")?.takeIf { it.isNotBlank() }
            if (transport === innerTubeX && transport.sessionSnapshot() == session && isHistoryEnabled()) {
                runCatching {
                    httpClient.get {
                        url(watchtimeUrl)
                        url {
                            if (!parameters.contains("cpn")) parameters.append("cpn", cpn)
                            if (!parameters.contains("st")) parameters.append("st", "0")
                            if (!parameters.contains("et")) parameters.append("et", "5")
                            if (!parameters.contains("cmt")) parameters.append("cmt", "5")
                            if (!parameters.contains("final")) parameters.append("final", "0")
                            if (!parameters.contains("el")) parameters.append("el", "detailpage")
                            if (!parameters.contains("ver")) parameters.append("ver", "2")
                        }
                        header(HttpHeaders.Cookie, cookieHeader)
                        header(HttpHeaders.Origin, origin)
                        header(HttpHeaders.Referrer, "$origin/")
                        header(HttpHeaders.CacheControl, "no-cache, no-store")
                        header(HttpHeaders.Pragma, "no-cache")
                        header("X-Goog-AuthUser", session.authUser)
                        if (pageId != null) header("X-Goog-PageId", pageId)
                        if (authHeader != null) header(HttpHeaders.Authorization, authHeader)
                    }.bodyAsChannel().cancel(null)
                }.onFailure { e ->
                    if (e is CancellationException) throw e
                }
            }
        }
        return true
    }

    private fun isTrustedTrackingUrl(rawUrl: String, expectedPath: String): Boolean {
        val parsed = runCatching { Url(rawUrl) }.getOrNull() ?: return false
        val host = parsed.host.lowercase(Locale.ROOT)
        val trustedHost = host == "s.youtube.com" || host == "music.youtube.com" || host.endsWith(".youtube.com")
        return parsed.protocol == URLProtocol.HTTPS &&
            trustedHost &&
            parsed.user == null &&
            parsed.password == null &&
            parsed.port == parsed.protocol.defaultPort &&
            parsed.encodedPath == expectedPath
    }

    private fun buildSapisidHash(cookie: String, origin: String): String? {
        val cookies = cookie.split(';').mapNotNull { part ->
            val trimmed = part.trim()
            val eq = trimmed.indexOf('=')
            if (eq <= 0) null else trimmed.substring(0, eq) to trimmed.substring(eq + 1)
        }.toMap()
        val sapisid = cookies["SAPISID"]
            ?: cookies["__Secure-3PAPISID"]
            ?: cookies["__Secure-1PAPISID"]
            ?: return null
        if (sapisid.isBlank()) return null
        val timestamp = System.currentTimeMillis() / 1000L
        val hash = sha1("$timestamp $sapisid $origin")
        return "SAPISIDHASH ${timestamp}_$hash"
    }

    suspend fun browse(
        client: YouTubeClient,
        browseId: String? = null,
        params: String? = null,
        continuation: String? = null,
        setLogin: Boolean = false,
    ) = innerTubeX.browse(client, browseId, params, continuation, setLogin)

    suspend fun next(
        client: YouTubeClient,
        videoId: String?,
        playlistId: String?,
        playlistSetVideoId: String?,
        index: Int?,
        params: String?,
        continuation: String? = null,
    ) = innerTubeX.next(client, videoId, playlistId, playlistSetVideoId, index, params, continuation)

    suspend fun feedback(
        client: YouTubeClient,
        tokens: List<String>,
    ) = innerTubeX.feedback(client, tokens).requireSuccess("feedback")

    suspend fun getSearchSuggestions(
        client: YouTubeClient,
        input: String,
        setLogin: Boolean = false,
    ) = innerTubeX.getSearchSuggestions(client, input, setLogin = setLogin)

    suspend fun getQueue(
        client: YouTubeClient,
        videoIds: List<String>?,
        playlistId: String?,
    ) = innerTubeX.getQueue(client, videoIds, playlistId)

    suspend fun getTranscript(
        client: YouTubeClient,
        videoId: String,
    ) = innerTubeX.getTranscript(client, videoId)

    suspend fun fetchFreshVisitorData() = innerTubeX.fetchFreshVisitorData()

    suspend fun accountMenu(client: YouTubeClient) = innerTubeX.accountMenu(client).requireSuccess("accountMenu")

    suspend fun accountsList() = innerTubeX.accountsList(YouTubeClient.WEB).requireSuccess("accountsList")

    suspend fun likeVideo(
        client: YouTubeClient,
        videoId: String,
    ) = innerTubeX.likeVideo(client, videoId).requireSuccess("likeVideo")

    suspend fun unlikeVideo(
        client: YouTubeClient,
        videoId: String,
    ) = innerTubeX.unlikeVideo(client, videoId).requireSuccess("unlikeVideo")

    suspend fun subscribeChannel(
        client: YouTubeClient,
        channelId: String,
        params: String? = null,
    ) = innerTubeX.subscribeChannel(client, channelId, params).requireSuccess("subscribeChannel")

    suspend fun unsubscribeChannel(
        client: YouTubeClient,
        channelId: String,
        params: String? = null,
    ) = innerTubeX.unsubscribeChannel(client, channelId, params).requireSuccess("unsubscribeChannel")

    suspend fun likePlaylist(
        client: YouTubeClient,
        playlistId: String,
    ) = innerTubeX.likePlaylist(client, playlistId).requireSuccess("likePlaylist")

    suspend fun unlikePlaylist(
        client: YouTubeClient,
        playlistId: String,
    ) = innerTubeX.unlikePlaylist(client, playlistId).requireSuccess("unlikePlaylist")

    suspend fun addToPlaylist(
        client: YouTubeClient,
        playlistId: String,
        videoId: String,
    ) = innerTubeX.addToPlaylist(client, playlistId, videoId).requireSuccess("addToPlaylist")

    suspend fun addPlaylistToPlaylist(
        client: YouTubeClient,
        playlistId: String,
        addedPlaylistId: String,
    ) = innerTubeX.addPlaylistToPlaylist(client, playlistId, addedPlaylistId).requireSuccess("addPlaylistToPlaylist")

    suspend fun removeFromPlaylist(
        client: YouTubeClient,
        playlistId: String,
        videoId: String,
        setVideoId: String,
    ) = innerTubeX.removePlaylistSong(client, playlistId, setVideoId, videoId).requireSuccess("removeFromPlaylist")

    suspend fun moveSongPlaylist(
        client: YouTubeClient,
        playlistId: String,
        setVideoId: String,
        successorSetVideoId: String?,
    ) = innerTubeX.movePlaylistSong(client, playlistId, setVideoId, successorSetVideoId).requireSuccess("moveSongPlaylist")

    suspend fun createPlaylist(
        client: YouTubeClient,
        title: String,
    ) = innerTubeX.createPlaylist(client, title).requireSuccess("createPlaylist")

    suspend fun renamePlaylist(
        client: YouTubeClient,
        playlistId: String,
        name: String,
    ) = innerTubeX.renamePlaylist(client, playlistId, name).requireSuccess("renamePlaylist")

    suspend fun setPlaylistThumbnail(
        client: YouTubeClient,
        playlistId: String,
        image: ByteArray,
    ) = innerTubeX.setPlaylistThumbnail(client, playlistId, image).requireSuccess("setPlaylistThumbnail")

    suspend fun removePlaylistThumbnail(
        client: YouTubeClient,
        playlistId: String,
    ) = innerTubeX.removePlaylistThumbnail(client, playlistId).requireSuccess("removePlaylistThumbnail")

    suspend fun deletePlaylist(
        client: YouTubeClient,
        playlistId: String,
    ) = innerTubeX.deletePlaylist(client, playlistId).requireSuccess("deletePlaylist")

    suspend fun uploadSong(
        filename: String,
        contentLength: Long,
        content: () -> InputStream,
    ) = withContext(Dispatchers.IO) {
        innerTubeX
            .uploadSong(filename, contentLength) {
                content().toByteReadChannel(Dispatchers.IO)
            }.requireSuccess("uploadSong")
    }

    suspend fun deletePrivatelyOwnedEntity(entityId: String) =
        innerTubeX
            .deletePrivatelyOwnedEntity(YouTubeClient.WEB_REMIX, entityId)
            .requireSuccess("deletePrivatelyOwnedEntity")

    private suspend fun HttpResponse.requireSuccess(operation: String): HttpResponse {
        if (!status.isSuccess()) {
            bodyAsChannel().cancel(null)
            throw InnerTubeHttpException(operation, status)
        }
        return this
    }

    private suspend fun returnYouTubeDislike(videoId: String) =
        withRetry {
            httpClient.get("https://returnyoutubedislikeapi.com/Votes?videoId=$videoId") {
                contentType(ContentType.Application.Json)
            }
        }

    private suspend fun <T> withRetry(
        maxAttempts: Int = 3,
        initialDelay: Long = 500L,
        factor: Double = 2.0,
        block: suspend () -> T,
    ): T {
        var currentDelay = initialDelay
        var attempt = 0
        while (true) {
            try {
                return block()
            } catch (exception: IOException) {
                attempt++
                if (attempt >= maxAttempts) throw exception
                delay(currentDelay)
                currentDelay = (currentDelay * factor).toLong()
            }
        }
    }

    suspend fun getMediaInfo(videoId: String): Result<MediaInfo> =
        runCatching {
            val response =
                next(
                    client = YouTubeClient.WEB,
                    videoId = videoId,
                    playlistId = null,
                    playlistSetVideoId = null,
                    index = null,
                    params = null,
                    continuation = null,
                ).body<NextResponse>()

            val baseForInfo =
                response.contents.twoColumnWatchNextResults
                    ?.results
                    ?.results
                    ?.content
                    ?.find { it?.videoSecondaryInfoRenderer != null }
                    ?.videoSecondaryInfoRenderer

            val baseForTitle =
                response.contents.twoColumnWatchNextResults
                    ?.results
                    ?.results
                    ?.content
                    ?.find { it?.videoPrimaryInfoRenderer != null }
                    ?.videoPrimaryInfoRenderer

            val returnYouTubeDislikeResponse =
                returnYouTubeDislike(videoId).body<ReturnYouTubeDislikeResponse>()

            MediaInfo(
                videoId = videoId,
                title = baseForTitle?.title?.runs?.firstOrNull()?.text,
                author = baseForInfo?.owner?.videoOwnerRenderer?.title?.runs?.firstOrNull()?.text,
                authorId = baseForInfo?.owner?.videoOwnerRenderer?.navigationEndpoint?.browseEndpoint?.browseId,
                authorThumbnail =
                    baseForInfo
                        ?.owner
                        ?.videoOwnerRenderer
                        ?.thumbnail
                        ?.thumbnails
                        ?.find { it.height == 48 }
                        ?.url
                        ?.replace("s48", "s960"),
                description = baseForInfo?.attributedDescription?.content,
                subscribers = baseForInfo?.owner?.videoOwnerRenderer?.subscriberCountText?.simpleText?.split(" ")?.firstOrNull(),
                uploadDate = baseForTitle?.dateText?.simpleText,
                viewCount = returnYouTubeDislikeResponse.viewCount,
                like = returnYouTubeDislikeResponse.likes,
                dislike = returnYouTubeDislikeResponse.dislikes,
            )
        }
}
