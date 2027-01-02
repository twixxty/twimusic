package app.vitune.android.ui.components.themed

import android.os.Parcelable
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColor
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.updateTransition
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import app.vitune.android.ui.theme.LocalIsExpressiveNavRail
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import app.vitune.core.ui.applyTvFocusHighlight
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.fastForEachIndexed
import app.vitune.android.LocalPlayerAwareWindowInsets
import app.vitune.android.R
import app.vitune.android.preferences.DiscordPreferences
import app.vitune.android.preferences.ListenTogetherPreferences
import app.vitune.android.ui.screens.listenTogetherRoute
import app.vitune.android.ui.screens.settingsRoute
import app.vitune.android.ui.screens.settings.SwitchSettingsEntry
import app.vitune.android.utils.center
import app.vitune.android.utils.color
import app.vitune.android.utils.getAppIcon
import app.vitune.android.utils.semiBold
import app.vitune.core.ui.Dimensions
import app.vitune.core.ui.LocalAppearance
import app.vitune.core.ui.utils.isLandscape
import app.vitune.core.ui.utils.roundedShape
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.toImmutableList
import kotlinx.parcelize.IgnoredOnParcel
import kotlinx.parcelize.Parcelize

class TabsBuilder @PublishedApi internal constructor() {
    companion object {
        @Composable
        inline fun rememberTabs(crossinline content: TabsBuilder.() -> Unit) = rememberSaveable(
            saver = listSaver(
                save = { it },
                restore = { it.toImmutableList() }
            )
        ) {
            TabsBuilder().apply(content).tabs.values.toImmutableList()
        }
    }

    @PublishedApi
    internal val tabs = mutableMapOf<String, Tab>()

    fun tab(
        key: Int,
        @StringRes
        title: Int,
        @DrawableRes
        icon: Int,
        canHide: Boolean = true
    ): Tab = tab(key.toString(), title, icon, canHide)

    fun tab(
        key: String,
        @StringRes
        title: Int,
        @DrawableRes
        icon: Int,
        canHide: Boolean = true
    ): Tab {
        require(key.isNotBlank()) { "key cannot be blank" }
        require(!tabs.containsKey(key)) { "key already exists" }
        require(icon != 0) { "icon is 0" }

        val ret = Tab.ResourcesTab(
            key = key,
            titleRes = title,
            icon = icon,
            canHide = canHide
        )
        tabs += key to ret
        return ret
    }

    fun tab(
        key: Int,
        title: String,
        @DrawableRes
        icon: Int,
        canHide: Boolean = true
    ): Tab = tab(key.toString(), title, icon, canHide)

    fun tab(
        key: String,
        title: String,
        @DrawableRes
        icon: Int,
        canHide: Boolean = true
    ): Tab {
        require(key.isNotBlank()) { "key cannot be blank" }
        require(title.isNotBlank()) { "title cannot be blank" }
        require(!tabs.containsKey(key)) { "key already exists" }
        require(icon != 0) { "icon is 0" }

        val ret = Tab.StaticTab(
            key = key,
            titleText = title,
            icon = icon,
            canHide = canHide
        )
        tabs += key to ret
        return ret
    }
}

@Parcelize
sealed class Tab : Parcelable {
    abstract val key: String

    @IgnoredOnParcel
    abstract val title: @Composable () -> String

    @get:DrawableRes
    abstract val icon: Int
    abstract val canHide: Boolean

    data class ResourcesTab(
        override val key: String,
        @param:StringRes
        private val titleRes: Int,
        @param:DrawableRes
        override val icon: Int,
        override val canHide: Boolean
    ) : Tab() {
        @IgnoredOnParcel
        override val title: @Composable () -> String = { stringResource(titleRes) }
    }

    data class StaticTab(
        override val key: String,
        private val titleText: String,
        @param:DrawableRes
        override val icon: Int,
        override val canHide: Boolean
    ) : Tab() {
        @IgnoredOnParcel
        override val title: @Composable () -> String = { titleText }
    }
}

fun orderedTabIndices(tabs: List<Tab>, tabOrder: List<String>): List<Int> {
    val result = ArrayList<Int>(tabs.size)
    val seen = HashSet<Int>(tabs.size)
    if (tabOrder.isNotEmpty()) {
        for (key in tabOrder) {
            val idx = tabs.indexOfFirst { it.key == key }
            if (idx >= 0 && seen.add(idx)) result.add(idx)
        }
    }
    for (idx in tabs.indices) {
        if (seen.add(idx)) result.add(idx)
    }
    return result
}

