package app.vitune.android.ui.screens.settings

import android.content.Intent
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.BasicText
import androidx.compose.material3.contentColorFor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.vitune.android.LocalPlayerAwareWindowInsets
import app.vitune.android.R
import app.vitune.android.ui.components.themed.FloatingActionsContainerWithScrollToTop
import app.vitune.android.ui.components.themed.withFabClearance
import app.vitune.android.ui.components.themed.Scaffold
import app.vitune.android.ui.screens.GlobalRoutes
import app.vitune.android.ui.screens.Route
import app.vitune.android.utils.Logcat
import app.vitune.android.utils.color
import app.vitune.android.utils.getAppIcon
import app.vitune.android.utils.logcat
import app.vitune.android.utils.semiBold
import app.vitune.android.utils.smoothScrollToTop
import app.vitune.compose.routing.RouteHandler
import app.vitune.core.ui.LocalAppearance
import app.vitune.core.ui.surface
import app.vitune.core.ui.utils.ActivityIntentBundleAccessor
import kotlinx.coroutines.delay
import kotlin.time.Duration.Companion.milliseconds

@Route
@Composable
fun LogsScreen() {
    val saveableStateHolder = rememberSaveableStateHolder()
    val [tabIndex, onTabChanged] = rememberSaveable { mutableIntStateOf(0) }

    RouteHandler {
        GlobalRoutes()

        Content {
            Scaffold(
                key = "logs",
                topIconButtonId = R.drawable.chevron_back,
                onTopIconButtonClick = pop,
                tabIndex = tabIndex,
                onTabChange = onTabChanged,
                tabColumnContent = {
                    tab(0, R.string.logs, R.drawable.library)
                }
            ) { currentTabIndex ->
                saveableStateHolder.SaveableStateProvider(currentTabIndex) {
                    when (currentTabIndex) {
                        0 -> LogsList()
                    }
                }
            }
        }
    }
}

@Composable
fun LogsList(modifier: Modifier = Modifier) = Box(modifier = modifier.fillMaxSize()) {
    val logs = logcat()
    val state = rememberLazyListState()

    val [_, typography] = LocalAppearance.current
    val context = LocalContext.current

    var initial by remember { mutableStateOf(true) }
    val firstVisibleItemIndex by remember { derivedStateOf { state.firstVisibleItemIndex } }

    LaunchedEffect(logs.size) {
        if (initial && logs.isNotEmpty()) {
            delay(200.milliseconds)
            state.scrollToItem(0)
            initial = false
            return@LaunchedEffect
        }
        if (logs.isEmpty() || firstVisibleItemIndex > 1) return@LaunchedEffect

        state.smoothScrollToTop()
    }

    LazyColumn(
        state = state,
        modifier = Modifier.fillMaxSize(),
        contentPadding = LocalPlayerAwareWindowInsets.current
            .only(WindowInsetsSides.Vertical + WindowInsetsSides.End)
            .asPaddingValues().withFabClearance(),
        reverseLayout = true
    ) {
        fun get(i: Int) = logs[logs.size - i - 1]

        items(
            count = logs.size,
            key = { get(it).id },
            contentType = { get(it)::class }
        ) { i ->
            when (val line = get(i)) {
                is Logcat.FormattedLine -> FormattedLine(
                    line = line,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(4.dp)
                )

                is Logcat.RawLine -> BasicText(
                    text = line.raw,
                    style = typography.xs,
                    modifier = Modifier.padding(16.dp)
                )
            }
        }
    }

    FloatingActionsContainerWithScrollToTop(
        lazyListState = state,
        scrollIcon = R.drawable.chevron_down,
        icon = R.drawable.share_social,
        onClick = { shareAppLogs(context) }
    )
}

