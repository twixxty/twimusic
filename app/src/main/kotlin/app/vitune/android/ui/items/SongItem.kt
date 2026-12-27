package app.vitune.android.ui.items

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.media3.common.MediaItem
import app.vitune.android.R
import app.vitune.android.models.Song
import app.vitune.android.preferences.AppearancePreferences
import app.vitune.android.ui.components.themed.TextPlaceholder
import app.vitune.android.utils.getAppIcon
import app.vitune.android.utils.medium
import app.vitune.android.utils.normalizeDurationText
import app.vitune.android.utils.secondary
import app.vitune.android.utils.semiBold
import app.vitune.android.utils.thumbnail
import app.vitune.core.ui.Dimensions
import app.vitune.core.ui.LocalAppearance
import app.vitune.core.ui.shimmer
import app.vitune.core.ui.utils.px
import app.vitune.core.ui.utils.songBundle
import app.vitune.providers.innertube.Innertube
import coil3.compose.AsyncImage

@Composable
fun SongItem(
    song: Innertube.SongItem,
    thumbnailSize: Dp,
    modifier: Modifier = Modifier,
    showDuration: Boolean = true,
    clip: Boolean = true,
    isPlaying: Boolean = false,
    alternative: Boolean = false,
    hideExplicit: Boolean = AppearancePreferences.hideExplicit,
    horizontalPadding: Dp = Dimensions.items.horizontalPadding,
    verticalPadding: Dp = Dimensions.items.verticalPadding
) = SongItem(
    modifier = modifier,
    thumbnailUrl = song.thumbnail?.size(thumbnailSize.px),
    title = song.info?.name,
    authors = song.authors?.joinToString("") { it.name.orEmpty() }?.trim()?.takeIf { it.isNotEmpty() },
    duration = song.durationText,
    explicit = song.explicit,
    thumbnailSize = thumbnailSize,
    showDuration = showDuration,
    clip = clip,
    isPlaying = isPlaying,
    alternative = alternative,
    hideExplicit = hideExplicit,
    horizontalPadding = horizontalPadding,
    verticalPadding = verticalPadding
)

@Composable
fun SongItem(
    song: MediaItem,
    thumbnailSize: Dp,
    modifier: Modifier = Modifier,
    onThumbnailContent: (@Composable BoxScope.() -> Unit)? = null,
    trailingContent: (@Composable () -> Unit)? = null,
    showDuration: Boolean = true,
    clip: Boolean = true,
    isPlaying: Boolean = false,
    hideExplicit: Boolean = AppearancePreferences.hideExplicit
) {
    val extras = remember(song) { song.mediaMetadata.extras?.songBundle }

    SongItem(
        modifier = modifier,
        thumbnailUrl = song.mediaMetadata.artworkUri?.thumbnail(thumbnailSize.px)?.toString(),
        title = song.mediaMetadata.title?.toString(),
        authors = song.mediaMetadata.artist?.toString(),
        duration = extras?.durationText,
        explicit = extras?.explicit == true,
        thumbnailSize = thumbnailSize,
        onThumbnailContent = onThumbnailContent,
        trailingContent = trailingContent,
        showDuration = showDuration,
        clip = clip,
        isPlaying = isPlaying,
        hideExplicit = hideExplicit
    )
}

@Composable
fun SongItem(
    song: Song,
    thumbnailSize: Dp,
    modifier: Modifier = Modifier,
    index: Int? = null,
    onThumbnailContent: @Composable (BoxScope.() -> Unit)? = null,
    trailingContent: @Composable (() -> Unit)? = null,
    showDuration: Boolean = true,
    clip: Boolean = true,
    isPlaying: Boolean = false,
    hideExplicit: Boolean = AppearancePreferences.hideExplicit,
    horizontalPadding: Dp = Dimensions.items.horizontalPadding,
    verticalPadding: Dp = Dimensions.items.verticalPadding
) = SongItem(
    modifier = modifier,
    index = index,
    thumbnailUrl = song.thumbnailUrl?.thumbnail(thumbnailSize.px),
    title = song.title,
    authors = song.artistsText,
    duration = song.durationText,
    explicit = song.explicit,
    thumbnailSize = thumbnailSize,
    onThumbnailContent = onThumbnailContent,
    trailingContent = trailingContent,
    showDuration = showDuration,
    clip = clip,
    isPlaying = isPlaying,
    hideExplicit = hideExplicit,
    horizontalPadding = horizontalPadding,
    verticalPadding = verticalPadding
)

