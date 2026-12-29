package app.vitune.android.ui.components.themed

import android.os.Build
import android.view.HapticFeedbackConstants
import androidx.annotation.IntRange
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.material3.SliderDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import app.vitune.core.ui.LocalAppearance
import app.vitune.core.ui.surface
import kotlin.math.roundToInt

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
    val view = LocalView.current
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val isDragged by interactionSource.collectIsDraggedAsState()
    val isEngaged = isPressed || isDragged
    var wasEngaged by remember { mutableStateOf(false) }

    val span = (range.endInclusive - range.start).coerceAtLeast(0.0001f)
    val totalSteps = if (steps > 0) steps + 1 else 50
    fun stepIndexOf(value: Float): Int =
        (((value - range.start) / span) * totalSteps).roundToInt().coerceIn(0, totalSteps)

    val lastStepIndex = remember { mutableIntStateOf(stepIndexOf(state)) }
    val lastHapticValue = remember { mutableFloatStateOf(state) }

    val tickConstant = remember(steps) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            if (steps > 0) HapticFeedbackConstants.SEGMENT_TICK
            else HapticFeedbackConstants.SEGMENT_FREQUENT_TICK
        } else {
            HapticFeedbackConstants.CLOCK_TICK
        }
    }

    LaunchedEffect(isEngaged, enabled) {
        if (enabled && isEngaged && !wasEngaged) {
            lastStepIndex.intValue = stepIndexOf(state)
            lastHapticValue.floatValue = state
            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
        }
        wasEngaged = isEngaged
    }

    androidx.compose.material3.Slider(
        value = state,
        enabled = enabled,
        interactionSource = interactionSource,
        onValueChange = { next ->
            val nextIdx = stepIndexOf(next)
            val hitEnd = (next == range.start && lastHapticValue.floatValue != range.start) ||
                (next == range.endInclusive && lastHapticValue.floatValue != range.endInclusive)
            if (nextIdx != lastStepIndex.intValue || hitEnd) {
                lastStepIndex.intValue = nextIdx
                lastHapticValue.floatValue = next
                view.performHapticFeedback(tickConstant)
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
