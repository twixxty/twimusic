package app.vitune.android.ui.screens.player

import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.media3.common.PlaybackException
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.HttpDataSource
import app.vitune.android.R
import app.vitune.android.service.LoginRequiredException
import app.vitune.android.service.PlayableFormatNotFoundException
import app.vitune.android.service.RestrictedVideoException
import app.vitune.android.service.UnplayableException
import app.vitune.android.service.VideoIdMismatchException
import app.vitune.android.utils.center
import app.vitune.android.utils.color
import app.vitune.android.utils.isInPip
import app.vitune.android.utils.medium
import app.vitune.core.ui.LocalAppearance
import app.vitune.core.ui.onOverlay
import app.vitune.core.ui.overlay
import java.net.ConnectException
import java.net.SocketException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.nio.channels.UnresolvedAddressException

@Composable
fun PlaybackError(
    isDisplayed: Boolean,
    messageProvider: @Composable () -> String,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) = Box(modifier = modifier) {
    val (colorPalette, typography) = LocalAppearance.current
    val message by rememberUpdatedState(newValue = messageProvider())
    val pip = isInPip()

    AnimatedVisibility(
        visible = isDisplayed,
        enter = fadeIn(),
        exit = fadeOut()
    ) {
        Spacer(
            modifier = Modifier
                .pointerInput(Unit) {
                    detectTapGestures(onTap = { onDismiss() })
                }
                .fillMaxSize()
                .background(Color.Black.copy(0.8f))
        )
    }

    AnimatedContent(
        targetState = message.takeIf { isDisplayed },
        transitionSpec = {
            ContentTransform(
                targetContentEnter = slideInVertically { -it },
                initialContentExit = slideOutVertically { -it },
                sizeTransform = null
            )
        },
        label = "",
        modifier = Modifier.fillMaxWidth()
    ) { currentMessage ->
        if (currentMessage != null) BasicText(
            text = currentMessage,
            style = typography.xs.center.medium.color(colorPalette.onOverlay),
            modifier = Modifier
                .background(colorPalette.overlay.copy(alpha = 0.4f))
                .padding(all = 8.dp)
                .fillMaxWidth(),
            maxLines = if (pip) 1 else Int.MAX_VALUE,
            overflow = TextOverflow.Ellipsis
        )
    }

    if (isDisplayed && !pip) {
        val context = androidx.compose.ui.platform.LocalContext.current
        app.vitune.android.ui.components.themed.SecondaryTextButton(
            text = "Share logs",
            onClick = { app.vitune.android.ui.screens.settings.shareAppLogs(context) },
            modifier = Modifier
                .align(androidx.compose.ui.Alignment.BottomCenter)
                .padding(bottom = 16.dp)
        )
    }
}

@Composable
@OptIn(UnstableApi::class)
internal fun playbackErrorMessage(error: PlaybackException?): String {
    if (error == null) return stringResource(R.string.error_unknown_playback)
    val chain = mutableListOf<Throwable>()
    val visited = mutableSetOf<Throwable>()
    var cur: Throwable? = error
    while (cur != null && visited.add(cur) && chain.size < 10) {
        chain += cur
        cur = cur.cause
    }
    val hasNetworkCause = chain.any {
        it is UnresolvedAddressException ||
            it is UnknownHostException ||
            it is SocketTimeoutException ||
            it is SocketException ||
            it is ConnectException
    }
    val httpCode = chain.firstNotNullOfOrNull { (it as? HttpDataSource.InvalidResponseCodeException)?.responseCode }
    return when {
        hasNetworkCause -> stringResource(R.string.error_network)
        chain.any { it is PlayableFormatNotFoundException } -> stringResource(R.string.error_unplayable)
        chain.any { it is UnplayableException } -> stringResource(R.string.error_source_deleted)
        chain.any { it is LoginRequiredException || it is RestrictedVideoException } ->
            stringResource(R.string.error_server_restrictions)
        chain.any { it is VideoIdMismatchException } -> stringResource(R.string.error_id_mismatch)
        httpCode != null -> "${stringResource(R.string.error_unknown_playback)} (HTTP $httpCode)"
        else -> chain.lastOrNull()?.let { root ->
            "${stringResource(R.string.error_unknown_playback)}: ${root.javaClass.simpleName}" +
                (root.message?.takeIf { it.isNotBlank() }?.let { " ($it)" } ?: "")
        } ?: stringResource(R.string.error_unknown_playback)
    }
}