@Composable
private fun SongItem(
    thumbnailUrl: String?,
    title: String?,
    authors: String?,
    duration: String?,
    explicit: Boolean,
    thumbnailSize: Dp,
    modifier: Modifier = Modifier,
    index: Int? = null,
    onThumbnailContent: @Composable (BoxScope.() -> Unit)? = null,
    trailingContent: @Composable (() -> Unit)? = null,
    showDuration: Boolean = true,
    clip: Boolean = true,
    isPlaying: Boolean = false,
    alternative: Boolean = false,
    hideExplicit: Boolean = AppearancePreferences.hideExplicit,
    horizontalPadding: Dp = Dimensions.items.horizontalPadding,
    verticalPadding: Dp = Dimensions.items.verticalPadding
) {
    val [colorPalette, typography, _, thumbnailShape] = LocalAppearance.current

    SongItem(
        title = title,
        authors = authors,
        duration = duration,
        explicit = explicit,
        thumbnailSize = thumbnailSize,
        thumbnailContent = {
            Box(
                modifier = Modifier
                    .clip(thumbnailShape)
                    .background(colorPalette.background1)
                    .fillMaxSize()
            ) {
                AsyncImage(
                    model = thumbnailUrl,
                    error = painterResource(id = app.vitune.android.preferences.AppearancePreferences.appLogo.iconDrawableRes),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )

                if (index != null) {
                    Box(
                        modifier = Modifier
                            .background(color = Color.Black.copy(alpha = 0.75f))
                            .fillMaxSize()
                    )
                    BasicText(
                        text = "${index + 1}",
                        style = typography.xs.semiBold.copy(color = Color.White),
                        modifier = Modifier.align(Alignment.Center)
                    )
                }
            }

            onThumbnailContent?.invoke(this)
        },
        modifier = modifier,
        trailingContent = trailingContent,
        showDuration = showDuration,
        clip = clip,
        isPlaying = isPlaying,
        alternative = alternative,
        hideExplicit = hideExplicit,
        horizontalPadding = horizontalPadding,
        verticalPadding = verticalPadding
    )
}

