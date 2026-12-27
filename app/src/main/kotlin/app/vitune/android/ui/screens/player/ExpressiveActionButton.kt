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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MotionScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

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
    onLongClick: (() -> Unit)? = null
) {
    val motion = remember { MotionScheme.expressive() }
    val colorSpec = remember(motion) { motion.fastEffectsSpec<Color>() }
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()

    val weight by animateFloatAsState(
        targetValue = if (pressed) 1.35f else 1f,
        animationSpec = spring(dampingRatio = 0.6f, stiffness = Spring.StiffnessMedium),
        label = "action-weight"
    )

    val outer = 26.dp
    val inner = 8.dp
    val pressedInner = 4.dp
    val pressedCorner = 28.dp
    val spec = spring<Dp>(dampingRatio = 0.6f, stiffness = Spring.StiffnessMedium)
    // Corners: outer ends of the group are round, inner ones small (sharpening when pressed).
    val startCorner by animateDpAsState(
        if (index == 0) outer else if (pressed) pressedInner else inner, spec, label = "start"
    )
    val endCorner by animateDpAsState(
        if (index == count - 1) outer else if (pressed) pressedInner else inner, spec, label = "end"
    )
    // Active segments rest as a full pill, but drop to the pressed shape while held so releasing to
    // deactivate does not morph from pill -> sharp after release.
    val activeExtra by animateDpAsState(if (active && !pressed) pressedCorner else 0.dp, spec, label = "active")
    val topStart = maxOf(startCorner, activeExtra)
    val topEnd = maxOf(endCorner, activeExtra)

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

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .weight(weight)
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
                interactionSource = interaction,
                indication = null,
                onClick = onClick,
                onLongClick = onLongClick
            )
    ) {
        Image(
            painter = painterResource(app.vitune.android.utils.getAppIcon(icon)),
            contentDescription = null,
            colorFilter = ColorFilter.tint(content),
            modifier = Modifier.size(24.dp)
        )
    }
}
