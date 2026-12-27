# Changelog

All notable releases of **TwiMusic** are documented in this file.

## Unreleased

### Added
- **Device & Calibrated Corner Radius**: Automatically reads the device's physical screen corner radius on Android 12+ (`WindowInsets.getRoundedCorner`) for the player sheet and dynamically scales the floating miniplayer's margin and concentric corner radius when not manually customized. Added a Material 3 **Player corner radius** calibration flow under **Settings → Player → Layout & controls**.
- **Drawer Mode & Navigation Customization**: Added **Drawer on right** (with mirrored gestures and miniplayer offset), **Navigation alignment** (`Left`, `Center`, `Right` — icon moves to the right of text when right-aligned), **Buttons follow tab alignment** with independent button alignment when disabled, **Menu buttons at bottom** (with top-faded background that moves to the end of the scrollable rail list on scroll), and long-pressing the **Settings** button to toggle and reorder quick access buttons (**Settings** itself cannot be removed).
- **Custom Quick Picks Title & Global Header Controls**: Added **Page title size** slider, **Page title alignment** (`Left` / `Right`, default `Right`), and **Quick Picks title** (`Default`, `Discord name`, `YouTube account name`, or `Custom`) with a dedicated editor featuring live preview, toggleable markdown chips (`{channel_name}`, `{channel_handle}`, `{discord_name}`, `{discord_username}`, `{time_of_day}`), and login prompts.
- **Material You Color Styles**: Added **Color style** selector (`Tonal Spot`, `Neutral`, `Vibrant`, `Expressive`, `Rainbow`, `Fruit Salad`, `Monochrome`) under **Settings → Appearance → Colors**.
- **Custom Incognito Button Image**: Added **Button image (when off)** under **Settings → Privacy → Incognito** supporting **Discord profile picture**, **YouTube channel image**, or a **Custom image** (single-fetch local caching, animated GIF support, and on-device center-crop/JPEG compression).
- **YouTube Token Sharing**: Added a **Copy Token** button on the logged-in YouTube Music account card to share credentials across devices.
- **Active Lyric Line Styles & Romanized Only**: Added **Active line style** dialog (`Clean` default: full dimmed line, left-aligned, swipe-fade highlight; `Reveal`: original word-by-word reveal with alignment, blur, and bounce options) and **Romanized only** option for Japanese lyrics.
- **App Icon Previews & Material 3 Expressive Upgrades**: Added mipmap previews and Material 3 `RadioButton` in the **App Icon** dialog, upgraded `TextFieldDialog` to Material 3 `OutlinedTextField` / `Button` / `TextButton`, styled `HeaderIconButton` and `SecondaryTextButton` as Material 3 Expressive buttons, added haptic ticks to sliders, and added built-in `defaultValue` reset buttons across settings sliders.
- **1-Tap Log Sharing**: Added **Share logs** to the playback error overlay, **Settings → System → Troubleshoot**, and the **Logs** screen.
- **12-Tab Settings Reorganization**: Reorganized Settings into 12 dedicated tabs, exposed **Audio quality** under **Playback**, moved **Optimised blur** to **Appearance**, and moved **Discord Account** above RPC options.
- **YouTube Library Sync**: Synced saved albums and artists alongside playlists from YouTube Music.
- **Smooth Finger-Tracking Cover Swiping**: Ported Metrolist's gesture-driven cover swiping with preloaded neighbor panes, momentum spring settle, queue wrap-around, and shuffle/explicit-filter awareness. Temporarily pauses and fades out Canvas (Square, Wide, and Bleed/Spotify) while swiping without releasing ExoPlayer, restoring it seamlessly if released without changing tracks.
- **Filled Material Symbols**: Upgraded expressive icons to filled Material Symbols from Metrolist and Google Material Symbols for a consistent filled style, while keeping the original **explicit**, **filter**, and **alphabetical order** icons.
- **Predictive Back Gestures**: Added predictive back support for smoothly closing the drawer and navigating back through pages.
- **Control Center Persistence**: Keeps the media player notification and MediaSession active in the control center even after closing/swiping away the app while paused (unless **Stop when closed** is enabled), matching Metrolist.