@Composable
inline fun NavigationRail(
    topIconButtonId: Int,
    noinline onTopIconButtonClick: () -> Unit,
    tabIndex: Int,
    crossinline onTabIndexChange: (Int) -> Unit,
    hiddenTabs: ImmutableList<String>,
    crossinline setHiddenTabs: (List<String>) -> Unit,
    modifier: Modifier = Modifier,
    tabsEditingTitle: String = stringResource(R.string.tabs),
    focusRailOnBack: Boolean = false,
    forceHorizontalLayout: Boolean = false,
    tabOrder: ImmutableList<String> = kotlinx.collections.immutable.persistentListOf(),
    crossinline setTabOrder: (List<String>) -> Unit = {},
    crossinline content: TabsBuilder.() -> Unit
) {
    val (colorPalette, typography) = LocalAppearance.current

    val tabs = TabsBuilder.rememberTabs(content)
    val orderedIndices = remember(tabs, tabOrder) { orderedTabIndices(tabs, tabOrder) }
    val isLandscape = isLandscape
    val useHorizontalLayout = isLandscape || forceHorizontalLayout
    val railWidth = when {
        forceHorizontalLayout -> 240.dp
        isLandscape -> Dimensions.navigationRail.widthLandscape
        else -> Dimensions.navigationRail.width
    }

    val paddingValues = (if (forceHorizontalLayout) WindowInsets.systemBars else LocalPlayerAwareWindowInsets.current)
        .only(
            WindowInsetsSides.Vertical +
                if (!forceHorizontalLayout && app.vitune.android.preferences.AppearancePreferences.navRailOnRight) {
                    WindowInsetsSides.End
                } else {
                    WindowInsetsSides.Start
                }
        )
        .asPaddingValues()

    var editing by remember { mutableStateOf(false) }
    var isRailFocused by remember { mutableStateOf(false) }

    if (editing) DefaultDialog(
        onDismiss = { editing = false },
        horizontalPadding = 0.dp
    ) {
        val hasHideableTabs = tabs.any { it.canHide }
        val orderedTabs = orderedIndices.map { tabs[it] }
        val activeTabs = orderedTabs.filter { it.key !in hiddenTabs || !it.canHide }
        val disabledTabs = if (hasHideableTabs) {
            orderedTabs.filter { it.key in hiddenTabs && it.canHide }
        } else {
            emptyList()
        }

        BasicText(
            text = tabsEditingTitle,
            style = typography.s.center.semiBold,
            modifier = Modifier
                .align(Alignment.CenterHorizontally)
                .padding(horizontal = 24.dp)
        )

        Spacer(Modifier.height(12.dp))

        DragSectionReorderList(
            activeItems = activeTabs,
            disabledItems = disabledTabs,
            itemKey = { it.key },
            itemLabel = { it.title() },
            itemIcon = { it.icon },
            activeLabel = if (hasHideableTabs) "Active" else null,
            disabledLabel = "Disabled",
            emptyDisabledHint = "Drag items here to disable",
            showDisabledSection = hasHideableTabs,
            horizontalPadding = 16.dp,
            itemBackgroundColor = colorPalette.background1,
            canDisable = { tab -> tab.canHide && activeTabs.size > 1 },
            onUpdate = { newActive, newDisabled ->
                val forcedActive = newDisabled.filter { !it.canHide }
                var ensuredActive = newActive + forcedActive
                val cleanedDisabled = newDisabled.filter { it.canHide }.toMutableList()
                if (ensuredActive.isEmpty() && cleanedDisabled.isNotEmpty()) {
                    ensuredActive = listOf(cleanedDisabled.removeAt(0))
                }
                setTabOrder((ensuredActive + cleanedDisabled).map { it.key })
                if (hasHideableTabs) {
                    setHiddenTabs(cleanedDisabled.map { it.key })
                }
            },
            modifier = Modifier.heightIn(max = 360.dp)
        )

        Spacer(Modifier.height(12.dp))

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
        ) {
            DialogTextButton(
                text = stringResource(R.string.reset),
                onClick = {
                    setTabOrder(tabs.map { it.key })
                    if (hasHideableTabs) {
                        setHiddenTabs(emptyList())
                    }
                },
                modifier = Modifier.align(Alignment.CenterStart)
            )
            DialogTextButton(
                text = stringResource(R.string.done),
                primary = true,
                onClick = { editing = false },
                modifier = Modifier.align(Alignment.CenterEnd)
            )
        }
    }

    val buttonsAtBottom = app.vitune.android.preferences.AppearancePreferences.navButtonsAtBottom &&
        !(forceHorizontalLayout && topIconButtonId == R.drawable.chevron_back)
    val isExpressive = LocalIsExpressiveNavRail.current
    val topButtonBg = if (forceHorizontalLayout) colorPalette.background2 else colorPalette.background1
    val activeTopButtonBg = colorPalette.accent.copy(alpha = 0.2f).compositeOver(
        if (forceHorizontalLayout) colorPalette.background1 else colorPalette.background0
    )
    val showTopButtonBg = isExpressive || forceHorizontalLayout

    var editingButtons by remember { mutableStateOf(false) }
    if (editingButtons) {
        NavButtonsEditorDialog(onDismiss = { editingButtons = false })
    }

    val buttonOrder = remember(app.vitune.android.preferences.AppearancePreferences.navButtonOrder) {
        parseNavButtonOrder(app.vitune.android.preferences.AppearancePreferences.navButtonOrder)
    }

    val topButtons: @Composable () -> Unit = {
        if (topIconButtonId != R.drawable.settings) {
            if (!(forceHorizontalLayout && topIconButtonId == R.drawable.chevron_back)) {
                Image(
                    painter = painterResource(getAppIcon(topIconButtonId)),
                    contentDescription = null,
                    colorFilter = ColorFilter.tint(colorPalette.textSecondary),
                    modifier = applyTvFocusHighlight(
                        modifier = Modifier,
                        shape = CircleShape,
                        scaleOnFocus = 1.08f
                    )
                        .let {
                            if (showTopButtonBg) it.background(topButtonBg, CircleShape)
                            else it
                        }
                        .clip(CircleShape)
                        .clickable(onClick = onTopIconButtonClick)
                        .padding(all = 12.dp)
                        .size(22.dp)
                )
            }
        } else {
            buttonOrder.forEach { key ->
                when (key) {
                    "settings" -> {
                        Image(
                            painter = painterResource(getAppIcon(topIconButtonId)),
                            contentDescription = stringResource(R.string.settings),
                            colorFilter = ColorFilter.tint(colorPalette.textSecondary),
                            modifier = applyTvFocusHighlight(
                                modifier = Modifier,
                                shape = CircleShape,
                                scaleOnFocus = 1.08f
                            )
                                .let {
                                    if (showTopButtonBg) it.background(topButtonBg, CircleShape)
                                    else it
                                }
                                .clip(CircleShape)
                                .combinedClickable(
                                    onClick = onTopIconButtonClick,
                                    onLongClick = { editingButtons = true }
                                )
                                .padding(all = 12.dp)
                                .size(22.dp)
                        )
                    }
                    "listen_together" -> if (ListenTogetherPreferences.showQuickAccess) {
                        Image(
                            painter = painterResource(getAppIcon(R.drawable.group)),
                            contentDescription = stringResource(R.string.listen_together),
                            colorFilter = ColorFilter.tint(colorPalette.textSecondary),
                            modifier = Modifier
                                .let {
                                    if (showTopButtonBg) it.background(topButtonBg, CircleShape)
                                    else it
                                }
                                .clip(CircleShape)
                                .combinedClickable(
                                    onClick = { listenTogetherRoute.global(null) },
                                    onLongClick = {
                                        app.vitune.android.ui.screens.settings.SettingsNavigation.pendingTabIndex = 8
                                        settingsRoute.global()
                                    }
                                )
                                .padding(all = 12.dp)
                                .size(22.dp)
                        )
                    }
                    "incognito" -> if (app.vitune.android.preferences.DataPreferences.showIncognitoQuickToggle ||
                        app.vitune.android.preferences.DataPreferences.incognitoMode
                    ) {
                        val incognitoEnabled = app.vitune.android.preferences.DataPreferences.incognitoMode
                        val incognitoCorner by animateDpAsState(
                            targetValue = if (incognitoEnabled) 12.dp else 23.dp,
                            animationSpec = spring(dampingRatio = 0.75f, stiffness = 380f),
                            label = "incognitoShape"
                        )
                        val incognitoShape = RoundedCornerShape(incognitoCorner)

                        val customIconPath = app.vitune.android.preferences.DataPreferences.incognitoCustomIconPath
                        val customIconFile = remember(customIconPath) {
                            customIconPath.takeIf { it.isNotBlank() }?.let { java.io.File(it) }
                        }
                        val customIconExists = remember(customIconFile) { customIconFile?.exists() == true }
                        val useCustomIcon = !incognitoEnabled &&
                            app.vitune.android.preferences.DataPreferences.incognitoButtonIcon != app.vitune.android.preferences.DataPreferences.IncognitoButtonIcon.Default &&
                            customIconExists

                        if (useCustomIcon && customIconFile != null) {
                            val context = androidx.compose.ui.platform.LocalContext.current
                            val iconPx = with(androidx.compose.ui.platform.LocalDensity.current) { 46.dp.roundToPx() }
                            val iconRequest = remember(context, customIconFile, iconPx) {
                                coil3.request.ImageRequest.Builder(context)
                                    .data(customIconFile)
                                    .size(iconPx)
                                    .build()
                            }
                            coil3.compose.AsyncImage(
                                model = iconRequest,
                                contentDescription = stringResource(R.string.incognito_mode),
                                contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                                modifier = Modifier
                                    .size(46.dp)
                                    .clip(incognitoShape)
                                    .combinedClickable(
                                        onClick = {
                                            app.vitune.android.preferences.DataPreferences.incognitoAutoActivated = false
                                            app.vitune.android.preferences.DataPreferences.incognitoMode =
                                                !app.vitune.android.preferences.DataPreferences.incognitoMode
                                        },
                                        onLongClick = {
                                            app.vitune.android.ui.screens.settings.SettingsNavigation.pendingTabIndex = 6
                                            settingsRoute.global()
                                        }
                                    )
                            )
                        } else {
                            Image(
                                painter = painterResource(R.drawable.ms_incognito),
                                contentDescription = stringResource(R.string.incognito_mode),
                                colorFilter = ColorFilter.tint(
                                    if (incognitoEnabled) colorPalette.accent
                                    else colorPalette.text.copy(alpha = 0.72f)
                                ),
                                modifier = Modifier
                                    .clip(incognitoShape)
                                    .let {
                                        if (showTopButtonBg) {
                                            it.background(
                                                if (incognitoEnabled) activeTopButtonBg
                                                else topButtonBg,
                                                incognitoShape
                                            )
                                        } else if (incognitoEnabled) {
                                            it.background(activeTopButtonBg, incognitoShape)
                                        } else it
                                    }
                                    .combinedClickable(
                                        onClick = {
                                            app.vitune.android.preferences.DataPreferences.incognitoAutoActivated = false
                                            app.vitune.android.preferences.DataPreferences.incognitoMode =
                                                !app.vitune.android.preferences.DataPreferences.incognitoMode
                                        },
                                        onLongClick = {
                                            app.vitune.android.ui.screens.settings.SettingsNavigation.pendingTabIndex = 6
                                            settingsRoute.global()
                                        }
                                    )
                                    .padding(all = 12.dp)
                                    .size(22.dp)
                            )
                        }
                    }
                    "discord" -> if (DiscordPreferences.showQuickToggle) {
                        val discordEnabled = DiscordPreferences.enabled
                        val discordCorner by animateDpAsState(
                            targetValue = if (discordEnabled) 12.dp else 23.dp,
                            animationSpec = spring(dampingRatio = 0.75f, stiffness = 380f),
                            label = "discordShape"
                        )
                        val discordShape = RoundedCornerShape(discordCorner)

                        Image(
                            painter = painterResource(getAppIcon(R.drawable.discord)),
                            contentDescription = stringResource(R.string.discord_rich_presence),
                            colorFilter = ColorFilter.tint(
                                if (discordEnabled) colorPalette.accent
                                else colorPalette.text.copy(alpha = 0.72f)
                            ),
                            modifier = Modifier
                                .clip(discordShape)
                                .let {
                                    if (showTopButtonBg) {
                                        it.background(
                                            if (discordEnabled) activeTopButtonBg
                                            else topButtonBg,
                                            discordShape
                                        )
                                    } else if (discordEnabled) {
                                        it.background(activeTopButtonBg, discordShape)
                                    } else it
                                }
                                .combinedClickable(
                                    onClick = {
                                        DiscordPreferences.enabled = !DiscordPreferences.enabled
                                    },
                                    onLongClick = {
                                        app.vitune.android.ui.screens.settings.SettingsNavigation.pendingTabIndex = 9
                                        settingsRoute.global()
                                    }
                                )
                                .padding(all = 12.dp)
                                .size(22.dp)
                        )
                    }
                }
            }
        }
    }

    val navAlignment = app.vitune.android.preferences.AppearancePreferences.navAlignment
    val buttonsAlignment = if (app.vitune.android.preferences.AppearancePreferences.navButtonsFollowAlignment) {
        navAlignment
    } else {
        app.vitune.android.preferences.AppearancePreferences.navButtonsAlignment
    }
    val topButtonsBlock: @Composable () -> Unit = {
        if (forceHorizontalLayout) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = when (buttonsAlignment) {
                    app.vitune.android.preferences.AppearancePreferences.NavAlignment.Left ->
                        Arrangement.spacedBy(8.dp, Alignment.Start)
                    app.vitune.android.preferences.AppearancePreferences.NavAlignment.Center ->
                        Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)
                    app.vitune.android.preferences.AppearancePreferences.NavAlignment.Right ->
                        Arrangement.spacedBy(8.dp, Alignment.End)
                },
                modifier = Modifier
                    .width(railWidth)
                    .padding(
                        top = 16.dp,
                        bottom = 12.dp,
                        start = 6.dp,
                        end = 12.dp
                    )
            ) {
                topButtons()
            }
        } else {
            val columnAlignment = if (isLandscape) {
                when (buttonsAlignment) {
                    app.vitune.android.preferences.AppearancePreferences.NavAlignment.Left -> Alignment.Start
                    app.vitune.android.preferences.AppearancePreferences.NavAlignment.Center -> Alignment.CenterHorizontally
                    app.vitune.android.preferences.AppearancePreferences.NavAlignment.Right -> Alignment.End
                }
            } else Alignment.CenterHorizontally
            Column(
                horizontalAlignment = columnAlignment,
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .width(railWidth)
                    .padding(
                        top = 16.dp,
                        bottom = 8.dp,
                        start = if (isLandscape) 12.dp else 0.dp,
                        end = if (isLandscape) 12.dp else 0.dp
                    )
            ) {
                topButtons()
            }
        }
    }

    val bottomUp = app.vitune.android.preferences.AppearancePreferences.navVerticalAlignment ==
        app.vitune.android.preferences.AppearancePreferences.NavVerticalAlignment.BottomUp
    val railScrollState = rememberScrollState()
    LaunchedEffect(bottomUp) {
        railScrollState.scrollTo(0)
    }
    val railButtonsPinnedBottom = buttonsAtBottom && !forceHorizontalLayout && !bottomUp
    val railButtonsPinnedTop = !buttonsAtBottom && !forceHorizontalLayout && bottomUp
    val railAtEdge by remember(railScrollState) {
        androidx.compose.runtime.derivedStateOf { railScrollState.value <= 4 }
    }
    val pinnedButtonsAlpha by androidx.compose.animation.core.animateFloatAsState(
        targetValue = if (railAtEdge) 1f else 0f,
        label = "railPinnedButtonsAlpha"
    )

    BoxWithConstraints(
        modifier = modifier
            .fillMaxHeight()
            .onFocusChanged { isRailFocused = it.hasFocus }
            .padding(paddingValues)
    ) {
        val viewportHeight = maxHeight
        val displayIndices = if (bottomUp) orderedIndices.reversed() else orderedIndices
        val tabFocusRequesters = remember(tabs.size) { List(tabs.size) { FocusRequester() } }
        val isTelevision = app.vitune.core.ui.LocalIsTelevision.current

        if (isTelevision && focusRailOnBack) {
            androidx.activity.compose.BackHandler(enabled = !isRailFocused) {
                tabFocusRequesters.getOrNull(tabIndex)?.let {
                    runCatching { it.requestFocus() }
                }
            }
        }

        LaunchedEffect(isTelevision) {
            if (isTelevision) {
                tabFocusRequesters.getOrNull(tabIndex)?.let {
                    runCatching { it.requestFocus() }
                }
            }
        }

        val tabsColumn: @Composable () -> Unit = {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = if (isExpressive) Arrangement.spacedBy(6.dp) else Arrangement.SpaceBetween,
            modifier = Modifier
                .width(railWidth)
                .focusProperties {
                    onEnter = {
                        if (
                            requestedFocusDirection == if (app.vitune.android.preferences.AppearancePreferences.navRailOnRight) {
                                FocusDirection.Right
                            } else FocusDirection.Left
                        ) {
                            tabFocusRequesters.getOrNull(tabIndex)?.let {
                                runCatching { it.requestFocus() }
                            }
                        }
                    }
                }
                .focusGroup()
        ) {
            val transition = updateTransition(targetState = tabIndex, label = "tabTransition")

            displayIndices.forEach { index ->
                val tab = tabs[index]
                val tabPainter = painterResource(getAppIcon(tab.icon))
                AnimatedVisibility(
                    visible = tabIndex == index || tab.key !in hiddenTabs,
                    label = ""
                ) {
                    val isSelected = tabIndex == index
                    val dothAlpha by transition.animateFloat(
                        transitionSpec = { spring(dampingRatio = 0.8f, stiffness = 380f) },
                        label = "tabAlpha"
                    ) {
                        if (it == index) 1f else 0f
                    }

                    val textColor by transition.animateColor(
                        label = "tabColor"
                    ) {
                        if (it == index) {
                            if (isExpressive) colorPalette.accent else colorPalette.text
                        } else colorPalette.textDisabled
                    }

                    val pillShape = if (isExpressive) RoundedCornerShape(24.dp) else 24.dp.roundedShape

                    val contentModifier = if (isExpressive) {
                        Modifier
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                            .then(
                                if (isLandscape) {
                                    app.vitune.core.ui.applyTvTabFocusBehavior(
                                        modifier = Modifier.focusRequester(tabFocusRequesters[index]),
                                        isSelected = isSelected,
                                        onSelect = { onTabIndexChange(index) },
                                        shape = pillShape
                                    )
                                } else {
                                    Modifier.focusRequester(tabFocusRequesters[index])
                                }
                            )
                            .clip(pillShape)
                            .let {
                                if (dothAlpha > 0f) {
                                    it.background(colorPalette.accent.copy(alpha = 0.20f * dothAlpha), pillShape)
                                } else it
                            }
                            .combinedClickable(
                                onClick = { onTabIndexChange(index) },
                                onLongClick = { editing = true }
                            )
                    } else {
                        Modifier
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                            .then(
                                if (isLandscape) {
                                    app.vitune.core.ui.applyTvTabFocusBehavior(
                                        modifier = Modifier.focusRequester(tabFocusRequesters[index]),
                                        isSelected = isSelected,
                                        onSelect = { onTabIndexChange(index) },
                                        shape = pillShape
                                    )
                                } else {
                                    Modifier.focusRequester(tabFocusRequesters[index])
                                }
                            )
                            .clip(pillShape)
                            .combinedClickable(
                                onClick = { onTabIndexChange(index) },
                                onLongClick = { editing = true }
                            )
                    }

                    if (useHorizontalLayout) {
                        when (navAlignment) {
                            app.vitune.android.preferences.AppearancePreferences.NavAlignment.Center -> {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center,
                                    modifier = contentModifier
                                        .fillMaxWidth()
                                        .height(44.dp)
                                        .padding(horizontal = 12.dp)
                                ) {
                                    if (dothAlpha > 0.01f) {
                                        Image(
                                            painter = tabPainter,
                                            contentDescription = null,
                                            colorFilter = ColorFilter.tint(
                                                if (isExpressive) colorPalette.accent else (if (isSelected) colorPalette.accent else colorPalette.text)
                                            ),
                                            modifier = Modifier
                                                .size((18f * dothAlpha).dp)
                                                .graphicsLayer {
                                                    alpha = dothAlpha
                                                    val s = 0.7f + 0.3f * dothAlpha
                                                    scaleX = s
                                                    scaleY = s
                                                }
                                        )
                                        Spacer(modifier = Modifier.width((6f * dothAlpha).dp))
                                    }
                                    BasicText(
                                        text = tab.title(),
                                        style = typography.xs.semiBold.color(textColor).copy(
                                            textAlign = androidx.compose.ui.text.style.TextAlign.Center
                                        ),
                                        overflow = TextOverflow.Ellipsis,
                                        maxLines = 2
                                    )
                                }
                            }
                            app.vitune.android.preferences.AppearancePreferences.NavAlignment.Right -> {
                                Box(
                                    contentAlignment = Alignment.CenterEnd,
                                    modifier = contentModifier
                                        .fillMaxWidth()
                                        .height(44.dp)
                                        .padding(start = 12.dp, end = 16.dp)
                                ) {
                                    Image(
                                        painter = tabPainter,
                                        contentDescription = null,
                                        colorFilter = ColorFilter.tint(
                                            if (isExpressive) colorPalette.accent else (if (isSelected) colorPalette.accent else colorPalette.text)
                                        ),
                                        modifier = Modifier
                                            .align(Alignment.CenterEnd)
                                            .size(18.dp)
                                            .graphicsLayer {
                                                alpha = dothAlpha
                                                val s = 0.7f + 0.3f * dothAlpha
                                                scaleX = s
                                                scaleY = s
                                            }
                                    )

                                    BasicText(
                                        text = tab.title(),
                                        style = typography.xs.semiBold.color(textColor).copy(
                                            textAlign = androidx.compose.ui.text.style.TextAlign.End
                                        ),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(start = 24.dp)
                                            .graphicsLayer {
                                                translationX = -24.dp.toPx() * dothAlpha
                                            },
                                        overflow = TextOverflow.Ellipsis,
                                        maxLines = 2
                                    )
                                }
                            }
                            app.vitune.android.preferences.AppearancePreferences.NavAlignment.Left -> {
                                Box(
                                    contentAlignment = Alignment.CenterStart,
                                    modifier = contentModifier
                                        .fillMaxWidth()
                                        .height(44.dp)
                                        .padding(start = 16.dp, end = 12.dp)
                                ) {
                                    Image(
                                        painter = tabPainter,
                                        contentDescription = null,
                                        colorFilter = ColorFilter.tint(
                                            if (isExpressive) colorPalette.accent else (if (isSelected) colorPalette.accent else colorPalette.text)
                                        ),
                                        modifier = Modifier
                                            .align(Alignment.CenterStart)
                                            .size(18.dp)
                                            .graphicsLayer {
                                                alpha = dothAlpha
                                                val s = 0.7f + 0.3f * dothAlpha
                                                scaleX = s
                                                scaleY = s
                                            }
                                    )

                                    BasicText(
                                        text = tab.title(),
                                        style = typography.xs.semiBold.color(textColor).copy(
                                            textAlign = androidx.compose.ui.text.style.TextAlign.Start
                                        ),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(end = 24.dp)
                                            .graphicsLayer {
                                                translationX = 24.dp.toPx() * dothAlpha
                                            },
                                        overflow = TextOverflow.Ellipsis,
                                        maxLines = 2
                                    )
                                }
                            }
                        }
                    } else if (isExpressive) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = contentModifier
                                .width(48.dp)
                                .wrapContentHeight()
                                .heightIn(min = 68.dp)
                                .padding(vertical = 14.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center,
                                modifier = Modifier
                                    .vertical()
                                    .rotate(-90f)
                            ) {
                                Image(
                                    painter = tabPainter,
                                    contentDescription = null,
                                    colorFilter = ColorFilter.tint(colorPalette.accent),
                                    modifier = Modifier
                                        .size(16.dp)
                                        .graphicsLayer {
                                            alpha = dothAlpha
                                        }
                                )

                                Spacer(Modifier.width(6.dp))

                                BasicText(
                                    text = tab.title(),
                                    style = typography.xs.semiBold.center.color(textColor),
                                    overflow = TextOverflow.Ellipsis,
                                    maxLines = 1,
                                    modifier = Modifier.graphicsLayer {
                                        translationX = -11.dp.toPx() * (1f - dothAlpha)
                                    }
                                )
                            }
                        }
                    } else {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = contentModifier.padding(horizontal = 8.dp)
                        ) {
                            Image(
                                painter = tabPainter,
                                contentDescription = null,
                                colorFilter = ColorFilter.tint(
                                    if (tabIndex == index) colorPalette.text else colorPalette.textDisabled
                                ),
                                modifier = Modifier
                                    .vertical(enabled = true)
                                    .graphicsLayer {
                                        alpha = dothAlpha
                                        translationX = (1f - dothAlpha) * -48.dp.toPx()
                                        rotationZ = -90f
                                    }
                                    .size(Dimensions.navigationRail.iconOffset * 2)
                            )

                            BasicText(
                                text = tab.title(),
                                style = typography.xs.semiBold.center.color(textColor),
                                modifier = Modifier
                                    .vertical(enabled = true)
                                    .rotate(-90f)
                                    .padding(horizontal = 16.dp),
                                overflow = TextOverflow.Ellipsis,
                                maxLines = 2
                            )
                        }
                    }
                }
            }
        }
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = when {
                railButtonsPinnedBottom || railButtonsPinnedTop -> Arrangement.SpaceBetween
                !bottomUp -> Arrangement.Top
                else -> Arrangement.Bottom
            },
            modifier = Modifier
                .then(
                    if (bottomUp || railButtonsPinnedBottom) Modifier.heightIn(min = viewportHeight)
                    else Modifier.fillMaxHeight()
                )
                .verticalScroll(railScrollState, reverseScrolling = bottomUp)
                .padding(
                    top = if (bottomUp && !buttonsAtBottom && forceHorizontalLayout) 84.dp else 0.dp,
                    bottom = if (buttonsAtBottom && forceHorizontalLayout) 84.dp else 0.dp
                )
        ) {
            if (!bottomUp) {
                if (!buttonsAtBottom) {
                    topButtonsBlock()
                    tabsColumn()
                } else if (railButtonsPinnedBottom) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Spacer(modifier = Modifier.height(16.dp))
                        tabsColumn()
                    }
                    topButtonsBlock()
                } else {
                    Spacer(modifier = Modifier.height(16.dp))
                    tabsColumn()
                }
            } else if (railButtonsPinnedTop) {
                topButtonsBlock()
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    tabsColumn()
                    Spacer(modifier = Modifier.height(16.dp))
                }
            } else {
                Spacer(modifier = Modifier.height(16.dp))
                tabsColumn()
                if (buttonsAtBottom && !forceHorizontalLayout) {
                    topButtonsBlock()
                } else {
                    Spacer(modifier = Modifier.height(16.dp))
                }
            }
        }

        if (railButtonsPinnedBottom && railScrollState.maxValue > 0 && pinnedButtonsAlpha > 0.01f) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .graphicsLayer { alpha = pinnedButtonsAlpha }
                    .background(
                        androidx.compose.ui.graphics.Brush.verticalGradient(
                            0f to androidx.compose.ui.graphics.Color.Transparent,
                            0.35f to colorPalette.background0,
                            1f to colorPalette.background0
                        )
                    )
                    .padding(top = 28.dp)
            ) {
                topButtonsBlock()
            }
        } else if (railButtonsPinnedTop && railScrollState.maxValue > 0 && pinnedButtonsAlpha > 0.01f) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .graphicsLayer { alpha = pinnedButtonsAlpha }
                    .background(
                        androidx.compose.ui.graphics.Brush.verticalGradient(
                            0f to colorPalette.background0,
                            0.65f to colorPalette.background0,
                            1f to androidx.compose.ui.graphics.Color.Transparent
                        )
                    )
                    .padding(bottom = 28.dp)
            ) {
                topButtonsBlock()
            }
        } else if (forceHorizontalLayout && buttonsAtBottom) {
            Box(
                modifier = Modifier.align(Alignment.BottomCenter)
            ) {
                topButtonsBlock()
            }
        } else if (forceHorizontalLayout && bottomUp) {
            Box(
                modifier = Modifier.align(Alignment.TopCenter)
            ) {
                topButtonsBlock()
            }
        }
    }
}

