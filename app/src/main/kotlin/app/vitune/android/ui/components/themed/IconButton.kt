package app.vitune.android.ui.components.themed

import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import app.vitune.android.utils.longPressHaptic
import androidx.annotation.DrawableRes
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.Indication
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import app.vitune.android.utils.getAppIcon
import app.vitune.core.ui.LocalAppearance

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun segmentedHeaderIconShape(
    index: Int,
    count: Int,
    checked: Boolean = false
): Shape {
    if (!app.vitune.android.ui.theme.LocalIsExpressiveCards.current || count <= 1) {
        return CircleShape
    }
    val shapes = when (index) {
        0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
        count - 1 -> ButtonGroupDefaults.connectedTrailingButtonShapes()
        else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
    }
    return if (checked) shapes.checkedShape else shapes.shape
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun HeaderIconButtonGroup(
    modifier: Modifier = Modifier,
    content: @Composable RowScope.() -> Unit
) {
    val isExpressive = app.vitune.android.ui.theme.LocalIsExpressiveCards.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(
            if (isExpressive) ButtonGroupDefaults.ConnectedSpaceBetween else 8.dp
        ),
        modifier = modifier,
        content = content
    )
}

@Composable
fun HeaderIconButton(
    onClick: () -> Unit,
    @DrawableRes icon: Int,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    indication: Indication? = ripple(bounded = false),
    shape: Shape = CircleShape,
    iconModifier: Modifier = Modifier
) {
    val (colorPalette) = LocalAppearance.current
    val isExpressive = app.vitune.android.ui.theme.LocalIsExpressiveCards.current

    if (isExpressive) {
        val containerColor = if (enabled) colorPalette.accent else colorPalette.background1
        val contentColor = if (enabled) colorPalette.onAccent else colorPalette.textSecondary
        androidx.compose.material3.FilledTonalIconButton(
            onClick = onClick,
            shape = shape,
            colors = androidx.compose.material3.IconButtonDefaults.filledTonalIconButtonColors(
                containerColor = containerColor,
                contentColor = contentColor
            ),
            modifier = modifier.size(34.dp)
        ) {
            Image(
                painter = painterResource(getAppIcon(icon)),
                contentDescription = null,
                colorFilter = ColorFilter.tint(contentColor),
                modifier = Modifier
                    .size(18.dp)
                    .then(iconModifier)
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
        color = if (enabled) colorPalette.text else colorPalette.textDisabled,
        shape = shape,
        iconModifier = iconModifier
    )
}

@Composable
fun HeaderIconButton(
    onClick: () -> Unit,
    @DrawableRes icon: Int,
    color: Color,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    indication: Indication? = ripple(bounded = false),
    shape: Shape = CircleShape,
    active: Boolean = false,
    iconModifier: Modifier = Modifier
) {
    val (colorPalette) = LocalAppearance.current
    val isExpressive = app.vitune.android.ui.theme.LocalIsExpressiveCards.current

    if (isExpressive) {
        val containerColor = if (active) colorPalette.accent else colorPalette.background1
        val contentColor = if (active) colorPalette.onAccent else color
        androidx.compose.material3.FilledTonalIconButton(
            onClick = onClick,
            enabled = enabled,
            shape = shape,
            colors = androidx.compose.material3.IconButtonDefaults.filledTonalIconButtonColors(
                containerColor = containerColor,
                contentColor = contentColor
            ),
            modifier = modifier.size(34.dp)
        ) {
            Image(
                painter = painterResource(getAppIcon(icon)),
                contentDescription = null,
                colorFilter = ColorFilter.tint(contentColor),
                modifier = Modifier
                    .size(18.dp)
                    .then(iconModifier)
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
            .then(iconModifier)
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
