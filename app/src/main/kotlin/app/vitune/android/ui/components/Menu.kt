package app.vitune.android.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.LocalOverscrollFactory
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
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
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.times
import app.vitune.android.LocalPlayerAwareWindowInsets
import app.vitune.android.ui.modifiers.pressable
import kotlinx.coroutines.delay

val LocalMenuState = staticCompositionLocalOf { MenuState() }

@Stable
class MenuState {
    var isDisplayed by mutableStateOf(false)
        private set

    var content by mutableStateOf<@Composable () -> Unit>({})
        private set

    fun display(content: @Composable () -> Unit) {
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

    var wasExpanded by remember { mutableStateOf(false) }
    var wasDisplayed by remember { mutableStateOf(false) }

    BackHandler(enabled = state.isDisplayed) {
        state.hide()
    }

    LaunchedEffect(state.isDisplayed) {
        if (state.isDisplayed) {
            wasDisplayed = true
            wasExpanded = false
            bottomSheetState.expandSoft()
            delay(60L)
            runCatching { menuFocusRequester.requestFocus() }
        } else {
            wasExpanded = false
            bottomSheetState.dismissSoft()
            if (wasDisplayed) {
                wasDisplayed = false
                delay(60L)
                if (!focusManager.moveFocus(FocusDirection.Enter)) {
                    view.requestFocus()
                }
            }
        }
    }

    LaunchedEffect(bottomSheetState.expanded) {
        if (state.isDisplayed && bottomSheetState.expanded) {
            wasExpanded = true
        }
    }

    LaunchedEffect(bottomSheetState.collapsed) {
        if (wasExpanded && bottomSheetState.collapsed) {
            state.hide()
        }
    }

    AnimatedVisibility(
        visible = state.isDisplayed,
        enter = fadeIn(),
        exit = fadeOut()
    ) {
        Spacer(
            modifier = Modifier
                .pressable(onRelease = state::hide)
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
