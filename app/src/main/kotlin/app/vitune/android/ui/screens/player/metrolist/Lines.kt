/*
 * Metrolist Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 *
 * Some UI stuff inside of this file are using YouLyPlus code under MIT code
 */

package app.vitune.android.ui.screens.player.metrolist

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorProducer
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextMotion
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.vitune.android.ui.screens.player.metrolist.model.LyricsEntry
import app.vitune.android.ui.screens.player.metrolist.model.WordTimestamp
import app.vitune.android.ui.screens.player.metrolist.compat.LocalCompactPlayerLyrics
import app.vitune.android.ui.screens.player.metrolist.compat.Settings
import app.vitune.android.ui.screens.player.metrolist.words.LyricsAnimationStyle
import app.vitune.android.ui.screens.player.metrolist.words.StaticSyllableRomanizedLyrics
import app.vitune.android.ui.screens.player.metrolist.words.WordLevelLyrics
import app.vitune.android.ui.screens.player.metrolist.words.isJoiningScript
import app.vitune.android.ui.screens.player.metrolist.words.isRtlText
import app.vitune.android.ui.screens.player.metrolist.words.isSameLyricsText
import app.vitune.android.ui.screens.player.metrolist.words.measureSyllableRomanizationWidth
import app.vitune.android.ui.screens.player.metrolist.words.rememberFormattedMainText
import app.vitune.android.ui.screens.player.metrolist.words.romanizedSyllableText
import app.vitune.android.ui.screens.player.metrolist.words.withLyricsMotion
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

internal val LYRICS_LINE_HORIZONTAL_PADDING = 12.dp
private const val MULTI_SINGER_PADDING_RATIO = 0.10f

private const val AUTO_SIZE_STEP_SP = 0.25f

private fun joinMainRomanizedWords(words: List<WordTimestamp>?): String? {
    if (words.isNullOrEmpty()) return null
    val sb = StringBuilder(words.size * 6)
    var hasMain = false
    for (i in 0 until words.size) {
        val word = words[i]
        if (!word.isBackground) {
            hasMain = true
            sb.append(romanizedSyllableText(word))
        }
    }
    return if (hasMain) sb.toString().trim() else null
}

private fun TextStyle.forDisplayedText(text: String): TextStyle =
    copy(
        fontFeatureSettings = "liga 0",
        letterSpacing = if (isJoiningScript(text)) 0.sp else letterSpacing,
        textDirection = if (isRtlText(text)) TextDirection.ContentOrRtl else TextDirection.ContentOrLtr,
    )

@Composable
private fun AnimatedAlphaSafeText(
    text: String,
    style: TextStyle,
    textColor: Color,
    alpha: () -> Float,
    lineColor: ColorProducer,
    modifier: Modifier = Modifier,
) {
    if (remember(text) { isJoiningScript(text) }) {
        val opaqueStyle = remember(style, textColor) { style.copy(color = textColor) }
        Text(
            text = text,
            style = opaqueStyle,
            modifier =
                modifier.graphicsLayer {
                    val a = alpha().coerceIn(0f, 1f)
                    this.alpha = a
                    compositingStrategy = if (a < 1f) CompositingStrategy.Offscreen else CompositingStrategy.Auto
                },
        )
    } else {
        Text(
            text = text,
            style = style,
            color = lineColor,
            modifier = modifier,
        )
    }
}

