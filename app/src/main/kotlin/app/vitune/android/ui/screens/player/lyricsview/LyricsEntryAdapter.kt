package app.vitune.android.ui.screens.player.lyricsview

import app.vitune.android.lyrics.LyricsEntry
import app.vitune.android.ui.screens.player.metrolist.model.LyricsEntry as MetroEntry
import app.vitune.android.ui.screens.player.metrolist.model.WordTimestamp as MetroWord

/** Snapshot of TwiMusic's (flow backed) entries in the shape the Metrolist renderers expect. */
internal fun List<LyricsEntry>.toMetroEntries(): List<MetroEntry> = map { entry ->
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
    MetroEntry(
        time = entry.time,
        text = entry.text,
        words = words,
        agent = entry.agent,
        isBackground = entry.isBackground,
        translatedText = entry.translatedTextFlow.value,
        romanizedText = entry.romanizedTextFlow.value,
        romanizedWords = romanizedWords
    )
}
