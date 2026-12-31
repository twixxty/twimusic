package app.vitune.android.ui.modifiers

import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer

private fun Modifier.fadingEdge(
    startAlpha: Float,
    middle: Int,
    endAlpha: Float,
    isHorizontal: Boolean
): Modifier {
    val s = startAlpha.coerceIn(0f, 1f)
    val e = endAlpha.coerceIn(0f, 1f)
    val active = s > 0.001f || e > 0.001f
    return this
        .graphicsLayer {
            compositingStrategy = if (active) CompositingStrategy.Offscreen else CompositingStrategy.Auto
        }
        .drawWithCache {
            if (!active) {
                return@drawWithCache onDrawWithContent { drawContent() }
            }
            val gradient = buildList(middle + 2) {
                add(Color(red = 0f, green = 0f, blue = 0f, alpha = 1f - s))
                repeat(middle) { add(Color.Black) }
                add(Color(red = 0f, green = 0f, blue = 0f, alpha = 1f - e))
            }
            val brush = if (isHorizontal) {
                Brush.horizontalGradient(gradient)
            } else {
                Brush.verticalGradient(gradient)
            }
            onDrawWithContent {
                drawContent()
                drawRect(brush = brush, blendMode = BlendMode.DstIn)
            }
        }
}

fun Modifier.verticalFadingEdge(
    top: Boolean = true,
    middle: Int = 3,
    bottom: Boolean = true,
    alpha: Float = 1f
) = fadingEdge(
    startAlpha = if (top) alpha else 0f,
    middle = middle,
    endAlpha = if (bottom) alpha else 0f,
    isHorizontal = false
)

fun Modifier.horizontalFadingEdge(
    left: Boolean = true,
    middle: Int = 3,
    right: Boolean = true,
    alpha: Float = 1f
) = fadingEdge(
    startAlpha = if (left) alpha else 0f,
    middle = middle,
    endAlpha = if (right) alpha else 0f,
    isHorizontal = true
)

fun Modifier.horizontalFadingEdge(
    leftAlpha: Float,
    rightAlpha: Float,
    middle: Int = 3
) = fadingEdge(
    startAlpha = leftAlpha,
    middle = middle,
    endAlpha = rightAlpha,
    isHorizontal = true
)
