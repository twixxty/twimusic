package app.vitune.android.ui.screens.settings

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import timber.log.Timber
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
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
import kotlin.math.roundToInt
import app.vitune.core.ui.utils.isAtLeastAndroid13

@Route
@Composable
fun AppearanceSettings(
    onNavigateToTab: (Int) -> Unit = {}
) = with(AppearancePreferences) {
    val (colorPalette) = LocalAppearance.current
    val context = LocalContext.current
    var showQuickPicksTitleEditor by rememberSaveable { mutableStateOf(false) }

    if (showQuickPicksTitleEditor) {
        QuickPicksTitleEditorScreen(
            defaultTitle = stringResource(R.string.quick_picks),
            onDismiss = { showQuickPicksTitleEditor = false },
            onOpenYouTubeSettings = {
                showQuickPicksTitleEditor = false
                onNavigateToTab(7)
            },
            onOpenDiscordSettings = {
                showQuickPicksTitleEditor = false
                onNavigateToTab(9)
            }
        )
        return@with
    }
    val isDark = isSystemInDarkTheme()
    var showExpressiveElementsDialog by rememberSaveable { mutableStateOf(false) }
    var showCornerCalibration by rememberSaveable { mutableStateOf(false) }
    val deviceCornerRadiusDp = rememberDeviceCornerRadiusDp()

    SettingsCategoryScreen(title = stringResource(R.string.appearance)) {
        if (showExpressiveElementsDialog && themeMode == AppearancePreferences.ThemeMode.Material3Expressive) {
            ExpressiveElementsDialog(onDismiss = { showExpressiveElementsDialog = false })
        }
        if (showCornerCalibration) {
            CornerRadiusCalibrationDialog(onDismiss = { showCornerCalibration = false })
        }
        var showAppIconDialog by rememberSaveable { mutableStateOf(false) }
        if (showAppIconDialog) {
            DefaultDialog(
                onDismiss = { showAppIconDialog = false },
                horizontalPadding = 0.dp
            ) {
                val (dialogPalette, dialogTypography) = LocalAppearance.current
                BasicText(
                    text = stringResource(R.string.app_icon),
                    style = dialogTypography.s.semiBold,
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp)
                )
                Spacer(modifier = Modifier.height(8.dp))
                AppearancePreferences.AppLogo.entries.forEach { logo ->
                    val selected = logo == appLogo
                    Row(
                        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                appLogo = logo
                                updateAppIcon(context, logo)
                                showAppIconDialog = false
                            }
                            .padding(horizontal = 24.dp, vertical = 10.dp)
                    ) {
                        androidx.compose.material3.RadioButton(
                            selected = selected,
                            onClick = null,
                            colors = androidx.compose.material3.RadioButtonDefaults.colors(
                                selectedColor = dialogPalette.accent,
                                unselectedColor = dialogPalette.textSecondary
                            )
                        )

                        AppLogoPreview(
                            logo = logo,
                            modifier = Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(10.dp))
                        )

                        BasicText(
                            text = stringResource(logo.displayNameRes),
                            style = dialogTypography.xs.let { if (selected) it.semiBold else it },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                androidx.compose.foundation.layout.Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp, vertical = 4.dp)
                ) {
                    DialogTextButton(
                        text = stringResource(R.string.cancel),
                        onClick = { showAppIconDialog = false },
                        modifier = Modifier.align(androidx.compose.ui.Alignment.CenterEnd)
                    )
                }
            }
        }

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
            EnumValueSelectorSettingsEntry(
                title = stringResource(R.string.color_source),
                selectedValue = colorSource,
                onValueSelect = { colorSource = it },
                valueText = { it.nameLocalized }
            )
            AnimatedVisibility(visible = colorSource != ColorSource.Default) {
                EnumValueSelectorSettingsEntry(
                    title = "Color style",
                    selectedValue = materialYouColorStyle,
                    onValueSelect = { materialYouColorStyle = it },
                    valueText = { it.displayName }
                )
            }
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
            SettingsEntry(
                title = stringResource(R.string.app_icon),
                text = stringResource(appLogo.displayNameRes),
                onClick = { showAppIconDialog = true },
                trailingContent = {
                    AppLogoPreview(
                        logo = appLogo,
                        modifier = Modifier
                            .size(36.dp)
                            .clip(RoundedCornerShape(9.dp))
                    )
                }
            )
        }

        SettingsGroup(title = stringResource(R.string.navigation)) {
            SwitchSettingsEntry(
                title = stringResource(R.string.drawer_mode),
                text = stringResource(R.string.drawer_mode_desc),
                isChecked = AppearancePreferences.drawerMode,
                onCheckedChange = { AppearancePreferences.drawerMode = it }
            )
            AnimatedVisibility(visible = AppearancePreferences.drawerMode) {
                SwitchSettingsEntry(
                    title = stringResource(R.string.drawer_close_after_change),
                    text = stringResource(R.string.drawer_close_after_change_desc),
                    isChecked = AppearancePreferences.drawerCloseAfterChange,
                    onCheckedChange = { AppearancePreferences.drawerCloseAfterChange = it }
                )
            }
            SwitchSettingsEntry(
                title = if (AppearancePreferences.drawerMode) "Drawer on right" else stringResource(R.string.nav_rail_on_right),
                text = if (AppearancePreferences.drawerMode) {
                    "Show the drawer on the right side. Caution: only psychopaths like using this option"
                } else {
                    "${stringResource(R.string.nav_rail_on_right_desc)}. Caution: only psychopaths like using this option"
                },
                isChecked = AppearancePreferences.navRailOnRight,
                onCheckedChange = { AppearancePreferences.navRailOnRight = it }
            )
            EnumValueSelectorSettingsEntry(
                title = "Navigation alignment",
                selectedValue = AppearancePreferences.navAlignment,
                onValueSelect = { AppearancePreferences.navAlignment = it },
                valueText = { it.displayName }
            )
            EnumValueSelectorSettingsEntry(
                title = "Navigation vertical alignment",
                selectedValue = AppearancePreferences.navVerticalAlignment,
                onValueSelect = { AppearancePreferences.navVerticalAlignment = it },
                valueText = { it.displayName }
            )
            SwitchSettingsEntry(
                title = "Menu buttons at bottom",
                text = "Move the Settings and quick toggle buttons from the top of the home menu to the bottom",
                isChecked = AppearancePreferences.navButtonsAtBottom,
                onCheckedChange = { AppearancePreferences.navButtonsAtBottom = it }
            )
            SwitchSettingsEntry(
                title = "Buttons follow tab alignment",
                text = "Align the drawer menu buttons to match the navigation tabs",
                isChecked = AppearancePreferences.navButtonsFollowAlignment,
                onCheckedChange = { AppearancePreferences.navButtonsFollowAlignment = it }
            )
            AnimatedVisibility(visible = !AppearancePreferences.navButtonsFollowAlignment) {
                EnumValueSelectorSettingsEntry(
                    title = "Menu buttons alignment",
                    selectedValue = AppearancePreferences.navButtonsAlignment,
                    onValueSelect = { AppearancePreferences.navButtonsAlignment = it },
                    valueText = { it.displayName }
                )
            }
            SwitchSettingsEntry(
                title = stringResource(R.string.back_to_quick_picks),
                text = stringResource(R.string.back_to_quick_picks_desc),
                isChecked = AppearancePreferences.backToQuickPicks,
                onCheckedChange = { AppearancePreferences.backToQuickPicks = it }
            )
        }

        SettingsGroup(title = "Header") {
            var titleScaleSlider by remember(AppearancePreferences.headerTitleScale) {
                androidx.compose.runtime.mutableFloatStateOf(AppearancePreferences.headerTitleScale)
            }
            SliderSettingsEntry(
                title = "Page title size",
                text = "Adjust the size of the header title across all pages",
                state = titleScaleSlider,
                onSlide = { titleScaleSlider = it },
                onSlideComplete = { AppearancePreferences.headerTitleScale = titleScaleSlider },
                toDisplay = { "${(it * 100).roundToInt()}%" },
                range = 0.7f..1.4f,
                steps = 13,
                showTicks = false,
                defaultValue = 1f
            )
            EnumValueSelectorSettingsEntry(
                title = "Page title alignment",
                selectedValue = AppearancePreferences.headerTitleAlignment,
                onValueSelect = { AppearancePreferences.headerTitleAlignment = it },
                valueText = { it.displayName }
            )
            EnumValueSelectorSettingsEntry(
                title = "Quick Picks title",
                selectedValue = AppearancePreferences.quickPicksTitleMode,
                onValueSelect = { mode ->
                    if (mode == AppearancePreferences.QuickPicksTitleMode.Custom) {
                        showQuickPicksTitleEditor = true
                    } else {
                        AppearancePreferences.quickPicksTitleMode = mode
                    }
                },
                valueText = { it.displayName }
            )
            AnimatedVisibility(visible = AppearancePreferences.quickPicksTitleMode == AppearancePreferences.QuickPicksTitleMode.Custom) {
                SettingsEntry(
                    title = "Edit custom title",
                    text = resolveQuickPicksTemplate(
                        AppearancePreferences.quickPicksCustomTitle,
                        stringResource(R.string.quick_picks)
                    ),
                    onClick = { showQuickPicksTitleEditor = true }
                )
            }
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

        SettingsGroup(title = "Grain overlay") {
            SwitchSettingsEntry(
                title = "Film grain overlay",
                text = "Render a subtle tileable grain texture over the entire app",
                isChecked = AppearancePreferences.grainEnabled,
                onCheckedChange = { AppearancePreferences.grainEnabled = it }
            )
            AnimatedVisibility(visible = AppearancePreferences.grainEnabled) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    var intensitySlider by remember(AppearancePreferences.grainIntensity) {
                        androidx.compose.runtime.mutableFloatStateOf(AppearancePreferences.grainIntensity)
                    }
                    SliderSettingsEntry(
                        title = "Grain intensity",
                        text = "Controls how strong the grain appears",
                        state = intensitySlider,
                        onSlide = { intensitySlider = it },
                        onSlideComplete = { AppearancePreferences.grainIntensity = intensitySlider },
                        toDisplay = { "${(it * 100).roundToInt()}%" },
                        range = 0.02f..0.40f,
                        steps = 37,
                        showTicks = false,
                        defaultValue = 0.12f
                    )
                    var scaleSlider by remember(AppearancePreferences.grainScale) {
                        androidx.compose.runtime.mutableFloatStateOf(AppearancePreferences.grainScale)
                    }
                    SliderSettingsEntry(
                        title = "Grain size",
                        text = "Adjusts the size of each grain speck",
                        state = scaleSlider,
                        onSlide = { scaleSlider = it },
                        onSlideComplete = { AppearancePreferences.grainScale = scaleSlider },
                        toDisplay = { String.format(java.util.Locale.US, "%.1fx", it) },
                        range = 0.5f..3.0f,
                        steps = 24,
                        showTicks = false,
                        defaultValue = 1.2f
                    )
                    var densitySlider by remember(AppearancePreferences.grainDensity) {
                        androidx.compose.runtime.mutableFloatStateOf(AppearancePreferences.grainDensity)
                    }
                    SliderSettingsEntry(
                        title = "Grain density",
                        text = "Balances sparse dust against dense film grain",
                        state = densitySlider,
                        onSlide = { densitySlider = it },
                        onSlideComplete = { AppearancePreferences.grainDensity = densitySlider },
                        toDisplay = { "${(it * 100).roundToInt()}%" },
                        range = 0.15f..1.0f,
                        steps = 16,
                        showTicks = false,
                        defaultValue = 0.65f
                    )
                    SwitchSettingsEntry(
                        title = "Monochrome grain",
                        text = "Use classic black-and-white grain instead of color noise",
                        isChecked = AppearancePreferences.grainMonochrome,
                        onCheckedChange = { AppearancePreferences.grainMonochrome = it }
                    )
                    EnumValueSelectorSettingsEntry(
                        title = "Grain blend mode",
                        selectedValue = AppearancePreferences.grainBlendMode,
                        onValueSelect = { AppearancePreferences.grainBlendMode = it },
                        valueText = { it.displayName }
                    )
                    SwitchSettingsEntry(
                        title = "Animate grain",
                        text = "Shift the grain pattern continuously like moving film",
                        isChecked = AppearancePreferences.grainAnimate,
                        onCheckedChange = { AppearancePreferences.grainAnimate = it }
                    )
                    AnimatedVisibility(visible = AppearancePreferences.grainAnimate) {
                        var fpsSlider by remember(AppearancePreferences.grainFps) {
                            androidx.compose.runtime.mutableFloatStateOf(AppearancePreferences.grainFps.toFloat())
                        }
                        SliderSettingsEntry(
                            title = "Grain animation speed",
                            text = "Higher FPS looks smoother; lower FPS feels cinematic and saves battery",
                            state = fpsSlider,
                            onSlide = { fpsSlider = it },
                            onSlideComplete = { AppearancePreferences.grainFps = fpsSlider.roundToInt() },
                            toDisplay = { "${it.roundToInt()} FPS" },
                            range = 4f..30f,
                            steps = 25,
                            showTicks = false,
                            defaultValue = 12f
                        )
                    }
                }
            }
        }

        SettingsGroup(title = "Accessibility") {
            SwitchSettingsEntry(
                title = "Tooltips",
                text = "Show labels on long-press and hover for icon buttons",
                isChecked = AppearancePreferences.showTooltips,
                onCheckedChange = { AppearancePreferences.showTooltips = it }
            )
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) SettingsGroup(title = "Performance") {
            SwitchSettingsEntry(
                title = stringResource(R.string.lyrics_optimized_android_12),
                text = stringResource(R.string.lyrics_optimized_android_12_description),
                isChecked = PlayerPreferences.lyricsOptimizedAndroid12,
                onCheckedChange = { PlayerPreferences.lyricsOptimizedAndroid12 = it }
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

@Composable
private fun AppLogoPreview(
    logo: AppearancePreferences.AppLogo,
    modifier: Modifier = Modifier
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val iconRes = remember(logo) {
        when (logo) {
            AppearancePreferences.AppLogo.Headphones -> R.mipmap.ic_launcher_headphones
            AppearancePreferences.AppLogo.New -> R.mipmap.ic_launcher
            AppearancePreferences.AppLogo.Classic -> R.mipmap.ic_launcher_classic
            AppearancePreferences.AppLogo.ViMusic -> R.mipmap.ic_launcher_vimusic
        }
    }
    val bitmap = remember(context, iconRes) {
        androidx.core.content.ContextCompat.getDrawable(context, iconRes)?.let { drawable ->
            val bmp = android.graphics.Bitmap.createBitmap(128, 128, android.graphics.Bitmap.Config.ARGB_8888)
            val canvas = android.graphics.Canvas(bmp)
            drawable.setBounds(0, 0, canvas.width, canvas.height)
            drawable.draw(canvas)
            bmp.asImageBitmap()
        }
    }
    if (bitmap != null) {
        androidx.compose.foundation.Image(
            bitmap = bitmap,
            contentDescription = stringResource(logo.displayNameRes),
            contentScale = androidx.compose.ui.layout.ContentScale.Crop,
            modifier = modifier
        )
    }
}

fun updateAppIcon(context: Context, appLogo: AppearancePreferences.AppLogo) {
    val pm = context.packageManager
    val mainActivityComponent = ComponentName(context, "app.vitune.android.MainActivity")
    val defaultAliasComponent = ComponentName(context, "app.vitune.android.MainActivityDefault")
    val newComponent = ComponentName(context, "app.vitune.android.MainActivityNew")
    val classicComponent = ComponentName(context, "app.vitune.android.MainActivityClassic")
    val viMusicComponent = ComponentName(context, "app.vitune.android.MainActivityViMusic")

    var allSucceeded = true

    // Keep MainActivity permanently enabled so notifications, widgets, shortcuts, and deep links always resolve.
    try {
        val mainState = pm.getComponentEnabledSetting(mainActivityComponent)
        if (
            mainState == PackageManager.COMPONENT_ENABLED_STATE_DISABLED ||
            mainState == PackageManager.COMPONENT_ENABLED_STATE_DISABLED_USER ||
            mainState == PackageManager.COMPONENT_ENABLED_STATE_DISABLED_UNTIL_USED
        ) {
            pm.setComponentEnabledSetting(
                mainActivityComponent,
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
                PackageManager.DONT_KILL_APP
            )
        }
    } catch (e: Exception) {
        allSucceeded = false
        Timber.e(e, "Failed to keep MainActivity enabled")
    }

    val activeAlias = when (appLogo) {
        AppearancePreferences.AppLogo.Headphones -> defaultAliasComponent
        AppearancePreferences.AppLogo.New -> newComponent
        AppearancePreferences.AppLogo.Classic -> classicComponent
        AppearancePreferences.AppLogo.ViMusic -> viMusicComponent
    }

    val allAliases = listOf(
        defaultAliasComponent,
        newComponent,
        classicComponent,
        viMusicComponent
    )

    fun setAliasIfNeeded(component: ComponentName, shouldBeEnabled: Boolean) {
        try {
            val current = pm.getComponentEnabledSetting(component)
            val isEnabledNow = when (current) {
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED -> true
                PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                PackageManager.COMPONENT_ENABLED_STATE_DISABLED_USER,
                PackageManager.COMPONENT_ENABLED_STATE_DISABLED_UNTIL_USED -> false
                else -> component == defaultAliasComponent
            }
            if (isEnabledNow != shouldBeEnabled) {
                pm.setComponentEnabledSetting(
                    component,
                    if (shouldBeEnabled) PackageManager.COMPONENT_ENABLED_STATE_ENABLED
                    else PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                    PackageManager.DONT_KILL_APP
                )
            }
        } catch (e: Exception) {
            allSucceeded = false
            Timber.e(e, "Failed to update app icon for $component")
        }
    }

    // Enable the target alias first so there is never a moment without a launcher activity.
    setAliasIfNeeded(activeAlias, shouldBeEnabled = true)
    for (component in allAliases) {
        if (component != activeAlias) {
            setAliasIfNeeded(component, shouldBeEnabled = false)
        }
    }
    if (allSucceeded) {
        AppearancePreferences.lastSyncedAppLogo = appLogo.name
        AppearancePreferences.lastSyncedAppVersion = app.vitune.android.BuildConfig.VERSION_CODE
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
                title = stringResource(R.string.expressive_mini_player_buttons),
                text = stringResource(R.string.expressive_mini_player_buttons_desc),
                isChecked = PlayerPreferences.expressiveMiniPlayerButtons,
                onCheckedChange = { PlayerPreferences.expressiveMiniPlayerButtons = it }
            )
            SwitchSettingsEntry(
                title = "Dropdown option menus",
                text = "Use compact dropdown menus instead of pop-up dialogs for option selectors",
                isChecked = AppearancePreferences.expressiveDropdownMenus,
                onCheckedChange = { AppearancePreferences.expressiveDropdownMenus = it }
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
