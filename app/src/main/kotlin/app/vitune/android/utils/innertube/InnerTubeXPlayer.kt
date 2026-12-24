package app.vitune.android.utils.innertube

import android.content.Context
import android.net.ConnectivityManager
import com.metrolist.innertube.YouTube
import com.metrolist.innertube.models.Thumbnail
import com.metrolist.innertube.models.Thumbnails
import com.metrolist.innertube.models.response.PlayerResponse
import com.metrolist.innertubex.InnerTubeLogLevel
import com.metrolist.innertubex.InnerTubeLogger
import com.metrolist.innertubex.cipher.PlayerConfigRepository
import com.metrolist.innertubex.cipher.RemotePlayerConfigStore
import com.metrolist.innertubex.cipher.YouTubeCipherService
import com.metrolist.innertubex.extraction.AudioQuality as InnerTubeXAudioQuality
import com.metrolist.innertubex.extraction.ContentHints
import com.metrolist.innertubex.extraction.ExtractedStream
import com.metrolist.innertubex.extraction.InnerTubeExtractor
import com.metrolist.innertubex.extraction.PoTokenResult
import com.metrolist.innertubex.extraction.StreamResolveException
import com.metrolist.innertubex.extraction.TokenProvider
import com.metrolist.innertubex.extraction.TokenProviderCapabilities
import com.metrolist.innertubex.extraction.YtConfigParser
import com.metrolist.innertubex.extraction.YtConfigParserImpl
import com.metrolist.innertubex.extraction.generateClientPlaybackNonce
import com.metrolist.innertubex.extraction.strategy.PoTokenProviderKind
import app.vitune.core.data.enums.AudioQuality
import app.vitune.android.utils.innertube.potoken.PoTokenGenerator
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import timber.log.Timber
import kotlin.time.Clock

/** The sole stream extraction entry point for the Android app. */
object InnerTubeXPlayer {
    private const val TAG = "InnerTubeXPlayer"
    private const val STREAM_CLIENT_FAILURE_TTL_MS = 5 * 60 * 1000L
    private const val DEFAULT_STREAM_TTL_SECONDS = 5 * 60

    @Volatile
    private var applicationContext: Context? = null

    @Volatile
    private var currentBundle: ExtractionBundle? = null

    private val bundleMutex = Mutex()
    private val streamClientFailures = java.util.concurrent.ConcurrentHashMap<String, FailedStreamClients>()

    @Synchronized
    fun initialize(context: Context) {
        if (applicationContext == null) applicationContext = context.applicationContext
    }

    suspend fun prewarm() = bundle().extractor.prewarm()

    suspend fun playerResponseForPlayback(
        videoId: String,
        playlistId: String? = null,
        audioQuality: AudioQuality,
        connectivityManager: ConnectivityManager,
        contentHints: ContentHints = ContentHints(),
        allowBoundedRange: Boolean = true,
    ): Result<PlaybackData> =
        try {
            val hints =
                contentHints.copy(
                    isUploaded =
                        contentHints.isUploaded == true ||
                            playlistId == "MLPT" ||
                            playlistId?.contains("MLPT") == true,
                ).withStreamCapabilities(
                    allowHls = false,
                    allowSabr = false,
                    allowBoundedRange = allowBoundedRange,
                    allowProgressive = true,
                )
            val excludedClients = failedStreamClients(videoId)
            val resolvedQuality = audioQuality.toInnerTubeX(connectivityManager)
            var extractorFailure: Throwable? = null
            val stream =
                try {
                    resolveWithClientFallback(excludedClients) { clients, useLowQuality ->
                        bundle().extractor.extract(
                            videoId = videoId,
                            hints = hints,
                            excludedClients = clients,
                            audioQuality = if (useLowQuality) InnerTubeXAudioQuality.LOW else resolvedQuality,
                            clientPlaybackNonce = generateClientPlaybackNonce(),
                        )
                    }
                } catch (error: CancellationException) {
                    throw error
                } catch (error: StreamResolveException) {
                    if (error.reason == StreamResolveException.Reason.NETWORK) throw error
                    extractorFailure = error
                    Timber.tag(TAG).w(
                        error,
                        "InnerTubeExtractor failed (reason=${error.reason}); trying non-PoToken fallback clients",
                    )
                    null
                }
            if (stream != null) {
                check(stream.sabrBootstrap == null) { "SABR is not supported by this playback engine" }
                return Result.success(stream.toPlaybackData())
            }
            val fallback =
                fallbackPlayerResponseForPlayback(
                    videoId = videoId,
                    playlistId = playlistId,
                    audioQuality = resolvedQuality,
                    excludedClients = excludedClients,
                ) ?: if (excludedClients.isNotEmpty()) {
                    fallbackPlayerResponseForPlayback(
                        videoId = videoId,
                        playlistId = playlistId,
                        audioQuality = InnerTubeXAudioQuality.LOW,
                        excludedClients = emptySet(),
                    )
                } else {
                    null
                }
            if (fallback != null) {
                return Result.success(fallback)
            }
            throw extractorFailure ?: IllegalStateException("InnerTubeX returned no playable stream")
        } catch (error: CancellationException) {
            throw error
        } catch (error: StreamResolveException) {
            val cause = error.cause
            Result.failure(
                if (error.reason == StreamResolveException.Reason.NETWORK && cause != null) {
                    cause
                } else {
                    error
                },
            )
        } catch (error: Exception) {
            Result.failure(error)
        }

