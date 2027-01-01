/*
 * Copyright (C) 2026 twixxty
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program. If not, see <https://www.gnu.org/licenses/>.
 */

package app.vitune.android.ui.screens.settings

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.vitune.android.LocalPlayerAwareWindowInsets
import app.vitune.android.R
import app.vitune.android.lyrics.LyricsProviderRegistry
import app.vitune.android.preferences.LyricsPreferences
import app.vitune.android.preferences.LyricsPriorityMode
import app.vitune.android.preferences.PlayerPreferences
import app.vitune.android.ui.components.themed.Header
import app.vitune.android.ui.components.themed.IconButton
import app.vitune.android.ui.components.themed.SecondaryTextButton
import app.vitune.android.ui.components.themed.Switch
import app.vitune.android.ui.components.themed.withFabClearanceClippedToNavBar
import app.vitune.android.ui.screens.Route
import app.vitune.android.utils.medium
import app.vitune.android.utils.secondary
import app.vitune.android.utils.semiBold
import app.vitune.core.ui.LocalAppearance
import kotlin.math.roundToInt

@Route
@Composable
fun LyricsSettings() = with(PlayerPreferences) {
    val (colorPalette, typography) = LocalAppearance.current
    val scrollState = LocalSettingsScrollState.current ?: rememberScrollState()
    val windowInsets = LocalPlayerAwareWindowInsets.current

    Column(
        modifier = Modifier
            .background(colorPalette.background0)
            .fillMaxSize()
            .padding(
                windowInsets
                    .only(WindowInsetsSides.Top + WindowInsetsSides.End)
                    .asPaddingValues()
            )
    ) {
        Header(title = stringResource(R.string.lyrics))

        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            val previewHeight = minOf(260.dp, maxHeight * 0.36f)
            Column(modifier = Modifier.fillMaxSize()) {
                LyricsSettingsPreview(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(previewHeight)
                        .padding(horizontal = 16.dp)
                )

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .verticalScroll(scrollState)
                        .navigationBarsPadding()
                        .padding(
                            windowInsets
                                .only(WindowInsetsSides.Bottom)
                                .asPaddingValues()
                                .withFabClearanceClippedToNavBar()
                        )
                        .padding(top = 12.dp)
                ) {
        SettingsGroup(title = stringResource(R.string.lyrics_style_and_layout)) {
            EnumValueSelectorSettingsEntry(
                title = stringResource(R.string.lyrics_animation_style),
                selectedValue = lyricsAnimationStyle,
                onValueSelect = { lyricsAnimationStyle = it },
                valueText = { it.displayName() }
            )

            EnumValueSelectorSettingsEntry(
                title = stringResource(R.string.lyrics_location),
                selectedValue = lyricsLocation,
                onValueSelect = { lyricsLocation = it },
                valueText = { it.displayName() }
            )

            EnumValueSelectorSettingsEntry(
                title = stringResource(R.string.lyrics_text_position),
                selectedValue = lyricsTextPosition,
                onValueSelect = { lyricsTextPosition = it },
                valueText = { it.name }
            )

            SwitchSettingsEntry(
                title = stringResource(R.string.lyrics_use_app_font),
                text = stringResource(R.string.lyrics_use_app_font_description),
                isChecked = lyricsUseAppFont,
                onCheckedChange = { lyricsUseAppFont = it }
            )
        }

        SettingsGroup(title = stringResource(R.string.lyrics_effects_and_motion)) {
            SwitchSettingsEntry(
                title = stringResource(R.string.lyrics_line_blur),
                text = stringResource(R.string.lyrics_line_blur_description),
                isChecked = lyricsLineBlur,
                onCheckedChange = { lyricsLineBlur = it }
            )

            SwitchSettingsEntry(
                title = stringResource(R.string.lyrics_shine),
                text = stringResource(R.string.lyrics_shine_description),
                isChecked = lyricsShine,
                onCheckedChange = { lyricsShine = it }
            )

            SwitchSettingsEntry(
                title = stringResource(R.string.lyrics_fade),
                text = stringResource(R.string.lyrics_fade_description),
                isChecked = lyricsFade,
                onCheckedChange = { lyricsFade = it }
            )

            SwitchSettingsEntry(
                title = "Slide up when opening",
                text = "Smoothly glide the lyrics upward as they fade in",
                isChecked = lyricsOpenSlideUp,
                onCheckedChange = { lyricsOpenSlideUp = it }
            )

            SwitchSettingsEntry(
                title = stringResource(R.string.lyrics_glow),
                text = stringResource(R.string.lyrics_glow_description),
                isChecked = lyricsGlow,
                onCheckedChange = { lyricsGlow = it }
            )

            var speedSlider by remember(lyricsScrollSpeed) { mutableFloatStateOf(lyricsScrollSpeed) }
            SliderSettingsEntry(
                title = stringResource(R.string.lyrics_scroll_speed),
                text = stringResource(R.string.lyrics_scroll_speed_description),
                state = speedSlider,
                onSlide = { speedSlider = it },
                onSlideComplete = { lyricsScrollSpeed = speedSlider },
                toDisplay = { String.format(java.util.Locale.US, "%.1fx", it) },
                range = 0.5f..2f,
                steps = 14,
                defaultValue = 1f
            )
        }

        SettingsGroup(title = stringResource(R.string.lyrics_performance_and_fullscreen)) {
            SwitchSettingsEntry(
                title = stringResource(R.string.hide_lyrics_fullscreen_button),
                text = stringResource(R.string.hide_lyrics_fullscreen_button_description),
                isChecked = hideLyricsFullscreenButton,
                onCheckedChange = { hideLyricsFullscreenButton = it }
            )
            SwitchSettingsEntry(
                title = stringResource(R.string.dim_bottom_bar_in_fullscreen),
                text = stringResource(R.string.dim_bottom_bar_in_fullscreen_description),
                isChecked = dimBottomBarInFullscreen,
                onCheckedChange = { dimBottomBarInFullscreen = it }
            )
        }

        SettingsGroup(title = stringResource(R.string.lyrics_translation_and_romanization)) {
            SwitchSettingsEntry(
                title = stringResource(R.string.lyrics_translation),
                text = stringResource(R.string.lyrics_translation_description),
                isChecked = lyricsShowTranslation,
                onCheckedChange = { lyricsShowTranslation = it }
            )

            AnimatedVisibility(visible = lyricsShowTranslation) {
                SwitchSettingsEntry(
                    title = stringResource(R.string.lyrics_auto_translate),
                    text = stringResource(R.string.lyrics_auto_translate_description),
                    isChecked = lyricsAutoTranslate,
                    onCheckedChange = { lyricsAutoTranslate = it }
                )
            }

            SwitchSettingsEntry(
                title = stringResource(R.string.lyrics_romanization),
                text = stringResource(R.string.lyrics_romanization_description),
                isChecked = lyricsShowRomanization,
                onCheckedChange = { lyricsShowRomanization = it }
            )

            AnimatedVisibility(visible = lyricsShowRomanization) {
                SwitchSettingsEntry(
                    title = stringResource(R.string.lyrics_romanized_only),
                    text = stringResource(R.string.lyrics_romanized_only_description),
                    isChecked = lyricsRomanizedOnly,
                    onCheckedChange = { lyricsRomanizedOnly = it }
                )
            }
        }

        SettingsGroup(title = stringResource(R.string.lyrics_player_line_group)) {
            SwitchSettingsEntry(
                title = stringResource(R.string.lyrics_player_line),
                text = stringResource(R.string.lyrics_player_line_description),
                isChecked = lyricsPlayerLine,
                onCheckedChange = { lyricsPlayerLine = it }
            )

            val showActiveLineOptions = lyricsPlayerLine || lyricsMiniPlayer
            AnimatedVisibility(visible = showActiveLineOptions) {
                EnumValueSelectorSettingsEntry(
                    title = "Active line style",
                    selectedValue = lyricsPlayerLineStyle,
                    onValueSelect = { lyricsPlayerLineStyle = it },
                    valueText = { it.displayName() }
                )
            }

            AnimatedVisibility(visible = showActiveLineOptions) {
                EnumValueSelectorSettingsEntry(
                    title = stringResource(R.string.lyrics_line_sync),
                    selectedValue = lyricsPlayerLineSync,
                    onValueSelect = { lyricsPlayerLineSync = it },
                    valueText = { it.displayName() }
                )
            }

            val isRevealStyle = lyricsPlayerLineStyle == PlayerPreferences.LyricsLineStyle.Reveal
            val isNoneAnim = lyricsAnimationStyle == PlayerPreferences.LyricsAnimationStyle.None
            val supportsBounce = lyricsAnimationStyle != PlayerPreferences.LyricsAnimationStyle.Simple &&
                lyricsAnimationStyle != PlayerPreferences.LyricsAnimationStyle.None
            val supportsGlow = lyricsAnimationStyle == PlayerPreferences.LyricsAnimationStyle.Apple ||
                lyricsAnimationStyle == PlayerPreferences.LyricsAnimationStyle.Accompanist ||
                lyricsAnimationStyle == PlayerPreferences.LyricsAnimationStyle.Braccato ||
                lyricsAnimationStyle == PlayerPreferences.LyricsAnimationStyle.Expressive

            AnimatedVisibility(visible = showActiveLineOptions && isRevealStyle) {
                EnumValueSelectorSettingsEntry(
                    title = stringResource(R.string.lyrics_line_alignment),
                    selectedValue = lyricsPlayerLineAlignment,
                    onValueSelect = { lyricsPlayerLineAlignment = it },
                    valueText = { it.displayName() }
                )
            }

            SwitchSettingsEntry(
                title = stringResource(R.string.lyrics_mini_player),
                text = stringResource(R.string.lyrics_mini_player_description),
                isChecked = lyricsMiniPlayer,
                onCheckedChange = { lyricsMiniPlayer = it }
            )

            AnimatedVisibility(visible = showActiveLineOptions && isRevealStyle && !isNoneAnim) {
                Column {
                    SwitchSettingsEntry(
                        title = stringResource(R.string.lyrics_player_line_blur),
                        text = stringResource(R.string.lyrics_player_line_blur_description),
                        isChecked = lyricsPlayerLineBlur,
                        onCheckedChange = { lyricsPlayerLineBlur = it }
                    )

                    SwitchSettingsEntry(
                        title = "Zoom out animation",
                        text = "Subtly zoom out the active lyric line while it plays",
                        isChecked = lyricsPlayerLineZoomOut,
                        onCheckedChange = { lyricsPlayerLineZoomOut = it }
                    )
                }
            }

            AnimatedVisibility(visible = showActiveLineOptions && supportsGlow) {
                SwitchSettingsEntry(
                    title = stringResource(R.string.lyrics_glow),
                    text = stringResource(R.string.lyrics_glow_description),
                    isChecked = lyricsGlow,
                    onCheckedChange = { lyricsGlow = it }
                )
            }

            AnimatedVisibility(visible = showActiveLineOptions && supportsBounce) {
                SwitchSettingsEntry(
                    title = stringResource(R.string.lyrics_bounce),
                    text = stringResource(R.string.lyrics_bounce_description),
                    isChecked = lyricsBounce,
                    onCheckedChange = { lyricsBounce = it }
                )
            }

            AnimatedVisibility(visible = showActiveLineOptions) {
                SwitchSettingsEntry(
                    title = stringResource(R.string.lyrics_player_line_romanized),
                    text = stringResource(R.string.lyrics_player_line_romanized_description),
                    isChecked = lyricsPlayerLineRomanized,
                    onCheckedChange = { lyricsPlayerLineRomanized = it }
                )
            }
        }

        SettingsGroup(
            title = stringResource(R.string.lyrics_sources_and_preloading),
            description = when (LyricsPreferences.lyricsPriorityMode) {
                LyricsPriorityMode.Quality -> stringResource(R.string.lyrics_priority_quality_description)
                LyricsPriorityMode.Fast -> stringResource(R.string.lyrics_priority_fast_description)
                LyricsPriorityMode.Custom -> stringResource(R.string.lyrics_priority_custom_description)
            }
        ) {
            SwitchSettingsEntry(
                title = stringResource(R.string.lyrics_prioritize_word_sync),
                text = stringResource(R.string.lyrics_prioritize_word_sync_description),
                isChecked = LyricsPreferences.lyricsPrioritizeSyncAccuracy,
                onCheckedChange = { LyricsPreferences.lyricsPrioritizeSyncAccuracy = it }
            )

            EnumValueSelectorSettingsEntry(
                title = stringResource(R.string.lyrics_priority_mode),
                selectedValue = LyricsPreferences.lyricsPriorityMode,
                onValueSelect = { LyricsPreferences.lyricsPriorityMode = it },
                valueText = { mode ->
                    when (mode) {
                        LyricsPriorityMode.Quality -> stringResource(R.string.lyrics_priority_quality)
                        LyricsPriorityMode.Fast -> stringResource(R.string.lyrics_priority_fast)
                        LyricsPriorityMode.Custom -> stringResource(R.string.lyrics_priority_custom)
                    }
                }
            )
        }

        AnimatedVisibility(visible = LyricsPreferences.lyricsPriorityMode == LyricsPriorityMode.Custom) {
            var currentOrder by remember(LyricsPreferences.lyricsProviderOrder) {
                mutableStateOf(LyricsProviderRegistry.deserializeProviderOrder(LyricsPreferences.lyricsProviderOrder))
            }

            var enabledVersion by remember { mutableStateOf(0) }

            fun moveItem(from: Int, to: Int) {
                if (from !in currentOrder.indices || to !in currentOrder.indices || from == to) return
                val mutable = currentOrder.toMutableList()
                val moved = mutable.removeAt(from)
                mutable.add(to, moved)
                currentOrder = mutable
                LyricsPreferences.lyricsProviderOrder = LyricsProviderRegistry.serializeProviderOrder(mutable)
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = if (app.vitune.android.ui.theme.LocalIsExpressiveCards.current) 16.dp else 0.dp)
                    .padding(top = 2.dp, bottom = 12.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                currentOrder.forEachIndexed { index, providerName ->
                    val isEnabled = remember(providerName, enabledVersion) {
                        LyricsPreferences.isProviderEnabled(providerName)
                    }
                    val isFirst = index == 0
                    val isLast = index == currentOrder.lastIndex
                    val itemShape = RoundedCornerShape(
                        topStart = if (isFirst) 16.dp else 6.dp,
                        topEnd = if (isFirst) 16.dp else 6.dp,
                        bottomStart = if (isLast) 16.dp else 6.dp,
                        bottomEnd = if (isLast) 16.dp else 6.dp
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(itemShape)
                            .background(colorPalette.background1)
                            .clickable {
                                LyricsPreferences.setProviderEnabled(providerName, !isEnabled)
                                enabledVersion++
                            }
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            IconButton(
                                icon = R.drawable.chevron_up,
                                color = if (index > 0) colorPalette.text else colorPalette.textDisabled,
                                onClick = { moveItem(index, index - 1) },
                                enabled = index > 0,
                                modifier = Modifier.size(20.dp)
                            )
                            IconButton(
                                icon = R.drawable.chevron_down,
                                color = if (index < currentOrder.size - 1) colorPalette.text else colorPalette.textDisabled,
                                onClick = { moveItem(index, index + 1) },
                                enabled = index < currentOrder.size - 1,
                                modifier = Modifier.size(20.dp)
                            )
                        }

                        Column(modifier = Modifier.weight(1f)) {
                            BasicText(
                                text = providerName,
                                style = typography.xs.semiBold,
                                maxLines = 1,
                                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                            )
                            BasicText(
                                text = "#${index + 1} Priority",
                                style = typography.xxs.secondary.medium,
                                maxLines = 1,
                                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                            )
                        }

                        Switch(isChecked = isEnabled)
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 6.dp),
                    horizontalArrangement = Arrangement.End
                ) {
                    SecondaryTextButton(
                        text = stringResource(R.string.reset),
                        onClick = {
                            val defaultOrder = LyricsProviderRegistry.getDefaultProviderOrder()
                            currentOrder = defaultOrder
                            LyricsPreferences.lyricsProviderOrder = LyricsProviderRegistry.serializeProviderOrder(defaultOrder)
                            defaultOrder.forEach { provider ->
                                LyricsPreferences.setProviderEnabled(provider, provider != "Spotify")
                            }
                            enabledVersion++
                        }
                    )
                }
            }
        }

        SettingsGroup(title = "Preloading") {
            var preloadCountSlider by remember(LyricsPreferences.lyricsPreloadCount) {
                mutableFloatStateOf(LyricsPreferences.lyricsPreloadCount.toFloat())
            }
            SliderSettingsEntry(
                title = stringResource(R.string.lyrics_preload_count),
                text = stringResource(R.string.lyrics_preload_count_description),
                state = preloadCountSlider,
                onSlide = { preloadCountSlider = it },
                onSlideComplete = { LyricsPreferences.lyricsPreloadCount = preloadCountSlider.roundToInt() },
                toDisplay = {
                    val v = it.roundToInt()
                    if (v == 0) "Off" else "$v"
                },
                range = 0f..5f,
                steps = 4,
                showTicks = true,
                defaultValue = 1f
            )

            AnimatedVisibility(visible = LyricsPreferences.lyricsPreloadCount > 0) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    SwitchSettingsEntry(
                        title = stringResource(R.string.lyrics_preload_at_75),
                        text = stringResource(R.string.lyrics_preload_at_75_description),
                        isChecked = LyricsPreferences.lyricsPreloadAt75Percent,
                        onCheckedChange = { LyricsPreferences.lyricsPreloadAt75Percent = it }
                    )

                    SwitchSettingsEntry(
                        title = stringResource(R.string.lyrics_preload_wifi_only),
                        text = stringResource(R.string.lyrics_preload_wifi_only_description),
                        isChecked = LyricsPreferences.lyricsPreloadWifiOnly,
                        onCheckedChange = { LyricsPreferences.lyricsPreloadWifiOnly = it }
                    )
                }
            }
        }
                }
            }
        }
    }
}
