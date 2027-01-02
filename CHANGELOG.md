# Changelog

All notable releases of **TwiMusic** are documented in this file.

## Unreleased

### Added
- **Redesigned Classic Player Layout**: Replaced the old **Classic** player layout with a customizable Metrolist-inspired transport bar (**Settings → Player → Classic player buttons**, **Play button size**, **Buffering indicator** shared with **Expressive**, and **Show seekbar on top**).
- **Customizable Header Buttons**: Unified the song header across **Classic**, **Modern**, and **Expressive** layouts with customizable action buttons (**Settings → Player → Header buttons**, defaulting to **Like** alongside **Lyrics options** when lyrics are open).
- **Cover Zoom on Play/Pause Toggle**: Added **Zoom cover on play/pause** under **Settings → Player → Opening and animation** (and Settings search) to keep covers full size in both the player and miniplayer when turned off.
- **Active Player Line Follows Lyrics Style**: Kept **Active line style** as **Clean** and **Reveal**, with both now matching the full lyrics style (**Apple**, **Accompanist**, **Braccato**, **Expressive**, **Simple**, or **None**) for word wipe feel, bounces, and isolated per-word glow so glowing long words never bleed across the entire line.
- **Swipe Miniplayer to Skip**: Added a toggleable **Swipe miniplayer to skip** gesture (**Settings → Player**, and Settings search) ported from Metrolist with a bouncy return spring; automatically disables when **Swipe horizontally to close** is enabled.
- **Standard Seekbar & Previews**: Added Metrolist's **Standard** Material 3 seekbar style (**Settings → Player → Seekbar style**), along with a draggable live seekbar style preview card and per-option dropdown previews.
- **Show Seekbar Timings**: Added **Settings → Player → Show seekbar timings** (**Always** default, **While seeking**, or **Never**) applying globally across **Classic**, **Modern**, **Expressive**, and **Landscape** players; **While seeking** keeps the seekbar centered in the combined seekbar and timings space and slides it up while seeking.
- **Lyrics Settings Preview**: Added a scrollable live **Preview** card at the top of **Settings → Lyrics** with scaled-down spacing (showing the currently playing song's synced lyrics when playing, or fetching **Bad** by Michael Jackson at runtime via your configured lyrics providers just like Metrolist, with Metrolist's 3-bar skeleton loading placeholder while fetching and a **Retry** state on failure, plus tap-to-seek and auto-re-sync after scrolling).
- **Lyrics Scroll Animation**: Added **Settings → Lyrics → Scroll animation** (shared across both **MetroLyrics** and **Accompanist**) with **Smooth** (default cascade scroll), **Precise** (crisp Metrolist-style `500ms` easing without stagger lag), and **Accompanist** (`950ms` `FastOutSlowInEasing` with coupled spring-chain bounce), plus a **Scroll bounce** slider (`Off–2.0x`, default `1.0x`) shown when **Accompanist** is selected, with **Lyrics scroll speed** scaling duration and spring physics across all three styles.
- **Lyrics Blur Radius Multiplier**: Added **Settings → Lyrics → Blur radius** (`0.5x–3.0x`, default `1.0x`) under **Line blur** to scale the progressive distance blur across both **MetroLyrics** and **Accompanist**.
- **Discord RPC Preview Placeholder**: Updated the **Discord Rich Presence** preview fallback to **Bad** by **Michael Jackson** (4:07) with real album cover art and artist photo, fixed live timestamp/metadata updates without switching tabs, kept the *Bad* fallback strictly for when nothing is playing (falling back to the DB album title or hiding it otherwise), loaded the playing artist's picture from the database in the corner badge, and prevented long artist names from wrapping/clipping.