### Fixed
- **Lyrics & Looping**: Fixed multi-line Japanese romanization drifting across line breaks and wrapped Japanese romanization clipping, upgraded the TTML parser (ViviMusic) and `lrc.red` `/api/v1` provider (Metrolist), lifted `LyricLoopBar` above Expressive controls, merged rounded corners between contiguous selected lines, ported breathing interlude dots to the active line, and prevented short-gap dots from snapping solid white.
- **Active Lyrics Line & Transitions**: Fixed the active lyrics line disappearing on track switch/incognito/player swap, fixed stale lyrics prep cache and Japanese word breaks/romaji spacing, waited for trailing word animations and smoothly faded blur in before freezing lyrics, fetched missing synced lyrics immediately when toggling the active line on mid-song, and simplified the active player line wipe to prevent whole-line glow bleed and clipped letters.
- **Fullscreen Canvas Style**: Updated fullscreen canvas mode (and static covers in fullscreen style) to fill the full screen height with a gentle bottom readability scrim instead of cutting off and blurring ~60% down the screen.
- **Player Buttons & Spacing**: Matched M3 Expressive/Metrolist corner radii and spring transition curves across player and bottom menu buttons, eliminated bottom button release bounce-back before active state flips, fixed the lyrics button flashing on Canvas/Bleed backgrounds, balanced portrait cover-to-title spacing while the active lyrics line is shown, and restored the original `8.dp` spacing when off or when there are no synced lyrics.
- **Artist Separators**: Fixed missing artist separators (`The WeekndMadonna` → `The Weeknd, Madonna`) across Quick Picks, Player, Player Menu, Songs, Albums, Videos, and Album detail pages when InnerTube omits separator runs.
- **Notification & Crossfade**: Preloaded next track cover art, disabled Coil crossfade for bitmaps, kept the player open on crossfade swap, and fixed the notification showing the previous song's metadata/cover.
- **Drawer & Settings UI**: Fixed home drawer racing `DrawerOverlayState` when tapping **Settings**, hosted Settings' search FAB inside `Scaffold`'s sliding content card, fixed drawer bottom button insets above the navigation bar, disabled collapsed miniplayer interactions while the drawer is open, removed extra drawer start padding on Search pages, and matched Listen Together & its settings UI to standard TwiMusic headers and `SettingsCategoryScreen`.
- **Fullscreen Bleed Canvas**: Replaced the broken cover-to-canvas morph and heavy offscreen DstIn wipe with a lightweight GPU zoom-in transition and fixed double-stacked cover art over the bleed canvas.
- **Monochrome Material You**: Fixed grayscale Material You system accent colors turning reddish by returning a true monochrome palette when saturation is `< 0.08f`.
- **Discord RPC**: Used the colored TwiMusic app icon for browsing presence.
- **Playback**: Fixed `FileNotFoundException: <videoId>: ENOENT` playback errors by resolving bare YouTube video IDs on demand; removed non-working in-player video playback. Fixed shared HTTP shutdown crash and incognito restore on refresh.
- **Cover Morph**: Fixed the miniplayer-to-player cover morph flying to the top-left corner after corner radius calibration.
- **Listen Together**: Auto-enables Listen Together when tapping **Create room** or **Join room** while disabled, and wired/verified all Listen Together flows to match Metrolist behavior.

## [1.3.7] - 2026-12-13

