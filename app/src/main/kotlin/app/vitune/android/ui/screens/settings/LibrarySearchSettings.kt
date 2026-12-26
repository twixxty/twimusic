package app.vitune.android.ui.screens.settings

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import app.vitune.android.R
import app.vitune.android.preferences.AppearancePreferences
import app.vitune.android.preferences.DataPreferences
import app.vitune.android.ui.components.themed.SliderDialog
import app.vitune.android.ui.components.themed.SliderDialogBody
import app.vitune.android.ui.screens.Route
import kotlin.math.roundToInt

@Route
@Composable
fun LibrarySearchSettings() {
    SettingsCategoryScreen(title = stringResource(R.string.library_and_search)) {
        SettingsGroup(title = stringResource(R.string.songs)) {
            SwitchSettingsEntry(
                title = stringResource(R.string.swipe_to_hide_song),
                text = stringResource(R.string.swipe_to_hide_song_description),
                isChecked = AppearancePreferences.swipeToHideSong,
                onCheckedChange = { AppearancePreferences.swipeToHideSong = it }
            )
            AnimatedVisibility(visible = AppearancePreferences.swipeToHideSong) {
                SwitchSettingsEntry(
                    title = stringResource(R.string.swipe_to_hide_song_confirm),
                    text = stringResource(R.string.swipe_to_hide_song_confirm_description),
                    isChecked = AppearancePreferences.swipeToHideSongConfirm,
                    onCheckedChange = { AppearancePreferences.swipeToHideSongConfirm = it }
                )
            }
            SwitchSettingsEntry(
                title = stringResource(R.string.hide_explicit),
                text = stringResource(R.string.hide_explicit_description),
                isChecked = AppearancePreferences.hideExplicit,
                onCheckedChange = { AppearancePreferences.hideExplicit = it }
            )
            AnimatedVisibility(visible = !AppearancePreferences.hideExplicit) {
                SwitchSettingsEntry(
                    title = stringResource(R.string.explicit_badge_on_title),
                    text = stringResource(R.string.explicit_badge_on_title_description),
                    isChecked = AppearancePreferences.explicitBadgeOnTitle,
                    onCheckedChange = { AppearancePreferences.explicitBadgeOnTitle = it }
                )
            }
        }

        SettingsGroup(title = stringResource(R.string.search)) {
            SwitchSettingsEntry(
                title = stringResource(R.string.search_back_to_home),
                text = stringResource(R.string.search_back_to_home_description),
                isChecked = DataPreferences.searchBackToHome,
                onCheckedChange = { DataPreferences.searchBackToHome = it }
            )
            SwitchSettingsEntry(
                title = stringResource(R.string.open_all_tab_on_search),
                text = stringResource(R.string.open_all_tab_on_search_desc),
                isChecked = DataPreferences.openAllTabOnSearch,
                onCheckedChange = { DataPreferences.openAllTabOnSearch = it }
            )
        }

        SettingsGroup(title = stringResource(R.string.playlists)) {
            SwitchSettingsEntry(
                title = stringResource(R.string.auto_sync_playlists),
                text = stringResource(R.string.auto_sync_playlists_description),
                isChecked = DataPreferences.autoSyncPlaylists,
                onCheckedChange = { DataPreferences.autoSyncPlaylists = it }
            )

            IntSettingsEntry(
                title = stringResource(R.string.top_list_length),
                text = stringResource(R.string.top_list_length_description),
                currentValue = DataPreferences.topListLength,
                setValue = { DataPreferences.topListLength = it },
                range = 1..500
            )
        }

        SettingsGroup(title = stringResource(R.string.quick_picks)) {
            EnumValueSelectorSettingsEntry(
                title = stringResource(R.string.quick_picks_source),
                selectedValue = DataPreferences.quickPicksSource,
                onValueSelect = { DataPreferences.quickPicksSource = it },
                valueText = { it.displayName() }
            )

            SwitchSettingsEntry(
                title = stringResource(R.string.quick_picks_cache),
                text = stringResource(R.string.quick_picks_cache_description),
                isChecked = DataPreferences.shouldCacheQuickPicks,
                onCheckedChange = { DataPreferences.shouldCacheQuickPicks = it }
            )
        }

        SettingsGroup(title = stringResource(R.string.dynamic_thumbnails)) {
            var selectingThumbnailSize by remember { mutableStateOf(false) }

            SettingsEntry(
                title = stringResource(R.string.max_dynamic_thumbnail_size),
                text = stringResource(R.string.max_dynamic_thumbnail_size_description),
                onClick = { selectingThumbnailSize = true }
            )

            if (selectingThumbnailSize) SliderDialog(
                onDismiss = { selectingThumbnailSize = false },
                title = stringResource(R.string.max_dynamic_thumbnail_size)
            ) {
                SliderDialogBody(
                    provideState = {
                        remember(AppearancePreferences.maxThumbnailSize) {
                            mutableFloatStateOf(AppearancePreferences.maxThumbnailSize.toFloat())
                        }
                    },
                    onSlideComplete = { AppearancePreferences.maxThumbnailSize = it.roundToInt() },
                    min = 32f,
                    max = 1920f,
                    toDisplay = { stringResource(R.string.format_px, it.roundToInt()) },
                    steps = 58
                )
            }
        }
    }
}
