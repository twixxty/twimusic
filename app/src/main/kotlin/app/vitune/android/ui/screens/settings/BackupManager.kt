package app.vitune.android.ui.screens.settings

import android.content.Context
import android.database.DatabaseUtils
import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import app.vitune.android.Database
import app.vitune.android.internal
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/** The parts of the app's data that can be backed up and restored independently. */
internal enum class BackupSection(
    val label: String,
    val description: String,
    /** Tables of the database that belong to this section (empty for preference sections). */
    val tables: List<String>,
    val defaultSelected: Boolean = true
) {
    Library("Library", "Songs, artists and albums you have played or saved", listOf("Song", "Artist", "Album", "SongArtistMap", "SongAlbumMap", "Format")),
    Playlists("Playlists", "Your playlists and the songs in them", listOf("Playlist", "SongPlaylistMap")),
    History("Listening history", "Play history and stats (quick picks, top lists)", listOf("Event")),
    Lyrics("Saved lyrics", "Lyrics that have been downloaded and edited", listOf("Lyrics")),
    SearchHistory("Search history", "Previous searches", listOf("SearchQuery")),
    Settings("Settings", "App preferences such as the theme and player options", emptyList()),
    Accounts("Accounts & logins", "Sign-in cookies and tokens. Keep the backup file private", listOf("PipedSession"), defaultSelected = false);

    val isDatabase get() = tables.isNotEmpty()
}

/** What a backup file contains. */
internal class BackupInfo(
    val sections: Set<BackupSection>,
    val dbVersion: Int,
    val createdAt: Long,
    /** True for an old plain database backup (no sections, restores everything). */
    val legacy: Boolean
)

internal object BackupManager {
    private const val DATABASE_NAME = "data.db"
    private const val PREFERENCES_NAME = "preferences"
    private const val FORMAT_VERSION = 1

    private const val MANIFEST = "manifest.json"
    private const val DATABASE_ENTRY = "database.db"
    private const val PREFERENCES_ENTRY = "preferences.json"

    /** Tables that are never taken from a backup (the live queue only makes sense right now). */
    private val localOnlyTables = listOf("QueuedMediaItem")

    private val accountKeyPattern = Regex(
        "cookie|token|visitor|datasync|password|secret|auth|session|apikey|api_key|email|account",
        RegexOption.IGNORE_CASE
    )

    private fun databaseFile(context: Context) = context.getDatabasePath(DATABASE_NAME)

    private fun isAccountKey(key: String) = accountKeyPattern.containsMatchIn(key)

    // ---------------------------------------------------------------- backup

