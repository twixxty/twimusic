package app.vitune.android.ui.screens.settings

import android.annotation.SuppressLint
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import app.vitune.android.Database
import app.vitune.android.R
import app.vitune.android.preferences.DataPreferences
import app.vitune.android.query
import app.vitune.android.service.PlayerService
import app.vitune.android.transaction
import app.vitune.android.ui.components.themed.DefaultDialog
import app.vitune.android.ui.components.themed.DialogTextButton
import app.vitune.android.ui.screens.Route
import app.vitune.android.ui.theme.LocalIsExpressiveCards
import app.vitune.android.utils.medium
import app.vitune.android.utils.secondary
import app.vitune.android.utils.semiBold
import app.vitune.android.utils.toast
import app.vitune.core.ui.LocalAppearance
import app.vitune.core.ui.utils.roundedShape
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.system.exitProcess

@SuppressLint("RestrictedApi")
@Route
@Composable
fun DatabaseSettings() = with(DataPreferences) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()

    val eventsCount by remember { Database.eventsCount().distinctUntilChanged() }
        .collectAsState(initial = 0)

    val blacklistLength by remember { Database.blacklistLength().distinctUntilChanged() }
        .collectAsState(initial = 0)

    var pendingBackupSections by remember { mutableStateOf<Set<BackupSection>?>(null) }
    var showBackupDialog by remember { mutableStateOf(false) }
    var restoreUri by remember { mutableStateOf<Uri?>(null) }
    var restoreInfo by remember { mutableStateOf<BackupInfo?>(null) }

    val backupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument(mimeType = "application/zip")
    ) { uri ->
        val sections = pendingBackupSections
        pendingBackupSections = null
        if (uri == null || sections == null) return@rememberLauncherForActivityResult

        coroutineScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching { BackupManager.createBackup(context.applicationContext, uri, sections) }
            }
            result
                .onFailure { context.toast("Backup failed: ${it.message ?: "Unknown error"}") }
                .onSuccess { context.toast("Backup saved") }
        }
    }

    val restoreLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        coroutineScope.launch {
            val info = withContext(Dispatchers.IO) {
                BackupManager.inspect(context.applicationContext, uri)
            }
            if (info == null) context.toast("This file is not a valid backup")
            else {
                restoreUri = uri
                restoreInfo = info
            }
        }
    }

    if (showBackupDialog) {
        BackupSectionsDialog(
            title = "Back up",
            confirmText = "Back up",
            available = BackupSection.entries,
            onDismiss = { showBackupDialog = false },
            onConfirm = { sections ->
                showBackupDialog = false
                pendingBackupSections = sections
                val dateFormat = SimpleDateFormat("yyyyMMddHHmmss", Locale.getDefault())
                try {
                    backupLauncher.launch("TwiMusic_backup_${dateFormat.format(Date())}.zip")
                } catch (_: ActivityNotFoundException) {
                    context.toast(context.getString(R.string.no_file_chooser_installed))
                }
            }
        )
    }

    val info = restoreInfo
    val uriToRestore = restoreUri
    if (info != null && uriToRestore != null) {
        BackupSectionsDialog(
            title = "Restore",
            confirmText = "Restore",
            available = BackupSection.entries.filter { it in info.sections },
            note = "Anything you leave unticked stays as it is now. TwiMusic reloads afterwards.",
            onDismiss = {
                restoreInfo = null
                restoreUri = null
            },
            onConfirm = { sections ->
                restoreInfo = null
                restoreUri = null
                coroutineScope.launch {
                    val error = withContext(Dispatchers.IO) {
                        runCatching {
                            BackupManager.restore(context.applicationContext, uriToRestore, sections)
                        }.getOrElse { it.message ?: "Restore failed" }
                    }

                    if (error != null) {
                        context.toast(error)
                    } else {
                        context.toast("Backup restored, reloading...")
                        context.stopService(Intent(context, PlayerService::class.java))
                        val launchIntent = context.packageManager
                            .getLaunchIntentForPackage(context.packageName)
                            ?.apply {
                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
                            }
                        if (launchIntent != null) {
                            context.startActivity(launchIntent)
                        }
                        exitProcess(0)
                    }
                }
            }
        )
    }

    SettingsCategoryScreen(title = stringResource(R.string.database)) {
        SettingsGroup(title = stringResource(R.string.cleanup)) {
            SwitchSettingsEntry(
                title = stringResource(R.string.incognito_mode),
                text = stringResource(R.string.incognito_mode_description),
                isChecked = incognitoMode,
                onCheckedChange = {
                    incognitoAutoActivated = false
                    incognitoMode = it
                }
            )

            SwitchSettingsEntry(
                title = stringResource(R.string.incognito_quick_toggle),
                text = stringResource(R.string.incognito_quick_toggle_description),
                isChecked = showIncognitoQuickToggle,
                onCheckedChange = { showIncognitoQuickToggle = it }
            )

            SwitchSettingsEntry(
                title = stringResource(R.string.incognito_disable_rpc),
                text = stringResource(R.string.incognito_disable_rpc_description),
                isChecked = incognitoDisableRpc,
                onCheckedChange = { incognitoDisableRpc = it }
            )

            SwitchSettingsEntry(
                title = stringResource(R.string.incognito_monochrome_palette),
                text = stringResource(R.string.incognito_monochrome_palette_description),
                isChecked = incognitoMonochromePalette,
                onCheckedChange = { incognitoMonochromePalette = it }
            )

            SwitchSettingsEntry(
                title = stringResource(R.string.pause_playback_history),
                text = stringResource(R.string.pause_playback_history_description),
                isChecked = pauseHistory,
                onCheckedChange = { pauseHistory = !pauseHistory }
            )

            AnimatedVisibility(visible = pauseHistory) {
                SettingsDescription(
                    text = stringResource(R.string.pause_playback_history_warning),
                    important = true
                )
            }

            AnimatedVisibility(visible = !(pauseHistory && eventsCount == 0)) {
                SettingsEntry(
                    title = stringResource(R.string.reset_quick_picks),
                    text = if (eventsCount > 0) pluralStringResource(
                        R.plurals.format_reset_quick_picks_amount,
                        eventsCount,
                        eventsCount
                    )
                    else stringResource(R.string.quick_picks_empty),
                    onClick = { query(Database::clearEvents) },
                    isEnabled = eventsCount > 0
                )
            }

            SwitchSettingsEntry(
                title = stringResource(R.string.pause_playback_time),
                text = stringResource(
                    R.string.format_pause_playback_time_description,
                    topListLength
                ),
                isChecked = pausePlaytime,
                onCheckedChange = { pausePlaytime = !pausePlaytime }
            )

            SettingsEntry(
                title = stringResource(R.string.reset_blacklist),
                text = if (blacklistLength > 0) pluralStringResource(
                    R.plurals.format_reset_blacklist_description,
                    blacklistLength,
                    blacklistLength
                ) else stringResource(R.string.blacklist_empty),
                isEnabled = blacklistLength > 0,
                onClick = {
                    transaction {
                        Database.resetBlacklist()
                    }
                }
            )
        }
        SettingsGroup(
            title = stringResource(R.string.backup),
            description = stringResource(R.string.backup_description)
        ) {
            val errorMsg = stringResource(R.string.no_file_chooser_installed)

            SettingsEntry(
                title = stringResource(R.string.backup),
                text = stringResource(R.string.backup_action_description),
                onClick = { showBackupDialog = true }
            )
        }
        SettingsGroup(
            title = stringResource(R.string.restore),
            description = stringResource(R.string.restore_warning),
            important = true
        ) {
            val errorMsg = stringResource(R.string.no_file_chooser_installed)

            SettingsEntry(
                title = stringResource(R.string.restore),
                text = stringResource(R.string.restore_description),
                onClick = {
                    try {
                        restoreLauncher.launch(
                            arrayOf(
                                "application/zip",
                                "application/x-zip-compressed",
                                "application/vnd.sqlite3",
                                "application/x-sqlite3",
                                "application/octet-stream"
                            )
                        )
                    } catch (_: ActivityNotFoundException) {
                        context.toast(errorMsg)
                    }
                }
            )
        }
    }
}

