package app.vitune.android.ui.components.themed

import androidx.annotation.DrawableRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.vitune.android.ui.theme.LocalIsExpressiveCards
import app.vitune.android.utils.getAppIcon
import app.vitune.core.ui.LocalAppearance
import app.vitune.core.ui.utils.roundedShape

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun BigIconButton(
    @DrawableRes iconId: Int,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    backgroundColor: Color = LocalAppearance.current.colorPalette.background2,
    contentColor: Color = LocalAppearance.current.colorPalette.text,
    shape: Shape = 32.dp.roundedShape
) {
    val isExpressive = LocalIsExpressiveCards.current
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val effectiveShape = if (isExpressive) {
        val motion = remember { MotionScheme.expressive() }
        val radiusSpec = remember(motion) { motion.fastSpatialSpec<Dp>() }
        val cornerRadius by animateDpAsState(
            targetValue = if (isPressed && onClick != null) 8.dp else 24.dp,
            animationSpec = radiusSpec,
            label = "bigIconBtnRadius"
        )
        RoundedCornerShape(cornerRadius)
    } else {
        shape
    }
    val targetBg = if (isExpressive) LocalAppearance.current.colorPalette.background1 else backgroundColor
    val effectiveBg = if (isExpressive) {
        val motion = remember { MotionScheme.expressive() }
        val colorSpec = remember(motion) { motion.fastEffectsSpec<Color>() }
        animateColorAsState(targetValue = targetBg, animationSpec = colorSpec, label = "bigIconBtnBg").value
    } else {
        targetBg
    }
    val effectiveContentColor = if (isExpressive) {
        val motion = remember { MotionScheme.expressive() }
        val colorSpec = remember(motion) { motion.fastEffectsSpec<Color>() }
        animateColorAsState(targetValue = contentColor, animationSpec = colorSpec, label = "bigIconBtnContent").value
    } else {
        contentColor
    }

    Box(
        modifier
            .clip(effectiveShape)
            .let {
                if (onClick == null) it
                else if (isExpressive) it.clickable(
                    interactionSource = interactionSource,
                    indication = ripple(),
                    onClick = onClick
                )
                else it.clickable(onClick = onClick)
            }
            .background(effectiveBg)
            .height(64.dp),
        contentAlignment = Alignment.Center
    ) {
        Image(
            painter = painterResource(getAppIcon(iconId)),
            contentDescription = null,
            modifier = Modifier.size(24.dp),
            colorFilter = ColorFilter.tint(effectiveContentColor)
        )
    }
}
