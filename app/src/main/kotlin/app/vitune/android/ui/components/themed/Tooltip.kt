package app.vitune.android.ui.components.themed

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.PlainTooltip
import androidx.compose.material3.TooltipAnchorPosition
import androidx.compose.material3.TooltipBox
import androidx.compose.material3.TooltipDefaults
import androidx.compose.material3.rememberTooltipState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.vitune.android.preferences.AppearancePreferences
import app.vitune.android.utils.medium
import app.vitune.core.ui.LocalAppearance

/**
 * Theme-aware Material 3 tooltip for icon-only controls. Displays on long-press and hover
 * while preserving the app's custom color palette and typography.
 *
 * When tooltips are disabled globally, skips all tooltip state/provider allocation and
 * avoids wrapping in an extra [Box] when no [modifier] is supplied.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AccessibleTooltip(
    text: String,
    modifier: Modifier = Modifier,
    above: Boolean = true,
    enableUserInput: Boolean = true,
    content: @Composable () -> Unit
) {
    if (!AppearancePreferences.showTooltips || !enableUserInput) {
        if (modifier === Modifier) {
            content()
        } else {
            Box(
                modifier = modifier,
                propagateMinConstraints = true
            ) {
                content()
            }
        }
        return
    }

    val (colorPalette, typography) = LocalAppearance.current
    val positioning = if (above) TooltipAnchorPosition.Above else TooltipAnchorPosition.Below

    Box(
        modifier = modifier,
        propagateMinConstraints = true
    ) {
        TooltipBox(
            positionProvider = TooltipDefaults.rememberTooltipPositionProvider(
                positioning = positioning,
                spacingBetweenTooltipAndAnchor = 4.dp
            ),
            tooltip = {
                PlainTooltip(
                    containerColor = colorPalette.background2,
                    contentColor = colorPalette.text,
                    shape = RoundedCornerShape(8.dp)
                ) {
                    BasicText(
                        text = text,
                        style = typography.xxs.medium.copy(color = colorPalette.text)
                    )
                }
            },
            state = rememberTooltipState(),
            enableUserInput = true,
            content = content
        )
    }
}