    internal fun markStreamClientFailed(
        videoId: String,
        clientName: String,
        nowMs: Long = System.currentTimeMillis(),
    ) {
        streamClientFailures.compute(videoId) { _, failures ->
            FailedStreamClients(failures?.clientNames.orEmpty() + clientName, nowMs)
        }
    }

    fun clearStreamClientFailures() {
        streamClientFailures.clear()
    }

    internal suspend fun <T : Any> resolveWithClientFallback(
        excludedClients: Set<String>,
        extract: suspend (Set<String>, Boolean) -> T?,
    ): T? {
        val initial = try {
            extract(excludedClients, false)
        } catch (error: StreamResolveException) {
            if (excludedClients.isEmpty() && error.reason != StreamResolveException.Reason.NO_PLAYABLE_STREAM) {
                throw error
            }
            Timber.tag(TAG).w(error, "Primary stream extraction failed (reason=${error.reason}); attempting fallback")
            null
        } catch (error: Exception) {
            Timber.tag(TAG).w(error, "Primary stream extraction failed; attempting fallback")
            null
        }
        if (initial != null) return initial

        Timber.tag(TAG).w("Alternate stream clients exhausted or failed; retrying all clients at low quality")
        return try {
            extract(emptySet(), true)
        } catch (error: Exception) {
            Timber.tag(TAG).w(error, "Fallback stream extraction failed")
            null
        }
    }

    suspend fun refreshAfterStreamRejection(): Boolean = bundle().cipherService.refreshAfterStreamRejection()

    internal fun failedStreamClients(
        videoId: String,
        nowMs: Long = System.currentTimeMillis(),
    ): Set<String> {
        val failures = streamClientFailures[videoId] ?: return emptySet()
        if ((nowMs - failures.failedAtMs) !in 0 until STREAM_CLIENT_FAILURE_TTL_MS) {
            streamClientFailures.remove(videoId, failures)
            return emptySet()
        }
        return failures.clientNames
    }

    private suspend fun bundle(): ExtractionBundle {
        val transport = YouTube.extractionTransport()
        currentBundle?.takeIf { it.transportGeneration == transport.generation }?.let { return it }
        return bundleMutex.withLock {
            val latestTransport = YouTube.extractionTransport()
            currentBundle?.takeIf { it.transportGeneration == latestTransport.generation }?.let { return@withLock it }
            try {
                currentBundle?.cipherService?.dispose()
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                logger.log(
                    com.metrolist.innertubex.InnerTubeLogEvent(
                        level = InnerTubeLogLevel.WARN,
                        tag = TAG,
                        message = "old cipher disposal failed",
                        details = mapOf("exceptionType" to (error::class.simpleName ?: "unknown")),
                    ),
                )
            }

            val remoteStore = RemotePlayerConfigStore(latestTransport.httpClient, configRepository, logger)
            val cipherService = YouTubeCipherService(latestTransport.httpClient, remoteStore, logger)
            val extractor =
                InnerTubeExtractor(
                    configParser =
                        YtConfigParserImpl(
                            latestTransport.httpClient,
                            latestTransport.innerTube,
                            remoteStore,
                            logger,
                            cipherService,
                        ).withEmbeddedConfigFallback(),
                    cipherService = cipherService,
                    innerTube = latestTransport.innerTube,
                    tokenProvider = tokenProvider,
                    logger = logger,
                )
            ExtractionBundle(latestTransport.generation, cipherService, extractor).also { currentBundle = it }
        }
    }

