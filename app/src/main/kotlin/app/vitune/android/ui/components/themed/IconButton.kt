package app.vitune.android.ui.components.themed

import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import app.vitune.android.utils.longPressHaptic
import androidx.annotation.DrawableRes
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.Indication
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import app.vitune.android.utils.getAppIcon
import app.vitune.core.ui.LocalAppearance

@Composable
fun HeaderIconButton(
    onClick: () -> Unit,
    @DrawableRes icon: Int,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    indication: Indication? = ripple(bounded = false)
) {
    val (colorPalette) = LocalAppearance.current
    val isExpressive = app.vitune.android.ui.theme.LocalIsExpressiveCards.current

    if (isExpressive) {
        androidx.compose.material3.FilledTonalIconButton(
            onClick = onClick,
            colors = androidx.compose.material3.IconButtonDefaults.filledTonalIconButtonColors(
                containerColor = if (enabled) colorPalette.accent.copy(alpha = 0.18f) else colorPalette.background1,
                contentColor = if (enabled) colorPalette.accent else colorPalette.textSecondary
            ),
            modifier = modifier.size(34.dp)
        ) {
            Image(
                painter = painterResource(getAppIcon(icon)),
                contentDescription = null,
                colorFilter = ColorFilter.tint(if (enabled) colorPalette.accent else colorPalette.textSecondary),
                modifier = Modifier.size(18.dp)
            )
        }
        return
    }

    HeaderIconButton(
        onClick = onClick,
        icon = icon,
        modifier = modifier,
        indication = indication,
        enabled = true,
        color = if (enabled) colorPalette.text else colorPalette.textDisabled
    )
}

@Composable
fun HeaderIconButton(
    onClick: () -> Unit,
    @DrawableRes icon: Int,
    color: Color,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    indication: Indication? = ripple(bounded = false)
) {
    val (colorPalette) = LocalAppearance.current
    val isExpressive = app.vitune.android.ui.theme.LocalIsExpressiveCards.current

    if (isExpressive) {
        androidx.compose.material3.FilledTonalIconButton(
            onClick = onClick,
            enabled = enabled,
            colors = androidx.compose.material3.IconButtonDefaults.filledTonalIconButtonColors(
                containerColor = colorPalette.background1,
                contentColor = color
            ),
            modifier = modifier.size(34.dp)
        ) {
            Image(
                painter = painterResource(getAppIcon(icon)),
                contentDescription = null,
                colorFilter = ColorFilter.tint(color),
                modifier = Modifier.size(18.dp)
            )
        }
        return
    }

    IconButton(
        icon = icon,
        color = color,
        onClick = onClick,
        enabled = enabled,
        indication = indication,
        modifier = modifier
            .padding(all = 4.dp)
            .size(18.dp)
    )
}

@Composable
fun IconButton(
    onClick: () -> Unit,
    @DrawableRes icon: Int,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    indication: Indication? = ripple(bounded = false)
) {
    val (colorPalette) = LocalAppearance.current

    IconButton(
        onClick = onClick,
        icon = icon,
        modifier = modifier,
        indication = indication,
        enabled = true,
        color = if (enabled) colorPalette.text else colorPalette.textDisabled
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun IconButton(
    onClick: () -> Unit,
    @DrawableRes icon: Int,
    color: Color,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    indication: Indication? = ripple(bounded = false),
    onLongClick: (() -> Unit)? = null
) {
    val view = androidx.compose.ui.platform.LocalView.current
    Image(
    painter = painterResource(getAppIcon(icon)),
    contentDescription = null,
    colorFilter = ColorFilter.tint(color),
    modifier = Modifier
        .combinedClickable(
            indication = indication,
            interactionSource = remember { MutableInteractionSource() },
            enabled = enabled,
            onClick = {
                onClick()
            },
            onLongClick = onLongClick?.let { long ->
                {
                    view.longPressHaptic()
                    long()
                }
            }
        )
        .then(modifier)
    )
}
