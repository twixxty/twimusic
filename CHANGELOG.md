# Changelog

All notable releases of **TwiMusic** are documented in this file.

## Unreleased

### Fixed
- **Changelog Dialog Font**: Fixed plain paragraph text in the update/changelog dialog rendering in system Roboto instead of the app's configured font (Google Sans Flex).
- **Untimed TTML Lyrics**: Extracted clean plain-text lyrics (with stanza breaks and songwriter metadata) from untimed TTML documents (`lrc:timing="None"`) across **BiniLyrics**, **Unison**, and **lrc.red**, prevented raw TTML/XML from being misclassified as `WORD SYNCED` or saved as invalid synced lyrics, and normalized previously cached raw TTML entries on load.
- **Landscape Light Mode Player**: Fixed black top/bottom fade cutout boxes in `MetroLyricsView` by rendering inside an offscreen compositing layer unconditionally, respected `colorPalette.isDark` for `lightBackdrop` so lyrics text, interlude dots, and the Sync pill render white over dark Bleed/Wide canvases in light mode, brightened the liked **Heart** tint on dark translucent backdrops, and fixed white-on-white bottom action buttons inside the landscape controls popup card.
- **System Bars Contrast**: Switched status bar icons to light when the player is expanded over a dark landscape Bleed/Wide backdrop, dark canvas, or the dark status bar gradient shadow, and switched navigation bar icons to light over dark landscape Bleed/Wide backdrops (reverting to theme defaults when the Queue sheet opens or the player closes).
- **Queue Popup Corner Radius**: Matched the expanded Queue popup corner radius to the screen/calibrated corner radius while animating and snapped it to `0.dp` when resting open or closed.
- **Landscape Cutout White Bar**: Moved horizontal `displayCutout` padding from `AppWrapper` onto `HomeScreen` (keeping safe insets inside `Player`/`LandscapePlayer` and the miniplayer) so the player background fills edge-to-edge behind camera cutouts instead of showing a white bar on the side.
- **Landscape Cover Scaling & Height**: Removed the leftover `bottom = 64.dp` / `bottomCollapsedBound` offset from the landscape left pane, derived cover size from the actual safe row width and height (accounting for side cutouts and navigation bars), and applied balanced top/bottom padding so the cover stays properly sized and centered below the status bar.
- **Multiple Artist Formatting**: Merged PR #8 (by `@AnonymousX1025`) to fix missing spaces between multiple artist names (`A & B`, `A, B & C`), preserved semantic separators (`feat.`, `ft.`, `with`, `x`) with proper spacing, avoided dropping lone/adjacent unlinked artists matching separator words (e.g. `X`, `AND`), removed unnecessary `.trim()` calls in Metrolist-to-InnerTube converters (`YouTubeSync`, `HomeQuickPicks`, `SearchAllPage`), and routed `YouTubeSync` song/album artist joins and `SearchAllPage` subtitles through the shared `formatArtistEntries` helper.
- **Lyrics Initial Blur & Performance**: Removed the redundant 220ms `effectsReady` delay in `MetroLyricsView` so inactive lines are blurred immediately during the open slide-in animation instead of popping in afterwards; read blur animation progress and viewport visibility inside `graphicsLayer` instead of composition, scoped `isInBlurViewport` per row, gated `CompositingStrategy.Offscreen` and `lyricsEdgeFade` to when shine/edge fade are enabled, restricted `DstIn` fade masks strictly to the top/bottom bands, avoided per-frame iterator and list allocations in `active`/`targetRow` tracking, stabilized `legacyBlurPx` during blur-in, and moved Android 11- `BitmapBlur.blurArgb` computation off the main thread without recomposing on alpha ticks.
- **Lyrics Overlapping Controls**: Stopped non-fullscreen lyrics from rendering underneath the player controls across **Expressive**, **Classic**, and **Modern** layouts by animating `lyricsBottomInset` to match each layout's actual controls height (expanding down to `82.dp` / `0.dp` only in fullscreen), kept the Expressive bottom fade active in fullscreen so lyrics fade smoothly above the persistent header instead of hard-clipping, and removed the redundant `syncControlsLift` offset and duplicate floating 3-dots button in `Lyrics`.
- **Metrolist Classic Player Layout & Shared Header Buttons**: Replaced the old `Classic` player layout with a port of Metrolist's `VintageClassicPlayer` transport row (customizable left/right action slots via **Settings → Player → Classic player buttons**, morphing rounded-rect play/pause button, **Play button size** slider, **Buffering indicator** toggle shared with **Expressive**, and **Show seekbar on top** support) paired with Expressive's unified `PlayerHeaderRow` across **Classic**, **Modern**, and **Expressive** — featuring customizable **Header buttons** (defaulting to **Like**, plus connected **Lyrics options** when lyrics are open and not fullscreen).