    private val configRepository: PlayerConfigRepository by lazy {
        AndroidPlayerConfigRepository(requireNotNull(applicationContext) { "InnerTubeXPlayer is not initialized" })
    }

    private val poTokenGenerator: PoTokenGenerator by lazy {
        PoTokenGenerator(requireNotNull(applicationContext) { "InnerTubeXPlayer is not initialized" })
    }

    private val tokenProvider =
        object : TokenProvider {
            override val capabilities =
                TokenProviderCapabilities(
                    providers = setOf(PoTokenProviderKind.WEB_BOTGUARD),
                    usesWebView = true,
                )

            override suspend fun getPoToken(
                videoId: String,
                visitorData: String,
                cookie: String?,
            ): PoTokenResult? =
                runCatching {
                    poTokenGenerator.getWebClientPoToken(videoId, visitorData)?.let { token ->
                        PoTokenResult(
                            playerRequestToken = token.playerRequestPoToken,
                            streamingDataToken = token.streamingDataPoToken,
                            visitorData = visitorData,
                        )
                    }
                }.onFailure {
                    Timber.tag(TAG).w(it, "Failed to obtain poToken; continuing without it")
                }.getOrNull()

            override suspend fun close() {
                poTokenGenerator.close()
            }
        }

    private val logger =
        InnerTubeLogger { event ->
            val details = event.details.entries.joinToString(prefix = " [", postfix = "]") { "${it.key}=${it.value}" }
            val message = event.message + details.takeUnless { event.details.isEmpty() }.orEmpty()
            when (event.level) {
                InnerTubeLogLevel.DEBUG -> Timber.tag(event.tag).d(message)
                InnerTubeLogLevel.INFO -> Timber.tag(event.tag).i(message)
                InnerTubeLogLevel.WARN -> Timber.tag(event.tag).w(message)
                InnerTubeLogLevel.ERROR -> Timber.tag(event.tag).e(message)
            }
        }

    class PlaybackData(
        val audioConfig: PlayerResponse.PlayerConfig.AudioConfig?,
        val videoDetails: PlayerResponse.VideoDetails?,
        val playbackTracking: PlayerResponse.PlaybackTracking?,
        val format: PlayerResponse.StreamingData.Format,
        val streamUrl: String,
        val streamExpiresInSeconds: Int,
        val streamClient: String,
        val streamHeaders: Map<String, String>,
        val requireBoundedRange: Boolean,
        val rangeChunkSizeBytes: Long,
        val useRangeChunks: Boolean,
    )

    private data class ExtractionBundle(
        val transportGeneration: Long,
        val cipherService: YouTubeCipherService,
        val extractor: InnerTubeExtractor,
    )

    private data class FailedStreamClients(
        val clientNames: Set<String>,
        val failedAtMs: Long,
    )

    private class AndroidPlayerConfigRepository(context: Context) : PlayerConfigRepository {
        private val preferences = context.getSharedPreferences("innertubex_player_config", Context.MODE_PRIVATE)

        override val enabled: Boolean = true
        override val sourceUrl: String = PLAYER_CONFIG_URL
        override val defaultSourceUrl: String = PLAYER_CONFIG_URL
        override var cachedJson: String
            get() = preferences.getString("json", "").orEmpty()
            set(value) = preferences.edit().putString("json", value).apply()
        override var cachedAtMs: Long
            get() = preferences.getLong("cached_at_ms", 0L)
            set(value) = preferences.edit().putLong("cached_at_ms", value).apply()
        override var cachedSourceUrl: String
            get() = preferences.getString("source_url", "").orEmpty()
            set(value) = preferences.edit().putString("source_url", value).apply()
        override var cachedEtag: String
            get() = preferences.getString("etag", "").orEmpty()
            set(value) = preferences.edit().putString("etag", value).apply()