### Changed
- **Tap-to-Toggle in Reorder Menus**: Tapping items in reorder editors (**Bottom bar buttons**, **Quick toggles**, **Navigation tabs**, **Classic player buttons**, and **Header buttons**) now enables or disables them alongside drag-and-drop.
- **Material 3 Compose UI**: Updated dialogs, switches, menus, and buttons across expressive mode to use standard Material 3 Compose components using the app's configured font.
- **Metrolist-Style Settings Dropdowns**: Replaced full-screen option selector dialogs across Settings with fully rounded Material 3 dropdown menus anchored at the tap position with checkmarks, chevrons, and optional item previews; toggleable under **Settings → Appearance → Customize expressive elements → Dropdown option menus**.
- **Player Sheet Physics & Solid Background**: Updated player sheet open/close and downward-bounce physics for smoother GPU-translated motion with a controlled bounce, and switched the **Solid** player background to use the elevated surface container color matching Metrolist.
- **Performance Optimizations (Low-RAM & Older Devices)**: Reduced per-frame recompositions and offscreen GPU layers in `BottomSheet`, `FadingRow`, and `FadingEdge`, paused decorative background/grain/marquee/bar loops during player sheet gestures or when hidden/collapsed, eliminated per-frame brush and bitmap allocations in `FluidBackground` (with lighter `96px` CPU fallback sampling on low-RAM devices), composited **Lava Lamp** and **Liquid** backgrounds into a single reusable `192px` offscreen buffer (~24/20 fps) drawn once full-screen instead of 10–15x overdraw, merged `Scrim` into one gradient pass, tuned Coil's memory cache down to `12%` on `<= 3.5 GB` / low-RAM devices, and removed a nested `saveLayer` in the active player lyric line. Further optimized across the entire app: replaced the tight `yield()` loop in `PlayerService`'s SponsorBlock checker with adaptive delays (`250–500ms`), throttled idle crossfade and lyrics-preload monitors (`1–3s`), fixed `LazyColumn` slot recycling (`contentType`) across playlists, albums, songs, home discovery, quick picks, search, logs, and lyrics search, memoized song-list `asMediaItem` conversions, mood sorting, search suggestion filtering, and `isMobileData()` checks, switched blacklist filtering to `O(N+M)` `HashSet` lookup and Accompanist's raster LRU to `O(1)` `LinkedHashSet`, cached OpenGL uniform/attribute locations in `CanvasBleedGlRenderer`, gated `FluidBackground` (`30fps`), `SeekBar`/`SquigglySlider`/`TaperedWaveSlider`, `FadingRow`, `MusicBars` (including collapsed `Queue`), `Lyrics` position clock, `LyricsSettingsPreview`, and player shaders behind opaque Bleed when hidden or offscreen, cached `Path`/`Stroke`/`Brush`/`Shape` draw objects and `MultiProviderSearchDialog` regexes, deferred `NavigationRail` scroll edge checks via `derivedStateOf`, cached custom incognito icon `File.exists()` checks, isolated live timestamp polling in **Discord Rich Presence** preview, bounded Coil decode sizes in navigation rail, search results, miniplayer, media menu, and Rich Presence preview, and switched Accompanist translation text to `TextMotion.Static`.
- **Optimised Blur Coverage**: Ensured **Optimised blur** (`Android 12+`) also switches **MetroLyricsView** to the Android 11- pre-blurred text path and disables live GPU `RenderEffect` blurs in the **Queue** collapsed bar and **Accompanist** `LyricsReveal`.

