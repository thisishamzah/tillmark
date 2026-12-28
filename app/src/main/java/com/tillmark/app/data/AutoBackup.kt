package com.tillmark.app.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import androidx.core.content.edit
import java.io.File
import java.io.IOException
import java.time.Duration
import java.time.Instant
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

data class AutoBackupState(
    val target: Uri,
    val name: String,
    /** When the file was last known to hold everything. Null until the first time. */
    val savedAt: Instant?,
    val startedAt: Instant,
    val hasFailed: Boolean,
) {
    /** Such a file is lost together with the phone. */
    val isOnThisPhone: Boolean get() = target.authority in LOCAL_PROVIDERS

    fun daysWithoutBackup(now: Instant): Long = Duration.between(savedAt ?: startedAt, now).toDays()

    private companion object {
        val LOCAL_PROVIDERS = setOf(
            "com.android.externalstorage.documents", "com.android.providers.downloads.documents",
            "com.android.providers.media.documents",
        )
    }
}

/** Keeps one file, in a place the person chose, up to date with everything in the app. */
class AutoBackup(private val context: Context, private val backup: Backup) {
    private val prefs = context.getSharedPreferences("auto-backup", Context.MODE_PRIVATE)
    private val current = MutableStateFlow(load())
    private val saving = Mutex()

    /** Null while automatic backups are off. */
    val state: StateFlow<AutoBackupState?> = current

    fun start(target: Uri) {
        context.contentResolver.takePersistableUriPermission(target, ACCESS)
        current.value?.takeIf { it.target != target }?.let { release(it.target) }
        prefs.edit {
            clear()
            putString("target", target.toString())
            putString("name", describe(target)?.name ?: "your backup file")
            putLong("startedAt", Instant.now().toEpochMilli())
        }
        current.value = load()
    }

    fun stop() {
        current.value?.let { release(it.target) }
        prefs.edit { clear() }
        current.value = null
    }

    /** Returns false when the file could not be written. An unchanged app is not sent again for a week. */
    suspend fun save(): Boolean = withContext(Dispatchers.IO) {
        saving.withLock {
            val target = current.value?.target ?: return@withLock true
            val works = try {
                val contents = backup.read()
                // An empty app must never replace a backup, for example after its data was cleared.
                if (contents.bookCount > 0) update(target, contents)
                true
            } catch (error: Exception) {
                android.util.Log.w("Tillmark", "Could not back up", error)
                false
            }
            if (current.value?.target != target) return@withLock works
            prefs.edit {
                putBoolean("failed", !works)
                if (works) putLong("savedAt", Instant.now().toEpochMilli())
            }
            current.value = load()
            works
        }
    }

    private fun update(target: Uri, contents: Backup.Contents) {
        val isRecent = Duration.between(Instant.ofEpochMilli(prefs.getLong("writtenAt", 0)), Instant.now()).toDays() < 7
        val isSame = prefs.getString("fingerprint", null) == contents.fingerprint
        if (isSame && isRecent && describe(target) != null) return
        // Built here first, so a failure while collecting never leaves half a file in the chosen place.
        val whole = File.createTempFile("backup", ".zip", context.cacheDir)
        try {
            whole.outputStream().use(contents::write)
            val output = context.contentResolver.openOutputStream(target, "wt") ?: throw IOException("Cannot open the file")
            output.use { out -> whole.inputStream().use { it.copyTo(out) } }
        } finally {
            whole.delete()
        }
        prefs.edit {
            putString("fingerprint", contents.fingerprint)
            putLong("writtenAt", Instant.now().toEpochMilli())
        }
    }

    private class Description(val name: String?)

    /** Null when the file is gone. */
    private fun describe(target: Uri): Description? =
        context.contentResolver.query(target, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { row ->
            if (row.moveToFirst()) Description(row.getString(0)) else null
        }

    private fun release(target: Uri) = try {
        context.contentResolver.releasePersistableUriPermission(target, ACCESS)
    } catch (_: SecurityException) {
        // It was already gone.
    }

    private fun load(): AutoBackupState? {
        val target = prefs.getString("target", null) ?: return null
        return AutoBackupState(
            Uri.parse(target), prefs.getString("name", null).orEmpty(),
            prefs.getLong("savedAt", 0).takeIf { it > 0 }?.let(Instant::ofEpochMilli),
            Instant.ofEpochMilli(prefs.getLong("startedAt", 0)), prefs.getBoolean("failed", false),
        )
    }

    private companion object {
        const val ACCESS = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
    }
}
