package app.vitune.android.ui.components.themed

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MotionScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.vitune.android.ui.theme.LocalIsExpressiveCards
import app.vitune.android.utils.center
import app.vitune.android.utils.color
import app.vitune.android.utils.disabled
import app.vitune.android.utils.medium
import app.vitune.core.ui.LocalAppearance
import app.vitune.core.ui.surface
import app.vitune.core.ui.utils.roundedShape

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun SecondaryTextButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    alternative: Boolean = false
) {
    val (colorPalette, typography) = LocalAppearance.current

    if (LocalIsExpressiveCards.current) {
        val motion = remember { MotionScheme.expressive() }
        val colorSpec = remember(motion) { motion.fastEffectsSpec<Color>() }
        val radiusSpec = remember(motion) { motion.fastSpatialSpec<Dp>() }
        val interactionSource = remember { MutableInteractionSource() }
        val isPressed by interactionSource.collectIsPressedAsState()
        val cornerRadius by animateDpAsState(
            targetValue = if (isPressed && enabled) 8.dp else 24.dp,
            animationSpec = radiusSpec,
            label = "secondaryBtnRadius"
        )
        val containerColor by animateColorAsState(
            targetValue = when {
                !enabled -> colorPalette.background1.copy(alpha = 0.6f)
                alternative -> colorPalette.background1
                else -> colorPalette.accent.copy(alpha = 0.18f)
            },
            animationSpec = colorSpec,
            label = "secondaryBtnContainer"
        )
        val contentColor by animateColorAsState(
            targetValue = when {
                !enabled -> colorPalette.textDisabled
                alternative -> colorPalette.text
                else -> colorPalette.accent
            },
            animationSpec = colorSpec,
            label = "secondaryBtnContent"
        )

        FilledTonalButton(
            onClick = onClick,
            enabled = enabled,
            interactionSource = interactionSource,
            shape = RoundedCornerShape(cornerRadius),
            colors = ButtonDefaults.filledTonalButtonColors(
                containerColor = containerColor,
                contentColor = contentColor,
                disabledContainerColor = containerColor,
                disabledContentColor = contentColor
            ),
            modifier = modifier
        ) {
            BasicText(
                text = text,
                style = typography.xxs.medium.center.color(contentColor)
            )
        }
        return
    }

    BasicText(
        text = text,
        style = typography.xxs.medium.center.let { if (enabled) it else it.disabled },
        modifier = modifier
            .clip(16.dp.roundedShape)
            .clickable(enabled = enabled, onClick = onClick)
            .background(if (alternative) colorPalette.background0 else colorPalette.surface)
            .padding(all = 8.dp)
            .padding(horizontal = 8.dp)
    )
}
