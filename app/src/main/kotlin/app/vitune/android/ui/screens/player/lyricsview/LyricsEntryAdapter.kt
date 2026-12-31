package app.vitune.android.ui.screens.player.lyricsview

import app.vitune.android.lyrics.LyricsEntry
import app.vitune.android.preferences.PlayerPreferences
import app.vitune.android.ui.screens.player.metrolist.model.LyricsEntry as MetroEntry
import app.vitune.android.ui.screens.player.metrolist.model.WordTimestamp as MetroWord

private fun String.containsJapaneseChars(): Boolean = any {
    it in '\u3040'..'\u30FF' || it in '\u3400'..'\u4DBF' || it in '\u4E00'..'\u9FFF' ||
        it in '\uFF66'..'\uFF9F'
}

/** Snapshot of TwiMusic's (flow backed) entries in the shape the Metrolist renderers expect. */
internal fun List<LyricsEntry>.toMetroEntries(
    romanizedOnly: Boolean = PlayerPreferences.lyricsRomanizedOnly
): List<MetroEntry> = map { entry ->
    val words = entry.words?.map {
        MetroWord(
            text = it.text,
            startTime = it.startTime,
            endTime = it.endTime,
            hasTrailingSpace = it.hasTrailingSpace,
            isBackground = entry.isBackground
        )
    }
    val romanWordTexts = entry.wordRomanizationsFlow.value
    val romanizedWords = if (words != null && romanWordTexts != null && romanWordTexts.size == words.size) {
        words.mapIndexed { i, w -> w.copy(text = romanWordTexts[i] ?: w.text) }
    } else null
    val lineRoman = entry.romanizedTextFlow.value?.takeIf { it.isNotBlank() }
    val replaceWithRoman = romanizedOnly && entry.text.containsJapaneseChars() &&
        (romanizedWords != null || lineRoman != null)

    if (replaceWithRoman) {
        if (romanizedWords != null) {
            val compactedWords = romanizedWords.filter { it.text.isNotBlank() }
            val replacedText = compactedWords.joinToString("") { w ->
                w.text + if (w.hasTrailingSpace) " " else ""
            }.trim().ifBlank { lineRoman ?: entry.text }
            MetroEntry(
                time = entry.time,
                text = replacedText,
                words = compactedWords.ifEmpty { null },
                agent = entry.agent,
                isBackground = entry.isBackground,
                attachToNext = entry.attachToNext,
                translatedText = entry.translatedTextFlow.value,
                romanizedText = null,
                romanizedWords = null
            )
        } else {
            MetroEntry(
                time = entry.time,
                text = lineRoman ?: entry.text,
                words = null,
                agent = entry.agent,
                isBackground = entry.isBackground,
                attachToNext = entry.attachToNext,
                translatedText = entry.translatedTextFlow.value,
                romanizedText = null,
                romanizedWords = null
            )
        }
    } else {
        MetroEntry(
            time = entry.time,
            text = entry.text,
            words = words,
            agent = entry.agent,
            isBackground = entry.isBackground,
            attachToNext = entry.attachToNext,
            translatedText = entry.translatedTextFlow.value,
            romanizedText = lineRoman,
            romanizedWords = romanizedWords
        )
    }
}
