package app.vitune.android.ui.screens.settings

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import timber.log.Timber
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.vitune.android.R
import app.vitune.android.preferences.AppearancePreferences
import app.vitune.android.preferences.PlayerPreferences
import app.vitune.android.ui.components.themed.DefaultDialog
import app.vitune.android.ui.components.themed.DialogTextButton
import app.vitune.android.ui.screens.Route
import app.vitune.android.utils.currentLocale
import app.vitune.android.utils.findActivity
import app.vitune.android.utils.semiBold
import app.vitune.android.utils.startLanguagePicker
import app.vitune.core.ui.BuiltInFontFamily
import app.vitune.core.ui.ColorMode
import app.vitune.core.ui.ColorSource
import app.vitune.core.ui.Darkness
import app.vitune.core.ui.LocalAppearance
import app.vitune.core.ui.ThumbnailRoundness
import app.vitune.core.ui.googleFontsAvailable
import app.vitune.core.ui.utils.isAtLeastAndroid13

@Route
@Composable
fun AppearanceSettings() = with(AppearancePreferences) {
    val (colorPalette) = LocalAppearance.current
    val context = LocalContext.current
    val isDark = isSystemInDarkTheme()
    var showExpressiveElementsDialog by rememberSaveable { mutableStateOf(false) }
    var showCornerCalibration by rememberSaveable { mutableStateOf(false) }
    val deviceCornerRadiusDp = rememberDeviceCornerRadiusDp()

    SettingsCategoryScreen(title = stringResource(R.string.appearance)) {
        SettingsGroup(title = stringResource(R.string.theme)) {
            EnumValueSelectorSettingsEntry(
                title = stringResource(R.string.theme_style),
                selectedValue = themeMode,
                onValueSelect = { themeMode = it },
                valueText = { stringResource(it.displayNameRes) }
            )
            AnimatedVisibility(visible = themeMode == AppearancePreferences.ThemeMode.Material3Expressive) {
                SettingsEntry(
                    title = stringResource(R.string.customize_expressive_elements),
                    text = stringResource(R.string.customize_expressive_elements_desc),
                    onClick = { showExpressiveElementsDialog = true }
                )
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                SwitchSettingsEntry(
                    title = stringResource(R.string.lyrics_optimized_android_12),
                    text = stringResource(R.string.lyrics_optimized_android_12_description),
                    isChecked = PlayerPreferences.lyricsOptimizedAndroid12,
                    onCheckedChange = { PlayerPreferences.lyricsOptimizedAndroid12 = it }
                )
            }
        }

        SettingsGroup(title = stringResource(R.string.navigation)) {
            SwitchSettingsEntry(
                title = stringResource(R.string.bottom_bar_mode),
                text = stringResource(R.string.bottom_bar_mode_desc),
                isChecked = AppearancePreferences.bottomBarMode,
                onCheckedChange = { AppearancePreferences.bottomBarMode = it }
            )
            AnimatedVisibility(visible = !AppearancePreferences.bottomBarMode) {
                SwitchSettingsEntry(
                    title = stringResource(R.string.drawer_mode),
                    text = stringResource(R.string.drawer_mode_desc),
                    isChecked = AppearancePreferences.drawerMode,
                    onCheckedChange = { AppearancePreferences.drawerMode = it }
                )
            }
            AnimatedVisibility(visible = !AppearancePreferences.bottomBarMode && !AppearancePreferences.drawerMode) {
                SwitchSettingsEntry(
                    title = stringResource(R.string.nav_rail_on_right),
                    text = stringResource(R.string.nav_rail_on_right_desc),
                    isChecked = AppearancePreferences.navRailOnRight,
                    onCheckedChange = { AppearancePreferences.navRailOnRight = it }
                )
            }
            AnimatedVisibility(visible = !AppearancePreferences.bottomBarMode && AppearancePreferences.drawerMode) {
                SwitchSettingsEntry(
                    title = stringResource(R.string.drawer_close_after_change),
                    text = stringResource(R.string.drawer_close_after_change_desc),
                    isChecked = AppearancePreferences.drawerCloseAfterChange,
                    onCheckedChange = { AppearancePreferences.drawerCloseAfterChange = it }
                )
            }
            SwitchSettingsEntry(
                title = stringResource(R.string.back_to_quick_picks),
                text = stringResource(R.string.back_to_quick_picks_desc),
                isChecked = AppearancePreferences.backToQuickPicks,
                onCheckedChange = { AppearancePreferences.backToQuickPicks = it }
            )
            SettingsEntry(
                title = stringResource(R.string.player_corner_radius),
                text = when {
                    PlayerPreferences.playerCornerRadius >= 0f -> stringResource(
                        R.string.player_corner_radius_calibrated,
                        kotlin.math.round(PlayerPreferences.playerCornerRadius).toInt()
                    )
                    deviceCornerRadiusDp != null -> stringResource(
                        R.string.player_corner_radius_calibrated_auto,
                        kotlin.math.round(deviceCornerRadiusDp).toInt()
                    )
                    else -> stringResource(R.string.player_corner_radius_requires_calibration)
                },
                onClick = { showCornerCalibration = true }
            )
        }
        if (showExpressiveElementsDialog && themeMode == AppearancePreferences.ThemeMode.Material3Expressive) {
            ExpressiveElementsDialog(onDismiss = { showExpressiveElementsDialog = false })
        }
        if (showCornerCalibration) {
            CornerRadiusCalibrationDialog(onDismiss = { showCornerCalibration = false })
        }
        SettingsGroup(title = stringResource(R.string.colors)) {
            EnumValueSelectorSettingsEntry(
                title = stringResource(R.string.color_source),
                selectedValue = colorSource,
                onValueSelect = { colorSource = it },
                valueText = { it.nameLocalized }
            )
            EnumValueSelectorSettingsEntry(
                title = stringResource(R.string.color_mode),
                selectedValue = colorMode,
                onValueSelect = { colorMode = it },
                valueText = { it.nameLocalized }
            )
            AnimatedVisibility(visible = colorMode == ColorMode.Dark || (colorMode == ColorMode.System && isDark)) {
                EnumValueSelectorSettingsEntry(
                    title = stringResource(R.string.darkness),
                    selectedValue = darkness,
                    onValueSelect = { darkness = it },
                    valueText = { it.nameLocalized }
                )
            }
        }
        SettingsGroup(title = stringResource(R.string.shapes)) {
            EnumValueSelectorSettingsEntry(
                title = stringResource(R.string.thumbnail_roundness),
                selectedValue = thumbnailRoundness,
                onValueSelect = { thumbnailRoundness = it },
                trailingContent = {
                    Spacer(
                        modifier = Modifier
                            .border(
                                width = 1.dp,
                                color = colorPalette.accent,
                                shape = thumbnailRoundness.shape
                            )
                            .background(
                                color = colorPalette.background1,
                                shape = thumbnailRoundness.shape
                            )
                            .size(36.dp)
                    )
                },
                valueText = { it.nameLocalized }
            )
        }
        SettingsGroup(title = stringResource(R.string.text)) {
            if (isAtLeastAndroid13) SettingsEntry(
                title = stringResource(R.string.language),
                text = currentLocale()?.displayLanguage
                    ?: stringResource(R.string.color_source_default),
                onClick = {
                    context.findActivity().startLanguagePicker()
                }
            )

            if (googleFontsAvailable()) EnumValueSelectorSettingsEntry(
                title = stringResource(R.string.font),
                selectedValue = fontFamily,
                onValueSelect = { fontFamily = it },
                valueText = {
                    when (it) {
                        BuiltInFontFamily.System -> stringResource(R.string.use_system_font)
                        BuiltInFontFamily.GoogleSansFlex -> "Google Sans Flex"
                        else -> it.name
                    }
                }
            ) else SwitchSettingsEntry(
                title = stringResource(R.string.use_system_font),
                text = stringResource(R.string.use_system_font_description),
                isChecked = fontFamily == BuiltInFontFamily.System,
                onCheckedChange = {
                    fontFamily = if (it) BuiltInFontFamily.System else BuiltInFontFamily.GoogleSansFlex
                }
            )

            SwitchSettingsEntry(
                title = stringResource(R.string.apply_font_padding),
                text = stringResource(R.string.apply_font_padding_description),
                isChecked = applyFontPadding,
                onCheckedChange = { applyFontPadding = it }
            )
        }
        SettingsGroup(title = stringResource(R.string.app_icon)) {
            EnumValueSelectorSettingsEntry(
                title = stringResource(R.string.app_icon),
                selectedValue = appLogo,
                onValueSelect = { newLogo ->
                    appLogo = newLogo
                    updateAppIcon(context, newLogo)
                },
                valueText = { stringResource(it.displayNameRes) }
            )
        }
        if (!isAtLeastAndroid13) SettingsGroup(title = stringResource(R.string.lockscreen)) {
            SwitchSettingsEntry(
                title = stringResource(R.string.show_song_cover),
                text = stringResource(R.string.show_song_cover_description),
                isChecked = isShowingThumbnailInLockscreen,
                onCheckedChange = { isShowingThumbnailInLockscreen = it }
            )
        }
    }
}

