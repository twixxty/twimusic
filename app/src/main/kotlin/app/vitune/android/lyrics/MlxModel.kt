/*
 * Metrolist Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package app.vitune.android.lyrics

import kotlinx.serialization.Serializable

@Serializable
data class MlxWordTimestamp(
    val text: String,
    val startTime: Double,
    val endTime: Double,
    val hasTrailingSpace: Boolean = true,
    val isBackground: Boolean = false,
    val isLineTimed: Boolean = false,
)

@Serializable
data class MlxLyricsEntry(
    val time: Long,
    val text: String,
    val words: List<MlxWordTimestamp>? = null,
    val agent: String? = null,
    val endTime: Long? = null,
    val isBackground: Boolean = false,
    val translatedText: String? = null,
    val romanizedText: String? = null,
    val romanizedWords: List<MlxWordTimestamp>? = null,
    val songPart: String? = null,
    val backgroundText: String? = null,
    val backgroundTranslatedText: String? = null,
    val translationLanguage: String? = null,
    val translationMode: String = "Literal",
) : Comparable<MlxLyricsEntry> {
    override fun compareTo(other: MlxLyricsEntry): Int = (time - other.time).toInt()
}

enum class MlxAgentType {
    PERSON,
    GROUP,
    OTHER,
    ;

    companion object {
        fun fromString(value: String): MlxAgentType =
            when (value.trim().lowercase()) {
                "group" -> GROUP
                "other" -> OTHER
                else -> PERSON
            }
    }
}

@Serializable
data class MlxAgentInfo(
    val id: String,
    val type: MlxAgentType,
    val name: String? = null,
    val color: String? = null,
)

@Serializable
data class MlxMeta(
    val version: String = "1.0",
    val lyricSource: String? = null,
    val lastFetched: String? = null,
    val ignoreRetiming: Boolean = false,
    val provider: String? = null,
    val subprovider: String? = null,
    val sourceFormat: String? = null,
    val syncType: String? = null,
    val sourceId: String? = null,
    val curator: String? = null,
    val lyricsCurator: String? = null,
    val lyricsCuratorId: String? = null,
    val copyright: String? = null,
)

@Serializable
data class MlxSong(
    val title: String? = null,
    val artist: String? = null,
    val youtubeId: String? = null,
    val songwriters: List<String> = emptyList(),
    val album: String? = null,
    val durationMs: Long? = null,
    val isrc: String? = null,
    val platformId: String? = null,
    val language: String? = null,
    val romanizationLanguage: String? = null,
    val translationLanguage: String? = null,
)

@Serializable
data class MlxColors(
    val background: String? = null,
    val text: String? = null,
    val highlight: String? = null,
)

@Serializable
data class MlxSongPart(
    val name: String,
    val startMs: Long,
    val endMs: Long? = null,
)

data class MlxDocument(
    val meta: MlxMeta = MlxMeta(),
    val song: MlxSong = MlxSong(),
    val agents: Map<String, MlxAgentInfo> = emptyMap(),
    val lines: List<MlxLyricsEntry> = emptyList(),
    val songParts: List<MlxSongPart> = emptyList(),
    val colors: MlxColors? = null,
)
