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

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.vitune.android.R
import app.vitune.android.preferences.PlayerPreferences
import app.vitune.android.ui.components.themed.DefaultDialog
import app.vitune.android.ui.components.themed.DragSectionReorderList
import app.vitune.android.ui.components.themed.SecondaryTextButton
import app.vitune.android.utils.semiBold
import app.vitune.core.ui.LocalAppearance

@Composable
fun BottomBarButtonsEditorDialog(onDismiss: () -> Unit) {
    val (colorPalette, typography) = LocalAppearance.current

    val actionListSaver = listSaver<List<PlayerPreferences.PlayerBottomAction>, String>(
        save = { list -> list.map { it.name } },
        restore = { names ->
            names.mapNotNull { name ->
                PlayerPreferences.PlayerBottomAction.entries.find { it.name == name }
            }
        }
    )

    var activeActions by rememberSaveable(stateSaver = actionListSaver) {
        mutableStateOf(PlayerPreferences.parsePlayerBottomActions())
    }
    var disabledActions by rememberSaveable(stateSaver = actionListSaver) {
        val initialActive = PlayerPreferences.parsePlayerBottomActions()
        mutableStateOf(PlayerPreferences.PlayerBottomAction.entries.filter { it !in initialActive })
    }

    DefaultDialog(
        onDismiss = onDismiss,
        horizontalPadding = 0.dp
    ) {
        BasicText(
            text = stringResource(R.string.player_bottom_bar_buttons),
            style = typography.s.semiBold,
            modifier = Modifier.padding(start = 24.dp, end = 24.dp, bottom = 12.dp)
        )

        DragSectionReorderList(
            activeItems = activeActions,
            disabledItems = disabledActions,
            itemKey = { it.name },
            itemLabel = { it.displayName() },
            itemIcon = { it.icon },
            activeLabel = stringResource(R.string.player_bottom_bar_active),
            disabledLabel = "Disabled",
            emptyActiveHint = "Drag buttons here to enable",
            emptyDisabledHint = "Drag buttons here to disable",
            horizontalPadding = 24.dp,
            itemBackgroundColor = colorPalette.background2,
            onUpdate = { newActive, newDisabled ->
                activeActions = newActive
                disabledActions = newDisabled
            },
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 360.dp)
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
                    val defaults = PlayerPreferences.parsePlayerBottomActions(
                        PlayerPreferences.DEFAULT_PLAYER_BOTTOM_BAR_ACTIONS
                    )
                    activeActions = defaults
                    disabledActions = PlayerPreferences.PlayerBottomAction.entries.filter { it !in defaults }
                }
            )
            SecondaryTextButton(
                text = stringResource(R.string.cancel),
                onClick = onDismiss
            )
            SecondaryTextButton(
                text = stringResource(R.string.save),
                onClick = {
                    PlayerPreferences.playerBottomBarActions = activeActions.joinToString(",") { it.name }
                    onDismiss()
                }
            )
        }
    }
}
