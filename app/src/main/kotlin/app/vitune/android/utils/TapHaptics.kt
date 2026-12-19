package app.vitune.android.utils

import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalViewConfiguration
import kotlin.math.abs

/** Uses the platform haptics so the phone's "touch feedback / vibration" setting is respected. */
fun View.tapHaptic() {
    performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
}

fun View.longPressHaptic() {
    performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
}

/**
 * Vibrates for every tap that something below consumed (buttons, rows, switches, chips...).
 * Events are only observed in the final pass; nothing is consumed here.
 */
@Composable
fun Modifier.tapHaptics(): Modifier {
    val view = LocalView.current
    val slop = LocalViewConfiguration.current.touchSlop
    return pointerInput(view, slop) {
        awaitPointerEventScope {
            while (true) {
                val down = awaitPointerEvent(PointerEventPass.Initial)
                val first = down.changes.firstOrNull { it.pressed && !it.previousPressed } ?: continue
                val id = first.id
                val startPos = first.position
                val startTime = first.uptimeMillis
                var moved = false
                var tapped = false
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Final)
                    val change = event.changes.firstOrNull { it.id == id } ?: break
                    if (abs(change.position.x - startPos.x) > slop || abs(change.position.y - startPos.y) > slop) {
                        moved = true
                    }
                    if (event.changes.size > 1) moved = true
                    if (!change.pressed) {
                        tapped = change.isConsumed && !moved && change.uptimeMillis - startTime < 450
                        break
                    }
                }
                if (tapped) view.tapHaptic()
            }
        }
    }
}
