package com.metrolist.innertube

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull

/**
 * The video side of a song / music video pair, from the /next response (the "Song | Video" switch
 * of YouTube Music).
 *
 * [segments] map a position of the song you are listening to onto the video: each entry is
 * `[songStartMs, videoStartMs, durationMs]`. Empty when the current id already is the video.
 */
data class MusicVideoCounterpart(
    val videoId: String,
    val segments: List<LongArray>,
) {
    fun videoPosition(songPositionMs: Long): Long {
        val position = songPositionMs.coerceAtLeast(0L)
        for (segment in segments) {
            if (position < segment[0]) return segment[1]
            val offset = position - segment[0]
            if (offset < segment[2]) return segment[1] + offset
        }
        return segments.lastOrNull()?.let { it[1] + it[2] } ?: position
    }
}

internal fun parseMusicVideoCounterpart(
    responseText: String,
    sourceVideoId: String,
): MusicVideoCounterpart? {
    val root = runCatching { Json.parseToJsonElement(responseText) }.getOrNull() ?: return null
    for (wrapper in root.findObjects("playlistPanelVideoWrapperRenderer")) {
        val primaryId = (wrapper["primaryRenderer"] as? JsonObject)?.panelVideoId() ?: continue
        val counterparts = wrapper["counterpart"] as? JsonArray ?: continue
        for (entry in counterparts) {
            val counterpart = entry as? JsonObject ?: continue
            val counterpartId =
                (counterpart["counterpartRenderer"] as? JsonObject)?.panelVideoId() ?: continue
            if (sourceVideoId == primaryId && counterpartId != sourceVideoId) {
                // The song is the primary side: the video is its counterpart.
                return MusicVideoCounterpart(counterpartId, counterpart.segments())
            }
            if (sourceVideoId == counterpartId && primaryId != sourceVideoId) {
                // The current id already is the video.
                return MusicVideoCounterpart(sourceVideoId, emptyList())
            }
        }
    }
    return null
}

private fun JsonObject.panelVideoId(): String? =
    (this["playlistPanelVideoRenderer"] as? JsonObject)
        ?.get("videoId")
        ?.jsonPrimitive
        ?.contentOrNull
        ?.takeIf { it.isNotBlank() }

private fun JsonObject.segments(): List<LongArray> =
    ((this["segmentMap"] as? JsonObject)?.get("segment") as? JsonArray)
        .orEmpty()
        .mapNotNull { element ->
            val segment = element as? JsonObject ?: return@mapNotNull null
            val primary = segment["primaryVideoStartTimeMilliseconds"]?.jsonPrimitive?.longOrNull
                ?: return@mapNotNull null
            val video = segment["counterpartVideoStartTimeMilliseconds"]?.jsonPrimitive?.longOrNull
                ?: return@mapNotNull null
            val duration = segment["durationMilliseconds"]?.jsonPrimitive?.longOrNull?.takeIf { it >= 0L }
                ?: return@mapNotNull null
            longArrayOf(primary, video, duration)
        }.sortedBy { it[0] }

private fun JsonElement.findObjects(key: String): Sequence<JsonObject> =
    sequence {
        when (this@findObjects) {
            is JsonObject -> {
                (this@findObjects[key] as? JsonObject)?.let { yield(it) }
                for (value in this@findObjects.values) yieldAll(value.findObjects(key))
            }

            is JsonArray -> {
                for (value in this@findObjects) yieldAll(value.findObjects(key))
            }

            else -> Unit
        }
    }
