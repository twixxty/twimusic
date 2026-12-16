package app.vitune.android.ui.screens.player

import android.graphics.Bitmap
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.ParagraphStyle
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.sp
import androidx.palette.graphics.Palette
import kotlin.math.max

/** Ported from Metrolist: at most this many lines can be shared at once. */
const val LyricsShareLineLimit = 5

enum class LyricsImageBackground { SOLID, BLUR, GRADIENT }

data class LyricsImageStyle(
    val background: LyricsImageBackground = LyricsImageBackground.SOLID,
    val backgroundColor: Color = Color(0xFF242424),
    val textColor: Color = Color.White,
    val secondaryColor: Color = Color.White.copy(alpha = 0.7f),
    val alignment: TextAlign = TextAlign.Center,
    val textScale: Float = 1f,
    val contentScale: Float = 1f
)

fun LyricsImageStyle.encodeForStorage(): String = listOf(
    background.name,
    backgroundColor.toArgb(),
    textColor.toArgb(),
    secondaryColor.toArgb(),
    textScale,
    contentScale
).joinToString("|")

fun decodeLyricsImageStyle(stored: String, alignment: TextAlign): LyricsImageStyle = runCatching {
    val parts = stored.split("|")
    LyricsImageStyle(
        background = LyricsImageBackground.valueOf(parts[0]),
        backgroundColor = Color(parts[1].toInt()),
        textColor = Color(parts[2].toInt()),
        secondaryColor = Color(parts[3].toInt()),
        alignment = alignment,
        textScale = parts[4].toFloat().takeIf { it.isFinite() }?.coerceIn(0.5f, 2f) ?: 1f,
        contentScale = parts[5].toFloat().takeIf { it.isFinite() }?.coerceIn(0.6f, 1.35f) ?: 1f
    )
}.getOrDefault(LyricsImageStyle(alignment = alignment))

private fun toHsv(color: Color): FloatArray {
    val hsv = FloatArray(3)
    android.graphics.Color.colorToHSV(color.toArgb(), hsv)
    return hsv
}

private fun gradientColors(accent: Color): List<Color> {
    val hsv = toHsv(accent)
    val c1 = Color.hsv(hsv[0], hsv[1].coerceAtLeast(0.7f), 0.4f)
    val c2 = Color.hsv((hsv[0] + 30f) % 360f, hsv[1].coerceIn(0.4f, 0.6f), 0.2f)
    val c3 = Color.hsv((hsv[0] - 30f + 360f) % 360f, hsv[1].coerceIn(0.3f, 0.5f), 0.1f)
    return listOf(c1, c2, c3, Color.Black)
}

private fun DrawScope.drawCover(image: ImageBitmap, topLeft: Offset, side: Float) {
    val crop = minOf(image.width, image.height)
    drawImage(
        image,
        srcOffset = IntOffset((image.width - crop) / 2, (image.height - crop) / 2),
        srcSize = IntSize(crop, crop),
        dstOffset = IntOffset(topLeft.x.toInt(), topLeft.y.toInt()),
        dstSize = IntSize(side.toInt(), side.toInt()),
        filterQuality = FilterQuality.High
    )
}

private fun blurPixels(pixels: IntArray, width: Int, height: Int, radius: Int): IntArray {
    var source = pixels.copyOf()
    for (horizontal in listOf(true, false)) {
        val output = IntArray(source.size)
        for (y in 0 until height) for (x in 0 until width) {
            var red = 0
            var green = 0
            var blue = 0
            for (offset in -radius..radius) {
                val sx = if (horizontal) (x + offset).coerceIn(0, width - 1) else x
                val sy = if (horizontal) y else (y + offset).coerceIn(0, height - 1)
                val color = source[sy * width + sx]
                red += color ushr 16 and 255
                green += color ushr 8 and 255
                blue += color and 255
            }
            val count = radius * 2 + 1
            output[y * width + x] =
                (255 shl 24) or ((red / count) shl 16) or ((green / count) shl 8) or (blue / count)
        }
        source = output
    }
    return source
}

