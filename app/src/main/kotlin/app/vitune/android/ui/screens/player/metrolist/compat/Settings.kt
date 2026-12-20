/*
 * Compatibility layer: the ported Metrolist lyrics renderers read `Settings.shared.*`.
 * Here those reads are backed by TwiMusic's own preferences, so the options already
 * present in TwiMusic keep working with the Metrolist UI.
 */

package app.vitune.android.ui.screens.player.metrolist.compat

import app.vitune.android.preferences.PlayerPreferences

object Settings {
    val shared: MetroSettings = MetroSettings
}

object MetroSettings {
    /** Base text size in sp. TwiMusic scales it per orientation through textSizeMultiplier. */
    const val BASE_TEXT_SIZE_SP = 30f

    val lyricsTextSize: Float get() = BASE_TEXT_SIZE_SP
    val lyricsLineSpacing: Float get() = 1.2f

    /** Mapped from [PlayerPreferences.lyricsAnimationStyle]; consumed by LyricsAnimationStyle.fromString. */
    val lyricsAnimationStyle: String get() = PlayerPreferences.lyricsAnimationStyle.name

    val isLyricsRomanizationActive: Boolean get() = PlayerPreferences.lyricsShowRomanization
    val lyricsShowTranslations: Boolean get() = PlayerPreferences.lyricsShowTranslation
    val lyricsAiTranslationEnabled: Boolean get() = PlayerPreferences.lyricsAutoTranslate

    // TwiMusic has no equivalents for these; they keep Metrolist's defaults.
    val lyricsRomanizeAsMain: Boolean get() = false
    val lyricsShowOriginalLyrics: Boolean get() = true
    val lyricsSyllableRomanizationEnabled: Boolean get() = true
    val lyricsAlwaysShowBackgroundLines: Boolean get() = false
    val globalLyricsOffsetMs: Int get() = 0
    val playbackSpeed: Float get() = 1f
}
