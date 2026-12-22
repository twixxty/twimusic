package app.vitune.android.ui.screens.settings

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import app.vitune.android.LocalPlayerAwareWindowInsets
import app.vitune.android.preferences.AccountPreferences
import app.vitune.android.preferences.AppearancePreferences
import app.vitune.android.preferences.DiscordPreferences
import app.vitune.android.ui.components.themed.ConfirmationDialog
import app.vitune.android.ui.components.themed.DefaultDialog
import app.vitune.android.ui.components.themed.DialogTextButton
import app.vitune.android.ui.components.themed.Header
import app.vitune.android.ui.components.themed.TextField
import app.vitune.android.utils.medium
import app.vitune.android.utils.secondary
import app.vitune.android.utils.semiBold
import app.vitune.core.ui.LocalAppearance
import java.util.Calendar

data class TitleMarkdownToken(
    val label: String,
    val token: String,
    val requiresYouTube: Boolean = false,
    val requiresDiscord: Boolean = false
)

val QuickPicksMarkdownTokens = listOf(
    TitleMarkdownToken("Channel name", "{channel_name}", requiresYouTube = true),
    TitleMarkdownToken("Channel handle", "{channel_handle}", requiresYouTube = true),
    TitleMarkdownToken("Discord name", "{discord_name}", requiresDiscord = true),
    TitleMarkdownToken("Discord username", "{discord_username}", requiresDiscord = true),
    TitleMarkdownToken("Time of day", "{time_of_day}")
)

fun quickPicksTimeOfDay(): String {
    val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
    return when (hour) {
        in 5..11 -> "morning"
        in 12..16 -> "afternoon"
        in 17..20 -> "evening"
        else -> "night"
    }
}

fun isDiscordLoggedIn(): Boolean =
    DiscordPreferences.accessToken.isNotBlank() ||
        DiscordPreferences.name.isNotBlank() ||
        DiscordPreferences.username.isNotBlank()

fun resolveQuickPicksTemplate(template: String, defaultTitle: String): String {
    val resolved = template
        .replace("{channel_name}", AccountPreferences.accountName.ifBlank { "YouTube User" })
        .replace("{channel_handle}", AccountPreferences.accountChannelHandle.ifBlank { "@channel" })
        .replace("{discord_name}", DiscordPreferences.name.ifBlank { DiscordPreferences.username.ifBlank { "Discord User" } })
        .replace("{discord_username}", DiscordPreferences.username.ifBlank { "discord" })
        .replace("{time_of_day}", quickPicksTimeOfDay())
        .trim()
    return resolved.ifBlank { defaultTitle }
}