val ColorSource.nameLocalized
    @Composable get() = stringResource(
        when (this) {
            ColorSource.Default -> R.string.color_source_default
            ColorSource.Dynamic -> R.string.color_source_dynamic
            ColorSource.MaterialYou -> R.string.color_source_material_you
        }
    )

val ColorMode.nameLocalized
    @Composable get() = stringResource(
        when (this) {
            ColorMode.System -> R.string.color_mode_system
            ColorMode.Light -> R.string.color_mode_light
            ColorMode.Dark -> R.string.color_mode_dark
        }
    )

val Darkness.nameLocalized
    @Composable get() = stringResource(
        when (this) {
            Darkness.Normal -> R.string.darkness_normal
            Darkness.AMOLED -> R.string.darkness_amoled
            Darkness.PureBlack -> R.string.darkness_pureblack
        }
    )

val ThumbnailRoundness.nameLocalized
    @Composable get() = stringResource(
        when (this) {
            ThumbnailRoundness.None -> R.string.none
            ThumbnailRoundness.Light -> R.string.thumbnail_roundness_light
            ThumbnailRoundness.Medium -> R.string.thumbnail_roundness_medium
            ThumbnailRoundness.Heavy -> R.string.thumbnail_roundness_heavy
            ThumbnailRoundness.Heavier -> R.string.thumbnail_roundness_heavier
            ThumbnailRoundness.Heaviest -> R.string.thumbnail_roundness_heaviest
        }
    )

