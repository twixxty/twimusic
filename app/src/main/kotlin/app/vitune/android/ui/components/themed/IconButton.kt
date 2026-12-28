package app.vitune.android.ui.components.themed

import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import app.vitune.android.utils.longPressHaptic
import androidx.annotation.DrawableRes
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.Indication
import androidx.compose.foundation.combinedClickable
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import app.vitune.android.utils.getAppIcon
import app.vitune.core.ui.LocalAppearance
import androidx.compose.foundation.layout.requiredSize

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

private class MorphingRoundedShape(
    private val topStartPx: State<Float>,
    private val topEndPx: State<Float>,
    private val bottomEndPx: State<Float>,
    private val bottomStartPx: State<Float>
) : Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density
    ): Outline {
        val maxR = minOf(size.width, size.height) * 0.5f
        val ts = topStartPx.value.coerceIn(0f, maxR)
        val te = topEndPx.value.coerceIn(0f, maxR)
        val be = bottomEndPx.value.coerceIn(0f, maxR)
        val bs = bottomStartPx.value.coerceIn(0f, maxR)
        val isRtl = layoutDirection == LayoutDirection.Rtl
        return Outline.Rounded(
            RoundRect(
                left = 0f,
                top = 0f,
                right = size.width,
                bottom = size.height,
                topLeftCornerRadius = CornerRadius(if (isRtl) te else ts),
                topRightCornerRadius = CornerRadius(if (isRtl) ts else te),
                bottomRightCornerRadius = CornerRadius(if (isRtl) bs else be),
                bottomLeftCornerRadius = CornerRadius(if (isRtl) be else bs)
            )
        )
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun rememberExpressiveHeaderIconShape(
    baseShape: Shape,
    active: Boolean,
    isPressed: Boolean
): Shape {
    val density = LocalDensity.current
    val sizePx = with(density) { 34.dp.toPx() }
    val halfPx = sizePx * 0.5f
    val pressedFullPx = with(density) { 8.dp.toPx() }
    val pressedInnerPx = with(density) { 4.dp.toPx() }
    val boxSize = Size(sizePx, sizePx)

    val cornerShape = baseShape as? CornerBasedShape
    val baseTs = cornerShape?.topStart?.toPx(boxSize, density) ?: halfPx
    val baseTe = cornerShape?.topEnd?.toPx(boxSize, density) ?: halfPx
    val baseBe = cornerShape?.bottomEnd?.toPx(boxSize, density) ?: halfPx
    val baseBs = cornerShape?.bottomStart?.toPx(boxSize, density) ?: halfPx

    fun targetCorner(base: Float): Float = when {
        active && isPressed -> pressedFullPx
        active -> halfPx
        isPressed -> if (base >= halfPx - 1f) pressedFullPx else pressedInnerPx
        else -> base
    }

    val motion = remember { MotionScheme.expressive() }
    val spec = remember(motion) { motion.fastSpatialSpec<Float>() }
    val ts = animateFloatAsState(targetCorner(baseTs), animationSpec = spec, label = "headerBtnTs")
    val te = animateFloatAsState(targetCorner(baseTe), animationSpec = spec, label = "headerBtnTe")
    val be = animateFloatAsState(targetCorner(baseBe), animationSpec = spec, label = "headerBtnBe")
    val bs = animateFloatAsState(targetCorner(baseBs), animationSpec = spec, label = "headerBtnBs")

    return remember(ts, te, be, bs) { MorphingRoundedShape(ts, te, be, bs) }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun HeaderIconButton(
    onClick: () -> Unit,
    @DrawableRes icon: Int,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    indication: Indication? = ripple(bounded = false),
    shape: Shape = CircleShape,
    iconModifier: Modifier = Modifier,
    tooltip: String? = null
) {
    val (colorPalette) = LocalAppearance.current
    val isExpressive = app.vitune.android.ui.theme.LocalIsExpressiveCards.current

    if (isExpressive) {
        val motion = remember { MotionScheme.expressive() }
        val colorSpec = remember(motion) { motion.fastEffectsSpec<Color>() }
        val interactionSource = remember { MutableInteractionSource() }
        val isPressed by interactionSource.collectIsPressedAsState()
        val animatedShape = rememberExpressiveHeaderIconShape(
            baseShape = shape,
            active = enabled,
            isPressed = isPressed
        )
        val containerColor by animateColorAsState(
            targetValue = if (enabled) colorPalette.accent else colorPalette.background1,
            animationSpec = colorSpec,
            label = "headerBtnContainer"
        )
        val contentColor by animateColorAsState(
            targetValue = if (enabled) colorPalette.onAccent else colorPalette.textSecondary,
            animationSpec = colorSpec,
            label = "headerBtnContent"
        )
        val button: @Composable () -> Unit = {
            androidx.compose.material3.FilledTonalIconButton(
                onClick = onClick,
                shape = animatedShape,
                interactionSource = interactionSource,
                colors = androidx.compose.material3.IconButtonDefaults.filledTonalIconButtonColors(
                    containerColor = containerColor,
                    contentColor = contentColor
                ),
                modifier = modifier.requiredSize(34.dp)
            ) {
                Image(
                    painter = painterResource(getAppIcon(icon)),
                    contentDescription = tooltip,
                    colorFilter = ColorFilter.tint(contentColor),
                    modifier = Modifier
                        .size(18.dp)
                        .then(iconModifier)
                )
            }
        }
        if (tooltip != null) {
            AccessibleTooltip(text = tooltip, content = button)
        } else {
            button()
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
        iconModifier = iconModifier,
        tooltip = tooltip
    )
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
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
    iconModifier: Modifier = Modifier,
    tooltip: String? = null
) {
    val (colorPalette) = LocalAppearance.current
    val isExpressive = app.vitune.android.ui.theme.LocalIsExpressiveCards.current

    if (isExpressive) {
        val motion = remember { MotionScheme.expressive() }
        val colorSpec = remember(motion) { motion.fastEffectsSpec<Color>() }
        val interactionSource = remember { MutableInteractionSource() }
        val isPressed by interactionSource.collectIsPressedAsState()
        val animatedShape = rememberExpressiveHeaderIconShape(
            baseShape = shape,
            active = active,
            isPressed = isPressed
        )
        val containerColor by animateColorAsState(
            targetValue = when {
                !enabled -> colorPalette.background1.copy(alpha = 0.6f)
                active -> colorPalette.accent
                else -> colorPalette.background1
            },
            animationSpec = colorSpec,
            label = "headerBtnColorContainer"
        )
        val contentColor by animateColorAsState(
            targetValue = when {
                !enabled -> colorPalette.textDisabled
                active -> colorPalette.onAccent
                else -> color
            },
            animationSpec = colorSpec,
            label = "headerBtnColorContent"
        )
        val button: @Composable () -> Unit = {
            androidx.compose.material3.FilledTonalIconButton(
                onClick = onClick,
                enabled = enabled,
                shape = animatedShape,
                interactionSource = interactionSource,
                colors = androidx.compose.material3.IconButtonDefaults.filledTonalIconButtonColors(
                    containerColor = containerColor,
                    contentColor = contentColor,
                    disabledContainerColor = containerColor,
                    disabledContentColor = contentColor
                ),
                modifier = modifier.requiredSize(34.dp)
            ) {
                Image(
                    painter = painterResource(getAppIcon(icon)),
                    contentDescription = tooltip,
                    colorFilter = ColorFilter.tint(contentColor),
                    modifier = Modifier
                        .size(18.dp)
                        .then(iconModifier)
                )
            }
        }
        if (tooltip != null) {
            AccessibleTooltip(text = tooltip, content = button)
        } else {
            button()
        }
        return
    }

    val iconButton: @Composable () -> Unit = {
        IconButton(
            icon = icon,
            color = color,
            onClick = onClick,
            enabled = enabled,
            indication = indication,
            contentDescription = tooltip,
            modifier = modifier
                .padding(all = 4.dp)
                .size(18.dp)
                .then(iconModifier)
        )
    }
    if (tooltip != null) {
        AccessibleTooltip(text = tooltip, content = iconButton)
    } else {
        iconButton()
    }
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
    onLongClick: (() -> Unit)? = null,
    contentDescription: String? = null
) {
    val view = androidx.compose.ui.platform.LocalView.current
    Image(
    painter = painterResource(getAppIcon(icon)),
    contentDescription = contentDescription,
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
