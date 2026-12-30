package app.vitune.android.ui.components.themed

import app.vitune.android.utils.tapHaptics
import androidx.annotation.IntRange
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import app.vitune.android.utils.tapHaptics
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.center
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import app.vitune.android.R
import app.vitune.android.utils.center
import app.vitune.android.utils.drawCircle
import app.vitune.android.utils.medium
import app.vitune.android.utils.semiBold
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.BasicAlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.ui.draw.clip
import app.vitune.android.ui.theme.LocalIsExpressiveCards
import app.vitune.core.ui.LocalAppearance
import app.vitune.core.ui.utils.roundedShape
import kotlinx.collections.immutable.ImmutableList
import kotlinx.coroutines.delay
import kotlin.time.Duration.Companion.milliseconds

@Composable
fun TextFieldDialog(
    hintText: String,
    onDismiss: () -> Unit,
    onAccept: (String) -> Unit,
    modifier: Modifier = Modifier,
    cancelText: String = stringResource(R.string.cancel),
    doneText: String = stringResource(R.string.done),
    initialTextInput: String = "",
    singleLine: Boolean = true,
    maxLines: Int = 1,
    onCancel: () -> Unit = onDismiss,
    isTextInputValid: (String) -> Boolean = { it.isNotEmpty() },
    keyboardOptions: KeyboardOptions = KeyboardOptions()
) = DefaultDialog(
    onDismiss = onDismiss,
    modifier = modifier
) {
    val focusRequester = remember { FocusRequester() }
    val [colorPalette, typography] = LocalAppearance.current

    var value by rememberSaveable(initialTextInput) { mutableStateOf(initialTextInput) }

    LaunchedEffect(Unit) {
        delay(300.milliseconds)
        focusRequester.requestFocus()
    }

    if (LocalIsExpressiveCards.current) {
        val isValid = isTextInputValid(value)
        OutlinedTextField(
            value = value,
            onValueChange = { value = it },
            singleLine = singleLine,
            maxLines = maxLines,
            placeholder = {
                Text(
                    text = hintText,
                    style = typography.xs.copy(color = colorPalette.textSecondary)
                )
            },
            textStyle = typography.xs.semiBold.copy(color = colorPalette.text),
            shape = RoundedCornerShape(16.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = colorPalette.accent,
                unfocusedBorderColor = colorPalette.textSecondary.copy(alpha = 0.4f),
                cursorColor = colorPalette.accent,
                focusedTextColor = colorPalette.text,
                unfocusedTextColor = colorPalette.text
            ),
            keyboardActions = KeyboardActions(
                onDone = {
                    if (isValid) {
                        onDismiss()
                        onAccept(value)
                    }
                }
            ),
            keyboardOptions = keyboardOptions,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp, vertical = 8.dp)
                .focusRequester(focusRequester)
        )

        Spacer(modifier = Modifier.height(12.dp))

        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
            modifier = Modifier.fillMaxWidth()
        ) {
            TextButton(
                onClick = onCancel,
                colors = ButtonDefaults.textButtonColors(contentColor = colorPalette.text)
            ) {
                Text(
                    text = cancelText,
                    style = typography.xs.semiBold,
                    color = colorPalette.text
                )
            }

            Button(
                onClick = {
                    if (isValid) {
                        onDismiss()
                        onAccept(value)
                    }
                },
                enabled = isValid,
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(
                    containerColor = colorPalette.accent,
                    contentColor = colorPalette.onAccent,
                    disabledContainerColor = colorPalette.textDisabled.copy(alpha = 0.2f),
                    disabledContentColor = colorPalette.textDisabled
                )
            ) {
                Text(
                    text = doneText,
                    style = typography.xs.semiBold.copy(color = Color.Unspecified)
                )
            }
        }
        return@DefaultDialog
    }

    TextField(
        value = value,
        onValueChange = { value = it },
        textStyle = typography.xs.semiBold,
        singleLine = singleLine,
        maxLines = maxLines,
        hintText = hintText,
        keyboardActions = KeyboardActions(
            onDone = {
                if (isTextInputValid(value)) {
                    onDismiss()
                    onAccept(value)
                }
            }
        ),
        keyboardOptions = keyboardOptions,
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp)
            .focusRequester(focusRequester)
    )

    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
        modifier = Modifier.fillMaxWidth()
    ) {
        DialogTextButton(
            text = cancelText,
            onClick = onCancel
        )

        DialogTextButton(
            primary = true,
            text = doneText,
            onClick = {
                if (isTextInputValid(value)) {
                    onDismiss()
                    onAccept(value)
                }
            }
        )
    }
}

