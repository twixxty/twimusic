package app.vitune.android.ui.screens.settings

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.vitune.android.R
import app.vitune.android.canvas.CanvasSource
import app.vitune.android.preferences.AppearancePreferences
import app.vitune.android.preferences.PlayerPreferences
import app.vitune.android.ui.components.SeekBarStylePreview
import app.vitune.android.ui.components.themed.IconButton
import app.vitune.android.ui.components.themed.Switch
import app.vitune.android.ui.screens.Route
import app.vitune.core.ui.LocalAppearance
import kotlin.math.roundToInt

@Route
@Composable
fun PlayerSettings() = with(PlayerPreferences) {
    var showBottomBarEditor by rememberSaveable { mutableStateOf(false) }
    var showClassicLayoutEditor by rememberSaveable { mutableStateOf(false) }
    var showHeaderButtonsEditor by rememberSaveable { mutableStateOf(false) }
    var showCornerCalibration by rememberSaveable { mutableStateOf(false) }
    val deviceCornerRadiusDp = rememberDeviceCornerRadiusDp()

    if (showBottomBarEditor) {
        BottomBarButtonsEditorDialog(onDismiss = { showBottomBarEditor = false })
    }

    if (showClassicLayoutEditor) {
        ClassicLayoutEditorDialog(onDismiss = { showClassicLayoutEditor = false })
    }

    if (showHeaderButtonsEditor) {
        PlayerHeaderButtonsEditorDialog(onDismiss = { showHeaderButtonsEditor = false })
    }

    if (showCornerCalibration) {
        CornerRadiusCalibrationDialog(onDismiss = { showCornerCalibration = false })
    }

    SettingsCategoryScreen(title = stringResource(R.string.player)) {
        SettingsGroup(title = stringResource(R.string.layout_and_controls)) {
            EnumValueSelectorSettingsEntry(
                title = stringResource(R.string.player_layout),
                selectedValue = playerLayout,
                onValueSelect = { playerLayout = it },
                valueText = { it.displayName() }
            )

            run {
                val headerCount = PlayerPreferences.parsePlayerBottomActions(playerHeaderActions).size
                SettingsEntry(
                    title = "Header buttons",
                    text = "Customize the $headerCount button${if (headerCount == 1) "" else "s"} beside title and artist",
                    onClick = { showHeaderButtonsEditor = true }
                )
            }

            AnimatedVisibility(visible = playerLayout == PlayerPreferences.PlayerLayout.Classic) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    val leftCount = PlayerPreferences.parsePlayerBottomActions(classicLeftActions).size
                    val rightCount = PlayerPreferences.parsePlayerBottomActions(classicRightActions).size
                    SettingsEntry(
                        title = "Classic player buttons",
                        text = "Customize left ($leftCount) and right ($rightCount) buttons",
                        onClick = { showClassicLayoutEditor = true }
                    )

                    run {
                        var sizeSlider by remember(classicPlayButtonSize) {
                            mutableFloatStateOf(classicPlayButtonSize)
                        }
                        val colorPalette = LocalAppearance.current.colorPalette
                        SliderSettingsEntry(
                            title = "Play button size",
                            text = "Adjust the size of the center play/pause button",
                            state = sizeSlider,
                            onSlide = { sizeSlider = it },
                            onSlideComplete = { classicPlayButtonSize = sizeSlider },
                            toDisplay = { "${it.roundToInt()} dp" },
                            range = 56f..88f,
                            steps = 7,
                            showTicks = false,
                            trailingContent = if (classicPlayButtonSize != 72f) {
                                {
                                    IconButton(
                                        icon = R.drawable.restart_alt,
                                        color = colorPalette.text,
                                        onClick = { classicPlayButtonSize = 72f },
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                            } else null
                        )
                    }
                }
            }

            AnimatedVisibility(
                visible = playerLayout == PlayerPreferences.PlayerLayout.Classic ||
                    playerLayout == PlayerPreferences.PlayerLayout.Expressive
            ) {
                SwitchSettingsEntry(
                    title = "Buffering indicator",
                    text = "Show a loading animation inside the play button while buffering",
                    isChecked = classicShowLoadingIndicator,
                    onCheckedChange = { classicShowLoadingIndicator = it }
                )
            }

            AnimatedVisibility(visible = playerLayout == PlayerPreferences.PlayerLayout.Modern) {
                SwitchSettingsEntry(
                    title = stringResource(R.string.show_like_button),
                    text = stringResource(R.string.show_like_button_description),
                    isChecked = showLike,
                    onCheckedChange = { showLike = it }
                )
            }

            run {
                val colorPalette = LocalAppearance.current.colorPalette
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            color = colorPalette.background1,
                            shape = RoundedCornerShape(5.dp)
                        )
                        .padding(horizontal = 20.dp, vertical = 10.dp)
                ) {
                    SeekBarStylePreview(
                        style = seekBarStyle,
                        activeColor = colorPalette.accent,
                        backgroundColor = colorPalette.background2,
                        interactive = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            EnumValueSelectorSettingsEntry(
                title = stringResource(R.string.seek_bar_style),
                selectedValue = seekBarStyle,
                onValueSelect = { seekBarStyle = it },
                valueText = { it.displayName() },
                valuePreview = { style ->
                    SeekBarStylePreview(
                        style = style,
                        modifier = Modifier.width(72.dp)
                    )
                }
            )

            AnimatedVisibility(
                visible = seekBarStyle == PlayerPreferences.SeekBarStyle.Wavy ||
                    seekBarStyle == PlayerPreferences.SeekBarStyle.TaperedWave
            ) {
                EnumValueSelectorSettingsEntry(
                    title = stringResource(R.string.seek_bar_quality),
                    selectedValue = wavySeekBarQuality,
                    onValueSelect = { wavySeekBarQuality = it },
                    valueText = { it.displayName() }
                )
            }

            AnimatedVisibility(visible = seekBarStyle == PlayerPreferences.SeekBarStyle.TaperedWave) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    EnumValueSelectorSettingsEntry(
                        title = stringResource(R.string.tapered_wave_frequency),
                        selectedValue = taperedWaveFrequency,
                        onValueSelect = { taperedWaveFrequency = it },
                        valueText = { it.displayName() }
                    )
                    EnumValueSelectorSettingsEntry(
                        title = stringResource(R.string.tapered_wave_length),
                        selectedValue = taperedWaveLength,
                        onValueSelect = { taperedWaveLength = it },
                        valueText = { it.displayName() }
                    )
                }
            }

            run {
                var thicknessSlider by remember(seekBarThickness) {
                    mutableFloatStateOf(seekBarThickness)
                }
                val colorPalette = LocalAppearance.current.colorPalette
                SliderSettingsEntry(
                    title = "Seekbar thickness",
                    text = "Adjust the thickness of the playback progress bar",
                    state = thicknessSlider,
                    onSlide = { thicknessSlider = it },
                    onSlideComplete = { seekBarThickness = thicknessSlider },
                    toDisplay = { "${"%.1f".format(it)} dp" },
                    range = 1f..8f,
                    steps = 13,
                    showTicks = false,
                    trailingContent = if (seekBarThickness != 3f) {
                        {
                            IconButton(
                                icon = R.drawable.restart_alt,
                                color = colorPalette.text,
                                onClick = { seekBarThickness = 3f },
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    } else null
                )
            }

            AnimatedVisibility(
                visible = playerLayout == PlayerPreferences.PlayerLayout.Expressive ||
                    playerLayout == PlayerPreferences.PlayerLayout.Classic
            ) {
                SwitchSettingsEntry(
                    title = stringResource(R.string.show_seekbar_on_top),
                    text = stringResource(R.string.show_seekbar_on_top_description),
                    isChecked = showSeekBarOnTop,
                    onCheckedChange = { showSeekBarOnTop = it }
                )
            }

            SwitchSettingsEntry(
                title = "Show timings only when seeking",
                text = "Keep the seekbar centered in the timings area and slide it up while seeking",
                isChecked = showTimingsOnlyOnSeek,
                onCheckedChange = { showTimingsOnlyOnSeek = it }
            )

            SwitchSettingsEntry(
                title = stringResource(R.string.player_text_marquee),
                text = stringResource(R.string.player_text_marquee_description),
                isChecked = playerTextMarquee,
                onCheckedChange = { playerTextMarquee = it }
            )

            SettingsEntry(
                title = stringResource(R.string.player_bottom_bar_buttons),
                text = stringResource(R.string.player_bottom_bar_buttons_description),
                onClick = { showBottomBarEditor = true }
            )

            SettingsEntry(
                title = stringResource(R.string.player_corner_radius),
                text = when {
                    playerCornerRadius >= 0f -> stringResource(
                        R.string.player_corner_radius_calibrated,
                        kotlin.math.round(playerCornerRadius).toInt()
                    )
                    deviceCornerRadiusDp != null -> stringResource(
                        R.string.player_corner_radius_calibrated_auto,
                        kotlin.math.round(deviceCornerRadiusDp).toInt()
                    )
                    else -> stringResource(R.string.player_corner_radius_requires_calibration)
                },
                onClick = { showCornerCalibration = true }
            )

            SwitchSettingsEntry(
                title = "Player top handle",
                text = "Show a subtle handle at the top of the player that closes it when tapped and shifts the cover closer to the title",
                isChecked = showPlayerTopHandle,
                onCheckedChange = { showPlayerTopHandle = it }
            )
        }

        SettingsGroup(title = stringResource(R.string.background)) {
            EnumValueSelectorSettingsEntry(
                title = stringResource(R.string.player_background_style),
                selectedValue = playerBackgroundStyle,
                onValueSelect = { playerBackgroundStyle = it },
                valueText = { it.displayName() }
            )
        }

        SettingsGroup(title = stringResource(R.string.animated_artwork)) {
            SwitchSettingsEntry(
                title = "Animated artwork",
                text = "Play looping videos behind the player when a source has one",
                isChecked = enableCanvas,
                onCheckedChange = { enableCanvas = it }
            )

            AnimatedVisibility(visible = enableCanvas) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    val priorityList = canvasSourcePriority
                    priorityList.forEachIndexed { index, source ->
                        CanvasSourceEntry(
                            source = source,
                            position = index + 1,
                            isFirst = index == 0,
                            isLast = index == priorityList.lastIndex
                        )
                    }

                    EnumValueSelectorSettingsEntry(
                        title = "Quality",
                        selectedValue = canvasQuality,
                        onValueSelect = { canvasQuality = it },
                        valueText = { it.displayName }
                    )

                    SwitchSettingsEntry(
                        title = "Off on mobile data",
                        text = "Only load animated artwork on Wi-Fi",
                        isChecked = canvasLoadOnlyWifi,
                        onCheckedChange = { canvasLoadOnlyWifi = it }
                    )

                    EnumValueSelectorSettingsEntry(
                        title = stringResource(R.string.canvas_style),
                        selectedValue = canvasStyle,
                        onValueSelect = { canvasStyle = it },
                        valueText = { it.displayName() }
                    )

                    SwitchSettingsEntry(
                        title = "Pause with song",
                        text = "Pause the video when playback pauses",
                        isChecked = pauseCanvasWithSong,
                        onCheckedChange = { pauseCanvasWithSong = it }
                    )
                }
            }

            AnimatedVisibility(visible = canvasStyle != PlayerPreferences.CanvasStyle.Cover) {
                SwitchSettingsEntry(
                    title = "Canvas style for covers",
                    text = "Use the same layout for songs that only have a still cover",
                    isChecked = canvasStyleForStaticCovers,
                    onCheckedChange = { canvasStyleForStaticCovers = it }
                )
            }

            AnimatedVisibility(visible = enableCanvas) {
                SwitchSettingsEntry(
                    title = "Live canvas bleed blur",
                    text = "Refresh the blurred backdrop from the video while it plays",
                    isChecked = liveCanvasBleed,
                    onCheckedChange = { liveCanvasBleed = it }
                )
            }

            AnimatedVisibility(visible = enableCanvas || canvasStyle == PlayerPreferences.CanvasStyle.FullscreenArtwork) {
                SwitchSettingsEntry(
                    title = "Status bar gradient",
                    text = "Darken the top edge so the status bar stays readable",
                    isChecked = showStatusBarGradient,
                    onCheckedChange = { showStatusBarGradient = it }
                )
            }
        }

        SettingsGroup(title = stringResource(R.string.miniplayer)) {
            EnumValueSelectorSettingsEntry(
                title = "Miniplayer transition",
                selectedValue = miniPlayerTransition,
                onValueSelect = { miniPlayerTransition = it },
                valueText = { it.displayName }
            )

            AnimatedVisibility(visible = miniPlayerTransition == PlayerPreferences.MiniPlayerTransition.Reveal) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    SwitchSettingsEntry(
                        title = "Blur while revealing",
                        text = "The player starts blurred and sharpens as it opens; uses a static player blur when optimised blur is on",
                        isChecked = miniPlayerRevealBlur,
                        onCheckedChange = { miniPlayerRevealBlur = it }
                    )

                    AnimatedVisibility(visible = miniPlayerRevealBlur) {
                        var radiusSlider by remember(miniPlayerRevealBlurRadius) {
                            mutableFloatStateOf(miniPlayerRevealBlurRadius)
                        }
                        SliderSettingsEntry(
                            title = "Reveal blur strength",
                            text = "Adjust how strong the blur is while revealing the player",
                            state = radiusSlider,
                            onSlide = { radiusSlider = it },
                            onSlideComplete = { miniPlayerRevealBlurRadius = radiusSlider },
                            toDisplay = { "${it.roundToInt()} px" },
                            range = 10f..80f,
                            defaultValue = 36f
                        )
                    }
                }
            }

            SwitchSettingsEntry(
                title = "Floating miniplayer",
                text = "Rounded pill that floats above the navigation; turn off for the classic full-width bar",
                isChecked = floatingMiniPlayer,
                onCheckedChange = { floatingMiniPlayer = it }
            )

            AnimatedVisibility(visible = floatingMiniPlayer) {
                val matchesScreenCorners = miniPlayerMatchScreenCorners
                val adaptedScreenCornerDp = when {
                    playerCornerRadius >= 0f -> playerCornerRadius
                    deviceCornerRadiusDp != null -> deviceCornerRadiusDp
                    else -> null
                }
                val adaptedMiniRadiusDp = adaptedScreenCornerDp?.let { sr ->
                    (sr - (sr * 0.32f).coerceIn(8f, 14f)).coerceIn(12f, 32f)
                }
                val effectiveMiniRadius = app.vitune.android.ui.screens.player.rememberFloatingPlayerCornerRadius().value
                var cornerSlider by remember(miniPlayerCornerRadius, matchesScreenCorners, effectiveMiniRadius) {
                    mutableFloatStateOf(if (matchesScreenCorners) effectiveMiniRadius else miniPlayerCornerRadius.toFloat())
                }
                val showReset = matchesScreenCorners || miniPlayerCornerRadius != 32
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    SliderSettingsEntry(
                        title = stringResource(R.string.mini_player_corner_radius),
                        text = if (matchesScreenCorners) {
                            "Adapted from screen corners (updates automatically). Drag to set a custom radius."
                        } else {
                            stringResource(R.string.mini_player_corner_radius_description)
                        },
                        state = cornerSlider,
                        onSlide = { cornerSlider = it },
                        onSlideComplete = {
                            miniPlayerCornerRadius = cornerSlider.roundToInt()
                            miniPlayerMatchScreenCorners = false
                        },
                        toDisplay = { "${it.roundToInt()} dp" },
                        range = 0f..32f,
                        steps = 31,
                        showTicks = false,
                        trailingContent = if (showReset) {
                            {
                                val colorPalette = LocalAppearance.current.colorPalette
                                IconButton(
                                    icon = R.drawable.restart_alt,
                                    color = colorPalette.text,
                                    onClick = {
                                        miniPlayerCornerRadius = 32
                                        miniPlayerMatchScreenCorners = false
                                    },
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        } else null
                    )

                    AnimatedVisibility(visible = !matchesScreenCorners && adaptedMiniRadiusDp != null) {
                        val targetDp = adaptedMiniRadiusDp?.let { kotlin.math.round(it).toInt() } ?: 32
                        SettingsEntry(
                            title = "Adapt to screen corners",
                            text = "Use $targetDp dp adapted from your screen corner radius and update automatically",
                            onClick = {
                                miniPlayerMatchScreenCorners = true
                            }
                        )
                    }
                }
            }

            SwitchSettingsEntry(
                title = "Miniplayer bounce",
                text = "Settle into the bar with a small bounce",
                isChecked = miniPlayerBounce,
                onCheckedChange = { miniPlayerBounce = it }
            )

            AnimatedVisibility(visible = miniPlayerBounce) {
                var intensitySlider by remember(miniPlayerBounceIntensity) {
                    mutableFloatStateOf(miniPlayerBounceIntensity)
                }
                SliderSettingsEntry(
                    title = "Bounce intensity",
                    text = "Adjust how strong the miniplayer impact bounce feels",
                    state = intensitySlider,
                    onSlide = { intensitySlider = it },
                    onSlideComplete = { miniPlayerBounceIntensity = intensitySlider },
                    // 100% is what used to be 200%: the strength that feels natural.
                    toDisplay = { "${(it * 50).roundToInt()}%" },
                    range = 0.5f..4.0f,
                    steps = 6,
                    showTicks = true,
                    defaultValue = 2f
                )
            }

            SwitchSettingsEntry(
                title = stringResource(R.string.previous_button_while_collapsed),
                text = stringResource(R.string.previous_button_while_collapsed_description),
                isChecked = isShowingPrevButtonCollapsed,
                onCheckedChange = { isShowingPrevButtonCollapsed = it }
            )

            SwitchSettingsEntry(
                title = stringResource(R.string.swipe_horizontally_to_close),
                text = stringResource(R.string.swipe_horizontally_to_close_description),
                isChecked = horizontalSwipeToClose,
                onCheckedChange = { horizontalSwipeToClose = it }
            )

            SwitchSettingsEntry(
                title = "Swipe miniplayer to skip",
                text = if (horizontalSwipeToClose) {
                    "Disabled while swipe horizontally to close is turned on"
                } else {
                    "Swipe left or right on the miniplayer to switch songs"
                },
                isChecked = miniPlayerSwipeToSkip && !horizontalSwipeToClose,
                isEnabled = !horizontalSwipeToClose,
                onCheckedChange = { miniPlayerSwipeToSkip = it }
            )
        }

        SettingsGroup(title = stringResource(R.string.queue)) {
            SwitchSettingsEntry(
                title = "Queue swipe-up indicator",
                text = "Show a handle on the bottom bar that hints at the queue",
                isChecked = showQueueSwipeIndicator,
                onCheckedChange = { showQueueSwipeIndicator = it }
            )

            SwitchSettingsEntry(
                title = stringResource(R.string.swipe_to_remove_item),
                text = stringResource(R.string.swipe_to_remove_item_description),
                isChecked = horizontalSwipeToRemoveItem,
                onCheckedChange = { horizontalSwipeToRemoveItem = it }
            )
        }

        SettingsGroup(title = stringResource(R.string.opening_and_animation)) {
            SwitchSettingsEntry(
                title = stringResource(R.string.auto_open_player),
                text = stringResource(R.string.auto_open_player_description),
                isChecked = AppearancePreferences.openPlayer,
                onCheckedChange = { AppearancePreferences.openPlayer = it }
            )

            SwitchSettingsEntry(
                title = stringResource(R.string.cover_animations),
                text = stringResource(R.string.cover_animations_description),
                isChecked = coverMorphTransitions,
                onCheckedChange = { coverMorphTransitions = it }
            )

            SwitchSettingsEntry(
                title = "Zoom cover on play/pause",
                text = "Zoom in when playing and out when paused, buffering, or seeking; turn off to keep covers full size in the player and miniplayer",
                isChecked = coverPauseShrink,
                onCheckedChange = { coverPauseShrink = it }
            )

            SwitchSettingsEntry(
                title = stringResource(R.string.pip),
                text = stringResource(R.string.pip_description),
                isChecked = AppearancePreferences.autoPip,
                onCheckedChange = { AppearancePreferences.autoPip = it }
            )
        }

        SettingsGroup(title = stringResource(R.string.screen_and_system_bars)) {
            EnumValueSelectorSettingsEntry(
                title = stringResource(R.string.system_bars_apply_in),
                selectedValue = systemBarsScope,
                onValueSelect = { systemBarsScope = it },
                valueText = { it.displayName }
            )

            SwitchSettingsEntry(
                title = stringResource(R.string.hide_status_bar),
                text = stringResource(R.string.hide_status_bar_description),
                isChecked = hideStatusBar,
                onCheckedChange = { hideStatusBar = it }
            )

            SwitchSettingsEntry(
                title = stringResource(R.string.hide_navigation_bar),
                text = stringResource(R.string.hide_navigation_bar_description),
                isChecked = hideNavigationBar,
                onCheckedChange = { hideNavigationBar = it }
            )

            SwitchSettingsEntry(
                title = stringResource(R.string.keep_screen_awake),
                text = stringResource(R.string.keep_screen_awake_description),
                isChecked = lyricsKeepScreenAwake,
                onCheckedChange = { lyricsKeepScreenAwake = it }
            )
        }
    }
}

@Composable
private fun CanvasSourceEntry(
    source: CanvasSource,
    position: Int,
    isFirst: Boolean,
    isLast: Boolean
) {
    val colorPalette = LocalAppearance.current.colorPalette
    val enabled = PlayerPreferences.isCanvasSourceEnabled(source)
    val interactionSource = remember { MutableInteractionSource() }

    SettingsEntry(
        title = source.displayName,
        text = "${source.hint} · Priority $position",
        onClick = { PlayerPreferences.setCanvasSourceEnabled(source, !enabled) },
        interactionSource = interactionSource
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                icon = R.drawable.ms_chevron_up,
                color = if (isFirst) colorPalette.textDisabled else colorPalette.text,
                onClick = { if (!isFirst) PlayerPreferences.moveCanvasSource(source, -1) },
                modifier = Modifier.size(28.dp)
            )
            IconButton(
                icon = R.drawable.ms_chevron_down,
                color = if (isLast) colorPalette.textDisabled else colorPalette.text,
                onClick = { if (!isLast) PlayerPreferences.moveCanvasSource(source, 1) },
                modifier = Modifier.size(28.dp)
            )
            Switch(isChecked = enabled)
        }
    }
}
