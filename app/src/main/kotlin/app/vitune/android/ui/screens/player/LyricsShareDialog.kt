package app.vitune.android.ui.screens.player

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.FileProvider
import app.vitune.android.preferences.PlayerPreferences
import app.vitune.core.ui.LocalAppearance
import coil3.imageLoader
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.toBitmap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.roundToInt

/** Writes the image to cache/images and opens the system share sheet for it. */
suspend fun shareLyricsImage(context: Context, image: ImageBitmap, chooserTitle: String): Boolean {
    val uri = withContext(Dispatchers.IO) {
        val directory = File(context.cacheDir, "images").apply { mkdirs() }
        val file = File.createTempFile("lyrics_", ".png", directory)
        try {
            file.outputStream().use {
                check(image.asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it))
            }
            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        } catch (e: Exception) {
            file.delete()
            throw e
        }
    }
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "image/png"
        putExtra(Intent.EXTRA_STREAM, uri)
        clipData = ClipData.newUri(context.contentResolver, chooserTitle, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(intent, chooserTitle).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    return true
}

fun shareLyricsText(context: Context, content: String) {
    context.startActivity(
        Intent.createChooser(
            Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, content)
            },
            "Share lyrics"
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    )
}

@Composable
fun LyricsShareDialog(
    text: String,
    mediaId: String,
    title: String,
    artist: String,
    artworkUrl: String?,
    onDismiss: () -> Unit
) {
    val (colorPalette, typography) = LocalAppearance.current
    val context = LocalContext.current
    val appName = "TwiMusic"
    val isLocal = !Regex("[A-Za-z0-9_-]{11}").matches(mediaId)
    val shareUrl = "https://music.youtube.com/watch?v=$mediaId".takeUnless { isLocal }
    val shareText = buildString {
        append('"').append(text).append('"')
        append("\n\n").append(title).append(" - ").append(artist)
        if (shareUrl != null) append('\n').append(shareUrl)
    }

    var useStoryLayout by remember(mediaId) { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    var style by remember {
        mutableStateOf(
            decodeLyricsImageStyle(
                PlayerPreferences.lyricsShareImageStyle,
                alignment = when (PlayerPreferences.lyricsTextPosition) {
                    PlayerPreferences.LyricsTextPosition.Left -> TextAlign.Left
                    PlayerPreferences.LyricsTextPosition.Right -> TextAlign.Right
                    else -> TextAlign.Center
                }
            )
        )
    }
    val latestStyle by rememberUpdatedState(style)
    DisposableEffect(Unit) {
        onDispose { PlayerPreferences.lyricsShareImageStyle = latestStyle.encodeForStorage() }
    }

    var artwork by remember { mutableStateOf<ImageBitmap?>(null) }
    var blurredArtwork by remember { mutableStateOf<ImageBitmap?>(null) }
    var palette by remember { mutableStateOf(emptyList<Color>()) }
    var loadingArtwork by remember { mutableStateOf(artworkUrl != null) }
    var artworkFailed by remember { mutableStateOf(false) }
    LaunchedEffect(artworkUrl) {
        try {
            if (artworkUrl != null) {
                val result = context.imageLoader.execute(
                    ImageRequest.Builder(context)
                        .data(artworkUrl)
                        .size(1024)
                        .allowHardware(false)
                        .build()
                )
                val bitmap = (result as? SuccessResult)?.image?.toBitmap()
                if (bitmap != null) {
                    val image = bitmap.asImageBitmap()
                    val prepared = withContext(Dispatchers.Default) { prepareLyricsArtwork(image) }
                    artwork = image
                    palette = prepared.first
                    blurredArtwork = prepared.second
                } else artworkFailed = true
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            artworkFailed = true
        } finally {
            loadingArtwork = false
        }
    }

    val measurer = rememberTextMeasurer(cacheSize = 0)
    val renderMutex = remember { Mutex() }
    val direction = LocalLayoutDirection.current
    val storyBackgroundColor = colorPalette.background0
    val storyCardColor = colorPalette.background2
    val storyTextColor = colorPalette.text
    val storySecondaryColor = colorPalette.textSecondary

    suspend fun render(sizePx: Int): ImageBitmap = withContext(Dispatchers.Default) {
        renderMutex.withLock {
            renderLyricsImage(
                lyrics = text,
                title = title,
                artist = artist,
                appName = appName,
                artwork = artwork,
                blurredArtwork = blurredArtwork,
                palette = palette,
                style = style,
                textMeasurer = measurer,
                layoutDirection = direction,
                sizePx = sizePx,
                story = useStoryLayout,
                storyBackgroundColor = storyBackgroundColor,
                storyCardColor = storyCardColor,
                storyTextColor = storyTextColor,
                storySecondaryColor = storySecondaryColor,
                shareUrl = shareUrl
            )
        }
    }

    var bitmap by remember(text, style, artwork, useStoryLayout) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(
        text, title, artist, style, artwork, blurredArtwork, palette, loadingArtwork,
        direction, useStoryLayout, storyBackgroundColor, storyCardColor, storyTextColor,
        storySecondaryColor, shareUrl
    ) {
        if (!loadingArtwork) {
            delay(80)
            failed = false
            try {
                bitmap = render(540)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                failed = true
            }
        }
    }

    Dialog(
        onDismissRequest = { if (!busy) onDismiss() },
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = !busy,
            dismissOnClickOutside = !busy
        )
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .padding(horizontal = 12.dp, vertical = 16.dp)
                .widthIn(max = 560.dp)
                .fillMaxWidth()
                .heightIn(max = 880.dp)
                .fillMaxHeight(0.9f)
                .clip(RoundedCornerShape(24.dp))
                .background(colorPalette.background1)
                .padding(16.dp)
        ) {
            BasicText(
                text = if (useStoryLayout) "Customize image" else "Customize colors",
                style = typography.l.copy(color = colorPalette.text, fontWeight = FontWeight.SemiBold)
            )
            BasicText(
                text = "Scroll below the preview to customize your image.",
                style = typography.xxs.copy(color = colorPalette.textSecondary)
            )
            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ShareChip("Square image", !useStoryLayout, !busy) { useStoryLayout = false }
                    ShareChip("Story image", useStoryLayout, !busy) { useStoryLayout = true }
                }
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .widthIn(max = 420.dp)
                            .fillMaxWidth()
                            .aspectRatio(if (useStoryLayout) 9f / 16f else 1f)
                    ) {
                        bitmap?.let {
                            Image(bitmap = it, contentDescription = "Preview", modifier = Modifier.fillMaxWidth())
                        }
                        if (bitmap == null && !failed) {
                            BasicText("…", style = typography.l.copy(color = colorPalette.textSecondary))
                        }
                    }
                }
                if (artworkFailed) {
                    BasicText(
                        "Artwork could not be loaded. You can still share with a solid background.",
                        style = typography.xs.copy(color = colorPalette.textSecondary)
                    )
                }

                SectionLabel("Text size: ${(style.textScale * 100).roundToInt()}%")
                ShareSlider(style.textScale, 0.5f..2f, !busy) { style = style.copy(textScale = it) }
                SectionLabel("Content scale: ${(style.contentScale * 100).roundToInt()}%")
                ShareSlider(style.contentScale, 0.6f..1.35f, !busy) { style = style.copy(contentScale = it) }
                BasicText(
                    text = "Reset to auto-fit",
                    style = typography.xs.copy(color = colorPalette.accent, fontWeight = FontWeight.SemiBold),
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .clickable(enabled = !busy) { style = style.copy(textScale = 1f, contentScale = 1f) }
                        .padding(horizontal = 8.dp, vertical = 8.dp)
                )

                if (!useStoryLayout) {
                    SectionLabel("Background")
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                    ) {
                        LyricsImageBackground.entries.forEach { background ->
                            ShareChip(
                                label = when (background) {
                                    LyricsImageBackground.SOLID -> "Solid"
                                    LyricsImageBackground.BLUR -> "Blurred artwork"
                                    LyricsImageBackground.GRADIENT -> "Gradient"
                                },
                                selected = style.background == background,
                                enabled = !busy &&
                                    (background == LyricsImageBackground.SOLID || artwork != null)
                            ) { style = style.copy(background = background) }
                        }
                    }
                    ColorSwatches(
                        "Background color",
                        (palette + listOf(
                            Color(0xFF242424), Color(0xFF121212), Color.White, Color.Black, Color(0xFFF5F5F5)
                        )).distinct(),
                        style.backgroundColor,
                        !busy
                    ) { style = style.copy(backgroundColor = it) }
                    ColorSwatches(
                        "Text color",
                        (palette + listOf(Color.White, Color.Black, Color(0xFF1DB954))).distinct(),
                        style.textColor,
                        !busy
                    ) { style = style.copy(textColor = it) }
                    ColorSwatches(
                        "Secondary text color",
                        (palette.map { it.copy(alpha = 0.7f) } + listOf(
                            Color.White.copy(alpha = 0.7f),
                            Color.Black.copy(alpha = 0.7f),
                            Color(0xFF1DB954)
                        )).distinct(),
                        style.secondaryColor,
                        !busy
                    ) { style = style.copy(secondaryColor = it) }
                }
            }
            if (failed) {
                BasicText(
                    "Could not create or export the image. Try again.",
                    style = typography.xs.copy(color = colorPalette.red)
                )
            }
            // Two equal buttons on one line, Cancel underneath, so nothing gets squeezed or overlaps.
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                ActionButton("Share as text", !busy, Modifier.weight(1f)) {
                    shareLyricsText(context, shareText)
                    onDismiss()
                }
                ActionButton(if (busy) "Working…" else "Share image", bitmap != null && !busy, Modifier.weight(1f)) {
                    busy = true
                    failed = false
                    scope.launch {
                        try {
                            val image = render(2160)
                            if (shareLyricsImage(context, image, "Share lyrics")) onDismiss()
                        } catch (e: CancellationException) {
                            throw e
                        } catch (_: Exception) {
                            failed = true
                        } finally {
                            busy = false
                        }
                    }
                }
            }
            BasicText(
                text = "Cancel",
                style = typography.xs.copy(color = colorPalette.text, fontWeight = FontWeight.SemiBold),
                modifier = Modifier
                    .align(Alignment.End)
                    .clip(RoundedCornerShape(50))
                    .clickable(enabled = !busy) { onDismiss() }
                    .padding(horizontal = 16.dp, vertical = 10.dp)
            )
        }
    }
}

