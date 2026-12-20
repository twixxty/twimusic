package app.vitune.android.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import app.vitune.android.ui.modifiers.horizontalFadingEdge
import kotlinx.coroutines.delay

private const val MarqueePauseMs = 3_000L
private const val MarqueeReturnDurationMs = 600
private val MarqueeSpeedDpPerSec = 30.dp

@Composable
fun FadingRow(
    modifier: Modifier = Modifier,
    segments: Int = 12,
    horizontalArrangement: Arrangement.Horizontal = Arrangement.Center,
    verticalAlignment: Alignment.Vertical = Alignment.Top,
    autoScroll: Boolean = false,
    content: @Composable RowScope.() -> Unit
) {
    val scrollState = rememberScrollState()
    val isDragged by scrollState.interactionSource.collectIsDraggedAsState()
    val speedPxPerSec = with(LocalDensity.current) { MarqueeSpeedDpPerSec.toPx() }

    LaunchedEffect(autoScroll, scrollState.maxValue, isDragged) {
        if (!autoScroll || isDragged) return@LaunchedEffect
        val maxScroll = scrollState.maxValue
        if (maxScroll <= 0 || maxScroll == Int.MAX_VALUE) return@LaunchedEffect

        // Wait for any manual fling to finish, then pause before starting/resuming the marquee.
        while (scrollState.isScrollInProgress) {
            delay(100L)
        }
        delay(MarqueePauseMs)

        while (true) {
            val remaining = (scrollState.maxValue - scrollState.value).coerceAtLeast(0)
            if (remaining > 0) {
                val durationMs = ((remaining / speedPxPerSec) * 1000f).toInt().coerceAtLeast(1)
                scrollState.animateScrollTo(
                    value = scrollState.maxValue,
                    animationSpec = tween(durationMillis = durationMs, easing = LinearEasing)
                )
            }
            delay(MarqueePauseMs)
            scrollState.animateScrollTo(
                value = 0,
                animationSpec = tween(durationMillis = MarqueeReturnDurationMs, easing = FastOutSlowInEasing)
            )
            delay(MarqueePauseMs)
        }
    }

    val alphaLeft by animateFloatAsState(
        targetValue = if (scrollState.canScrollBackward) 1f else 0f,
        label = ""
    )
    val alphaRight by animateFloatAsState(
        targetValue = if (scrollState.canScrollForward) 1f else 0f,
        label = ""
    )

    Row(
        modifier = modifier
            .horizontalFadingEdge(
                left = true,
                middle = segments - 2,
                right = false,
                alpha = alphaLeft
            )
            .horizontalFadingEdge(
                left = false,
                middle = segments - 2,
                right = true,
                alpha = alphaRight
            )
            .horizontalScroll(scrollState),
        horizontalArrangement = horizontalArrangement,
        verticalAlignment = verticalAlignment,
        content = content
    )
}
