package app.vitune.android.preferences

import android.media.audiofx.PresetReverb
import androidx.annotation.DrawableRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import app.vitune.android.GlobalPreferencesHolder
import app.vitune.android.R

object PlayerPreferences : GlobalPreferencesHolder() {
    val isInvincibilityEnabledProperty = boolean(false)
    var isInvincibilityEnabled by isInvincibilityEnabledProperty
    val trackLoopEnabledProperty = boolean(false)
    var trackLoopEnabled by trackLoopEnabledProperty
    val queueLoopEnabledProperty = boolean(true)
    var queueLoopEnabled by queueLoopEnabledProperty
    val skipSilenceProperty = boolean(false)
    var skipSilence by skipSilenceProperty
    val volumeNormalizationProperty = boolean(false)
    var volumeNormalization by volumeNormalizationProperty
    val volumeNormalizationBaseGainProperty = float(5.00f)
    var volumeNormalizationBaseGain by volumeNormalizationBaseGainProperty
    val bassBoostProperty = boolean(false)
    var bassBoost by bassBoostProperty
    val bassBoostLevelProperty = int(500)
    var bassBoostLevel by bassBoostLevelProperty
    val reverbProperty = enum(Reverb.None)
    var reverb by reverbProperty
    val resumePlaybackWhenDeviceConnectedProperty = boolean(false)
    var resumePlaybackWhenDeviceConnected by resumePlaybackWhenDeviceConnectedProperty
    val speedProperty = float(1f)
    var speed by speedProperty
    var linkSpeedPitch by boolean(false)
    val pitchProperty = float(1f)
    var pitch by pitchProperty
    var minimumSilence by long(2_000_000L)
    var persistentQueue by boolean(true)
    var stopWhenClosed by boolean(false)
    var stopOnMinimumVolume by boolean(true)
    val crossfadeEnabledProperty = boolean(false)
    var crossfadeEnabled by crossfadeEnabledProperty
    val crossfadeDurationProperty = float(5.0f)
    var crossfadeDuration by crossfadeDurationProperty
    val crossfadeGaplessProperty = boolean(true)
    var crossfadeGapless by crossfadeGaplessProperty

    var isShowingLyrics by boolean(false)
    var isShowingLyricsInLandscape by boolean(true)
    var isShowingSynchronizedLyrics by boolean(true)

    var isShowingPrevButtonCollapsed by boolean(false)
    var horizontalSwipeToClose by boolean(false)
    var miniPlayerSwipeToSkip by boolean(true)
    var horizontalSwipeToRemoveItem by boolean(false)

