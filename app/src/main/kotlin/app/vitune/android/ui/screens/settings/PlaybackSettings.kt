package app.vitune.android.ui.screens.settings

import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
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
import app.vitune.android.ui.components.themed.SecondaryTextButton
import app.vitune.android.ui.screens.Route
import app.vitune.android.utils.rememberEqualizerLauncher
import app.vitune.core.data.enums.AudioQuality
import app.vitune.core.ui.utils.isAtLeastAndroid6
import kotlin.math.roundToInt

@OptIn(UnstableApi::class)
@Route
@Composable
fun PlaybackSettings() = with(PlayerPreferences) {
    val binder = LocalPlayerServiceBinder.current
    val launchEqualizer by rememberEqualizerLauncher(audioSessionId = { binder?.player?.audioSessionId })
    var changed by rememberSaveable { mutableStateOf(false) }

    SettingsCategoryScreen(title = stringResource(R.string.playback)) {
        SettingsGroup(title = stringResource(R.string.queue_and_session)) {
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
                onCheckedChange = { resumePlaybackWhenDeviceConnected = it }
            )

            SwitchSettingsEntry(
                title = stringResource(R.string.stop_when_closed),
                text = stringResource(R.string.stop_when_closed_description),
                isChecked = stopWhenClosed,
                onCheckedChange = { stopWhenClosed = it }
            )
        }

        SettingsGroup(title = stringResource(R.string.behaviour)) {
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
                title = stringResource(R.string.sponsor_block),
                text = stringResource(R.string.sponsor_block_description),
                isChecked = sponsorBlockEnabled,
                onCheckedChange = { sponsorBlockEnabled = it }
            )
        }

        SettingsGroup(title = stringResource(R.string.silence_and_crossfade)) {
            SwitchSettingsEntry(
                title = stringResource(R.string.skip_silence),
                text = stringResource(R.string.skip_silence_description),
                isChecked = skipSilence,
                onCheckedChange = { skipSilence = it }
            )

            AnimatedVisibility(visible = skipSilence) {
                val initialValue = minimumSilence.toFloat() / 1000L
                var newValue by remember(minimumSilence) { mutableFloatStateOf(initialValue) }

                SliderSettingsEntry(
                    title = stringResource(R.string.minimum_silence_length),
                    text = stringResource(R.string.minimum_silence_length_description),
                    state = newValue,
                    onSlide = { newValue = it },
                    onSlideComplete = {
                        minimumSilence = newValue.roundToInt().toLong() * 1000L
                        changed = true
                    },
                    toDisplay = { stringResource(R.string.format_ms, it.roundToInt()) },
                    range = 1f..2000f,
                    defaultValue = 2000f
                )
            }

            SwitchSettingsEntry(
                title = stringResource(R.string.crossfade),
                text = stringResource(R.string.crossfade_description),
                isChecked = crossfadeEnabled,
                onCheckedChange = { crossfadeEnabled = it }
            )

            AnimatedVisibility(visible = crossfadeEnabled) {
                var durationSlider by remember(crossfadeDuration) { mutableFloatStateOf(crossfadeDuration) }
                androidx.compose.foundation.layout.Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    SliderSettingsEntry(
                        title = stringResource(R.string.crossfade_duration),
                        text = stringResource(R.string.crossfade_duration_description),
                        state = durationSlider,
                        onSlide = { durationSlider = it },
                        onSlideComplete = { crossfadeDuration = durationSlider.roundToInt().toFloat() },
                        toDisplay = { "${it.roundToInt()}s" },
                        range = 1f..15f,
                        steps = 13,
                        showTicks = true,
                        defaultValue = 5f
                    )

                    SwitchSettingsEntry(
                        title = stringResource(R.string.crossfade_gapless),
                        text = stringResource(R.string.crossfade_gapless_description),
                        isChecked = crossfadeGapless,
                        onCheckedChange = { crossfadeGapless = it }
                    )
                }
            }
        }

        SettingsGroup(
            title = stringResource(R.string.audio_and_effects),
            headerContent = {
                AnimatedVisibility(visible = changed) {
                    RestartPlayerSettingsEntry(
                        onRestart = { changed = false }
                    )
                }
            }
        ) {

            EnumValueSelectorSettingsEntry(
                title = stringResource(R.string.audio_quality),
                selectedValue = audioQuality,
                onValueSelect = { audioQuality = it },
                valueText = {
                    when (it) {
                        AudioQuality.AUTO -> stringResource(R.string.audio_quality_auto)
                        AudioQuality.HIGH -> stringResource(R.string.audio_quality_high)
                        AudioQuality.LOW -> stringResource(R.string.audio_quality_low)
                    }
                }
            )

            SwitchSettingsEntry(
                title = stringResource(R.string.loudness_normalization),
                text = stringResource(R.string.loudness_normalization_description),
                isChecked = volumeNormalization,
                onCheckedChange = { volumeNormalization = it }
            )

            AnimatedVisibility(visible = volumeNormalization) {
                var newGain by remember(volumeNormalizationBaseGain) {
                    mutableFloatStateOf(volumeNormalizationBaseGain)
                }

                SliderSettingsEntry(
                    title = stringResource(R.string.loudness_base_gain),
                    text = stringResource(R.string.loudness_base_gain_description),
                    state = newGain,
                    onSlide = { newGain = it },
                    onSlideComplete = { volumeNormalizationBaseGain = newGain },
                    toDisplay = { stringResource(R.string.format_db, "%.1f".format(java.util.Locale.US, it)) },
                    range = -20f..20f,
                    steps = 79,
                    showTicks = false,
                    defaultValue = 5f
                )
            }

            SwitchSettingsEntry(
                title = stringResource(R.string.bass_boost),
                text = stringResource(R.string.bass_boost_description),
                isChecked = bassBoost,
                onCheckedChange = { bassBoost = it }
            )

            AnimatedVisibility(visible = bassBoost) {
                var newStrength by remember(bassBoostLevel) {
                    mutableFloatStateOf(bassBoostLevel.coerceIn(0, 1000) / 1000f)
                }

                SliderSettingsEntry(
                    title = stringResource(R.string.bass_boost_level),
                    text = stringResource(R.string.bass_boost_level_description),
                    state = newStrength,
                    onSlide = { newStrength = it },
                    onSlideComplete = {
                        bassBoostLevel = (newStrength * 1000f).roundToInt().coerceIn(0, 1000)
                    },
                    toDisplay = { (it * 1000f).roundToInt().toString() },
                    range = 0f..1f,
                    defaultValue = 0.5f
                )
            }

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
            binder?.restartForegroundOrStop()
            onRestart()
        },
        modifier = Modifier
            .weight(1f)
            .padding(end = 24.dp)
    )
}
