package app.vitune.android.ui.screens.settings

import android.os.Build
import android.view.RoundedCorner
import android.view.View
import android.view.WindowInsets
import androidx.annotation.RequiresApi
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import app.vitune.android.preferences.PlayerPreferences
import app.vitune.android.ui.components.themed.Slider
import app.vitune.android.utils.center
import app.vitune.android.utils.color
import app.vitune.android.utils.secondary
import app.vitune.android.utils.semiBold
import app.vitune.core.ui.LocalAppearance
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

private const val MIN_CORNER_DP = 0f
private const val MAX_CORNER_DP = 64f
private val CALIBRATION_RED = Color(0xFFFF1744)
private val CALIBRATION_GREEN = Color(0xFF00E676)

@Composable
fun rememberDeviceCornerRadiusDp(): Float? {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return null
    val view = LocalView.current
    val density = LocalDensity.current.density
    var radiusDp by remember(view, density) {
        mutableStateOf(readDeviceCornerRadiusDp(view, density))
    }
    DisposableEffect(view, density) {
        radiusDp = readDeviceCornerRadiusDp(view, density)
        val listener = View.OnLayoutChangeListener { _, _, _, _, _, _, _, _, _ ->
            val updated = readDeviceCornerRadiusDp(view, density)
            if (updated != radiusDp) radiusDp = updated
        }
        view.addOnLayoutChangeListener(listener)
        onDispose { view.removeOnLayoutChangeListener(listener) }
    }
    return radiusDp
}

@RequiresApi(Build.VERSION_CODES.S)
private fun readDeviceCornerRadiusDp(view: View, density: Float): Float? {
    val insets = view.rootWindowInsets ?: return null
    return readRoundedCornerRadiusDp(insets, density)
}

@RequiresApi(Build.VERSION_CODES.S)
private fun readRoundedCornerRadiusDp(insets: WindowInsets, density: Float): Float? {
    if (density <= 0f) return null
    val tl = insets.getRoundedCorner(RoundedCorner.POSITION_TOP_LEFT)?.radius ?: 0
    val tr = insets.getRoundedCorner(RoundedCorner.POSITION_TOP_RIGHT)?.radius ?: 0
    val bl = insets.getRoundedCorner(RoundedCorner.POSITION_BOTTOM_LEFT)?.radius ?: 0
    val br = insets.getRoundedCorner(RoundedCorner.POSITION_BOTTOM_RIGHT)?.radius ?: 0
    val maxPx = maxOf(tl, tr, bl, br)
    return if (maxPx > 0) maxPx / density else null
}