/** Returns the artwork's accent palette and a tiny blurred copy used as the BLUR background. */
fun prepareLyricsArtwork(image: ImageBitmap): Pair<List<Color>, ImageBitmap> {
    val sample = ImageBitmap(64, 64)
    CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(sample), Size(64f, 64f)) {
        drawRect(Color.Black)
        drawCover(image, Offset.Zero, 64f)
    }
    val pixels = IntArray(64 * 64)
    sample.readPixels(pixels)
    val swatchPalette = Palette.from(sample.asAndroidBitmap()).generate()
    val palette = listOfNotNull(
        swatchPalette.vibrantSwatch,
        swatchPalette.darkVibrantSwatch,
        swatchPalette.lightVibrantSwatch,
        swatchPalette.mutedSwatch,
        swatchPalette.darkMutedSwatch
    ).map { Color(it.rgb) }
        .filter { toHsv(it)[1] > 0.2f }
        .distinct()
        .take(5)
    val blurred = blurPixels(pixels, 64, 64, 6)
    val bitmap = Bitmap.createBitmap(blurred, 64, 64, Bitmap.Config.ARGB_8888)
    return palette to bitmap.asImageBitmap()
}

private class LyricsImageLayout(val contentScale: Float, val story: Boolean) {
    val canvasHeight = if (story) 340f * 16f / 9f else 340f
    val padding = (if (story) 28f else 24f) * contentScale
    val artworkSize = (if (story) 64f else 56f) * contentScale
    val artworkX = padding + (if (story) 18f else 16f) * contentScale
    val cardTop = if (story) 30f else 18f
    val artworkTop =
        if (story) max(48f * contentScale, cardTop + 8f * contentScale)
        else max(30f * contentScale, cardTop + 8f * contentScale)
    val titleTop = if (story) 58f * contentScale else artworkTop + 6f * contentScale
    val artistTop = if (story) 84f * contentScale else titleTop + 22f * contentScale
    val lyricsTop = if (story) 138f * contentScale else artworkTop + artworkSize + 14f * contentScale
    val footerHeight = 34f * contentScale
    val footerTop =
        if (story) 544f
        else minOf(canvasHeight - 72f * contentScale, canvasHeight - cardTop - footerHeight)
    val lyricsWidth = 340f - 2f * padding
    val lyricsHeight = footerTop - 10f * contentScale - lyricsTop
}

private class LyricsTextFit(val fontSize: Float, val drawScale: Float)

private fun fitLyricsImageText(
    height: Float,
    textScale: Float,
    maxFontSize: Float,
    measureHeight: (Float) -> Float
): LyricsTextFit {
    fun fit(maximum: Float): Float {
        var low = 0.25f
        var high = maximum.coerceAtLeast(low)
        repeat(16) {
            val mid = (low + high) / 2f
            if (measureHeight(mid) <= height) low = mid else high = mid
        }
        return low
    }
    val automatic = fit(maxFontSize)
    val requested = automatic * textScale.coerceIn(0.5f, 2f)
    val fontSize = if (requested <= automatic) requested else fit(requested)
    return LyricsTextFit(fontSize, (height / measureHeight(fontSize).coerceAtLeast(1f)).coerceAtMost(1f))
}