### Added
- **New floating miniplayer**: Redesigned miniplayer that floats above the navigation with rounded corners (configurable **Miniplayer corner radius**, the cover rounds along with it), a bouncy open/close with adjustable bounce intensity, and an optional active lyric line inside it (**Lyrics in miniplayer**). Configure under **Settings → Player**.
- **Miniplayer transition**: New option under **Settings → Player → Miniplayer**: *Classic* (slides up, no cover flight), *Reveal* (the player grows out of the bar, with an optional blur that sharpens as it opens) and *Morph* (the cover flies between the miniplayer and the player). Morph now also works in landscape.
- **System bars**: New **System bars** section under **Settings → Player**: hide the status bar and/or navigation bar and keep the screen awake in the player, lyrics, both, or always.
- **Experimental Android TV mode**: The app detects TV devices and adapts for remote/D-pad use: the mini player sits at the top of the screen and can be focused from the content, the seek bar can be controlled with the remote (the thumb enlarges when focused), the navigation rail takes focus on back and on start, the update dialog is centered with focusable actions, and touch-only elements such as the search FAB are hidden.
- **Animated artwork settings**: New **Settings → Player → Animated artwork** section with the animated artwork switch, source priority, quality (Auto / Low / Medium / High), an **Off on mobile data** switch, canvas style, pause-with-song and status bar options.
- **Spotify Canvas**: Added Spotify Canvas as an animated artwork source (no login needed). It uses the fullscreen canvas style since canvases are usually 9:16.
- **Canvas source priority**: Apple Music animated covers and Spotify Canvas can each be toggled and reordered; the first source that has a match is used.
- **Lyrics scroll bounce intensity**: Added a slider under **Settings → Lyrics** (shown with Bouncy scroll) to control how far lines swing when the lyrics scroll.
- **Crossfade**: Ported Metrolist's dual-player crossfade engine with quintic smootherstep gain curves, configurable 1–15s duration, and optional gapless same-album playback under **Settings → Player**.
- **Queue Lyrics Preloading**: Added configurable upcoming queue lyrics preloading (0–10 tracks, default 1) under **Settings → Lyrics**, with a 75% progress trigger option when preloading 1 track and a Wi-Fi-only toggle (enabled by default).

### Fixed
- **Spotify Canvas**: The still cover now flies to the lyrics header while the video fades out (Apple Music animated covers still shrink into the header).
- **Lyrics**: Blurred lines now fade out smoothly with optimised blur off; fixed a first-open flicker of the header cover and lines jumping around when reopening the player.
- **Blur**: The blurred background in bleed, landscape and wide canvas styles now follows the canvas video frame instead of the cover art, and is brightened so it stays visible.
- **Landscape**: Fixed the screen becoming unusable (swiping up anywhere opening the miniplayer) when the miniplayer was closed in landscape.
- **Lyrics**:
  - Fixed lyrics not going fullscreen after 5 seconds of playing.
  - Fixed a crash caused by an out-of-bounds offset in word-synced lyric lines.
  - The loader dots jump now keeps moving at the top instead of stopping dead.
- **Settings**: Fixed rounding of grouped settings cards and entries.
- **Lyrics**: Added per-word romanization sync for word-synced Japanese lyrics using contextual Kuromoji tokenization mapped onto individual `KaraokeSyllable` timings.
- **Player**: Fixed double-tapping Wide/Fullscreen artwork opening and immediately closing lyrics instead of liking the track.
- **Pre-cache / Downloads**: Fixed pre-caching/downloading songs not saving cover art and lyrics offline; added optional toggles (**Save cover art when caching** and **Save lyrics when caching**, both enabled by default) under **Settings → Cache**.

## [1.3.6.2] - 2026-12-02

### Added
- **Incognito Mode & Quick Toggle**:
  - Added an Incognito mode option and a Navigation Rail quick-toggle setting under **Settings → Database** that disables search history, YouTube Music playback reporting, and local database history/playtime persistence.
  - Always displays the Navigation Rail quick toggle while Incognito mode is active (hiding again when tapped to disable if the persistent toggle is off).
  - Automatically disables Discord Rich Presence and switches the app color palette to monochrome when manually enabled with nothing playing, with toggles for both under **Settings → Database**.
  - Added an **Enable incognito in room** option (enabled by default) in **Listen Together** settings.
  - Long-pressing quick toggles (Listen Together, Incognito, Discord RPC) in the Navigation Rail opens their respective settings section.
