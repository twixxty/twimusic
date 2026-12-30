package app.vitune.android.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.LocalOverscrollFactory
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.times
import app.vitune.android.LocalPlayerAwareWindowInsets
import kotlinx.coroutines.delay

val LocalMenuState = staticCompositionLocalOf { MenuState() }

@Stable
class MenuState {
    var isDisplayed by mutableStateOf(false)
        private set

    var content by mutableStateOf<@Composable () -> Unit>({})
        private set

    /** Focus groups of the screens below the menu; the focused item is remembered across it. */
    val focusOwners = mutableListOf<FocusRequester>()
    private var savedOwner: FocusRequester? = null

    @OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
    fun saveFocus() {
        // Keep an earlier save when this one finds nothing: menus open from menus, and then the
        // focus is already inside the first menu, not in the screen below it.
        val owner = focusOwners.firstOrNull { runCatching { it.saveFocusedChild() }.getOrDefault(false) }
        if (owner != null) savedOwner = owner
    }

    @OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
    fun restoreFocus(): Boolean {
        val owner = savedOwner ?: return false
        savedOwner = null
        return runCatching { owner.restoreFocusedChild() }.getOrDefault(false)
    }

    fun display(content: @Composable () -> Unit) {
        app.vitune.core.ui.TvKeyGuard.focusMovedWhileHeld()
        if (!isDisplayed) saveFocus()
        this.content = content
        isDisplayed = true
    }

    fun hide() {
        isDisplayed = false
    }
}

@Composable
fun BottomSheetMenu(
    modifier: Modifier = Modifier,
    state: MenuState = LocalMenuState.current
) = BoxWithConstraints(modifier = modifier) {
    val windowInsets = LocalPlayerAwareWindowInsets.current
    val menuFocusRequester = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    val view = LocalView.current

    val height = 0.8f * maxHeight

    val bottomSheetState = rememberBottomSheetState(
        dismissedBound = -windowInsets
            .only(WindowInsetsSides.Bottom)
            .asPaddingValues()
            .calculateBottomPadding(),
        expandedBound = height
    )

    var wasDisplayed by remember { mutableStateOf(false) }

    BackHandler(enabled = state.isDisplayed) {
        state.hide()
    }

    LaunchedEffect(bottomSheetState, state.isDisplayed) {
        if (state.isDisplayed) {
            bottomSheetState.expandSoft()
        } else if (!bottomSheetState.dismissed) {
            bottomSheetState.dismissSoft()
        }
    }

    LaunchedEffect(state.isDisplayed) {
        if (state.isDisplayed) {
            wasDisplayed = true
        } else if (wasDisplayed) {
            wasDisplayed = false
            delay(60L)
            if (!state.restoreFocus() && !focusManager.moveFocus(FocusDirection.Enter)) {
                view.requestFocus()
            }
        }
    }

    // Safety net for a menu left half-way (interrupted animation): settle to what the state says.
    LaunchedEffect(bottomSheetState) {
        while (true) {
            delay(400L)
            bottomSheetState.enforce(state.isDisplayed)
        }
    }

    LaunchedEffect(state.isDisplayed, bottomSheetState, bottomSheetState.dismissed) {
        if (state.isDisplayed && !bottomSheetState.dismissed) {
            delay(60L)
            runCatching { menuFocusRequester.requestFocus() }
        }
    }

    AnimatedVisibility(
        visible = state.isDisplayed,
        enter = fadeIn(),
        exit = fadeOut()
    ) {
        Spacer(
            modifier = Modifier
                .pointerInput(Unit) {
                    detectTapGestures(onTap = { state.hide() })
                }
                .alpha(bottomSheetState.progress * 0.5f)
                .background(Color.Black)
                .fillMaxSize()
        )
    }

    CompositionLocalProvider(LocalOverscrollFactory provides null) {
        if (!bottomSheetState.dismissed) BottomSheet( // This way the back gesture gets handled correctly
            state = bottomSheetState,
            collapsedContent = { },
            onDismiss = { state.hide() },
            indication = null,
            // Only as big as the sheet itself, so taps next to it reach the dimmed background
            // and close the menu (a full-screen sheet box swallowed them).
            contentModifier = Modifier.align(Alignment.BottomCenter),
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            Column(
                verticalArrangement = Arrangement.Bottom,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    // Landscape / tablets: don't stretch the sheet across the whole screen.
                    .widthIn(max = 560.dp)
                    .sizeIn(maxHeight = height)
                    .focusRequester(menuFocusRequester)
                    .focusGroup()
                    .onPreviewKeyEvent { keyEvent ->
                        if (keyEvent.type == KeyEventType.KeyDown && (keyEvent.key == Key.Back || keyEvent.key == Key.Escape)) {
                            state.hide()
                            true
                        } else false
                    }
                    .nestedScroll(bottomSheetState.preUpPostDownNestedScrollConnection)
            ) {
                state.content()
            }
        }
    }
}
