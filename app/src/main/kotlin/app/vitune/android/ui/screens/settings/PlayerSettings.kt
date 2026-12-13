package app.vitune.android.ui.screens.settings

import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Alignment
import app.vitune.android.ui.components.themed.IconButton
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.media3.common.util.UnstableApi
import app.vitune.android.LocalPlayerServiceBinder
import app.vitune.android.R
import app.vitune.android.preferences.PlayerPreferences
import app.vitune.android.service.PlayerService
import app.vitune.android.canvas.CanvasSource
import app.vitune.android.ui.components.themed.SecondaryTextButton
import app.vitune.android.ui.components.themed.Switch
import app.vitune.core.ui.LocalAppearance
import app.vitune.android.ui.screens.Route
import app.vitune.android.ui.theme.LocalIsExpressiveTheme
import app.vitune.android.utils.rememberEqualizerLauncher
import app.vitune.core.ui.utils.isAtLeastAndroid6

@OptIn(UnstableApi::class)
@Route
@Composable
fun PlayerSettings() = with(PlayerPreferences) {
    val binder = LocalPlayerServiceBinder.current
    val launchEqualizer by rememberEqualizerLauncher(audioSessionId = { binder?.player?.audioSessionId })
    var changed by rememberSaveable { mutableStateOf(false) }

    SettingsCategoryScreen(title = stringResource(R.string.player)) {
        SettingsGroup(title = stringResource(R.string.player)) {
            SwitchSettingsEntry(
                title = stringResource(R.string.persistent_queue),
                text = stringResource(R.string.persistent_queue_description),
                isChecked = persistentQueue,
                onCheckedChange = { persistentQueue = it }
            )

            if (isAtLeastAndroid6) SwitchSettingsEntry(
                title = stringResource(R.string.resume_playback),
                text = stringResource(R.string.resume_playback_description),
                isChecked = resumePlaybackWhenDeviceConnected,
                onCheckedChange = {
                    resumePlaybackWhenDeviceConnected = it
                }
            )

            SwitchSettingsEntry(
                title = stringResource(R.string.stop_when_closed),
                text = stringResource(R.string.stop_when_closed_description),
                isChecked = stopWhenClosed,
                onCheckedChange = { stopWhenClosed = it }
            )

            SwitchSettingsEntry(
                title = stringResource(R.string.pause_minimum_volume),
                text = stringResource(R.string.pause_minimum_volume_description),
                isChecked = stopOnMinimumVolume,
                onCheckedChange = { stopOnMinimumVolume = it }
            )

            SwitchSettingsEntry(
                title = stringResource(R.string.skip_on_error),
                text = stringResource(R.string.skip_on_error_description),
                isChecked = skipOnError,
                onCheckedChange = { skipOnError = it }
            )

            SwitchSettingsEntry(
                title = "Cover morph transitions",
                text = "Morph album artwork between player, canvas, and lyrics; turn off for simple fades on low-end devices",
                isChecked = coverMorphTransitions,
                onCheckedChange = { coverMorphTransitions = it }
            )

            SwitchSettingsEntry(
                title = "Queue swipe-up indicator",
                text = "Show a drag handle on the player bottom bar to indicate swiping up for the queue",
                isChecked = showQueueSwipeIndicator,
                onCheckedChange = { showQueueSwipeIndicator = it }
            )

        }

        SettingsGroup(title = "Animated artwork") {
            SwitchSettingsEntry(
                title = "Animated artwork",
                text = "Play looping videos behind the player when a source has one for the song",
                isChecked = enableCanvas,
                onCheckedChange = { enableCanvas = it }
            )

            AnimatedVisibility(visible = enableCanvas) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    val order = canvasSourcePriority
                    order.forEachIndexed { index, source ->
                        CanvasSourceEntry(
                            source = source,
                            position = index + 1,
                            isFirst = index == 0,
                            isLast = index == order.lastIndex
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
                        text = "Pause the video when playback is paused",
                        isChecked = pauseCanvasWithSong,
                        onCheckedChange = { pauseCanvasWithSong = it }
                    )
                }
            }

            AnimatedVisibility(
                visible = canvasStyle != PlayerPreferences.CanvasStyle.Cover
            ) {
                SwitchSettingsEntry(
                    title = "Canvas style for covers",
                    text = "Use the same layout for songs that only have a cover",
                    isChecked = canvasStyleForStaticCovers,
                    onCheckedChange = { canvasStyleForStaticCovers = it }
                )
            }

            AnimatedVisibility(
                visible = enableCanvas || canvasStyle == PlayerPreferences.CanvasStyle.FullscreenArtwork
            ) {
                SwitchSettingsEntry(
                    title = "Status bar gradient",
                    text = "Darken the top edge so the status bar stays readable",
                    isChecked = showStatusBarGradient,
                    onCheckedChange = { showStatusBarGradient = it }
                )
            }

            AnimatedVisibility(visible = enableCanvas) {
                SwitchSettingsEntry(
                    title = "Live canvas bleed blur",
                    text = "Sample and crossfade multiple blurred frames from the canvas instead of only the first frame",
                    isChecked = liveCanvasBleed,
                    onCheckedChange = { liveCanvasBleed = it }
                )
            }
        }

        SettingsGroup(title = "System bars") {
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

        SettingsGroup(title = "Miniplayer") {
            EnumValueSelectorSettingsEntry(
                title = "Miniplayer transition",
                selectedValue = miniPlayerTransition,
                onValueSelect = { miniPlayerTransition = it },
                valueText = { it.displayName }
            )

            AnimatedVisibility(visible = miniPlayerTransition == PlayerPreferences.MiniPlayerTransition.Reveal) {
                Column {
                    SwitchSettingsEntry(
                        title = "Blur while revealing",
                        text = "The player starts blurred and sharpens as it opens; uses a static player blur when optimised blur is on",
                        isChecked = miniPlayerRevealBlur,
                        onCheckedChange = { miniPlayerRevealBlur = it }
                    )

                    AnimatedVisibility(visible = miniPlayerRevealBlur) {
                        SliderSettingsEntry(
                            title = "Reveal blur strength",
                            text = "Adjust how strong the blur is while revealing the player",
                            state = miniPlayerRevealBlurRadius,
                            onSlide = { miniPlayerRevealBlurRadius = it },
                            onSlideComplete = { },
                            toDisplay = { "${it.toInt()} px" },
                            range = 10f..80f
                        )
                    }
                }
            }

            SwitchSettingsEntry(
                title = "Floating miniplayer",
                text = "Use the rounded floating pill miniplayer; turn off to revert to the classic full-width bar",
                isChecked = floatingMiniPlayer,
                onCheckedChange = { floatingMiniPlayer = it }
            )

            AnimatedVisibility(visible = floatingMiniPlayer) {
                var radiusSlider by remember(PlayerPreferences.miniPlayerCornerRadius) {
                    mutableFloatStateOf(PlayerPreferences.miniPlayerCornerRadius.toFloat())
                }
                SliderSettingsEntry(
                    title = stringResource(R.string.mini_player_corner_radius),
                    text = stringResource(R.string.mini_player_corner_radius_description),
                    state = radiusSlider,
                    onSlide = { radiusSlider = it },
                    onSlideComplete = { PlayerPreferences.miniPlayerCornerRadius = radiusSlider.toInt().coerceIn(0, 32) },
                    toDisplay = { "${it.toInt()} dp" },
                    range = 0f..32f,
                    steps = 31,
                    showTicks = false
                )
            }

            SwitchSettingsEntry(
                title = "Miniplayer bounce",
                text = "Bounce gently when the player settles into the miniplayer",
                isChecked = miniPlayerBounce,
                onCheckedChange = { miniPlayerBounce = it }
            )

            AnimatedVisibility(visible = miniPlayerBounce) {
                var bounceSlider by remember(PlayerPreferences.miniPlayerBounceIntensity) {
                    mutableFloatStateOf(PlayerPreferences.miniPlayerBounceIntensity)
                }
                SliderSettingsEntry(
                    title = "Bounce intensity",
                    text = "Adjust how strong the miniplayer impact bounce feels",
                    state = bounceSlider,
                    onSlide = { bounceSlider = it },
                    onSlideComplete = {
                        PlayerPreferences.miniPlayerBounceIntensity = bounceSlider.coerceIn(0.25f, 2f)
                    },
                    toDisplay = { "${(it * 100).toInt()}%" },
                    range = 0.25f..2.0f,
                    steps = 6,
                    showTicks = true
                )
            }
        }

        SettingsGroup(title = stringResource(R.string.player_bottom_bar_buttons)) {
            var showBottomBarEditor by rememberSaveable { mutableStateOf(false) }

            SettingsEntry(
                title = stringResource(R.string.player_bottom_bar_buttons),
                text = stringResource(R.string.player_bottom_bar_buttons_description),
                onClick = { showBottomBarEditor = true }
            )

            if (showBottomBarEditor) {
                BottomBarButtonsEditorDialog(onDismiss = { showBottomBarEditor = false })
            }
        }

        SettingsGroup(title = stringResource(R.string.audio)) {
            AnimatedVisibility(visible = changed) {
                RestartPlayerSettingsEntry(
                    onRestart = { changed = false }
                )
            }

            SwitchSettingsEntry(
                title = stringResource(R.string.skip_silence),
                text = stringResource(R.string.skip_silence_description),
                isChecked = skipSilence,
                onCheckedChange = {
                    skipSilence = it
                }
            )

            AnimatedVisibility(visible = skipSilence) {
                val initialValue by remember { derivedStateOf { minimumSilence.toFloat() / 1000L } }
                var newValue by remember(initialValue) { mutableFloatStateOf(initialValue) }

                Column {
                    SliderSettingsEntry(
                        title = stringResource(R.string.minimum_silence_length),
                        text = stringResource(R.string.minimum_silence_length_description),
                        state = newValue,
                        onSlide = { newValue = it },
                        onSlideComplete = {
                            minimumSilence = newValue.toLong() * 1000L
                            changed = true
                        },
                        toDisplay = { stringResource(R.string.format_ms, it.toLong()) },
                        range = 1f..2000f
                    )
                }
            }

            SwitchSettingsEntry(
                title = stringResource(R.string.loudness_normalization),
                text = stringResource(R.string.loudness_normalization_description),
                isChecked = volumeNormalization,
                onCheckedChange = { volumeNormalization = it }
            )

            AnimatedVisibility(visible = volumeNormalization) {
                var newValue by remember(volumeNormalizationBaseGain) {
                    mutableFloatStateOf(volumeNormalizationBaseGain)
                }

                SliderSettingsEntry(
                    title = stringResource(R.string.loudness_base_gain),
                    text = stringResource(R.string.loudness_base_gain_description),
                    state = newValue,
                    onSlide = { newValue = it },
                    onSlideComplete = { volumeNormalizationBaseGain = newValue },
                    toDisplay = { stringResource(R.string.format_db, "%.1f".format(it)) },
                    range = -20f..20f,
                    steps = 79,
                    showTicks = false
                )
            }

            SwitchSettingsEntry(
                title = stringResource(R.string.crossfade),
                text = stringResource(R.string.crossfade_description),
                isChecked = crossfadeEnabled,
                onCheckedChange = { crossfadeEnabled = it }
            )

            AnimatedVisibility(visible = crossfadeEnabled) {
                Column {
                    var newValue by remember(crossfadeDuration) {
                        mutableFloatStateOf(crossfadeDuration)
                    }

                    SliderSettingsEntry(
                        title = stringResource(R.string.crossfade_duration),
                        text = stringResource(R.string.crossfade_duration_description),
                        state = newValue,
                        onSlide = { newValue = it },
                        onSlideComplete = { crossfadeDuration = newValue },
                        toDisplay = { "${it.toInt()}s" },
                        range = 1f..15f,
                        steps = 13,
                        showTicks = true
                    )

                    SwitchSettingsEntry(
                        title = stringResource(R.string.crossfade_gapless),
                        text = stringResource(R.string.crossfade_gapless_description),
                        isChecked = crossfadeGapless,
                        onCheckedChange = { crossfadeGapless = it }
                    )
                }
            }

            SwitchSettingsEntry(
                title = stringResource(R.string.bass_boost),
                text = stringResource(R.string.bass_boost_description),
                isChecked = bassBoost,
                onCheckedChange = { bassBoost = it }
            )

            AnimatedVisibility(visible = bassBoost) {
                var newValue by remember(bassBoostLevel) { mutableFloatStateOf(bassBoostLevel.toFloat()) }

                SliderSettingsEntry(
                    title = stringResource(R.string.bass_boost_level),
                    text = stringResource(R.string.bass_boost_level_description),
                    state = newValue,
                    onSlide = { newValue = it },
                    onSlideComplete = { bassBoostLevel = newValue.toInt() },
                    toDisplay = { (it * 1000f).toInt().toString() },
                    range = 0f..1f
                )
            }

            SwitchSettingsEntry(
                title = stringResource(R.string.sponsor_block),
                text = stringResource(R.string.sponsor_block_description),
                isChecked = sponsorBlockEnabled,
                onCheckedChange = {
                    sponsorBlockEnabled = it
                }
            )

            EnumValueSelectorSettingsEntry(
                title = stringResource(R.string.reverb),
                selectedValue = reverb,
                onValueSelect = { reverb = it },
                valueText = { it.displayName() }
            )

            SwitchSettingsEntry(
                title = stringResource(R.string.audio_focus),
                text = stringResource(R.string.audio_focus_description),
                isChecked = handleAudioFocus,
                onCheckedChange = {
                    handleAudioFocus = it
                    changed = true
                }
            )

            SettingsEntry(
                title = stringResource(R.string.equalizer),
                text = stringResource(R.string.equalizer_description),
                onClick = launchEqualizer
            )
        }
    }
}

@Composable
fun RestartPlayerSettingsEntry(
    onRestart: () -> Unit,
    modifier: Modifier = Modifier,
    binder: PlayerService.Binder? = LocalPlayerServiceBinder.current
) = Row(
    horizontalArrangement = Arrangement.spacedBy(4.dp),
    modifier = modifier
) {
    SettingsDescription(
        text = stringResource(R.string.minimum_silence_length_warning),
        important = true,
        modifier = Modifier.weight(2f)
    )
    SecondaryTextButton(
        text = stringResource(R.string.restart_service),
        onClick = {
            binder?.restartForegroundOrStop()?.let { onRestart() }
        },
        modifier = Modifier
            .weight(1f)
            .padding(end = 24.dp)
    )
}

@Composable
private fun CanvasSourceEntry(
    source: CanvasSource,
    position: Int,
    isFirst: Boolean,
    isLast: Boolean
) {
    val (colorPalette, _) = LocalAppearance.current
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
            Switch(isChecked = enabled, interactionSource = interactionSource)
        }
    }
}