        private companion object {
            const val PLAYER_CONFIG_URL =
                "https://raw.githubusercontent.com/ZemerTeam/zemer-cipher/master/library/src/main/assets/player_configs.json"
        }
    }

    internal fun YtConfigParser.withEmbeddedConfigFallback(): YtConfigParser =
        object : YtConfigParser by this {
            override suspend fun fetchConfig(
                videoId: String,
                useLoginCookies: Boolean,
            ) =
                try {
                    this@withEmbeddedConfigFallback.fetchConfig(videoId, useLoginCookies)
                } catch (_: IllegalStateException) {
                    this@withEmbeddedConfigFallback.fetchEmbeddedConfig(videoId, useLoginCookies = false)
                }
        }

    private fun AudioQuality.toInnerTubeX(connectivityManager: ConnectivityManager): InnerTubeXAudioQuality =
        when (this) {
            AudioQuality.HIGH -> InnerTubeXAudioQuality.HIGH
            AudioQuality.LOW -> InnerTubeXAudioQuality.LOW
            AudioQuality.AUTO ->
                if (connectivityManager.isActiveNetworkMetered) {
                    InnerTubeXAudioQuality.LOW
                } else {
                    InnerTubeXAudioQuality.AUTO
                }
        }

    private fun ExtractedStream.toPlaybackData(): PlaybackData {
        val metadata = mediaMetadata
        val tracking = playbackTracking
        val fullMimeType =
            if (codecs.isNullOrBlank()) {
                mimeType.orEmpty()
            } else {
                "${mimeType.orEmpty()}; codecs=\"$codecs\""
            }
        return PlaybackData(
            audioConfig =
                if (loudnessDb != null || perceptualLoudnessDb != null) {
                    PlayerResponse.PlayerConfig.AudioConfig(loudnessDb, perceptualLoudnessDb)
                } else {
                    null
                },
            videoDetails =
                metadata?.let {
                    PlayerResponse.VideoDetails(
                        videoId = videoId,
                        title = it.title,
                        author = it.author,
                        channelId = it.channelId.orEmpty(),
                        lengthSeconds = it.durationSeconds?.toString().orEmpty(),
                        musicVideoType = it.musicVideoType,
                        viewCount = it.viewCount,
                        thumbnail =
                            Thumbnails(
                                it.thumbnails.map { thumbnail ->
                                    Thumbnail(thumbnail.url, thumbnail.width, thumbnail.height)
                                },
                            ),
                    )
                },
            playbackTracking =
                tracking?.let {
                    PlayerResponse.PlaybackTracking(
                        videostatsPlaybackUrl =
                            it.playbackUrl?.let(PlayerResponse.PlaybackTracking::VideostatsPlaybackUrl),
                        videostatsWatchtimeUrl =
                            it.watchtimeUrl?.let(PlayerResponse.PlaybackTracking::VideostatsWatchtimeUrl),
                        atrUrl = null,
                    )
                },
            format =
                PlayerResponse.StreamingData.Format(
                    itag = itag,
                    url = audioUrl,
                    mimeType = fullMimeType,
                    bitrate = bitrate ?: 0,
                    width = null,
                    height = null,
                    contentLength = contentLengthBytes,
                    quality = "",
                    fps = null,
                    qualityLabel = null,
                    averageBitrate = bitrate,
                    audioQuality = null,
                    approxDurationMs = metadata?.durationSeconds?.times(1000)?.toString(),
                    audioSampleRate = sampleRate,
                    audioChannels = null,
                    loudnessDb = loudnessDb,
                    lastModified = null,
                    signatureCipher = null,
                    cipher = null,
                    audioTrack = null,
                ),
            streamUrl = audioUrl,
            streamExpiresInSeconds =
                expiresAt
                    ?.let { ((it.toEpochMilliseconds() - Clock.System.now().toEpochMilliseconds()) / 1000L).toInt() }
                    ?.coerceAtLeast(1)
                    ?: DEFAULT_STREAM_TTL_SECONDS,
            streamClient = clientName,
            streamHeaders = headers,
            requireBoundedRange = this.requireBoundedRange,
            rangeChunkSizeBytes = this.rangeChunkSizeBytes,
            useRangeChunks = this.useRangeChunks,
        )
    }