@Composable
private fun BackupSectionsDialog(
    title: String,
    confirmText: String,
    available: List<BackupSection>,
    onDismiss: () -> Unit,
    onConfirm: (Set<BackupSection>) -> Unit,
    note: String? = null
) {
    val (colorPalette, typography) = LocalAppearance.current
    val isExpressive = LocalIsExpressiveCards.current
    var selected by remember { mutableStateOf(available.filter { it.defaultSelected }.toSet()) }

    DefaultDialog(
        onDismiss = onDismiss,
        horizontalAlignment = Alignment.Start
    ) {
        BasicText(
            text = title,
            style = typography.s.semiBold,
            modifier = Modifier.padding(bottom = 8.dp)
        )

        if (note != null) {
            BasicText(
                text = note,
                style = typography.xxs.secondary,
                modifier = Modifier.padding(bottom = 8.dp)
            )
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 360.dp)
                .verticalScroll(androidx.compose.foundation.rememberScrollState())
        ) {
            available.forEach { section ->
                val isChecked = section in selected
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(if (isExpressive) 12.dp.roundedShape else 8.dp.roundedShape)
                        .toggleable(
                            value = isChecked,
                            role = Role.Checkbox
                        ) {
                            selected = if (isChecked) selected - section else selected + section
                        }
                        .padding(vertical = 8.dp, horizontal = 4.dp)
                ) {
                    androidx.compose.material3.Checkbox(
                        checked = isChecked,
                        onCheckedChange = null,
                        colors = androidx.compose.material3.CheckboxDefaults.colors(
                            checkedColor = colorPalette.accent,
                            checkmarkColor = colorPalette.onAccent,
                            uncheckedColor = colorPalette.textDisabled
                        )
                    )
                    Column(modifier = Modifier.padding(start = 10.dp)) {
                        BasicText(
                            text = section.label,
                            style = typography.xs.semiBold
                        )
                        BasicText(
                            text = section.description,
                            style = typography.xxs.secondary
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
            modifier = Modifier.fillMaxWidth()
        ) {
            DialogTextButton(
                text = stringResource(R.string.cancel),
                onClick = onDismiss
            )

            DialogTextButton(
                text = confirmText,
                primary = true,
                enabled = selected.isNotEmpty(),
                onClick = { onConfirm(selected) }
            )
        }
    }
}
