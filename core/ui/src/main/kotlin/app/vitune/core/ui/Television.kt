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

/** `true` while the TV mini player is composed, so its focus requester can safely be used. */
object TvMiniPlayerState {
    @Volatile
    var attached: Boolean = false
}

/**
 * Remote OK / Enter handling for things that open while the key is still held (long press menus,
 * sheets that move the focus). Compose's clickable runs `onClick` on every key release, even when
 * the press started on another element, so the release of the key that opened something clicked
 * whatever got focus first and closed it again.
 */
object TvKeyGuard {
    private var held = false
    private var swallowUp = false

    private fun isSelect(keyCode: Int) = keyCode == android.view.KeyEvent.KEYCODE_DPAD_CENTER ||
        keyCode == android.view.KeyEvent.KEYCODE_ENTER ||
        keyCode == android.view.KeyEvent.KEYCODE_NUMPAD_ENTER

    /** Call when the focus is about to be taken somewhere else because of a select key press. */
    fun focusMovedWhileHeld() {
        if (held) swallowUp = true
    }

    /** `true` if the event must not reach the UI. */
    fun consume(event: android.view.KeyEvent): Boolean {
        if (!isSelect(event.keyCode)) return false
        return when (event.action) {
            android.view.KeyEvent.ACTION_DOWN -> {
                if (event.repeatCount == 0) {
                    held = true
                    swallowUp = false
                    false
                } else swallowUp
            }

            android.view.KeyEvent.ACTION_UP -> {
                held = false
                val swallow = swallowUp
                swallowUp = false
                swallow
            }

            else -> false
        }
    }
}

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
): Modifier = modifier.composed {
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
