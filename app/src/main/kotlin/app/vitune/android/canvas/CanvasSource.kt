package app.vitune.android.canvas

/** Where a player canvas can come from. */
enum class CanvasSource(val id: String, val displayName: String, val description: String) {
    AppleMusic(
        id = "apple",
        displayName = "Apple Music animated covers",
        description = "Motion artwork (also Tidal / Vivi when Apple has none)"
    ),
    Spotify(
        id = "spotify",
        displayName = "Spotify Canvas",
        description = "Vertical loops, always shown fullscreen. Needs a Spotify login"
    ),
    YouTube(
        id = "youtube",
        displayName = "YouTube videos",
        description = "The song's video, muted and kept in sync. Uses more data"
    )
}
