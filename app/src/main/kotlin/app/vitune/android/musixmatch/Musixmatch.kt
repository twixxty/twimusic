package app.vitune.android.musixmatch

import app.vitune.android.musixmatch.models.*
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.compression.ContentEncoding
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.http.ContentType
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.async
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.decodeFromJsonElement
import timber.log.Timber

import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.text.SimpleDateFormat
import java.util.Base64
import java.util.Date
import java.util.Locale
import java.util.concurrent.atomic.AtomicReference
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec
import kotlin.math.abs

object Musixmatch {
    private const val USER_AGENT = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"
    private const val BASE_URL = "https://apic.musixmatch.com/ws/1.1/"
    private const val APP_ID = "android-player-v1.0"

    private val secretCache = AtomicReference<String?>(null)
    private val tokenCache = AtomicReference<String?>(null)
    private val processGuid = java.util.UUID.randomUUID().toString()

    private val client by lazy {
        app.vitune.android.utils.SharedHttp.ktorClient {
            expectSuccess = false
            install(ContentNegotiation) {
                val json = Json {
                    ignoreUnknownKeys = true
                    explicitNulls = false
                    encodeDefaults = true
                }
                json(json)
                json(json, ContentType.Text.Html)
                json(json, ContentType.Text.Plain)
            }
            install(ContentEncoding) {
                gzip()
                deflate()
            }
        }
    }

