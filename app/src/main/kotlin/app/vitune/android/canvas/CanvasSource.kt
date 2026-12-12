package app.vitune.android.canvas

/** Where a player canvas can come from. */
enum class CanvasSource(val id: String, val displayName: String, val icon: Int) {
    AppleMusic("apple", "Apple Music", app.vitune.android.R.drawable.ms_music_note),
    Spotify("spotify", "Spotify Canvas", app.vitune.android.R.drawable.ms_smartphone),
    YouTube("youtube", "YouTube video", app.vitune.android.R.drawable.ms_play_circle)
}