fun shareAppLogs(context: android.content.Context) {
    val header = buildString {
        appendLine("App: TwiMusic ${app.vitune.android.BuildConfig.VERSION_NAME} (${app.vitune.android.BuildConfig.VERSION_CODE})")
        appendLine("Device: ${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL} (${android.os.Build.DEVICE})")
        appendLine("Android: ${android.os.Build.VERSION.RELEASE} (SDK ${android.os.Build.VERSION.SDK_INT})")
        appendLine("ABIs: ${android.os.Build.SUPPORTED_ABIS.joinToString()}")
        appendLine("----------------------------------------")
    }

    Thread {
        val pid = android.os.Process.myPid().toString()
        fun readLogcat(vararg cmd: String): String = runCatching {
            val process = ProcessBuilder(*cmd)
                .redirectErrorStream(true)
                .start()
            val out = process.inputStream.bufferedReader().use { it.readText() }
            runCatching { process.waitFor() }
            out
        }.getOrElse { e ->
            "Failed to read logcat (${cmd.joinToString(" ")}): ${e.message}"
        }

        var logText = readLogcat("/system/bin/logcat", "-d", "-v", "time,year", "--pid=$pid", "-t", "2500")
        if (logText.isBlank()) {
            logText = readLogcat("/system/bin/logcat", "-d", "-v", "time", "-t", "2500")
        }
        if (logText.isBlank()) {
            logText = "(No logcat entries returned by system for PID $pid on Android ${android.os.Build.VERSION.RELEASE})"
        }

        runCatching {
            val logFile = java.io.File(context.cacheDir, "twimusic-logs.txt")
            logFile.writeText(header + logText)
            val uri = androidx.core.content.FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                logFile
            )
            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_SUBJECT, "TwiMusic Logs")
                putExtra(Intent.EXTRA_STREAM, uri)
                clipData = android.content.ClipData.newRawUri("TwiMusic Logs", uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val chooser = Intent.createChooser(sendIntent, "Share logs").apply {
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                if (context !is android.app.Activity) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            android.os.Handler(android.os.Looper.getMainLooper()).post {
                runCatching { context.startActivity(chooser) }
            }
        }
    }.start()
}

@Composable
fun LazyItemScope.FormattedLine(
    line: Logcat.FormattedLine,
    modifier: Modifier = Modifier
) {
    val [colorPalette, typography, _, thumbnailShape] = LocalAppearance.current

    val backgroundColor = remember(line, colorPalette) {
        when (line.level) {
            Logcat.FormattedLine.Level.Error -> colorPalette.red
            Logcat.FormattedLine.Level.Warning -> colorPalette.yellow
            Logcat.FormattedLine.Level.Debug -> colorPalette.blue
            Logcat.FormattedLine.Level.Info -> colorPalette.surface
            Logcat.FormattedLine.Level.Unknown -> colorPalette.textDisabled
        }
    }

    var singleLine by remember { mutableStateOf(true) }

    Column(
        modifier = modifier
            .clip(thumbnailShape)
            .clickable { singleLine = !singleLine }
            .background(backgroundColor)
            .padding(16.dp)
            .animateItem()
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Image(
                painter = painterResource(
                    getAppIcon(
                        when (line.level) {
                            Logcat.FormattedLine.Level.Error -> R.drawable.alert_circle
                            Logcat.FormattedLine.Level.Warning -> R.drawable.warning_outline
                            Logcat.FormattedLine.Level.Debug -> R.drawable.bug_outline
                            Logcat.FormattedLine.Level.Info -> R.drawable.information_circle_outline
                            Logcat.FormattedLine.Level.Unknown -> R.drawable.help_outline
                        }
                    )
                ),
                contentDescription = null,
                colorFilter = ColorFilter.tint(contentColorFor(backgroundColor))
            )
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                BasicText(
                    text = line.timestamp.toString(),
                    style = typography.xxs.color(contentColorFor(backgroundColor)),
                    modifier = Modifier.padding(start = 8.dp)
                )
                BasicText(
                    text = line.tag,
                    style = typography.xxs.semiBold.color(
                        contentColorFor(
                            backgroundColor
                        )
                    ),
                    modifier = Modifier.padding(start = 8.dp)
                )
            }
        }
        AnimatedContent(
            targetState = singleLine,
            label = "",
            transitionSpec = { EnterTransition.None togetherWith fadeOut() }
        ) { currentSingleLine ->
            BasicText(
                text = line.message,
                style = typography.xs.color(contentColorFor(backgroundColor)),
                modifier = Modifier.padding(top = 8.dp),
                maxLines = if (currentSingleLine) 1 else Int.MAX_VALUE,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