@Composable
fun CornerRadiusCalibrationDialog(
    onDismiss: () -> Unit
) {
    val (colorPalette, typography) = LocalAppearance.current
    val deviceAutoDp = rememberDeviceCornerRadiusDp()

    var low by remember { mutableFloatStateOf(MIN_CORNER_DP) }
    var high by remember { mutableFloatStateOf(MAX_CORNER_DP) }
    val history = remember { mutableStateListOf<Pair<Float, Float>>() }

    val initialRadius = when {
        PlayerPreferences.playerCornerRadius >= 0f -> PlayerPreferences.playerCornerRadius
        deviceAutoDp != null -> deviceAutoDp
        else -> 24f
    }.coerceIn(MIN_CORNER_DP, MAX_CORNER_DP)

    var manualMode by remember { mutableStateOf(false) }
    var manualRadius by remember { mutableFloatStateOf(initialRadius) }

    var isCompleting by remember { mutableStateOf(false) }
    var settledRadius by remember { mutableFloatStateOf(initialRadius) }

    val guidedRadius = ((low + high) / 2f).roundToInt().toFloat()
    val activeRadius = if (manualMode) manualRadius else guidedRadius

    val contentAlpha by animateFloatAsState(
        targetValue = if (isCompleting) 0f else 1f,
        animationSpec = tween(durationMillis = 320, easing = FastOutSlowInEasing),
        label = "calibrationContentAlpha"
    )

    fun finishCalibration(finalRadius: Float) {
        val clamped = finalRadius.roundToInt().toFloat().coerceIn(MIN_CORNER_DP, MAX_CORNER_DP)
        settledRadius = clamped
        PlayerPreferences.playerCornerRadius = clamped
        isCompleting = true
    }

    LaunchedEffect(isCompleting) {
        if (isCompleting) {
            delay(850L)
            onDismiss()
        }
    }

    Dialog(
        onDismissRequest = { if (!isCompleting) onDismiss() },
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
        ) {
            // Red corner overlay outside the tested RoundedCornerShape
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .alpha(contentAlpha)
            ) {
                val radiusPx = activeRadius.dp.toPx().coerceAtLeast(0f)
                if (radiusPx > 0f) {
                    val fullRect = Path().apply {
                        addRect(Rect(Offset.Zero, size))
                    }
                    val innerRoundRect = Path().apply {
                        addRoundRect(
                            RoundRect(
                                rect = Rect(Offset.Zero, size),
                                cornerRadius = CornerRadius(radiusPx, radiusPx)
                            )
                        )
                    }
                    val cornersOnly = Path.combine(PathOperation.Difference, fullRect, innerRoundRect)
                    drawPath(path = cornersOnly, color = CALIBRATION_RED)
                }
            }

            // Main interactive controls (fade out on completion)
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier
                    .fillMaxSize()
                    .alpha(contentAlpha)
                    .padding(
                        androidx.compose.foundation.layout.WindowInsets.systemBars
                            .only(WindowInsetsSides.Vertical + WindowInsetsSides.Horizontal)
                            .asPaddingValues()
                    )
                    .padding(horizontal = 24.dp, vertical = 20.dp)
            ) {
                // Top bar: Close + mode switch
                Row(
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.10f))
                            .clickable(enabled = !isCompleting) { onDismiss() }
                    ) {
                        CrossGlyph(color = Color.White, strokeWidthDp = 2.2f, modifier = Modifier.size(16.dp))
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (deviceAutoDp != null && PlayerPreferences.playerCornerRadius >= 0f) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .background(Color.White.copy(alpha = 0.10f))
                                    .clickable(enabled = !isCompleting) {
                                        PlayerPreferences.playerCornerRadius = -1f
                                        settledRadius = deviceAutoDp
                                        isCompleting = true
                                    }
                                    .padding(horizontal = 14.dp, vertical = 8.dp)
                            ) {
                                BasicText(
                                    text = "Auto (${deviceAutoDp.roundToInt()} dp)",
                                    style = typography.xs.semiBold.color(Color.White)
                                )
                            }
                        }

                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(
                                    if (manualMode) colorPalette.accent.copy(alpha = 0.28f)
                                    else Color.White.copy(alpha = 0.10f)
                                )
                                .border(
                                    width = 1.dp,
                                    color = if (manualMode) colorPalette.accent else Color.White.copy(alpha = 0.18f),
                                    shape = RoundedCornerShape(50)
                                )
                                .clickable(enabled = !isCompleting) {
                                    if (!manualMode) manualRadius = guidedRadius
                                    manualMode = !manualMode
                                }
                                .padding(horizontal = 14.dp, vertical = 8.dp)
                        ) {
                            BasicText(
                                text = if (manualMode) "Guided mode" else "Manual slider",
                                style = typography.xs.semiBold.color(Color.White)
                            )
                        }
                    }
                }

                // Instructions + current test readout
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.widthIn(max = 420.dp)
                ) {
                    BasicText(
                        text = "Corner Radius Calibration",
                        style = typography.l.semiBold.center.color(Color.White)
                    )

                    BasicText(
                        text = if (manualMode) {
                            "Adjust the slider until the red corners just disappear behind your screen edges, then tap Okay."
                        } else {
                            "Look at the corners of your screen.\nTap ✕ if red is visible, or ✓ if no red can be seen."
                        },
                        style = typography.s.center.color(Color.White.copy(alpha = 0.78f))
                    )

                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(Color.White.copy(alpha = 0.10f))
                            .padding(horizontal = 16.dp, vertical = 8.dp)
                    ) {
                        BasicText(
                            text = if (manualMode) {
                                "Radius: ${manualRadius.roundToInt()} dp"
                            } else {
                                "Testing ${guidedRadius.roundToInt()} dp  ·  Range ${low.roundToInt()}–${high.roundToInt()} dp"
                            },
                            style = typography.xs.semiBold.color(Color.White)
                        )
                    }
                }

                // Bottom controls: Guided (2 guide images + Cross/Tick + Undo) OR Manual (Slider + Okay)
                if (!manualMode) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(18.dp),
                        modifier = Modifier.widthIn(max = 420.dp)
                    ) {
                        // Two guide images above the buttons
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            CornerGuideCard(
                                showRed = true,
                                label = "Red visible → Press ✕",
                                accentColor = CALIBRATION_RED,
                                typography = typography,
                                modifier = Modifier.weight(1f)
                            )
                            CornerGuideCard(
                                showRed = false,
                                label = "No red → Press ✓",
                                accentColor = CALIBRATION_GREEN,
                                typography = typography,
                                modifier = Modifier.weight(1f)
                            )
                        }

                        // Cross and Tick circular buttons
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(32.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(72.dp)
                                    .clip(CircleShape)
                                    .background(CALIBRATION_RED.copy(alpha = 0.22f))
                                    .border(2.dp, CALIBRATION_RED, CircleShape)
                                    .clickable(enabled = !isCompleting) {
                                        history.add(low to high)
                                        val nextHigh = guidedRadius
                                        high = nextHigh
                                        if (high - low <= 1f || history.size >= 6) {
                                            finishCalibration((low + high) / 2f)
                                        }
                                    }
                            ) {
                                CrossGlyph(
                                    color = CALIBRATION_RED,
                                    strokeWidthDp = 3.2f,
                                    modifier = Modifier.size(26.dp)
                                )
                            }

                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(72.dp)
                                    .clip(CircleShape)
                                    .background(CALIBRATION_GREEN.copy(alpha = 0.22f))
                                    .border(2.dp, CALIBRATION_GREEN, CircleShape)
                                    .clickable(enabled = !isCompleting) {
                                        history.add(low to high)
                                        val nextLow = guidedRadius
                                        low = nextLow
                                        if (high - low <= 1f || history.size >= 6) {
                                            finishCalibration((low + high) / 2f)
                                        }
                                    }
                            ) {
                                CheckGlyph(
                                    color = CALIBRATION_GREEN,
                                    strokeWidthDp = 3.2f,
                                    modifier = Modifier.size(28.dp)
                                )
                            }
                        }

                        // Undo button
                        val canUndo = history.isNotEmpty() && !isCompleting
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(Color.White.copy(alpha = if (canUndo) 0.14f else 0.05f))
                                .clickable(enabled = canUndo) {
                                    val prev = history.removeAt(history.lastIndex)
                                    low = prev.first
                                    high = prev.second
                                }
                                .padding(horizontal = 20.dp, vertical = 10.dp)
                        ) {
                            BasicText(
                                text = "Undo",
                                style = typography.s.semiBold.color(
                                    Color.White.copy(alpha = if (canUndo) 1f else 0.35f)
                                )
                            )
                        }
                    }
                } else {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 420.dp)
                    ) {
                        Slider(
                            state = manualRadius,
                            setState = { manualRadius = it },
                            onSlideComplete = { manualRadius = manualRadius.roundToInt().toFloat() },
                            range = MIN_CORNER_DP..MAX_CORNER_DP,
                            modifier = Modifier.fillMaxWidth()
                        )

                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(colorPalette.accent)
                                .clickable(enabled = !isCompleting) {
                                    finishCalibration(manualRadius)
                                }
                                .padding(horizontal = 36.dp, vertical = 12.dp)
                        ) {
                            BasicText(
                                text = "Okay",
                                style = typography.s.semiBold.color(colorPalette.onAccent)
                            )
                        }
                    }
                }
            }

            // Completion tick overlay
            AnimatedVisibility(
                visible = isCompleting,
                enter = fadeIn(tween(300, delayMillis = 150)) + scaleIn(
                    initialScale = 0.7f,
                    animationSpec = tween(350, delayMillis = 150, easing = FastOutSlowInEasing)
                ),
                exit = fadeOut(tween(200)),
                modifier = Modifier.align(Alignment.Center)
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(92.dp)
                            .clip(CircleShape)
                            .background(CALIBRATION_GREEN.copy(alpha = 0.22f))
                            .border(2.5.dp, CALIBRATION_GREEN, CircleShape)
                    ) {
                        CheckGlyph(
                            color = CALIBRATION_GREEN,
                            strokeWidthDp = 4f,
                            modifier = Modifier.size(40.dp)
                        )
                    }

                    BasicText(
                        text = "${settledRadius.roundToInt()} dp",
                        style = typography.m.semiBold.color(Color.White)
                    )
                }
            }
        }
    }
}