fun updateAppIcon(context: Context, appLogo: AppearancePreferences.AppLogo) {
    val pm = context.packageManager
    val defaultComponent = ComponentName(context, "app.vitune.android.MainActivity")
    val newComponent = ComponentName(context, "app.vitune.android.MainActivityNew")
    val classicComponent = ComponentName(context, "app.vitune.android.MainActivityClassic")
    val viMusicComponent = ComponentName(context, "app.vitune.android.MainActivityViMusic")
    val headphonesAliasComponent = ComponentName(context, "app.vitune.android.MainActivityHeadphones")

    val activeComponent = when (appLogo) {
        AppearancePreferences.AppLogo.Headphones -> defaultComponent
        AppearancePreferences.AppLogo.New -> newComponent
        AppearancePreferences.AppLogo.Classic -> classicComponent
        AppearancePreferences.AppLogo.ViMusic -> viMusicComponent
    }

    val allComponents = listOf(
        defaultComponent,
        newComponent,
        classicComponent,
        viMusicComponent,
        headphonesAliasComponent
    )

    for (component in allComponents) {
        val state = if (component == activeComponent) {
            PackageManager.COMPONENT_ENABLED_STATE_ENABLED
        } else {
            PackageManager.COMPONENT_ENABLED_STATE_DISABLED
        }
        try {
            pm.setComponentEnabledSetting(
                component,
                state,
                PackageManager.DONT_KILL_APP
            )
        } catch (e: Exception) {
            Timber.e(e, "Failed to update app icon for $component")
        }
    }
}

@Composable
fun ExpressiveElementsDialog(onDismiss: () -> Unit) {
    val (_, typography) = LocalAppearance.current

    DefaultDialog(onDismiss = onDismiss) {
        BasicText(
            text = stringResource(R.string.customize_expressive_elements),
            style = typography.s.semiBold,
            modifier = Modifier.padding(bottom = 12.dp)
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 380.dp)
                .verticalScroll(rememberScrollState())
        ) {
            SwitchSettingsEntry(
                title = stringResource(R.string.expressive_nav_rail),
                text = stringResource(R.string.expressive_nav_rail_desc),
                isChecked = AppearancePreferences.expressiveNavRail,
                onCheckedChange = { AppearancePreferences.expressiveNavRail = it }
            )
            SwitchSettingsEntry(
                title = stringResource(R.string.expressive_color_palette),
                text = stringResource(R.string.expressive_color_palette_desc),
                isChecked = AppearancePreferences.expressiveColorPalette,
                onCheckedChange = { AppearancePreferences.expressiveColorPalette = it }
            )
            SwitchSettingsEntry(
                title = stringResource(R.string.expressive_card_backgrounds),
                text = stringResource(R.string.expressive_card_backgrounds_desc),
                isChecked = AppearancePreferences.expressiveCardBackgrounds,
                onCheckedChange = { AppearancePreferences.expressiveCardBackgrounds = it }
            )
            SwitchSettingsEntry(
                title = stringResource(R.string.expressive_bottom_bar),
                text = stringResource(R.string.expressive_bottom_bar_desc),
                isChecked = PlayerPreferences.expressiveBottomBar,
                onCheckedChange = { PlayerPreferences.expressiveBottomBar = it }
            )
            SwitchSettingsEntry(
                title = stringResource(R.string.use_material_symbols),
                text = stringResource(R.string.use_material_symbols_desc),
                isChecked = AppearancePreferences.useMaterialSymbols,
                onCheckedChange = { AppearancePreferences.useMaterialSymbols = it }
            )
        }

        Row(
            horizontalArrangement = Arrangement.End,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 12.dp)
        ) {
            DialogTextButton(
                text = stringResource(R.string.done),
                primary = true,
                onClick = onDismiss
            )
        }
    }
}
