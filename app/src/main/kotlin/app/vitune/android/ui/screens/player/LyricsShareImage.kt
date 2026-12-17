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
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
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

private const val MinTextContrast = 4.5f

private fun contrastRatio(a: Color, b: Color): Float {
    val first = a.luminance()
    val second = b.luminance()
    return (max(first, second) + 0.05f) / (minOf(first, second) + 0.05f)
}

/** Keeps [color] if it is readable on [background], otherwise falls back to white or black. */
private fun readableColor(color: Color, background: Color): Color {
    if (contrastRatio(color.compositeOver(background), background) >= MinTextContrast) return color
    return if (contrastRatio(Color.White, background) >= contrastRatio(Color.Black, background)) Color.White
    else Color.Black
}

private fun readableSecondary(secondary: Color, text: Color, background: Color): Color {
    if (contrastRatio(secondary.compositeOver(background), background) >= MinTextContrast) return secondary
    val softened = text.copy(alpha = 0.8f)
    return if (contrastRatio(softened.compositeOver(background), background) >= MinTextContrast) softened
    else text
}

/** Picks a scrim alpha so light text stays readable over the brightest parts of the blurred artwork. */
private fun blurScrim(blurred: ImageBitmap?, fallback: Color): Pair<Float, Color> {
    val pixels = blurred?.let {
        runCatching { IntArray(it.width * it.height).also { buffer -> it.readPixels(buffer) } }.getOrNull()
    }
    if (pixels == null || pixels.isEmpty()) return 0.45f to Color.Black.copy(alpha = 0.45f).compositeOver(fallback)
    val bright = pixels.map { Color(it) }.sortedBy { it.luminance() }[(pixels.size * 9 / 10).coerceAtMost(pixels.size - 1)]
    var alpha = 0.3f
    var composite = Color.Black.copy(alpha = alpha).compositeOver(bright)
    while (composite.luminance() > 0.18f && alpha < 0.6f) {
        alpha += 0.05f
        composite = Color.Black.copy(alpha = alpha).compositeOver(bright)
    }
    return alpha to composite
}

