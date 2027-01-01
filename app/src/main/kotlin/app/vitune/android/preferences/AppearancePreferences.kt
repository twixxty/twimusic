package app.vitune.android.preferences

import app.vitune.android.R
import app.vitune.android.GlobalPreferencesHolder
import app.vitune.android.preferences.OldPreferences.ColorPaletteMode
import app.vitune.android.preferences.OldPreferences.ColorPaletteName
import app.vitune.core.ui.BuiltInFontFamily
import app.vitune.core.ui.ColorMode
import app.vitune.core.ui.ColorSource
import app.vitune.core.ui.Darkness
import app.vitune.core.ui.ThumbnailRoundness

object AppearancePreferences : GlobalPreferencesHolder() {
    enum class AppLogo {
        Headphones,
        New,
        Classic,
        ViMusic;

        val displayNameRes: Int
            get() = when (this) {
                Headphones -> R.string.app_icon_headphones
                New -> R.string.app_icon_new
                Classic -> R.string.app_icon_classic
                ViMusic -> R.string.app_icon_vimusic
            }

        val iconDrawableRes: Int
            get() = when (this) {
                Headphones -> R.drawable.ic_launcher_headphones_foreground
                New -> R.drawable.ic_launcher_foreground
                Classic -> R.drawable.ic_launcher_classic_foreground
                ViMusic -> R.drawable.ic_launcher_vimusic_foreground
            }

        val monochromeIconDrawableRes: Int
            get() = when (this) {
                Headphones -> R.drawable.ic_launcher_headphones_monochrome
                New -> R.drawable.ic_launcher_monochrome
                Classic -> R.drawable.ic_launcher_classic_monochrome
                ViMusic -> R.drawable.ic_launcher_vimusic_foreground
            }
    }

    enum class ThemeMode {
        Classic,
        Material3Expressive;

        val displayNameRes: Int
            get() = when (this) {
                Classic -> R.string.theme_mode_classic
                Material3Expressive -> R.string.theme_mode_m3_expressive
            }
    }

    var themeMode by enum(ThemeMode.Material3Expressive)
    var appLogo by enum(AppLogo.Headphones)
    var colorSource by enum(
        when (OldPreferences.oldColorPaletteName) {
            ColorPaletteName.Default, ColorPaletteName.PureBlack -> ColorSource.Default
            ColorPaletteName.Dynamic, ColorPaletteName.AMOLED -> ColorSource.Dynamic
            ColorPaletteName.MaterialYou -> ColorSource.MaterialYou
        }
    )
    var colorMode by enum(
        when (OldPreferences.oldColorPaletteMode) {
            ColorPaletteMode.Light -> ColorMode.Light
            ColorPaletteMode.Dark -> ColorMode.Dark
            ColorPaletteMode.System -> ColorMode.System
        }
    )
    var darkness by enum(
        when (OldPreferences.oldColorPaletteName) {
            ColorPaletteName.Default, ColorPaletteName.Dynamic, ColorPaletteName.MaterialYou -> Darkness.Normal
            ColorPaletteName.PureBlack -> Darkness.PureBlack
            ColorPaletteName.AMOLED -> Darkness.AMOLED
        }
    )
    var materialYouColorStyle by enum(app.vitune.core.ui.MaterialYouColorStyle.TonalSpot)
    var thumbnailRoundness by enum(ThumbnailRoundness.Medium)
    var fontFamily by enum(BuiltInFontFamily.GoogleSansFlex)
    var applyFontPadding by boolean(false)
    val isShowingThumbnailInLockscreenProperty = boolean(true)
    var isShowingThumbnailInLockscreen by isShowingThumbnailInLockscreenProperty
    var swipeToHideSong by boolean(false)
    var swipeToHideSongConfirm by boolean(true)
    var maxThumbnailSize by int(1920)
    var hideExplicit by boolean(false)
    var explicitBadgeOnTitle by boolean(false)
    var autoPip by boolean(false)
    var openPlayer by boolean(true)
    var useMaterialSymbols by boolean(true)
    var expressiveNavRail by boolean(true)
    var navRailOnRight by boolean(false)
    var drawerMode by boolean(false)
    var drawerCloseAfterChange by boolean(true)
    var navButtonsAtBottom by boolean(false)
    var navAlignment by enum(NavAlignment.Left)
    var navVerticalAlignment by enum(NavVerticalAlignment.TopDown)
    var navButtonsFollowAlignment by boolean(true)
    var navButtonsAlignment by enum(NavAlignment.Left)
    var navButtonOrder by string("settings,listen_together,incognito,discord")
    var headerTitleScale by float(1f)
    var headerTitleAlignment by enum(HeaderTitleAlignment.Right)
    var quickPicksTitleMode by enum(QuickPicksTitleMode.Default)
    var quickPicksCustomTitle by string("Good {time_of_day}")
    var backToQuickPicks by boolean(true)
    var expressiveColorPalette by boolean(true)
    var expressiveCardBackgrounds by boolean(true)
    var expressiveDropdownMenus by boolean(true)
    var grainEnabled by boolean(false)
    var grainIntensity by float(0.12f)
    var grainScale by float(1.2f)
    var grainDensity by float(0.65f)
    var grainMonochrome by boolean(true)
    var grainBlendMode by enum(GrainBlendMode.Normal)
    var grainAnimate by boolean(false)
    var showTooltips by boolean(true)
    var grainFps by int(12)
    var lastSyncedAppLogo by string("")
    var lastSyncedAppVersion by int(-1)

    enum class GrainBlendMode(val displayName: String) {
        Normal("Normal (AMOLED-friendly)"),
        SoftLight("Soft light"),
        Overlay("Overlay"),
        Screen("Screen")
    }

    enum class HeaderTitleAlignment(val displayName: String) {
        Left("Left"),
        Right("Right")
    }

    enum class NavAlignment(val displayName: String) {
        Left("Left"),
        Center("Center"),
        Right("Right")
    }

    enum class NavVerticalAlignment(val displayName: String) {
        TopDown("Top-down"),
        BottomUp("Bottom-up")
    }

    enum class QuickPicksTitleMode(val displayName: String) {
        Default("Default"),
        DiscordName("Discord name"),
        YouTubeName("YouTube account name"),
        Custom("Custom")
    }
}