@Composable
private fun LyricsBgReveal(
    visible: Boolean,
    bgBeforeMain: Boolean,
    alignment: TextAlign = TextAlign.Start,
    onBgMeasured: (measuredH: Int, reportedH: Int) -> Unit = { _, _ -> },
    onLayoutShift: (Float) -> Unit = {},
    mainTranslationY: () -> Float = { 0f },
    durationMs: () -> Long = { 400L },
    zeta: () -> Float = { SPRING_ZETA_DEFAULT },
    isStaging: () -> Boolean = { false },
    staggerDelayMs: () -> Int = { 0 },
    content: @Composable () -> Unit,
) {
    val lastLayoutH = remember { intArrayOf(if (visible) -1 else 0) }
    val alpha = remember { Animatable(if (visible) 1f else 0f) }
    val progress = remember { Animatable(if (visible) 1f else 0f) }
    LaunchedEffect(visible) {
        while (isStaging()) {
            withFrameNanos { }
        }
        val waitMs = staggerDelayMs().coerceAtLeast(0)
        val baseDuration = durationMs().coerceAtLeast(1L)
        val spring = lyPlusSpringFor(baseDuration, zeta())
        val inScaleMs = spring.totalMs.roundToInt().coerceAtLeast(1)
        val inAlphaMs = (baseDuration.toFloat() * 0.95f).roundToInt().coerceIn(300, 450)
        val outMs = (baseDuration.toFloat() * 0.8f).roundToInt().coerceIn(260, 360)

        withLyricsMotion {
            if (visible) {
                val scaleEasing = Easing { f -> spring.value(f * spring.totalMs) }
                launch {
                    alpha.animateTo(
                        targetValue = 1f,
                        animationSpec = tween(durationMillis = inAlphaMs, delayMillis = waitMs, easing = LinearOutSlowInEasing),
                    )
                }
                progress.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(durationMillis = inScaleMs, delayMillis = waitMs, easing = scaleEasing),
                )
            } else {
                launch {
                    alpha.animateTo(
                        targetValue = 0f,
                        animationSpec = tween(durationMillis = outMs, delayMillis = waitMs, easing = FastOutSlowInEasing),
                    )
                }
                progress.animateTo(
                    targetValue = 0f,
                    animationSpec = tween(durationMillis = outMs, delayMillis = waitMs, easing = FastOutSlowInEasing),
                )
            }
        }
    }
    val currentVisible by rememberUpdatedState(visible)
    val hidden by remember {
        derivedStateOf {
            !currentVisible &&
                alpha.value <= 0f &&
                progress.value <= 0f &&
                (!bgBeforeMain || abs(mainTranslationY()) < 0.5f)
        }
    }
    val pivotX =
        when (alignment) {
            TextAlign.Center, TextAlign.Justify -> 0.5f
            TextAlign.Right, TextAlign.End -> 1f
            else -> 0f
        }
    Box(
        modifier =
            Modifier
                .layout { measurable, constraints ->
                    val placeable = measurable.measure(constraints)
                    val reportedH = (placeable.height * progress.value.coerceIn(0f, 1f)).roundToInt()
                    onBgMeasured(placeable.height, reportedH)
                    if (lastLayoutH[0] >= 0 && lastLayoutH[0] != reportedH) {
                        onLayoutShift((reportedH - lastLayoutH[0]).toFloat())
                    }
                    lastLayoutH[0] = reportedH
                    layout(placeable.width, reportedH) {
                        if (!hidden) {
                            placeable.place(0, 0)
                        }
                    }
                }.graphicsLayer {
                    this.alpha = alpha.value.coerceIn(0f, 1f)
                    val p = progress.value
                    val scale = (0.8f + 0.2f * p).coerceAtLeast(0f)
                    scaleX = scale
                    scaleY = scale
                    transformOrigin = TransformOrigin(pivotX, 0f)
                    // mainTranslationY is 0 here because reportedH animates directly; avoid jumping
                    // up by -measuredHeight on frame 0 when visible turns false.
                    translationY = if (bgBeforeMain) mainTranslationY() else 0f
                    clip = bgBeforeMain && p < 0.999f
                },
    ) {
        content()
    }
}

internal fun LyricsEntry.hasTimedRomanization(): Boolean =
    words?.any { !it.isBackground && !it.isLineTimed } == true &&
        romanizedWords?.any { !it.isBackground && !it.isLineTimed } == true

internal data class LineLook(
    val alpha: Float,
    val translationAlpha: Float,
    val focusedAlpha: Float,
    val visibility: Float,
    val scale: Float,
)

private const val LINE_VISIBILITY_MS = 250

@Stable
internal class LineLookState(
    initial: LineLook,
) {
    private class Segment(
        val from: LineLook,
        val to: LineLook,
        val alphaMs: Int,
        val scaleMs: Int,
        val clock: Animatable<Float, AnimationVector1D>,
    )

    private var segment by mutableStateOf(Segment(initial, initial, 1, 1, Animatable(0f)))

    private fun fraction(
        clockMs: Float,
        durationMs: Int,
    ): Float = FastOutSlowInEasing.transform((clockMs / durationMs.coerceAtLeast(1)).coerceIn(0f, 1f))

    // Reads the clock only while this value moves, so draw blocks that use a settled value do not re-record every frame.
    private fun Segment.mix(
        a: Float,
        b: Float,
        durationMs: Int,
    ): Float = if (a == b) b else a + (b - a) * fraction(clock.value, durationMs)

    val alpha: Float
        get() = segment.run { mix(from.alpha, to.alpha, alphaMs) }
    val translationAlpha: Float
        get() = segment.run { mix(from.translationAlpha, to.translationAlpha, alphaMs) }
    val focusedAlpha: Float
        get() = segment.run { mix(from.focusedAlpha, to.focusedAlpha, alphaMs) }
    val visibility: Float
        get() = segment.run { mix(from.visibility, to.visibility, LINE_VISIBILITY_MS) }
    val scale: Float
        get() = segment.run { mix(from.scale, to.scale, scaleMs) }

    private fun current(): LineLook = LineLook(alpha, translationAlpha, focusedAlpha, visibility, scale)

    fun snapTo(target: LineLook) {
        if (segment.to == target && segment.from == target) return
        segment = Segment(target, target, 1, 1, Animatable(1f))
    }

    suspend fun animateTo(
        target: LineLook,
        alphaMs: Int,
        scaleMs: Int,
    ) {
        if (segment.to == target) return
        val clock = Animatable(0f)
        segment = Segment(current(), target, alphaMs, scaleMs, clock)
        val total = max(max(alphaMs, scaleMs), LINE_VISIBILITY_MS)
        withLyricsMotion {
            clock.animateTo(total.toFloat(), tween(total, easing = LinearEasing))
        }
    }
}