    var playerLayout by enum(PlayerLayout.Expressive)
    var seekBarStyle by enum(SeekBarStyle.TaperedWave)
    var seekBarThickness by float(3f)
    var wavySeekBarQuality by enum(WavySeekBarQuality.Great)
    var taperedWaveFrequency by enum(TaperedWaveFrequency.Normal)
    var taperedWaveLength by enum(TaperedWaveLength.Normal)
    var showSeekBarOnTop by boolean(false)
    var seekBarTimingsDisplay by enum(SeekBarTimingsDisplay.Always)
    var showLike by boolean(false)
    var showRemaining by boolean(false)
    var playerTextMarquee by boolean(true)
    var lyricsKeepScreenAwake by boolean(false)
    var lyricsTextPosition by enum(LyricsTextPosition.Left)
    var playerBackgroundStyle by enum(PlayerBackgroundStyle.LavaLamp)
    var lyricsAnimationStyle by enum(LyricsAnimationStyle.Apple)
    var lyricsLocation by enum(LyricsLocation.Top)
    var lyricsLineBlur by boolean(true)
    var lyricsBlurMultiplier by float(1f)
    var lyricsOptimizedAndroid12 by boolean(true)
    var lyricsShine by boolean(true)
    var lyricsFade by boolean(true)
    var lyricsOpenSlideUp by boolean(true)
    var lyricsGlow by boolean(true)
    var lyricsBounce by boolean(true)
    var lyricsPlayerLine by boolean(true)
    var lyricsPlayerLineBlur by boolean(true)
    var lyricsPlayerLineZoomOut by boolean(false)
    var lyricsPlayerLineRomanized by boolean(false)
    var lyricsMiniPlayer by boolean(false)
    var lyricsPlayerLineSync by enum(LyricsLineSync.Word)
    var lyricsPlayerLineStyle by enum(LyricsLineStyle.Clean)
    var lyricsPlayerLineAlignment by enum(LyricsLineAlignment.Center)
    var floatingMiniPlayer by boolean(true)
    var miniPlayerCornerRadius by int(32)
    var miniPlayerMatchScreenCorners by boolean(false)
    var playerCornerRadius by float(-1f)
    var miniPlayerBounce by boolean(true)
    var miniPlayerBounceIntensity by float(2f)
    var lyricsUseAppFont by boolean(true)
    var lyricsShareImageStyle by string("")
    /** Multiplier for the lyrics auto-scroll speed (1x = Mochy's default 950 ms recenter). */
    var lyricsScrollSpeed by float(1f)
    var lyricsScrollAnimation by enum(LyricsScrollAnimation.Smooth)
    var lyricsAccompanistBounce by float(1f)
    var lyricsShowTranslation by boolean(true)
    var lyricsShowRomanization by boolean(true)
    var lyricsRomanizedOnly by boolean(false)
    var accompanistBlurDelta by float(2f)
    var accompanistItemSpacing by int(16)
    var lyricsAutoTranslate by boolean(true)
    var hideLyricsFullscreenButton by boolean(true)
    var showLyricsFullscreenButton: Boolean
        get() = !hideLyricsFullscreenButton
        set(value) { hideLyricsFullscreenButton = !value }
    var dimBottomBarInFullscreen by boolean(true)
    var enableCanvas by boolean(true)
    var canvasLoadOnlyWifi by boolean(false)

    // Where the player's animated background comes from. Tried in the saved order, first hit wins.
    var canvasSourceAppleMusic by boolean(true)
    var canvasSourceSpotify by boolean(true)
    var canvasSourceOrder by string("apple,spotify")
    var canvasQuality by enum(CanvasQuality.Auto)

    enum class CanvasQuality(val displayName: String, val videoSide: Int) {
        Auto("Auto", 1920),
        Low("Low", 854),
        Medium("Medium", 1280),
        High("High", 1920);

        /** Auto drops to Medium on mobile data and goes High on Wi-Fi. */
        fun resolve(onMobileData: Boolean): CanvasQuality =
            if (this == Auto) (if (onMobileData) Medium else High) else this
    }

    /** Enabled sources, best first. Unknown or missing entries are repaired to the default order. */
    val canvasSourcePriority: List<app.vitune.android.canvas.CanvasSource>
        get() {
            val saved = canvasSourceOrder.split(',')
                .mapNotNull { id -> app.vitune.android.canvas.CanvasSource.entries.firstOrNull { it.id == id } }
                .distinct()
            return saved + app.vitune.android.canvas.CanvasSource.entries.filter { it !in saved }
        }

    fun isCanvasSourceEnabled(source: app.vitune.android.canvas.CanvasSource) = when (source) {
        app.vitune.android.canvas.CanvasSource.AppleMusic -> canvasSourceAppleMusic
        app.vitune.android.canvas.CanvasSource.Spotify -> canvasSourceSpotify
    }

    fun setCanvasSourceEnabled(source: app.vitune.android.canvas.CanvasSource, enabled: Boolean) {
        when (source) {
            app.vitune.android.canvas.CanvasSource.AppleMusic -> canvasSourceAppleMusic = enabled
            app.vitune.android.canvas.CanvasSource.Spotify -> canvasSourceSpotify = enabled
        }
    }

    fun moveCanvasSource(source: app.vitune.android.canvas.CanvasSource, by: Int) {
        val list = canvasSourcePriority.toMutableList()
        val from = list.indexOf(source)
        val to = (from + by).coerceIn(0, list.lastIndex)
        if (from < 0 || from == to) return
        list.add(to, list.removeAt(from))
        canvasSourceOrder = list.joinToString(",") { it.id }
    }

