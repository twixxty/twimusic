package app.vitune.android.ui.screens.settings

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import app.vitune.android.Database
import app.vitune.android.R
import app.vitune.android.preferences.AccountPreferences
import app.vitune.android.preferences.DataPreferences
import app.vitune.android.query
import app.vitune.android.transaction
import app.vitune.android.ui.screens.Route
import androidx.compose.foundation.layout.size
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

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

            AnimatedVisibility(visible = showIncognitoQuickToggle) {
                val context = androidx.compose.ui.platform.LocalContext.current
                val scope = androidx.compose.runtime.rememberCoroutineScope()
                var isLoadingAvatar by remember { androidx.compose.runtime.mutableStateOf(false) }
                val customPicker = androidx.activity.compose.rememberLauncherForActivityResult(
                    contract = androidx.activity.result.contract.ActivityResultContracts.GetContent()
                ) { uri ->
                    if (uri != null) {
                        isLoadingAvatar = true
                        scope.launch(kotlinx.coroutines.Dispatchers.IO) {
                            val bytes = runCatching {
                                context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                            }.getOrNull()
                            if (bytes != null && bytes.isNotEmpty()) {
                                val saved = saveIncognitoIconBytes(context, bytes, context.contentResolver.getType(uri))
                                if (saved != null) {
                                    kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                                        incognitoCustomIconPath = saved
                                        incognitoCustomIconSourceUrl = uri.toString()
                                        incognitoButtonIcon = DataPreferences.IncognitoButtonIcon.Custom
                                    }
                                }
                            }
                            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                                isLoadingAvatar = false
                            }
                        }
                    }
                }

                val pickFromRemote: (String, DataPreferences.IncognitoButtonIcon, String) -> Unit = { url, mode, emptyMsg ->
                    if (url.isBlank()) {
                        isLoadingAvatar = false
                        android.widget.Toast.makeText(context, emptyMsg, android.widget.Toast.LENGTH_SHORT).show()
                    } else if (incognitoCustomIconSourceUrl == url &&
                        incognitoCustomIconPath.isNotBlank() &&
                        java.io.File(incognitoCustomIconPath).exists()
                    ) {
                        incognitoButtonIcon = mode
                        isLoadingAvatar = false
                    } else {
                        isLoadingAvatar = true
                        scope.launch(kotlinx.coroutines.Dispatchers.IO) {
                            val bytes = runCatching {
                                val conn = java.net.URL(url).openConnection() as java.net.HttpURLConnection
                                try {
                                    conn.connectTimeout = 8000
                                    conn.readTimeout = 8000
                                    conn.inputStream.use { it.readBytes() }
                                } finally {
                                    conn.disconnect()
                                }
                            }.getOrNull()
                            val saved = if (bytes != null && bytes.isNotEmpty()) {
                                saveIncognitoIconBytes(context, bytes, if (url.contains(".gif", ignoreCase = true)) "image/gif" else null)
                            } else null
                            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                                isLoadingAvatar = false
                                if (saved != null) {
                                    incognitoCustomIconPath = saved
                                    incognitoCustomIconSourceUrl = url
                                    incognitoButtonIcon = mode
                                } else {
                                    android.widget.Toast.makeText(context, "Could not load image", android.widget.Toast.LENGTH_SHORT).show()
                                }
                            }
                        }
                    }
                }

                EnumValueSelectorSettingsEntry(
                    title = "Button image (when off)",
                    selectedValue = incognitoButtonIcon,
                    onValueSelect = { mode ->
                        when (mode) {
                            DataPreferences.IncognitoButtonIcon.Default -> {
                                isLoadingAvatar = false
                                incognitoButtonIcon = mode
                                incognitoCustomIconPath = ""
                                incognitoCustomIconSourceUrl = ""
                            }
                            DataPreferences.IncognitoButtonIcon.DiscordAvatar -> {
                                val cached = app.vitune.android.preferences.DiscordPreferences.avatar
                                val token = app.vitune.android.preferences.DiscordPreferences.accessToken
                                when {
                                    cached.isNotBlank() -> pickFromRemote(
                                        cached,
                                        mode,
                                        "Log in to Discord first to use your avatar"
                                    )
                                    token.isNotBlank() -> {
                                        isLoadingAvatar = true
                                        scope.launch(kotlinx.coroutines.Dispatchers.IO) {
                                            val fetchedUrl = runCatching {
                                                val conn = java.net.URL("https://discord.com/api/v10/users/@me").openConnection() as java.net.HttpURLConnection
                                                try {
                                                    conn.connectTimeout = 8000
                                                    conn.readTimeout = 8000
                                                    conn.setRequestProperty("Authorization", token)
                                                    val code = conn.responseCode
                                                    if (code !in 200..299 && !token.startsWith("Bearer ", ignoreCase = true)) {
                                                        val bearerConn = java.net.URL("https://discord.com/api/v10/users/@me").openConnection() as java.net.HttpURLConnection
                                                        try {
                                                            bearerConn.connectTimeout = 8000
                                                            bearerConn.readTimeout = 8000
                                                            bearerConn.setRequestProperty("Authorization", "Bearer $token")
                                                            bearerConn.inputStream.bufferedReader().use { it.readText() }
                                                        } finally {
                                                            bearerConn.disconnect()
                                                        }
                                                    } else {
                                                        conn.inputStream.bufferedReader().use { it.readText() }
                                                    }
                                                } finally {
                                                    conn.disconnect()
                                                }
                                            }.mapCatching { body ->
                                                val obj = org.json.JSONObject(body)
                                                val id = obj.optString("id")
                                                val username = obj.optString("username")
                                                val globalName = obj.optString("global_name").ifBlank { username }
                                                val hash = obj.optString("avatar")
                                                if (username.isNotBlank()) app.vitune.android.preferences.DiscordPreferences.username = username
                                                if (globalName.isNotBlank()) app.vitune.android.preferences.DiscordPreferences.name = globalName
                                                if (id.isNotBlank() && hash.isNotBlank() && hash != "null") {
                                                    val ext = if (hash.startsWith("a_")) "gif" else "png"
                                                    "https://cdn.discordapp.com/avatars/$id/$hash.$ext"
                                                } else ""
                                            }.getOrDefault("")
                                            if (fetchedUrl.isNotBlank()) {
                                                app.vitune.android.preferences.DiscordPreferences.avatar = fetchedUrl
                                                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                                                    pickFromRemote(fetchedUrl, mode, "Could not load Discord avatar")
                                                }
                                            } else {
                                                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                                                    isLoadingAvatar = false
                                                    android.widget.Toast.makeText(context, "Could not fetch Discord avatar", android.widget.Toast.LENGTH_SHORT).show()
                                                }
                                            }
                                        }
                                    }
                                    else -> android.widget.Toast.makeText(context, "Log in to Discord first to use your avatar", android.widget.Toast.LENGTH_SHORT).show()
                                }
                            }
                            DataPreferences.IncognitoButtonIcon.YouTubeAvatar -> {
                                val cached = AccountPreferences.accountAvatarUrl
                                when {
                                    cached.isNotBlank() -> pickFromRemote(
                                        cached,
                                        mode,
                                        "Log in to YouTube Music first to use your channel image"
                                    )
                                    AccountPreferences.isLoggedIn -> {
                                        isLoadingAvatar = true
                                        scope.launch(kotlinx.coroutines.Dispatchers.IO) {
                                            app.vitune.android.utils.YouTubeSync.ensureAuth()
                                            val info = runCatching {
                                                com.metrolist.innertube.YouTube.accountInfo().getOrNull()
                                            }.getOrNull()
                                            val fetchedUrl = info?.thumbnailUrl.orEmpty()
                                            if (info != null) {
                                                if (info.name.isNotBlank()) AccountPreferences.accountName = info.name
                                                info.email?.takeIf { it.isNotBlank() }?.let { AccountPreferences.accountEmail = it }
                                                info.channelHandle?.takeIf { it.isNotBlank() }?.let { AccountPreferences.accountChannelHandle = it }
                                            }
                                            if (fetchedUrl.isNotBlank()) {
                                                AccountPreferences.accountAvatarUrl = fetchedUrl
                                                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                                                    pickFromRemote(fetchedUrl, mode, "Could not load YouTube channel image")
                                                }
                                            } else {
                                                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                                                    isLoadingAvatar = false
                                                    android.widget.Toast.makeText(context, "Could not fetch YouTube channel image", android.widget.Toast.LENGTH_SHORT).show()
                                                }
                                            }
                                        }
                                    }
                                    else -> android.widget.Toast.makeText(context, "Log in to YouTube Music first to use your channel image", android.widget.Toast.LENGTH_SHORT).show()
                                }
                            }
                            DataPreferences.IncognitoButtonIcon.Custom -> {
                                customPicker.launch("image/*")
                            }
                        }
                    },
                    valueText = { it.displayName },
                    trailingContent = when {
                        isLoadingAvatar -> {
                            {
                                app.vitune.android.ui.components.themed.CircularProgressIndicator(
                                    modifier = androidx.compose.ui.Modifier.size(22.dp)
                                )
                            }
                        }
                        incognitoButtonIcon != DataPreferences.IncognitoButtonIcon.Default &&
                            incognitoCustomIconPath.isNotBlank() &&
                            java.io.File(incognitoCustomIconPath).exists() -> {
                            {
                                coil3.compose.AsyncImage(
                                    model = java.io.File(incognitoCustomIconPath),
                                    contentDescription = null,
                                    contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                                    modifier = androidx.compose.ui.Modifier
                                        .size(32.dp)
                                        .clip(androidx.compose.foundation.shape.CircleShape)
                                )
                            }
                        }
                        else -> null
                    }
                )
            }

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

