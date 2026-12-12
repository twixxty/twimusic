package app.vitune.android.canvas

/** Where a player canvas can come from. */
enum class CanvasSource(val id: String, val displayName: String) {
    AppleMusic("apple", "Apple Music animated covers"),
    Spotify("spotify", "Spotify Canvas")
}
