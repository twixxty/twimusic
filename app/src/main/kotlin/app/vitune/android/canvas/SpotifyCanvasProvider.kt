package app.vitune.android.canvas

import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.readBytes
import io.ktor.http.HttpStatusCode
import io.ktor.client.request.get
import io.ktor.client.request.parameter
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

object SpotifyCanvasProvider {
    private val client = HttpClient(OkHttp) {
        expectSuccess = false
    }

    private val json = Json { ignoreUnknownKeys = true }

    /**
     * Spotify canvas through artwork.boidu.dev: no Spotify login needed. [durationSeconds] helps
     * the server pick the right version of the track.
     */
    suspend fun getCanvasUrlFromApi(
        title: String,
        artist: String,
        album: String?,
        durationSeconds: Int?
    ): String? = runCatching {
        val response = client.get("https://artwork.boidu.dev/canvas") {
            parameter("s", title)
            parameter("a", artist)
            if (!album.isNullOrBlank()) parameter("al", album)
            if (durationSeconds != null && durationSeconds > 0) parameter("d", durationSeconds)
        }
        if (response.status != HttpStatusCode.OK) return@runCatching null
        val root = json.parseToJsonElement(String(response.readBytes(), Charsets.UTF_8)).jsonObject
        if (root["error"]?.jsonPrimitive?.contentOrNull != null) return@runCatching null
        root["videoUrl"]?.jsonPrimitive?.contentOrNull?.takeIf { it.startsWith("http") }
    }.getOrNull()

    suspend fun getCanvasUrl(trackId: String, accessToken: String): Result<String> = runCatching {
        val trackUri = "spotify:track:$trackId"
        
        val uriBytes = trackUri.toByteArray(Charsets.UTF_8)
        val innerMessage = ByteArray(2 + uriBytes.size)
        innerMessage[0] = 0x0A
        innerMessage[1] = uriBytes.size.toByte()
        uriBytes.copyInto(innerMessage, 2)
        
        val payload = ByteArray(2 + innerMessage.size)
        payload[0] = 0x0A
        payload[1] = innerMessage.size.toByte()
        innerMessage.copyInto(payload, 2)

        val response = client.post("https://spclient.wg.spotify.com/canvaz-cache/v0/canvases") {
            header("Authorization", "Bearer $accessToken")
            header("Content-Type", "application/x-protobuf")
            header("Accept", "application/x-protobuf")
            setBody(payload)
        }

        if (response.status != HttpStatusCode.OK) {
            error("Canvas API error: ${response.status}")
        }

        val resBytes = response.readBytes()
        val text = String(resBytes, Charsets.UTF_8)
        
        val regex = Regex("https://[a-zA-Z0-9./_\\-?=&#]+")
        val urls = regex.findAll(text).map { it.value }.toList()
        
        val canvasUrl = urls.find { it.contains("canvaz") || it.contains("video") }
            ?: error("Canvas URL not found in response")
        canvasUrl
    }
}