    fun createBackup(context: Context, uri: Uri, sections: Set<BackupSection>) {
        val temp = File(context.cacheDir, "backup_tmp.db")
        try {
            var dbVersion = 0
            val databaseSections = sections.filter { it.isDatabase }

            if (databaseSections.isNotEmpty()) {
                Database.checkpoint()
                temp.delete()
                FileInputStream(databaseFile(context)).use { input ->
                    FileOutputStream(temp).use { output -> input.copyTo(output) }
                }

                SQLiteDatabase.openDatabase(temp.path, null, SQLiteDatabase.OPEN_READWRITE).use { db ->
                    dbVersion = db.version
                    db.execSQL("PRAGMA foreign_keys=OFF")
                    db.beginTransaction()
                    try {
                        // Leave out everything that was not picked.
                        BackupSection.entries
                            .filter { it.isDatabase && it !in sections }
                            .flatMap { it.tables }
                            .filter { it != "Song" }
                            .forEach { db.execSQL("DELETE FROM \"$it\"") }
                        localOnlyTables.forEach { db.execSQL("DELETE FROM \"$it\"") }
                        // Songs stay only as far as the picked sections still refer to them.
                        if (BackupSection.Library !in sections) {
                            db.execSQL(
                                "DELETE FROM Song WHERE id NOT IN (" +
                                    "SELECT songId FROM SongPlaylistMap UNION " +
                                    "SELECT songId FROM Event UNION " +
                                    "SELECT songId FROM Lyrics)"
                            )
                        }
                        db.setTransactionSuccessful()
                    } finally {
                        db.endTransaction()
                    }
                    db.execSQL("VACUUM")
                }
            }

            val preferences = context.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE).all
            val manifest = JSONObject()
                .put("format", FORMAT_VERSION)
                .put("createdAt", System.currentTimeMillis())
                .put("dbVersion", dbVersion)
                .put("sections", JSONArray(sections.map { it.name }))

            val output = context.contentResolver.openOutputStream(uri)
                ?: error("Could not open the backup file for writing")
            ZipOutputStream(output.buffered()).use { zip ->
                zip.putNextEntry(ZipEntry(MANIFEST))
                zip.write(manifest.toString().toByteArray())
                zip.closeEntry()

                if (databaseSections.isNotEmpty()) {
                    zip.putNextEntry(ZipEntry(DATABASE_ENTRY))
                    FileInputStream(temp).use { it.copyTo(zip) }
                    zip.closeEntry()
                }

                val wantsSettings = BackupSection.Settings in sections
                val wantsAccounts = BackupSection.Accounts in sections
                if (wantsSettings || wantsAccounts) {
                    val values = JSONObject()
                    for ((key, value) in preferences) {
                        val account = isAccountKey(key)
                        if (account && !wantsAccounts) continue
                        if (!account && !wantsSettings) continue
                        encodePreference(value)?.let { values.put(key, it) }
                    }
                    zip.putNextEntry(ZipEntry(PREFERENCES_ENTRY))
                    zip.write(values.toString().toByteArray())
                    zip.closeEntry()
                }
            }
        } finally {
            temp.delete()
        }
    }

    private fun encodePreference(value: Any?): JSONObject? = when (value) {
        is Boolean -> JSONObject().put("t", "b").put("v", value)
        is Int -> JSONObject().put("t", "i").put("v", value)
        is Long -> JSONObject().put("t", "l").put("v", value)
        is Float -> JSONObject().put("t", "f").put("v", value.toDouble())
        is String -> JSONObject().put("t", "s").put("v", value)
        is Set<*> -> JSONObject().put("t", "set").put("v", JSONArray(value.map { it.toString() }))
        else -> null
    }

    // ---------------------------------------------------------------- reading

    private val sqliteHeader = "SQLite format 3\u0000".toByteArray(Charsets.US_ASCII)

    private fun isZipFile(context: Context, uri: Uri): Boolean? {
        val input = context.contentResolver.openInputStream(uri) ?: return null
        return input.use { stream ->
            val header = ByteArray(sqliteHeader.size)
            var offset = 0
            while (offset < header.size) {
                val read = stream.read(header, offset, header.size - offset)
                if (read <= 0) break
                offset += read
            }
            when {
                offset >= 4 &&
                    header[0] == 'P'.code.toByte() &&
                    header[1] == 'K'.code.toByte() &&
                    header[2] == 3.toByte() &&
                    header[3] == 4.toByte() -> true
                offset == sqliteHeader.size && header.contentEquals(sqliteHeader) -> false
                else -> null
            }
        }
    }

    private fun readMetadataEntries(context: Context, uri: Uri): Map<String, ByteArray>? {
        val input = context.contentResolver.openInputStream(uri) ?: return null
        val entries = mutableMapOf<String, ByteArray>()
        ZipInputStream(input.buffered()).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                if (entry.name == MANIFEST || entry.name == PREFERENCES_ENTRY) {
                    entries[entry.name] = zip.readBytes()
                }
            }
        }
        return entries
    }

    private fun copyDatabaseEntryToFile(context: Context, uri: Uri, isZip: Boolean, outFile: File): Boolean {
        val input = context.contentResolver.openInputStream(uri) ?: return false
        return if (!isZip) {
            input.use { stream ->
                FileOutputStream(outFile).use { output -> stream.copyTo(output) }
            }
            true
        } else {
            var found = false
            ZipInputStream(input.buffered()).use { zip ->
                while (true) {
                    val entry = zip.nextEntry ?: break
                    if (entry.name == DATABASE_ENTRY) {
                        FileOutputStream(outFile).use { output -> zip.copyTo(output) }
                        found = true
                        break
                    }
                }
            }
            found
        }
    }

    /** Looks inside a backup file so the user can choose what to restore. Null = unreadable or invalid. */
    fun inspect(context: Context, uri: Uri): BackupInfo? = runCatching {
        val isZip = isZipFile(context, uri) ?: return null
        if (!isZip) {
            BackupInfo(
                sections = BackupSection.entries.filter { it.isDatabase }.toSet(),
                dbVersion = 0,
                createdAt = 0L,
                legacy = true
            )
        } else {
            val entries = readMetadataEntries(context, uri) ?: return null
            val manifest = JSONObject(String(entries.getValue(MANIFEST)))
            val names = manifest.getJSONArray("sections")
            val sections = (0 until names.length())
                .mapNotNull { runCatching { BackupSection.valueOf(names.getString(it)) }.getOrNull() }
                .toSet()
            BackupInfo(
                sections = sections,
                dbVersion = manifest.optInt("dbVersion"),
                createdAt = manifest.optLong("createdAt"),
                legacy = false
            )
        }
    }.getOrNull()

    // ---------------------------------------------------------------- restore

    /**
     * Applies the chosen [sections] of the backup. The database is rebuilt in a temporary file (the
     * backup's tables for what was picked, the current tables for everything else) and then swapped
     * in, so nothing is half-restored. Returns an error message, or null on success; on success the
     * caller has to restart the app.
     */
    fun restore(context: Context, uri: Uri, sections: Set<BackupSection>): String? {
        val isZip = isZipFile(context, uri) ?: return "This file is not a valid backup"
        val info = inspect(context, uri) ?: return "This file is not a valid backup"
        val entries = if (isZip) runCatching { readMetadataEntries(context, uri) }.getOrNull() else null
        val chosenDatabase = sections.filter { it.isDatabase }

        if (chosenDatabase.isNotEmpty()) {
            val live = databaseFile(context)
            val work = File(context.cacheDir, "restore_tmp.db")
            val swap = File(live.parentFile, "${live.name}.restore_tmp")
            try {
                work.delete()
                swap.delete()
                val copied = runCatching { copyDatabaseEntryToFile(context, uri, isZip, work) }.getOrDefault(false)
                if (!copied || !work.exists() || work.length() < sqliteHeader.size) {
                    return if (isZip) "The backup has no library data" else "Could not read the backup"
                }

                // Verify the extracted database is readable before touching the live database.
                val backupValid = runCatching {
                    SQLiteDatabase.openDatabase(work.path, null, SQLiteDatabase.OPEN_READONLY).use { it.version }
                }.isSuccess
                if (!backupValid) {
                    return "This backup database is corrupted or unreadable"
                }

                val everything = chosenDatabase.size == BackupSection.entries.count { it.isDatabase }
                Database.checkpoint()
                if (!everything) {
                    // Mixing tables from two databases needs the same layout.
                    val liveVersion = SQLiteDatabase.openDatabase(
                        live.path, null, SQLiteDatabase.OPEN_READONLY
                    ).use { it.version }
                    if (info.dbVersion != liveVersion) {
                        return "This backup comes from a different app version, so it can only be restored completely"
                    }
                    mergeCurrentInto(work, live, keep = chosenDatabase.toSet())
                }

                // Stage beside the live database so rename swaps atomically on the same filesystem.
                FileInputStream(work).use { input ->
                    FileOutputStream(swap).use { output ->
                        input.copyTo(output)
                        output.fd.sync()
                    }
                }

                Database.checkpoint()
                Database.internal.close()
                File(live.path + "-wal").delete()
                File(live.path + "-shm").delete()
                if (!swap.renameTo(live)) {
                    FileInputStream(swap).use { input ->
                        FileOutputStream(live).use { output -> input.copyTo(output) }
                    }
                }
            } finally {
                work.delete()
                swap.delete()
            }
        }

        val wantsSettings = BackupSection.Settings in sections
        val wantsAccounts = BackupSection.Accounts in sections
        if ((wantsSettings || wantsAccounts) && entries != null) {
            val raw = entries[PREFERENCES_ENTRY]
            if (raw != null) applyPreferences(context, JSONObject(String(raw)), wantsSettings, wantsAccounts)
        }
        return null
    }

    /** Copies the tables that are not being restored from the live database into [work]. */
    private fun mergeCurrentInto(work: File, live: File, keep: Set<BackupSection>) {
        SQLiteDatabase.openDatabase(work.path, null, SQLiteDatabase.OPEN_READWRITE).use { db ->
            db.execSQL("PRAGMA foreign_keys=OFF")
            db.execSQL("ATTACH DATABASE ${DatabaseUtils.sqlEscapeString(live.path)} AS cur")
            db.beginTransaction()
            try {
                val libraryRestored = BackupSection.Library in keep
                BackupSection.entries
                    .filter { it.isDatabase && it !in keep }
                    .flatMap { it.tables }
                    .forEach { table ->
                        if (table == "Song") {
                            // The backup may carry a few songs its playlists need: keep those and
                            // add everything that is already here.
                            db.execSQL("INSERT OR IGNORE INTO main.Song SELECT * FROM cur.Song")
                        } else {
                            db.execSQL("DELETE FROM main.\"$table\"")
                            db.execSQL("INSERT INTO main.\"$table\" SELECT * FROM cur.\"$table\"")
                        }
                    }
                if (libraryRestored) {
                    // Current songs that restored playlists/history/lyrics do not use stay available.
                    db.execSQL("INSERT OR IGNORE INTO main.Song SELECT * FROM cur.Song")
                }
                localOnlyTables.forEach { table ->
                    db.execSQL("DELETE FROM main.\"$table\"")
                    db.execSQL("INSERT INTO main.\"$table\" SELECT * FROM cur.\"$table\"")
                }
                db.setTransactionSuccessful()
            } finally {
                db.endTransaction()
            }
            db.execSQL("DETACH DATABASE cur")
        }
    }

    private fun applyPreferences(
        context: Context,
        values: JSONObject,
        settings: Boolean,
        accounts: Boolean
    ) {
        val editor = context.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE).edit()
        val keys = values.keys()
        while (keys.hasNext()) {
            val key = keys.next()
            val account = isAccountKey(key)
            if (account && !accounts) continue
            if (!account && !settings) continue
            val item = values.optJSONObject(key) ?: continue
            when (item.optString("t")) {
                "b" -> editor.putBoolean(key, item.getBoolean("v"))
                "i" -> editor.putInt(key, item.getInt("v"))
                "l" -> editor.putLong(key, item.getLong("v"))
                "f" -> editor.putFloat(key, item.getDouble("v").toFloat())
                "s" -> editor.putString(key, item.getString("v"))
                "set" -> {
                    val array = item.getJSONArray("v")
                    editor.putStringSet(key, (0 until array.length()).map { array.getString(it) }.toSet())
                }
            }
        }
        editor.commit()
    }
}