fun renderLyricsImage(
    lyrics: String,
    title: String,
    artist: String,
    appName: String,
    artwork: ImageBitmap?,
    blurredArtwork: ImageBitmap?,
    palette: List<Color>,
    style: LyricsImageStyle,
    textMeasurer: TextMeasurer,
    layoutDirection: LayoutDirection,
    sizePx: Int = 2160,
    story: Boolean = false,
    storyBackgroundColor: Color = style.backgroundColor,
    storyCardColor: Color = style.backgroundColor,
    storyTextColor: Color = style.textColor,
    storySecondaryColor: Color = style.secondaryColor,
    shareUrl: String? = null
): ImageBitmap {
    val bitmap = ImageBitmap(sizePx, if (story) sizePx * 16 / 9 else sizePx)
    val scale = sizePx / 340f
    val density = Density(scale, fontScale = 1f)
    val layout = LyricsImageLayout(style.contentScale.coerceIn(0.6f, 1.35f), story)
    val contentScale = layout.contentScale
    val padding = layout.padding * scale
    val width = layout.lyricsWidth * scale
    val lyricsTop = layout.lyricsTop * scale
    val lyricsHeight = layout.lyricsHeight * scale
    val backgroundColor = if (story) storyBackgroundColor else style.backgroundColor
    val cardColor = if (story) storyCardColor else style.backgroundColor
    val textColor = if (story) storyTextColor else style.textColor
    val secondaryColor = if (story) storySecondaryColor else style.secondaryColor
    val lyricsInsetX = if (story) 18f * contentScale * scale else 0f
    val lyricsInsetY = if (story) 12f * contentScale * scale else 0f
    val textWidth = width - 2 * lyricsInsetX
    val textHeight = lyricsHeight - 2 * lyricsInsetY
    val textLeft = padding + lyricsInsetX
    val textStyle = TextStyle(
        color = textColor,
        fontWeight = FontWeight.Bold,
        textAlign = style.alignment
    )

    fun lyricsText(size: Float) = buildAnnotatedString {
        lyrics.lines().forEachIndexed { index, line ->
            if (index > 0) {
                withStyle(ParagraphStyle(lineHeight = (size * 0.5f).sp)) {
                    withStyle(SpanStyle(fontSize = (size * 0.5f).sp)) { append('​') }
                }
            }
            withStyle(ParagraphStyle(lineHeight = (size * 1.2f).sp)) { append(line) }
        }
    }

    fun measureLyrics(size: Float) = textMeasurer.measure(
        lyricsText(size),
        style = textStyle.copy(fontSize = size.sp, lineHeight = (size * 1.2f).sp),
        constraints = Constraints(minWidth = textWidth.toInt(), maxWidth = textWidth.toInt()),
        density = density,
        layoutDirection = layoutDirection
    )

    val fit = fitLyricsImageText(textHeight, style.textScale, if (story) 34f else 50f) {
        measureLyrics(it).size.height.toFloat()
    }
    val lyricsLayout = measureLyrics(fit.fontSize)
    val renderedLyricsHeight = lyricsLayout.size.height * fit.drawScale
    val footerTop =
        if (story) minOf(
            layout.footerTop,
            layout.lyricsTop + 12f * contentScale + renderedLyricsHeight / scale + 18f * contentScale
        ) else layout.footerTop
    val cardBottom = if (story) footerTop + layout.footerHeight else 0f
    val cardHeight = if (story) cardBottom - layout.cardTop else 0f
    val verticalOffset =
        if (story) max(0f, ((layout.canvasHeight - cardHeight) / 2f) - layout.cardTop) else 0f
    val verticalOffsetPx = verticalOffset * scale
    val textTop = lyricsTop + lyricsInsetY + verticalOffsetPx +
        if (story) 0f else (textHeight - renderedLyricsHeight) / 2f
    val textClipHeight = if (story) renderedLyricsHeight else textHeight

    CanvasDrawScope().draw(
        density,
        layoutDirection,
        Canvas(bitmap),
        Size(bitmap.width.toFloat(), bitmap.height.toFloat())
    ) {
        val path = Path().apply {
            addRoundRect(
                RoundRect(0f, 0f, size.width, size.height, CornerRadius(if (story) 0f else 20 * scale))
            )
        }
        clipPath(path) {
            drawRect(backgroundColor)
            if (!story) {
                when (style.background) {
                    LyricsImageBackground.SOLID -> Unit
                    LyricsImageBackground.BLUR -> blurredArtwork?.let {
                        drawCover(it, Offset.Zero, size.width)
                        drawRect(Color.Black.copy(alpha = 0.3f))
                    }
                    LyricsImageBackground.GRADIENT -> {
                        val colors = palette.firstOrNull()?.let(::gradientColors)
                            ?: listOf(style.backgroundColor, style.backgroundColor)
                        drawRect(Brush.linearGradient(colors))
                    }
                }
            }
            if (story) {
                drawRoundRect(
                    cardColor,
                    topLeft = Offset(padding, (layout.cardTop + verticalOffset) * scale),
                    size = Size(width, cardHeight * scale),
                    cornerRadius = CornerRadius(28f * scale)
                )
            }
            artwork?.let {
                val topLeft = Offset(layout.artworkX * scale, (layout.artworkTop + verticalOffset) * scale)
                val artworkSide = layout.artworkSize * scale
                if (story) {
                    val artworkClip = Path().apply {
                        addRoundRect(
                            RoundRect(
                                topLeft.x,
                                topLeft.y,
                                topLeft.x + artworkSide,
                                topLeft.y + artworkSide,
                                CornerRadius(18 * scale)
                            )
                        )
                    }
                    clipPath(artworkClip) { drawCover(it, topLeft, artworkSide) }
                } else {
                    drawCover(it, topLeft, artworkSide)
                }
            }

            fun label(
                text: String,
                x: Float,
                y: Float,
                fontSize: Float,
                color: Color,
                maxWidth: Float,
                shrinkToFit: Boolean = false
            ) {
                fun measure(fontSize: Float) = textMeasurer.measure(
                    text,
                    style = TextStyle(
                        color = color,
                        fontSize = fontSize.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Start
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    constraints = Constraints(minWidth = 0, maxWidth = (maxWidth * scale).toInt()),
                    density = density,
                    layoutDirection = layoutDirection
                )
                var resolved = fontSize
                var result = measure(resolved)
                while (
                    shrinkToFit &&
                    (result.didOverflowWidth || (result.lineCount > 0 && result.isLineEllipsized(0))) &&
                    resolved > 4f
                ) {
                    resolved = (resolved - 0.25f).coerceAtLeast(4f)
                    result = measure(resolved)
                }
                drawText(result, topLeft = Offset(x * scale, y * scale))
            }

            val headerX = when {
                story && artwork != null -> layout.artworkX + layout.artworkSize + 14f * contentScale
                story -> layout.padding + 18f * contentScale
                artwork == null -> layout.padding
                else -> layout.padding + 80f * contentScale
            }
            val headerWidth = when {
                story && artwork != null ->
                    layout.lyricsWidth - (headerX - layout.padding) - 18f * contentScale
                story -> layout.lyricsWidth - 36f * contentScale
                else -> 340f - layout.padding - headerX
            }
            label(
                title,
                headerX,
                layout.titleTop + verticalOffset,
                (if (story) 20f else 18f) * contentScale,
                textColor,
                headerWidth
            )
            label(
                artist,
                headerX,
                layout.artistTop + verticalOffset,
                (if (story) 16f else 14f) * contentScale,
                secondaryColor,
                headerWidth
            )
            val textX = textLeft + when (style.alignment) {
                TextAlign.Left -> 0f
                TextAlign.Right -> textWidth * (1f - fit.drawScale)
                else -> textWidth * (1f - fit.drawScale) / 2f
            }
            clipRect(textLeft, textTop, textLeft + textWidth, textTop + textClipHeight) {
                translate(textX, textTop) {
                    scale(fit.drawScale, pivot = Offset.Zero) { drawText(lyricsLayout) }
                }
            }
            // Metrolist draws its logo badge here; TwiMusic only prints the app name.
            val footerX = layout.padding + (if (story) 18f else 0f) * contentScale
            label(
                appName,
                footerX,
                footerTop + verticalOffset + (if (story) 8f else 13f) * contentScale,
                (if (story) 12f else 14f) * contentScale,
                secondaryColor,
                layout.lyricsWidth - (if (story) 36f else 0f) * contentScale
            )
            if (story && shareUrl != null) {
                label(
                    shareUrl,
                    footerX,
                    footerTop + verticalOffset + 20f * contentScale,
                    7f * contentScale,
                    secondaryColor,
                    layout.lyricsWidth - 36f * contentScale,
                    shrinkToFit = true
                )
            }
        }
    }
    return bitmap
}