### Changed
- **Tap-to-Toggle in Reorder Menus**: Added tap-to-enable/disable support to `DragSectionReorderList` menus (**Bottom bar buttons**, **Quick toggles**, **Navigation tabs**, **Classic player buttons**, and **Header buttons**), respecting locked items (`Settings` quick toggle and non-hideable tabs) and menus without a disabled section.
- **Cover Zoom on Play/Pause Toggle**: Added **Zoom cover on play/pause** under **Settings → Player → Opening and animation** (and Settings search). Turning it off keeps covers at full scale in both the expanded player and miniplayer while keeping hero morph transitions synchronized.
- **Material 3 Compose UI & Typography**: Migrated `DefaultDialog`, `ValueSelectorDialog`, and `SliderDialog` to `BasicAlertDialog` + `Surface`, `ConfirmationDialog` and `RemoveFromHistoryDialog` to `AlertDialog`, expressive `Switch` to `androidx.compose.material3.Switch`, expressive `Menu` container to `Surface` (preserving Android 8.x `clipRoundedCompat`), `SleepTimerDialog` steppers and `ClassicLayoutEditorDialog` slot tabs to M3 buttons, fixed `TextFieldDialog` disabled button text contrast, pinned `ValueSelectorDialog` title/Cancel while scrolling long lists, and wired the app font family into `MaterialTheme.typography` inside `Material3ExpressiveTheme`.
- **Light-Mode Lyrics Buttons, Lyrics Options Timing & Classic Seekbar**: Kept normal light-mode button colors when opening lyrics (instead of switching the **Like** and bottom-bar pills to dark translucent grey on a bright backdrop), showed the header **Lyrics options** (`...`) button immediately alongside the cover morph instead of waiting for `Lyrics` to mount after the 220ms delay, and moved the **Classic** layout seekbar below the transport controls when **Show seekbar on top** is off.
- **Classic Play Button Expressive Animation**: Updated the **Classic** play/pause button to morph cleanly into a sharp `4.dp` rounded square at `0.88f` scale while held (with `20.dp` / `14.dp` compact playing radius and full circle when paused), driven by bouncier springs (`dampingRatio = 0.5f`/`0.48f`, `stiffness = 420f`) and draw-phase `graphicsLayer` clipping so presses feel noticeably springy and responsive.

## [1.3.8.1] - 2026-12-30

### Changed
- **Drag-and-Drop Reorder Menus**: Replaced arrow buttons and toggles with smooth spring-animated drag-and-drop reordering across the **Bottom bar buttons**, **Quick toggles**, and **Navigation tabs** editors, with deferred drop-commit into a separate **Disabled** section (hidden when items cannot be disabled), a locked **Settings** quick-toggle button, and **Reset** buttons to restore defaults.
- **Slider Snap-Point Haptics**: Upgraded slider haptics to tick on press/drag and at snap points (`SEGMENT_TICK` / `SEGMENT_FREQUENT_TICK` on Android 14+ with `CLOCK_TICK` fallback).
- **Miniplayer Morph & Cover Animations**: Decoupled the miniplayer **Morph** transition from the **Cover animations** toggle so disabling cover animations no longer breaks the miniplayer transition; updated the setting description accordingly.
- **Cold Start Performance**: Lazily initializes the shared HTTP engine, skips redundant app icon `PackageManager` IPC when the logo and version haven't changed, calls `setContent()` immediately on Android 12+, defers legacy WorkManager cancellation (one-time) and `YouTubeSync` startup, and caches `Material3ExpressiveTheme` color scheme and shapes.

