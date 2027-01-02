package app.vitune.android.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import app.vitune.android.ui.modifiers.horizontalFadingEdge
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first

private const val MarqueePauseMs = 3_000L
private val MarqueeSpeedDpPerSec = 30.dp
private val MarqueeGapDp = 48.dp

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
    val density = LocalDensity.current
    val speedPxPerSec = with(density) { MarqueeSpeedDpPerSec.toPx() }
    val gapPx = with(density) { MarqueeGapDp.roundToPx() }

    var containerWidthPx by remember { mutableIntStateOf(0) }
    var contentWidthPx by remember { mutableIntStateOf(0) }
    val overflows = autoScroll && containerWidthPx > 0 && contentWidthPx > containerWidthPx
    val singlePassPx = if (overflows) contentWidthPx + gapPx else 0

    val view = androidx.compose.ui.platform.LocalView.current
    LaunchedEffect(overflows, singlePassPx, isDragged, view) {
        if (!overflows || isDragged || singlePassPx <= 0) return@LaunchedEffect

        // Wait for any manual fling to finish, then pause before starting/resuming the marquee.
        while (scrollState.isScrollInProgress) {
            delay(100L)
        }
        delay(MarqueePauseMs)

        while (true) {
            if (!view.isShown) {
                delay(250L)
                continue
            }
            if (SheetMotionState.isPlayerSheetMoving) {
                snapshotFlow { !SheetMotionState.isPlayerSheetMoving }.first { it }
            }
            val target = singlePassPx.coerceAtMost(scrollState.maxValue)
            val remaining = (target - scrollState.value).coerceAtLeast(0)
            if (remaining > 0) {
                val durationMs = ((remaining / speedPxPerSec) * 1000f).toInt().coerceAtLeast(1)
                scrollState.animateScrollTo(
                    value = target,
                    animationSpec = tween(durationMillis = durationMs, easing = LinearEasing)
                )
            }
            // The duplicate copy is now aligned identically with position 0, so reset seamlessly.
            scrollState.scrollTo(0)
            delay(MarqueePauseMs)
        }
    }

    val rawLeftAlpha by remember(scrollState, overflows, singlePassPx, gapPx) {
        derivedStateOf {
            if (!scrollState.canScrollBackward) {
                0f
            } else if (overflows && singlePassPx > 0) {
                val remaining = (singlePassPx - scrollState.value).coerceAtLeast(0)
                // Fade the left edge smoothly to 0 across the gap right before the duplicate aligns at 0.
                (remaining.toFloat() / gapPx.coerceAtLeast(1)).coerceIn(0f, 1f)
            } else {
                1f
            }
        }
    }
    val alphaLeft by animateFloatAsState(
        targetValue = rawLeftAlpha,
        label = ""
    )
    // ScrollState.maxValue starts at Int.MAX_VALUE before the first layout pass, which makes
    // canScrollForward true and flashes the right-edge fade even when the row doesn't overflow.
    val canScrollRight by remember(scrollState) {
        derivedStateOf { scrollState.maxValue != Int.MAX_VALUE && scrollState.canScrollForward }
    }
    val alphaRight by animateFloatAsState(
        targetValue = if (canScrollRight) 1f else 0f,
        label = ""
    )

    Row(
        modifier = modifier
            .onSizeChanged { containerWidthPx = it.width }
            .horizontalFadingEdge(
                leftAlpha = alphaLeft,
                rightAlpha = alphaRight,
                middle = segments - 2
            )
            .horizontalScroll(
                state = scrollState,
                enabled = !autoScroll
            ),
        horizontalArrangement = if (overflows) Arrangement.Start else horizontalArrangement,
        verticalAlignment = verticalAlignment
    ) {
        Row(
            modifier = Modifier.onSizeChanged { contentWidthPx = it.width },
            verticalAlignment = verticalAlignment,
            content = content
        )
        if (overflows) {
            Spacer(Modifier.width(MarqueeGapDp))
            Row(
                verticalAlignment = verticalAlignment,
                content = content
            )
        }
    }
}
