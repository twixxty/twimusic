package app.vitune.android.ui.screens.player

import androidx.annotation.DrawableRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MotionScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

/**
 * One segment of the player's bottom action group (Material 3 Expressive "connected button group"):
 * every action gets its own container, an active action fills its whole container with the accent
 * colour, a pressed action grows (and its siblings give way) and morphs towards a full pill. The
 * leftmost and rightmost containers are fully rounded on their outer side.
 */
@OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun RowScope.ExpressiveActionButton(
    @DrawableRes icon: Int,
    index: Int,
    count: Int,
    active: Boolean,
    activeColor: Color,
    onActiveColor: Color,
    idleContainer: Color,
    idleContent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onLongClick: (() -> Unit)? = null,
    tooltip: String? = null
) {
    val motion = remember { MotionScheme.expressive() }
    val colorSpec = remember(motion) { motion.fastEffectsSpec<Color>() }
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()

    // On finger lift, PressInteraction.Release can fire a frame before onClick updates `active`.
    // Hold the pressed shape briefly until `active` flips (or 40ms for non-toggle actions) so the
    // button transitions directly to its new state instead of bouncing back to its previous shape.
    var effectivePressed by remember { mutableStateOf(false) }
    var releaseStartActive by remember { mutableStateOf(active) }
    LaunchedEffect(pressed, active, enabled) {
        if (!enabled) {
            effectivePressed = false
        } else if (pressed) {
            effectivePressed = true
            releaseStartActive = active
        } else if (effectivePressed) {
            if (active != releaseStartActive) {
                effectivePressed = false
            } else {
                delay(40L)
                effectivePressed = false
            }
        }
    }

    val weightSpec = remember {
        spring<Float>(
            dampingRatio = 0.6f,
            stiffness = 500f
        )
    }
    val cornerSpec = remember(motion) { motion.fastSpatialSpec<Dp>() }

    val weight by animateFloatAsState(
        targetValue = if (effectivePressed) 1.35f else 1f,
        animationSpec = weightSpec,
        label = "action-weight"
    )

    val outer = 26.dp
    val inner = 8.dp
    val pressedInner = 4.dp
    val pressedCorner = 28.dp
    val targetStart = when {
        index == 0 -> if (active && !effectivePressed) pressedCorner else outer
        effectivePressed -> pressedInner
        active -> pressedCorner
        else -> inner
    }
    val targetEnd = when {
        index == count - 1 -> if (active && !effectivePressed) pressedCorner else outer
        effectivePressed -> pressedInner
        active -> pressedCorner
        else -> inner
    }
    val topStart by animateDpAsState(targetStart, cornerSpec, label = "start")
    val topEnd by animateDpAsState(targetEnd, cornerSpec, label = "end")

    val container by animateColorAsState(
        if (active) activeColor else idleContainer,
        colorSpec,
        label = "container"
    )
    val content by animateColorAsState(
        if (active) onActiveColor else idleContent,
        colorSpec,
        label = "content"
    )

    val shape = RoundedCornerShape(topStart = topStart, topEnd = topEnd, bottomEnd = topEnd, bottomStart = topStart)

    val buttonContent: @Composable (Modifier) -> Unit = { boxModifier ->
        Box(
            contentAlignment = Alignment.Center,
            modifier = boxModifier
                .fillMaxHeight()
                .let {
                    app.vitune.core.ui.applyTvFocusHighlight(
                        modifier = it,
                        shape = shape,
                        scaleOnFocus = 1.05f
                    )
                }
                .clip(shape)
                .background(container)
                .combinedClickable(
                    enabled = enabled,
                    interactionSource = interaction,
                    indication = null,
                    onClick = onClick,
                    onLongClick = onLongClick
                )
        ) {
            Image(
                painter = painterResource(app.vitune.android.utils.getAppIcon(icon)),
                contentDescription = tooltip,
                colorFilter = ColorFilter.tint(content),
                modifier = Modifier.size(24.dp)
            )
        }
    }

    if (tooltip != null) {
        app.vitune.android.ui.components.themed.AccessibleTooltip(
            text = tooltip,
            enableUserInput = onLongClick == null,
            modifier = modifier
                .weight(weight)
                .fillMaxHeight()
        ) {
            buttonContent(Modifier.fillMaxSize())
        }
    } else {
        buttonContent(modifier.weight(weight))
    }
}
