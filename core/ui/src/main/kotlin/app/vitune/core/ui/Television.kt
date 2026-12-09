package app.vitune.core.ui

import android.app.UiModeManager
import android.content.Context
import android.content.pm.PackageManager
import android.content.res.Configuration
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

fun Context.isTelevisionDevice(): Boolean {
    val uiModeManager = getSystemService(Context.UI_MODE_SERVICE) as? UiModeManager
    if (uiModeManager?.currentModeType == Configuration.UI_MODE_TYPE_TELEVISION) return true
    if ((resources.configuration.uiMode and Configuration.UI_MODE_TYPE_MASK) == Configuration.UI_MODE_TYPE_TELEVISION) {
        return true
    }
    val pm = packageManager
    if (pm.hasSystemFeature(PackageManager.FEATURE_LEANBACK) && !pm.hasSystemFeature(PackageManager.FEATURE_TOUCHSCREEN)) {
        return true
    }
    return false
}

val LocalIsTelevision = staticCompositionLocalOf { false }
val LocalTvMiniPlayerFocusRequester = staticCompositionLocalOf<FocusRequester?> { null }

fun applyTvFocusHighlight(
    modifier: Modifier,
    shape: Shape = RoundedCornerShape(16.dp),
    focusedBorderColor: Color? = null,
    borderWidth: Dp = 2.dp,
    scaleOnFocus: Float = 1.04f
): Modifier = modifier.tvFocusHighlight(
    shape = shape,
    focusedBorderColor = focusedBorderColor,
    borderWidth = borderWidth,
    scaleOnFocus = scaleOnFocus
)

fun applyTvTabFocusBehavior(
    modifier: Modifier,
    isSelected: Boolean,
    onSelect: () -> Unit,
    shape: Shape = RoundedCornerShape(14.dp)
): Modifier = composed {
    val isTv = LocalIsTelevision.current
    val inputModeManager = LocalInputModeManager.current
    val color = LocalAppearance.current.colorPalette.accent
    var isFocused by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        targetValue = if (isTv && isFocused) 1.04f else 1f,
        animationSpec = tween(durationMillis = 120),
        label = "tvTabFocusScale"
    )
    this
        .then(modifier)
        .onFocusChanged { state ->
            val nowFocused = state.isFocused
            if (
                nowFocused &&
                !isFocused &&
                !isSelected &&
                (isTv || inputModeManager.inputMode == InputMode.Keyboard)
            ) {
                onSelect()
            }
            isFocused = nowFocused
        }
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
        .then(
            if (isTv && isFocused) Modifier.border(width = 2.dp, color = color, shape = shape)
            else Modifier
        )
}

/**
 * Adds a high-contrast TV remote focus ring and gentle scale when running on Android TV.
 * Zero-cost no-op on non-TV devices.
 */
fun Modifier.tvFocusHighlight(
    shape: Shape = RoundedCornerShape(16.dp),
    focusedBorderColor: Color? = null,
    borderWidth: Dp = 2.dp,
    scaleOnFocus: Float = 1.04f
): Modifier = composed {
    if (!LocalIsTelevision.current) return@composed this
    val color = focusedBorderColor ?: LocalAppearance.current.colorPalette.accent
    var isFocused by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        targetValue = if (isFocused) scaleOnFocus else 1f,
        animationSpec = tween(durationMillis = 120),
        label = "tvFocusScale"
    )
    this
        .onFocusChanged { isFocused = it.isFocused || it.hasFocus }
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
        .then(
            if (isFocused) Modifier.border(width = borderWidth, color = color, shape = shape)
            else Modifier
        )
}
