@file:Suppress("TooManyFunctions")

package app.vitune.android.ui.screens.settings

import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.foundation.Image
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ripple
import app.vitune.android.ui.theme.LocalIsExpressiveCards
import app.vitune.android.utils.getAppIcon
import androidx.compose.foundation.text.BasicText
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import app.vitune.android.LocalPlayerAwareWindowInsets
import app.vitune.android.R
import app.vitune.android.ui.components.themed.Header
import app.vitune.android.ui.components.themed.NumberFieldDialog
import androidx.compose.foundation.layout.navigationBarsPadding
import app.vitune.android.ui.components.themed.withFabClearanceClippedToNavBar
import app.vitune.android.ui.components.themed.FloatingActionsContainerWithScrollToTop
import app.vitune.android.ui.components.themed.Scaffold
import app.vitune.android.ui.components.themed.Slider
import app.vitune.android.preferences.AppearancePreferences
import app.vitune.android.ui.components.themed.Switch
import app.vitune.android.ui.components.themed.ValueSelectorDialog
import app.vitune.android.ui.screens.GlobalRoutes
import app.vitune.android.ui.screens.Route
import app.vitune.android.utils.color
import app.vitune.android.utils.medium
import app.vitune.android.utils.secondary
import app.vitune.android.utils.semiBold
import app.vitune.compose.persist.PersistMapCleanup
import app.vitune.compose.routing.Route0
import app.vitune.compose.routing.RouteHandler
import app.vitune.core.ui.LocalAppearance
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntOffset
import kotlin.math.roundToInt
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.toImmutableList

private val settingsSearchRoute = Route0("settingsSearchRoute")

object SettingsNavigation {
    var pendingTabIndex: Int? = null
}

/** The scroll state of the settings page that is currently shown, so the floating buttons can follow it. */
val LocalSettingsScrollState = compositionLocalOf<ScrollState?> { null }

@Route
@Composable
fun SettingsScreen() {
    val scrollStates = List(12) { rememberScrollState() }
    val saveableStateHolder = rememberSaveableStateHolder()
    val [tabIndex, onTabChanged] = rememberSaveable { mutableIntStateOf(0) }

    androidx.compose.runtime.LaunchedEffect(Unit) {
        SettingsNavigation.pendingTabIndex?.let { targetTab ->
            SettingsNavigation.pendingTabIndex = null
            onTabChanged(targetTab.coerceIn(0, 11))
        }
    }

    PersistMapCleanup("settings/")

    RouteHandler {
        GlobalRoutes()

        settingsSearchRoute {
            SettingsSearchScreen(
                onBack = pop,
                onNavigateToCategory = { targetTab ->
                    onTabChanged(targetTab)
                    replace(null)
                }
            )
        }

        Content {
            Scaffold(
                key = "settings",
                topIconButtonId = R.drawable.chevron_back,
                onTopIconButtonClick = pop,
                tabIndex = tabIndex,
                onTabChange = onTabChanged,
                tabColumnContent = {
                    tab(0, R.string.appearance, R.drawable.color_palette, canHide = false)
                    tab(1, R.string.player, R.drawable.play, canHide = false)
                    tab(2, R.string.playback, R.drawable.equalizer, canHide = false)
                    tab(3, R.string.lyrics, R.drawable.lyrics, canHide = false)
                    tab(4, R.string.library_and_search, R.drawable.library, canHide = false)
                    tab(5, R.string.storage_and_backup, R.drawable.server, canHide = false)
                    tab(6, R.string.privacy, R.drawable.ms_incognito, canHide = false)
                    tab(7, R.string.accounts_and_sync, R.drawable.sync, canHide = false)
                    tab(8, R.string.listen_together, R.drawable.group, canHide = false)
                    tab(9, R.string.discord_rich_presence, R.drawable.discord, canHide = false)
                    tab(10, R.string.system, R.drawable.settings, canHide = false)
                    tab(11, R.string.about, R.drawable.information, canHide = false)
                },
                overlayContent = {
                    // Same floating buttons as the home page: the search button shrinks while scrolling
                    // down and a "back to top" button appears. Hosted inside Scaffold's content card so
                    // it always moves, scales, clips, and dims with the page rather than over the drawer.
                    FloatingActionsContainerWithScrollToTop(
                        scrollState = scrollStates[tabIndex.coerceIn(0, 11)],
                        icon = R.drawable.search,
                        onClick = { replace(settingsSearchRoute) }
                    )
                }
            ) { currentTabIndex ->
                    saveableStateHolder.SaveableStateProvider(currentTabIndex) {
                        CompositionLocalProvider(
                            LocalSettingsScrollState provides scrollStates[currentTabIndex.coerceIn(0, 11)]
                        ) {
                        when (currentTabIndex) {
                            0 -> AppearanceSettings(onNavigateToTab = onTabChanged)
                            1 -> PlayerSettings()
                            2 -> PlaybackSettings()
                            3 -> LyricsSettings()
                            4 -> LibrarySearchSettings()
                            5 -> StorageBackupSettings()
                            6 -> PrivacySettings()
                            7 -> SyncSettings()
                            8 -> app.vitune.android.ui.screens.listentogether.ListenTogetherScreen(
                                onBack = pop,
                                showBackButton = false
                            )
                            9 -> RichPresenceSettings()
                            10 -> SystemSettings()
                            11 -> About()
                        }
                        }
                    }
                }
        }
    }
}