    enum class CanvasStyle(val displayName: @Composable () -> String) {
        Cover(displayName = { stringResource(R.string.canvas_style_cover) }),
        Wide(displayName = { stringResource(R.string.canvas_style_wide) }),
        FullscreenArtwork(displayName = { stringResource(R.string.canvas_style_fullscreen_artwork) })
    }
    var canvasStyle by enum(CanvasStyle.FullscreenArtwork)
    // Wide / Bleed only: also show covers that have no canvas in the canvas style
    var canvasStyleForStaticCovers by boolean(false)
    var pauseCanvasWithSong by boolean(true)

    /** Where the system bar / keep-awake options below apply. */
    enum class SystemBarsScope(val displayName: String) {
        Player("Player"),
        Lyrics("Lyrics"),
        PlayerAndLyrics("Player and lyrics"),
        Always("Always")
    }
    var systemBarsScope by enum(SystemBarsScope.PlayerAndLyrics)
    var hideStatusBar by boolean(false)
    var hideNavigationBar by boolean(false)

    /** Whether the chosen [systemBarsScope] covers the current screen. */
    fun isSystemBarsScopeActive(playerOpen: Boolean, lyricsOpen: Boolean) = when (systemBarsScope) {
        SystemBarsScope.Player -> playerOpen && !lyricsOpen
        SystemBarsScope.Lyrics -> playerOpen && lyricsOpen
        SystemBarsScope.PlayerAndLyrics -> playerOpen
        SystemBarsScope.Always -> true
    }
    var showStatusBarGradient by boolean(true)
    var coverMorphTransitions by boolean(true)
    var coverPauseShrink by boolean(true)

    /** How the player opens from / closes into the miniplayer. */
    enum class MiniPlayerTransition(val displayName: String) {
        Classic("Classic"),
        Reveal("Reveal"),
        Morph("Morph")
    }
    var miniPlayerTransition by enum(MiniPlayerTransition.Morph)
    /** Reveal only: the player starts blurred and sharpens as it opens. */
    var miniPlayerRevealBlur by boolean(false)
    var miniPlayerRevealBlurRadius by float(36f)
    var liveCanvasBleed by boolean(true)
    var showQueueSwipeIndicator by boolean(true)
    var showPlayerTopHandle by boolean(true)

    /** Comma-separated list of active bottom-bar button keys (enum names). */
    const val DEFAULT_PLAYER_BOTTOM_BAR_ACTIONS = "Lyrics,Repeat,MoreOptions"
    var expressiveBottomBar by boolean(true)
    var expressiveMiniPlayerButtons by boolean(true)
    var playerBottomBarActions by string(DEFAULT_PLAYER_BOTTOM_BAR_ACTIONS)

    const val DEFAULT_CLASSIC_LEFT_ACTIONS = "Repeat"
    const val DEFAULT_CLASSIC_RIGHT_ACTIONS = "Like"
    const val DEFAULT_PLAYER_HEADER_ACTIONS = "Like"
    var classicLeftActions by string(DEFAULT_CLASSIC_LEFT_ACTIONS)
    var classicRightActions by string(DEFAULT_CLASSIC_RIGHT_ACTIONS)
    var playerHeaderActions by string(DEFAULT_PLAYER_HEADER_ACTIONS)
    var classicPlayButtonSize by float(72f)
    var classicShowLoadingIndicator by boolean(true)