@Composable
private fun CornerGuideCard(
    showRed: Boolean,
    label: String,
    accentColor: Color,
    typography: app.vitune.core.ui.Typography,
    modifier: Modifier = Modifier
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(Color.White.copy(alpha = 0.08f))
            .border(1.dp, accentColor.copy(alpha = 0.45f), RoundedCornerShape(16.dp))
            .padding(12.dp)
    ) {
        // Mini illustration of a phone's top-left corner with or without red peeking out
        Canvas(
            modifier = Modifier
                .size(64.dp)
                .clip(RoundedCornerShape(10.dp))
        ) {
            val bezelCorner = size.minDimension * 0.42f
            val innerCorner = if (showRed) size.minDimension * 0.68f else bezelCorner

            // Outer bezel background
            drawRect(color = Color(0xFF26262B))

            // Physical screen shape
            val screenRect = Rect(Offset(6.dp.toPx(), 6.dp.toPx()), Size(size.width, size.height))
            val bezelPath = Path().apply {
                addRoundRect(
                    RoundRect(
                        rect = screenRect,
                        topLeft = CornerRadius(bezelCorner, bezelCorner)
                    )
                )
            }

            // Inside the physical screen: black screen, plus red corner if showRed == true
            drawPath(path = bezelPath, color = Color.Black)

            if (showRed) {
                val innerPath = Path().apply {
                    addRoundRect(
                        RoundRect(
                            rect = screenRect,
                            topLeft = CornerRadius(innerCorner, innerCorner)
                        )
                    )
                }
                val redWedge = Path.combine(PathOperation.Difference, bezelPath, innerPath)
                drawPath(path = redWedge, color = CALIBRATION_RED)
            }

            // Crisp phone bezel outline
            drawPath(
                path = bezelPath,
                color = Color.White.copy(alpha = 0.65f),
                style = Stroke(width = 2.dp.toPx())
            )
        }

        BasicText(
            text = label,
            style = typography.xs.semiBold.center.color(Color.White)
        )
    }
}

@Composable
private fun CheckGlyph(
    color: Color,
    strokeWidthDp: Float,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val strokePx = strokeWidthDp.dp.toPx()
        val path = Path().apply {
            moveTo(size.width * 0.16f, size.height * 0.54f)
            lineTo(size.width * 0.40f, size.height * 0.78f)
            lineTo(size.width * 0.84f, size.height * 0.24f)
        }
        drawPath(
            path = path,
            color = color,
            style = Stroke(width = strokePx, cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
    }
}

@Composable
private fun CrossGlyph(
    color: Color,
    strokeWidthDp: Float,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val strokePx = strokeWidthDp.dp.toPx()
        drawLine(
            color = color,
            start = Offset(size.width * 0.2f, size.height * 0.2f),
            end = Offset(size.width * 0.8f, size.height * 0.8f),
            strokeWidth = strokePx,
            cap = StrokeCap.Round
        )
        drawLine(
            color = color,
            start = Offset(size.width * 0.8f, size.height * 0.2f),
            end = Offset(size.width * 0.2f, size.height * 0.8f),
            strokeWidth = strokePx,
            cap = StrokeCap.Round
        )
    }
}