@Composable
private fun DropdownCheckmark(
    color: Color,
    modifier: Modifier = Modifier
) {
    val path = remember { Path() }
    val density = androidx.compose.ui.platform.LocalDensity.current
    val stroke = remember(density) {
        Stroke(
            width = with(density) { 2.dp.toPx() },
            cap = StrokeCap.Round,
            join = StrokeJoin.Round
        )
    }
    Canvas(modifier = modifier.size(18.dp)) {
        val w = size.width
        val h = size.height
        path.rewind()
        path.moveTo(w * 0.20f, h * 0.52f)
        path.lineTo(w * 0.41f, h * 0.73f)
        path.lineTo(w * 0.80f, h * 0.28f)
        drawPath(
            path = path,
            color = color,
            style = stroke
        )
    }
}

@Composable
inline fun <reified T : Enum<T>> EnumValueSelectorSettingsEntry(
    title: String,
    selectedValue: T,
    noinline onValueSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    isEnabled: Boolean = true,
    noinline valueText: @Composable (T) -> String = { it.name },
    noinline valuePreview: (@Composable (T) -> Unit)? = null,
    noinline trailingContent: (@Composable () -> Unit)? = null
) = ValueSelectorSettingsEntry(
    title = title,
    selectedValue = selectedValue,
    values = enumValues<T>().toList().toImmutableList(),
    onValueSelect = onValueSelect,
    modifier = modifier,
    isEnabled = isEnabled,
    valueText = valueText,
    valuePreview = valuePreview,
    trailingContent = trailingContent
)