    enum class PlayerBottomAction(
        @DrawableRes val icon: Int,
        @DrawableRes val activeIcon: Int = icon,
        val displayName: @Composable () -> String,
    ) {
        Lyrics(
            icon = R.drawable.lyrics,
            displayName = { stringResource(R.string.lyrics) }
        ),
        Repeat(
            icon = R.drawable.infinite,
            displayName = { stringResource(R.string.player_bottom_bar_repeat) }
        ),
        Queue(
            icon = R.drawable.playlist,
            displayName = { stringResource(R.string.player_bottom_bar_queue) }
        ),
        Shuffle(
            icon = R.drawable.shuffle,
            displayName = { stringResource(R.string.shuffle) }
        ),
        Like(
            icon = R.drawable.heart_outline,
            activeIcon = R.drawable.heart,
            displayName = { stringResource(R.string.like) }
        ),
        SleepTimer(
            icon = R.drawable.alarm,
            displayName = { stringResource(R.string.sleep_timer) }
        ),
        AudioSettings(
            icon = R.drawable.speed,
            displayName = { stringResource(R.string.player_bottom_bar_audio_settings) }
        ),
        Equalizer(
            icon = R.drawable.equalizer,
            displayName = { stringResource(R.string.equalizer) }
        ),
        Radio(
            icon = R.drawable.radio,
            displayName = { stringResource(R.string.player_bottom_bar_radio) }
        ),
        Share(
            icon = R.drawable.share_social,
            displayName = { stringResource(R.string.player_bottom_bar_share) }
        ),
        PreCache(
            icon = R.drawable.download,
            displayName = { stringResource(R.string.player_bottom_bar_pre_cache) }
        ),
        StatsForNerds(
            icon = R.drawable.information,
            displayName = { stringResource(R.string.player_bottom_bar_stats_for_nerds) }
        ),
        VolumeBoost(
            icon = R.drawable.volume_up,
            displayName = { stringResource(R.string.volume_boost) }
        ),
        CanvasToggle(
            icon = R.drawable.film,
            displayName = { stringResource(R.string.player_bottom_bar_canvas_toggle) }
        ),
        MoreOptions(
            icon = R.drawable.ellipsis_horizontal,
            displayName = { stringResource(R.string.more) }
        );
    }

    fun parsePlayerBottomActions(raw: String = playerBottomBarActions): List<PlayerBottomAction> =
        raw.split(',')
            .mapNotNull { key -> PlayerBottomAction.entries.find { it.name == key.trim() } }
            .distinct()

    var skipOnError by boolean(false)
    var handleAudioFocus by boolean(true)

    var pauseCache by boolean(false)
    var audioQuality by enum(app.vitune.core.data.enums.AudioQuality.AUTO)

    val sponsorBlockEnabledProperty = boolean(false)
    var sponsorBlockEnabled by sponsorBlockEnabledProperty

    enum class PlayerLayout(val displayName: @Composable () -> String) {
        Classic(displayName = { stringResource(R.string.classic_player_layout_name) }),
        Modern(displayName = { stringResource(R.string.modern_player_layout_name) }),
        Expressive(displayName = { stringResource(R.string.expressive_player_layout_name) })
    }

    enum class SeekBarStyle(val displayName: @Composable () -> String) {
        Standard(displayName = { "Standard" }),
        Static(displayName = { stringResource(R.string.static_seek_bar_name) }),
        Wavy(displayName = { stringResource(R.string.wavy_seek_bar_name) }),
        Squiggly(displayName = { "Squiggly" }),
        TaperedWave(displayName = { stringResource(R.string.tapered_seek_bar_name) })
    }

    enum class SeekBarTimingsDisplay(val displayName: @Composable () -> String) {
        Always(displayName = { "Always" }),
        WhileSeeking(displayName = { "While seeking" }),
        Never(displayName = { "Never" })
    }

    enum class LyricsScrollAnimation(val displayName: @Composable () -> String) {
        Smooth(displayName = { "Smooth" }),
        Precise(displayName = { "Precise" }),
        Accompanist(displayName = { "Accompanist" })
    }

    @Suppress("unused")
    enum class WavySeekBarQuality(
        val quality: Float,
        val displayName: @Composable () -> String
    ) {
        Poor(quality = 50f, displayName = { stringResource(R.string.seek_bar_quality_poor) }),
        Low(quality = 25f, displayName = { stringResource(R.string.seek_bar_quality_low) }),
        Medium(quality = 15f, displayName = { stringResource(R.string.seek_bar_quality_medium) }),
        High(quality = 5f, displayName = { stringResource(R.string.seek_bar_quality_high) }),
        Great(quality = 1f, displayName = { stringResource(R.string.seek_bar_quality_great) }),
        Subpixel(
            quality = 0.5f,
            displayName = { stringResource(R.string.seek_bar_quality_subpixel) }
        )
    }

    enum class TaperedWaveFrequency(
        val multiplier: Float,
        val displayName: @Composable () -> String
    ) {
        Low(multiplier = 1.5f, displayName = { stringResource(R.string.tapered_frequency_low) }),
        Normal(multiplier = 2.5f, displayName = { stringResource(R.string.tapered_frequency_normal) }),
        High(multiplier = 3.5f, displayName = { stringResource(R.string.tapered_frequency_high) }),
        VeryHigh(multiplier = 5.0f, displayName = { stringResource(R.string.tapered_frequency_very_high) })
    }

