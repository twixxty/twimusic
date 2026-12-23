package app.vitune.android.ui.components.themed

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.vitune.android.preferences.AccountPreferences
import app.vitune.core.ui.LocalAppearance

/** New playlist: name plus an option to keep it off YouTube Music. */
@Composable
fun NewPlaylistDialog(
    hintText: String,
    onDismiss: () -> Unit,
    onAccept: (name: String, localOnly: Boolean) -> Unit
) {
    val (colorPalette) = LocalAppearance.current
    var name by remember { mutableStateOf("") }
    var localOnly by remember { mutableStateOf(false) }
    val accent = ButtonDefaults.textButtonColors(contentColor = colorPalette.accent)

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(28.dp),
        containerColor = colorPalette.background1,
        titleContentColor = colorPalette.text,
        textContentColor = colorPalette.textSecondary,
        title = { Text("New playlist") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    singleLine = true,
                    placeholder = { Text(hintText) },
                    shape = RoundedCornerShape(16.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = colorPalette.text,
                        unfocusedTextColor = colorPalette.text,
                        focusedBorderColor = colorPalette.accent,
                        unfocusedBorderColor = colorPalette.textDisabled,
                        cursorColor = colorPalette.accent,
                        focusedPlaceholderColor = colorPalette.textDisabled,
                        unfocusedPlaceholderColor = colorPalette.textDisabled
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
                if (AccountPreferences.isLoggedIn) Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { localOnly = !localOnly }
                ) {
                    Checkbox(
                        checked = localOnly,
                        onCheckedChange = { localOnly = it },
                        colors = CheckboxDefaults.colors(
                            checkedColor = colorPalette.accent,
                            checkmarkColor = colorPalette.onAccent,
                            uncheckedColor = colorPalette.textSecondary
                        )
                    )
                    Column(modifier = Modifier.padding(start = 4.dp)) {
                        Text(
                            "Hide from YouTube Music",
                            style = MaterialTheme.typography.bodyLarge,
                            color = colorPalette.text
                        )
                        Text(
                            "Keep this playlist on this device only",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = name.isNotBlank(),
                onClick = { onAccept(name.trim(), localOnly) },
                colors = accent
            ) { Text("Create") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, colors = accent) { Text("Cancel") }
        }
    )
}