fun Modifier.vertical(enabled: Boolean = true) =
    if (enabled)
        layout { measurable, constraints ->
            val placeable = measurable.measure(constraints.copy(maxWidth = Int.MAX_VALUE))
            layout(placeable.height, placeable.width) {
                placeable.place(
                    x = -(placeable.width / 2 - placeable.height / 2),
                    y = -(placeable.height / 2 - placeable.width / 2)
                )
            }
        } else this

private val DefaultNavButtonKeys = listOf("settings", "listen_together", "incognito", "discord")

fun parseNavButtonOrder(raw: String): List<String> {
    val parsed = raw.split(",").map { it.trim() }.filter { it in DefaultNavButtonKeys }.distinct()
    val missing = DefaultNavButtonKeys.filter { it !in parsed }
    return parsed + missing
}

@Composable
fun NavButtonsEditorDialog(onDismiss: () -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val (colorPalette, typography) = LocalAppearance.current
    var order by remember {
        mutableStateOf(parseNavButtonOrder(app.vitune.android.preferences.AppearancePreferences.navButtonOrder))
    }

    fun isEnabled(key: String): Boolean = when (key) {
        "settings" -> true
        "listen_together" -> ListenTogetherPreferences.showQuickAccess
        "incognito" -> app.vitune.android.preferences.DataPreferences.showIncognitoQuickToggle
        else -> DiscordPreferences.showQuickToggle
    }

    val activeKeys = order.filter { isEnabled(it) }
    val disabledKeys = order.filter { !isEnabled(it) }

    DefaultDialog(
        onDismiss = onDismiss,
        horizontalPadding = 0.dp
    ) {
        BasicText(
            text = "Quick access buttons",
            style = typography.s.center.semiBold,
            modifier = Modifier
                .align(Alignment.CenterHorizontally)
                .padding(horizontal = 24.dp)
        )

        Spacer(Modifier.height(12.dp))

        DragSectionReorderList(
            activeItems = activeKeys,
            disabledItems = disabledKeys,
            itemKey = { it },
            itemLabel = { key ->
                when (key) {
                    "settings" -> stringResource(R.string.settings)
                    "listen_together" -> stringResource(R.string.listen_together)
                    "incognito" -> stringResource(R.string.incognito_mode)
                    else -> stringResource(R.string.discord_rich_presence)
                }
            },
            itemIcon = { key ->
                when (key) {
                    "settings" -> R.drawable.settings
                    "listen_together" -> R.drawable.group
                    "incognito" -> R.drawable.ms_incognito
                    else -> R.drawable.discord
                }
            },
            activeLabel = "Active",
            disabledLabel = "Disabled",
            emptyDisabledHint = "Drag buttons here to disable",
            horizontalPadding = 16.dp,
            itemBackgroundColor = colorPalette.background1,
            canDisable = { it != "settings" },
            onDisableBlocked = {
                android.widget.Toast.makeText(context, "no", android.widget.Toast.LENGTH_SHORT).show()
            },
            onUpdate = { newActive, newDisabled ->
                val ensuredActive = if ("settings" in newActive) newActive else listOf("settings") + newActive
                val cleanedDisabled = newDisabled.filter { it != "settings" }
                val combined = ensuredActive + cleanedDisabled
                order = combined
                app.vitune.android.preferences.AppearancePreferences.navButtonOrder = combined.joinToString(",")
                ListenTogetherPreferences.showQuickAccess = "listen_together" in ensuredActive
                app.vitune.android.preferences.DataPreferences.showIncognitoQuickToggle = "incognito" in ensuredActive
                DiscordPreferences.showQuickToggle = "discord" in ensuredActive
            },
            modifier = Modifier.heightIn(max = 360.dp)
        )

        Spacer(Modifier.height(12.dp))

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
        ) {
            DialogTextButton(
                text = stringResource(R.string.reset),
                onClick = {
                    order = DefaultNavButtonKeys
                    app.vitune.android.preferences.AppearancePreferences.navButtonOrder =
                        DefaultNavButtonKeys.joinToString(",")
                    ListenTogetherPreferences.showQuickAccess = false
                    app.vitune.android.preferences.DataPreferences.showIncognitoQuickToggle = false
                    DiscordPreferences.showQuickToggle = false
                },
                modifier = Modifier.align(Alignment.CenterStart)
            )
            DialogTextButton(
                text = stringResource(R.string.done),
                primary = true,
                onClick = onDismiss,
                modifier = Modifier.align(Alignment.CenterEnd)
            )
        }
    }
}