    enum class TaperedWaveLength(
        val cycles: Float,
        val minDp: Float,
        val displayName: @Composable () -> String
    ) {
        Short(cycles = 3.5f, minDp = 70f, displayName = { stringResource(R.string.tapered_length_short) }),
        Normal(cycles = 5.0f, minDp = 100f, displayName = { stringResource(R.string.tapered_length_normal) }),
        Long(cycles = 7.5f, minDp = 150f, displayName = { stringResource(R.string.tapered_length_long) }),
        VeryLong(cycles = 10.0f, minDp = 200f, displayName = { stringResource(R.string.tapered_length_very_long) }),
        Full(cycles = Float.POSITIVE_INFINITY, minDp = 0f, displayName = { stringResource(R.string.tapered_length_full) })
    }

    @Suppress("unused")
    enum class Reverb(
        val preset: Short,
        val displayName: @Composable () -> String
    ) {
        None(
            preset = PresetReverb.PRESET_NONE,
            displayName = { stringResource(R.string.none) }
        ),
        SmallRoom(
            preset = PresetReverb.PRESET_SMALLROOM,
            displayName = { stringResource(R.string.reverb_small_room) }
        ),
        MediumRoom(
            preset = PresetReverb.PRESET_MEDIUMROOM,
            displayName = { stringResource(R.string.reverb_medium_room) }
        ),
        LargeRoom(
            preset = PresetReverb.PRESET_LARGEROOM,
            displayName = { stringResource(R.string.reverb_large_room) }
        ),
        MediumHall(
            preset = PresetReverb.PRESET_MEDIUMHALL,
            displayName = { stringResource(R.string.reverb_medium_hall) }
        ),
        LargeHall(
            preset = PresetReverb.PRESET_LARGEHALL,
            displayName = { stringResource(R.string.reverb_large_hall) }
        ),
        Plate(
            preset = PresetReverb.PRESET_PLATE,
            displayName = { stringResource(R.string.reverb_plate) }
        )
    }

    enum class LyricsLineAlignment(val displayName: @Composable () -> String) {
        Left(displayName = { stringResource(R.string.lyrics_line_alignment_left) }),
        Center(displayName = { stringResource(R.string.lyrics_line_alignment_center) }),
        Right(displayName = { stringResource(R.string.lyrics_line_alignment_right) })
    }

    enum class LyricsLineSync(val displayName: @Composable () -> String) {
        Word(displayName = { stringResource(R.string.lyrics_line_sync_word) }),
        Line(displayName = { stringResource(R.string.lyrics_line_sync_line) })
    }

    enum class LyricsLineStyle(val displayName: @Composable () -> String) {
        Clean(displayName = { "Clean" }),
        Reveal(displayName = { "Reveal" })
    }

    enum class LyricsTextPosition {
        Left,
        Center,
        Right
    }

    enum class PlayerBackgroundStyle(val displayName: @Composable () -> String) {
        Blur(displayName = { stringResource(R.string.background_blur) }),
        Liquid(displayName = { stringResource(R.string.background_liquid) }),
        Fluid(displayName = { stringResource(R.string.background_fluid) }),
        LavaLamp(displayName = { stringResource(R.string.background_lava_lamp) }),
        Gradient(displayName = { stringResource(R.string.background_gradient) }),
        Solid(displayName = { stringResource(R.string.background_solid) })
    }

    enum class LyricsLocation(val displayName: @Composable () -> String) {
        Top(displayName = { stringResource(R.string.lyrics_location_top) }),
        Center(displayName = { stringResource(R.string.lyrics_location_center) })
    }

    enum class LyricsAnimationStyle(val displayName: @Composable () -> String) {
        Apple(displayName = { "Apple" }),
        Accompanist(displayName = { "Accompanist" }),
        Braccato(displayName = { "Braccato" }),
        Expressive(displayName = { "Expressive" }),
        Simple(displayName = { "Simple" }),
        None(displayName = { "None" })
    }
}