@Composable
fun <T> ValueSelectorSettingsEntry(
    title: String,
    selectedValue: T,
    values: ImmutableList<T>,
    onValueSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    text: String? = null,
    isEnabled: Boolean = true,
    usePadding: Boolean = true,
    valueText: @Composable (T) -> String = { it.toString() },
    valuePreview: (@Composable (T) -> Unit)? = null,
    trailingContent: (@Composable () -> Unit)? = null
) {
    if (!AppearancePreferences.expressiveDropdownMenus) {
        var isShowingDialog by remember { mutableStateOf(false) }

        if (isShowingDialog) ValueSelectorDialog(
            onDismiss = { isShowingDialog = false },
            title = title,
            selectedValue = selectedValue,
            values = values,
            onValueSelect = onValueSelect,
            valueText = valueText
        )

        SettingsEntry(
            modifier = modifier,
            title = title,
            text = text ?: valueText(selectedValue),
            onClick = { isShowingDialog = true },
            isEnabled = isEnabled,
            trailingContent = trailingContent,
            usePadding = usePadding
        )
        return
    }

    val (colorPalette, typography) = LocalAppearance.current
    val haptic = LocalHapticFeedback.current
    var expanded by remember { mutableStateOf(false) }
    var anchorOffset by remember { mutableStateOf(IntOffset.Zero) }
    val itemShape = remember { RoundedCornerShape(12.dp) }

    Box(
        modifier = modifier.pointerInput(isEnabled) {
            if (!isEnabled) return@pointerInput
            awaitEachGesture {
                val pos = awaitFirstDown(requireUnconsumed = false).position
                anchorOffset = IntOffset(pos.x.roundToInt(), pos.y.roundToInt())
            }
        }
    ) {
        SettingsEntry(
            title = title,
            text = text ?: valueText(selectedValue),
            onClick = { if (isEnabled) expanded = true },
            isEnabled = isEnabled,
            trailingContent = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    trailingContent?.invoke()
                    Icon(
                        painter = painterResource(
                            if (expanded) R.drawable.ms_chevron_up else R.drawable.ms_chevron_down
                        ),
                        contentDescription = null,
                        tint = colorPalette.textSecondary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            },
            usePadding = usePadding
        )

        // Anchor the popup at the press position, mirroring Metrolist's ExpressiveSelectionMenu.
        Box(
            Modifier.matchParentSize().layout { measurable, constraints ->
                val placeable = measurable.measure(Constraints())
                layout(constraints.maxWidth, constraints.maxHeight) {
                    placeable.place(anchorOffset.x, anchorOffset.y)
                }
            }
        ) {
            DropdownMenu(
                expanded = expanded && isEnabled,
                onDismissRequest = { expanded = false },
                shape = RoundedCornerShape(20.dp),
                containerColor = colorPalette.background1,
                tonalElevation = 4.dp,
                shadowElevation = 6.dp,
                modifier = Modifier
                    .widthIn(min = 180.dp, max = 320.dp)
                    .heightIn(max = 420.dp)
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                    // Material 3 DropdownMenu already applies 8.dp vertical padding internally.
                    modifier = Modifier.padding(horizontal = 8.dp)
                ) {
                    values.forEach { value ->
                        val isSelected = value == selectedValue
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = valueText(value),
                                    style = typography.xs.semiBold,
                                    color = if (isSelected) colorPalette.accent else colorPalette.text
                                )
                            },
                            leadingIcon = valuePreview?.let { preview -> { preview(value) } },
                            trailingIcon = if (isSelected) {
                                { DropdownCheckmark(color = colorPalette.accent) }
                            } else null,
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onValueSelect(value)
                                expanded = false
                            },
                            modifier = Modifier
                                .clip(itemShape)
                                .background(
                                    color = if (isSelected) {
                                        colorPalette.accent.copy(alpha = 0.14f)
                                    } else {
                                        Color.Transparent
                                    },
                                    shape = itemShape
                                )
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun SwitchSettingsEntry(
    title: String,
    text: String?,
    isChecked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    isEnabled: Boolean = true,
    usePadding: Boolean = true
) {
    val interactionSource = remember { MutableInteractionSource() }
    SettingsEntry(
        modifier = modifier,
        title = title,
        text = text,
        onClick = { onCheckedChange(!isChecked) },
        isEnabled = isEnabled,
        usePadding = usePadding,
        interactionSource = interactionSource
    ) {
        Switch(isChecked = isChecked)
    }
}

val LocalInSettingsGroup = compositionLocalOf { false }

@Composable
fun SliderSettingsEntry(
    title: String,
    text: String,
    state: Float,
    range: ClosedFloatingPointRange<Float>,
    modifier: Modifier = Modifier,
    onSlide: (Float) -> Unit = { },
    onSlideComplete: () -> Unit = { },
    toDisplay: @Composable (Float) -> String = { it.toString() },
    steps: Int = 0,
    isEnabled: Boolean = true,
    usePadding: Boolean = true,
    showTicks: Boolean = steps != 0,
    defaultValue: Float? = null,
    trailingContent: (@Composable () -> Unit)? = null
) {
    val isExpressive = LocalIsExpressiveCards.current
    val inSettingsGroup = LocalInSettingsGroup.current
    val (colorPalette, typography) = LocalAppearance.current

    val effectiveTrailing: (@Composable () -> Unit)? = if (trailingContent != null) {
        trailingContent
    } else if (defaultValue != null && kotlin.math.abs(state - defaultValue) > 0.001f) {
        {
            app.vitune.android.ui.components.themed.IconButton(
                icon = R.drawable.restart_alt,
                color = colorPalette.text,
                onClick = {
                    onSlide(defaultValue)
                    onSlideComplete()
                },
                modifier = Modifier.size(22.dp)
            )
        }
    } else null

    if (isExpressive) {
        val sliderModifier = if (inSettingsGroup) {
            modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(5.dp))
                .background(colorPalette.background1)
                .padding(horizontal = 16.dp, vertical = 12.dp)
        } else {
            modifier
                .padding(horizontal = 16.dp, vertical = 3.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(colorPalette.background1)
                .padding(horizontal = 16.dp, vertical = 12.dp)
                .fillMaxWidth()
        }

        Column(modifier = sliderModifier) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .alpha(if (isEnabled) 1f else 0.5f)
                ) {
                    BasicText(
                        text = title,
                        style = typography.xs.semiBold.copy(color = colorPalette.text)
                    )
                    BasicText(
                        text = "$text (${toDisplay(state)})",
                        style = typography.xs.semiBold.secondary
                    )
                }
                effectiveTrailing?.invoke()
            }
            Spacer(Modifier.height(8.dp))
            Slider(
                state = state,
                setState = onSlide,
                onSlideComplete = onSlideComplete,
                range = range,
                steps = steps,
                showTicks = showTicks,
                enabled = isEnabled,
                modifier = Modifier
                    .height(36.dp)
                    .alpha(if (isEnabled) 1f else 0.5f)
                    .fillMaxWidth()
            )
        }
        return
    }

    Column(modifier = modifier) {
        SettingsEntry(
            title = title,
            text = "$text (${toDisplay(state)})",
            onClick = {},
            isEnabled = isEnabled,
            usePadding = usePadding,
            trailingContent = effectiveTrailing
        )

        Slider(
            state = state,
            setState = onSlide,
            onSlideComplete = onSlideComplete,
            range = range,
            steps = steps,
            showTicks = showTicks,
            enabled = isEnabled,
            modifier = Modifier
                .let { if (usePadding) it.padding(start = 32.dp, end = 16.dp) else it }
                .padding(bottom = 12.dp)
                .height(36.dp)
                .alpha(if (isEnabled) 1f else 0.5f)
                .fillMaxWidth()
        )
    }
}