### Fixed
- **Changelog Dialog Font**: Fixed plain paragraph text in the update/changelog dialog rendering in system Roboto instead of the app's configured font (Google Sans Flex).
- **Untimed TTML Lyrics**: Supported untimed TTML documents (`lrc:timing="None"`) across **BiniLyrics**, **Unison**, and **lrc.red** so they display as clean plain-text lyrics instead of raw XML or invalid synced lyrics.
- **Landscape Light Mode Player**: Fixed dark fade cutouts in lyrics, white text/controls contrast over dark landscape backdrops, and white-on-white buttons in the landscape controls popup.
- **Light-Mode Lyrics Buttons**: Kept normal light-mode button styling when opening lyrics instead of switching to dark translucent grey over a bright backdrop.
- **System Bars Contrast**: Switched status and navigation bar icons to light over dark landscape backdrops, dark canvases, or the status bar gradient, reverting when the queue opens or player closes.
- **Queue Popup Corner Radius**: Matched the Queue popup corner radius to the screen/calibrated corner radius while animating and snapped it to `0.dp` at rest.
- **Landscape Cutout White Bar & Cover Sizing**: Made the landscape player extend edge-to-edge behind camera cutouts and centered/scaled the cover properly within safe insets.
- **Multiple Artist Formatting**: Merged PR #8 (by `@AnonymousX1025`) to fix missing spaces between multiple artist names while preserving separators (`feat.`, `ft.`, `with`, `x`).
- **Lyrics Initial Blur, Overlap & Performance**: Applied inactive-line blur immediately when opening lyrics, reduced lyrics animation lag (including on Android 11 and below), stopped non-fullscreen lyrics from overlapping controls across all layouts, kept the bottom fade active in fullscreen **Expressive** lyrics, and removed the duplicate 3-dots lyrics button.
- **Lava Lamp Background Transition**: Replaced the shrinking `AnimatedContent` transition with a pure full-screen fade across song switches (also benefiting **Blur** and **Liquid** backgrounds) and kept Lava Lamp blob rotation continuous while colors fade.
- **Background Vocal Line Positioning**: Placed leading background vocals above the line they belong to instead of below the preceding line in Metrolist lyrics, and stopped them from jumping upward or overlapping adjacent lines when collapsing out.
- **Active Player Line Hold & Dim**: Kept finished active lyric lines dimmed in place between lines until the next line activates or an interlude begins, instead of sliding away immediately.
- **Active Player Line Scrolling Edge Fade**: Added trailing scroll padding past the fade edge so overflowing lines keep their fade layer active continuously instead of dropping the trailing fade when scrolling finishes or on the last word, and matched non-per-letter Reveal wipe fades to transparent text color.
- **Active Player Line Spacing on Short Screens**: Automatically hides background vocals in the active player lyric line when unshrunk space only fits the main line, and slides up then shrinks the cover square as needed if there still isn't enough room for the main line.
- **Wave Seekbar Pause Behavior**: Made `SeekBar` observe `Player.isPlaying` directly so **Tapered Wave**, **Squiggly**, and **Wavy** seekbars flatten immediately on pause (no up-to-500ms delay), and froze wave phase in place in **Tapered Wave**, **Squiggly**, and **Wavy** so they flatten straight from their paused shape without shifting sideways first.
- **Wavy Seekbar Amplitude & Pause Color**: Fixed the **Wavy** seekbar rendering completely flat while playing and hiding/darkening the played segment when paused by giving the wave proper amplitude inside a constant-height track that draws a solid active line when paused.
- **Modern Player Seek Timings**: Wired live drag position callbacks across all seekbar styles (**Standard**, **Squiggly**, **Tapered Wave**, **Loop**, **Wavy**, and **Classic**) so the **Modern** player always displays live song timings while seeking.
- **Classic & Modern Seekbar Color**: Passed the theme/dynamic accent color to the **Classic** and **Modern** player seekbars (matching **Expressive**) instead of falling back to pure white text ink.
- **Optimised Blur Flash & Transition Timing**: Fixed `LegacyBlurredText` flashing 100% opaque white before blurred bitmaps finished computing, retained the previous blur bitmap while switching radii, restored the line settle wait (`tailRemainingMs` capped to `1.5s` + `1.15s`), and delayed non-active **Optimised blur** level updates by `180ms` so they transition during scrolling instead of popping beforehand.
- **Multiline Center Alignment**: Used full-width constraints for non-start-aligned `LegacyBlurredText` and added a per-line center-shift safeguard in `buildClusterStatics` across **Apple**, **Braccato**, **Expressive**, and **Simple** so wrapped lines stay centered when **Center** alignment is selected.
- **Accompanist Opening Scroll Jump**: Fixed **Accompanist** scrolling from item `0` down to the current line when opening lyrics mid-song by snapping directly to the initial target line before starting follow animations.
- **Song Cache Stuck / Paused Cache Leak**: Included `!PlayerPreferences.pauseCache` in `PlayerService`'s `shouldCache` check so pausing cache bypasses `CacheDataSource` cleanly, and stopped `ConditionalReadOnlyCache.releaseHoleSpan` from throwing `ReadOnlyException` and leaking `SimpleCache` span locks.
- **Non-Floating Miniplayer Nav Bar**: Extended the non-floating miniplayer background and progress bar behind the Android navigation bar while keeping its cover and buttons padded above the nav bar.
- **Japanese Lyrics Romanization**: Fixed Japanese lyrics containing Kanji inside mostly English or mixed-language songs (e.g., *My Ordinary Life*) being misclassified as Chinese and converted to Pinyin (`行` → `xing`) while leaving Kana untouched, and enabled line-level Japanese detection for both line and word romanization.
- **Lyrics Scroll Lag**: Fixed `rememberMochyScroller` reading `listState.layoutInfo` during composition (which was recomposing the entire `MetroLyricsView` and all visible rows on every single scroll pixel), replaced the delayed `displayBlurDist` snap with an instant-triggered constant-alpha GPU crossfade between cached blur levels and sharp→blur in `LegacyBlurredText` (zero CPU re-blurring or recomposition during fades), fixed `Lyrics.kt` recomposing on every touch-move event and scroll pixel, replaced the outer `BoxWithConstraints` with `Box` and removed dead `animatedHeight` / `activeIndex` loops, switched plain static `Text` lines to `TextMotion.Static`, kept row scales steady when grabbing the list, switched `MetroLyricsView` active/gap lookup to zero-allocation `O(log N)` binary search with `contentType` recycling and transition-only `onUserScroll`, kept settled inactive rows frozen during manual scroll, removed dead blur animations and per-row `derivedStateOf`, merged row `graphicsLayer` nodes, expanded `LegacyMetroBlurCache` to 4 MB, skipped the duplicate Expressive `Offscreen` fade layer when **Lyrics fade** is active, and stopped **Accompanist** pre-blurred tiles from sweeping intermediate CPU blur buckets.
- **Uneven / Stuttery Lyrics Word Wipe Speed**: Replaced raw audio polling in **Lyrics Settings Preview** and the integer `±50%` drift correction in `Lyrics.kt` with a steady `Double`-precision `withFrameNanos` clock (`<= 8%` gentle drift correction) so word wipes advance evenly without speeding up or slowing down mid-word.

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