- **Lyrics Translation, Romanization & Credits**:
  - Restored and enabled translated (`{tr:...}`, `x-translation`, `LyricsPlus`, and Google Translate auto-translation) and transliterated/romanized (`{roman:...}`, `x-roman`, Japanese/Korean/Chinese/Cyrillic/Hindi/Punjabi) lyrics across Accompanist and Classic modes, placing whole-line romanization directly below the main lyrics with softened contrast.
  - Added lyrics writer and provider credits footer at the bottom of the lyrics view (Metrolist style).
- **Pull-to-Refresh**: Added pull-down-to-refresh across refreshable screens (`Home`, `Discover`, `Artist`, `Album`, `Playlist`, `Moods`, `New Releases`, `Piped Playlists`, and `Search Results`), using Material 3 Expressive `LoadingIndicator` in Expressive mode and standard Material 3 `Indicator` in Classic mode.
- **App Icon & Notifications**: Replaced the Headphones app icon (foreground, background, and monochrome) and updated player/service notifications to use the selected app icon's monochrome themed drawable.

### Fixed
- **Lyrics**:
  - Fixed lyrics getting stuck on a deactivated first line when toggling the lyrics overlay rapidly.
  - Fixed active lyrics drifting progressively upward during overlapping active and background vocal lines by returning `0f` settled height for hidden top-level accompaniment lines and preserving the active follow anchor across post-scroll height collapses.
  - Fixed crashes on cached Japanese lyrics by keeping Kuromoji dictionary/tokenizer classes in release builds and guarding romanization/translation failures.
  - Reduced GPU/CPU frame drops on Exynos, Mali, Adreno, and MediaTek hardware by quantizing live `BlurEffect` and `LyricsReveal` blur steps, widening legacy pre-blur tile buckets, skipping blur on transparent lines, and fast-pathing cached text rasters.
- **Dynamic Colors**: Detected black-and-white / monochrome cover art in dynamic Material You extraction so grayscale artwork uses a true monochrome palette instead of tinting red.
- **Settings**:
  - Fixed duplicate back button in **Settings → Listen Together** while keeping it when opened from the quick-access button.
  - Added missing `Cover morph transitions` entry to Settings Search and fixed the search field cursor overlapping the placeholder text.
- **MIUI Android 10**: Disabled OS Force Dark override so the Play/Pause button label stays crisp and dark against bright accent buttons instead of turning white or blending into the button background.
- **Bleed Canvas Style**: Matched Bleed's canvas requirements to Wide/Fullscreen so square animated artwork plays inside the square cover box when "Canvas style for covers without canvas" is disabled.
- **Listen Together**:
  - Disabled touch interaction on the `Squiggly` and `TaperedWave` seekbars, swipe-to-skip gestures, and queue edits/reordering for room participants while keeping the seekbar visible.
  - Reduced false micro-seek stutters when host and participants play in sync by debouncing ping drift reports and loosening periodic playback sync tolerances.
  - Kept the foreground service, OkHttp WebSocket pings, pong watchdog, network-change recovery, and unlimited active-session background reconnects alive so rooms no longer drop silently in the background.

## [1.3.6.1] - 2026-11-29

### Fixed
- **YouTube Login & Sync**:
  - Fixed crashing when clicking log in and when using Google Autofill on the login page.
  - Fixed getting stuck on "Finalizing sign in..." and the back button crash.
  - Fixed WebView login syncing 0 playlists and stopped the `"Synced 0 playlists"` toast from showing on every app launch.
  - Fixed the YouTube account card layout in Sync settings across Material 3 Expressive and Classic themes.
- **Background Color Unload Bug**: Fixed app palette colors unloading after sitting in the background for a few minutes.
- **Home / Quick Picks**: Fixed `"Because you listened to ..."` replacing Related albums, Similar artists, and Recommended playlists; it now stays below them.
- **Listen Together**:
  - Participants (non-hosts) now receive Mute/Unmute instead of Play/Pause, disabled Next/Previous buttons, and locked playback controls across the seekbar, lyrics screen, and notification media player.
  - Required changing the default `"Android"` username before hosting or joining, with a clear prompt.
  - Fixed white text on bright background on `"Approve"` buttons in Material 3 Expressive mode.