@Composable
inline fun IntSettingsEntry(
    title: String,
    text: String,
    currentValue: Int,
    crossinline setValue: (Int) -> Unit,
    range: IntRange,
    modifier: Modifier = Modifier,
    defaultValue: Int = 0,
    isEnabled: Boolean = true,
    usePadding: Boolean = true
) {
    var isShowingDialog by remember { mutableStateOf(false) }

    if (isShowingDialog) NumberFieldDialog(
        onDismiss = { isShowingDialog = false },
        onAccept = {
            setValue(it)
            isShowingDialog = false
        },
        initialValue = currentValue,
        defaultValue = defaultValue,
        convert = { it.toIntOrNull() },
        range = range
    )

    SettingsEntry(
        modifier = modifier,
        title = title,
        text = text,
        onClick = { isShowingDialog = true },
        isEnabled = isEnabled,
        usePadding = usePadding
    )
}

@Composable
fun SettingsEntry(
    title: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    text: String? = null,
    isEnabled: Boolean = true,
    usePadding: Boolean = true,
    interactionSource: MutableInteractionSource? = null,
    trailingContent: @Composable (() -> Unit)? = null
) {
    val hapticClick = onClick
    val isExpressive = LocalIsExpressiveCards.current
    val inSettingsGroup = LocalInSettingsGroup.current
    val (colorPalette, typography) = LocalAppearance.current
    val interaction = interactionSource ?: remember { MutableInteractionSource() }

    val entryModifier = if (isExpressive) {
        if (inSettingsGroup) {
            modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(5.dp))
                .background(colorPalette.background1)
                .clickable(
                    interactionSource = interaction,
                    indication = ripple(),
                    enabled = isEnabled,
                    onClick = hapticClick
                )
                .padding(horizontal = 16.dp, vertical = 14.dp)
        } else {
            modifier
                .padding(horizontal = 16.dp, vertical = 3.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(colorPalette.background1)
                .clickable(
                    interactionSource = interaction,
                    indication = ripple(),
                    enabled = isEnabled,
                    onClick = hapticClick
                )
                .padding(horizontal = 16.dp, vertical = 14.dp)
                .fillMaxWidth()
        }
    } else {
        modifier
            .clip(RoundedCornerShape(25))
            .clickable(
                interactionSource = interaction,
                indication = ripple(),
                enabled = isEnabled,
                onClick = hapticClick
            )
            .let { if (usePadding) it.padding(start = 16.dp, end = 16.dp) else it }
            .padding(vertical = 16.dp)
            .fillMaxWidth()
    }

    val contentAlpha = if (isEnabled) 1f else 0.5f

    Row(
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = entryModifier
    ) {
        Column(modifier = Modifier.weight(1f).alpha(contentAlpha)) {
            BasicText(
                text = title,
                style = typography.xs.semiBold.copy(color = colorPalette.text)
            )

            if (text != null) BasicText(
                text = text,
                style = typography.xs.semiBold.secondary
            )
        }

        trailingContent?.let { content ->
            Box(modifier = Modifier.alpha(contentAlpha)) {
                androidx.compose.runtime.CompositionLocalProvider(
                    app.vitune.android.ui.components.themed.LocalSwitchRowInteraction provides interaction
                ) { content() }
            }
        }
    }
}