@Composable
fun <T> NumberFieldDialog(
    onDismiss: () -> Unit,
    onAccept: (T) -> Unit,
    initialValue: T,
    defaultValue: T,
    convert: (String) -> T?,
    range: ClosedRange<T>,
    modifier: Modifier = Modifier,
    cancelText: String = stringResource(R.string.cancel),
    doneText: String = stringResource(R.string.done),
    onCancel: () -> Unit = onDismiss
) where T : Number, T : Comparable<T> = TextFieldDialog(
    hintText = "",
    onDismiss = onDismiss,
    onAccept = { onAccept((convert(it) ?: defaultValue).coerceIn(range)) },
    modifier = modifier,
    cancelText = cancelText,
    doneText = doneText,
    initialTextInput = initialValue.toString(),
    onCancel = onCancel,
    isTextInputValid = { true },
    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
)

@Composable
fun ConfirmationDialog(
    text: String,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
    modifier: Modifier = Modifier,
    cancelText: String = stringResource(R.string.cancel),
    confirmText: String = stringResource(R.string.confirm),
    onCancel: () -> Unit = onDismiss
) {
    if (LocalIsExpressiveCards.current) {
        val (colorPalette, typography) = LocalAppearance.current
        AlertDialog(
            onDismissRequest = onDismiss,
            shape = RoundedCornerShape(28.dp),
            containerColor = colorPalette.background1,
            titleContentColor = colorPalette.text,
            textContentColor = colorPalette.text,
            modifier = modifier
                .tapHaptics()
                .dialogAppear(true),
            text = {
                Text(
                    text = text,
                    style = typography.xs.medium,
                    color = colorPalette.text
                )
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        onCancel()
                        onDismiss()
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = colorPalette.accent)
                ) {
                    Text(
                        text = cancelText,
                        style = typography.xs.medium,
                        color = colorPalette.accent
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onConfirm()
                        onDismiss()
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = colorPalette.accent)
                ) {
                    Text(
                        text = confirmText,
                        style = typography.xs.semiBold,
                        color = colorPalette.accent
                    )
                }
            }
        )
        return
    }

    DefaultDialog(
        onDismiss = onDismiss,
        modifier = modifier
    ) {
        ConfirmationDialogBody(
            text = text,
            onDismiss = onDismiss,
            onConfirm = onConfirm,
            cancelText = cancelText,
            confirmText = confirmText,
            onCancel = onCancel
        )
    }
}

