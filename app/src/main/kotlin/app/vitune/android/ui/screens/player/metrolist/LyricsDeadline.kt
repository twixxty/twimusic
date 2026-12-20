/*
 * Adapted from Metrolist (GPL-3.0): ui/components/lyrics/LyricsDeadlinePosition.kt
 */

package app.vitune.android.ui.screens.player.metrolist

internal fun nextLyricsDeadlineIndex(
    deadlines: List<Long>,
    positionMs: Long,
): Int {
    val index = deadlines.binarySearch(positionMs)
    return if (index >= 0) index + 1 else -index - 1
}