    private suspend fun getSecret(): String {
        val cached = secretCache.get()
        if (cached != null) return cached

        val secret = try {
            val searchPage = client.get("https://www.musixmatch.com/explore") {
                header("User-Agent", USER_AGENT)
                header("Cookie", "mxm_bab=AB")
                header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,image/avif,image/webp,image/apng,*/*;q=0.8")
                header("Accept-Language", "en-US,en;q=0.9")
                header("Sec-Fetch-Dest", "document")
                header("Sec-Fetch-Mode", "navigate")
                header("Sec-Fetch-Site", "none")
                header("Sec-Fetch-User", "?1")
                header("Upgrade-Insecure-Requests", "1")
            }.body<String>()

            val regex = """src="([^"]*/_next/static/chunks/pages/_app-[^"]+\.js)"""".toRegex()
            val match = regex.find(searchPage) ?: throw IllegalStateException("Could not find _app JS in Musixmatch page")
            val rawAppJsUrl = match.groupValues[1]
            val appJsUrl = if (rawAppJsUrl.startsWith("http")) rawAppJsUrl else {
                "https://www.musixmatch.com" + if (rawAppJsUrl.startsWith("/")) rawAppJsUrl else "/$rawAppJsUrl"
            }

            val jsContent = client.get(appJsUrl) {
                header("User-Agent", USER_AGENT)
                header("Accept", "*/*")
                header("Accept-Language", "en-US,en;q=0.9")
                header("Sec-Fetch-Dest", "script")
                header("Sec-Fetch-Mode", "no-cors")
                header("Sec-Fetch-Site", "cross-site")
            }.body<String>()

            val secretRegex = """from\(\s*"(.*?)"\s*\.split""".toRegex()
            val secretMatch = secretRegex.find(jsContent) ?: throw IllegalStateException("Could not find secret in Musixmatch JS")
            val encodedSecret = secretMatch.groupValues[1]
            
            val reversed = encodedSecret.reversed()
            val decodedBytes = Base64.getDecoder().decode(reversed)
            String(decodedBytes, StandardCharsets.UTF_8)
        } catch (e: Exception) {
            Timber.tag("Musixmatch").d("Failed to fetch secret dynamically, falling back to static secret: ${e.message}")
            "e9966b7e2aff48cb090d7c1bebd9d7a2"
        }
        
        secretCache.set(secret)
        return secret
    }

    private fun sign(url: String, secret: String): String {
        val normalizedUrl = url.replace("%20", "+").replace(" ", "+")
        val formatter = SimpleDateFormat("yyyyMMdd", Locale.US).apply {
            timeZone = java.util.TimeZone.getTimeZone("UTC")
        }
        val dateStr = formatter.format(Date())
        val message = normalizedUrl + dateStr
        
        val keySpec = SecretKeySpec(secret.toByteArray(StandardCharsets.UTF_8), "HmacSHA256")
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(keySpec)
        
        val hmacBytes = mac.doFinal(message.toByteArray(StandardCharsets.UTF_8))
        val base64Sig = Base64.getEncoder().encodeToString(hmacBytes)
        val encodedSig = URLEncoder.encode(base64Sig, StandardCharsets.UTF_8.name())
        
        return "$normalizedUrl&signature=$encodedSig&signature_protocol=sha256"
    }

    private suspend fun getUserToken(secret: String): String {
        val cached = tokenCache.get()
        if (cached != null) return cached

        val tokenUrl = "${BASE_URL}token.get?app_id=$APP_ID&guid=$processGuid&format=json"
        val signedUrl = sign(tokenUrl, secret)
        
        val response = client.get(signedUrl) {
            header("User-Agent", USER_AGENT)
            header("Accept", "application/json, text/plain, */*")
            header("Accept-Language", "en-US,en;q=0.9")
        }.body<TokenResponse>()

        val bodyElement = response.message.body
        val userToken = if (bodyElement is kotlinx.serialization.json.JsonObject) {
            val json = Json { ignoreUnknownKeys = true }
            val bodyObj = json.decodeFromJsonElement<TokenResponseBody>(bodyElement)
            bodyObj.userToken
        } else {
            null
        }

        if (userToken == null) {
            val code = response.message.header.statusCode
            throw IllegalStateException("Failed to retrieve user_token from Musixmatch (status: $code)")
        }

        tokenCache.set(userToken)
        return userToken
    }

    private class TokenExpiredException(message: String) : Exception(message)

    private fun checkStatusCode(statusCode: Int) {
        if (statusCode == 401 || statusCode == 402) {
            tokenCache.set(null)
            secretCache.set(null)
            throw TokenExpiredException("Token expired or unauthorized (status: $statusCode)")
        }
    }

    private suspend fun <T> runWithTokenRetry(block: suspend () -> T): T {
        return try {
            block()
        } catch (e: TokenExpiredException) {
            tokenCache.set(null)
            secretCache.set(null)
            try {
                block()
            } catch (retryException: Exception) {
                tokenCache.set(null)
                secretCache.set(null)
                throw retryException
            }
        } catch (e: Exception) {
            tokenCache.set(null)
            secretCache.set(null)
            throw e
        }
    }

    suspend fun getLyrics(
        title: String,
        artist: String,
        duration: Int,
        album: String? = null
    ): Result<String> = runCatching {
        runWithTokenRetry {
            val secret = getSecret()
            val token = getUserToken(secret)

            val encodedTitle = URLEncoder.encode(title, StandardCharsets.UTF_8.name())
            val encodedArtist = URLEncoder.encode(artist, StandardCharsets.UTF_8.name())
            val searchUrl = "${BASE_URL}track.search?app_id=$APP_ID&format=json&q_track=$encodedTitle&q_artist=$encodedArtist&f_has_lyrics=true&page_size=10&usertoken=$token"
            val signedSearch = sign(searchUrl, secret)

            val searchResponse = client.get(signedSearch) {
                header("User-Agent", USER_AGENT)
                header("Accept", "application/json, text/plain, */*")
                header("Accept-Language", "en-US,en;q=0.9")
            }.body<SearchTrackResponse>()

            val searchHeader = searchResponse.message.header
            checkStatusCode(searchHeader.statusCode)

            val bodyElement = searchResponse.message.body
            val trackList = if (bodyElement is kotlinx.serialization.json.JsonObject) {
                val json = Json { ignoreUnknownKeys = true }
                val bodyObj = json.decodeFromJsonElement<SearchTrackResponseBody>(bodyElement)
                bodyObj.trackList
            } else {
                emptyList()
            }

            if (trackList.isEmpty()) {
                val code = searchResponse.message.header.statusCode
                throw IllegalStateException("Track not found on Musixmatch (status: $code)")
            }

            val normalizedQueryTitle = cleanText(title)
            Timber.tag("Musixmatch").d("Searching for track: Title='$title', Artist='$artist', Duration=$duration")

            val bestTrack = trackList.map { it.track }.minByOrNull { track ->
                val trackTitleCleaned = cleanText(track.trackName)
                val textScore = when {
                    trackTitleCleaned == normalizedQueryTitle -> 0
                    trackTitleCleaned.contains(normalizedQueryTitle) || normalizedQueryTitle.contains(trackTitleCleaned) -> 1
                    else -> 2
                }

                val trackDur = track.trackLength ?: 0
                val durDelta = if (duration > 0 && trackDur > 0) abs(trackDur - duration) else if (trackDur == 0) 999 else Int.MAX_VALUE
                
                Timber.tag("Musixmatch").d("Track option: '${track.trackName}' by '${track.artistName}' (id=${track.trackId}, dur=${trackDur}s) -> textScore=$textScore, durDelta=$durDelta")
                
                (textScore.toLong() shl 32) + durDelta
            } ?: trackList[0].track

            Timber.tag("Musixmatch").d("Selected best track: '${bestTrack.trackName}' by '${bestTrack.artistName}' (id=${bestTrack.trackId})")
            val trackId = bestTrack.trackId

            return@runWithTokenRetry kotlinx.coroutines.coroutineScope {
                val richSyncJob = if (bestTrack.hasRichSync == 1 || bestTrack.hasRichSync == null) {
                    async { getRichSyncLyrics(trackId, token, secret) }
                } else null

                val subtitleJob = if (bestTrack.hasSubtitles == 1 || bestTrack.hasSubtitles == null) {
                    async { getSubtitleLyrics(trackId, token, secret) }
                } else null

                val lyricsJob = if (bestTrack.hasLyrics == 1 || bestTrack.hasLyrics == null) {
                    async { getPlainLyrics(trackId, token, secret) }
                } else null

                richSyncJob?.await()?.getOrNull()?.let { return@coroutineScope it }
                subtitleJob?.await()?.getOrNull()?.let { return@coroutineScope it }
                lyricsJob?.await()?.getOrNull()?.let { return@coroutineScope it }

                throw IllegalStateException("No lyrics found for trackId $trackId")
            }
        }
    }

    suspend fun getAllLyrics(
        title: String,
        artist: String,
        duration: Int,
        album: String? = null,
        callback: (String) -> Unit
    ) {
        runCatching {
            runWithTokenRetry {
                val secret = getSecret()
                val token = getUserToken(secret)

                val encodedTitle = URLEncoder.encode(title, StandardCharsets.UTF_8.name())
                val encodedArtist = URLEncoder.encode(artist, StandardCharsets.UTF_8.name())
                val searchUrl = "${BASE_URL}track.search?app_id=$APP_ID&format=json&q_track=$encodedTitle&q_artist=$encodedArtist&f_has_lyrics=true&page_size=10&usertoken=$token"
                val signedSearch = sign(searchUrl, secret)

                val searchResponse = client.get(signedSearch) {
                    header("User-Agent", USER_AGENT)
                    header("Accept", "application/json, text/plain, */*")
                    header("Accept-Language", "en-US,en;q=0.9")
                }.body<SearchTrackResponse>()

                val searchHeader = searchResponse.message.header
                checkStatusCode(searchHeader.statusCode)

                val bodyElement = searchResponse.message.body
                val trackList = if (bodyElement is kotlinx.serialization.json.JsonObject) {
                    val json = Json { ignoreUnknownKeys = true }
                    val bodyObj = json.decodeFromJsonElement<SearchTrackResponseBody>(bodyElement)
                    bodyObj.trackList
                } else {
                    emptyList()
                }

                if (trackList.isEmpty()) return@runWithTokenRetry

                val normalizedQueryTitle = cleanText(title)

                val bestTrack = trackList.map { it.track }.minByOrNull { track ->
                    val trackTitleCleaned = cleanText(track.trackName)
                    val textScore = when {
                        trackTitleCleaned == normalizedQueryTitle -> 0
                        trackTitleCleaned.contains(normalizedQueryTitle) || normalizedQueryTitle.contains(trackTitleCleaned) -> 1
                        else -> 2
                    }

                    val trackDur = track.trackLength ?: 0
                    val durDelta = if (duration > 0 && trackDur > 0) abs(trackDur - duration) else if (trackDur == 0) 999 else Int.MAX_VALUE
                    
                    (textScore.toLong() shl 32) + durDelta
                } ?: trackList[0].track

                val trackId = bestTrack.trackId

                kotlinx.coroutines.coroutineScope {
                    val richSyncJob = if (bestTrack.hasRichSync == 1 || bestTrack.hasRichSync == null) {
                        async { getRichSyncLyrics(trackId, token, secret) }
                    } else null

                    val subtitleJob = if (bestTrack.hasSubtitles == 1 || bestTrack.hasSubtitles == null) {
                        async { getSubtitleLyrics(trackId, token, secret) }
                    } else null

                    val plainJob = if (bestTrack.hasLyrics == 1 || bestTrack.hasLyrics == null) {
                        async { getPlainLyrics(trackId, token, secret) }
                    } else null

                    richSyncJob?.await()?.onSuccess { callback(it) }
                    subtitleJob?.await()?.onSuccess { callback(it) }
                    plainJob?.await()?.onSuccess { callback(it) }
                }
            }
        }.onFailure {
            Timber.tag("Musixmatch").d("getAllLyrics failed: ${it.message}")
        }
    }

    private suspend fun getRichSyncLyrics(trackId: Long, token: String, secret: String): Result<String> = runCatching {
        val richsyncUrl = "${BASE_URL}track.richsync.get?app_id=$APP_ID&format=json&track_id=$trackId&usertoken=$token"
        val signedUrl = sign(richsyncUrl, secret)
        
        val response = client.get(signedUrl) {
            header("User-Agent", USER_AGENT)
            header("Accept", "application/json, text/plain, */*")
            header("Accept-Language", "en-US,en;q=0.9")
        }.body<RichSyncResponse>()

        val statusCode = response.message.header.statusCode
        checkStatusCode(statusCode)

        val bodyElement = response.message.body
        val richsyncObj = if (bodyElement is kotlinx.serialization.json.JsonObject) {
            val json = Json { ignoreUnknownKeys = true }
            val bodyObj = json.decodeFromJsonElement<RichSyncResponseBody>(bodyElement)
            bodyObj.richsync
        } else {
            null
        }

        val body = richsyncObj?.richsyncBody ?: throw IllegalStateException("Richsync unavailable")
        val json = Json { ignoreUnknownKeys = true }
        val entries = json.decodeFromString<List<RichSyncEntry>>(body)
        
        convertRichSyncToLrc(entries)
    }

    private suspend fun getSubtitleLyrics(trackId: Long, token: String, secret: String): Result<String> = runCatching {
        val subtitleUrl = "${BASE_URL}track.subtitle.get?app_id=$APP_ID&format=json&track_id=$trackId&subtitle_format=lrc&usertoken=$token"
        val signedUrl = sign(subtitleUrl, secret)

        val response = client.get(signedUrl) {
            header("User-Agent", USER_AGENT)
            header("Accept", "application/json, text/plain, */*")
            header("Accept-Language", "en-US,en;q=0.9")
        }.body<TrackSubtitleResponse>()

        val statusCode = response.message.header.statusCode
        checkStatusCode(statusCode)

        val bodyElement = response.message.body
        val subtitleObj = if (bodyElement is kotlinx.serialization.json.JsonObject) {
            val json = Json { ignoreUnknownKeys = true }
            val bodyObj = json.decodeFromJsonElement<TrackSubtitleResponseBody>(bodyElement)
            bodyObj.subtitle
        } else {
            null
        }

        val body = subtitleObj?.subtitleBody ?: throw IllegalStateException("Subtitles unavailable")
        if (body.isBlank()) {
            throw IllegalStateException("Subtitle body is empty")
        }
        convertSubtitleJsonToLrc(body)
    }

    private suspend fun getPlainLyrics(trackId: Long, token: String, secret: String): Result<String> = runCatching {
        val lyricsUrl = "${BASE_URL}track.lyrics.get?app_id=$APP_ID&format=json&track_id=$trackId&usertoken=$token"
        val signedUrl = sign(lyricsUrl, secret)

        val response = client.get(signedUrl) {
            header("User-Agent", USER_AGENT)
            header("Accept", "application/json, text/plain, */*")
            header("Accept-Language", "en-US,en;q=0.9")
        }.body<TrackLyricsResponse>()

        val statusCode = response.message.header.statusCode
        checkStatusCode(statusCode)

        val bodyElement = response.message.body
        val lyricsObj = if (bodyElement is kotlinx.serialization.json.JsonObject) {
            val json = Json { ignoreUnknownKeys = true }
            val bodyObj = json.decodeFromJsonElement<TrackLyricsResponseBody>(bodyElement)
            bodyObj.lyrics
        } else {
            null
        }

        val body = lyricsObj?.lyricsBody ?: throw IllegalStateException("Lyrics body unavailable")
        if (body.isBlank()) {
            throw IllegalStateException("Lyrics body is empty")
        }
        body
    }

    private fun formatTime(timeMs: Long, isSyllable: Boolean): String {
        val minutes = (timeMs / 1000) / 60
        val seconds = (timeMs / 1000) % 60
        val millis = timeMs % 1000
        val prefix = if (isSyllable) "<" else "["
        val suffix = if (isSyllable) ">" else "]"
        return String.format(Locale.US, "%s%02d:%02d.%03d%s", prefix, minutes, seconds, millis, suffix)
    }

    private class RichToken(var text: String, val startMs: Long)

    /** Musixmatch only sends word start offsets, so a sensible sung length is estimated per word. */
    private fun estimateWordMs(text: String): Long =
        (text.trim().length * 110L + 150L).coerceIn(220L, 1300L)

    /**
     * Writes `<start>word ` tokens. Every word gets an explicit end marker: the next word's start
     * when they follow each other, otherwise an estimated end so a word is not "sung" across a pause.
     */
    private fun appendRichTokens(sb: StringBuilder, tokens: List<RichToken>, groupEndMs: Long) {
        tokens.forEachIndexed { i, token ->
            val last = i == tokens.lastIndex
            val nextStart = if (last) groupEndMs else tokens[i + 1].startMs
            sb.append(formatTime(token.startMs, isSyllable = true))
            sb.append(token.text)
            val estimate = estimateWordMs(token.text)
            val natural = (nextStart - token.startMs).coerceAtLeast(0L)
            when {
                last -> {
                    val end = if (natural > 4_000L) token.startMs + estimate else nextStart
                    if (end > token.startMs) sb.append(formatTime(end, isSyllable = true))
                }
                natural > estimate + 200L -> sb.append(formatTime(token.startMs + estimate, isSyllable = true))
            }
        }
    }

    internal fun convertRichSyncToLrc(entries: List<RichSyncEntry>): String {
        val sb = StringBuilder()
        for (entry in entries) {
            val lineText = entry.x.trim()
            if (lineText.isEmpty()) continue

            val lineStartMs = (entry.ts * 1000).toLong()
            val lineEndMs = (entry.te * 1000).toLong().coerceAtLeast(lineStartMs)

            // Words with their start; spaces stay attached to the word before them.
            val tokens = mutableListOf<RichToken>()
            for (word in entry.l) {
                if (word.c.isBlank()) {
                    tokens.lastOrNull()?.let { it.text += word.c }
                } else {
                    tokens.add(RichToken(word.c, ((entry.ts + word.o) * 1000).toLong()))
                }
            }

            sb.append(
                if (lineEndMs > lineStartMs)
                    "[" + formatTime(lineStartMs, false).trim('[', ']') + "~" + formatTime(lineEndMs, false).trim('[', ']') + "]"
                else formatTime(lineStartMs, isSyllable = false)
            )

            if (tokens.isEmpty()) {
                sb.append(lineText).append("\n")
                continue
            }

            // A trailing "(background vocal)" becomes a real background line part.
            val bgStart = tokens.indexOfFirst { it.text.trimStart().startsWith("(") }
            val hasTrailingBackground = bgStart > 0 &&
                tokens.last().text.trimEnd().endsWith(")") &&
                tokens.subList(bgStart, tokens.lastIndex).none { it.text.contains(")") }
            if (hasTrailingBackground) {
                val main = tokens.subList(0, bgStart)
                val bg = tokens.subList(bgStart, tokens.size)
                main.last().text = main.last().text.trimEnd() + " "
                appendRichTokens(sb, main, bg.first().startMs)
                sb.append("[bg:")
                appendRichTokens(sb, bg, lineEndMs)
                sb.append("]")
            } else {
                appendRichTokens(sb, tokens, lineEndMs)
            }
            sb.append("\n")
        }
        return sb.toString()
    }

    internal fun convertSubtitleJsonToLrc(body: String): String {
        return try {
            val entries = Json { ignoreUnknownKeys = true }.decodeFromString<List<SubtitleEntry>>(body)
            val sb = StringBuilder()
            entries.forEach { entry ->
                sb.append(formatTime((entry.time.total * 1000).toLong(), isSyllable = false))
                sb.append(entry.text)
                sb.append("\n")
            }
            sb.toString()
        } catch (e: Exception) {
            body
        }
    }

    internal fun cleanText(text: String): String {
        val noSpecialChars = text.replace(",", " ").replace("&", " ")
        return noSpecialChars.replace(Regex("\\(.*?\\)"), "")
            .replace(Regex("\\[.*?\\]"), "")
            .lowercase(Locale.US)
            .replace(Regex("[^a-z0-9 ]"), "")
            .replace(Regex("\\s+"), " ")
            .trim()
    }
}