@Composable
private fun SectionLabel(text: String) {
    val (colorPalette, typography) = LocalAppearance.current
    BasicText(text, style = typography.xs.copy(color = colorPalette.text, fontWeight = FontWeight.SemiBold))
}

@Composable
private fun ShareChip(label: String, selected: Boolean, enabled: Boolean, onClick: () -> Unit) {
    val (colorPalette, typography) = LocalAppearance.current
    BasicText(
        text = label,
        maxLines = 1,
        style = typography.xs.copy(
            color = when {
                !enabled -> colorPalette.textDisabled
                selected -> colorPalette.onAccent
                else -> colorPalette.text
            },
            fontWeight = FontWeight.Medium
        ),
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(if (selected) colorPalette.accent else colorPalette.background2)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp)
    )
}

@Composable
private fun ActionButton(label: String, enabled: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val (colorPalette, typography) = LocalAppearance.current
    BasicText(
        text = label,
        maxLines = 1,
        style = typography.xs.copy(
            color = if (enabled) colorPalette.onAccent else colorPalette.textDisabled,
            fontWeight = FontWeight.SemiBold,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center
        ),
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(if (enabled) colorPalette.accent else colorPalette.background2)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp)
    )
}

@Composable
private fun ShareSlider(
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    enabled: Boolean,
    onChange: (Float) -> Unit
) {
    val colorPalette = LocalAppearance.current.colorPalette
    Slider(
        value = value,
        onValueChange = onChange,
        valueRange = range,
        enabled = enabled,
        colors = SliderDefaults.colors(
            thumbColor = colorPalette.accent,
            activeTrackColor = colorPalette.accent,
            inactiveTrackColor = colorPalette.background2
        )
    )
}

@Composable
private fun ColorSwatches(
    label: String,
    colors: List<Color>,
    selected: Color,
    enabled: Boolean,
    onSelect: (Color) -> Unit
) {
    val colorPalette = LocalAppearance.current.colorPalette
    SectionLabel(label)
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
    ) {
        colors.forEach { color ->
            Box(
                Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(color)
                    .border(
                        2.dp,
                        if (color == selected) colorPalette.accent else colorPalette.textDisabled,
                        RoundedCornerShape(8.dp)
                    )
                    .clickable(enabled = enabled) { onSelect(color) }
            )
        }
    }
}