    private data class FallbackClientProfile(
        val clientName: String,
        val clientId: String,
        val clientVersion: String,
        val userAgent: String,
        val deviceMake: String? = null,
        val deviceModel: String? = null,
        val osName: String? = null,
        val osVersion: String? = null,
        val androidSdkVersion: Int? = null,
        val requiresEmbed: Boolean = false,
    )

    private val fallbackJson = Json { ignoreUnknownKeys = true }

    private val fallbackClients = listOf(
        FallbackClientProfile(
            clientName = "ANDROID_VR",
            clientId = "28",
            clientVersion = "1.65.10",
            userAgent = "com.google.android.apps.youtube.vr.oculus/1.65.10 (Linux; U; Android 12L; eureka-user Build/SQ3A.220605.009.A1) gzip",
            deviceMake = "Oculus",
            deviceModel = "Quest 3",
            osName = "Android",
            osVersion = "12L",
            androidSdkVersion = 32,
        ),
        FallbackClientProfile(
            clientName = "TVHTML5_SIMPLY_EMBEDDED_PLAYER",
            clientId = "85",
            clientVersion = "2.0",
            userAgent = "Mozilla/5.0 (PlayStation; PlayStation 4/12.00) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/15.4 Safari/605.1.15",
            requiresEmbed = true,
        ),
        FallbackClientProfile(
            clientName = "ANDROID",
            clientId = "3",
            clientVersion = "20.10.38",
            userAgent = "com.google.android.youtube/20.10.38 (Linux; U; Android 11) gzip",
            osName = "Android",
            osVersion = "11",
            androidSdkVersion = 30,
        ),
        FallbackClientProfile(
            clientName = "IOS",
            clientId = "5",
            clientVersion = "20.10.4",
            userAgent = "com.google.ios.youtube/20.10.4 (iPhone16,2; U; CPU iOS 18_3_2 like Mac OS X;)",
            deviceMake = "Apple",
            deviceModel = "iPhone16,2",
            osName = "iPhone",
            osVersion = "18.3.2.22D82",
        ),
    )

