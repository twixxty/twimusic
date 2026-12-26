package app.vitune.android.ui.components.themed

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.vitune.android.R
import app.vitune.android.ui.components.FadingRow
import app.vitune.android.utils.medium
import app.vitune.core.ui.Dimensions
import app.vitune.core.ui.LocalAppearance
import app.vitune.core.ui.shimmer
import kotlin.random.Random

val LocalHeaderActionsWidth = compositionLocalOf<Dp> { Dp.Infinity }

@Composable
fun Header(
    title: String,
    modifier: Modifier = Modifier,
    onTitleClick: (() -> Unit)? = null,
    horizontalPadding: Dp = 16.dp,
    actionsContent: @Composable RowScope.() -> Unit = {}
) {
    val openDrawer = LocalOpenDrawer.current
    val titleAction = onTitleClick ?: openDrawer

    Header(
        modifier = modifier,
        horizontalPadding = horizontalPadding,
        titleContent = {
            FadingRow(
                modifier = if (titleAction != null) {
                    Modifier.clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = titleAction
                    )
                } else {
                    Modifier
                }
            ) {
                val baseTitleStyle = LocalAppearance.current.typography.xxl.medium
                val titleScale = app.vitune.android.preferences.AppearancePreferences.headerTitleScale.coerceIn(0.7f, 1.4f)
                BasicText(
                    text = title,
                    style = baseTitleStyle.copy(fontSize = baseTitleStyle.fontSize * titleScale),
                    maxLines = 1
                )
            }
        },
        actionsContent = actionsContent
    )
}

@Composable
fun Header(
    titleContent: @Composable () -> Unit,
    actionsContent: @Composable RowScope.() -> Unit,
    modifier: Modifier = Modifier,
    horizontalPadding: Dp = 16.dp
) {
    val openDrawer = LocalOpenDrawer.current
    val backAction = LocalDrawerBackAction.current
    val (colorPalette) = LocalAppearance.current
    val titleAlign = if (
        app.vitune.android.preferences.AppearancePreferences.headerTitleAlignment ==
        app.vitune.android.preferences.AppearancePreferences.HeaderTitleAlignment.Left
    ) Alignment.CenterStart else Alignment.CenterEnd

    Box(
        contentAlignment = titleAlign,
        modifier = modifier
            .padding(
                start = if (openDrawer != null || backAction != null) horizontalPadding else 4.dp,
                end = horizontalPadding
            )
            .height(Dimensions.items.headerHeight)
            .fillMaxWidth()
    ) {
        if (openDrawer != null || backAction != null) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                IconButton(
                    onClick = backAction ?: openDrawer!!,
                    icon = if (backAction != null) R.drawable.chevron_back else R.drawable.menu,
                    color = colorPalette.text,
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(colorPalette.background1)
                        .padding(10.dp)
                )

                Box(
                    contentAlignment = titleAlign,
                    modifier = Modifier.weight(1f)
                ) {
                    titleContent()
                }
            }
        } else {
            titleContent()
        }

        BoxWithConstraints(
            contentAlignment = Alignment.BottomEnd,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .fillMaxWidth()
        ) {
            CompositionLocalProvider(LocalHeaderActionsWidth provides maxWidth) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .heightIn(min = 48.dp),
                    content = actionsContent
                )
            }
        }
    }
}

@Composable
fun HeaderPlaceholder(modifier: Modifier = Modifier) = Box(
    contentAlignment = Alignment.CenterEnd,
    modifier = modifier
        .padding(horizontal = 16.dp)
        .height(Dimensions.items.headerHeight)
        .fillMaxWidth()
) {
    val (colorPalette, typography) = LocalAppearance.current
    val text = remember { List(Random.nextInt(4, 16)) { " " }.joinToString(separator = "") }

    Box(
        modifier = Modifier
            .background(colorPalette.shimmer)
            .fillMaxWidth(remember { 0.25f + Random.nextFloat() * 0.5f })
    ) {
        BasicText(
            text = text,
            style = typography.xxl.medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
