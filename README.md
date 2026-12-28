<div align="center">
    <img src="./banner.webp" style="display: block; margin: 0 auto"/>
    <h1>TwiMusic</h1>
    <p>a vitune fork nobody asked for</p>
</div>

---

<p align="center">
  <img src="./fastlane/metadata/android/en-US/images/phoneScreenshots/1.jpg" width="30%" />
  <img src="./fastlane/metadata/android/en-US/images/phoneScreenshots/2.jpg" width="30%" />
  <img src="./fastlane/metadata/android/en-US/images/phoneScreenshots/3.jpg" width="30%" />

  <img src="./fastlane/metadata/android/en-US/images/phoneScreenshots/4.jpg" width="30%" />
  <img src="./fastlane/metadata/android/en-US/images/phoneScreenshots/5.jpg" width="30%" />
  <img src="./fastlane/metadata/android/en-US/images/phoneScreenshots/6.jpg" width="30%" />
</p>

## what is this

an android music player for youtube music. i forked [vitune](https://github.com/25huizengek1/ViTune) and kept adding stuff until it felt like mine.

## features

everything vitune does:

- play (almost) any song or video from youtube music
- play music from your device
- background playback
- offline caching
- search songs, albums, artists, videos and playlists
- discover music by mood/genre
- import youtube playlists
- synced lyrics, editable
- local playlists or cloud sync
- dynamic theme, material you, lots of customization
- audio normalization
- android auto
- opens youtube/youtube music links
- ridiculously lightweight apk

and what i added:

- **listen together**: synchronized real-time multi-user playback room (host/join with 8-digit PINs, volume sync, participant controls)
- **discord rich presence**: real-time presence with live card preview, custom templates, and quick toggle
- **spotify canvas**: looping video behind the player (there's a toggle if you hate fun)
- **multiple lyrics animation styles**: apple music, metrolist, braccato, expressive, simple, and classic with smooth bouncy scrolling and manual sync recovery
- **material you color spec 2025**: expressive vibrant colors and 2025 tonal luminance mapping
- **search back to home**: quick back-to-home from search results instead of stepping back through every previous query
- **word-by-word lyrics**: on by default, inactive lines blurred
- **lyrics fallback**: through lrclib, musixmatch and kugou
- **tapered wave visualizer**: under the controls
- **auto playlist sync**: so your playlists aren't empty until you poke them
- **in-app updater**: that pulls from github releases, no browser needed

## installation

[<img src="https://github.com/machiav3lli/oandbackupx/blob/034b226cea5c1b30eb4f6a6f313e4dadcbb0ece4/badge_github.png"
alt="Get it on GitHub"
height="80"
align="center">](https://github.com/twixxty/twimusic/releases/latest)

[<img src="https://github.com/ImranR98/Obtainium/blob/main/assets/graphics/badge_obtainium.png"
alt="Get it on Obtainium"
height="54"
align="center">](https://apps.obtainium.imranr.dev/redirect?r=obtainium://add/https://github.com/twixxty/twimusic/)

## credits

i mostly glued other people's work together, so:

- [**ViTune**](https://github.com/25huizengek1/ViTune): the codebase i forked
- [**Metrolist**](https://github.com/MetrolistGroup/Metrolist) (GPL-3.0): Listen Together protocol & UI, Discord RPC preview & integration, InnerTube streaming, library sync, lrc.red `/api/v1` provider, cover swiping, Control Center persistence, lyrics animation styles (Apple Music, Braccato, Expressive, Simple), Material Symbols, color styles & Color Spec 2025
- [**Mochy Music**](https://github.com/realidkroo/Mochy-Music) (GPL-3.0): player lyrics engine & transition references
- [**ViMusic**](https://github.com/vfsfitvnm/ViMusic): where all of this started (and headphones icon)
- [**BetterLyrics**](https://github.com/better-lyrics/better-lyrics) by [Boidushya](https://github.com/boidushya) (`boidu.dev`, GPL-3.0): **Spotify Canvas** (`artwork.boidu.dev`) looping video endpoint and word-synced TTML lyrics (`lyrics-api.boidu.dev`)
- [**Braccato**](https://github.com/better-lyrics/braccato) (MIT): word-by-word lyrics animation
- **CarpeLines** (by `jayfunc` & [BetterLyrics](https://github.com/better-lyrics/better-lyrics) contributors, GPL-3.0): `FluidBackgroundEffect` shader
- [**Unison**](https://unison.boidu.dev) ([better-lyrics/unison](https://github.com/better-lyrics/unison), ODbL-1.0): lyrics from Unison (`https://unison.boidu.dev`)
- [**Vivi-Music**](https://github.com/vivizzz007/vivi-music) (GPL-3.0) & [**vivimusicanvas**](https://github.com/ViviMusicGroup/vivimusicanvas): Apple Music, Tidal & ViviMusic motion artwork canvas providers and upgraded TTML parser
- [**Accord**](https://github.com/FoedusProgramme/AccordLegacy) (GPL-3.0): `BlendView` lava lamp background
- [**accompanist-lyrics**](https://github.com/6xingyv/accompanist-lyrics-ui) by [6xingyv](https://github.com/6xingyv) (Apache-2.0): fluid karaoke lyrics UI, breathing dots & syllable timing models
- [**lrc.red**](https://lrc.red): community-driven synchronized lyrics & translation provider (`/api/v1`)
- [**YouLyPlus**](https://github.com/ibratabian17/YouLyPlus) by [ibratabian17](https://github.com/ibratabian17) (Apache-2.0): multi-server KPoe / LyricsPlus word-synced lyrics
- [**BiniLyrics**](https://github.com/binimum/am-lyrics) by [binimum](https://github.com/binimum): TTML & LyricsPlus API (`lyrics-api.binimum.org`)
- [**Paxsenix**](https://github.com/Paxsenix0): synced & Apple Music lyrics API (`lyrics.paxsenix.org`)
- [**Zemer**](https://search.zemer.io): verified Jewish music lyrics provider
- [**InnerTune**](https://github.com/z-huang/InnerTune): dynamic colors, equalizer, replaygain
- [**Metrolist InnerTube / innertubex**](https://github.com/MetrolistGroup/innertubex) (Apache-2.0): the innertube client
- [**Piped**](https://github.com/TeamPiped/Piped) (AGPL-3.0): playlist synchronization integration
- [**LRCLIB**](https://lrclib.net), [**KuGou**](https://www.kugou.com) & [**Musixmatch**](https://www.musixmatch.com): synced lyrics providers
- [**SponsorBlock**](https://sponsor.ajay.app) by [Ajay Ramachandran](https://github.com/ajayyy): skipping non-music segments
- thx broaz for that edit
- [**YouTube-Internal-Clients**](https://github.com/zerodytrash/YouTube-Internal-Clients): hidden youtube api client research
- [**Kuromoji**](https://github.com/atilika/kuromoji) & [**TinyPinyin**](https://github.com/promeG/TinyPinyin) (Apache-2.0): Japanese and Chinese lyrics romanization
- [**MonetCompat**](https://github.com/KieronQuinn/MonetCompat) (MIT), [**Lottie**](https://github.com/airbnb/lottie-android), [**AndroidX Media3**](https://github.com/androidx/media), [**Ktor**](https://github.com/ktorio/ktor), [**OkHttp**](https://github.com/square/okhttp), [**Brotli**](https://github.com/google/brotli) (MIT), [**Coil**](https://github.com/coil-kt/coil), [**Compose Shimmer**](https://github.com/valentinilk/compose-shimmer), [**Timber**](https://github.com/JakeWharton/timber) & [**Logback Android**](https://github.com/tony19/logback-android)
- [**Material Symbols**](https://fonts.google.com/icons) (Apache-2.0): filled expressive icons
- [**Google Sans Flex, Inter & Poppins**](https://fonts.google.com) (OFL-1.1): bundled UI typefaces
- [**ionicons**](https://github.com/ionic-team/ionicons): icons
- [**Flaticon: Ilham Fitrotul Hayat**](https://www.flaticon.com/authors/ilham-fitrotul-hayat): the music note in the logo

made by [twixxty](https://github.com/twixxty).

## disclaimer

not affiliated with, funded, authorized or endorsed by youtube, google llc, spotify or any of their affiliates. all trademarks belong to their owners. if it breaks something, that's your problem.