fun resolveQuickPicksTitle(defaultTitle: String): String {
    return when (AppearancePreferences.quickPicksTitleMode) {
        AppearancePreferences.QuickPicksTitleMode.Default -> defaultTitle
        AppearancePreferences.QuickPicksTitleMode.DiscordName ->
            DiscordPreferences.name.ifBlank { DiscordPreferences.username }.ifBlank { defaultTitle }
        AppearancePreferences.QuickPicksTitleMode.YouTubeName ->
            AccountPreferences.accountName.ifBlank { defaultTitle }
        AppearancePreferences.QuickPicksTitleMode.Custom ->
            resolveQuickPicksTemplate(AppearancePreferences.quickPicksCustomTitle, defaultTitle)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun QuickPicksTitleEditorScreen(
    defaultTitle: String,
    onDismiss: () -> Unit,
    onOpenYouTubeSettings: () -> Unit,
    onOpenDiscordSettings: () -> Unit
) {
    val (colorPalette, typography) = LocalAppearance.current
    var draft by remember { mutableStateOf(AppearancePreferences.quickPicksCustomTitle) }
    var missingLoginKind by remember { mutableStateOf<String?>(null) }

    BackHandler(onBack = onDismiss)

    missingLoginKind?.let { kind ->
        DefaultDialog(
            onDismiss = { missingLoginKind = null }
        ) {
            BasicText(
                text = if (kind == "youtube") "YouTube login required" else "Discord login required",
                style = typography.s.semiBold
            )
            Spacer(modifier = Modifier.height(8.dp))
            BasicText(
                text = if (kind == "youtube") {
                    "Your custom title uses a YouTube token. Log in to YouTube Music first, or save anyway."
                } else {
                    "Your custom title uses a Discord token. Log in to Discord Rich Presence first, or save anyway."
                },
                style = typography.xs.secondary
            )
            Spacer(modifier = Modifier.height(16.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                modifier = Modifier.fillMaxWidth()
            ) {
                DialogTextButton(
                    text = "Save anyway",
                    onClick = {
                        AppearancePreferences.quickPicksCustomTitle = draft
                        AppearancePreferences.quickPicksTitleMode = AppearancePreferences.QuickPicksTitleMode.Custom
                        missingLoginKind = null
                        onDismiss()
                    }
                )
                DialogTextButton(
                    text = "Log in",
                    primary = true,
                    onClick = {
                        missingLoginKind = null
                        if (kind == "youtube") onOpenYouTubeSettings() else onOpenDiscordSettings()
                    }
                )
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colorPalette.background0)
            .padding(
                LocalPlayerAwareWindowInsets.current
                    .only(WindowInsetsSides.Vertical + WindowInsetsSides.Horizontal)
                    .asPaddingValues()
            )
            .verticalScroll(rememberScrollState())
    ) {
        Spacer(modifier = Modifier.height(8.dp))

        Header(
            title = "Custom Quick Picks Title",
            onTitleClick = onDismiss
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
        ) {
        Spacer(modifier = Modifier.height(12.dp))

        BasicText(
            text = "Preview",
            style = typography.xs.semiBold.secondary
        )
        Spacer(modifier = Modifier.height(6.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(colorPalette.background1)
                .padding(horizontal = 16.dp, vertical = 14.dp)
        ) {
            val previewText = resolveQuickPicksTemplate(draft, defaultTitle)
            val baseStyle = typography.xxl.medium
            val scale = AppearancePreferences.headerTitleScale.coerceIn(0.7f, 1.4f)
            BasicText(
                text = previewText,
                style = baseStyle.copy(fontSize = baseStyle.fontSize * scale),
                maxLines = 2
            )
        }

        Spacer(modifier = Modifier.height(20.dp))

        BasicText(
            text = "Title template",
            style = typography.xs.semiBold.secondary
        )
        Spacer(modifier = Modifier.height(6.dp))
        TextField(
            value = draft,
            onValueChange = { draft = it },
            hintText = "e.g. Good {time_of_day}, {channel_name}",
            maxLines = 3,
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(modifier = Modifier.height(18.dp))

        BasicText(
            text = "Tap a tag to add or remove it",
            style = typography.xs.semiBold.secondary
        )
        Spacer(modifier = Modifier.height(8.dp))

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            QuickPicksMarkdownTokens.forEach { item ->
                val isIncluded = item.token in draft
                FilterChip(
                    selected = isIncluded,
                    onClick = {
                        draft = if (isIncluded) {
                            draft.replace(item.token, "").replace(Regex(" {2,}"), " ").trim()
                        } else {
                            if (draft.isBlank() || draft.endsWith(" ")) {
                                draft + item.token
                            } else {
                                "$draft ${item.token}"
                            }
                        }
                    },
                    label = {
                        BasicText(
                            text = item.label,
                            style = typography.xs.semiBold.copy(
                                color = if (isIncluded) colorPalette.onAccent else colorPalette.text
                            )
                        )
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        containerColor = colorPalette.background1,
                        selectedContainerColor = colorPalette.accent
                    )
                )
            }
        }

        Spacer(modifier = Modifier.height(24.dp))

        Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            OutlinedButton(
                onClick = onDismiss,
                shape = RoundedCornerShape(50),
                modifier = Modifier.weight(1f)
            ) {
                BasicText(
                    text = "Cancel",
                    style = typography.xs.semiBold
                )
            }

            Button(
                onClick = {
                    val usesYouTube = QuickPicksMarkdownTokens.any { it.requiresYouTube && it.token in draft }
                    val usesDiscord = QuickPicksMarkdownTokens.any { it.requiresDiscord && it.token in draft }
                    when {
                        usesYouTube && !AccountPreferences.isLoggedIn -> missingLoginKind = "youtube"
                        usesDiscord && !isDiscordLoggedIn() -> missingLoginKind = "discord"
                        else -> {
                            AppearancePreferences.quickPicksCustomTitle = draft
                            AppearancePreferences.quickPicksTitleMode = AppearancePreferences.QuickPicksTitleMode.Custom
                            onDismiss()
                        }
                    }
                },
                shape = RoundedCornerShape(50),
                colors = ButtonDefaults.buttonColors(
                    containerColor = colorPalette.accent,
                    contentColor = colorPalette.onAccent
                ),
                modifier = Modifier.weight(1f)
            ) {
                BasicText(
                    text = "Save",
                    style = typography.xs.semiBold.copy(color = colorPalette.onAccent)
                )
            }
        }

        Spacer(modifier = Modifier.height(32.dp))
        }
    }
}