@Composable
fun SettingsDescription(
    text: String,
    modifier: Modifier = Modifier,
    important: Boolean = false
) {
    val (colorPalette, typography) = LocalAppearance.current

    BasicText(
        text = text,
        style = if (important) typography.xxs.semiBold.color(colorPalette.red)
        else typography.xxs.secondary,
        modifier = modifier
            .padding(start = 16.dp, end = 16.dp)
            .padding(vertical = 4.dp)
    )
}

@Composable
fun SettingsEntryGroupText(
    title: String,
    modifier: Modifier = Modifier
) {
    val (colorPalette, typography) = LocalAppearance.current

    BasicText(
        text = title,
        style = typography.xs.semiBold.copy(colorPalette.accent),
        modifier = modifier
            .padding(start = 16.dp, end = 16.dp)
            .padding(vertical = 4.dp)
            .semantics { text = AnnotatedString(text = title) }
    )
}

@Composable
fun SettingsGroupSpacer(modifier: Modifier = Modifier) = Spacer(modifier = modifier.height(16.dp))

@Composable
fun SettingsCategoryScreen(
    title: String,
    modifier: Modifier = Modifier,
    description: String? = null,
    scrollState: ScrollState? = LocalSettingsScrollState.current ?: rememberScrollState(),
    content: @Composable ColumnScope.() -> Unit
) {
    val (colorPalette, typography) = LocalAppearance.current

    Column(
        modifier = modifier
            .background(colorPalette.background0)
            .fillMaxSize()
            .navigationBarsPadding()
            .let { if (scrollState != null) it.verticalScroll(state = scrollState) else it }
            // Keep room for the shrunk floating button (without double-counting the nav bar inset).
            .padding(
                LocalPlayerAwareWindowInsets.current
                    .only(WindowInsetsSides.Vertical + WindowInsetsSides.End)
                    .asPaddingValues()
                    .withFabClearanceClippedToNavBar()
            )
    ) {
        Header(title = title)

        description?.let { desc ->
            BasicText(
                text = desc,
                style = typography.s.secondary,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
            )
            SettingsGroupSpacer()
        }

        content()
    }
}