@Composable
private fun SongItem(
    title: String?,
    authors: String?,
    duration: String?,
    explicit: Boolean,
    thumbnailSize: Dp,
    thumbnailContent: @Composable BoxScope.() -> Unit,
    modifier: Modifier = Modifier,
    trailingContent: @Composable (() -> Unit)? = null,
    showDuration: Boolean = true,
    clip: Boolean = true,
    isPlaying: Boolean = false,
    alternative: Boolean = false,
    hideExplicit: Boolean = AppearancePreferences.hideExplicit,
    horizontalPadding: Dp = Dimensions.items.horizontalPadding,
    verticalPadding: Dp = Dimensions.items.verticalPadding
) {
    val (colorPalette, typography, thumbnailShapeCorners) = LocalAppearance.current

    val backgroundColor by animateColorAsState(
        targetValue = if (isPlaying) colorPalette.background2 else Color.Transparent,
        label = ""
    )

    if (!(hideExplicit && explicit)) ItemContainer(
        alternative = alternative,
        thumbnailSize = thumbnailSize,
        horizontalPadding = horizontalPadding,
        verticalPadding = verticalPadding,
        modifier = modifier
            .let { base ->
                if (alternative || horizontalPadding < Dimensions.items.horizontalPadding) {
                    base.background(backgroundColor)
                } else {
                    val horizontalInset = (horizontalPadding / 2).coerceIn(0.dp, 8.dp)
                    val verticalInset = 2.dp
                    val innerHorizontalGap = (horizontalPadding - horizontalInset).coerceAtLeast(0.dp)
                    val innerVerticalGap = (verticalPadding - verticalInset).coerceAtLeast(0.dp)
                    val highlightCornerRadius = thumbnailShapeCorners + minOf(innerHorizontalGap, innerVerticalGap)
                    base.drawBehind {
                        if (backgroundColor != Color.Transparent) {
                            val hPx = horizontalInset.toPx()
                            val vPx = verticalInset.toPx()
                            val radiusPx = highlightCornerRadius.toPx()
                            drawRoundRect(
                                color = backgroundColor,
                                topLeft = Offset(hPx, vPx),
                                size = Size(
                                    width = (size.width - hPx * 2f).coerceAtLeast(0f),
                                    height = (size.height - vPx * 2f).coerceAtLeast(0f)
                                ),
                                cornerRadius = CornerRadius(radiusPx, radiusPx)
                            )
                        }
                    }
                }
            }
            .let {
                if (clip) Modifier.clip(LocalAppearance.current.thumbnailShape) then it
                else it
            }
    ) {
        Box(
            modifier = Modifier.size(thumbnailSize),
            content = thumbnailContent
        )

        ItemInfoContainer {
            val displayAuthors = authors?.trim()?.takeIf { it.isNotEmpty() }
            val hasAuthors = displayAuthors != null
            val showExplicitOnTitle = explicit && (AppearancePreferences.explicitBadgeOnTitle || !hasAuthors)
            val showExplicitBelow = explicit && !AppearancePreferences.explicitBadgeOnTitle && hasAuthors
            val showDurationBelow = showDuration && !alternative && !duration.isNullOrBlank()

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    BasicText(
                        text = title.orEmpty(),
                        style = typography.xs.semiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(
                            weight = 1f,
                            fill = false
                        )
                    )

                    if (showExplicitOnTitle) Image(
                        painter = painterResource(getAppIcon(R.drawable.explicit)),
                        contentDescription = "Explicit",
                        colorFilter = ColorFilter.tint(colorPalette.text),
                        modifier = Modifier.size(15.dp)
                    )
                }

                trailingContent?.invoke()
            }

            if (hasAuthors || showDurationBelow) Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (displayAuthors != null) Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    BasicText(
                        text = displayAuthors,
                        style = typography.xs.semiBold.secondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(
                            weight = 1f,
                            fill = false
                        )
                    )

                    if (showExplicitBelow) Image(
                        painter = painterResource(getAppIcon(R.drawable.explicit)),
                        contentDescription = "Explicit",
                        colorFilter = ColorFilter.tint(colorPalette.text),
                        modifier = Modifier.size(15.dp)
                    )
                }

                if (showDurationBelow) duration?.let {
                    BasicText(
                        text = normalizeDurationText(duration),
                        style = typography.xxs.secondary.medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }
            }
        }
    } else Unit
}

@Composable
fun SongItemPlaceholder(
    thumbnailSize: Dp,
    modifier: Modifier = Modifier,
    horizontalPadding: Dp = Dimensions.items.horizontalPadding
) = ItemContainer(
    alternative = false,
    thumbnailSize = thumbnailSize,
    horizontalPadding = horizontalPadding,
    modifier = modifier
) {
    val [colorPalette, _, _, thumbnailShape] = LocalAppearance.current

    Spacer(
        modifier = Modifier
            .background(color = colorPalette.shimmer, shape = thumbnailShape)
            .size(thumbnailSize)
    )

    ItemInfoContainer {
        TextPlaceholder()
        TextPlaceholder()
    }
}
