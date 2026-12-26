package app.vitune.android.ui.screens.player

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.vitune.android.service.PlayerService
import app.vitune.android.utils.formatAsDuration
import app.vitune.core.ui.LocalAppearance

/** Tiny error margin before the first word's exact timestamp so frame boundaries don't clip its attack. */
internal const val LoopStartPaddingMs = 20L

/** Stop just before the start of the line after the loop so the next line never bleeds in. */
internal const val LoopEndTrimMs = 15L

/**
 * Lines picked with a long-press on the lyrics. Always one contiguous block of lines, stored as
 * player-time milliseconds of the first line's start and the last line's end.
 */
@Stable
class LyricLoopSelection {
    var startMs by mutableLongStateOf(-1L)
        private set
    var endMs by mutableLongStateOf(-1L)
        private set

    val isActive get() = startMs >= 0L

    fun contains(lineStartMs: Long) = isActive && lineStartMs >= startMs && lineStartMs < endMs

    /** Long-press on a line: start selecting with just that line. */
    fun begin(lineStartMs: Long, lineEndMs: Long) {
        startMs = lineStartMs
        endMs = lineEndMs
    }

    /** Tap while selecting: grow to include the line, or trim the nearer side when it's inside. */
    fun tap(lineStartMs: Long, lineEndMs: Long) {
        if (!isActive) return
        val inside = lineStartMs >= startMs && lineEndMs <= endMs
        when {
            !inside -> {
                startMs = minOf(startMs, lineStartMs)
                endMs = maxOf(endMs, lineEndMs)
            }
            lineStartMs <= startMs && lineEndMs >= endMs -> clear() // the only selected line
            lineStartMs - startMs <= endMs - lineEndMs -> startMs = lineStartMs
            else -> endMs = lineEndMs
        }
    }

    fun clear() {
        startMs = -1L
        endMs = -1L
    }

    fun startLoop(binder: PlayerService.Binder?) {
        if (!isActive || binder?.listenTogether?.isInRoom?.value == true) return
        val start = (startMs - LoopStartPaddingMs).coerceAtLeast(0L)
        val end = (endMs - LoopEndTrimMs).coerceAtLeast(start + 1L)
        binder?.startFavouriteLoop(start, end)
        clear()
    }
}

/** The pill at the bottom of the lyrics: "∞ Loop 1:32 – 1:51" while selecting, "Looping" after. */
@Composable
fun BoxScope.LyricLoopBar(
    selection: LyricLoopSelection,
    binder: PlayerService.Binder?,
    modifier: Modifier = Modifier,
    disableLoop: Boolean = false,
    onShare: (() -> Unit)? = null
) {
    val colorPalette = LocalAppearance.current.colorPalette
    val loop = if (disableLoop) null else binder?.favouriteLoop
    val selecting = selection.isActive
    val canShow = if (disableLoop) (selecting && onShare != null) else (selecting || loop != null)
    AnimatedVisibility(
        visible = canShow,
        enter = fadeIn() + slideInVertically { it },
        exit = fadeOut() + slideOutVertically { it },
        modifier = modifier
            .align(Alignment.BottomCenter)
            .padding(bottom = 56.dp)
    ) {
        val textStyle = TextStyle(
            color = colorPalette.onAccent,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier
                .clip(RoundedCornerShape(50))
                .background(colorPalette.accent)
        ) {
            if (!disableLoop) {
                val from = if (selecting) selection.startMs else loop?.startMs ?: 0L
                val to = if (selecting) selection.endMs else loop?.endMs ?: 0L
                BasicText(
                    text = (if (selecting) "∞  Loop" else "∞  Looping") +
                        "  ${formatAsDuration(from)} – ${formatAsDuration(to)}",
                    style = textStyle,
                    modifier = Modifier
                        .clickable(enabled = selecting) { selection.startLoop(binder) }
                        .padding(start = 18.dp, end = 8.dp, top = 12.dp, bottom = 12.dp)
                )
            }
            if (selecting && onShare != null) {
                BasicText(
                    text = "Share",
                    style = textStyle,
                    modifier = Modifier
                        .clickable { onShare() }
                        .padding(
                            start = if (disableLoop) 18.dp else 8.dp,
                            end = 8.dp,
                            top = 12.dp,
                            bottom = 12.dp
                        )
                )
            }
            BasicText(
                text = "✕",
                style = textStyle,
                modifier = Modifier
                    .clickable {
                        if (selecting) selection.clear() else binder?.stopFavouriteLoop()
                    }
                    .padding(start = 8.dp, end = 18.dp, top = 12.dp, bottom = 12.dp)
            )
        }
    }
}
