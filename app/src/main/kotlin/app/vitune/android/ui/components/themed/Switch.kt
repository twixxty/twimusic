package app.vitune.android.ui.components.themed

import app.vitune.android.ui.components.themed.withFabClearance
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.center
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.material3.Switch as M3Switch
import androidx.compose.material3.SwitchDefaults
import app.vitune.android.ui.theme.LocalIsExpressiveCards
import app.vitune.android.utils.drawCircle
import app.vitune.core.ui.LocalAppearance

/**
 * The interaction source of the row a switch sits in. Holding anywhere on the row makes the
 * thumb swell, not only holding the switch itself.
 */
val LocalSwitchRowInteraction = androidx.compose.runtime.compositionLocalOf<MutableInteractionSource?> { null }

@Composable
fun Switch(
    isChecked: Boolean,
    modifier: Modifier = Modifier,
    interactionSource: MutableInteractionSource? = null
) {
    val (colorPalette) = LocalAppearance.current
    val actualInteractionSource = interactionSource
        ?: LocalSwitchRowInteraction.current
        ?: remember { MutableInteractionSource() }

    if (LocalIsExpressiveCards.current) {
        // Material 3 expressive switch: the thumb swells smoothly while held, grows when checked.
        val pressed by actualInteractionSource.collectIsPressedAsState()
        val thumbSpec = spring<Dp>(dampingRatio = 0.62f, stiffness = 380f)
        val thumbSize by animateDpAsState(
            targetValue = when {
                pressed -> 28.dp
                isChecked -> 24.dp
                else -> 16.dp
            },
            animationSpec = thumbSpec,
            label = "switchThumbSize"
        )
        val thumbCenter by animateDpAsState(
            targetValue = if (isChecked) 36.dp else 16.dp,
            animationSpec = spring(dampingRatio = 0.7f, stiffness = 420f),
            label = "switchThumbCenter"
        )
        val colorSpec = spring<Color>(stiffness = 500f)
        val trackColor by animateColorAsState(
            if (isChecked) colorPalette.accent else colorPalette.background2, colorSpec, label = "switchTrack"
        )
        val borderColor by animateColorAsState(
            if (isChecked) colorPalette.accent else colorPalette.textDisabled.copy(alpha = 0.5f),
            colorSpec, label = "switchBorder"
        )
        val thumbColor by animateColorAsState(
            if (isChecked) colorPalette.onAccent else colorPalette.textDisabled, colorSpec, label = "switchThumb"
        )

        Canvas(modifier = modifier.size(width = 52.dp, height = 32.dp)) {
            val radius = CornerRadius(size.height / 2f, size.height / 2f)
            drawRoundRect(color = trackColor, cornerRadius = radius)
            val stroke = 2.dp.toPx()
            drawRoundRect(
                color = borderColor,
                topLeft = Offset(stroke / 2f, stroke / 2f),
                size = androidx.compose.ui.geometry.Size(size.width - stroke, size.height - stroke),
                cornerRadius = CornerRadius(radius.x - stroke / 2f, radius.y - stroke / 2f),
                style = Stroke(width = stroke)
            )
            drawCircle(
                color = thumbColor,
                radius = thumbSize.toPx() / 2f,
                center = Offset(thumbCenter.toPx(), size.height / 2f)
            )
        }
        return
    }

    val isPressed by actualInteractionSource.collectIsPressedAsState()
    val springDpSpec = spring<Dp>(
        dampingRatio = 0.9f,
        stiffness = 800f
    )
    val springColorSpec = spring<Color>(
        dampingRatio = 0.9f,
        stiffness = 800f
    )

    // Classic Switch (48.dp x 24.dp track)
    val targetBackgroundColor = if (isChecked) colorPalette.accent else colorPalette.background1
    val targetThumbColor = if (isChecked) colorPalette.onAccent else colorPalette.textDisabled
    val targetThumbOffset = if (isChecked) 36.dp else 12.dp
    val targetThumbRadius = if (isPressed) 11.dp else 8.dp

    val animatedBackgroundColor by animateColorAsState(targetBackgroundColor, springColorSpec, label = "classicBgColor")
    val animatedThumbColor by animateColorAsState(targetThumbColor, springColorSpec, label = "classicThumbColor")
    val animatedThumbOffset by animateDpAsState(targetThumbOffset, springDpSpec, label = "classicThumbOffset")
    val animatedThumbRadius by animateDpAsState(targetThumbRadius, springDpSpec, label = "classicThumbRadius")

    Canvas(modifier = modifier.size(width = 48.dp, height = 24.dp)) {
        drawRoundRect(
            color = animatedBackgroundColor,
            cornerRadius = CornerRadius(x = 12.dp.toPx(), y = 12.dp.toPx())
        )

        drawCircle(
            color = animatedThumbColor,
            radius = animatedThumbRadius.toPx(),
            center = size.center.copy(x = animatedThumbOffset.toPx()),
            shadow = Shadow(
                color = Color.Black.copy(alpha = if (isChecked) 0.3f else 0.08f),
                blurRadius = 4.dp.toPx(),
                offset = Offset(x = -1.dp.toPx(), y = 1.dp.toPx())
            )
        )
    }
}