- **Performance & Release Builds**:
  - Skipped drawing the blurred player background while collapsed, pre-warmed preferences off the main thread, memoized home sections, and removed Coil debug logging.
  - Stripped debug/info/warn logs from release builds so only error/fatal logs remain.

### Added / Changed
- Added **Cover morph transitions** toggle in Player settings (on by default).
- Added a **Queue swipe-up indicator** on the player bottom bar (on by default) and hid the Queue button from the default bottom bar.

## [1.3.6] - 2026-11-27

### Added / Changed
- Complete Material 3 Expressive redesign with visual overhauls and performance upgrades across the app.

## [1.3.5] - 2026-11-21

### Added / Changed
- Added **Listen Together** synchronized listening rooms (ported from Metrolist / `metroserver`).
- Added **Discord Rich Presence** integration and configuration.
- Various stability and UI improvements.

## [1.3.4.2] - 2026-11-15

### Fixed
- Minor hotfixes following v1.3.4.1.

## [1.3.4.1] - 2026-11-15

### Fixed
- Minor bug fixes.

## [1.3.4] - 2026-11-15

### Added / Fixed
- Quality-of-life improvements and bug fixes.

## [1.3.3] - 2026-11-14

### Added
- Lyrics now follow the selected app font.
- Added **Google Sans Flex** font option.

## [1.3.2] - 2026-11-14

### Added / Fixed
- Added separate release APKs for `arm64-v8a`, `armeabi-v7a`, and `universal`.
- Fixed lyrics blur rendering for older Android devices.

## [1.3.1] - 2026-11-13

### Fixed
- Fixed lyrics line blur behavior and added an Android 11 blur fallback.
- Performance optimizations and bug fixes.

## [1.3.0] - 2026-11-12

### Added
- Added `lrc.red` lyrics provider.
- Reworked lyrics experience with Accompanist Apple Music-style synced lyrics UI and performance optimizations.

## [1.2.9] - 2026-11-11

### Changed / Fixed
- Made the headphones icon the default app icon.
- Fixed the bug causing lyrics rendering/animations to glitch out.

## [1.2.8] - 2026-11-10

### Added / Fixed
- Added the Twiggy app icon.
- Fixed a bug where tapping lyrics did not unblur them.

## [1.2.7] - 2026-11-09

### Fixed
- Initial release hotfix addressing app versioning.

[Unreleased]: https://github.com/twixxty/twimusic/compare/v1.3.6.1...HEAD
[1.3.6.1]: https://github.com/twixxty/twimusic/compare/v1.3.6...v1.3.6.1
[1.3.6]: https://github.com/twixxty/twimusic/compare/v1.3.5...v1.3.6
[1.3.5]: https://github.com/twixxty/twimusic/compare/v1.3.4.2...v1.3.5
[1.3.4.2]: https://github.com/twixxty/twimusic/compare/v1.3.4.1...v1.3.4.2
[1.3.4.1]: https://github.com/twixxty/twimusic/compare/v1.3.4...v1.3.4.1
[1.3.4]: https://github.com/twixxty/twimusic/compare/v1.3.3...v1.3.4
[1.3.3]: https://github.com/twixxty/twimusic/compare/v1.3.2...v1.3.3
[1.3.2]: https://github.com/twixxty/twimusic/compare/v1.3.1...v1.3.2
[1.3.1]: https://github.com/twixxty/twimusic/compare/v1.3.0...v1.3.1
[1.3.0]: https://github.com/twixxty/twimusic/compare/v1.2.9...v1.3.0
[1.2.9]: https://github.com/twixxty/twimusic/compare/v1.2.8...v1.2.9
[1.2.8]: https://github.com/twixxty/twimusic/compare/v1.2.7...v1.2.8
[1.2.7]: https://github.com/twixxty/twimusic/commits/v1.2.7
