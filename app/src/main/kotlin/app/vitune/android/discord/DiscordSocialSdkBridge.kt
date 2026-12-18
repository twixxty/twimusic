package app.vitune.android.discord

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull

object DiscordSocialSdkBridge {
    private val available: Boolean =
        runCatching {
            System.loadLibrary("twimusic_discord_sdk")
            true
        }.getOrElse { false }

    val isAvailable: Boolean get() = available

    @Volatile
    var hasActivity: Boolean = false
        private set

    /**
     * The SDK's Java layer needs an Activity as its Android context (DiscordSocialSdkInit); without
     * it the first RPC connect crashes with a NullPointerException in resolveServiceIntent.
     */
    fun attachActivity(activity: android.app.Activity) {
        if (!available) return
        runCatching {
            Class.forName("com.discord.socialsdk.DiscordSocialSdkInit")
                .getMethod("setEngineActivity", android.app.Activity::class.java)
                .invoke(null, activity)
            hasActivity = true
        }.onFailure { android.util.Log.e("TwiMusicDiscordSDK", "setEngineActivity failed", it) }
    }

    fun initialize(applicationId: Long): Boolean {
        if (!available || !hasActivity) return false
        return runCatching {
            nativeInitialize(applicationId)
            true
        }.getOrDefault(false)
    }

    fun updatePresenceJson(applicationId: Long, frame: String): Boolean {
        if (!available) return false

        return runCatching {
            val root = Json.parseToJsonElement(frame).jsonObject
            val activities = root["d"]
                ?.jsonObject
                ?.get("activities")
                ?.jsonArray
                ?: return@runCatching false

            if (activities.isEmpty()) {
                nativeClearActivity()
                true
            } else {
                val activity = activities.first().jsonObject
                val assets = activity["assets"]?.jsonObject
                val timestamps = activity["timestamps"]?.jsonObject
                val metadata = activity["metadata"]?.jsonObject
                val buttonUrls = metadata?.get("button_urls")?.jsonArray

                val buttonLabels = activity["buttons"]?.jsonArray
                    ?.mapNotNull { it.jsonObject["label"]?.jsonPrimitive?.content }
                    ?: emptyList()

                nativeSetActivity(
                    applicationId,
                    activity["name"]?.jsonPrimitive?.content,
                    activity["type"]?.jsonPrimitive?.intOrNull ?: 2,
                    activity["details"]?.jsonPrimitive?.content,
                    activity["state"]?.jsonPrimitive?.content,
                    assets?.get("large_image")?.jsonPrimitive?.content,
                    assets?.get("large_text")?.jsonPrimitive?.content,
                    assets?.get("small_image")?.jsonPrimitive?.content,
                    assets?.get("small_text")?.jsonPrimitive?.content,
                    buttonLabels.getOrNull(0),
                    buttonUrls?.getOrNull(0)?.jsonPrimitive?.content,
                    buttonLabels.getOrNull(1),
                    buttonUrls?.getOrNull(1)?.jsonPrimitive?.content,
                    timestamps?.get("start")?.jsonPrimitive?.longOrNull ?: 0L,
                    timestamps?.get("end")?.jsonPrimitive?.longOrNull ?: 0L,
                )
                true
            }
        }.getOrDefault(false)
    }

    /** Hands the OAuth bearer token to the SDK client and connects it (the SDK sends presence itself). */
    fun connect(applicationId: Long, token: String): Boolean {
        if (!available || !hasActivity) return false
        return runCatching { nativeConnect(applicationId, token); true }.getOrDefault(false)
    }

    /** discordpp::Client::Status: 3 = Ready. -1 = no client. */
    fun status(): Int = if (available) runCatching { nativeStatus() }.getOrDefault(-1) else -1

    fun clear() {
        if (available) runCatching { nativeClearActivity() }
    }

    fun runCallbacks() {
        if (available) runCatching { nativeRunCallbacks() }
    }

    @JvmStatic
    private external fun nativeInitialize(applicationId: Long)

    @JvmStatic
    private external fun nativeSetActivity(
        applicationId: Long,
        name: String?,
        activityType: Int,
        details: String?,
        state: String?,
        largeImage: String?,
        largeText: String?,
        smallImage: String?,
        smallText: String?,
        button1Label: String?,
        button1Url: String?,
        button2Label: String?,
        button2Url: String?,
        startMs: Long,
        endMs: Long,
    )

    @JvmStatic
    private external fun nativeConnect(applicationId: Long, token: String)

    @JvmStatic
    private external fun nativeStatus(): Int

    @JvmStatic
    private external fun nativeClearActivity()

    @JvmStatic
    private external fun nativeRunCallbacks()
}