    private suspend fun fallbackPlayerResponseForPlayback(
        videoId: String,
        playlistId: String?,
        audioQuality: InnerTubeXAudioQuality,
        excludedClients: Set<String>,
    ): PlaybackData? {
        val httpClient = YouTube.extractionTransport().httpClient
        val visitorData = YouTube.visitorData?.takeIf { it.isNotBlank() }
        val candidates = fallbackClients.filterNot { it.clientName in excludedClients }
        if (candidates.isEmpty()) return null

        for (profile in candidates) {
            try {
                val clientObj = buildJsonObject {
                    put("clientName", profile.clientName)
                    put("clientVersion", profile.clientVersion)
                    put("hl", "en")
                    put("gl", "US")
                    visitorData?.let { put("visitorData", it) }
                    profile.deviceMake?.let { put("deviceMake", it) }
                    profile.deviceModel?.let { put("deviceModel", it) }
                    profile.osName?.let { put("osName", it) }
                    profile.osVersion?.let { put("osVersion", it) }
                    profile.androidSdkVersion?.let { put("androidSdkVersion", it) }
                }
                val contextObj = buildJsonObject {
                    put("client", clientObj)
                    if (profile.requiresEmbed) {
                        put(
                            "thirdParty",
                            buildJsonObject {
                                put("embedUrl", "https://www.youtube.com/watch?v=$videoId")
                            },
                        )
                    }
                }
                val payload = buildJsonObject {
                    put("context", contextObj)
                    put("videoId", videoId)
                    playlistId?.takeIf { it.isNotBlank() }?.let { put("playlistId", it) }
                    put("contentCheckOk", true)
                    put("racyCheckOk", true)
                }

                val response = httpClient.post("https://www.youtube.com/youtubei/v1/player?prettyPrint=false") {
                    header("Content-Type", "application/json")
                    header("User-Agent", profile.userAgent)
                    header("X-YouTube-Client-Name", profile.clientId)
                    header("X-YouTube-Client-Version", profile.clientVersion)
                    header("X-Goog-Api-Format-Version", "2")
                    visitorData?.let { header("X-Goog-Visitor-Id", it) }
                    setBody(payload.toString())
                }
                if (response.status.value !in 200..299) {
                    Timber.tag(TAG).w("Fallback client ${profile.clientName} HTTP ${response.status.value}")
                    continue
                }

                val root = fallbackJson.parseToJsonElement(response.bodyAsText()) as? JsonObject ?: continue
                val playability = root["playabilityStatus"] as? JsonObject
                val status = playability?.get("status")?.jsonPrimitive?.contentOrNull
                if (status != "OK") {
                    val reason = playability?.get("reason")?.jsonPrimitive?.contentOrNull
                    Timber.tag(TAG).w("Fallback client ${profile.clientName} unplayable status=$status reason=$reason")
                    continue
                }

                val playbackData = parseFallbackPlaybackData(videoId, root, profile, audioQuality)
                if (playbackData != null) {
                    Timber.tag(TAG).i(
                        "Fallback client ${profile.clientName} resolved stream for $videoId (itag=${playbackData.format.itag})",
                    )
                    return playbackData
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                Timber.tag(TAG).w(error, "Fallback client ${profile.clientName} failed for $videoId")
            }
        }
        return null
    }

    private fun parseFallbackPlaybackData(
        videoId: String,
        root: JsonObject,
        profile: FallbackClientProfile,
        audioQuality: InnerTubeXAudioQuality,
    ): PlaybackData? {
        val streamingData = root["streamingData"]?.jsonObject ?: return null
        val adaptiveFormats = (streamingData["adaptiveFormats"] as? JsonArray).orEmpty()
        val progressiveFormats = (streamingData["formats"] as? JsonArray).orEmpty()

        val audioFormats = adaptiveFormats.mapNotNull { element ->
            val obj = element as? JsonObject ?: return@mapNotNull null
            val url = obj["url"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val mimeType = obj["mimeType"]?.jsonPrimitive?.contentOrNull.orEmpty()
            if (!mimeType.startsWith("audio/")) return@mapNotNull null
            obj to url
        }
        val pool =
            if (audioFormats.isNotEmpty()) {
                val originals = audioFormats.filter { (obj, _) ->
                    obj["audioTrack"]?.jsonObject?.get("isAutoDubbed")?.jsonPrimitive?.booleanOrNull != true
                }
                originals.ifEmpty { audioFormats }
            } else {
                progressiveFormats.mapNotNull { element ->
                    val obj = element as? JsonObject ?: return@mapNotNull null
                    val url = obj["url"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                    obj to url
                }
            }
        if (pool.isEmpty()) return null

        val (selectedObj, selectedUrl) =
            if (audioQuality == InnerTubeXAudioQuality.LOW) {
                pool.minByOrNull { (obj, _) -> obj["bitrate"]?.jsonPrimitive?.intOrNull ?: Int.MAX_VALUE }
            } else {
                pool.maxByOrNull { (obj, _) -> obj["bitrate"]?.jsonPrimitive?.intOrNull ?: 0 }
            } ?: return null

        val audioConfigObj = root["playerConfig"]?.jsonObject?.get("audioConfig")?.jsonObject
        val loudnessDb = audioConfigObj?.get("loudnessDb")?.jsonPrimitive?.doubleOrNull
        val perceptualLoudnessDb = audioConfigObj?.get("perceptualLoudnessDb")?.jsonPrimitive?.doubleOrNull

        val videoDetailsObj = root["videoDetails"]?.jsonObject
        val thumbnails =
            videoDetailsObj
                ?.get("thumbnail")
                ?.jsonObject
                ?.get("thumbnails")
                ?.jsonArray
                ?.mapNotNull { item ->
                    val thumb = item as? JsonObject ?: return@mapNotNull null
                    val url = thumb["url"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
                    val width = thumb["width"]?.jsonPrimitive?.intOrNull ?: 0
                    val height = thumb["height"]?.jsonPrimitive?.intOrNull ?: 0
                    Thumbnail(url, width, height)
                }
                .orEmpty()

        val trackingObj = root["playbackTracking"]?.jsonObject
        val expiresInSeconds =
            streamingData["expiresInSeconds"]?.jsonPrimitive?.contentOrNull?.toIntOrNull()
                ?.coerceAtLeast(1)
                ?: DEFAULT_STREAM_TTL_SECONDS

        return PlaybackData(
            audioConfig =
                if (loudnessDb != null || perceptualLoudnessDb != null) {
                    PlayerResponse.PlayerConfig.AudioConfig(loudnessDb, perceptualLoudnessDb)
                } else {
                    null
                },
            videoDetails =
                videoDetailsObj?.let { details ->
                    PlayerResponse.VideoDetails(
                        videoId = videoId,
                        title = details["title"]?.jsonPrimitive?.contentOrNull,
                        author = details["author"]?.jsonPrimitive?.contentOrNull,
                        channelId = details["channelId"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                        lengthSeconds = details["lengthSeconds"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                        musicVideoType = details["musicVideoType"]?.jsonPrimitive?.contentOrNull,
                        viewCount = details["viewCount"]?.jsonPrimitive?.contentOrNull,
                        thumbnail = Thumbnails(thumbnails),
                    )
                },
            playbackTracking =
                trackingObj?.let { tracking ->
                    PlayerResponse.PlaybackTracking(
                        videostatsPlaybackUrl =
                            tracking["videostatsPlaybackUrl"]?.jsonObject?.get("baseUrl")?.jsonPrimitive?.contentOrNull
                                ?.let(PlayerResponse.PlaybackTracking::VideostatsPlaybackUrl),
                        videostatsWatchtimeUrl =
                            tracking["videostatsWatchtimeUrl"]?.jsonObject?.get("baseUrl")?.jsonPrimitive?.contentOrNull
                                ?.let(PlayerResponse.PlaybackTracking::VideostatsWatchtimeUrl),
                        atrUrl = null,
                    )
                },
            format =
                PlayerResponse.StreamingData.Format(
                    itag = selectedObj["itag"]?.jsonPrimitive?.intOrNull ?: 0,
                    url = selectedUrl,
                    mimeType = selectedObj["mimeType"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                    bitrate = selectedObj["bitrate"]?.jsonPrimitive?.intOrNull ?: 0,
                    width = selectedObj["width"]?.jsonPrimitive?.intOrNull,
                    height = selectedObj["height"]?.jsonPrimitive?.intOrNull,
                    contentLength = selectedObj["contentLength"]?.jsonPrimitive?.contentOrNull?.toLongOrNull(),
                    quality = selectedObj["quality"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                    fps = selectedObj["fps"]?.jsonPrimitive?.intOrNull,
                    qualityLabel = selectedObj["qualityLabel"]?.jsonPrimitive?.contentOrNull,
                    averageBitrate = selectedObj["averageBitrate"]?.jsonPrimitive?.intOrNull,
                    audioQuality = selectedObj["audioQuality"]?.jsonPrimitive?.contentOrNull,
                    approxDurationMs = selectedObj["approxDurationMs"]?.jsonPrimitive?.contentOrNull,
                    audioSampleRate = selectedObj["audioSampleRate"]?.jsonPrimitive?.contentOrNull?.toIntOrNull(),
                    audioChannels = selectedObj["audioChannels"]?.jsonPrimitive?.intOrNull,
                    loudnessDb = selectedObj["loudnessDb"]?.jsonPrimitive?.doubleOrNull,
                    lastModified = selectedObj["lastModified"]?.jsonPrimitive?.contentOrNull?.toLongOrNull(),
                    signatureCipher = null,
                    cipher = null,
                    audioTrack = null,
                ),
            streamUrl = selectedUrl,
            streamExpiresInSeconds = expiresInSeconds,
            streamClient = profile.clientName,
            streamHeaders = mapOf("User-Agent" to profile.userAgent),
            requireBoundedRange = false,
            rangeChunkSizeBytes = 0L,
            useRangeChunks = false,
        )
    }
}
