package app.vitune.android.ui.items

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.movableContentOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.vitune.core.ui.Dimensions

@Composable
fun ItemContainer(
    alternative: Boolean,
    thumbnailSize: Dp,
    modifier: Modifier = Modifier,
    horizontalAlignment: Alignment.Horizontal = Alignment.Start,
    verticalAlignment: Alignment.Vertical = Alignment.CenterVertically,
    horizontalPadding: Dp = Dimensions.items.horizontalPadding,
    verticalPadding: Dp = Dimensions.items.verticalPadding,
    alternativePadding: Dp = Dimensions.items.alternativePadding,
    content: @Composable (centeredModifier: Modifier) -> Unit
) {
    val content = remember { movableContentOf(content) }

    if (alternative) Column(
        horizontalAlignment = horizontalAlignment,
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = modifier
            .padding(alternativePadding)
            .width(thumbnailSize)
    ) { content(Modifier.align(Alignment.CenterHorizontally)) }
    else Row(
        verticalAlignment = verticalAlignment,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = modifier
            .padding(
                vertical = verticalPadding,
                horizontal = horizontalPadding
            )
            .fillMaxWidth()
    ) { content(Modifier.align(Alignment.CenterVertically)) }
}

@Composable
inline fun ItemInfoContainer(
    modifier: Modifier = Modifier,
    horizontalAlignment: Alignment.Horizontal = Alignment.Start,
    content: @Composable ColumnScope.() -> Unit
) = Column(
    horizontalAlignment = horizontalAlignment,
    verticalArrangement = Arrangement.spacedBy(4.dp),
    modifier = modifier,
    content = content
)
