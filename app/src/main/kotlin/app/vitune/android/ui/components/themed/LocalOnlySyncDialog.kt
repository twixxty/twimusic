package app.vitune.android.ui.components.themed

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.vitune.android.utils.YouTubeSync
import app.vitune.core.ui.LocalAppearance
import kotlinx.coroutines.launch

/** Asks what to do with library items that exist in TwiMusic but not on YouTube Music. */
@Composable
fun LocalOnlySyncDialog() {
    val items by YouTubeSync.localOnly.collectAsState()
    if (items.isEmpty()) return

    val (colorPalette) = LocalAppearance.current
    val scope = rememberCoroutineScope()
    val accent = ButtonDefaults.textButtonColors(contentColor = colorPalette.accent)

    AlertDialog(
        onDismissRequest = YouTubeSync::snoozeLocalOnly,
        shape = RoundedCornerShape(28.dp),
        containerColor = colorPalette.background1,
        titleContentColor = colorPalette.text,
        textContentColor = colorPalette.textSecondary,
        title = { Text("Not on YouTube Music") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "${items.size} item${if (items.size == 1) "" else "s"} in your TwiMusic " +
                        "library ${if (items.size == 1) "isn't" else "aren't"} in your YouTube Music library.",
                    style = MaterialTheme.typography.bodyMedium
                )
                Column(
                    modifier = Modifier
                        .heightIn(max = 220.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    items.forEach {
                        val label = when (it.kind) {
                            "album" -> "Album"
                            "artist" -> "Artist"
                            "playlist" -> "Playlist"
                            else -> "Liked song"
                        }
                        Text(
                            text = "$label · ${it.title}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = colorPalette.text,
                            maxLines = 1,
                            modifier = Modifier.padding(vertical = 2.dp)
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { scope.launch { YouTubeSync.resolveLocalOnly(items, upload = true) } },
                colors = accent
            ) { Text("Add to YouTube") }
        },
        dismissButton = {
            Row {
                TextButton(onClick = YouTubeSync::snoozeLocalOnly, colors = accent) { Text("Later") }
                TextButton(
                    onClick = { scope.launch { YouTubeSync.resolveLocalOnly(items, upload = false) } },
                    colors = ButtonDefaults.textButtonColors(contentColor = colorPalette.text)
                ) { Text("Remove here") }
            }
        }
    )
}
