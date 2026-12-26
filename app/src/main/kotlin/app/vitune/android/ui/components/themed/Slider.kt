package app.vitune.android.ui.components.themed

import androidx.annotation.IntRange
import androidx.compose.material3.SliderDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import app.vitune.core.ui.LocalAppearance
import app.vitune.core.ui.surface

@Composable
fun Slider(
    state: Float,
    setState: (Float) -> Unit,
    onSlideComplete: () -> Unit,
    range: ClosedFloatingPointRange<Float>,
    modifier: Modifier = Modifier,
    @IntRange(from = 0) steps: Int = 0,
    showTicks: Boolean = steps != 0,
    enabled: Boolean = true
) {
    val (colorPalette) = LocalAppearance.current
    val haptic = LocalHapticFeedback.current
    val lastHapticValue = remember { mutableFloatStateOf(state) }
    val span = (range.endInclusive - range.start).coerceAtLeast(0.0001f)
    val stepDelta = if (steps > 0) span / (steps + 1) * 0.5f else span * 0.03f

    androidx.compose.material3.Slider(
        value = state,
        enabled = enabled,
        onValueChange = { next ->
            if (kotlin.math.abs(next - lastHapticValue.floatValue) >= stepDelta ||
                (next == range.start && lastHapticValue.floatValue != range.start) ||
                (next == range.endInclusive && lastHapticValue.floatValue != range.endInclusive)
            ) {
                lastHapticValue.floatValue = next
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            }
            setState(next)
        },
        onValueChangeFinished = onSlideComplete,
        valueRange = range,
        modifier = modifier,
        steps = steps,
        colors = SliderDefaults.colors(
            thumbColor = colorPalette.accent,
            activeTrackColor = colorPalette.accent,
            inactiveTrackColor = colorPalette.surface.copy(alpha = 0.75f),
            activeTickColor = if (showTicks) colorPalette.surface else Color.Transparent,
            inactiveTickColor = if (showTicks) colorPalette.accent else Color.Transparent
        )
    )
}