@Suppress("ModifierMissing", "UnusedReceiverParameter")
@Composable
fun ColumnScope.ConfirmationDialogBody(
    text: String,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
    cancelText: String = stringResource(R.string.cancel),
    confirmText: String = stringResource(R.string.confirm),
    onCancel: () -> Unit = onDismiss
) {
    val [_, typography] = LocalAppearance.current

    BasicText(
        text = text,
        style = typography.xs.medium,
        modifier = Modifier.padding(top = 8.dp, bottom = 24.dp)
    )

    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
        modifier = Modifier.fillMaxWidth()
    ) {
        DialogTextButton(
            text = cancelText,
            onClick = {
                onCancel()
                onDismiss()
            }
        )

        DialogTextButton(
            text = confirmText,
            primary = true,
            onClick = {
                onConfirm()
                onDismiss()
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DefaultDialog(
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    horizontalAlignment: Alignment.Horizontal = Alignment.Start,
    horizontalPadding: Dp = 24.dp,
    content: @Composable ColumnScope.() -> Unit
) {
    val isExpressive = LocalIsExpressiveCards.current
    if (isExpressive) {
        val (colorPalette) = LocalAppearance.current
        BasicAlertDialog(
            onDismissRequest = onDismiss,
            properties = DialogProperties(usePlatformDefaultWidth = false),
            modifier = Modifier.padding(all = 24.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(28.dp),
                color = colorPalette.background1,
                contentColor = colorPalette.text,
                tonalElevation = 0.dp,
                shadowElevation = 6.dp,
                modifier = modifier
                    .tapHaptics()
                    .dialogAppear(true)
                    .widthIn(max = 560.dp)
            ) {
                Column(
                    horizontalAlignment = horizontalAlignment,
                    modifier = Modifier.padding(horizontal = horizontalPadding, vertical = 24.dp),
                    content = content
                )
            }
        }
        return
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Column(
            horizontalAlignment = horizontalAlignment,
            modifier = modifier
                .tapHaptics()
                .padding(all = 48.dp)
                .background(
                    color = LocalAppearance.current.colorPalette.background1,
                    shape = 8.dp.roundedShape
                )
                .padding(
                    horizontal = horizontalPadding,
                    vertical = 16.dp
                ),
            content = content
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun <T> ValueSelectorDialog(
    onDismiss: () -> Unit,
    title: String,
    selectedValue: T,
    values: ImmutableList<T>,
    onValueSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    valueText: @Composable (T) -> String = { it.toString() }
) {
    val isExpressive = LocalIsExpressiveCards.current
    if (isExpressive) {
        val (colorPalette) = LocalAppearance.current
        BasicAlertDialog(
            onDismissRequest = onDismiss,
            properties = DialogProperties(usePlatformDefaultWidth = false),
            modifier = Modifier.padding(all = 24.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(28.dp),
                color = colorPalette.background1,
                contentColor = colorPalette.text,
                tonalElevation = 0.dp,
                shadowElevation = 6.dp,
                modifier = modifier
                    .tapHaptics()
                    .dialogAppear(true)
                    .widthIn(max = 560.dp)
            ) {
                ValueSelectorDialogBody(
                    onDismiss = onDismiss,
                    title = title,
                    selectedValue = selectedValue,
                    values = values,
                    onValueSelect = onValueSelect,
                    modifier = Modifier.padding(vertical = 24.dp),
                    valueText = valueText
                )
            }
        }
        return
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        ValueSelectorDialogBody(
            onDismiss = onDismiss,
            title = title,
            selectedValue = selectedValue,
            values = values,
            onValueSelect = onValueSelect,
            modifier = modifier
                .tapHaptics()
                .padding(all = 48.dp)
                .background(
                    color = LocalAppearance.current.colorPalette.background1,
                    shape = 8.dp.roundedShape
                )
                .padding(vertical = 16.dp),
            valueText = valueText
        )
    }
}

@Composable
fun <T> ValueSelectorDialogBody(
    onDismiss: () -> Unit,
    title: String,
    selectedValue: T?,
    values: ImmutableList<T>,
    onValueSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    valueText: @Composable (T) -> String = { it.toString() }
) = Column(modifier = modifier) {
    val (colorPalette, typography) = LocalAppearance.current

    BasicText(
        text = title,
        style = typography.s.semiBold,
        modifier = Modifier.padding(vertical = 8.dp, horizontal = 24.dp)
    )

    Column(
        modifier = Modifier
            .weight(1f, fill = false)
            .verticalScroll(rememberScrollState())
    ) {
        values.forEach { value ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                modifier = Modifier
                    .clickable(
                        onClick = {
                            onDismiss()
                            onValueSelect(value)
                        }
                    )
                    .padding(vertical = 12.dp, horizontal = 24.dp)
                    .fillMaxWidth()
            ) {
                if (LocalIsExpressiveCards.current) {
                    RadioButton(
                        selected = selectedValue == value,
                        onClick = null,
                        colors = RadioButtonDefaults.colors(
                            selectedColor = colorPalette.accent,
                            unselectedColor = colorPalette.textDisabled
                        )
                    )
                } else if (selectedValue == value) Canvas(
                    modifier = Modifier
                        .size(18.dp)
                        .background(
                            color = colorPalette.accent,
                            shape = CircleShape
                        )
                ) {
                    drawCircle(
                        color = colorPalette.onAccent,
                        radius = 4.dp.toPx(),
                        center = size.center,
                        shadow = Shadow(
                            color = Color.Black.copy(alpha = 0.4f),
                            blurRadius = 4.dp.toPx(),
                            offset = Offset(x = 0f, y = 1.dp.toPx())
                        )
                    )
                } else Spacer(
                    modifier = Modifier
                        .size(18.dp)
                        .border(
                            width = 1.dp,
                            color = colorPalette.textDisabled,
                            shape = CircleShape
                        )
                )

                BasicText(
                    text = valueText(value),
                    style = typography.xs.medium
                )
            }
        }
    }

    Box(
        modifier = Modifier
            .align(Alignment.End)
            .padding(end = 24.dp)
    ) {
        DialogTextButton(
            text = stringResource(R.string.cancel),
            onClick = onDismiss
        )
    }
}

@Suppress("ModifierMissing") // intentional, I guess
@Composable
fun ColumnScope.SliderDialogBody(
    provideState: @Composable () -> MutableState<Float>,
    onSlideComplete: (newState: Float) -> Unit,
    min: Float,
    max: Float,
    toDisplay: @Composable (Float) -> String = { it.toString() },
    @IntRange(from = 0) steps: Int = 0,
    label: String? = null
) {
    val [_, typography] = LocalAppearance.current
    var state by provideState()

    if (label != null) BasicText(
        text = label,
        style = typography.xs.semiBold,
        modifier = Modifier.padding(vertical = 8.dp, horizontal = 24.dp)
    )

    Slider(
        state = state,
        setState = { state = it },
        onSlideComplete = { onSlideComplete(state) },
        range = min..max,
        steps = steps,
        modifier = Modifier
            .height(36.dp)
            .fillMaxWidth()
            .padding(horizontal = 24.dp)
    )

    BasicText(
        text = toDisplay(state),
        style = typography.s.semiBold,
        modifier = Modifier
            .align(Alignment.CenterHorizontally)
            .padding(vertical = 8.dp)
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SliderDialog(
    onDismiss: () -> Unit,
    title: String,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit = { }
) {
    val (colorPalette, typography) = LocalAppearance.current
    val isExpressive = LocalIsExpressiveCards.current

    if (isExpressive) {
        BasicAlertDialog(
            onDismissRequest = onDismiss,
            properties = DialogProperties(usePlatformDefaultWidth = false),
            modifier = Modifier.padding(all = 24.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(28.dp),
                color = colorPalette.background1,
                contentColor = colorPalette.text,
                tonalElevation = 0.dp,
                shadowElevation = 6.dp,
                modifier = modifier
                    .tapHaptics()
                    .dialogAppear(true)
                    .widthIn(max = 560.dp)
            ) {
                Column(modifier = Modifier.padding(vertical = 24.dp)) {
                    Text(
                        text = title,
                        style = typography.s.semiBold,
                        color = colorPalette.text,
                        modifier = Modifier.padding(vertical = 8.dp, horizontal = 24.dp)
                    )

                    content()

                    Box(
                        modifier = Modifier
                            .align(Alignment.End)
                            .padding(end = 24.dp)
                    ) {
                        DialogTextButton(
                            text = stringResource(R.string.confirm),
                            onClick = onDismiss
                        )
                    }
                }
            }
        }
        return
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Column(
            modifier = modifier
                .tapHaptics()
                .padding(all = 48.dp)
                .background(color = colorPalette.background1, shape = 8.dp.roundedShape)
                .padding(vertical = 16.dp)
        ) {
            BasicText(
                text = title,
                style = typography.s.semiBold,
                modifier = Modifier.padding(vertical = 8.dp, horizontal = 24.dp)
            )

            content()

            Box(
                modifier = Modifier
                    .align(Alignment.End)
                    .padding(end = 24.dp)
            ) {
                DialogTextButton(
                    text = stringResource(R.string.confirm),
                    onClick = onDismiss,
                    modifier = Modifier
                )
            }
        }
    }
}


@Composable
fun RemoveFromHistoryDialog(
    title: String,
    message: String,
    showYouTubeOption: Boolean,
    youtubeSubtitle: String,
    onDismiss: () -> Unit,
    onConfirm: (removeFromYouTube: Boolean) -> Unit,
    modifier: Modifier = Modifier,
    cancelText: String = stringResource(R.string.cancel),
    confirmText: String = "Remove"
) {
    val (colorPalette, typography) = LocalAppearance.current
    var removeFromYouTube by remember { mutableStateOf(false) }

    if (LocalIsExpressiveCards.current) {
        AlertDialog(
            onDismissRequest = onDismiss,
            shape = RoundedCornerShape(28.dp),
            containerColor = colorPalette.background1,
            titleContentColor = colorPalette.text,
            textContentColor = colorPalette.textSecondary,
            modifier = modifier
                .tapHaptics()
                .dialogAppear(true),
            title = {
                Text(
                    text = title,
                    style = typography.s.semiBold,
                    color = colorPalette.text
                )
            },
            text = {
                Column {
                    Text(
                        text = message,
                        style = typography.xs.medium,
                        color = colorPalette.textSecondary,
                        modifier = Modifier.padding(bottom = if (showYouTubeOption) 12.dp else 0.dp)
                    )

                    if (showYouTubeOption) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { removeFromYouTube = !removeFromYouTube }
                                .padding(vertical = 4.dp)
                        ) {
                            Checkbox(
                                checked = removeFromYouTube,
                                onCheckedChange = { removeFromYouTube = it },
                                colors = CheckboxDefaults.colors(
                                    checkedColor = colorPalette.accent,
                                    checkmarkColor = colorPalette.onAccent,
                                    uncheckedColor = colorPalette.textSecondary
                                )
                            )
                            Column(modifier = Modifier.padding(start = 4.dp)) {
                                Text(
                                    text = "Also remove from YouTube Music",
                                    style = typography.xs.medium,
                                    color = colorPalette.text
                                )
                                Text(
                                    text = youtubeSubtitle,
                                    style = typography.xxs.medium,
                                    color = colorPalette.textSecondary
                                )
                            }
                        }
                    }
                }
            },
            dismissButton = {
                TextButton(
                    onClick = onDismiss,
                    colors = ButtonDefaults.textButtonColors(contentColor = colorPalette.accent)
                ) {
                    Text(
                        text = cancelText,
                        style = typography.xs.medium,
                        color = colorPalette.accent
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onConfirm(removeFromYouTube && showYouTubeOption)
                        onDismiss()
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = colorPalette.accent)
                ) {
                    Text(
                        text = confirmText,
                        style = typography.xs.semiBold,
                        color = colorPalette.accent
                    )
                }
            }
        )
        return
    }

    DefaultDialog(
        onDismiss = onDismiss,
        modifier = modifier
    ) {
        BasicText(
            text = title,
            style = typography.s.semiBold,
            modifier = Modifier.padding(bottom = 8.dp)
        )

        BasicText(
            text = message,
            style = typography.xs.medium.copy(color = colorPalette.textSecondary),
            modifier = Modifier.padding(bottom = if (showYouTubeOption) 12.dp else 24.dp)
        )

        if (showYouTubeOption) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .clickable { removeFromYouTube = !removeFromYouTube }
                    .padding(vertical = 4.dp)
            ) {
                Checkbox(
                    checked = removeFromYouTube,
                    onCheckedChange = { removeFromYouTube = it },
                    colors = CheckboxDefaults.colors(
                        checkedColor = colorPalette.accent,
                        checkmarkColor = colorPalette.onAccent,
                        uncheckedColor = colorPalette.textSecondary
                    )
                )
                Column(modifier = Modifier.padding(start = 4.dp)) {
                    BasicText(
                        text = "Also remove from YouTube Music",
                        style = typography.xs.medium
                    )
                    BasicText(
                        text = youtubeSubtitle,
                        style = typography.xxs.medium.copy(color = colorPalette.textSecondary)
                    )
                }
            }
            Spacer(modifier = Modifier.height(16.dp))
        }

        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
            modifier = Modifier.fillMaxWidth()
        ) {
            DialogTextButton(
                text = cancelText,
                onClick = onDismiss
            )

            DialogTextButton(
                text = confirmText,
                primary = true,
                onClick = {
                    onConfirm(removeFromYouTube && showYouTubeOption)
                    onDismiss()
                }
            )
        }
    }
}

/** Expressive dialogs pop in: a springy scale from 88% together with a fade. */
@Composable
internal fun Modifier.dialogAppear(expressive: Boolean): Modifier {
    if (!expressive) return this
    val appear = remember { androidx.compose.animation.core.Animatable(0f) }
    LaunchedEffect(Unit) {
        appear.animateTo(
            1f,
            androidx.compose.animation.core.spring(dampingRatio = 0.75f, stiffness = 520f)
        )
    }
    return this.then(
        Modifier.graphicsLayer {
            val v = appear.value
            val scale = 0.88f + 0.12f * v
            scaleX = scale
            scaleY = scale
            alpha = v.coerceIn(0f, 1f)
        }
    )
}