@Composable
fun SettingsGroup(
    title: String,
    modifier: Modifier = Modifier,
    description: String? = null,
    important: Boolean = false,
    trailingContent: @Composable (() -> Unit)? = null,
    headerContent: (@Composable ColumnScope.() -> Unit)? = null,
    footerContent: (@Composable ColumnScope.() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val isExpressive = LocalIsExpressiveCards.current
    val (colorPalette, typography) = LocalAppearance.current

    if (isExpressive) {
        Column(
            modifier = modifier
                .fillMaxWidth()
                .padding(vertical = 4.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 28.dp, end = 16.dp, top = 6.dp, bottom = 6.dp)
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    BasicText(
                        text = title,
                        style = typography.xs.semiBold.copy(colorPalette.accent),
                        modifier = Modifier.semantics { text = AnnotatedString(text = title) }
                    )

                    description?.let { description ->
                        Spacer(Modifier.height(2.dp))
                        BasicText(
                            text = description,
                            style = if (important) typography.xxs.semiBold.color(colorPalette.red)
                            else typography.xxs.secondary
                        )
                    }
                }

                trailingContent?.let {
                    it()
                }
            }

            headerContent?.let { header ->
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    content = header
                )
            }

            Spacer(Modifier.height(4.dp))

            val groupClipModifier = if (android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.P) {
                val cutoutPath = remember { Path() }
                // Android 8.x HWUI ignores nested RenderNode outline clips on child rounded cards;
                // compositing offscreen and clearing the outer corners guarantees crisp 16dp rounding.
                Modifier
                    .graphicsLayer {
                        compositingStrategy = CompositingStrategy.Offscreen
                    }
                    .drawWithContent {
                        drawContent()
                        val r = 16.dp.toPx().coerceAtMost(minOf(size.width, size.height) / 2f)
                        cutoutPath.reset()
                        cutoutPath.fillType = PathFillType.EvenOdd
                        cutoutPath.addRect(Rect(0f, 0f, size.width, size.height))
                        cutoutPath.addRoundRect(
                            RoundRect(
                                left = 0f,
                                top = 0f,
                                right = size.width,
                                bottom = size.height,
                                cornerRadius = CornerRadius(r, r)
                            )
                        )
                        drawPath(
                            path = cutoutPath,
                            color = Color.Transparent,
                            blendMode = BlendMode.Clear
                        )
                    }
            } else {
                Modifier.clip(RoundedCornerShape(16.dp))
            }

            Column(
                verticalArrangement = Arrangement.spacedBy(2.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .then(groupClipModifier)
            ) {
                CompositionLocalProvider(LocalInSettingsGroup provides true) {
                    content()
                }
            }

            footerContent?.let { footer ->
                Spacer(Modifier.height(4.dp))
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    content = footer
                )
            }

            SettingsGroupSpacer()
        }
        return
    }

    Column(modifier = modifier.fillMaxWidth()) {
        Row {
            Column {
                SettingsEntryGroupText(title = title)

                description?.let { description ->
                    SettingsDescription(
                        text = description,
                        important = important
                    )
                }
            }

            trailingContent?.let {
                Spacer(Modifier.weight(1f))
                it()
            }
        }

        headerContent?.invoke(this)

        content()

        footerContent?.invoke(this)

        SettingsGroupSpacer()
    }
}
