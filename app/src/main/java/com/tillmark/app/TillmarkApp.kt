package com.tillmark.app

import android.app.Application
import androidx.work.Configuration
import com.tillmark.app.data.ApiKeyStore
import com.tillmark.app.data.AppDatabase
import com.tillmark.app.data.AttachmentStore
import com.tillmark.app.data.AutoBackup
import com.tillmark.app.data.Backup
import com.tillmark.app.data.ClaudeReader
import com.tillmark.app.data.LedgerRepository
import com.tillmark.app.data.MlKitTextReader
import com.tillmark.app.data.SettingsStore
import com.tillmark.app.data.TextReader
import com.tillmark.app.daily.Notices
import com.tillmark.app.daily.Schedule

class TillmarkApp : Application(), Configuration.Provider {
    override val workManagerConfiguration = Configuration.Builder().build()
    private val database by lazy { AppDatabase.open(this) }
    val files by lazy { AttachmentStore(this) }
    var textReader: TextReader = MlKitTextReader()
    var claude = ClaudeReader()
    lateinit var claudeKey: ApiKeyStore
    val settings by lazy { SettingsStore(this) }
    val repository by lazy { LedgerRepository(database.dao(), files) }
    val backup by lazy { Backup(this, database, files) }
    val autoBackup by lazy { AutoBackup(this, backup) }
    val lock by lazy { AppLock(this, { settings.settings.value.locks }) }

    override fun onCreate() {
        super.onCreate()
        claudeKey = ApiKeyStore(this)
        Notices.makeChannels(this)
        Schedule.daily(this)
    }
}