### Fixed
- **Hidden Sheet / Ghost Hitbox Blocking Touches**: Fixed invisible `BottomSheet` content in Reveal mode, the inner `Queue` bar/dismiss scrim, and stale `BottomSheetMenu` state (after `windowInsets` changes or resuming from screen off) intercepting touches and reopening behind the closed player.
- **Android 11- MetroLyrics Blur**: Restored inactive-line blur on Android 11 and below in MetroLyrics via a legacy blur fallback.
- **Lyrics Availability, Offset & Buttons**: Filtered out instrumental/pure-music placeholder lyrics (e.g. from KuGou) so they don't lift the cover unnecessarily, completely disabled lyrics button and cover-tap interactions when a track has confirmed no lyrics (while staying interactive during loading), fixed lyrics timing offset, and kept the outer corners of the **Like** and **More options** buttons rounded while held open with lyrics.
- **Bleed Canvas & Morph Transitions**: Aligned static cover Bleed morph transitions, removed excess zoom on the expanded static cover bleed, and fixed the real cover staying visible during morphing after switching from **Reveal** or **Classic** back to **Morph**.
- **Media Notification Like Button**: Fixed the notification like button action and switched it to the Material Symbols heart icon when Expressive mode or Material Symbols is enabled.
- **Player Auto-Open on Skip**: Stopped **Next**/**Previous** track skips from automatically opening the player when it is closed.
- **Play Button Contrast & Android 8 Corners**: Fixed **Play** button icon contrast over dark canvas/bleed backgrounds in light mode, and fixed `SettingsGroup` top/bottom rounded corners on Android 8.x.
- **Reorder Menu Drag Shadow**: Fixed dragging card drop shadows clipping inside rounded corners.
- **FAB Tooltips & Toggle Performance**: Added accessibility tooltips to FABs and reduced tooltip overhead/lag on lower-end devices when tooltips are turned off.
- **Unresponsive Settings Button**: Fixed the **Settings** button becoming unresponsive after repeated predictive back / open-close transitions.
- **Not on YouTube Music Sync Dialog**: Fixed playlist labeling, **Add to YouTube** / removal handling, and pending save reconciliation for playlists.

## [1.3.8] - 2026-12-28

### Added
- **Device & Calibrated Corner Radius**: Automatically reads the device's physical screen corner radius on Android 12+ (`WindowInsets.getRoundedCorner`) for the player sheet and dynamically scales the floating miniplayer's margin and concentric corner radius when not manually customized. Added a Material 3 **Player corner radius** calibration flow under **Settings → Player → Layout & controls**.
- **Drawer Mode & Navigation Customization**: Added **Drawer on right** (with mirrored gestures and miniplayer offset), **Navigation alignment** (`Left`, `Center`, `Right` — icon moves to the right of text when right-aligned), **Buttons follow tab alignment** with independent button alignment when disabled (now also applied in landscape non-drawer mode), **Menu buttons at bottom** (with top-faded background that moves to the end of the scrollable rail list on scroll), and long-pressing the **Settings** button to toggle and reorder quick access buttons (**Settings** itself cannot be removed).
- **Custom Quick Picks Title & Global Header Controls**: Added **Page title size** slider, **Page title alignment** (`Left` / `Right`, default `Right`), and **Quick Picks title** (`Default`, `Discord name`, `YouTube account name`, or `Custom`) with a dedicated editor featuring live preview, toggleable markdown chips (`{channel_name}`, `{channel_handle}`, `{discord_name}`, `{discord_username}`, `{time_of_day}`), and login prompts.
- **Material You Color Styles**: Added **Color style** selector (`Tonal Spot`, `Neutral`, `Vibrant`, `Expressive`, `Rainbow`, `Fruit Salad`, `Monochrome`) under **Settings → Appearance → Colors**.
- **Film Grain Overlay**: Added a customizable global grain overlay under **Settings → Appearance → Grain overlay** with intensity, size, density, monochrome, blend mode, and animated FPS controls.
- **Custom Incognito Button Image**: Added **Button image (when off)** under **Settings → Privacy → Incognito** supporting **Discord profile picture**, **YouTube channel image**, or a **Custom image** (single-fetch local caching, animated GIF support, and on-device center-crop/JPEG compression).
- **YouTube Token Sharing**: Added a **Copy Token** button on the logged-in YouTube Music account card to share credentials across devices.
- **Active Lyric Line Styles & Romanized Only**: Added **Active line style** dialog (`Clean` default: full dimmed line, left-aligned, swipe-fade highlight; `Reveal`: original word-by-word reveal with alignment, blur, and bounce options), **Slide up when opening** lyrics transition, and **Romanized only** option for Japanese lyrics.
- **App Icon Previews & Material 3 Expressive Upgrades**: Added mipmap previews and Material 3 `RadioButton` in the **App Icon** dialog, upgraded `TextFieldDialog` to Material 3 `OutlinedTextField` / `Button` / `TextButton`, styled `HeaderIconButton` and `SecondaryTextButton` as Material 3 Expressive buttons, added haptic ticks to sliders, and added built-in `defaultValue` reset buttons across settings sliders.
- **1-Tap Log Sharing**: Added **Share logs** to the playback error overlay, **Settings → System → Troubleshoot**, and the **Logs** screen.
- **12-Tab Settings Reorganization**: Reorganized Settings into 12 dedicated tabs, exposed **Audio quality** under **Playback**, moved **Optimised blur** to **Appearance**, and moved **Discord Account** above RPC options.
- **YouTube Library Sync**: Synced saved albums and artists alongside playlists from YouTube Music.
- **Smooth Finger-Tracking Cover Swiping**: Ported Metrolist's gesture-driven cover swiping with preloaded neighbor panes, momentum spring settle, queue wrap-around, and shuffle/explicit-filter awareness. Temporarily pauses and fades out Canvas (Square, Wide, and Bleed/Spotify) while swiping without releasing ExoPlayer, restoring it seamlessly if released without changing tracks.
- **Filled Material Symbols**: Upgraded expressive icons to filled Material Symbols from Metrolist and Google Material Symbols for a consistent filled style, while keeping the original **explicit**, **filter**, **alphabetical order**, and **add to blacklist** icons.
- **Predictive Back Gestures & Closed-Drawer Transitions**: Added predictive back support for smoothly closing the drawer and navigating back through pages, plus slide transitions between pages and returning to the first tab when the drawer is closed.
- **Control Center Persistence**: Keeps the media player notification and MediaSession active in the control center even after closing/swiping away the app while paused (unless **Stop when closed** is enabled), matching Metrolist.
- **Miniplayer Button Backgrounds & Pause Shrink**: Added expressive backgrounds and concentric padding to miniplayer buttons, shrunk the miniplayer cover when paused with synced morphing, and added **Miniplayer button backgrounds** under **Settings → Appearance → Customize expressive elements** to toggle classic borderless buttons.
- **Player Top Handle**: Added a toggleable translucent top handle (**Settings → Player → Layout & controls → Player top handle**) that fades in as the player opens, shrinks thinner/smaller with haptics on hold, closes the player when tapped, and balances cover-to-title spacing.
- **Accessibility Tooltips**: Added Material 3 tooltips and content descriptions to player controls, miniplayer, bottom bar, top handle, and section header buttons (albums, artists, playlists, songs, login), toggleable under **Settings → Appearance → Accessibility → Tooltips**.

### Changed
- **Metrolist Player Layout & Controls**: Matched Metrolist player spacing, `72.dp` control button height, skip button press corner radii, native Android ripple layering, and instant optimistic toggle state across bottom bar **Lyrics**, **Repeat**, **Like**, and **Canvas** buttons.
- **Wide / Fullscreen Canvas Style**: Reverted the unintended **Bleed** canvas change and applied full-screen height to the **Wide / Fullscreen** canvas style instead.
- **Settings Search Overhaul**: Upgraded search ranking and normalization (compound words, stop-word filtering, stemming, expanded synonyms, curated keywords, soft multi-word fallback), fixed over-aggressive deduplication, indexed all missing settings (222 searchable entries), and added direct inline switches for newly added toggles.
- **Lyrics Polish**: Split the **Custom** lyrics provider priority list into its own rounded settings group, aligned interlude dots with the upcoming lyric line, bumped landscape lyrics size, and cleaned up the **Slide up when opening** description.

### Fixed
- **Lyrics & Looping**: Fixed multi-line Japanese romanization drifting across line breaks and wrapped Japanese romanization clipping, upgraded the TTML parser (ViviMusic) and `lrc.red` `/api/v1` provider (Metrolist), lifted `LyricLoopBar` above Expressive controls, merged rounded corners between contiguous selected lines, ported breathing interlude dots to the active line, prevented short-gap dots from snapping solid white, fixed the scroll blur drop on the 4th+ line after the active line, and smoothed MetroLyrics live blur animations in both directions when optimised blur is off.
- **Active Lyrics Line & Transitions**: Fixed the active lyrics line disappearing on track switch/incognito/player swap, fixed stale lyrics prep cache and Japanese word breaks/romaji spacing, waited for trailing word animations and smoothly faded blur in before freezing lyrics, fetched missing synced lyrics immediately when toggling the active line on mid-song, simplified the active player line wipe to prevent whole-line glow bleed and clipped letters, and smoothly animated cover vertical shift when the active lyrics line loads or unloads.
- **Player Buttons, Handle & Spacing**: Matched M3 Expressive/Metrolist corner radii and spring transition curves across player and bottom menu buttons, eliminated bottom button release bounce-back before active state flips, fixed the lyrics button toggle flicker on Canvas/Bleed backgrounds and from async preference writes, kept the `BottomSheet` drag gesture alive across recompositions to stop abrupt handle drag cancels/snap-backs, matched top handle color across canvas modes while keeping pressed state during drag, balanced portrait cover-to-title spacing while the active lyrics line is shown, restored the original `8.dp` spacing when off or without synced lyrics, and raised the Expressive controls height floor so seekbar timestamps don't clip.
- **Tooltips & Layout**: Wrapped `TooltipBox` in a `Box` so `RowScope.weight` constrains tooltip-wrapped buttons properly and prevented leaking experimental `TooltipAnchorPosition`.
- **Artist Separators**: Fixed missing artist separators (`The WeekndMadonna` → `The Weeknd, Madonna`) across Quick Picks, Player, Player Menu, Songs, Albums, Videos, and Album detail pages when InnerTube omits separator runs.
- **Notification & Crossfade**: Preloaded next track cover art, disabled Coil crossfade for bitmaps, kept the player open on crossfade swap, and fixed the notification showing the previous song's metadata/cover.
- **Predictive Back, Drawer & Settings UI**: Ignored system back edge zones during drawer drags and auto-settled cancelled drags, prevented predictive back exit animations from replaying and rewound cancelled back gestures, fixed home drawer racing `DrawerOverlayState` when tapping **Settings**, hosted Settings' search FAB inside `Scaffold`'s sliding content card, fixed drawer bottom button insets above the navigation bar, disabled collapsed miniplayer interactions while the drawer is open, removed extra drawer start padding on Search pages, and matched Listen Together & its settings UI to standard TwiMusic headers and `SettingsCategoryScreen`.
- **Fullscreen Bleed Canvas**: Replaced the broken cover-to-canvas morph and heavy offscreen DstIn wipe with a lightweight GPU zoom-in transition and fixed double-stacked cover art over the bleed canvas.
- **Landscape & List Padding**: Fixed artist thumbnail loading in landscape, stopped swipe neighbor covers from scaling up while paused, and increased default `SongItem` horizontal padding to `16.dp` for balanced active song highlights.
- **Monochrome Material You**: Fixed grayscale Material You system accent colors turning reddish by returning a true monochrome palette when saturation is `< 0.08f`.
- **Discord RPC**: Used the colored TwiMusic app icon for browsing presence.
- **Playback**: Fixed `FileNotFoundException: <videoId>: ENOENT` playback errors by resolving bare YouTube video IDs on demand; removed non-working in-player video playback. Fixed shared HTTP shutdown crash and incognito restore on refresh.
- **Cover Morph**: Fixed the miniplayer-to-player cover morph flying to the top-left corner after corner radius calibration.
- **Listen Together**: Auto-enables Listen Together when tapping **Create room** or **Join room** while disabled, and wired/verified all Listen Together flows to match Metrolist behavior.

### Contributors
- **[@AnonymousX1025](https://github.com/AnonymousX1025)** made their first contribution in [#7](https://github.com/twixxty/twimusic/pull/7) — moved the explicit badge from the artist name to the song title.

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

[Unreleased]: https://github.com/twixxty/twimusic/compare/v1.3.8.1...HEAD
[1.3.8.1]: https://github.com/twixxty/twimusic/compare/v1.3.8...v1.3.8.1
[1.3.8]: https://github.com/twixxty/twimusic/compare/v1.3.7...v1.3.8
[1.3.7]: https://github.com/twixxty/twimusic/compare/v1.3.6.2...v1.3.7
[1.3.6.2]: https://github.com/twixxty/twimusic/compare/v1.3.6.1...v1.3.6.2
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
