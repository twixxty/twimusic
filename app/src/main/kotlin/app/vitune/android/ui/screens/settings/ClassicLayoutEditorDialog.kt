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

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.vitune.android.R
import app.vitune.android.preferences.PlayerPreferences
import app.vitune.android.ui.components.themed.DefaultDialog
import app.vitune.android.ui.components.themed.DragSectionReorderList
import app.vitune.android.ui.components.themed.SecondaryTextButton
import app.vitune.android.utils.color
import app.vitune.android.utils.medium
import app.vitune.android.utils.semiBold
import app.vitune.core.ui.LocalAppearance

private val PlayerActionListSaver = listSaver<List<PlayerPreferences.PlayerBottomAction>, String>(
    save = { list -> list.map { it.name } },
    restore = { names ->
        names.mapNotNull { name ->
            PlayerPreferences.PlayerBottomAction.entries.find { it.name == name }
        }
    }
)

@Composable
fun ClassicLayoutEditorDialog(onDismiss: () -> Unit) {
    val (colorPalette, typography) = LocalAppearance.current
    var selectedTab by rememberSaveable { mutableIntStateOf(0) } // 0=Left, 1=Right

    var leftActive by rememberSaveable(stateSaver = PlayerActionListSaver) {
        mutableStateOf(PlayerPreferences.parsePlayerBottomActions(PlayerPreferences.classicLeftActions))
    }
    var rightActive by rememberSaveable(stateSaver = PlayerActionListSaver) {
        mutableStateOf(PlayerPreferences.parsePlayerBottomActions(PlayerPreferences.classicRightActions))
    }

    val currentActive = if (selectedTab == 0) leftActive else rightActive
    val currentDisabled = PlayerPreferences.PlayerBottomAction.entries.filter { it !in currentActive }
    val slotName = if (selectedTab == 0) "Left buttons" else "Right buttons"
    val slotHint = if (selectedTab == 0) "Shown to the left of Previous" else "Shown to the right of Next"
    val accentLum = colorPalette.accent.luminance()
    val onAccentText = colorPalette.onAccent.let { c ->
        val l = c.luminance()
        val r = (maxOf(accentLum, l) + 0.05f) / (minOf(accentLum, l) + 0.05f)
        if (r >= 3f) c else if (accentLum > 0.18f) Color(0xFF16171D) else Color.White
    }

    DefaultDialog(
        onDismiss = onDismiss,
        horizontalPadding = 0.dp
    ) {
        BasicText(
            text = "Classic player buttons",
            style = typography.s.semiBold,
            modifier = Modifier.padding(start = 24.dp, end = 24.dp, bottom = 10.dp)
        )

        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
        ) {
            listOf("Left", "Right").forEachIndexed { index, label ->
                val selected = selectedTab == index
                val count = if (index == 0) leftActive.size else rightActive.size
                if (selected) {
                    androidx.compose.material3.Button(
                        onClick = { selectedTab = index },
                        shape = RoundedCornerShape(12.dp),
                        colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                            containerColor = colorPalette.accent,
                            contentColor = onAccentText
                        ),
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(vertical = 8.dp, horizontal = 12.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        androidx.compose.material3.Text(
                            text = "$label ($count)",
                            style = typography.xs.medium.color(onAccentText)
                        )
                    }
                } else {
                    androidx.compose.material3.FilledTonalButton(
                        onClick = { selectedTab = index },
                        shape = RoundedCornerShape(12.dp),
                        colors = androidx.compose.material3.ButtonDefaults.filledTonalButtonColors(
                            containerColor = colorPalette.background2,
                            contentColor = colorPalette.text
                        ),
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(vertical = 8.dp, horizontal = 12.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        androidx.compose.material3.Text(
                            text = "$label ($count)",
                            style = typography.xs.medium.color(colorPalette.text)
                        )
                    }
                }
            }
        }

        BasicText(
            text = slotHint,
            style = typography.xxs.color(colorPalette.textSecondary),
            modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 8.dp, bottom = 8.dp)
        )

        DragSectionReorderList(
            activeItems = currentActive,
            disabledItems = currentDisabled,
            itemKey = { "${selectedTab}_${it.name}" },
            itemLabel = { it.displayName() },
            itemIcon = { it.icon },
            activeLabel = slotName,
            disabledLabel = "Available",
            emptyActiveHint = "No buttons on this slot",
            emptyDisabledHint = "All buttons added",
            horizontalPadding = 24.dp,
            itemBackgroundColor = colorPalette.background2,
            onUpdate = { newActive, _ ->
                if (selectedTab == 0) leftActive = newActive else rightActive = newActive
            },
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 320.dp)
        )

        Spacer(Modifier.height(16.dp))

        Row(
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
        ) {
            SecondaryTextButton(
                text = stringResource(R.string.reset),
                onClick = {
                    if (selectedTab == 0) {
                        leftActive = PlayerPreferences.parsePlayerBottomActions(
                            PlayerPreferences.DEFAULT_CLASSIC_LEFT_ACTIONS
                        )
                    } else {
                        rightActive = PlayerPreferences.parsePlayerBottomActions(
                            PlayerPreferences.DEFAULT_CLASSIC_RIGHT_ACTIONS
                        )
                    }
                }
            )
            SecondaryTextButton(
                text = stringResource(R.string.cancel),
                onClick = onDismiss
            )
            SecondaryTextButton(
                text = stringResource(R.string.save),
                onClick = {
                    PlayerPreferences.classicLeftActions = leftActive.joinToString(",") { it.name }
                    PlayerPreferences.classicRightActions = rightActive.joinToString(",") { it.name }
                    onDismiss()
                }
            )
        }
    }
}