@Composable
internal fun InlineLyricsLine(
    entry: LyricsEntry,
    isActive: Boolean,
    signedDistance: Int = 0,
    distance: Int,
    staggerDelayMs: Long = 0L,
    currentPosition: () -> Long,
    adjustedEndTimeMs: Long?,
    isAutoScrollEnabled: Boolean,
    isLrcSynced: Boolean,
    onSeek: () -> Unit,
    onLongClick: (() -> Unit)? = null,
    alignment: TextAlign,
    hasMultipleSingers: Boolean = false,
    isSelected: Boolean = false,
    selectionShape: RoundedCornerShape = RoundedCornerShape(12.dp),
    isSelectionMode: Boolean = false,
    textSizeMultiplier: Float = 1.0f,
    textColor: Color = Color.White,
    textMeasurer: TextMeasurer,
    isInteractive: Boolean = true,
    isPlaying: Boolean = true,
    isFrozen: Boolean = false,
    isPlusLighter: Boolean = false,
    translationShimmer: State<Float>? = null,
    backgroundTranslationShimmer: State<Float>? = null,
    legacyBlurPx: Float = 0f,
    fadeBlurFromSharp: Boolean = false,
    onSettledChanged: ((Boolean) -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val animStyle =
        remember(Settings.shared.lyricsAnimationStyle) {
            LyricsAnimationStyle.fromString(Settings.shared.lyricsAnimationStyle)
        }
    val isRomanizationEnabled = Settings.shared.isLyricsRomanizationActive
    val showOriginalLyrics = Settings.shared.lyricsShowOriginalLyrics
    val hasTimedRoman = remember(entry) { entry.hasTimedRomanization() }
    val origWords =
        remember(entry.words) {
            entry.words
                ?.filter { !it.isBackground && !it.isLineTimed && it.endTime > it.startTime }
                ?.takeIf { it.isNotEmpty() }
        }
    val origMainText =
        remember(entry.text, entry.words) {
            joinMainRomanizedWords(entry.words)
                ?.takeIf { it.isNotEmpty() }
                ?: entry.text
        }
    val rawRomanMainWords =
        remember(entry.romanizedWords) {
            entry.romanizedWords
                ?.filter { !it.isBackground && !it.isLineTimed && it.endTime > it.startTime }
                ?.takeIf { it.isNotEmpty() }
        }
    val cleanedRomanText =
        remember(entry.romanizedText, entry.romanizedWords) {
            joinMainRomanizedWords(entry.romanizedWords)
                ?: entry.romanizedText?.replace('\u00A0', ' ')?.trim()
        }
    val roman =
        remember(cleanedRomanText, entry.text, origMainText, isRomanizationEnabled) {
            if (isRomanizationEnabled) {
                cleanedRomanText?.takeIf {
                    it.isNotBlank() &&
                        !isSameLyricsText(it, entry.text) &&
                        !isSameLyricsText(it, origMainText)
                }
            } else {
                null
            }
        }
    val romanizeAsMain = isRomanizationEnabled && Settings.shared.lyricsRomanizeAsMain && roman != null
    val mainText = if (romanizeAsMain) roman else entry.text
    val allWords = if (romanizeAsMain) entry.romanizedWords else entry.words
    val mainWords =
        remember(allWords) {
            allWords
                ?.filter { !it.isBackground && !it.isLineTimed && it.endTime > it.startTime }
                ?.takeIf { it.isNotEmpty() }
        }
    val bgWords =
        remember(allWords) {
            allWords
                ?.filter { it.isBackground && !it.isLineTimed && it.endTime > it.startTime }
                ?.map { it.copy(text = it.text.replace("(", "").replace(")", "")) }
                ?.takeIf { it.isNotEmpty() }
        }
    val rawBgWordsForText =
        remember(allWords) {
            allWords
                ?.filter { it.isBackground }
                ?.map { it.copy(text = it.text.replace("(", "").replace(")", "")) }
                ?.takeIf { it.isNotEmpty() }
        }
    val hasBg = rawBgWordsForText != null || !entry.backgroundText.isNullOrBlank()
    val hasRealWords = !mainWords.isNullOrEmpty() || !bgWords.isNullOrEmpty()
    val hasWordAnimLayout = isLrcSynced && animStyle != LyricsAnimationStyle.NONE && hasRealWords
    val isWordAnimEnabled = hasWordAnimLayout && !isFrozen

    val colorScheme = MaterialTheme.colorScheme
    val alwaysShowBackgroundLines = Settings.shared.lyricsAlwaysShowBackgroundLines
    val lyricsTextSize = Settings.shared.lyricsTextSize * textSizeMultiplier
    val lyricsLineSpacing = Settings.shared.lyricsLineSpacing

    // Word-by-word highlighting needs lower line opacity for readability.
    val compactLines = LocalCompactPlayerLyrics.current
    val unlitAlpha =
        if (compactLines) {
            0.58f
        } else if (isPlusLighter) {
            0.2f
        } else {
            0.35f
        }
    val targetFocusedAlpha = unlitAlpha
    val targetAlpha = if (isActive) 1f else unlitAlpha
    val targetTranslationAlpha = if (isActive) 0.5f else unlitAlpha

    val staggerDurationMs = (750 + staggerDelayMs).toInt()
    val scaleStaggerDurationMs = (800 + staggerDelayMs * 2).toInt()
    val targetScale =
        if (isActive || isSelectionMode) {
            1.0f
        } else if (isLrcSynced) {
            when (distance) {
                0, 1 -> 0.97f
                2, 3 -> 0.93f
                4 -> 0.90f
                else -> 0.85f
            }
        } else {
            0.92f
        }
    val lineLookTarget =
        LineLook(
            alpha = targetAlpha,
            translationAlpha = targetTranslationAlpha,
            focusedAlpha = targetFocusedAlpha,
            visibility = if (alwaysShowBackgroundLines || isActive || isSelectionMode) 1f else 0f,
            // Scale is animated independently by animatedScale above; keeping it constant here
            // stops distant lines (distance 4+) from resetting lineSettled and dropping blur.
            scale = 1f,
        )
    val lineLook = remember(entry) { LineLookState(lineLookTarget) }
    // Animate distance/active scale independently on the GPU so frozen blurred rows still scale up
    // and down smoothly as they approach or leave the active line without snapping or dropping blur.
    val animatedScale = remember(entry) { Animatable(targetScale) }
    LaunchedEffect(animatedScale, targetScale) {
        if (animatedScale.value != targetScale) {
            withLyricsMotion {
                animatedScale.animateTo(
                    targetValue = targetScale,
                    animationSpec = tween(
                        durationMillis = scaleStaggerDurationMs.coerceAtLeast(350),
                        easing = FastOutSlowInEasing,
                    ),
                )
            }
        }
    }
    LaunchedEffect(lineLook, lineLookTarget, isFrozen) {
        val needsLookTransition =
            lineLook.alpha != lineLookTarget.alpha ||
                lineLook.translationAlpha != lineLookTarget.translationAlpha ||
                lineLook.focusedAlpha != lineLookTarget.focusedAlpha ||
                lineLook.visibility != lineLookTarget.visibility
        if (isFrozen || !needsLookTransition) {
            lineLook.snapTo(lineLookTarget)
            onSettledChanged?.invoke(true)
        } else {
            onSettledChanged?.invoke(false)
            lineLook.animateTo(lineLookTarget, staggerDurationMs, scaleStaggerDurationMs)
            onSettledChanged?.invoke(true)
        }
    }
    val lineColor = remember(textColor, lineLook) { ColorProducer { textColor.copy(alpha = lineLook.alpha) } }
    val isWordSynced = isWordAnimEnabled && !mainWords.isNullOrEmpty()
    val isActiveNow by rememberUpdatedState(isActive)
    val lineColorProvider: () -> Color =
        remember(textColor, lineLook, isWordSynced) {
            {
                val a = if (isWordSynced && isActiveNow) lineLook.focusedAlpha else lineLook.alpha
                textColor.copy(alpha = a)
            }
        }
    val focusedAlphaProvider: () -> Float = remember(lineLook) { { lineLook.focusedAlpha } }
    val translationColor =
        remember(textColor, lineLook) { ColorProducer { textColor.copy(alpha = lineLook.translationAlpha) } }

    val displayedMainText = mainText.orEmpty()
    val isRtlContent =
        remember(displayedMainText, entry.text) {
            isRtlText(displayedMainText) || isRtlText(entry.text)
        }
    val hasJoiningScript = remember(displayedMainText) { isJoiningScript(displayedMainText) }

    val layoutDirection = LocalLayoutDirection.current
    val isVisuallyRightAligned =
        when (alignment) {
            TextAlign.Right -> true
            TextAlign.Left -> false
            TextAlign.Center, TextAlign.Justify -> false
            TextAlign.End -> if (isRtlContent) false else layoutDirection != LayoutDirection.Rtl
            else -> if (isRtlContent) true else layoutDirection == LayoutDirection.Rtl
        }

    val visualAlignment =
        when {
            alignment == TextAlign.Center || alignment == TextAlign.Justify -> TextAlign.Center
            isVisuallyRightAligned -> TextAlign.Right
            else -> TextAlign.Left
        }

    val bodyStyle = MaterialTheme.typography.bodyLarge
    val mainStyle =
        remember(lyricsTextSize, lyricsLineSpacing, hasJoiningScript, visualAlignment, isRtlContent, bodyStyle) {
            TextStyle(
                fontSize = lyricsTextSize.sp,
                fontWeight = FontWeight.Bold,
                lineHeight = (lyricsTextSize * lyricsLineSpacing).sp,
                letterSpacing = if (hasJoiningScript) 0.sp else (-0.5).sp,
                textAlign = visualAlignment,
                textDirection = if (isRtlContent) TextDirection.ContentOrRtl else TextDirection.ContentOrLtr,
                fontFamily = bodyStyle.fontFamily,
                localeList = bodyStyle.localeList,
                fontFeatureSettings = "liga 0",
                textMotion = TextMotion.Animated,
                lineHeightStyle =
                    LineHeightStyle(
                        alignment = LineHeightStyle.Alignment.Center,
                        trim = LineHeightStyle.Trim.Both,
                    ),
            )
        }

    val bgStyle =
        remember(mainStyle, lyricsTextSize, lyricsLineSpacing) {
            mainStyle.copy(
                fontSize = (lyricsTextSize * 0.62f).sp,
                lineHeight = (lyricsTextSize * 0.62f * lyricsLineSpacing).sp,
            )
        }

    val romanBgStyle =
        remember(bgStyle, lyricsTextSize, lyricsLineSpacing) {
            bgStyle.copy(
                fontSize = (lyricsTextSize * 0.48f).sp,
                lineHeight = (lyricsTextSize * 0.48f * lyricsLineSpacing).sp,
            )
        }

    val bgText =
        remember(rawBgWordsForText, entry.backgroundText) {
            val selectedBackgroundText =
                rawBgWordsForText
                    ?.joinToString("") { romanizedSyllableText(it) }
                    ?.trim()
                    ?.takeIf(String::isNotBlank)
            combineBackgroundText(
                listOf(selectedBackgroundText ?: entry.backgroundText),
            )
        }

    val bgDisplayStyle = remember(bgStyle, bgText) { bgStyle.forDisplayedText(bgText) }

    val hAlign =
        when (visualAlignment) {
            TextAlign.Center -> Alignment.CenterHorizontally
            TextAlign.Right -> if (layoutDirection == LayoutDirection.Rtl) Alignment.Start else Alignment.End
            else -> if (layoutDirection == LayoutDirection.Rtl) Alignment.End else Alignment.Start
        }

    val pivotX =
        when (visualAlignment) {
            TextAlign.Center -> 0.5f
            TextAlign.Right -> 1f
            else -> 0f
        }

    Box(
        modifier =
            modifier
                .fillMaxWidth()
                .then(
                    if (isSelected) {
                        Modifier
                            .background(
                                color = colorScheme.primary.copy(alpha = 0.15f),
                                shape = selectionShape,
                            ).clip(selectionShape)
                    } else {
                        Modifier
                    },
                ).then(
                    if (isInteractive) {
                        Modifier
                            .heightIn(min = 48.dp)
                            .combinedClickable(role = Role.Button, onClick = onSeek, onLongClick = onLongClick)
                            .semantics {
                                if (isSelectionMode) selected = isSelected
                            }
                    } else {
                        Modifier
                    },
                ).padding(horizontal = LYRICS_LINE_HORIZONTAL_PADDING, vertical = if (compactLines) 2.dp else 12.dp),
        contentAlignment =
            when (visualAlignment) {
                TextAlign.Center -> Alignment.Center
                TextAlign.Right -> if (layoutDirection == LayoutDirection.Rtl) Alignment.CenterStart else Alignment.CenterEnd
                else -> if (layoutDirection == LayoutDirection.Rtl) Alignment.CenterEnd else Alignment.CenterStart
            },
    ) {
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .graphicsLayer {
                        val s = animatedScale.value
                        scaleX = s
                        scaleY = s
                        transformOrigin = TransformOrigin(pivotX, 0.5f)
                    }.then(
                        if (hasMultipleSingers) {
                            Modifier.layout { measurable, constraints ->
                                val totalW = constraints.maxWidth
                                val sidePx = (totalW * MULTI_SINGER_PADDING_RATIO).roundToInt()
                                val centerPx = sidePx / 2
                                val (leftPx, rightPx) =
                                    when (visualAlignment) {
                                        TextAlign.Left -> 0 to sidePx
                                        TextAlign.Right -> sidePx to 0
                                        TextAlign.Center -> centerPx to centerPx
                                        else -> 0 to 0
                                    }
                                val horizInset = leftPx + rightPx
                                val childMaxW = (totalW - horizInset).coerceAtLeast(0)
                                val childMinW = (constraints.minWidth - horizInset).coerceIn(0, childMaxW)
                                val placeable =
                                    measurable.measure(constraints.copy(minWidth = childMinW, maxWidth = childMaxW))
                                layout(totalW, placeable.height) {
                                    placeable.place(leftPx, 0)
                                }
                            }
                        } else {
                            Modifier
                        },
                    ),
            horizontalAlignment = hAlign,
        ) {
            val bgMargin = 16.dp
            val bgBeforeMain =
                remember(allWords, rawBgWordsForText, entry.attachToNext) {
                    val mainStart = allWords?.firstOrNull { !it.isBackground }?.startTime
                    val bgStart = rawBgWordsForText?.firstOrNull()?.startTime
                    entry.attachToNext || (mainStart != null && bgStart != null && bgStart < mainStart)
                }

            val romanizeAsMainSetting = isRomanizationEnabled && Settings.shared.lyricsRomanizeAsMain
            val showTranslations = Settings.shared.lyricsShowTranslations
            val translated =
                remember(entry.translatedText, entry.text, origMainText, roman, showTranslations) {
                    entry.translatedText?.replace('\u00A0', ' ')?.trim()?.takeIf {
                        showTranslations &&
                            it.isNotBlank() &&
                            !isSameLyricsText(it, entry.text) &&
                            !isSameLyricsText(it, origMainText) &&
                            !isSameLyricsText(it, roman)
                    }
                }

            val romanMainWords = remember(roman, rawRomanMainWords) { if (roman != null) rawRomanMainWords else null }
            val romanBgWords =
                remember(roman, entry.romanizedWords) {
                    entry.romanizedWords
                        ?.filter { it.isBackground && !it.isLineTimed && it.endTime > it.startTime }
                        ?.map { it.copy(text = it.text.replace("(", "").replace(")", "")) }
                        ?.takeIf { it.isNotEmpty() }
                }
            val rawRomanBgWordsForText =
                remember(roman, entry.romanizedWords) {
                    entry.romanizedWords
                        ?.filter { it.isBackground }
                        ?.map { it.copy(text = it.text.replace("(", "").replace(")", "")) }
                        ?.takeIf { it.isNotEmpty() }
                }
            val romanMainText = roman.orEmpty()
            val romanBgText =
                remember(rawRomanBgWordsForText, bgText) {
                    rawRomanBgWordsForText
                        ?.joinToString("") { romanizedSyllableText(it) }
                        ?.trim()
                        ?.takeIf { !isSameLyricsText(it, bgText) }
                        ?: ""
                }
            val backgroundTranslated =
                remember(entry.backgroundTranslatedText, bgText, romanBgText, showTranslations) {
                    entry.backgroundTranslatedText?.replace('\u00A0', ' ')?.trim()?.takeIf {
                        showTranslations && it.isNotBlank() &&
                            !isSameLyricsText(it, bgText) && !isSameLyricsText(it, romanBgText)
                    }
                }
            val backgroundTranslationStyle =
                remember(romanBgStyle, backgroundTranslated) {
                    backgroundTranslated?.let { romanBgStyle.forDisplayedText(it) }
                }
            val origDisplayStyle = remember(bgStyle, entry.text) { bgStyle.forDisplayedText(entry.text) }
            val romanMainStyle = remember(bgStyle, romanMainText) { bgStyle.forDisplayedText(romanMainText) }
            val romanBgDisplayStyle = remember(romanBgStyle, romanBgText) { romanBgStyle.forDisplayedText(romanBgText) }
            val translatedStyle = remember(bgStyle, translated) { translated?.let { bgStyle.forDisplayedText(it) } }
            val staticMainStyle = remember(mainStyle) { mainStyle.copy(textMotion = TextMotion.Static) }
            val staticBgDisplayStyle = remember(bgDisplayStyle) { bgDisplayStyle.copy(textMotion = TextMotion.Static) }
            val staticOrigDisplayStyle = remember(origDisplayStyle) { origDisplayStyle.copy(textMotion = TextMotion.Static) }
            val staticRomanMainStyle = remember(romanMainStyle) { romanMainStyle.copy(textMotion = TextMotion.Static) }
            val staticRomanBgDisplayStyle = remember(romanBgDisplayStyle) { romanBgDisplayStyle.copy(textMotion = TextMotion.Static) }
            val staticTranslatedStyle = remember(translatedStyle, bgStyle) {
                (translatedStyle ?: bgStyle).copy(textMotion = TextMotion.Static)
            }
            val staticBgTranslationStyle = remember(backgroundTranslationStyle, romanBgStyle) {
                (backgroundTranslationStyle ?: romanBgStyle).copy(textMotion = TextMotion.Static)
            }

            val isSyllableRomanizationActive =
                hasWordAnimLayout &&
                    !mainWords.isNullOrEmpty() &&
                    roman != null &&
                    hasTimedRoman &&
                    Settings.shared.lyricsSyllableRomanizationEnabled &&
                    (!romanizeAsMain || showOriginalLyrics)

            val showRomanBg = !romanizeAsMainSetting && roman != null && romanBgText.isNotBlank()

            val useLegacyBlur = !isActive && legacyBlurPx > 0.5f

            val mainContent: @Composable () -> Unit = {
                Box(Modifier.lyricsTranslationShimmer(translationShimmer, colorScheme.primary)) {
                    if (useLegacyBlur) {
                        LegacyBlurredText(
                            text = mainText,
                            style = mainStyle,
                            baseColor = textColor,
                            color = lineColorProvider,
                            alignment = visualAlignment,
                            blurPx = legacyBlurPx,
                            fadeFromSharp = fadeBlurFromSharp,
                            textMeasurer = textMeasurer,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    } else if (isWordAnimEnabled && !mainWords.isNullOrEmpty()) {
                        WordLevelLyrics(
                            mainText = mainText,
                            words = mainWords,
                            isActiveLine = isActive,
                            positionProvider = currentPosition,
                            adjustedEndTimeMs = adjustedEndTimeMs,
                            lyricStyle = mainStyle,
                            lineColor = lineColorProvider,
                            expressiveAccent = textColor,
                            isBackground = false,
                            focusedAlpha = focusedAlphaProvider,
                            alignment = visualAlignment,
                            textMeasurer = textMeasurer,
                            isPlaying = isPlaying,
                            animationStyle = animStyle,
                            romanizedWords = if (romanizeAsMain) origWords.takeIf { showOriginalLyrics } else romanMainWords,
                            romanizedText = if (romanizeAsMain) entry.text.takeIf { showOriginalLyrics } else roman,
                            showSyllableRomanization = isSyllableRomanizationActive,
                            prewarmMasks = isActive || signedDistance in -1..1,
                        )
                    } else if (isSyllableRomanizationActive && !mainWords.isNullOrEmpty()) {
                        StaticSyllableRomanizedLyrics(
                            mainText = mainText,
                            words = mainWords,
                            lyricStyle = mainStyle,
                            lineColor = lineColorProvider,
                            expressiveAccent = textColor,
                            alignment = visualAlignment,
                            textMeasurer = textMeasurer,
                            romanizedWords = if (romanizeAsMain) origWords.takeIf { showOriginalLyrics } else romanMainWords,
                            romanizedText = if (romanizeAsMain) entry.text.takeIf { showOriginalLyrics } else roman,
                        )
                    } else if (hasJoiningScript) {
                        AnimatedAlphaSafeText(
                            text = mainText,
                            style = mainStyle,
                            textColor = textColor,
                            alpha = { lineLook.alpha },
                            lineColor = lineColor,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    } else {
                        Text(
                            text = mainText,
                            style = staticMainStyle,
                            color = lineColor,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }

            val bgContent: @Composable () -> Unit = {
                if ((hasBg && bgText.isNotBlank()) || showRomanBg) {
                    LyricsBgReveal(
                        visible = alwaysShowBackgroundLines || isActive || isSelectionMode,
                        bgBeforeMain = bgBeforeMain,
                        alignment = visualAlignment,
                        onBgMeasured = { _, _ -> },
                        onLayoutShift = { },
                        mainTranslationY = { 0f },
                        durationMs = { 400L },
                        zeta = { SPRING_ZETA_DEFAULT },
                        isStaging = { false },
                        staggerDelayMs = { 0 },
                    ) {
                        Column(
                            modifier =
                                Modifier
                                    .padding(
                                        top = if (bgBeforeMain) 0.dp else bgMargin,
                                        bottom = if (bgBeforeMain) bgMargin else 0.dp,
                                    ).graphicsLayer {
                                        alpha = (0.8f * lineLook.visibility).coerceAtLeast(0.65f)
                                        clip = false
                                    },
                        ) {
                            if (hasBg && bgText.isNotBlank()) {
                                Box(Modifier.lyricsTranslationShimmer(backgroundTranslationShimmer, colorScheme.primary)) {
                                    if (isWordAnimEnabled && !bgWords.isNullOrEmpty()) {
                                        WordLevelLyrics(
                                            mainText = bgText,
                                            words = bgWords,
                                            isActiveLine = isActive,
                                            positionProvider = currentPosition,
                                            adjustedEndTimeMs = adjustedEndTimeMs,
                                            lyricStyle = bgDisplayStyle,
                                            lineColor = lineColorProvider,
                                            expressiveAccent = textColor,
                                            isBackground = true,
                                            focusedAlpha = focusedAlphaProvider,
                                            alignment = visualAlignment,
                                            textMeasurer = textMeasurer,
                                            isPlaying = isPlaying,
                                            animationStyle = animStyle,
                                        )
                                    } else {
                                        Text(
                                            text = bgText,
                                            style = staticBgDisplayStyle,
                                            color = lineColor,
                                            modifier = Modifier.fillMaxWidth(),
                                        )
                                    }
                                }
                            }
                            if (showRomanBg) {
                                Box(
                                    modifier =
                                        Modifier
                                            .fillMaxWidth()
                                            .padding(top = if (hasBg && bgText.isNotBlank()) 4.dp else 0.dp),
                                ) {
                                    if (isWordAnimEnabled && !romanBgWords.isNullOrEmpty()) {
                                        WordLevelLyrics(
                                            mainText = romanBgText,
                                            words = romanBgWords,
                                            isActiveLine = isActive,
                                            positionProvider = currentPosition,
                                            adjustedEndTimeMs = adjustedEndTimeMs,
                                            lyricStyle = romanBgDisplayStyle,
                                            lineColor = lineColorProvider,
                                            expressiveAccent = textColor,
                                            isBackground = true,
                                            focusedAlpha = focusedAlphaProvider,
                                            alignment = visualAlignment,
                                            textMeasurer = textMeasurer,
                                            animationStyle = animStyle,
                                            isPlaying = isPlaying,
                                        )
                                    } else {
                                        Text(
                                            text = romanBgText,
                                            style = staticRomanBgDisplayStyle,
                                            color = lineColor,
                                            modifier = Modifier.fillMaxWidth(),
                                        )
                                    }
                                }
                            }
                            if (backgroundTranslated != null) {
                                Text(
                                    text = backgroundTranslated,
                                    style = staticBgTranslationStyle,
                                    color = translationColor,
                                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                                )
                            }
                        }
                    }
                }
            }
            val romanMainContent: @Composable () -> Unit = {
                if (!isSyllableRomanizationActive) {
                    if (romanizeAsMainSetting && roman != null && showOriginalLyrics) {
                        Box(
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .padding(top = 4.dp),
                        ) {
                            if (useLegacyBlur) {
                                LegacyBlurredText(
                                    text = entry.text,
                                    style = origDisplayStyle,
                                    baseColor = textColor,
                                    color = lineColorProvider,
                                    alignment = visualAlignment,
                                    blurPx = legacyBlurPx,
                                    fadeFromSharp = fadeBlurFromSharp,
                                    textMeasurer = textMeasurer,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            } else if (isWordAnimEnabled && !origWords.isNullOrEmpty()) {
                                WordLevelLyrics(
                                    mainText = entry.text,
                                    words = origWords,
                                    isActiveLine = isActive,
                                    positionProvider = currentPosition,
                                    adjustedEndTimeMs = adjustedEndTimeMs,
                                    lyricStyle = origDisplayStyle,
                                    lineColor = lineColorProvider,
                                    expressiveAccent = textColor,
                                    isBackground = false,
                                    focusedAlpha = focusedAlphaProvider,
                                    alignment = visualAlignment,
                                    textMeasurer = textMeasurer,
                                    animationStyle = animStyle,
                                    isPlaying = isPlaying,
                                )
                            } else if (remember(entry.text) { isJoiningScript(entry.text) }) {
                                AnimatedAlphaSafeText(
                                    text = entry.text,
                                    style = origDisplayStyle,
                                    textColor = textColor,
                                    alpha = { lineLook.alpha },
                                    lineColor = lineColor,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            } else {
                                Text(
                                    text = entry.text,
                                    style = staticOrigDisplayStyle,
                                    color = lineColor,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        }
                    } else if (!romanizeAsMainSetting && roman != null && romanMainText.isNotBlank()) {
                        Box(
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .padding(top = 4.dp),
                        ) {
                            if (useLegacyBlur) {
                                LegacyBlurredText(
                                    text = romanMainText,
                                    style = romanMainStyle,
                                    baseColor = textColor,
                                    color = lineColorProvider,
                                    alignment = visualAlignment,
                                    blurPx = legacyBlurPx,
                                    fadeFromSharp = fadeBlurFromSharp,
                                    textMeasurer = textMeasurer,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            } else if (isWordAnimEnabled && !romanMainWords.isNullOrEmpty()) {
                                WordLevelLyrics(
                                    mainText = romanMainText,
                                    words = romanMainWords,
                                    isActiveLine = isActive,
                                    positionProvider = currentPosition,
                                    adjustedEndTimeMs = adjustedEndTimeMs,
                                    lyricStyle = romanMainStyle,
                                    lineColor = lineColorProvider,
                                    expressiveAccent = textColor,
                                    isBackground = false,
                                    focusedAlpha = focusedAlphaProvider,
                                    alignment = visualAlignment,
                                    textMeasurer = textMeasurer,
                                    animationStyle = animStyle,
                                    isPlaying = isPlaying,
                                )
                            } else {
                                Text(
                                    text = romanMainText,
                                    style = staticRomanMainStyle,
                                    color = lineColor,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        }
                    }
                }
            }

            val mainTranslationContent: @Composable () -> Unit = {
                if (translated != null) {
                    if (useLegacyBlur) {
                        LegacyBlurredText(
                            text = translated,
                            style = translatedStyle ?: bgStyle,
                            baseColor = textColor,
                            color = { translationColor() },
                            alignment = visualAlignment,
                            blurPx = legacyBlurPx,
                            fadeFromSharp = fadeBlurFromSharp,
                            textMeasurer = textMeasurer,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 4.dp),
                        )
                    } else {
                        Text(
                            text = translated,
                            style = staticTranslatedStyle,
                            color = translationColor,
                            textAlign = visualAlignment,
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .padding(top = 4.dp),
                        )
                    }
                }
            }

            if (bgBeforeMain) {
                bgContent()
                Column(horizontalAlignment = hAlign) {
                    mainContent()
                    romanMainContent()
                    mainTranslationContent()
                }
            } else {
                Column(horizontalAlignment = hAlign) {
                    mainContent()
                    romanMainContent()
                    mainTranslationContent()
                }
                bgContent()
            }
        }
    }
}
