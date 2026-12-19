package app.vitune.android.ui.screens.player

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ButtonDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.vitune.android.R
import app.vitune.android.preferences.PlayerPreferences
import app.vitune.android.ui.components.themed.Switch
import app.vitune.core.ui.LocalAppearance

/** Playback speed / pitch as a real Material 3 dialog (title, supporting text, text buttons). */
@Composable
fun PlaybackSettingsDialog(
    speed: Float,
    pitch: Float,
    onSpeedChange: (Float) -> Unit,
    onPitchChange: (Float) -> Unit,
    onDismiss: () -> Unit
) {
    val (colorPalette) = LocalAppearance.current
    var linked by remember { mutableStateOf(PlayerPreferences.linkSpeedPitch) }
    val interaction = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(28.dp),
        containerColor = colorPalette.background1,
        titleContentColor = colorPalette.text,
        textContentColor = colorPalette.textSecondary,
        title = { Text(text = stringResource(R.string.playback_settings)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(interactionSource = interaction, indication = null) {
                            linked = !linked
                            PlayerPreferences.linkSpeedPitch = linked
                            if (linked) onPitchChange(speed)
                        }
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Link speed and pitch",
                            style = MaterialTheme.typography.titleMedium,
                            color = colorPalette.text
                        )
                        Text(
                            text = if (linked) "One slider moves both" else "Speed and pitch move on their own",
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                    androidx.compose.runtime.CompositionLocalProvider(
                        app.vitune.android.ui.components.themed.LocalSwitchRowInteraction provides interaction
                    ) { Switch(isChecked = linked) }
                }

                if (linked) {
                    ValueSlider(
                        label = "Speed and pitch",
                        value = speed,
                        onCommit = {
                            onSpeedChange(it)
                            onPitchChange(it)
                        }
                    )
                } else {
                    ValueSlider(
                        label = stringResource(R.string.playback_speed),
                        value = speed,
                        onCommit = onSpeedChange
                    )
                    ValueSlider(
                        label = stringResource(R.string.playback_pitch),
                        value = pitch,
                        onCommit = onPitchChange
                    )
                }
            }
        },
        dismissButton = {
            TextButton(
                onClick = {
                    onSpeedChange(1f)
                    onPitchChange(1f)
                },
                colors = ButtonDefaults.textButtonColors(contentColor = colorPalette.accent)
            ) { Text(stringResource(R.string.reset)) }
        },
        confirmButton = {
            TextButton(
                onClick = onDismiss,
                colors = ButtonDefaults.textButtonColors(contentColor = colorPalette.accent)
            ) { Text(stringResource(R.string.confirm)) }
        }
    )
}

@Composable
private fun ValueSlider(
    label: String,
    value: Float,
    onCommit: (Float) -> Unit
) {
    val (colorPalette) = LocalAppearance.current
    val state = remember(value) { mutableFloatStateOf(value) }
    var current by state

    Column(modifier = Modifier.padding(top = 8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = colorPalette.text
            )
            Text(
                text = if (current <= 0.01f) stringResource(R.string.minimum_speed_value)
                else stringResource(R.string.format_multiplier, "%.2f".format(current)),
                style = MaterialTheme.typography.labelLarge,
                color = colorPalette.accent
            )
        }
        Slider(
            value = current,
            onValueChange = { current = it },
            onValueChangeFinished = { onCommit(current) },
            valueRange = 0f..2f,
            steps = 39,
            colors = SliderDefaults.colors(
                thumbColor = colorPalette.accent,
                activeTrackColor = colorPalette.accent,
                inactiveTrackColor = colorPalette.background2,
                activeTickColor = colorPalette.onAccent,
                inactiveTickColor = colorPalette.textDisabled
            )
        )
    }
}