private fun saveIncognitoIconBytes(
    context: android.content.Context,
    bytes: ByteArray,
    mimeType: String?
): String? = runCatching {
    val isGif = mimeType.equals("image/gif", ignoreCase = true) ||
        (bytes.size >= 4 && bytes[0] == 'G'.code.toByte() && bytes[1] == 'I'.code.toByte() && bytes[2] == 'F'.code.toByte())
    val dir = java.io.File(context.filesDir, "incognito_icon").apply { mkdirs() }
    dir.listFiles()?.forEach { it.delete() }
    val stamp = System.currentTimeMillis()
    if (isGif) {
        val outFile = java.io.File(dir, "icon_$stamp.gif")
        outFile.writeBytes(bytes)
        outFile.absolutePath
    } else {
        val decoded = android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return null
        val side = minOf(decoded.width, decoded.height)
        val x = (decoded.width - side) / 2
        val y = (decoded.height - side) / 2
        val cropped = android.graphics.Bitmap.createBitmap(decoded, x, y, side, side)
        val targetSize = 192
        val scaled = if (side > targetSize) {
            android.graphics.Bitmap.createScaledBitmap(cropped, targetSize, targetSize, true)
        } else {
            cropped
        }
        val outFile = java.io.File(dir, "icon_$stamp.jpg")
        outFile.outputStream().use { out ->
            scaled.compress(android.graphics.Bitmap.CompressFormat.JPEG, 85, out)
        }
        if (scaled !== cropped) scaled.recycle()
        if (cropped !== decoded) cropped.recycle()
        decoded.recycle()
        outFile.absolutePath
    }
}.getOrNull()
