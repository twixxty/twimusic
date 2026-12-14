package app.vitune.android.ui.screens.settings

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import app.vitune.android.Database
import app.vitune.android.R
import app.vitune.android.preferences.AccountPreferences
import app.vitune.android.preferences.DataPreferences
import app.vitune.android.query
import app.vitune.android.transaction
import app.vitune.android.ui.screens.Route
import kotlinx.coroutines.flow.distinctUntilChanged

@Route
@Composable
fun PrivacySettings() = with(DataPreferences) {
    val eventsCount by remember { Database.eventsCount().distinctUntilChanged() }
        .collectAsState(initial = 0)
    val blacklistLength by remember { Database.blacklistLength().distinctUntilChanged() }
        .collectAsState(initial = 0)
    val queriesCount by remember { Database.queriesCount().distinctUntilChanged() }
        .collectAsState(initial = 0)

    SettingsCategoryScreen(title = stringResource(R.string.privacy)) {
        SettingsGroup(title = stringResource(R.string.incognito)) {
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
        }

        SettingsGroup(
            title = stringResource(R.string.playback_and_stats),
            footerContent = {
                AnimatedVisibility(visible = pauseHistory) {
                    SettingsDescription(
                        text = stringResource(R.string.pause_playback_history_warning),
                        important = true
                    )
                }
            }
        ) {
            SwitchSettingsEntry(
                title = stringResource(R.string.pause_playback_history),
                text = stringResource(R.string.pause_playback_history_description),
                isChecked = pauseHistory,
                onCheckedChange = { pauseHistory = !pauseHistory }
            )

            AnimatedVisibility(visible = !(pauseHistory && eventsCount == 0)) {
                SettingsEntry(
                    title = stringResource(R.string.reset_quick_picks),
                    text = if (eventsCount > 0) pluralStringResource(
                        R.plurals.format_reset_quick_picks_amount,
                        eventsCount,
                        eventsCount
                    ) else stringResource(R.string.quick_picks_empty),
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

            SwitchSettingsEntry(
                title = stringResource(R.string.report_history),
                text = stringResource(R.string.report_history_description),
                isChecked = AccountPreferences.reportHistory,
                onCheckedChange = { AccountPreferences.reportHistory = it }
            )
        }

        SettingsGroup(title = stringResource(R.string.search_history)) {
            SwitchSettingsEntry(
                title = stringResource(R.string.pause_search_history),
                text = stringResource(R.string.pause_search_history_description),
                isChecked = pauseSearchHistory,
                onCheckedChange = { pauseSearchHistory = it }
            )

            AnimatedVisibility(visible = !(pauseSearchHistory && queriesCount == 0)) {
                SettingsEntry(
                    title = stringResource(R.string.clear_search_history),
                    text = if (queriesCount > 0) stringResource(
                        R.string.format_clear_search_history_amount,
                        queriesCount
                    ) else stringResource(R.string.empty_history),
                    onClick = { query(Database::clearQueries) },
                    isEnabled = queriesCount > 0
                )
            }
        }
    }
}
