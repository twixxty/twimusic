package app.vitune.android.canvas

/** Where a player canvas can come from. */
enum class CanvasSource(val id: String, val displayName: String, val hint: String) {
    AppleMusic("apple", "Apple Music", "Animated covers"),
    Spotify("spotify", "Spotify Canvas", "Looping videos")
}