@Composable
fun PlayerHeaderButtonsEditorDialog(onDismiss: () -> Unit) {
    val (colorPalette, typography) = LocalAppearance.current
    var headerActive by rememberSaveable(stateSaver = PlayerActionListSaver) {
        mutableStateOf(PlayerPreferences.parsePlayerBottomActions(PlayerPreferences.playerHeaderActions))
    }
    val headerDisabled = PlayerPreferences.PlayerBottomAction.entries.filter { it !in headerActive }

    DefaultDialog(
        onDismiss = onDismiss,
        horizontalPadding = 0.dp
    ) {
        BasicText(
            text = "Header buttons",
            style = typography.s.semiBold,
            modifier = Modifier.padding(start = 24.dp, end = 24.dp, bottom = 6.dp)
        )
        BasicText(
            text = "Shown beside title and artist across Classic, Modern, and Expressive layouts",
            style = typography.xxs.color(colorPalette.textSecondary),
            modifier = Modifier.padding(start = 24.dp, end = 24.dp, bottom = 10.dp)
        )

        DragSectionReorderList(
            activeItems = headerActive,
            disabledItems = headerDisabled,
            itemKey = { "header_${it.name}" },
            itemLabel = { it.displayName() },
            itemIcon = { it.icon },
            activeLabel = "Header buttons",
            disabledLabel = "Available",
            emptyActiveHint = "No header buttons",
            emptyDisabledHint = "All buttons added",
            horizontalPadding = 24.dp,
            itemBackgroundColor = colorPalette.background2,
            onUpdate = { newActive, _ ->
                headerActive = newActive
            },
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 340.dp)
        )

        Spacer(Modifier.height(16.dp))

        Row(
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
        ) {
            SecondaryTextButton(
                text = stringResource(R.string.reset),
                onClick = {
                    headerActive = PlayerPreferences.parsePlayerBottomActions(
                        PlayerPreferences.DEFAULT_PLAYER_HEADER_ACTIONS
                    )
                }
            )
            SecondaryTextButton(
                text = stringResource(R.string.cancel),
                onClick = onDismiss
            )
            SecondaryTextButton(
                text = stringResource(R.string.save),
                onClick = {
                    PlayerPreferences.playerHeaderActions = headerActive.joinToString(",") { it.name }
                    onDismiss()
                }
            )
        }
    }
}