private class LyricsImageLayout(
    val contentScale: Float,
    val story: Boolean,
    hasArtwork: Boolean,
    hasLink: Boolean
) {
    val canvasHeight = if (story) 340f * 16f / 9f else 340f
    val padding = (if (story) 28f else 24f) * contentScale
    val lyricsWidth = 340f - 2f * padding
    val insetX = (if (story) 18f else 0f) * contentScale
    val artworkSize = (if (story) 64f else 52f) * contentScale
    val artworkX = padding + insetX

    // Story UIs cover the top and bottom of the frame, so the card stays inside a safe area.
    val safeTop = 56f
    val safeBottom = 88f
    val maxCardHeight = canvasHeight - safeTop - safeBottom

    // Every Y below is relative to the card top (story) or the canvas top (square).
    val headerTop = if (story) 20f * contentScale else padding
    val headerHeight = if (hasArtwork) artworkSize else (if (story) 44f else 40f) * contentScale
    val titleSize = (if (story) 20f else 17f) * contentScale
    val artistSize = (if (story) 16f else 13f) * contentScale
    private val titleBlock = titleSize * 1.25f + 3f * contentScale + artistSize * 1.25f
    val titleTop = headerTop + (headerHeight - titleBlock) / 2f
    val artistTop = titleTop + titleSize * 1.25f + 3f * contentScale
    val lyricsTop = headerTop + headerHeight + 16f * contentScale

    val appSize = 13f * contentScale
    val linkSize = 10f * contentScale
    val linkOffset = 18f * contentScale
    val footerHeight = (if (hasLink) 32f else 16f) * contentScale
    val footerGap = 14f * contentScale
    val bottomMargin = (if (story) 18f else 0f) * contentScale

    val squareFooterTop = 340f - padding - footerHeight
    val lyricsHeight =
        if (story) maxCardHeight - lyricsTop - footerGap - footerHeight - bottomMargin
        else squareFooterTop - footerGap - lyricsTop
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
    val layout = LyricsImageLayout(
        style.contentScale.coerceIn(0.6f, 1.35f),
        story,
        artwork != null,
        shareUrl != null
    )
    val contentScale = layout.contentScale
    val padding = layout.padding * scale
    val width = layout.lyricsWidth * scale
    val backgroundColor = if (story) storyBackgroundColor else style.backgroundColor
    val cardColor = if (story) storyCardColor else style.backgroundColor

    val gradientStops = palette.firstOrNull()?.let(::gradientColors)
        ?: listOf(style.backgroundColor, style.backgroundColor)
    val blurInfo = if (!story && style.background == LyricsImageBackground.BLUR) {
        blurScrim(blurredArtwork, style.backgroundColor)
    } else null
    val gradientScrim = 0.15f
    // Colour the text actually sits on, used to guarantee readable contrast.
    val contrastBackground = when {
        story -> cardColor
        style.background == LyricsImageBackground.BLUR && blurredArtwork != null && blurInfo != null ->
            blurInfo.second
        style.background == LyricsImageBackground.GRADIENT ->
            Color.Black.copy(alpha = gradientScrim).compositeOver(gradientStops.first())
        else -> style.backgroundColor
    }
    val textColor = readableColor(if (story) storyTextColor else style.textColor, contrastBackground)
    val secondaryColor = readableSecondary(
        if (story) storySecondaryColor else style.secondaryColor,
        textColor,
        contrastBackground
    )

    val lyricsInsetX = layout.insetX * scale
    val textWidth = width - 2 * lyricsInsetX
    val availableTextHeight = layout.lyricsHeight * scale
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

    val fit = fitLyricsImageText(availableTextHeight, style.textScale, if (story) 34f else 50f) {
        measureLyrics(it).size.height.toFloat()
    }
    val lyricsLayout = measureLyrics(fit.fontSize)
    val renderedLyricsHeight = lyricsLayout.size.height * fit.drawScale

    // Story: the card hugs its content and is centred inside the safe area.
    val footerTop =
        if (story) layout.lyricsTop + renderedLyricsHeight / scale + layout.footerGap
        else layout.squareFooterTop
    val cardHeight =
        if (story) footerTop + layout.footerHeight + layout.bottomMargin else 0f
    val originY =
        if (story) layout.safeTop + (layout.maxCardHeight - cardHeight) / 2f else 0f
    val textTop = (originY + layout.lyricsTop) * scale +
        if (story) 0f else (availableTextHeight - renderedLyricsHeight) / 2f
    val textClipHeight = if (story) renderedLyricsHeight else availableTextHeight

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
                        drawRect(Color.Black.copy(alpha = blurInfo?.first ?: 0.45f))
                    }
                    LyricsImageBackground.GRADIENT -> {
                        drawRect(Brush.linearGradient(gradientStops))
                        drawRect(Color.Black.copy(alpha = gradientScrim))
                    }
                }
            }
            if (story) {
                drawRoundRect(
                    cardColor,
                    topLeft = Offset(padding, originY * scale),
                    size = Size(width, cardHeight * scale),
                    cornerRadius = CornerRadius(28f * scale)
                )
            }
            artwork?.let {
                val topLeft = Offset(layout.artworkX * scale, (originY + layout.headerTop) * scale)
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
                    val artworkClip = Path().apply {
                        addRoundRect(
                            RoundRect(
                                topLeft.x,
                                topLeft.y,
                                topLeft.x + artworkSide,
                                topLeft.y + artworkSide,
                                CornerRadius(14 * scale)
                            )
                        )
                    }
                    clipPath(artworkClip) { drawCover(it, topLeft, artworkSide) }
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
                artwork != null -> layout.artworkX + layout.artworkSize + 12f * contentScale
                else -> layout.padding + layout.insetX
            }
            val headerWidth = 340f - layout.padding - layout.insetX - headerX
            label(title, headerX, originY + layout.titleTop, layout.titleSize, textColor, headerWidth)
            label(artist, headerX, originY + layout.artistTop, layout.artistSize, secondaryColor, headerWidth)

            val textX = textLeft + when (style.alignment) {
                TextAlign.Left, TextAlign.Start -> 0f
                TextAlign.Right, TextAlign.End -> textWidth * (1f - fit.drawScale)
                else -> textWidth * (1f - fit.drawScale) / 2f
            }
            clipRect(textLeft, textTop, textLeft + textWidth, textTop + textClipHeight) {
                translate(textX, textTop) {
                    scale(fit.drawScale, pivot = Offset.Zero) { drawText(lyricsLayout) }
                }
            }
            // Metrolist draws its logo badge here; TwiMusic only prints the app name.
            val footerX = layout.artworkX
            val footerWidth = layout.lyricsWidth - 2f * layout.insetX
            label(appName, footerX, originY + footerTop, layout.appSize, secondaryColor, footerWidth)
            if (shareUrl != null) {
                label(
                    shareUrl,
                    footerX,
                    originY + footerTop + layout.linkOffset,
                    layout.linkSize,
                    secondaryColor,
                    footerWidth,
                    shrinkToFit = true
                )
            }
        }
    }
    return bitmap
}
