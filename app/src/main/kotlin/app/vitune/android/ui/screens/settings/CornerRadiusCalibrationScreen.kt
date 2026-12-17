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
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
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
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import app.vitune.android.preferences.PlayerPreferences
import app.vitune.android.ui.components.themed.Slider
import app.vitune.core.ui.LocalAppearance
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

private fun Float.round1() = (this * 10f).roundToInt() / 10f
private fun Float.fmt1() = String.format(java.util.Locale.US, "%.1f", this)

private const val MIN_CORNER_DP = 0f
private const val MAX_CORNER_DP = 64f
private val CALIBRATION_RED = Color(0xFFFF1744)
private val CALIBRATION_GREEN = Color(0xFF00C853)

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

    val guidedRadius = ((low + high) / 2f).round1()
    val activeRadius = if (manualMode) manualRadius else guidedRadius

    val contentAlpha by animateFloatAsState(
        targetValue = if (isCompleting) 0f else 1f,
        animationSpec = tween(durationMillis = 320, easing = FastOutSlowInEasing),
        label = "calibrationContentAlpha"
    )

    fun finishCalibration(finalRadius: Float) {
        val clamped = finalRadius.round1().coerceIn(MIN_CORNER_DP, MAX_CORNER_DP)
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
        Surface(
            color = colorPalette.background0,
            contentColor = colorPalette.text,
            modifier = Modifier.fillMaxSize()
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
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

                // Main Material 3 calibration UI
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
                    // Top bar
                    Row(
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        FilledTonalIconButton(
                            onClick = { onDismiss() },
                            enabled = !isCompleting,
                            colors = IconButtonDefaults.filledTonalIconButtonColors(
                                containerColor = colorPalette.background2,
                                contentColor = colorPalette.text
                            )
                        ) {
                            CrossGlyph(
                                color = colorPalette.text,
                                strokeWidthDp = 2.2f,
                                modifier = Modifier.size(16.dp)
                            )
                        }

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (deviceAutoDp != null && PlayerPreferences.playerCornerRadius >= 0f) {
                                OutlinedButton(
                                    onClick = {
                                        PlayerPreferences.playerCornerRadius = -1f
                                        settledRadius = deviceAutoDp
                                        isCompleting = true
                                    },
                                    enabled = !isCompleting,
                                    shape = CircleShape,
                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                                    border = BorderStroke(1.dp, colorPalette.textDisabled),
                                    colors = ButtonDefaults.outlinedButtonColors(
                                        contentColor = colorPalette.text
                                    )
                                ) {
                                    Text(
                                        text = "Auto (${deviceAutoDp.fmt1()} dp)",
                                        style = typography.xs,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }

                            FilledTonalButton(
                                onClick = {
                                    if (!manualMode) manualRadius = guidedRadius
                                    manualMode = !manualMode
                                },
                                enabled = !isCompleting,
                                shape = CircleShape,
                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                                colors = ButtonDefaults.filledTonalButtonColors(
                                    containerColor = if (manualMode) colorPalette.accent else colorPalette.background2,
                                    contentColor = if (manualMode) {
                                        if (colorPalette.accent.luminance() > 0.45f) Color(0xFF111116) else Color.White
                                    } else colorPalette.text
                                )
                            ) {
                                Text(
                                    text = if (manualMode) "Guided mode" else "Manual slider",
                                    style = typography.xs,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }

                    // Center instructions & live readout card
                    Surface(
                        shape = RoundedCornerShape(28.dp),
                        color = colorPalette.background1,
                        tonalElevation = 2.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 420.dp)
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 22.dp)
                        ) {
                            Text(
                                text = "Corner Radius Calibration",
                                style = typography.l,
                                fontWeight = FontWeight.SemiBold,
                                color = colorPalette.text,
                                textAlign = TextAlign.Center
                            )

                            Text(
                                text = if (manualMode) {
                                    "Adjust the slider until the red corners just disappear behind your screen edges, then tap Okay."
                                } else {
                                    "Look closely at the corners of your screen. Tap Cross if red is visible, or Tick if no red can be seen."
                                },
                                style = typography.s,
                                color = colorPalette.textSecondary,
                                textAlign = TextAlign.Center
                            )

                            Surface(
                                shape = CircleShape,
                                color = colorPalette.background2
                            ) {
                                Text(
                                    text = if (manualMode) {
                                        "Radius: ${manualRadius.fmt1()} dp"
                                    } else {
                                        "Testing ${guidedRadius.fmt1()} dp  ·  Range ${low.fmt1()}–${high.fmt1()} dp"
                                    },
                                    style = typography.xs,
                                    fontWeight = FontWeight.SemiBold,
                                    color = colorPalette.text,
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                                )
                            }
                        }
                    }

                    // Bottom controls: Guided (2 guide cards + Cross/Tick + Undo) OR Manual (Slider + Okay)
                    if (!manualMode) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(18.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .widthIn(max = 420.dp)
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                CornerGuideCard(
                                    showRed = true,
                                    label = "Red visible",
                                    accentColor = CALIBRATION_RED,
                                    containerColor = colorPalette.background1,
                                    textColor = colorPalette.text,
                                    typography = typography,
                                    modifier = Modifier.weight(1f)
                                )
                                CornerGuideCard(
                                    showRed = false,
                                    label = "No red",
                                    accentColor = CALIBRATION_GREEN,
                                    containerColor = colorPalette.background1,
                                    textColor = colorPalette.text,
                                    typography = typography,
                                    modifier = Modifier.weight(1f)
                                )
                            }

                            Row(
                                horizontalArrangement = Arrangement.spacedBy(32.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(
                                    onClick = {
                                        if (!isCompleting) {
                                            history.add(low to high)
                                            high = guidedRadius
                                            if (high - low <= 0.5f || history.size >= 7) {
                                                finishCalibration((low + high) / 2f)
                                            }
                                        }
                                    },
                                    shape = CircleShape,
                                    color = CALIBRATION_RED.copy(alpha = 0.16f),
                                    border = BorderStroke(2.dp, CALIBRATION_RED),
                                    modifier = Modifier.size(72.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        CrossGlyph(
                                            color = CALIBRATION_RED,
                                            strokeWidthDp = 3.2f,
                                            modifier = Modifier.size(26.dp)
                                        )
                                    }
                                }

                                Surface(
                                    onClick = {
                                        if (!isCompleting) {
                                            history.add(low to high)
                                            low = guidedRadius
                                            if (high - low <= 0.5f || history.size >= 7) {
                                                finishCalibration((low + high) / 2f)
                                            }
                                        }
                                    },
                                    shape = CircleShape,
                                    color = CALIBRATION_GREEN.copy(alpha = 0.16f),
                                    border = BorderStroke(2.dp, CALIBRATION_GREEN),
                                    modifier = Modifier.size(72.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        CheckGlyph(
                                            color = CALIBRATION_GREEN,
                                            strokeWidthDp = 3.2f,
                                            modifier = Modifier.size(28.dp)
                                        )
                                    }
                                }
                            }

                            val canUndo = history.isNotEmpty() && !isCompleting
                            FilledTonalButton(
                                onClick = {
                                    val prev = history.removeAt(history.lastIndex)
                                    low = prev.first
                                    high = prev.second
                                },
                                enabled = canUndo,
                                shape = CircleShape,
                                colors = ButtonDefaults.filledTonalButtonColors(
                                    containerColor = colorPalette.background2,
                                    contentColor = colorPalette.text,
                                    disabledContainerColor = colorPalette.background1,
                                    disabledContentColor = colorPalette.textDisabled
                                )
                            ) {
                                Text(
                                    text = "Undo",
                                    style = typography.s,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    } else {
                        Surface(
                            shape = RoundedCornerShape(28.dp),
                            color = colorPalette.background1,
                            tonalElevation = 2.dp,
                            modifier = Modifier
                                .fillMaxWidth()
                                .widthIn(max = 420.dp)
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(14.dp),
                                modifier = Modifier.padding(horizontal = 20.dp, vertical = 18.dp)
                            ) {
                                Slider(
                                    state = manualRadius,
                                    setState = { manualRadius = it },
                                    onSlideComplete = { manualRadius = manualRadius.round1() },
                                    range = MIN_CORNER_DP..MAX_CORNER_DP,
                                    modifier = Modifier.fillMaxWidth()
                                )

                                Button(
                                    onClick = { finishCalibration(manualRadius) },
                                    enabled = !isCompleting,
                                    shape = CircleShape,
                                    contentPadding = PaddingValues(horizontal = 36.dp, vertical = 12.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = colorPalette.accent,
                                        contentColor = if (colorPalette.accent.luminance() > 0.45f) Color(0xFF111116) else Color.White
                                    )
                                ) {
                                    Text(
                                        text = "Okay",
                                        style = typography.s,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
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
                        Surface(
                            shape = CircleShape,
                            color = CALIBRATION_GREEN.copy(alpha = 0.16f),
                            border = BorderStroke(2.5.dp, CALIBRATION_GREEN),
                            modifier = Modifier.size(92.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                CheckGlyph(
                                    color = CALIBRATION_GREEN,
                                    strokeWidthDp = 4f,
                                    modifier = Modifier.size(40.dp)
                                )
                            }
                        }

                        Text(
                            text = "${settledRadius.fmt1()} dp",
                            style = typography.m,
                            fontWeight = FontWeight.SemiBold,
                            color = colorPalette.text
                        )
                    }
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
    containerColor: Color,
    textColor: Color,
    typography: app.vitune.core.ui.Typography,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = containerColor,
        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.45f)),
        tonalElevation = 2.dp,
        modifier = modifier
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.padding(14.dp)
        ) {
            Canvas(
                modifier = Modifier
                    .size(60.dp)
                    .clip(RoundedCornerShape(10.dp))
            ) {
                val bezelCorner = size.minDimension * 0.42f
                val innerCorner = if (showRed) size.minDimension * 0.68f else bezelCorner

                drawRect(color = Color(0xFF26262B))

                val screenRect = Rect(Offset(6.dp.toPx(), 6.dp.toPx()), Size(size.width, size.height))
                val bezelPath = Path().apply {
                    addRoundRect(
                        RoundRect(
                            rect = screenRect,
                            topLeft = CornerRadius(bezelCorner, bezelCorner)
                        )
                    )
                }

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

                drawPath(
                    path = bezelPath,
                    color = Color.White.copy(alpha = 0.65f),
                    style = Stroke(width = 2.dp.toPx())
                )
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (showRed) {
                    CrossGlyph(
                        color = accentColor,
                        strokeWidthDp = 2f,
                        modifier = Modifier.size(12.dp)
                    )
                } else {
                    CheckGlyph(
                        color = accentColor,
                        strokeWidthDp = 2f,
                        modifier = Modifier.size(13.dp)
                    )
                }
                Text(
                    text = label,
                    style = typography.xs,
                    fontWeight = FontWeight.SemiBold,
                    color = textColor
                )
            }
        }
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
